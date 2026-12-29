package com.folio

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import org.json.JSONArray
import org.json.JSONObject

internal const val MIN_CLIP_MS = 100L
internal const val IMAGE_CLIP_MS = 3000L

enum class VideoAspect(val label: String, val w: Int, val h: Int) {
    ORIGINAL("Original", 0, 0),
    TALL("9:16", 9, 16),
    WIDE("16:9", 16, 9),
    SQUARE("1:1", 1, 1),
    FOUR_FIVE("4:5", 4, 5),
    THREE_FOUR("3:4", 3, 4),
    FOUR_THREE("4:3", 4, 3),
    CINEMA("21:9", 21, 9),
    TWO_ONE("2:1", 2, 1)
}

enum class SpeedCurve(val label: String, val points: List<Float>) {
    NONE("Constant", emptyList()),
    MONTAGE("Montage", listOf(1f, 2.5f, 0.5f, 0.5f, 2.5f, 1f)),
    HERO("Hero", listOf(2f, 2f, 0.35f, 0.35f, 2f, 2f)),
    BULLET("Bullet", listOf(3f, 1f, 0.3f, 0.3f, 1f, 3f)),
    JUMP_CUT("Jump cut", listOf(1f, 3f, 1f, 3f, 1f, 3f)),
    FLASH_IN("Flash in", listOf(4f, 3f, 2f, 1f, 1f, 1f)),
    FLASH_OUT("Flash out", listOf(1f, 1f, 1f, 2f, 3f, 4f)),
    RAMP_UP("Ramp up", listOf(0.5f, 0.75f, 1f, 1.5f, 2f, 3f)),
    RAMP_DOWN("Ramp down", listOf(3f, 2f, 1.5f, 1f, 0.75f, 0.5f))
}

enum class VideoEffect(val label: String, val code: Int) {
    NONE("None", 0),
    SHAKE("Shake", 1),
    GLITCH("Glitch", 2),
    RGB_SPLIT("RGB split", 3),
    ZOOM_PULSE("Zoom pulse", 4),
    FLASH("Flash", 5),
    STROBE("Strobe", 6),
    BLUR("Blur", 7),
    PIXELATE("Mosaic", 8),
    VHS("VHS", 9),
    OLD_FILM("Old film", 10),
    MIRROR("Mirror", 11),
    KALEIDOSCOPE("Kaleido", 12),
    SKETCH("Sketch", 13),
    CARTOON("Cartoon", 14),
    INVERT("Invert", 15),
    LIGHT_LEAK("Light leak", 16),
    SNOW("Snow", 17),
    CONFETTI("Confetti", 18),
    RAIN("Rain", 19)
}

enum class VideoTransition(val label: String, val code: Int) {
    NONE("None", 0),
    DISSOLVE("Dissolve", 1),
    FADE_BLACK("Black", 2),
    FADE_WHITE("White", 3),
    PUSH_LEFT("Push left", 4),
    PUSH_RIGHT("Push right", 5),
    PUSH_UP("Push up", 6),
    PUSH_DOWN("Push down", 7),
    WIPE("Wipe", 8),
    CIRCLE("Circle", 9),
    ZOOM("Zoom", 10),
    SPIN("Spin", 11),
    BLUR("Blur", 12),
    GLITCH("Glitch", 13)
}

enum class VideoMask(val label: String, val code: Int) {
    NONE("None", 0),
    CIRCLE("Circle", 1),
    RECTANGLE("Rectangle", 2),
    SPLIT("Split", 3),
    BAND("Band", 4),
    HEART("Heart", 5),
    STAR("Star", 6)
}

data class ColorParams(
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val exposure: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val fade: Float = 0f,
    val sharpen: Float = 0f,
    val vignette: Float = 0f,
    val grain: Float = 0f,
    val hue: Float = 0f
)

enum class ColorControl(val label: String, val min: Float, val read: (ColorParams) -> Float, val write: (ColorParams, Float) -> ColorParams) {
    BRIGHTNESS("Brightness", -1f, { it.brightness }, { c, v -> c.copy(brightness = v) }),
    CONTRAST("Contrast", -1f, { it.contrast }, { c, v -> c.copy(contrast = v) }),
    SATURATION("Saturation", -1f, { it.saturation }, { c, v -> c.copy(saturation = v) }),
    EXPOSURE("Exposure", -1f, { it.exposure }, { c, v -> c.copy(exposure = v) }),
    WARMTH("Warmth", -1f, { it.warmth }, { c, v -> c.copy(warmth = v) }),
    TINT("Tint", -1f, { it.tint }, { c, v -> c.copy(tint = v) }),
    HIGHLIGHTS("Highlights", -1f, { it.highlights }, { c, v -> c.copy(highlights = v) }),
    SHADOWS("Shadows", -1f, { it.shadows }, { c, v -> c.copy(shadows = v) }),
    HUE("Hue", -1f, { it.hue }, { c, v -> c.copy(hue = v) }),
    FADE("Fade", 0f, { it.fade }, { c, v -> c.copy(fade = v) }),
    SHARPEN("Sharpen", 0f, { it.sharpen }, { c, v -> c.copy(sharpen = v) }),
    VIGNETTE("Vignette", 0f, { it.vignette }, { c, v -> c.copy(vignette = v) }),
    GRAIN("Grain", 0f, { it.grain }, { c, v -> c.copy(grain = v) })
}

data class ClipFrame(
    val zoom: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val rotation: Float = 0f,
    val quarterTurns: Int = 0,
    val mirror: Boolean = false,
    val flip: Boolean = false,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val fill: Boolean = false
)

data class ChromaKey(
    val enabled: Boolean = false,
    val color: Int = 0xFF00FF00.toInt(),
    val similarity: Float = 0.35f,
    val smoothness: Float = 0.1f
)

data class VideoClip(
    val id: Long,
    val uri: String,
    val isImage: Boolean,
    val sourceMs: Long,
    val width: Int,
    val height: Int,
    val inMs: Long = 0L,
    val outMs: Long = sourceMs,
    val speed: Float = 1f,
    val curve: SpeedCurve = SpeedCurve.NONE,
    val hasAudio: Boolean = !isImage,
    val volume: Float = 1f,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val frame: ClipFrame = ClipFrame(),
    val color: ColorParams = ColorParams(),
    val look: Look = Look.NONE,
    val lookStrength: Float = 1f,
    val effect: VideoEffect = VideoEffect.NONE,
    val effectStrength: Float = 0.6f,
    val transition: VideoTransition = VideoTransition.NONE,
    val transitionMs: Long = 500L,
    val chroma: ChromaKey = ChromaKey(),
    val mask: VideoMask = VideoMask.NONE,
    val maskSize: Float = 0.75f,
    val maskFeather: Float = 0.1f,
    val opacity: Float = 1f,
    val zoomAnimation: Float = 0f,
    val reversed: Boolean = false
) {
    val trimmedMs: Long get() = (outMs - inMs).coerceAtLeast(MIN_CLIP_MS)

    fun segments(): List<Pair<Long, Float>> {
        if (isImage) return listOf(trimmedMs to 1f)
        if (curve == SpeedCurve.NONE) return listOf(trimmedMs to speed)
        val count = curve.points.size
        val base = trimmedMs / count
        return List(count) { index ->
            val length = if (index == count - 1) trimmedMs - base * (count - 1) else base
            length to (speed * curve.points[index]).coerceIn(0.1f, 16f)
        }
    }

    val durationMs: Long
        get() = segments().sumOf { (length, rate) -> (length / rate).toDouble() }.roundToLong().coerceAtLeast(MIN_CLIP_MS)

    fun sourceOffsetAt(outputMs: Long): Long {
        var remaining = outputMs.coerceIn(0L, durationMs).toDouble()
        var source = 0L
        for ((length, rate) in segments()) {
            val output = length / rate.toDouble()
            if (remaining <= output) return source + (remaining * rate).roundToLong()
            remaining -= output
            source += length
        }
        return trimmedMs
    }

    fun outputOffsetAt(sourceOffsetMs: Long): Long {
        var remaining = sourceOffsetMs.coerceIn(0L, trimmedMs)
        var output = 0.0
        for ((length, rate) in segments()) {
            if (remaining <= length) return (output + remaining / rate.toDouble()).roundToLong()
            remaining -= length
            output += length / rate.toDouble()
        }
        return durationMs
    }

    fun speedAt(sourceOffsetMs: Long): Float {
        var start = 0L
        for ((length, rate) in segments()) {
            if (sourceOffsetMs < start + length) return rate
            start += length
        }
        return segments().last().second
    }

    fun speedChangeAfter(sourceOffsetMs: Long): Long? {
        var start = 0L
        for ((length, _) in segments().dropLast(1)) {
            start += length
            if (start > sourceOffsetMs) return start
        }
        return null
    }

    fun displayAspect(): Float {
        val crop = frame
        val w = width.coerceAtLeast(1) * (crop.cropRight - crop.cropLeft)
        val h = height.coerceAtLeast(1) * (crop.cropBottom - crop.cropTop)
        return if (frame.quarterTurns % 2 == 0) w / h else h / w
    }
}

enum class OverlayKind { TEXT, STICKER, SHAPE, IMAGE, VIDEO }

enum class OverlayShape(val label: String) {
    HEART("Heart"), STAR("Star"), ARROW("Arrow"), CIRCLE("Circle"), BOX("Box"), BUBBLE("Bubble"), LINE("Line")
}

enum class TextFont(val label: String, val family: String) {
    SANS("Sans", "sans-serif"),
    SERIF("Serif", "serif"),
    MONO("Mono", "monospace"),
    CONDENSED("Condensed", "sans-serif-condensed"),
    BLACK("Heavy", "sans-serif-black"),
    LIGHT("Light", "sans-serif-light"),
    CASUAL("Casual", "casual"),
    CURSIVE("Script", "cursive")
}

enum class OverlayAnim(val label: String) {
    NONE("None"), FADE("Fade"), RISE("Rise"), SLIDE("Slide"), POP("Pop"), TYPE("Typewriter"), ZOOM("Zoom")
}

enum class OverlayLoop(val label: String) {
    NONE("None"), PULSE("Pulse"), SHAKE("Shake"), SPIN("Spin"), FLOAT("Float"), BLINK("Blink")
}

data class OverlayItem(
    val id: Long,
    val kind: OverlayKind,
    val startMs: Long,
    val endMs: Long,
    val text: String = "",
    val uri: String = "",
    val shape: OverlayShape = OverlayShape.HEART,
    val color: Int = 0xFFFFFFFF.toInt(),
    val outlineColor: Int = 0xFF000000.toInt(),
    val outline: Boolean = false,
    val backgroundColor: Int = 0,
    val shadow: Boolean = true,
    val font: TextFont = TextFont.SANS,
    val bold: Boolean = true,
    val italic: Boolean = false,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val size: Float = 0.08f,
    val rotation: Float = 0f,
    val opacity: Float = 1f,
    val animIn: OverlayAnim = OverlayAnim.NONE,
    val animOut: OverlayAnim = OverlayAnim.NONE,
    val loop: OverlayLoop = OverlayLoop.NONE,
    val sourceMs: Long = 0L,
    val isCaption: Boolean = false
) {
    fun visibleAt(timeMs: Long) = timeMs >= startMs && timeMs < endMs
}

enum class AudioKind(val label: String) { MUSIC("Music"), VOICE("Voiceover"), SFX("Sound effect"), EXTRACTED("Extracted"), SPEECH("Speech") }

data class AudioItem(
    val id: Long,
    val uri: String,
    val label: String,
    val kind: AudioKind,
    val startMs: Long,
    val sourceMs: Long,
    val inMs: Long = 0L,
    val outMs: Long = sourceMs,
    val volume: Float = 1f,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val voice: VoiceEffect = VoiceEffect.NONE,
    val beats: List<Long> = emptyList()
) {
    val durationMs: Long get() = (outMs - inMs).coerceAtLeast(MIN_CLIP_MS)
    val endMs: Long get() = startMs + durationMs
}

enum class VoiceEffect(val label: String, val pitch: Float) {
    NONE("Normal", 1f), CHIPMUNK("Chipmunk", 1.6f), HIGH("High", 1.25f), DEEP("Deep", 0.75f), GIANT("Giant", 0.6f), ROBOT("Robot", 1f), ECHO("Echo", 1f)
}

data class VideoProject(
    val id: Long,
    val name: String,
    val clips: List<VideoClip> = emptyList(),
    val overlays: List<OverlayItem> = emptyList(),
    val audio: List<AudioItem> = emptyList(),
    val aspect: VideoAspect = VideoAspect.ORIGINAL,
    val backgroundColor: Int = 0xFF000000.toInt(),
    val blurBackground: Boolean = false,
    val updatedMs: Long = 0L
) {
    val durationMs: Long get() = clips.sumOf { it.durationMs }

    fun clipStart(index: Int): Long = clips.take(index).sumOf { it.durationMs }

    fun clipIndexAt(timeMs: Long): Int {
        var start = 0L
        clips.forEachIndexed { index, clip ->
            start += clip.durationMs
            if (timeMs < start) return index
        }
        return clips.lastIndex
    }

    fun canvasRatio(): Float {
        if (aspect != VideoAspect.ORIGINAL) return aspect.w.toFloat() / aspect.h
        return clips.firstOrNull()?.displayAspect() ?: (9f / 16f)
    }

    fun canvasSize(shortSide: Int): Pair<Int, Int> {
        val ratio = canvasRatio().coerceIn(0.25f, 4f)
        val w: Int
        val h: Int
        if (ratio >= 1f) {
            h = shortSide
            w = (shortSide * ratio).toInt()
        } else {
            w = shortSide
            h = (shortSide / ratio).toInt()
        }
        return (w / 2 * 2).coerceAtLeast(16) to (h / 2 * 2).coerceAtLeast(16)
    }

    fun update(id: Long, change: (VideoClip) -> VideoClip): VideoProject =
        copy(clips = clips.map { if (it.id == id) change(it) else it })

    fun updateOverlay(id: Long, change: (OverlayItem) -> OverlayItem): VideoProject =
        copy(overlays = overlays.map { if (it.id == id) change(it) else it })

    fun updateAudio(id: Long, change: (AudioItem) -> AudioItem): VideoProject =
        copy(audio = audio.map { if (it.id == id) change(it) else it })

    fun applyToAll(source: VideoClip, change: (VideoClip, VideoClip) -> VideoClip): VideoProject =
        copy(clips = clips.map { change(it, source) })

    fun splitAt(timeMs: Long, newId: Long): VideoProject {
        val index = clipIndexAt(timeMs)
        if (index < 0) return this
        val clip = clips[index]
        val local = timeMs - clipStart(index)
        if (local < MIN_CLIP_MS || clip.durationMs - local < MIN_CLIP_MS) return this
        val cut = clip.inMs + clip.sourceOffsetAt(local)
        if (cut - clip.inMs < MIN_CLIP_MS || clip.outMs - cut < MIN_CLIP_MS) return this
        val rates = clip.segments()
        val firstRate = if (clip.curve == SpeedCurve.NONE) clip.speed else weightedRate(rates, 0L, cut - clip.inMs)
        val secondRate = if (clip.curve == SpeedCurve.NONE) clip.speed else weightedRate(rates, cut - clip.inMs, clip.trimmedMs)
        val first = clip.copy(outMs = cut, fadeOutMs = 0L, speed = firstRate, curve = SpeedCurve.NONE)
        val second = clip.copy(
            id = newId,
            inMs = cut,
            fadeInMs = 0L,
            transition = VideoTransition.NONE,
            speed = secondRate,
            curve = SpeedCurve.NONE
        )
        return copy(clips = clips.toMutableList().apply {
            set(index, first)
            add(index + 1, second)
        })
    }

    private fun weightedRate(segments: List<Pair<Long, Float>>, from: Long, to: Long): Float {
        var start = 0L
        var output = 0.0
        for ((length, rate) in segments) {
            val overlap = (min(to, start + length) - max(from, start)).coerceAtLeast(0L)
            output += overlap / rate.toDouble()
            start += length
        }
        return if (output <= 0.0) 1f else ((to - from) / output).toFloat().coerceIn(0.1f, 16f)
    }

    fun trim(id: Long, inMs: Long, outMs: Long): VideoProject = update(id) { clip ->
        val limit = if (clip.isImage) 600_000L else clip.sourceMs
        val start = inMs.coerceIn(0L, (limit - MIN_CLIP_MS).coerceAtLeast(0L))
        val end = outMs.coerceIn(start + MIN_CLIP_MS, limit.coerceAtLeast(start + MIN_CLIP_MS))
        clip.copy(inMs = start, outMs = end, sourceMs = if (clip.isImage) max(clip.sourceMs, end) else clip.sourceMs)
    }

    fun delete(id: Long): VideoProject = copy(
        clips = clips.filterNot { it.id == id },
        overlays = overlays.filterNot { it.id == id },
        audio = audio.filterNot { it.id == id }
    )

    fun duplicate(id: Long, newId: Long): VideoProject {
        val index = clips.indexOfFirst { it.id == id }
        if (index >= 0) return copy(clips = clips.toMutableList().apply { add(index + 1, clips[index].copy(id = newId)) })
        overlays.firstOrNull { it.id == id }?.let { item ->
            return copy(overlays = overlays + item.copy(id = newId, x = (item.x + 0.05f).coerceAtMost(1f), y = (item.y + 0.05f).coerceAtMost(1f)))
        }
        audio.firstOrNull { it.id == id }?.let { item -> return copy(audio = audio + item.copy(id = newId, startMs = item.endMs)) }
        return this
    }

    fun move(id: Long, by: Int): VideoProject {
        val index = clips.indexOfFirst { it.id == id }
        val target = index + by
        if (index < 0 || target !in clips.indices) return this
        return copy(clips = clips.toMutableList().apply { add(target, removeAt(index)) })
    }

    fun beatTimes(): List<Long> = audio.flatMap { item ->
        item.beats.filter { it in item.inMs..item.outMs }.map { item.startMs + it - item.inMs }
    }.sorted()

    fun cutToBeats(every: Int): VideoProject {
        val beats = beatTimes().filterIndexed { index, _ -> index % every.coerceAtLeast(1) == 0 }
        if (beats.isEmpty()) return this
        var start = 0L
        val result = clips.map { clip ->
            val minimum = start + 300L
            val maximum = start + clip.durationMs
            val target = beats.lastOrNull { it in minimum..maximum } ?: beats.firstOrNull { it >= minimum && clip.isImage }
            val next = if (target == null) {
                clip
            } else {
                val length = target - start
                if (clip.isImage) {
                    clip.copy(outMs = clip.inMs + length, sourceMs = max(clip.sourceMs, clip.inMs + length))
                } else {
                    clip.copy(outMs = clip.inMs + clip.sourceOffsetAt(length).coerceAtLeast(MIN_CLIP_MS))
                }
            }
            start += next.durationMs
            next
        }
        return copy(clips = result)
    }

    fun nextId(): Long = (clips.map { it.id } + overlays.map { it.id } + audio.map { it.id }).maxOrNull()?.plus(1) ?: 1L
}

class History<T>(initial: T, private val limit: Int = 80) {
    private val past = ArrayDeque<T>()
    private val future = ArrayDeque<T>()
    private var lastKey: String? = null

    var current: T = initial
        private set

    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    fun push(next: T, key: String? = null): T {
        if (next == current) return current
        if (key == null || key != lastKey) {
            past.addLast(current)
            if (past.size > limit) past.removeFirst()
        }
        lastKey = key
        future.clear()
        current = next
        return current
    }

    fun commit() {
        lastKey = null
    }

    fun undo(): T {
        if (past.isEmpty()) return current
        future.addLast(current)
        current = past.removeLast()
        lastKey = null
        return current
    }

    fun redo(): T {
        if (future.isEmpty()) return current
        past.addLast(current)
        current = future.removeLast()
        lastKey = null
        return current
    }
}

internal fun detectBeats(energy: FloatArray, stepMs: Float, minGapMs: Float = 280f, sensitivity: Float = 1.5f): List<Long> {
    if (energy.size < 3) return emptyList()
    val onset = FloatArray(energy.size)
    for (i in 1 until energy.size) onset[i] = (energy[i] - energy[i - 1]).coerceAtLeast(0f)
    val window = (700f / stepMs).toInt().coerceAtLeast(2)
    val peak = onset.maxOrNull() ?: 0f
    if (peak <= 0f) return emptyList()
    val beats = mutableListOf<Long>()
    var lastMs = -minGapMs
    for (i in 1 until onset.size - 1) {
        var sum = 0f
        var count = 0
        for (j in max(0, i - window)..min(onset.size - 1, i + window)) {
            sum += onset[j]
            count++
        }
        val threshold = sum / count * sensitivity + peak * 0.08f
        val time = i * stepMs
        if (onset[i] > threshold && onset[i] >= onset[i - 1] && onset[i] >= onset[i + 1] && time - lastMs >= minGapMs) {
            beats += time.roundToLong()
            lastMs = time
        }
    }
    return beats
}

internal fun parseSrt(text: String): List<Triple<Long, Long, String>> {
    val timing = Regex("(\\d+):(\\d{2}):(\\d{2})[,.](\\d{1,3})\\s*-->\\s*(\\d+):(\\d{2}):(\\d{2})[,.](\\d{1,3})")
    return text.replace("\r\n", "\n").replace('\r', '\n').split(Regex("\n\\s*\n")).mapNotNull { block ->
        val lines = block.trim().lines()
        val at = lines.indexOfFirst { timing.containsMatchIn(it) }
        if (at < 0) return@mapNotNull null
        val values = timing.find(lines[at])!!.groupValues.drop(1)
        fun time(offset: Int) = values[offset].toLong() * 3_600_000 + values[offset + 1].toLong() * 60_000 +
            values[offset + 2].toLong() * 1000 + values[offset + 3].padEnd(3, '0').toLong()
        val body = lines.drop(at + 1).joinToString("\n").replace(Regex("<[^>]*>|\\{[^}]*\\}"), "").trim()
        val start = time(0)
        val end = time(4)
        if (body.isEmpty() || end <= start) null else Triple(start, end, body)
    }
}

internal fun formatTimecode(ms: Long, tenths: Boolean = false): String {
    val total = ms.coerceAtLeast(0L)
    val minutes = total / 60_000
    val seconds = total / 1000 % 60
    return if (tenths) String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, total % 1000 / 100)
    else String.format(Locale.US, "%02d:%02d", minutes, seconds)
}

internal fun speedLabel(speed: Float): String =
    if (abs(speed - speed.toInt()) < 0.005f) "${speed.toInt()}x" else String.format(Locale.US, "%.2gx", speed)

internal fun fadeGain(atMs: Long, lengthMs: Long, fadeInMs: Long, fadeOutMs: Long): Float {
    var gain = 1f
    if (fadeInMs > 0 && atMs < fadeInMs) gain *= atMs.coerceAtLeast(0L).toFloat() / fadeInMs
    if (fadeOutMs > 0 && atMs > lengthMs - fadeOutMs) gain *= (lengthMs - atMs).coerceAtLeast(0L).toFloat() / fadeOutMs
    return gain.coerceIn(0f, 1f)
}

internal object ProjectCodec {
    private inline fun <reified T : Enum<T>> JSONObject.enum(key: String, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == optString(key) } ?: fallback

    private fun JSONObject.float(key: String, fallback: Float) = optDouble(key, fallback.toDouble()).toFloat()

    private fun <T> JSONArray?.objects(read: (JSONObject) -> T): List<T> =
        if (this == null) emptyList() else (0 until length()).map { read(getJSONObject(it)) }

    private fun <T> array(list: List<T>, write: (T) -> JSONObject) = JSONArray().also { out -> list.forEach { out.put(write(it)) } }

    fun encode(project: VideoProject): String = JSONObject()
        .put("id", project.id)
        .put("name", project.name)
        .put("aspect", project.aspect.name)
        .put("background", project.backgroundColor)
        .put("blur", project.blurBackground)
        .put("updated", project.updatedMs)
        .put("clips", array(project.clips, ::clip))
        .put("overlays", array(project.overlays, ::overlay))
        .put("audio", array(project.audio, ::audio))
        .toString()

    fun decode(json: String): VideoProject {
        val o = JSONObject(json)
        return VideoProject(
            id = o.getLong("id"),
            name = o.optString("name"),
            aspect = o.enum("aspect", VideoAspect.ORIGINAL),
            backgroundColor = o.optInt("background", 0xFF000000.toInt()),
            blurBackground = o.optBoolean("blur"),
            updatedMs = o.optLong("updated"),
            clips = o.optJSONArray("clips").objects(::readClip),
            overlays = o.optJSONArray("overlays").objects(::readOverlay),
            audio = o.optJSONArray("audio").objects(::readAudio)
        )
    }

    private fun clip(c: VideoClip): JSONObject {
        val color = JSONObject()
        ColorControl.entries.forEach { color.put(it.name, it.read(c.color).toDouble()) }
        val f = c.frame
        return JSONObject()
            .put("id", c.id).put("uri", c.uri).put("image", c.isImage).put("sourceMs", c.sourceMs)
            .put("width", c.width).put("height", c.height).put("in", c.inMs).put("out", c.outMs)
            .put("speed", c.speed.toDouble()).put("curve", c.curve.name).put("hasAudio", c.hasAudio)
            .put("volume", c.volume.toDouble()).put("fadeIn", c.fadeInMs).put("fadeOut", c.fadeOutMs)
            .put("zoom", f.zoom.toDouble()).put("ox", f.offsetX.toDouble()).put("oy", f.offsetY.toDouble())
            .put("rotation", f.rotation.toDouble()).put("turns", f.quarterTurns).put("mirror", f.mirror).put("flip", f.flip)
            .put("cl", f.cropLeft.toDouble()).put("ct", f.cropTop.toDouble()).put("cr", f.cropRight.toDouble())
            .put("cb", f.cropBottom.toDouble()).put("fill", f.fill)
            .put("color", color).put("look", c.look.name).put("lookStrength", c.lookStrength.toDouble())
            .put("effect", c.effect.name).put("effectStrength", c.effectStrength.toDouble())
            .put("transition", c.transition.name).put("transitionMs", c.transitionMs)
            .put("key", c.chroma.enabled).put("keyColor", c.chroma.color)
            .put("keySimilarity", c.chroma.similarity.toDouble()).put("keySmooth", c.chroma.smoothness.toDouble())
            .put("mask", c.mask.name).put("maskSize", c.maskSize.toDouble()).put("maskFeather", c.maskFeather.toDouble())
            .put("opacity", c.opacity.toDouble()).put("zoomAnim", c.zoomAnimation.toDouble()).put("reversed", c.reversed)
    }

    private fun readClip(o: JSONObject): VideoClip {
        val colorJson = o.optJSONObject("color") ?: JSONObject()
        val color = ColorControl.entries.fold(ColorParams()) { acc, control -> control.write(acc, colorJson.float(control.name, 0f)) }
        val image = o.optBoolean("image")
        return VideoClip(
            id = o.getLong("id"), uri = o.getString("uri"), isImage = image, sourceMs = o.getLong("sourceMs"),
            width = o.optInt("width"), height = o.optInt("height"), inMs = o.optLong("in"), outMs = o.getLong("out"),
            speed = o.float("speed", 1f), curve = o.enum("curve", SpeedCurve.NONE), hasAudio = o.optBoolean("hasAudio", !image),
            volume = o.float("volume", 1f), fadeInMs = o.optLong("fadeIn"), fadeOutMs = o.optLong("fadeOut"),
            frame = ClipFrame(
                zoom = o.float("zoom", 1f), offsetX = o.float("ox", 0f), offsetY = o.float("oy", 0f),
                rotation = o.float("rotation", 0f), quarterTurns = o.optInt("turns"), mirror = o.optBoolean("mirror"),
                flip = o.optBoolean("flip"), cropLeft = o.float("cl", 0f), cropTop = o.float("ct", 0f),
                cropRight = o.float("cr", 1f), cropBottom = o.float("cb", 1f), fill = o.optBoolean("fill")
            ),
            color = color, look = o.enum("look", Look.NONE), lookStrength = o.float("lookStrength", 1f),
            effect = o.enum("effect", VideoEffect.NONE), effectStrength = o.float("effectStrength", 0.6f),
            transition = o.enum("transition", VideoTransition.NONE), transitionMs = o.optLong("transitionMs", 500L),
            chroma = ChromaKey(o.optBoolean("key"), o.optInt("keyColor", 0xFF00FF00.toInt()), o.float("keySimilarity", 0.35f), o.float("keySmooth", 0.1f)),
            mask = o.enum("mask", VideoMask.NONE), maskSize = o.float("maskSize", 0.75f), maskFeather = o.float("maskFeather", 0.1f),
            opacity = o.float("opacity", 1f), zoomAnimation = o.float("zoomAnim", 0f), reversed = o.optBoolean("reversed")
        )
    }

    private fun overlay(i: OverlayItem): JSONObject = JSONObject()
        .put("id", i.id).put("kind", i.kind.name).put("start", i.startMs).put("end", i.endMs).put("text", i.text)
        .put("uri", i.uri).put("shape", i.shape.name).put("color", i.color).put("outlineColor", i.outlineColor)
        .put("outline", i.outline).put("background", i.backgroundColor).put("shadow", i.shadow).put("font", i.font.name)
        .put("bold", i.bold).put("italic", i.italic).put("x", i.x.toDouble()).put("y", i.y.toDouble())
        .put("size", i.size.toDouble()).put("rotation", i.rotation.toDouble()).put("opacity", i.opacity.toDouble())
        .put("animIn", i.animIn.name).put("animOut", i.animOut.name).put("loop", i.loop.name)
        .put("sourceMs", i.sourceMs).put("caption", i.isCaption)

    private fun readOverlay(o: JSONObject) = OverlayItem(
        id = o.getLong("id"), kind = o.enum("kind", OverlayKind.TEXT), startMs = o.getLong("start"), endMs = o.getLong("end"),
        text = o.optString("text"), uri = o.optString("uri"), shape = o.enum("shape", OverlayShape.HEART),
        color = o.optInt("color"), outlineColor = o.optInt("outlineColor"), outline = o.optBoolean("outline"),
        backgroundColor = o.optInt("background"), shadow = o.optBoolean("shadow", true), font = o.enum("font", TextFont.SANS),
        bold = o.optBoolean("bold", true), italic = o.optBoolean("italic"), x = o.float("x", 0.5f), y = o.float("y", 0.5f),
        size = o.float("size", 0.08f), rotation = o.float("rotation", 0f), opacity = o.float("opacity", 1f),
        animIn = o.enum("animIn", OverlayAnim.NONE), animOut = o.enum("animOut", OverlayAnim.NONE),
        loop = o.enum("loop", OverlayLoop.NONE), sourceMs = o.optLong("sourceMs"), isCaption = o.optBoolean("caption")
    )

    private fun audio(a: AudioItem): JSONObject = JSONObject()
        .put("id", a.id).put("uri", a.uri).put("label", a.label).put("kind", a.kind.name).put("start", a.startMs)
        .put("sourceMs", a.sourceMs).put("in", a.inMs).put("out", a.outMs).put("volume", a.volume.toDouble())
        .put("fadeIn", a.fadeInMs).put("fadeOut", a.fadeOutMs).put("voice", a.voice.name)
        .put("beats", JSONArray().also { out -> a.beats.forEach { out.put(it) } })

    private fun readAudio(o: JSONObject): AudioItem {
        val beats = o.optJSONArray("beats")
        return AudioItem(
            id = o.getLong("id"), uri = o.getString("uri"), label = o.optString("label"), kind = o.enum("kind", AudioKind.MUSIC),
            startMs = o.optLong("start"), sourceMs = o.getLong("sourceMs"), inMs = o.optLong("in"), outMs = o.getLong("out"),
            volume = o.float("volume", 1f), fadeInMs = o.optLong("fadeIn"), fadeOutMs = o.optLong("fadeOut"),
            voice = o.enum("voice", VoiceEffect.NONE),
            beats = if (beats == null) emptyList() else (0 until beats.length()).map { beats.getLong(it) }
        )
    }
}
