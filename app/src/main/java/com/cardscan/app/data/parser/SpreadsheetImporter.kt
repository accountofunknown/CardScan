package com.cardscan.app.data.parser

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class SpreadsheetImporter(
    private val xlsxParser: XlsxParser = XlsxParser(),
    private val delimitedParser: DelimitedParser = DelimitedParser(),
) {
    suspend fun importUri(context: Context, uri: Uri): ParsedWorkbook = withContext(Dispatchers.IO) {
        val fileName = resolveFileName(context, uri)
        val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Could not open selected file.")

        inputStream.use { stream ->
            when (extension) {
                "xls" -> throw IllegalArgumentException(
                    "Legacy .xls (Excel 97-2003) format is not supported. Please save as .xlsx or .csv and import again."
                )
                "xlsx", "xlsm" -> xlsxParser.parse(fileName, stream)
                "tsv" -> delimitedParser.parse(fileName, stream, delimiter = '\t')
                "csv", "txt" -> delimitedParser.parse(fileName, stream, delimiter = ',')
                else -> {
                    // Fallback: attempt XLSX first if mime type indicates spreadsheet, else CSV
                    val mime = context.contentResolver.getType(uri).orEmpty()
                    if (mime.contains("spreadsheetml") || mime.contains("excel")) {
                        xlsxParser.parse(fileName, stream)
                    } else {
                        delimitedParser.parse(fileName, stream, delimiter = ',')
                    }
                }
            }
        }
    }


    suspend fun importFile(file: File): ParsedWorkbook = withContext(Dispatchers.IO) {
        require(file.exists() && file.canRead()) { "File not readable: ${file.name}" }
        val fileName = file.name
        val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        file.inputStream().use { stream ->
            when (extension) {
                "xls" -> throw IllegalArgumentException(
                    "Legacy .xls (Excel 97-2003) format is not supported. Please save as .xlsx or .csv and import again."
                )
                "xlsx", "xlsm" -> xlsxParser.parse(fileName, stream)
                "tsv" -> delimitedParser.parse(fileName, stream, delimiter = '\t')
                else -> delimitedParser.parse(fileName, stream, delimiter = ',')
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
