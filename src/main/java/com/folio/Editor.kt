package com.folio

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class EditorLaunchResult {
    LAUNCHED_HUAWEI_EDITOR,
    LAUNCHED_SYSTEM_EDITOR,
    UNAVAILABLE
}

object HuaweiEditorBridge {
    const val PETAL_CLIP_PACKAGE = "com.huawei.videoeditor"

    private val huaweiPhotoEditorPackages = listOf(
        "com.huawei.photos",
        "com.android.gallery3d",
        "com.huawei.gallery.editor"
    )

    private val huaweiVideoEditorPackages = listOf(
        PETAL_CLIP_PACKAGE,
        "com.huawei.photos",
        "com.android.gallery3d"
    )

    fun hasHuaweiEditor(context: Context, isVideo: Boolean = false): Boolean {
        val pm = context.packageManager
        val mime = if (isVideo) "video/*" else "image/*"
        val candidates = if (isVideo) huaweiVideoEditorPackages else huaweiPhotoEditorPackages
        for (pkg in candidates) {
            val intent = Intent(Intent.ACTION_EDIT).apply {
                setPackage(pkg)
                type = mime
            }
            if (pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null) {
                return true
            }
        }
        return false
    }

    fun launchHuaweiPhotoEditor(context: Context, item: MediaItem): Boolean {
        val pm = context.packageManager
        for (pkg in huaweiPhotoEditorPackages) {
            val intent = Intent(Intent.ACTION_EDIT).apply {
                setDataAndType(item.uri, item.mimeType)
                setPackage(pkg)
                addFlags(
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                        Intent.FLAG_ACTIVITY_NEW_TASK
                )
            }
            if (pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null) {
                return try {
                    context.startActivity(intent)
                    true
                } catch (_: Exception) {
                    continue
                }
            }
        }
        return false
    }

    fun launchPetalClip(context: Context, item: MediaItem): Boolean {
        val pm = context.packageManager
        val editIntent = Intent(Intent.ACTION_EDIT).apply {
            setDataAndType(item.uri, item.mimeType)
            setPackage(PETAL_CLIP_PACKAGE)
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_ACTIVITY_NEW_TASK
            )
        }
        if (pm.resolveActivity(editIntent, PackageManager.MATCH_DEFAULT_ONLY) != null) {
            if (runCatching { context.startActivity(editIntent) }.isSuccess) return true
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType
            putExtra(Intent.EXTRA_STREAM, item.uri)
            setPackage(PETAL_CLIP_PACKAGE)
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_ACTIVITY_NEW_TASK
            )
        }
        if (pm.resolveActivity(sendIntent, PackageManager.MATCH_DEFAULT_ONLY) != null) {
            if (runCatching { context.startActivity(sendIntent) }.isSuccess) return true
        }
        return false
    }

    fun launchEditor(context: Context, item: MediaItem): EditorLaunchResult {
        val pm = context.packageManager
        val candidates = if (item.isVideo) huaweiVideoEditorPackages else huaweiPhotoEditorPackages

        // 1. Prefer Huawei's built-in EMUI/HarmonyOS Gallery or Video Editor
        for (pkg in candidates) {
            val intent = Intent(Intent.ACTION_EDIT).apply {
                setDataAndType(item.uri, item.mimeType)
                setPackage(pkg)
                addFlags(
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                        Intent.FLAG_ACTIVITY_NEW_TASK
                )
            }
            if (pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null) {
                return try {
                    context.startActivity(intent)
                    EditorLaunchResult.LAUNCHED_HUAWEI_EDITOR
                } catch (_: Exception) {
                    continue
                }
            }
        }

        // 2. Fall back to any installed system editor supporting ACTION_EDIT
        val fallback = Intent(Intent.ACTION_EDIT).apply {
            setDataAndType(item.uri, item.mimeType)
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        if (pm.resolveActivity(fallback, PackageManager.MATCH_DEFAULT_ONLY) != null) {
            return try {
                val chooser = Intent.createChooser(fallback, "Edit with").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
                EditorLaunchResult.LAUNCHED_SYSTEM_EDITOR
            } catch (_: Exception) {
                EditorLaunchResult.UNAVAILABLE
            }
        }

        return EditorLaunchResult.UNAVAILABLE
    }
}

data class PhotoAdjustments(
    val brightness: Float = 0f,
    val exposure: Float = 0f,
    val contrast: Float = 1f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val clarity: Float = 0f,
    val dehaze: Float = 0f,
    val saturation: Float = 1f,
    val vibrance: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val fade: Float = 0f,
    val sharpness: Float = 0f,
    val vignette: Float = 0f,
    val preset: FilterPreset = FilterPreset.NONE
) {
    val needsPixelPass: Boolean
        get() = highlights != 0f ||
            shadows != 0f ||
            clarity != 0f ||
            dehaze != 0f ||
            vibrance != 0f ||
            sharpness != 0f
}

enum class FilterPreset(val label: String) {
    NONE("Original"),
    VIVID("Vivid"),
    WARM("Warm"),
    COOL("Cool"),
    MONO("Mono")
}

internal enum class BlurMode(val label: String) {
    WHOLE("Whole"),
    RADIAL("Radial"),
    BRUSH("Brush")
}

object InAppPhotoEditor {

    fun buildColorMatrix(adj: PhotoAdjustments): ColorMatrix {
        val cm = ColorMatrix()

        // Saturation
        val sat = ColorMatrix().apply {
            setSaturation(if (adj.preset == FilterPreset.MONO) 0f else adj.saturation)
        }
        cm.postConcat(sat)

        // Exposure (in EV stops)
        if (adj.exposure != 0f) {
            val gain = 2.0.pow(adj.exposure.toDouble()).toFloat()
            cm.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        gain, 0f, 0f, 0f, 0f,
                        0f, gain, 0f, 0f, 0f,
                        0f, 0f, gain, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }

        // Contrast & Brightness
        val c = adj.contrast
        val translate = (-0.5f * c + 0.5f) * 255f + adj.brightness
        val cb = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, translate,
                0f, c, 0f, 0f, translate,
                0f, 0f, c, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(cb)

        // Warmth (temperature: amber / blue balance)
        if (adj.warmth != 0f) {
            val w = adj.warmth / 100f
            cm.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        1f + 0.12f * w, 0f, 0f, 0f, 12f * w,
                        0f, 1f + 0.02f * w, 0f, 0f, 3f * w,
                        0f, 0f, 1f - 0.12f * w, 0f, -12f * w,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }

        // Tint (green / magenta balance)
        if (adj.tint != 0f) {
            val t = adj.tint / 100f
            cm.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        1f + 0.05f * t, 0f, 0f, 0f, 6f * t,
                        0f, 1f - 0.10f * t, 0f, 0f, -8f * t,
                        0f, 0f, 1f + 0.05f * t, 0f, 6f * t,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }

        // Fade (lift blacks for a matte look)
        if (adj.fade > 0f) {
            val f = (adj.fade / 100f).coerceIn(0f, 1f)
            val scale = 1f - 0.28f * f
            val lift = 52f * f
            cm.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        scale, 0f, 0f, 0f, lift,
                        0f, scale, 0f, 0f, lift,
                        0f, 0f, scale, 0f, lift,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }

        // Preset tint
        when (adj.preset) {
            FilterPreset.VIVID -> {
                cm.postConcat(ColorMatrix().apply { setSaturation(1.35f) })
            }
            FilterPreset.WARM -> {
                cm.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.08f, 0f, 0f, 0f, 8f,
                            0f, 1.02f, 0f, 0f, 2f,
                            0f, 0f, 0.90f, 0f, -6f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            FilterPreset.COOL -> {
                cm.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            0.92f, 0f, 0f, 0f, -4f,
                            0f, 1.01f, 0f, 0f, 0f,
                            0f, 0f, 1.12f, 0f, 10f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            else -> Unit
        }
        return cm
    }

    fun applyToneAndSharpness(source: Bitmap, adj: PhotoAdjustments): Bitmap {
        if (!adj.needsPixelPass) return source
        val w = source.width
        val h = source.height
        val count = w * h
        val pixels = IntArray(count)
        val working = if (source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }
        working.getPixels(pixels, 0, w, 0, 0, w, h)
        if (working !== source) working.recycle()

        // 1. Dehaze (Dark Channel Prior atmospheric haze removal / mist addition)
        if (adj.dehaze != 0f && w >= 2 && h >= 2) {
            applyDehaze(pixels, w, h, adj.dehaze)
        }

        // 2. Highlights, Shadows, Vibrance
        val doHighlights = adj.highlights != 0f
        val doShadows = adj.shadows != 0f
        val doVibrance = adj.vibrance != 0f
        val hlAmt = (adj.highlights / 100f) * 85f
        val shAmt = (adj.shadows / 100f) * 95f
        val vibAmt = (adj.vibrance / 100f) * 0.9f

        if (doHighlights || doShadows || doVibrance) {
            for (i in 0 until count) {
                val p = pixels[i]
                val a = p ushr 24 and 0xFF
                var r = (p ushr 16 and 0xFF).toFloat()
                var g = (p ushr 8 and 0xFF).toFloat()
                var b = (p and 0xFF).toFloat()

                if (doHighlights || doShadows) {
                    val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                    var shift = 0f
                    if (doHighlights && lum > 0.45f) {
                        val hw = ((lum - 0.45f) / 0.55f).coerceIn(0f, 1f)
                        shift += hlAmt * hw * hw
                    }
                    if (doShadows && lum < 0.55f) {
                        val sw = ((0.55f - lum) / 0.55f).coerceIn(0f, 1f)
                        shift += shAmt * sw * sw
                    }
                    r += shift
                    g += shift
                    b += shift
                }

                if (doVibrance) {
                    val maxC = max(r, max(g, b))
                    val minC = min(r, min(g, b))
                    val sat = ((maxC - minC) / 255f).coerceIn(0f, 1f)
                    val avg = (r + g + b) / 3f
                    val boost = 1f + vibAmt * (1f - sat)
                    r = avg + (r - avg) * boost
                    g = avg + (g - avg) * boost
                    b = avg + (b - avg) * boost
                }

                val ri = r.roundToInt().coerceIn(0, 255)
                val gi = g.roundToInt().coerceIn(0, 255)
                val bi = b.roundToInt().coerceIn(0, 255)
                pixels[i] = (a shl 24) or (ri shl 16) or (gi shl 8) or bi
            }
        }

        // 3. Clarity (midtone local contrast)
        if (adj.clarity != 0f && w >= 3 && h >= 3) {
            applyClarity(pixels, w, h, adj.clarity)
        }

        // 4. Sharpness (fine-detail unsharp mask)
        if (adj.sharpness > 0f && w >= 3 && h >= 3) {
            val amount = (adj.sharpness / 100f) * 1.4f
            val copy = pixels.copyOf()
            for (y in 1 until h - 1) {
                val row = y * w
                val prev = row - w
                val next = row + w
                for (x in 1 until w - 1) {
                    val i = row + x
                    val c = copy[i]
                    val a = c ushr 24 and 0xFF
                    val cr = c ushr 16 and 0xFF
                    val cg = c ushr 8 and 0xFF
                    val cb = c and 0xFF

                    val n1 = copy[i - 1]
                    val n2 = copy[i + 1]
                    val n3 = copy[prev + x]
                    val n4 = copy[next + x]

                    val avgR = ((n1 ushr 16 and 0xFF) + (n2 ushr 16 and 0xFF) + (n3 ushr 16 and 0xFF) + (n4 ushr 16 and 0xFF)) * 0.25f
                    val avgG = ((n1 ushr 8 and 0xFF) + (n2 ushr 8 and 0xFF) + (n3 ushr 8 and 0xFF) + (n4 ushr 8 and 0xFF)) * 0.25f
                    val avgB = ((n1 and 0xFF) + (n2 and 0xFF) + (n3 and 0xFF) + (n4 and 0xFF)) * 0.25f

                    val ri = (cr + (cr - avgR) * amount).roundToInt().coerceIn(0, 255)
                    val gi = (cg + (cg - avgG) * amount).roundToInt().coerceIn(0, 255)
                    val bi = (cb + (cb - avgB) * amount).roundToInt().coerceIn(0, 255)
                    pixels[i] = (a shl 24) or (ri shl 16) or (gi shl 8) or bi
                }
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyDehaze(pixels: IntArray, w: Int, h: Int, dehaze: Float) {
        val count = w * h
        // Estimate atmospheric light from the brightest 0.5% of the dark channel
        val hist = IntArray(256)
        for (i in 0 until count) {
            val p = pixels[i]
            val r = p ushr 16 and 0xFF
            val g = p ushr 8 and 0xFF
            val b = p and 0xFF
            hist[min(r, min(g, b))]++
        }
        val topTarget = max(1, count / 200)
        var acc = 0
        var threshold = 255
        for (v in 255 downTo 0) {
            acc += hist[v]
            threshold = v
            if (acc >= topTarget) break
        }

        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var topCount = 0
        for (i in 0 until count) {
            val p = pixels[i]
            val r = p ushr 16 and 0xFF
            val g = p ushr 8 and 0xFF
            val b = p and 0xFF
            if (min(r, min(g, b)) >= threshold) {
                sumR += r
                sumG += g
                sumB += b
                topCount++
            }
        }
        val ar = if (topCount > 0) (sumR.toFloat() / topCount).coerceIn(200f, 255f) else 240f
        val ag = if (topCount > 0) (sumG.toFloat() / topCount).coerceIn(200f, 255f) else 240f
        val ab = if (topCount > 0) (sumB.toFloat() / topCount).coerceIn(200f, 255f) else 240f

        if (dehaze < 0f) {
            // Negative dehaze: add a smooth atmospheric veil
            val alpha = (-dehaze / 100f).coerceIn(0f, 1f) * 0.65f
            val invAlpha = 1f - alpha
            val addR = ar * alpha
            val addG = ag * alpha
            val addB = ab * alpha
            for (i in 0 until count) {
                val p = pixels[i]
                val a = p ushr 24 and 0xFF
                val r = ((p ushr 16 and 0xFF) * invAlpha + addR).roundToInt().coerceIn(0, 255)
                val g = ((p ushr 8 and 0xFF) * invAlpha + addG).roundToInt().coerceIn(0, 255)
                val b = ((p and 0xFF) * invAlpha + addB).roundToInt().coerceIn(0, 255)
                pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
            return
        }

        // Positive dehaze: compute smoothed dark-channel haze map on a downsampled grid
        val longest = max(w, h)
        val scale = min(1f, 320f / longest)
        val dw = (w * scale).roundToInt().coerceAtLeast(2)
        val dh = (h * scale).roundToInt().coerceAtLeast(2)
        val smallDark = IntArray(dw * dh)
        val invAr = 1f / ar
        val invAg = 1f / ag
        val invAb = 1f / ab

        for (sy in 0 until dh) {
            val y = ((sy + 0.5f) * h / dh).toInt().coerceIn(0, h - 1)
            val row = y * w
            val dRow = sy * dw
            for (sx in 0 until dw) {
                val x = ((sx + 0.5f) * w / dw).toInt().coerceIn(0, w - 1)
                val p = pixels[row + x]
                val nr = (p ushr 16 and 0xFF) * invAr
                val ng = (p ushr 8 and 0xFF) * invAg
                val nb = (p and 0xFF) * invAb
                smallDark[dRow + sx] = (min(nr, min(ng, nb)) * 1000f).roundToInt().coerceIn(0, 1000)
            }
        }

        val radius = max(2, min(8, min(dw, dh) / 6))
        val temp = IntArray(dw * dh)
        repeat(2) {
            boxBlurScalarHorizontal(smallDark, temp, dw, dh, radius)
            boxBlurScalarVertical(temp, smallDark, dw, dh, radius)
        }

        val omega = (dehaze / 100f).coerceIn(0f, 1f) * 0.85f
        val xScale = (dw - 1).toFloat() / max(1, w - 1)
        val yScale = (dh - 1).toFloat() / max(1, h - 1)

        for (y in 0 until h) {
            val fy = y * yScale
            val y0 = fy.toInt().coerceIn(0, dh - 1)
            val y1 = min(y0 + 1, dh - 1)
            val wy = fy - y0
            val r0 = y0 * dw
            val r1 = y1 * dw
            val row = y * w
            for (x in 0 until w) {
                val fx = x * xScale
                val x0 = fx.toInt().coerceIn(0, dw - 1)
                val x1 = min(x0 + 1, dw - 1)
                val wx = fx - x0

                val top = smallDark[r0 + x0] + (smallDark[r0 + x1] - smallDark[r0 + x0]) * wx
                val bot = smallDark[r1 + x0] + (smallDark[r1 + x1] - smallDark[r1 + x0]) * wx
                val haze = (top + (bot - top) * wy) * 0.001f
                val t = (1f - omega * haze).coerceAtLeast(0.22f)
                val invT = 1f / t

                val p = pixels[row + x]
                val a = p ushr 24 and 0xFF
                val r = (((p ushr 16 and 0xFF) - ar) * invT + ar).roundToInt().coerceIn(0, 255)
                val g = (((p ushr 8 and 0xFF) - ag) * invT + ag).roundToInt().coerceIn(0, 255)
                val b = (((p and 0xFF) - ab) * invT + ab).roundToInt().coerceIn(0, 255)
                pixels[row + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
    }

    private fun applyClarity(pixels: IntArray, w: Int, h: Int, clarity: Float) {
        val longest = max(w, h)
        val scale = min(1f, 512f / longest)
        val dw = (w * scale).roundToInt().coerceAtLeast(2)
        val dh = (h * scale).roundToInt().coerceAtLeast(2)
        val smallLum = IntArray(dw * dh)

        for (sy in 0 until dh) {
            val y = ((sy + 0.5f) * h / dh).toInt().coerceIn(0, h - 1)
            val row = y * w
            val dRow = sy * dw
            for (sx in 0 until dw) {
                val x = ((sx + 0.5f) * w / dw).toInt().coerceIn(0, w - 1)
                val p = pixels[row + x]
                val r = p ushr 16 and 0xFF
                val g = p ushr 8 and 0xFF
                val b = p and 0xFF
                smallLum[dRow + sx] = (0.299f * r + 0.587f * g + 0.114f * b).roundToInt()
            }
        }

        val radius = max(2, min(7, min(dw, dh) / 8))
        val temp = IntArray(dw * dh)
        repeat(2) {
            boxBlurScalarHorizontal(smallLum, temp, dw, dh, radius)
            boxBlurScalarVertical(temp, smallLum, dw, dh, radius)
        }

        val strength = (clarity / 100f).coerceIn(-1f, 1f) * 1.15f
        val xScale = (dw - 1).toFloat() / max(1, w - 1)
        val yScale = (dh - 1).toFloat() / max(1, h - 1)

        for (y in 0 until h) {
            val fy = y * yScale
            val y0 = fy.toInt().coerceIn(0, dh - 1)
            val y1 = min(y0 + 1, dh - 1)
            val wy = fy - y0
            val r0 = y0 * dw
            val r1 = y1 * dw
            val row = y * w
            for (x in 0 until w) {
                val fx = x * xScale
                val x0 = fx.toInt().coerceIn(0, dw - 1)
                val x1 = min(x0 + 1, dw - 1)
                val wx = fx - x0

                val top = smallLum[r0 + x0] + (smallLum[r0 + x1] - smallLum[r0 + x0]) * wx
                val bot = smallLum[r1 + x0] + (smallLum[r1 + x1] - smallLum[r1 + x0]) * wx
                val blurLum = top + (bot - top) * wy

                val p = pixels[row + x]
                val a = p ushr 24 and 0xFF
                val r = (p ushr 16 and 0xFF).toFloat()
                val g = (p ushr 8 and 0xFF).toFloat()
                val b = (p and 0xFF).toFloat()

                val lum = 0.299f * r + 0.587f * g + 0.114f * b
                val t = (lum / 255f).coerceIn(0f, 1f)
                val midWeight = (4f * t * (1f - t)).coerceIn(0.15f, 1f)
                val delta = (lum - blurLum) * strength * midWeight

                val ri = (r + delta).roundToInt().coerceIn(0, 255)
                val gi = (g + delta).roundToInt().coerceIn(0, 255)
                val bi = (b + delta).roundToInt().coerceIn(0, 255)
                pixels[row + x] = (a shl 24) or (ri shl 16) or (gi shl 8) or bi
            }
        }
    }

    private fun boxBlurScalarHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int) {
        val window = radius * 2 + 1
        for (y in 0 until h) {
            val row = y * w
            var sum = 0
            for (dx in -radius..radius) {
                sum += src[row + dx.coerceIn(0, w - 1)]
            }
            for (x in 0 until w) {
                dst[row + x] = sum / window
                val outVal = src[row + (x - radius).coerceIn(0, w - 1)]
                val inVal = src[row + (x + radius + 1).coerceIn(0, w - 1)]
                sum += inVal - outVal
            }
        }
    }

    private fun boxBlurScalarVertical(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int) {
        val window = radius * 2 + 1
        for (x in 0 until w) {
            var sum = 0
            for (dy in -radius..radius) {
                sum += src[dy.coerceIn(0, h - 1) * w + x]
            }
            for (y in 0 until h) {
                dst[y * w + x] = sum / window
                val outVal = src[(y - radius).coerceIn(0, h - 1) * w + x]
                val inVal = src[(y + radius + 1).coerceIn(0, h - 1) * w + x]
                sum += inVal - outVal
            }
        }
    }

    /**
     * Fast separable 3-pass box blur approximating a smooth Gaussian blur in O(w*h).
     * Scales down proportionally for large images so even heavy blurs render quickly.
     */
    fun blurBitmap(source: Bitmap, amount: Float): Bitmap {
        val norm = (amount / 100f).coerceIn(0f, 1f)
        if (norm <= 0.005f) return source

        val longest = max(source.width, source.height).coerceAtLeast(1)
        val targetMaxSide = (640f - norm * 420f).roundToInt().coerceIn(200, min(longest, 640))
        val scale = targetMaxSide.toFloat() / longest
        val w = (source.width * scale).roundToInt().coerceAtLeast(1)
        val h = (source.height * scale).roundToInt().coerceAtLeast(1)

        val scaled = Bitmap.createScaledBitmap(source, w, h, true)
        val argb = if (scaled.config == Bitmap.Config.ARGB_8888) {
            scaled
        } else {
            val copy = scaled.copy(Bitmap.Config.ARGB_8888, false)
            if (scaled !== source) scaled.recycle()
            copy
        }

        val pixels = IntArray(w * h)
        argb.getPixels(pixels, 0, w, 0, 0, w, h)
        if (argb !== source) argb.recycle()

        val radius = (1f + norm * 9f).roundToInt().coerceIn(1, min(10, max(w, h) / 2))
        val temp = IntArray(w * h)

        repeat(3) {
            boxBlurHorizontal(pixels, temp, w, h, radius)
            boxBlurVertical(temp, pixels, w, h, radius)
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int) {
        val window = radius * 2 + 1
        for (y in 0 until h) {
            val row = y * w
            var sumA = 0
            var sumR = 0
            var sumG = 0
            var sumB = 0
            for (dx in -radius..radius) {
                val px = src[row + dx.coerceIn(0, w - 1)]
                sumA += px ushr 24 and 0xFF
                sumR += px ushr 16 and 0xFF
                sumG += px ushr 8 and 0xFF
                sumB += px and 0xFF
            }
            for (x in 0 until w) {
                dst[row + x] = ((sumA / window) shl 24) or
                    ((sumR / window) shl 16) or
                    ((sumG / window) shl 8) or
                    (sumB / window)

                val outPx = src[row + (x - radius).coerceIn(0, w - 1)]
                val inPx = src[row + (x + radius + 1).coerceIn(0, w - 1)]
                sumA += (inPx ushr 24 and 0xFF) - (outPx ushr 24 and 0xFF)
                sumR += (inPx ushr 16 and 0xFF) - (outPx ushr 16 and 0xFF)
                sumG += (inPx ushr 8 and 0xFF) - (outPx ushr 8 and 0xFF)
                sumB += (inPx and 0xFF) - (outPx and 0xFF)
            }
        }
    }

    private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int) {
        val window = radius * 2 + 1
        for (x in 0 until w) {
            var sumA = 0
            var sumR = 0
            var sumG = 0
            var sumB = 0
            for (dy in -radius..radius) {
                val px = src[dy.coerceIn(0, h - 1) * w + x]
                sumA += px ushr 24 and 0xFF
                sumR += px ushr 16 and 0xFF
                sumG += px ushr 8 and 0xFF
                sumB += px and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = ((sumA / window) shl 24) or
                    ((sumR / window) shl 16) or
                    ((sumG / window) shl 8) or
                    (sumB / window)

                val outPx = src[(y - radius).coerceIn(0, h - 1) * w + x]
                val inPx = src[(y + radius + 1).coerceIn(0, h - 1) * w + x]
                sumA += (inPx ushr 24 and 0xFF) - (outPx ushr 24 and 0xFF)
                sumR += (inPx ushr 16 and 0xFF) - (outPx ushr 16 and 0xFF)
                sumG += (inPx ushr 8 and 0xFF) - (outPx ushr 8 and 0xFF)
                sumB += (inPx and 0xFF) - (outPx and 0xFF)
            }
        }
    }
}

internal data class EditPoint(val x: Float, val y: Float)

internal data class EditStroke(val color: Int, val width: Float, val points: List<EditPoint>)

internal data class LocalAdjustmentMask(
    val strokes: List<EditStroke> = emptyList(),
    val adjustments: PhotoAdjustments = PhotoAdjustments()
)

internal data class BlurStroke(val width: Float, val points: List<EditPoint>)

internal data class CropRect(val left: Float = 0f, val top: Float = 0f, val right: Float = 1f, val bottom: Float = 1f)

internal data class EditState(
    val turns: Int = 0,
    val flipped: Boolean = false,
    val angle: Float = 0f,
    val crop: CropRect = CropRect(),
    val adjustments: PhotoAdjustments = PhotoAdjustments(),
    val strokes: List<EditStroke> = emptyList(),
    val masks: List<LocalAdjustmentMask> = emptyList(),
    val blurAmount: Float = 0f,
    val blurMode: BlurMode = BlurMode.WHOLE,
    val blurFocusRadius: Float = 0.35f,
    val blurCenterX: Float = 0.5f,
    val blurCenterY: Float = 0.5f,
    val blurStrokes: List<BlurStroke> = emptyList()
) {
    fun rotatedLeft(): EditState = copy(
        turns = (turns + 3) % 4,
        crop = CropRect(crop.top, 1f - crop.right, crop.bottom, 1f - crop.left),
        strokes = strokes.map { stroke -> stroke.copy(points = stroke.points.map { EditPoint(it.y, 1f - it.x) }) },
        masks = masks.map { mask ->
            mask.copy(strokes = mask.strokes.map { stroke ->
                stroke.copy(points = stroke.points.map { EditPoint(it.y, 1f - it.x) })
            })
        },
        blurCenterX = blurCenterY,
        blurCenterY = 1f - blurCenterX,
        blurStrokes = blurStrokes.map { stroke -> stroke.copy(points = stroke.points.map { EditPoint(it.y, 1f - it.x) }) }
    )

    fun mirrored(): EditState = copy(
        turns = (4 - turns) % 4,
        flipped = !flipped,
        angle = -angle,
        crop = CropRect(1f - crop.right, crop.top, 1f - crop.left, crop.bottom),
        strokes = strokes.map { stroke -> stroke.copy(points = stroke.points.map { EditPoint(1f - it.x, it.y) }) },
        masks = masks.map { mask ->
            mask.copy(strokes = mask.strokes.map { stroke ->
                stroke.copy(points = stroke.points.map { EditPoint(1f - it.x, it.y) })
            })
        },
        blurCenterX = 1f - blurCenterX,
        blurStrokes = blurStrokes.map { stroke -> stroke.copy(points = stroke.points.map { EditPoint(1f - it.x, it.y) }) }
    )
}

internal class EditSource(val bitmap: Bitmap) {
    fun frameWidth(state: EditState): Int = if (state.turns % 2 == 0) bitmap.width else bitmap.height

    fun frameHeight(state: EditState): Int = if (state.turns % 2 == 0) bitmap.height else bitmap.width
}

internal object PhotoRenderer {

    fun straighten(angle: Float, width: Float, height: Float): Matrix {
        val radians = Math.toRadians(abs(angle).toDouble())
        val zoom = (cos(radians) + sin(radians) * max(width / height, height / width)).toFloat()
        return Matrix().apply {
            postScale(zoom, zoom, width / 2f, height / 2f)
            postRotate(angle, width / 2f, height / 2f)
        }
    }

    private fun orientation(source: Bitmap, state: EditState, width: Float, height: Float): Matrix {
        val centerX = source.width / 2f
        val centerY = source.height / 2f
        return Matrix().apply {
            if (state.flipped) postScale(-1f, 1f, centerX, centerY)
            postRotate(state.turns * 90f, centerX, centerY)
            postTranslate(width / 2f - centerX, height / 2f - centerY)
        }
    }

    fun draw(
        canvas: Canvas,
        source: EditSource,
        state: EditState,
        adjustedBitmap: Bitmap? = null,
        blurredBitmap: Bitmap? = null,
        brushBlurredBitmap: Bitmap? = null
    ) {
        val base = adjustedBitmap ?: source.bitmap
        val width = source.frameWidth(state).toFloat()
        val height = source.frameHeight(state).toFloat()
        val color = InAppPhotoEditor.buildColorMatrix(state.adjustments)
        val filter = ColorMatrixColorFilter(color)
        val baseOrientation = orientation(base, state, width, height)

        canvas.save()
        canvas.concat(straighten(state.angle, width, height))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { colorFilter = filter }
        canvas.drawBitmap(base, baseOrientation, paint)

        // Local adjustment masks
        state.masks.forEach { mask ->
            val localColor = ColorMatrix(color.array).apply {
                postConcat(ColorMatrix(InAppPhotoEditor.buildColorMatrix(mask.adjustments).array))
            }
            val localPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(localColor)
            }
            mask.strokes.forEach { stroke ->
                val path = Path()
                stroke.points.forEachIndexed { index, point ->
                    if (index == 0) path.moveTo(point.x * width, point.y * height)
                    else path.lineTo(point.x * width, point.y * height)
                }
                if (stroke.points.size == 1) {
                    path.lineTo(stroke.points[0].x * width + 0.1f, stroke.points[0].y * height)
                }
                val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    strokeWidth = stroke.width * min(width, height)
                }
                val filledPath = Path()
                maskPaint.getFillPath(path, filledPath)
                canvas.save()
                canvas.clipPath(filledPath)
                canvas.drawBitmap(base, baseOrientation, localPaint)
                canvas.restore()
            }
        }

        // Whole or radial blur
        if (state.blurAmount > 0.5f && blurredBitmap != null && state.blurMode != BlurMode.BRUSH) {
            val blurMatrix = Matrix().apply {
                setScale(
                    base.width.toFloat() / blurredBitmap.width,
                    base.height.toFloat() / blurredBitmap.height
                )
                postConcat(baseOrientation)
            }
            if (state.blurMode == BlurMode.WHOLE) {
                canvas.drawBitmap(blurredBitmap, blurMatrix, paint)
            } else {
                val layer = canvas.saveLayer(0f, 0f, width, height, null)
                canvas.drawBitmap(blurredBitmap, blurMatrix, paint)
                val cx = state.blurCenterX * width
                val cy = state.blurCenterY * height
                val radius = (state.blurFocusRadius * max(width, height)).coerceAtLeast(1f)
                val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
                    shader = RadialGradient(
                        cx,
                        cy,
                        radius,
                        intArrayOf(Color.BLACK, Color.BLACK, Color.TRANSPARENT),
                        floatArrayOf(0f, 0.35f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawCircle(cx, cy, radius, maskPaint)
                canvas.restoreToCount(layer)
            }
        }

        // Brush blur strokes
        val activeBrushBlur = brushBlurredBitmap ?: blurredBitmap
        if (state.blurStrokes.isNotEmpty() && activeBrushBlur != null) {
            val blurShader = BitmapShader(activeBrushBlur, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(
                    Matrix().apply {
                        setScale(
                            base.width.toFloat() / activeBrushBlur.width,
                            base.height.toFloat() / activeBrushBlur.height
                        )
                        postConcat(baseOrientation)
                    }
                )
            }
            state.blurStrokes.forEach { stroke ->
                val line = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    strokeWidth = stroke.width * min(width, height)
                    shader = blurShader
                    colorFilter = filter
                }
                drawStrokePath(canvas, stroke.points, width, height, line)
            }
        }

        // Doodle strokes
        state.strokes.forEach { stroke ->
            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = stroke.width * min(width, height)
                this.color = stroke.color
            }
            drawStrokePath(canvas, stroke.points, width, height, line)
        }

        // Vignette
        if (state.adjustments.vignette > 0f) {
            val strength = (state.adjustments.vignette / 100f).coerceIn(0f, 1f)
            val edgeAlpha = (strength * 205f).roundToInt().coerceIn(0, 255)
            val vignetteRadius = max(width, height) * 0.72f
            val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    width / 2f,
                    height / 2f,
                    vignetteRadius,
                    intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(edgeAlpha, 0, 0, 0)),
                    floatArrayOf(0f, 0.42f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width, height, vignettePaint)
        }

        canvas.restore()
    }

    private fun drawStrokePath(
        canvas: Canvas,
        points: List<EditPoint>,
        width: Float,
        height: Float,
        paint: Paint
    ) {
        if (points.isEmpty()) return
        val path = Path()
        points.forEachIndexed { index, point ->
            if (index == 0) path.moveTo(point.x * width, point.y * height)
            else path.lineTo(point.x * width, point.y * height)
        }
        if (points.size == 1) {
            path.lineTo(points[0].x * width + 0.1f, points[0].y * height)
        }
        canvas.drawPath(path, paint)
    }
}

internal object PhotoExport {
    private val detailTags = listOf(
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME,
        ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
        ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
        ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_WHITE_BALANCE,
        ExifInterface.TAG_METERING_MODE
    )
    private val locationTags = listOf(
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_DATESTAMP
    )

    fun decode(context: Context, uri: Uri, maxSide: Int): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val longest = max(info.size.width, info.size.height)
            if (longest > maxSide) {
                val ratio = maxSide.toFloat() / longest
                decoder.setTargetSize(
                    (info.size.width * ratio).toInt().coerceAtLeast(1),
                    (info.size.height * ratio).toInt().coerceAtLeast(1)
                )
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }

    fun readExif(context: Context, uri: Uri): ExifInterface? {
        fun open(target: Uri) = context.contentResolver.openInputStream(target)?.use { ExifInterface(it) }
        return runCatching { open(MediaStore.setRequireOriginal(uri)) }.getOrNull()
            ?: runCatching { open(uri) }.getOrNull()
    }

    private fun copyTags(source: ExifInterface, target: ExifInterface, details: Boolean, location: Boolean) {
        val tags = (if (details) detailTags else emptyList()) + (if (location) locationTags else emptyList())
        tags.forEach { tag -> source.getAttribute(tag)?.let { target.setAttribute(tag, it) } }
        target.saveAttributes()
    }

    fun writeExif(file: File, source: ExifInterface, details: Boolean, location: Boolean) {
        runCatching { copyTags(source, ExifInterface(file), details, location) }
    }

    suspend fun save(context: Context, item: MediaItem, state: EditState, replace: Boolean): Result<Uri> =
        withContext(Dispatchers.IO) {
            var created: Uri? = null
            try {
                val raw = decode(context, item.uri, 6000)
                val source = EditSource(raw)
                val adjusted = if (state.adjustments.needsPixelPass) {
                    InAppPhotoEditor.applyToneAndSharpness(raw, state.adjustments)
                } else {
                    raw
                }
                val blurred = if (state.blurAmount > 0.5f && state.blurMode != BlurMode.BRUSH) {
                    InAppPhotoEditor.blurBitmap(adjusted, state.blurAmount)
                } else {
                    null
                }
                val brushBlur = if (state.blurStrokes.isNotEmpty()) {
                    InAppPhotoEditor.blurBitmap(adjusted, max(state.blurAmount, 55f))
                } else {
                    null
                }

                val frameWidth = source.frameWidth(state)
                val frameHeight = source.frameHeight(state)
                val left = (state.crop.left * frameWidth).roundToInt()
                val top = (state.crop.top * frameHeight).roundToInt()
                val width = ((state.crop.right - state.crop.left) * frameWidth).roundToInt().coerceAtLeast(1)
                val height = ((state.crop.bottom - state.crop.top) * frameHeight).roundToInt().coerceAtLeast(1)
                val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(output)
                canvas.translate(-left.toFloat(), -top.toFloat())
                PhotoRenderer.draw(
                    canvas = canvas,
                    source = source,
                    state = state,
                    adjustedBitmap = adjusted,
                    blurredBitmap = blurred,
                    brushBlurredBitmap = brushBlur
                )

                if (brushBlur != null && brushBlur !== adjusted && brushBlur !== blurred) brushBlur.recycle()
                if (blurred != null && blurred !== adjusted) blurred.recycle()
                if (adjusted !== raw) adjusted.recycle()
                raw.recycle()

                val png = item.mimeType == "image/png"
                val original = item.relativePath
                val directory = if (replace && (original.startsWith("DCIM/") || original.startsWith("Pictures/"))) {
                    original
                } else {
                    "${Environment.DIRECTORY_PICTURES}/Folio/Edited/"
                }
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, item.name.substringBeforeLast('.') + if (png) ".png" else ".jpg")
                    put(MediaStore.Images.Media.MIME_TYPE, if (png) "image/png" else "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, directory)
                    put(MediaStore.Images.Media.DATE_TAKEN, item.timeMs)
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Failed to create the new photo")
                created = uri
                resolver.openOutputStream(uri)?.use {
                    check(output.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 95, it))
                } ?: error("Failed to write the new photo")
                output.recycle()
                readExif(context, item.uri)?.let { exif ->
                    runCatching {
                        resolver.openFileDescriptor(uri, "rw")?.use {
                            copyTags(exif, ExifInterface(it.fileDescriptor), details = true, location = true)
                        }
                    }
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                Result.success(uri)
            } catch (e: Throwable) {
                created?.let { runCatching { context.contentResolver.delete(it, null, null) } }
                Result.failure(e)
            }
        }
}
