package com.folio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

private fun channelColor(channel: CurveChannel) = when (channel) {
    CurveChannel.MASTER -> Color.White
    CurveChannel.RED -> Color(0xFFFF5252)
    CurveChannel.GREEN -> Color(0xFF4CD964)
    CurveChannel.BLUE -> Color(0xFF4D8DFF)
}

@Composable
internal fun CurveEditor(
    curves: ToneCurves,
    channel: CurveChannel,
    histogram: Histogram?,
    onChange: (ToneCurves) -> Unit,
    modifier: Modifier = Modifier
) {
    val latest by rememberUpdatedState(curves)
    val change by rememberUpdatedState(onChange)
    Canvas(
        modifier.pointerInput(channel) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                val side = min(size.width, size.height) - 24.dp.toPx()
                val left = (size.width - side) / 2f
                val top = (size.height - side) / 2f
                fun toPoint(position: Offset) = CurvePoint((position.x - left) / side, 1f - (position.y - top) / side)
                var points = latest.get(channel).points.sortedBy { it.x }
                val start = toPoint(down.position)
                var index = points.indices.minByOrNull {
                    abs(points[it].x - start.x) * side + abs(points[it].y - start.y) * side * 0.5f
                } ?: return@awaitEachGesture
                if (abs(points[index].x - start.x) * side > 22.dp.toPx()) {
                    val x = start.x.coerceIn(0.02f, 0.98f)
                    val added = CurvePoint(x, start.y.coerceIn(0f, 1f))
                    points = (points + added).sortedBy { it.x }
                    index = points.indexOf(added)
                    change(latest.set(channel, ToneCurve(points)))
                }
                val base = points
                while (true) {
                    val event = awaitPointerEvent()
                    val pointer = event.changes.firstOrNull { it.pressed } ?: break
                    val at = toPoint(pointer.position)
                    pointer.consume()
                    val interior = index > 0 && index < base.lastIndex
                    if (interior && (at.y < -0.2f || at.y > 1.2f)) {
                        change(latest.set(channel, ToneCurve(base.filterIndexed { i, _ -> i != index })))
                        continue
                    }
                    val x = if (interior) at.x.coerceIn(base[index - 1].x + 0.02f, base[index + 1].x - 0.02f) else base[index].x
                    val moved = base.toMutableList().also { it[index] = CurvePoint(x, at.y.coerceIn(0f, 1f)) }
                    change(latest.set(channel, ToneCurve(moved)))
                }
            }
        }
    ) {
        val side = min(size.width, size.height) - 24.dp.toPx()
        val left = (size.width - side) / 2f
        val top = (size.height - side) / 2f
        drawRect(Color(0x66000000), Offset(left, top), Size(side, side))
        if (histogram != null) {
            val values = histogram.red.indices.map { histogram.red[it] + histogram.green[it] + histogram.blue[it] }
            val peak = (values.sorted()[values.size * 19 / 20]).coerceAtLeast(1)
            val bar = side / values.size
            values.forEachIndexed { i, value ->
                val h = min(1f, value / peak.toFloat()) * side * 0.6f
                drawRect(Color(0x33FFFFFF), Offset(left + i * bar, top + side - h), Size(bar, h))
            }
        }
        for (i in 0..4) {
            val at = side * i / 4f
            drawLine(Color(0x33FFFFFF), Offset(left + at, top), Offset(left + at, top + side), 1f)
            drawLine(Color(0x33FFFFFF), Offset(left, top + at), Offset(left + side, top + at), 1f)
        }
        drawLine(Color(0x44FFFFFF), Offset(left, top + side), Offset(left + side, top), 1f)
        val curve = curves.get(channel)
        val lut = curve.lut()
        val path = Path()
        for (i in 0..255) {
            val x = left + side * i / 255f
            val y = top + side * (1f - lut[i] / 255f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, channelColor(channel), style = Stroke(2.5.dp.toPx()))
        curve.points.forEach { point ->
            val center = Offset(left + side * point.x, top + side * (1f - point.y))
            drawCircle(Color.Black, 7.dp.toPx(), center)
            drawCircle(channelColor(channel), 7.dp.toPx(), center, style = Stroke(2.dp.toPx()))
        }
    }
}

@Composable
internal fun CurveControls(curves: ToneCurves, channel: CurveChannel, onChannel: (CurveChannel) -> Unit, onChange: (ToneCurves) -> Unit) {
    ChipRow {
        CurveChannel.entries.forEach { option ->
            val used = !curves.get(option).isIdentity
            Chip(if (used) "${option.label} •" else option.label, channel == option) { onChannel(option) }
        }
    }
    ChipRow {
        Chip("Reset") { onChange(curves.set(channel, ToneCurve())) }
        Chip("Contrast") {
            onChange(curves.set(channel, ToneCurve(listOf(CurvePoint(0f, 0f), CurvePoint(0.25f, 0.18f), CurvePoint(0.75f, 0.82f), CurvePoint(1f, 1f)))))
        }
        Chip("Soft") {
            onChange(curves.set(channel, ToneCurve(listOf(CurvePoint(0f, 0.08f), CurvePoint(0.5f, 0.52f), CurvePoint(1f, 0.94f)))))
        }
        Chip("Lift") {
            onChange(curves.set(channel, ToneCurve(listOf(CurvePoint(0f, 0f), CurvePoint(0.5f, 0.64f), CurvePoint(1f, 1f)))))
        }
    }
    Text(
        "Tap to add a point, drag it off the grid to remove it.",
        color = FolioSubtle,
        fontSize = 12.sp,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
    )
}

@Composable
private fun CompactSlider(label: String, value: Float, onChange: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = FolioSubtle, fontSize = 12.sp, maxLines = 1, modifier = Modifier.width(76.dp))
        Slider(value = value, onValueChange = onChange, valueRange = -1f..1f, modifier = Modifier.weight(1f))
        Text("${(value * 100).roundToInt()}", color = FolioText, fontSize = 12.sp, maxLines = 1, modifier = Modifier.width(36.dp).padding(start = 6.dp))
    }
}

@Composable
internal fun HslControls(mix: HslMix, band: HslBand, onBand: (HslBand) -> Unit, onChange: (HslMix) -> Unit) {
    val shift = mix.get(band)
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        HslBand.entries.forEach { option ->
            Box(
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .border(2.dp, if (option == band) Color.White else Color.Transparent, CircleShape)
                    .padding(5.dp)
                    .clip(CircleShape)
                    .background(Color(option.swatch))
                    .clickable { onBand(option) },
                contentAlignment = Alignment.Center
            ) {
                if (!mix.get(option).isZero) Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White))
            }
        }
    }
    CompactSlider("Hue", shift.hue) { onChange(mix.set(band, shift.copy(hue = it))) }
    CompactSlider("Saturation", shift.saturation) { onChange(mix.set(band, shift.copy(saturation = it))) }
    CompactSlider("Luminance", shift.luminance) { onChange(mix.set(band, shift.copy(luminance = it))) }
    ChipRow {
        Chip("Reset ${band.label.lowercase()}", enabled = !shift.isZero) { onChange(mix.set(band, HslShift())) }
        Chip("Reset all", enabled = !mix.isZero) { onChange(HslMix()) }
    }
}

@Composable
internal fun HistogramView(histogram: Histogram, modifier: Modifier = Modifier) {
    Canvas(modifier.background(Color(0x99000000), RoundedCornerShape(8.dp)).padding(4.dp)) {
        val peak = listOf(histogram.red, histogram.green, histogram.blue)
            .flatMap { it.toList() }.sorted().let { it[it.size * 19 / 20] }.coerceAtLeast(1)
        listOf(
            histogram.red to Color(0xFFFF3B30),
            histogram.green to Color(0xFF34C759),
            histogram.blue to Color(0xFF0A84FF)
        ).forEach { (values, color) ->
            val step = size.width / (values.size - 1)
            val path = Path()
            path.moveTo(0f, size.height)
            values.forEachIndexed { i, value -> path.lineTo(i * step, size.height - min(1f, value / peak.toFloat()) * size.height) }
            path.lineTo(size.width, size.height)
            path.close()
            drawPath(path, color.copy(alpha = 0.55f), blendMode = BlendMode.Screen)
        }
    }
}

private val PHOTO_EMOJI = listOf("😀", "😂", "😍", "😎", "🥳", "❤️", "🔥", "✨", "⭐", "🎉", "👍", "💯", "🌸", "🌈", "☀️", "🌙", "🐶", "🐱", "📍", "➡️")

private fun layer(id: Long, kind: OverlayKind, text: String = "", shape: OverlayShape = OverlayShape.HEART) = OverlayItem(
    id = id,
    kind = kind,
    startMs = 0,
    endMs = Long.MAX_VALUE,
    text = text,
    shape = shape,
    size = when (kind) {
        OverlayKind.STICKER -> 0.22f
        OverlayKind.SHAPE -> 0.3f
        else -> 0.09f
    },
    color = if (kind == OverlayKind.SHAPE) 0xFFFFD400.toInt() else 0xFFFFFFFF.toInt(),
    shadow = kind != OverlayKind.STICKER
)

@Composable
internal fun LayerControls(
    layers: List<OverlayItem>,
    selected: Long,
    onSelect: (Long) -> Unit,
    onChange: (List<OverlayItem>) -> Unit
) {
    val current = layers.firstOrNull { it.id == selected }
    var draft by remember { mutableStateOf("") }
    fun add(item: (Long) -> OverlayItem) {
        val id = (layers.maxOfOrNull { it.id } ?: 0L) + 1
        onChange(layers + item(id))
        onSelect(id)
    }
    fun edit(change: (OverlayItem) -> OverlayItem) {
        if (current != null) onChange(layers.map { if (it.id == current.id) change(it) else it })
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            val editable = current?.takeIf { it.kind == OverlayKind.TEXT }
            OutlinedTextField(
                value = editable?.text ?: draft,
                onValueChange = { value -> if (editable != null) edit { it.copy(text = value) } else draft = value },
                placeholder = { Text("Add text", color = FolioSubtle) },
                maxLines = 2,
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = FolioText, unfocusedTextColor = FolioText, cursorColor = FolioBlue),
                modifier = Modifier.weight(1f)
            )
            Box(Modifier.padding(start = 8.dp)) {
                if (editable != null) Chip("Done") { onSelect(-1) }
                else Chip("Add", true, draft.isNotBlank()) {
                    add { layer(it, OverlayKind.TEXT, draft.trim()) }
                    draft = ""
                }
            }
        }
        if (current != null) {
            if (current.kind != OverlayKind.STICKER) {
                ChipRow { SWATCHES.forEach { color -> Swatch(color, current.color == color) { edit { it.copy(color = color) } } } }
            }
            Row(Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Size", color = FolioSubtle, fontSize = 12.sp, modifier = Modifier.width(44.dp))
                Slider(
                    value = current.size.coerceIn(0.02f, 1f),
                    onValueChange = { value -> edit { it.copy(size = value) } },
                    valueRange = 0.02f..1f,
                    modifier = Modifier.weight(1f)
                )
            }
            ChipRow {
                if (current.kind == OverlayKind.TEXT) {
                    Chip("Outline", current.outline) { edit { it.copy(outline = !it.outline) } }
                    Chip("Box", current.backgroundColor != 0) {
                        edit { it.copy(backgroundColor = if (it.backgroundColor == 0) 0x99000000.toInt() else 0) }
                    }
                    Chip("Bold", current.bold) { edit { it.copy(bold = !it.bold) } }
                    TextFont.entries.forEach { font -> Chip(font.label, current.font == font) { edit { it.copy(font = font) } } }
                }
                Chip("Delete") {
                    onChange(layers.filter { it.id != current.id })
                    onSelect(-1)
                }
            }
        }
        ChipRow {
            PHOTO_EMOJI.forEach { emoji ->
                Text(emoji, fontSize = 24.sp, modifier = Modifier.clickable { add { layer(it, OverlayKind.STICKER, emoji) } }.padding(4.dp))
            }
        }
        ChipRow {
            OverlayShape.entries.forEach { shape -> Chip(shape.label) { add { layer(it, OverlayKind.SHAPE, shape = shape) } } }
        }
    }
}

enum class ImageFormat(val label: String, val extension: String, val mime: String) {
    AUTO("Same", "", ""),
    JPEG("JPEG", "jpg", "image/jpeg"),
    PNG("PNG", "png", "image/png"),
    WEBP("WebP", "webp", "image/webp")
}

data class SaveOptions(val format: ImageFormat = ImageFormat.AUTO, val quality: Int = 95, val maxSide: Int = 0)

@Composable
internal fun SaveOptionsPicker(options: SaveOptions, onChange: (SaveOptions) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        ChipRow { ImageFormat.entries.forEach { format -> Chip(format.label, options.format == format) { onChange(options.copy(format = format)) } } }
        ChipRow {
            listOf(0 to "Full size", 4096 to "4096 px", 2048 to "2048 px", 1080 to "1080 px").forEach { (side, label) ->
                Chip(label, options.maxSide == side) { onChange(options.copy(maxSide = side)) }
            }
        }
        if (options.format != ImageFormat.PNG) {
            ChipRow {
                listOf(100 to "Best", 95 to "High", 85 to "Medium", 70 to "Small").forEach { (quality, label) ->
                    Chip(label, options.quality == quality) { onChange(options.copy(quality = quality)) }
                }
            }
        }
    }
}
