package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.model.ASM_ADMIN_NAME
import com.example.data.model.DailyReport
import com.example.data.model.DoctorVisit
import com.example.data.model.MrFilterOption
import com.example.data.model.PobOrder
import com.example.viewmodel.DashboardMetrics
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PdfExportResult(
    val fileName: String,
    val shareUri: Uri,
    val savedLocationLabel: String
)

object PdfReportGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f

    private fun formatCurrency(value: Double): String {
        val nf = NumberFormat.getNumberInstance(Locale("en", "IN")).apply {
            maximumFractionDigits = 2
            minimumFractionDigits = 0
        }
        return "Rs. ${nf.format(value)}"
    }

    fun generateAndSaveReport(
        context: Context,
        scopeFilter: MrFilterOption,
        generatedByName: String,
        metrics: DashboardMetrics,
        reports: List<DailyReport>,
        pobOrders: List<PobOrder>,
        visits: List<DoctorVisit>
    ): Result<PdfExportResult> {
        return try {
            val document = PdfDocument()
            val emeraldPaint = Paint().apply {
                color = Color.rgb(27, 67, 50)
                style = Paint.Style.FILL
            }
            val goldPaint = Paint().apply {
                color = Color.rgb(200, 150, 62)
                style = Paint.Style.FILL
            }
            val softBgPaint = Paint().apply {
                color = Color.rgb(241, 236, 225)
                style = Paint.Style.FILL
            }
            val linePaint = Paint().apply {
                color = Color.rgb(210, 204, 192)
                strokeWidth = 1f
            }
            val titlePaint = Paint().apply {
                color = Color.WHITE
                textSize = 18f
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                isAntiAlias = true
            }
            val subtitlePaint = Paint().apply {
                color = Color.rgb(225, 240, 230)
                textSize = 10.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                isAntiAlias = true
            }
            val sectionPaint = Paint().apply {
                color = Color.rgb(27, 67, 50)
                textSize = 13f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                isAntiAlias = true
            }
            val headerCellPaint = Paint().apply {
                color = Color.rgb(27, 67, 50)
                textSize = 9.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                isAntiAlias = true
            }
            val bodyPaint = Paint().apply {
                color = Color.rgb(28, 36, 30)
                textSize = 9.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                isAntiAlias = true
            }
            val boldBodyPaint = Paint().apply {
                color = Color.rgb(28, 36, 30)
                textSize = 10f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                isAntiAlias = true
            }

            var pageNumber = 1
            var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            var canvas: Canvas = page.canvas
            var y = 0f

            fun startNewPage() {
                document.finishPage(page)
                pageNumber++
                page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                canvas = page.canvas
                y = MARGIN
                canvas.drawText(
                    "Vaidyaratnam Oushadhasala Pvt. Ltd. — Sales Report (${metrics.monthKey})  |  Page $pageNumber",
                    MARGIN,
                    y,
                    headerCellPaint
                )
                y += 10f
                canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
                y += 18f
            }

            fun ensureSpace(needed: Float) {
                if (y + needed > PAGE_HEIGHT - MARGIN) {
                    startNewPage()
                }
            }

            // Banner Header
            canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 92f, emeraldPaint)
            canvas.drawRect(0f, 88f, PAGE_WIDTH.toFloat(), 92f, goldPaint)
            canvas.drawText("VAIDYARATNAM OUSHADHASALA PVT. LTD.", MARGIN, 34f, titlePaint)
            canvas.drawText(
                "ASM & MR Secondary Sales, POB (20% Disc.) & CRM Report",
                MARGIN,
                53f,
                subtitlePaint
            )
            val stamp = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date())
            canvas.drawText(
                "Scope: ${scopeFilter.label}   |   Month: ${metrics.monthKey}   |   ASM: $ASM_ADMIN_NAME",
                MARGIN,
                72f,
                subtitlePaint
            )
            y = 112f

            canvas.drawText("Generated By: $generatedByName   •   Date: $stamp", MARGIN, y, bodyPaint)
            y += 18f

            // Executive KPI Summary Box
            canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 72f, softBgPaint)
            canvas.drawText("EXECUTIVE PERFORMANCE SUMMARY (${metrics.monthKey})", MARGIN + 10f, y + 18f, sectionPaint)
            val col1 = MARGIN + 10f
            val col2 = MARGIN + 185f
            val col3 = MARGIN + 355f
            canvas.drawText("Target: ${formatCurrency(metrics.totalSecondaryTarget)}", col1, y + 36f, boldBodyPaint)
            canvas.drawText("Achieved: ${formatCurrency(metrics.totalSecondarySales)}", col2, y + 36f, boldBodyPaint)
            canvas.drawText("Ach %: ${String.format(Locale.US, "%.1f%%", metrics.secondaryAchievementPercent)}", col3, y + 36f, boldBodyPaint)
            canvas.drawText("Pending Target: ${formatCurrency(metrics.pendingSecondaryTarget)}", col1, y + 52f, boldBodyPaint)
            canvas.drawText("Net POB (20% Off): ${formatCurrency(metrics.totalPobAmount)}", col2, y + 52f, bodyPaint)
            canvas.drawText("Calls: ${metrics.totalDoctorCalls} Dr / ${metrics.totalRetailCalls} Ret", col3, y + 52f, bodyPaint)
            y += 90f

            // MR Comparison Summary
            ensureSpace(85f)
            canvas.drawText("MR TARGET, ACHIEVEMENT & PENDING BREAKDOWN", MARGIN, y, sectionPaint)
            y += 10f
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
            y += 16f
            canvas.drawText("MR Name", MARGIN, y, headerCellPaint)
            canvas.drawText("Target", MARGIN + 108f, y, headerCellPaint)
            canvas.drawText("Achieved", MARGIN + 178f, y, headerCellPaint)
            canvas.drawText("Pending", MARGIN + 250f, y, headerCellPaint)
            canvas.drawText("Ach. %", MARGIN + 322f, y, headerCellPaint)
            canvas.drawText("POB Net", MARGIN + 372f, y, headerCellPaint)
            canvas.drawText("Dr/Ret Calls", MARGIN + 448f, y, headerCellPaint)
            y += 8f
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
            y += 14f

            listOf(metrics.dayanandSummary, metrics.sureshSummary).forEach { summary ->
                canvas.drawText(summary.mrStaff.displayName, MARGIN, y, bodyPaint)
                canvas.drawText(formatCurrency(summary.secondaryTarget), MARGIN + 108f, y, bodyPaint)
                canvas.drawText(formatCurrency(summary.secondarySales), MARGIN + 178f, y, bodyPaint)
                canvas.drawText(formatCurrency(summary.pendingSecondaryTarget), MARGIN + 250f, y, bodyPaint)
                canvas.drawText(String.format(Locale.US, "%.1f%%", summary.secondaryAchievementPercent), MARGIN + 322f, y, boldBodyPaint)
                canvas.drawText(formatCurrency(summary.pobTotal), MARGIN + 372f, y, bodyPaint)
                canvas.drawText("${summary.doctorCalls} / ${summary.retailCalls}", MARGIN + 448f, y, bodyPaint)
                y += 18f
            }
            y += 12f

            // Daily Reports Section
            ensureSpace(55f)
            canvas.drawText("DAILY FIELD REPORTS (${reports.size})", MARGIN, y, sectionPaint)
            y += 10f
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
            y += 15f
            canvas.drawText("Date", MARGIN, y, headerCellPaint)
            canvas.drawText("MR", MARGIN + 68f, y, headerCellPaint)
            canvas.drawText("Route", MARGIN + 165f, y, headerCellPaint)
            canvas.drawText("Dr/Ret", MARGIN + 310f, y, headerCellPaint)
            canvas.drawText("POB Net", MARGIN + 365f, y, headerCellPaint)
            canvas.drawText("Sec. Sales", MARGIN + 448f, y, headerCellPaint)
            y += 8f
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
            y += 14f

            if (reports.isEmpty()) {
                canvas.drawText("No daily reports recorded for this filter.", MARGIN, y, bodyPaint)
                y += 18f
            } else {
                reports.sortedByDescending { it.reportDate }.forEach { rep ->
                    ensureSpace(22f)
                    canvas.drawText(rep.reportDate, MARGIN, y, bodyPaint)
                    canvas.drawText(rep.mrName.take(16), MARGIN + 68f, y, bodyPaint)
                    canvas.drawText(rep.route.take(26), MARGIN + 165f, y, bodyPaint)
                    canvas.drawText("${rep.doctorCalls}/${rep.retailCalls}", MARGIN + 310f, y, bodyPaint)
                    canvas.drawText(formatCurrency(rep.pobAmount), MARGIN + 365f, y, bodyPaint)
                    canvas.drawText(formatCurrency(rep.secondarySales), MARGIN + 448f, y, boldBodyPaint)
                    y += 16f
                }
            }
            y += 14f

            // POB Orders Section
            ensureSpace(55f)
            canvas.drawText("PRODUCT-WISE POB ORDERS (20% DISCOUNT APPLIED) (${pobOrders.size})", MARGIN, y, sectionPaint)
            y += 10f
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
            y += 15f
            canvas.drawText("Date", MARGIN, y, headerCellPaint)
            canvas.drawText("Party / Clinic", MARGIN + 68f, y, headerCellPaint)
            canvas.drawText("Items", MARGIN + 225f, y, headerCellPaint)
            canvas.drawText("Gross MRP", MARGIN + 275f, y, headerCellPaint)
            canvas.drawText("20% Disc.", MARGIN + 360f, y, headerCellPaint)
            canvas.drawText("Net Payable", MARGIN + 445f, y, headerCellPaint)
            y += 8f
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
            y += 14f

            if (pobOrders.isEmpty()) {
                canvas.drawText("No POB orders recorded for this filter.", MARGIN, y, bodyPaint)
                y += 18f
            } else {
                pobOrders.sortedByDescending { it.orderDate }.forEach { ord ->
                    ensureSpace(22f)
                    canvas.drawText(ord.orderDate, MARGIN, y, bodyPaint)
                    canvas.drawText(ord.partyName.take(26), MARGIN + 68f, y, bodyPaint)
                    canvas.drawText("${ord.items.size}", MARGIN + 225f, y, bodyPaint)
                    canvas.drawText(formatCurrency(ord.totalGrossAmount), MARGIN + 275f, y, bodyPaint)
                    canvas.drawText(formatCurrency(ord.totalDiscountAmount), MARGIN + 360f, y, bodyPaint)
                    canvas.drawText(formatCurrency(ord.totalNetAmount), MARGIN + 445f, y, boldBodyPaint)
                    y += 16f
                }
            }
            y += 14f

            // Doctor Visits Section
            ensureSpace(55f)
            canvas.drawText("RECENT DOCTOR VISITS (${visits.size})", MARGIN, y, sectionPaint)
            y += 10f
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
            y += 15f
            canvas.drawText("Date", MARGIN, y, headerCellPaint)
            canvas.drawText("Doctor", MARGIN + 68f, y, headerCellPaint)
            canvas.drawText("MR", MARGIN + 195f, y, headerCellPaint)
            canvas.drawText("Remarks / Products", MARGIN + 295f, y, headerCellPaint)
            y += 8f
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
            y += 14f

            if (visits.isEmpty()) {
                canvas.drawText("No doctor visits recorded for this filter.", MARGIN, y, bodyPaint)
            } else {
                visits.sortedByDescending { it.visitDate }.take(30).forEach { vis ->
                    ensureSpace(22f)
                    canvas.drawText(vis.visitDate, MARGIN, y, bodyPaint)
                    canvas.drawText(vis.doctorName.take(22), MARGIN + 68f, y, bodyPaint)
                    canvas.drawText(vis.mrName.take(16), MARGIN + 195f, y, bodyPaint)
                    canvas.drawText(vis.remarks.take(40), MARGIN + 295f, y, bodyPaint)
                    y += 16f
                }
            }

            document.finishPage(page)

            val fileName = "Vaidyaratnam_Sales_${metrics.monthKey}_${System.currentTimeMillis() % 10000}.pdf"
            val reportsCacheDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val cacheFile = File(reportsCacheDir, fileName)
            FileOutputStream(cacheFile).use { out ->
                document.writeTo(out)
            }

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
            Result.success(PdfExportResult(fileName, shareUri, savedLabel))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun openOrSharePdf(context: Context, uri: Uri, shareOnly: Boolean = false) {
        val intent = if (shareOnly) {
            Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val chooser = Intent.createChooser(intent, if (shareOnly) "Share PDF Report" else "Open PDF Report")
        context.startActivity(chooser)
    }
}
