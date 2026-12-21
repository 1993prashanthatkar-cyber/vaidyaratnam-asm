package com.example.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.model.ASM_ADMIN_NAME
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class EnterpriseReportType(
    val title: String,
    val shortTitle: String,
    val fileSlug: String
) {
    MR_WISE_SALES("MR-wise Sales Report", "MR Sales", "MR_Sales"),
    STOCKIST_WISE_SALES("Stockist-wise Sales Report", "Stockist Sales", "Stockist_Sales"),
    PRODUCT_WISE_SALES("Product-wise Sales Report", "Product Sales", "Product_Sales"),
    MOVING_PRODUCTS("Moving Products Report", "Moving Products", "Moving_Products"),
    NON_MOVING_PRODUCTS("Non-Moving Products Report (>60 Days)", "Non-Moving", "Non_Moving_Products"),
    DOCTOR_PRODUCT_HISTORY("Doctor-wise Product History", "Dr Product History", "Doctor_Product_History"),
    PRIMARY_ORDER("Primary Order Report", "Primary Orders", "Primary_Orders"),
    STOCK_STATEMENT("Stock Statement Report", "Stock Statement", "Stock_Statement"),
    MONTHLY_CLOSING_STOCK("Monthly Closing Stock Report", "Closing Stock", "Monthly_Closing_Stock"),
    DOCTOR_VISIT("Doctor Visit Report", "Doctor Visits", "Doctor_Visits"),
    TOUR_PROGRAMME("Tour Programme Report", "Tour Programme", "Tour_Programme")
}

data class TabularReportData(
    val type: EnterpriseReportType,
    val subtitle: String,
    val scopeLabel: String,
    val monthKey: String,
    val summaryLine: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val columnWeights: List<Float> = emptyList()
)

object TabularPdfExporter {
    private const val PAGE_WIDTH = 842 // Landscape A4 for crisp multi-column tables
    private const val PAGE_HEIGHT = 595
    private const val MARGIN = 32f

    fun exportPdf(
        context: Context,
        report: TabularReportData,
        generatedByName: String
    ): Result<PdfExportResult> = runCatching {
        val document = PdfDocument()
        val emeraldPaint = Paint().apply {
            color = Color.rgb(27, 67, 50)
            style = Paint.Style.FILL
        }
        val goldPaint = Paint().apply {
            color = Color.rgb(200, 150, 62)
            style = Paint.Style.FILL
        }
        val headerRowPaint = Paint().apply {
            color = Color.rgb(235, 244, 238)
            style = Paint.Style.FILL
        }
        val zebraPaint = Paint().apply {
            color = Color.rgb(249, 247, 242)
            style = Paint.Style.FILL
        }
        val linePaint = Paint().apply {
            color = Color.rgb(212, 206, 194)
            strokeWidth = 0.8f
        }
        val titlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 16f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.rgb(225, 240, 230)
            textSize = 9.5f
            isAntiAlias = true
        }
        val summaryPaint = Paint().apply {
            color = Color.rgb(27, 67, 50)
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val headerTextPaint = Paint().apply {
            color = Color.rgb(27, 67, 50)
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val cellPaint = Paint().apply {
            color = Color.rgb(30, 38, 32)
            textSize = 8.2f
            isAntiAlias = true
        }

        val colCount = report.headers.size.coerceAtLeast(1)
        val tableWidth = PAGE_WIDTH - MARGIN * 2f
        val weights = if (report.columnWeights.size == colCount) {
            val total = report.columnWeights.sum().coerceAtLeast(1f)
            report.columnWeights.map { it / total }
        } else {
            List(colCount) { 1f / colCount }
        }
        val colOffsets = FloatArray(colCount)
        val colWidths = FloatArray(colCount)
        var acc = MARGIN
        for (i in 0 until colCount) {
            colOffsets[i] = acc
            colWidths[i] = tableWidth * weights[i]
            acc += colWidths[i]
        }

        val stamp = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date())
        var pageNumber = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
        var canvas: Canvas = page.canvas
        var y = 0f

        fun drawBanner(isFirst: Boolean) {
            if (isFirst) {
                canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 72f, emeraldPaint)
                canvas.drawRect(0f, 68f, PAGE_WIDTH.toFloat(), 72f, goldPaint)
                canvas.drawText("VAIDYARATNAM — ${report.type.title.uppercase(Locale.US)}", MARGIN, 30f, titlePaint)
                canvas.drawText(
                    "Scope: ${report.scopeLabel}   |   Month: ${report.monthKey}   |   ASM: $ASM_ADMIN_NAME   |   By: $generatedByName   |   $stamp",
                    MARGIN,
                    50f,
                    subtitlePaint
                )
                y = 90f
                if (report.summaryLine.isNotBlank()) {
                    canvas.drawText(report.summaryLine, MARGIN, y, summaryPaint)
                    y += 18f
                }
            } else {
                canvas.drawText(
                    "Vaidyaratnam — ${report.type.title} (${report.monthKey})  |  Page $pageNumber",
                    MARGIN,
                    MARGIN - 6f,
                    headerTextPaint
                )
                y = MARGIN + 8f
            }
        }

        fun drawTableHeader() {
            canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 20f, headerRowPaint)
            report.headers.forEachIndexed { idx, h ->
                val maxChars = (colWidths[idx] / 4.8f).toInt().coerceAtLeast(6)
                canvas.drawText(h.take(maxChars), colOffsets[idx] + 4f, y + 13f, headerTextPaint)
            }
            y += 20f
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
        }

        drawBanner(isFirst = true)
        drawTableHeader()

        if (report.rows.isEmpty()) {
            canvas.drawText("No records found for the selected filters.", MARGIN + 6f, y + 22f, cellPaint)
        } else {
            report.rows.forEachIndexed { rIdx, row ->
                if (y + 20f > PAGE_HEIGHT - MARGIN) {
                    document.finishPage(page)
                    pageNumber++
                    page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                    canvas = page.canvas
                    drawBanner(isFirst = false)
                    drawTableHeader()
                }
                if (rIdx % 2 == 1) {
                    canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 18f, zebraPaint)
                }
                for (cIdx in 0 until colCount) {
                    val raw = row.getOrElse(cIdx) { "" }
                    val maxChars = (colWidths[cIdx] / 4.6f).toInt().coerceAtLeast(5)
                    canvas.drawText(raw.take(maxChars), colOffsets[cIdx] + 4f, y + 12.5f, cellPaint)
                }
                y += 18f
                canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
            }
        }

        document.finishPage(page)

        val fileName = "Vaidyaratnam_${report.type.fileSlug}_${report.monthKey}_${System.currentTimeMillis() % 100000}.pdf"
        val reportsCacheDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val cacheFile = File(reportsCacheDir, fileName)
        FileOutputStream(cacheFile).use { out -> document.writeTo(out) }

        var savedLabel = "Saved in App Reports Cache"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Vaidyaratnam")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val downloadUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (downloadUri != null) {
                resolver.openOutputStream(downloadUri)?.use { out ->
                    cacheFile.inputStream().use { input -> input.copyTo(out) }
                }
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

        document.close()
        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            cacheFile
        )
        PdfExportResult(fileName, shareUri, savedLabel)
    }
}
