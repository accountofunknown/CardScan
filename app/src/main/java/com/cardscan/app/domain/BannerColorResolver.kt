package com.cardscan.app.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class RgbChannels(val r: Int, val g: Int, val b: Int)

data class HslChannels(val h: Float, val s: Float, val l: Float)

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

    fun argbToRgb(argb: Long): RgbChannels = RgbChannels(
        r = ((argb ushr 16) and 0xFFL).toInt(),
        g = ((argb ushr 8) and 0xFFL).toInt(),
        b = (argb and 0xFFL).toInt(),
    )

    fun rgbToArgb(r: Int, g: Int, b: Int): Long {
        val cr = r.coerceIn(0, 255).toLong()
        val cg = g.coerceIn(0, 255).toLong()
        val cb = b.coerceIn(0, 255).toLong()
        return (0xFFL shl 24) or (cr shl 16) or (cg shl 8) or cb
    }

    fun argbToHsl(argb: Long): HslChannels {
        val rgb = argbToRgb(argb)
        val r = rgb.r / 255f
        val g = rgb.g / 255f
        val b = rgb.b / 255f

        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        val l = (maxC + minC) / 2f

        if (delta == 0f) {
            return HslChannels(0f, 0f, l)
        }

        val s = delta / (1f - abs(2f * l - 1f))
        val rawH = when (maxC) {
            r -> ((g - b) / delta) % 6f
            g -> ((b - r) / delta) + 2f
            else -> ((r - g) / delta) + 4f
        }
        val h = ((rawH * 60f) + 360f) % 360f
        return HslChannels(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    fun hslToArgb(hDeg: Float, s: Float, l: Float): Long {
        val cs = s.coerceIn(0f, 1f)
        val cl = l.coerceIn(0f, 1f)
        val h = ((hDeg % 360f) + 360f) % 360f
        val c = (1f - abs(2f * cl - 1f)) * cs
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = cl - c / 2f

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

    /**
     * Checks whether [candidateHex] is already assigned to a different distinct value
     * in the same Top Banner column (either explicitly via [customValueColors] or
     * automatically via [colorForValue]). Returns the conflicting value name, or `null`
     * if [candidateHex] is unassigned.
     */
    fun findColorConflict(
        targetValue: String,
        candidateHex: Long,
        allDistinctValues: Collection<String>,
        customValueColors: Map<String, Long>,
    ): String? {
        val target = targetValue.trim()
        val candidateRgb = candidateHex and 0x00FFFFFFL

        // 1. Check explicitly assigned custom colors first
        for ((otherRaw, hex) in customValueColors) {
            val other = otherRaw.trim()
            if (other.isEmpty() || other == target) continue
            if ((hex and 0x00FFFFFFL) == candidateRgb) return other
        }

        // 2. Check effective colors of all other distinct values in the column
        for (otherRaw in allDistinctValues) {
            val other = otherRaw.trim()
            if (other.isEmpty() || other == target) continue
            val effectiveHex = customValueColors[other] ?: colorForValue(other)
            if ((effectiveHex and 0x00FFFFFFL) == candidateRgb) return other
        }

        return null
    }

    /**
     * Returns a map of `0xFFRRGGBB -> ownerValue` for all other distinct values in the
     * Top Banner column (excluding [excludeValue]), used for live conflict warnings in the picker.
     */
    fun assignedColorOwners(
        excludeValue: String,
        allDistinctValues: Collection<String>,
        customValueColors: Map<String, Long>,
    ): Map<Long, String> {
        val excluded = excludeValue.trim()
        val owners = LinkedHashMap<Long, String>()

        for ((otherRaw, hex) in customValueColors) {
            val other = otherRaw.trim()
            if (other.isEmpty() || other == excluded) continue
            val opaque = 0xFF000000L or (hex and 0x00FFFFFFL)
            owners.putIfAbsent(opaque, other)
        }
        for (otherRaw in allDistinctValues) {
            val other = otherRaw.trim()
            if (other.isEmpty() || other == excluded) continue
            val effectiveHex = customValueColors[other] ?: colorForValue(other)
            val opaque = 0xFF000000L or (effectiveHex and 0x00FFFFFFL)
            owners.putIfAbsent(opaque, other)
        }
        return owners
    }

    /**
     * Generates a rich, readable `0xFFRRGGBB` color that is guaranteed not to collide
     * with any color currently assigned (custom or auto) to values in the same column
     * or with [excludedHex].
     */
    fun suggestUnassignedColor(
        targetValue: String,
        allDistinctValues: Collection<String>,
        customValueColors: Map<String, Long>,
        excludedHex: Long? = null,
    ): Long {
        val usedRgb = HashSet<Long>()
        excludedHex?.let { usedRgb.add(it and 0x00FFFFFFL) }
        for ((_, hex) in customValueColors) {
            usedRgb.add(hex and 0x00FFFFFFL)
        }
        for (otherRaw in allDistinctValues) {
            val other = otherRaw.trim()
            if (other.isEmpty()) continue
            val effectiveHex = customValueColors[other] ?: colorForValue(other)
            usedRgb.add(effectiveHex and 0x00FFFFFFL)
        }

        val baseHsl = argbToHsl(colorForValue(targetValue.ifBlank { "default" }))
        val goldenAngle = 137.508f
        for (step in 1..256) {
            val h = (baseHsl.h + step * goldenAngle) % 360f
            val s = 0.64f + ((step % 5) * 0.04f)
            val l = 0.34f + (((step / 5) % 4) * 0.03f)
            val candidate = hslToArgb(h, s, l)
            if ((candidate and 0x00FFFFFFL) !in usedRgb) {
                return candidate
            }
        }
        // Fallback linear RGB probe if somehow all 256 HSL steps collided
        for (r in 32..200 step 17) {
            for (g in 32..200 step 19) {
                for (b in 32..200 step 23) {
                    val candidate = rgbToArgb(r, g, b)
                    if ((candidate and 0x00FFFFFFL) !in usedRgb) return candidate
                }
            }
        }
        return 0xFF005D42L
    }
}
