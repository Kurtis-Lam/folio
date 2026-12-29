package com.folio

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

private val EMOJI = listOf(
    "😀", "😂", "🥰", "😍", "😎", "🤩", "🥳", "😭", "😡", "🤔", "😴", "🤯", "😱", "🙈", "👻", "💀",
    "👍", "👏", "🙌", "💪", "✌️", "👌", "🙏", "👀", "❤️", "🧡", "💛", "💚", "💙", "💜", "💔", "💯",
    "🔥", "✨", "⭐", "🌟", "⚡", "💥", "🎉", "🎊", "🎈", "🎁", "🎂", "🏆", "🎵", "🎶", "📸", "🎬",
    "🌈", "☀️", "🌙", "❄️", "🌸", "🌹", "🌴", "🌊", "🐶", "🐱", "🐼", "🦊", "🦄", "🐝", "🦋", "🍕",
    "🍔", "🍟", "🍜", "🍣", "🍩", "🍓", "☕", "🧋", "✈️", "🚗", "🏖️", "🏔️", "🗼", "➡️", "❓", "❗"
)

private fun displayName(context: Context, uri: Uri): String =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()?.substringBeforeLast('.') ?: "Music"

@Composable
private fun TextInput(value: String, hint: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(hint, color = FolioSubtle) },
        maxLines = 3,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = FolioText,
            unfocusedTextColor = FolioText,
            focusedBorderColor = FolioBlue,
            unfocusedBorderColor = Color(0xFF444444),
            cursorColor = FolioBlue
        ),
        modifier = modifier
    )
}

@Composable
internal fun TextPanel(state: VideoEditorState) {
    val overlay = state.selectedOverlay?.takeIf { it.kind == OverlayKind.TEXT || it.kind == OverlayKind.STICKER }
    var draft by rememberSaveable { mutableStateOf("") }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        TextInput(overlay?.text ?: draft, "Type something", Modifier.weight(1f)) { value ->
            if (overlay != null) state.editOverlay("text") { it.copy(text = value) } else draft = value
        }
        if (overlay == null) {
            Box(Modifier.padding(start = 8.dp)) {
                Chip("Add", true, draft.isNotBlank()) {
                    state.addText(draft.trim())
                    draft = ""
                    state.panel = Panel.STYLE
                }
            }
        }
    }
    if (overlay != null) {
        ChipRow {
            Chip("Style") { state.panel = Panel.STYLE }
            Chip("Animation") { state.panel = Panel.ANIMATION }
            Chip("New text") { state.selected = null }
        }
    }
}

@Composable
internal fun StylePanel(state: VideoEditorState) {
    val item = state.selectedOverlay ?: return
    val isText = item.kind == OverlayKind.TEXT
    fun change(key: String? = null, next: (OverlayItem) -> OverlayItem) = state.editOverlay(key, next)
    if (isText) {
        ChipRow {
            TextFont.entries.forEach { font -> Chip(font.label, item.font == font) { change { it.copy(font = font) } } }
        }
        ChipRow {
            Chip("Bold", item.bold) { change { it.copy(bold = !it.bold) } }
            Chip("Italic", item.italic) { change { it.copy(italic = !it.italic) } }
            Chip("Shadow", item.shadow) { change { it.copy(shadow = !it.shadow) } }
            Chip("Outline", item.outline) { change { it.copy(outline = !it.outline) } }
        }
    }
    if (isText || item.kind == OverlayKind.SHAPE) {
        ChipRow { SWATCHES.forEach { color -> Swatch(color, item.color == color) { change { it.copy(color = color) } } } }
    }
    if (isText && item.outline) {
        Text("Outline colour", color = FolioSubtle, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp))
        ChipRow { SWATCHES.forEach { color -> Swatch(color, item.outlineColor == color) { change { it.copy(outlineColor = color) } } } }
    }
    if (isText) {
        Text("Background", color = FolioSubtle, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp))
        ChipRow {
            listOf(0, 0x99000000.toInt(), 0xCCFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFFFD400.toInt(), 0xFFFF3B30.toInt(), 0xFF4D8DFF.toInt())
                .forEach { color -> Swatch(color, item.backgroundColor == color) { change { it.copy(backgroundColor = color) } } }
        }
    }
    LabeledSlider("Size", item.size, 0.02f..1.2f, percent(item.size), state) { value -> change("size") { it.copy(size = value) } }
    LabeledSlider("Rotate", item.rotation.coerceIn(-180f, 180f), -180f..180f, "${item.rotation.roundToInt()}°", state) { value ->
        change("rotation") { it.copy(rotation = value) }
    }
    LabeledSlider("Opacity", item.opacity, 0f..1f, percent(item.opacity) + "%", state) { value ->
        change("opacity") { it.copy(opacity = value) }
    }
}

@Composable
internal fun AnimationPanel(state: VideoEditorState) {
    val item = state.selectedOverlay ?: return
    fun play() {
        state.player.seek(item.startMs)
        state.player.play()
    }
    val anims = OverlayAnim.entries.filter { it != OverlayAnim.TYPE || item.kind == OverlayKind.TEXT }
    Text("In", color = FolioSubtle, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp))
    ChipRow {
        anims.forEach { anim ->
            Chip(anim.label, item.animIn == anim) {
                state.editOverlay { it.copy(animIn = anim) }
                play()
            }
        }
    }
    Text("Out", color = FolioSubtle, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp))
    ChipRow {
        anims.filter { it != OverlayAnim.TYPE }.forEach { anim ->
            Chip(anim.label, item.animOut == anim) { state.editOverlay { it.copy(animOut = anim) } }
        }
    }
    Text("Loop", color = FolioSubtle, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp))
    ChipRow {
        OverlayLoop.entries.forEach { loop ->
            Chip(loop.label, item.loop == loop) {
                state.editOverlay { it.copy(loop = loop) }
                play()
            }
        }
    }
}

@Composable
internal fun StickerPanel(state: VideoEditorState) {
    ChipRow { OverlayShape.entries.forEach { shape -> Chip(shape.label) { state.addShape(shape) } } }
    ChipRow { Chip("Photo sticker") { state.picking = Picking.OVERLAY } }
    EMOJI.chunked(16).forEach { row ->
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
            row.forEach { emoji ->
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).clickable { state.addSticker(emoji) },
                    contentAlignment = Alignment.Center
                ) { Text(emoji, fontSize = 26.sp) }
            }
        }
    }
}

@Composable
internal fun AudioPanel(state: VideoEditorState) {
    val context = LocalContext.current
    val music = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) state.addMusic(uri, displayName(context, uri))
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) state.toggleRecording() else state.notify("Microphone permission is needed to record")
    }
    ChipRow {
        Chip("Music") { music.launch(arrayOf("audio/*")) }
        Chip("Sound effects") { state.panel = Panel.SOUNDS }
        Chip(if (state.recording) "■ Stop" else "● Voiceover", state.recording) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (state.recording || granted) state.toggleRecording() else permission.launch(Manifest.permission.RECORD_AUDIO)
        }
        Chip("Text to speech") { state.panel = Panel.SPEECH }
        Chip("From video") { state.picking = Picking.EXTRACT }
    }
    Text(
        if (state.recording) "Recording… speak now, then tap Stop." else "New audio starts at the playhead.",
        color = FolioSubtle,
        fontSize = 12.sp,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
    )
}

@Composable
internal fun SoundPanel(state: VideoEditorState) {
    ChipRow { SoundFx.entries.take(5).forEach { effect -> Chip(effect.label) { state.addEffectSound(effect) } } }
    ChipRow { SoundFx.entries.drop(5).forEach { effect -> Chip(effect.label) { state.addEffectSound(effect) } } }
}

@Composable
internal fun SpeechPanel(state: VideoEditorState) {
    var text by rememberSaveable { mutableStateOf("") }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        TextInput(text, "Words to read aloud", Modifier.weight(1f)) { text = it }
        Box(Modifier.padding(start = 8.dp)) { Chip("Create", true, text.isNotBlank()) { state.speak(text.trim()) } }
    }
}

@Composable
internal fun CaptionPanel(state: VideoEditorState) {
    var text by rememberSaveable { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) state.importCaptions(uri)
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        TextInput(text, "Caption at the playhead", Modifier.weight(1f)) { text = it }
        Box(Modifier.padding(start = 8.dp)) {
            Chip("Add", true, text.isNotBlank()) {
                state.addCaption(text.trim())
                text = ""
            }
        }
    }
    val captions = state.project.overlays.count { it.isCaption }
    ChipRow {
        Chip("Import .srt") { picker.launch(arrayOf("*/*")) }
        Chip("Remove all ($captions)", enabled = captions > 0) {
            state.apply(state.project.copy(overlays = state.project.overlays.filterNot { it.isCaption }))
        }
    }
}

@Composable
internal fun BeatPanel(state: VideoEditorState) {
    val tracks = state.project.audio
    if (tracks.isEmpty()) {
        ChipRow { Chip("Add music first") { state.panel = Panel.AUDIO } }
        return
    }
    ChipRow {
        tracks.forEach { track ->
            Chip("Detect: ${track.label.take(18)}", track.beats.isNotEmpty()) { state.findBeats(track) }
        }
    }
    val beats = state.project.beatTimes()
    ChipRow {
        listOf(1 to "Cut every beat", 2 to "Every 2 beats", 4 to "Every 4 beats").forEach { (every, label) ->
            Chip(label, enabled = beats.isNotEmpty()) {
                state.apply(state.project.cutToBeats(every))
                state.commit()
                state.notify("Cuts moved onto the beat")
            }
        }
    }
    Text(
        "Beats appear as yellow dots on the audio track.",
        color = FolioSubtle,
        fontSize = 12.sp,
        modifier = Modifier.padding(horizontal = 14.dp)
    )
}

@Composable
internal fun VoicePanel(state: VideoEditorState) {
    val track = state.selectedTrack ?: return
    ChipRow {
        VoiceEffect.entries.forEach { voice -> Chip(voice.label, track.voice == voice) { state.editTrack { it.copy(voice = voice) } } }
    }
    Text("Voice changes are heard in the exported video.", color = FolioSubtle, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp))
}

@Composable
internal fun ExportPanel(state: VideoEditorState) {
    var shortSide by rememberSaveable { mutableStateOf(1080) }
    var fps by rememberSaveable { mutableStateOf(30) }
    var quality by rememberSaveable { mutableStateOf(1) }
    var hevc by rememberSaveable { mutableStateOf(false) }
    var gif by rememberSaveable { mutableStateOf(false) }
    val base = when {
        shortSide <= 480 -> 4
        shortSide <= 720 -> 8
        shortSide <= 1080 -> 14
        else -> 40
    }
    val mbps = (base * listOf(0.6f, 1f, 1.6f)[quality] * (if (fps > 30) 1.4f else 1f)).roundToInt().coerceAtLeast(2)
    ChipRow {
        Chip("Video (MP4)", !gif) { gif = false }
        Chip("GIF", gif) { gif = true }
    }
    if (!gif) {
        ChipRow { listOf(480, 720, 1080, 2160).forEach { size -> Chip(if (size == 2160) "4K" else "${size}p", shortSide == size) { shortSide = size } } }
        ChipRow { listOf(24, 30, 60).forEach { rate -> Chip("$rate fps", fps == rate) { fps = rate } } }
        ChipRow {
            listOf("Smaller", "Standard", "High").forEachIndexed { index, label -> Chip(label, quality == index) { quality = index } }
            Chip("HEVC", hevc) { hevc = !hevc }
        }
    }
    val estimate = state.project.durationMs / 1000f * mbps / 8f
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (gif) "GIF: first 20 seconds, small size, no sound" else "About ${estimate.roundToInt().coerceAtLeast(1)} MB · $mbps Mbps",
            color = FolioSubtle,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f)
        )
        Chip("Export", true) { state.export(ExportSettings(shortSide, fps, mbps, hevc, gif)) }
    }
}

@Composable
internal fun DonePanel(state: VideoEditorState) {
    val context = LocalContext.current
    val uri = state.exported ?: return
    Text("Your file is in your library (Folio folder).", color = FolioText, fontSize = 13.sp, modifier = Modifier.padding(14.dp))
    ChipRow {
        fun start(intent: Intent) = runCatching { context.startActivity(intent) }.onFailure { state.notify("No app can do that") }
        val type = context.contentResolver.getType(uri) ?: "video/mp4"
        Chip("Share", true) {
            val send = Intent(Intent.ACTION_SEND)
                .setType(type)
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            start(Intent.createChooser(send, "Share video"))
        }
        Chip("Play") {
            start(Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }
        Chip("Keep editing") {
            state.exported = null
            state.panel = null
        }
    }
}
