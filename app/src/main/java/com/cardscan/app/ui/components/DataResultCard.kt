package com.cardscan.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cardscan.app.domain.CardDensity
import com.cardscan.app.domain.CardSection
import com.cardscan.app.domain.CardSectionStyle
import com.cardscan.app.domain.CardSlotConfig
import com.cardscan.app.domain.CardTemplate
import com.cardscan.app.domain.CardTextAlign
import com.cardscan.app.domain.SlotRole
import com.cardscan.app.ui.theme.CardScanThemeTokens
import com.cardscan.app.ui.theme.MonoLargeStyle
import com.cardscan.app.ui.theme.MonoSmallStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DataResultCard(
    template: CardTemplate,
    rowValues: Map<String, String>,
    badgeRightText: String,
    sheetName: String,
    modifier: Modifier = Modifier,
    onCopyCard: (() -> Unit)? = null,
) {
    val semantic = CardScanThemeTokens.semantic
    val baseScale = template.fontScale.multiplier
    val isCompact = template.density == CardDensity.COMPACT
    val cardPadding = (if (isCompact) (template.paddingDp - 4).coerceAtLeast(6) else template.paddingDp).dp
    val sectionSpacing = (if (isCompact) (template.sectionSpacingDp - 4).coerceAtLeast(4) else template.sectionSpacingDp).dp
    val accentColor = Color(template.accentHex ?: template.accentPreset.hex)

    val cardBgColor = template.cardBackgroundHex?.let(::Color) ?: MaterialTheme.colorScheme.surfaceContainerLowest
    val cardPrimaryText = template.textColorHex?.let(::Color)
        ?: if (template.cardBackgroundHex != null) autoContrastColor(cardBgColor) else MaterialTheme.colorScheme.onSurface
    val cardSecondaryText = if (template.textColorHex != null || template.cardBackgroundHex != null) {
        cardPrimaryText.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val cardCellSurface = if (template.cardBackgroundHex != null) {
        if (cardBgColor.luminance() > 0.5f) Color.Black.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.08f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val cardBorderColor = template.borderColorHex?.let(::Color) ?: MaterialTheme.colorScheme.outlineVariant
    val dividerColor = cardBorderColor.copy(alpha = 0.55f)

    val groupedSlots = remember(template.slots) {
        val ordered = template.slots
            .filter { it.visible && it.role != SlotRole.HIDDEN }
            .sortedBy { it.order }
        GroupedCardSlots(
            bannerSlot = ordered.firstOrNull { it.role == SlotRole.TOP_BANNER },
            titleSlots = ordered.filter { it.role == SlotRole.CARD_TITLE },
            subtitleSlots = ordered.filter { it.role == SlotRole.SUBTITLE },
            pillSlots = ordered.filter { it.role == SlotRole.PILL_TAG },
            specSlots = ordered.filter { it.role == SlotRole.TWO_COL_SPEC },
            fullRowSlots = ordered.filter { it.role == SlotRole.FULL_WIDTH },
        )
    }
    val bannerSlot = groupedSlots.bannerSlot
    val titleSlots = groupedSlots.titleSlots
    val subtitleSlots = groupedSlots.subtitleSlots
    val pillSlots = groupedSlots.pillSlots
    val specSlots = groupedSlots.specSlots
    val fullRowSlots = groupedSlots.fullRowSlots

    val bannerText = bannerSlot?.let { rowValues[it.columnName] }.orEmpty().ifBlank { "MATCHED" }
    val bannerStyle = template.topBannerStyle
    val computedBannerBg = if (template.useSemanticBannerColor) {
        resolveSemanticBannerColor(
            bannerValue = bannerText,
            defaultAccent = accentColor,
            success = semantic.success,
            warning = semantic.warning,
            error = MaterialTheme.colorScheme.error,
        )
    } else {
        accentColor
    }
    val bannerColor = bannerStyle.backgroundHex?.let(::Color) ?: computedBannerBg
    val bannerTextColor = bannerStyle.textColorHex?.let(::Color)
        ?: template.bannerTextHex?.let(::Color)
        ?: autoContrastColor(bannerColor)
    val bannerAlign = bannerStyle.textAlign ?: template.textAlign
    val bannerScale = baseScale * bannerStyle.fontScaleMultiplier

    val sectionsToRender = remember(template.sectionOrder) {
        val base = template.sectionOrder.ifEmpty { CardSection.defaultOrder }
        base + CardSection.defaultOrder.filterNot { it in base }
    }
    val specColCount = template.specColumns.coerceIn(1, 3)

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(template.widthFraction.coerceIn(0.65f, 1.0f))
                .then(
                    if (template.minHeightDp > 0) Modifier.heightIn(min = template.minHeightDp.dp) else Modifier
                ),
            shape = RoundedCornerShape(template.cornerRadiusDp.coerceIn(0, 32).dp),
            color = cardBgColor,
            border = if (template.borderWidthDp > 0) {
                BorderStroke(template.borderWidthDp.coerceIn(1, 6).dp, cardBorderColor)
            } else {
                null
            },
            shadowElevation = template.elevationDp.coerceIn(0, 16).dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Top Status Banner (with independent section styling)
                if (template.showTopBanner) {
                    val bannerBoxAlign = when (bannerAlign) {
                        CardTextAlign.START -> Alignment.CenterStart
                        CardTextAlign.CENTER -> Alignment.Center
                        CardTextAlign.END -> Alignment.CenterEnd
                    }
                    val bannerBorder = if (bannerStyle.borderWidthDp > 0) {
                        BorderStroke(
                            bannerStyle.borderWidthDp.coerceIn(1, 6).dp,
                            bannerStyle.borderColorHex?.let(::Color) ?: cardBorderColor,
                        )
                    } else {
                        null
                    }
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = bannerBoxAlign,
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth(bannerStyle.widthFraction.coerceIn(0.50f, 1.0f))
                                .then(
                                    if (bannerStyle.minHeightDp > 0) {
                                        Modifier.heightIn(min = bannerStyle.minHeightDp.dp)
                                    } else {
                                        Modifier
                                    }
                                ),
                            shape = RoundedCornerShape(bannerStyle.cornerRadiusDp.coerceIn(0, 28).dp),
                            color = bannerColor,
                            border = bannerBorder,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = bannerStyle.paddingDp?.dp ?: cardPadding,
                                        vertical = bannerStyle.paddingDp?.dp ?: if (isCompact) 8.dp else 10.dp,
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = when (bannerAlign) {
                                    CardTextAlign.CENTER -> Arrangement.Center
                                    CardTextAlign.END -> Arrangement.End
                                    CardTextAlign.START -> Arrangement.SpaceBetween
                                },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = if (bannerAlign == CardTextAlign.START) Modifier.weight(1f) else Modifier,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = bannerTextColor,
                                        modifier = Modifier.size((16f * bannerStyle.fontScaleMultiplier).coerceIn(12f, 24f).dp),
                                    )
                                    Text(
                                        text = bannerText.uppercase(Locale.getDefault()),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontSize = (13f * bannerScale * (bannerSlot?.fontScaleMultiplier ?: 1f)).sp,
                                            letterSpacing = 0.4.sp,
                                        ),
                                        color = bannerTextColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (badgeRightText.isNotBlank()) {
                                    if (bannerAlign != CardTextAlign.START) {
                                        Spacer(modifier = Modifier.size(10.dp))
                                    }
                                    Text(
                                        text = badgeRightText,
                                        style = MonoSmallStyle.copy(fontSize = (12f * bannerScale).sp),
                                        color = bannerTextColor.copy(alpha = 0.90f),
                                    )
                                }
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(cardPadding),
                    verticalArrangement = Arrangement.spacedBy(sectionSpacing),
                ) {
                    var renderedAnySection = false

                    sectionsToRender.forEach { section ->
                        val secStyle = template.styleFor(section)
                        val secBg = secStyle.backgroundHex?.let(::Color)
                        val secPrimaryText = secStyle.textColorHex?.let(::Color)
                            ?: if (secBg != null) autoContrastColor(secBg) else cardPrimaryText
                        val secSecondaryText = if (secStyle.textColorHex != null || secBg != null) {
                            secPrimaryText.copy(alpha = 0.72f)
                        } else {
                            cardSecondaryText
                        }
                        val secCellBg = if (secBg != null) {
                            if (secBg.luminance() > 0.5f) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.10f)
                        } else {
                            cardCellSurface
                        }
                        val secAlignEnum = secStyle.textAlign ?: template.textAlign
                        val secTextAlign = secAlignEnum.toComposeTextAlign()
                        val secHorizontalAlign = secAlignEnum.toHorizontalAlignment()
                        val secScale = baseScale * secStyle.fontScaleMultiplier

                        when (section) {
                            CardSection.HEADER -> if (template.showHeaderSection) {
                                if (renderedAnySection && template.showDividers) {
                                    HorizontalDivider(color = dividerColor)
                                }
                                renderedAnySection = true
                                SectionContainer(
                                    style = secStyle,
                                    align = secAlignEnum,
                                    fallbackBorderColor = cardBorderColor,
                                ) {
                                    val primaryTitleSlot = titleSlots.firstOrNull()
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            horizontalAlignment = secHorizontalAlign,
                                            verticalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            val titleValue = primaryTitleSlot
                                                ?.let { rowValues[it.columnName] }
                                                ?.takeIf { it.isNotBlank() }
                                                ?: rowValues.values.firstOrNull { it.isNotBlank() }
                                                ?: "Unnamed Record"

                                            val titleScale = secScale * (primaryTitleSlot?.fontScaleMultiplier ?: 1f)
                                            val titleColor = primaryTitleSlot?.customTextColorHex?.let(::Color)
                                                ?: secStyle.textColorHex?.let(::Color)
                                                ?: if (primaryTitleSlot?.highlighted == true) accentColor else secPrimaryText

                                            Text(
                                                text = titleValue,
                                                style = MaterialTheme.typography.headlineMedium.copy(
                                                    fontSize = (20f * titleScale).sp,
                                                    lineHeight = (26f * titleScale).sp,
                                                    fontWeight = if (primaryTitleSlot?.boldValue == true) FontWeight.ExtraBold else FontWeight.Bold,
                                                ),
                                                color = titleColor,
                                                textAlign = secTextAlign,
                                                modifier = Modifier.fillMaxWidth(),
                                            )

                                            if (subtitleSlots.isNotEmpty()) {
                                                val subText = subtitleSlots.mapNotNull { slot ->
                                                    val v = rowValues[slot.columnName]?.takeIf { it.isNotBlank() }
                                                        ?: return@mapNotNull null
                                                    if (template.showColumnLabels && subtitleSlots.size == 1) {
                                                        "${slot.displayLabel}: $v"
                                                    } else {
                                                        v
                                                    }
                                                }.joinToString("  •  ")

                                                if (subText.isNotEmpty()) {
                                                    val subSlot = subtitleSlots.first()
                                                    Text(
                                                        text = subText,
                                                        style = MonoSmallStyle.copy(
                                                            fontSize = (12.5f * secScale * subSlot.fontScaleMultiplier).sp,
                                                            fontWeight = if (subSlot.boldValue) FontWeight.Bold else FontWeight.SemiBold,
                                                        ),
                                                        color = subSlot.customTextColorHex?.let(::Color) ?: secSecondaryText,
                                                        textAlign = secTextAlign,
                                                        modifier = Modifier.fillMaxWidth(),
                                                    )
                                                }
                                            }
                                        }

                                        if (onCopyCard != null) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = secCellBg,
                                                border = BorderStroke(1.dp, cardBorderColor.copy(alpha = 0.6f)),
                                            ) {
                                                IconButton(
                                                    onClick = onCopyCard,
                                                    modifier = Modifier.size(36.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.ContentCopy,
                                                        contentDescription = "Copy card details",
                                                        tint = secSecondaryText,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            CardSection.PILLS -> if (template.showPillTags && (pillSlots.isNotEmpty() || (template.showSheetTag && !isCompact && sheetName.isNotBlank()))) {
                                if (renderedAnySection && template.showDividers) {
                                    HorizontalDivider(color = dividerColor)
                                }
                                renderedAnySection = true
                                SectionContainer(
                                    style = secStyle,
                                    align = secAlignEnum,
                                    fallbackBorderColor = cardBorderColor,
                                ) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(
                                            6.dp,
                                            alignment = secHorizontalAlign,
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        pillSlots.forEach { slot ->
                                            val value = rowValues[slot.columnName]?.takeIf { it.isNotBlank() } ?: return@forEach
                                            val text = if (template.showColumnLabels) "${slot.displayLabel}: $value" else value
                                            val pillBg = slot.customBgColorHex?.let(::Color)
                                                ?: if (slot.highlighted) accentColor.copy(alpha = 0.16f) else secCellBg
                                            val pillFg = slot.customTextColorHex?.let(::Color)
                                                ?: secStyle.textColorHex?.let(::Color)
                                                ?: if (slot.highlighted) accentColor else secPrimaryText
                                            Surface(
                                                shape = CircleShape,
                                                color = pillBg,
                                                contentColor = pillFg,
                                            ) {
                                                Text(
                                                    text = text,
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontSize = (12f * secScale * slot.fontScaleMultiplier).sp,
                                                        fontWeight = if (slot.boldValue) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                    ),
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                )
                                            }
                                        }
                                        if (template.showSheetTag && sheetName.isNotBlank() && !isCompact) {
                                            Surface(
                                                shape = CircleShape,
                                                color = secCellBg,
                                                contentColor = secSecondaryText,
                                            ) {
                                                Text(
                                                    text = "Sheet: $sheetName",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = (11.5f * secScale).sp),
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            CardSection.SPECS -> if (template.showSpecGrid && specSlots.isNotEmpty()) {
                                if (renderedAnySection && template.showDividers) {
                                    HorizontalDivider(color = dividerColor)
                                }
                                renderedAnySection = true
                                SectionContainer(
                                    style = secStyle,
                                    align = secAlignEnum,
                                    fallbackBorderColor = cardBorderColor,
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        specSlots.chunked(specColCount).forEach { rowSlots ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                rowSlots.forEach { slot ->
                                                    SpecCellBox(
                                                        slot = slot,
                                                        value = rowValues[slot.columnName].orEmpty().ifBlank { "—" },
                                                        showLabel = template.showColumnLabels,
                                                        scale = secScale,
                                                        isCompact = isCompact,
                                                        accentColor = accentColor,
                                                        defaultBgColor = secCellBg,
                                                        primaryTextColor = secPrimaryText,
                                                        secondaryTextColor = secSecondaryText,
                                                        textAlign = secTextAlign,
                                                        horizontalAlign = secHorizontalAlign,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                }
                                                repeat(specColCount - rowSlots.size) {
                                                    Spacer(modifier = Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            CardSection.FULL_ROWS -> if (template.showFullWidthRows && fullRowSlots.isNotEmpty()) {
                                if (renderedAnySection && template.showDividers) {
                                    HorizontalDivider(color = dividerColor)
                                }
                                renderedAnySection = true
                                SectionContainer(
                                    style = secStyle,
                                    align = secAlignEnum,
                                    fallbackBorderColor = cardBorderColor,
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        fullRowSlots.forEach { slot ->
                                            SpecCellBox(
                                                slot = slot,
                                                value = rowValues[slot.columnName].orEmpty().ifBlank { "—" },
                                                showLabel = template.showColumnLabels,
                                                scale = secScale,
                                                isCompact = isCompact,
                                                accentColor = accentColor,
                                                defaultBgColor = secCellBg,
                                                primaryTextColor = secPrimaryText,
                                                secondaryTextColor = secSecondaryText,
                                                textAlign = secTextAlign,
                                                horizontalAlign = secHorizontalAlign,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionContainer(
    style: CardSectionStyle,
    align: CardTextAlign,
    fallbackBorderColor: Color,
    content: @Composable () -> Unit,
) {
    val boxAlign = when (align) {
        CardTextAlign.START -> Alignment.CenterStart
        CardTextAlign.CENTER -> Alignment.Center
        CardTextAlign.END -> Alignment.CenterEnd
    }
    val hasVisualBox = style.backgroundHex != null || style.borderWidthDp > 0
    val resolvedPadding = style.paddingDp?.coerceIn(0, 32)?.dp ?: if (hasVisualBox) 10.dp else 0.dp
    val border = if (style.borderWidthDp > 0) {
        BorderStroke(
            style.borderWidthDp.coerceIn(1, 6).dp,
            style.borderColorHex?.let(::Color) ?: fallbackBorderColor,
        )
    } else {
        null
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = boxAlign,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(style.widthFraction.coerceIn(0.50f, 1.0f))
                .then(
                    if (style.minHeightDp > 0) Modifier.heightIn(min = style.minHeightDp.dp) else Modifier
                ),
            shape = RoundedCornerShape(style.cornerRadiusDp.coerceIn(0, 28).dp),
            color = style.backgroundHex?.let(::Color) ?: Color.Transparent,
            border = border,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(resolvedPadding),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun SpecCellBox(
    slot: CardSlotConfig,
    value: String,
    showLabel: Boolean,
    scale: Float,
    isCompact: Boolean,
    accentColor: Color,
    defaultBgColor: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    textAlign: TextAlign,
    horizontalAlign: Alignment.Horizontal,
    modifier: Modifier = Modifier,
) {
    val bgColor = slot.customBgColorHex?.let(::Color)
        ?: if (slot.highlighted) accentColor.copy(alpha = 0.12f) else defaultBgColor
    val border = if (slot.highlighted || slot.customBgColorHex != null) {
        BorderStroke(1.dp, (slot.customTextColorHex?.let(::Color) ?: accentColor).copy(alpha = 0.45f))
    } else {
        null
    }
    val valueColor = slot.customTextColorHex?.let(::Color)
        ?: if (slot.highlighted) accentColor else primaryTextColor
    val labelColor = slot.customTextColorHex?.let { Color(it).copy(alpha = 0.8f) }
        ?: if (slot.highlighted) accentColor else secondaryTextColor
    val slotScale = scale * slot.fontScaleMultiplier

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        border = border,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (isCompact) 10.dp else 12.dp,
                    vertical = if (isCompact) 8.dp else 10.dp,
                ),
            horizontalAlignment = horizontalAlign,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (showLabel) {
                Text(
                    text = slot.displayLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = (11.5f * scale).sp),
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = textAlign,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(
                text = value,
                style = MonoLargeStyle.copy(
                    fontSize = (14.5f * slotScale).sp,
                    fontWeight = if (slot.highlighted || slot.boldValue) FontWeight.Bold else FontWeight.SemiBold,
                ),
                color = valueColor,
                textAlign = textAlign,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun NotFoundResultCard(
    scannedCode: String,
    searchedSheets: List<String>,
    scannedAt: Long = System.currentTimeMillis(),
    onRetryScan: (() -> Unit)? = null,
    onKeyColumns: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val formattedTime = remember(scannedAt) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(scannedAt))
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.error)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onError,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "NO MATCH FOUND",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onError,
                    )
                }
                Text(
                    text = formattedTime,
                    style = MonoSmallStyle,
                    color = MaterialTheme.colorScheme.onError.copy(alpha = 0.9f),
                )
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Bordered SCANNED CODE box with one-tap copy
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "SCANNED CODE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = scannedCode,
                                style = MonoLargeStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        IconButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Scanned Barcode", scannedCode))
                                Toast.makeText(context, "Code copied.", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy scanned code",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Unindexed Barcode",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val detail = if (searchedSheets.isEmpty()) {
                        "No active spreadsheet loaded. Import an Excel or CSV file in the Sheets tab."
                    } else {
                        "No matching key found in ${searchedSheets.joinToString(", ")}. Verify your starred Barcode & QR Key Columns in Sheets."
                    }
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (onRetryScan != null || onKeyColumns != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (onRetryScan != null) {
                            Button(
                                onClick = onRetryScan,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(vertical = 10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text("  Retry Scan", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        if (onKeyColumns != null) {
                            OutlinedButton(
                                onClick = onKeyColumns,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(vertical = 10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Key,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text("  Key Columns", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun CardTextAlign.toComposeTextAlign(): TextAlign = when (this) {
    CardTextAlign.START -> TextAlign.Start
    CardTextAlign.CENTER -> TextAlign.Center
    CardTextAlign.END -> TextAlign.End
}

private fun CardTextAlign.toHorizontalAlignment(): Alignment.Horizontal = when (this) {
    CardTextAlign.START -> Alignment.Start
    CardTextAlign.CENTER -> Alignment.CenterHorizontally
    CardTextAlign.END -> Alignment.End
}

private fun autoContrastColor(background: Color): Color =
    if (background.luminance() > 0.5f) Color(0xFF1B1C1B) else Color(0xFFFFFFFF)

private val BannerSuccessKeywords = listOf("ready", "dispatch", "ok", "matched", "in stock", "active", "approved", "verified")
private val BannerWarningKeywords = listOf("hold", "pending", "low", "review", "wait", "backorder", "quarantine")
private val BannerErrorKeywords = listOf("error", "missing", "rtv", "damage", "reject", "expired", "out of stock", "blocked")

private fun resolveSemanticBannerColor(
    bannerValue: String,
    defaultAccent: Color,
    success: Color,
    warning: Color,
    error: Color,
): Color {
    val lower = bannerValue.lowercase(Locale.ROOT)
    return when {
        BannerSuccessKeywords.any { lower.contains(it) } -> success
        BannerWarningKeywords.any { lower.contains(it) } -> warning
        BannerErrorKeywords.any { lower.contains(it) } -> error
        else -> defaultAccent
    }
}

private data class GroupedCardSlots(
    val bannerSlot: CardSlotConfig?,
    val titleSlots: List<CardSlotConfig>,
    val subtitleSlots: List<CardSlotConfig>,
    val pillSlots: List<CardSlotConfig>,
    val specSlots: List<CardSlotConfig>,
    val fullRowSlots: List<CardSlotConfig>,
)
