package com.folio

internal object Matrix45 {
    fun identity() = floatArrayOf(
        1f, 0f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f, 0f,
        0f, 0f, 1f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    )

    fun concat(first: FloatArray, then: FloatArray): FloatArray {
        val out = FloatArray(20)
        for (row in 0 until 4) {
            for (col in 0 until 5) {
                var sum = 0f
                for (k in 0 until 4) sum += then[row * 5 + k] * first[k * 5 + col]
                if (col == 4) sum += then[row * 5 + 4]
                out[row * 5 + col] = sum
            }
        }
        return out
    }

    fun saturation(amount: Float): FloatArray {
        val inv = 1f - amount
        val r = 0.2126f * inv
        val g = 0.7152f * inv
        val b = 0.0722f * inv
        return floatArrayOf(
            r + amount, g, b, 0f, 0f,
            r, g + amount, b, 0f, 0f,
            r, g, b + amount, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    }

    fun scale(r: Float, g: Float, b: Float, addR: Float, addG: Float, addB: Float) = floatArrayOf(
        r, 0f, 0f, 0f, addR,
        0f, g, 0f, 0f, addG,
        0f, 0f, b, 0f, addB,
        0f, 0f, 0f, 1f, 0f
    )

    fun contrast(c: Float): FloatArray {
        val t = 127.5f * (1f - c)
        return scale(c, c, c, t, t, t)
    }

    fun blend(matrix: FloatArray, strength: Float): FloatArray {
        val base = identity()
        return FloatArray(20) { base[it] + (matrix[it] - base[it]) * strength }
    }
}

enum class Look(
    val label: String,
    private val saturation: Float = 1f,
    private val contrast: Float = 1f,
    private val gain: Triple<Float, Float, Float> = Triple(1f, 1f, 1f),
    private val lift: Triple<Float, Float, Float> = Triple(0f, 0f, 0f),
    private val mix: FloatArray? = null
) {
    NONE("Original"),
    VIVID("Vivid", saturation = 1.35f, contrast = 1.06f),
    WARM("Warm", gain = Triple(1.08f, 1.02f, 0.9f), lift = Triple(8f, 2f, -6f)),
    COOL("Cool", gain = Triple(0.92f, 1.01f, 1.12f), lift = Triple(-4f, 0f, 10f)),
    MONO("Mono", saturation = 0f),
    NOIR("Noir", saturation = 0f, contrast = 1.35f, lift = Triple(-8f, -8f, -8f)),
    SILVER("Silver", saturation = 0f, contrast = 0.9f, lift = Triple(16f, 16f, 18f)),
    SEPIA(
        "Sepia",
        mix = floatArrayOf(
            0.393f, 0.769f, 0.189f, 0f, 0f,
            0.349f, 0.686f, 0.168f, 0f, 0f,
            0.272f, 0.534f, 0.131f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    VINTAGE("Vintage", saturation = 0.72f, contrast = 0.92f, gain = Triple(1.06f, 1f, 0.88f), lift = Triple(18f, 12f, 8f)),
    FADED("Faded", saturation = 0.8f, contrast = 0.82f, lift = Triple(22f, 22f, 24f)),
    FILM("Film", saturation = 0.9f, contrast = 1.1f, gain = Triple(1.02f, 1f, 0.95f), lift = Triple(4f, 3f, 8f)),
    TEAL_ORANGE(
        "Teal & Orange",
        mix = floatArrayOf(
            1.18f, -0.06f, -0.12f, 0f, 4f,
            -0.02f, 1.04f, -0.02f, 0f, 0f,
            -0.16f, 0.08f, 1.08f, 0f, 6f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    CINEMA("Cinema", saturation = 0.88f, contrast = 1.18f, gain = Triple(0.97f, 1f, 1.04f), lift = Triple(-4f, -2f, 2f)),
    BLEACH("Bleach", saturation = 0.55f, contrast = 1.32f, lift = Triple(6f, 6f, 6f)),
    PASTEL("Pastel", saturation = 0.85f, contrast = 0.86f, gain = Triple(1.04f, 1.02f, 1.05f), lift = Triple(14f, 14f, 18f)),
    DRAMATIC("Dramatic", saturation = 1.1f, contrast = 1.28f, lift = Triple(-10f, -10f, -8f)),
    GOLDEN("Golden", saturation = 1.08f, gain = Triple(1.12f, 1.03f, 0.82f), lift = Triple(6f, 2f, -8f)),
    ICE("Ice", saturation = 0.9f, gain = Triple(0.9f, 1.02f, 1.18f), lift = Triple(0f, 4f, 12f)),
    FOREST("Forest", saturation = 1.05f, gain = Triple(0.93f, 1.08f, 0.94f), lift = Triple(-2f, 4f, -2f)),
    ROSE("Rose", gain = Triple(1.08f, 0.97f, 1.02f), lift = Triple(10f, 0f, 6f)),
    CHROME("Chrome", saturation = 1.2f, contrast = 1.15f, gain = Triple(1f, 1.02f, 1.02f)),
    CYBER(
        "Cyber",
        mix = floatArrayOf(
            1.05f, 0f, 0.15f, 0f, 0f,
            0f, 0.92f, 0.08f, 0f, 0f,
            0.12f, 0.05f, 1.2f, 0f, 8f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    SUNSET("Sunset", saturation = 1.15f, gain = Triple(1.14f, 0.97f, 0.9f), lift = Triple(8f, -2f, 2f));

    fun matrix(strength: Float = 1f): FloatArray {
        if (this == NONE) return Matrix45.identity()
        var out = mix?.copyOf() ?: Matrix45.identity()
        if (saturation != 1f) out = Matrix45.concat(out, Matrix45.saturation(saturation))
        if (contrast != 1f) out = Matrix45.concat(out, Matrix45.contrast(contrast))
        out = Matrix45.concat(out, Matrix45.scale(gain.first, gain.second, gain.third, lift.first, lift.second, lift.third))
        return Matrix45.blend(out, strength.coerceIn(0f, 1f))
    }
}
