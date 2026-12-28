package com.cardscan.app.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.cardscan.app.domain.CardTemplate
import com.cardscan.app.domain.DefaultTemplateBuilder
import com.cardscan.app.domain.ScanLookupResult
import com.cardscan.app.domain.SlotRole
import com.cardscan.app.domain.WorkbookSummary
import com.cardscan.app.domain.WorksheetInfo
import com.cardscan.app.ui.components.CameraScannerViewport
import com.cardscan.app.ui.components.CardScanFilterChip
import com.cardscan.app.ui.components.DataResultCard
import com.cardscan.app.ui.components.NotFoundResultCard
import com.cardscan.app.ui.components.scanBarcodeFromImageUri
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScanScreen(
    selectedWorkbook: WorkbookSummary?,
    worksheets: List<WorksheetInfo>,
    templates: List<Pair<CardTemplate, Boolean>>,
    lookupResult: ScanLookupResult,
    isScanning: Boolean,
    continuousMode: Boolean,
    highContrastReticle: Boolean,
    torchEnabled: Boolean,
    zoomLevel: Float,
    onToggleScanning: () -> Unit,
    onStartScanning: () -> Unit,
    onToggleContinuousMode: () -> Unit,
    onToggleTorch: () -> Unit,
    onCycleZoom: () -> Unit,
    onBarcodeDetected: (String) -> Unit,
    onSelectTemplate: (Long, String, String) -> Unit,
    onCustomizeSlots: (String) -> Unit,
    onGoToSheets: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            onStartScanning()
        } else {
            Toast.makeText(context, "Camera permission is required to scan barcodes.", Toast.LENGTH_SHORT).show()
        }
    }

    val startCameraWithPermission: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            onStartScanning()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scanBarcodeFromImageUri(context, uri) { code ->
                if (code != null) {
                    onBarcodeDetected(code)
                } else {
                    Toast.makeText(context, "No barcode or QR code found in image.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val matchTimestamp = (lookupResult as? ScanLookupResult.Matched)?.scannedAt ?: 0L
    var selectedMatchIndex by remember(matchTimestamp) { mutableIntStateOf(0) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CameraScannerViewport(
            isScanning = isScanning,
            continuousMode = continuousMode,
            highContrastReticle = highContrastReticle,
            torchEnabled = torchEnabled,
            zoomLevel = zoomLevel,
            onToggleScanning = {
                if (isScanning) {
                    onToggleScanning()
                } else {
                    startCameraWithPermission()
                }
            },
            onToggleTorch = onToggleTorch,
            onCycleZoom = onCycleZoom,
            onPickPhoto = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onBarcodeDetected = onBarcodeDetected,
        )

        // Scan mode bar (Continuous vs Single-Shot) inside segmented surface
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "SCAN MODE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier.padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    listOf(
                        Triple(true, "Continuous", Icons.Default.Autorenew),
                        Triple(false, "Single-Shot", Icons.Default.CenterFocusStrong),
                    ).forEach { (isCont, label, icon) ->
                        val selected = continuousMode == isCont
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.clickable {
                                if (continuousMode != isCont) onToggleContinuousMode()
                            },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (selectedWorkbook == null) {
            EmptyNoSheetCard(onGoToSheets = onGoToSheets)
            return@Column
        }

        // Resolve the currently focused matched row so multi-sheet matches always use their own sheet's template
        val currentMatch = (lookupResult as? ScanLookupResult.Matched)?.let { matched ->
            matched.allMatches.getOrElse(selectedMatchIndex) { matched.primaryMatch }
        }
        val activeSheetName = currentMatch?.sheetName
            ?: worksheets.firstOrNull()?.sheetName.orEmpty()
        val sheetTemplates = remember(templates, activeSheetName) {
            templates.filter { it.first.sheetName == activeSheetName }
        }
        val selectedTemplate = sheetTemplates.firstOrNull { it.second }?.first
            ?: sheetTemplates.firstOrNull()?.first

        if (sheetTemplates.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val layoutHeader = if (activeSheetName.isNotBlank()) {
                        "CARD LAYOUT · ${activeSheetName.uppercase(Locale.getDefault())}"
                    } else {
                        "CARD LAYOUT"
                    }
                    Text(
                        text = layoutHeader,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable { onCustomizeSlots(activeSheetName) }
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Customize slots",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sheetTemplates.forEach { (template, isSelected) ->
                        CardScanFilterChip(
                            label = template.name,
                            selected = isSelected,
                            onClick = {
                                onSelectTemplate(template.workbookId, template.sheetName, template.id)
                            },
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedContentColor = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }
        }

        // Lookup Result Area
        AnimatedContent(
            targetState = lookupResult,
            transitionSpec = {
                fadeIn(tween(100)) togetherWith fadeOut(tween(80))
            },
            label = "scanResultCard",
        ) { result ->
            when (result) {
                ScanLookupResult.Idle -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Ready to scan",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Tap Start Scan above, pick a photo, or type a code in the top lookup bar to pull row data from ${selectedWorkbook.fileName}.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                is ScanLookupResult.NotFound -> {
                    NotFoundResultCard(
                        scannedCode = result.scannedCode,
                        searchedSheets = result.searchedSheets,
                        scannedAt = result.scannedAt,
                        onRetryScan = startCameraWithPermission,
                        onKeyColumns = onGoToSheets,
                    )
                }

                is ScanLookupResult.Matched -> {
                    val activeMatch = result.allMatches.getOrElse(selectedMatchIndex) { result.primaryMatch }
                    val effectiveTemplate = selectedTemplate
                        ?: DefaultTemplateBuilder.buildDefault(
                            id = "fallback",
                            workbookId = activeMatch.workbookId,
                            sheetName = activeMatch.sheetName,
                            templateName = "Standard Card",
                            columns = activeMatch.values.keys.toList(),
                            keyColumns = emptySet(),
                        )

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (result.allMatches.size > 1) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                result.allMatches.forEachIndexed { idx, match ->
                                    CardScanFilterChip(
                                        label = "${match.sheetName} · Row ${match.rowNumber}",
                                        selected = idx == selectedMatchIndex,
                                        onClick = { selectedMatchIndex = idx },
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedContentColor = MaterialTheme.colorScheme.onPrimary,
                                    )
                                }
                            }
                        }

                        DataResultCard(
                            template = effectiveTemplate,
                            rowValues = activeMatch.values,
                            badgeRightText = "Row ${activeMatch.rowNumber}",
                            sheetName = activeMatch.sheetName,
                            onCopyCard = {
                                val summary = effectiveTemplate.slots
                                    .filter { it.visible && it.role != SlotRole.HIDDEN }
                                    .sortedBy { it.order }
                                    .mapNotNull { slot ->
                                        val v = activeMatch.values[slot.columnName]?.takeIf { it.isNotBlank() }
                                            ?: return@mapNotNull null
                                        "${slot.displayLabel}: $v"
                                    }
                                    .joinToString("\n")
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("CardScan Record", summary))
                                Toast.makeText(context, "Card details copied.", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun EmptyNoSheetCard(onGoToSheets: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(modifier = Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.TableChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Text(
                    text = "No spreadsheet imported yet",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = "Import an Excel (.xlsx) or CSV file once to index all barcodes and QR codes offline on your phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onGoToSheets,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text("Import Sheet", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
