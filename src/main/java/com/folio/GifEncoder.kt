package com.folio

import java.io.OutputStream

internal class GifEncoder(private val out: OutputStream, private val width: Int, private val height: Int) {
    private var started = false

    fun addFrame(pixels: IntArray, delayMs: Int) {
        require(pixels.size == width * height)
        if (!started) start()
        val palette = quantize(pixels)
        val indices = map(pixels, palette)
        out.write(byteArrayOf(0x21, 0xF9.toByte(), 4, 0x04))
        short((delayMs / 10).coerceAtLeast(2))
        out.write(0)
        out.write(0)
        out.write(0x2C)
        short(0)
        short(0)
        short(width)
        short(height)
        out.write(0x87)
        for (i in 0 until 256) {
            val color = if (i < palette.size) palette[i] else 0
            out.write(color shr 16 and 0xFF)
            out.write(color shr 8 and 0xFF)
            out.write(color and 0xFF)
        }
        compress(indices)
    }

    fun finish() {
        if (!started) start()
        out.write(0x3B)
        out.flush()
    }

    private fun start() {
        started = true
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        short(width)
        short(height)
        out.write(byteArrayOf(0x70, 0, 0))
        out.write(byteArrayOf(0x21, 0xFF.toByte(), 11))
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(3, 1, 0, 0, 0))
    }

    private fun short(value: Int) {
        out.write(value and 0xFF)
        out.write(value shr 8 and 0xFF)
    }

    private fun key(color: Int) = (color shr 9 and 0x7C00) or (color shr 6 and 0x3E0) or (color shr 3 and 0x1F)

    private fun quantize(pixels: IntArray): IntArray {
        val histogram = IntArray(32768)
        for (color in pixels) histogram[key(color)]++
        val used = (0 until 32768).filter { histogram[it] > 0 }.toIntArray()
        fun channel(k: Int, c: Int) = k shr (10 - 5 * c) and 0x1F
        class Box(val colors: IntArray) {
            var axis = 0
            var score = 0L

            init {
                var spread = 0
                for (c in 0 until 3) {
                    var low = 31
                    var high = 0
                    for (k in colors) {
                        val v = channel(k, c)
                        if (v < low) low = v
                        if (v > high) high = v
                    }
                    if (high - low > spread) {
                        spread = high - low
                        axis = c
                    }
                }
                var total = 0L
                for (k in colors) total += histogram[k]
                score = if (colors.size < 2) 0L else total * (spread + 1)
            }
        }
        val boxes = mutableListOf(Box(used))
        while (boxes.size < 256) {
            val box = boxes.maxByOrNull { it.score } ?: break
            if (box.score == 0L) break
            val sorted = box.colors.sortedBy { channel(it, box.axis) }.toIntArray()
            var total = 0L
            for (k in sorted) total += histogram[k]
            var seen = 0L
            var cut = 0
            while (cut < sorted.size - 1 && seen < total / 2) {
                seen += histogram[sorted[cut]]
                cut++
            }
            cut = cut.coerceIn(1, sorted.size - 1)
            boxes.remove(box)
            boxes += Box(sorted.copyOfRange(0, cut))
            boxes += Box(sorted.copyOfRange(cut, sorted.size))
        }
        return IntArray(boxes.size) { index ->
            var r = 0L
            var g = 0L
            var b = 0L
            var n = 0L
            for (k in boxes[index].colors) {
                val count = histogram[k].toLong()
                r += channel(k, 0) * count
                g += channel(k, 1) * count
                b += channel(k, 2) * count
                n += count
            }
            if (n == 0L) 0 else {
                val red = (r * 255 / (n * 31)).toInt()
                val green = (g * 255 / (n * 31)).toInt()
                val blue = (b * 255 / (n * 31)).toInt()
                (red shl 16) or (green shl 8) or blue
            }
        }
    }

    private fun map(pixels: IntArray, palette: IntArray): ByteArray {
        val cache = IntArray(32768) { -1 }
        return ByteArray(pixels.size) { i ->
            val x = i % width
            val y = i / width
            val dither = (BAYER[(y and 3) * 4 + (x and 3)] - 8) / 2
            val color = pixels[i]
            val r = ((color shr 16 and 0xFF) + dither).coerceIn(0, 255)
            val g = ((color shr 8 and 0xFF) + dither).coerceIn(0, 255)
            val b = ((color and 0xFF) + dither).coerceIn(0, 255)
            val k = key((r shl 16) or (g shl 8) or b)
            var found = cache[k]
            if (found < 0) {
                var best = Int.MAX_VALUE
                for (j in palette.indices) {
                    val p = palette[j]
                    val dr = (p shr 16 and 0xFF) - r
                    val dg = (p shr 8 and 0xFF) - g
                    val db = (p and 0xFF) - b
                    val d = 2 * dr * dr + 4 * dg * dg + 3 * db * db
                    if (d < best) {
                        best = d
                        found = j
                    }
                }
                cache[k] = found
            }
            found.toByte()
        }
    }

    private fun compress(data: ByteArray) {
        val clear = 256
        val end = 257
        out.write(8)
        val block = ByteArray(255)
        var filled = 0
        var bits = 0
        var pending = 0
        var size = 9
        var next = 258
        val table = HashMap<Int, Int>(8192)

        fun byte(value: Int) {
            block[filled++] = value.toByte()
            if (filled == 255) {
                out.write(255)
                out.write(block)
                filled = 0
            }
        }

        fun emit(code: Int) {
            bits = bits or (code shl pending)
            pending += size
            while (pending >= 8) {
                byte(bits and 0xFF)
                bits = bits ushr 8
                pending -= 8
            }
        }

        emit(clear)
        var prefix = data[0].toInt() and 0xFF
        for (i in 1 until data.size) {
            val value = data[i].toInt() and 0xFF
            val key = (prefix shl 8) or value
            val code = table[key]
            if (code != null) {
                prefix = code
                continue
            }
            emit(prefix)
            prefix = value
            if (next < 4096) {
                table[key] = next
                if (next == (1 shl size) && size < 12) size++
                next++
            } else {
                emit(clear)
                table.clear()
                next = 258
                size = 9
            }
        }
        emit(prefix)
        emit(end)
        if (pending > 0) byte(bits and 0xFF)
        if (filled > 0) {
            out.write(filled)
            out.write(block, 0, filled)
        }
        out.write(0)
    }

    private companion object {
        val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
    }
}
