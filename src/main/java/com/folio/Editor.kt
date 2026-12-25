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
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val preset: FilterPreset = FilterPreset.NONE
)

enum class FilterPreset(val label: String) {
    NONE("Original"),
    VIVID("Vivid"),
    WARM("Warm"),
    COOL("Cool"),
    MONO("Mono")
}

object InAppPhotoEditor {

    fun buildColorMatrix(adj: PhotoAdjustments): ColorMatrix {
        val cm = ColorMatrix()

        // Saturation
        val sat = ColorMatrix().apply {
            setSaturation(if (adj.preset == FilterPreset.MONO) 0f else adj.saturation)
        }
        cm.postConcat(sat)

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
}

internal data class EditPoint(val x: Float, val y: Float)

internal data class EditStroke(val mosaic: Boolean, val color: Int, val width: Float, val points: List<EditPoint>)

internal data class LocalAdjustmentMask(
    val strokes: List<EditStroke> = emptyList(),
    val adjustments: PhotoAdjustments = PhotoAdjustments()
)

internal data class CropRect(val left: Float = 0f, val top: Float = 0f, val right: Float = 1f, val bottom: Float = 1f)

internal data class EditState(
    val turns: Int = 0,
    val flipped: Boolean = false,
    val angle: Float = 0f,
    val crop: CropRect = CropRect(),
    val adjustments: PhotoAdjustments = PhotoAdjustments(),
    val retouch: Boolean = false,
    val strokes: List<EditStroke> = emptyList(),
    val masks: List<LocalAdjustmentMask> = emptyList()
) {
    fun rotatedLeft(): EditState = copy(
        turns = (turns + 3) % 4,
        crop = CropRect(crop.top, 1f - crop.right, crop.bottom, 1f - crop.left),
        strokes = strokes.map { stroke -> stroke.copy(points = stroke.points.map { EditPoint(it.y, 1f - it.x) }) },
        masks = masks.map { mask ->
            mask.copy(strokes = mask.strokes.map { stroke ->
                stroke.copy(points = stroke.points.map { EditPoint(it.y, 1f - it.x) })
            })
        }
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
        }
    )
}

internal class EditSource(val bitmap: Bitmap) {
    val pixelated: Bitmap = Bitmap.createScaledBitmap(
        bitmap,
        (bitmap.width * MOSAIC_CELLS / max(bitmap.width, bitmap.height)).coerceAtLeast(1),
        (bitmap.height * MOSAIC_CELLS / max(bitmap.width, bitmap.height)).coerceAtLeast(1),
        true
    )

    val retouch: ColorMatrix by lazy { autoLevels(bitmap) }

    fun frameWidth(state: EditState): Int = if (state.turns % 2 == 0) bitmap.width else bitmap.height

    fun frameHeight(state: EditState): Int = if (state.turns % 2 == 0) bitmap.height else bitmap.width

    private companion object {
        const val MOSAIC_CELLS = 56
    }
}

private fun autoLevels(bitmap: Bitmap): ColorMatrix {
    val small = Bitmap.createScaledBitmap(bitmap, 96, 96, true)
    val pixels = IntArray(96 * 96)
    small.getPixels(pixels, 0, 96, 0, 0, 96, 96)
    val levels = pixels.map { (Color.red(it) * 299 + Color.green(it) * 587 + Color.blue(it) * 114) / 1000 }.sorted()
    val low = levels[levels.size / 100]
    val high = levels[levels.size * 99 / 100]
    val gain = (255f / (high - low).coerceAtLeast(1)).coerceIn(1f, 1.4f)
    val shift = -low * gain * 0.8f
    val matrix = ColorMatrix(
        floatArrayOf(
            gain, 0f, 0f, 0f, shift,
            0f, gain, 0f, 0f, shift,
            0f, 0f, gain, 0f, shift,
            0f, 0f, 0f, 1f, 0f
        )
    )
    matrix.postConcat(ColorMatrix().apply { setSaturation(1.12f) })
    return matrix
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

    fun draw(canvas: Canvas, source: EditSource, state: EditState) {
        val bitmap = source.bitmap
        val width = source.frameWidth(state).toFloat()
        val height = source.frameHeight(state).toFloat()
        val color = InAppPhotoEditor.buildColorMatrix(state.adjustments)
        if (state.retouch) color.postConcat(source.retouch)
        val filter = ColorMatrixColorFilter(color)
        val orientation = orientation(bitmap, state, width, height)

        canvas.save()
        canvas.concat(straighten(state.angle, width, height))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { colorFilter = filter }
        canvas.drawBitmap(bitmap, orientation, paint)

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
                canvas.drawBitmap(bitmap, orientation, localPaint)
                canvas.restore()
            }
        }

        val mosaicShader = BitmapShader(source.pixelated, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(
                Matrix().apply {
                    setScale(
                        bitmap.width.toFloat() / source.pixelated.width,
                        bitmap.height.toFloat() / source.pixelated.height
                    )
                    postConcat(orientation)
                }
            )
        }
        state.strokes.forEach { stroke ->
            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = stroke.width * min(width, height)
                isFilterBitmap = false
                if (stroke.mosaic) {
                    shader = mosaicShader
                    colorFilter = filter
                } else {
                    this.color = stroke.color
                }
            }
            val path = Path()
            stroke.points.forEachIndexed { index, point ->
                if (index == 0) path.moveTo(point.x * width, point.y * height)
                else path.lineTo(point.x * width, point.y * height)
            }
            if (stroke.points.size == 1) {
                path.lineTo(stroke.points[0].x * width + 0.1f, stroke.points[0].y * height)
            }
            canvas.drawPath(path, line)
        }
        canvas.restore()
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
                val source = EditSource(decode(context, item.uri, 6000))
                val frameWidth = source.frameWidth(state)
                val frameHeight = source.frameHeight(state)
                val left = (state.crop.left * frameWidth).roundToInt()
                val top = (state.crop.top * frameHeight).roundToInt()
                val width = ((state.crop.right - state.crop.left) * frameWidth).roundToInt().coerceAtLeast(1)
                val height = ((state.crop.bottom - state.crop.top) * frameHeight).roundToInt().coerceAtLeast(1)
                val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(output)
                canvas.translate(-left.toFloat(), -top.toFloat())
                PhotoRenderer.draw(canvas, source, state)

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
