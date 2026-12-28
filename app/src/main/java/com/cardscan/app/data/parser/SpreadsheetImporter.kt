package com.cardscan.app.data.parser

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.Locale

class SpreadsheetImporter(
    private val xlsxParser: XlsxParser = XlsxParser(),
    private val delimitedParser: DelimitedParser = DelimitedParser(),
) {
    suspend fun importUri(
        context: Context,
        uri: Uri,
        headerRowNumber: Int = 1,
    ): ParsedWorkbook = withContext(Dispatchers.IO) {
        val fileName = resolveFileName(context, uri)
        val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Could not open selected file.")

        inputStream.use { stream ->
            when (extension) {
                "xls" -> throw IllegalArgumentException(
                    "Legacy .xls (Excel 97-2003) format is not supported. Please save as .xlsx or .csv and import again."
                )
                "xlsx", "xlsm" -> xlsxParser.parse(fileName, stream, headerRowNumber)
                "tsv" -> delimitedParser.parse(fileName, stream, delimiter = '\t', headerRowNumber = headerRowNumber)
                "csv", "txt" -> delimitedParser.parse(fileName, stream, delimiter = ',', headerRowNumber = headerRowNumber)
                else -> {
                    val mime = context.contentResolver.getType(uri).orEmpty()
                    if (mime.contains("spreadsheetml") || mime.contains("excel")) {
                        xlsxParser.parse(fileName, stream, headerRowNumber)
                    } else {
                        delimitedParser.parse(fileName, stream, delimiter = ',', headerRowNumber = headerRowNumber)
                    }
                }
            }
        }
    }

    suspend fun importFile(
        file: File,
        headerRowNumber: Int = 1,
    ): ParsedWorkbook = withContext(Dispatchers.IO) {
        require(file.exists() && file.canRead()) { "File not readable: ${file.name}" }
        val fileName = file.name
        val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        file.inputStream().use { stream ->
            when (extension) {
                "xls" -> throw IllegalArgumentException(
                    "Legacy .xls (Excel 97-2003) format is not supported. Please save as .xlsx or .csv and import again."
                )
                "xlsx", "xlsm" -> xlsxParser.parse(fileName, stream, headerRowNumber)
                "tsv" -> delimitedParser.parse(fileName, stream, delimiter = '\t', headerRowNumber = headerRowNumber)
                else -> delimitedParser.parse(fileName, stream, delimiter = ',', headerRowNumber = headerRowNumber)
            }
        }
    }

    suspend fun previewUri(
        context: Context,
        uri: Uri,
        maxRows: Int = 8,
    ): Pair<String, List<List<String>>> = withContext(Dispatchers.IO) {
        val fileName = resolveFileName(context, uri)
        val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (extension == "xls") {
            throw IllegalArgumentException(
                "Legacy .xls (Excel 97-2003) format is not supported. Please save as .xlsx or .csv and import again."
            )
        }
        val mime = context.contentResolver.getType(uri).orEmpty()
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Could not open selected file.")
        val rows = inputStream.use { stream ->
            when {
                extension == "xlsx" || extension == "xlsm" ||
                    mime.contains("spreadsheetml") || mime.contains("excel") ->
                    xlsxParser.previewFirstSheetRows(stream, maxRows)
                extension == "tsv" -> delimitedParser.previewRows(stream, delimiter = '\t', maxRows = maxRows)
                else -> delimitedParser.previewRows(stream, delimiter = ',', maxRows = maxRows)
            }
        }
        fileName to rows
    }

    fun resolveUriFileName(context: Context, uri: Uri): String = resolveFileName(context, uri)

    fun streamUri(
        context: Context,
        uri: Uri,
        chunkSize: Int = 500,
        headerRowNumber: Int = 1,
        onSheetMeta: (sheetName: String, headers: List<String>, suggestedKeys: Set<String>) -> Unit,
        onRowChunk: (sheetName: String, chunk: List<ParsedRow>) -> Unit,
    ): String {
        val fileName = resolveFileName(context, uri)
        val mime = context.contentResolver.getType(uri).orEmpty()
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Could not open selected file.")
        inputStream.use { stream ->
            dispatchStreaming(fileName, mime, stream, chunkSize, headerRowNumber, onSheetMeta, onRowChunk)
        }
        return fileName
    }

    fun streamFile(
        file: File,
        chunkSize: Int = 500,
        headerRowNumber: Int = 1,
        onSheetMeta: (sheetName: String, headers: List<String>, suggestedKeys: Set<String>) -> Unit,
        onRowChunk: (sheetName: String, chunk: List<ParsedRow>) -> Unit,
    ): String {
        require(file.exists() && file.canRead()) { "File not readable: ${file.name}" }
        file.inputStream().use { stream ->
            dispatchStreaming(file.name, "", stream, chunkSize, headerRowNumber, onSheetMeta, onRowChunk)
        }
        return file.name
    }

    private fun dispatchStreaming(
        fileName: String,
        mime: String,
        stream: InputStream,
        chunkSize: Int,
        headerRowNumber: Int,
        onSheetMeta: (sheetName: String, headers: List<String>, suggestedKeys: Set<String>) -> Unit,
        onRowChunk: (sheetName: String, chunk: List<ParsedRow>) -> Unit,
    ) {
        val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        when (extension) {
            "xls" -> throw IllegalArgumentException(
                "Legacy .xls (Excel 97-2003) format is not supported. Please save as .xlsx or .csv and import again."
            )
            "xlsx", "xlsm" -> xlsxParser.parseStreaming(fileName, stream, chunkSize, headerRowNumber, onSheetMeta, onRowChunk)
            "tsv" -> delimitedParser.parseStreaming(fileName, stream, '\t', chunkSize, headerRowNumber, onSheetMeta, onRowChunk)
            "csv", "txt" -> delimitedParser.parseStreaming(fileName, stream, ',', chunkSize, headerRowNumber, onSheetMeta, onRowChunk)
            else -> {
                if (mime.contains("spreadsheetml") || mime.contains("excel")) {
                    xlsxParser.parseStreaming(fileName, stream, chunkSize, headerRowNumber, onSheetMeta, onRowChunk)
                } else {
                    delimitedParser.parseStreaming(fileName, stream, ',', chunkSize, headerRowNumber, onSheetMeta, onRowChunk)
                }
            }
        }
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "Imported_Sheet.xlsx"
    }
}
