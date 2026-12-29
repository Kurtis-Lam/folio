package com.folio

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.ImageLoader
import coil.compose.AsyncImage
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class Panel {
    SPEED, VOLUME, FILTERS, ADJUST, EFFECTS, TRANSITION, ANIMATE, CANVAS, CROP, CHROMA, MASK, OPACITY,
    TEXT, STYLE, ANIMATION, STICKERS, AUDIO, SOUNDS, SPEECH, CAPTIONS, BEATS, VOICE, EXPORT, DONE
}

internal enum class Picking { CLIPS, OVERLAY, REPLACE, EXTRACT }

internal class VideoEditorState(val context: Context, initial: VideoProject, private val scope: CoroutineScope) {
    private val history = History(initial)
    var project by mutableStateOf(initial)
        private set
    var selected by mutableStateOf<Long?>(null)
    var panel by mutableStateOf<Panel?>(null)
    var picking by mutableStateOf<Picking?>(null)
    var busy by mutableStateOf<String?>(null)
        private set
    var progress by mutableStateOf<Float?>(null)
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set
    var exported by mutableStateOf<Uri?>(null)
    var recording by mutableStateOf(false)
        private set
    val thumbnails = mutableStateMapOf<String, List<ImageBitmap>>()
    val waveforms = mutableStateMapOf<String, AudioAnalysis>()
    val player = TimelinePlayer(context)
    private val recorder = VoiceRecorder(context)
    private var recordStartMs = 0L
    private var job: Job? = null

    init {
        player.update(initial)
    }

    val time get() = player.positionMs
    val selectedClip get() = project.clips.firstOrNull { it.id == selected }
    val selectedOverlay get() = project.overlays.firstOrNull { it.id == selected }
    val selectedTrack get() = project.audio.firstOrNull { it.id == selected }
    val currentClip get() = selectedClip ?: project.clips.getOrNull(project.clipIndexAt(time))

    fun thumbKey(clip: VideoClip) = clip.uri

    private fun publish(next: VideoProject) {
        project = next
        canUndo = history.canUndo
        canRedo = history.canRedo
        player.update(next)
        val id = selected
        if (id != null && next.clips.none { it.id == id } && next.overlays.none { it.id == id } && next.audio.none { it.id == id }) {
            selected = null
            panel = null
        }
    }

    fun apply(next: VideoProject, key: String? = null) = publish(history.push(next, key))

    fun open(draft: VideoProject) {
        history.commit()
        publish(history.push(draft))
        player.seek(0)
    }

    fun commit() = history.commit()

    fun undo() = publish(history.undo())

    fun redo() = publish(history.redo())

    fun editClip(key: String? = null, change: (VideoClip) -> VideoClip) {
        val target = currentClip ?: return
        apply(project.update(target.id, change), key?.let { "$it${target.id}" })
    }

    fun editOverlay(key: String? = null, change: (OverlayItem) -> OverlayItem) {
        val target = selectedOverlay ?: return
        apply(project.updateOverlay(target.id, change), key?.let { "$it${target.id}" })
    }

    fun editTrack(key: String? = null, change: (AudioItem) -> AudioItem) {
        val target = selectedTrack ?: return
        apply(project.updateAudio(target.id, change), key?.let { "$it${target.id}" })
    }

    fun notify(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    fun task(label: String, block: suspend () -> Unit) {
        if (busy != null) return
        player.pause()
        busy = label
        progress = null
        job = scope.launch {
            try {
                block()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                notify(error.message ?: "Something went wrong")
            } catch (error: OutOfMemoryError) {
                notify("Not enough memory for this file")
            } finally {
                busy = null
                progress = null
            }
        }
    }

    fun cancelTask() {
        job?.cancel()
    }

    private suspend fun readClip(uri: String, isImage: Boolean): VideoClip? = withContext(Dispatchers.IO) {
        VideoFrames.probe(context, uri, isImage)?.let { probe ->
            VideoClip(
                id = 0, uri = uri, isImage = isImage, sourceMs = probe.durationMs,
                width = probe.width, height = probe.height, hasAudio = probe.hasAudio
            )
        }
    }

    fun pick(items: List<MediaItem>) {
        val mode = picking ?: return
        picking = null
        if (items.isEmpty()) return
        when (mode) {
            Picking.CLIPS -> addClips(items)
            Picking.OVERLAY -> items.forEach { addPicture(it) }
            Picking.REPLACE -> replaceClip(items.first())
            Picking.EXTRACT -> extractFrom(items.first())
        }
    }

    fun addClips(items: List<MediaItem>) = task("Adding media") {
        val loaded = items.mapNotNull { readClip(it.uri.toString(), !it.isVideo) }
        if (loaded.size < items.size) notify("Some files could not be read")
        if (loaded.isEmpty()) return@task
        var id = project.nextId()
        val added = loaded.map { it.copy(id = id++) }
        apply(project.copy(clips = project.clips + added))
        player.seek(project.clipStart(project.clips.size - added.size))
    }

    private fun replaceClip(item: MediaItem) {
        val target = currentClip ?: return
        task("Replacing clip") {
            val next = readClip(item.uri.toString(), !item.isVideo) ?: error("Could not read this file")
            val length = min(target.trimmedMs, if (next.isImage) target.trimmedMs else next.sourceMs)
            apply(project.update(target.id) {
                it.copy(
                    uri = next.uri, isImage = next.isImage, sourceMs = if (next.isImage) length else next.sourceMs,
                    width = next.width, height = next.height, inMs = 0, outMs = length, hasAudio = next.hasAudio, reversed = false
                )
            })
        }
    }

    private fun insertOverlay(build: (Long, Long, Long) -> OverlayItem) {
        val total = project.durationMs
        if (total <= 0) {
            notify("Add a clip first")
            return
        }
        val start = time.coerceAtMost((total - 500).coerceAtLeast(0))
        val item = build(project.nextId(), start, min(start + 3000, total).coerceAtLeast(start + 500))
        apply(project.copy(overlays = project.overlays + item))
        selected = item.id
    }

    private fun addPicture(item: MediaItem) = insertOverlay { id, start, end ->
        OverlayItem(
            id = id,
            kind = if (item.isVideo) OverlayKind.VIDEO else OverlayKind.IMAGE,
            startMs = start,
            endMs = if (item.isVideo && item.durationMs > 0) min(start + item.durationMs, project.durationMs).coerceAtLeast(start + 500) else end,
            uri = item.uri.toString(),
            sourceMs = if (item.isVideo) item.durationMs else 0,
            size = 0.5f, x = 0.7f, y = 0.3f
        )
    }

    fun addText(text: String) = insertOverlay { id, start, end ->
        OverlayItem(id = id, kind = OverlayKind.TEXT, startMs = start, endMs = end, text = text, outline = true)
    }

    fun addSticker(emoji: String) = insertOverlay { id, start, end ->
        OverlayItem(id = id, kind = OverlayKind.STICKER, startMs = start, endMs = end, text = emoji, size = 0.2f, shadow = false)
    }

    fun addShape(shape: OverlayShape) = insertOverlay { id, start, end ->
        OverlayItem(id = id, kind = OverlayKind.SHAPE, startMs = start, endMs = end, shape = shape, size = 0.3f, color = 0xFFFFD400.toInt())
    }

    fun addCaption(text: String) = insertOverlay { id, start, end -> caption(id, start, end, text) }

    private fun caption(id: Long, start: Long, end: Long, text: String) = OverlayItem(
        id = id, kind = OverlayKind.TEXT, startMs = start, endMs = end, text = text, size = 0.055f, y = 0.86f,
        backgroundColor = 0x99000000.toInt(), shadow = false, isCaption = true
    )

    fun importCaptions(uri: Uri) = task("Reading captions") {
        val lines = withContext(Dispatchers.IO) {
            val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            parseSrt(text.removePrefix("\uFEFF"))
        }
        if (lines.isEmpty()) error("No captions found in that file")
        var id = project.nextId()
        apply(project.copy(overlays = project.overlays + lines.map { (start, end, text) -> caption(id++, start, end, text) }))
        notify("Added ${lines.size} captions")
    }

    private suspend fun addSound(uri: String, label: String, kind: AudioKind, startMs: Long) {
        val length = withContext(Dispatchers.IO) { VideoFrames.audioDurationMs(context, uri) }
        if (length <= 0) error("Could not read this audio")
        val item = AudioItem(id = project.nextId(), uri = uri, label = label, kind = kind, startMs = startMs, sourceMs = length)
        apply(project.copy(audio = project.audio + item))
        selected = item.id
    }

    fun addMusic(uri: Uri, label: String) {
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        task("Adding audio") { addSound(uri.toString(), label, AudioKind.MUSIC, time) }
    }

    fun addEffectSound(effect: SoundFx) = task("Adding sound") {
        val file = VideoTools.soundFx(context, effect)
        addSound(Uri.fromFile(file).toString(), effect.label, AudioKind.SFX, time)
    }

    fun speak(text: String) = task("Creating speech") {
        val file = VideoTools.speech(context, text) ?: error("No text-to-speech engine is available")
        addSound(Uri.fromFile(file).toString(), text.take(24), AudioKind.SPEECH, time)
    }

    fun toggleRecording() {
        if (recording) {
            recording = false
            player.pause()
            val file = recorder.stop()
            if (file == null) notify("Nothing was recorded")
            else task("Adding voiceover") { addSound(Uri.fromFile(file).toString(), "Voiceover", AudioKind.VOICE, recordStartMs) }
        } else {
            recordStartMs = time
            if (recorder.start()) {
                recording = true
                player.play()
            } else {
                notify("Could not start recording")
            }
        }
    }

    fun extractAudio() {
        val clip = currentClip ?: return
        if (clip.isImage || !clip.hasAudio) {
            notify("This clip has no audio")
            return
        }
        val start = project.clipStart(project.clips.indexOfFirst { it.id == clip.id })
        task("Extracting audio") {
            val file = VideoTools.extractAudio(context, clip.uri, clip.inMs, clip.outMs) ?: error("This audio format cannot be extracted")
            addSound(Uri.fromFile(file).toString(), "Clip audio", AudioKind.EXTRACTED, start)
            apply(project.update(clip.id) { it.copy(volume = 0f) })
        }
    }

    private fun extractFrom(item: MediaItem) = task("Extracting audio") {
        val file = VideoTools.extractAudio(context, item.uri.toString(), 0, item.durationMs.coerceAtLeast(1))
            ?: error("No usable audio in that video")
        addSound(Uri.fromFile(file).toString(), item.name.substringBeforeLast('.'), AudioKind.EXTRACTED, time)
    }

    fun freeze() {
        val clip = currentClip ?: return
        if (clip.isImage) {
            notify("This is already a still")
            return
        }
        val index = project.clips.indexOfFirst { it.id == clip.id }
        val local = (time - project.clipStart(index)).coerceIn(0, clip.durationMs - 1)
        task("Freezing frame") {
            val source = clip.inMs + clip.sourceOffsetAt(local)
            val (file, bitmap) = VideoTools.freezeFrame(context, clip.uri, source) ?: error("Could not read that frame")
            val base = project.splitAt(project.clipStart(index) + local, project.nextId())
            val split = base.clips.size > project.clips.size
            val still = VideoClip(
                id = base.nextId(), uri = Uri.fromFile(file).toString(), isImage = true, sourceMs = 2000,
                width = bitmap.width, height = bitmap.height, frame = clip.frame, color = clip.color, look = clip.look,
                lookStrength = clip.lookStrength
            )
            val at = if (split || local > clip.durationMs / 2) index + 1 else index
            apply(base.copy(clips = base.clips.toMutableList().apply { add(at, still) }))
        }
    }

    fun reverse() {
        val clip = currentClip ?: return
        if (clip.isImage) {
            notify("Photos cannot be reversed")
            return
        }
        task("Reversing clip") {
            val file = VideoTools.reverse(context, clip.uri, clip.inMs, clip.outMs) { progress = it }
            val next = readClip(Uri.fromFile(file).toString(), false) ?: error("Could not reverse this clip")
            apply(project.update(clip.id) {
                it.copy(uri = next.uri, sourceMs = next.sourceMs, inMs = 0, outMs = next.sourceMs, hasAudio = false, reversed = !it.reversed)
            })
        }
    }

    fun findBeats(track: AudioItem) = task("Finding beats") {
        val analysis = waveforms[track.uri] ?: VideoTools.analyse(context, track.uri) ?: error("Could not analyse this audio")
        waveforms[track.uri] = analysis
        apply(project.updateAudio(track.id) { it.copy(beats = analysis.beats) })
        notify("${analysis.beats.size} beats marked")
    }

    fun export(settings: ExportSettings) = task("Exporting") {
        panel = null
        progress = 0f
        player.suspendCodecs()
        try {
            exported = VideoExporter.export(context, project, settings) { progress = it }
            panel = Panel.DONE
        } finally {
            player.resumeCodecs()
        }
    }

    fun saveCover() = task("Saving cover") {
        val index = project.clipIndexAt(time)
        val clip = project.clips.getOrNull(index) ?: error("Add a clip first")
        val at = time
        withContext(Dispatchers.IO) {
            val (width, height) = project.canvasSize(1080)
            val source = if (clip.isImage) VideoFrames.image(context, clip.uri, 2160)
            else VideoFrames.videoFrame(context, clip.uri, clip.inMs + clip.sourceOffsetAt(at - project.clipStart(index)), 2160)
            val cover = VideoFrames.placeStill(source ?: error("Could not read that frame"), clip, project, width, height)
            OverlayPainter(context).draw(AndroidCanvas(cover), width, height, project.overlays, at)
            val file = File(context.cacheDir, "folio_cover.jpg")
            FileOutputStream(file).use { cover.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            VideoExporter.publish(context, file, "Folio_cover_${System.currentTimeMillis()}.jpg", "image/jpeg")
            file.delete()
        }
        notify("Cover saved to Pictures/Folio")
    }

    fun release() {
        job?.cancel()
        recorder.stop()
        player.release()
    }
}

@Composable
internal fun VideoEditorScreen(
    seed: List<MediaItem>,
    library: List<MediaItem>,
    imageLoader: ImageLoader,
    onClose: () -> Unit,
    onExported: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember {
        val now = System.currentTimeMillis()
        val name = "Video " + SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(now))
        VideoEditorState(context, VideoProject(now, name), scope)
    }
    val drafts = remember { mutableStateListOf<VideoProject>() }
    val project = state.project

    LaunchedEffect(Unit) {
        if (seed.isNotEmpty()) state.addClips(seed)
        drafts.addAll(withContext(Dispatchers.IO) { VideoStorage.drafts(context) })
    }
    LaunchedEffect(project) {
        if (project.clips.isNotEmpty()) {
            delay(700)
            withContext(Dispatchers.IO) { VideoStorage.saveDraft(context, project.copy(updatedMs = System.currentTimeMillis())) }
        }
    }
    LaunchedEffect(project.clips.map { it.uri }.toSet()) {
        state.project.clips.forEach { clip ->
            val key = state.thumbKey(clip)
            if (key !in state.thumbnails) {
                state.thumbnails[key] = withContext(Dispatchers.IO) { VideoFrames.thumbnails(context, clip, 120) }.map { it.asImageBitmap() }
            }
        }
    }
    LaunchedEffect(project.audio.map { it.uri }.toSet()) {
        project.audio.forEach { track ->
            if (track.uri !in state.waveforms) {
                VideoTools.analyse(context, track.uri)?.let { state.waveforms[track.uri] = it }
            }
        }
    }
    LaunchedEffect(state.player.playing) {
        while (state.player.playing) {
            state.player.tick()
            delay(30)
        }
    }

    @Suppress("DEPRECATION")
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                if (state.recording) state.toggleRecording()
                state.player.pause()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    DisposableEffect(Unit) { onDispose { state.release() } }

    val view = LocalView.current
    DisposableEffect(state.busy != null || state.player.playing) {
        view.keepScreenOn = state.busy != null || state.player.playing
        onDispose { view.keepScreenOn = false }
    }

    fun close() {
        val current = state.project
        if (current.clips.isNotEmpty()) {
            VideoStorage.saveDraft(context, current.copy(updatedMs = System.currentTimeMillis()))
            Toast.makeText(context, "Saved to video drafts", Toast.LENGTH_SHORT).show()
        }
        onClose()
    }

    BackHandler {
        when {
            state.busy != null -> state.cancelTask()
            state.picking != null -> state.picking = null
            state.panel != null -> {
                state.panel = null
                state.commit()
            }
            state.selected != null -> state.selected = null
            else -> close()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { } }) {
        if (project.clips.isEmpty()) {
            StartPage(
                drafts = drafts,
                onClose = { close() },
                onNew = { state.picking = Picking.CLIPS },
                onOpen = { state.open(it) },
                onDelete = { draft ->
                    VideoStorage.deleteDraft(context, draft.id)
                    drafts.remove(draft)
                }
            )
        } else {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                TopBar(state, onClose = { close() })
                PreviewArea(state, Modifier.weight(1f).fillMaxWidth())
                Transport(state)
                VideoTimeline(state, Modifier.fillMaxWidth())
                VideoToolArea(state, imageLoader)
            }
        }

        state.picking?.let { mode ->
            MediaPickerPage(
                mode = mode,
                library = library,
                imageLoader = imageLoader,
                onCancel = { state.picking = null },
                onPicked = state::pick
            )
        }

        state.busy?.let { label ->
            Box(
                Modifier.fillMaxSize().background(Color(0xB3000000)).pointerInput(Unit) { detectTapGestures { } },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(240.dp).clip(RoundedCornerShape(20.dp)).background(FolioMenu).padding(22.dp)
                ) {
                    val progress = state.progress
                    if (progress == null) CircularProgressIndicator(color = FolioBlue)
                    else LinearProgressIndicator(progress = { progress }, color = FolioBlue, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(14.dp))
                    Text(if (progress == null) label else "$label ${(progress * 100).roundToInt()}%", color = FolioText, fontSize = 15.sp)
                    Spacer(Modifier.height(10.dp))
                    Text("Cancel", color = FolioBlue, modifier = Modifier.clickable { state.cancelTask() }.padding(8.dp))
                }
            }
        }
    }

    LaunchedEffect(state.exported) { if (state.exported != null) onExported() }
}

@Composable
private fun TopBar(state: VideoEditorState, onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BarIcon(Icons.Rounded.Close, "Close", onClick = onClose)
        Text(
            state.project.name,
            color = FolioText,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 6.dp)
        )
        BarIcon(Icons.AutoMirrored.Rounded.Undo, "Undo", enabled = state.canUndo) { state.undo() }
        BarIcon(Icons.AutoMirrored.Rounded.Redo, "Redo", enabled = state.canRedo) { state.redo() }
        Text(
            "Export",
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .padding(start = 6.dp, end = 6.dp)
                .clip(CircleShape)
                .background(FolioBlue)
                .clickable {
                    state.player.pause()
                    state.panel = Panel.EXPORT
                }
                .padding(horizontal = 18.dp, vertical = 8.dp)
        )
    }
}

@Composable
internal fun BarIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, label, tint = if (enabled) FolioText else Color(0xFF555555), modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun PreviewArea(state: VideoEditorState, modifier: Modifier) {
    val context = LocalContext.current
    val project = state.project
    val time = state.time
    val painter = remember { OverlayPainter(context, 500L) }
    val index = project.clipIndexAt(time)
    val clip = project.clips.getOrNull(index)
    BoxWithConstraints(modifier.padding(horizontal = 8.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val ratio = project.canvasRatio().coerceIn(0.25f, 4f)
        val width = if (maxWidth / maxHeight > ratio) maxHeight * ratio else maxWidth
        val height = width / ratio
        val pixelWidth = with(density) { width.roundToPx() }.coerceAtLeast(2)
        val pixelHeight = with(density) { height.roundToPx() }.coerceAtLeast(2)
        val still by produceState<Bitmap?>(null, clip?.uri, clip?.isImage) {
            value = if (clip != null && clip.isImage) {
                withContext(Dispatchers.IO) { VideoFrames.image(context, clip.uri, 1600) }
            } else null
        }
        val previous by produceState<Bitmap?>(
            null, clip?.id, clip?.transition, project.clips.getOrNull(index - 1), pixelWidth, pixelHeight
        ) {
            value = if (clip != null && index > 0 && clip.transition != VideoTransition.NONE) {
                withContext(Dispatchers.IO) { VideoFrames.previousFrame(context, project, index, pixelWidth, pixelHeight) }
            } else null
        }
        Box(Modifier.size(width, height)) {
            AndroidView(
                factory = { VideoPreviewView(it) { surface -> state.player.attach(surface) } },
                update = { glView ->
                    glView.show(clip?.let { PreviewScene(project, it, time - project.clipStart(index), still, previous) })
                },
                onRelease = { it.releaseSurface() },
                modifier = Modifier.fillMaxSize()
            )
            val latest by rememberUpdatedState(project)
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { tap ->
                            val hit = latest.overlays.lastOrNull {
                                it.visibleAt(state.time) && painter.bounds(it, size.width, size.height).contains(tap.x, tap.y)
                            }
                            if (hit != null) {
                                state.selected = hit.id
                            } else if (state.selected != null) {
                                state.selected = null
                                state.panel = null
                            } else {
                                state.player.toggle()
                            }
                        }
                    }
                    .pointerInput(state.selected) {
                        detectTransformGestures { _, pan, zoom, turn ->
                            val dx = pan.x / size.width
                            val dy = pan.y / size.height
                            val overlay = state.selectedOverlay
                            if (overlay != null) {
                                state.editOverlay("drag") {
                                    it.copy(
                                        x = (it.x + dx).coerceIn(0f, 1f),
                                        y = (it.y + dy).coerceIn(0f, 1f),
                                        size = (it.size * zoom).coerceIn(0.02f, 1.5f),
                                        rotation = it.rotation + turn
                                    )
                                }
                            } else if (state.selectedClip != null) {
                                state.editClip("pan") {
                                    it.copy(
                                        frame = it.frame.copy(
                                            offsetX = (it.frame.offsetX + dx).coerceIn(-1f, 1f),
                                            offsetY = (it.frame.offsetY + dy).coerceIn(-1f, 1f),
                                            zoom = (it.frame.zoom * zoom).coerceIn(0.2f, 6f)
                                        )
                                    )
                                }
                            }
                        }
                    }
            ) {
                val w = size.width.toInt()
                val h = size.height.toInt()
                drawIntoCanvas { painter.draw(it.nativeCanvas, w, h, project.overlays, time) }
                val selected = state.selectedOverlay
                if (selected != null && selected.visibleAt(time)) {
                    val box = painter.bounds(selected, w, h)
                    rotate(selected.rotation, Offset(box.centerX(), box.centerY())) {
                        drawRect(
                            Color.White,
                            topLeft = Offset(box.left - 6f, box.top - 6f),
                            size = Size(box.width() + 12f, box.height() + 12f),
                            style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)))
                        )
                    }
                }
                if (state.selectedClip != null) drawRect(FolioBlue, style = Stroke(3f))
            }
        }
    }
}

@Composable
private fun Transport(state: VideoEditorState) {
    Row(
        Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            formatTimecode(state.time, true) + " / " + formatTimecode(state.project.durationMs, true),
            color = FolioSubtle,
            fontSize = 12.sp,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        BarIcon(if (state.player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play or pause") { state.player.toggle() }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
            Text(
                state.project.aspect.label,
                color = FolioText,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .border(1.dp, Color(0xFF444444), CircleShape)
                    .clickable { state.panel = Panel.CANVAS }
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun StartPage(
    drafts: List<VideoProject>,
    onClose: () -> Unit,
    onNew: () -> Unit,
    onOpen: (VideoProject) -> Unit,
    onDelete: (VideoProject) -> Unit
) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            BarIcon(Icons.Rounded.Close, "Close", onClick = onClose)
            Text("Video editor", color = FolioText, fontSize = 20.sp, modifier = Modifier.padding(start = 8.dp))
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(FolioBlue)
                    .clickable(onClick = onNew)
                    .padding(vertical = 28.dp)
            ) {
                Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(34.dp))
                Spacer(Modifier.height(6.dp))
                Text("New project", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text("Pick videos and photos", color = Color(0xD9FFFFFF), fontSize = 13.sp)
            }
            Spacer(Modifier.height(22.dp))
            Text("Drafts", color = FolioText, fontSize = 16.sp)
            Spacer(Modifier.height(8.dp))
            if (drafts.isEmpty()) Text("Your unfinished videos show up here.", color = FolioSubtle, fontSize = 13.sp)
            drafts.forEach { draft ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(FolioField)
                        .clickable { onOpen(draft) }
                        .padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp)
                ) {
                    Icon(Icons.Rounded.PlayCircle, null, tint = FolioSubtle)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(draft.name, color = FolioText, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${formatTimecode(draft.durationMs)} · ${draft.clips.size} clips",
                            color = FolioSubtle,
                            fontSize = 12.sp
                        )
                    }
                    BarIcon(Icons.Rounded.Delete, "Delete draft") { onDelete(draft) }
                }
            }
        }
    }
}

@Composable
private fun MediaPickerPage(
    mode: Picking,
    library: List<MediaItem>,
    imageLoader: ImageLoader,
    onCancel: () -> Unit,
    onPicked: (List<MediaItem>) -> Unit
) {
    val chosen = remember { mutableStateListOf<MediaItem>() }
    var videosOnly by remember { mutableStateOf(mode == Picking.EXTRACT) }
    val multiple = mode == Picking.CLIPS || mode == Picking.OVERLAY
    val shown = remember(library, videosOnly) { if (videosOnly) library.filter { it.isVideo } else library }
    Column(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { } }
            .statusBarsPadding().navigationBarsPadding()
    ) {
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            BarIcon(Icons.Rounded.Close, "Cancel", onClick = onCancel)
            Text(
                if (chosen.isEmpty()) "Choose media" else "${chosen.size} selected",
                color = FolioText,
                fontSize = 18.sp,
                modifier = Modifier.weight(1f).padding(start = 8.dp)
            )
            if (mode != Picking.EXTRACT) {
                Text(
                    if (videosOnly) "Videos" else "All",
                    color = FolioBlue,
                    modifier = Modifier.clickable { videosOnly = !videosOnly }.padding(10.dp)
                )
            }
            BarIcon(Icons.Rounded.Check, "Add", enabled = chosen.isNotEmpty()) { onPicked(chosen.toList()) }
        }
        if (shown.isEmpty()) {
            Text("No media found", color = FolioSubtle, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(40.dp))
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(92.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(shown, key = { it.id }) { item ->
                val order = chosen.indexOf(item)
                Box(
                    Modifier.size(width = 120.dp, height = 110.dp).clickable {
                        when {
                            !multiple -> onPicked(listOf(item))
                            order >= 0 -> chosen.removeAt(order)
                            else -> chosen.add(item)
                        }
                    }
                ) {
                    AsyncImage(
                        model = item.uri,
                        contentDescription = item.name,
                        imageLoader = imageLoader,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (item.isVideo) {
                        Text(
                            formatTimecode(item.durationMs),
                            color = Color.White,
                            fontSize = 11.sp,
                            modifier = Modifier.align(Alignment.BottomEnd).background(Color(0x99000000)).padding(horizontal = 4.dp)
                        )
                    }
                    if (order >= 0) {
                        Box(Modifier.fillMaxSize().border(3.dp, FolioBlue))
                        Text(
                            "${order + 1}",
                            color = Color.White,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).clip(CircleShape).background(FolioBlue)
                                .padding(top = 2.dp)
                        )
                    }
                }
            }
        }
    }
}
