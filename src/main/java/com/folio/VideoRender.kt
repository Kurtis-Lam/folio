package com.folio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal data class MediaProbe(val width: Int, val height: Int, val durationMs: Long, val hasAudio: Boolean)

internal object VideoFrames {
    fun probe(context: Context, uri: String, isImage: Boolean): MediaProbe? = runCatching {
        if (isImage) {
            val bitmap = image(context, uri, 512) ?: return null
            MediaProbe(bitmap.width, bitmap.height, IMAGE_CLIP_MS, false)
        } else {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(uri))
                fun value(key: Int) = retriever.extractMetadata(key)?.toLongOrNull() ?: 0L
                var width = value(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt()
                var height = value(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt()
                val rotation = value(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION).toInt()
                if (rotation == 90 || rotation == 270) width = height.also { height = width }
                MediaProbe(
                    width.coerceAtLeast(2),
                    height.coerceAtLeast(2),
                    value(MediaMetadataRetriever.METADATA_KEY_DURATION),
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
                )
            } finally {
                retriever.release()
            }
        }
    }.getOrNull()?.takeIf { it.durationMs > 0 }

    fun audioDurationMs(context: Context, uri: String): Long = runCatching {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, Uri.parse(uri), null)
            (0 until extractor.trackCount).map { extractor.getTrackFormat(it) }
                .firstOrNull { it.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
                ?.getLong(MediaFormat.KEY_DURATION)?.div(1000) ?: 0L
        } finally {
            extractor.release()
        }
    }.getOrDefault(0L)

    fun image(context: Context, uri: String, maxSide: Int): Bitmap? = runCatching {
        val source = ImageDecoder.createSource(context.contentResolver, Uri.parse(uri))
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = min(1f, maxSide.toFloat() / max(info.size.width, info.size.height))
            if (scale < 1f) {
                decoder.setTargetSize(
                    (info.size.width * scale).toInt().coerceAtLeast(2),
                    (info.size.height * scale).toInt().coerceAtLeast(2)
                )
            }
        }.let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, false) }
    }.getOrNull()

    fun videoFrame(context: Context, uri: String, timeMs: Long, maxSide: Int, exact: Boolean = true): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, Uri.parse(uri))
            retriever.getScaledFrameAtTime(
                timeMs * 1000,
                if (exact) MediaMetadataRetriever.OPTION_CLOSEST else MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                maxSide,
                maxSide
            )
        } catch (_: Exception) {
            null
        } finally {
            retriever.release()
        }
    }

    fun thumbnails(context: Context, clip: VideoClip, size: Int): List<Bitmap> {
        if (clip.isImage) return listOfNotNull(image(context, clip.uri, size))
        val count = (clip.sourceMs / 1000).toInt().coerceIn(6, 30)
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, Uri.parse(clip.uri))
            (0 until count).mapNotNull { index ->
                val time = clip.sourceMs * (index * 2 + 1) / (count * 2)
                retriever.getScaledFrameAtTime(time * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, size, size)
            }
        } catch (_: Exception) {
            emptyList()
        } finally {
            retriever.release()
        }
    }

    fun previousFrame(context: Context, project: VideoProject, index: Int, width: Int, height: Int): Bitmap? {
        val clip = project.clips.getOrNull(index - 1) ?: return null
        if (project.clips[index].transition == VideoTransition.NONE) return null
        val side = max(width, height)
        val frame = if (clip.isImage) {
            image(context, clip.uri, side)
        } else {
            videoFrame(context, clip.uri, (clip.outMs - 40).coerceAtLeast(clip.inMs), side)
        } ?: return null
        return placeStill(frame, clip, project, width, height)
    }

    fun placeStill(source: Bitmap, clip: VideoClip, project: VideoProject, width: Int, height: Int): Bitmap {
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(project.backgroundColor)
        val frame = clip.frame
        val crop = android.graphics.Rect(
            (source.width * frame.cropLeft).toInt(),
            (source.height * frame.cropTop).toInt(),
            (source.width * frame.cropRight).toInt().coerceAtLeast(1),
            (source.height * frame.cropBottom).toInt().coerceAtLeast(1)
        )
        val turned = frame.quarterTurns % 2 != 0
        val w = if (turned) crop.height() else crop.width()
        val h = if (turned) crop.width() else crop.height()
        val fit = if (frame.fill) max(width.toFloat() / w, height.toFloat() / h) else min(width.toFloat() / w, height.toFloat() / h)
        val color = clip.color
        val matrix = ColorMatrix()
        matrix.setSaturation(1f + color.saturation)
        val contrast = 1f + color.contrast
        val shift = 127.5f * (1f - contrast) + color.brightness * 89f
        val gain = Math.pow(2.0, color.exposure * 1.5).toFloat() * contrast
        matrix.postConcat(
            ColorMatrix(
                floatArrayOf(
                    gain, 0f, 0f, 0f, shift + color.warmth * 25f,
                    0f, gain, 0f, 0f, shift,
                    0f, 0f, gain, 0f, shift - color.warmth * 25f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        matrix.postConcat(ColorMatrix(clip.look.matrix(clip.lookStrength)))
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        paint.colorFilter = ColorMatrixColorFilter(matrix)
        canvas.translate(width / 2f + frame.offsetX * width, height / 2f + frame.offsetY * height)
        canvas.rotate(frame.rotation)
        canvas.scale(fit * frame.zoom * if (frame.mirror) -1f else 1f, fit * frame.zoom * if (frame.flip) -1f else 1f)
        canvas.rotate(90f * frame.quarterTurns)
        canvas.drawBitmap(source, crop, RectF(-crop.width() / 2f, -crop.height() / 2f, crop.width() / 2f, crop.height() / 2f), paint)
        return out
    }
}

internal class OverlayPainter(private val context: Context, private val videoStepMs: Long = 100L) {
    private val images = LruCache<String, Bitmap>(8)
    private val frames = LruCache<String, Bitmap>(24)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    fun draw(canvas: Canvas, width: Int, height: Int, items: List<OverlayItem>, timeMs: Long) {
        items.filter { it.visibleAt(timeMs) }.forEach { draw(canvas, width, height, it, timeMs) }
    }

    fun bounds(item: OverlayItem, width: Int, height: Int): RectF {
        val short = min(width, height).toFloat()
        val (w, h) = when (item.kind) {
            OverlayKind.TEXT, OverlayKind.STICKER -> {
                configureText(item, short)
                val lines = item.text.ifEmpty { " " }.split('\n')
                val textWidth = lines.maxOf { paint.measureText(it) }
                textWidth to lines.size * paint.fontSpacing
            }
            OverlayKind.SHAPE -> item.size * short to item.size * short
            OverlayKind.IMAGE, OverlayKind.VIDEO -> {
                val bitmap = bitmapFor(item, item.startMs)
                val ratio = if (bitmap == null) 1f else bitmap.height.toFloat() / bitmap.width
                item.size * short to item.size * short * ratio
            }
        }
        val cx = item.x * width
        val cy = item.y * height
        return RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
    }

    private fun configureText(item: OverlayItem, short: Float) {
        val style = when {
            item.bold && item.italic -> Typeface.BOLD_ITALIC
            item.bold -> Typeface.BOLD
            item.italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        paint.reset()
        paint.flags = Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.SUBPIXEL_TEXT_FLAG
        paint.typeface = Typeface.create(item.font.family, style)
        paint.textSize = item.size * short
        paint.textAlign = Paint.Align.CENTER
    }

    private fun draw(canvas: Canvas, width: Int, height: Int, item: OverlayItem, timeMs: Long) {
        val short = min(width, height).toFloat()
        val elapsed = (timeMs - item.startMs).toFloat()
        val remaining = (item.endMs - timeMs).toFloat()
        val typingMs = max(400f, min(1800f, item.text.length * 60f))
        val intro = (elapsed / if (item.animIn == OverlayAnim.TYPE) typingMs else 400f).coerceIn(0f, 1f)
        val outro = (remaining / 400f).coerceIn(0f, 1f)
        var alpha = item.opacity
        var dx = 0f
        var dy = 0f
        var scale = 1f
        var rotation = item.rotation
        var text = item.text

        fun animate(anim: OverlayAnim, p: Float, leaving: Boolean) {
            val eased = 1f - (1f - p) * (1f - p)
            when (anim) {
                OverlayAnim.NONE -> Unit
                OverlayAnim.FADE -> alpha *= p
                OverlayAnim.RISE -> {
                    alpha *= p
                    dy += (1f - eased) * height * 0.08f * if (leaving) -1f else 1f
                }
                OverlayAnim.SLIDE -> {
                    alpha *= p
                    dx += (1f - eased) * width * 0.4f * if (leaving) 1f else -1f
                }
                OverlayAnim.POP -> {
                    val back = p - 1f
                    scale *= max(0.01f, 1f + 2.7f * back * back * back + 1.7f * back * back)
                }
                OverlayAnim.TYPE -> text = item.text.take((item.text.length * p).toInt())
                OverlayAnim.ZOOM -> {
                    alpha *= p
                    scale *= 2f - eased
                }
            }
        }
        animate(item.animIn, intro, false)
        animate(item.animOut, outro, true)

        val t = elapsed / 1000f
        when (item.loop) {
            OverlayLoop.NONE -> Unit
            OverlayLoop.PULSE -> scale *= 1f + 0.08f * sin(t * 6f)
            OverlayLoop.SHAKE -> rotation += sin(t * 24f) * 5f
            OverlayLoop.SPIN -> rotation += t * 120f
            OverlayLoop.FLOAT -> dy += sin(t * 3f) * short * 0.02f
            OverlayLoop.BLINK -> if ((t * 3f).toInt() % 2 == 1) alpha *= 0.15f
        }

        canvas.save()
        canvas.translate(item.x * width + dx, item.y * height + dy)
        canvas.rotate(rotation)
        canvas.scale(scale, scale)
        val a = (alpha.coerceIn(0f, 1f) * 255).toInt()
        when (item.kind) {
            OverlayKind.TEXT, OverlayKind.STICKER -> drawText(canvas, item, text, short, a)
            OverlayKind.SHAPE -> drawShape(canvas, item, item.size * short, a)
            OverlayKind.IMAGE, OverlayKind.VIDEO -> bitmapFor(item, timeMs)?.let { bitmap ->
                val w = item.size * short
                val h = w * bitmap.height / bitmap.width
                paint.reset()
                paint.flags = Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG
                paint.alpha = a
                canvas.drawBitmap(bitmap, null, RectF(-w / 2f, -h / 2f, w / 2f, h / 2f), paint)
            }
        }
        canvas.restore()
    }

    private fun drawText(canvas: Canvas, item: OverlayItem, text: String, short: Float, alpha: Int) {
        configureText(item, short)
        val lines = text.split('\n')
        val full = item.text.split('\n')
        val spacing = paint.fontSpacing
        val height = full.size * spacing
        val widest = full.maxOf { paint.measureText(it) }
        if (item.kind == OverlayKind.TEXT && item.backgroundColor != 0) {
            val pad = paint.textSize * 0.28f
            paint.color = item.backgroundColor
            paint.alpha = paint.alpha * alpha / 255
            canvas.drawRoundRect(
                -widest / 2f - pad * 1.6f, -height / 2f - pad * 0.5f, widest / 2f + pad * 1.6f, height / 2f + pad * 0.5f,
                pad, pad, paint
            )
        }
        lines.forEachIndexed { index, line ->
            val y = -height / 2f + index * spacing - paint.ascent()
            if (item.kind == OverlayKind.TEXT && item.outline) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = paint.textSize * 0.14f
                paint.strokeJoin = Paint.Join.ROUND
                paint.color = item.outlineColor
                paint.alpha = alpha
                canvas.drawText(line, 0f, y, paint)
                paint.style = Paint.Style.FILL
            }
            paint.color = item.color
            paint.alpha = alpha
            if (item.shadow) paint.setShadowLayer(paint.textSize * 0.12f, 0f, paint.textSize * 0.05f, (alpha / 2) shl 24)
            canvas.drawText(line, 0f, y, paint)
            paint.clearShadowLayer()
        }
    }

    private fun drawShape(canvas: Canvas, item: OverlayItem, side: Float, alpha: Int) {
        paint.reset()
        paint.flags = Paint.ANTI_ALIAS_FLAG
        paint.color = item.color
        paint.alpha = alpha
        if (item.shadow) paint.setShadowLayer(side * 0.05f, 0f, side * 0.02f, (alpha / 2) shl 24)
        val r = side / 2f
        val path = Path()
        when (item.shape) {
            OverlayShape.CIRCLE -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = side * 0.07f
                canvas.drawCircle(0f, 0f, r * 0.93f, paint)
                return
            }
            OverlayShape.BOX -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = side * 0.07f
                canvas.drawRoundRect(-r * 0.93f, -r * 0.93f, r * 0.93f, r * 0.93f, side * 0.08f, side * 0.08f, paint)
                return
            }
            OverlayShape.LINE -> {
                canvas.drawRoundRect(-r, -side * 0.04f, r, side * 0.04f, side * 0.04f, side * 0.04f, paint)
                return
            }
            OverlayShape.HEART -> {
                path.moveTo(0f, r * 0.85f)
                path.cubicTo(-r * 1.5f, -r * 0.1f, -r * 0.75f, -r * 1.2f, 0f, -r * 0.45f)
                path.cubicTo(r * 0.75f, -r * 1.2f, r * 1.5f, -r * 0.1f, 0f, r * 0.85f)
            }
            OverlayShape.STAR -> for (i in 0 until 10) {
                val radius = if (i % 2 == 0) r else r * 0.45f
                val angle = -PI / 2 + i * PI / 5
                val x = (cos(angle) * radius).toFloat()
                val y = (sin(angle) * radius).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            OverlayShape.ARROW -> {
                path.moveTo(-r, -r * 0.18f)
                path.lineTo(r * 0.25f, -r * 0.18f)
                path.lineTo(r * 0.25f, -r * 0.55f)
                path.lineTo(r, 0f)
                path.lineTo(r * 0.25f, r * 0.55f)
                path.lineTo(r * 0.25f, r * 0.18f)
                path.lineTo(-r, r * 0.18f)
            }
            OverlayShape.BUBBLE -> {
                path.addRoundRect(RectF(-r, -r * 0.72f, r, r * 0.42f), r * 0.35f, r * 0.35f, Path.Direction.CW)
                path.moveTo(-r * 0.45f, r * 0.4f)
                path.lineTo(-r * 0.6f, r * 0.85f)
                path.lineTo(-r * 0.05f, r * 0.4f)
            }
        }
        path.close()
        canvas.drawPath(path, paint)
    }

    private fun bitmapFor(item: OverlayItem, timeMs: Long): Bitmap? {
        if (item.kind == OverlayKind.IMAGE) {
            return images.get(item.uri) ?: VideoFrames.image(context, item.uri, 1280)?.also { images.put(item.uri, it) }
        }
        val local = (timeMs - item.startMs).coerceAtLeast(0L).let { if (item.sourceMs > 0) it % item.sourceMs else it }
        val step = local / videoStepMs * videoStepMs
        val key = "${item.uri}@$step"
        return frames.get(key) ?: VideoFrames.videoFrame(context, item.uri, step, 640, videoStepMs < 100)?.also { frames.put(key, it) }
    }
}
