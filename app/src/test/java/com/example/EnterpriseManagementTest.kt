package com.example

import com.example.data.model.DailyReport
import com.example.data.model.DailySaleProductLine
import com.example.data.model.Doctor
import com.example.data.model.MrStaff
import com.example.data.model.ProductPackVariant
import com.example.data.model.StockistProductStock
import com.example.data.model.VaidyaratnamProductVariants
import com.example.data.model.financialYearForMonth
import com.example.data.model.normalizeIdentifierKey
import com.example.data.model.previousMonthKey
import com.example.data.model.productPackCompositeKey
import com.example.util.CapturedGpsFix
import com.example.util.ExcelIoHelper
import com.example.util.GeofenceCheckResult
import com.example.util.GpsLocationHelper
import com.example.util.ProductMovementAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EnterpriseManagementTest {

    @Test
    fun financialYear_and_previousMonthKey_computeCorrectly() {
        assertEquals("2025-26", financialYearForMonth("2025-04"))
        assertEquals("2025-26", financialYearForMonth("2026-03"))
        assertEquals("2026-27", financialYearForMonth("2026-04"))
        assertEquals("2025-12", previousMonthKey("2026-01"))
        assertEquals("2026-03", previousMonthKey("2026-04"))
    }

    @Test
    fun packSizes_swasamitramVariants_neverCollideAsDuplicates() {
        val swas = VaidyaratnamProductVariants.defaults.filter {
            it.productName.contains("Swasamitram", ignoreCase = true)
        }
        assertTrue("Expected at least 3 Swasamitram pack sizes", swas.size >= 3)
        val keys = swas.map { productPackCompositeKey(it.productId, it.packSizeId) }.toSet()
        assertEquals(swas.size, keys.size)
        val labels = swas.map { it.packSizeLabel }.toSet()
        assertTrue(labels.contains("200 ml"))
        assertTrue(labels.contains("450 ml"))
        assertTrue(labels.contains("5000 ml"))
        assertNotEquals(
            productPackCompositeKey("SWASAMITRAM", "200ML"),
            productPackCompositeKey("SWASAMITRAM", "450ML")
        )
    }

    @Test
    fun stockistDuplicateNormalization_handlesCaseAndPunctuation() {
        assertEquals(
            normalizeIdentifierKey("Dhanwantari Medicals."),
            normalizeIdentifierKey("  dhanwantari   medicals ")
        )
    }

    @Test
    fun stockistStockFormula_closingEqualsOpeningPlusPurchaseMinusSales() {
        val closingVal = StockistProductStock.calculateClosing(
            opening = 100.0,
            primaryPurchase = 100.0,
            secondarySales = 75.0
        )
        val closingQty = StockistProductStock.calculateClosingQty(
            openingQty = 10L,
            primaryPurchaseQty = 10L,
            secondarySalesQty = 7L
        )
        val stock = StockistProductStock(
            id = "s1",
            mrId = "mr_dayanand",
            mrName = "Dayanand Hatkar",
            stockistId = "stk_1",
            stockistName = "Dhanwantari Agency",
            productId = "SWASAMITRAM",
            productCode = "VAID-001",
            productName = "Swasamitram",
            packSizeId = "200ML",
            packSizeLabel = "200 ml",
            month = "2026-11",
            openingQty = 10L,
            openingValue = 100.0,
            primaryPurchaseQty = 10L,
            primaryPurchaseValue = 100.0,
            secondarySalesQty = 7L,
            secondarySalesValue = 75.0,
            closingQty = closingQty,
            closingValue = closingVal,
            lastSaleDate = "2026-11-18"
        )
        assertEquals(13L, stock.computedClosingQty())
        assertEquals(125.0, stock.computedClosingValue(), 0.01)
    }

    @Test
    fun productMovement_usesActualSalesRecords_notStockAlone() {
        val variantMoving = ProductPackVariant(
            id = "v1", productId = "SWAS", productCode = "V1",
            productName = "Swasamitram", packSizeId = "200ML", packSizeLabel = "200 ml", mrp = 150.0, ptr = 120.0
        )
        val variantNonMoving = ProductPackVariant(
            id = "v2", productId = "DASH", productCode = "V2",
            productName = "Dashamoolarishtam", packSizeId = "450ML", packSizeLabel = "450 ml", mrp = 200.0, ptr = 160.0
        )
        val report = DailyReport(
            id = "r1",
            mrId = "mr_dayanand",
            mrName = "Dayanand Hatkar",
            reportDate = "2026-11-10",
            monthKey = "2026-11",
            productSales = listOf(
                DailySaleProductLine(
                    productId = "SWAS", productCode = "V1", productName = "Swasamitram",
                    packSizeId = "200ML", packSizeLabel = "200 ml",
                    quantity = 5L, amount = 600.0, doctorId = "d1", doctorName = "Dr. Kulkarni"
                )
            )
        )
        val staleStock = listOf(
            StockistProductStock(
                id = "st1", mrId = "mr_dayanand", mrName = "Dayanand Hatkar",
                stockistId = "stk1", stockistName = "Agency A",
                productId = "DASH", productCode = "V2", productName = "Dashamoolarishtam",
                packSizeId = "450ML", packSizeLabel = "450 ml", month = "2026-11",
                openingQty = 50L, openingValue = 8000.0,
                primaryPurchaseQty = 0L, primaryPurchaseValue = 0.0,
                secondarySalesQty = 0L, secondarySalesValue = 0.0,
                lastSaleDate = "2026-08-01"
            )
        )
        val analysis = ProductMovementAnalyzer.analyzeProductMovement(
            catalogVariants = listOf(variantMoving, variantNonMoving),
            pobOrders = emptyList(),
            dailyReports = listOf(report),
            stockistStocks = staleStock,
            doctors = listOf(Doctor(id = "d1", mrId = "mr_dayanand", doctorName = "Dr. Kulkarni")),
            mrFilter = MrStaff.DAYANAND,
            nonMovingThresholdDays = 60L,
            referenceDate = "2026-12-19"
        )
        val moving = analysis.first { it.productId == "SWAS" }
        val nonMoving = analysis.first { it.productId == "DASH" }
        assertTrue(moving.isMoving)
        assertEquals(5L, moving.totalSoldQty)
        assertEquals(1, moving.doctorPurchases.size)
        assertEquals("Dr. Kulkarni", moving.doctorPurchases.first().doctorName)
        assertFalse(nonMoving.isMoving)
        assertTrue(nonMoving.daysSinceLastSale > 60L)
    }

    @Test
    fun doctorVisitReminders_flagsOverdueAndExcludesPendingDoctors() {
        val docs = listOf(
            Doctor(id = "d1", mrId = "mr_dayanand", mrName = "Dayanand Hatkar", doctorName = "Dr. Recent", lastVisitDate = "2026-12-15", approvalStatus = "APPROVED"),
            Doctor(id = "d2", mrId = "mr_dayanand", mrName = "Dayanand Hatkar", doctorName = "Dr. Overdue", lastVisitDate = "2026-11-01", approvalStatus = "APPROVED"),
            Doctor(id = "d3", mrId = "mr_suresh", mrName = "Suresh Ghorpade", doctorName = "Dr. Pending", lastVisitDate = "", approvalStatus = "PENDING_APPROVAL")
        )
        val reminders = ProductMovementAnalyzer.computeDoctorVisitReminders(
            doctors = docs,
            reminderThresholdDays = 14L,
            mrFilter = null,
            referenceDate = "2026-12-19"
        )
        assertEquals(1, reminders.size)
        assertEquals("Dr. Overdue", reminders.first().doctorName)
        assertTrue(reminders.first().daysSinceVisit >= 40L)
    }

    @Test
    fun gpsGeofence_evaluatesVerifiedOutsidePoorAccuracyAndMissing() {
        val clinicLat = 18.5074
        val clinicLng = 73.8077
        val verified = GpsLocationHelper.evaluateGeofence(
            fix = CapturedGpsFix(clinicLat + 0.0002, clinicLng, 15.0, "gps", 0L),
            doctorLat = clinicLat,
            doctorLng = clinicLng,
            geofenceRadiusMeters = 250.0
        )
        assertTrue(verified is GeofenceCheckResult.Verified)

        val outside = GpsLocationHelper.evaluateGeofence(
            fix = CapturedGpsFix(clinicLat + 0.01, clinicLng, 15.0, "gps", 0L),
            doctorLat = clinicLat,
            doctorLng = clinicLng,
            geofenceRadiusMeters = 250.0
        )
        assertTrue(outside is GeofenceCheckResult.OutsideGeofence)

        val poor = GpsLocationHelper.evaluateGeofence(
            fix = CapturedGpsFix(clinicLat, clinicLng, 180.0, "gps", 0L),
            doctorLat = clinicLat,
            doctorLng = clinicLng,
            geofenceRadiusMeters = 250.0
        )
        assertTrue(poor is GeofenceCheckResult.PoorAccuracy)

        val missing = GpsLocationHelper.evaluateGeofence(
            fix = CapturedGpsFix(clinicLat, clinicLng, 10.0, "gps", 0L),
            doctorLat = 0.0,
            doctorLng = 0.0,
            geofenceRadiusMeters = 250.0
        )
        assertTrue(missing is GeofenceCheckResult.DoctorLocationMissing)
    }

    @Test
    fun excelIoHelper_xlsxAndCsvRoundTrip() {
        val headers = listOf("Code", "Product", "Pack", "Qty")
        val rows = listOf(
            listOf("V1", "Swasamitram", "200 ml", "10"),
            listOf("V2", "Swasamitram", "450 ml", "5")
        )
        val xlsxBytes = ExcelIoHelper.buildXlsxBytes("Stock", headers, rows)
        val parsedXlsx = ExcelIoHelper.parseSpreadsheetBytes(xlsxBytes, "test.xlsx")
        assertEquals(3, parsedXlsx.size)
        assertEquals("Swasamitram", parsedXlsx[1][1])
        assertEquals("450 ml", parsedXlsx[2][2])

        val csvBytes = "Code,Product,Pack,Qty\nV1,\"Swasamitram, Special\",200 ml,12".toByteArray()
        val parsedCsv = ExcelIoHelper.parseSpreadsheetBytes(csvBytes, "test.csv")
        assertEquals(2, parsedCsv.size)
        assertEquals("Swasamitram, Special", parsedCsv[1][1])
        assertEquals("12", parsedCsv[1][3])
    }

    @Test
    fun mrWiseStockistRollup_isolatesRecordsAndComputesClosingPerMr() {
        val stockists = listOf(
            com.example.data.model.Stockist(id = "st_d1", mrId = "mr_dayanand", mrName = "Dayanand Hatkar", stockistName = "Dhanwantari"),
            com.example.data.model.Stockist(id = "st_s1", mrId = "mr_suresh", mrName = "Suresh Ghorpade", stockistName = "Charaka Depot")
        )
        val stockEntries = listOf(
            StockistProductStock(
                id = "e1", mrId = "mr_dayanand", stockistId = "st_d1", month = "2026-12",
                openingQty = 10, openingValue = 100.0,
                primaryPurchaseQty = 10, primaryPurchaseValue = 100.0,
                secondarySalesQty = 5, secondarySalesValue = 75.0
            ),
            StockistProductStock(
                id = "e2", mrId = "mr_suresh", stockistId = "st_s1", month = "2026-12",
                openingQty = 20, openingValue = 500.0,
                primaryPurchaseQty = 0, primaryPurchaseValue = 0.0,
                secondarySalesQty = 5, secondarySalesValue = 100.0
            )
        )
        val primaryOrders = listOf(
            com.example.data.model.PrimaryOrder(id = "p1", mrId = "mr_dayanand", stockistId = "st_d1", month = "2026-12", totalAmount = 100.0)
        )
        val statements = listOf(
            com.example.data.model.ScannedStockStatement(id = "s1", mrId = "mr_suresh", monthKey = "2026-12", stockistName = "Charaka Depot")
        )

        val dayanand = com.example.ui.screens.computeMrStockistRollup(
            MrStaff.DAYANAND, "2026-12", stockists, stockEntries, primaryOrders, statements
        )
        val suresh = com.example.ui.screens.computeMrStockistRollup(
            MrStaff.SURESH, "2026-12", stockists, stockEntries, primaryOrders, statements
        )

        assertEquals(1, dayanand.stockistCount)
        assertEquals(1, dayanand.purchaseOrderCount)
        assertEquals(0, dayanand.statementCount)
        assertEquals(125.0, dayanand.closingValue, 0.01)

        assertEquals(1, suresh.stockistCount)
        assertEquals(0, suresh.purchaseOrderCount)
        assertEquals(1, suresh.statementCount)
        assertEquals(400.0, suresh.closingValue, 0.01)
    }
}
