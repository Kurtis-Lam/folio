package com.folio

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FlipToFront
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoFilter
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

private class Tool(val label: String, val icon: ImageVector, val enabled: Boolean = true, val action: () -> Unit)

private val PANEL_TITLES = mapOf(
    Panel.SPEED to "Speed", Panel.VOLUME to "Volume & fade", Panel.FILTERS to "Filters", Panel.ADJUST to "Adjust",
    Panel.EFFECTS to "Effects", Panel.TRANSITION to "Transition", Panel.ANIMATE to "Zoom animation", Panel.CANVAS to "Canvas",
    Panel.CROP to "Crop & straighten", Panel.CHROMA to "Chroma key", Panel.MASK to "Mask", Panel.OPACITY to "Opacity",
    Panel.TEXT to "Text", Panel.STYLE to "Style", Panel.ANIMATION to "Animation", Panel.STICKERS to "Stickers",
    Panel.AUDIO to "Add audio", Panel.SOUNDS to "Sound effects", Panel.SPEECH to "Text to speech",
    Panel.CAPTIONS to "Captions", Panel.BEATS to "Beats", Panel.VOICE to "Voice changer", Panel.EXPORT to "Export",
    Panel.DONE to "Saved"
)

private val CLIP_PANELS = setOf(
    Panel.FILTERS, Panel.ADJUST, Panel.EFFECTS, Panel.TRANSITION, Panel.ANIMATE, Panel.OPACITY
)

@Composable
internal fun VideoToolArea(state: VideoEditorState, imageLoader: ImageLoader) {
    Box(Modifier.fillMaxWidth().background(Color(0xFF121212))) {
        val panel = state.panel
        if (panel == null) Toolbar(state) else PanelSheet(state, panel)
    }
}

@Composable
private fun Toolbar(state: VideoEditorState) {
    val clip = state.selectedClip
    val overlay = state.selectedOverlay
    val track = state.selectedTrack
    fun open(panel: Panel): () -> Unit = {
        state.player.pause()
        state.panel = panel
    }
    fun onCurrent(panel: Panel): () -> Unit = {
        state.currentClip?.let { state.selected = it.id }
        open(panel)()
    }
    fun split() {
        val next = state.project.splitAt(state.time, state.project.nextId())
        if (next.clips.size == state.project.clips.size) state.notify("Move the playhead inside a clip to split it")
        else state.apply(next)
    }
    fun splitItem() {
        val time = state.time
        val id = state.project.nextId()
        if (overlay != null && time > overlay.startMs + 200 && time < overlay.endMs - 200) {
            val project = state.project.updateOverlay(overlay.id) { it.copy(endMs = time) }
            state.apply(project.copy(overlays = project.overlays + overlay.copy(id = id, startMs = time)))
        } else if (track != null && time > track.startMs + 200 && time < track.endMs - 200) {
            val cut = track.inMs + (time - track.startMs)
            val project = state.project.updateAudio(track.id) { it.copy(outMs = cut, fadeOutMs = 0) }
            state.apply(project.copy(audio = project.audio + track.copy(id = id, startMs = time, inMs = cut, fadeInMs = 0)))
        } else {
            state.notify("Move the playhead inside the item to split it")
        }
    }
    fun remove() {
        val id = state.selected ?: return
        if (state.selectedClip != null && state.project.clips.size == 1) {
            state.notify("A video needs at least one clip")
            return
        }
        state.apply(state.project.delete(id))
    }
    fun copy() {
        val id = state.selected ?: return
        state.apply(state.project.duplicate(id, state.project.nextId()))
    }

    val tools = when {
        clip != null -> listOf(
            Tool("Split", Icons.Rounded.ContentCut) { split() },
            Tool("Speed", Icons.Rounded.Speed, !clip.isImage, open(Panel.SPEED)),
            Tool("Volume", Icons.AutoMirrored.Rounded.VolumeUp, clip.hasAudio && !clip.isImage, open(Panel.VOLUME)),
            Tool("Delete", Icons.Rounded.Delete) { remove() },
            Tool("Filters", Icons.Rounded.PhotoFilter, action = open(Panel.FILTERS)),
            Tool("Adjust", Icons.Rounded.Tune, action = open(Panel.ADJUST)),
            Tool("Effects", Icons.Rounded.AutoAwesome, action = open(Panel.EFFECTS)),
            Tool("Transition", Icons.Rounded.SwapHoriz, action = open(Panel.TRANSITION)),
            Tool("Zoom", Icons.Rounded.ZoomIn, action = open(Panel.ANIMATE)),
            Tool("Crop", Icons.Rounded.Crop, action = open(Panel.CROP)),
            Tool("Rotate", Icons.Rounded.RotateRight) {
                state.editClip { it.copy(frame = it.frame.copy(quarterTurns = (it.frame.quarterTurns + 1) % 4)) }
            },
            Tool("Mirror", Icons.Rounded.Flip) { state.editClip { it.copy(frame = it.frame.copy(mirror = !it.frame.mirror)) } },
            Tool("Flip", Icons.Rounded.FlipToFront) { state.editClip { it.copy(frame = it.frame.copy(flip = !it.frame.flip)) } },
            Tool(if (clip.frame.fill) "Fit" else "Fill", Icons.Rounded.FitScreen) {
                state.editClip { it.copy(frame = it.frame.copy(fill = !it.frame.fill, zoom = 1f, offsetX = 0f, offsetY = 0f)) }
            },
            Tool("Chroma", Icons.Rounded.Colorize, action = open(Panel.CHROMA)),
            Tool("Mask", Icons.Rounded.Category, action = open(Panel.MASK)),
            Tool("Opacity", Icons.Rounded.Opacity, action = open(Panel.OPACITY)),
            Tool("Reverse", Icons.Rounded.FastRewind, !clip.isImage) { state.reverse() },
            Tool("Freeze", Icons.Rounded.AcUnit, !clip.isImage) { state.freeze() },
            Tool("Extract", Icons.Rounded.GraphicEq, clip.hasAudio && !clip.isImage) { state.extractAudio() },
            Tool("Replace", Icons.Rounded.FindReplace) { state.picking = Picking.REPLACE },
            Tool("Copy", Icons.Rounded.ContentCopy) { copy() },
            Tool("Earlier", Icons.Rounded.ChevronLeft) { state.apply(state.project.move(clip.id, -1)) },
            Tool("Later", Icons.Rounded.ChevronRight) { state.apply(state.project.move(clip.id, 1)) },
            Tool("Done", Icons.Rounded.Check) { state.selected = null }
        )

        overlay != null -> buildList {
            if (overlay.kind == OverlayKind.TEXT || overlay.kind == OverlayKind.STICKER) {
                add(Tool("Edit", Icons.Rounded.Edit, action = open(Panel.TEXT)))
            }
            add(Tool("Style", Icons.Rounded.Palette, action = open(Panel.STYLE)))
            add(Tool("Animation", Icons.Rounded.Animation, action = open(Panel.ANIMATION)))
            add(Tool("Split", Icons.Rounded.ContentCut) { splitItem() })
            add(Tool("Copy", Icons.Rounded.ContentCopy) { copy() })
            add(Tool("To front", Icons.Rounded.FlipToFront) {
                state.apply(state.project.copy(overlays = state.project.overlays.filter { it.id != overlay.id } + overlay))
            })
            add(Tool("Delete", Icons.Rounded.Delete) { remove() })
            add(Tool("Done", Icons.Rounded.Check) { state.selected = null })
        }

        track != null -> listOf(
            Tool("Volume", Icons.AutoMirrored.Rounded.VolumeUp, action = open(Panel.VOLUME)),
            Tool("Voice", Icons.Rounded.RecordVoiceOver, action = open(Panel.VOICE)),
            Tool("Split", Icons.Rounded.ContentCut) { splitItem() },
            Tool("Copy", Icons.Rounded.ContentCopy) { copy() },
            Tool("Beats", Icons.Rounded.Bolt, action = open(Panel.BEATS)),
            Tool("Delete", Icons.Rounded.Delete) { remove() },
            Tool("Done", Icons.Rounded.Check) { state.selected = null }
        )

        else -> listOf(
            Tool("Edit", Icons.Rounded.ContentCut) { state.currentClip?.let { state.selected = it.id } },
            Tool("Audio", Icons.Rounded.MusicNote, action = open(Panel.AUDIO)),
            Tool("Text", Icons.Rounded.TextFields, action = open(Panel.TEXT)),
            Tool("Stickers", Icons.Rounded.EmojiEmotions, action = open(Panel.STICKERS)),
            Tool("Overlay", Icons.Rounded.Layers) { state.picking = Picking.OVERLAY },
            Tool("Captions", Icons.Rounded.ClosedCaption, action = open(Panel.CAPTIONS)),
            Tool("Filters", Icons.Rounded.PhotoFilter, action = onCurrent(Panel.FILTERS)),
            Tool("Effects", Icons.Rounded.AutoAwesome, action = onCurrent(Panel.EFFECTS)),
            Tool("Adjust", Icons.Rounded.Tune, action = onCurrent(Panel.ADJUST)),
            Tool("Canvas", Icons.Rounded.Wallpaper, action = open(Panel.CANVAS)),
            Tool("Beats", Icons.Rounded.Bolt, action = open(Panel.BEATS)),
            Tool("Cover", Icons.Rounded.Image) { state.saveCover() }
        )
    }

    Row(
        Modifier.fillMaxWidth().height(68.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tools.forEach { tool ->
            val tint = if (tool.enabled) FolioText else Color(0xFF555555)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .widthIn(min = 64.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = tool.enabled, onClick = tool.action)
                    .padding(horizontal = 6.dp, vertical = 8.dp)
            ) {
                Icon(tool.icon, tool.label, tint = tint, modifier = Modifier.size(23.dp))
                Spacer(Modifier.height(4.dp))
                Text(tool.label, color = tint, fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun PanelSheet(state: VideoEditorState, panel: Panel) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().height(40.dp).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                PANEL_TITLES[panel].orEmpty(),
                color = FolioText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            val clip = state.currentClip
            if (panel in CLIP_PANELS && clip != null && state.project.clips.size > 1) {
                Text(
                    "Apply to all",
                    color = FolioBlue,
                    fontSize = 13.sp,
                    modifier = Modifier.clickable {
                        state.apply(state.project.applyToAll(clip) { target, source -> copySetting(panel, target, source) })
                        state.commit()
                        state.notify("Applied to every clip")
                    }.padding(10.dp)
                )
            }
            BarIcon(Icons.Rounded.Check, "Done") {
                state.panel = null
                state.commit()
            }
        }
        Column(
            Modifier.fillMaxWidth().heightIn(min = 68.dp, max = 190.dp).verticalScroll(rememberScrollState())
                .padding(bottom = 8.dp)
        ) {
            when (panel) {
                Panel.SPEED -> SpeedPanel(state)
                Panel.VOLUME -> VolumePanel(state)
                Panel.FILTERS -> FilterPanel(state)
                Panel.ADJUST -> AdjustPanel(state)
                Panel.EFFECTS -> EffectPanel(state)
                Panel.TRANSITION -> TransitionPanel(state)
                Panel.ANIMATE -> AnimatePanel(state)
                Panel.CANVAS -> CanvasPanel(state)
                Panel.CROP -> CropPanel(state)
                Panel.CHROMA -> ChromaPanel(state)
                Panel.MASK -> MaskPanel(state)
                Panel.OPACITY -> OpacityPanel(state)
                Panel.TEXT -> TextPanel(state)
                Panel.STYLE -> StylePanel(state)
                Panel.ANIMATION -> AnimationPanel(state)
                Panel.STICKERS -> StickerPanel(state)
                Panel.AUDIO -> AudioPanel(state)
                Panel.SOUNDS -> SoundPanel(state)
                Panel.SPEECH -> SpeechPanel(state)
                Panel.CAPTIONS -> CaptionPanel(state)
                Panel.BEATS -> BeatPanel(state)
                Panel.VOICE -> VoicePanel(state)
                Panel.EXPORT -> ExportPanel(state)
                Panel.DONE -> DonePanel(state)
            }
        }
    }
}

private fun copySetting(panel: Panel, target: VideoClip, source: VideoClip) = when (panel) {
    Panel.FILTERS -> target.copy(look = source.look, lookStrength = source.lookStrength)
    Panel.ADJUST -> target.copy(color = source.color)
    Panel.EFFECTS -> target.copy(effect = source.effect, effectStrength = source.effectStrength)
    Panel.TRANSITION -> target.copy(transition = source.transition, transitionMs = source.transitionMs)
    Panel.ANIMATE -> target.copy(zoomAnimation = source.zoomAnimation)
    Panel.OPACITY -> target.copy(opacity = source.opacity)
    else -> target
}

@Composable
internal fun ChipRow(content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) { content() }
}

@Composable
internal fun Chip(label: String, selected: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        label,
        color = if (!enabled) Color(0xFF666666) else if (selected) Color.White else FolioText,
        fontSize = 13.sp,
        maxLines = 1,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) FolioBlue else Color(0xFF262626))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    )
}

@Composable
internal fun Swatch(color: Int, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(32.dp)
            .clip(CircleShape)
            .border(if (selected) 3.dp else 1.dp, if (selected) FolioBlue else Color(0xFF666666), CircleShape)
            .padding(4.dp)
            .clip(CircleShape)
            .background(if (color == 0) Color.Transparent else Color(color))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (color == 0) Text("∅", color = FolioSubtle, fontSize = 12.sp)
    }
}

@Composable
internal fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    state: VideoEditorState,
    onChange: (Float) -> Unit
) {
    Row(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = FolioSubtle, fontSize = 12.sp, maxLines = 1, modifier = Modifier.width(78.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            onValueChangeFinished = { state.commit() },
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = FolioBlue, inactiveTrackColor = Color(0xFF3A3A3A)),
            modifier = Modifier.weight(1f)
        )
        Text(display, color = FolioText, fontSize = 12.sp, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.width(48.dp))
    }
}

internal fun percent(value: Float) = "${(value * 100).roundToInt()}"

private fun seconds(ms: Long) = String.format(Locale.US, "%.1fs", ms / 1000f)

@Composable
private fun SpeedPanel(state: VideoEditorState) {
    val clip = state.currentClip ?: return
    ChipRow {
        listOf(0.25f, 0.5f, 1f, 1.5f, 2f, 3f, 5f, 8f).forEach { speed ->
            Chip(speedLabel(speed), clip.curve == SpeedCurve.NONE && clip.speed == speed) {
                state.editClip { it.copy(speed = speed, curve = SpeedCurve.NONE) }
            }
        }
    }
    val log = ln(clip.speed) / ln(10f)
    LabeledSlider("Speed", log, -1f..1f, speedLabel(clip.speed), state) { value ->
        state.editClip("speed") { it.copy(speed = (10f.pow(value) * 100).roundToInt() / 100f, curve = SpeedCurve.NONE) }
    }
    ChipRow {
        SpeedCurve.entries.forEach { curve ->
            Chip(curve.label, clip.curve == curve) { state.editClip { it.copy(curve = curve, speed = 1f) } }
        }
    }
    Text("New length ${formatTimecode(clip.durationMs, true)}", color = FolioSubtle, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp))
}

@Composable
private fun VolumePanel(state: VideoEditorState) {
    val track = state.selectedTrack
    val clip = if (track == null) state.currentClip else null
    val volume = track?.volume ?: clip?.volume ?: return
    val fadeIn = track?.fadeInMs ?: clip?.fadeInMs ?: 0
    val fadeOut = track?.fadeOutMs ?: clip?.fadeOutMs ?: 0
    fun change(key: String, volume: Float? = null, fadeIn: Long? = null, fadeOut: Long? = null) {
        if (track != null) {
            state.editTrack(key) {
                it.copy(volume = volume ?: it.volume, fadeInMs = fadeIn ?: it.fadeInMs, fadeOutMs = fadeOut ?: it.fadeOutMs)
            }
        } else {
            state.editClip(key) {
                it.copy(volume = volume ?: it.volume, fadeInMs = fadeIn ?: it.fadeInMs, fadeOutMs = fadeOut ?: it.fadeOutMs)
            }
        }
    }
    LabeledSlider("Volume", volume, 0f..2f, percent(volume) + "%", state) { change("volume", volume = it) }
    LabeledSlider("Fade in", fadeIn / 1000f, 0f..5f, seconds(fadeIn), state) { change("fadeIn", fadeIn = (it * 1000).toLong()) }
    LabeledSlider("Fade out", fadeOut / 1000f, 0f..5f, seconds(fadeOut), state) { change("fadeOut", fadeOut = (it * 1000).toLong()) }
}

@Composable
private fun FilterPanel(state: VideoEditorState) {
    val clip = state.currentClip ?: return
    val preview = state.thumbnails[state.thumbKey(clip)]?.firstOrNull()
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Look.entries.forEach { look ->
            val active = clip.look == look
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(62.dp).clickable { state.editClip { it.copy(look = look) } }
            ) {
                Box(
                    Modifier.size(62.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF333333))
                        .border(if (active) 2.dp else 0.dp, if (active) FolioBlue else Color.Transparent, RoundedCornerShape(10.dp))
                ) {
                    if (preview != null) {
                        Image(
                            preview,
                            null,
                            contentScale = ContentScale.Crop,
                            colorFilter = ColorFilter.colorMatrix(ColorMatrix(look.matrix())),
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Text(look.label, color = if (active) FolioBlue else FolioText, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    if (clip.look != Look.NONE) {
        LabeledSlider("Strength", clip.lookStrength, 0f..1f, percent(clip.lookStrength), state) { value ->
            state.editClip("look") { it.copy(lookStrength = value) }
        }
    }
}

@Composable
private fun AdjustPanel(state: VideoEditorState) {
    val clip = state.currentClip ?: return
    var control by remember { mutableStateOf(ColorControl.BRIGHTNESS) }
    ChipRow {
        Chip("Reset") { state.editClip { it.copy(color = ColorParams()) } }
        ColorControl.entries.forEach { item ->
            val changed = item.read(clip.color) != 0f
            Chip(if (changed) "${item.label} •" else item.label, control == item) { control = item }
        }
    }
    val value = control.read(clip.color)
    LabeledSlider(control.label, value, control.min..1f, percent(value), state) { next ->
        state.editClip("adjust${control.name}") { it.copy(color = control.write(it.color, next)) }
    }
}

@Composable
private fun EffectPanel(state: VideoEditorState) {
    val clip = state.currentClip ?: return
    ChipRow {
        VideoEffect.entries.forEach { effect ->
            Chip(effect.label, clip.effect == effect) {
                state.editClip { it.copy(effect = effect) }
                if (effect != VideoEffect.NONE) state.player.play()
            }
        }
    }
    if (clip.effect != VideoEffect.NONE) {
        LabeledSlider("Strength", clip.effectStrength, 0.1f..1f, percent(clip.effectStrength), state) { value ->
            state.editClip("effect") { it.copy(effectStrength = value) }
        }
    }
}

@Composable
private fun TransitionPanel(state: VideoEditorState) {
    val clip = state.currentClip ?: return
    val index = state.project.clips.indexOfFirst { it.id == clip.id }
    if (index <= 0) {
        Text(
            "Select a later clip. A transition joins a clip to the one before it.",
            color = FolioSubtle,
            fontSize = 13.sp,
            modifier = Modifier.padding(16.dp)
        )
        return
    }
    fun preview() {
        state.player.seek((state.project.clipStart(index) - 400).coerceAtLeast(0))
        state.player.play()
    }
    ChipRow {
        VideoTransition.entries.forEach { transition ->
            Chip(transition.label, clip.transition == transition) {
                state.editClip { it.copy(transition = transition) }
                preview()
            }
        }
    }
    if (clip.transition != VideoTransition.NONE) {
        LabeledSlider("Duration", clip.transitionMs / 1000f, 0.2f..2f, seconds(clip.transitionMs), state) { value ->
            state.editClip("transition") { it.copy(transitionMs = (value * 1000).toLong()) }
        }
    }
}

@Composable
private fun AnimatePanel(state: VideoEditorState) {
    val clip = state.currentClip ?: return
    ChipRow {
        listOf("None" to 0f, "Zoom in" to 0.6f, "Zoom out" to -0.6f, "Big push" to 1f).forEach { (label, value) ->
            Chip(label, clip.zoomAnimation == value) { state.editClip { it.copy(zoomAnimation = value) } }
        }
    }
    LabeledSlider("Amount", clip.zoomAnimation, -1f..1f, percent(clip.zoomAnimation), state) { value ->
        state.editClip("zoomAnimation") { it.copy(zoomAnimation = value) }
    }
}

internal val SWATCHES = listOf(
    0xFFFFFFFF, 0xFF000000, 0xFF9E9E9E, 0xFFFF3B30, 0xFFFF9500, 0xFFFFD400, 0xFF34C759, 0xFF00C7BE,
    0xFF4D8DFF, 0xFF5856D6, 0xFFAF52DE, 0xFFFF2D88, 0xFF8D5A3B, 0xFF0B1F3A
).map { it.toInt() }

@Composable
private fun CanvasPanel(state: VideoEditorState) {
    val project = state.project
    ChipRow {
        VideoAspect.entries.forEach { aspect ->
            Chip(aspect.label, project.aspect == aspect) { state.apply(state.project.copy(aspect = aspect)) }
        }
    }
    ChipRow {
        val filled = project.clips.all { it.frame.fill }
        Chip("Fit all", !filled) {
            state.apply(state.project.copy(clips = state.project.clips.map { it.copy(frame = it.frame.copy(fill = false)) }))
        }
        Chip("Fill all", filled) {
            state.apply(state.project.copy(clips = state.project.clips.map { it.copy(frame = it.frame.copy(fill = true)) }))
        }
        Chip("Blurred background", project.blurBackground) {
            state.apply(state.project.copy(blurBackground = !state.project.blurBackground))
        }
    }
    ChipRow {
        SWATCHES.forEach { color ->
            Swatch(color, !project.blurBackground && project.backgroundColor == color) {
                state.apply(state.project.copy(backgroundColor = color, blurBackground = false))
            }
        }
    }
}

@Composable
private fun CropPanel(state: VideoEditorState) {
    val clip = state.currentClip ?: return
    val frame = clip.frame
    fun change(key: String, next: (ClipFrame) -> ClipFrame) = state.editClip(key) { it.copy(frame = next(it.frame)) }
    LabeledSlider("Straighten", frame.rotation, -45f..45f, "${frame.rotation.roundToInt()}°", state) { value ->
        change("rotation") { it.copy(rotation = value) }
    }
    LabeledSlider("Zoom", frame.zoom, 0.5f..4f, String.format(Locale.US, "%.1fx", frame.zoom), state) { value ->
        change("zoom") { it.copy(zoom = value) }
    }
    LabeledSlider("Left", frame.cropLeft, 0f..0.45f, percent(frame.cropLeft), state) { value -> change("cropLeft") { it.copy(cropLeft = value) } }
    LabeledSlider("Right", 1f - frame.cropRight, 0f..0.45f, percent(1f - frame.cropRight), state) { value ->
        change("cropRight") { it.copy(cropRight = 1f - value) }
    }
    LabeledSlider("Top", frame.cropTop, 0f..0.45f, percent(frame.cropTop), state) { value -> change("cropTop") { it.copy(cropTop = value) } }
    LabeledSlider("Bottom", 1f - frame.cropBottom, 0f..0.45f, percent(1f - frame.cropBottom), state) { value ->
        change("cropBottom") { it.copy(cropBottom = 1f - value) }
    }
    ChipRow {
        Chip("Reset") { state.editClip { it.copy(frame = ClipFrame(fill = it.frame.fill)) } }
    }
}

@Composable
private fun ChromaPanel(state: VideoEditorState) {
    val clip = state.currentClip ?: return
    val key = clip.chroma
    fun change(name: String, next: (ChromaKey) -> ChromaKey) = state.editClip(name) { it.copy(chroma = next(it.chroma)) }
    ChipRow {
        Chip(if (key.enabled) "On" else "Off", key.enabled) { change("key") { it.copy(enabled = !it.enabled) } }
        listOf(0xFF00FF00, 0xFF00B140, 0xFF0047BB, 0xFFFFFFFF, 0xFF000000).map { it.toInt() }.forEach { color ->
            Swatch(color, key.color == color) { change("keyColor") { it.copy(color = color, enabled = true) } }
        }
    }
    LabeledSlider("Strength", key.similarity, 0.05f..1f, percent(key.similarity), state) { value ->
        change("similarity") { it.copy(similarity = value) }
    }
    LabeledSlider("Soften", key.smoothness, 0f..1f, percent(key.smoothness), state) { value ->
        change("smoothness") { it.copy(smoothness = value) }
    }
    Text(
        "Removed areas show the canvas background.",
        color = FolioSubtle,
        fontSize = 12.sp,
        modifier = Modifier.padding(horizontal = 14.dp)
    )
}

@Composable
private fun MaskPanel(state: VideoEditorState) {
    val clip = state.currentClip ?: return
    ChipRow {
        VideoMask.entries.forEach { mask -> Chip(mask.label, clip.mask == mask) { state.editClip { it.copy(mask = mask) } } }
    }
    if (clip.mask != VideoMask.NONE) {
        LabeledSlider("Size", clip.maskSize, 0.1f..1.5f, percent(clip.maskSize), state) { value ->
            state.editClip("maskSize") { it.copy(maskSize = value) }
        }
        LabeledSlider("Feather", clip.maskFeather, 0f..1f, percent(clip.maskFeather), state) { value ->
            state.editClip("maskFeather") { it.copy(maskFeather = value) }
        }
    }
}

@Composable
private fun OpacityPanel(state: VideoEditorState) {
    val clip = state.currentClip ?: return
    LabeledSlider("Opacity", clip.opacity, 0f..1f, percent(clip.opacity) + "%", state) { value ->
        state.editClip("opacity") { it.copy(opacity = value) }
    }
}
