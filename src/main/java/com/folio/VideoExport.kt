package com.folio

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.audio.SpeedChangingAudioProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

internal data class ExportSettings(
    val shortSide: Int = 1080,
    val fps: Int = 30,
    val mbps: Int = 12,
    val hevc: Boolean = false,
    val gif: Boolean = false
)

internal object VideoExporter {
    suspend fun export(context: Context, source: VideoProject, settings: ExportSettings, onProgress: (Float) -> Unit): Uri {
        require(source.clips.isNotEmpty()) { "Add a clip first" }
        val gif = settings.gif
        val (width, height) = source.canvasSize(if (gif) 360 else settings.shortSide)
        val fps = if (gif) 12 else settings.fps
        val stamp = System.currentTimeMillis()
        val output = File(context.cacheDir, "folio_export_$stamp.mp4")
        val temporary = mutableListOf(output)
        try {
            val previous = HashMap<Long, Bitmap>()
            val project = withContext(Dispatchers.IO) {
                source.clips.indices.forEach { index ->
                    VideoFrames.previousFrame(context, source, index, width, height)?.let { previous[source.clips[index].id] = it }
                }
                source.copy(clips = source.clips.map { clip ->
                    if (!clip.isImage) return@map clip
                    val bitmap = VideoFrames.image(context, clip.uri, min(2160, maxOf(width, height)))
                        ?: error("Could not read a photo in this project")
                    val still = File(context.cacheDir, "folio_still_${stamp}_${clip.id}.jpg")
                    FileOutputStream(still).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
                    temporary += still
                    clip.copy(uri = Uri.fromFile(still).toString(), width = bitmap.width, height = bitmap.height)
                })
            }
            render(context, project, previous, width, height, fps, settings, output) { onProgress(if (gif) it * 0.7f else it) }
            return withContext(Dispatchers.IO) {
                if (gif) {
                    val file = File(context.cacheDir, "folio_export_$stamp.gif")
                    temporary += file
                    writeGif(output, file, source.durationMs) { onProgress(0.7f + it * 0.3f) }
                    publish(context, file, "Folio_$stamp.gif", "image/gif")
                } else {
                    publish(context, output, "Folio_$stamp.mp4", "video/mp4")
                }
            }
        } finally {
            temporary.forEach { it.delete() }
        }
    }

    private suspend fun render(
        context: Context,
        project: VideoProject,
        previous: Map<Long, Bitmap>,
        width: Int,
        height: Int,
        fps: Int,
        settings: ExportSettings,
        output: File,
        onProgress: (Float) -> Unit
    ) = withContext(Dispatchers.Main) {
        val composition = compose(context, project, previous, width, height, fps)
        suspendCancellableCoroutine { continuation ->
            val handler = Handler(Looper.getMainLooper())
            val bitrate = settings.mbps * 1_000_000
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(if (settings.hevc && !settings.gif) MimeTypes.VIDEO_H265 else MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setEncoderFactory(
                    DefaultEncoderFactory.Builder(context)
                        .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(bitrate).build())
                        .build()
                )
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (continuation.isActive) continuation.resume(Unit)
                    }

                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        if (continuation.isActive) continuation.resumeWithException(exportException)
                    }
                })
                .build()
            transformer.start(composition, output.absolutePath)
            val holder = ProgressHolder()
            val poll = object : Runnable {
                override fun run() {
                    if (!continuation.isActive) return
                    if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress / 100f)
                    handler.postDelayed(this, 250)
                }
            }
            handler.post(poll)
            continuation.invokeOnCancellation { handler.post { transformer.cancel() } }
        }
    }

    private fun compose(
        context: Context,
        project: VideoProject,
        previous: Map<Long, Bitmap>,
        width: Int,
        height: Int,
        fps: Int
    ): Composition {
        var start = 0L
        val painter = OverlayPainter(context, 1000L / fps)
        val clips = project.clips.map { clip ->
            val media = ExoMediaItem.Builder().setUri(Uri.parse(clip.uri))
            if (clip.isImage) {
                media.setImageDurationMs(clip.durationMs)
            } else {
                media.setClippingConfiguration(
                    ExoMediaItem.ClippingConfiguration.Builder().setStartPositionMs(clip.inMs).setEndPositionMs(clip.outMs).build()
                )
            }
            val item = EditedMediaItem.Builder(media.build())
            if (clip.isImage) item.setFrameRate(fps)
            val audible = !clip.isImage && clip.hasAudio && clip.volume > 0f
            if (!audible) item.setRemoveAudio(true)
            val processors = mutableListOf<AudioProcessor>()
            val effects = mutableListOf<Effect>()
            val segments = clip.segments()
            val retimed = segments.size > 1 || segments.first().second != 1f
            if (retimed) {
                val provider = ClipSpeed(segments)
                if (audible) processors += SpeedChangingAudioProcessor(provider)
                effects += SpeedChangeEffect(provider)
            }
            if (audible) processors += normalise(GainProcessor(clip.volume, clip.fadeInMs, clip.fadeOutMs, clip.durationMs))
            effects += FrameDropEffect.createDefaultFrameDropEffect(fps.toFloat())
            effects += CompositorEffect(RenderJob(clip, project, start, previous[clip.id], width, height, painter))
            item.setEffects(Effects(processors, effects))
            start += clip.durationMs
            item.build()
        }
        val sequences = mutableListOf(EditedMediaItemSequence.Builder(clips).build())
        val total = project.durationMs
        project.audio.filter { it.startMs < total && it.volume > 0f }.forEach { track ->
            val length = min(track.durationMs, total - track.startMs)
            if (length < MIN_CLIP_MS) return@forEach
            val media = ExoMediaItem.Builder()
                .setUri(Uri.parse(track.uri))
                .setClippingConfiguration(
                    ExoMediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(track.inMs)
                        .setEndPositionMs(track.inMs + length)
                        .build()
                )
                .build()
            val processors = voice(track.voice) + normalise(GainProcessor(track.volume, track.fadeInMs, track.fadeOutMs, length))
            val item = EditedMediaItem.Builder(media).setRemoveVideo(true).setEffects(Effects(processors, emptyList())).build()
            val sequence = EditedMediaItemSequence.Builder()
            if (track.startMs > 0) sequence.addGap(track.startMs * 1000)
            sequences += sequence.addItem(item).build()
        }
        return Composition.Builder(sequences)
            .experimentalSetForceAudioTrack(true)
            .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
            .build()
    }

    private fun normalise(gain: AudioProcessor): List<AudioProcessor> {
        val mixer = ChannelMixingAudioProcessor()
        mixer.putChannelMixingMatrix(ChannelMixingMatrix.create(1, 2))
        mixer.putChannelMixingMatrix(ChannelMixingMatrix.create(2, 2))
        val resampler = SonicAudioProcessor()
        resampler.setOutputSampleRateHz(44100)
        return listOf(gain, mixer, resampler)
    }

    private fun voice(effect: VoiceEffect): List<AudioProcessor> = when (effect) {
        VoiceEffect.NONE -> emptyList()
        VoiceEffect.ROBOT, VoiceEffect.ECHO -> listOf(VoiceProcessor(effect))
        else -> listOf(SonicAudioProcessor().apply { setPitch(effect.pitch) })
    }

    private fun writeGif(video: File, gif: File, durationMs: Long, onProgress: (Float) -> Unit) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(video.absolutePath)
            val step = 100L
            val count = (min(durationMs, 20_000L) / step).toInt().coerceAtLeast(1)
            FileOutputStream(gif).buffered().use { out ->
                var encoder: GifEncoder? = null
                var w = 0
                var h = 0
                for (i in 0 until count) {
                    val frame = retriever.getFrameAtTime(i * step * 1000, MediaMetadataRetriever.OPTION_CLOSEST) ?: continue
                    if (encoder == null) {
                        w = frame.width
                        h = frame.height
                        encoder = GifEncoder(out, w, h)
                    }
                    val scaled = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    Canvas(scaled).apply {
                        drawColor(Color.BLACK)
                        drawBitmap(frame, 0f, 0f, null)
                    }
                    val pixels = IntArray(w * h)
                    scaled.getPixels(pixels, 0, w, 0, 0, w, h)
                    encoder.addFrame(pixels, step.toInt())
                    scaled.recycle()
                    frame.recycle()
                    onProgress((i + 1f) / count)
                }
                checkNotNull(encoder) { "No frames to write" }.finish()
            }
        } finally {
            retriever.release()
        }
    }

    fun publish(context: Context, file: File, name: String, mime: String): Uri {
        val video = mime.startsWith("video/")
        val collection = if (video) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                (if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES) + "/Folio"
            )
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(collection, values) ?: error("Could not create the file")
        try {
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } ?: error("Could not write the file")
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (error: Exception) {
            resolver.delete(uri, null, null)
            throw error
        }
        return uri
    }
}

private class ClipSpeed(segments: List<Pair<Long, Float>>) : SpeedProvider {
    private val rates = segments.map { it.second }
    private val starts = segments.runningFold(0L) { total, segment -> total + segment.first * 1000 }.dropLast(1)

    override fun getSpeed(timeUs: Long): Float = rates[starts.indexOfLast { it <= timeUs }.coerceAtLeast(0)]

    override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = starts.firstOrNull { it > timeUs } ?: C.TIME_UNSET
}

internal class RenderJob(
    val clip: VideoClip,
    val project: VideoProject,
    val startMs: Long,
    val previous: Bitmap?,
    val width: Int,
    val height: Int,
    val painter: OverlayPainter
)

private class CompositorEffect(private val job: RenderJob) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = CompositorProgram(job)
}

private class CompositorProgram(private val job: RenderJob) : BaseGlShaderProgram(false, 1) {
    private var compositor: FrameCompositor? = null
    private var previousTexture = 0
    private var overlayTexture = 0
    private var overlay: Bitmap? = null
    private var firstUs = C.TIME_UNSET
    private var inputWidth = 1
    private var inputHeight = 1

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        this.inputWidth = inputWidth
        this.inputHeight = inputHeight
        return Size(job.width, job.height)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        if (firstUs == C.TIME_UNSET) firstUs = presentationTimeUs
        val local = (presentationTimeUs - firstUs) / 1000
        val renderer = compositor ?: FrameCompositor(false).also { created ->
            compositor = created
            job.previous?.let {
                previousTexture = FrameCompositor.newTexture()
                FrameCompositor.upload(previousTexture, it)
            }
        }
        val time = job.startMs + local
        var top = 0
        if (job.project.overlays.any { it.visibleAt(time) }) {
            val bitmap = overlay ?: Bitmap.createBitmap(job.width, job.height, Bitmap.Config.ARGB_8888).also { overlay = it }
            bitmap.eraseColor(Color.TRANSPARENT)
            job.painter.draw(Canvas(bitmap), job.width, job.height, job.project.overlays, time)
            if (overlayTexture == 0) overlayTexture = FrameCompositor.newTexture()
            FrameCompositor.upload(overlayTexture, bitmap)
            top = overlayTexture
        }
        renderer.draw(
            FrameInput(inputTexId, false, TexMatrix.identity, inputWidth, inputHeight),
            job.clip, job.project, local, job.width, job.height, previousTexture, top
        )
        GlUtil.checkGlError()
    }

    override fun release() {
        super.release()
        compositor?.release()
        compositor = null
        FrameCompositor.delete(previousTexture, overlayTexture)
        previousTexture = 0
        overlayTexture = 0
    }
}

private class GainProcessor(
    private val volume: Float,
    private val fadeInMs: Long,
    private val fadeOutMs: Long,
    private val lengthMs: Long
) : BaseAudioProcessor() {
    private var frames = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val output = replaceOutputBuffer(inputBuffer.remaining())
        val channels = inputAudioFormat.channelCount
        val rate = inputAudioFormat.sampleRate
        while (inputBuffer.remaining() >= channels * 2) {
            val gain = volume * fadeGain(frames * 1000 / rate, lengthMs, fadeInMs, fadeOutMs)
            repeat(channels) {
                val sample = (inputBuffer.short * gain).toInt().coerceIn(-32768, 32767)
                output.putShort(sample.toShort())
            }
            frames++
        }
        output.flip()
    }

    override fun onFlush() {
        frames = 0
    }
}

private class VoiceProcessor(private val effect: VoiceEffect) : BaseAudioProcessor() {
    private var line = ShortArray(0)
    private var cursor = 0
    private var frames = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val output = replaceOutputBuffer(inputBuffer.remaining()).order(ByteOrder.nativeOrder())
        val channels = inputAudioFormat.channelCount
        val rate = inputAudioFormat.sampleRate
        if (line.isEmpty()) line = ShortArray((rate * 0.22f).toInt() * channels)
        while (inputBuffer.remaining() >= channels * 2) {
            val carrier = sin(2.0 * PI * 55.0 * frames / rate).toFloat()
            repeat(channels) {
                val sample = inputBuffer.short.toFloat()
                val result = if (effect == VoiceEffect.ROBOT) {
                    sample * (0.35f + 0.9f * carrier)
                } else {
                    val delayed = line[cursor]
                    val mixed = sample + delayed * 0.45f
                    line[cursor] = mixed.toInt().coerceIn(-32768, 32767).toShort()
                    cursor = (cursor + 1) % line.size
                    mixed
                }
                output.putShort(result.toInt().coerceIn(-32768, 32767).toShort())
            }
            frames++
        }
        output.flip()
    }

    override fun onFlush() {
        frames = 0
        cursor = 0
        line.fill(0)
    }
}
