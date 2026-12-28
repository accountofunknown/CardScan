package com.cardscan.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.cardscan.app.R
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardscan.app.ui.components.CardScanTopBar
import com.cardscan.app.ui.screens.CardStudioScreen
import com.cardscan.app.ui.screens.HistoryScreen
import com.cardscan.app.ui.screens.ScanScreen
import com.cardscan.app.ui.screens.SettingsScreen
import com.cardscan.app.ui.screens.SheetsScreen

private data class NavDestination(
    val tab: CardScanTab,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    @StringRes val labelRes: Int,
)

private val NavItems = listOf(
    NavDestination(CardScanTab.SCAN, Icons.Default.QrCodeScanner, R.string.nav_scan),
    NavDestination(CardScanTab.STUDIO, Icons.Default.DashboardCustomize, R.string.nav_studio),
    NavDestination(CardScanTab.HISTORY, Icons.Default.History, R.string.nav_history),
    NavDestination(CardScanTab.SHEETS, Icons.Default.TableChart, R.string.nav_sheets),
)

@Composable
fun CardScanRoot(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        viewModel.stopScanning()
    }

    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (msg != null) {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short,
            )
            viewModel.clearStatusBanner()
        }
    }

    val showSettings by viewModel.showSettings.collectAsStateWithLifecycle()

    if (showSettings) {
        SettingsRoute(
            viewModel = viewModel,
            snackbarHostState = snackbarHostState,
            modifier = modifier,
        )
        return
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { CardScanTopBarHost(viewModel = viewModel) },
        bottomBar = { CardScanBottomBarHost(viewModel = viewModel) },
    ) { innerPadding ->
        CardScanTabContent(
            viewModel = viewModel,
            modifier = Modifier.padding(innerPadding),
        )
    }
}

@Composable
private fun SettingsRoute(
    viewModel: MainViewModel,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = viewModel::closeSettings)

    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val highContrastReticle by viewModel.highContrastReticle.collectAsStateWithLifecycle()
    val continuousMode by viewModel.continuousMode.collectAsStateWithLifecycle()
    val soundEnabled by viewModel.soundEnabled.collectAsStateWithLifecycle()
    val hapticsEnabled by viewModel.hapticsEnabled.collectAsStateWithLifecycle()
    val autoTorch by viewModel.autoTorch.collectAsStateWithLifecycle()
    val workbooks by viewModel.workbooks.collectAsStateWithLifecycle()
    val selectedWorkbook by viewModel.selectedWorkbook.collectAsStateWithLifecycle()
    val scanLogs by viewModel.scanLogs.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        SettingsScreen(
            themeMode = themeMode,
            highContrastReticle = highContrastReticle,
            continuousMode = continuousMode,
            soundEnabled = soundEnabled,
            hapticsEnabled = hapticsEnabled,
            autoTorch = autoTorch,
            workbooks = workbooks,
            hasActiveWorkbook = selectedWorkbook != null,
            scanLogCount = scanLogs.size,
            onBack = viewModel::closeSettings,
            onSelectThemeMode = viewModel::setThemeMode,
            onToggleHighContrastReticle = viewModel::setHighContrastReticle,
            onSetContinuousMode = viewModel::setContinuousMode,
            onToggleSound = viewModel::setSoundEnabled,
            onToggleHaptics = viewModel::setHapticsEnabled,
            onToggleAutoTorch = viewModel::setAutoTorch,
            onClearHistory = viewModel::clearHistory,
            onResetTemplates = viewModel::resetTemplatesForActiveWorkbook,
            modifier = Modifier.padding(innerPadding),
        )
    }
}

@Composable
private fun CardScanTopBarHost(viewModel: MainViewModel) {
    val context = LocalContext.current
    val queryInput by viewModel.queryInput.collectAsStateWithLifecycle()
    val soundEnabled by viewModel.soundEnabled.collectAsStateWithLifecycle()
    val selectedWorkbook by viewModel.selectedWorkbook.collectAsStateWithLifecycle()

    val topSubtitle = selectedWorkbook?.let { wb ->
        "${wb.fileName} · ${wb.totalRows} rows"
    } ?: "No sheet imported"

    CardScanTopBar(
        subtitle = topSubtitle,
        hasActiveWorkbook = selectedWorkbook != null,
        soundEnabled = soundEnabled,
        onToggleSound = viewModel::toggleSound,
        onOpenSettings = viewModel::openSettings,
        query = queryInput,
        onQueryChange = viewModel::updateQueryInput,
        onSubmitQuery = { submitted -> viewModel.lookupCode(submitted, context = context) },
    )
}

@Composable
private fun CardScanBottomBarHost(viewModel: MainViewModel) {
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()

    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 0.dp,
    ) {
        NavItems.forEach { item ->
            val tab = item.tab
            val icon = item.icon
            val label = stringResource(item.labelRes)
            NavigationBarItem(
                selected = selectedTab == tab,
                onClick = { viewModel.selectTab(tab) },
                icon = { Icon(imageVector = icon, contentDescription = label) },
                label = { Text(text = label, style = MaterialTheme.typography.labelMedium) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.surfaceVariant,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

@Composable
private fun CardScanTabContent(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    when (selectedTab) {
        CardScanTab.SCAN -> ScanRoute(viewModel = viewModel, modifier = modifier)
        CardScanTab.STUDIO -> StudioRoute(viewModel = viewModel, modifier = modifier)
        CardScanTab.HISTORY -> HistoryRoute(viewModel = viewModel, modifier = modifier)
        CardScanTab.SHEETS -> SheetsRoute(viewModel = viewModel, modifier = modifier)
    }
}

@Composable
private fun ScanRoute(viewModel: MainViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val selectedWorkbook by viewModel.selectedWorkbook.collectAsStateWithLifecycle()
    val worksheets by viewModel.worksheets.collectAsStateWithLifecycle()
    val templates by viewModel.templates.collectAsStateWithLifecycle()
    val lookupResult by viewModel.lookupResult.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val continuousMode by viewModel.continuousMode.collectAsStateWithLifecycle()
    val highContrastReticle by viewModel.highContrastReticle.collectAsStateWithLifecycle()
    val torchEnabled by viewModel.torchEnabled.collectAsStateWithLifecycle()
    val zoomLevel by viewModel.zoomLevel.collectAsStateWithLifecycle()

    ScanScreen(
        selectedWorkbook = selectedWorkbook,
        worksheets = worksheets,
        templates = templates,
        lookupResult = lookupResult,
        isScanning = isScanning,
        continuousMode = continuousMode,
        highContrastReticle = highContrastReticle,
        torchEnabled = torchEnabled,
        zoomLevel = zoomLevel,
        onToggleScanning = viewModel::toggleScanning,
        onStartScanning = viewModel::startScanning,
        onToggleContinuousMode = viewModel::toggleContinuousMode,
        onToggleTorch = viewModel::toggleTorch,
        onCycleZoom = viewModel::cycleZoom,
        onBarcodeDetected = { code ->
            viewModel.lookupCode(code, context = context)
        },
        onSelectTemplate = viewModel::selectTemplate,
        onCustomizeSlots = viewModel::openStudioForSheet,
        onGoToSheets = { viewModel.selectTab(CardScanTab.SHEETS) },
        modifier = modifier,
    )
}

@Composable
private fun StudioRoute(viewModel: MainViewModel, modifier: Modifier = Modifier) {
    val worksheets by viewModel.worksheets.collectAsStateWithLifecycle()
    val studioSheetName by viewModel.studioSheetName.collectAsStateWithLifecycle()
    val templates by viewModel.templates.collectAsStateWithLifecycle()

    CardStudioScreen(
        worksheets = worksheets,
        selectedSheetName = studioSheetName,
        templates = templates,
        onSelectSheet = viewModel::setStudioSheet,
        onManageSheets = { viewModel.selectTab(CardScanTab.SHEETS) },
        onSelectTemplate = viewModel::selectTemplate,
        onSaveTemplate = viewModel::saveTemplate,
        onCreateTemplate = viewModel::createNewTemplate,
        onDeleteTemplate = viewModel::deleteTemplate,
        modifier = modifier,
    )
}

@Composable
private fun HistoryRoute(viewModel: MainViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scanLogs by viewModel.scanLogs.collectAsStateWithLifecycle()
    val scanTally by viewModel.scanTally.collectAsStateWithLifecycle()

    HistoryScreen(
        scanLogs = scanLogs,
        scanTally = scanTally,
        onSelectCode = { code -> viewModel.lookupCode(code, context = context) },
        onClearHistory = viewModel::clearHistory,
        modifier = modifier,
    )
}

@Composable
private fun SheetsRoute(viewModel: MainViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val workbooks by viewModel.workbooks.collectAsStateWithLifecycle()
    val selectedWorkbook by viewModel.selectedWorkbook.collectAsStateWithLifecycle()
    val worksheets by viewModel.worksheets.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()
    val isReindexing by viewModel.isReindexing.collectAsStateWithLifecycle()

    SheetsScreen(
        workbooks = workbooks,
        selectedWorkbook = selectedWorkbook,
        worksheets = worksheets,
        isImporting = isImporting,
        isReindexing = isReindexing,
        onImportUri = { uri -> viewModel.importFile(context, uri) },
        onSelectWorkbook = viewModel::selectWorkbook,
        onDeleteWorkbook = viewModel::deleteWorkbook,
        onToggleWorksheetActive = viewModel::toggleWorksheetActive,
        onToggleKeyColumn = viewModel::toggleKeyColumn,
        onCustomizeCard = viewModel::openStudioForSheet,
        modifier = modifier,
    )
}
