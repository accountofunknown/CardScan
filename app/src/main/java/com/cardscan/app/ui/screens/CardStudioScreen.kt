package com.cardscan.app.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.cardscan.app.R
import com.cardscan.app.domain.AccentPreset
import com.cardscan.app.domain.BannerColorResolver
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

internal enum class StudioEditorTab(val label: String) {
    SIZE_SHAPE("Card Size"),
    COLORS("Card Colors"),
    SECTIONS("Sections"),
    FIELDS("Fields"),
}

internal data class ColorPickerRequest(
    val title: String,
    val initialHex: Long?,
    val swatches: List<Long>,
    val assignedColorOwners: Map<Long, String> = emptyMap(),
    val onSelect: (Long?) -> Unit,
)

private data class PendingBannerColorConflict(
    val targetValue: String,
    val conflictingValue: String,
    val columnName: String,
    val chosenHex: Long,
    val suggestedUnassignedHex: Long,
)

internal val ACCENT_SWATCHES: List<Long> = listOf(
    0xFF005D42, 0xFF972B19, 0xFF1960A3, 0xFF166534, 0xFF005B6B,
    0xFFB45309, 0xFF334155, 0xFF7C3AED, 0xFFBE123C,
    0xFF0F766E, 0xFF1D4ED8, 0xFFEA580C, 0xFF111827,
)

internal val BACKGROUND_SWATCHES: List<Long> = listOf(
    0xFFFFFFFF, 0xFFFCF9F7, 0xFFF8FAFC, 0xFFFFFBEB,
    0xFFF0FDF4, 0xFFEFF6FF, 0xFFFDF2F8, 0xFF18181B,
    0xFF0F172A, 0xFF1C1917, 0xFF14213D, 0xFF062C2B,
)

internal val TEXT_SWATCHES: List<Long> = listOf(
    0xFF111827, 0xFF1F2937, 0xFF334155, 0xFF972B19,
    0xFF1960A3, 0xFF166534, 0xFFB45309, 0xFF7C3AED,
    0xFFFFFFFF, 0xFFF8FAFC, 0xFFFDE68A, 0xFFA5F3FC,
)

internal val BORDER_SWATCHES: List<Long> = listOf(
    0xFFE2E8F0, 0xFFCBD5E1, 0xFF94A3B8, 0xFF972B19,
    0xFF1960A3, 0xFF166534, 0xFFB45309, 0xFF334155,
    0xFF111827, 0xFFFFFFFF,
)

internal val FIELD_SIZE_OPTIONS: List<Pair<String, Float>> = listOf(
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
    onLoadDistinctColumnValues: suspend (Long, String, String) -> List<String> = { _, _, _ -> emptyList() },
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
    var showAddBannerValueDialog by remember { mutableStateOf(false) }
    var newBannerValueText by remember { mutableStateOf("") }
    var previewBannerValueOverride by remember(activeSheet.workbookId, activeSheet.sheetName) {
        mutableStateOf<String?>(null)
    }
    var pendingColorConflict by remember { mutableStateOf<PendingBannerColorConflict?>(null) }

    val activeBannerColumnName = remember(draft?.slots) {
        draft?.slots
            ?.filter { it.visible && it.role == SlotRole.TOP_BANNER }
            ?.minByOrNull { it.order }
            ?.columnName
    }
    var sheetBannerValues by remember(activeSheet.workbookId, activeSheet.sheetName, activeBannerColumnName) {
        mutableStateOf<List<String>>(emptyList())
    }
    LaunchedEffect(activeSheet.workbookId, activeSheet.sheetName, activeBannerColumnName) {
        sheetBannerValues = if (activeBannerColumnName != null) {
            onLoadDistinctColumnValues(activeSheet.workbookId, activeSheet.sheetName, activeBannerColumnName)
        } else {
            emptyList()
        }
    }
    val distinctBannerValues = remember(sheetBannerValues, activeSheet.sampleRow, activeBannerColumnName, draft?.bannerValueColors) {
        val merged = LinkedHashSet<String>()
        if (activeBannerColumnName != null) {
            activeSheet.sampleRow[activeBannerColumnName]?.trim()?.takeIf { it.isNotEmpty() }?.let(merged::add)
        }
        merged.addAll(sheetBannerValues)
        draft?.bannerValueColors?.keys?.forEach { key ->
            key.trim().takeIf { it.isNotEmpty() }?.let(merged::add)
        }
        merged.sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    if (showAddBannerValueDialog) {
        AlertDialog(
            onDismissRequest = {
                showAddBannerValueDialog = false
                newBannerValueText = ""
            },
            title = { Text("Add Custom Banner Value") },
            text = {
                OutlinedTextField(
                    value = newBannerValueText,
                    onValueChange = { newBannerValueText = it },
                    label = { Text("Exact cell value") },
                    placeholder = { Text("e.g. Zone A, VIP, Hold") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleaned = newBannerValueText.trim()
                        showAddBannerValueDialog = false
                        newBannerValueText = ""
                        if (cleaned.isNotEmpty()) {
                            val current = draft
                            val initial = current?.bannerValueColors?.get(cleaned)
                                ?: BannerColorResolver.colorForValue(cleaned)
                            val owners = BannerColorResolver.assignedColorOwners(
                                excludeValue = cleaned,
                                allDistinctValues = distinctBannerValues,
                                customValueColors = current?.bannerValueColors.orEmpty(),
                            )
                            colorPickerRequest = ColorPickerRequest(
                                title = "Banner Color: $cleaned",
                                initialHex = initial,
                                swatches = ACCENT_SWATCHES,
                                assignedColorOwners = owners,
                                onSelect = { hex ->
                                    val latest = draft ?: return@ColorPickerRequest
                                    if (hex == null) {
                                        draft = latest.copy(bannerValueColors = latest.bannerValueColors - cleaned)
                                        previewBannerValueOverride = cleaned
                                    } else {
                                        val conflictOwner = BannerColorResolver.findColorConflict(
                                            targetValue = cleaned,
                                            candidateHex = hex,
                                            allDistinctValues = distinctBannerValues,
                                            customValueColors = latest.bannerValueColors,
                                        )
                                        if (conflictOwner != null) {
                                            val suggested = BannerColorResolver.suggestUnassignedColor(
                                                targetValue = cleaned,
                                                allDistinctValues = distinctBannerValues,
                                                customValueColors = latest.bannerValueColors,
                                                excludedHex = hex,
                                            )
                                            pendingColorConflict = PendingBannerColorConflict(
                                                targetValue = cleaned,
                                                conflictingValue = conflictOwner,
                                                columnName = activeBannerColumnName ?: "Top Banner",
                                                chosenHex = hex,
                                                suggestedUnassignedHex = suggested,
                                            )
                                        } else {
                                            draft = latest.copy(bannerValueColors = latest.bannerValueColors + (cleaned to hex))
                                            previewBannerValueOverride = cleaned
                                        }
                                    }
                                },
                            )
                        }
                    }
                ) {
                    Text("Pick Color")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAddBannerValueDialog = false
                        newBannerValueText = ""
                    }
                ) { Text("Cancel") }
            },
        )
    }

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
            title = { Text(stringResource(R.string.dialog_unsaved_title)) },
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
                        Text(stringResource(R.string.action_discard), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
        )
    }

    if (showDeleteTemplateDialog) {
        draft?.let { activeDraft ->
            AlertDialog(
                onDismissRequest = { showDeleteTemplateDialog = false },
                title = { Text(stringResource(R.string.dialog_delete_template_title)) },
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
                        Text(stringResource(R.string.action_delete))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteTemplateDialog = false }) { Text(stringResource(R.string.action_cancel)) }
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

    fun openBannerValueColorPicker(targetValue: String, initialHexOverride: Long? = null) {
        val current = draft ?: return
        val cleaned = targetValue.trim()
        if (cleaned.isEmpty()) return
        val initial = initialHexOverride
            ?: current.bannerValueColors[cleaned]
            ?: BannerColorResolver.colorForValue(cleaned)
        val owners = BannerColorResolver.assignedColorOwners(
            excludeValue = cleaned,
            allDistinctValues = distinctBannerValues,
            customValueColors = current.bannerValueColors,
        )
        colorPickerRequest = ColorPickerRequest(
            title = "Banner Color: $cleaned",
            initialHex = initial,
            swatches = ACCENT_SWATCHES,
            assignedColorOwners = owners,
            onSelect = { hex ->
                val latest = draft ?: return@ColorPickerRequest
                if (hex == null) {
                    draft = latest.copy(bannerValueColors = latest.bannerValueColors - cleaned)
                    previewBannerValueOverride = cleaned
                } else {
                    val conflictOwner = BannerColorResolver.findColorConflict(
                        targetValue = cleaned,
                        candidateHex = hex,
                        allDistinctValues = distinctBannerValues,
                        customValueColors = latest.bannerValueColors,
                    )
                    if (conflictOwner != null) {
                        val suggested = BannerColorResolver.suggestUnassignedColor(
                            targetValue = cleaned,
                            allDistinctValues = distinctBannerValues,
                            customValueColors = latest.bannerValueColors,
                            excludedHex = hex,
                        )
                        pendingColorConflict = PendingBannerColorConflict(
                            targetValue = cleaned,
                            conflictingValue = conflictOwner,
                            columnName = activeBannerColumnName ?: "Top Banner",
                            chosenHex = hex,
                            suggestedUnassignedHex = suggested,
                        )
                    } else {
                        draft = latest.copy(bannerValueColors = latest.bannerValueColors + (cleaned to hex))
                        previewBannerValueOverride = cleaned
                    }
                }
            },
        )
    }

    colorPickerRequest?.let { req ->
        HexColorPickerDialog(
            title = req.title,
            initialHex = req.initialHex,
            swatches = req.swatches,
            assignedColorOwners = req.assignedColorOwners,
            onDismiss = { colorPickerRequest = null },
            onConfirm = { chosenHex ->
                req.onSelect(chosenHex)
                colorPickerRequest = null
            },
        )
    }

    pendingColorConflict?.let { conflict ->
        AlertDialog(
            onDismissRequest = { pendingColorConflict = null },
            title = { Text("Color Already Assigned") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            modifier = Modifier
                                .size(22.dp)
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                            shape = CircleShape,
                            color = Color(conflict.chosenHex),
                        ) {}
                        Text(
                            text = formatHexColor(conflict.chosenHex),
                            style = MonoSmallStyle,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(
                        text = "This color is already assigned to \"${conflict.conflictingValue}\" in the \"${conflict.columnName}\" Top Banner column. Keep this same color for \"${conflict.targetValue}\", or assign an unassigned color?",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                modifier = Modifier
                                    .size(20.dp)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                                shape = CircleShape,
                                color = Color(conflict.suggestedUnassignedHex),
                            ) {}
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Suggested unassigned color",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = formatHexColor(conflict.suggestedUnassignedHex),
                                    style = MonoSmallStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val latest = draft
                        if (latest != null) {
                            draft = latest.copy(
                                bannerValueColors = latest.bannerValueColors + (conflict.targetValue to conflict.suggestedUnassignedHex)
                            )
                            previewBannerValueOverride = conflict.targetValue
                        }
                        pendingColorConflict = null
                    },
                ) {
                    Text("Use Unassigned")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            val target = conflict.targetValue
                            val suggested = conflict.suggestedUnassignedHex
                            pendingColorConflict = null
                            openBannerValueColorPicker(target, initialHexOverride = suggested)
                        },
                    ) {
                        Text("Pick Another")
                    }
                    TextButton(
                        onClick = {
                            val latest = draft
                            if (latest != null) {
                                draft = latest.copy(
                                    bannerValueColors = latest.bannerValueColors + (conflict.targetValue to conflict.chosenHex)
                                )
                                previewBannerValueOverride = conflict.targetValue
                            }
                            pendingColorConflict = null
                        },
                    ) {
                        Text("Keep Anyway")
                    }
                }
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
                                        bannerValueColors = emptyMap(),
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

                    val previewRowValues = remember(
                        activeSheet.sampleRow,
                        activeBannerColumnName,
                        previewBannerValueOverride,
                    ) {
                        val overrideVal = previewBannerValueOverride
                        if (activeBannerColumnName != null && !overrideVal.isNullOrBlank()) {
                            activeSheet.sampleRow + (activeBannerColumnName to overrideVal)
                        } else {
                            activeSheet.sampleRow
                        }
                    }
                    DataResultCard(
                        template = currentDraft,
                        rowValues = previewRowValues,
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
                        bannerColumnName = activeBannerColumnName,
                        distinctBannerValues = distinctBannerValues,
                        onUpdate = { draft = it },
                        onOpenHexPicker = { req -> colorPickerRequest = req },
                        onAddCustomBannerValue = { showAddBannerValueDialog = true },
                        onPickBannerValueColor = { value -> openBannerValueColorPicker(value) },
                        onPreviewBannerValue = { previewBannerValueOverride = it },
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

