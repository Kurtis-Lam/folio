package com.folio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

internal data class AudioAnalysis(val energy: FloatArray, val stepMs: Float, val beats: List<Long>)

internal object VideoStorage {
    private fun folder(context: Context, name: String) = File(context.filesDir, name).apply { mkdirs() }

    fun media(context: Context, prefix: String, extension: String) =
        File(folder(context, "video_media"), "${prefix}_${System.currentTimeMillis()}.$extension")

    fun saveDraft(context: Context, project: VideoProject) {
        val file = File(folder(context, "video_drafts"), "${project.id}.json")
        if (project.clips.isEmpty()) file.delete() else file.writeText(ProjectCodec.encode(project))
    }

    fun drafts(context: Context): List<VideoProject> = folder(context, "video_drafts").listFiles().orEmpty()
        .mapNotNull { file -> runCatching { ProjectCodec.decode(file.readText()) }.getOrNull() }
        .sortedByDescending { it.updatedMs }

    fun deleteDraft(context: Context, id: Long) {
        File(folder(context, "video_drafts"), "$id.json").delete()
        prune(context)
    }

    private fun prune(context: Context) {
        val used = drafts(context).flatMap { draft ->
            draft.clips.map { it.uri } + draft.audio.map { it.uri } + draft.overlays.map { it.uri }
        }.toSet()
        folder(context, "video_media").listFiles().orEmpty()
            .filter { Uri.fromFile(it).toString() !in used }
            .forEach { it.delete() }
    }
}

internal object VideoTools {
    suspend fun analyse(context: Context, uri: String): AudioAnalysis? = withContext(Dispatchers.Default) {
        runCatching {
            val energy = ArrayList<Float>()
            var sum = 0.0
            var count = 0
            var window = 882
            decode(context, uri, { ensureActive() }) { samples, rate, channels ->
                window = (rate / 50).coerceAtLeast(1) * channels
                while (samples.hasRemaining()) {
                    val value = samples.get() / 32768.0
                    sum += value * value
                    if (++count >= window) {
                        energy += sqrt(sum / count).toFloat()
                        sum = 0.0
                        count = 0
                    }
                }
            }
            val values = energy.toFloatArray()
            AudioAnalysis(values, 20f, detectBeats(values, 20f))
        }.getOrNull()
    }

    private fun decode(context: Context, uri: String, check: () -> Unit, onSamples: (java.nio.ShortBuffer, Int, Int) -> Unit) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, Uri.parse(uri), null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            while (true) {
                check()
                if (!inputDone) {
                    val index = decoder.dequeueInputBuffer(5_000)
                    if (index >= 0) {
                        val size = extractor.readSampleData(decoder.getInputBuffer(index)!!, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val output = decoder.dequeueOutputBuffer(info, 5_000)
                if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    rate = decoder.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = decoder.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (output >= 0) {
                    val buffer = decoder.getOutputBuffer(output)!!
                    buffer.position(info.offset).limit(info.offset + info.size)
                    onSamples(buffer.order(ByteOrder.nativeOrder()).asShortBuffer(), rate, channels)
                    decoder.releaseOutputBuffer(output, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        } finally {
            runCatching { codec?.stop() }
            codec?.release()
            extractor.release()
        }
    }

    suspend fun extractAudio(context: Context, uri: String, inMs: Long, outMs: Long): File? = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        val file = VideoStorage.media(context, "extracted", "m4a")
        try {
            extractor.setDataSource(context, Uri.parse(uri), null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return@withContext null
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val writer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = writer
            val output = writer.addTrack(format)
            writer.start()
            extractor.seekTo(inMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val size = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0
            val buffer = ByteBuffer.allocate(max(size, 1 shl 18))
            val info = MediaCodec.BufferInfo()
            var written = 0
            while (true) {
                val read = extractor.readSampleData(buffer, 0)
                val time = extractor.sampleTime
                if (read < 0 || time > outMs * 1000) break
                if (time >= inMs * 1000) {
                    info.set(0, read, time - inMs * 1000, MediaCodec.BUFFER_FLAG_KEY_FRAME)
                    writer.writeSampleData(output, buffer, info)
                    written++
                }
                extractor.advance()
            }
            check(written > 0)
            writer.stop()
            file
        } catch (_: Exception) {
            file.delete()
            null
        } finally {
            runCatching { muxer?.release() }
            extractor.release()
        }
    }

    suspend fun freezeFrame(context: Context, uri: String, timeMs: Long): Pair<File, Bitmap>? = withContext(Dispatchers.IO) {
        val frame = VideoFrames.videoFrame(context, uri, timeMs, 2160) ?: return@withContext null
        val file = VideoStorage.media(context, "freeze", "jpg")
        FileOutputStream(file).use { frame.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        file to frame
    }

    suspend fun reverse(context: Context, uri: String, inMs: Long, outMs: Long, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            val file = VideoStorage.media(context, "reversed", "mp4")
            var codec: MediaCodec? = null
            var muxer: MediaMuxer? = null
            var finished = false
            try {
                retriever.setDataSource(context, Uri.parse(uri))
                val frames = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toIntOrNull() ?: 0
                val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                require(frames > 1 && duration > 0) { "This video cannot be reversed" }
                val first = (inMs * frames / duration).toInt().coerceIn(0, frames - 1)
                val last = (outMs * frames / duration).toInt().coerceIn(first + 1, frames)
                val fps = (frames * 1000f / duration).coerceIn(1f, 60f)
                val sample = retriever.getFrameAtIndex(first) ?: error("This video cannot be reversed")
                val scale = min(1f, 1920f / max(sample.width, sample.height))
                val width = (sample.width * scale).toInt() / 2 * 2
                val height = (sample.height * scale).toInt() / 2 * 2
                sample.recycle()
                val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                    setInteger(MediaFormat.KEY_BIT_RATE, 12_000_000)
                    setInteger(MediaFormat.KEY_FRAME_RATE, fps.toInt().coerceAtLeast(1))
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                }
                val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                codec = encoder
                encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                val surface = encoder.createInputSurface()
                encoder.start()
                val writer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                muxer = writer
                val info = MediaCodec.BufferInfo()
                var track = -1
                var written = 0L
                fun drain(end: Boolean) {
                    if (end) encoder.signalEndOfInputStream()
                    var idle = 0
                    while (true) {
                        val index = encoder.dequeueOutputBuffer(info, 10_000)
                        if (index == MediaCodec.INFO_TRY_AGAIN_LATER) {
                            if (!end || ++idle > 300) return
                        } else if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            track = writer.addTrack(encoder.outputFormat)
                            writer.start()
                        } else if (index >= 0) {
                            val data = encoder.getOutputBuffer(index)
                            if (data != null && info.size > 0 && track >= 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                                info.presentationTimeUs = (written++ * 1_000_000 / fps).toLong()
                                writer.writeSampleData(track, data, info)
                            }
                            encoder.releaseOutputBuffer(index, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                        }
                    }
                }
                val paint = Paint(Paint.FILTER_BITMAP_FLAG)
                val target = android.graphics.Rect(0, 0, width, height)
                var end = last
                while (end > first) {
                    ensureActive()
                    val start = max(first, end - 8)
                    retriever.getFramesAtIndex(start, end - start).asReversed().forEach { frame ->
                        val canvas = surface.lockHardwareCanvas()
                        canvas.drawBitmap(frame, null, target, paint)
                        surface.unlockCanvasAndPost(canvas)
                        frame.recycle()
                        drain(false)
                    }
                    end = start
                    onProgress((last - end).toFloat() / (last - first))
                }
                drain(true)
                writer.stop()
                surface.release()
                finished = true
                file
            } finally {
                runCatching { codec?.stop() }
                codec?.release()
                runCatching { muxer?.release() }
                retriever.release()
                if (!finished) file.delete()
            }
        }

    suspend fun speech(context: Context, text: String): File? = withContext(Dispatchers.Main) {
        val file = VideoStorage.media(context, "speech", "wav")
        var engine: TextToSpeech? = null
        try {
            suspendCancellableCoroutine { continuation ->
                engine = TextToSpeech(context) { status ->
                    val speaker = engine
                    if (status != TextToSpeech.SUCCESS || speaker == null) {
                        if (continuation.isActive) continuation.resume(null)
                        return@TextToSpeech
                    }
                    val chinese = text.any { it.code in 0x3400..0x9FFF }
                    speaker.language = if (chinese) Locale.CHINESE else Locale.getDefault()
                    speaker.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) {
                            if (continuation.isActive) continuation.resume(file.takeIf { it.length() > 44 })
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            if (continuation.isActive) continuation.resume(null)
                        }
                    })
                    if (speaker.synthesizeToFile(text, Bundle(), file, "folio") != TextToSpeech.SUCCESS && continuation.isActive) {
                        continuation.resume(null)
                    }
                }
            }
        } finally {
            engine?.shutdown()
        }
    }

    suspend fun soundFx(context: Context, effect: SoundFx): File = withContext(Dispatchers.IO) {
        val file = VideoStorage.media(context, effect.name.lowercase(Locale.US), "wav")
        FileOutputStream(file).use { effect.writeWav(it) }
        file
    }
}

internal class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null

    val recording get() = recorder != null

    fun start(): Boolean {
        val target = VideoStorage.media(context, "voice", "m4a")
        @Suppress("DEPRECATION")
        val next = MediaRecorder()
        return try {
            next.setAudioSource(MediaRecorder.AudioSource.MIC)
            next.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            next.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            next.setAudioSamplingRate(44100)
            next.setAudioEncodingBitRate(128_000)
            next.setOutputFile(target.absolutePath)
            next.prepare()
            next.start()
            recorder = next
            file = target
            true
        } catch (_: Exception) {
            next.release()
            target.delete()
            false
        }
    }

    fun stop(): File? {
        val current = recorder ?: return null
        recorder = null
        val result = runCatching { current.stop() }
        current.release()
        if (result.isFailure) file?.delete()
        return file.takeIf { result.isSuccess }
    }
}
