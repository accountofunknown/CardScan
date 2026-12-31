package com.cardscan.app.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.cardscan.app.data.db.BarcodeIndexEntity
import com.cardscan.app.data.db.CardScanDatabase
import com.cardscan.app.data.db.CardTemplateEntity
import com.cardscan.app.data.db.ScanLogEntity
import com.cardscan.app.data.db.SheetRowEntity
import com.cardscan.app.data.db.WorkbookEntity
import com.cardscan.app.data.db.WorksheetEntity
import com.cardscan.app.data.parser.FilenameCollisionResolver
import com.cardscan.app.data.parser.ImportConflictStrategy
import com.cardscan.app.data.parser.ImportResult
import com.cardscan.app.data.parser.ParsedRow
import com.cardscan.app.data.parser.SpreadsheetImporter
import com.cardscan.app.domain.BarcodeNormalizer
import com.cardscan.app.domain.CardDensity
import com.cardscan.app.domain.CardTemplate
import com.cardscan.app.domain.DefaultTemplateBuilder
import com.cardscan.app.domain.LookupMatcher
import com.cardscan.app.domain.MatchedRow
import com.cardscan.app.domain.ReimportConfigResolver
import com.cardscan.app.domain.ScanLogRecord
import com.cardscan.app.domain.ScanLookupResult
import com.cardscan.app.domain.SlotRole
import com.cardscan.app.domain.TemplateMigrator
import com.cardscan.app.domain.WorkbookSummary
import com.cardscan.app.domain.WorksheetInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class CardScanRepository(
    private val db: CardScanDatabase,
    private val importer: SpreadsheetImporter = SpreadsheetImporter(),
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private sealed interface StreamEvent {
        data class SheetMeta(
            val sheetName: String,
            val headers: List<String>,
            val suggestedKeys: Set<String>,
        ) : StreamEvent

        data class RowChunk(
            val sheetName: String,
            val rows: List<ParsedRow>,
        ) : StreamEvent
    }

    fun observeWorkbooks(): Flow<List<WorkbookSummary>> = combine(
        db.workbookDao().observeWorkbooks(),
        db.worksheetDao().observeAllWorksheets(),
    ) { workbooks, worksheets ->
        val byWorkbook = worksheets.groupBy { it.workbookId }
        workbooks.map { wb ->
            val sheets = byWorkbook[wb.id].orEmpty()
            WorkbookSummary(
                id = wb.id,
                fileName = wb.fileName,
                importedAt = wb.importedAt,
                totalRows = wb.totalRows,
                sheetNames = sheets.map { it.sheetName },
                activeSheets = sheets.filter { it.isActive }.map { it.sheetName }.toSet(),
                isSelected = wb.isSelected,
            )
        }
    }.flowOn(Dispatchers.Default)

    fun observeWorksheets(workbookId: Long): Flow<List<WorksheetInfo>> =
        db.worksheetDao().observeWorksheets(workbookId).map { list ->
            list.map { entity ->
                WorksheetInfo(
                    workbookId = entity.workbookId,
                    sheetName = entity.sheetName,
                    columns = decodeList(entity.headersJson),
                    keyColumns = decodeList(entity.keyColumnsJson).toSet(),
                    rowCount = entity.rowCount,
                    sampleRow = decodeMap(entity.sampleRowJson),
                )
            }
        }.flowOn(Dispatchers.Default)

    fun observeTemplates(workbookId: Long): Flow<List<Pair<CardTemplate, Boolean>>> =
        db.cardTemplateDao().observeTemplates(workbookId).map { entities ->
            entities.mapNotNull { entity ->
                runCatching {
                    json.decodeFromString<CardTemplate>(entity.configJson) to entity.isSelected
                }.getOrNull()
            }
        }.flowOn(Dispatchers.Default)

    fun observeScanLogs(): Flow<List<ScanLogRecord>> =
        db.scanLogDao().observeLogs().map { entities ->
            entities.map { entity ->
                ScanLogRecord(
                    id = entity.id,
                    scannedCode = entity.scannedCode,
                    matched = entity.matched,
                    sheetName = entity.sheetName,
                    rowNumber = entity.rowNumber,
                    itemTitle = entity.itemTitle,
                    primaryDetail = entity.primaryDetail,
                    statusValue = entity.statusValue,
                    scannedAt = entity.scannedAt,
                )
            }
        }.flowOn(Dispatchers.Default)

    suspend fun previewImportUri(context: Context, uri: Uri): Pair<String, List<List<String>>> =
        importer.previewUri(context, uri)

    suspend fun hasWorkbookWithFileName(fileName: String): Boolean = withContext(Dispatchers.IO) {
        db.workbookDao().getWorkbookByFileName(fileName) != null
    }

    suspend fun importSpreadsheet(
        context: Context,
        uri: Uri,
        conflictStrategy: ImportConflictStrategy = ImportConflictStrategy.REPLACE_EXISTING,
        headerRowNumber: Int = 1,
    ): ImportResult = withContext(Dispatchers.IO) {
        val fileName = importer.resolveUriFileName(context, uri)
        persistStreamingWorkbook(fileName, conflictStrategy) { onSheetMeta, onRowChunk ->
            importer.streamUri(
                context = context,
                uri = uri,
                chunkSize = 500,
                headerRowNumber = headerRowNumber,
                onSheetMeta = onSheetMeta,
                onRowChunk = onRowChunk,
            )
        }
    }

    suspend fun importLocalFile(
        file: File,
        conflictStrategy: ImportConflictStrategy = ImportConflictStrategy.REPLACE_EXISTING,
        headerRowNumber: Int = 1,
    ): ImportResult = withContext(Dispatchers.IO) {
        persistStreamingWorkbook(file.name, conflictStrategy) { onSheetMeta, onRowChunk ->
            importer.streamFile(
                file = file,
                chunkSize = 500,
                headerRowNumber = headerRowNumber,
                onSheetMeta = onSheetMeta,
                onRowChunk = onRowChunk,
            )
        }
    }

    private suspend fun persistStreamingWorkbook(
        fileName: String,
        conflictStrategy: ImportConflictStrategy = ImportConflictStrategy.REPLACE_EXISTING,
        streamProducer: (
            onSheetMeta: (String, List<String>, Set<String>) -> Unit,
            onRowChunk: (String, List<ParsedRow>) -> Unit,
        ) -> Unit,
    ): ImportResult = coroutineScope {
        val channel = Channel<StreamEvent>(capacity = 2)
        val producerJob = launch(Dispatchers.IO) {
            try {
                streamProducer(
                    { sheetName, headers, suggestedKeys ->
                        coroutineContext.ensureActive()
                        val event = StreamEvent.SheetMeta(sheetName, headers, suggestedKeys)
                        if (!channel.trySend(event).isSuccess) {
                            runBlocking { channel.send(event) }
                        }
                    },
                    { sheetName, chunk ->
                        coroutineContext.ensureActive()
                        val event = StreamEvent.RowChunk(sheetName, chunk)
                        if (!channel.trySend(event).isSuccess) {
                            runBlocking { channel.send(event) }
                        }
                    },
                )
                channel.close()
            } catch (t: Throwable) {
                channel.close(t)
            }
        }

        try {
            val now = System.currentTimeMillis()
            val result = db.withTransaction {
                val effectiveFileName = if (conflictStrategy == ImportConflictStrategy.KEEP_BOTH) {
                    val existingNames = db.workbookDao().getAllFileNames().toSet()
                    FilenameCollisionResolver.uniqueFileName(fileName, existingNames)
                } else {
                    fileName
                }

                // Snapshot custom templates, key columns, and active sheet flags when replacing same filename
                val previousWorkbook = if (conflictStrategy == ImportConflictStrategy.REPLACE_EXISTING) {
                    db.workbookDao().getWorkbookByFileName(effectiveFileName)
                } else {
                    null
                }
                val previousWorksheetsBySheet = if (previousWorkbook != null) {
                    db.worksheetDao().getWorksheets(previousWorkbook.id).associateBy { it.sheetName }
                } else {
                    emptyMap()
                }
                val previousTemplatesBySheet = if (previousWorkbook != null) {
                    previousWorksheetsBySheet.keys.associateWith { sheetName ->
                        db.cardTemplateDao().getTemplatesForSheet(previousWorkbook.id, sheetName)
                            .mapNotNull { entity ->
                                runCatching {
                                    json.decodeFromString<CardTemplate>(entity.configJson) to entity.isSelected
                                }.getOrNull()
                            }
                    }
                } else {
                    emptyMap()
                }
                if (previousWorkbook != null) {
                    db.workbookDao().deleteWorkbook(previousWorkbook.id)
                }

                db.workbookDao().clearSelection()
                val workbookId = db.workbookDao().insertWorkbook(
                    WorkbookEntity(
                        fileName = effectiveFileName,
                        importedAt = now,
                        totalRows = 0,
                        isSelected = true,
                    )
                )

                val ctx = currentCoroutineContext()
                val sheetHeaders = LinkedHashMap<String, List<String>>()
                val sheetEffectiveKeys = LinkedHashMap<String, Set<String>>()
                val sheetActiveFlags = LinkedHashMap<String, Boolean>()
                val sheetRowCounts = LinkedHashMap<String, Int>()
                val sheetSampleRows = LinkedHashMap<String, Map<String, String>>()
                var totalRows = 0
                var lossyScientificKeys = 0

                for (event in channel) {
                    ctx.ensureActive()
                    when (event) {
                        is StreamEvent.SheetMeta -> {
                            val prevSheet = previousWorksheetsBySheet[event.sheetName]
                            val resolved = ReimportConfigResolver.resolve(
                                previousKeyColumns = prevSheet?.let { decodeList(it.keyColumnsJson).toSet() },
                                previousIsActive = prevSheet?.isActive,
                                newHeaders = event.headers,
                                suggestedKeyColumns = event.suggestedKeys,
                            )
                            sheetHeaders[event.sheetName] = event.headers
                            sheetEffectiveKeys[event.sheetName] = resolved.keyColumns
                            sheetActiveFlags[event.sheetName] = resolved.isActive
                            sheetRowCounts[event.sheetName] = 0
                        }
                        is StreamEvent.RowChunk -> {
                            val keys = sheetEffectiveKeys[event.sheetName].orEmpty()
                            if (event.rows.isNotEmpty() && !sheetSampleRows.containsKey(event.sheetName)) {
                                sheetSampleRows[event.sheetName] = event.rows.first().values
                            }
                            val rowEntities = event.rows.map { row ->
                                SheetRowEntity(
                                    workbookId = workbookId,
                                    sheetName = event.sheetName,
                                    rowNumber = row.rowNumber,
                                    valuesJson = json.encodeToString(row.values),
                                )
                            }
                            val insertedIds = db.sheetRowDao().insertRows(rowEntities)
                            val indexEntries = mutableListOf<BarcodeIndexEntity>()
                            val seenKeys = HashSet<Pair<Long, String>>()
                            event.rows.forEachIndexed { idx, row ->
                                val rowId = insertedIds[idx]
                                for (keyCol in keys) {
                                    val rawVal = row.values[keyCol]
                                    if (BarcodeNormalizer.isLossyScientificNotation(rawVal)) {
                                        lossyScientificKeys++
                                        continue
                                    }
                                    for (candidate in BarcodeNormalizer.lookupCandidates(rawVal)) {
                                        if (seenKeys.add(rowId to candidate)) {
                                            indexEntries.add(
                                                BarcodeIndexEntity(
                                                    workbookId = workbookId,
                                                    sheetName = event.sheetName,
                                                    rowId = rowId,
                                                    normalizedKey = candidate,
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                            if (indexEntries.isNotEmpty()) {
                                db.sheetRowDao().insertBarcodeIndexes(indexEntries)
                            }
                            sheetRowCounts[event.sheetName] = (sheetRowCounts[event.sheetName] ?: 0) + event.rows.size
                            totalRows += event.rows.size
                        }
                    }
                }

                require(sheetHeaders.isNotEmpty()) { "No non-empty worksheets found in $fileName." }

                val worksheetEntities = sheetHeaders.map { (sheetName, headers) ->
                    WorksheetEntity(
                        workbookId = workbookId,
                        sheetName = sheetName,
                        headersJson = json.encodeToString(headers),
                        keyColumnsJson = json.encodeToString(sheetEffectiveKeys[sheetName].orEmpty().toList()),
                        isActive = sheetActiveFlags[sheetName] ?: true,
                        rowCount = sheetRowCounts[sheetName] ?: 0,
                        sampleRowJson = json.encodeToString(sheetSampleRows[sheetName] ?: emptyMap()),
                    )
                }
                db.worksheetDao().insertWorksheets(worksheetEntities)
                db.workbookDao().updateTotalRows(workbookId, totalRows)

                for ((sheetName, headers) in sheetHeaders) {
                    val effectiveKeys = sheetEffectiveKeys[sheetName].orEmpty()
                    val migratedTemplates = previousTemplatesBySheet[sheetName].orEmpty()
                    if (migratedTemplates.isNotEmpty()) {
                        migratedTemplates.forEachIndexed { idx, (oldTemplate, wasSelected) ->
                            val migrated = TemplateMigrator.migrateTemplateForUpdatedColumns(
                                existing = oldTemplate,
                                newId = UUID.randomUUID().toString(),
                                newWorkbookId = workbookId,
                                newColumns = headers,
                            )
                            db.cardTemplateDao().upsertTemplate(
                                CardTemplateEntity(
                                    id = migrated.id,
                                    workbookId = workbookId,
                                    sheetName = sheetName,
                                    name = migrated.name,
                                    isSelected = wasSelected || (idx == 0 && migratedTemplates.none { it.second }),
                                    configJson = json.encodeToString(migrated),
                                    updatedAt = now + (migratedTemplates.size - idx),
                                )
                            )
                        }
                    } else {
                        val standardTemplate = DefaultTemplateBuilder.buildDefault(
                            id = UUID.randomUUID().toString(),
                            workbookId = workbookId,
                            sheetName = sheetName,
                            templateName = "Standard Card",
                            columns = headers,
                            keyColumns = effectiveKeys,
                        )
                        val compactTemplate = standardTemplate.copy(
                            id = UUID.randomUUID().toString(),
                            name = "Compact Label",
                            density = CardDensity.COMPACT,
                        )
                        db.cardTemplateDao().upsertTemplate(
                            CardTemplateEntity(
                                id = standardTemplate.id,
                                workbookId = workbookId,
                                sheetName = sheetName,
                                name = standardTemplate.name,
                                isSelected = true,
                                configJson = json.encodeToString(standardTemplate),
                                updatedAt = now + 1,
                            )
                        )
                        db.cardTemplateDao().upsertTemplate(
                            CardTemplateEntity(
                                id = compactTemplate.id,
                                workbookId = workbookId,
                                sheetName = sheetName,
                                name = compactTemplate.name,
                                isSelected = false,
                                configJson = json.encodeToString(compactTemplate),
                                updatedAt = now,
                            )
                        )
                    }
                }

                ImportResult(
                    workbookId = workbookId,
                    fileName = effectiveFileName,
                    totalRows = totalRows,
                    sheetCount = sheetHeaders.size,
                    lossyScientificKeyCount = lossyScientificKeys,
                )
            }
            producerJob.join()
            result
        } finally {
            channel.cancel()
            producerJob.cancel()
        }
    }

    suspend fun selectWorkbook(workbookId: Long) = withContext(Dispatchers.IO) {
        db.withTransaction {
            db.workbookDao().clearSelection()
            db.workbookDao().selectWorkbook(workbookId)
        }
    }

    suspend fun deleteWorkbook(workbookId: Long) = withContext(Dispatchers.IO) {
        db.withTransaction {
            db.workbookDao().deleteWorkbook(workbookId)
            if (db.workbookDao().getSelectedWorkbook() == null) {
                db.workbookDao().getLatestWorkbook()?.let { fallback ->
                    db.workbookDao().selectWorkbook(fallback.id)
                }
            }
        }
    }

    suspend fun toggleWorksheetActive(workbookId: Long, sheetName: String, active: Boolean) =
        withContext(Dispatchers.IO) {
            db.worksheetDao().setWorksheetActive(workbookId, sheetName, active)
        }

    /**
     * Streams rows in 500-row pages on [Dispatchers.IO] to collect distinct non-blank values
     * for [columnName] without loading the full worksheet into RAM.
     */
    suspend fun getDistinctValuesForColumn(
        workbookId: Long,
        sheetName: String,
        columnName: String,
        maxDistinct: Int = 100,
    ): List<String> = withContext(Dispatchers.IO) {
        if (columnName.isBlank()) return@withContext emptyList()
        val ctx = currentCoroutineContext()
        val distinct = LinkedHashSet<String>()
        var lastRowId = 0L
        while (distinct.size < maxDistinct) {
            ctx.ensureActive()
            val page = db.sheetRowDao().getRowsForSheetPage(workbookId, sheetName, lastRowId, 500)
            if (page.isEmpty()) break
            for (row in page) {
                val cell = decodeMap(row.valuesJson)[columnName]?.trim().orEmpty()
                if (cell.isNotEmpty()) {
                    distinct.add(cell)
                    if (distinct.size >= maxDistinct) break
                }
            }
            lastRowId = page.last().id
        }
        distinct.sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    suspend fun updateKeyColumns(workbookId: Long, sheetName: String, newKeyColumns: Set<String>) =
        withContext(Dispatchers.IO) {
            val safeKeys = newKeyColumns.ifEmpty { return@withContext }
            val ctx = currentCoroutineContext()
            ctx.ensureActive()

            // Stream 1,000-row pages directly inside one atomic transaction so heap stays O(1 page)
            db.withTransaction {
                db.worksheetDao().updateKeyColumns(
                    workbookId = workbookId,
                    sheetName = sheetName,
                    keyColumnsJson = json.encodeToString(safeKeys.toList()),
                )
                db.sheetRowDao().deleteBarcodeIndexesForSheet(workbookId, sheetName)

                var lastRowId = 0L
                while (true) {
                    ctx.ensureActive()
                    val page = db.sheetRowDao().getRowsForSheetPage(workbookId, sheetName, lastRowId, 1000)
                    if (page.isEmpty()) break
                    val pageEntries = ArrayList<BarcodeIndexEntity>(page.size * safeKeys.size)
                    val seenInPage = HashSet<Pair<Long, String>>(page.size * safeKeys.size)
                    for (row in page) {
                        val values = decodeMap(row.valuesJson)
                        for (col in safeKeys) {
                            val raw = values[col]
                            if (raw.isNullOrBlank() || BarcodeNormalizer.isLossyScientificNotation(raw)) continue
                            for (candidate in BarcodeNormalizer.lookupCandidates(raw)) {
                                if (seenInPage.add(row.id to candidate)) {
                                    pageEntries.add(
                                        BarcodeIndexEntity(
                                            workbookId = workbookId,
                                            sheetName = sheetName,
                                            rowId = row.id,
                                            normalizedKey = candidate,
                                        )
                                    )
                                }
                            }
                        }
                    }
                    if (pageEntries.isNotEmpty()) {
                        db.sheetRowDao().insertBarcodeIndexes(pageEntries)
                    }
                    lastRowId = page.last().id
                    if (page.size < 1000) break
                }
            }
        }

    suspend fun saveTemplate(template: CardTemplate, select: Boolean = true) = withContext(Dispatchers.IO) {
        db.withTransaction {
            if (select) {
                db.cardTemplateDao().clearSelectedForSheet(template.workbookId, template.sheetName)
            }
            db.cardTemplateDao().upsertTemplate(
                CardTemplateEntity(
                    id = template.id,
                    workbookId = template.workbookId,
                    sheetName = template.sheetName,
                    name = template.name,
                    isSelected = select,
                    configJson = json.encodeToString(template),
                    updatedAt = System.currentTimeMillis(),
                )
            )
        }
    }

    suspend fun selectTemplate(workbookId: Long, sheetName: String, templateId: String) =
        withContext(Dispatchers.IO) {
            db.withTransaction {
                db.cardTemplateDao().clearSelectedForSheet(workbookId, sheetName)
                db.cardTemplateDao().selectTemplate(templateId)
            }
        }

    suspend fun deleteTemplate(templateId: String) = withContext(Dispatchers.IO) {
        db.withTransaction {
            val existing = db.cardTemplateDao().getTemplateById(templateId)
            db.cardTemplateDao().deleteTemplate(templateId)
            if (existing != null) {
                val remaining = db.cardTemplateDao().getTemplatesForSheet(existing.workbookId, existing.sheetName)
                if (remaining.isNotEmpty() && remaining.none { it.isSelected }) {
                    db.cardTemplateDao().selectTemplate(remaining.first().id)
                }
            }
        }
    }

    suspend fun lookupBarcode(rawCode: String): ScanLookupResult = withContext(Dispatchers.IO) {
        val cleaned = BarcodeNormalizer.cleanCellValue(rawCode)
        val candidates = BarcodeNormalizer.lookupCandidates(cleaned)
        val now = System.currentTimeMillis()
        if (candidates.isEmpty()) return@withContext ScanLookupResult.Idle

        val workbook = db.workbookDao().getSelectedWorkbook()
            ?: db.workbookDao().getLatestWorkbook()
        if (workbook == null) {
            db.scanLogDao().insertLog(
                ScanLogEntity(
                    scannedCode = cleaned,
                    matched = false,
                    sheetName = null,
                    rowNumber = null,
                    itemTitle = "No sheet loaded",
                    primaryDetail = null,
                    statusValue = null,
                    scannedAt = now,
                )
            )
            return@withContext ScanLookupResult.NotFound(cleaned, emptyList(), now)
        }

        val worksheets = db.worksheetDao().getWorksheets(workbook.id)
        val activeSheetNames = worksheets.filter { it.isActive }.map { it.sheetName }
            .ifEmpty { worksheets.map { it.sheetName } }

        val exactKey = candidates.first()
        val fallbackKeys = candidates.drop(1)
        val matchedRowIds = if (activeSheetNames.isNotEmpty()) {
            val exactIds = db.sheetRowDao().findMatchingRowIds(workbook.id, activeSheetNames, listOf(exactKey))
            if (exactIds.isNotEmpty() || fallbackKeys.isEmpty()) {
                exactIds
            } else {
                db.sheetRowDao().findMatchingRowIds(workbook.id, activeSheetNames, fallbackKeys)
            }
        } else {
            emptyList()
        }

        if (matchedRowIds.isEmpty()) {
            db.scanLogDao().insertLog(
                ScanLogEntity(
                    scannedCode = cleaned,
                    matched = false,
                    sheetName = activeSheetNames.firstOrNull(),
                    rowNumber = null,
                    itemTitle = "Unindexed Barcode",
                    primaryDetail = null,
                    statusValue = null,
                    scannedAt = now,
                )
            )
            return@withContext ScanLookupResult.NotFound(cleaned, activeSheetNames, now)
        }

        val sheetOrder = activeSheetNames.withIndex().associate { it.value to it.index }
        val keyColsBySheet = worksheets.associate { it.sheetName to decodeList(it.keyColumnsJson).toSet() }
        val rawMatches = db.sheetRowDao().getRowsByIds(matchedRowIds)
            .map { entity ->
                MatchedRow(
                    rowId = entity.id,
                    workbookId = entity.workbookId,
                    sheetName = entity.sheetName,
                    rowNumber = entity.rowNumber,
                    values = decodeMap(entity.valuesJson),
                )
            }
        val rows = LookupMatcher.prioritizeExactMatches(
            exactCanonicalKey = exactKey,
            candidates = rawMatches,
            keyColumnsBySheet = keyColsBySheet,
            sheetOrder = sheetOrder,
        )
        val primary = rows.firstOrNull() ?: return@withContext ScanLookupResult.NotFound(cleaned, activeSheetNames, now)

        val templates = db.cardTemplateDao().getTemplatesForSheet(workbook.id, primary.sheetName)
        val activeTemplate = (templates.firstOrNull { it.isSelected } ?: templates.firstOrNull())?.let {
            runCatching { json.decodeFromString<CardTemplate>(it.configJson) }.getOrNull()
        }
        val orderedSlots = activeTemplate?.slots
            ?.filter { it.visible && it.role != SlotRole.HIDDEN }
            ?.sortedBy { it.order }
            .orEmpty()

        val titleVal = orderedSlots
            .firstOrNull { it.role == SlotRole.CARD_TITLE }
            ?.let { primary.values[it.columnName] }
            ?.takeIf { it.isNotBlank() }
            ?: primary.values.values.firstOrNull { it.isNotBlank() && it != cleaned }
            ?: cleaned

        val detailVal = orderedSlots
            .firstOrNull { it.role == SlotRole.TWO_COL_SPEC }
            ?.let { slot -> primary.values[slot.columnName]?.takeIf { it.isNotBlank() }?.let { "${slot.displayLabel}: $it" } }

        val statusVal = orderedSlots
            .firstOrNull { it.role == SlotRole.TOP_BANNER }
            ?.let { primary.values[it.columnName] }

        db.scanLogDao().insertLog(
            ScanLogEntity(
                scannedCode = cleaned,
                matched = true,
                sheetName = primary.sheetName,
                rowNumber = primary.rowNumber,
                itemTitle = titleVal,
                primaryDetail = detailVal,
                statusValue = statusVal,
                scannedAt = now,
            )
        )

        ScanLookupResult.Matched(
            scannedCode = cleaned,
            primaryMatch = primary,
            allMatches = rows,
            scannedAt = now,
        )
    }

    suspend fun resetTemplatesForWorkbook(workbookId: Long) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val sheets = db.worksheetDao().getWorksheets(workbookId)
            db.cardTemplateDao().deleteTemplatesForWorkbook(workbookId)
            for (sheet in sheets) {
                val columns = decodeList(sheet.headersJson)
                val keyCols = decodeList(sheet.keyColumnsJson).toSet()
                val standardTemplate = DefaultTemplateBuilder.buildDefault(
                    id = UUID.randomUUID().toString(),
                    workbookId = workbookId,
                    sheetName = sheet.sheetName,
                    templateName = "Standard Card",
                    columns = columns,
                    keyColumns = keyCols,
                )
                val compactTemplate = standardTemplate.copy(
                    id = UUID.randomUUID().toString(),
                    name = "Compact Label",
                    density = CardDensity.COMPACT,
                )
                db.cardTemplateDao().upsertTemplate(
                    CardTemplateEntity(
                        id = standardTemplate.id,
                        workbookId = workbookId,
                        sheetName = sheet.sheetName,
                        name = standardTemplate.name,
                        isSelected = true,
                        configJson = json.encodeToString(standardTemplate),
                        updatedAt = now + 1,
                    )
                )
                db.cardTemplateDao().upsertTemplate(
                    CardTemplateEntity(
                        id = compactTemplate.id,
                        workbookId = workbookId,
                        sheetName = sheet.sheetName,
                        name = compactTemplate.name,
                        isSelected = false,
                        configJson = json.encodeToString(compactTemplate),
                        updatedAt = now,
                    )
                )
            }
        }
    }

    suspend fun clearScanHistory() = withContext(Dispatchers.IO) {
        db.scanLogDao().clearAll()
    }

    private fun decodeList(raw: String): List<String> =
        runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())

    private fun decodeMap(raw: String): Map<String, String> =
        runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
}
