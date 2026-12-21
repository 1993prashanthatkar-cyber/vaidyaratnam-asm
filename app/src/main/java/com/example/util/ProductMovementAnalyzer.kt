package com.example.util

import com.example.data.model.DailyReport
import com.example.data.model.Doctor
import com.example.data.model.DoctorProductPurchaseSummary
import com.example.data.model.DoctorVisitReminder
import com.example.data.model.MrStaff
import com.example.data.model.PobOrder
import com.example.data.model.ProductMovementAnalysis
import com.example.data.model.ProductPackVariant
import com.example.data.model.StockistProductStock
import com.example.data.model.normalizeIdentifierKey
import com.example.data.model.productPackCompositeKey
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Computes Moving / Non-Moving product analysis strictly from ACTUAL sales records
 * (confirmed POB orders + DailyReport productSales + StockistProductStock secondary sales > 0),
 * never from stock presence alone. Also computes Doctor Visit Reminders and monthly carry-forward.
 */
object ProductMovementAnalyzer {

    private fun parseIsoDateMillis(dateStr: String): Long? {
        val clean = dateStr.trim()
        if (!clean.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) return null
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(clean)?.time
        }.getOrNull()
    }

    fun daysBetween(olderIsoDate: String, referenceIsoDate: String): Long {
        val older = parseIsoDateMillis(olderIsoDate) ?: return -1L
        val ref = parseIsoDateMillis(referenceIsoDate) ?: return -1L
        val diff = ref - older
        return TimeUnit.MILLISECONDS.toDays(diff).coerceAtLeast(0L)
    }

    fun todayIsoDate(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private data class MutableProductStats(
        val productId: String,
        val packSizeId: String,
        val productCode: String,
        val productName: String,
        val packSizeLabel: String,
        val mrId: String,
        val mrName: String,
        var totalQty: Long = 0L,
        var totalValue: Double = 0.0,
        var eventCount: Int = 0,
        var lastSaleDate: String = "",
        val doctorMap: MutableMap<String, MutableDoctorPurchase> = linkedMapOf()
    )

    private data class MutableDoctorPurchase(
        val doctorId: String,
        val doctorName: String,
        val mrId: String,
        val mrName: String,
        var purchaseCount: Int = 0,
        var totalQty: Long = 0L,
        var totalValue: Double = 0.0,
        var lastDate: String = ""
    )

    /**
     * Analyzes every ProductPackVariant per MR (or for a single MR).
     * Products with NO actual sales in the last [nonMovingThresholdDays] days are marked Non-Moving.
     */
    fun analyzeProductMovement(
        catalogVariants: List<ProductPackVariant>,
        pobOrders: List<PobOrder>,
        dailyReports: List<DailyReport>,
        stockistStocks: List<StockistProductStock>,
        doctors: List<Doctor>,
        mrFilter: MrStaff?,
        nonMovingThresholdDays: Long = 60L,
        referenceDate: String = todayIsoDate()
    ): List<ProductMovementAnalysis> {
        val targetMrs = if (mrFilter != null) listOf(mrFilter) else MrStaff.entries
        val doctorsById = doctors.associateBy { it.id }
        val doctorsByName = doctors.associateBy { normalizeIdentifierKey(it.doctorName) }

        val statsMap = linkedMapOf<String, MutableProductStats>()

        fun keyFor(mrId: String, productId: String, packSizeId: String): String =
            "${mrId}__${productPackCompositeKey(productId, packSizeId)}"

        fun ensureEntry(
            mr: MrStaff,
            productId: String,
            packSizeId: String,
            productCode: String,
            productName: String,
            packSizeLabel: String
        ): MutableProductStats {
            val k = keyFor(mr.id, productId, packSizeId)
            return statsMap.getOrPut(k) {
                MutableProductStats(
                    productId = productId,
                    packSizeId = packSizeId,
                    productCode = productCode,
                    productName = productName,
                    packSizeLabel = packSizeLabel,
                    mrId = mr.id,
                    mrName = mr.displayName
                )
            }
        }

        // Seed all catalog pack-size variants so Non-Moving variants with zero sales appear clearly
        for (mr in targetMrs) {
            for (variant in catalogVariants) {
                ensureEntry(
                    mr = mr,
                    productId = variant.productId.ifBlank { normalizeIdentifierKey(variant.productCode.ifBlank { variant.productName }) },
                    packSizeId = variant.packSizeId.ifBlank { normalizeIdentifierKey(variant.packSizeLabel).ifBlank { "std" } },
                    productCode = variant.productCode,
                    productName = variant.productName,
                    packSizeLabel = variant.packSizeLabel
                )
            }
        }

        fun resolveVariantIds(code: String, name: String, explicitProductId: String, explicitPackId: String, explicitPackLabel: String): Pair<String, String> {
            if (explicitProductId.isNotBlank() && explicitPackId.isNotBlank()) {
                return explicitProductId to explicitPackId
            }
            val matched = catalogVariants.firstOrNull {
                (code.isNotBlank() && it.productCode.equals(code, ignoreCase = true)) ||
                    (it.displayTitle.equals(name, ignoreCase = true))
            } ?: catalogVariants.firstOrNull {
                it.productName.equals(name, ignoreCase = true) &&
                    (explicitPackLabel.isBlank() || it.packSizeLabel.equals(explicitPackLabel, ignoreCase = true))
            }
            val pid = explicitProductId.ifBlank { matched?.productId ?: normalizeIdentifierKey(code.ifBlank { name }) }
            val pkid = explicitPackId.ifBlank { matched?.packSizeId ?: normalizeIdentifierKey(explicitPackLabel).ifBlank { "std" } }
            return pid to pkid
        }

        // 1. Confirmed POB Orders (actual sales bookings)
        for (order in pobOrders) {
            if (order.isCancelled()) continue
            if (mrFilter != null && order.mrId != mrFilter.id) continue
            val mr = MrStaff.fromId(order.mrId)
            val matchedDoctor = doctorsByName[normalizeIdentifierKey(order.partyName)]

            for (item in order.items) {
                if (item.quantity <= 0L && item.netAmount <= 0.0) continue
                val (pid, pkid) = resolveVariantIds(
                    item.productCode,
                    item.productName,
                    item.productId,
                    item.packSizeId,
                    item.packSizeLabel
                )
                val entry = ensureEntry(
                    mr = mr,
                    productId = pid,
                    packSizeId = pkid,
                    productCode = item.productCode,
                    productName = item.productName,
                    packSizeLabel = item.packSizeLabel
                )
                entry.totalQty += item.quantity
                entry.totalValue += item.netAmount
                entry.eventCount += 1
                if (order.orderDate > entry.lastSaleDate) {
                    entry.lastSaleDate = order.orderDate
                }
                if (matchedDoctor != null || order.partyName.isNotBlank()) {
                    val docKey = matchedDoctor?.id ?: normalizeIdentifierKey(order.partyName)
                    val docEntry = entry.doctorMap.getOrPut(docKey) {
                        MutableDoctorPurchase(
                            doctorId = matchedDoctor?.id.orEmpty(),
                            doctorName = matchedDoctor?.doctorName ?: order.partyName,
                            mrId = mr.id,
                            mrName = mr.displayName
                        )
                    }
                    docEntry.purchaseCount += 1
                    docEntry.totalQty += item.quantity
                    docEntry.totalValue += item.netAmount
                    if (order.orderDate > docEntry.lastDate) docEntry.lastDate = order.orderDate
                }
            }
        }

        // 2. Daily Report itemized product sales (actual secondary sales lines)
        for (report in dailyReports) {
            if (mrFilter != null && report.mrId != mrFilter.id) continue
            val mr = MrStaff.fromId(report.mrId)
            for (line in report.productSales) {
                if (line.quantity <= 0L && line.amount <= 0.0) continue
                val (pid, pkid) = resolveVariantIds(
                    line.productCode,
                    line.productName,
                    line.productId,
                    line.packSizeId,
                    line.packSizeLabel
                )
                val entry = ensureEntry(
                    mr = mr,
                    productId = pid,
                    packSizeId = pkid,
                    productCode = line.productCode,
                    productName = line.productName,
                    packSizeLabel = line.packSizeLabel
                )
                entry.totalQty += line.quantity
                entry.totalValue += line.amount
                entry.eventCount += 1
                if (report.reportDate > entry.lastSaleDate) {
                    entry.lastSaleDate = report.reportDate
                }
                if (line.doctorId.isNotBlank() || line.doctorName.isNotBlank()) {
                    val doc = doctorsById[line.doctorId] ?: doctorsByName[normalizeIdentifierKey(line.doctorName)]
                    val docKey = doc?.id ?: line.doctorId.ifBlank { normalizeIdentifierKey(line.doctorName) }
                    val docEntry = entry.doctorMap.getOrPut(docKey) {
                        MutableDoctorPurchase(
                            doctorId = doc?.id ?: line.doctorId,
                            doctorName = doc?.doctorName ?: line.doctorName,
                            mrId = mr.id,
                            mrName = mr.displayName
                        )
                    }
                    docEntry.purchaseCount += 1
                    docEntry.totalQty += line.quantity
                    docEntry.totalValue += line.amount
                    if (report.reportDate > docEntry.lastDate) docEntry.lastDate = report.reportDate
                }
            }
        }

        // 3. Stockist-level actual secondary sales (only when secondarySalesQty > 0 or secondarySalesValue > 0)
        for (st in stockistStocks) {
            if (st.secondarySalesQty <= 0L && st.secondarySalesValue <= 0.0) continue
            if (mrFilter != null && st.mrId != mrFilter.id) continue
            val mr = MrStaff.fromId(st.mrId)
            val saleDate = st.lastSaleDate.ifBlank { if (st.month.matches(Regex("^\\d{4}-\\d{2}$"))) "${st.month}-28" else "" }
            val entry = ensureEntry(
                mr = mr,
                productId = st.productId,
                packSizeId = st.packSizeId,
                productCode = st.productCode,
                productName = st.productName,
                packSizeLabel = st.packSizeLabel
            )
            entry.totalQty += st.secondarySalesQty
            entry.totalValue += st.secondarySalesValue
            entry.eventCount += 1
            if (saleDate > entry.lastSaleDate) {
                entry.lastSaleDate = saleDate
            }
        }

        val threshold = nonMovingThresholdDays.coerceAtLeast(1L)
        return statsMap.values.map { st ->
            val days = if (st.lastSaleDate.isNotBlank()) daysBetween(st.lastSaleDate, referenceDate) else 999L
            val isMoving = st.eventCount > 0 && st.lastSaleDate.isNotBlank() && days <= threshold
            ProductMovementAnalysis(
                productId = st.productId,
                packSizeId = st.packSizeId,
                productCode = st.productCode,
                productName = st.productName,
                packSizeLabel = st.packSizeLabel,
                mrId = st.mrId,
                mrName = st.mrName,
                totalSoldQty = st.totalQty,
                totalSoldValue = st.totalValue,
                saleEventCount = st.eventCount,
                lastSaleDate = st.lastSaleDate,
                daysSinceLastSale = days,
                isMoving = isMoving,
                doctorPurchases = st.doctorMap.values.map {
                    DoctorProductPurchaseSummary(
                        doctorId = it.doctorId,
                        doctorName = it.doctorName,
                        mrId = it.mrId,
                        mrName = it.mrName,
                        purchaseCount = it.purchaseCount,
                        totalQuantity = it.totalQty,
                        totalValue = it.totalValue,
                        lastPurchaseDate = it.lastDate
                    )
                }.sortedByDescending { it.totalValue }
            )
        }.sortedWith(
            compareByDescending<ProductMovementAnalysis> { it.isMoving }
                .thenByDescending { it.totalSoldValue }
                .thenByDescending { it.daysSinceLastSale }
        )
    }

    /**
     * Identifies approved doctors who have not been visited within [reminderThresholdDays].
     */
    fun computeDoctorVisitReminders(
        doctors: List<Doctor>,
        reminderThresholdDays: Long = 15L,
        mrFilter: MrStaff? = null,
        referenceDate: String = todayIsoDate()
    ): List<DoctorVisitReminder> {
        val threshold = reminderThresholdDays.coerceAtLeast(1L)
        return doctors
            .filter { it.isApproved }
            .filter { mrFilter == null || it.mrId == mrFilter.id }
            .mapNotNull { doc ->
                if (doc.lastVisitDate.isBlank()) {
                    DoctorVisitReminder(
                        doctorId = doc.id,
                        doctorName = doc.doctorName,
                        clinicName = doc.clinicName,
                        route = doc.route.ifBlank { doc.location },
                        mrId = doc.mrId,
                        mrName = doc.mrName,
                        lastVisitDate = "Never",
                        daysSinceVisit = 999L,
                        thresholdDays = threshold,
                        statusLabel = "NEVER_VISITED"
                    )
                } else {
                    val days = daysBetween(doc.lastVisitDate, referenceDate)
                    if (days >= threshold) {
                        DoctorVisitReminder(
                            doctorId = doc.id,
                            doctorName = doc.doctorName,
                            clinicName = doc.clinicName,
                            route = doc.route.ifBlank { doc.location },
                            mrId = doc.mrId,
                            mrName = doc.mrName,
                            lastVisitDate = doc.lastVisitDate,
                            daysSinceVisit = days,
                            thresholdDays = threshold,
                            statusLabel = "OVERDUE"
                        )
                    } else null
                }
            }
            .sortedByDescending { it.daysSinceVisit }
    }
}
