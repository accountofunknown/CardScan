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
import com.cardscan.app.data.parser.ParsedWorkbook
import com.cardscan.app.data.parser.SpreadsheetImporter
import com.cardscan.app.domain.BarcodeNormalizer
import com.cardscan.app.domain.CardDensity
import com.cardscan.app.domain.CardTemplate
import com.cardscan.app.domain.DefaultTemplateBuilder
import com.cardscan.app.domain.MatchedRow
import com.cardscan.app.domain.ScanLogRecord
import com.cardscan.app.domain.ScanLookupResult
import com.cardscan.app.domain.SlotRole
import com.cardscan.app.domain.TemplateMigrator
import com.cardscan.app.domain.WorkbookSummary
import com.cardscan.app.domain.WorksheetInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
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

    suspend fun importSpreadsheet(context: Context, uri: Uri): Long = withContext(Dispatchers.IO) {
        val parsed = importer.importUri(context, uri)
        persistParsedWorkbook(parsed)
    }

    suspend fun importLocalFile(file: File): Long = withContext(Dispatchers.IO) {
        val parsed = importer.importFile(file)
        persistParsedWorkbook(parsed)
    }

    private suspend fun persistParsedWorkbook(parsed: ParsedWorkbook): Long {
        require(parsed.sheets.isNotEmpty()) { "No non-empty worksheets found in ${parsed.fileName}." }

        val now = System.currentTimeMillis()
        val totalRows = parsed.sheets.sumOf { it.rows.size }

        return db.withTransaction {
            // Snapshot custom templates if re-importing an updated version of the same workbook
            val previousWorkbook = db.workbookDao().getWorkbookByFileName(parsed.fileName)
            val previousTemplatesBySheet = if (previousWorkbook != null) {
                parsed.sheets.associate { sheet ->
                    val existing = db.cardTemplateDao().getTemplatesForSheet(previousWorkbook.id, sheet.name)
                        .mapNotNull { entity ->
                            runCatching {
                                json.decodeFromString<CardTemplate>(entity.configJson) to entity.isSelected
                            }.getOrNull()
                        }
                    sheet.name to existing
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
                    fileName = parsed.fileName,
                    importedAt = now,
                    totalRows = totalRows,
                    isSelected = true,
                )
            )

            val worksheetEntities = parsed.sheets.map { sheet ->
                WorksheetEntity(
                    workbookId = workbookId,
                    sheetName = sheet.name,
                    headersJson = json.encodeToString(sheet.headers),
                    keyColumnsJson = json.encodeToString(sheet.suggestedKeyColumns.toList()),
                    isActive = true,
                    rowCount = sheet.rows.size,
                    sampleRowJson = json.encodeToString(sheet.rows.firstOrNull()?.values ?: emptyMap()),
                )
            }
            db.worksheetDao().insertWorksheets(worksheetEntities)

            val ctx = currentCoroutineContext()
            for (sheet in parsed.sheets) {
                sheet.rows.chunked(500).forEach { chunk ->
                    ctx.ensureActive()
                    val rowEntities = chunk.map { row ->
                        SheetRowEntity(
                            workbookId = workbookId,
                            sheetName = sheet.name,
                            rowNumber = row.rowNumber,
                            valuesJson = json.encodeToString(row.values),
                        )
                    }
                    val insertedIds = db.sheetRowDao().insertRows(rowEntities)
                    val indexEntries = mutableListOf<BarcodeIndexEntity>()
                    val seenKeys = HashSet<Pair<Long, String>>()
                    chunk.forEachIndexed { idx, row ->
                        val rowId = insertedIds[idx]
                        for (keyCol in sheet.suggestedKeyColumns) {
                            val rawVal = row.values[keyCol]
                            for (candidate in BarcodeNormalizer.lookupCandidates(rawVal)) {
                                if (seenKeys.add(rowId to candidate)) {
                                    indexEntries.add(
                                        BarcodeIndexEntity(
                                            workbookId = workbookId,
                                            sheetName = sheet.name,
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
                }

                val migratedTemplates = previousTemplatesBySheet[sheet.name].orEmpty()
                if (migratedTemplates.isNotEmpty()) {
                    migratedTemplates.forEachIndexed { idx, (oldTemplate, wasSelected) ->
                        val migrated = TemplateMigrator.migrateTemplateForUpdatedColumns(
                            existing = oldTemplate,
                            newId = UUID.randomUUID().toString(),
                            newWorkbookId = workbookId,
                            newColumns = sheet.headers,
                        )
                        db.cardTemplateDao().upsertTemplate(
                            CardTemplateEntity(
                                id = migrated.id,
                                workbookId = workbookId,
                                sheetName = sheet.name,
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
                        sheetName = sheet.name,
                        templateName = "Standard Card",
                        columns = sheet.headers,
                        keyColumns = sheet.suggestedKeyColumns,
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
                            sheetName = sheet.name,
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
                            sheetName = sheet.name,
                            name = compactTemplate.name,
                            isSelected = false,
                            configJson = json.encodeToString(compactTemplate),
                            updatedAt = now,
                        )
                    )
                }
            }
            workbookId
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

    suspend fun updateKeyColumns(workbookId: Long, sheetName: String, newKeyColumns: Set<String>) =
        withContext(Dispatchers.IO) {
            val safeKeys = newKeyColumns.ifEmpty { return@withContext }
            val ctx = currentCoroutineContext()
            ctx.ensureActive()

            // 1. Stream sheet rows in 1,000-row pages so huge spreadsheets never spike heap memory
            val entries = ArrayList<BarcodeIndexEntity>()
            var lastRowId = 0L
            while (true) {
                ctx.ensureActive()
                val page = db.sheetRowDao().getRowsForSheetPage(workbookId, sheetName, lastRowId, 1000)
                if (page.isEmpty()) break
                val seenInPage = HashSet<Pair<Long, String>>(page.size * safeKeys.size)
                for (row in page) {
                    val values = decodeMap(row.valuesJson)
                    for (col in safeKeys) {
                        val raw = values[col]
                        if (raw.isNullOrBlank()) continue
                        for (candidate in BarcodeNormalizer.lookupCandidates(raw)) {
                            if (seenInPage.add(row.id to candidate)) {
                                entries.add(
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
                lastRowId = page.last().id
                if (page.size < 1000) break
            }
            ctx.ensureActive()

            // 2. Commit key-column metadata and rebuilt indexes atomically in one transaction
            db.withTransaction {
                db.worksheetDao().updateKeyColumns(
                    workbookId = workbookId,
                    sheetName = sheetName,
                    keyColumnsJson = json.encodeToString(safeKeys.toList()),
                )
                db.sheetRowDao().deleteBarcodeIndexesForSheet(workbookId, sheetName)
                entries.chunked(1000).forEach { chunk ->
                    db.sheetRowDao().insertBarcodeIndexes(chunk)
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

        val matchedRowIds = if (activeSheetNames.isNotEmpty()) {
            db.sheetRowDao().findMatchingRowIds(workbook.id, activeSheetNames, candidates)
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
        val rows = db.sheetRowDao().getRowsByIds(matchedRowIds)
            .map { entity ->
                MatchedRow(
                    rowId = entity.id,
                    workbookId = entity.workbookId,
                    sheetName = entity.sheetName,
                    rowNumber = entity.rowNumber,
                    values = decodeMap(entity.valuesJson),
                )
            }
            .sortedWith(compareBy<MatchedRow>({ sheetOrder[it.sheetName] ?: Int.MAX_VALUE }, { it.rowNumber }))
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
