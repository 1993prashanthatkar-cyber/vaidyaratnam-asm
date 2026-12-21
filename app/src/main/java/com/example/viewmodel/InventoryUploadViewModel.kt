package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiDocumentExtractor
import com.example.data.ai.DocumentExtractionService
import com.example.data.ai.ExtractedDocumentResult
import com.example.data.ai.ExtractedPurchaseBillResult
import com.example.data.ai.PurchaseBillDraftRow
import com.example.data.model.AyurvedicProduct
import com.example.data.model.EditableScanRow
import com.example.data.model.MainStockItem
import com.example.data.model.POB_DISCOUNT_PERCENT
import com.example.data.model.PurchaseBillItem
import com.example.data.model.ReconciliationDiffStatus
import com.example.data.model.ReconciliationItem
import com.example.data.model.ScannedPriceList
import com.example.data.model.ScannerSection
import com.example.data.model.UiState
import com.example.data.model.normalizeStockDocId
import com.example.util.DocumentMediaLoader
import com.example.util.LoadedDocumentMedia
import com.example.util.PdfPageBatch
import com.example.util.ProductCatalogMatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class EditablePurchaseBillRow(
    val rowId: String = UUID.randomUUID().toString(),
    val productCode: String = "",
    val productName: String = "",
    val matchedProductCode: String = "",
    val matchedProductName: String = "",
    val packSize: String = "",
    val purchaseQty: Long = 0L,
    val freeQty: Long = 0L,
    val unitMrp: Double = 0.0,
    val unitPtr: Double = 0.0,
    val lineAmount: Double = 0.0
) {
    val totalQty: Long get() = (purchaseQty.coerceAtLeast(0L) + freeQty.coerceAtLeast(0L))
}

data class PurchaseBillDraftState(
    val media: LoadedDocumentMedia? = null,
    val extractionState: UiState<Unit>? = null,
    val pdfProgress: PdfBatchExtractionProgress = PdfBatchExtractionProgress(),
    val isDuplicateDocument: Boolean = false,
    val allowDuplicateOverride: Boolean = false,
    val supplierName: String = "Vaidyaratnam Oushadhasala Pvt. Ltd.",
    val invoiceNumber: String = "",
    val billDate: String = SalesViewModel.todayIso(),
    val remarks: String = "",
    val rows: List<EditablePurchaseBillRow> = emptyList(),
    val submissionKey: String = UUID.randomUUID().toString()
) {
    val totalPurchaseQty: Long get() = rows.sumOf { it.purchaseQty.coerceAtLeast(0L) }
    val totalFreeQty: Long get() = rows.sumOf { it.freeQty.coerceAtLeast(0L) }
    val totalQuantity: Long get() = totalPurchaseQty + totalFreeQty
    val canSubmit: Boolean
        get() = rows.isNotEmpty() &&
            totalQuantity > 0L &&
            supplierName.trim().length >= 2 &&
            invoiceNumber.trim().isNotEmpty() &&
            billDate.trim().matches(Regex("^\\d{4}-\\d{2}-\\d{2}$")) &&
            (!isDuplicateDocument || allowDuplicateOverride)
}

data class EditableReconciliationRow(
    val rowId: String = UUID.randomUUID().toString(),
    val productCode: String = "",
    val productName: String = "",
    val systemStock: Long = 0L,
    val physicalStock: Long = 0L
) {
    val stockDifference: Long get() = physicalStock.coerceAtLeast(0L) - systemStock.coerceAtLeast(0L)
    val status: ReconciliationDiffStatus get() = ReconciliationDiffStatus.fromDifference(stockDifference)
}

data class ReconciliationDraftState(
    val media: LoadedDocumentMedia? = null,
    val extractionState: UiState<Unit>? = null,
    val pdfProgress: PdfBatchExtractionProgress = PdfBatchExtractionProgress(),
    val isDuplicateDocument: Boolean = false,
    val allowDuplicateOverride: Boolean = false,
    val stockistName: String = "",
    val statementDate: String = SalesViewModel.todayIso(),
    val remarks: String = "",
    val rows: List<EditableReconciliationRow> = emptyList(),
    val submissionKey: String = UUID.randomUUID().toString()
) {
    val matchedCount: Int get() = rows.count { it.status == ReconciliationDiffStatus.MATCHED }
    val shortageCount: Int get() = rows.count { it.status == ReconciliationDiffStatus.SHORTAGE }
    val excessCount: Int get() = rows.count { it.status == ReconciliationDiffStatus.EXCESS }
    val canSubmit: Boolean
        get() = rows.isNotEmpty() &&
            stockistName.trim().length >= 2 &&
            statementDate.trim().matches(Regex("^\\d{4}-\\d{2}-\\d{2}$")) &&
            (!isDuplicateDocument || allowDuplicateOverride)
}

class InventoryUploadViewModel(
    private val extractor: DocumentExtractionService = AiDocumentExtractor(),
    private val batchRenderer: PdfBatchRenderer = defaultPdfBatchRenderer
) : ViewModel() {

    private val _billDraft = MutableStateFlow(PurchaseBillDraftState())
    val billDraft: StateFlow<PurchaseBillDraftState> = _billDraft.asStateFlow()

    private val _recDraft = MutableStateFlow(ReconciliationDraftState())
    val recDraft: StateFlow<ReconciliationDraftState> = _recDraft.asStateFlow()

    private var appContext: Context? = null
    private var billLoadJob: Job? = null
    private var billExtractJob: Job? = null
    private var recLoadJob: Job? = null
    private var recExtractJob: Job? = null

    // Accumulated raw stock statement rows for multi-page reconciliation merging without double-counting
    private var accumulatedRecScanRows: List<EditableScanRow> = emptyList()

    // --- Company Purchase Bill Draft ---

    fun clearBillDraft() {
        billLoadJob?.cancel()
        billExtractJob?.cancel()
        _billDraft.value = PurchaseBillDraftState()
    }

    fun reportBillError(msg: String) {
        _billDraft.update { it.copy(extractionState = UiState.Error(msg)) }
    }

    fun loadPurchaseBillUri(context: Context, uri: Uri, existingHashes: Set<String>) {
        appContext = context.applicationContext
        billLoadJob?.cancel()
        billExtractJob?.cancel()
        billLoadJob = viewModelScope.launch {
            _billDraft.update {
                it.copy(
                    extractionState = UiState.Loading,
                    pdfProgress = PdfBatchExtractionProgress(),
                    rows = emptyList(),
                    isDuplicateDocument = false,
                    allowDuplicateOverride = false,
                    submissionKey = UUID.randomUUID().toString()
                )
            }
            val loaded = DocumentMediaLoader.loadFromUri(context, uri)
            loaded.onSuccess { media ->
                val isDup = media.documentHash in existingHashes
                _billDraft.update {
                    it.copy(
                        media = media,
                        extractionState = null,
                        pdfProgress = PdfBatchExtractionProgress(
                            totalPages = media.totalPageCount,
                            totalBatches = if (media.isPdf && media.totalPageCount > DocumentMediaLoader.DEFAULT_PDF_BATCH_SIZE) {
                                DocumentMediaLoader.createPdfBatches(media.totalPageCount).size
                            } else 1
                        ),
                        isDuplicateDocument = isDup
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.e(TAG, "Failed loading purchase bill media", err)
                _billDraft.update {
                    it.copy(
                        media = null,
                        pdfProgress = PdfBatchExtractionProgress(),
                        extractionState = UiState.Error(err.localizedMessage ?: "Failed to read purchase bill file.")
                    )
                }
            }
        }
    }

    fun extractPurchaseBill(latestPriceList: ScannedPriceList?) {
        val current = _billDraft.value
        val media = current.media ?: return
        if (current.extractionState is UiState.Loading) return

        billExtractJob?.cancel()
        billExtractJob = viewModelScope.launch {
            val totalPages = media.totalPageCount.coerceAtLeast(1)
            val useBatches = media.isPdf && totalPages > DocumentMediaLoader.DEFAULT_PDF_BATCH_SIZE

            if (!useBatches) {
                _billDraft.update {
                    it.copy(
                        extractionState = UiState.Loading,
                        pdfProgress = PdfBatchExtractionProgress(
                            isExtracting = true,
                            currentPage = 1,
                            totalPages = totalPages,
                            currentBatchIndex = 1,
                            totalBatches = 1,
                            statusText = "Page 1 of $totalPages • Reading bill..."
                        )
                    )
                }
                val result = extractor.extractPurchaseBill(media, latestPriceList)
                result.onSuccess { extracted ->
                    val merged = ProductCatalogMatcher.mergeAndDeduplicatePurchaseBillRows(
                        existing = emptyList(),
                        incoming = extracted.rows,
                        latestPriceList = latestPriceList
                    )
                    _billDraft.update {
                        it.copy(
                            extractionState = UiState.Success(Unit),
                            pdfProgress = it.pdfProgress.copy(
                                isExtracting = false,
                                currentPage = totalPages,
                                completedPages = (1..totalPages).toSet(),
                                failedBatches = emptyList(),
                                duplicatesMergedCount = merged.duplicatesMergedCount,
                                statusText = "Completed $totalPages page(s)"
                            ),
                            supplierName = extracted.supplierName.ifBlank { it.supplierName },
                            invoiceNumber = extracted.invoiceNumber.ifBlank { it.invoiceNumber },
                            billDate = extracted.billDate.ifBlank { it.billDate },
                            remarks = extracted.remarks,
                            rows = merged.rows.map(::toEditableBillRow),
                            submissionKey = UUID.randomUUID().toString()
                        )
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    Log.e(TAG, "Purchase bill extraction failed", err)
                    _billDraft.update {
                        it.copy(
                            extractionState = UiState.Error(err.localizedMessage ?: "Failed to extract purchase bill table."),
                            pdfProgress = it.pdfProgress.copy(isExtracting = false)
                        )
                    }
                }
            } else {
                val batches = DocumentMediaLoader.createPdfBatches(totalPages, DocumentMediaLoader.DEFAULT_PDF_BATCH_SIZE)
                _billDraft.update {
                    it.copy(
                        extractionState = UiState.Loading,
                        rows = emptyList(),
                        pdfProgress = PdfBatchExtractionProgress(
                            isExtracting = true,
                            currentPage = 1,
                            totalPages = totalPages,
                            currentBatchIndex = 1,
                            totalBatches = batches.size,
                            completedPages = emptySet(),
                            failedBatches = emptyList(),
                            duplicatesMergedCount = 0,
                            statusText = "Page 1 of $totalPages • Starting ${batches.size} batches..."
                        )
                    )
                }
                executeBillBatchSequence(media, batches, totalPages, latestPriceList)
            }
        }
    }

    fun retryFailedBillBatches(latestPriceList: ScannedPriceList?) {
        val current = _billDraft.value
        val media = current.media ?: return
        if (current.extractionState is UiState.Loading) return
        val failed = current.pdfProgress.failedBatches
        if (failed.isEmpty()) {
            extractPurchaseBill(latestPriceList)
            return
        }
        val totalPages = media.totalPageCount.coerceAtLeast(1)
        val batches = failed.map { it.batch }

        billExtractJob?.cancel()
        billExtractJob = viewModelScope.launch {
            _billDraft.update { state ->
                state.copy(
                    extractionState = UiState.Loading,
                    pdfProgress = state.pdfProgress.copy(
                        isExtracting = true,
                        failedBatches = emptyList(),
                        currentPage = batches.first().startPage,
                        currentBatchIndex = 1,
                        totalBatches = batches.size,
                        statusText = "Retrying ${batches.first().formatLabel(totalPages)}..."
                    )
                )
            }
            executeBillBatchSequence(media, batches, totalPages, latestPriceList)
        }
    }

    private suspend fun executeBillBatchSequence(
        media: LoadedDocumentMedia,
        batches: List<PdfPageBatch>,
        totalPages: Int,
        latestPriceList: ScannedPriceList?
    ) {
        val failedList = mutableListOf<FailedPageBatch>()
        var abortFatal: Throwable? = null

        for ((idx, batch) in batches.withIndex()) {
            if (abortFatal != null) {
                failedList.add(FailedPageBatch(batch, abortFatal.localizedMessage ?: "Aborted."))
                continue
            }
            _billDraft.update { state ->
                state.copy(
                    pdfProgress = state.pdfProgress.copy(
                        isExtracting = true,
                        currentPage = batch.startPage,
                        currentBatchIndex = idx + 1,
                        totalBatches = batches.size,
                        statusText = "Page ${batch.startPage} of $totalPages • ${batch.formatLabel(totalPages)}"
                    )
                )
            }
            val outcome = processSingleBillBatch(media, batch, totalPages, latestPriceList)
            when (outcome) {
                is BillBatchOutcome.Success -> mergeBillBatch(batch, totalPages, outcome.result, latestPriceList)
                is BillBatchOutcome.SplitRecoverable -> {
                    for (p in batch.pageNumbers) {
                        val sub = PdfPageBatch(batch.batchIndex, p, p)
                        when (val subOut = processSingleBillBatch(media, sub, totalPages, latestPriceList)) {
                            is BillBatchOutcome.Success -> mergeBillBatch(sub, totalPages, subOut.result, latestPriceList)
                            is BillBatchOutcome.Fatal -> {
                                abortFatal = subOut.error
                                failedList.add(FailedPageBatch(sub, subOut.error.localizedMessage ?: "Fatal error."))
                            }
                            is BillBatchOutcome.Failed, is BillBatchOutcome.SplitRecoverable -> {
                                val err = (subOut as? BillBatchOutcome.Failed)?.error
                                failedList.add(FailedPageBatch(sub, err?.localizedMessage ?: "Failed Page $p of $totalPages."))
                            }
                        }
                    }
                }
                is BillBatchOutcome.Fatal -> {
                    abortFatal = outcome.error
                    failedList.add(FailedPageBatch(batch, outcome.error.localizedMessage ?: "Fatal error."))
                }
                is BillBatchOutcome.Failed -> {
                    failedList.add(FailedPageBatch(batch, outcome.error.localizedMessage ?: "Failed ${batch.formatLabel(totalPages)}."))
                }
            }
        }

        _billDraft.update { state ->
            val completedCount = state.pdfProgress.completedPages.size
            if (failedList.isEmpty()) {
                state.copy(
                    extractionState = UiState.Success(Unit),
                    submissionKey = UUID.randomUUID().toString(),
                    pdfProgress = state.pdfProgress.copy(
                        isExtracting = false,
                        currentPage = totalPages,
                        failedBatches = emptyList(),
                        statusText = "Completed all $totalPages pages (${state.rows.size} items)"
                    )
                )
            } else {
                val summary = failedList.joinToString(", ") { it.batch.formatLabel(totalPages) }
                val msg = if (abortFatal != null) {
                    abortFatal.localizedMessage ?: "Stopped on $summary."
                } else {
                    "Extracted $completedCount of $totalPages pages. Failed: $summary. Partial items kept — tap Retry Failed Pages."
                }
                state.copy(
                    extractionState = UiState.Error(msg),
                    pdfProgress = state.pdfProgress.copy(
                        isExtracting = false,
                        failedBatches = failedList,
                        statusText = "$completedCount of $totalPages pages done • ${failedList.size} batch(es) need retry"
                    )
                )
            }
        }
    }

    private sealed interface BillBatchOutcome {
        data class Success(val result: ExtractedPurchaseBillResult) : BillBatchOutcome
        data class SplitRecoverable(val error: Throwable) : BillBatchOutcome
        data class Failed(val error: Throwable) : BillBatchOutcome
        data class Fatal(val error: Throwable) : BillBatchOutcome
    }

    private suspend fun processSingleBillBatch(
        media: LoadedDocumentMedia,
        batch: PdfPageBatch,
        totalPages: Int,
        latestPriceList: ScannedPriceList?
    ): BillBatchOutcome {
        val renderResult = batchRenderer(appContext, media, batch.startPage, batch.endPage) { pageNum ->
            _billDraft.update { state ->
                state.copy(
                    pdfProgress = state.pdfProgress.copy(
                        currentPage = pageNum,
                        statusText = "Page $pageNum of $totalPages • Preparing batch..."
                    )
                )
            }
        }
        val bitmaps = renderResult.getOrElse { err ->
            if (err is CancellationException) throw err
            return BillBatchOutcome.Failed(err)
        }
        return try {
            val res = extractor.extractPurchaseBillBatch(
                pageBitmaps = bitmaps,
                startPage = batch.startPage,
                endPage = batch.endPage,
                totalPages = totalPages,
                latestPriceList = latestPriceList
            )
            res.fold(
                onSuccess = { BillBatchOutcome.Success(it) },
                onFailure = { err ->
                    if (err is CancellationException) throw err
                    when {
                        AiDocumentExtractor.isFatalSessionFailure(err) -> BillBatchOutcome.Fatal(err)
                        batch.pageCount > 1 && AiDocumentExtractor.isTokenLimitFailure(err) ->
                            BillBatchOutcome.SplitRecoverable(err)
                        else -> BillBatchOutcome.Failed(err)
                    }
                }
            )
        } finally {
            recycleTemporaryBatchBitmaps(media, bitmaps)
        }
    }

    private fun mergeBillBatch(
        batch: PdfPageBatch,
        totalPages: Int,
        extracted: ExtractedPurchaseBillResult,
        latestPriceList: ScannedPriceList?
    ) {
        _billDraft.update { state ->
            val currentAsDraft = state.rows.map { row ->
                PurchaseBillDraftRow(
                    rowId = row.rowId,
                    productCode = row.productCode,
                    productName = row.productName,
                    matchedProductCode = row.matchedProductCode,
                    matchedProductName = row.matchedProductName,
                    packSize = row.packSize,
                    purchaseQty = row.purchaseQty,
                    freeQty = row.freeQty,
                    unitMrp = row.unitMrp,
                    unitPtr = row.unitPtr,
                    lineAmount = row.lineAmount
                )
            }
            val merged = ProductCatalogMatcher.mergeAndDeduplicatePurchaseBillRows(
                existing = currentAsDraft,
                incoming = extracted.rows,
                latestPriceList = latestPriceList
            )
            state.copy(
                supplierName = extracted.supplierName.ifBlank { state.supplierName },
                invoiceNumber = state.invoiceNumber.ifBlank { extracted.invoiceNumber },
                billDate = extracted.billDate.ifBlank { state.billDate },
                remarks = listOf(state.remarks, extracted.remarks).filter { it.isNotBlank() }.distinct().joinToString(" | "),
                rows = merged.rows.map(::toEditableBillRow),
                pdfProgress = state.pdfProgress.copy(
                    currentPage = batch.endPage.coerceAtMost(totalPages),
                    completedPages = state.pdfProgress.completedPages + batch.pageNumbers,
                    duplicatesMergedCount = state.pdfProgress.duplicatesMergedCount + merged.duplicatesMergedCount,
                    statusText = "Page ${batch.endPage} of $totalPages • ${merged.rows.size} items extracted"
                )
            )
        }
    }

    private fun toEditableBillRow(row: PurchaseBillDraftRow): EditablePurchaseBillRow =
        EditablePurchaseBillRow(
            rowId = row.rowId,
            productCode = row.matchedProductCode.ifBlank { row.productCode },
            productName = row.matchedProductName.ifBlank { row.productName },
            matchedProductCode = row.matchedProductCode,
            matchedProductName = row.matchedProductName,
            packSize = row.packSize,
            purchaseQty = row.purchaseQty,
            freeQty = row.freeQty,
            unitMrp = row.unitMrp,
            unitPtr = row.unitPtr,
            lineAmount = row.lineAmount
        )

    fun updateBillSupplier(value: String) = _billDraft.update { it.copy(supplierName = value) }
    fun updateBillInvoice(value: String) = _billDraft.update { it.copy(invoiceNumber = value) }
    fun updateBillDate(value: String) = _billDraft.update { it.copy(billDate = value) }
    fun updateBillRemarks(value: String) = _billDraft.update { it.copy(remarks = value) }
    fun setBillAllowDuplicate(allowed: Boolean) = _billDraft.update { it.copy(allowDuplicateOverride = allowed) }

    fun updateBillRow(rowId: String, transform: (EditablePurchaseBillRow) -> EditablePurchaseBillRow) {
        _billDraft.update { state ->
            state.copy(rows = state.rows.map { if (it.rowId == rowId) transform(it) else it })
        }
    }

    fun assignCatalogProductToBillRow(rowId: String, product: AyurvedicProduct) {
        val ptr = product.mrp * (1.0 - POB_DISCOUNT_PERCENT / 100.0)
        _billDraft.update { state ->
            state.copy(
                rows = state.rows.map { row ->
                    if (row.rowId == rowId) {
                        row.copy(
                            productCode = product.code,
                            productName = product.name,
                            matchedProductCode = product.code,
                            matchedProductName = product.name,
                            unitMrp = product.mrp,
                            unitPtr = ptr
                        )
                    } else row
                }
            )
        }
    }

    fun addManualBillRow() {
        val first = ProductCatalogMatcher.buildEffectiveCatalog(null).firstOrNull()
        val newRow = EditablePurchaseBillRow(
            productCode = first?.code ?: "VR-01",
            productName = first?.name ?: "",
            matchedProductCode = first?.code ?: "VR-01",
            matchedProductName = first?.name ?: "",
            purchaseQty = 10L,
            freeQty = 0L,
            unitMrp = first?.mrp ?: 0.0,
            unitPtr = first?.ptr ?: 0.0
        )
        _billDraft.update { it.copy(rows = it.rows + newRow) }
    }

    fun removeBillRow(rowId: String) {
        _billDraft.update { state -> state.copy(rows = state.rows.filterNot { it.rowId == rowId }) }
    }

    fun toPurchaseBillItems(): List<PurchaseBillItem> =
        _billDraft.value.rows.map { row ->
            val sku = normalizeStockDocId(row.matchedProductCode.ifBlank { row.productCode }, row.productName)
            PurchaseBillItem.create(
                productCode = sku,
                productName = row.productName.trim(),
                matchedProductCode = sku,
                matchedProductName = row.matchedProductName.ifBlank { row.productName }.trim(),
                packSize = row.packSize.trim(),
                purchaseQty = row.purchaseQty,
                freeQty = row.freeQty,
                unitMrp = row.unitMrp,
                unitPtr = row.unitPtr,
                lineAmount = row.lineAmount
            )
        }

    // --- Month-End Stock Statement Reconciliation Draft ---

    fun clearReconciliationDraft() {
        recLoadJob?.cancel()
        recExtractJob?.cancel()
        accumulatedRecScanRows = emptyList()
        _recDraft.value = ReconciliationDraftState()
    }

    fun reportRecError(msg: String) {
        _recDraft.update { it.copy(extractionState = UiState.Error(msg)) }
    }

    fun loadReconciliationUri(context: Context, uri: Uri, existingHashes: Set<String>) {
        appContext = context.applicationContext
        recLoadJob?.cancel()
        recExtractJob?.cancel()
        accumulatedRecScanRows = emptyList()
        recLoadJob = viewModelScope.launch {
            _recDraft.update {
                it.copy(
                    extractionState = UiState.Loading,
                    pdfProgress = PdfBatchExtractionProgress(),
                    rows = emptyList(),
                    isDuplicateDocument = false,
                    allowDuplicateOverride = false,
                    submissionKey = UUID.randomUUID().toString()
                )
            }
            val loaded = DocumentMediaLoader.loadFromUri(context, uri)
            loaded.onSuccess { media ->
                val isDup = media.documentHash in existingHashes
                _recDraft.update {
                    it.copy(
                        media = media,
                        extractionState = null,
                        pdfProgress = PdfBatchExtractionProgress(
                            totalPages = media.totalPageCount,
                            totalBatches = if (media.isPdf && media.totalPageCount > DocumentMediaLoader.DEFAULT_PDF_BATCH_SIZE) {
                                DocumentMediaLoader.createPdfBatches(media.totalPageCount).size
                            } else 1
                        ),
                        isDuplicateDocument = isDup
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.e(TAG, "Failed loading stock statement media", err)
                _recDraft.update {
                    it.copy(
                        media = null,
                        pdfProgress = PdfBatchExtractionProgress(),
                        extractionState = UiState.Error(err.localizedMessage ?: "Failed to read month-end statement file.")
                    )
                }
            }
        }
    }

    fun extractReconciliationStatement(
        latestPriceList: ScannedPriceList?,
        mainStockItems: List<MainStockItem>
    ) {
        val current = _recDraft.value
        val media = current.media ?: return
        if (current.extractionState is UiState.Loading) return

        val stockByCode = mainStockItems.associateBy { it.productCode }
        recExtractJob?.cancel()
        recExtractJob = viewModelScope.launch {
            val totalPages = media.totalPageCount.coerceAtLeast(1)
            val useBatches = media.isPdf && totalPages > DocumentMediaLoader.DEFAULT_PDF_BATCH_SIZE

            if (!useBatches) {
                _recDraft.update {
                    it.copy(
                        extractionState = UiState.Loading,
                        pdfProgress = PdfBatchExtractionProgress(
                            isExtracting = true,
                            currentPage = 1,
                            totalPages = totalPages,
                            currentBatchIndex = 1,
                            totalBatches = 1,
                            statusText = "Page 1 of $totalPages • Comparing stock..."
                        )
                    )
                }
                val result = extractor.extractDocument(
                    section = ScannerSection.STOCK_STATEMENT,
                    media = media,
                    latestPriceList = latestPriceList
                )
                result.onSuccess { extracted ->
                    val merged = ProductCatalogMatcher.mergeAndDeduplicateScanRows(
                        existingRows = emptyList(),
                        incomingRows = extracted.rows,
                        section = ScannerSection.STOCK_STATEMENT,
                        latestPriceList = latestPriceList
                    )
                    accumulatedRecScanRows = merged.rows
                    val comparedRows = mapScanRowsToReconciliation(merged.rows, latestPriceList, stockByCode)
                    _recDraft.update {
                        it.copy(
                            extractionState = UiState.Success(Unit),
                            pdfProgress = it.pdfProgress.copy(
                                isExtracting = false,
                                currentPage = totalPages,
                                completedPages = (1..totalPages).toSet(),
                                failedBatches = emptyList(),
                                duplicatesMergedCount = merged.duplicatesMergedCount,
                                statusText = "Completed $totalPages page(s)"
                            ),
                            stockistName = extracted.partyOrStockistName.ifBlank { it.stockistName.ifBlank { "Central Stockist" } },
                            statementDate = extracted.documentDate.ifBlank { it.statementDate },
                            remarks = extracted.remarks,
                            rows = comparedRows,
                            submissionKey = UUID.randomUUID().toString()
                        )
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    Log.e(TAG, "Month-end stock statement extraction failed", err)
                    _recDraft.update {
                        it.copy(
                            extractionState = UiState.Error(err.localizedMessage ?: "Failed to extract month-end stock statement."),
                            pdfProgress = it.pdfProgress.copy(isExtracting = false)
                        )
                    }
                }
            } else {
                val batches = DocumentMediaLoader.createPdfBatches(totalPages, DocumentMediaLoader.DEFAULT_PDF_BATCH_SIZE)
                accumulatedRecScanRows = emptyList()
                _recDraft.update {
                    it.copy(
                        extractionState = UiState.Loading,
                        rows = emptyList(),
                        pdfProgress = PdfBatchExtractionProgress(
                            isExtracting = true,
                            currentPage = 1,
                            totalPages = totalPages,
                            currentBatchIndex = 1,
                            totalBatches = batches.size,
                            completedPages = emptySet(),
                            failedBatches = emptyList(),
                            duplicatesMergedCount = 0,
                            statusText = "Page 1 of $totalPages • Starting ${batches.size} batches..."
                        )
                    )
                }
                executeRecBatchSequence(media, batches, totalPages, latestPriceList, stockByCode)
            }
        }
    }

    fun retryFailedReconciliationBatches(
        latestPriceList: ScannedPriceList?,
        mainStockItems: List<MainStockItem>
    ) {
        val current = _recDraft.value
        val media = current.media ?: return
        if (current.extractionState is UiState.Loading) return
        val failed = current.pdfProgress.failedBatches
        if (failed.isEmpty()) {
            extractReconciliationStatement(latestPriceList, mainStockItems)
            return
        }
        val stockByCode = mainStockItems.associateBy { it.productCode }
        val totalPages = media.totalPageCount.coerceAtLeast(1)
        val batches = failed.map { it.batch }

        recExtractJob?.cancel()
        recExtractJob = viewModelScope.launch {
            _recDraft.update { state ->
                state.copy(
                    extractionState = UiState.Loading,
                    pdfProgress = state.pdfProgress.copy(
                        isExtracting = true,
                        failedBatches = emptyList(),
                        currentPage = batches.first().startPage,
                        currentBatchIndex = 1,
                        totalBatches = batches.size,
                        statusText = "Retrying ${batches.first().formatLabel(totalPages)}..."
                    )
                )
            }
            executeRecBatchSequence(media, batches, totalPages, latestPriceList, stockByCode)
        }
    }

    private suspend fun executeRecBatchSequence(
        media: LoadedDocumentMedia,
        batches: List<PdfPageBatch>,
        totalPages: Int,
        latestPriceList: ScannedPriceList?,
        stockByCode: Map<String, MainStockItem>
    ) {
        val failedList = mutableListOf<FailedPageBatch>()
        var abortFatal: Throwable? = null

        for ((idx, batch) in batches.withIndex()) {
            if (abortFatal != null) {
                failedList.add(FailedPageBatch(batch, abortFatal.localizedMessage ?: "Aborted."))
                continue
            }
            _recDraft.update { state ->
                state.copy(
                    pdfProgress = state.pdfProgress.copy(
                        isExtracting = true,
                        currentPage = batch.startPage,
                        currentBatchIndex = idx + 1,
                        totalBatches = batches.size,
                        statusText = "Page ${batch.startPage} of $totalPages • ${batch.formatLabel(totalPages)}"
                    )
                )
            }
            val outcome = processSingleRecBatch(media, batch, totalPages, latestPriceList)
            when (outcome) {
                is RecBatchOutcome.Success -> mergeRecBatch(batch, totalPages, outcome.result, latestPriceList, stockByCode)
                is RecBatchOutcome.SplitRecoverable -> {
                    for (p in batch.pageNumbers) {
                        val sub = PdfPageBatch(batch.batchIndex, p, p)
                        when (val subOut = processSingleRecBatch(media, sub, totalPages, latestPriceList)) {
                            is RecBatchOutcome.Success -> mergeRecBatch(sub, totalPages, subOut.result, latestPriceList, stockByCode)
                            is RecBatchOutcome.Fatal -> {
                                abortFatal = subOut.error
                                failedList.add(FailedPageBatch(sub, subOut.error.localizedMessage ?: "Fatal error."))
                            }
                            is RecBatchOutcome.Failed, is RecBatchOutcome.SplitRecoverable -> {
                                val err = (subOut as? RecBatchOutcome.Failed)?.error
                                failedList.add(FailedPageBatch(sub, err?.localizedMessage ?: "Failed Page $p of $totalPages."))
                            }
                        }
                    }
                }
                is RecBatchOutcome.Fatal -> {
                    abortFatal = outcome.error
                    failedList.add(FailedPageBatch(batch, outcome.error.localizedMessage ?: "Fatal error."))
                }
                is RecBatchOutcome.Failed -> {
                    failedList.add(FailedPageBatch(batch, outcome.error.localizedMessage ?: "Failed ${batch.formatLabel(totalPages)}."))
                }
            }
        }

        _recDraft.update { state ->
            val completedCount = state.pdfProgress.completedPages.size
            if (failedList.isEmpty()) {
                state.copy(
                    extractionState = UiState.Success(Unit),
                    submissionKey = UUID.randomUUID().toString(),
                    pdfProgress = state.pdfProgress.copy(
                        isExtracting = false,
                        currentPage = totalPages,
                        failedBatches = emptyList(),
                        statusText = "Completed all $totalPages pages (${state.rows.size} products)"
                    )
                )
            } else {
                val summary = failedList.joinToString(", ") { it.batch.formatLabel(totalPages) }
                val msg = if (abortFatal != null) {
                    abortFatal.localizedMessage ?: "Stopped on $summary."
                } else {
                    "Extracted $completedCount of $totalPages pages. Failed: $summary. Partial items kept — tap Retry Failed Pages."
                }
                state.copy(
                    extractionState = UiState.Error(msg),
                    pdfProgress = state.pdfProgress.copy(
                        isExtracting = false,
                        failedBatches = failedList,
                        statusText = "$completedCount of $totalPages pages done • ${failedList.size} batch(es) need retry"
                    )
                )
            }
        }
    }

    private sealed interface RecBatchOutcome {
        data class Success(val result: ExtractedDocumentResult) : RecBatchOutcome
        data class SplitRecoverable(val error: Throwable) : RecBatchOutcome
        data class Failed(val error: Throwable) : RecBatchOutcome
        data class Fatal(val error: Throwable) : RecBatchOutcome
    }

    private suspend fun processSingleRecBatch(
        media: LoadedDocumentMedia,
        batch: PdfPageBatch,
        totalPages: Int,
        latestPriceList: ScannedPriceList?
    ): RecBatchOutcome {
        val renderResult = batchRenderer(appContext, media, batch.startPage, batch.endPage) { pageNum ->
            _recDraft.update { state ->
                state.copy(
                    pdfProgress = state.pdfProgress.copy(
                        currentPage = pageNum,
                        statusText = "Page $pageNum of $totalPages • Preparing batch..."
                    )
                )
            }
        }
        val bitmaps = renderResult.getOrElse { err ->
            if (err is CancellationException) throw err
            return RecBatchOutcome.Failed(err)
        }
        return try {
            val res = extractor.extractDocumentBatch(
                section = ScannerSection.STOCK_STATEMENT,
                pageBitmaps = bitmaps,
                startPage = batch.startPage,
                endPage = batch.endPage,
                totalPages = totalPages,
                latestPriceList = latestPriceList
            )
            res.fold(
                onSuccess = { RecBatchOutcome.Success(it) },
                onFailure = { err ->
                    if (err is CancellationException) throw err
                    when {
                        AiDocumentExtractor.isFatalSessionFailure(err) -> RecBatchOutcome.Fatal(err)
                        batch.pageCount > 1 && AiDocumentExtractor.isTokenLimitFailure(err) ->
                            RecBatchOutcome.SplitRecoverable(err)
                        else -> RecBatchOutcome.Failed(err)
                    }
                }
            )
        } finally {
            recycleTemporaryBatchBitmaps(media, bitmaps)
        }
    }

    private fun mergeRecBatch(
        batch: PdfPageBatch,
        totalPages: Int,
        extracted: ExtractedDocumentResult,
        latestPriceList: ScannedPriceList?,
        stockByCode: Map<String, MainStockItem>
    ) {
        val merged = ProductCatalogMatcher.mergeAndDeduplicateScanRows(
            existingRows = accumulatedRecScanRows,
            incomingRows = extracted.rows,
            section = ScannerSection.STOCK_STATEMENT,
            latestPriceList = latestPriceList
        )
        accumulatedRecScanRows = merged.rows
        val comparedRows = mapScanRowsToReconciliation(merged.rows, latestPriceList, stockByCode)

        _recDraft.update { state ->
            state.copy(
                stockistName = extracted.partyOrStockistName.ifBlank { state.stockistName.ifBlank { "Central Stockist" } },
                statementDate = extracted.documentDate.ifBlank { state.statementDate },
                remarks = listOf(state.remarks, extracted.remarks).filter { it.isNotBlank() }.distinct().joinToString(" | "),
                rows = comparedRows,
                pdfProgress = state.pdfProgress.copy(
                    currentPage = batch.endPage.coerceAtMost(totalPages),
                    completedPages = state.pdfProgress.completedPages + batch.pageNumbers,
                    duplicatesMergedCount = state.pdfProgress.duplicatesMergedCount + merged.duplicatesMergedCount,
                    statusText = "Page ${batch.endPage} of $totalPages • ${comparedRows.size} products compared"
                )
            )
        }
    }

    private fun mapScanRowsToReconciliation(
        rows: List<EditableScanRow>,
        latestPriceList: ScannedPriceList?,
        stockByCode: Map<String, MainStockItem>
    ): List<EditableReconciliationRow> =
        rows.map { row ->
            val rawName = row.matchedProductName.ifBlank { row.productName }
            val rawCode = row.matchedProductCode.ifBlank { row.productCode }
            val matchedCatalog = ProductCatalogMatcher.matchProduct(rawCode, rawName, latestPriceList).entry
            val sku = normalizeStockDocId(
                rawCode = matchedCatalog?.code ?: rawCode,
                productName = matchedCatalog?.name ?: rawName
            )
            val systemItem = stockByCode[sku]
            EditableReconciliationRow(
                rowId = row.rowId,
                productCode = sku,
                productName = systemItem?.productName ?: matchedCatalog?.name ?: rawName,
                systemStock = systemItem?.availableStock ?: 0L,
                physicalStock = row.quantity.coerceAtLeast(0L)
            )
        }

    fun updateRecStockist(value: String) = _recDraft.update { it.copy(stockistName = value) }
    fun updateRecDate(value: String) = _recDraft.update { it.copy(statementDate = value) }
    fun updateRecRemarks(value: String) = _recDraft.update { it.copy(remarks = value) }
    fun setRecAllowDuplicate(allowed: Boolean) = _recDraft.update { it.copy(allowDuplicateOverride = allowed) }

    fun updateRecRow(rowId: String, mainStockItems: List<MainStockItem>, transform: (EditableReconciliationRow) -> EditableReconciliationRow) {
        val stockMap = mainStockItems.associateBy { it.productCode }
        _recDraft.update { state ->
            state.copy(
                rows = state.rows.map { row ->
                    if (row.rowId == rowId) {
                        val edited = transform(row)
                        val sku = normalizeStockDocId(edited.productCode, edited.productName)
                        val live = stockMap[sku]
                        edited.copy(
                            productCode = sku,
                            systemStock = live?.availableStock ?: edited.systemStock
                        )
                    } else row
                }
            )
        }
    }

    fun assignCatalogProductToRecRow(rowId: String, product: AyurvedicProduct, mainStockItems: List<MainStockItem>) {
        val sku = normalizeStockDocId(product.code, product.name)
        val live = mainStockItems.firstOrNull { it.productCode == sku }
        _recDraft.update { state ->
            state.copy(
                rows = state.rows.map { row ->
                    if (row.rowId == rowId) {
                        row.copy(
                            productCode = sku,
                            productName = live?.productName ?: product.name,
                            systemStock = live?.availableStock ?: 0L
                        )
                    } else row
                }
            )
        }
    }

    fun addManualRecRow(mainStockItems: List<MainStockItem>) {
        val firstStock = mainStockItems.firstOrNull()
        val fallbackProd = ProductCatalogMatcher.buildEffectiveCatalog(null).firstOrNull()
        val newRow = EditableReconciliationRow(
            productCode = firstStock?.productCode ?: (fallbackProd?.code ?: "VR-01"),
            productName = firstStock?.productName ?: (fallbackProd?.name ?: ""),
            systemStock = firstStock?.availableStock ?: 0L,
            physicalStock = firstStock?.availableStock ?: 0L
        )
        _recDraft.update { it.copy(rows = it.rows + newRow) }
    }

    fun removeRecRow(rowId: String) {
        _recDraft.update { state -> state.copy(rows = state.rows.filterNot { it.rowId == rowId }) }
    }

    fun toReconciliationItems(): List<ReconciliationItem> =
        _recDraft.value.rows.map { row ->
            ReconciliationItem.compare(
                productCode = row.productCode,
                productName = row.productName,
                systemStock = row.systemStock,
                physicalStock = row.physicalStock
            )
        }

    companion object {
        private const val TAG = "InventoryUploadVM"
    }
}
