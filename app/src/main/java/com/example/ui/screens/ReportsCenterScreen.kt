package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DailyReport
import com.example.data.model.DoctorVisit
import com.example.data.model.MrFilterOption
import com.example.data.model.PobOrder
import com.example.data.model.PrimaryOrder
import com.example.data.model.ProductMovementAnalysis
import com.example.data.model.StockistProductStock
import com.example.data.model.TourProgramme
import com.example.util.EnterpriseReportType
import com.example.util.ExcelIoHelper
import com.example.util.PdfReportGenerator
import com.example.util.TabularPdfExporter
import com.example.util.TabularReportData

@Composable
fun ReportsCenterScreen(
    generatedByName: String,
    scopeFilter: MrFilterOption,
    monthKey: String,
    dailyReports: List<DailyReport>,
    pobOrders: List<PobOrder>,
    primaryOrders: List<PrimaryOrder>,
    stockistStocks: List<StockistProductStock>,
    movementAnalysis: List<ProductMovementAnalysis>,
    doctorVisits: List<DoctorVisit>,
    tourProgrammes: List<TourProgramme>,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current

    fun buildReport(type: EnterpriseReportType): TabularReportData {
        val monthReports = dailyReports.filter { it.monthKey == monthKey }
        val monthPobs = pobOrders.filter { it.monthKey == monthKey && !it.isCancelled() }
        val monthPrimary = primaryOrders.filter { it.month == monthKey && !it.isCancelled }
        val monthStock = stockistStocks.filter { it.month == monthKey }
        val monthVisits = doctorVisits.filter { it.visitDate.startsWith(monthKey) }

        return when (type) {
            EnterpriseReportType.MR_WISE_SALES -> TabularReportData(
                type = type,
                subtitle = "MR Performance",
                scopeLabel = scopeFilter.label,
                monthKey = monthKey,
                summaryLine = "Total Sec. Sales: Rs ${monthReports.sumOf { it.secondarySales }.toLong()} | Total POB: Rs ${monthPobs.sumOf { it.totalNetAmount }.toLong()}",
                headers = listOf("MR Name", "Reports", "Dr Calls", "Ret Calls", "POB Net (Rs)", "Sec. Sales (Rs)"),
                rows = monthReports.groupBy { it.mrName }.map { (mr, list) ->
                    listOf(
                        mr,
                        list.size.toString(),
                        list.sumOf { it.doctorCalls }.toString(),
                        list.sumOf { it.retailCalls }.toString(),
                        monthPobs.filter { it.mrName == mr }.sumOf { it.totalNetAmount }.toLong().toString(),
                        list.sumOf { it.secondarySales }.toLong().toString()
                    )
                }
            )
            EnterpriseReportType.STOCKIST_WISE_SALES -> TabularReportData(
                type = type,
                subtitle = "Stockist Sales",
                scopeLabel = scopeFilter.label,
                monthKey = monthKey,
                summaryLine = "Stockists Active: ${monthStock.map { it.stockistId }.distinct().size}",
                headers = listOf("Stockist", "MR", "Opening (Rs)", "Primary Pur (Rs)", "Sec Sales (Rs)", "Closing (Rs)"),
                rows = monthStock.groupBy { it.stockistName.ifBlank { it.stockistId } }.map { (st, list) ->
                    val o = list.sumOf { it.openingValue }
                    val p = list.sumOf { it.primaryPurchaseValue }
                    val s = list.sumOf { it.secondarySalesValue }
                    listOf(st, list.first().mrName, o.toLong().toString(), p.toLong().toString(), s.toLong().toString(), (o + p - s).toLong().toString())
                }
            )
            EnterpriseReportType.PRODUCT_WISE_SALES -> TabularReportData(
                type = type,
                subtitle = "Product Sales",
                scopeLabel = scopeFilter.label,
                monthKey = monthKey,
                summaryLine = "Products Analyzed: ${movementAnalysis.size}",
                headers = listOf("Code", "Product", "Pack Size", "MR", "Qty Sold", "Value (Rs)"),
                rows = movementAnalysis.filter { it.totalSoldQty > 0L }.map {
                    listOf(it.productCode, it.productName, it.packSizeLabel, it.mrName, it.totalSoldQty.toString(), it.totalSoldValue.toLong().toString())
                }
            )
            EnterpriseReportType.MOVING_PRODUCTS -> TabularReportData(
                type = type,
                subtitle = "Frequently Sold",
                scopeLabel = scopeFilter.label,
                monthKey = monthKey,
                summaryLine = "Moving SKUs: ${movementAnalysis.count { it.isMoving }}",
                headers = listOf("Code", "Product", "Pack Size", "MR", "Qty Sold", "Last Sale Date"),
                rows = movementAnalysis.filter { it.isMoving }.map {
                    listOf(it.productCode, it.productName, it.packSizeLabel, it.mrName, it.totalSoldQty.toString(), it.lastSaleDate)
                }
            )
            EnterpriseReportType.NON_MOVING_PRODUCTS -> TabularReportData(
                type = type,
                subtitle = "No Sales > 60 Days",
                scopeLabel = scopeFilter.label,
                monthKey = monthKey,
                summaryLine = "Non-Moving SKUs: ${movementAnalysis.count { !it.isMoving }}",
                headers = listOf("Code", "Product", "Pack Size", "MR", "Last Sale", "Days No Sale"),
                rows = movementAnalysis.filter { !it.isMoving }.map {
                    listOf(it.productCode, it.productName, it.packSizeLabel, it.mrName, it.lastSaleDate.ifBlank { "Never" }, if (it.daysSinceLastSale >= 999L) "Never" else it.daysSinceLastSale.toString())
                }
            )
            EnterpriseReportType.DOCTOR_PRODUCT_HISTORY -> {
                val docRows = movementAnalysis.flatMap { m ->
                    m.doctorPurchases.map { dp ->
                        listOf(dp.doctorName, m.mrName, "${m.productName} ${m.packSizeLabel}", dp.purchaseCount.toString(), dp.totalQuantity.toString(), dp.lastPurchaseDate)
                    }
                }
                TabularReportData(
                    type = type,
                    subtitle = "Doctor Purchases",
                    scopeLabel = scopeFilter.label,
                    monthKey = monthKey,
                    summaryLine = "Total doctor-product entries: ${docRows.size}",
                    headers = listOf("Doctor", "MR", "Product & Pack", "Orders", "Qty", "Last Date"),
                    rows = docRows
                )
            }
            EnterpriseReportType.PRIMARY_ORDER -> TabularReportData(
                type = type,
                subtitle = "Stockist Primary Orders",
                scopeLabel = scopeFilter.label,
                monthKey = monthKey,
                summaryLine = "Primary Orders: ${monthPrimary.size} | Total: Rs ${monthPrimary.sumOf { it.totalAmount }.toLong()}",
                headers = listOf("Date", "Stockist", "MR", "Items", "Total Qty", "Amount (Rs)"),
                rows = monthPrimary.map {
                    listOf(it.orderDate, it.stockistName, it.mrName, it.items.size.toString(), it.totalQuantity.toString(), it.totalAmount.toLong().toString())
                }
            )
            EnterpriseReportType.STOCK_STATEMENT,
            EnterpriseReportType.MONTHLY_CLOSING_STOCK -> TabularReportData(
                type = type,
                subtitle = "Closing = Opening + Purchase - Sales",
                scopeLabel = scopeFilter.label,
                monthKey = monthKey,
                summaryLine = "Stock rows: ${monthStock.size}",
                headers = listOf("Stockist", "Product", "Pack", "Open Qty", "Pur Qty", "Sec Qty", "Close Qty", "Close (Rs)"),
                rows = monthStock.map {
                    listOf(
                        it.stockistName,
                        it.productName,
                        it.packSizeLabel,
                        it.openingQty.toString(),
                        it.primaryPurchaseQty.toString(),
                        it.secondarySalesQty.toString(),
                        it.computedClosingQty().toString(),
                        it.computedClosingValue().toLong().toString()
                    )
                }
            )
            EnterpriseReportType.DOCTOR_VISIT -> TabularReportData(
                type = type,
                subtitle = "GPS Verified Visits",
                scopeLabel = scopeFilter.label,
                monthKey = monthKey,
                summaryLine = "Total visits in $monthKey: ${monthVisits.size}",
                headers = listOf("Date", "Time", "Doctor", "Route", "MR", "Status", "Remarks"),
                rows = monthVisits.map {
                    listOf(it.visitDate, it.checkInTime, it.doctorName, it.route, it.mrName, it.verificationStatus, it.remarks.take(28))
                }
            )
            EnterpriseReportType.TOUR_PROGRAMME -> TabularReportData(
                type = type,
                subtitle = "Monthly Tour Plans",
                scopeLabel = scopeFilter.label,
                monthKey = monthKey,
                summaryLine = "Tour Programmes: ${tourProgrammes.size}",
                headers = listOf("Month", "MR", "HQ", "Title", "Planned Visits", "Status"),
                rows = tourProgrammes.map {
                    listOf(it.month, it.mrName, it.hq, it.title, it.totalPlannedVisits.toString(), it.statusEnum.label)
                }
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(
            "Reports Center",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
        Text(
            "11 Exportable Reports (PDF & Excel .xlsx) • Month: $monthKey • ${scopeFilter.label}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(EnterpriseReportType.entries) { reportType ->
                Card(
                    modifier = Modifier.fillMaxWidth().testTag("report_card_${reportType.name}"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            reportType.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val data = buildReport(reportType)
                                    TabularPdfExporter.exportPdf(context, data, generatedByName)
                                        .onSuccess {
                                            onFeedback(it.savedLocationLabel)
                                            PdfReportGenerator.openOrSharePdf(context, it.shareUri, shareOnly = true)
                                        }
                                        .onFailure { onFeedback(it.localizedMessage ?: "PDF export failed") }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                                Text(" PDF")
                            }
                            OutlinedButton(
                                onClick = {
                                    val data = buildReport(reportType)
                                    ExcelIoHelper.exportAndSaveXlsx(context, reportType.fileSlug, reportType.shortTitle, data.headers, data.rows)
                                        .onSuccess {
                                            onFeedback(it.savedLocationLabel)
                                            ExcelIoHelper.openOrShareXlsx(context, it.shareUri, shareOnly = true)
                                        }
                                        .onFailure { onFeedback(it.localizedMessage ?: "Excel export failed") }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.TableChart, contentDescription = null)
                                Text(" Excel")
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
