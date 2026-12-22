package com.folio

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class EditorLaunchResult {
    LAUNCHED_HUAWEI_EDITOR,
    LAUNCHED_SYSTEM_EDITOR,
    UNAVAILABLE
}

object HuaweiEditorBridge {
    private val huaweiPhotoEditorPackages = listOf(
        "com.huawei.photos",
        "com.android.gallery3d",
        "com.huawei.gallery.editor"
    )

    private val huaweiVideoEditorPackages = listOf(
        "com.huawei.videoeditor",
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
    val rotationDegrees: Int = 0,
    val brightness: Float = 0f,    // -100..100
    val contrast: Float = 1f,      // 0.5..1.8
    val saturation: Float = 1f,    // 0..2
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

    suspend fun saveEditedCopy(
        context: Context,
        source: MediaItem,
        adj: PhotoAdjustments
    ): Result<Uri> = withContext(Dispatchers.IO) {
        try {
            val decoded = context.contentResolver.openInputStream(source.uri)?.use {
                BitmapFactory.decodeStream(it)
            } ?: return@withContext Result.failure(IllegalStateException("Unable to decode image"))

            val rotated = if (adj.rotationDegrees % 360 != 0) {
                val matrix = Matrix().apply { postRotate(adj.rotationDegrees.toFloat()) }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            val output = Bitmap.createBitmap(rotated.width, rotated.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(buildColorMatrix(adj))
            }
            canvas.drawBitmap(rotated, 0f, 0f, paint)
            rotated.recycle()

            val fileName = "Folio_Edit_${System.currentTimeMillis()}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Folio/Edited")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }

            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext Result.failure(IllegalStateException("Failed to create MediaStore entry"))

            context.contentResolver.openOutputStream(uri)?.use { out ->
                output.compress(Bitmap.CompressFormat.JPEG, 94, out)
            }
            output.recycle()

            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            Result.success(uri)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
