package com.cardscan.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cardscan.app.domain.BannerColorResolver
import com.cardscan.app.domain.CardSlotConfig
import com.cardscan.app.domain.SlotRole
import com.cardscan.app.ui.theme.MonoSmallStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun StudioSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = valueLabel,
                style = MonoSmallStyle,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LabeledChipRow(
    label: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            content()
        }
    }
}

@Composable
internal fun StudioSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColorSwatchControl(
    label: String,
    selectedHex: Long?,
    isAuto: Boolean,
    swatches: List<Long>,
    onSelect: (Long?) -> Unit,
    onOpenHex: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = if (isAuto) "Auto" else formatHexColor(selectedHex),
                style = MonoSmallStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isAuto) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    width = if (isAuto) 1.5.dp else 1.dp,
                    color = if (isAuto) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.clickable { onSelect(null) },
            ) {
                Text(
                    text = "Auto",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isAuto) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }

            swatches.forEach { hex ->
                val isSelected = !isAuto && selectedHex == hex
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape,
                        )
                        .clickable { onSelect(hex) },
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.clickable(onClick = onOpenHex),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Palette,
                        contentDescription = "Custom Hex",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "#HEX",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

private enum class ColorSliderMode(val label: String) {
    HSL("HSL"),
    RGB("RGB"),
}

private val RainbowHueBrush = Brush.horizontalGradient(
    colors = listOf(
        Color(0xFFFF0000),
        Color(0xFFFFFF00),
        Color(0xFF00FF00),
        Color(0xFF00FFFF),
        Color(0xFF0000FF),
        Color(0xFFFF00FF),
        Color(0xFFFF0000),
    )
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HexColorPickerDialog(
    title: String,
    initialHex: Long?,
    swatches: List<Long>,
    assignedColorOwners: Map<Long, String> = emptyMap(),
    onDismiss: () -> Unit,
    onConfirm: (Long?) -> Unit,
) {
    val startArgb = initialHex ?: swatches.firstOrNull() ?: 0xFF005D42L
    val startHsl = remember(startArgb) { BannerColorResolver.argbToHsl(startArgb) }

    var hexInput by remember(initialHex) {
        mutableStateOf(
            if (initialHex != null) formatHexColor(initialHex).removePrefix("#") else ""
        )
    }
    var sliderMode by remember { mutableStateOf(ColorSliderMode.HSL) }
    var hue by remember(initialHex) { mutableFloatStateOf(startHsl.h) }
    var saturation by remember(initialHex) { mutableFloatStateOf(startHsl.s) }
    var lightness by remember(initialHex) { mutableFloatStateOf(startHsl.l) }

    val parsedHex = parseHexColor(hexInput)
    val effectiveArgb = parsedHex ?: BannerColorResolver.hslToArgb(hue, saturation, lightness)
    val effectiveColor = Color(effectiveArgb)
    val previewTextColor = if (effectiveColor.luminance() > 0.5f) Color(0xFF1B1C1B) else Color(0xFFFFFFFF)
    val currentRgb = BannerColorResolver.argbToRgb(effectiveArgb)

    fun applyHsl(newH: Float, newS: Float, newL: Float) {
        hue = newH.coerceIn(0f, 360f)
        saturation = newS.coerceIn(0f, 1f)
        lightness = newL.coerceIn(0f, 1f)
        val argb = BannerColorResolver.hslToArgb(hue, saturation, lightness)
        hexInput = formatHexColor(argb).removePrefix("#")
    }

    fun applyRgb(newR: Int, newG: Int, newB: Int) {
        val argb = BannerColorResolver.rgbToArgb(newR, newG, newB)
        hexInput = formatHexColor(argb).removePrefix("#")
        val updatedHsl = BannerColorResolver.argbToHsl(argb)
        if (updatedHsl.s > 0.001f) {
            hue = updatedHsl.h
        }
        saturation = updatedHsl.s
        lightness = updatedHsl.l
    }

    fun syncSlidersFromArgb(argb: Long) {
        val updatedHsl = BannerColorResolver.argbToHsl(argb)
        if (updatedHsl.s > 0.001f) {
            hue = updatedHsl.h
        }
        saturation = updatedHsl.s
        lightness = updatedHsl.l
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Live color preview bar with Hex + HSL/RGB readout
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = effectiveColor,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = formatHexColor(effectiveArgb),
                            style = MonoSmallStyle,
                            fontWeight = FontWeight.Bold,
                            color = previewTextColor,
                        )
                        Text(
                            text = if (sliderMode == ColorSliderMode.HSL) {
                                "HSL(${hue.roundToInt()}°, ${(saturation * 100f).roundToInt()}%, ${(lightness * 100f).roundToInt()}%)"
                            } else {
                                "RGB(${currentRgb.r}, ${currentRgb.g}, ${currentRgb.b})"
                            },
                            style = MonoSmallStyle,
                            color = previewTextColor.copy(alpha = 0.88f),
                        )
                    }
                }

                val conflictOwner = assignedColorOwners[0xFF000000L or (effectiveArgb and 0x00FFFFFFL)]
                if (conflictOwner != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    ) {
                        Text(
                            text = "Already assigned to \"$conflictOwner\" in this Top Banner column",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }
                }

                // Hex input row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(parsedHex?.let { Color(it) } ?: MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
                    )
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { raw ->
                            val cleaned = sanitizeHexInput(raw)
                            hexInput = cleaned
                            parseHexColor(cleaned)?.let(::syncSlidersFromArgb)
                        },
                        label = { Text("Hex color") },
                        prefix = { Text("#") },
                        placeholder = { Text("972B19") },
                        singleLine = true,
                        isError = hexInput.isNotEmpty() && parsedHex == null,
                        modifier = Modifier.weight(1f),
                    )
                }

                // HSL / RGB Segmented Switch
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ColorSliderMode.entries.forEach { mode ->
                            val selected = sliderMode == mode
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { sliderMode = mode },
                                shape = RoundedCornerShape(6.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            ) {
                                Text(
                                    text = "${mode.label} Sliders",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    modifier = Modifier.padding(vertical = 7.dp, horizontal = 8.dp),
                                )
                            }
                        }
                    }
                }

                // Fine-Tune Sliders
                if (sliderMode == ColorSliderMode.HSL) {
                    val satGradient = remember(hue, lightness) {
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(BannerColorResolver.hslToArgb(hue, 0f, lightness)),
                                Color(BannerColorResolver.hslToArgb(hue, 1f, lightness)),
                            )
                        )
                    }
                    val lightGradient = remember(hue, saturation) {
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Black,
                                Color(BannerColorResolver.hslToArgb(hue, saturation, 0.5f)),
                                Color.White,
                            )
                        )
                    }

                    ColorChannelSlider(
                        label = "Hue",
                        valueText = "${hue.roundToInt()}°",
                        value = hue,
                        valueRange = 0f..360f,
                        previewBrush = RainbowHueBrush,
                        onValueChange = { applyHsl(it, saturation, lightness) },
                    )
                    ColorChannelSlider(
                        label = "Saturation",
                        valueText = "${(saturation * 100f).roundToInt()}%",
                        value = saturation,
                        valueRange = 0f..1f,
                        previewBrush = satGradient,
                        onValueChange = { applyHsl(hue, it, lightness) },
                    )
                    ColorChannelSlider(
                        label = "Lightness",
                        valueText = "${(lightness * 100f).roundToInt()}%",
                        value = lightness,
                        valueRange = 0f..1f,
                        previewBrush = lightGradient,
                        onValueChange = { applyHsl(hue, saturation, it) },
                    )
                } else {
                    ColorChannelSlider(
                        label = "Red",
                        valueText = "${currentRgb.r}",
                        value = currentRgb.r.toFloat(),
                        valueRange = 0f..255f,
                        accentTrackColor = Color(0xFFDC2626),
                        onValueChange = { applyRgb(it.roundToInt(), currentRgb.g, currentRgb.b) },
                    )
                    ColorChannelSlider(
                        label = "Green",
                        valueText = "${currentRgb.g}",
                        value = currentRgb.g.toFloat(),
                        valueRange = 0f..255f,
                        accentTrackColor = Color(0xFF16A34A),
                        onValueChange = { applyRgb(currentRgb.r, it.roundToInt(), currentRgb.b) },
                    )
                    ColorChannelSlider(
                        label = "Blue",
                        valueText = "${currentRgb.b}",
                        value = currentRgb.b.toFloat(),
                        valueRange = 0f..255f,
                        accentTrackColor = Color(0xFF2563EB),
                        onValueChange = { applyRgb(currentRgb.r, currentRgb.g, it.roundToInt()) },
                    )
                }

                // Quick Swatches
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    swatches.distinct().forEach { hex ->
                        val active = parsedHex == hex
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (active) 2.5.dp else 1.dp,
                                    color = if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant,
                                    shape = CircleShape,
                                )
                                .clickable {
                                    hexInput = formatHexColor(hex).removePrefix("#")
                                    syncSlidersFromArgb(hex)
                                },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(parsedHex) },
                enabled = hexInput.isEmpty() || parsedHex != null,
            ) {
                Text(if (hexInput.isEmpty()) "Use Auto" else "Apply")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { onConfirm(null) }) { Text("Reset Auto") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
private fun ColorChannelSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    previewBrush: Brush? = null,
    accentTrackColor: Color? = null,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = valueText,
                style = MonoSmallStyle,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (previewBrush != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(previewBrush),
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = if (accentTrackColor != null) {
                SliderDefaults.colors(
                    thumbColor = accentTrackColor,
                    activeTrackColor = accentTrackColor,
                )
            } else {
                SliderDefaults.colors()
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SlotEditorRow(
    slot: CardSlotConfig,
    sampleValue: String,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRenameLabel: () -> Unit,
    onToggleHighlight: () -> Unit,
    onToggleBold: () -> Unit,
    onSelectFontScale: (Float) -> Unit,
    onPickTextColor: () -> Unit,
    onPickBgColor: () -> Unit,
    onSelectRole: (SlotRole) -> Unit,
) {
    var roleMenuExpanded by remember { mutableStateOf(false) }
    val isHidden = !slot.visible || slot.role == SlotRole.HIDDEN

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isHidden) 0.58f else 1f),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            width = 1.dp,
            color = if (slot.highlighted && !isHidden) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        IconButton(
                            onClick = onMoveUp,
                            enabled = canMoveUp,
                            modifier = Modifier.size(26.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowUpward,
                                contentDescription = "Move up",
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        IconButton(
                            onClick = onMoveDown,
                            enabled = canMoveDown,
                            modifier = Modifier.size(26.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowDownward,
                                contentDescription = "Move down",
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = slot.displayLabel,
                            style = MonoSmallStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        IconButton(
                            onClick = onRenameLabel,
                            modifier = Modifier.size(22.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Rename label",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        IconButton(
                            onClick = onToggleHighlight,
                            modifier = Modifier.size(22.dp),
                        ) {
                            Icon(
                                imageVector = if (slot.highlighted) Icons.Default.Star else Icons.Default.StarBorder,
                                contentDescription = "Highlight field",
                                tint = if (slot.highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Text(
                        text = if (sampleValue.isNotBlank()) "e.g. $sampleValue" else "Column: ${slot.columnName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Box {
                    Surface(
                        onClick = { roleMenuExpanded = true },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = if (slot.visible) slot.role.label else SlotRole.HIDDEN.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = roleMenuExpanded,
                        onDismissRequest = { roleMenuExpanded = false },
                    ) {
                        SlotRole.entries.forEach { role ->
                            DropdownMenuItem(
                                text = { Text(role.label) },
                                onClick = {
                                    roleMenuExpanded = false
                                    onSelectRole(role)
                                },
                            )
                        }
                    }
                }
            }

            // Per-field custom styling bar
            if (!isHidden) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (slot.boldValue) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            1.dp,
                            if (slot.boldValue) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.clickable(onClick = onToggleBold),
                    ) {
                        Text(
                            text = "B",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (slot.boldValue) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }

                    FIELD_SIZE_OPTIONS.forEach { (label, mult) ->
                        val active = kotlin.math.abs(slot.fontScaleMultiplier - mult) < 0.03f
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier.clickable { onSelectFontScale(mult) },
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                            )
                        }
                    }

                    MiniColorChip(
                        label = "Text",
                        hex = slot.customTextColorHex,
                        onClick = onPickTextColor,
                    )

                    MiniColorChip(
                        label = "Fill",
                        hex = slot.customBgColorHex,
                        onClick = onPickBgColor,
                    )
                }
            }
        }
    }
}

@Composable
internal fun MiniColorChip(
    label: String,
    hex: Long?,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(hex?.let { Color(it) } ?: Color.Transparent)
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

internal fun formatHexColor(hex: Long?): String {
    if (hex == null) return "Auto"
    val rgb = (hex and 0xFFFFFFL).toInt()
    return String.format(Locale.US, "#%06X", rgb)
}

internal fun parseHexColor(input: String): Long? {
    val clean = input.trim().removePrefix("#")
    if (clean.length != 6) return null
    val rgb = clean.toLongOrNull(16) ?: return null
    return 0xFF000000L or rgb
}

internal fun sanitizeHexInput(raw: String): String {
    val clean = raw.removePrefix("#")
    val out = StringBuilder(6)
    for (ch in clean) {
        if (ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F') {
            out.append(ch)
            if (out.length == 6) break
        }
    }
    return out.toString().uppercase(Locale.ROOT)
}
