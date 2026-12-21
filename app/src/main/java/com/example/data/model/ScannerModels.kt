package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ScannerSection(val title: String, val shortLabel: String) {
    PRICE_LIST("Price List Upload", "Price List"),
    STOCK_STATEMENT("Stock Statement Upload", "Stock Statement"),
    PRIMARY_ORDER("Primary Order Upload", "Primary Order"),
    ORDER_IMAGE("Order Image Upload", "Order Image")
}

enum class MatchConfidence(val label: String) {
    HIGH("Exact Match"),
    MEDIUM("Likely Match"),
    LOW("Needs Review"),
    UNMATCHED("Not in Master");

    companion object {
        fun fromString(raw: String?): MatchConfidence =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UNMATCHED
    }
}

@Keep
@IgnoreExtraProperties
data class PriceListItem(
    val productCode: String = "",
    val productName: String = "",
    val matchedProductCode: String = "",
    val matchedProductName: String = "",
    val mrp: Double = 0.0,
    val ptr: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val packSize: String = "",
    val matchConfidence: String = MatchConfidence.UNMATCHED.name,
    val verified: Boolean = false,
    val category: String = ""
) {
    fun toMap(): Map<String, Any> = buildMap {
        put("productCode", productCode)
        put("productName", productName)
        put("matchedProductCode", matchedProductCode)
        put("matchedProductName", matchedProductName)
        put("mrp", mrp)
        put("ptr", ptr)
        put("sellingPrice", sellingPrice)
        put("packSize", packSize)
        put("matchConfidence", matchConfidence)
        put("verified", verified)
        if (category.isNotBlank()) put("category", category)
    }
}

@Keep
@IgnoreExtraProperties
data class ScannedPriceList(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val mrId: String = "mr_dayanand",
    val mrName: String = "Dayanand Hatkar",
    val uploadedByName: String = "",
    val uploadedByEmail: String = "",
    val uploadDate: String = "",
    val effectiveDate: String = "",
    val monthKey: String = "",
    val title: String = "",
    val sourceFileName: String = "",
    val sourceMimeType: String = "",
    val documentHash: String = "",
    val isLatest: Boolean = false,
    val items: List<PriceListItem> = emptyList(),
    val totalItems: Long = 0L,
    val remarks: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StockStatementItem(
    val productCode: String = "",
    val productName: String = "",
    val matchedProductCode: String = "",
    val matchedProductName: String = "",
    val availableStock: Long = 0L,
    val freeStock: Long = 0L,
    val mrp: Double = 0.0,
    val ptr: Double = 0.0,
    val stockValue: Double = 0.0,
    val batchNumber: String = "",
    val matchConfidence: String = MatchConfidence.UNMATCHED.name,
    val verified: Boolean = false
) {
    fun toMap(): Map<String, Any> = mapOf(
        "productCode" to productCode,
        "productName" to productName,
        "matchedProductCode" to matchedProductCode,
        "matchedProductName" to matchedProductName,
        "availableStock" to availableStock,
        "freeStock" to freeStock,
        "mrp" to mrp,
        "ptr" to ptr,
        "stockValue" to stockValue,
        "batchNumber" to batchNumber,
        "matchConfidence" to matchConfidence,
        "verified" to verified
    )
}

@Keep
@IgnoreExtraProperties
data class ScannedStockStatement(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val mrId: String = "mr_dayanand",
    val mrName: String = "Dayanand Hatkar",
    val uploadedByName: String = "",
    val uploadedByEmail: String = "",
    val uploadDate: String = "",
    val statementDate: String = "",
    val monthKey: String = "",
    val stockistName: String = "",
    val sourceFileName: String = "",
    val sourceMimeType: String = "",
    val documentHash: String = "",
    val items: List<StockStatementItem> = emptyList(),
    val totalQuantity: Long = 0L,
    val totalStockValue: Double = 0.0,
    val remarks: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ScannedOrderItem(
    val productCode: String = "",
    val productName: String = "",
    val matchedProductCode: String = "",
    val matchedProductName: String = "",
    val quantity: Long = 1L,
    val mrp: Double = 0.0,
    val ptr: Double = 0.0,
    val grossAmount: Double = 0.0,
    val discountAmount: Double = 0.0,
    val netAmount: Double = 0.0,
    val matchConfidence: String = MatchConfidence.UNMATCHED.name,
    val verified: Boolean = false
) {
    fun toMap(): Map<String, Any> = mapOf(
        "productCode" to productCode,
        "productName" to productName,
        "matchedProductCode" to matchedProductCode,
        "matchedProductName" to matchedProductName,
        "quantity" to quantity,
        "mrp" to mrp,
        "ptr" to ptr,
        "grossAmount" to grossAmount,
        "discountAmount" to discountAmount,
        "netAmount" to netAmount,
        "matchConfidence" to matchConfidence,
        "verified" to verified
    )

    companion object {
        fun calculate(
            productCode: String,
            productName: String,
            matchedProductCode: String,
            matchedProductName: String,
            quantity: Long,
            mrp: Double,
            ptr: Double = 0.0,
            matchConfidence: String = MatchConfidence.HIGH.name,
            verified: Boolean = true
        ): ScannedOrderItem {
            val safeQty = quantity.coerceAtLeast(1L)
            val safeMrp = mrp.coerceAtLeast(0.0)
            val hasExplicitPtr = ptr > 0.0
            val safePtr = if (hasExplicitPtr) ptr else safeMrp * (1.0 - POB_DISCOUNT_PERCENT / 100.0)
            val gross = safeQty * safeMrp
            val net = if (hasExplicitPtr) safeQty * safePtr else gross * (1.0 - POB_DISCOUNT_PERCENT / 100.0)
            val discount = (gross - net).coerceAtLeast(0.0)
            return ScannedOrderItem(
                productCode = productCode,
                productName = productName,
                matchedProductCode = matchedProductCode,
                matchedProductName = matchedProductName,
                quantity = safeQty,
                mrp = safeMrp,
                ptr = safePtr,
                grossAmount = gross,
                discountAmount = discount,
                netAmount = net,
                matchConfidence = matchConfidence,
                verified = verified
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class ScannedOrderDocument(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val mrId: String = "mr_dayanand",
    val mrName: String = "Dayanand Hatkar",
    val uploadedByName: String = "",
    val uploadedByEmail: String = "",
    val uploadDate: String = "",
    val orderDate: String = "",
    val monthKey: String = "",
    val partyName: String = "",
    val sourceFileName: String = "",
    val sourceMimeType: String = "",
    val documentHash: String = "",
    val items: List<ScannedOrderItem> = emptyList(),
    val totalGrossAmount: Double = 0.0,
    val totalDiscountAmount: Double = 0.0,
    val totalNetAmount: Double = 0.0,
    val linkedPobOrderId: String = "",
    val remarks: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class EditableScanRow(
    val rowId: String,
    val productCode: String = "",
    val productName: String = "",
    val matchedProductCode: String = "",
    val matchedProductName: String = "",
    val packSize: String = "",
    val batchNumber: String = "",
    val quantity: Long = 0L,
    val freeQuantity: Long = 0L,
    val mrp: Double = 0.0,
    val ptr: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val stockValue: Double = 0.0,
    val matchConfidence: MatchConfidence = MatchConfidence.UNMATCHED,
    val uncertaintyReason: String = "",
    val isConfirmedByUser: Boolean = false,
    val category: String = "",
    val originalProductCode: String = "",
    val originalProductName: String = "",
    val originalCategory: String = "",
    val originalMrp: Double = 0.0,
    val originalPtr: Double = 0.0,
    val sourcePageNumber: Int = 1,
    val uncertainFields: Set<String> = emptySet()
) {
    fun effectiveUncertainFields(section: ScannerSection): Set<String> {
        if (section != ScannerSection.PRICE_LIST) return uncertainFields
        return buildSet {
            addAll(uncertainFields)
            if (productCode.isBlank()) add(FIELD_PRODUCT_CODE)
            if (productName.isBlank()) add(FIELD_PRODUCT_NAME)
            if (mrp <= 0.0) add(FIELD_MRP)
            if (ptr <= 0.0) add(FIELD_PTR)
            if (mrp > 0.0 && ptr > mrp) {
                add(FIELD_MRP)
                add(FIELD_PTR)
            }
        }
    }

    fun requiresReview(section: ScannerSection): Boolean {
        if (productName.isBlank()) return true
        if (uncertaintyReason.isNotBlank()) return true
        if (uncertainFields.isNotEmpty()) return true
        return when (section) {
            ScannerSection.PRICE_LIST ->
                productCode.isBlank() ||
                    mrp <= 0.0 ||
                    ptr <= 0.0 ||
                    (mrp > 0.0 && ptr > mrp) ||
                    (matchConfidence == MatchConfidence.LOW && productCode.isBlank())
            ScannerSection.STOCK_STATEMENT ->
                matchConfidence == MatchConfidence.LOW ||
                    matchConfidence == MatchConfidence.UNMATCHED ||
                    quantity < 0L ||
                    (quantity == 0L && stockValue <= 0.0)
            ScannerSection.PRIMARY_ORDER,
            ScannerSection.ORDER_IMAGE ->
                matchConfidence == MatchConfidence.LOW ||
                    matchConfidence == MatchConfidence.UNMATCHED ||
                    quantity <= 0L ||
                    mrp <= 0.0
        }
    }

    fun needsUserConfirmation(section: ScannerSection): Boolean =
        requiresReview(section) && !isConfirmedByUser

    fun formatOriginalOcrSummary(): String {
        val codeText = originalProductCode.ifBlank { "—" }
        val nameText = originalProductName.ifBlank { "—" }
        val catText = originalCategory.ifBlank { "—" }
        val mrpText = if (originalMrp > 0.0) "₹$originalMrp" else "Missing"
        val ptrText = if (originalPtr > 0.0) "₹$originalPtr" else "Missing"
        return "Code: $codeText | Name: $nameText | Cat: $catText | MRP: $mrpText | PTR: $ptrText"
    }

    companion object {
        const val FIELD_PRODUCT_CODE = "productCode"
        const val FIELD_PRODUCT_NAME = "productName"
        const val FIELD_CATEGORY = "category"
        const val FIELD_MRP = "mrp"
        const val FIELD_PTR = "ptr"
    }
}

data class StockComparisonRow(
    val productKey: String,
    val productCode: String,
    val productName: String,
    val stockBefore: Long,
    val stockAfter: Long,
    val valueBefore: Double,
    val valueAfter: Double
) {
    val deltaStock: Long get() = stockAfter - stockBefore
    val deltaValue: Double get() = valueAfter - valueBefore
}
