package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val ASM_ADMIN_EMAIL = "1993prashanthatkar@gmail.com"
const val ASM_ADMIN_NAME = "Prashant Hatkar"
const val POB_DISCOUNT_PERCENT = 20.0

enum class UserRole {
    ASM,
    MR;

    companion object {
        fun fromString(raw: String?): UserRole =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MR
    }
}

enum class MrStaff(
    val id: String,
    val displayName: String,
    val territory: String,
    val defaultMonthlyTarget: Double,
    val defaultPobTarget: Double
) {
    DAYANAND(
        id = "mr_dayanand",
        displayName = "Dayanand Hatkar",
        territory = "Pune West & Pimpri-Chinchwad",
        defaultMonthlyTarget = 300_000.0,
        defaultPobTarget = 150_000.0
    ),
    SURESH(
        id = "mr_suresh",
        displayName = "Suresh Ghorpade",
        territory = "Pune East & Baramati",
        defaultMonthlyTarget = 380_000.0,
        defaultPobTarget = 150_000.0
    );

    companion object {
        fun fromId(id: String?): MrStaff =
            entries.firstOrNull { it.id == id } ?: DAYANAND
    }
}

enum class MrFilterOption(val label: String, val mrStaff: MrStaff?) {
    ALL("All MRs (Combined)", null),
    DAYANAND("Dayanand Hatkar", MrStaff.DAYANAND),
    SURESH("Suresh Ghorpade", MrStaff.SURESH)
}

data class AyurvedicProduct(
    val code: String,
    val name: String,
    val category: String,
    val mrp: Double
)

object VaidyaratnamCatalog {
    val products = listOf(
        AyurvedicProduct("VR-01", "Dhanwantharam Thailam (200ml)", "Thailam", 240.0),
        AyurvedicProduct("VR-02", "Chyavanaprasam (500g)", "Lehyam", 380.0),
        AyurvedicProduct("VR-03", "Dasamoolarishtam (450ml)", "Arishtam", 210.0),
        AyurvedicProduct("VR-04", "Ashtachoornam (100g)", "Choornam", 135.0),
        AyurvedicProduct("VR-05", "Ksheerabala 101 Avarti (10ml)", "Avarti", 290.0),
        AyurvedicProduct("VR-06", "Sukumara Ghritam (150g)", "Ghritam", 320.0),
        AyurvedicProduct("VR-07", "Balarishtam (450ml)", "Arishtam", 195.0),
        AyurvedicProduct("VR-08", "Pinda Thailam (200ml)", "Thailam", 225.0),
        AyurvedicProduct("VR-09", "Triphala Choornam (100g)", "Choornam", 110.0),
        AyurvedicProduct("VR-10", "Brahmi Vati (60 Tabs)", "Gulika / Tablet", 260.0),
        AyurvedicProduct("VR-11", "Sahacharadi Kashayam (200ml)", "Kashayam", 175.0),
        AyurvedicProduct("VR-12", "Vaidyaratnam Joint Care Oil (100ml)", "Proprietary", 250.0)
    )

    val specialties = listOf(
        "Kayachikitsa",
        "Panchakarma",
        "BAMS Physician",
        "General Ayurveda",
        "Ortho & Joint Care",
        "Stri Roga & Prasuti",
        "Balachikitsa"
    )
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val email: String = "",
    val role: String = "MR",
    val mrId: String = "mr_dayanand",
    val territory: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DailyReport(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val mrId: String = "mr_dayanand",
    val mrName: String = "Dayanand Hatkar",
    val assignedEmail: String = "",
    val reportDate: String = "",
    val monthKey: String = "",
    val route: String = "",
    val selectedDoctorIds: List<String> = emptyList(),
    val doctorCalls: Long = 0L,
    val retailCalls: Long = 0L,
    val pobAmount: Double = 0.0,
    val secondarySales: Double = 0.0,
    val remarks: String = "",
    val stockistId: String = "",
    val stockistName: String = "",
    val financialYear: String = "",
    val productSales: List<DailySaleProductLine> = emptyList(),
    val status: String = "DRAFT",
    val closedByUid: String = "",
    val closedAt: Timestamp? = null,
    val reopenedByUid: String = "",
    val reopenedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Doctor(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val mrId: String = "mr_dayanand",
    val mrName: String = "Dayanand Hatkar",
    val assignedEmail: String = "",
    val doctorName: String = "",
    val location: String = "",
    val specialty: String = "",
    val phone: String = "",
    val totalVisits: Long = 0L,
    val lastVisitDate: String = "",
    val clinicName: String = "",
    val address: String = "",
    val city: String = "",
    val area: String = "",
    val route: String = "",
    val gpsLat: Double = 0.0,
    val gpsLng: Double = 0.0,
    val approvalStatus: String = "APPROVED", // Legacy doctors default to APPROVED; new MR submissions set PENDING_APPROVAL
    val approvedByUid: String = "",
    val rejectionReason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isApproved: Boolean get() = approvalStatus.isBlank() || approvalStatus.equals("APPROVED", ignoreCase = true)
    val isPendingApproval: Boolean get() = approvalStatus.equals("PENDING_APPROVAL", ignoreCase = true)
    val isRejected: Boolean get() = approvalStatus.equals("REJECTED", ignoreCase = true)
}

@Keep
@IgnoreExtraProperties
data class DoctorVisit(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val mrId: String = "mr_dayanand",
    val mrName: String = "Dayanand Hatkar",
    val assignedEmail: String = "",
    val doctorId: String = "",
    val doctorName: String = "",
    val visitDate: String = "",
    val remarks: String = "",
    val productsDetailed: String = "",
    val route: String = "",
    val checkInTime: String = "",
    val gpsLat: Double = 0.0,
    val gpsLng: Double = 0.0,
    val gpsAccuracyMeters: Double = 0.0,
    val distanceFromDoctorMeters: Double = -1.0,
    val verificationStatus: String = "VERIFIED_GPS", // VERIFIED_GPS | EXCEPTION_PENDING | EXCEPTION_APPROVED | EXCEPTION_REJECTED | LEGACY
    val exceptionReason: String = "",
    val exceptionApprovedByUid: String = "",
    val month: String = "",
    val financialYear: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PobLineItem(
    val productCode: String = "",
    val productName: String = "",
    val quantity: Long = 1L,
    val mrp: Double = 0.0,
    val grossAmount: Double = 0.0,
    val discountAmount: Double = 0.0,
    val netAmount: Double = 0.0,
    val openingStockSnapshot: Long = 0L,
    val remainingStockSnapshot: Long = 0L,
    val ptr: Double = 0.0,
    val productId: String = "",
    val packSizeId: String = "",
    val packSizeLabel: String = "",
    val rate: Double = 0.0,
    val paidQuantity: Long = -1L,
    val freeQuantity: Long = 0L
) {
    val billedQuantity: Long get() = if (paidQuantity >= 0L) paidQuantity else quantity
    val stockQuantity: Long get() = if (paidQuantity >= 0L) paidQuantity + freeQuantity.coerceAtLeast(0L) else quantity

    fun resolvedUnitPtr(): Double = when {
        ptr > 0.0 -> ptr
        billedQuantity > 0L && netAmount > 0.0 -> netAmount / billedQuantity.toDouble()
        else -> mrp * (1.0 - POB_DISCOUNT_PERCENT / 100.0)
    }

    companion object {
        fun calculate(
            productName: String,
            quantity: Int,
            mrp: Double,
            productCode: String = "",
            openingStockSnapshot: Long = 0L,
            remainingStockSnapshot: Long = 0L,
            ptr: Double = 0.0,
            paidQuantity: Int? = null,
            freeQuantity: Int = 0
        ): PobLineItem {
            val billedQty = (paidQuantity ?: quantity).coerceAtLeast(1)
            val freeQty = freeQuantity.coerceAtLeast(0)
            val qty = billedQty + freeQty
            val safeMrp = mrp.coerceAtLeast(0.0)
            val hasExplicitPtr = ptr > 0.0
            val effectivePtr = if (hasExplicitPtr) ptr else safeMrp * (1.0 - POB_DISCOUNT_PERCENT / 100.0)
            val gross = billedQty * safeMrp
            val net = if (hasExplicitPtr) billedQty * effectivePtr else gross * (1.0 - POB_DISCOUNT_PERCENT / 100.0)
            val discount = (gross - net).coerceAtLeast(0.0)
            return PobLineItem(
                productCode = productCode,
                productName = productName,
                quantity = qty.toLong(),
                paidQuantity = billedQty.toLong(),
                freeQuantity = freeQty.toLong(),
                mrp = safeMrp,
                grossAmount = gross,
                discountAmount = discount,
                netAmount = net,
                openingStockSnapshot = openingStockSnapshot,
                remainingStockSnapshot = remainingStockSnapshot,
                ptr = if (hasExplicitPtr) ptr else 0.0
            )
        }
    }

    fun toMap(): Map<String, Any> = buildMap {
        if (productCode.isNotBlank()) put("productCode", productCode)
        put("productName", productName)
        put("quantity", quantity)
        put("paidQuantity", billedQuantity)
        put("freeQuantity", if (paidQuantity >= 0L) freeQuantity.coerceAtLeast(0L) else 0L)
        put("mrp", mrp)
        put("grossAmount", grossAmount)
        put("discountAmount", discountAmount)
        put("netAmount", netAmount)
        if (ptr > 0.0) put("ptr", ptr)
        if (productId.isNotBlank()) put("productId", productId)
        if (packSizeId.isNotBlank()) put("packSizeId", packSizeId)
        if (packSizeLabel.isNotBlank()) put("packSizeLabel", packSizeLabel)
        if (rate > 0.0) put("rate", rate)
        if (openingStockSnapshot > 0L || remainingStockSnapshot > 0L) {
            put("openingStockSnapshot", openingStockSnapshot)
            put("remainingStockSnapshot", remainingStockSnapshot)
        }
    }
}

@Keep
@IgnoreExtraProperties
data class PobOrder(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val mrId: String = "mr_dayanand",
    val mrName: String = "Dayanand Hatkar",
    val assignedEmail: String = "",
    val orderDate: String = "",
    val monthKey: String = "",
    val partyName: String = "",
    val items: List<PobLineItem> = emptyList(),
    val totalGrossAmount: Double = 0.0,
    val discountPercent: Double = POB_DISCOUNT_PERCENT,
    val totalDiscountAmount: Double = 0.0,
    val totalNetAmount: Double = 0.0,
    val status: String = "CONFIRMED",
    val stockDeducted: Boolean = false,
    val stockReversed: Boolean = false,
    val cancelledReason: String = "",
    val cancelledByUid: String = "",
    val confirmedAt: Timestamp? = null,
    val cancelledAt: Timestamp? = null,
    val remarks: String = "",
    val stockistId: String = "",
    val stockistName: String = "",
    val financialYear: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isCancelled(): Boolean = status.equals("CANCELLED", ignoreCase = true)
}

@Keep
@IgnoreExtraProperties
data class MonthlyTarget(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val mrId: String = "mr_dayanand",
    val mrName: String = "Dayanand Hatkar",
    val assignedEmail: String = "",
    val monthKey: String = "",
    val secondarySalesTarget: Double = 300000.0,
    val pobTarget: Double = 150000.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MrAccountConfig(
    @DocumentId val id: String = "",
    val mrId: String = "mr_dayanand",
    val mrName: String = "Dayanand Hatkar",
    val territory: String = "",
    val assignedEmail: String = "",
    val claimedUid: String = "",
    val defaultMonthlyTarget: Double = 300000.0,
    val defaultPobTarget: Double = 150000.0,
    val updatedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
