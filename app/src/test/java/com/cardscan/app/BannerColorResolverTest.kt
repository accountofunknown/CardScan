package com.cardscan.app

import com.cardscan.app.domain.BannerColorResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BannerColorResolverTest {

    @Test
    fun exactSameValuesAlwaysProduceIdenticalColor() {
        val first = BannerColorResolver.colorForValue("Zone A - Cold Storage")
        val second = BannerColorResolver.colorForValue("Zone A - Cold Storage")
        val trimmed = BannerColorResolver.colorForValue("  Zone A - Cold Storage  ")

        assertEquals(first, second)
        assertEquals(first, trimmed)
    }

    @Test
    fun differentValuesProduceUniqueColors() {
        val samples = listOf(
            "READY",
            "DISPATCH",
            "HOLD",
            "RTV",
            "DAMAGED",
            "ready",
            "Ready",
            "Electronics",
            "Grocery",
            "Apparel",
            "Pharmacy",
            "100",
            "101",
            "102",
        ) + (1..40).map { "Aisle $it" }

        val colors = samples.map { BannerColorResolver.colorForValue(it) }
        assertEquals("Every distinct banner value should get a unique color", samples.size, colors.toSet().size)
        assertNotEquals(
            BannerColorResolver.colorForValue("READY"),
            BannerColorResolver.colorForValue("DISPATCH"),
        )
    }

    @Test
    fun generatedColorsHaveOpaqueAlphaAndReadableContrast() {
        val samples = listOf("VIP", "Return", "Rack-01", "Rack-02", "Shelf B", "Pending QC")
        for (value in samples) {
            val argb = BannerColorResolver.colorForValue(value)
            val alpha = (argb ushr 24) and 0xFFL
            val r = ((argb ushr 16) and 0xFFL).toDouble() / 255.0
            val g = ((argb ushr 8) and 0xFFL).toDouble() / 255.0
            val b = (argb and 0xFFL).toDouble() / 255.0
            val approxLuminance = 0.2126 * r + 0.7152 * g + 0.0722 * b

            assertEquals("Alpha must be 0xFF", 0xFFL, alpha)
            assertTrue("Banner color should stay in rich readable band ($value -> $approxLuminance)", approxLuminance < 0.65)
        }
    }

    @Test
    fun blankValueReturnsNullFromOrNull() {
        assertNull(BannerColorResolver.colorForValueOrNull(""))
        assertNull(BannerColorResolver.colorForValueOrNull("   "))
        assertNull(BannerColorResolver.resolveBannerColor("   ", mapOf("READY" to 0xFF166534)))
    }

    @Test
    fun resolveBannerColorUsesCustomColorWhenConfiguredAndFallsBackToUniqueAutoColor() {
        val customMap = mapOf(
            "Zone A" to 0xFFBE123C,
            "READY" to 0xFF166534,
        )

        assertEquals(0xFFBE123C, BannerColorResolver.resolveBannerColor("Zone A", customMap))
        assertEquals(0xFFBE123C, BannerColorResolver.resolveBannerColor("  Zone A  ", customMap))
        assertEquals(0xFF166534, BannerColorResolver.resolveBannerColor("READY", customMap))
        assertEquals(
            BannerColorResolver.colorForValue("Zone B"),
            BannerColorResolver.resolveBannerColor("Zone B", customMap),
        )
    }

    @Test
    fun effectiveBannerColorRespectsToggleCustomOverridesAndSectionFallback() {
        val customMap = mapOf("VIP" to 0xFF7C3AED)
        val sectionBg = 0xFF1960A3L
        val accent = 0xFF005D42L

        // Toggle ON: custom per-value color beats static section background
        assertEquals(
            0xFF7C3AED,
            BannerColorResolver.resolveEffectiveBannerColor("VIP", true, customMap, sectionBg, accent),
        )
        // Toggle ON: non-overridden value gets its unique auto color (not masked by sectionBg)
        assertEquals(
            BannerColorResolver.colorForValue("Standard"),
            BannerColorResolver.resolveEffectiveBannerColor("Standard", true, customMap, sectionBg, accent),
        )
        // Toggle ON + blank value: falls back to sectionBg, then accent
        assertEquals(
            sectionBg,
            BannerColorResolver.resolveEffectiveBannerColor("   ", true, customMap, sectionBg, accent),
        )
        assertEquals(
            accent,
            BannerColorResolver.resolveEffectiveBannerColor("", true, customMap, null, accent),
        )
        // Toggle OFF: forces static sectionBg (or accent if sectionBg is null)
        assertEquals(
            sectionBg,
            BannerColorResolver.resolveEffectiveBannerColor("VIP", false, customMap, sectionBg, accent),
        )
        assertEquals(
            accent,
            BannerColorResolver.resolveEffectiveBannerColor("VIP", false, customMap, null, accent),
        )
    }
}
