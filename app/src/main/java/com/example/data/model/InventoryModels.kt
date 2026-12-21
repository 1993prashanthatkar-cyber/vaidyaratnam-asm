package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Locale

enum class StockTransactionType(val label: String) {
    OPENING_STOCK("Opening Stock"),
    COMPANY_PURCHASE("Company Purchase"),
    POB_DEDUCTION("POB Deduction"),
    POB_REVERSAL("POB Reversal"),
    STOCK_ADJUSTMENT("Stock Adjustment");

    companion object {
        fun fromString(raw: String?): StockTransactionType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OPENING_STOCK
    }
}

enum class ApprovalStatus(val label: String) {
    PENDING_APPROVAL("Pending Approval"),
    APPROVED("Approved"),
    REJECTED("Rejected");

    companion object {
        fun fromString(raw: String?): ApprovalStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING_APPROVAL
    }
}

enum class ReconciliationDiffStatus(val label: String) {
    MATCHED("Matched"),
    SHORTAGE("Shortage"),
    EXCESS("Excess");

    companion object {
        fun fromDifference(diff: Long): ReconciliationDiffStatus = when {
            diff == 0L -> MATCHED
            diff < 0L -> SHORTAGE
            else -> EXCESS
        }

        fun fromString(raw: String?): ReconciliationDiffStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MATCHED
    }
}

enum class InventoryTab(val title: String) {
    MAIN_STOCK("Main Stock"),
    PURCHASE_BILLS("Purchase"),
    RECONCILIATION("Stock Statement"),
    STOCK_LEDGER("Ledger")
}

@Keep
@IgnoreExtraProperties
data class MainStockItem(
    @DocumentId val id: String = "",
    val productCode: String = "",
    val productName: String = "",
    val category: String = "",
    val packSize: String = "",
    val openingStock: Long = 0L,
    val totalPurchasedQty: Long = 0L,
    val totalPobDeductedQty: Long = 0L,
    val totalAdjustedQty: Long = 0L,
    val availableStock: Long = 0L,
    val lowStockThreshold: Long = 15L,
    val unitMrp: Double = 0.0,
    val unitPtr: Double = 0.0,
    val lastTransactionId: String = "",
    val lastTransactionType: String = StockTransactionType.OPENING_STOCK.name,
    val lastReferenceId: String = "",
    val updatedByUid: String = "",
    val updatedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isLowStock(): Boolean = availableStock <= lowStockThreshold
}

@Keep
@IgnoreExtraProperties
data class PurchaseBillItem(
    val productCode: String = "",
    val productName: String = "",
    val matchedProductCode: String = "",
    val matchedProductName: String = "",
    val packSize: String = "",
    val purchaseQty: Long = 0L,
    val freeQty: Long = 0L,
    val totalQty: Long = 0L,
    val unitMrp: Double = 0.0,
    val unitPtr: Double = 0.0,
    val lineAmount: Double = 0.0
) {
    fun toMap(): Map<String, Any> = mapOf(
        "productCode" to productCode,
        "productName" to productName,
        "matchedProductCode" to matchedProductCode,
        "matchedProductName" to matchedProductName,
        "packSize" to packSize,
        "purchaseQty" to purchaseQty,
        "freeQty" to freeQty,
        "totalQty" to totalQty,
        "unitMrp" to unitMrp,
        "unitPtr" to unitPtr,
        "lineAmount" to lineAmount
    )

    companion object {
        fun create(
            productCode: String,
            productName: String,
            matchedProductCode: String = productCode,
            matchedProductName: String = productName,
            packSize: String = "",
            purchaseQty: Long,
            freeQty: Long,
            unitMrp: Double = 0.0,
            unitPtr: Double = 0.0,
            lineAmount: Double = 0.0
        ): PurchaseBillItem {
            val safePurchase = purchaseQty.coerceAtLeast(0L)
            val safeFree = freeQty.coerceAtLeast(0L)
            val total = safePurchase + safeFree
            val resolvedPtr = if (unitPtr > 0.0) unitPtr else unitMrp * (1.0 - POB_DISCOUNT_PERCENT / 100.0)
            val resolvedAmount = if (lineAmount > 0.0) lineAmount else safePurchase * resolvedPtr
            return PurchaseBillItem(
                productCode = productCode,
                productName = productName,
                matchedProductCode = matchedProductCode,
                matchedProductName = matchedProductName,
                packSize = packSize,
                purchaseQty = safePurchase,
                freeQty = safeFree,
                totalQty = total,
                unitMrp = unitMrp.coerceAtLeast(0.0),
                unitPtr = resolvedPtr.coerceAtLeast(0.0),
                lineAmount = resolvedAmount.coerceAtLeast(0.0)
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class CompanyPurchaseBill(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val uploadedByName: String = "",
    val uploadedByEmail: String = "",
    val uploadDate: String = "",
    val billDate: String = "",
    val monthKey: String = "",
    val supplierName: String = "",
    val invoiceNumber: String = "",
    val sourceFileName: String = "",
    val sourceMimeType: String = "",
    val documentHash: String = "",
    val items: List<PurchaseBillItem> = emptyList(),
    val totalPurchaseQty: Long = 0L,
    val totalFreeQty: Long = 0L,
    val totalQuantity: Long = 0L,
    val totalAmount: Double = 0.0,
    val approvalStatus: String = ApprovalStatus.PENDING_APPROVAL.name,
    val stockApplied: Boolean = false,
    val approvedByUid: String = "",
    val approvedByName: String = "",
    val approvedAt: Timestamp? = null,
    val rejectedReason: String = "",
    val remarks: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReconciliationItem(
    val productCode: String = "",
    val productName: String = "",
    val systemStock: Long = 0L,
    val physicalStock: Long = 0L,
    val stockDifference: Long = 0L,
    val status: String = ReconciliationDiffStatus.MATCHED.name
) {
    fun toMap(): Map<String, Any> = mapOf(
        "productCode" to productCode,
        "productName" to productName,
        "systemStock" to systemStock,
        "physicalStock" to physicalStock,
        "stockDifference" to stockDifference,
        "status" to status
    )

    companion object {
        fun compare(
            productCode: String,
            productName: String,
            systemStock: Long,
            physicalStock: Long
        ): ReconciliationItem {
            val safeSys = systemStock.coerceAtLeast(0L)
            val safePhys = physicalStock.coerceAtLeast(0L)
            val diff = safePhys - safeSys
            return ReconciliationItem(
                productCode = productCode,
                productName = productName,
                systemStock = safeSys,
                physicalStock = safePhys,
                stockDifference = diff,
                status = ReconciliationDiffStatus.fromDifference(diff).name
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class StockReconciliation(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val uploadedByName: String = "",
    val uploadedByEmail: String = "",
    val uploadDate: String = "",
    val statementDate: String = "",
    val monthKey: String = "",
    val stockistName: String = "",
    val sourceFileName: String = "",
    val sourceMimeType: String = "",
    val documentHash: String = "",
    val items: List<ReconciliationItem> = emptyList(),
    val matchedCount: Long = 0L,
    val shortageCount: Long = 0L,
    val excessCount: Long = 0L,
    val totalNetDifference: Long = 0L,
    val approvalStatus: String = ApprovalStatus.PENDING_APPROVAL.name,
    val stockAdjusted: Boolean = false,
    val approvedByUid: String = "",
    val approvedByName: String = "",
    val approvedAt: Timestamp? = null,
    val rejectedReason: String = "",
    val remarks: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StockLedgerEntry(
    @DocumentId val id: String = "",
    val productCode: String = "",
    val productName: String = "",
    val transactionType: String = StockTransactionType.OPENING_STOCK.name,
    val referenceId: String = "",
    val referenceType: String = "",
    val mrId: String = "",
    val mrName: String = "",
    val partyOrSupplierName: String = "",
    val openingBalance: Long = 0L,
    val quantityChange: Long = 0L,
    val closingBalance: Long = 0L,
    val freeQtyIncluded: Long = 0L,
    val performedByUid: String = "",
    val performedByName: String = "",
    val transactionDate: String = "",
    val monthKey: String = "",
    val remarks: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class InventorySummaryMetrics(
    val totalProducts: Int = 0,
    val totalOpeningStock: Long = 0L,
    val totalAvailableStock: Long = 0L,
    val lowStockCount: Int = 0,
    val outOfStockCount: Int = 0,
    val lowStockItems: List<MainStockItem> = emptyList(),
    val totalPurchasedQty: Long = 0L,
    val totalPobDeductedQty: Long = 0L,
    val totalAdjustedQty: Long = 0L,
    val pendingPurchaseBillsCount: Int = 0,
    val pendingReconciliationsCount: Int = 0
)

/**
 * Guarantees a Firestore-rule compliant product document ID (`^[a-zA-Z0-9_\-]+$`, max 40 chars).
 */
fun normalizeStockDocId(rawCode: String, productName: String): String {
    val cleanedCode = rawCode.trim()
        .uppercase(Locale.US)
        .replace(Regex("[^A-Z0-9_\\-]"), "-")
        .replace(Regex("-+"), "-")
        .trim('-')
        .take(40)
    if (cleanedCode.isNotEmpty()) return cleanedCode

    val cleanedName = productName.trim()
        .uppercase(Locale.US)
        .replace(Regex("\\([^)]*\\)"), "")
        .replace(Regex("[^A-Z0-9]+"), "-")
        .trim('-')
        .take(28)
    return if (cleanedName.isNotEmpty()) "SKU-$cleanedName".take(40) else "SKU-UNKNOWN"
}
