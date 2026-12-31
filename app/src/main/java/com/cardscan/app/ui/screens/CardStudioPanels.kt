package com.cardscan.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cardscan.app.domain.AccentPreset
import com.cardscan.app.domain.BannerColorResolver
import com.cardscan.app.domain.CardDensity
import com.cardscan.app.domain.CardFontScale
import com.cardscan.app.domain.CardSection
import com.cardscan.app.domain.CardSectionStyle
import com.cardscan.app.domain.CardTemplate
import com.cardscan.app.domain.CardTextAlign
import com.cardscan.app.ui.components.CardScanFilterChip
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SizeAndShapePanel(
    template: CardTemplate,
    onUpdate: (CardTemplate) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "OVERALL CARD DIMENSIONS & GEOMETRY",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            StudioSliderRow(
                label = "Card Width",
                valueLabel = "${(template.widthFraction * 100).roundToInt()}%",
                value = template.widthFraction.coerceIn(0.65f, 1.0f),
                valueRange = 0.65f..1.0f,
                onValueChange = { onUpdate(template.copy(widthFraction = (it * 20f).roundToInt() / 20f)) },
            )

            StudioSliderRow(
                label = "Min Card Height",
                valueLabel = if (template.minHeightDp <= 0) "Auto" else "${template.minHeightDp} dp",
                value = template.minHeightDp.toFloat().coerceIn(0f, 440f),
                valueRange = 0f..440f,
                onValueChange = { raw ->
                    val snapped = if (raw < 100f) 0 else ((raw / 20f).roundToInt() * 20).coerceIn(120, 440)
                    onUpdate(template.copy(minHeightDp = snapped))
                },
            )

            StudioSliderRow(
                label = "Corner Radius",
                valueLabel = "${template.cornerRadiusDp} dp",
                value = template.cornerRadiusDp.toFloat().coerceIn(0f, 28f),
                valueRange = 0f..28f,
                onValueChange = { onUpdate(template.copy(cornerRadiusDp = it.roundToInt())) },
            )

            StudioSliderRow(
                label = "Inner Padding",
                valueLabel = "${template.paddingDp} dp",
                value = template.paddingDp.toFloat().coerceIn(8f, 28f),
                valueRange = 8f..28f,
                onValueChange = { onUpdate(template.copy(paddingDp = it.roundToInt())) },
            )

            StudioSliderRow(
                label = "Section Spacing",
                valueLabel = "${template.sectionSpacingDp} dp",
                value = template.sectionSpacingDp.toFloat().coerceIn(4f, 24f),
                valueRange = 4f..24f,
                onValueChange = { onUpdate(template.copy(sectionSpacingDp = it.roundToInt())) },
            )

            StudioSliderRow(
                label = "Border Thickness",
                valueLabel = if (template.borderWidthDp == 0) "None" else "${template.borderWidthDp} dp",
                value = template.borderWidthDp.toFloat().coerceIn(0f, 4f),
                valueRange = 0f..4f,
                steps = 3,
                onValueChange = { onUpdate(template.copy(borderWidthDp = it.roundToInt())) },
            )

            StudioSliderRow(
                label = "Shadow Elevation",
                valueLabel = if (template.elevationDp == 0) "Flat" else "${template.elevationDp} dp",
                value = template.elevationDp.toFloat().coerceIn(0f, 12f),
                valueRange = 0f..12f,
                onValueChange = { onUpdate(template.copy(elevationDp = it.roundToInt())) },
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "LAYOUT & TYPOGRAPHY",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            LabeledChipRow(label = "Spec Grid Columns") {
                listOf(1, 2, 3).forEach { cols ->
                    CardScanFilterChip(
                        label = if (cols == 1) "1 Col" else "$cols Cols",
                        selected = template.specColumns == cols,
                        onClick = { onUpdate(template.copy(specColumns = cols)) },
                        showCheckWhenSelected = false,
                    )
                }
            }

            LabeledChipRow(label = "Default Text Alignment") {
                CardTextAlign.entries.forEach { align ->
                    CardScanFilterChip(
                        label = align.label,
                        selected = template.textAlign == align,
                        onClick = { onUpdate(template.copy(textAlign = align)) },
                        showCheckWhenSelected = false,
                    )
                }
            }

            LabeledChipRow(label = "Font Size") {
                CardFontScale.entries.forEach { scale ->
                    CardScanFilterChip(
                        label = scale.label,
                        selected = template.fontScale == scale,
                        onClick = { onUpdate(template.copy(fontScale = scale)) },
                        showCheckWhenSelected = false,
                    )
                }
            }

            LabeledChipRow(label = "Spacing Density") {
                CardDensity.entries.forEach { density ->
                    CardScanFilterChip(
                        label = density.label,
                        selected = template.density == density,
                        onClick = { onUpdate(template.copy(density = density)) },
                        showCheckWhenSelected = false,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ColorsPanel(
    template: CardTemplate,
    bannerColumnName: String?,
    distinctBannerValues: List<String>,
    onUpdate: (CardTemplate) -> Unit,
    onOpenHexPicker: (ColorPickerRequest) -> Unit,
    onAddCustomBannerValue: () -> Unit,
    onPreviewBannerValue: (String) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-Color Banner by Value",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Same banner value gets the same color; different values each get a unique color",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = template.useSemanticBannerColor,
                    onCheckedChange = { onUpdate(template.copy(useSemanticBannerColor = it)) },
                )
            }

            if (template.useSemanticBannerColor) {
                BannerValueColorsSection(
                    template = template,
                    bannerColumnName = bannerColumnName,
                    distinctBannerValues = distinctBannerValues,
                    onUpdate = onUpdate,
                    onOpenHexPicker = onOpenHexPicker,
                    onAddCustomBannerValue = onAddCustomBannerValue,
                    onPreviewBannerValue = onPreviewBannerValue,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            ColorSwatchControl(
                label = "Accent & Banner",
                selectedHex = template.accentHex ?: template.accentPreset.hex,
                isAuto = template.accentHex == null,
                swatches = AccentPreset.entries.map { it.hex } + listOf(0xFF7C3AED, 0xFF111827),
                onSelect = { hex ->
                    val matchedPreset = AccentPreset.entries.firstOrNull { it.hex == hex }
                    onUpdate(
                        template.copy(
                            accentHex = hex,
                            accentPreset = matchedPreset ?: template.accentPreset,
                        )
                    )
                },
                onOpenHex = {
                    onOpenHexPicker(
                        ColorPickerRequest(
                            title = "Accent & Banner Color",
                            initialHex = template.accentHex ?: template.accentPreset.hex,
                            swatches = ACCENT_SWATCHES,
                            onSelect = { hex ->
                                val matchedPreset = AccentPreset.entries.firstOrNull { it.hex == hex }
                                onUpdate(
                                    template.copy(
                                        accentHex = hex,
                                        accentPreset = matchedPreset ?: template.accentPreset,
                                    )
                                )
                            },
                        )
                    )
                },
            )

            ColorSwatchControl(
                label = "Card Background",
                selectedHex = template.cardBackgroundHex,
                isAuto = template.cardBackgroundHex == null,
                swatches = listOf(0xFFFFFFFF, 0xFFFCF9F7, 0xFFFFFBEB, 0xFFF0FDF4, 0xFFEFF6FF, 0xFF18181B, 0xFF0F172A),
                onSelect = { hex -> onUpdate(template.copy(cardBackgroundHex = hex)) },
                onOpenHex = {
                    onOpenHexPicker(
                        ColorPickerRequest(
                            title = "Card Background Color",
                            initialHex = template.cardBackgroundHex,
                            swatches = BACKGROUND_SWATCHES,
                            onSelect = { hex -> onUpdate(template.copy(cardBackgroundHex = hex)) },
                        )
                    )
                },
            )

            ColorSwatchControl(
                label = "Primary Text",
                selectedHex = template.textColorHex,
                isAuto = template.textColorHex == null,
                swatches = listOf(0xFF111827, 0xFF334155, 0xFF972B19, 0xFF1960A3, 0xFF166534, 0xFFFFFFFF, 0xFFFDE68A),
                onSelect = { hex -> onUpdate(template.copy(textColorHex = hex)) },
                onOpenHex = {
                    onOpenHexPicker(
                        ColorPickerRequest(
                            title = "Primary Text Color",
                            initialHex = template.textColorHex,
                            swatches = TEXT_SWATCHES,
                            onSelect = { hex -> onUpdate(template.copy(textColorHex = hex)) },
                        )
                    )
                },
            )

            ColorSwatchControl(
                label = "Border Color",
                selectedHex = template.borderColorHex,
                isAuto = template.borderColorHex == null,
                swatches = listOf(0xFFE2E8F0, 0xFF94A3B8, 0xFF972B19, 0xFF1960A3, 0xFF166534, 0xFF111827, 0xFFFFFFFF),
                onSelect = { hex -> onUpdate(template.copy(borderColorHex = hex)) },
                onOpenHex = {
                    onOpenHexPicker(
                        ColorPickerRequest(
                            title = "Card Border Color",
                            initialHex = template.borderColorHex,
                            swatches = BORDER_SWATCHES,
                            onSelect = { hex -> onUpdate(template.copy(borderColorHex = hex)) },
                        )
                    )
                },
            )

            ColorSwatchControl(
                label = "Banner Text",
                selectedHex = template.bannerTextHex,
                isAuto = template.bannerTextHex == null,
                swatches = listOf(0xFFFFFFFF, 0xFF111827, 0xFFFDE68A, 0xFFA5F3FC, 0xFFFECDD3),
                onSelect = { hex -> onUpdate(template.copy(bannerTextHex = hex)) },
                onOpenHex = {
                    onOpenHexPicker(
                        ColorPickerRequest(
                            title = "Banner Text Color",
                            initialHex = template.bannerTextHex,
                            swatches = TEXT_SWATCHES,
                            onSelect = { hex -> onUpdate(template.copy(bannerTextHex = hex)) },
                        )
                    )
                },
            )
        }
    }
}

@Composable
private fun BannerValueColorsSection(
    template: CardTemplate,
    bannerColumnName: String?,
    distinctBannerValues: List<String>,
    onUpdate: (CardTemplate) -> Unit,
    onOpenHexPicker: (ColorPickerRequest) -> Unit,
    onAddCustomBannerValue: () -> Unit,
    onPreviewBannerValue: (String) -> Unit,
) {
    var showAllValues by remember(bannerColumnName) { mutableStateOf(false) }
    var filterQuery by remember(bannerColumnName) { mutableStateOf("") }

    val orderedValues = remember(distinctBannerValues, template.bannerValueColors, filterQuery) {
        val q = filterQuery.trim()
        val filtered = if (q.isEmpty()) {
            distinctBannerValues
        } else {
            distinctBannerValues.filter { it.contains(q, ignoreCase = true) }
        }
        // Pin custom-colored values to the top so user overrides are always visible first
        filtered.sortedWith(
            compareByDescending<String> { it in template.bannerValueColors }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it }
        )
    }
    val maxCollapsed = 6
    val visibleValues = if (showAllValues || filterQuery.isNotBlank()) {
        orderedValues
    } else {
        orderedValues.take(maxCollapsed)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (bannerColumnName != null) {
                            "Value Colors ($bannerColumnName · ${distinctBannerValues.size})"
                        } else {
                            "Value Colors"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Tap any value to pick a custom color and preview it live",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (template.bannerValueColors.isNotEmpty()) {
                        TextButton(
                            onClick = { onUpdate(template.copy(bannerValueColors = emptyMap())) },
                        ) {
                            Text("Reset", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (bannerColumnName != null) {
                        IconButton(
                            onClick = onAddCustomBannerValue,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Add custom value color",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            if (bannerColumnName == null) {
                Text(
                    text = "Assign a column to Top Banner in Fields to customize colors per value.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (distinctBannerValues.isEmpty()) {
                Text(
                    text = "No values found yet for $bannerColumnName. Tap + to pre-assign a value color.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                if (distinctBannerValues.size > 8) {
                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        placeholder = { Text("Filter $bannerColumnName values…", style = MaterialTheme.typography.bodySmall) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                visibleValues.forEach { value ->
                    val customHex = template.bannerValueColors[value]
                    val effectiveHex = customHex ?: BannerColorResolver.colorForValue(value)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onPreviewBannerValue(value)
                                onOpenHexPicker(
                                    ColorPickerRequest(
                                        title = "Banner Color: $value",
                                        initialHex = effectiveHex,
                                        swatches = ACCENT_SWATCHES,
                                        onSelect = { hex ->
                                            val updated = if (hex == null) {
                                                template.bannerValueColors - value
                                            } else {
                                                template.bannerValueColors + (value to hex)
                                            }
                                            onUpdate(template.copy(bannerValueColors = updated))
                                            onPreviewBannerValue(value)
                                        },
                                    )
                                )
                            },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(
                                modifier = Modifier
                                    .size(22.dp)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                                shape = CircleShape,
                                color = Color(effectiveHex),
                            ) {}
                            Text(
                                text = value,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = if (customHex != null) "Custom" else "Auto",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (customHex != null) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            if (customHex != null) {
                                IconButton(
                                    onClick = {
                                        onUpdate(template.copy(bannerValueColors = template.bannerValueColors - value))
                                        onPreviewBannerValue(value)
                                    },
                                    modifier = Modifier.size(26.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.RestartAlt,
                                        contentDescription = "Reset $value to auto color",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                if (filterQuery.isBlank() && orderedValues.size > maxCollapsed) {
                    TextButton(
                        onClick = { showAllValues = !showAllValues },
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text(
                            text = if (showAllValues) {
                                "Show fewer"
                            } else {
                                "Show all ${orderedValues.size} values"
                            },
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SectionsPanel(
    template: CardTemplate,
    normalizedOrder: List<CardSection>,
    expandedKey: String?,
    onToggleExpand: (String) -> Unit,
    onUpdate: (CardTemplate) -> Unit,
    onOpenHexPicker: (ColorPickerRequest) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "PER-SECTION WIDTH, HEIGHT, COLORS & ORDER",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Tap any section to customize its own width, min height, colors, padding, corners, border, alignment, and text size.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // 1. Top Status Banner section card
            SectionStyleCard(
                title = "Top Status Banner",
                enabled = template.showTopBanner,
                style = template.topBannerStyle,
                expanded = expandedKey == "TOP_BANNER",
                canMoveUp = false,
                canMoveDown = false,
                showReorderButtons = false,
                onMoveUp = {},
                onMoveDown = {},
                onToggleEnabled = { onUpdate(template.copy(showTopBanner = it)) },
                onToggleExpand = { onToggleExpand("TOP_BANNER") },
                onUpdateStyle = { newStyle -> onUpdate(template.copy(topBannerStyle = newStyle)) },
                onOpenHexPicker = onOpenHexPicker,
            )

            // 2. Reorderable body sections
            normalizedOrder.forEachIndexed { index, section ->
                val isEnabled = when (section) {
                    CardSection.HEADER -> template.showHeaderSection
                    CardSection.PILLS -> template.showPillTags
                    CardSection.SPECS -> template.showSpecGrid
                    CardSection.FULL_ROWS -> template.showFullWidthRows
                }
                val secKey = section.name
                val secStyle = template.styleFor(section)

                SectionStyleCard(
                    title = section.label,
                    enabled = isEnabled,
                    style = secStyle,
                    expanded = expandedKey == secKey,
                    canMoveUp = index > 0,
                    canMoveDown = index < normalizedOrder.lastIndex,
                    showReorderButtons = true,
                    onMoveUp = {
                        val mutable = normalizedOrder.toMutableList()
                        val prev = mutable[index - 1]
                        mutable[index - 1] = section
                        mutable[index] = prev
                        onUpdate(template.copy(sectionOrder = mutable))
                    },
                    onMoveDown = {
                        val mutable = normalizedOrder.toMutableList()
                        val next = mutable[index + 1]
                        mutable[index + 1] = section
                        mutable[index] = next
                        onUpdate(template.copy(sectionOrder = mutable))
                    },
                    onToggleEnabled = { checked ->
                        onUpdate(
                            when (section) {
                                CardSection.HEADER -> template.copy(showHeaderSection = checked)
                                CardSection.PILLS -> template.copy(showPillTags = checked)
                                CardSection.SPECS -> template.copy(showSpecGrid = checked)
                                CardSection.FULL_ROWS -> template.copy(showFullWidthRows = checked)
                            }
                        )
                    },
                    onToggleExpand = { onToggleExpand(secKey) },
                    onUpdateStyle = { newStyle ->
                        val updatedMap = template.sectionStyles.toMutableMap()
                        if (newStyle.isDefault) {
                            updatedMap.remove(section)
                        } else {
                            updatedMap[section] = newStyle
                        }
                        onUpdate(template.copy(sectionStyles = updatedMap))
                    },
                    onOpenHexPicker = onOpenHexPicker,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "CHROME & DETAILS",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            StudioSwitchRow(
                label = "Section Dividers",
                checked = template.showDividers,
                onCheckedChange = { onUpdate(template.copy(showDividers = it)) },
            )
            StudioSwitchRow(
                label = "Sheet Name Badge",
                checked = template.showSheetTag,
                onCheckedChange = { onUpdate(template.copy(showSheetTag = it)) },
            )
            StudioSwitchRow(
                label = "Column Labels",
                checked = template.showColumnLabels,
                onCheckedChange = { onUpdate(template.copy(showColumnLabels = it)) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SectionStyleCard(
    title: String,
    enabled: Boolean,
    style: CardSectionStyle,
    expanded: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    showReorderButtons: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleExpand: () -> Unit,
    onUpdateStyle: (CardSectionStyle) -> Unit,
    onOpenHexPicker: (ColorPickerRequest) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = 1.dp,
            color = if (expanded || !style.isDefault) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    if (showReorderButtons) {
                        IconButton(
                            onClick = onMoveUp,
                            enabled = canMoveUp,
                            modifier = Modifier.size(26.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowUpward,
                                contentDescription = "Move section up",
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        IconButton(
                            onClick = onMoveDown,
                            enabled = canMoveDown,
                            modifier = Modifier.size(26.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowDownward,
                                contentDescription = "Move section down",
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (enabled) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!style.isDefault) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        text = "Custom",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (expanded) "Tap to collapse" else "Width · Height · Colors · Padding",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse section style" else "Expand section style",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled,
                )
            }

            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StudioSliderRow(
                        label = "Section Width",
                        valueLabel = "${(style.widthFraction * 100).roundToInt()}%",
                        value = style.widthFraction.coerceIn(0.50f, 1.0f),
                        valueRange = 0.50f..1.0f,
                        onValueChange = {
                            onUpdateStyle(style.copy(widthFraction = (it * 20f).roundToInt() / 20f))
                        },
                    )

                    StudioSliderRow(
                        label = "Section Min Height",
                        valueLabel = if (style.minHeightDp <= 0) "Auto" else "${style.minHeightDp} dp",
                        value = style.minHeightDp.toFloat().coerceIn(0f, 260f),
                        valueRange = 0f..260f,
                        onValueChange = { raw ->
                            val snapped = if (raw < 28f) 0 else ((raw / 8f).roundToInt() * 8).coerceIn(32, 260)
                            onUpdateStyle(style.copy(minHeightDp = snapped))
                        },
                    )

                    StudioSliderRow(
                        label = "Section Padding",
                        valueLabel = style.paddingDp?.let { "$it dp" } ?: "Auto",
                        value = (style.paddingDp ?: -1).toFloat().coerceIn(-1f, 28f),
                        valueRange = -1f..28f,
                        onValueChange = { raw ->
                            val rounded = raw.roundToInt()
                            onUpdateStyle(style.copy(paddingDp = if (rounded < 0) null else rounded))
                        },
                    )

                    StudioSliderRow(
                        label = "Section Corner Radius",
                        valueLabel = if (style.cornerRadiusDp == 0) "Sharp (0 dp)" else "${style.cornerRadiusDp} dp",
                        value = style.cornerRadiusDp.toFloat().coerceIn(0f, 24f),
                        valueRange = 0f..24f,
                        onValueChange = { onUpdateStyle(style.copy(cornerRadiusDp = it.roundToInt())) },
                    )

                    StudioSliderRow(
                        label = "Section Border Width",
                        valueLabel = if (style.borderWidthDp == 0) "None" else "${style.borderWidthDp} dp",
                        value = style.borderWidthDp.toFloat().coerceIn(0f, 4f),
                        valueRange = 0f..4f,
                        steps = 3,
                        onValueChange = { onUpdateStyle(style.copy(borderWidthDp = it.roundToInt())) },
                    )

                    LabeledChipRow(label = "Section Font Size") {
                        FIELD_SIZE_OPTIONS.forEach { (label, mult) ->
                            val active = kotlin.math.abs(style.fontScaleMultiplier - mult) < 0.03f
                            CardScanFilterChip(
                                label = label,
                                selected = active,
                                onClick = { onUpdateStyle(style.copy(fontScaleMultiplier = mult)) },
                                showCheckWhenSelected = false,
                            )
                        }
                    }

                    LabeledChipRow(label = "Section Alignment") {
                        CardScanFilterChip(
                            label = "Auto",
                            selected = style.textAlign == null,
                            onClick = { onUpdateStyle(style.copy(textAlign = null)) },
                            showCheckWhenSelected = false,
                        )
                        CardTextAlign.entries.forEach { align ->
                            CardScanFilterChip(
                                label = align.label,
                                selected = style.textAlign == align,
                                onClick = { onUpdateStyle(style.copy(textAlign = align)) },
                                showCheckWhenSelected = false,
                            )
                        }
                    }

                    ColorSwatchControl(
                        label = "Section Background",
                        selectedHex = style.backgroundHex,
                        isAuto = style.backgroundHex == null,
                        swatches = listOf(0xFFFFFFFF, 0xFFF8FAFC, 0xFFFFFBEB, 0xFFF0FDF4, 0xFFEFF6FF, 0xFF972B19, 0xFF1960A3, 0xFF0F172A),
                        onSelect = { hex -> onUpdateStyle(style.copy(backgroundHex = hex)) },
                        onOpenHex = {
                            onOpenHexPicker(
                                ColorPickerRequest(
                                    title = "$title · Background",
                                    initialHex = style.backgroundHex,
                                    swatches = BACKGROUND_SWATCHES + ACCENT_SWATCHES.take(4),
                                    onSelect = { hex -> onUpdateStyle(style.copy(backgroundHex = hex)) },
                                )
                            )
                        },
                    )

                    ColorSwatchControl(
                        label = "Section Text Color",
                        selectedHex = style.textColorHex,
                        isAuto = style.textColorHex == null,
                        swatches = listOf(0xFF111827, 0xFF334155, 0xFF972B19, 0xFF1960A3, 0xFF166534, 0xFFFFFFFF, 0xFFFDE68A),
                        onSelect = { hex -> onUpdateStyle(style.copy(textColorHex = hex)) },
                        onOpenHex = {
                            onOpenHexPicker(
                                ColorPickerRequest(
                                    title = "$title · Text Color",
                                    initialHex = style.textColorHex,
                                    swatches = TEXT_SWATCHES,
                                    onSelect = { hex -> onUpdateStyle(style.copy(textColorHex = hex)) },
                                )
                            )
                        },
                    )

                    ColorSwatchControl(
                        label = "Section Border Color",
                        selectedHex = style.borderColorHex,
                        isAuto = style.borderColorHex == null,
                        swatches = listOf(0xFFE2E8F0, 0xFF94A3B8, 0xFF972B19, 0xFF1960A3, 0xFF166534, 0xFF111827, 0xFFFFFFFF),
                        onSelect = { hex ->
                            onUpdateStyle(
                                style.copy(
                                    borderColorHex = hex,
                                    borderWidthDp = if (hex != null && style.borderWidthDp == 0) 1 else style.borderWidthDp,
                                )
                            )
                        },
                        onOpenHex = {
                            onOpenHexPicker(
                                ColorPickerRequest(
                                    title = "$title · Border Color",
                                    initialHex = style.borderColorHex,
                                    swatches = BORDER_SWATCHES,
                                    onSelect = { hex ->
                                        onUpdateStyle(
                                            style.copy(
                                                borderColorHex = hex,
                                                borderWidthDp = if (hex != null && style.borderWidthDp == 0) 1 else style.borderWidthDp,
                                            )
                                        )
                                    },
                                )
                            )
                        },
                    )

                    if (!style.isDefault) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(onClick = { onUpdateStyle(CardSectionStyle()) }) {
                                Icon(
                                    imageVector = Icons.Default.RestartAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Reset $title")
                            }
                        }
                    }
                }
            }
        }
    }
}

