package com.cardscan.app.ui

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import java.io.File
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.cardscan.app.data.prefs.AppPreferences
import com.cardscan.app.data.prefs.AppThemeMode
import com.cardscan.app.data.parser.HeaderRowDetector
import com.cardscan.app.data.parser.ImportConflictStrategy
import com.cardscan.app.data.parser.ImportResult
import com.cardscan.app.data.repository.CardScanRepository
import com.cardscan.app.domain.CardTemplate
import com.cardscan.app.domain.DefaultTemplateBuilder
import com.cardscan.app.domain.ScanLogRecord
import com.cardscan.app.domain.ScanLookupResult
import com.cardscan.app.domain.ScanTallyItem
import com.cardscan.app.domain.WorkbookSummary
import com.cardscan.app.domain.WorksheetInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

enum class CardScanTab(val label: String) {
    SCAN("Scan"),
    STUDIO("Card Studio"),
    HISTORY("History"),
    SHEETS("Sheets"),
}

data class PendingImportRequest(
    val uri: Uri,
    val fileName: String,
    val previewRows: List<List<String>>,
    val suggestedHeaderRow: Int,
    val hasFilenameConflict: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val repository: CardScanRepository,
    private val preferences: AppPreferences,
) : ViewModel() {

    private var toneGenerator: ToneGenerator? = null

    private fun getOrCreateToneGenerator(): ToneGenerator? {
        if (toneGenerator == null) {
            toneGenerator = runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85) }.getOrNull()
        }
        return toneGenerator
    }

    private val _selectedTab = MutableStateFlow(CardScanTab.SCAN)
    val selectedTab: StateFlow<CardScanTab> = _selectedTab.asStateFlow()

    private val _showSettings = MutableStateFlow(false)
    val showSettings: StateFlow<Boolean> = _showSettings.asStateFlow()

    private val _themeMode = MutableStateFlow(preferences.themeMode)
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _highContrastReticle = MutableStateFlow(preferences.highContrastReticle)
    val highContrastReticle: StateFlow<Boolean> = _highContrastReticle.asStateFlow()

    private val _queryInput = MutableStateFlow("")
    val queryInput: StateFlow<String> = _queryInput.asStateFlow()

    private val _soundEnabled = MutableStateFlow(preferences.soundEnabled)
    val soundEnabled: StateFlow<Boolean> = _soundEnabled.asStateFlow()

    private val _hapticsEnabled = MutableStateFlow(preferences.hapticsEnabled)
    val hapticsEnabled: StateFlow<Boolean> = _hapticsEnabled.asStateFlow()

    private val _autoTorch = MutableStateFlow(preferences.autoTorch)
    val autoTorch: StateFlow<Boolean> = _autoTorch.asStateFlow()

    private val _continuousMode = MutableStateFlow(preferences.continuousMode)
    val continuousMode: StateFlow<Boolean> = _continuousMode.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _torchEnabled = MutableStateFlow(false)
    val torchEnabled: StateFlow<Boolean> = _torchEnabled.asStateFlow()

    private val _zoomLevel = MutableStateFlow(1f)
    val zoomLevel: StateFlow<Float> = _zoomLevel.asStateFlow()

    private val _lookupResult = MutableStateFlow<ScanLookupResult>(ScanLookupResult.Idle)
    val lookupResult: StateFlow<ScanLookupResult> = _lookupResult.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _pendingImport = MutableStateFlow<PendingImportRequest?>(null)
    val pendingImport: StateFlow<PendingImportRequest?> = _pendingImport.asStateFlow()

    private val _isReindexing = MutableStateFlow(false)
    val isReindexing: StateFlow<Boolean> = _isReindexing.asStateFlow()

    private val _pendingKeyOverrides = MutableStateFlow<Map<Pair<Long, String>, Set<String>>>(emptyMap())
    private val reindexJobs = mutableMapOf<Pair<Long, String>, Job>()
    private var previewImportJob: Job? = null
    private val lookupQueue = Channel<Pair<String, Context?>>(Channel.UNLIMITED)

    private val _studioSheetName = MutableStateFlow<String?>(null)
    val studioSheetName: StateFlow<String?> = _studioSheetName.asStateFlow()

    val workbooks: StateFlow<List<WorkbookSummary>> = repository.observeWorkbooks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val selectedWorkbook: StateFlow<WorkbookSummary?> = workbooks
        .map { list -> list.firstOrNull { it.isSelected } ?: list.firstOrNull() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val worksheets: StateFlow<List<WorksheetInfo>> = combine(
        selectedWorkbook.flatMapLatest { wb ->
            if (wb == null) flowOf(emptyList()) else repository.observeWorksheets(wb.id)
        },
        _pendingKeyOverrides,
    ) { sheets, overrides ->
        if (overrides.isEmpty()) {
            sheets
        } else {
            sheets.map { ws ->
                val pending = overrides[ws.workbookId to ws.sheetName]
                if (pending != null) ws.copy(keyColumns = pending) else ws
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val templates: StateFlow<List<Pair<CardTemplate, Boolean>>> = selectedWorkbook
        .flatMapLatest { wb ->
            if (wb == null) flowOf(emptyList()) else repository.observeTemplates(wb.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val scanLogs: StateFlow<List<ScanLogRecord>> = repository.observeScanLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val scanTally: StateFlow<List<ScanTallyItem>> = scanLogs
        .map { logs ->
            logs.groupBy { it.scannedCode }
                .values
                .map { group ->
                    val latest = group.maxBy { it.scannedAt }
                    ScanTallyItem(
                        scannedCode = latest.scannedCode,
                        matched = latest.matched,
                        scanCount = group.size,
                        itemTitle = latest.itemTitle ?: if (latest.matched) latest.scannedCode else "Unindexed Barcode",
                        primaryDetail = latest.primaryDetail ?: latest.sheetName.orEmpty(),
                        statusValue = latest.statusValue ?: if (latest.matched) "Matched" else "Not in Sheet",
                        sheetName = latest.sheetName.orEmpty(),
                        lastScannedAt = latest.scannedAt,
                    )
                }
                .sortedByDescending { it.lastScannedAt }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            for ((code, ctx) in lookupQueue) {
                val result = repository.lookupBarcode(code)
                _lookupResult.value = result
                if (_showSettings.value) {
                    _showSettings.value = false
                }
                if (_selectedTab.value != CardScanTab.SCAN) {
                    _selectedTab.value = CardScanTab.SCAN
                }
                if (_soundEnabled.value || _hapticsEnabled.value) {
                    playFeedback(ctx, matched = result is ScanLookupResult.Matched)
                }
            }
        }
    }

    fun selectTab(tab: CardScanTab) {
        if (tab != CardScanTab.SCAN) {
            stopScanning()
        }
        _showSettings.value = false
        _selectedTab.value = tab
    }

    fun openSettings() {
        stopScanning()
        _showSettings.value = true
    }

    fun closeSettings() {
        _showSettings.value = false
    }

    fun setThemeMode(mode: AppThemeMode) {
        _themeMode.value = mode
        preferences.themeMode = mode
    }

    fun setHighContrastReticle(enabled: Boolean) {
        _highContrastReticle.value = enabled
        preferences.highContrastReticle = enabled
    }

    fun setHapticsEnabled(enabled: Boolean) {
        _hapticsEnabled.value = enabled
        preferences.hapticsEnabled = enabled
    }

    fun setAutoTorch(enabled: Boolean) {
        _autoTorch.value = enabled
        preferences.autoTorch = enabled
    }

    fun openStudioForSheet(sheetName: String) {
        _studioSheetName.value = sheetName
        selectTab(CardScanTab.STUDIO)
    }

    fun setStudioSheet(sheetName: String) {
        _studioSheetName.value = sheetName
    }

    suspend fun getDistinctColumnValues(
        workbookId: Long,
        sheetName: String,
        columnName: String,
    ): List<String> = repository.getDistinctValuesForColumn(workbookId, sheetName, columnName)

    fun updateQueryInput(value: String) {
        _queryInput.value = value
    }

    fun toggleSound() {
        val next = !_soundEnabled.value
        _soundEnabled.value = next
        preferences.soundEnabled = next
    }

    fun setSoundEnabled(enabled: Boolean) {
        _soundEnabled.value = enabled
        preferences.soundEnabled = enabled
    }

    fun toggleContinuousMode() {
        val next = !_continuousMode.value
        _continuousMode.value = next
        preferences.continuousMode = next
    }

    fun setContinuousMode(continuous: Boolean) {
        _continuousMode.value = continuous
        preferences.continuousMode = continuous
    }

    fun toggleScanning() {
        val next = !_isScanning.value
        _isScanning.value = next
        _torchEnabled.value = if (next && _autoTorch.value) true else false
    }

    fun startScanning() {
        if (!_isScanning.value) {
            _isScanning.value = true
            if (_autoTorch.value) _torchEnabled.value = true
        }
    }

    fun stopScanning() {
        _isScanning.value = false
        _torchEnabled.value = false
    }

    fun toggleTorch() {
        if (_isScanning.value) {
            _torchEnabled.value = !_torchEnabled.value
        }
    }

    fun cycleZoom() {
        _zoomLevel.value = when (_zoomLevel.value) {
            1f -> 2f
            2f -> 3f
            else -> 1f
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun importLocalFile(file: File) = runImport {
        repository.importLocalFile(file)
    }

    fun importFile(context: Context, uri: Uri) {
        if (_isImporting.value) return
        previewImportJob?.cancel()
        previewImportJob = viewModelScope.launch {
            try {
                val (fileName, previewRows) = repository.previewImportUri(context, uri)
                val hasConflict = repository.hasWorkbookWithFileName(fileName)
                val suggestedHeaderRow = HeaderRowDetector.suggestHeaderRow(previewRows)
                if (hasConflict || suggestedHeaderRow > 1) {
                    _pendingImport.value = PendingImportRequest(
                        uri = uri,
                        fileName = fileName,
                        previewRows = previewRows.take(6),
                        suggestedHeaderRow = suggestedHeaderRow,
                        hasFilenameConflict = hasConflict,
                    )
                } else {
                    runImport {
                        repository.importSpreadsheet(
                            context = context,
                            uri = uri,
                            conflictStrategy = ImportConflictStrategy.REPLACE_EXISTING,
                            headerRowNumber = 1,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (err: Exception) {
                _statusBanner.value = "Import failed: ${err.message ?: "Unsupported file"}"
            }
        }
    }

    fun confirmPendingImport(
        context: Context,
        conflictStrategy: ImportConflictStrategy,
        headerRowNumber: Int,
    ) {
        val pending = _pendingImport.value ?: return
        _pendingImport.value = null
        runImport {
            repository.importSpreadsheet(
                context = context,
                uri = pending.uri,
                conflictStrategy = conflictStrategy,
                headerRowNumber = headerRowNumber.coerceAtLeast(1),
            )
        }
    }

    fun dismissPendingImport() {
        _pendingImport.value = null
    }

    private fun runImport(action: suspend () -> ImportResult) {
        if (_isImporting.value) return
        viewModelScope.launch {
            _isImporting.value = true
            try {
                val result = action()
                _studioSheetName.value = null
                _lookupResult.value = ScanLookupResult.Idle
                _statusBanner.value = if (result.lossyScientificKeyCount > 0) {
                    "Imported ${result.totalRows} rows — warning: ${result.lossyScientificKeyCount} truncated scientific barcode(s) (e.g. 8.90E+12) skipped from index. Format barcode columns as Text before exporting."
                } else {
                    "Spreadsheet imported and indexed offline."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (err: Exception) {
                _statusBanner.value = "Import failed: ${err.message ?: "Unsupported file"}"
            } finally {
                _isImporting.value = false
            }
        }
    }

    fun selectWorkbook(workbookId: Long) {
        viewModelScope.launch {
            repository.selectWorkbook(workbookId)
            _studioSheetName.value = null
            _lookupResult.value = ScanLookupResult.Idle
        }
    }

    fun deleteWorkbook(workbookId: Long) {
        reindexJobs.keys.filter { it.first == workbookId }.forEach { key ->
            reindexJobs.remove(key)?.cancel()
        }
        _pendingKeyOverrides.value = _pendingKeyOverrides.value.filterKeys { it.first != workbookId }
        _isReindexing.value = reindexJobs.values.any { it.isActive }
        viewModelScope.launch {
            repository.deleteWorkbook(workbookId)
            _lookupResult.value = ScanLookupResult.Idle
            _statusBanner.value = "Sheet removed from device."
        }
    }

    fun toggleWorksheetActive(workbookId: Long, sheetName: String, active: Boolean) {
        viewModelScope.launch {
            repository.toggleWorksheetActive(workbookId, sheetName, active)
        }
    }

    fun toggleKeyColumn(worksheet: WorksheetInfo, columnName: String) {
        val key = worksheet.workbookId to worksheet.sheetName
        val currentKeys = _pendingKeyOverrides.value[key] ?: worksheet.keyColumns
        val next = currentKeys.toMutableSet()
        if (next.contains(columnName)) {
            if (next.size <= 1) return
            next.remove(columnName)
        } else {
            next.add(columnName)
        }
        val finalKeys = next.toSet()

        _pendingKeyOverrides.value = _pendingKeyOverrides.value + (key to finalKeys)

        reindexJobs[key]?.cancel()
        val job = viewModelScope.launch {
            _isReindexing.value = true
            try {
                delay(450L)
                repository.updateKeyColumns(worksheet.workbookId, worksheet.sheetName, finalKeys)
                _pendingKeyOverrides.value = _pendingKeyOverrides.value - key
                _statusBanner.value = "Updated ${worksheet.sheetName} key index."
            } finally {
                if (reindexJobs[key] == coroutineContext[Job]) {
                    reindexJobs.remove(key)
                }
                _isReindexing.value = reindexJobs.values.any { it.isActive }
            }
        }
        reindexJobs[key] = job
    }

    fun lookupCode(rawCode: String, context: Context? = null) {
        val trimmed = rawCode.trim()
        if (trimmed.isEmpty()) return
        _queryInput.value = trimmed
        lookupQueue.trySend(trimmed to context)
    }

    fun selectTemplate(workbookId: Long, sheetName: String, templateId: String) {
        viewModelScope.launch {
            repository.selectTemplate(workbookId, sheetName, templateId)
        }
    }

    fun saveTemplate(template: CardTemplate) {
        viewModelScope.launch {
            repository.saveTemplate(template, select = true)
            _statusBanner.value = "Saved layout \"${template.name}\" for ${template.sheetName}."
        }
    }

    fun createNewTemplate(worksheet: WorksheetInfo, name: String) {
        val trimmed = name.trim().ifBlank { "Custom Card" }
        val template = DefaultTemplateBuilder.buildDefault(
            id = UUID.randomUUID().toString(),
            workbookId = worksheet.workbookId,
            sheetName = worksheet.sheetName,
            templateName = trimmed,
            columns = worksheet.columns,
            keyColumns = worksheet.keyColumns,
        )
        viewModelScope.launch {
            repository.saveTemplate(template, select = true)
            _statusBanner.value = "Created template \"$trimmed\"."
        }
    }

    fun deleteTemplate(templateId: String) {
        viewModelScope.launch {
            repository.deleteTemplate(templateId)
            _statusBanner.value = "Template removed."
        }
    }

    fun resetTemplatesForActiveWorkbook() {
        val wb = selectedWorkbook.value ?: return
        viewModelScope.launch {
            repository.resetTemplatesForWorkbook(wb.id)
            _statusBanner.value = "Reset templates for ${wb.fileName} to defaults."
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearScanHistory()
            _statusBanner.value = "Scan history cleared."
        }
    }

    private fun playFeedback(context: Context?, matched: Boolean) {
        if (_soundEnabled.value) {
            runCatching {
                val tone = if (matched) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_NACK
                getOrCreateToneGenerator()?.startTone(tone, if (matched) 110 else 200)
            }
        }
        if (_hapticsEnabled.value && context != null) {
            runCatching {
                val missPattern = longArrayOf(0L, 65L, 70L, 65L)
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val effect = if (matched) {
                        VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE)
                    } else {
                        VibrationEffect.createWaveform(missPattern, -1)
                    }
                    vibrator?.vibrate(effect)
                } else {
                    @Suppress("DEPRECATION")
                    if (matched) vibrator?.vibrate(45L) else vibrator?.vibrate(missPattern, -1)
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        runCatching { toneGenerator?.release() }
        toneGenerator = null
    }
}

class MainViewModelFactory(
    private val repository: CardScanRepository,
    private val preferences: AppPreferences,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return MainViewModel(repository, preferences) as T
    }
}
