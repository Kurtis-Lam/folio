package com.folio

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class EditTool(val label: String, val glyph: Glyph? = null, val icon: ImageVector? = null) {
    CROP("Crop", Glyph.CROP),
    ADJUST("Adjust", Glyph.ADJUST),
    FILTER("Filter", Glyph.FILTER),
    CURVES("Curves", icon = Icons.AutoMirrored.Rounded.ShowChart),
    HSL("HSL", icon = Icons.Rounded.Palette),
    TEXT("Text", icon = Icons.Rounded.TextFields),
    MASK("Mask", Glyph.MASK),
    DOODLE("Doodle", Glyph.DOODLE),
    BLUR("Blur", Glyph.BLUR)
}

private enum class Adjustment(
    val label: String,
    val range: ClosedFloatingPointRange<Float>,
    val defaultValue: Float
) {
    EXPOSURE("Exposure", -2f..2f, 0f),
    HIGHLIGHTS("Highlights", -100f..100f, 0f),
    SHADOWS("Shadows", -100f..100f, 0f),
    CLARITY("Clarity", -100f..100f, 0f),
    DEHAZE("Dehaze", -100f..100f, 0f),
    BRIGHTNESS("Brightness", -100f..100f, 0f),
    CONTRAST("Contrast", 0.5f..1.5f, 1f),
    SATURATION("Saturation", 0f..2f, 1f),
    VIBRANCE("Vibrance", -100f..100f, 0f),
    WARMTH("Warmth", -100f..100f, 0f),
    TINT("Tint", -100f..100f, 0f),
    FADE("Fade", 0f..100f, 0f),
    SHARPNESS("Sharpness", 0f..100f, 0f),
    VIGNETTE("Vignette", 0f..100f, 0f),
    WHITES("Whites", -100f..100f, 0f),
    BLACKS("Blacks", -100f..100f, 0f),
    HUE("Hue", -180f..180f, 0f),
    GRAIN("Grain", 0f..100f, 0f);

    fun read(adj: PhotoAdjustments): Float = when (this) {
        EXPOSURE -> adj.exposure
        HIGHLIGHTS -> adj.highlights
        SHADOWS -> adj.shadows
        CLARITY -> adj.clarity
        DEHAZE -> adj.dehaze
        BRIGHTNESS -> adj.brightness
        CONTRAST -> adj.contrast
        SATURATION -> adj.saturation
        VIBRANCE -> adj.vibrance
        WARMTH -> adj.warmth
        TINT -> adj.tint
        FADE -> adj.fade
        SHARPNESS -> adj.sharpness
        VIGNETTE -> adj.vignette
        WHITES -> adj.whites
        BLACKS -> adj.blacks
        HUE -> adj.hue
        GRAIN -> adj.grain
    }

    fun write(adj: PhotoAdjustments, value: Float): PhotoAdjustments = when (this) {
        EXPOSURE -> adj.copy(exposure = value)
        HIGHLIGHTS -> adj.copy(highlights = value)
        SHADOWS -> adj.copy(shadows = value)
        CLARITY -> adj.copy(clarity = value)
        DEHAZE -> adj.copy(dehaze = value)
        BRIGHTNESS -> adj.copy(brightness = value)
        CONTRAST -> adj.copy(contrast = value)
        SATURATION -> adj.copy(saturation = value)
        VIBRANCE -> adj.copy(vibrance = value)
        WARMTH -> adj.copy(warmth = value)
        TINT -> adj.copy(tint = value)
        FADE -> adj.copy(fade = value)
        SHARPNESS -> adj.copy(sharpness = value)
        VIGNETTE -> adj.copy(vignette = value)
        WHITES -> adj.copy(whites = value)
        BLACKS -> adj.copy(blacks = value)
        HUE -> adj.copy(hue = value)
        GRAIN -> adj.copy(grain = value)
    }

    fun isModified(adj: PhotoAdjustments): Boolean = abs(read(adj) - defaultValue) > 0.005f

    fun format(value: Float): String = when (this) {
        EXPOSURE -> String.format(Locale.US, "%+.2f EV", value)
        CONTRAST, SATURATION -> String.format(Locale.US, "%+.0f", (value - 1f) * 100f)
        FADE, SHARPNESS, VIGNETTE, GRAIN -> String.format(Locale.US, "%.0f%%", value)
        HUE -> String.format(Locale.US, "%+.0f°", value)
        else -> String.format(Locale.US, "%+.0f", value)
    }
}

private class Aspect(val label: String, val ratio: Float?)

private class Grip(val left: Boolean, val top: Boolean, val right: Boolean, val bottom: Boolean) {
    val moves: Boolean get() = left && top && right && bottom
}

private class Viewport(val scale: Float, val x: Float, val y: Float) {
    fun rect(crop: CropRect, width: Int, height: Int) = Rect(
        x + crop.left * width * scale,
        y + crop.top * height * scale,
        x + crop.right * width * scale,
        y + crop.bottom * height * scale
    )
}

private const val MIN_CROP = 0.08f

private val doodleColors = listOf(
    Color.White, Color.Black, Color(0xFFF44336), Color(0xFFFF9800),
    Color(0xFFFFEB3B), Color(0xFF4CAF50), Color(0xFF4D8DFF), Color(0xFF9C27B0)
)

private val paletteColors = listOf(
    Color(0xFFFFFFFF), Color(0xFFD0D0D0), Color(0xFF888888), Color(0xFF444444), Color(0xFF000000),
    Color(0xFFFFCDD2), Color(0xFFF44336), Color(0xFFC62828), Color(0xFFFF8A65), Color(0xFFFF9800),
    Color(0xFFFFF59D), Color(0xFFFFEB3B), Color(0xFFFBC02D), Color(0xFFAED581), Color(0xFF4CAF50),
    Color(0xFF2E7D32), Color(0xFF4DD0E1), Color(0xFF00BCD4), Color(0xFF4D8DFF), Color(0xFF1565C0),
    Color(0xFFCE93D8), Color(0xFF9C27B0), Color(0xFF6A1B9A), Color(0xFFF06292), Color(0xFF795548)
)

private fun viewport(areaWidth: Float, areaHeight: Float, padding: Float, width: Int, height: Int, view: CropRect): Viewport {
    val viewWidth = (view.right - view.left) * width
    val viewHeight = (view.bottom - view.top) * height
    val scale = min((areaWidth - 2 * padding) / viewWidth, (areaHeight - 2 * padding) / viewHeight).coerceAtLeast(0.001f)
    return Viewport(
        scale,
        (areaWidth - viewWidth * scale) / 2f - view.left * width * scale,
        (areaHeight - viewHeight * scale) / 2f - view.top * height * scale
    )
}

private fun centeredCrop(ratio: Float, width: Int, height: Int): CropRect {
    val normalized = ratio * height / width
    val cropWidth = if (normalized >= 1f) 1f else normalized
    val cropHeight = if (normalized >= 1f) 1f / normalized else 1f
    return CropRect((1f - cropWidth) / 2f, (1f - cropHeight) / 2f, (1f + cropWidth) / 2f, (1f + cropHeight) / 2f)
}

private fun resize(crop: CropRect, grip: Grip, dx: Float, dy: Float, ratio: Float?): CropRect {
    if (grip.moves) {
        val moveX = dx.coerceIn(-crop.left, (1f - crop.right).coerceAtLeast(-crop.left))
        val moveY = dy.coerceIn(-crop.top, (1f - crop.bottom).coerceAtLeast(-crop.top))
        return CropRect(crop.left + moveX, crop.top + moveY, crop.right + moveX, crop.bottom + moveY)
    }
    val left = if (grip.left) (crop.left + dx).coerceIn(0f, (crop.right - MIN_CROP).coerceAtLeast(0f)) else crop.left
    val right = if (grip.right) (crop.right + dx).coerceIn((crop.left + MIN_CROP).coerceAtMost(1f), 1f) else crop.right
    val top = if (grip.top) (crop.top + dy).coerceIn(0f, (crop.bottom - MIN_CROP).coerceAtLeast(0f)) else crop.top
    val bottom = if (grip.bottom) (crop.bottom + dy).coerceIn((crop.top + MIN_CROP).coerceAtMost(1f), 1f) else crop.bottom
    if (ratio == null) return CropRect(left, top, right, bottom)

    val centerX = (crop.left + crop.right) / 2f
    val centerY = (crop.top + crop.bottom) / 2f
    val wanted = if (grip.left || grip.right) right - left else (bottom - top) * ratio
    val maxWidth = when {
        grip.left -> crop.right
        grip.right -> 1f - crop.left
        else -> 2f * min(centerX, 1f - centerX)
    }
    val maxHeight = when {
        grip.top -> crop.bottom
        grip.bottom -> 1f - crop.top
        else -> 2f * min(centerY, 1f - centerY)
    }
    val width = min(wanted.coerceAtLeast(MIN_CROP), min(maxWidth, maxHeight * ratio))
    val height = width / ratio
    val newLeft = when {
        grip.left -> crop.right - width
        grip.right -> crop.left
        else -> centerX - width / 2f
    }
    val newTop = when {
        grip.top -> crop.bottom - height
        grip.bottom -> crop.top
        else -> centerY - height / 2f
    }
    return CropRect(newLeft, newTop, newLeft + width, newTop + height)
}

@Composable
internal fun PhotoEditorScreen(
    item: MediaItem,
    onClose: () -> Unit,
    onSaved: (Uri, Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val loaded by produceState<Result<EditSource>?>(null, item.uri) {
        value = withContext(Dispatchers.IO) { runCatching { EditSource(PhotoExport.decode(context, item.uri, 1600)) } }
    }
    var state by remember { mutableStateOf(EditState()) }
    var tool by remember { mutableStateOf(EditTool.CROP) }
    var aspect by remember { mutableStateOf("Custom") }
    var adjustment by remember { mutableStateOf(Adjustment.EXPOSURE) }
    var doodleColor by remember { mutableIntStateOf(Color(0xFFF44336).toArgb()) }
    var showColorPalette by remember { mutableStateOf(false) }
    var brush by remember { mutableFloatStateOf(0.015f) }
    var blurBrush by remember { mutableFloatStateOf(0.07f) }
    var maskBrush by remember { mutableFloatStateOf(0.08f) }
    var selectedMask by remember { mutableIntStateOf(-1) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmSave by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var saveOptions by remember { mutableStateOf(SaveOptions()) }
    var comparing by remember { mutableStateOf(false) }
    var showHistogram by remember { mutableStateOf(false) }
    var curveChannel by remember { mutableStateOf(CurveChannel.MASTER) }
    var hslBand by remember { mutableStateOf(HslBand.RED) }
    var selectedLayer by remember { mutableStateOf(-1L) }
    val history = remember { History(EditState()) }
    var revision by remember { mutableIntStateOf(0) }
    val painter = remember { OverlayPainter(context) }

    LaunchedEffect(state) {
        delay(350)
        history.push(state)
        revision++
    }

    fun undo() {
        history.push(state)
        state = history.undo()
        aspect = "Custom"
        selectedMask = selectedMask.coerceAtMost(state.masks.lastIndex)
        revision++
    }

    fun redo() {
        if (state != history.current) return
        state = history.redo()
        aspect = "Custom"
        revision++
    }

    val canUndo = revision.let { history.canUndo || state != history.current }
    val canRedo = revision.let { history.canRedo && state == history.current }

    val changed = state != EditState()
    val source = loaded?.getOrNull()
    val screen = LocalConfiguration.current
    val aspects = listOf(
        Aspect("Custom", null),
        Aspect("Full screen", screen.screenWidthDp.toFloat() / screen.screenHeightDp),
        Aspect("1:1", 1f),
        Aspect("3:4", 3f / 4f),
        Aspect("4:3", 4f / 3f),
        Aspect("2:3", 2f / 3f),
        Aspect("3:2", 3f / 2f),
        Aspect("9:16", 9f / 16f),
        Aspect("16:9", 16f / 9f)
    )

    // Compute pixel-based tone/clarity/dehaze/sharpness off the main thread
    val toneKey = state.adjustments.pixelKey
    val adjustedBitmap by produceState<Bitmap?>(source?.bitmap, source, toneKey) {
        if (source == null) {
            value = null
        } else if (!state.adjustments.needsPixelPass) {
            value = source.bitmap
        } else {
            val adj = state.adjustments
            value = withContext(Dispatchers.Default) {
                InAppPhotoEditor.applyToneAndSharpness(source.bitmap, adj)
            }
        }
    }

    // Compute blurred preview off the main thread (quantized slightly for smooth slider response)
    val blurStep = ((state.blurAmount / 2f).roundToInt() * 2).coerceIn(0, 100)
    val blurredBitmap by produceState<Bitmap?>(null, adjustedBitmap, blurStep) {
        val base = adjustedBitmap
        if (base == null || blurStep <= 0) {
            value = null
        } else {
            value = withContext(Dispatchers.Default) {
                InAppPhotoEditor.blurBitmap(base, blurStep.toFloat())
            }
        }
    }

    // Dedicated brush-blur preview so brush blur always works even when Whole blur is 0
    val needsBrushBlur = (tool == EditTool.BLUR && state.blurMode == BlurMode.BRUSH) || state.blurStrokes.isNotEmpty()
    val brushBlurStep = max(blurStep, 56)
    val brushBlurredBitmap by produceState<Bitmap?>(null, adjustedBitmap, needsBrushBlur, brushBlurStep) {
        val base = adjustedBitmap
        if (base == null || !needsBrushBlur) {
            value = null
        } else {
            value = withContext(Dispatchers.Default) {
                InAppPhotoEditor.blurBitmap(base, brushBlurStep.toFloat())
            }
        }
    }

    fun close() {
        if (saving) return
        if (changed) confirmDiscard = true else onClose()
    }

    fun save(replace: Boolean) {
        confirmSave = false
        saving = true
        scope.launch {
            val result = PhotoExport.save(context, item, state, replace, saveOptions)
            saving = false
            result.onSuccess { onSaved(it, replace) }
                .onFailure { Toast.makeText(context, "Save failed: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }

    BackHandler { close() }

    val histogram by produceState<Histogram?>(null, source, adjustedBitmap, state, showHistogram, tool) {
        if (source == null || !(showHistogram || tool == EditTool.CURVES)) {
            value = null
            return@produceState
        }
        delay(120)
        val current = state
        val base = adjustedBitmap
        value = withContext(Dispatchers.Default) {
            val width = source.frameWidth(current)
            val height = source.frameHeight(current)
            val scale = 220f / max(width, height)
            val small = Bitmap.createBitmap(
                (width * scale).toInt().coerceAtLeast(1),
                (height * scale).toInt().coerceAtLeast(1),
                Bitmap.Config.ARGB_8888
            )
            val canvas = android.graphics.Canvas(small)
            canvas.scale(scale, scale)
            PhotoRenderer.draw(canvas, source, current, adjustedBitmap = base)
            val pixels = IntArray(small.width * small.height)
            small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
            small.recycle()
            histogramOf(pixels)
        }
    }

    fun autoTune() {
        val bitmap = source?.bitmap ?: return
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                val small = Bitmap.createScaledBitmap(bitmap, 256, (256f * bitmap.height / bitmap.width).toInt().coerceAtLeast(1), true)
                val pixels = IntArray(small.width * small.height)
                small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
                autoEnhance(pixels)
            }
            state = state.copy(
                adjustments = state.adjustments.copy(
                    exposure = result.exposure, contrast = result.contrast, whites = result.whites, blacks = result.blacks,
                    shadows = result.shadows, warmth = result.warmth, tint = result.tint, vibrance = result.vibrance
                )
            )
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
        Column(Modifier.imePadding()) {
            HeaderBar(title = "Edit", navigation = { HeaderAction(Glyph.BACK, "Back") { close() } }) {
                BarIcon(Icons.AutoMirrored.Rounded.Undo, "Undo", enabled = canUndo) { undo() }
                BarIcon(Icons.AutoMirrored.Rounded.Redo, "Redo", enabled = canRedo) { redo() }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .pointerInput(Unit) {
                            detectTapGestures(onPress = {
                                comparing = true
                                tryAwaitRelease()
                                comparing = false
                            })
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Compare, "Hold to see the original", tint = if (comparing) FolioBlue else FolioText)
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(enabled = changed && !saving) { confirmSave = true },
                    contentAlignment = Alignment.Center
                ) {
                    GlyphIcon(Glyph.SAVE, if (changed) FolioText else Color(0xFF555555), Modifier.size(22.dp))
                }
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(), contentAlignment = Alignment.Center) {
                if (source != null) {
                    val original = EditState(turns = state.turns, flipped = state.flipped, angle = state.angle, crop = state.crop)
                    EditCanvas(
                        source = source,
                        adjustedBitmap = if (comparing) source.bitmap else adjustedBitmap,
                        blurredBitmap = if (comparing) null else blurredBitmap,
                        brushBlurredBitmap = if (comparing) null else brushBlurredBitmap,
                        state = if (comparing) original else state,
                        tool = tool,
                        painter = painter,
                        selectedLayer = selectedLayer,
                        onSelectLayer = { selectedLayer = it },
                        ratio = aspects.firstOrNull { it.label == aspect }?.ratio,
                        brushColor = doodleColor,
                        brushWidth = if (tool == EditTool.BLUR) blurBrush else brush,
                        maskWidth = maskBrush,
                        selectedMask = selectedMask,
                        onChange = { state = it }
                    )
                    if (tool == EditTool.CURVES && !comparing) {
                        CurveEditor(
                            curves = state.adjustments.curves,
                            channel = curveChannel,
                            histogram = histogram,
                            onChange = { state = state.copy(adjustments = state.adjustments.copy(curves = it)) },
                            modifier = Modifier.fillMaxSize().padding(12.dp)
                        )
                    }
                    val bars = histogram
                    if (showHistogram && bars != null && tool != EditTool.CURVES) {
                        HistogramView(bars, Modifier.align(Alignment.TopStart).padding(10.dp).size(width = 120.dp, height = 70.dp))
                    }
                    if (comparing) {
                        Text("Original", color = Color.White, fontSize = 12.sp, modifier = Modifier.align(Alignment.TopCenter).padding(8.dp))
                    }
                } else if (loaded != null) {
                    Text("Can't open this photo", color = FolioSubtle)
                } else {
                    CircularProgressIndicator()
                }
                if (saving) CircularProgressIndicator()
            }
            Column(
                modifier = Modifier.fillMaxWidth().height(if (tool == EditTool.HSL || tool == EditTool.TEXT || tool == EditTool.MASK) 212.dp else 176.dp),
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (source != null) {
                    when (tool) {
                        EditTool.CROP -> {
                            Text(
                                "Reset",
                                color = if (changed) FolioBlue else Color.Transparent,
                                fontSize = 14.sp,
                                modifier = Modifier
                                    .clickable(enabled = changed) {
                                        state = EditState()
                                        aspect = "Custom"
                                    }
                                    .padding(horizontal = 16.dp, vertical = 2.dp)
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                HeaderAction(Glyph.ROTATE, "Rotate 90 degrees") {
                                    state = state.rotatedLeft()
                                    aspect = "Custom"
                                }
                                AngleRuler(state.angle, { state = state.copy(angle = it) }, Modifier.weight(1f))
                                HeaderAction(Glyph.MIRROR, "Mirror") { state = state.mirrored() }
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                aspects.forEach { option ->
                                    AspectChip(option.label, aspect == option.label) {
                                        aspect = option.label
                                        state = state.copy(
                                            crop = option.ratio?.let {
                                                centeredCrop(it, source.frameWidth(state), source.frameHeight(state))
                                            } ?: CropRect()
                                        )
                                    }
                                }
                            }
                        }
                        EditTool.ADJUST -> {
                            val values = state.adjustments
                            val currentVal = adjustment.read(values)
                            val modified = adjustment.isModified(values)
                            val anyModified = Adjustment.entries.any { it.isModified(values) }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "${adjustment.label}  ${adjustment.format(currentVal)}",
                                    color = FolioText,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (modified) {
                                        Text(
                                            "Reset",
                                            color = FolioBlue,
                                            fontSize = 13.sp,
                                            modifier = Modifier.clickable {
                                                state = state.copy(adjustments = adjustment.write(values, adjustment.defaultValue))
                                            }
                                        )
                                    }
                                    Text("Auto", color = FolioBlue, fontSize = 13.sp, modifier = Modifier.clickable { autoTune() })
                                    Text(
                                        "Histogram",
                                        color = if (showHistogram) FolioBlue else FolioSubtle,
                                        fontSize = 13.sp,
                                        modifier = Modifier.clickable { showHistogram = !showHistogram }
                                    )
                                    if (anyModified) {
                                        Text(
                                            "Reset all",
                                            color = FolioSubtle,
                                            fontSize = 13.sp,
                                            modifier = Modifier.clickable {
                                                state = state.copy(adjustments = PhotoAdjustments(look = values.look, lookStrength = values.lookStrength))
                                            }
                                        )
                                    }
                                }
                            }
                            Slider(
                                value = currentVal,
                                valueRange = adjustment.range,
                                onValueChange = {
                                    state = state.copy(adjustments = adjustment.write(values, it))
                                },
                                modifier = Modifier.padding(horizontal = 28.dp)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(start = 12.dp, end = 12.dp, bottom = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Adjustment.entries.forEach { option ->
                                    AdjustmentPill(
                                        label = option.label,
                                        selected = adjustment == option,
                                        modified = option.isModified(values),
                                        onClick = { adjustment = option }
                                    )
                                }
                            }
                        }
                        EditTool.MASK -> {
                            val mask = state.masks.getOrNull(selectedMask)
                            val maskAdjustments = listOf(Adjustment.EXPOSURE, Adjustment.BRIGHTNESS, Adjustment.CONTRAST, Adjustment.SATURATION)
                            val activeMaskAdj = if (adjustment in maskAdjustments) adjustment else Adjustment.EXPOSURE
                            val maskValues = mask?.adjustments ?: PhotoAdjustments()
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                state.masks.forEachIndexed { index, _ ->
                                    Pill("Mask ${index + 1}", selectedMask == index) { selectedMask = index }
                                }
                                Pill("New", false) {
                                    val updated = state.masks + LocalAdjustmentMask()
                                    state = state.copy(masks = updated)
                                    selectedMask = updated.lastIndex
                                }
                                Pill("Undo", false) {
                                    if (mask != null && mask.strokes.isNotEmpty()) {
                                        val masks = state.masks.toMutableList()
                                        masks[selectedMask] = mask.copy(strokes = mask.strokes.dropLast(1))
                                        state = state.copy(masks = masks)
                                    }
                                }
                                Pill("Remove", false) {
                                    if (mask != null) {
                                        val updated = state.masks.filterIndexed { index, _ -> index != selectedMask }
                                        state = state.copy(masks = updated)
                                        selectedMask = if (updated.isEmpty()) -1 else selectedMask.coerceAtMost(updated.lastIndex)
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(38.dp)
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Brush", color = FolioSubtle, fontSize = 12.sp, maxLines = 1, modifier = Modifier.width(72.dp))
                                Slider(
                                    value = maskBrush,
                                    valueRange = 0.02f..0.25f,
                                    onValueChange = { maskBrush = it },
                                    enabled = mask != null,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(38.dp)
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(activeMaskAdj.label, color = FolioSubtle, fontSize = 12.sp, maxLines = 1, modifier = Modifier.width(72.dp))
                                Slider(
                                    value = activeMaskAdj.read(maskValues),
                                    valueRange = activeMaskAdj.range,
                                    enabled = mask != null,
                                    onValueChange = { nextVal ->
                                        if (mask != null) {
                                            val masks = state.masks.toMutableList()
                                            masks[selectedMask] = mask.copy(
                                                adjustments = activeMaskAdj.write(mask.adjustments, nextVal)
                                            )
                                            state = state.copy(masks = masks)
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                            ) {
                                maskAdjustments.forEach { option ->
                                    Pill(option.label, activeMaskAdj == option) { adjustment = option }
                                }
                            }
                        }
                        EditTool.FILTER -> {
                            val values = state.adjustments
                            if (values.look != Look.NONE) {
                                Slider(
                                    value = values.lookStrength,
                                    onValueChange = { state = state.copy(adjustments = state.adjustments.copy(lookStrength = it)) },
                                    modifier = Modifier.padding(horizontal = 32.dp)
                                )
                            }
                            FilterStrip(source, values.look) {
                                state = state.copy(adjustments = state.adjustments.copy(look = it, lookStrength = 1f))
                            }
                        }
                        EditTool.CURVES -> CurveControls(
                            curves = state.adjustments.curves,
                            channel = curveChannel,
                            onChannel = { curveChannel = it },
                            onChange = { state = state.copy(adjustments = state.adjustments.copy(curves = it)) }
                        )
                        EditTool.HSL -> HslControls(state.adjustments.hsl, hslBand, { hslBand = it }) {
                            state = state.copy(adjustments = state.adjustments.copy(hsl = it))
                        }
                        EditTool.TEXT -> LayerControls(state.layers, selectedLayer, { selectedLayer = it }) {
                            state = state.copy(layers = it)
                        }
                        EditTool.DOODLE -> {
                            val isPresetColor = doodleColors.any { it.toArgb() == doodleColor }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                doodleColors.forEach { color ->
                                    val selected = doodleColor == color.toArgb()
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(color)
                                            .border(
                                                if (selected) 3.dp else 1.dp,
                                                if (selected) FolioBlue else Color(0xFF666666),
                                                CircleShape
                                            )
                                            .clickable { doodleColor = color.toArgb() }
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.sweepGradient(
                                                listOf(
                                                    Color.Red,
                                                    Color.Yellow,
                                                    Color.Green,
                                                    Color.Cyan,
                                                    Color.Blue,
                                                    Color.Magenta,
                                                    Color.Red
                                                )
                                            )
                                        )
                                        .border(
                                            if (!isPresetColor) 3.dp else 1.dp,
                                            if (!isPresetColor) Color.White else Color(0xFF666666),
                                            CircleShape
                                        )
                                        .clickable { showColorPalette = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(if (!isPresetColor) Color(doodleColor) else FolioMenu)
                                    )
                                }
                            }
                            Slider(
                                value = brush,
                                valueRange = 0.005f..0.05f,
                                onValueChange = { brush = it },
                                modifier = Modifier.padding(horizontal = 32.dp)
                            )
                            Row(
                                modifier = Modifier.padding(bottom = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Pill("Palette", false) { showColorPalette = true }
                                Pill("Undo", false) {
                                    if (state.strokes.isNotEmpty()) {
                                        state = state.copy(strokes = state.strokes.dropLast(1))
                                    }
                                }
                            }
                        }
                        EditTool.BLUR -> {
                            when (state.blurMode) {
                                BlurMode.WHOLE -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Blur  ${state.blurAmount.roundToInt()}%", color = FolioText, fontSize = 13.sp)
                                        if (state.blurAmount > 0f) {
                                            Text(
                                                "Reset",
                                                color = FolioBlue,
                                                fontSize = 13.sp,
                                                modifier = Modifier.clickable { state = state.copy(blurAmount = 0f) }
                                            )
                                        }
                                    }
                                    Slider(
                                        value = state.blurAmount,
                                        valueRange = 0f..100f,
                                        onValueChange = { state = state.copy(blurAmount = it) },
                                        modifier = Modifier.padding(horizontal = 32.dp)
                                    )
                                }
                                BlurMode.RADIAL -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Strength  ${state.blurAmount.roundToInt()}%", color = FolioText, fontSize = 12.sp)
                                            Slider(
                                                value = state.blurAmount,
                                                valueRange = 0f..100f,
                                                onValueChange = { state = state.copy(blurAmount = it) }
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Focus  ${(state.blurFocusRadius * 100f).roundToInt()}%", color = FolioText, fontSize = 12.sp)
                                            Slider(
                                                value = state.blurFocusRadius,
                                                valueRange = 0.15f..0.75f,
                                                onValueChange = { state = state.copy(blurFocusRadius = it) }
                                            )
                                        }
                                    }
                                }
                                BlurMode.BRUSH -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Brush size", color = FolioText, fontSize = 13.sp)
                                        if (state.blurStrokes.isNotEmpty()) {
                                            Text(
                                                "Undo",
                                                color = FolioBlue,
                                                fontSize = 13.sp,
                                                modifier = Modifier.clickable {
                                                    state = state.copy(blurStrokes = state.blurStrokes.dropLast(1))
                                                }
                                            )
                                        }
                                    }
                                    Slider(
                                        value = blurBrush,
                                        valueRange = 0.03f..0.15f,
                                        onValueChange = { blurBrush = it },
                                        modifier = Modifier.padding(horizontal = 32.dp)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.padding(bottom = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BlurMode.entries.forEach { mode ->
                                    Pill(mode.label, state.blurMode == mode) {
                                        state = state.copy(
                                            blurMode = mode,
                                            blurAmount = if (mode == BlurMode.RADIAL && state.blurAmount <= 0f) 45f else state.blurAmount
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                EditTool.entries.forEach { option ->
                    val tint = if (tool == option) FolioBlue else FolioText
                    Column(
                        modifier = Modifier
                            .width(64.dp)
                            .height(60.dp)
                            .clickable(role = Role.Tab) { tool = option },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        val glyph = option.glyph
                        val vector = option.icon
                        if (glyph != null) GlyphIcon(glyph, tint, Modifier.size(22.dp))
                        else if (vector != null) Icon(vector, null, tint = tint, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.height(5.dp))
                        Text(option.label, color = tint, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }
    }

    if (showColorPalette) {
        ColorPaletteSheet(
            initialColor = Color(doodleColor),
            onDismiss = { showColorPalette = false },
            onSelect = { selected ->
                doodleColor = selected.toArgb()
                showColorPalette = false
            }
        )
    }

    if (confirmDiscard) {
        ConfirmSheet("Discard changes?", "DISCARD", FolioBlue, { confirmDiscard = false }) {
            confirmDiscard = false
            onClose()
        }
    }
    if (confirmSave) {
        FolioSheet({ confirmSave = false }) {
            Text("Save as new or replace original?", color = FolioText, fontSize = 20.sp, modifier = Modifier.padding(8.dp))
            Text(
                "Replaced originals can be found in Recently deleted.",
                color = FolioText,
                fontSize = 15.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            )
            SaveOptionsPicker(saveOptions) { saveOptions = it }
            SheetButton("SAVE AS NEW", FolioBlue, Modifier.fillMaxWidth()) { save(false) }
            SheetButton("REPLACE ORIGINAL", FolioBlue, Modifier.fillMaxWidth()) { save(true) }
            SheetButton("CANCEL", FolioBlue, Modifier.fillMaxWidth()) { confirmSave = false }
        }
    }
}

@Composable
private fun EditCanvas(
    source: EditSource,
    adjustedBitmap: Bitmap?,
    blurredBitmap: Bitmap?,
    brushBlurredBitmap: Bitmap?,
    state: EditState,
    tool: EditTool,
    painter: OverlayPainter,
    selectedLayer: Long,
    onSelectLayer: (Long) -> Unit,
    ratio: Float?,
    brushColor: Int,
    brushWidth: Float,
    maskWidth: Float,
    selectedMask: Int,
    onChange: (EditState) -> Unit
) {
    val current by rememberUpdatedState(state)
    val currentRatio by rememberUpdatedState(ratio)
    val color by rememberUpdatedState(brushColor)
    val width by rememberUpdatedState(brushWidth)
    val currentMaskWidth by rememberUpdatedState(maskWidth)
    val currentMask by rememberUpdatedState(selectedMask)
    val change by rememberUpdatedState(onChange)
    val currentLayer by rememberUpdatedState(selectedLayer)
    val selectLayer by rememberUpdatedState(onSelectLayer)

    val input = when {
        tool == EditTool.TEXT -> Modifier
            .pointerInput(source) {
                detectTapGestures { position ->
                    val frameWidth = source.frameWidth(current)
                    val frameHeight = source.frameHeight(current)
                    val view = viewport(size.width.toFloat(), size.height.toFloat(), 18.dp.toPx(), frameWidth, frameHeight, current.crop)
                    val rect = view.rect(current.crop, frameWidth, frameHeight)
                    val hit = current.layers.lastOrNull {
                        painter.bounds(it, rect.width.roundToInt(), rect.height.roundToInt())
                            .contains(position.x - rect.left, position.y - rect.top)
                    }
                    selectLayer(hit?.id ?: -1L)
                }
            }
            .pointerInput(source) {
                detectTransformGestures { _, pan, zoom, turn ->
                    val id = currentLayer
                    if (current.layers.none { it.id == id }) return@detectTransformGestures
                    val frameWidth = source.frameWidth(current)
                    val frameHeight = source.frameHeight(current)
                    val view = viewport(size.width.toFloat(), size.height.toFloat(), 18.dp.toPx(), frameWidth, frameHeight, current.crop)
                    val rect = view.rect(current.crop, frameWidth, frameHeight)
                    change(current.copy(layers = current.layers.map {
                        if (it.id != id) it else it.copy(
                            x = (it.x + pan.x / rect.width).coerceIn(0f, 1f),
                            y = (it.y + pan.y / rect.height).coerceIn(0f, 1f),
                            size = (it.size * zoom).coerceIn(0.02f, 1.5f),
                            rotation = it.rotation + turn
                        )
                    }))
                }
            }
        tool == EditTool.CROP -> Modifier.pointerInput(source) {
            var grip: Grip? = null
            var working = CropRect()
            detectDragGestures(
                onDragStart = { position ->
                    val frameWidth = source.frameWidth(current)
                    val frameHeight = source.frameHeight(current)
                    val view = viewport(size.width.toFloat(), size.height.toFloat(), 18.dp.toPx(), frameWidth, frameHeight, CropRect())
                    val rect = view.rect(current.crop, frameWidth, frameHeight)
                    val reach = 32.dp.toPx()
                    val inRows = position.y > rect.top - reach && position.y < rect.bottom + reach
                    val inColumns = position.x > rect.left - reach && position.x < rect.right + reach
                    val left = inRows && abs(position.x - rect.left) < reach
                    val right = !left && inRows && abs(position.x - rect.right) < reach
                    val top = inColumns && abs(position.y - rect.top) < reach
                    val bottom = !top && inColumns && abs(position.y - rect.bottom) < reach
                    working = current.crop
                    grip = when {
                        left || right || top || bottom -> Grip(left, top, right, bottom)
                        rect.contains(position) -> Grip(true, true, true, true)
                        else -> null
                    }
                },
                onDrag = { pointer, amount ->
                    val active = grip ?: return@detectDragGestures
                    pointer.consume()
                    val frameWidth = source.frameWidth(current)
                    val frameHeight = source.frameHeight(current)
                    val view = viewport(size.width.toFloat(), size.height.toFloat(), 18.dp.toPx(), frameWidth, frameHeight, CropRect())
                    working = resize(
                        working,
                        active,
                        amount.x / (frameWidth * view.scale),
                        amount.y / (frameHeight * view.scale),
                        currentRatio?.let { it * frameHeight / frameWidth }
                    )
                    change(current.copy(crop = working))
                }
            )
        }
        tool == EditTool.DOODLE || tool == EditTool.MASK -> Modifier.pointerInput(source, tool) {
            awaitEachGesture {
                val down = awaitFirstDown()
                if (tool == EditTool.MASK && currentMask !in current.masks.indices) return@awaitEachGesture
                val frameWidth = source.frameWidth(current)
                val frameHeight = source.frameHeight(current)
                val view = viewport(size.width.toFloat(), size.height.toFloat(), 18.dp.toPx(), frameWidth, frameHeight, current.crop)
                val inverse = android.graphics.Matrix()
                PhotoRenderer.straighten(current.angle, frameWidth.toFloat(), frameHeight.toFloat()).invert(inverse)
                fun toPoint(position: Offset): EditPoint {
                    val point = floatArrayOf((position.x - view.x) / view.scale, (position.y - view.y) / view.scale)
                    inverse.mapPoints(point)
                    return EditPoint(point[0] / frameWidth, point[1] / frameHeight)
                }
                val before = current.strokes
                val points = mutableListOf(toPoint(down.position))
                val maskIndex = currentMask
                val maskBefore = current.masks.getOrNull(maskIndex)
                val strokeWidth = if (tool == EditTool.MASK) currentMaskWidth else width
                fun publish() {
                    val stroke = EditStroke(color, strokeWidth, points.toList())
                    if (tool == EditTool.MASK) {
                        val mask = maskBefore ?: return
                        val masks = current.masks.toMutableList()
                        masks[maskIndex] = mask.copy(strokes = mask.strokes + stroke)
                        change(current.copy(masks = masks))
                    } else {
                        change(current.copy(strokes = before + stroke))
                    }
                }
                publish()
                drag(down.id) { pointer ->
                    points.add(toPoint(pointer.position))
                    publish()
                    pointer.consume()
                }
            }
        }
        tool == EditTool.BLUR && state.blurMode == BlurMode.BRUSH -> Modifier.pointerInput(source, tool, state.blurMode) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val frameWidth = source.frameWidth(current)
                val frameHeight = source.frameHeight(current)
                val view = viewport(size.width.toFloat(), size.height.toFloat(), 18.dp.toPx(), frameWidth, frameHeight, current.crop)
                val inverse = android.graphics.Matrix()
                PhotoRenderer.straighten(current.angle, frameWidth.toFloat(), frameHeight.toFloat()).invert(inverse)
                fun toPoint(position: Offset): EditPoint {
                    val point = floatArrayOf((position.x - view.x) / view.scale, (position.y - view.y) / view.scale)
                    inverse.mapPoints(point)
                    return EditPoint(point[0] / frameWidth, point[1] / frameHeight)
                }
                val before = current.blurStrokes
                val points = mutableListOf(toPoint(down.position))
                fun publish() = change(
                    current.copy(blurStrokes = before + BlurStroke(width, points.toList()))
                )
                publish()
                drag(down.id) { pointer ->
                    points.add(toPoint(pointer.position))
                    publish()
                    pointer.consume()
                }
            }
        }
        tool == EditTool.BLUR && state.blurMode == BlurMode.RADIAL -> Modifier.pointerInput(source, tool, state.blurMode) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val frameWidth = source.frameWidth(current)
                val frameHeight = source.frameHeight(current)
                val view = viewport(size.width.toFloat(), size.height.toFloat(), 18.dp.toPx(), frameWidth, frameHeight, current.crop)
                val inverse = android.graphics.Matrix()
                PhotoRenderer.straighten(current.angle, frameWidth.toFloat(), frameHeight.toFloat()).invert(inverse)
                fun updateCenter(position: Offset) {
                    val point = floatArrayOf((position.x - view.x) / view.scale, (position.y - view.y) / view.scale)
                    inverse.mapPoints(point)
                    change(
                        current.copy(
                            blurCenterX = (point[0] / frameWidth).coerceIn(0f, 1f),
                            blurCenterY = (point[1] / frameHeight).coerceIn(0f, 1f)
                        )
                    )
                }
                updateCenter(down.position)
                drag(down.id) { pointer ->
                    updateCenter(pointer.position)
                    pointer.consume()
                }
            }
        }
        else -> Modifier
    }

    Canvas(modifier = Modifier.fillMaxSize().then(input)) {
        val frameWidth = source.frameWidth(state)
        val frameHeight = source.frameHeight(state)
        val cropping = tool == EditTool.CROP
        val shown = if (cropping) CropRect() else state.crop
        val view = viewport(size.width, size.height, 18.dp.toPx(), frameWidth, frameHeight, shown)
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            native.save()
            native.translate(view.x, view.y)
            native.scale(view.scale, view.scale)
            native.clipRect(
                shown.left * frameWidth,
                shown.top * frameHeight,
                shown.right * frameWidth,
                shown.bottom * frameHeight
            )
            PhotoRenderer.draw(
                canvas = native,
                source = source,
                state = state,
                adjustedBitmap = adjustedBitmap,
                blurredBitmap = blurredBitmap,
                brushBlurredBitmap = brushBlurredBitmap
            )
            native.restore()
            if (!cropping && state.layers.isNotEmpty()) {
                val rect = view.rect(state.crop, frameWidth, frameHeight)
                native.save()
                native.translate(rect.left, rect.top)
                native.clipRect(0f, 0f, rect.width, rect.height)
                painter.draw(native, rect.width.roundToInt(), rect.height.roundToInt(), state.layers, 0L)
                native.restore()
            }
        }

        if (tool == EditTool.TEXT) {
            val rect = view.rect(state.crop, frameWidth, frameHeight)
            state.layers.firstOrNull { it.id == selectedLayer }?.let { layer ->
                val box = painter.bounds(layer, rect.width.roundToInt(), rect.height.roundToInt())
                drawRect(
                    Color.White,
                    topLeft = Offset(rect.left + box.left - 6f, rect.top + box.top - 6f),
                    size = Size(box.width() + 12f, box.height() + 12f),
                    style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)))
                )
            }
        }

        // Show active local adjustment mask overlay
        if (tool == EditTool.MASK) {
            state.masks.getOrNull(selectedMask)?.strokes?.forEach { stroke ->
                val maskPath = Path()
                stroke.points.forEachIndexed { index, point ->
                    val position = Offset(
                        view.x + point.x * frameWidth * view.scale,
                        view.y + point.y * frameHeight * view.scale
                    )
                    if (index == 0) maskPath.moveTo(position.x, position.y)
                    else maskPath.lineTo(position.x, position.y)
                }
                if (stroke.points.size == 1) {
                    val point = stroke.points.first()
                    maskPath.lineTo(
                        view.x + point.x * frameWidth * view.scale + 0.1f,
                        view.y + point.y * frameHeight * view.scale
                    )
                }
                drawPath(
                    maskPath,
                    Color(0x88FF3B30),
                    style = Stroke(
                        width = stroke.width * min(frameWidth, frameHeight) * view.scale,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }

        // Show subtle focus circle while adjusting radial blur
        if (tool == EditTool.BLUR && state.blurMode == BlurMode.RADIAL) {
            val point = floatArrayOf(state.blurCenterX * frameWidth, state.blurCenterY * frameHeight)
            PhotoRenderer.straighten(state.angle, frameWidth.toFloat(), frameHeight.toFloat()).mapPoints(point)
            val center = Offset(view.x + point[0] * view.scale, view.y + point[1] * view.scale)
            val outer = state.blurFocusRadius * max(frameWidth, frameHeight) * view.scale
            drawCircle(Color(0xAAFFFFFF), radius = outer * 0.35f, center = center, style = Stroke(1.5.dp.toPx()))
            drawCircle(Color(0x55FFFFFF), radius = outer, center = center, style = Stroke(1.dp.toPx()))
            drawCircle(Color.White, radius = 4.dp.toPx(), center = center)
        }

        if (!cropping) return@Canvas

        val full = view.rect(CropRect(), frameWidth, frameHeight)
        val rect = view.rect(state.crop, frameWidth, frameHeight)
        val shade = Color(0xA6000000)
        drawRect(shade, full.topLeft, Size(full.width, rect.top - full.top))
        drawRect(shade, Offset(full.left, rect.bottom), Size(full.width, full.bottom - rect.bottom))
        drawRect(shade, Offset(full.left, rect.top), Size(rect.left - full.left, rect.height))
        drawRect(shade, Offset(rect.right, rect.top), Size(full.right - rect.right, rect.height))

        val grid = Color(0x55FFFFFF)
        for (column in 1 until 6) {
            val x = rect.left + rect.width * column / 6
            drawLine(grid, Offset(x, rect.top), Offset(x, rect.bottom), 1f)
        }
        for (row in 1 until 3) {
            val y = rect.top + rect.height * row / 3
            drawLine(grid, Offset(rect.left, y), Offset(rect.right, y), 1f)
        }
        drawRect(Color(0xAAFFFFFF), rect.topLeft, rect.size, style = Stroke(1.dp.toPx()))

        val arm = 20.dp.toPx()
        val thick = 4.dp.toPx()
        listOf(rect.left to 1f, rect.right to -1f).forEach { (x, sx) ->
            listOf(rect.top to 1f, rect.bottom to -1f).forEach { (y, sy) ->
                drawLine(Color.White, Offset(x - sx * thick / 2, y), Offset(x + sx * arm, y), thick)
                drawLine(Color.White, Offset(x, y - sy * thick / 2), Offset(x, y + sy * arm), thick)
            }
        }
        listOf(rect.top, rect.bottom).forEach { y ->
            drawLine(Color.White, Offset(rect.center.x - arm / 2, y), Offset(rect.center.x + arm / 2, y), thick)
        }
        listOf(rect.left, rect.right).forEach { x ->
            drawLine(Color.White, Offset(x, rect.center.y - arm / 2), Offset(x, rect.center.y + arm / 2), thick)
        }
    }
}

@Composable
private fun ColorPaletteSheet(
    initialColor: Color,
    onDismiss: () -> Unit,
    onSelect: (Color) -> Unit
) {
    val initialHsv = remember(initialColor) {
        FloatArray(3).also { AndroidColor.colorToHSV(initialColor.toArgb(), it) }
    }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember { mutableFloatStateOf(initialHsv[1]) }
    var value by remember { mutableFloatStateOf(initialHsv[2]) }
    val selectedColor = remember(hue, sat, value) {
        Color(AndroidColor.HSVToColor(floatArrayOf(hue, sat, value)))
    }
    var hexText by remember { mutableStateOf(String.format(Locale.US, "%06X", selectedColor.toArgb() and 0xFFFFFF)) }

    fun setFromColor(color: Color) {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(color.toArgb(), hsv)
        hue = hsv[0]
        sat = hsv[1]
        value = hsv[2]
        hexText = String.format(Locale.US, "%06X", color.toArgb() and 0xFFFFFF)
    }

    FolioSheet(onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Color palette", color = FolioText, fontSize = 19.sp, modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(selectedColor)
                    .border(1.5.dp, Color(0xFF777777), CircleShape)
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(FolioField)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("#", color = FolioSubtle, fontSize = 14.sp)
                BasicTextField(
                    value = hexText,
                    onValueChange = { raw ->
                        val cleaned = raw.uppercase(Locale.US).filter { it in "0123456789ABCDEF" }.take(6)
                        hexText = cleaned
                        if (cleaned.length == 6) {
                            runCatching { AndroidColor.parseColor("#$cleaned") }.getOrNull()?.let { parsed ->
                                val hsv = FloatArray(3)
                                AndroidColor.colorToHSV(parsed, hsv)
                                hue = hsv[0]
                                sat = hsv[1]
                                value = hsv[2]
                            }
                        }
                    },
                    singleLine = true,
                    textStyle = TextStyle(color = FolioText, fontSize = 14.sp),
                    cursorBrush = SolidColor(FolioBlue),
                    modifier = Modifier.width(68.dp)
                )
            }
        }

        // Interactive 2D Saturation × Value picker
        val pureHueColor = remember(hue) { Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f))) }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .clip(RoundedCornerShape(16.dp))
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        sat = (pos.x / size.width).coerceIn(0f, 1f)
                        value = (1f - pos.y / size.height).coerceIn(0f, 1f)
                        val argb = AndroidColor.HSVToColor(floatArrayOf(hue, sat, value))
                        hexText = String.format(Locale.US, "%06X", argb and 0xFFFFFF)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        sat = (change.position.x / size.width).coerceIn(0f, 1f)
                        value = (1f - change.position.y / size.height).coerceIn(0f, 1f)
                        val argb = AndroidColor.HSVToColor(floatArrayOf(hue, sat, value))
                        hexText = String.format(Locale.US, "%06X", argb and 0xFFFFFF)
                    }
                }
        ) {
            drawRect(Brush.horizontalGradient(listOf(Color.White, pureHueColor)))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            val thumb = Offset(sat * size.width, (1f - value) * size.height)
            drawCircle(Color.White, radius = 10.dp.toPx(), center = thumb, style = Stroke(2.5.dp.toPx()))
            drawCircle(Color.Black.copy(alpha = 0.45f), radius = 12.dp.toPx(), center = thumb, style = Stroke(1.dp.toPx()))
        }

        Spacer(Modifier.height(14.dp))

        // Hue rainbow bar
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .clip(CircleShape)
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        hue = ((pos.x / size.width) * 360f).coerceIn(0f, 360f)
                        val argb = AndroidColor.HSVToColor(floatArrayOf(hue, sat, value))
                        hexText = String.format(Locale.US, "%06X", argb and 0xFFFFFF)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        hue = ((change.position.x / size.width) * 360f).coerceIn(0f, 360f)
                        val argb = AndroidColor.HSVToColor(floatArrayOf(hue, sat, value))
                        hexText = String.format(Locale.US, "%06X", argb and 0xFFFFFF)
                    }
                }
        ) {
            drawRect(
                Brush.horizontalGradient(
                    listOf(
                        Color(0xFFFF0000),
                        Color(0xFFFFFF00),
                        Color(0xFF00FF00),
                        Color(0xFF00FFFF),
                        Color(0xFF0000FF),
                        Color(0xFFFF00FF),
                        Color(0xFFFF0000)
                    )
                )
            )
            val tx = (hue / 360f) * size.width
            drawCircle(Color.White, radius = size.height / 2f - 2.dp.toPx(), center = Offset(tx, size.height / 2f), style = Stroke(3.dp.toPx()))
        }

        Spacer(Modifier.height(14.dp))

        // Curated swatch grid (5 x 5)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            paletteColors.chunked(5).forEach { rowColors ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    rowColors.forEach { swatch ->
                        val active = swatch.toArgb() == selectedColor.toArgb()
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    if (active) 3.dp else 1.dp,
                                    if (active) FolioBlue else Color(0xFF555555),
                                    CircleShape
                                )
                                .clickable { setFromColor(swatch) }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SheetButton("CANCEL", FolioBlue, Modifier.weight(1f), onDismiss)
            Box(modifier = Modifier.width(1.dp).height(24.dp).background(Color(0xFF444444)))
            SheetButton("APPLY", FolioBlue, Modifier.weight(1f)) { onSelect(selectedColor) }
        }
    }
}

@Composable
private fun AngleRuler(angle: Float, onAngle: (Float) -> Unit, modifier: Modifier = Modifier) {
    val current by rememberUpdatedState(angle)
    val change by rememberUpdatedState(onAngle)
    val measurer = rememberTextMeasurer()
    Canvas(
        modifier = modifier
            .height(44.dp)
            .clipToBounds()
            .pointerInput(Unit) {
                var value = 0f
                detectHorizontalDragGestures(onDragStart = { value = current }) { pointer, amount ->
                    pointer.consume()
                    value = (value - amount / 6.dp.toPx()).coerceIn(-45f, 45f)
                    change(if (abs(value) < 0.6f) 0f else value)
                }
            }
    ) {
        val step = 6.dp.toPx()
        val center = size.width / 2f
        for (degree in -45..45) {
            val x = center + (degree - angle) * step
            if (x < 0f || x > size.width) continue
            val fade = (1f - abs(x - center) / center).coerceIn(0.15f, 1f)
            drawLine(
                Color.White.copy(alpha = fade * 0.6f),
                Offset(x, size.height - 14.dp.toPx()),
                Offset(x, size.height - 4.dp.toPx()),
                1.dp.toPx()
            )
            if (degree % 10 == 0) {
                val label = measurer.measure(degree.toString(), TextStyle(fontSize = 12.sp))
                drawText(label, Color.White.copy(alpha = fade), Offset(x - label.size.width / 2f, 4.dp.toPx()))
            }
        }
        drawLine(Color.White, Offset(center, size.height - 20.dp.toPx()), Offset(center, size.height), 2.dp.toPx())
    }
}

@Composable
private fun AspectChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val tint = if (selected) Color.Black else FolioText
    Column(
        modifier = Modifier.width(66.dp).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(if (selected) Color(0xFFD6D6D6) else Color(0xFF2A2A2A)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier.size(22.dp).border(1.5.dp, tint, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center
            ) {
                val mark = when (label) {
                    "Custom" -> "…"
                    "Full screen" -> "↕"
                    else -> label
                }
                Text(mark, color = tint, fontSize = if (label.contains(':')) 8.sp else 12.sp, maxLines = 1)
            }
        }
        Text(label, color = if (selected) FolioText else FolioSubtle, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun Pill(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) Color.Black else FolioText,
        fontSize = 14.sp,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Color(0xFFD6D6D6) else Color(0xFF2A2A2A))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 9.dp)
    )
}

@Composable
private fun AdjustmentPill(label: String, selected: Boolean, modified: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Color(0xFFD6D6D6) else Color(0xFF2A2A2A))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        if (modified) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (selected) Color.Black else FolioBlue)
            )
        }
        Text(
            label,
            color = if (selected) Color.Black else FolioText,
            fontSize = 14.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun FilterStrip(source: EditSource, selected: Look, onSelect: (Look) -> Unit) {
    val thumbnail = remember(source) {
        val bitmap = source.bitmap
        val scale = 160f / maxOf(bitmap.width, bitmap.height)
        Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
            true
        ).asImageBitmap()
    }
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Look.entries.forEach { preset ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onSelect(preset) }) {
                Image(
                    bitmap = thumbnail,
                    contentDescription = preset.label,
                    contentScale = ContentScale.Crop,
                    colorFilter = ColorFilter.colorMatrix(
                        ColorMatrix(preset.matrix())
                    ),
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(2.dp, if (preset == selected) FolioBlue else Color.Transparent, RoundedCornerShape(10.dp))
                )
                Text(preset.label, color = if (preset == selected) FolioBlue else FolioText, fontSize = 12.sp)
            }
        }
    }
}
