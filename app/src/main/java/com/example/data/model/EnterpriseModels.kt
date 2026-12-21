package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Locale

/**
 * Returns Indian Financial Year label (Apr–Mar) for a YYYY-MM month key.
 * Examples:
 * - "2026-12" -> "2026-27"
 * - "2026-02" -> "2025-26"
 */
fun financialYearForMonth(monthKey: String): String {
    val clean = monthKey.trim()
    val match = Regex("^(\\d{4})-(\\d{2})$").matchEntire(clean) ?: return ""
    val year = match.groupValues[1].toIntOrNull() ?: return ""
    val month = match.groupValues[2].toIntOrNull() ?: return ""
    val startYear = if (month >= 4) year else year - 1
    val endYearShort = (startYear + 1) % 100
    return String.format(Locale.US, "%d-%02d", startYear, endYearShort)
}

fun previousMonthKey(monthKey: String): String {
    val match = Regex("^(\\d{4})-(\\d{2})$").matchEntire(monthKey.trim()) ?: return ""
    val year = match.groupValues[1].toIntOrNull() ?: return ""
    val month = match.groupValues[2].toIntOrNull() ?: return ""
    return if (month <= 1) {
        String.format(Locale.US, "%d-12", year - 1)
    } else {
        String.format(Locale.US, "%d-%02d", year, month - 1)
    }
}

fun normalizeIdentifierKey(raw: String): String =
    raw.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_')

/**
 * Builds a unique, collision-free product+pack-size key so different pack sizes
 * (e.g., Swasamitram 200 ml, 450 ml, 5000 ml) are NEVER treated as duplicates.
 */
fun productPackCompositeKey(productId: String, packSizeId: String): String {
    val safeProd = normalizeIdentifierKey(productId).ifBlank { "prod" }
    val safePack = normalizeIdentifierKey(packSizeId).ifBlank { "std" }
    return "${safeProd}__${safePack}"
}

fun extractPackSizeLabel(rawName: String, explicitPack: String = ""): String {
    if (explicitPack.isNotBlank()) return explicitPack.trim()
    val match = Regex("\\(([^)]*\\d+\\s*(?:ml|l|ltr|g|gm|kg|tab|tabs|cap|caps|nos|pcs)[^)]*)\\)", RegexOption.IGNORE_CASE)
        .find(rawName)
    if (match != null) return match.groupValues[1].trim()
    val trailing = Regex("(\\d+(?:\\.\\d+)?\\s*(?:ml|ltr|l|gm|g|kg|tabs|tab|caps|cap))", RegexOption.IGNORE_CASE)
        .find(rawName)
    return trailing?.groupValues?.get(1)?.trim().orEmpty()
}

// =========================================================================
// SECTION 1: MR-WISE STOCKIST MANAGEMENT
// =========================================================================

@Keep
@IgnoreExtraProperties
data class Stockist(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val mrId: String = "mr_dayanand",
    val mrName: String = "Dayanand Hatkar",
    val stockistName: String = "",
    val ownerName: String = "",
    val mobile: String = "",
    val address: String = "",
    val status: String = "ACTIVE", // ACTIVE | INACTIVE
    val normalizedKey: String = "",
    val month: String = "",
    val financialYear: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isActive: Boolean get() = !status.equals("INACTIVE", ignoreCase = true)

    companion object {
        fun buildNormalizedKey(mrId: String, stockistName: String, mobile: String): String {
            val cleanName = normalizeIdentifierKey(stockistName)
            val cleanMobile = mobile.filter { it.isDigit() }.takeLast(10)
            return "${normalizeIdentifierKey(mrId)}_${cleanName}_$cleanMobile"
        }
    }
}

// =========================================================================
// SECTION 5: PRODUCT MASTER WITH INDEPENDENT PACK SIZES
// =========================================================================

@Keep
@IgnoreExtraProperties
data class ProductPackVariant(
    @DocumentId val id: String = "",
    val productId: String = "",
    val packSizeId: String = "",
    val productCode: String = "",
    val productName: String = "",
    val category: String = "",
    val packSizeLabel: String = "",
    val mrp: Double = 0.0,
    val ptr: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val isActive: Boolean = true,
    val updatedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val displayTitle: String
        get() = if (packSizeLabel.isNotBlank() && !productName.contains(packSizeLabel, ignoreCase = true)) {
            "$productName $packSizeLabel"
        } else {
            productName
        }

    fun resolvedPtr(): Double =
        if (ptr > 0.0) ptr else mrp * (1.0 - POB_DISCOUNT_PERCENT / 100.0)

    fun resolvedSellingPrice(): Double =
        if (sellingPrice > 0.0) sellingPrice else resolvedPtr()

    companion object {
        fun buildDocId(productId: String, packSizeId: String): String =
            productPackCompositeKey(productId, packSizeId)
    }
}

object VaidyaratnamProductVariants {
    /**
     * Built-in Product Master variants demonstrating independent pack sizes
     * (e.g., Swasamitram 200 ml / 450 ml / 5000 ml NEVER collide).
     */
    val defaults: List<ProductPackVariant> = listOf(
        // Multi-pack example explicitly requested
        ProductPackVariant(
            id = "swasamitram__200ml",
            productId = "swasamitram",
            packSizeId = "200ml",
            productCode = "VR-SW-200",
            productName = "Swasamitram",
            category = "Arishtam",
            packSizeLabel = "200 ml",
            mrp = 145.0,
            ptr = 116.0,
            sellingPrice = 116.0
        ),
        ProductPackVariant(
            id = "swasamitram__450ml",
            productId = "swasamitram",
            packSizeId = "450ml",
            productCode = "VR-SW-450",
            productName = "Swasamitram",
            category = "Arishtam",
            packSizeLabel = "450 ml",
            mrp = 285.0,
            ptr = 228.0,
            sellingPrice = 228.0
        ),
        ProductPackVariant(
            id = "swasamitram__5000ml",
            productId = "swasamitram",
            packSizeId = "5000ml",
            productCode = "VR-SW-5000",
            productName = "Swasamitram",
            category = "Arishtam",
            packSizeLabel = "5000 ml",
            mrp = 2450.0,
            ptr = 1960.0,
            sellingPrice = 1960.0
        ),
        // Core Vaidyaratnam catalog mapped with distinct productId + packSizeId
        ProductPackVariant("vr_01__200ml", "vr_01", "200ml", "VR-01", "Dhanwantharam Thailam", "Thailam", "200 ml", 240.0, 192.0, 192.0),
        ProductPackVariant("vr_01__450ml", "vr_01", "450ml", "VR-01-450", "Dhanwantharam Thailam", "Thailam", "450 ml", 480.0, 384.0, 384.0),
        ProductPackVariant("vr_02__500g", "vr_02", "500g", "VR-02", "Chyavanaprasam", "Lehyam", "500 g", 380.0, 304.0, 304.0),
        ProductPackVariant("vr_03__450ml", "vr_03", "450ml", "VR-03", "Dasamoolarishtam", "Arishtam", "450 ml", 210.0, 168.0, 168.0),
        ProductPackVariant("vr_04__100g", "vr_04", "100g", "VR-04", "Ashtachoornam", "Choornam", "100 g", 135.0, 108.0, 108.0),
        ProductPackVariant("vr_05__10ml", "vr_05", "10ml", "VR-05", "Ksheerabala 101 Avarti", "Avarti", "10 ml", 290.0, 232.0, 232.0),
        ProductPackVariant("vr_06__150g", "vr_06", "150g", "VR-06", "Sukumara Ghritam", "Ghritam", "150 g", 320.0, 256.0, 256.0),
        ProductPackVariant("vr_07__450ml", "vr_07", "450ml", "VR-07", "Balarishtam", "Arishtam", "450 ml", 195.0, 156.0, 156.0),
        ProductPackVariant("vr_08__200ml", "vr_08", "200ml", "VR-08", "Pinda Thailam", "Thailam", "200 ml", 225.0, 180.0, 180.0),
        ProductPackVariant("vr_09__100g", "vr_09", "100g", "VR-09", "Triphala Choornam", "Choornam", "100 g", 110.0, 88.0, 88.0),
        ProductPackVariant("vr_10__60tabs", "vr_10", "60tabs", "VR-10", "Brahmi Vati", "Gulika / Tablet", "60 Tabs", 260.0, 208.0, 208.0),
        ProductPackVariant("vr_11__200ml", "vr_11", "200ml", "VR-11", "Sahacharadi Kashayam", "Kashayam", "200 ml", 175.0, 140.0, 140.0),
        ProductPackVariant("vr_12__100ml", "vr_12", "100ml", "VR-12", "Vaidyaratnam Joint Care Oil", "Proprietary", "100 ml", 250.0, 200.0, 200.0)
    )
}

// =========================================================================
// SECTION 2: STOCKIST-WISE STOCK MANAGEMENT
// Closing = Opening + Primary Purchase - Secondary Sales
// =========================================================================

@Keep
@IgnoreExtraProperties
data class StockistProductStock(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val mrId: String = "mr_dayanand",
    val mrName: String = "Dayanand Hatkar",
    val stockistId: String = "",
    val stockistName: String = "",
    val productId: String = "",
    val packSizeId: String = "",
    val productCode: String = "",
    val productName: String = "",
    val packSizeLabel: String = "",
    val month: String = "",
    val financialYear: String = "",
    val openingQty: Long = 0L,
    val openingValue: Double = 0.0,
    val primaryPurchaseQty: Long = 0L,
    val primaryPurchaseValue: Double = 0.0,
    val secondarySalesQty: Long = 0L,
    val secondarySalesValue: Double = 0.0,
    val pobQty: Long = 0L,
    val pobValue: Double = 0.0,
    val closingQty: Long = 0L,
    val closingValue: Double = 0.0,
    val unitRate: Double = 0.0,
    val carriedForwardFromMonth: String = "",
    val lastSaleDate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun computedClosingQty(): Long =
        openingQty + primaryPurchaseQty - secondarySalesQty

    fun computedClosingValue(): Double =
        openingValue + primaryPurchaseValue - secondarySalesValue

    companion object {
        fun calculateClosing(opening: Double, primaryPurchase: Double, secondarySales: Double): Double =
            opening + primaryPurchase - secondarySales

        fun calculateClosingQty(openingQty: Long, primaryPurchaseQty: Long, secondarySalesQty: Long): Long =
            openingQty + primaryPurchaseQty - secondarySalesQty

        fun buildDocId(
            stockistId: String,
            productId: String,
            packSizeId: String,
            monthKey: String
        ): String {
            val s = normalizeIdentifierKey(stockistId).ifBlank { "st" }
            val p = normalizeIdentifierKey(productId).ifBlank { "pr" }
            val pk = normalizeIdentifierKey(packSizeId).ifBlank { "std" }
            val m = monthKey.trim().replace("-", "_")
            return "${s}_${p}_${pk}_$m".take(120)
        }
    }
}

// =========================================================================
// SECTION 4: PRIMARY ORDER MANAGEMENT (SEPARATE FROM SECONDARY SALES)
// =========================================================================

@Keep
@IgnoreExtraProperties
data class PrimaryOrderItem(
    val productId: String = "",
    val packSizeId: String = "",
    val productCode: String = "",
    val productName: String = "",
    val packSizeLabel: String = "",
    val batchNumber: String = "",
    val quantity: Long = 1L,
    val rate: Double = 0.0,
    val total: Double = 0.0
) {
    fun toMap(): Map<String, Any> = mapOf(
        "productId" to productId,
        "packSizeId" to packSizeId,
        "productCode" to productCode,
        "productName" to productName,
        "packSizeLabel" to packSizeLabel,
        "batchNumber" to batchNumber,
        "quantity" to quantity,
        "rate" to rate,
        "total" to total
    )

    companion object {
        fun create(
            productId: String,
            packSizeId: String,
            productCode: String,
            productName: String,
            packSizeLabel: String,
            quantity: Long,
            rate: Double,
            batchNumber: String = ""
        ): PrimaryOrderItem {
            val safeQty = quantity.coerceAtLeast(1L)
            val safeRate = rate.coerceAtLeast(0.0)
            return PrimaryOrderItem(
                productId = productId,
                packSizeId = packSizeId,
                productCode = productCode,
                productName = productName,
                packSizeLabel = packSizeLabel,
                batchNumber = batchNumber.trim(),
                quantity = safeQty,
                rate = safeRate,
                total = safeQty * safeRate
            )
        }
    }
}

data class PurchaseBillMetadata(
    val invoiceNumber: String = "",
    val supplierName: String = "",
    val sourceFileName: String = "",
    val sourcePdfPath: String = "",
    val sourceMimeType: String = "",
    val sourcePageCount: Int = 0,
    val batchSummary: String = ""
)

@Keep
@IgnoreExtraProperties
data class PrimaryOrder(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val mrId: String = "mr_dayanand",
    val mrName: String = "Dayanand Hatkar",
    val stockistId: String = "",
    val stockistName: String = "",
    val orderDate: String = "",
    val month: String = "",
    val financialYear: String = "",
    val items: List<PrimaryOrderItem> = emptyList(),
    val totalQuantity: Long = 0L,
    val totalAmount: Double = 0.0,
    val status: String = "CONFIRMED", // CONFIRMED | CANCELLED
    val sourceDocumentHash: String = "",
    val invoiceNumber: String = "",
    val normalizedInvoiceKey: String = "",
    val supplierName: String = "",
    val sourceFileName: String = "",
    val sourcePdfPath: String = "",
    val sourceMimeType: String = "",
    val sourcePageCount: Int = 0,
    val batchSummary: String = "",
    val remarks: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isCancelled: Boolean get() = status.equals("CANCELLED", ignoreCase = true)

    companion object {
        fun buildNormalizedInvoiceKey(stockistId: String, invoiceNumber: String): String {
            val cleanInv = normalizeIdentifierKey(invoiceNumber)
            val cleanStockist = normalizeIdentifierKey(stockistId)
            if (cleanInv.isBlank() || cleanStockist.isBlank()) return ""
            return "${cleanStockist}__$cleanInv"
        }

        fun buildBatchSummary(items: List<PrimaryOrderItem>): String =
            items.map { it.batchNumber.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(8)
                .joinToString(", ")
    }
}

// =========================================================================
// SECTION 8: MR TOUR PROGRAMME
// =========================================================================

@Keep
@IgnoreExtraProperties
data class TourProgrammeEntry(
    val date: String = "",
    val hq: String = "",
    val route: String = "",
    val doctorIds: List<String> = emptyList(),
    val doctorNames: List<String> = emptyList(),
    val plannedVisits: Long = 0L,
    val notes: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "date" to date,
        "hq" to hq,
        "route" to route,
        "doctorIds" to doctorIds,
        "doctorNames" to doctorNames,
        "plannedVisits" to plannedVisits,
        "notes" to notes
    )
}

@Keep
@IgnoreExtraProperties
data class TourProgramme(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val mrId: String = "mr_dayanand",
    val mrName: String = "Dayanand Hatkar",
    val month: String = "",
    val financialYear: String = "",
    val hq: String = "",
    val title: String = "",
    val entries: List<TourProgrammeEntry> = emptyList(),
    val totalPlannedVisits: Long = 0L,
    val pdfFileName: String = "",
    val pdfLocalPath: String = "",
    val pdfHash: String = "",
    val approvalStatus: String = ApprovalStatus.PENDING_APPROVAL.name,
    val approvedByUid: String = "",
    val approvedByName: String = "",
    val rejectionReason: String = "",
    val remarks: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: ApprovalStatus get() = ApprovalStatus.fromString(approvalStatus)
}

// =========================================================================
// SECTION 9 & 10: SETTINGS (GEOFENCE, VISIT REMINDERS, NON-MOVING DAYS)
// =========================================================================

@Keep
@IgnoreExtraProperties
data class AppSettingsConfig(
    @DocumentId val id: String = "global",
    val geofenceRadiusMeters: Double = 200.0,
    val doctorReminderDays: Long = 15L,
    val nonMovingThresholdDays: Long = 60L,
    val updatedByUid: String = "",
    val updatedByName: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// =========================================================================
// SECTION 6 & 10: DERIVED ANALYTICS MODELS
// =========================================================================

data class DoctorProductPurchaseSummary(
    val doctorId: String,
    val doctorName: String,
    val mrId: String,
    val mrName: String,
    val purchaseCount: Int,
    val totalQuantity: Long,
    val totalValue: Double,
    val lastPurchaseDate: String
)

data class ProductMovementAnalysis(
    val productId: String,
    val packSizeId: String,
    val productCode: String,
    val productName: String,
    val packSizeLabel: String,
    val mrId: String,
    val mrName: String,
    val totalSoldQty: Long,
    val totalSoldValue: Double,
    val saleEventCount: Int,
    val lastSaleDate: String,
    val daysSinceLastSale: Long,
    val isMoving: Boolean,
    val doctorPurchases: List<DoctorProductPurchaseSummary> = emptyList()
)

data class DoctorVisitReminder(
    val doctorId: String,
    val doctorName: String,
    val clinicName: String,
    val route: String,
    val mrId: String,
    val mrName: String,
    val lastVisitDate: String,
    val daysSinceVisit: Long,
    val thresholdDays: Long,
    val statusLabel: String // OVERDUE | NEVER_VISITED
)

data class DailySaleProductLine(
    val productId: String = "",
    val packSizeId: String = "",
    val productCode: String = "",
    val productName: String = "",
    val packSizeLabel: String = "",
    val doctorId: String = "",
    val doctorName: String = "",
    val quantity: Long = 0L,
    val amount: Double = 0.0
) {
    fun toMap(): Map<String, Any> = mapOf(
        "productId" to productId,
        "packSizeId" to packSizeId,
        "productCode" to productCode,
        "productName" to productName,
        "packSizeLabel" to packSizeLabel,
        "doctorId" to doctorId,
        "doctorName" to doctorName,
        "quantity" to quantity,
        "amount" to amount
    )
}
