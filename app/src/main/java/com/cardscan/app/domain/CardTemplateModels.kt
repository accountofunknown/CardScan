package com.cardscan.app.domain

import java.util.Locale

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Serializable
enum class SlotRole(val label: String) {
    TOP_BANNER("Top Banner"),
    CARD_TITLE("Card Title"),
    SUBTITLE("Subtitle"),
    PILL_TAG("Pill Tag"),
    TWO_COL_SPEC("Spec Grid"),
    FULL_WIDTH("Full-Width Row"),
    HIDDEN("Hidden"),
}

@Serializable
enum class CardDensity(val label: String) {
    STANDARD("Standard"),
    COMPACT("Compact"),
}

@Serializable
enum class CardFontScale(val label: String, val multiplier: Float) {
    SMALL("Small", 0.90f),
    MEDIUM("Medium", 1.0f),
    LARGE("Large", 1.15f),
}

@Serializable
enum class CardTextAlign(val label: String) {
    START("Left"),
    CENTER("Center"),
    END("Right"),
}

@Serializable
enum class CardSection(val label: String) {
    HEADER("Title & Subtitle"),
    PILLS("Pill Tags"),
    SPECS("Spec Grid"),
    FULL_ROWS("Full-Width Rows");

    companion object {
        val defaultOrder: List<CardSection> = listOf(HEADER, PILLS, SPECS, FULL_ROWS)
    }
}

@Serializable
enum class AccentPreset(val label: String, val hex: Long) {
    EMERALD("Emerald", 0xFF005D42),
    TERRACOTTA("Terracotta", 0xFF972B19),
    COBALT("Cobalt", 0xFF1960A3),
    FOREST("Forest", 0xFF166534),
    TEAL("Teal", 0xFF005B6B),
    AMBER("Amber", 0xFFB45309),
    SLATE("Slate", 0xFF334155),
}

@Immutable
@Serializable
data class CardSectionStyle(
    val widthFraction: Float = 1.0f,
    val minHeightDp: Int = 0,
    val paddingDp: Int? = null,
    val cornerRadiusDp: Int = 0,
    val borderWidthDp: Int = 0,
    val backgroundHex: Long? = null,
    val textColorHex: Long? = null,
    val borderColorHex: Long? = null,
    val textAlign: CardTextAlign? = null,
    val fontScaleMultiplier: Float = 1.0f,
) {
    val isDefault: Boolean
        get() = widthFraction == 1.0f &&
            minHeightDp == 0 &&
            paddingDp == null &&
            cornerRadiusDp == 0 &&
            borderWidthDp == 0 &&
            backgroundHex == null &&
            textColorHex == null &&
            borderColorHex == null &&
            textAlign == null &&
            fontScaleMultiplier == 1.0f
}

@Immutable
@Serializable
data class CardSlotConfig(
    val columnName: String,
    val displayLabel: String = columnName,
    val role: SlotRole = SlotRole.TWO_COL_SPEC,
    val visible: Boolean = true,
    val highlighted: Boolean = false,
    val order: Int = 0,
    val customTextColorHex: Long? = null,
    val customBgColorHex: Long? = null,
    val boldValue: Boolean = false,
    val fontScaleMultiplier: Float = 1.0f,
)

@Immutable
@Serializable
data class CardTemplate(
    val id: String,
    val workbookId: Long,
    val sheetName: String,
    val name: String,
    val density: CardDensity = CardDensity.STANDARD,
    val showColumnLabels: Boolean = true,
    val fontScale: CardFontScale = CardFontScale.MEDIUM,
    val accentPreset: AccentPreset = AccentPreset.EMERALD,
    val slots: List<CardSlotConfig> = emptyList(),
    // Card Dimensions & Shape
    val widthFraction: Float = 1.0f,
    val minHeightDp: Int = 0,
    val cornerRadiusDp: Int = 12,
    val paddingDp: Int = 16,
    val sectionSpacingDp: Int = 12,
    val borderWidthDp: Int = 1,
    val elevationDp: Int = 2,
    val specColumns: Int = 2,
    val textAlign: CardTextAlign = CardTextAlign.START,
    // Card Colors (null = theme/auto default)
    val accentHex: Long? = null,
    val cardBackgroundHex: Long? = null,
    val textColorHex: Long? = null,
    val borderColorHex: Long? = null,
    val bannerTextHex: Long? = null,
    val useSemanticBannerColor: Boolean = true,
    val bannerValueColors: Map<String, Long> = emptyMap(),
    // Section Visibility & Ordering
    val showTopBanner: Boolean = true,
    val showHeaderSection: Boolean = true,
    val showPillTags: Boolean = true,
    val showSpecGrid: Boolean = true,
    val showFullWidthRows: Boolean = true,
    val showDividers: Boolean = true,
    val showSheetTag: Boolean = true,
    val sectionOrder: List<CardSection> = CardSection.defaultOrder,
    // Per-Section Independent Styling
    val topBannerStyle: CardSectionStyle = CardSectionStyle(),
    val sectionStyles: Map<CardSection, CardSectionStyle> = emptyMap(),
) {
    fun styleFor(section: CardSection): CardSectionStyle =
        sectionStyles[section] ?: CardSectionStyle()
}

/**
 * Generates an intelligent default card template from a worksheet's column headers.
 */
object DefaultTemplateBuilder {

    private val statusHints = listOf("status", "state", "dispatch", "action", "rtv", "offer", "flag", "priority")
    private val titleHints = listOf("name", "title", "item", "product", "description", "desc", "article")
    private val subtitleHints = listOf("sku", "code", "barcode", "ean", "upc", "qr", "id", "part")
    private val pillHints = listOf("zone", "category", "cat", "dept", "department", "type", "brand", "tag", "group")

    fun buildDefault(
        id: String,
        workbookId: Long,
        sheetName: String,
        templateName: String,
        columns: List<String>,
        keyColumns: Set<String>,
    ): CardTemplate {
        var hasBanner = false
        var hasTitle = false
        var hasSubtitle = false

        val slots = columns.mapIndexed { index, col ->
            val lower = col.lowercase(Locale.ROOT)
            val role = when {
                !hasBanner && statusHints.any { lower.contains(it) } -> {
                    hasBanner = true
                    SlotRole.TOP_BANNER
                }
                !hasTitle && titleHints.any { lower.contains(it) } -> {
                    hasTitle = true
                    SlotRole.CARD_TITLE
                }
                !hasSubtitle && (keyColumns.contains(col) || subtitleHints.any { lower.contains(it) }) -> {
                    hasSubtitle = true
                    SlotRole.SUBTITLE
                }
                pillHints.any { lower.contains(it) } -> SlotRole.PILL_TAG
                else -> SlotRole.TWO_COL_SPEC
            }
            CardSlotConfig(
                columnName = col,
                displayLabel = col,
                role = role,
                visible = true,
                highlighted = role == SlotRole.TOP_BANNER,
                order = index,
            )
        }.toMutableList()

        // Ensure at least one Card Title exists if none matched heuristics
        if (!hasTitle && slots.isNotEmpty()) {
            val candidateIndex = slots.indexOfFirst { it.role == SlotRole.TWO_COL_SPEC }
                .takeIf { it >= 0 } ?: 0
            slots[candidateIndex] = slots[candidateIndex].copy(role = SlotRole.CARD_TITLE)
        }

        return CardTemplate(
            id = id,
            workbookId = workbookId,
            sheetName = sheetName,
            name = templateName,
            slots = slots,
        )
    }
}

/**
 * Migrates an existing user-customized CardTemplate when an updated version of the
 * same spreadsheet is re-imported, preserving styling, section order, and slot roles
 * while gracefully dropping removed columns and appending newly added columns.
 */
object TemplateMigrator {
    fun migrateTemplateForUpdatedColumns(
        existing: CardTemplate,
        newId: String,
        newWorkbookId: Long,
        newColumns: List<String>,
    ): CardTemplate {
        val columnSet = newColumns.toSet()
        val retainedSlots = existing.slots
            .filter { it.columnName in columnSet }
            .sortedBy { it.order }
        val retainedNames = retainedSlots.map { it.columnName }.toSet()
        val addedSlots = newColumns
            .filter { it !in retainedNames }
            .map { col ->
                CardSlotConfig(
                    columnName = col,
                    displayLabel = col,
                    role = SlotRole.TWO_COL_SPEC,
                    visible = true,
                    highlighted = false,
                    order = 0,
                )
            }
        val mergedSlots = (retainedSlots + addedSlots).mapIndexed { idx, slot ->
            slot.copy(order = idx)
        }
        return existing.copy(
            id = newId,
            workbookId = newWorkbookId,
            slots = mergedSlots,
        )
    }
}
