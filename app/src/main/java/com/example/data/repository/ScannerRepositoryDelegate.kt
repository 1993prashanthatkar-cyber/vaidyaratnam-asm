package com.example.data.repository

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.MrStaff
import com.example.data.model.POB_DISCOUNT_PERCENT
import com.example.data.model.PobLineItem
import com.example.data.model.PriceListItem
import com.example.data.model.ScannedOrderDocument
import com.example.data.model.ScannedOrderItem
import com.example.data.model.ScannedPriceList
import com.example.data.model.ScannedStockStatement
import com.example.data.model.StockStatementItem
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ScannerRepositoryDelegate(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun resolveNewDocRef(collectionName: String, clientDocId: String?): DocumentReference =
        if (!clientDocId.isNullOrBlank() &&
            clientDocId.length in 1..128 &&
            clientDocId.matches(VALID_DOC_ID_REGEX)
        ) {
            db.collection(collectionName).document(clientDocId)
        } else {
            db.collection(collectionName).document()
        }

    private fun <T> observeScoped(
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
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, collectionName)
                    }
                    throw error
                }
        )
    }

    fun observePriceLists(isAdmin: Boolean, userMrId: String): Flow<List<ScannedPriceList>> =
        observeScoped(COLLECTION_PRICE_LISTS, isAdmin, userMrId, ScannedPriceList::class.java)

    fun observeStockStatements(isAdmin: Boolean, userMrId: String): Flow<List<ScannedStockStatement>> =
        observeScoped(COLLECTION_STOCK_STATEMENTS, isAdmin, userMrId, ScannedStockStatement::class.java)

    fun observeOrderDocuments(isAdmin: Boolean, userMrId: String): Flow<List<ScannedOrderDocument>> =
        observeScoped(COLLECTION_ORDER_DOCS, isAdmin, userMrId, ScannedOrderDocument::class.java)

    private suspend fun checkDuplicateHash(
        collectionName: String,
        mrId: String,
        documentHash: String
    ) {
        if (documentHash.isBlank()) return
        val existingSnap = db.collection(collectionName)
            .whereEqualTo("mrId", mrId)
            .whereEqualTo("documentHash", documentHash)
            .limit(1)
            .get()
            .await()
        if (!existingSnap.isEmpty) {
            throw IllegalStateException("Duplicate document detected: this file has already been saved in history.")
        }
    }

    suspend fun saveScannedPriceList(
        mrStaff: MrStaff,
        uploadedByName: String,
        uploadedByEmail: String,
        uploadDate: String,
        effectiveDate: String,
        title: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<PriceListItem>,
        remarks: String,
        allowDuplicate: Boolean,
        clientDocId: String?
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanEffective = effectiveDate.trim()
            val cleanUpload = uploadDate.trim()
            require(cleanEffective.matches(DATE_REGEX) && cleanUpload.matches(DATE_REGEX)) {
                "Dates must follow YYYY-MM-DD format"
            }
            val cleanTitle = title.trim().take(150)
            require(cleanTitle.length >= 2) { "Price list title is required" }
            require(items.isNotEmpty() && items.size <= 100) { "Add between 1 and 100 price list products" }

            if (!allowDuplicate) {
                checkDuplicateHash(COLLECTION_PRICE_LISTS, mrStaff.id, documentHash)
            }

            // Demote previous latest price lists for this MR in the same atomic batch to maintain history cleanly.
            val prevLatestSnap = db.collection(COLLECTION_PRICE_LISTS)
                .whereEqualTo("mrId", mrStaff.id)
                .whereEqualTo("isLatest", true)
                .get()
                .await()

            val newDocRef = resolveNewDocRef(COLLECTION_PRICE_LISTS, clientDocId)
            val normalizedItems = items.map { item ->
                item.copy(
                    productCode = item.productCode.trim().take(40),
                    productName = item.productName.trim().take(120),
                    matchedProductCode = item.matchedProductCode.trim().take(40),
                    matchedProductName = item.matchedProductName.trim().take(120),
                    mrp = item.mrp.coerceIn(0.0, 1_000_000.0),
                    ptr = item.ptr.coerceIn(0.0, 1_000_000.0),
                    sellingPrice = item.sellingPrice.coerceIn(0.0, 1_000_000.0),
                    packSize = item.packSize.trim().take(40),
                    verified = true,
                    category = item.category.trim().take(60)
                )
            }

            val payload = mapOf(
                "ownerUid" to uid,
                "mrId" to mrStaff.id,
                "mrName" to mrStaff.displayName,
                "uploadedByName" to uploadedByName.trim().take(120).ifBlank { mrStaff.displayName },
                "uploadedByEmail" to uploadedByEmail.trim().lowercase().take(150),
                "uploadDate" to cleanUpload,
                "effectiveDate" to cleanEffective,
                "monthKey" to cleanEffective.substring(0, 7),
                "title" to cleanTitle,
                "sourceFileName" to sourceFileName.trim().take(200).ifBlank { "price_list" },
                "sourceMimeType" to sourceMimeType.trim().take(100).ifBlank { "image/jpeg" },
                "documentHash" to documentHash.take(128).ifBlank { "manual_${newDocRef.id}" },
                "isLatest" to true,
                "items" to normalizedItems.map { it.toMap() },
                "totalItems" to normalizedItems.size.toLong(),
                "remarks" to remarks.trim().take(500),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            prevLatestSnap.documents.forEach { oldDoc ->
                if (oldDoc.id != newDocRef.id) {
                    batch.update(
                        oldDoc.reference,
                        mapOf(
                            "isLatest" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.set(newDocRef, payload)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, COLLECTION_PRICE_LISTS)
            Result.failure(e)
        }
    }

    suspend fun deleteScannedPriceList(listId: String): Result<Unit> =
        try {
            requireUserId()
            require(listId.isNotBlank()) { "Price list ID cannot be blank" }
            db.collection(COLLECTION_PRICE_LISTS).document(listId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "$COLLECTION_PRICE_LISTS/$listId")
            Result.failure(e)
        }

    suspend fun saveScannedStockStatement(
        mrStaff: MrStaff,
        uploadedByName: String,
        uploadedByEmail: String,
        uploadDate: String,
        statementDate: String,
        stockistName: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<StockStatementItem>,
        remarks: String,
        allowDuplicate: Boolean,
        clientDocId: String?
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanStmtDate = statementDate.trim()
            val cleanUpload = uploadDate.trim()
            require(cleanStmtDate.matches(DATE_REGEX) && cleanUpload.matches(DATE_REGEX)) {
                "Dates must follow YYYY-MM-DD format"
            }
            val cleanStockist = stockistName.trim().take(150)
            require(cleanStockist.length >= 2) { "Stockist / Depot name is required" }
            require(items.isNotEmpty() && items.size <= 100) { "Add between 1 and 100 stock rows" }

            if (!allowDuplicate) {
                checkDuplicateHash(COLLECTION_STOCK_STATEMENTS, mrStaff.id, documentHash)
            }

            val newDocRef = resolveNewDocRef(COLLECTION_STOCK_STATEMENTS, clientDocId)
            val normalizedItems = items.map { item ->
                val qty = item.availableStock.coerceIn(0L, 1_000_000L)
                val ptr = item.ptr.coerceIn(0.0, 1_000_000.0)
                val mrp = item.mrp.coerceIn(0.0, 1_000_000.0)
                val computedVal = if (item.stockValue > 0.0) item.stockValue else qty * (if (ptr > 0.0) ptr else mrp)
                item.copy(
                    productCode = item.productCode.trim().take(40),
                    productName = item.productName.trim().take(120),
                    matchedProductCode = item.matchedProductCode.trim().take(40),
                    matchedProductName = item.matchedProductName.trim().take(120),
                    availableStock = qty,
                    freeStock = item.freeStock.coerceIn(0L, 1_000_000L),
                    mrp = mrp,
                    ptr = ptr,
                    stockValue = computedVal.coerceIn(0.0, 100_000_000.0),
                    batchNumber = item.batchNumber.trim().take(40),
                    verified = true
                )
            }

            val totalQty = normalizedItems.sumOf { it.availableStock }.coerceIn(0L, 10_000_000L)
            val totalVal = normalizedItems.sumOf { it.stockValue }.coerceIn(0.0, 100_000_000.0)

            val payload = mapOf(
                "ownerUid" to uid,
                "mrId" to mrStaff.id,
                "mrName" to mrStaff.displayName,
                "uploadedByName" to uploadedByName.trim().take(120).ifBlank { mrStaff.displayName },
                "uploadedByEmail" to uploadedByEmail.trim().lowercase().take(150),
                "uploadDate" to cleanUpload,
                "statementDate" to cleanStmtDate,
                "monthKey" to cleanStmtDate.substring(0, 7),
                "stockistName" to cleanStockist,
                "sourceFileName" to sourceFileName.trim().take(200).ifBlank { "stock_statement" },
                "sourceMimeType" to sourceMimeType.trim().take(100).ifBlank { "image/jpeg" },
                "documentHash" to documentHash.take(128).ifBlank { "manual_${newDocRef.id}" },
                "items" to normalizedItems.map { it.toMap() },
                "totalQuantity" to totalQty,
                "totalStockValue" to totalVal,
                "remarks" to remarks.trim().take(500),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            newDocRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, COLLECTION_STOCK_STATEMENTS)
            Result.failure(e)
        }
    }

    suspend fun deleteScannedStockStatement(statementId: String): Result<Unit> =
        try {
            requireUserId()
            require(statementId.isNotBlank()) { "Stock statement ID cannot be blank" }
            db.collection(COLLECTION_STOCK_STATEMENTS).document(statementId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "$COLLECTION_STOCK_STATEMENTS/$statementId")
            Result.failure(e)
        }

    suspend fun saveScannedOrderWithPob(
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

            if (!allowDuplicate) {
                checkDuplicateHash(COLLECTION_ORDER_DOCS, mrStaff.id, documentHash)
            }

            val scanDocRef = resolveNewDocRef(COLLECTION_ORDER_DOCS, clientDocId)
            val pobDocId = clientDocId?.let { "pob_${it.take(100)}" }
            val pobDocRef = resolveNewDocRef("pob_orders", pobDocId)

            val normalizedOrderItems = items.map { item ->
                ScannedOrderItem.calculate(
                    productCode = item.productCode.trim().take(40),
                    productName = item.productName.trim().take(120),
                    matchedProductCode = item.matchedProductCode.trim().take(40),
                    matchedProductName = item.matchedProductName.trim().take(120),
                    quantity = item.quantity,
                    mrp = item.mrp,
                    ptr = item.ptr,
                    matchConfidence = item.matchConfidence,
                    verified = true
                )
            }

            val pobItems = normalizedOrderItems.map { item ->
                val label = if (item.matchedProductName.isNotBlank()) item.matchedProductName else item.productName
                PobLineItem.calculate(
                    productName = label.take(120),
                    quantity = item.quantity.toInt(),
                    mrp = item.mrp,
                    productCode = item.matchedProductCode.ifBlank { item.productCode },
                    ptr = item.ptr
                )
            }

            val totalGross = pobItems.sumOf { it.grossAmount }
            val totalDiscount = pobItems.sumOf { it.discountAmount }
            val totalNet = pobItems.sumOf { it.netAmount }
            val monthKey = cleanOrderDate.substring(0, 7)
            val cleanRemarks = remarks.trim().take(500)
            val pobRemarks = buildString {
                append("Scanned Order (${sourceFileName.take(80)})")
                if (cleanRemarks.isNotBlank()) {
                    append(" • ")
                    append(cleanRemarks)
                }
            }.take(500)

            val pobPayload = mapOf(
                "ownerUid" to uid,
                "mrId" to mrStaff.id,
                "mrName" to mrStaff.displayName,
                "orderDate" to cleanOrderDate,
                "monthKey" to monthKey,
                "partyName" to cleanParty,
                "items" to pobItems.map { it.toMap() },
                "totalGrossAmount" to totalGross,
                "discountPercent" to POB_DISCOUNT_PERCENT,
                "totalDiscountAmount" to totalDiscount,
                "totalNetAmount" to totalNet,
                "remarks" to pobRemarks,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val scanPayload = mapOf(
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
                "linkedPobOrderId" to pobDocRef.id,
                "remarks" to cleanRemarks,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(pobDocRef, pobPayload)
            batch.set(scanDocRef, scanPayload)
            batch.commit().await()
            Result.success(pobDocRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "$COLLECTION_ORDER_DOCS + pob_orders")
            Result.failure(e)
        }
    }

    suspend fun deleteScannedOrderDocument(scanOrderId: String): Result<Unit> =
        try {
            requireUserId()
            require(scanOrderId.isNotBlank()) { "Scanned order ID cannot be blank" }
            db.collection(COLLECTION_ORDER_DOCS).document(scanOrderId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "$COLLECTION_ORDER_DOCS/$scanOrderId")
            Result.failure(e)
        }

    companion object {
        const val COLLECTION_PRICE_LISTS = "scanned_price_lists"
        const val COLLECTION_STOCK_STATEMENTS = "scanned_stock_statements"
        const val COLLECTION_ORDER_DOCS = "scanned_order_documents"
        private val DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        private val VALID_DOC_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
    }
}
