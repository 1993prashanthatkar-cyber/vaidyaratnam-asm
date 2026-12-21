package com.example.data.repository

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.ASM_ADMIN_EMAIL
import com.example.data.model.AppSettingsConfig
import com.example.data.model.ApprovalStatus
import com.example.data.model.Doctor
import com.example.data.model.MrStaff
import com.example.data.model.PrimaryOrder
import com.example.data.model.PrimaryOrderItem
import com.example.data.model.ProductPackVariant
import com.example.data.model.PurchaseBillMetadata
import com.example.data.model.Stockist
import com.example.data.model.StockistProductStock
import com.example.data.model.TourProgramme
import com.example.data.model.TourProgrammeEntry
import com.example.data.model.financialYearForMonth
import com.example.data.model.normalizeIdentifierKey
import com.example.data.model.previousMonthKey
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Modular Firestore repository delegate for the 15-section ASM & MR Management System:
 * Stockists, Product Pack-Size Master, Stockist-wise Monthly Stocks & Carry Forward,
 * Primary Orders, Tour Programmes, Doctor Approval Workflow, GPS Visit Exceptions, and Settings.
 */
class EnterpriseRepositoryDelegate(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before saving records.")

    private fun isCurrentUserAsm(): Boolean {
        val user = auth.currentUser ?: return false
        return user.isEmailVerified && user.email.orEmpty().equals(ASM_ADMIN_EMAIL, ignoreCase = true)
    }

    private fun <T> observeMrScopedCollection(
        collectionName: String,
        isAdmin: Boolean,
        userMrId: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        val query = if (isAdmin) {
            db.collection(collectionName)
        } else {
            db.collection(collectionName).whereEqualTo("mrId", userMrId)
        }
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, collectionName)
                    }
                    throw error
                }
        )
    }

    private fun <T> observeGlobalCollection(
        collectionName: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection(collectionName).snapshots()
                .map { snap -> snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, collectionName)
                    }
                    throw error
                }
        )
    }

    // -------------------------------------------------------------------------
    // OBSERVERS
    // -------------------------------------------------------------------------

    fun observeStockists(isAdmin: Boolean, userMrId: String): Flow<List<Stockist>> =
        observeMrScopedCollection("stockists", isAdmin, userMrId, Stockist::class.java)

    fun observeProductMaster(): Flow<List<ProductPackVariant>> =
        observeGlobalCollection("product_master", ProductPackVariant::class.java)

    fun observeStockistStocks(isAdmin: Boolean, userMrId: String): Flow<List<StockistProductStock>> =
        observeMrScopedCollection("stockist_stocks", isAdmin, userMrId, StockistProductStock::class.java)

    fun observePrimaryOrders(isAdmin: Boolean, userMrId: String): Flow<List<PrimaryOrder>> =
        observeMrScopedCollection("primary_orders", isAdmin, userMrId, PrimaryOrder::class.java)

    fun observeTourProgrammes(isAdmin: Boolean, userMrId: String): Flow<List<TourProgramme>> =
        observeMrScopedCollection("tour_programmes", isAdmin, userMrId, TourProgramme::class.java)

    fun observeAppSettings(): Flow<AppSettingsConfig> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("app_settings").document("global").snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(AppSettingsConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?: AppSettingsConfig()
                    } else {
                        AppSettingsConfig()
                    }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, "app_settings/global")
                    }
                    emit(AppSettingsConfig())
                }
        )
    }

    // -------------------------------------------------------------------------
    // SECTION 1: STOCKISTS (with duplicate prevention)
    // -------------------------------------------------------------------------

    suspend fun saveStockist(
        existingId: String?,
        mrStaff: MrStaff,
        stockistName: String,
        ownerName: String,
        mobile: String,
        address: String,
        status: String,
        monthKey: String
    ): Result<String> {
        val path = if (existingId.isNullOrBlank()) "stockists" else "stockists/$existingId"
        return try {
            val uid = requireUserId()
            val cleanName = stockistName.trim().take(120)
            val cleanOwner = ownerName.trim().take(100)
            val cleanMobile = mobile.trim().take(20)
            val cleanAddr = address.trim().take(250)
            val cleanStatus = if (status.equals("INACTIVE", ignoreCase = true)) "INACTIVE" else "ACTIVE"
            require(cleanName.length >= 2) { "Stockist name is required." }
            require(cleanOwner.length >= 2) { "Owner name is required." }
            require(cleanMobile.filter { it.isDigit() }.length >= 10) { "Enter a valid 10-digit mobile number." }

            val normKey = Stockist.buildNormalizedKey(mrStaff.id, cleanName, cleanMobile)
            val dupSnap = db.collection("stockists")
                .whereEqualTo("mrId", mrStaff.id)
                .whereEqualTo("normalizedKey", normKey)
                .get()
                .await()
            val hasDuplicate = dupSnap.documents.any { it.id != existingId }
            require(!hasDuplicate) {
                "Duplicate stockist detected for ${mrStaff.displayName}: $cleanName ($cleanMobile)."
            }

            val fy = financialYearForMonth(monthKey)
            if (existingId.isNullOrBlank()) {
                val docRef = db.collection("stockists").document()
                val payload = mapOf(
                    "ownerUid" to uid,
                    "mrId" to mrStaff.id,
                    "mrName" to mrStaff.displayName,
                    "stockistName" to cleanName,
                    "ownerName" to cleanOwner,
                    "mobile" to cleanMobile,
                    "address" to cleanAddr,
                    "status" to cleanStatus,
                    "normalizedKey" to normKey,
                    "month" to monthKey,
                    "financialYear" to fy,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                Result.success(docRef.id)
            } else {
                db.collection("stockists").document(existingId).update(
                    mapOf(
                        "mrId" to mrStaff.id,
                        "mrName" to mrStaff.displayName,
                        "stockistName" to cleanName,
                        "ownerName" to cleanOwner,
                        "mobile" to cleanMobile,
                        "address" to cleanAddr,
                        "status" to cleanStatus,
                        "normalizedKey" to normKey,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(existingId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // SECTION 5: PRODUCT MASTER WITH PACK SIZE (ASM ADMIN ONLY)
    // -------------------------------------------------------------------------

    suspend fun saveProductPackVariant(variant: ProductPackVariant): Result<String> {
        return try {
            val uid = requireUserId()
            require(isCurrentUserAsm()) { "Only ASM Admin can add or update Product Master pack sizes." }
            val cleanName = variant.productName.trim().take(120)
            val cleanPack = variant.packSizeLabel.trim().take(40)
            val cleanCode = variant.productCode.trim().take(40)
            require(cleanName.length >= 2) { "Product name is required." }
            require(cleanPack.isNotBlank()) { "Pack size is required (e.g. 200 ml, 450 ml, 5000 ml)." }
            require(variant.mrp >= 0.0 && variant.ptr >= 0.0) { "Prices cannot be negative." }

            val pid = variant.productId.ifBlank { normalizeIdentifierKey(cleanName) }
            val pkid = variant.packSizeId.ifBlank { normalizeIdentifierKey(cleanPack) }
            val docId = ProductPackVariant.buildDocId(pid, pkid)
            val docRef = db.collection("product_master").document(docId)
            val snap = docRef.get().await()
            val payload = hashMapOf<String, Any>(
                "productId" to pid,
                "packSizeId" to pkid,
                "productCode" to cleanCode.ifBlank { "VR-${pid.take(4).uppercase()}-${pkid.uppercase()}" },
                "productName" to cleanName,
                "category" to variant.category.trim().take(60),
                "packSizeLabel" to cleanPack,
                "mrp" to variant.mrp,
                "ptr" to variant.resolvedPtr(),
                "sellingPrice" to variant.resolvedSellingPrice(),
                "isActive" to variant.isActive,
                "updatedByUid" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (snap.exists()) {
                docRef.update(payload).await()
            } else {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "product_master")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // SECTION 2: STOCKIST-WISE STOCK & MONTHLY CARRY FORWARD
    // Closing = Opening + Primary Purchase - Secondary Sales
    // -------------------------------------------------------------------------

    suspend fun upsertStockistProductStock(
        stockist: Stockist,
        variant: ProductPackVariant,
        monthKey: String,
        openingQty: Long,
        openingValue: Double,
        primaryPurchaseQty: Long,
        primaryPurchaseValue: Double,
        secondarySalesQty: Long,
        secondarySalesValue: Double,
        pobQty: Long = 0L,
        pobValue: Double = 0.0,
        lastSaleDate: String = "",
        carriedForwardFromMonth: String = ""
    ): Result<String> {
        val docId = StockistProductStock.buildDocId(stockist.id, variant.productId, variant.packSizeId, monthKey)
        return try {
            val uid = requireUserId()
            require(stockist.id.isNotBlank()) { "Please select a valid stockist." }
            require(monthKey.matches(Regex("^\\d{4}-\\d{2}$"))) { "Month must be YYYY-MM." }
            val safeOpenQ = openingQty.coerceAtLeast(0L)
            val safeOpenV = openingValue.coerceAtLeast(0.0)
            val safePurQ = primaryPurchaseQty.coerceAtLeast(0L)
            val safePurV = primaryPurchaseValue.coerceAtLeast(0.0)
            val safeSecQ = secondarySalesQty.coerceAtLeast(0L)
            val safeSecV = secondarySalesValue.coerceAtLeast(0.0)
            val closeQ = StockistProductStock.calculateClosingQty(safeOpenQ, safePurQ, safeSecQ)
            val closeV = StockistProductStock.calculateClosing(safeOpenV, safePurV, safeSecV)
            val fy = financialYearForMonth(monthKey)

            val docRef = db.collection("stockist_stocks").document(docId)
            val snap = docRef.get().await()
            val payload = hashMapOf<String, Any>(
                "ownerUid" to uid,
                "mrId" to stockist.mrId,
                "mrName" to stockist.mrName,
                "stockistId" to stockist.id,
                "stockistName" to stockist.stockistName,
                "productId" to variant.productId,
                "packSizeId" to variant.packSizeId,
                "productCode" to variant.productCode,
                "productName" to variant.productName,
                "packSizeLabel" to variant.packSizeLabel,
                "month" to monthKey,
                "financialYear" to fy,
                "openingQty" to safeOpenQ,
                "openingValue" to safeOpenV,
                "primaryPurchaseQty" to safePurQ,
                "primaryPurchaseValue" to safePurV,
                "secondarySalesQty" to safeSecQ,
                "secondarySalesValue" to safeSecV,
                "pobQty" to pobQty.coerceAtLeast(0L),
                "pobValue" to pobValue.coerceAtLeast(0.0),
                "closingQty" to closeQ,
                "closingValue" to closeV,
                "unitRate" to variant.resolvedPtr(),
                "carriedForwardFromMonth" to carriedForwardFromMonth,
                "lastSaleDate" to lastSaleDate,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (snap.exists()) {
                docRef.update(payload).await()
            } else {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "stockist_stocks/$docId")
            Result.failure(e)
        }
    }

    suspend fun carryForwardClosingToNextOpening(
        stockist: Stockist,
        targetMonthKey: String
    ): Result<Int> {
        return try {
            val uid = requireUserId()
            val prevMonth = previousMonthKey(targetMonthKey)
            require(prevMonth.isNotBlank()) { "Invalid target month format." }
            val prevSnap = db.collection("stockist_stocks")
                .whereEqualTo("mrId", stockist.mrId)
                .whereEqualTo("stockistId", stockist.id)
                .whereEqualTo("month", prevMonth)
                .get()
                .await()

            val prevItems = prevSnap.toObjects(
                StockistProductStock::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            require(prevItems.isNotEmpty()) {
                "No closing stock entries found for ${stockist.stockistName} in $prevMonth."
            }

            val targetFy = financialYearForMonth(targetMonthKey)
            val batch = db.batch()
            var carriedCount = 0
            for (prev in prevItems) {
                val carryQty = prev.computedClosingQty()
                val carryVal = prev.computedClosingValue()
                val targetId = StockistProductStock.buildDocId(stockist.id, prev.productId, prev.packSizeId, targetMonthKey)
                val targetRef = db.collection("stockist_stocks").document(targetId)
                val existingSnap = targetRef.get().await()
                if (existingSnap.exists()) {
                    val existing = existingSnap.toObject(StockistProductStock::class.java)
                    val purQ = existing?.primaryPurchaseQty ?: 0L
                    val purV = existing?.primaryPurchaseValue ?: 0.0
                    val secQ = existing?.secondarySalesQty ?: 0L
                    val secV = existing?.secondarySalesValue ?: 0.0
                    batch.update(
                        targetRef,
                        mapOf(
                            "openingQty" to carryQty,
                            "openingValue" to carryVal,
                            "closingQty" to StockistProductStock.calculateClosingQty(carryQty, purQ, secQ),
                            "closingValue" to StockistProductStock.calculateClosing(carryVal, purV, secV),
                            "carriedForwardFromMonth" to prevMonth,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    batch.set(
                        targetRef,
                        mapOf(
                            "ownerUid" to uid,
                            "mrId" to stockist.mrId,
                            "mrName" to stockist.mrName,
                            "stockistId" to stockist.id,
                            "stockistName" to stockist.stockistName,
                            "productId" to prev.productId,
                            "packSizeId" to prev.packSizeId,
                            "productCode" to prev.productCode,
                            "productName" to prev.productName,
                            "packSizeLabel" to prev.packSizeLabel,
                            "month" to targetMonthKey,
                            "financialYear" to targetFy,
                            "openingQty" to carryQty,
                            "openingValue" to carryVal,
                            "primaryPurchaseQty" to 0L,
                            "primaryPurchaseValue" to 0.0,
                            "secondarySalesQty" to 0L,
                            "secondarySalesValue" to 0.0,
                            "pobQty" to 0L,
                            "pobValue" to 0.0,
                            "closingQty" to carryQty,
                            "closingValue" to carryVal,
                            "unitRate" to prev.unitRate,
                            "carriedForwardFromMonth" to prevMonth,
                            "lastSaleDate" to prev.lastSaleDate,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                carriedCount++
            }
            batch.commit().await()
            Result.success(carriedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "stockist_stocks")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // SECTION 4: PRIMARY ORDERS (SEPARATE FROM SECONDARY SALES)
    // Atomically updates stockist's Primary Purchase totals for that month!
    // -------------------------------------------------------------------------

    suspend fun savePrimaryOrder(
        mrStaff: MrStaff,
        stockist: Stockist,
        orderDate: String,
        items: List<PrimaryOrderItem>,
        remarks: String,
        sourceDocumentHash: String = "",
        billMetadata: PurchaseBillMetadata = PurchaseBillMetadata()
    ): Result<String> {
        return try {
            val uid = requireUserId()
            require(stockist.id.isNotBlank()) { "Mandatory stockist selection is required." }
            require(orderDate.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) { "Date must be YYYY-MM-DD." }
            require(items.isNotEmpty()) { "Add at least one product to the Primary Order." }
            require(items.size <= 50) { "A single purchase bill can have at most 50 line items. Please split into two bills." }
            val monthKey = orderDate.substring(0, 7)
            val fy = financialYearForMonth(monthKey)
            val cleanInvoice = billMetadata.invoiceNumber.trim().take(80)
            val normalizedInvoiceKey = PrimaryOrder.buildNormalizedInvoiceKey(stockist.id, cleanInvoice)

            if (sourceDocumentHash.isNotBlank()) {
                val dup = db.collection("primary_orders")
                    .whereEqualTo("mrId", mrStaff.id)
                    .whereEqualTo("sourceDocumentHash", sourceDocumentHash)
                    .get()
                    .await()
                require(dup.isEmpty) { "This purchase bill PDF was already uploaded for ${mrStaff.displayName}." }
            }

            if (normalizedInvoiceKey.isNotBlank()) {
                val invDup = db.collection("primary_orders")
                    .whereEqualTo("mrId", mrStaff.id)
                    .whereEqualTo("normalizedInvoiceKey", normalizedInvoiceKey)
                    .get()
                    .await()
                require(invDup.isEmpty) { "Duplicate invoice blocked: Invoice #$cleanInvoice is already recorded for ${stockist.stockistName}." }
            }

            val totalQty = items.sumOf { it.quantity }
            val totalAmount = items.sumOf { it.total }
            val resolvedBatchSummary = billMetadata.batchSummary.ifBlank { PrimaryOrder.buildBatchSummary(items) }
            val orderRef = db.collection("primary_orders").document()

            // Aggregate items that map to the same stockist_stocks document (e.g., two batches of same SKU+pack)
            // so the transaction never overwrites an earlier line item's delta.
            val groupedByStockDoc = items.groupBy { item ->
                StockistProductStock.buildDocId(stockist.id, item.productId, item.packSizeId, monthKey)
            }

            db.runTransaction { tx ->
                // Read existing stockist_stocks rows first (Firestore requirement: reads before writes)
                val stockDocs = groupedByStockDoc.map { (stockId, groupItems) ->
                    val sRef = db.collection("stockist_stocks").document(stockId)
                    Triple(groupItems, sRef, tx.get(sRef))
                }

                tx.set(
                    orderRef,
                    mapOf(
                        "ownerUid" to uid,
                        "mrId" to mrStaff.id,
                        "mrName" to mrStaff.displayName,
                        "stockistId" to stockist.id,
                        "stockistName" to stockist.stockistName,
                        "orderDate" to orderDate,
                        "month" to monthKey,
                        "financialYear" to fy,
                        "items" to items.map { it.toMap() },
                        "totalQuantity" to totalQty,
                        "totalAmount" to totalAmount,
                        "status" to "CONFIRMED",
                        "sourceDocumentHash" to sourceDocumentHash,
                        "invoiceNumber" to cleanInvoice,
                        "normalizedInvoiceKey" to normalizedInvoiceKey,
                        "supplierName" to billMetadata.supplierName.trim().take(120),
                        "sourceFileName" to billMetadata.sourceFileName.trim().take(180),
                        "sourcePdfPath" to billMetadata.sourcePdfPath.trim().take(400),
                        "sourceMimeType" to billMetadata.sourceMimeType.trim().take(80),
                        "sourcePageCount" to billMetadata.sourcePageCount.coerceAtLeast(0),
                        "batchSummary" to resolvedBatchSummary.take(200),
                        "remarks" to remarks.trim().take(400),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                for ((groupItems, sRef, snap) in stockDocs) {
                    val sample = groupItems.first()
                    val deltaQty = groupItems.sumOf { it.quantity }
                    val deltaValue = groupItems.sumOf { it.total }
                    val effectiveRate = if (deltaQty > 0L) deltaValue / deltaQty else sample.rate
                    if (snap.exists()) {
                        val openQ = snap.getLong("openingQty") ?: 0L
                        val openV = snap.getDouble("openingValue") ?: 0.0
                        val purQ = (snap.getLong("primaryPurchaseQty") ?: 0L) + deltaQty
                        val purV = (snap.getDouble("primaryPurchaseValue") ?: 0.0) + deltaValue
                        val secQ = snap.getLong("secondarySalesQty") ?: 0L
                        val secV = snap.getDouble("secondarySalesValue") ?: 0.0
                        tx.update(
                            sRef,
                            mapOf(
                                "primaryPurchaseQty" to purQ,
                                "primaryPurchaseValue" to purV,
                                "closingQty" to StockistProductStock.calculateClosingQty(openQ, purQ, secQ),
                                "closingValue" to StockistProductStock.calculateClosing(openV, purV, secV),
                                "unitRate" to effectiveRate,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        tx.set(
                            sRef,
                            mapOf(
                                "ownerUid" to uid,
                                "mrId" to mrStaff.id,
                                "mrName" to mrStaff.displayName,
                                "stockistId" to stockist.id,
                                "stockistName" to stockist.stockistName,
                                "productId" to sample.productId,
                                "packSizeId" to sample.packSizeId,
                                "productCode" to sample.productCode,
                                "productName" to sample.productName,
                                "packSizeLabel" to sample.packSizeLabel,
                                "month" to monthKey,
                                "financialYear" to fy,
                                "openingQty" to 0L,
                                "openingValue" to 0.0,
                                "primaryPurchaseQty" to deltaQty,
                                "primaryPurchaseValue" to deltaValue,
                                "secondarySalesQty" to 0L,
                                "secondarySalesValue" to 0.0,
                                "pobQty" to 0L,
                                "pobValue" to 0.0,
                                "closingQty" to deltaQty,
                                "closingValue" to deltaValue,
                                "unitRate" to effectiveRate,
                                "carriedForwardFromMonth" to "",
                                "lastSaleDate" to "",
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }.await()

            Result.success(orderRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "primary_orders")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // SECTION 7: EXTENDED DOCTOR CRM + APPROVAL WORKFLOW + BULK IMPORT
    // -------------------------------------------------------------------------

    suspend fun saveDoctorExtended(
        existingId: String?,
        mrStaff: MrStaff,
        doctorName: String,
        clinicName: String,
        specialty: String,
        phone: String,
        address: String,
        city: String,
        area: String,
        route: String,
        gpsLat: Double,
        gpsLng: Double,
        isAdmin: Boolean
    ): Result<String> {
        val path = if (existingId.isNullOrBlank()) "doctors" else "doctors/$existingId"
        return try {
            val uid = requireUserId()
            val cleanName = doctorName.trim().take(120)
            val cleanClinic = clinicName.trim().take(120)
            val cleanSpecialty = specialty.trim().take(100).ifBlank { "General Ayurveda" }
            val cleanPhone = phone.trim().take(20)
            val cleanRoute = route.trim().take(100)
            val cleanCity = city.trim().take(80)
            val cleanArea = area.trim().take(80)
            val cleanAddr = address.trim().take(240)
            val locationFallback = listOf(cleanArea, cleanCity).filter { it.isNotBlank() }.joinToString(", ")
                .ifBlank { cleanRoute.ifBlank { cleanClinic.ifBlank { "Clinic" } } }

            require(cleanName.length >= 2) { "Doctor name is required." }

            if (existingId.isNullOrBlank()) {
                // Prevent duplicates by MR + normalized doctor name + phone/clinic
                val existingSnap = db.collection("doctors")
                    .whereEqualTo("mrId", mrStaff.id)
                    .get()
                    .await()
                val existingDoctors = existingSnap.toObjects(Doctor::class.java)
                val normName = normalizeIdentifierKey(cleanName)
                val normPhone = cleanPhone.filter { it.isDigit() }.takeLast(10)
                val dup = existingDoctors.any { doc ->
                    val nameMatch = normalizeIdentifierKey(doc.doctorName) == normName
                    val phoneMatch = normPhone.length >= 10 && doc.phone.filter { it.isDigit() }.takeLast(10) == normPhone
                    val clinicMatch = cleanClinic.isNotBlank() && doc.clinicName.equals(cleanClinic, ignoreCase = true)
                    nameMatch && (phoneMatch || clinicMatch || normPhone.isBlank())
                }
                require(!dup) { "Doctor '$cleanName' already exists for ${mrStaff.displayName}." }

                val approval = if (isAdmin) ApprovalStatus.APPROVED.name else ApprovalStatus.PENDING_APPROVAL.name
                val docRef = db.collection("doctors").document()
                val payload = mapOf(
                    "ownerUid" to uid,
                    "mrId" to mrStaff.id,
                    "mrName" to mrStaff.displayName,
                    "doctorName" to cleanName,
                    "location" to locationFallback,
                    "specialty" to cleanSpecialty,
                    "phone" to cleanPhone,
                    "clinicName" to cleanClinic,
                    "address" to cleanAddr,
                    "city" to cleanCity,
                    "area" to cleanArea,
                    "route" to cleanRoute,
                    "gpsLat" to gpsLat,
                    "gpsLng" to gpsLng,
                    "approvalStatus" to approval,
                    "approvedByUid" to if (isAdmin) uid else "",
                    "rejectionReason" to "",
                    "totalVisits" to 0L,
                    "lastVisitDate" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                Result.success(docRef.id)
            } else {
                val updates = hashMapOf<String, Any>(
                    "mrId" to mrStaff.id,
                    "mrName" to mrStaff.displayName,
                    "doctorName" to cleanName,
                    "location" to locationFallback,
                    "specialty" to cleanSpecialty,
                    "phone" to cleanPhone,
                    "clinicName" to cleanClinic,
                    "address" to cleanAddr,
                    "city" to cleanCity,
                    "area" to cleanArea,
                    "route" to cleanRoute,
                    "gpsLat" to gpsLat,
                    "gpsLng" to gpsLng,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (isAdmin) {
                    updates["approvalStatus"] = ApprovalStatus.APPROVED.name
                    updates["approvedByUid"] = uid
                    updates["rejectionReason"] = ""
                }
                db.collection("doctors").document(existingId).update(updates).await()
                Result.success(existingId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun approveOrRejectDoctor(
        doctorId: String,
        approve: Boolean,
        rejectionReason: String = ""
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(isCurrentUserAsm()) { "Only ASM Admin can approve or reject doctors." }
            db.collection("doctors").document(doctorId).update(
                mapOf(
                    "approvalStatus" to if (approve) ApprovalStatus.APPROVED.name else ApprovalStatus.REJECTED.name,
                    "approvedByUid" to uid,
                    "rejectionReason" to if (approve) "" else rejectionReason.trim().take(250),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "doctors/$doctorId")
            Result.failure(e)
        }
    }

    suspend fun logDoctorVisitWithGps(
        doctor: Doctor,
        visitDate: String,
        checkInTime: String,
        route: String,
        remarks: String,
        productsDetailed: String,
        gpsLat: Double,
        gpsLng: Double,
        gpsAccuracyMeters: Double,
        distanceFromDoctorMeters: Double,
        verificationStatus: String,
        exceptionReason: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(doctor.id.isNotBlank()) { "Doctor is required." }
            require(doctor.isApproved) { "Only ASM-approved doctors can be visited." }
            require(visitDate.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) { "Date must be YYYY-MM-DD." }
            require(remarks.isNotBlank()) { "Visit remarks are required." }

            val monthKey = visitDate.substring(0, 7)
            val fy = financialYearForMonth(monthKey)
            val visitRef = db.collection("doctor_visits").document()
            val doctorRef = db.collection("doctors").document(doctor.id)

            val batch = db.batch()
            batch.set(
                visitRef,
                mapOf(
                    "ownerUid" to uid,
                    "mrId" to doctor.mrId,
                    "mrName" to doctor.mrName,
                    "doctorId" to doctor.id,
                    "doctorName" to doctor.doctorName,
                    "visitDate" to visitDate,
                    "remarks" to remarks.trim().take(500),
                    "productsDetailed" to productsDetailed.trim().take(300),
                    "route" to route.trim().take(100),
                    "checkInTime" to checkInTime.trim().take(20),
                    "gpsLat" to gpsLat,
                    "gpsLng" to gpsLng,
                    "gpsAccuracyMeters" to gpsAccuracyMeters,
                    "distanceFromDoctorMeters" to distanceFromDoctorMeters,
                    "verificationStatus" to verificationStatus,
                    "exceptionReason" to exceptionReason.trim().take(300),
                    "exceptionApprovedByUid" to "",
                    "month" to monthKey,
                    "financialYear" to fy,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            // Update doctor's last visit only if verified GPS or immediately approved by ASM
            if (verificationStatus == "VERIFIED_GPS" || verificationStatus == "EXCEPTION_APPROVED") {
                batch.update(
                    doctorRef,
                    mapOf(
                        "totalVisits" to FieldValue.increment(1L),
                        "lastVisitDate" to visitDate,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "doctor_visits")
            Result.failure(e)
        }
    }

    suspend fun decideVisitException(
        visitId: String,
        doctorId: String,
        visitDate: String,
        approve: Boolean
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(isCurrentUserAsm()) { "Only ASM Admin can approve visit exceptions." }
            val batch = db.batch()
            batch.update(
                db.collection("doctor_visits").document(visitId),
                mapOf(
                    "verificationStatus" to if (approve) "EXCEPTION_APPROVED" else "EXCEPTION_REJECTED",
                    "exceptionApprovedByUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (approve && doctorId.isNotBlank()) {
                batch.update(
                    db.collection("doctors").document(doctorId),
                    mapOf(
                        "totalVisits" to FieldValue.increment(1L),
                        "lastVisitDate" to visitDate,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "doctor_visits/$visitId")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // SECTION 8: MR TOUR PROGRAMME
    // -------------------------------------------------------------------------

    suspend fun saveTourProgramme(
        existingId: String?,
        mrStaff: MrStaff,
        monthKey: String,
        hq: String,
        title: String,
        entries: List<TourProgrammeEntry>,
        pdfFileName: String,
        pdfLocalPath: String,
        pdfHash: String,
        remarks: String,
        isAdmin: Boolean
    ): Result<String> {
        val path = if (existingId.isNullOrBlank()) "tour_programmes" else "tour_programmes/$existingId"
        return try {
            val uid = requireUserId()
            require(monthKey.matches(Regex("^\\d{4}-\\d{2}$"))) { "Month must be YYYY-MM." }
            require(hq.isNotBlank()) { "HQ is required." }
            val fy = financialYearForMonth(monthKey)
            val totalVisits = entries.sumOf { it.plannedVisits }
            val status = if (isAdmin) ApprovalStatus.APPROVED.name else ApprovalStatus.PENDING_APPROVAL.name

            val docRef = if (existingId.isNullOrBlank()) {
                db.collection("tour_programmes").document()
            } else {
                db.collection("tour_programmes").document(existingId)
            }
            val payload = hashMapOf<String, Any>(
                "ownerUid" to uid,
                "mrId" to mrStaff.id,
                "mrName" to mrStaff.displayName,
                "month" to monthKey,
                "financialYear" to fy,
                "hq" to hq.trim().take(100),
                "title" to title.trim().take(120).ifBlank { "$monthKey Tour Programme" },
                "entries" to entries.map { it.toMap() },
                "totalPlannedVisits" to totalVisits,
                "pdfFileName" to pdfFileName,
                "pdfLocalPath" to pdfLocalPath,
                "pdfHash" to pdfHash,
                "approvalStatus" to status,
                "approvedByUid" to if (isAdmin) uid else "",
                "approvedByName" to if (isAdmin) (auth.currentUser?.displayName.orEmpty()) else "",
                "rejectionReason" to "",
                "remarks" to remarks.trim().take(400),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existingId.isNullOrBlank()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun approveOrRejectTourProgramme(
        programmeId: String,
        approve: Boolean,
        approverName: String,
        rejectionReason: String = ""
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(isCurrentUserAsm()) { "Only ASM Admin can approve or reject tour programmes." }
            db.collection("tour_programmes").document(programmeId).update(
                mapOf(
                    "approvalStatus" to if (approve) ApprovalStatus.APPROVED.name else ApprovalStatus.REJECTED.name,
                    "approvedByUid" to uid,
                    "approvedByName" to approverName,
                    "rejectionReason" to if (approve) "" else rejectionReason.trim().take(250),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "tour_programmes/$programmeId")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // SECTION 9 & 10: APP SETTINGS (ASM ADMIN ONLY)
    // -------------------------------------------------------------------------

    suspend fun saveAppSettings(
        geofenceRadiusMeters: Double,
        doctorReminderDays: Long,
        nonMovingThresholdDays: Long,
        updatedByName: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(isCurrentUserAsm()) { "Only ASM Admin can change geofence and reminder settings." }
            val safeRadius = geofenceRadiusMeters.coerceIn(25.0, 5000.0)
            val safeReminder = doctorReminderDays.coerceIn(1L, 180L)
            val safeNonMoving = nonMovingThresholdDays.coerceIn(15L, 365L)

            val docRef = db.collection("app_settings").document("global")
            val payload = mapOf(
                "geofenceRadiusMeters" to safeRadius,
                "doctorReminderDays" to safeReminder,
                "nonMovingThresholdDays" to safeNonMoving,
                "updatedByUid" to uid,
                "updatedByName" to updatedByName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "app_settings/global")
            Result.failure(e)
        }
    }
}
