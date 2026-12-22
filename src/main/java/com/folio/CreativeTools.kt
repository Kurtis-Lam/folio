package com.folio

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

enum class CollageLayout(val label: String) {
    GRID("Auto Grid"),
    SIDE_BY_SIDE("Side by Side"),
    FEATURED_TOP("Featured Top"),
    STRIP("Film Strip")
}

enum class CollageAspect(val label: String, val width: Int, val height: Int) {
    SQUARE("1:1", 1600, 1600),
    PORTRAIT("4:5", 1440, 1800),
    LANDSCAPE("16:9", 1920, 1080)
}

enum class MovieTransition(val label: String) {
    CROSSFADE("Crossfade"),
    KEN_BURNS("Ken Burns"),
    SLIDE("Slide")
}

object CollageMaker {

    suspend fun createCollage(
        context: Context,
        items: List<MediaItem>,
        layout: CollageLayout = CollageLayout.GRID,
        aspect: CollageAspect = CollageAspect.SQUARE,
        spacingPx: Int = 24,
        cornerRadiusPx: Float = 28f,
        backgroundColor: Int = Color.parseColor("#11161E")
    ): Result<Uri> = withContext(Dispatchers.IO) {
        if (items.size < 2) {
            return@withContext Result.failure(IllegalArgumentException("Select at least 2 photos"))
        }
        val selected = items.take(6)
        val outBitmap = Bitmap.createBitmap(aspect.width, aspect.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBitmap)
        canvas.drawColor(backgroundColor)

        val rects = computeCellRects(
            count = selected.size,
            layout = layout,
            width = aspect.width,
            height = aspect.height,
            spacing = spacingPx
        )

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        for (i in selected.indices) {
            val rect = rects[i]
            val bmp = AiIndexRepository.decodeScaledBitmap(context, selected[i].uri, 1200) ?: continue
            try {
                drawCenterCroppedRounded(canvas, bmp, rect, cornerRadiusPx, paint)
            } finally {
                bmp.recycle()
            }
        }

        return@withContext try {
            val fileName = "Folio_Collage_${System.currentTimeMillis()}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Folio/Collages")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext Result.failure(IllegalStateException("Unable to save collage"))

            context.contentResolver.openOutputStream(uri)?.use { out ->
                outBitmap.compress(Bitmap.CompressFormat.JPEG, 94, out)
            }
            outBitmap.recycle()

            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            Result.success(uri)
        } catch (e: Exception) {
            outBitmap.recycle()
            Result.failure(e)
        }
    }

    private fun computeCellRects(
        count: Int,
        layout: CollageLayout,
        width: Int,
        height: Int,
        spacing: Int
    ): List<RectF> {
        val rects = mutableListOf<RectF>()
        val s = spacing.toFloat()
        when (layout) {
            CollageLayout.SIDE_BY_SIDE -> {
                val cellW = (width - s * (count + 1)) / count
                val cellH = height - s * 2
                for (i in 0 until count) {
                    val left = s + i * (cellW + s)
                    rects += RectF(left, s, left + cellW, s + cellH)
                }
            }
            CollageLayout.STRIP -> {
                val cellW = width - s * 2
                val cellH = (height - s * (count + 1)) / count
                for (i in 0 until count) {
                    val top = s + i * (cellH + s)
                    rects += RectF(s, top, s + cellW, top + cellH)
                }
            }
            CollageLayout.FEATURED_TOP -> {
                val topH = (height - s * 3) * 0.62f
                val bottomH = (height - s * 3) - topH
                rects += RectF(s, s, width - s, s + topH)
                val bottomCount = count - 1
                val cellW = (width - s * (bottomCount + 1)) / bottomCount
                val topY = s * 2 + topH
                for (i in 0 until bottomCount) {
                    val left = s + i * (cellW + s)
                    rects += RectF(left, topY, left + cellW, topY + bottomH)
                }
            }
            CollageLayout.GRID -> {
                val cols = if (count <= 2) 2 else if (count <= 4) 2 else 3
                val rows = ceil(count / cols.toFloat()).toInt()
                val cellW = (width - s * (cols + 1)) / cols
                val cellH = (height - s * (rows + 1)) / rows
                for (i in 0 until count) {
                    val r = i / cols
                    val c = i % cols
                    val left = s + c * (cellW + s)
                    val top = s + r * (cellH + s)
                    rects += RectF(left, top, left + cellW, top + cellH)
                }
            }
        }
        return rects
    }

    private fun drawCenterCroppedRounded(
        canvas: Canvas,
        bitmap: Bitmap,
        dest: RectF,
        cornerRadius: Float,
        paint: Paint
    ) {
        val bw = bitmap.width.toFloat()
        val bh = bitmap.height.toFloat()
        val scale = max(dest.width() / bw, dest.height() / bh)
        val srcW = (dest.width() / scale).toInt().coerceIn(1, bitmap.width)
        val srcH = (dest.height() / scale).toInt().coerceIn(1, bitmap.height)
        val srcLeft = ((bitmap.width - srcW) / 2).coerceAtLeast(0)
        val srcTop = ((bitmap.height - srcH) / 2).coerceAtLeast(0)
        val srcRect = Rect(srcLeft, srcTop, srcLeft + srcW, srcTop + srcH)

        canvas.save()
        val clipPath = Path().apply {
            addRoundRect(dest, cornerRadius, cornerRadius, Path.Direction.CW)
        }
        canvas.clipPath(clipPath)
        canvas.drawBitmap(bitmap, srcRect, dest, paint)
        canvas.restore()
    }
}

object MovieMaker {

    suspend fun createMovie(
        context: Context,
        items: List<MediaItem>,
        secondsPerPhoto: Float = 2.5f,
        transition: MovieTransition = MovieTransition.KEN_BURNS,
        title: String = "",
        onProgress: (Float) -> Unit = {}
    ): Result<Uri> = withContext(Dispatchers.IO) {
        val photos = items.filter { !it.isVideo }.take(20)
        if (photos.size < 2) {
            return@withContext Result.failure(IllegalArgumentException("Select at least 2 photos"))
        }

        val width = 720
        val height = 1280
        val fps = 24
        val framesPerSlide = (secondsPerPhoto * fps).toInt().coerceAtLeast(24)
        val transitionFrames = min(12, framesPerSlide / 3)
        val totalFrames = photos.size * framesPerSlide

        val bitmaps = photos.mapNotNull {
            AiIndexRepository.decodeScaledBitmap(context, it.uri, 1280)
        }
        if (bitmaps.size < 2) {
            bitmaps.forEach { it.recycle() }
            return@withContext Result.failure(IllegalStateException("Could not decode selected photos"))
        }

        val tempFile = File(context.cacheDir, "folio_movie_${System.currentTimeMillis()}.mp4")
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null

        return@withContext try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 4_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = codec.createInputSurface()
            codec.start()

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            var muxerStarted = false
            val bufferInfo = MediaCodec.BufferInfo()

            fun drainEncoder(endOfStream: Boolean) {
                val enc = codec ?: return
                val mx = muxer ?: return
                if (endOfStream) enc.signalEndOfInputStream()
                while (true) {
                    val outIdx = enc.dequeueOutputBuffer(bufferInfo, 10_000)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                trackIndex = mx.addTrack(enc.outputFormat)
                                mx.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val encoded = enc.getOutputBuffer(outIdx)
                            if (encoded != null && bufferInfo.size > 0 && muxerStarted) {
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                    encoded.position(bufferInfo.offset)
                                    encoded.limit(bufferInfo.offset + bufferInfo.size)
                                    mx.writeSampleData(trackIndex, encoded, bufferInfo)
                                }
                            }
                            enc.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 54f
                textAlign = Paint.Align.CENTER
                setShadowLayer(12f, 0f, 4f, Color.BLACK)
            }

            var rendered = 0
            for (slideIdx in bitmaps.indices) {
                val current = bitmaps[slideIdx]
                val next = if (slideIdx + 1 < bitmaps.size) bitmaps[slideIdx + 1] else null

                for (f in 0 until framesPerSlide) {
                    drainEncoder(false)
                    val canvas = inputSurface.lockCanvas(null)
                    try {
                        canvas.drawColor(Color.BLACK)
                        val slideProgress = f.toFloat() / framesPerSlide.toFloat()
                        val scale = if (transition == MovieTransition.KEN_BURNS) {
                            1.0f + 0.10f * slideProgress
                        } else {
                            1.0f
                        }

                        val inTransition = next != null && f >= framesPerSlide - transitionFrames
                        val tProgress = if (inTransition) {
                            (f - (framesPerSlide - transitionFrames)).toFloat() / transitionFrames.toFloat()
                        } else {
                            0f
                        }

                        when (transition) {
                            MovieTransition.SLIDE -> {
                                val dx = if (inTransition) -width * tProgress else 0f
                                paint.alpha = 255
                                drawFitted(canvas, current, width, height, scale, dx, paint)
                                if (inTransition && next != null) {
                                    drawFitted(canvas, next, width, height, 1f, width * (1f - tProgress), paint)
                                }
                            }
                            MovieTransition.CROSSFADE, MovieTransition.KEN_BURNS -> {
                                paint.alpha = 255
                                drawFitted(canvas, current, width, height, scale, 0f, paint)
                                if (inTransition && next != null) {
                                    paint.alpha = (tProgress * 255).toInt().coerceIn(0, 255)
                                    drawFitted(canvas, next, width, height, 1f, 0f, paint)
                                    paint.alpha = 255
                                }
                            }
                        }

                        if (slideIdx == 0 && title.isNotBlank() && f < fps * 2) {
                            canvas.drawText(title, width / 2f, height - 140f, titlePaint)
                        }
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                    }

                    rendered++
                    if (rendered % 6 == 0 || rendered == totalFrames) {
                        val pct = rendered.toFloat() / totalFrames.toFloat()
                        withContext(Dispatchers.Main) { onProgress(pct) }
                    }
                }
            }

            drainEncoder(true)
            codec.stop()
            codec.release()
            codec = null
            if (muxerStarted) muxer.stop()
            muxer.release()
            muxer = null

            // Export temp mp4 into MediaStore Movies/Folio
            val fileName = "Folio_Movie_${System.currentTimeMillis()}.mp4"
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Folio")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext Result.failure(IllegalStateException("Could not create MediaStore video"))

            context.contentResolver.openOutputStream(uri)?.use { out ->
                tempFile.inputStream().use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)

            Result.success(uri)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { codec?.release() }
            runCatching { muxer?.release() }
            bitmaps.forEach { it.recycle() }
            tempFile.delete()
        }
    }

    private fun drawFitted(
        canvas: Canvas,
        bitmap: Bitmap,
        canvasW: Int,
        canvasH: Int,
        zoom: Float,
        offsetX: Float,
        paint: Paint
    ) {
        val baseScale = max(canvasW.toFloat() / bitmap.width, canvasH.toFloat() / bitmap.height)
        val drawW = bitmap.width * baseScale * zoom
        val drawH = bitmap.height * baseScale * zoom
        val left = (canvasW - drawW) / 2f + offsetX
        val top = (canvasH - drawH) / 2f
        val dest = RectF(left, top, left + drawW, top + drawH)
        canvas.drawBitmap(bitmap, null, dest, paint)
    }
}
