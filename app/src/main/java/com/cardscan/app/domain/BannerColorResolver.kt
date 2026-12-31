package com.cardscan.app.domain

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Deterministically maps any Top Banner cell value to a rich, high-contrast ARGB color
 * (`0xFFRRGGBB`). Exact same values always resolve to the exact same color; different values
 * resolve to distinct, visually separated colors across the full 360° hue wheel.
 */
object BannerColorResolver {

    private const val FNV_OFFSET_BASIS: Long = -3750763034362895579L // 0xcbf29ce484222325
    private const val FNV_PRIME: Long = 1099511628211L              // 0x100000001b3

    /**
     * Returns an opaque `0xFFRRGGBB` color for [value] (trimmed of leading/trailing whitespace),
     * or `null` if [value] is blank.
     */
    fun colorForValueOrNull(value: String): Long? {
        val normalized = value.trim()
        if (normalized.isEmpty()) return null
        return colorForValue(normalized)
    }

    /**
     * Resolves the Top Banner color for [value]: uses the user's custom color in
     * [customValueColors] if one is configured for the exact trimmed value, otherwise
     * falls back to the deterministic unique color from [colorForValue].
     * Returns `null` when [value] is blank.
     */
    fun resolveBannerColor(
        value: String,
        customValueColors: Map<String, Long> = emptyMap(),
    ): Long? {
        val normalized = value.trim()
        if (normalized.isEmpty()) return null
        return customValueColors[normalized] ?: colorForValue(normalized)
    }

    /**
     * Resolves the final Top Banner background color with clear precedence:
     * 1. When [useValueColoring] is true and [value] is non-blank: custom per-value color > unique auto color.
     * 2. Otherwise (toggle off or blank value): [sectionBackgroundHex] > [accentHex].
     */
    fun resolveEffectiveBannerColor(
        value: String,
        useValueColoring: Boolean,
        customValueColors: Map<String, Long>,
        sectionBackgroundHex: Long?,
        accentHex: Long,
    ): Long {
        if (useValueColoring) {
            resolveBannerColor(value, customValueColors)?.let { return it }
        }
        return sectionBackgroundHex ?: accentHex
    }

    /**
     * Deterministically computes a vivid, accessible `0xFFRRGGBB` banner color for [value].
     * Identical trimmed strings always produce the exact same ARGB color.
     */
    fun colorForValue(value: String): Long {
        val normalized = value.trim()
        val mixed = splitMix64(fnv1a64(normalized))

        val hueBits = mixed and 0xFFFFFFL
        val satBits = (mixed ushr 24) and 0xFFFFL
        val lightBits = (mixed ushr 40) and 0xFFFFL

        val hue = (hueBits.toDouble() / 16_777_216.0).toFloat() * 360f
        // Rich saturation (58%..82%) and deep lightness (30%..44%) ensure vivid distinction
        // and crisp white-text contrast in both Light and Dark themes.
        val saturation = 0.58f + (satBits.toFloat() / 65_535f) * 0.24f
        val lightness = 0.30f + (lightBits.toFloat() / 65_535f) * 0.14f

        return hslToArgb(hue, saturation, lightness)
    }

    private fun fnv1a64(text: String): Long {
        var hash = FNV_OFFSET_BASIS
        for (i in text.indices) {
            val ch = text[i].code.toLong()
            hash = (hash xor (ch and 0xFFL)) * FNV_PRIME
            if (ch > 0xFFL) {
                hash = (hash xor ((ch ushr 8) and 0xFFL)) * FNV_PRIME
            }
        }
        return hash
    }

    private fun splitMix64(seed: Long): Long {
        var z = seed + -7046029254386353131L // 0x9e3779b97f4a7c15
        z = (z xor (z ushr 30)) * -4658895280553007687L // 0xbf58476d1ce4e5b9
        z = (z xor (z ushr 27)) * -7723592293110705685L // 0x94d049bb133111eb
        return z xor (z ushr 31)
    }

    private fun hslToArgb(hDeg: Float, s: Float, l: Float): Long {
        val h = ((hDeg % 360f) + 360f) % 360f
        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = l - c / 2f

        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }

        val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)

        return (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }
}
