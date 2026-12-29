package com.folio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.net.Uri
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs

internal class PreviewScene(
    val project: VideoProject,
    val clip: VideoClip,
    val localMs: Long,
    val still: Bitmap?,
    val previous: Bitmap?
)

internal class VideoPreviewView(context: Context, private val onSurface: (Surface) -> Unit) : GLSurfaceView(context) {
    @Volatile private var scene: PreviewScene? = null
    private val renderer = PreviewRenderer()

    init {
        setEGLContextClientVersion(2)
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    fun show(next: PreviewScene?) {
        scene = next
        requestRender()
    }

    fun releaseSurface() {
        queueEvent { renderer.release() }
    }

    private inner class PreviewRenderer : Renderer {
        private var external: FrameCompositor? = null
        private var flat: FrameCompositor? = null
        private var videoTexture = 0
        private var stillTexture = 0
        private var previousTexture = 0
        private var surfaceTexture: SurfaceTexture? = null
        private var surface: Surface? = null
        private var uploadedStill: Bitmap? = null
        private var uploadedPrevious: Bitmap? = null
        @Volatile private var frameAvailable = false
        private val matrix = FloatArray(16)
        private var hasFrame = false
        private var width = 1
        private var height = 1

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            surface?.release()
            surfaceTexture?.release()
            external = FrameCompositor(true)
            flat = FrameCompositor(false)
            videoTexture = FrameCompositor.newExternalTexture()
            stillTexture = FrameCompositor.newTexture()
            previousTexture = FrameCompositor.newTexture()
            uploadedStill = null
            uploadedPrevious = null
            hasFrame = false
            val texture = SurfaceTexture(videoTexture)
            texture.setOnFrameAvailableListener {
                frameAvailable = true
                requestRender()
            }
            surfaceTexture = texture
            val created = Surface(texture)
            surface = created
            Handler(Looper.getMainLooper()).post { onSurface(created) }
        }

        override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
            width = w
            height = h
        }

        override fun onDrawFrame(gl: GL10?) {
            GLES20.glViewport(0, 0, width, height)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            val texture = surfaceTexture ?: return
            if (frameAvailable) {
                frameAvailable = false
                texture.updateTexImage()
                texture.getTransformMatrix(matrix)
                hasFrame = true
            }
            val current = scene ?: return
            val previous = current.previous
            if (previous != null && previous !== uploadedPrevious && !previous.isRecycled) {
                FrameCompositor.upload(previousTexture, previous)
                uploadedPrevious = previous
            }
            val still = current.still
            val input: FrameInput
            val compositor: FrameCompositor?
            if (current.clip.isImage) {
                if (still == null || still.isRecycled) return
                if (still !== uploadedStill) {
                    FrameCompositor.upload(stillTexture, still)
                    uploadedStill = still
                }
                input = FrameInput(stillTexture, false, TexMatrix.bitmap, still.width, still.height)
                compositor = flat
            } else {
                if (!hasFrame) return
                input = FrameInput(videoTexture, true, matrix, current.clip.width, current.clip.height)
                compositor = external
            }
            compositor?.draw(
                input, current.clip, current.project, current.localMs, width, height,
                if (previous != null) previousTexture else 0, 0
            )
        }

        fun release() {
            surface?.release()
            surfaceTexture?.release()
            surface = null
            surfaceTexture = null
            external?.release()
            flat?.release()
            FrameCompositor.delete(videoTexture, stillTexture, previousTexture)
        }
    }
}

internal class TimelinePlayer(private val context: Context) {
    var positionMs by mutableLongStateOf(0L)
        private set
    var playing by mutableStateOf(false)
        private set

    private var project = VideoProject(0, "")
    private val player = ExoPlayer.Builder(context).build()
    private val audio = HashMap<Long, Pair<String, ExoPlayer>>()
    private var loaded: VideoClip? = null
    private var lastTick = 0L

    fun attach(surface: Surface) = player.setVideoSurface(surface)

    fun update(next: VideoProject) {
        project = next
        positionMs = positionMs.coerceIn(0L, (next.durationMs - 1).coerceAtLeast(0L))
        val index = next.clipIndexAt(positionMs)
        val clip = next.clips.getOrNull(index)
        val previous = loaded
        if (clip == null) {
            player.clearMediaItems()
            loaded = null
        } else if (previous == null || previous.id != clip.id || previous.uri != clip.uri ||
            previous.inMs != clip.inMs || previous.outMs != clip.outMs
        ) {
            load(index)
        } else {
            loaded = clip
            player.volume = clip.volume.coerceIn(0f, 1f)
            if (!clip.isImage && (previous.speed != clip.speed || previous.curve != clip.curve)) {
                player.setPlaybackSpeed(clip.speedAt(player.currentPosition))
            }
        }
        val ids = next.audio.map { it.id }.toSet()
        audio.keys.filter { it !in ids }.forEach { audio.remove(it)?.second?.release() }
        syncAudio()
    }

    private fun load(index: Int) {
        val clip = project.clips.getOrNull(index) ?: return
        loaded = clip
        if (clip.isImage) {
            player.clearMediaItems()
            return
        }
        val clipping = ExoMediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(clip.inMs)
            .setEndPositionMs(clip.outMs)
            .build()
        val item = ExoMediaItem.Builder().setUri(Uri.parse(clip.uri)).setClippingConfiguration(clipping).build()
        val offset = clip.sourceOffsetAt(positionMs - project.clipStart(index))
        player.setMediaItem(item, offset)
        player.volume = clip.volume.coerceIn(0f, 1f)
        player.setPlaybackSpeed(clip.speedAt(offset))
        player.prepare()
        player.playWhenReady = playing
    }

    fun seek(timeMs: Long) {
        val total = project.durationMs
        positionMs = timeMs.coerceIn(0L, (total - 1).coerceAtLeast(0L))
        val index = project.clipIndexAt(positionMs)
        val clip = project.clips.getOrNull(index) ?: return
        if (loaded?.id != clip.id) {
            load(index)
        } else if (!clip.isImage) {
            val offset = clip.sourceOffsetAt(positionMs - project.clipStart(index))
            player.seekTo(offset)
            player.setPlaybackSpeed(clip.speedAt(offset))
        }
        syncAudio()
    }

    fun toggle() = if (playing) pause() else play()

    fun play() {
        if (project.clips.isEmpty()) return
        if (positionMs >= project.durationMs - 80) seek(0L)
        playing = true
        lastTick = SystemClock.elapsedRealtime()
        player.playWhenReady = true
        syncAudio()
    }

    fun pause() {
        playing = false
        player.playWhenReady = false
        audio.values.forEach { it.second.pause() }
    }

    fun tick() {
        if (!playing) return
        val now = SystemClock.elapsedRealtime()
        val elapsed = now - lastTick
        lastTick = now
        val index = project.clipIndexAt(positionMs)
        val clip = project.clips.getOrNull(index) ?: return pause()
        val start = project.clipStart(index)
        var next = positionMs
        var finished = false
        if (clip.isImage) {
            next += elapsed
            finished = next >= start + clip.durationMs
        } else {
            val source = player.currentPosition
            if (player.playbackState == Player.STATE_ENDED) {
                finished = true
            } else if (player.playbackState == Player.STATE_READY) {
                next = start + clip.outputOffsetAt(source)
                val rate = clip.speedAt(source)
                if (abs(player.playbackParameters.speed - rate) > 0.01f) player.setPlaybackSpeed(rate)
                finished = next >= start + clip.durationMs - 30
                val fade = fadeGain(positionMs - start, clip.durationMs, clip.fadeInMs, clip.fadeOutMs)
                player.volume = (clip.volume * fade).coerceIn(0f, 1f)
            }
        }
        if (finished) {
            if (index >= project.clips.lastIndex) {
                positionMs = (project.durationMs - 1).coerceAtLeast(0L)
                pause()
                return
            }
            positionMs = start + clip.durationMs
            load(index + 1)
        } else {
            positionMs = next.coerceIn(start, start + clip.durationMs - 1)
        }
        syncAudio()
    }

    fun suspendCodecs() {
        pause()
        player.stop()
        audio.values.forEach { it.second.release() }
        audio.clear()
    }

    fun resumeCodecs() {
        player.prepare()
        syncAudio()
    }

    private fun syncAudio() {
        val near = project.audio.filter { positionMs >= it.startMs - 4000 && positionMs < it.endMs + 1000 }
        val wantedIds = near.map { it.id }.toSet()
        audio.keys.filter { it !in wantedIds }.forEach { audio.remove(it)?.second?.release() }
        near.forEach { item ->
            val existing = audio[item.id]
            val track = if (existing != null && existing.first == item.uri) existing.second else {
                existing?.second?.release()
                val created = ExoPlayer.Builder(context).build()
                created.setMediaItem(ExoMediaItem.fromUri(Uri.parse(item.uri)))
                created.prepare()
                audio[item.id] = item.uri to created
                created
            }
            val inside = positionMs >= item.startMs && positionMs < item.endMs
            if (playing && inside) {
                val wanted = item.inMs + positionMs - item.startMs
                if (!track.playWhenReady || abs(track.currentPosition - wanted) > 350) track.seekTo(wanted)
                track.setPlaybackSpeed(1f)
                track.volume = (item.volume * fadeGain(positionMs - item.startMs, item.durationMs, item.fadeInMs, item.fadeOutMs))
                    .coerceIn(0f, 1f)
                track.playWhenReady = true
            } else if (track.playWhenReady) {
                track.pause()
            }
        }
    }

    fun release() {
        player.release()
        audio.values.forEach { it.second.release() }
        audio.clear()
    }
}
