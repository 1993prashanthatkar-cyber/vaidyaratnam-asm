package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ExcelExportResult(
    val fileName: String,
    val shareUri: Uri,
    val savedLocationLabel: String
)

/**
 * Lightweight, zero-dependency pure-Kotlin OOXML (.xlsx) & CSV reader/writer.
 * Opens natively in Microsoft Excel, Google Sheets, and LibreOffice without pulling in Apache POI.
 */
object ExcelIoHelper {

    fun escapeXml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun columnIndexToLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.insert(0, ('A' + (n % 26)))
            n = (n / 26) - 1
        }
        return sb.toString()
    }

    private fun columnLetterToIndex(cellRef: String): Int {
        var result = 0
        for (ch in cellRef) {
            if (!ch.isLetter()) break
            result = result * 26 + (ch.uppercaseChar() - 'A' + 1)
        }
        return (result - 1).coerceAtLeast(0)
    }

    /**
     * Generates valid OOXML `.xlsx` bytes containing a single styled worksheet.
     */
    fun buildXlsxBytes(
        sheetName: String,
        headers: List<String>,
        rows: List<List<String>>
    ): ByteArray {
        val safeSheet = sheetName.replace(Regex("[\\\\/?*\\[\\]:]"), " ").trim().take(31).ifBlank { "Report" }
        val allRows = buildList {
            if (headers.isNotEmpty()) add(headers)
            addAll(rows)
        }

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun putEntry(path: String, content: String) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            putEntry(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""
            )

            putEntry(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )

            putEntry(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="${escapeXml(safeSheet)}" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""
            )

            putEntry(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""
            )

            // Style 0 = normal, Style 1 = bold white on Vaidyaratnam green header
            putEntry(
                "xl/styles.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF1B4332"/></patternFill></fill>
  </fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
  </cellXfs>
</styleSheet>"""
            )

            val sheetXml = StringBuilder().apply {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
                allRows.forEachIndexed { rowIdx, row ->
                    val rNum = rowIdx + 1
                    val isHeader = rowIdx == 0 && headers.isNotEmpty()
                    append("""<row r="$rNum">""")
                    row.forEachIndexed { colIdx, value ->
                        val ref = "${columnIndexToLetter(colIdx)}$rNum"
                        val trimmed = value.trim()
                        val numericVal = if (!isHeader) trimmed.toDoubleOrNull() else null
                        if (numericVal != null && numericVal.isFinite() && !trimmed.startsWith("0") || trimmed == "0") {
                            append("""<c r="$ref"><v>$trimmed</v></c>""")
                        } else {
                            val styleAttr = if (isHeader) """ s="1"""" else ""
                            append("""<c r="$ref" t="inlineStr"$styleAttr><is><t xml:space="preserve">${escapeXml(value)}</t></is></c>""")
                        }
                    }
                    append("</row>")
                }
                append("</sheetData></worksheet>")
            }.toString()

            putEntry("xl/worksheets/sheet1.xml", sheetXml)
        }
        return baos.toByteArray()
    }

    /**
     * Parses rows from either an OOXML `.xlsx` stream or a plain `.csv` stream.
     */
    fun parseSpreadsheetBytes(bytes: ByteArray, fileName: String = ""): List<List<String>> {
        val isZip = bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        return if (isZip || fileName.endsWith(".xlsx", ignoreCase = true)) {
            parseXlsxBytes(bytes)
        } else {
            parseCsvText(String(bytes, Charsets.UTF_8))
        }
    }

    fun parseXlsxBytes(bytes: ByteArray): List<List<String>> {
        val sharedStrings = mutableListOf<String>()
        var sheetXmlBytes: ByteArray? = null

        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                when {
                    entry.name.equals("xl/sharedStrings.xml", ignoreCase = true) -> {
                        sharedStrings.addAll(parseSharedStrings(readAllBytes(zis)))
                    }
                    entry.name.equals("xl/worksheets/sheet1.xml", ignoreCase = true) ||
                        (sheetXmlBytes == null && entry.name.startsWith("xl/worksheets/sheet", ignoreCase = true) && entry.name.endsWith(".xml")) -> {
                        sheetXmlBytes = readAllBytes(zis)
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val targetSheet = sheetXmlBytes ?: return emptyList()
        return parseWorksheetXml(targetSheet, sharedStrings)
    }

    private fun readAllBytes(stream: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val read = stream.read(buf)
            if (read < 0) break
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun parseSharedStrings(xmlBytes: ByteArray): List<String> {
        val result = mutableListOf<String>()
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

        var inSi = false
        var inText = false
        val sb = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            val tag = parser.name?.substringAfterLast(':')
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (tag == "si") {
                        inSi = true
                        sb.setLength(0)
                    } else if (inSi && tag == "t") {
                        inText = true
                    }
                }
                XmlPullParser.TEXT -> if (inSi && inText) sb.append(parser.text.orEmpty())
                XmlPullParser.END_TAG -> {
                    if (tag == "t") inText = false
                    else if (tag == "si") {
                        result.add(sb.toString())
                        inSi = false
                    }
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun parseWorksheetXml(xmlBytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

        var currentRow: MutableMap<Int, String>? = null
        var currentColIdx = -1
        var currentType = ""
        var inValue = false
        var inInlineText = false
        val cellText = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            val tag = parser.name?.substringAfterLast(':')
            when (event) {
                XmlPullParser.START_TAG -> when (tag) {
                    "row" -> currentRow = sortedMapOf()
                    "c" -> {
                        val ref = parser.getAttributeValue(null, "r").orEmpty()
                        currentColIdx = if (ref.isNotBlank()) columnLetterToIndex(ref) else ((currentRow?.keys?.maxOrNull() ?: -1) + 1)
                        currentType = parser.getAttributeValue(null, "t").orEmpty()
                        cellText.setLength(0)
                    }
                    "v" -> inValue = true
                    "t" -> inInlineText = true
                }
                XmlPullParser.TEXT -> if (inValue || inInlineText) cellText.append(parser.text.orEmpty())
                XmlPullParser.END_TAG -> when (tag) {
                    "v" -> inValue = false
                    "t" -> inInlineText = false
                    "c" -> {
                        val raw = cellText.toString().trim()
                        val resolved = when (currentType) {
                            "s" -> raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                            "b" -> if (raw == "1") "TRUE" else "FALSE"
                            else -> raw
                        }
                        if (currentColIdx >= 0) {
                            currentRow?.put(currentColIdx, resolved)
                        }
                    }
                    "row" -> {
                        currentRow?.let { map ->
                            if (map.isNotEmpty()) {
                                val maxCol = map.keys.maxOrNull() ?: 0
                                val list = MutableList(maxCol + 1) { idx -> map[idx].orEmpty() }
                                if (list.any { it.isNotBlank() }) rows.add(list)
                            }
                        }
                        currentRow = null
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    fun parseCsvText(csv: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        csv.lineSequence().forEach { line ->
            val trimmed = line.trimEnd('\r')
            if (trimmed.isBlank()) return@forEach
            val fields = mutableListOf<String>()
            val current = StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < trimmed.length) {
                val ch = trimmed[i]
                when {
                    ch == '"' -> {
                        if (inQuotes && i + 1 < trimmed.length && trimmed[i + 1] == '"') {
                            current.append('"')
                            i++
                        } else {
                            inQuotes = !inQuotes
                        }
                    }
                    ch == ',' && !inQuotes -> {
                        fields.add(current.toString().trim())
                        current.setLength(0)
                    }
                    else -> current.append(ch)
                }
                i++
            }
            fields.add(current.toString().trim())
            if (fields.any { it.isNotBlank() }) rows.add(fields)
        }
        return rows
    }

    fun exportAndSaveXlsx(
        context: Context,
        fileNameBase: String,
        sheetName: String,
        headers: List<String>,
        rows: List<List<String>>
    ): Result<ExcelExportResult> = runCatching {
        val cleanBase = fileNameBase.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(50).ifBlank { "Report" }
        val fileName = "${cleanBase}_${System.currentTimeMillis() % 100000}.xlsx"
        val xlsxBytes = buildXlsxBytes(sheetName, headers, rows)

        val reportsCacheDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val cacheFile = File(reportsCacheDir, fileName)
        FileOutputStream(cacheFile).use { it.write(xlsxBytes) }

        var savedLabel = "Saved in App Reports Cache"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val mime = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Vaidyaratnam")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val downloadUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (downloadUri != null) {
                resolver.openOutputStream(downloadUri)?.use { it.write(xlsxBytes) }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(downloadUri, values, null, null)
                savedLabel = "Saved to Downloads/Vaidyaratnam/$fileName"
            }
        } else {
            val filesReportsDir = File(context.filesDir, "reports").apply { mkdirs() }
            cacheFile.copyTo(File(filesReportsDir, fileName), overwrite = true)
            savedLabel = "Saved as $fileName"
        }

        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            cacheFile
        )
        ExcelExportResult(fileName, shareUri, savedLabel)
    }

    fun openOrShareXlsx(context: Context, uri: Uri, shareOnly: Boolean = true) {
        val mime = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        val intent = if (shareOnly) {
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val chooser = Intent.createChooser(intent, if (shareOnly) "Share Excel Report" else "Open Excel Report")
        context.startActivity(chooser)
    }
}
