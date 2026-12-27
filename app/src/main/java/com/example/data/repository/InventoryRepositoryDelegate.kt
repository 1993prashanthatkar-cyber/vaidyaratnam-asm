package com.example.data.repository

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.ApprovalStatus
import com.example.data.model.CompanyPurchaseBill
import com.example.data.model.MainStockItem
import com.example.data.model.MrStaff
import com.example.data.model.POB_DISCOUNT_PERCENT
import com.example.data.model.PobLineItem
import com.example.data.model.PobOrder
import com.example.data.model.PurchaseBillItem
import com.example.data.model.ReconciliationDiffStatus
import com.example.data.model.ReconciliationItem
import com.example.data.model.ScannedOrderItem
import com.example.data.model.StockLedgerEntry
import com.example.data.model.StockReconciliation
import com.example.data.model.StockTransactionType
import com.example.data.model.VaidyaratnamCatalog
import com.example.data.model.normalizeStockDocId
import com.example.util.ProductCatalogMatcher
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class InventoryRepositoryDelegate(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun resolveNewDocRef(collectionName: String, clientDocId: String?): DocumentReference =
        if (!clientDocId.isNullOrBlank() &&
            clientDocId.length in 1..128 &&
            clientDocId.matches(VALID_ID_REGEX)
        ) {
            db.collection(collectionName).document(clientDocId)
        } else {
            db.collection(collectionName).document()
        }

    private fun sanitizeLedgerId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128).ifBlank { "tx_${System.currentTimeMillis()}" }

    private fun todayIso(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private suspend fun resolveActorName(uid: String, fallbackName: String): String {
        val cleanFallback = fallbackName.trim().take(120)
        if (cleanFallback.isNotEmpty()) return cleanFallback
        val userSnap = runCatching { db.collection("users").document(uid).get().await() }.getOrNull()
        return userSnap?.getString("name")?.trim()?.take(120)?.ifBlank { null }
            ?: auth.currentUser?.displayName?.trim()?.take(120)?.ifBlank { null }
            ?: "Vaidyaratnam User"
    }

    private fun resolveSkuForPobItem(item: PobLineItem): String {
        if (item.productCode.isNotBlank()) {
            return normalizeStockDocId(item.productCode, item.productName)
        }
        val matched = ProductCatalogMatcher.matchProduct("", item.productName, null).entry
        return normalizeStockDocId(matched?.code.orEmpty(), matched?.name ?: item.productName)
    }

    private fun resolveSkuForCatalog(rawCode: String, productName: String): String {
        if (rawCode.isNotBlank()) {
            return normalizeStockDocId(rawCode, productName)
        }
        val matched = ProductCatalogMatcher.matchProduct("", productName, null).entry
        return normalizeStockDocId(matched?.code.orEmpty(), matched?.name ?: productName)
    }

    // --- Real-Time Observers ---

    fun observeMainStock(): Flow<List<MainStockItem>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection(COL_MAIN_STOCK).snapshots()
                .map { snap -> snap.toObjects(MainStockItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, COL_MAIN_STOCK)
                    }
                    throw error
                }
        )
    }

    fun observeStockLedger(isAdmin: Boolean, userMrId: String): Flow<List<StockLedgerEntry>> = flow {
        val uid = requireUserId()
        val query = if (isAdmin) {
            db.collection(COL_STOCK_LEDGER)
        } else {
            db.collection(COL_STOCK_LEDGER).whereEqualTo("mrId", userMrId)
        }
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(StockLedgerEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, COL_STOCK_LEDGER)
                    }
                    throw error
                }
        )
    }

    fun observePurchaseBills(isAdmin: Boolean): Flow<List<CompanyPurchaseBill>> {
        if (!isAdmin) return flowOf(emptyList())
        return flow {
            val uid = requireUserId()
            emitAll(
                db.collection(COL_PURCHASE_BILLS).snapshots()
                    .map { snap -> snap.toObjects(CompanyPurchaseBill::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val exceptionToLog = firestoreError ?: (error as? Exception)
                        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                            handleFirestoreError(exceptionToLog, OperationType.LIST, COL_PURCHASE_BILLS)
                        }
                        throw error
                    }
            )
        }
    }

    fun observeStockReconciliations(isAdmin: Boolean): Flow<List<StockReconciliation>> {
        if (!isAdmin) return flowOf(emptyList())
        return flow {
            val uid = requireUserId()
            emitAll(
                db.collection(COL_RECONCILIATIONS).snapshots()
                    .map { snap -> snap.toObjects(StockReconciliation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val exceptionToLog = firestoreError ?: (error as? Exception)
                        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                            handleFirestoreError(exceptionToLog, OperationType.LIST, COL_RECONCILIATIONS)
                        }
                        throw error
                    }
            )
        }
    }

    // --- Transactional POB Creation / Edit / Scan Confirmation / Cancellation ---

    suspend fun savePobOrderTransactional(
        existingId: String?,
        mrStaff: MrStaff,
        orderDate: String,
        partyName: String,
        items: List<PobLineItem>,
        remarks: String,
        clientDocId: String? = null,
        stockistId: String = "",
        stockistName: String = ""
    ): Result<String> {
        val path = if (existingId.isNullOrBlank()) COL_POB_ORDERS else "$COL_POB_ORDERS/$existingId"
        return try {
            val uid = requireUserId()
            val cleanDate = orderDate.trim()
            require(cleanDate.matches(DATE_REGEX)) { "Order date must be YYYY-MM-DD" }
            val monthKey = cleanDate.substring(0, 7)
            val cleanParty = partyName.trim().take(150)
            require(cleanParty.length >= 2) { "Party / Pharmacy / Clinic name is required" }
            require(items.isNotEmpty() && items.size <= 30) { "Add between 1 and 30 products" }

            val actorName = resolveActorName(uid, mrStaff.displayName)
            val pobRef = if (!existingId.isNullOrBlank()) {
                db.collection(COL_POB_ORDERS).document(existingId)
            } else {
                resolveNewDocRef(COL_POB_ORDERS, clientDocId)
            }
            val orderId = pobRef.id

            val resolvedInputs = items.map { raw ->
                val sku = resolveSkuForPobItem(raw)
                PobLineItem.calculate(
                    productName = raw.productName.trim().take(120),
                    quantity = raw.quantity.toInt(),
                    mrp = raw.mrp,
                    productCode = sku,
                    ptr = raw.ptr,
                    paidQuantity = raw.billedQuantity.toInt(),
                    freeQuantity = if (raw.paidQuantity >= 0L) raw.freeQuantity.toInt() else 0
                ).copy(
                    productId = raw.productId,
                    packSizeId = raw.packSizeId,
                    packSizeLabel = raw.packSizeLabel,
                    rate = raw.rate
                )
            }

            val newQtyBySku = linkedMapOf<String, Long>()
            resolvedInputs.forEach { item ->
                newQtyBySku[item.productCode] = (newQtyBySku[item.productCode] ?: 0L) + item.stockQuantity
            }

            val editNonce = System.currentTimeMillis().toString()

            db.runTransaction { tx ->
                // Phase 1: ALL reads before any writes
                val existingSnap = tx.get(pobRef)
                val existingOrder = if (existingSnap.exists()) {
                    existingSnap.toObject(PobOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else {
                    null
                }

                // Idempotency guard for new clientDocId replay
                if (existingId.isNullOrBlank() && existingOrder != null && existingOrder.stockDeducted) {
                    return@runTransaction orderId
                }

                if (existingOrder != null && existingOrder.isCancelled()) {
                    throw IllegalStateException("Cancelled POB orders cannot be edited.")
                }

                val oldQtyBySku = linkedMapOf<String, Long>()
                if (existingOrder != null && existingOrder.stockDeducted && !existingOrder.stockReversed) {
                    existingOrder.items.forEach { oldItem ->
                        val sku = resolveSkuForPobItem(oldItem)
                        oldQtyBySku[sku] = (oldQtyBySku[sku] ?: 0L) + oldItem.stockQuantity.coerceAtLeast(0L)
                    }
                }

                val allSkus = (newQtyBySku.keys + oldQtyBySku.keys).distinct()
                val stockRefs = allSkus.associateWith { sku -> db.collection(COL_MAIN_STOCK).document(sku) }
                val stockSnaps = stockRefs.mapValues { (_, ref) -> tx.get(ref) }

                // Phase 2: Validate stock availability and prepare snapshots
                val runningOpening = mutableMapOf<String, Long>()
                val runningClosing = mutableMapOf<String, Long>()
                val existingStockItems = mutableMapOf<String, MainStockItem>()

                for (sku in allSkus) {
                    val snap = stockSnaps[sku] ?: continue
                    if (!snap.exists()) continue
                    val stock = snap.toObject(MainStockItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: continue
                    existingStockItems[sku] = stock

                    val oldQty = oldQtyBySku[sku] ?: 0L
                    val newQty = newQtyBySku[sku] ?: 0L
                    val netDelta = newQty - oldQty // > 0 means deduct more, < 0 means return/reverse
                    val beforeAvail = stock.availableStock
                    val afterAvail = beforeAvail - netDelta

                    if (netDelta > 0 && afterAvail < 0L) {
                        throw IllegalStateException(
                            "Insufficient Main Stock for ${stock.productName} ($sku): Available $beforeAvail, Requested $netDelta."
                        )
                    }
                    runningOpening[sku] = beforeAvail + oldQty // original stock before this order
                    runningClosing[sku] = afterAvail
                }

                // Build line-by-line stock snapshots. For repeated SKUs, each line
                // must show the balance after that line, not the order's final balance.
                val lineRunningBalance = runningOpening.toMutableMap()
                val enrichedItems = resolvedInputs.map { item ->
                    val sku = item.productCode
                    val stock = existingStockItems[sku]
                    if (stock != null) {
                        val openingSnap = runningOpening[sku] ?: stock.availableStock
                        val beforeLine = lineRunningBalance[sku] ?: stock.availableStock
                        val afterLine = beforeLine - item.stockQuantity
                        lineRunningBalance[sku] = afterLine
                        item.copy(
                            openingStockSnapshot = openingSnap.coerceAtLeast(0L),
                            remainingStockSnapshot = afterLine.coerceAtLeast(0L)
                        )
                    } else {
                        item
                    }
                }

                val totalGross = enrichedItems.sumOf { it.grossAmount }
                val totalDiscount = enrichedItems.sumOf { it.discountAmount }
                val totalNet = enrichedItems.sumOf { it.netAmount }
                val cleanRemarks = remarks.trim().take(500)
                val anyStockTouched = existingStockItems.isNotEmpty()

                // Write POB document FIRST / within same transaction
                val fy = com.example.data.model.financialYearForMonth(monthKey)
                val cleanStockistId = stockistId.trim().take(120)
                val cleanStockistName = stockistName.trim().take(150)
                if (!existingSnap.exists()) {
                    val payload = hashMapOf<String, Any>(
                        "ownerUid" to uid,
                        "mrId" to mrStaff.id,
                        "mrName" to mrStaff.displayName,
                        "orderDate" to cleanDate,
                        "monthKey" to monthKey,
                        "partyName" to cleanParty,
                        "items" to enrichedItems.map { it.toMap() },
                        "totalGrossAmount" to totalGross,
                        "discountPercent" to POB_DISCOUNT_PERCENT,
                        "totalDiscountAmount" to totalDiscount,
                        "totalNetAmount" to totalNet,
                        "status" to "CONFIRMED",
                        "stockDeducted" to anyStockTouched,
                        "stockReversed" to false,
                        "confirmedAt" to FieldValue.serverTimestamp(),
                        "remarks" to cleanRemarks,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (fy.isNotBlank()) payload["financialYear"] = fy
                    if (cleanStockistId.isNotBlank()) payload["stockistId"] = cleanStockistId
                    if (cleanStockistName.isNotBlank()) payload["stockistName"] = cleanStockistName
                    tx.set(pobRef, payload)
                } else {
                    val updates = mutableMapOf<String, Any>(
                        "mrId" to mrStaff.id,
                        "mrName" to mrStaff.displayName,
                        "orderDate" to cleanDate,
                        "monthKey" to monthKey,
                        "partyName" to cleanParty,
                        "items" to enrichedItems.map { it.toMap() },
                        "totalGrossAmount" to totalGross,
                        "discountPercent" to POB_DISCOUNT_PERCENT,
                        "totalDiscountAmount" to totalDiscount,
                        "totalNetAmount" to totalNet,
                        "status" to "CONFIRMED",
                        "stockDeducted" to (anyStockTouched || existingOrder?.stockDeducted == true),
                        "stockReversed" to false,
                        "remarks" to cleanRemarks,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (fy.isNotBlank()) updates["financialYear"] = fy
                    if (cleanStockistId.isNotBlank()) updates["stockistId"] = cleanStockistId
                    if (cleanStockistName.isNotBlank()) updates["stockistName"] = cleanStockistName
                    if (existingOrder?.confirmedAt == null) {
                        updates["confirmedAt"] = FieldValue.serverTimestamp()
                    }
                    tx.update(pobRef, updates)
                }

                // Update main_stock & append immutable stock_ledger entries for netDelta != 0
                for (sku in allSkus) {
                    val stock = existingStockItems[sku] ?: continue
                    val oldQty = oldQtyBySku[sku] ?: 0L
                    val newQty = newQtyBySku[sku] ?: 0L
                    val netDelta = newQty - oldQty
                    if (netDelta == 0L) continue

                    val isDeduction = netDelta > 0L
                    val txType = if (isDeduction) StockTransactionType.POB_DEDUCTION else StockTransactionType.POB_REVERSAL
                    val txId = if (existingSnap.exists()) {
                        sanitizeLedgerId("pob_edit_${orderId}_${sku}_$editNonce")
                    } else {
                        sanitizeLedgerId("pob_ded_${orderId}_$sku")
                    }
                    val beforeAvail = stock.availableStock
                    val afterAvail = beforeAvail - netDelta
                    val quantityChange = -netDelta // Negative for deduction, positive for reversal
                    val newTotalPobDeducted = (stock.totalPobDeductedQty + netDelta).coerceAtLeast(0L)

                    val stockRef = stockRefs.getValue(sku)
                    tx.update(
                        stockRef,
                        mapOf(
                            "availableStock" to afterAvail,
                            "totalPobDeductedQty" to newTotalPobDeducted,
                            "lastTransactionId" to txId,
                            "lastTransactionType" to txType.name,
                            "lastReferenceId" to orderId,
                            "updatedByUid" to uid,
                            "updatedByName" to actorName,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )

                    val ledgerRef = db.collection(COL_STOCK_LEDGER).document(txId)
                    tx.set(
                        ledgerRef,
                        buildLedgerPayload(
                            productCode = sku,
                            productName = stock.productName,
                            transactionType = txType,
                            referenceId = orderId,
                            referenceType = "POB",
                            mrId = mrStaff.id,
                            mrName = mrStaff.displayName,
                            partyOrSupplierName = cleanParty,
                            openingBalance = beforeAvail,
                            quantityChange = quantityChange,
                            closingBalance = afterAvail,
                            // For a new order this is its free quantity; on edits it is
                            // the absolute free-quantity movement associated with this SKU.
                            freeQtyIncluded = kotlin.math.abs(
                                (resolvedInputs.filter { it.productCode == sku }.sumOf { it.freeQuantity }) -
                                    (existingOrder?.items.orEmpty()
                                        .filter { resolveSkuForPobItem(it) == sku }
                                        .sumOf { it.freeQuantity })
                            ),
                            performedByUid = uid,
                            performedByName = actorName,
                            transactionDate = cleanDate,
                            monthKey = monthKey,
                            remarks = if (isDeduction) "POB confirmed for $cleanParty" else "POB quantity reduced/adjusted for $cleanParty"
                        )
                    )
                }

                orderId
            }.await()

            Result.success(orderId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveScannedOrderWithPobTransactional(
        mrStaff: MrStaff,
        uploadedByName: String,
        uploadedByEmail: String,
        uploadDate: String,
        orderDate: String,
        partyName: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<ScannedOrderItem>,
        remarks: String,
        allowDuplicate: Boolean,
        clientDocId: String?
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val cleanOrderDate = orderDate.trim()
            val cleanUpload = uploadDate.trim()
            require(cleanOrderDate.matches(DATE_REGEX) && cleanUpload.matches(DATE_REGEX)) {
                "Dates must follow YYYY-MM-DD format"
            }
            val cleanParty = partyName.trim().take(150)
            require(cleanParty.length >= 2) { "Party / Pharmacy name is required" }
            require(items.isNotEmpty() && items.size <= 30) { "Add between 1 and 30 order products" }

            if (!allowDuplicate && documentHash.isNotBlank()) {
                val existingScanSnap = db.collection(ScannerRepositoryDelegate.COLLECTION_ORDER_DOCS)
                    .whereEqualTo("mrId", mrStaff.id)
                    .whereEqualTo("documentHash", documentHash)
                    .limit(1)
                    .get()
                    .await()
                if (!existingScanSnap.isEmpty) {
                    throw IllegalStateException("Duplicate document detected: this order has already been saved.")
                }
            }

            val scanDocRef = resolveNewDocRef(ScannerRepositoryDelegate.COLLECTION_ORDER_DOCS, clientDocId)
            val pobDocId = clientDocId?.let { "pob_${it.take(100)}" }
            val pobDocRef = resolveNewDocRef(COL_POB_ORDERS, pobDocId)
            val pobOrderId = pobDocRef.id
            val actorName = resolveActorName(uid, uploadedByName.ifBlank { mrStaff.displayName })

            val normalizedOrderItems = items.map { item ->
                val resolvedCode = resolveSkuForCatalog(
                    rawCode = item.matchedProductCode.ifBlank { item.productCode },
                    productName = item.matchedProductName.ifBlank { item.productName }
                )
                ScannedOrderItem.calculate(
                    productCode = item.productCode.trim().take(40).ifBlank { resolvedCode },
                    productName = item.productName.trim().take(120),
                    matchedProductCode = item.matchedProductCode.trim().take(40).ifBlank { resolvedCode },
                    matchedProductName = item.matchedProductName.trim().take(120),
                    quantity = item.quantity,
                    mrp = item.mrp,
                    ptr = item.ptr,
                    matchConfidence = item.matchConfidence,
                    verified = true
                )
            }

            val basePobItems = normalizedOrderItems.map { item ->
                val label = if (item.matchedProductName.isNotBlank()) item.matchedProductName else item.productName
                val sku = resolveSkuForCatalog(
                    rawCode = item.matchedProductCode.ifBlank { item.productCode },
                    productName = label
                )
                PobLineItem.calculate(
                    productName = label.take(120),
                    quantity = item.quantity.toInt(),
                    mrp = item.mrp,
                    productCode = sku,
                    ptr = item.ptr
                )
            }

            val qtyBySku = linkedMapOf<String, Long>()
            basePobItems.forEach { item ->
                qtyBySku[item.productCode] = (qtyBySku[item.productCode] ?: 0L) + item.quantity
            }

            val monthKey = cleanOrderDate.substring(0, 7)
            val cleanRemarks = remarks.trim().take(500)
            val pobRemarks = buildString {
                append("Scanned Order (${sourceFileName.take(80)})")
                if (cleanRemarks.isNotBlank()) {
                    append(" • ")
                    append(cleanRemarks)
                }
            }.take(500)

            db.runTransaction { tx ->
                // Phase 1: Reads upfront
                val existingPobSnap = tx.get(pobDocRef)
                if (existingPobSnap.exists()) {
                    val existing = existingPobSnap.toObject(PobOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    if (existing?.stockDeducted == true) {
                        return@runTransaction pobOrderId
                    }
                }

                val stockRefs = qtyBySku.keys.associateWith { sku -> db.collection(COL_MAIN_STOCK).document(sku) }
                val stockSnaps = stockRefs.mapValues { (_, ref) -> tx.get(ref) }

                val existingStockItems = mutableMapOf<String, MainStockItem>()
                for ((sku, qty) in qtyBySku) {
                    val snap = stockSnaps[sku] ?: continue
                    if (!snap.exists()) continue
                    val stock = snap.toObject(MainStockItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: continue
                    if (stock.availableStock < qty) {
                        throw IllegalStateException(
                            "Insufficient Main Stock for ${stock.productName} ($sku): Available ${stock.availableStock}, Ordered $qty."
                        )
                    }
                    existingStockItems[sku] = stock
                }

                val enrichedPobItems = basePobItems.map { item ->
                    val stock = existingStockItems[item.productCode]
                    val reqQty = qtyBySku[item.productCode] ?: item.quantity
                    if (stock != null) {
                        item.copy(
                            openingStockSnapshot = stock.availableStock,
                            remainingStockSnapshot = (stock.availableStock - reqQty).coerceAtLeast(0L)
                        )
                    } else {
                        item
                    }
                }

                val totalGross = enrichedPobItems.sumOf { it.grossAmount }
                val totalDiscount = enrichedPobItems.sumOf { it.discountAmount }
                val totalNet = enrichedPobItems.sumOf { it.netAmount }

                tx.set(
                    pobDocRef,
                    mapOf(
                        "ownerUid" to uid,
                        "mrId" to mrStaff.id,
                        "mrName" to mrStaff.displayName,
                        "orderDate" to cleanOrderDate,
                        "monthKey" to monthKey,
                        "partyName" to cleanParty,
                        "items" to enrichedPobItems.map { it.toMap() },
                        "totalGrossAmount" to totalGross,
                        "discountPercent" to POB_DISCOUNT_PERCENT,
                        "totalDiscountAmount" to totalDiscount,
                        "totalNetAmount" to totalNet,
                        "status" to "CONFIRMED",
                        "stockDeducted" to existingStockItems.isNotEmpty(),
                        "stockReversed" to false,
                        "confirmedAt" to FieldValue.serverTimestamp(),
                        "remarks" to pobRemarks,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    scanDocRef,
                    mapOf(
                        "ownerUid" to uid,
                        "mrId" to mrStaff.id,
                        "mrName" to mrStaff.displayName,
                        "uploadedByName" to uploadedByName.trim().take(120).ifBlank { mrStaff.displayName },
                        "uploadedByEmail" to uploadedByEmail.trim().lowercase().take(150),
                        "uploadDate" to cleanUpload,
                        "orderDate" to cleanOrderDate,
                        "monthKey" to monthKey,
                        "partyName" to cleanParty,
                        "sourceFileName" to sourceFileName.trim().take(200).ifBlank { "order_image" },
                        "sourceMimeType" to sourceMimeType.trim().take(100).ifBlank { "image/jpeg" },
                        "documentHash" to documentHash.take(128).ifBlank { "manual_${scanDocRef.id}" },
                        "items" to normalizedOrderItems.map { it.toMap() },
                        "totalGrossAmount" to totalGross,
                        "totalDiscountAmount" to totalDiscount,
                        "totalNetAmount" to totalNet,
                        "linkedPobOrderId" to pobOrderId,
                        "remarks" to cleanRemarks,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                for ((sku, stock) in existingStockItems) {
                    val qty = qtyBySku[sku] ?: continue
                    if (qty <= 0L) continue
                    val txId = sanitizeLedgerId("pob_ded_${pobOrderId}_$sku")
                    val beforeAvail = stock.availableStock
                    val afterAvail = beforeAvail - qty
                    tx.update(
                        stockRefs.getValue(sku),
                        mapOf(
                            "availableStock" to afterAvail,
                            "totalPobDeductedQty" to (stock.totalPobDeductedQty + qty),
                            "lastTransactionId" to txId,
                            "lastTransactionType" to StockTransactionType.POB_DEDUCTION.name,
                            "lastReferenceId" to pobOrderId,
                            "updatedByUid" to uid,
                            "updatedByName" to actorName,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        db.collection(COL_STOCK_LEDGER).document(txId),
                        buildLedgerPayload(
                            productCode = sku,
                            productName = stock.productName,
                            transactionType = StockTransactionType.POB_DEDUCTION,
                            referenceId = pobOrderId,
                            referenceType = "POB_SCAN",
                            mrId = mrStaff.id,
                            mrName = mrStaff.displayName,
                            partyOrSupplierName = cleanParty,
                            openingBalance = beforeAvail,
                            quantityChange = -qty,
                            closingBalance = afterAvail,
                            freeQtyIncluded = 0L,
                            performedByUid = uid,
                            performedByName = actorName,
                            transactionDate = cleanOrderDate,
                            monthKey = monthKey,
                            remarks = "Scanned Order POB confirmed for $cleanParty"
                        )
                    )
                }

                pobOrderId
            }.await()

            Result.success(pobOrderId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "${ScannerRepositoryDelegate.COLLECTION_ORDER_DOCS} + $COL_POB_ORDERS")
            Result.failure(e)
        }
    }

    suspend fun cancelPobOrder(orderId: String, reason: String): Result<Unit> =
        try {
            val uid = requireUserId()
            require(orderId.isNotBlank()) { "Order ID cannot be blank" }
            val cleanReason = reason.trim().take(300).ifBlank { "Order cancelled" }
            val actorName = resolveActorName(uid, "")
            val pobRef = db.collection(COL_POB_ORDERS).document(orderId)
            val txDate = todayIso()
            val txMonth = txDate.substring(0, 7)

            db.runTransaction { tx ->
                val pobSnap = tx.get(pobRef)
                if (!pobSnap.exists()) {
                    throw IllegalStateException("POB order not found.")
                }
                val order = pobSnap.toObject(PobOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Unable to read POB order.")
                if (order.isCancelled() || order.stockReversed) {
                    return@runTransaction
                }

                val qtyBySku = linkedMapOf<String, Long>()
                if (order.stockDeducted) {
                    order.items.forEach { item ->
                        val sku = resolveSkuForPobItem(item)
                        qtyBySku[sku] = (qtyBySku[sku] ?: 0L) + item.quantity.coerceAtLeast(0L)
                    }
                }

                val stockRefs = qtyBySku.keys.associateWith { sku -> db.collection(COL_MAIN_STOCK).document(sku) }
                val stockSnaps = stockRefs.mapValues { (_, ref) -> tx.get(ref) }

                tx.update(
                    pobRef,
                    mapOf(
                        "status" to "CANCELLED",
                        "stockReversed" to true,
                        "cancelledReason" to cleanReason,
                        "cancelledByUid" to uid,
                        "cancelledAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                for ((sku, qty) in qtyBySku) {
                    if (qty <= 0L) continue
                    val snap = stockSnaps[sku] ?: continue
                    if (!snap.exists()) continue
                    val stock = snap.toObject(MainStockItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: continue
                    val txId = sanitizeLedgerId("pob_rev_${orderId}_$sku")
                    val beforeAvail = stock.availableStock
                    val afterAvail = beforeAvail + qty
                    val newTotalPobDeducted = (stock.totalPobDeductedQty - qty).coerceAtLeast(0L)

                    tx.update(
                        stockRefs.getValue(sku),
                        mapOf(
                            "availableStock" to afterAvail,
                            "totalPobDeductedQty" to newTotalPobDeducted,
                            "lastTransactionId" to txId,
                            "lastTransactionType" to StockTransactionType.POB_REVERSAL.name,
                            "lastReferenceId" to orderId,
                            "updatedByUid" to uid,
                            "updatedByName" to actorName,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        db.collection(COL_STOCK_LEDGER).document(txId),
                        buildLedgerPayload(
                            productCode = sku,
                            productName = stock.productName,
                            transactionType = StockTransactionType.POB_REVERSAL,
                            referenceId = orderId,
                            referenceType = "POB_CANCEL",
                            mrId = order.mrId,
                            mrName = order.mrName,
                            partyOrSupplierName = order.partyName,
                            openingBalance = beforeAvail,
                            quantityChange = qty,
                            closingBalance = afterAvail,
                            freeQtyIncluded = 0L,
                            performedByUid = uid,
                            performedByName = actorName,
                            transactionDate = txDate,
                            monthKey = txMonth,
                            remarks = "Cancelled: $cleanReason"
                        )
                    )
                }
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "$COL_POB_ORDERS/$orderId")
            Result.failure(e)
        }

    suspend fun deletePobOrderSafely(orderId: String): Result<Unit> =
        try {
            requireUserId()
            require(orderId.isNotBlank()) { "Order ID cannot be blank" }
            val pobRef = db.collection(COL_POB_ORDERS).document(orderId)
            val snap = pobRef.get().await()
            if (snap.exists()) {
                val order = snap.toObject(PobOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                // Reverse stock cleanly via transaction BEFORE deleting so Firestore rules' existsAfter check succeeds
                if (order != null && order.stockDeducted && !order.stockReversed && !order.isCancelled()) {
                    val cancelRes = cancelPobOrder(orderId, "Order deleted (stock restored)")
                    if (cancelRes.isFailure) return cancelRes
                }
                pobRef.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "$COL_POB_ORDERS/$orderId")
            Result.failure(e)
        }

    // --- ASM Admin: Main Stock Opening & Catalog Initialization ---

    suspend fun initializeCatalogOpeningStock(defaultOpeningQty: Long = 0L): Result<Int> =
        try {
            val uid = requireUserId()
            val actorName = resolveActorName(uid, "")
            val safeOpening = defaultOpeningQty.coerceIn(0L, 1_000_000L)
            val txDate = todayIso()
            val monthKey = txDate.substring(0, 7)

            val existingSnap = db.collection(COL_MAIN_STOCK).get().await()
            val existingIds = existingSnap.documents.map { it.id }.toSet()
            val missingProducts = VaidyaratnamCatalog.products.filter { prod ->
                normalizeStockDocId(prod.code, prod.name) !in existingIds
            }
            if (missingProducts.isEmpty()) {
                return Result.success(0)
            }

            val batch = db.batch()
            missingProducts.forEach { prod ->
                val sku = normalizeStockDocId(prod.code, prod.name)
                val txId = sanitizeLedgerId("init_${sku}_${System.currentTimeMillis()}")
                val ptr = prod.mrp * (1.0 - POB_DISCOUNT_PERCENT / 100.0)
                val stockRef = db.collection(COL_MAIN_STOCK).document(sku)
                batch.set(
                    stockRef,
                    mapOf(
                        "productCode" to sku,
                        "productName" to prod.name.take(120),
                        "category" to prod.category.take(60),
                        "packSize" to "",
                        "openingStock" to safeOpening,
                        "totalPurchasedQty" to 0L,
                        "totalPobDeductedQty" to 0L,
                        "totalAdjustedQty" to 0L,
                        "availableStock" to safeOpening,
                        "lowStockThreshold" to 15L,
                        "unitMrp" to prod.mrp,
                        "unitPtr" to ptr,
                        "lastTransactionId" to txId,
                        "lastTransactionType" to StockTransactionType.OPENING_STOCK.name,
                        "lastReferenceId" to sku,
                        "updatedByUid" to uid,
                        "updatedByName" to actorName,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection(COL_STOCK_LEDGER).document(txId),
                    buildLedgerPayload(
                        productCode = sku,
                        productName = prod.name.take(120),
                        transactionType = StockTransactionType.OPENING_STOCK,
                        referenceId = sku,
                        referenceType = "OPENING_STOCK",
                        mrId = "",
                        mrName = "",
                        partyOrSupplierName = "Vaidyaratnam Master Catalog",
                        openingBalance = 0L,
                        quantityChange = safeOpening,
                        closingBalance = safeOpening,
                        freeQtyIncluded = 0L,
                        performedByUid = uid,
                        performedByName = actorName,
                        transactionDate = txDate,
                        monthKey = monthKey,
                        remarks = "Catalog product initialized in Main Stock"
                    )
                )
            }
            batch.commit().await()
            Result.success(missingProducts.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, COL_MAIN_STOCK)
            Result.failure(e)
        }

    suspend fun upsertMainStockOpening(
        productCode: String,
        productName: String,
        category: String,
        packSize: String,
        stockQty: Long,
        lowStockThreshold: Long,
        unitMrp: Double,
        unitPtr: Double,
        remarks: String
    ): Result<Unit> =
        try {
            val uid = requireUserId()
            val cleanName = productName.trim().take(120)
            require(cleanName.length >= 2) { "Product name is required" }
            val sku = normalizeStockDocId(productCode, cleanName)
            val safeQty = stockQty.coerceIn(0L, 10_000_000L)
            val safeThreshold = lowStockThreshold.coerceIn(0L, 1_000_000L)
            val safeMrp = unitMrp.coerceIn(0.0, 1_000_000.0)
            val safePtr = if (unitPtr > 0.0) unitPtr.coerceIn(0.0, 1_000_000.0) else safeMrp * (1.0 - POB_DISCOUNT_PERCENT / 100.0)
            val actorName = resolveActorName(uid, "")
            val txDate = todayIso()
            val monthKey = txDate.substring(0, 7)
            val txId = sanitizeLedgerId("manual_${sku}_${System.currentTimeMillis()}")
            val stockRef = db.collection(COL_MAIN_STOCK).document(sku)

            db.runTransaction { tx ->
                val snap = tx.get(stockRef)
                if (!snap.exists()) {
                    tx.set(
                        stockRef,
                        mapOf(
                            "productCode" to sku,
                            "productName" to cleanName,
                            "category" to category.trim().take(60),
                            "packSize" to packSize.trim().take(40),
                            "openingStock" to safeQty,
                            "totalPurchasedQty" to 0L,
                            "totalPobDeductedQty" to 0L,
                            "totalAdjustedQty" to 0L,
                            "availableStock" to safeQty,
                            "lowStockThreshold" to safeThreshold,
                            "unitMrp" to safeMrp,
                            "unitPtr" to safePtr,
                            "lastTransactionId" to txId,
                            "lastTransactionType" to StockTransactionType.OPENING_STOCK.name,
                            "lastReferenceId" to sku,
                            "updatedByUid" to uid,
                            "updatedByName" to actorName,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        db.collection(COL_STOCK_LEDGER).document(txId),
                        buildLedgerPayload(
                            productCode = sku,
                            productName = cleanName,
                            transactionType = StockTransactionType.OPENING_STOCK,
                            referenceId = sku,
                            referenceType = "OPENING_STOCK",
                            mrId = "",
                            mrName = "",
                            partyOrSupplierName = "Opening Balance",
                            openingBalance = 0L,
                            quantityChange = safeQty,
                            closingBalance = safeQty,
                            freeQtyIncluded = 0L,
                            performedByUid = uid,
                            performedByName = actorName,
                            transactionDate = txDate,
                            monthKey = monthKey,
                            remarks = remarks.trim().take(500).ifBlank { "Opening stock configured by ASM Admin" }
                        )
                    )
                } else {
                    val existing = snap.toObject(MainStockItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: throw IllegalStateException("Unable to read existing stock record")
                    val beforeAvail = existing.availableStock
                    val delta = safeQty - beforeAvail
                    val txType = if (delta != 0L) StockTransactionType.STOCK_ADJUSTMENT else StockTransactionType.fromString(existing.lastTransactionType)
                    val newAdjusted = existing.totalAdjustedQty + delta

                    tx.update(
                        stockRef,
                        mapOf(
                            "productName" to cleanName,
                            "category" to category.trim().take(60),
                            "packSize" to packSize.trim().take(40),
                            "totalAdjustedQty" to newAdjusted,
                            "availableStock" to safeQty,
                            "lowStockThreshold" to safeThreshold,
                            "unitMrp" to safeMrp,
                            "unitPtr" to safePtr,
                            "lastTransactionId" to if (delta != 0L) txId else existing.lastTransactionId,
                            "lastTransactionType" to txType.name,
                            "lastReferenceId" to sku,
                            "updatedByUid" to uid,
                            "updatedByName" to actorName,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    if (delta != 0L) {
                        tx.set(
                            db.collection(COL_STOCK_LEDGER).document(txId),
                            buildLedgerPayload(
                                productCode = sku,
                                productName = cleanName,
                                transactionType = StockTransactionType.STOCK_ADJUSTMENT,
                                referenceId = sku,
                                referenceType = "MANUAL_EDIT",
                                mrId = "",
                                mrName = "",
                                partyOrSupplierName = "Manual Stock Update",
                                openingBalance = beforeAvail,
                                quantityChange = delta,
                                closingBalance = safeQty,
                                freeQtyIncluded = 0L,
                                performedByUid = uid,
                                performedByName = actorName,
                                transactionDate = txDate,
                                monthKey = monthKey,
                                remarks = remarks.trim().take(500).ifBlank { "Manual Main Stock update by ASM Admin" }
                            )
                        )
                    }
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "$COL_MAIN_STOCK/$productCode")
            Result.failure(e)
        }

    // --- ASM Admin: Company Purchase Bills (Upload Pending -> Approve Adds Stock) ---

    suspend fun uploadCompanyPurchaseBill(
        uploadedByName: String,
        uploadedByEmail: String,
        billDate: String,
        supplierName: String,
        invoiceNumber: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<PurchaseBillItem>,
        remarks: String,
        allowDuplicate: Boolean = false,
        clientDocId: String? = null
    ): Result<String> =
        try {
            val uid = requireUserId()
            val cleanBillDate = billDate.trim()
            require(cleanBillDate.matches(DATE_REGEX)) { "Bill date must be YYYY-MM-DD" }
            val cleanSupplier = supplierName.trim().take(150)
            require(cleanSupplier.length >= 2) { "Supplier / Company name is required" }
            val cleanInvoice = invoiceNumber.trim().take(80)
            require(cleanInvoice.isNotEmpty()) { "Invoice / Bill number is required" }
            require(items.isNotEmpty() && items.size <= 100) { "Add between 1 and 100 purchase bill items" }

            if (!allowDuplicate && documentHash.isNotBlank()) {
                val dupSnap = db.collection(COL_PURCHASE_BILLS)
                    .whereEqualTo("documentHash", documentHash)
                    .limit(1)
                    .get()
                    .await()
                if (!dupSnap.isEmpty) {
                    throw IllegalStateException("Duplicate Purchase Bill detected: this invoice file was already uploaded.")
                }
            }

            val normalizedItems = items.map { raw ->
                val resolvedName = raw.matchedProductName.ifBlank { raw.productName }.trim().take(120)
                val sku = resolveSkuForCatalog(
                    rawCode = raw.matchedProductCode.ifBlank { raw.productCode },
                    productName = resolvedName
                )
                PurchaseBillItem.create(
                    productCode = sku,
                    productName = raw.productName.trim().take(120).ifBlank { resolvedName },
                    matchedProductCode = sku,
                    matchedProductName = resolvedName.ifBlank { raw.productName.trim().take(120) },
                    packSize = raw.packSize.trim().take(40),
                    purchaseQty = raw.purchaseQty,
                    freeQty = raw.freeQty,
                    unitMrp = raw.unitMrp,
                    unitPtr = raw.unitPtr,
                    lineAmount = raw.lineAmount
                )
            }

            val totalPurchase = normalizedItems.sumOf { it.purchaseQty }.coerceIn(0L, 10_000_000L)
            val totalFree = normalizedItems.sumOf { it.freeQty }.coerceIn(0L, 10_000_000L)
            val totalQty = (totalPurchase + totalFree).coerceIn(1L, 20_000_000L)
            val totalAmount = normalizedItems.sumOf { it.lineAmount }.coerceIn(0.0, 100_000_000.0)
            val uploadDate = todayIso()
            val billRef = resolveNewDocRef(COL_PURCHASE_BILLS, clientDocId)

            val payload = mapOf(
                "ownerUid" to uid,
                "uploadedByName" to uploadedByName.trim().take(120).ifBlank { "ASM Admin" },
                "uploadedByEmail" to uploadedByEmail.trim().lowercase().take(150),
                "uploadDate" to uploadDate,
                "billDate" to cleanBillDate,
                "monthKey" to cleanBillDate.substring(0, 7),
                "supplierName" to cleanSupplier,
                "invoiceNumber" to cleanInvoice,
                "sourceFileName" to sourceFileName.trim().take(200).ifBlank { "purchase_bill" },
                "sourceMimeType" to sourceMimeType.trim().take(100).ifBlank { "image/jpeg" },
                "documentHash" to documentHash.take(128).ifBlank { "manual_${billRef.id}" },
                "items" to normalizedItems.map { it.toMap() },
                "totalPurchaseQty" to totalPurchase,
                "totalFreeQty" to totalFree,
                "totalQuantity" to totalQty,
                "totalAmount" to totalAmount,
                "approvalStatus" to ApprovalStatus.PENDING_APPROVAL.name,
                "stockApplied" to false,
                "remarks" to remarks.trim().take(500),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            billRef.set(payload).await()
            Result.success(billRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, COL_PURCHASE_BILLS)
            Result.failure(e)
        }

    suspend fun approveCompanyPurchaseBill(billId: String): Result<Unit> =
        try {
            val uid = requireUserId()
            require(billId.isNotBlank()) { "Purchase bill ID cannot be blank" }
            val actorName = resolveActorName(uid, "ASM Admin")
            val billRef = db.collection(COL_PURCHASE_BILLS).document(billId)

            db.runTransaction { tx ->
                // Phase 1: Read bill + all unique SKU stock docs upfront
                val billSnap = tx.get(billRef)
                if (!billSnap.exists()) throw IllegalStateException("Purchase bill not found.")
                val bill = billSnap.toObject(CompanyPurchaseBill::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Unable to read purchase bill.")
                if (bill.stockApplied || bill.approvalStatus == ApprovalStatus.APPROVED.name) {
                    return@runTransaction
                }
                if (bill.approvalStatus != ApprovalStatus.PENDING_APPROVAL.name) {
                    throw IllegalStateException("Only pending purchase bills can be approved.")
                }

                // Aggregate items by normalized SKU
                val grouped = linkedMapOf<String, AggregatedBillItem>()
                bill.items.forEach { item ->
                    val sku = resolveSkuForCatalog(
                        rawCode = item.matchedProductCode.ifBlank { item.productCode },
                        productName = item.matchedProductName.ifBlank { item.productName }
                    )
                    val prev = grouped[sku]
                    val addPurchase = item.purchaseQty.coerceAtLeast(0L)
                    val addFree = item.freeQty.coerceAtLeast(0L)
                    val addTotal = (addPurchase + addFree).coerceAtLeast(item.totalQty)
                    val prodName = item.matchedProductName.ifBlank { item.productName }.trim().take(120)
                    if (prev == null) {
                        grouped[sku] = AggregatedBillItem(
                            sku = sku,
                            productName = prodName,
                            packSize = item.packSize,
                            purchaseQty = addPurchase,
                            freeQty = addFree,
                            totalQty = addTotal,
                            unitMrp = item.unitMrp,
                            unitPtr = item.unitPtr
                        )
                    } else {
                        grouped[sku] = prev.copy(
                            purchaseQty = prev.purchaseQty + addPurchase,
                            freeQty = prev.freeQty + addFree,
                            totalQty = prev.totalQty + addTotal,
                            unitMrp = if (item.unitMrp > 0.0) item.unitMrp else prev.unitMrp,
                            unitPtr = if (item.unitPtr > 0.0) item.unitPtr else prev.unitPtr
                        )
                    }
                }

                val stockRefs = grouped.keys.associateWith { sku -> db.collection(COL_MAIN_STOCK).document(sku) }
                val stockSnaps = stockRefs.mapValues { (_, ref) -> tx.get(ref) }

                // Phase 2: Update main_stock + write immutable stock_ledger + approve bill
                for ((sku, agg) in grouped) {
                    if (agg.totalQty <= 0L) continue
                    val txId = sanitizeLedgerId("bill_${billId}_$sku")
                    val snap = stockSnaps.getValue(sku)
                    val stockRef = stockRefs.getValue(sku)

                    val beforeAvail: Long
                    val afterAvail: Long
                    if (snap.exists()) {
                        val existing = snap.toObject(MainStockItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?: throw IllegalStateException("Corrupt stock record for $sku")
                        beforeAvail = existing.availableStock
                        afterAvail = beforeAvail + agg.totalQty
                        val mrp = if (agg.unitMrp > 0.0) agg.unitMrp else existing.unitMrp
                        val ptr = if (agg.unitPtr > 0.0) agg.unitPtr else existing.unitPtr
                        tx.update(
                            stockRef,
                            mapOf(
                                "totalPurchasedQty" to (existing.totalPurchasedQty + agg.totalQty),
                                "availableStock" to afterAvail,
                                "unitMrp" to mrp,
                                "unitPtr" to ptr,
                                "lastTransactionId" to txId,
                                "lastTransactionType" to StockTransactionType.COMPANY_PURCHASE.name,
                                "lastReferenceId" to billId,
                                "updatedByUid" to uid,
                                "updatedByName" to actorName,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        beforeAvail = 0L
                        afterAvail = agg.totalQty
                        val mrp = agg.unitMrp.coerceAtLeast(0.0)
                        val ptr = if (agg.unitPtr > 0.0) agg.unitPtr else mrp * (1.0 - POB_DISCOUNT_PERCENT / 100.0)
                        tx.set(
                            stockRef,
                            mapOf(
                                "productCode" to sku,
                                "productName" to agg.productName,
                                "category" to "",
                                "packSize" to agg.packSize.take(40),
                                "openingStock" to 0L,
                                "totalPurchasedQty" to agg.totalQty,
                                "totalPobDeductedQty" to 0L,
                                "totalAdjustedQty" to 0L,
                                "availableStock" to afterAvail,
                                "lowStockThreshold" to 15L,
                                "unitMrp" to mrp,
                                "unitPtr" to ptr,
                                "lastTransactionId" to txId,
                                "lastTransactionType" to StockTransactionType.COMPANY_PURCHASE.name,
                                "lastReferenceId" to billId,
                                "updatedByUid" to uid,
                                "updatedByName" to actorName,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }

                    tx.set(
                        db.collection(COL_STOCK_LEDGER).document(txId),
                        buildLedgerPayload(
                            productCode = sku,
                            productName = agg.productName,
                            transactionType = StockTransactionType.COMPANY_PURCHASE,
                            referenceId = billId,
                            referenceType = "PURCHASE_BILL",
                            mrId = "",
                            mrName = "",
                            partyOrSupplierName = "${bill.supplierName} (Inv ${bill.invoiceNumber})".take(150),
                            openingBalance = beforeAvail,
                            quantityChange = agg.totalQty,
                            closingBalance = afterAvail,
                            freeQtyIncluded = agg.freeQty,
                            performedByUid = uid,
                            performedByName = actorName,
                            transactionDate = bill.billDate,
                            monthKey = bill.monthKey,
                            remarks = "Purchase ${agg.purchaseQty} + Free ${agg.freeQty} approved"
                        )
                    )
                }

                tx.update(
                    billRef,
                    mapOf(
                        "approvalStatus" to ApprovalStatus.APPROVED.name,
                        "stockApplied" to true,
                        "approvedByUid" to uid,
                        "approvedByName" to actorName,
                        "approvedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "$COL_PURCHASE_BILLS/$billId")
            Result.failure(e)
        }

    suspend fun rejectCompanyPurchaseBill(billId: String, reason: String): Result<Unit> =
        try {
            val uid = requireUserId()
            require(billId.isNotBlank()) { "Purchase bill ID cannot be blank" }
            val actorName = resolveActorName(uid, "ASM Admin")
            db.collection(COL_PURCHASE_BILLS).document(billId).update(
                mapOf(
                    "approvalStatus" to ApprovalStatus.REJECTED.name,
                    "stockApplied" to false,
                    "approvedByUid" to uid,
                    "approvedByName" to actorName,
                    "approvedAt" to FieldValue.serverTimestamp(),
                    "rejectedReason" to reason.trim().take(300).ifBlank { "Rejected by ASM Admin" },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "$COL_PURCHASE_BILLS/$billId")
            Result.failure(e)
        }

    // --- ASM Admin: Month-End Stock Statement Reconciliation (Compare First -> Approve Adjusts Stock) ---

    suspend fun uploadStockReconciliation(
        uploadedByName: String,
        uploadedByEmail: String,
        statementDate: String,
        stockistName: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        physicalItems: List<ReconciliationItem>,
        remarks: String,
        allowDuplicate: Boolean = false,
        clientDocId: String? = null
    ): Result<String> =
        try {
            val uid = requireUserId()
            val cleanStmtDate = statementDate.trim()
            require(cleanStmtDate.matches(DATE_REGEX)) { "Statement date must be YYYY-MM-DD" }
            val cleanStockist = stockistName.trim().take(150)
            require(cleanStockist.length >= 2) { "Stockist / Depot name is required" }
            require(physicalItems.isNotEmpty() && physicalItems.size <= 100) { "Add between 1 and 100 stock items" }

            if (!allowDuplicate && documentHash.isNotBlank()) {
                val dupSnap = db.collection(COL_RECONCILIATIONS)
                    .whereEqualTo("documentHash", documentHash)
                    .limit(1)
                    .get()
                    .await()
                if (!dupSnap.isEmpty) {
                    throw IllegalStateException("Duplicate month-end stock statement detected.")
                }
            }

            // Read live Main Stock snapshot to compute accurate System vs Physical comparison WITHOUT modifying Main Stock
            val mainStockSnap = db.collection(COL_MAIN_STOCK).get().await()
            val liveStockMap = mainStockSnap.documents.mapNotNull { doc ->
                doc.toObject(MainStockItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.associateBy { it.productCode }

            val comparedItems = physicalItems.map { raw ->
                val sku = resolveSkuForCatalog(raw.productCode, raw.productName)
                val live = liveStockMap[sku]
                val sysStock = live?.availableStock ?: raw.systemStock
                val cleanName = live?.productName ?: raw.productName.trim().take(120)
                ReconciliationItem.compare(
                    productCode = sku,
                    productName = cleanName,
                    systemStock = sysStock,
                    physicalStock = raw.physicalStock
                )
            }

            val matchedCount = comparedItems.count { it.status == ReconciliationDiffStatus.MATCHED.name }.toLong()
            val shortageCount = comparedItems.count { it.status == ReconciliationDiffStatus.SHORTAGE.name }.toLong()
            val excessCount = comparedItems.count { it.status == ReconciliationDiffStatus.EXCESS.name }.toLong()
            val totalNetDiff = comparedItems.sumOf { it.stockDifference }

            val recRef = resolveNewDocRef(COL_RECONCILIATIONS, clientDocId)
            val payload = mapOf(
                "ownerUid" to uid,
                "uploadedByName" to uploadedByName.trim().take(120).ifBlank { "ASM Admin" },
                "uploadedByEmail" to uploadedByEmail.trim().lowercase().take(150),
                "uploadDate" to todayIso(),
                "statementDate" to cleanStmtDate,
                "monthKey" to cleanStmtDate.substring(0, 7),
                "stockistName" to cleanStockist,
                "sourceFileName" to sourceFileName.trim().take(200).ifBlank { "month_end_stock" },
                "sourceMimeType" to sourceMimeType.trim().take(100).ifBlank { "image/jpeg" },
                "documentHash" to documentHash.take(128).ifBlank { "manual_${recRef.id}" },
                "items" to comparedItems.map { it.toMap() },
                "matchedCount" to matchedCount,
                "shortageCount" to shortageCount,
                "excessCount" to excessCount,
                "totalNetDifference" to totalNetDiff,
                "approvalStatus" to ApprovalStatus.PENDING_APPROVAL.name,
                "stockAdjusted" to false,
                "remarks" to remarks.trim().take(500),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            recRef.set(payload).await()
            Result.success(recRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, COL_RECONCILIATIONS)
            Result.failure(e)
        }

    suspend fun approveStockReconciliation(recId: String): Result<Unit> =
        try {
            val uid = requireUserId()
            require(recId.isNotBlank()) { "Reconciliation ID cannot be blank" }
            val actorName = resolveActorName(uid, "ASM Admin")
            val recRef = db.collection(COL_RECONCILIATIONS).document(recId)

            db.runTransaction { tx ->
                val recSnap = tx.get(recRef)
                if (!recSnap.exists()) throw IllegalStateException("Reconciliation record not found.")
                val rec = recSnap.toObject(StockReconciliation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Unable to read reconciliation record.")
                if (rec.stockAdjusted || rec.approvalStatus == ApprovalStatus.APPROVED.name) {
                    return@runTransaction
                }
                if (rec.approvalStatus != ApprovalStatus.PENDING_APPROVAL.name) {
                    throw IllegalStateException("Only pending reconciliations can be approved.")
                }

                // Deduplicate rows by SKU (last entry wins for closing stock)
                val bySku = linkedMapOf<String, ReconciliationItem>()
                rec.items.forEach { item ->
                    val sku = resolveSkuForCatalog(item.productCode, item.productName)
                    bySku[sku] = item.copy(productCode = sku)
                }

                val stockRefs = bySku.keys.associateWith { sku -> db.collection(COL_MAIN_STOCK).document(sku) }
                val stockSnaps = stockRefs.mapValues { (_, ref) -> tx.get(ref) }

                for ((sku, item) in bySku) {
                    val snap = stockSnaps.getValue(sku)
                    val stockRef = stockRefs.getValue(sku)
                    val targetPhysical = item.physicalStock.coerceAtLeast(0L)
                    val txId = sanitizeLedgerId("adj_${recId}_$sku")

                    val beforeAvail: Long
                    val delta: Long
                    val prodName: String
                    if (snap.exists()) {
                        val existing = snap.toObject(MainStockItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?: throw IllegalStateException("Corrupt stock record for $sku")
                        beforeAvail = existing.availableStock
                        delta = targetPhysical - beforeAvail
                        prodName = existing.productName
                        tx.update(
                            stockRef,
                            mapOf(
                                "availableStock" to targetPhysical,
                                "totalAdjustedQty" to (existing.totalAdjustedQty + delta),
                                "lastTransactionId" to txId,
                                "lastTransactionType" to StockTransactionType.STOCK_ADJUSTMENT.name,
                                "lastReferenceId" to recId,
                                "updatedByUid" to uid,
                                "updatedByName" to actorName,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        beforeAvail = 0L
                        delta = targetPhysical
                        prodName = item.productName.trim().take(120).ifBlank { sku }
                        val catalogProd = ProductCatalogMatcher.matchProduct(sku, prodName, null).entry
                        val mrp = catalogProd?.mrp ?: 0.0
                        val ptr = catalogProd?.ptr ?: (mrp * (1.0 - POB_DISCOUNT_PERCENT / 100.0))
                        tx.set(
                            stockRef,
                            mapOf(
                                "productCode" to sku,
                                "productName" to prodName,
                                "category" to "",
                                "packSize" to (catalogProd?.packSize ?: ""),
                                "openingStock" to 0L,
                                "totalPurchasedQty" to 0L,
                                "totalPobDeductedQty" to 0L,
                                "totalAdjustedQty" to delta,
                                "availableStock" to targetPhysical,
                                "lowStockThreshold" to 15L,
                                "unitMrp" to mrp,
                                "unitPtr" to ptr,
                                "lastTransactionId" to txId,
                                "lastTransactionType" to StockTransactionType.STOCK_ADJUSTMENT.name,
                                "lastReferenceId" to recId,
                                "updatedByUid" to uid,
                                "updatedByName" to actorName,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }

                    if (delta != 0L || !snap.exists()) {
                        tx.set(
                            db.collection(COL_STOCK_LEDGER).document(txId),
                            buildLedgerPayload(
                                productCode = sku,
                                productName = prodName,
                                transactionType = StockTransactionType.STOCK_ADJUSTMENT,
                                referenceId = recId,
                                referenceType = "MONTH_END_RECONCILIATION",
                                mrId = "",
                                mrName = "",
                                partyOrSupplierName = rec.stockistName,
                                openingBalance = beforeAvail,
                                quantityChange = delta,
                                closingBalance = targetPhysical,
                                freeQtyIncluded = 0L,
                                performedByUid = uid,
                                performedByName = actorName,
                                transactionDate = rec.statementDate,
                                monthKey = rec.monthKey,
                                remarks = "Month-end reconciliation (${ReconciliationDiffStatus.fromDifference(delta).label}: $delta)"
                            )
                        )
                    }
                }

                tx.update(
                    recRef,
                    mapOf(
                        "approvalStatus" to ApprovalStatus.APPROVED.name,
                        "stockAdjusted" to true,
                        "approvedByUid" to uid,
                        "approvedByName" to actorName,
                        "approvedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "$COL_RECONCILIATIONS/$recId")
            Result.failure(e)
        }

    suspend fun rejectStockReconciliation(recId: String, reason: String): Result<Unit> =
        try {
            val uid = requireUserId()
            require(recId.isNotBlank()) { "Reconciliation ID cannot be blank" }
            val actorName = resolveActorName(uid, "ASM Admin")
            db.collection(COL_RECONCILIATIONS).document(recId).update(
                mapOf(
                    "approvalStatus" to ApprovalStatus.REJECTED.name,
                    "stockAdjusted" to false,
                    "approvedByUid" to uid,
                    "approvedByName" to actorName,
                    "approvedAt" to FieldValue.serverTimestamp(),
                    "rejectedReason" to reason.trim().take(300).ifBlank { "Rejected by ASM Admin" },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "$COL_RECONCILIATIONS/$recId")
            Result.failure(e)
        }

    private fun buildLedgerPayload(
        productCode: String,
        productName: String,
        transactionType: StockTransactionType,
        referenceId: String,
        referenceType: String,
        mrId: String,
        mrName: String,
        partyOrSupplierName: String,
        openingBalance: Long,
        quantityChange: Long,
        closingBalance: Long,
        freeQtyIncluded: Long,
        performedByUid: String,
        performedByName: String,
        transactionDate: String,
        monthKey: String,
        remarks: String
    ): Map<String, Any> = buildMap {
        put("productCode", productCode)
        put("productName", productName.take(120))
        put("transactionType", transactionType.name)
        put("referenceId", referenceId.take(128))
        put("referenceType", referenceType.take(40))
        if (mrId.isNotBlank()) put("mrId", mrId)
        put("mrName", mrName.take(100))
        put("partyOrSupplierName", partyOrSupplierName.take(150))
        put("openingBalance", openingBalance)
        put("quantityChange", quantityChange)
        put("closingBalance", closingBalance)
        put("freeQtyIncluded", freeQtyIncluded)
        put("performedByUid", performedByUid)
        put("performedByName", performedByName.take(120).ifBlank { "User" })
        put("transactionDate", transactionDate)
        put("monthKey", monthKey)
        put("remarks", remarks.take(500))
        put("createdAt", FieldValue.serverTimestamp())
    }

    private data class AggregatedBillItem(
        val sku: String,
        val productName: String,
        val packSize: String,
        val purchaseQty: Long,
        val freeQty: Long,
        val totalQty: Long,
        val unitMrp: Double,
        val unitPtr: Double
    )

    companion object {
        const val COL_MAIN_STOCK = "main_stock"
        const val COL_PURCHASE_BILLS = "company_purchase_bills"
        const val COL_RECONCILIATIONS = "stock_reconciliations"
        const val COL_STOCK_LEDGER = "stock_ledger"
        const val COL_POB_ORDERS = "pob_orders"
        private val DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
    }
}
