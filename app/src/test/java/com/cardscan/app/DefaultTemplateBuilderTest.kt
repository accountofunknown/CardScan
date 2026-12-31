package com.cardscan.app

import com.cardscan.app.domain.AccentPreset
import com.cardscan.app.domain.CardSection
import com.cardscan.app.domain.CardSectionStyle
import com.cardscan.app.domain.CardTemplate
import com.cardscan.app.domain.CardTextAlign
import com.cardscan.app.domain.DefaultTemplateBuilder
import com.cardscan.app.domain.SlotRole
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultTemplateBuilderTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun assignsSemanticSlotRolesForWarehouseColumns() {
        val template = DefaultTemplateBuilder.buildDefault(
            id = "tpl-1",
            workbookId = 1L,
            sheetName = "Outbound_Pallets",
            templateName = "Standard Card",
            columns = listOf("Barcode_EAN", "Item_Name", "Status", "Bin_Location", "Qty_Cases"),
            keyColumns = setOf("Barcode_EAN"),
        )
        assertEquals("Standard Card", template.name)
        assertEquals(AccentPreset.EMERALD, template.accentPreset)
        assertEquals(5, template.slots.size)
        assertTrue(template.slots.any { it.columnName == "Status" && it.role == SlotRole.TOP_BANNER })
        assertTrue(template.slots.any { it.columnName == "Item_Name" && it.role == SlotRole.CARD_TITLE })
    }

    @Test
    fun roundTripsFullAndPerSectionCustomizationAndLegacyJson() {
        val base = DefaultTemplateBuilder.buildDefault(
            id = "tpl-custom",
            workbookId = 7L,
            sheetName = "Offers",
            templateName = "Section Styled",
            columns = listOf("EAN", "Title", "Price"),
            keyColumns = setOf("EAN"),
        )
        val customized = base.copy(
            widthFraction = 0.85f,
            minHeightDp = 240,
            cornerRadiusDp = 20,
            paddingDp = 18,
            sectionSpacingDp = 10,
            borderWidthDp = 2,
            elevationDp = 6,
            specColumns = 3,
            textAlign = CardTextAlign.CENTER,
            accentHex = 0xFF7C3AED,
            cardBackgroundHex = 0xFF0F172A,
            textColorHex = 0xFFFFFFFF,
            borderColorHex = 0xFF334155,
            bannerTextHex = 0xFFFDE68A,
            useSemanticBannerColor = false,
            bannerValueColors = mapOf("Zone A" to 0xFFBE123C, "Hold" to 0xFFB45309),
            showTopBanner = true,
            showDividers = false,
            showSheetTag = false,
            sectionOrder = listOf(CardSection.SPECS, CardSection.HEADER, CardSection.FULL_ROWS, CardSection.PILLS),
            topBannerStyle = CardSectionStyle(
                widthFraction = 0.90f,
                minHeightDp = 56,
                paddingDp = 12,
                cornerRadiusDp = 10,
                borderWidthDp = 1,
                backgroundHex = 0xFF1960A3,
                textColorHex = 0xFFFFFFFF,
                borderColorHex = 0xFF93C5FD,
                textAlign = CardTextAlign.CENTER,
                fontScaleMultiplier = 1.15f,
            ),
            sectionStyles = mapOf(
                CardSection.HEADER to CardSectionStyle(
                    widthFraction = 0.80f,
                    minHeightDp = 96,
                    paddingDp = 14,
                    cornerRadiusDp = 12,
                    borderWidthDp = 2,
                    backgroundHex = 0xFF1E293B,
                    textColorHex = 0xFFFDE68A,
                    borderColorHex = 0xFFF59E0B,
                    textAlign = CardTextAlign.CENTER,
                    fontScaleMultiplier = 1.15f,
                ),
                CardSection.SPECS to CardSectionStyle(
                    widthFraction = 1.0f,
                    minHeightDp = 120,
                    backgroundHex = 0xFFF0FDF4,
                    textColorHex = 0xFF166534,
                ),
            ),
            slots = base.slots.map {
                if (it.columnName == "Price") {
                    it.copy(
                        customTextColorHex = 0xFFFDE68A,
                        customBgColorHex = 0xFF1E293B,
                        boldValue = true,
                        fontScaleMultiplier = 1.30f,
                    )
                } else {
                    it
                }
            },
        )

        val encoded = json.encodeToString(customized)
        val decoded = json.decodeFromString<CardTemplate>(encoded)
        assertEquals(customized, decoded)
        assertEquals(0.80f, decoded.styleFor(CardSection.HEADER).widthFraction)
        assertEquals(96, decoded.styleFor(CardSection.HEADER).minHeightDp)
        assertEquals(0xFF1960A3, decoded.topBannerStyle.backgroundHex)
        assertEquals(0xFFBE123C, decoded.bannerValueColors["Zone A"])
        assertEquals(0xFFB45309, decoded.bannerValueColors["Hold"])
        assertTrue(decoded.styleFor(CardSection.PILLS).isDefault)

        // Verify legacy v1.0/v1.1/v1.2 JSON without sectionStyles still deserializes cleanly
        val legacyJson = """{"id":"old-1","workbookId":1,"sheetName":"Sheet1","name":"Legacy"}"""
        val legacy = json.decodeFromString<CardTemplate>(legacyJson)
        assertEquals(AccentPreset.EMERALD, legacy.accentPreset)
        assertEquals(1.0f, legacy.widthFraction)
        assertEquals(0, legacy.minHeightDp)
        assertTrue(legacy.topBannerStyle.isDefault)
        assertTrue(legacy.bannerValueColors.isEmpty())
        assertTrue(legacy.sectionStyles.isEmpty())
        assertFalse(customized.useSemanticBannerColor)
    }

    @Test
    fun migratesCustomTemplateWhenColumnsChangeOnReimport() {
        val original = DefaultTemplateBuilder.buildDefault(
            id = "tpl-old",
            workbookId = 1L,
            sheetName = "Stock",
            templateName = "Warehouse Custom",
            columns = listOf("SKU", "Item_Name", "Obsolete_Col"),
            keyColumns = setOf("SKU"),
        ).copy(accentHex = 0xFF005D42)

        val migrated = com.cardscan.app.domain.TemplateMigrator.migrateTemplateForUpdatedColumns(
            existing = original,
            newId = "tpl-new",
            newWorkbookId = 2L,
            newColumns = listOf("SKU", "Item_Name", "Bin_Location"),
        )

        org.junit.Assert.assertEquals("Warehouse Custom", migrated.name)
        org.junit.Assert.assertEquals(2L, migrated.workbookId)
        org.junit.Assert.assertEquals(0xFF005D42, migrated.accentHex)
        org.junit.Assert.assertEquals(listOf("SKU", "Item_Name", "Bin_Location"), migrated.slots.map { it.columnName })
    }
}
