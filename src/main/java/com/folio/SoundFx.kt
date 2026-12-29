package com.folio

import java.io.OutputStream
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

enum class SoundFx(val label: String, val durationMs: Long) {
    WHOOSH("Whoosh", 700),
    POP("Pop", 180),
    CLICK("Click", 90),
    DING("Ding", 900),
    BOOM("Boom", 1200),
    RISER("Riser", 1800),
    BEEP("Beep", 300),
    SPARKLE("Sparkle", 900),
    HEARTBEAT("Heartbeat", 1000),
    DRUM("Drum roll", 1500);

    fun samples(rate: Int): ShortArray {
        val count = (durationMs * rate / 1000).toInt()
        val random = Random(ordinal + 7)
        var phase = 0.0
        var smooth = 0.0
        fun tone(frequency: Double): Double {
            phase += 2.0 * PI * frequency / rate
            return sin(phase)
        }
        return ShortArray(count) { i ->
            val t = i.toDouble() / rate
            val p = i.toDouble() / count
            val noise = random.nextDouble() * 2 - 1
            val value = when (this) {
                WHOOSH -> {
                    smooth += (noise - smooth) * (0.02 + 0.25 * sin(PI * p))
                    smooth * sin(PI * p) * 1.6
                }
                POP -> tone(520.0 - 340.0 * p) * exp(-t * 28)
                CLICK -> (noise * 0.4 + tone(2200.0)) * exp(-t * 90)
                DING -> (tone(1318.5) * 0.7 + sin(2 * PI * 2637.0 * t) * 0.3) * exp(-t * 4.5)
                BOOM -> {
                    smooth += (noise - smooth) * 0.03
                    (tone(70.0 - 35.0 * p) + smooth * 1.5) * exp(-t * 3)
                }
                RISER -> (tone(180.0 + 1400.0 * p * p) * 0.6 + noise * 0.25 * p) * p * min(1.0, (1 - p) * 20)
                BEEP -> tone(1000.0) * min(1.0, min(p * 40, (1 - p) * 40))
                SPARKLE -> {
                    val step = (t * 14).toInt()
                    val pitch = 1600.0 + (step * 731 % 1700)
                    tone(pitch) * exp(-((t * 14) % 1.0) * 4) * (1 - p)
                }
                HEARTBEAT -> {
                    val beat = if (t < 0.3) t else t - 0.3
                    tone(58.0) * exp(-beat * 16) * if (t < 0.6) 1.0 else 0.0
                }
                DRUM -> {
                    val hit = (t * (14 + 14 * p)) % 1.0
                    noise * exp(-hit * 7) * (0.25 + 0.75 * p)
                }
            }
            (value * 0.8 * 32767).toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    fun writeWav(out: OutputStream, rate: Int = 44100) = writeWav(out, samples(rate), rate)
}

internal fun writeWav(out: OutputStream, samples: ShortArray, rate: Int) {
    val data = samples.size * 2
    fun int(value: Int) = out.write(byteArrayOf(value.toByte(), (value shr 8).toByte(), (value shr 16).toByte(), (value shr 24).toByte()))
    fun short(value: Int) = out.write(byteArrayOf(value.toByte(), (value shr 8).toByte()))
    out.write("RIFF".toByteArray())
    int(36 + data)
    out.write("WAVEfmt ".toByteArray())
    int(16)
    short(1)
    short(1)
    int(rate)
    int(rate * 2)
    short(2)
    short(16)
    out.write("data".toByteArray())
    int(data)
    val bytes = ByteArray(data)
    for (i in samples.indices) {
        bytes[i * 2] = samples[i].toInt().toByte()
        bytes[i * 2 + 1] = (samples[i].toInt() shr 8).toByte()
    }
    out.write(bytes)
}
