package com.folio

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class CurvePoint(val x: Float, val y: Float)

data class ToneCurve(val points: List<CurvePoint> = listOf(CurvePoint(0f, 0f), CurvePoint(1f, 1f))) {
    val isIdentity get() = points.all { abs(it.x - it.y) < 0.002f }

    fun lut(): IntArray {
        val sorted = points.sortedBy { it.x }
        val n = sorted.size
        if (n < 2) return IntArray(256) { it }
        val slopes = FloatArray(n - 1) {
            (sorted[it + 1].y - sorted[it].y) / (sorted[it + 1].x - sorted[it].x).coerceAtLeast(0.001f)
        }
        val tangents = FloatArray(n) {
            when (it) {
                0 -> slopes[0]
                n - 1 -> slopes[n - 2]
                else -> if (slopes[it - 1] * slopes[it] <= 0f) 0f else (slopes[it - 1] + slopes[it]) / 2f
            }
        }
        for (i in slopes.indices) {
            if (slopes[i] == 0f) {
                tangents[i] = 0f
                tangents[i + 1] = 0f
            } else {
                val a = tangents[i] / slopes[i]
                val b = tangents[i + 1] / slopes[i]
                val length = sqrt(a * a + b * b)
                if (length > 3f) {
                    tangents[i] = 3f / length * a * slopes[i]
                    tangents[i + 1] = 3f / length * b * slopes[i]
                }
            }
        }
        return IntArray(256) { level ->
            val x = level / 255f
            val y = when {
                x <= sorted.first().x -> sorted.first().y
                x >= sorted.last().x -> sorted.last().y
                else -> {
                    var k = 0
                    while (k < n - 2 && x > sorted[k + 1].x) k++
                    val h = (sorted[k + 1].x - sorted[k].x).coerceAtLeast(0.001f)
                    val t = (x - sorted[k].x) / h
                    val t2 = t * t
                    val t3 = t2 * t
                    (2 * t3 - 3 * t2 + 1) * sorted[k].y + (t3 - 2 * t2 + t) * h * tangents[k] +
                        (-2 * t3 + 3 * t2) * sorted[k + 1].y + (t3 - t2) * h * tangents[k + 1]
                }
            }
            (y * 255f).roundToInt().coerceIn(0, 255)
        }
    }
}

enum class CurveChannel(val label: String) { MASTER("RGB"), RED("Red"), GREEN("Green"), BLUE("Blue") }

data class ToneCurves(
    val master: ToneCurve = ToneCurve(),
    val red: ToneCurve = ToneCurve(),
    val green: ToneCurve = ToneCurve(),
    val blue: ToneCurve = ToneCurve()
) {
    val isIdentity get() = master.isIdentity && red.isIdentity && green.isIdentity && blue.isIdentity

    fun get(channel: CurveChannel) = when (channel) {
        CurveChannel.MASTER -> master
        CurveChannel.RED -> red
        CurveChannel.GREEN -> green
        CurveChannel.BLUE -> blue
    }

    fun set(channel: CurveChannel, curve: ToneCurve) = when (channel) {
        CurveChannel.MASTER -> copy(master = curve)
        CurveChannel.RED -> copy(red = curve)
        CurveChannel.GREEN -> copy(green = curve)
        CurveChannel.BLUE -> copy(blue = curve)
    }
}

enum class HslBand(val label: String, val hue: Float, val swatch: Long) {
    RED("Red", 0f, 0xFFE53935),
    ORANGE("Orange", 30f, 0xFFFB8C00),
    YELLOW("Yellow", 60f, 0xFFFDD835),
    GREEN("Green", 120f, 0xFF43A047),
    AQUA("Aqua", 180f, 0xFF00ACC1),
    BLUE("Blue", 225f, 0xFF1E88E5),
    PURPLE("Purple", 275f, 0xFF8E24AA),
    MAGENTA("Magenta", 320f, 0xFFD81B60)
}

data class HslShift(val hue: Float = 0f, val saturation: Float = 0f, val luminance: Float = 0f) {
    val isZero get() = hue == 0f && saturation == 0f && luminance == 0f
}

data class HslMix(val shifts: List<HslShift> = List(HslBand.entries.size) { HslShift() }) {
    val isZero get() = shifts.all { it.isZero }
    fun get(band: HslBand) = shifts[band.ordinal]
    fun set(band: HslBand, shift: HslShift) = HslMix(shifts.toMutableList().also { it[band.ordinal] = shift })
}

internal fun applyHslMix(pixels: IntArray, mix: HslMix) {
    if (mix.isZero) return
    val bands = HslBand.entries
    val table = Array(360) { degree ->
        var index = bands.indexOfLast { it.hue <= degree }
        if (index < 0) index = bands.lastIndex
        val next = (index + 1) % bands.size
        val from = bands[index].hue
        val to = if (next == 0) 360f else bands[next].hue
        val t = ((degree - from) / (to - from)).coerceIn(0f, 1f)
        val smooth = t * t * (3 - 2 * t)
        val a = mix.shifts[index]
        val b = mix.shifts[next]
        floatArrayOf(
            a.hue + (b.hue - a.hue) * smooth,
            a.saturation + (b.saturation - a.saturation) * smooth,
            a.luminance + (b.luminance - a.luminance) * smooth
        )
    }
    for (i in pixels.indices) {
        val p = pixels[i]
        val r = (p shr 16 and 0xFF) / 255f
        val g = (p shr 8 and 0xFF) / 255f
        val b = (p and 0xFF) / 255f
        val high = max(r, max(g, b))
        val low = min(r, min(g, b))
        val delta = high - low
        if (delta < 0.012f) continue
        var hue = when (high) {
            r -> 60f * ((g - b) / delta)
            g -> 60f * ((b - r) / delta + 2f)
            else -> 60f * ((r - g) / delta + 4f)
        }
        if (hue < 0f) hue += 360f
        val light = (high + low) / 2f
        var saturation = delta / (1f - abs(2f * light - 1f)).coerceAtLeast(0.001f)
        val shift = table[hue.toInt().coerceIn(0, 359)]
        val weight = min(1f, delta * 4f)
        val newHue = ((hue + shift[0] * 30f * weight) % 360f + 360f) % 360f
        saturation = (saturation * (1f + shift[1] * weight)).coerceIn(0f, 1f)
        val newLight = (light + shift[2] * 0.25f * weight).coerceIn(0f, 1f)
        val chroma = (1f - abs(2f * newLight - 1f)) * saturation
        val x = chroma * (1f - abs(newHue / 60f % 2f - 1f))
        val m = newLight - chroma / 2f
        var nr = 0f
        var ng = 0f
        var nb = 0f
        when ((newHue / 60f).toInt()) {
            0 -> { nr = chroma; ng = x }
            1 -> { nr = x; ng = chroma }
            2 -> { ng = chroma; nb = x }
            3 -> { ng = x; nb = chroma }
            4 -> { nr = x; nb = chroma }
            else -> { nr = chroma; nb = x }
        }
        pixels[i] = (p and -0x1000000) or
            (((nr + m) * 255f + 0.5f).toInt().coerceIn(0, 255) shl 16) or
            (((ng + m) * 255f + 0.5f).toInt().coerceIn(0, 255) shl 8) or
            ((nb + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
    }
}

internal fun applyLevelsAndCurves(pixels: IntArray, whites: Float, blacks: Float, curves: ToneCurves) {
    if (whites == 0f && blacks == 0f && curves.isIdentity) return
    val level = IntArray(256) { value ->
        val x = value / 255f
        val y = x + blacks / 100f * 0.22f * (1f - x) * (1f - x) * (1f - x) + whites / 100f * 0.22f * x * x * x
        (y * 255f).roundToInt().coerceIn(0, 255)
    }
    val master = curves.master.lut()
    val red = curves.red.lut()
    val green = curves.green.lut()
    val blue = curves.blue.lut()
    val r = IntArray(256) { master[red[level[it]]] }
    val g = IntArray(256) { master[green[level[it]]] }
    val b = IntArray(256) { master[blue[level[it]]] }
    for (i in pixels.indices) {
        val p = pixels[i]
        pixels[i] = (p and -0x1000000) or (r[p shr 16 and 0xFF] shl 16) or (g[p shr 8 and 0xFF] shl 8) or b[p and 0xFF]
    }
}

internal fun applyGrain(pixels: IntArray, width: Int, height: Int, amount: Float) {
    if (amount <= 0f) return
    val cell = max(1f, max(width, height) / 1600f)
    val strength = amount / 100f * 46f
    for (y in 0 until height) {
        val gy = (y / cell).toInt()
        for (x in 0 until width) {
            var seed = (x / cell).toInt() * 374761393 + gy * 668265263
            seed = (seed xor (seed ushr 13)) * 1274126177
            val noise = ((seed ushr 8 and 0xFF) / 255f - 0.5f) * strength
            val i = y * width + x
            val p = pixels[i]
            val r = ((p shr 16 and 0xFF) + noise).toInt().coerceIn(0, 255)
            val g = ((p shr 8 and 0xFF) + noise).toInt().coerceIn(0, 255)
            val b = ((p and 0xFF) + noise).toInt().coerceIn(0, 255)
            pixels[i] = (p and -0x1000000) or (r shl 16) or (g shl 8) or b
        }
    }
}

internal class Histogram(val red: IntArray, val green: IntArray, val blue: IntArray)

internal fun histogramOf(pixels: IntArray, bins: Int = 64): Histogram {
    val red = IntArray(bins)
    val green = IntArray(bins)
    val blue = IntArray(bins)
    for (p in pixels) {
        if (p ushr 24 < 128) continue
        red[(p shr 16 and 0xFF) * bins / 256]++
        green[(p shr 8 and 0xFF) * bins / 256]++
        blue[(p and 0xFF) * bins / 256]++
    }
    return Histogram(red, green, blue)
}

internal class AutoEnhance(
    val exposure: Float,
    val contrast: Float,
    val whites: Float,
    val blacks: Float,
    val shadows: Float,
    val warmth: Float,
    val tint: Float,
    val vibrance: Float
)

internal fun autoEnhance(pixels: IntArray): AutoEnhance {
    val levels = IntArray(256)
    var sumR = 0L
    var sumG = 0L
    var sumB = 0L
    var total = 0
    for (p in pixels) {
        if (p ushr 24 < 128) continue
        val r = p shr 16 and 0xFF
        val g = p shr 8 and 0xFF
        val b = p and 0xFF
        levels[(r * 54 + g * 183 + b * 19) shr 8]++
        sumR += r
        sumG += g
        sumB += b
        total++
    }
    if (total == 0) return AutoEnhance(0f, 1f, 0f, 0f, 0f, 0f, 0f, 0f)
    fun percentile(fraction: Float): Int {
        var seen = 0
        for (i in 0..255) {
            seen += levels[i]
            if (seen >= total * fraction) return i
        }
        return 255
    }
    val low = percentile(0.01f) / 255f
    val middle = percentile(0.5f) / 255f
    val high = percentile(0.99f) / 255f
    val exposure = (kotlin.math.ln(0.46f / middle.coerceIn(0.08f, 0.85f)) / kotlin.math.ln(2f) * 0.45f).coerceIn(-0.6f, 0.9f)
    val spread = (high - low).coerceAtLeast(0.2f)
    val contrast = (1f + (0.86f - spread) * 0.35f).coerceIn(0.95f, 1.2f)
    val whites = ((0.96f - high) * 180f).coerceIn(-30f, 45f)
    val blacks = ((0.03f - low) * 180f).coerceIn(-40f, 20f)
    val shadows = ((0.34f - middle) * 90f).coerceIn(0f, 28f)
    val meanR = sumR.toFloat() / total
    val meanG = sumG.toFloat() / total
    val meanB = sumB.toFloat() / total
    val warmth = ((meanB - meanR) / 255f * 90f).coerceIn(-14f, 14f)
    val tint = ((meanG - (meanR + meanB) / 2f) / 255f * 90f).coerceIn(-10f, 10f)
    return AutoEnhance(exposure, contrast, whites, blacks, shadows, warmth, tint, 16f)
}
