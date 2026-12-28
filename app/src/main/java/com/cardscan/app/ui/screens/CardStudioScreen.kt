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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cardscan.app.domain.AccentPreset
import com.cardscan.app.domain.CardDensity
import com.cardscan.app.domain.CardFontScale
import com.cardscan.app.domain.CardSection
import com.cardscan.app.domain.CardSectionStyle
import com.cardscan.app.domain.CardSlotConfig
import com.cardscan.app.domain.CardTemplate
import com.cardscan.app.domain.CardTextAlign
import com.cardscan.app.domain.SlotRole
import com.cardscan.app.domain.WorksheetInfo
import com.cardscan.app.ui.components.CardScanFilterChip
import com.cardscan.app.ui.components.DataResultCard
import com.cardscan.app.ui.theme.MonoSmallStyle
import java.util.Locale
import kotlin.math.roundToInt

private enum class StudioEditorTab(val label: String) {
    SIZE_SHAPE("Card Size"),
    COLORS("Card Colors"),
    SECTIONS("Sections"),
    FIELDS("Fields"),
}

private data class ColorPickerRequest(
    val title: String,
    val initialHex: Long?,
    val swatches: List<Long>,
    val onSelect: (Long?) -> Unit,
)

private val ACCENT_SWATCHES: List<Long> = listOf(
    0xFF005D42, 0xFF972B19, 0xFF1960A3, 0xFF166534, 0xFF005B6B,
    0xFFB45309, 0xFF334155, 0xFF7C3AED, 0xFFBE123C,
    0xFF0F766E, 0xFF1D4ED8, 0xFFEA580C, 0xFF111827,
)

private val BACKGROUND_SWATCHES: List<Long> = listOf(
    0xFFFFFFFF, 0xFFFCF9F7, 0xFFF8FAFC, 0xFFFFFBEB,
    0xFFF0FDF4, 0xFFEFF6FF, 0xFFFDF2F8, 0xFF18181B,
    0xFF0F172A, 0xFF1C1917, 0xFF14213D, 0xFF062C2B,
)

private val TEXT_SWATCHES: List<Long> = listOf(
    0xFF111827, 0xFF1F2937, 0xFF334155, 0xFF972B19,
    0xFF1960A3, 0xFF166534, 0xFFB45309, 0xFF7C3AED,
    0xFFFFFFFF, 0xFFF8FAFC, 0xFFFDE68A, 0xFFA5F3FC,
)

private val BORDER_SWATCHES: List<Long> = listOf(
    0xFFE2E8F0, 0xFFCBD5E1, 0xFF94A3B8, 0xFF972B19,
    0xFF1960A3, 0xFF166534, 0xFFB45309, 0xFF334155,
    0xFF111827, 0xFFFFFFFF,
)

private val FIELD_SIZE_OPTIONS: List<Pair<String, Float>> = listOf(
    "S" to 0.85f,
    "M" to 1.0f,
    "L" to 1.15f,
    "XL" to 1.30f,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CardStudioScreen(
    worksheets: List<WorksheetInfo>,
    selectedSheetName: String?,
    templates: List<Pair<CardTemplate, Boolean>>,
    onSelectSheet: (String) -> Unit,
    onManageSheets: () -> Unit,
    onSelectTemplate: (Long, String, String) -> Unit,
    onSaveTemplate: (CardTemplate) -> Unit,
    onCreateTemplate: (WorksheetInfo, String) -> Unit,
    onDeleteTemplate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (worksheets.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Import a sheet first",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Card Studio lets you customize card and per-section width, height, colors, layout, typography, and every column field for each worksheet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onManageSheets,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text("Go to Sheets")
                }
            }
        }
        return
    }

    val activeSheet = worksheets.firstOrNull { it.sheetName == selectedSheetName } ?: worksheets.first()
    val sheetTemplates = remember(templates, activeSheet.sheetName) {
        templates.filter { it.first.sheetName == activeSheet.sheetName }
    }
    val persistedTemplate = sheetTemplates.firstOrNull { it.second }?.first
        ?: sheetTemplates.firstOrNull()?.first

    var draft by remember(persistedTemplate?.id, activeSheet.sheetName) {
        mutableStateOf(persistedTemplate)
    }

    LaunchedEffect(persistedTemplate) {
        if (persistedTemplate != null && (draft == null || draft?.id != persistedTemplate.id)) {
            draft = persistedTemplate
        }
    }

    var activeEditorTab by remember { mutableStateOf(StudioEditorTab.SECTIONS) }
    var expandedSectionKey by remember { mutableStateOf<String?>("TOP_BANNER") }
    var showNewTemplateDialog by remember { mutableStateOf(false) }
    var newTemplateName by remember { mutableStateOf("") }
    var showRenameTemplateDialog by remember { mutableStateOf(false) }
    var showDeleteTemplateDialog by remember { mutableStateOf(false) }
    var pendingSwitchAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var renameTemplateText by remember { mutableStateOf("") }
    var editingLabelSlot by remember { mutableStateOf<CardSlotConfig?>(null) }
    var editingLabelText by remember { mutableStateOf("") }
    var colorPickerRequest by remember { mutableStateOf<ColorPickerRequest?>(null) }

    if (showNewTemplateDialog) {
        AlertDialog(
            onDismissRequest = { showNewTemplateDialog = false },
            title = { Text("New Card Template") },
            text = {
                OutlinedTextField(
                    value = newTemplateName,
                    onValueChange = { newTemplateName = it },
                    label = { Text("Template name") },
                    placeholder = { Text("e.g. Dispatch Label") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateTemplate(activeSheet, newTemplateName.ifBlank { "Custom Card" })
                        newTemplateName = ""
                        showNewTemplateDialog = false
                    }
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewTemplateDialog = false }) { Text("Cancel") }
            },
        )
    }

    pendingSwitchAction?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingSwitchAction = null },
            title = { Text("Unsaved Layout Changes") },
            text = { Text("Save your changes to \"${draft?.name ?: "this layout"}\" before switching?") },
            confirmButton = {
                Button(
                    onClick = {
                        draft?.let { onSaveTemplate(it) }
                        pendingSwitchAction = null
                        action()
                    },
                ) {
                    Text("Save & Switch")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { pendingSwitchAction = null }) { Text("Cancel") }
                    TextButton(
                        onClick = {
                            pendingSwitchAction = null
                            action()
                        },
                    ) {
                        Text("Discard", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
        )
    }

    if (showDeleteTemplateDialog) {
        draft?.let { activeDraft ->
            AlertDialog(
                onDismissRequest = { showDeleteTemplateDialog = false },
                title = { Text("Delete Layout Preset?") },
                text = { Text("Remove \"${activeDraft.name}\" from ${activeSheet.sheetName}? Your spreadsheet data will not be affected.") },
                confirmButton = {
                    Button(
                        onClick = {
                            showDeleteTemplateDialog = false
                            onDeleteTemplate(activeDraft.id)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Text("Delete")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteTemplateDialog = false }) { Text("Cancel") }
                },
            )
        }
    }

    if (showRenameTemplateDialog) {
        AlertDialog(
            onDismissRequest = { showRenameTemplateDialog = false },
            title = { Text("Rename Template") },
            text = {
                OutlinedTextField(
                    value = renameTemplateText,
                    onValueChange = { renameTemplateText = it },
                    label = { Text("Template name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val current = draft
                        val cleaned = renameTemplateText.trim()
                        if (current != null && cleaned.isNotEmpty()) {
                            draft = current.copy(name = cleaned)
                        }
                        showRenameTemplateDialog = false
                    }
                ) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameTemplateDialog = false }) { Text("Cancel") }
            },
        )
    }

    editingLabelSlot?.let { targetSlot ->
        AlertDialog(
            onDismissRequest = { editingLabelSlot = null },
            title = { Text("Rename Field Label") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Excel column: ${targetSlot.columnName}",
                        style = MonoSmallStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = editingLabelText,
                        onValueChange = { editingLabelText = it },
                        label = { Text("Display label on card") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val current = draft
                        if (current != null) {
                            val updatedSlots = current.slots.map {
                                if (it.columnName == targetSlot.columnName) {
                                    it.copy(displayLabel = editingLabelText.trim().ifBlank { it.columnName })
                                } else {
                                    it
                                }
                            }
                            draft = current.copy(slots = updatedSlots)
                        }
                        editingLabelSlot = null
                    }
                ) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingLabelSlot = null }) { Text("Cancel") }
            },
        )
    }

    colorPickerRequest?.let { req ->
        HexColorPickerDialog(
            title = req.title,
            initialHex = req.initialHex,
            swatches = req.swatches,
            onDismiss = { colorPickerRequest = null },
            onConfirm = { chosenHex ->
                req.onSelect(chosenHex)
                colorPickerRequest = null
            },
        )
    }

    val currentDraft = draft ?: return
    val hasUnsavedChanges = currentDraft != persistedTemplate
    fun guardedNavigate(action: () -> Unit) {
        if (hasUnsavedChanges) {
            pendingSwitchAction = action
        } else {
            action()
        }
    }

    val sortedSlots = remember(currentDraft.slots) {
        currentDraft.slots.sortedBy { it.order }
    }
    val visibleCount = remember(sortedSlots) {
        sortedSlots.count { it.visible && it.role != SlotRole.HIDDEN }
    }
    val normalizedSectionOrder = remember(currentDraft.sectionOrder) {
        val existing = currentDraft.sectionOrder.distinct()
        existing + CardSection.defaultOrder.filter { it !in existing }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "studio_header_preview", contentType = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // 1. Worksheet selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "CUSTOMIZE FOR SHEET",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable { guardedNavigate(onManageSheets) }
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Manage sheets",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        worksheets.forEach { ws ->
                            CardScanFilterChip(
                                label = ws.sheetName,
                                selected = ws.sheetName == activeSheet.sheetName,
                                onClick = { if (ws.sheetName != activeSheet.sheetName) guardedNavigate { onSelectSheet(ws.sheetName) } },
                            )
                        }
                    }
                }

                // 2. Template preset selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "LAYOUT PRESET",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clickable {
                                        renameTemplateText = currentDraft.name
                                        showRenameTemplateDialog = true
                                    }
                                    .padding(horizontal = 6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Rename template",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "Rename",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (sheetTemplates.size > 1) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clickable { showDeleteTemplateDialog = true }
                                        .padding(horizontal = 6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Delete template",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = "Delete",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        sheetTemplates.forEach { (tpl, isSelected) ->
                            CardScanFilterChip(
                                label = if (tpl.id == currentDraft.id) currentDraft.name else tpl.name,
                                selected = isSelected,
                                onClick = { if (tpl.id != currentDraft.id) guardedNavigate { onSelectTemplate(tpl.workbookId, tpl.sheetName, tpl.id) } },
                            )
                        }
                        CardScanFilterChip(
                            label = "New",
                            selected = false,
                            onClick = { showNewTemplateDialog = true },
                            leadingIcon = Icons.Default.Add,
                        )
                    }
                }

                // 3. Live Card Preview
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "LIVE CARD PREVIEW",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = if (activeSheet.sampleRow.isNotEmpty()) {
                                    "${activeSheet.sheetName} · Sample"
                                } else {
                                    "${activeSheet.sheetName} · Empty"
                                },
                                style = MonoSmallStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.clickable {
                                    draft = currentDraft.copy(
                                        density = CardDensity.STANDARD,
                                        showColumnLabels = true,
                                        fontScale = CardFontScale.MEDIUM,
                                        accentPreset = AccentPreset.EMERALD,
                                        widthFraction = 1.0f,
                                        minHeightDp = 0,
                                        cornerRadiusDp = 12,
                                        paddingDp = 16,
                                        sectionSpacingDp = 12,
                                        borderWidthDp = 1,
                                        elevationDp = 2,
                                        specColumns = 2,
                                        textAlign = CardTextAlign.START,
                                        accentHex = null,
                                        cardBackgroundHex = null,
                                        textColorHex = null,
                                        borderColorHex = null,
                                        bannerTextHex = null,
                                        useSemanticBannerColor = true,
                                        showTopBanner = true,
                                        showHeaderSection = true,
                                        showPillTags = true,
                                        showSpecGrid = true,
                                        showFullWidthRows = true,
                                        showDividers = true,
                                        showSheetTag = true,
                                        sectionOrder = CardSection.defaultOrder,
                                        topBannerStyle = CardSectionStyle(),
                                        sectionStyles = emptyMap(),
                                        slots = currentDraft.slots.map {
                                            it.copy(
                                                customTextColorHex = null,
                                                customBgColorHex = null,
                                                boldValue = false,
                                                fontScaleMultiplier = 1.0f,
                                            )
                                        },
                                    )
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Default.RestartAlt,
                                    contentDescription = "Reset all styles",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "Reset All",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    DataResultCard(
                        template = currentDraft,
                        rowValues = activeSheet.sampleRow,
                        badgeRightText = "Preview",
                        sheetName = activeSheet.sheetName,
                    )
                }

                // 4. Customizer Category Tabs (Segmented Industrial Surface)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        StudioEditorTab.entries.forEach { tab ->
                            val selected = activeEditorTab == tab
                            val labelText = if (tab == StudioEditorTab.FIELDS) {
                                "${tab.label} ($visibleCount/${sortedSlots.size})"
                            } else {
                                tab.label
                            }
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.clickable { activeEditorTab = tab },
                            ) {
                                Text(
                                    text = labelText,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        when (activeEditorTab) {
            StudioEditorTab.SIZE_SHAPE -> {
                item(key = "tab_size_shape", contentType = "editor_panel") {
                    SizeAndShapePanel(
                        template = currentDraft,
                        onUpdate = { draft = it },
                    )
                }
            }

            StudioEditorTab.COLORS -> {
                item(key = "tab_colors", contentType = "editor_panel") {
                    ColorsPanel(
                        template = currentDraft,
                        onUpdate = { draft = it },
                        onOpenHexPicker = { req -> colorPickerRequest = req },
                    )
                }
            }

            StudioEditorTab.SECTIONS -> {
                item(key = "tab_sections", contentType = "editor_panel") {
                    SectionsPanel(
                        template = currentDraft,
                        normalizedOrder = normalizedSectionOrder,
                        expandedKey = expandedSectionKey,
                        onToggleExpand = { key ->
                            expandedSectionKey = if (expandedSectionKey == key) null else key
                        },
                        onUpdate = { draft = it },
                        onOpenHexPicker = { req -> colorPickerRequest = req },
                    )
                }
            }

            StudioEditorTab.FIELDS -> {
                item(key = "fields_header", contentType = "section_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Sheet Column Slots",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "$visibleCount of ${sortedSlots.size} visible",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                itemsIndexed(
                    items = sortedSlots,
                    key = { _, slot -> slot.columnName },
                    contentType = { _, _ -> "slot_editor" },
                ) { index, slot ->
                    SlotEditorRow(
                        slot = slot,
                        sampleValue = activeSheet.sampleRow[slot.columnName].orEmpty(),
                        canMoveUp = index > 0,
                        canMoveDown = index < sortedSlots.lastIndex,
                        onMoveUp = {
                            val mutable = sortedSlots.toMutableList()
                            val prev = mutable[index - 1]
                            mutable[index - 1] = slot
                            mutable[index] = prev
                            draft = currentDraft.copy(
                                slots = mutable.mapIndexed { i, item -> item.copy(order = i) }
                            )
                        },
                        onMoveDown = {
                            val mutable = sortedSlots.toMutableList()
                            val next = mutable[index + 1]
                            mutable[index + 1] = slot
                            mutable[index] = next
                            draft = currentDraft.copy(
                                slots = mutable.mapIndexed { i, item -> item.copy(order = i) }
                            )
                        },
                        onRenameLabel = {
                            editingLabelSlot = slot
                            editingLabelText = slot.displayLabel
                        },
                        onToggleHighlight = {
                            draft = currentDraft.copy(
                                slots = currentDraft.slots.map {
                                    if (it.columnName == slot.columnName) it.copy(highlighted = !it.highlighted) else it
                                }
                            )
                        },
                        onToggleBold = {
                            draft = currentDraft.copy(
                                slots = currentDraft.slots.map {
                                    if (it.columnName == slot.columnName) it.copy(boldValue = !it.boldValue) else it
                                }
                            )
                        },
                        onSelectFontScale = { scale ->
                            draft = currentDraft.copy(
                                slots = currentDraft.slots.map {
                                    if (it.columnName == slot.columnName) it.copy(fontScaleMultiplier = scale) else it
                                }
                            )
                        },
                        onPickTextColor = {
                            colorPickerRequest = ColorPickerRequest(
                                title = "Text Color · ${slot.displayLabel}",
                                initialHex = slot.customTextColorHex,
                                swatches = TEXT_SWATCHES,
                                onSelect = { hex ->
                                    val latest = draft ?: return@ColorPickerRequest
                                    draft = latest.copy(
                                        slots = latest.slots.map {
                                            if (it.columnName == slot.columnName) it.copy(customTextColorHex = hex) else it
                                        }
                                    )
                                },
                            )
                        },
                        onPickBgColor = {
                            colorPickerRequest = ColorPickerRequest(
                                title = "Background · ${slot.displayLabel}",
                                initialHex = slot.customBgColorHex,
                                swatches = BACKGROUND_SWATCHES + ACCENT_SWATCHES.take(4),
                                onSelect = { hex ->
                                    val latest = draft ?: return@ColorPickerRequest
                                    draft = latest.copy(
                                        slots = latest.slots.map {
                                            if (it.columnName == slot.columnName) it.copy(customBgColorHex = hex) else it
                                        }
                                    )
                                },
                            )
                        },
                        onSelectRole = { newRole ->
                            draft = currentDraft.copy(
                                slots = currentDraft.slots.map {
                                    if (it.columnName == slot.columnName) {
                                        it.copy(role = newRole, visible = newRole != SlotRole.HIDDEN)
                                    } else {
                                        it
                                    }
                                }
                            )
                        },
                    )
                }
            }
        }

        item(key = "save_layout_btn", contentType = "footer") {
            Button(
                onClick = { onSaveTemplate(currentDraft) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(
                    text = if (hasUnsavedChanges) {
                        "Save Layout for ${activeSheet.sheetName} · Unsaved"
                    } else {
                        "Save Layout for ${activeSheet.sheetName}"
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        item(key = "studio_bottom_spacer", contentType = "spacer") {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SizeAndShapePanel(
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
private fun ColorsPanel(
    template: CardTemplate,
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-Color Banner by Status",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Green/Amber/Red for status text; turn off to force your accent or section color",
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
private fun SectionsPanel(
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
private fun SectionStyleCard(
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

@Composable
private fun StudioSliderRow(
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
private fun LabeledChipRow(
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
private fun StudioSwitchRow(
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
private fun ColorSwatchControl(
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HexColorPickerDialog(
    title: String,
    initialHex: Long?,
    swatches: List<Long>,
    onDismiss: () -> Unit,
    onConfirm: (Long?) -> Unit,
) {
    var hexInput by remember(initialHex) {
        mutableStateOf(
            if (initialHex != null) formatHexColor(initialHex).removePrefix("#") else ""
        )
    }
    val parsedHex = parseHexColor(hexInput)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(parsedHex?.let { Color(it) } ?: MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
                    )
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { raw ->
                            hexInput = sanitizeHexInput(raw)
                        },
                        label = { Text("Hex color") },
                        prefix = { Text("#") },
                        placeholder = { Text("972B19") },
                        singleLine = true,
                        isError = hexInput.isNotEmpty() && parsedHex == null,
                        modifier = Modifier.weight(1f),
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    swatches.distinct().forEach { hex ->
                        val active = parsedHex == hex
                        Box(
                            modifier = Modifier
                                .size(30.dp)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SlotEditorRow(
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
private fun MiniColorChip(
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

private fun formatHexColor(hex: Long?): String {
    if (hex == null) return "Auto"
    val rgb = (hex and 0xFFFFFFL).toInt()
    return String.format(Locale.US, "#%06X", rgb)
}

private fun parseHexColor(input: String): Long? {
    val clean = input.trim().removePrefix("#")
    if (clean.length != 6) return null
    val rgb = clean.toLongOrNull(16) ?: return null
    return 0xFF000000L or rgb
}

private fun sanitizeHexInput(raw: String): String {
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
