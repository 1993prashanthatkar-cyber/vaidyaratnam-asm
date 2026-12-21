package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiDocumentExtractor
import com.example.data.ai.DocumentExtractionService
import com.example.data.ai.ExtractedPurchaseBillResult
import com.example.data.ai.PurchaseBillDraftRow
import com.example.data.model.MatchConfidence
import com.example.data.model.MrStaff
import com.example.data.model.PrimaryOrder
import com.example.data.model.PrimaryOrderItem
import com.example.data.model.ProductPackVariant
import com.example.data.model.PurchaseBillMetadata
import com.example.data.model.ScannedPriceList
import com.example.data.model.Stockist
import com.example.data.model.extractPackSizeLabel
import com.example.data.model.normalizeIdentifierKey
import com.example.data.model.productPackCompositeKey
import com.example.util.DocumentMediaLoader
import com.example.util.LoadedDocumentMedia
import com.example.util.PdfPageBatch
import com.example.util.ProductCatalogMatcher
import com.example.data.model.UiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToLong

data class StockistPurchaseEditableRow(
    val rowId: String = UUID.randomUUID().toString(),
    val productId: String = "",
    val packSizeId: String = "",
    val productCode: String = "",
    val productName: String = "",
    val matchedCatalogLabel: String = "",
    val packSize: String = "",
    val batchNumber: String = "",
    val purchaseQty: Long = 1L,
    val freeQty: Long = 0L,
    val unitRate: Double = 0.0,
    val unitMrp: Double = 0.0,
    val matchConfidence: MatchConfidence = MatchConfidence.UNMATCHED,
    val note: String = "",
    val isManuallyVerified: Boolean = false
) {
    val totalUnitsForStock: Long get() = purchaseQty.coerceAtLeast(0L) + freeQty.coerceAtLeast(0L)
    val billedLineAmount: Double get() = purchaseQty.coerceAtLeast(0L) * unitRate.coerceAtLeast(0.0)
    val needsAttention: Boolean
        get() = productName.isBlank() ||
            totalUnitsForStock <= 0L ||
            matchConfidence == MatchConfidence.UNMATCHED ||
            matchConfidence == MatchConfidence.LOW
}

data class PreparedPurchaseConfirmation(
    val mrStaff: MrStaff,
    val stockist: Stockist,
    val orderDate: String,
    val items: List<PrimaryOrderItem>,
    val remarks: String,
    val sourceDocumentHash: String,
    val billMetadata: PurchaseBillMetadata
)

data class StockistPurchasePdfUiState(
    val isOpen: Boolean = false,
    val selectedStockistId: String = "",
    val selectedMr: MrStaff = MrStaff.DAYANAND,
    val invoiceNumber: String = "",
    val supplierName: String = "",
    val purchaseDate: String = "",
    val remarks: String = "",
    val media: LoadedDocumentMedia? = null,
    val savedPdfPath: String = "",
    val pdfProgress: PdfBatchExtractionProgress = PdfBatchExtractionProgress(),
    val extractionState: UiState<Unit>? = null,
    val rows: List<StockistPurchaseEditableRow> = emptyList(),
    val duplicateInvoiceMatch: String = "",
    val duplicateHashMatch: String = "",
    val isSaving: Boolean = false,
    val saveError: String? = null,
    val saveSuccessSummary: String? = null
) {
    val hasDuplicateBlock: Boolean
        get() = duplicateInvoiceMatch.isNotBlank() || duplicateHashMatch.isNotBlank()

    val totalUnitsForStock: Long get() = rows.sumOf { it.totalUnitsForStock }
    val totalBilledAmount: Double get() = rows.sumOf { it.billedLineAmount }
    val matchedCount: Int
        get() = rows.count { it.matchConfidence == MatchConfidence.HIGH || it.matchConfidence == MatchConfidence.MEDIUM }
    val unmatchedCount: Int get() = rows.count { it.matchConfidence == MatchConfidence.UNMATCHED }
}

class StockistPurchasePdfViewModel(
    private val extractor: DocumentExtractionService = AiDocumentExtractor(),
    private val mediaLoader: suspend (Context, Uri) -> Result<LoadedDocumentMedia> = { ctx, uri ->
        DocumentMediaLoader.loadFromUri(ctx, uri)
    },
    private val pdfPersister: (Context, String, LoadedDocumentMedia) -> String? = { ctx, key, media ->
        DocumentMediaLoader.persistOriginalPdf(ctx, "purchase_bill_pdfs", key, media)
    }
) : ViewModel() {

    private val _uiState = MutableStateFlow(StockistPurchasePdfUiState())
    val uiState: StateFlow<StockistPurchasePdfUiState> = _uiState.asStateFlow()

    private var extractJob: Job? = null
    private var loadJob: Job? = null
    private var appContext: Context? = null

    fun open(
        stockist: Stockist?,
        defaultMr: MrStaff,
        defaultDate: String
    ) {
        loadJob?.cancel()
        extractJob?.cancel()
        _uiState.value = StockistPurchasePdfUiState(
            isOpen = true,
            selectedStockistId = stockist?.id.orEmpty(),
            selectedMr = stockist?.let { MrStaff.fromId(it.mrId) } ?: defaultMr,
            purchaseDate = defaultDate
        )
    }

    fun close() {
        loadJob?.cancel()
        extractJob?.cancel()
        _uiState.update { it.copy(isOpen = false) }
    }

    fun selectStockist(
        stockist: Stockist,
        existingOrders: List<PrimaryOrder>
    ) {
        _uiState.update { state ->
            val updated = state.copy(
                selectedStockistId = stockist.id,
                selectedMr = MrStaff.fromId(stockist.mrId),
                saveError = null
            )
            recomputeDuplicates(updated, existingOrders)
        }
    }

    fun updateInvoiceNumber(value: String, existingOrders: List<PrimaryOrder>) {
        _uiState.update { state ->
            val updated = state.copy(invoiceNumber = value.take(80), saveError = null)
            recomputeDuplicates(updated, existingOrders)
        }
    }

    fun updateSupplierName(value: String) {
        _uiState.update { it.copy(supplierName = value.take(120), saveError = null) }
    }

    fun updatePurchaseDate(value: String) {
        _uiState.update { it.copy(purchaseDate = value.take(10), saveError = null) }
    }

    fun updateRemarks(value: String) {
        _uiState.update { it.copy(remarks = value.take(400), saveError = null) }
    }

    fun loadAndExtractPdf(
        context: Context,
        uri: Uri,
        latestPriceList: ScannedPriceList?,
        variants: List<ProductPackVariant>,
        existingOrders: List<PrimaryOrder>
    ) {
        appContext = context.applicationContext
        loadJob?.cancel()
        extractJob?.cancel()

        loadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    media = null,
                    savedPdfPath = "",
                    rows = emptyList(),
                    extractionState = UiState.Loading,
                    saveError = null,
                    saveSuccessSummary = null,
                    duplicateHashMatch = "",
                    duplicateInvoiceMatch = "",
                    pdfProgress = PdfBatchExtractionProgress(
                        isExtracting = true,
                        statusText = "Opening PDF purchase bill..."
                    )
                )
            }

            val loadedResult = mediaLoader(context, uri)
            loadedResult.onSuccess { media ->
                if (!media.isPdf) {
                    _uiState.update {
                        it.copy(
                            extractionState = UiState.Error("Please select a valid PDF purchase bill file."),
                            pdfProgress = PdfBatchExtractionProgress()
                        )
                    }
                    return@onSuccess
                }

                val hashDup = findDuplicateHashWarning(media.documentHash, _uiState.value.selectedStockistId, _uiState.value.selectedMr.id, existingOrders)
                val totalPages = media.totalPageCount.coerceAtLeast(1)
                val batches = DocumentMediaLoader.createPdfBatches(totalPages, DocumentMediaLoader.DEFAULT_PDF_BATCH_SIZE)

                _uiState.update {
                    it.copy(
                        media = media,
                        duplicateHashMatch = hashDup,
                        pdfProgress = PdfBatchExtractionProgress(
                            isExtracting = true,
                            currentPage = 1,
                            totalPages = totalPages,
                            currentBatchIndex = 1,
                            totalBatches = batches.size,
                            statusText = "Preparing $totalPages page(s) for extraction..."
                        )
                    )
                }

                // Start extraction right away to show editable preview (never auto-saves!)
                runExtraction(media, latestPriceList, variants, existingOrders, onlyBatches = null)
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.e(TAG, "Failed to load purchase bill PDF", err)
                _uiState.update {
                    it.copy(
                        extractionState = UiState.Error(err.localizedMessage ?: "Failed to read the selected PDF file."),
                        pdfProgress = PdfBatchExtractionProgress()
                    )
                }
            }
        }
    }

    fun retryFailedBatches(
        latestPriceList: ScannedPriceList?,
        variants: List<ProductPackVariant>,
        existingOrders: List<PrimaryOrder>
    ) {
        val current = _uiState.value
        val media = current.media ?: return
        val failed = current.pdfProgress.failedBatches
        if (failed.isEmpty() || current.pdfProgress.isExtracting) return

        extractJob?.cancel()
        extractJob = viewModelScope.launch {
            runExtraction(
                media = media,
                latestPriceList = latestPriceList,
                variants = variants,
                existingOrders = existingOrders,
                onlyBatches = failed.map { it.batch }
            )
        }
    }

    private fun runExtraction(
        media: LoadedDocumentMedia,
        latestPriceList: ScannedPriceList?,
        variants: List<ProductPackVariant>,
        existingOrders: List<PrimaryOrder>,
        onlyBatches: List<PdfPageBatch>?
    ) {
        extractJob?.cancel()
        extractJob = viewModelScope.launch {
            val totalPages = media.totalPageCount.coerceAtLeast(1)
            val useBatches = onlyBatches != null || totalPages > DocumentMediaLoader.DEFAULT_PDF_BATCH_SIZE

            if (!useBatches) {
                _uiState.update {
                    it.copy(
                        extractionState = UiState.Loading,
                        pdfProgress = PdfBatchExtractionProgress(
                            isExtracting = true,
                            currentPage = 1,
                            totalPages = totalPages,
                            currentBatchIndex = 1,
                            totalBatches = 1,
                            statusText = "Page 1 of $totalPages • Reading bill details..."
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
                    applyExtractedResult(
                        extracted = extracted,
                        mergedRows = merged.rows,
                        duplicatesMerged = merged.duplicatesMergedCount,
                        completedPages = (1..totalPages).toSet(),
                        totalPages = totalPages,
                        failed = emptyList(),
                        variants = variants,
                        existingOrders = existingOrders,
                        abortError = null
                    )
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    Log.e(TAG, "Single-pass PDF extraction failed", err)
                    _uiState.update {
                        it.copy(
                            extractionState = UiState.Error(err.localizedMessage ?: "Failed to extract purchase bill PDF."),
                            pdfProgress = it.pdfProgress.copy(isExtracting = false)
                        )
                    }
                }
                return@launch
            }

            val batches = onlyBatches ?: DocumentMediaLoader.createPdfBatches(totalPages, DocumentMediaLoader.DEFAULT_PDF_BATCH_SIZE)
            val accumulatedDrafts = if (onlyBatches != null) {
                _uiState.value.rows.map(::toDraftRow).toMutableList()
            } else {
                mutableListOf()
            }
            val completedPages = if (onlyBatches != null) {
                _uiState.value.pdfProgress.completedPages.toMutableSet()
            } else {
                mutableSetOf()
            }
            var totalDupMerged = if (onlyBatches != null) _uiState.value.pdfProgress.duplicatesMergedCount else 0
            val failedList = mutableListOf<FailedPageBatch>()
            var lastMeta: ExtractedPurchaseBillResult? = null
            var abortFatal: Throwable? = null

            for ((idx, batch) in batches.withIndex()) {
                if (abortFatal != null) {
                    failedList.add(FailedPageBatch(batch, abortFatal.localizedMessage ?: "Aborted."))
                    continue
                }
                _uiState.update { state ->
                    state.copy(
                        extractionState = UiState.Loading,
                        pdfProgress = state.pdfProgress.copy(
                            isExtracting = true,
                            currentPage = batch.startPage,
                            totalPages = totalPages,
                            currentBatchIndex = idx + 1,
                            totalBatches = batches.size,
                            completedPages = completedPages.toSet(),
                            failedBatches = emptyList(),
                            statusText = "Scanning ${batch.formatLabel(totalPages)}..."
                        )
                    )
                }

                val outcome = executeSingleBatch(media, batch, totalPages, latestPriceList)
                when (outcome) {
                    is BatchOutcome.Success -> {
                        val res = outcome.result
                        if (lastMeta == null) {
                            lastMeta = res
                        } else {
                            lastMeta = lastMeta.copy(
                                supplierName = lastMeta.supplierName.ifBlank { res.supplierName },
                                invoiceNumber = lastMeta.invoiceNumber.ifBlank { res.invoiceNumber },
                                billDate = lastMeta.billDate.ifBlank { res.billDate }
                            )
                        }
                        val merged = ProductCatalogMatcher.mergeAndDeduplicatePurchaseBillRows(
                            existing = accumulatedDrafts,
                            incoming = res.rows,
                            latestPriceList = latestPriceList
                        )
                        accumulatedDrafts.clear()
                        accumulatedDrafts.addAll(merged.rows)
                        totalDupMerged += merged.duplicatesMergedCount
                        completedPages.addAll(batch.pageNumbers)
                    }
                    is BatchOutcome.SplitRecoverable -> {
                        for (pageNum in batch.pageNumbers) {
                            val single = PdfPageBatch(batch.batchIndex, pageNum, pageNum)
                            when (val subOut = executeSingleBatch(media, single, totalPages, latestPriceList)) {
                                is BatchOutcome.Success -> {
                                    val res = subOut.result
                                    if (lastMeta == null) lastMeta = res
                                    val merged = ProductCatalogMatcher.mergeAndDeduplicatePurchaseBillRows(
                                        existing = accumulatedDrafts,
                                        incoming = res.rows,
                                        latestPriceList = latestPriceList
                                    )
                                    accumulatedDrafts.clear()
                                    accumulatedDrafts.addAll(merged.rows)
                                    totalDupMerged += merged.duplicatesMergedCount
                                    completedPages.add(pageNum)
                                }
                                is BatchOutcome.Fatal -> {
                                    abortFatal = subOut.error
                                    failedList.add(FailedPageBatch(single, subOut.error.localizedMessage ?: "Fatal error."))
                                }
                                is BatchOutcome.Failed, is BatchOutcome.SplitRecoverable -> {
                                    val err = (subOut as? BatchOutcome.Failed)?.error
                                    failedList.add(FailedPageBatch(single, err?.localizedMessage ?: "Failed Page $pageNum of $totalPages."))
                                }
                            }
                        }
                    }
                    is BatchOutcome.Fatal -> {
                        abortFatal = outcome.error
                        failedList.add(FailedPageBatch(batch, outcome.error.localizedMessage ?: "Fatal error."))
                    }
                    is BatchOutcome.Failed -> {
                        failedList.add(FailedPageBatch(batch, outcome.error.localizedMessage ?: "Failed ${batch.formatLabel(totalPages)}."))
                    }
                }
            }

            applyExtractedResult(
                extracted = lastMeta,
                mergedRows = accumulatedDrafts,
                duplicatesMerged = totalDupMerged,
                completedPages = completedPages,
                totalPages = totalPages,
                failed = failedList,
                variants = variants,
                existingOrders = existingOrders,
                abortError = abortFatal
            )
        }
    }

    private sealed interface BatchOutcome {
        data class Success(val result: ExtractedPurchaseBillResult) : BatchOutcome
        data class SplitRecoverable(val error: Throwable) : BatchOutcome
        data class Failed(val error: Throwable) : BatchOutcome
        data class Fatal(val error: Throwable) : BatchOutcome
    }

    private suspend fun executeSingleBatch(
        media: LoadedDocumentMedia,
        batch: PdfPageBatch,
        totalPages: Int,
        latestPriceList: ScannedPriceList?
    ): BatchOutcome {
        val rendered = DocumentMediaLoader.renderPdfPageBatch(
            context = appContext,
            media = media,
            startPageOneBased = batch.startPage,
            endPageOneBased = batch.endPage
        )
        val bitmaps = rendered.getOrElse { err ->
            if (err is CancellationException) throw err
            return BatchOutcome.Failed(err)
        }
        return try {
            val result = extractor.extractPurchaseBillBatch(
                pageBitmaps = bitmaps,
                startPage = batch.startPage,
                endPage = batch.endPage,
                totalPages = totalPages,
                latestPriceList = latestPriceList
            )
            result.fold(
                onSuccess = { BatchOutcome.Success(it) },
                onFailure = { err ->
                    when {
                        err is CancellationException -> throw err
                        AiDocumentExtractor.isFatalSessionFailure(err) -> BatchOutcome.Fatal(err)
                        batch.pageCount > 1 && AiDocumentExtractor.isTokenLimitFailure(err) -> BatchOutcome.SplitRecoverable(err)
                        else -> BatchOutcome.Failed(err)
                    }
                }
            )
        } finally {
            recycleTemporaryBatchBitmaps(media, bitmaps)
        }
    }

    private fun applyExtractedResult(
        extracted: ExtractedPurchaseBillResult?,
        mergedRows: List<PurchaseBillDraftRow>,
        duplicatesMerged: Int,
        completedPages: Set<Int>,
        totalPages: Int,
        failed: List<FailedPageBatch>,
        variants: List<ProductPackVariant>,
        existingOrders: List<PrimaryOrder>,
        abortError: Throwable?
    ) {
        val mappedRows = mergedRows.map { draft -> mapDraftToEditableRow(draft, variants) }
        _uiState.update { state ->
            val invoice = extracted?.invoiceNumber?.ifBlank { state.invoiceNumber } ?: state.invoiceNumber
            val supplier = extracted?.supplierName?.ifBlank { state.supplierName } ?: state.supplierName
            val date = extracted?.billDate?.ifBlank { state.purchaseDate } ?: state.purchaseDate
            val statusText = if (failed.isEmpty()) {
                "Completed all $totalPages page(s) • ${mappedRows.size} item(s) ready for review"
            } else {
                "${completedPages.size} of $totalPages pages done • ${failed.size} batch(es) need retry"
            }
            val extractionState: UiState<Unit> = if (failed.isEmpty()) {
                UiState.Success(Unit)
            } else {
                val failedSummary = failed.joinToString(", ") { it.batch.formatLabel(totalPages) }
                UiState.Error(
                    abortError?.localizedMessage
                        ?: "Extracted ${completedPages.size} of $totalPages pages. Failed: $failedSummary. Tap Retry Failed Pages."
                )
            }
            val updated = state.copy(
                invoiceNumber = invoice,
                supplierName = supplier,
                purchaseDate = date,
                rows = mappedRows,
                extractionState = extractionState,
                pdfProgress = state.pdfProgress.copy(
                    isExtracting = false,
                    currentPage = if (failed.isEmpty()) totalPages else state.pdfProgress.currentPage,
                    totalPages = totalPages,
                    completedPages = completedPages,
                    failedBatches = failed,
                    duplicatesMergedCount = duplicatesMerged,
                    statusText = statusText
                )
            )
            recomputeDuplicates(updated, existingOrders)
        }
    }

    fun updateRow(
        rowId: String,
        variants: List<ProductPackVariant>,
        transform: (StockistPurchaseEditableRow) -> StockistPurchaseEditableRow
    ) {
        _uiState.update { state ->
            state.copy(
                saveError = null,
                rows = state.rows.map { row ->
                    if (row.rowId != rowId) row
                    else {
                        val edited = transform(row)
                        val match = matchCatalogVariant(edited.productCode, edited.productName, edited.packSize, variants)
                        if (match != null && (edited.productId.isBlank() || edited.productCode != row.productCode || edited.productName != row.productName || edited.packSize != row.packSize)) {
                            edited.copy(
                                productId = match.variant.productId,
                                packSizeId = match.variant.packSizeId,
                                matchedCatalogLabel = "${match.variant.productName} (${match.variant.packSizeLabel})",
                                matchConfidence = match.confidence,
                                isManuallyVerified = true
                            )
                        } else {
                            edited.copy(isManuallyVerified = true)
                        }
                    }
                }
            )
        }
    }

    fun applyCatalogVariant(rowId: String, variant: ProductPackVariant) {
        _uiState.update { state ->
            state.copy(
                saveError = null,
                rows = state.rows.map { row ->
                    if (row.rowId != rowId) row
                    else row.copy(
                        productId = variant.productId,
                        packSizeId = variant.packSizeId,
                        productCode = variant.productCode,
                        productName = variant.productName,
                        packSize = variant.packSizeLabel,
                        unitRate = if (row.unitRate > 0.0) row.unitRate else variant.ptr.ifZero(variant.sellingPrice),
                        unitMrp = if (variant.mrp > 0.0) variant.mrp else row.unitMrp,
                        matchedCatalogLabel = "${variant.productName} (${variant.packSizeLabel})",
                        matchConfidence = MatchConfidence.HIGH,
                        note = "",
                        isManuallyVerified = true
                    )
                }
            )
        }
    }

    fun addBlankRow() {
        _uiState.update { state ->
            state.copy(
                saveError = null,
                rows = state.rows + StockistPurchaseEditableRow(
                    purchaseQty = 1L,
                    matchConfidence = MatchConfidence.UNMATCHED,
                    isManuallyVerified = true
                )
            )
        }
    }

    fun removeRow(rowId: String) {
        _uiState.update { state ->
            state.copy(
                saveError = null,
                rows = state.rows.filterNot { it.rowId == rowId }
            )
        }
    }

    fun validateAndPrepareSave(
        context: Context,
        visibleStockists: List<Stockist>,
        existingOrders: List<PrimaryOrder>,
        isAdmin: Boolean,
        assignedMr: MrStaff
    ): Result<PreparedPurchaseConfirmation> {
        val state = _uiState.value
        val stockist = visibleStockists.firstOrNull { it.id == state.selectedStockistId }
            ?: return Result.failure(IllegalArgumentException("Select a stockist before saving this purchase bill."))

        if (!isAdmin && stockist.mrId != assignedMr.id) {
            return Result.failure(SecurityException("You can only upload purchase bills for your own assigned stockists."))
        }
        val cleanInvoice = state.invoiceNumber.trim()
        if (cleanInvoice.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter the invoice / bill number to prevent duplicate uploads."))
        }
        if (!state.purchaseDate.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) {
            return Result.failure(IllegalArgumentException("Enter a valid purchase date (YYYY-MM-DD)."))
        }
        if (state.rows.isEmpty()) {
            return Result.failure(IllegalArgumentException("No product rows ready to save. Upload a PDF or add a row manually."))
        }
        if (state.rows.size > 50) {
            return Result.failure(IllegalArgumentException("A single purchase bill supports up to 50 line items. Remove extra rows or split the bill."))
        }
        if (state.rows.any { it.productName.trim().isBlank() || it.totalUnitsForStock <= 0L }) {
            return Result.failure(IllegalArgumentException("Every row must have a product name and quantity greater than 0."))
        }
        if (hasDuplicateInvoiceForStockist(stockist.id, cleanInvoice, existingOrders)) {
            return Result.failure(IllegalStateException("Duplicate blocked: Invoice #$cleanInvoice is already uploaded for ${stockist.stockistName}."))
        }
        val media = state.media
        if (media != null && hasDuplicateHash(media.documentHash, stockist.mrId, existingOrders)) {
            return Result.failure(IllegalStateException("Duplicate blocked: This exact PDF file was already uploaded."))
        }

        val orderItems = buildPrimaryOrderItems(state.rows)
        val persistKey = "${normalizeIdentifierKey(stockist.id)}_${normalizeIdentifierKey(cleanInvoice)}_${media?.documentHash?.take(8).orEmpty()}"
        val savedPath = if (media != null) {
            pdfPersister(context, persistKey, media).orEmpty()
        } else {
            state.savedPdfPath
        }

        _uiState.update { it.copy(isSaving = true, saveError = null, savedPdfPath = savedPath) }

        val metadata = PurchaseBillMetadata(
            invoiceNumber = cleanInvoice,
            supplierName = state.supplierName.trim(),
            sourceFileName = media?.fileName.orEmpty(),
            sourcePdfPath = savedPath,
            sourceMimeType = media?.mimeType.orEmpty(),
            sourcePageCount = media?.totalPageCount ?: 0,
            batchSummary = PrimaryOrder.buildBatchSummary(orderItems)
        )
        return Result.success(
            PreparedPurchaseConfirmation(
                mrStaff = MrStaff.fromId(stockist.mrId),
                stockist = stockist,
                orderDate = state.purchaseDate,
                items = orderItems,
                remarks = state.remarks.trim().ifBlank { "Uploaded via Purchase Bill PDF ($cleanInvoice)" },
                sourceDocumentHash = media?.documentHash.orEmpty(),
                billMetadata = metadata
            )
        )
    }

    fun onSaveError(message: String) {
        _uiState.update { it.copy(isSaving = false, saveError = message) }
    }

    fun onSaveSuccess(prepared: PreparedPurchaseConfirmation) {
        val totalQty = prepared.items.sumOf { it.quantity }
        val totalAmt = prepared.items.sumOf { it.total }
        val summary = "Saved Invoice #${prepared.billMetadata.invoiceNumber} for ${prepared.stockist.stockistName}: " +
            "${prepared.items.size} row(s), +$totalQty units added to stock (₹${totalAmt.roundToLong()})."
        _uiState.update {
            it.copy(
                isSaving = false,
                saveError = null,
                saveSuccessSummary = summary
            )
        }
    }

    private fun recomputeDuplicates(
        state: StockistPurchasePdfUiState,
        existingOrders: List<PrimaryOrder>
    ): StockistPurchasePdfUiState {
        val invWarning = findDuplicateInvoiceWarning(state.selectedStockistId, state.invoiceNumber, existingOrders)
        val hashWarning = state.media?.let {
            findDuplicateHashWarning(it.documentHash, state.selectedStockistId, state.selectedMr.id, existingOrders)
        }.orEmpty()
        return state.copy(
            duplicateInvoiceMatch = invWarning,
            duplicateHashMatch = hashWarning
        )
    }

    private fun toDraftRow(row: StockistPurchaseEditableRow) = PurchaseBillDraftRow(
        rowId = row.rowId,
        productCode = row.productCode,
        productName = row.productName,
        packSize = row.packSize,
        batchNumber = row.batchNumber,
        purchaseQty = row.purchaseQty,
        freeQty = row.freeQty,
        unitMrp = row.unitMrp,
        unitPtr = row.unitRate,
        lineAmount = row.billedLineAmount,
        matchConfidence = row.matchConfidence,
        uncertaintyReason = row.note,
        isConfirmedByUser = row.isManuallyVerified
    )

    companion object {
        private const val TAG = "StockistPurchasePdfVM"

        data class VariantMatch(val variant: ProductPackVariant, val confidence: MatchConfidence)

        fun matchCatalogVariant(
            code: String,
            name: String,
            packSize: String,
            variants: List<ProductPackVariant>
        ): VariantMatch? {
            if (variants.isEmpty()) return null
            val cleanCode = ProductCatalogMatcher.normalizeCode(code)
            val cleanName = ProductCatalogMatcher.normalizeName(name)
            val cleanPack = normalizeIdentifierKey(extractPackSizeLabel(name, packSize))

            // 1. Exact product code match (prefer matching pack size if multiple)
            if (cleanCode.isNotBlank()) {
                val codeMatches = variants.filter { ProductCatalogMatcher.normalizeCode(it.productCode) == cleanCode }
                if (codeMatches.isNotEmpty()) {
                    val exactPack = codeMatches.firstOrNull {
                        cleanPack.isBlank() || normalizeIdentifierKey(it.packSizeLabel) == cleanPack
                    }
                    if (exactPack != null) return VariantMatch(exactPack, MatchConfidence.HIGH)
                    return VariantMatch(codeMatches.first(), MatchConfidence.MEDIUM)
                }
            }

            // 2. Exact base name + pack size match
            if (cleanName.isNotBlank()) {
                val nameMatches = variants.filter {
                    ProductCatalogMatcher.normalizeName(it.productName) == cleanName ||
                        ProductCatalogMatcher.normalizeNameWithPack("${it.productName} ${it.packSizeLabel}") ==
                        ProductCatalogMatcher.normalizeNameWithPack(name)
                }
                if (nameMatches.isNotEmpty()) {
                    if (cleanPack.isNotBlank()) {
                        val withPack = nameMatches.firstOrNull { normalizeIdentifierKey(it.packSizeLabel) == cleanPack }
                        if (withPack != null) return VariantMatch(withPack, MatchConfidence.HIGH)
                    } else if (nameMatches.size == 1) {
                        return VariantMatch(nameMatches.single(), MatchConfidence.MEDIUM)
                    }
                    return VariantMatch(nameMatches.first(), MatchConfidence.LOW)
                }

                // 3. Contains fallback for slight spelling differences
                val partial = variants.firstOrNull { variant ->
                    val vn = ProductCatalogMatcher.normalizeName(variant.productName)
                    vn.length >= 5 && (cleanName.contains(vn) || vn.contains(cleanName)) &&
                        (cleanPack.isBlank() || normalizeIdentifierKey(variant.packSizeLabel) == cleanPack)
                }
                if (partial != null) return VariantMatch(partial, MatchConfidence.LOW)
            }
            return null
        }

        fun mapDraftToEditableRow(
            draft: PurchaseBillDraftRow,
            variants: List<ProductPackVariant>
        ): StockistPurchaseEditableRow {
            val variantMatch = matchCatalogVariant(
                code = draft.matchedProductCode.ifBlank { draft.productCode },
                name = draft.matchedProductName.ifBlank { draft.productName },
                packSize = draft.packSize,
                variants = variants
            )
            val resolvedVariant = variantMatch?.variant
            val effectivePack = draft.packSize.ifBlank { resolvedVariant?.packSizeLabel.orEmpty() }
            val fallbackId = normalizeIdentifierKey(draft.productCode.ifBlank { draft.productName }).ifBlank { "custom_item" }
            val fallbackPackId = normalizeIdentifierKey(effectivePack).ifBlank { "std" }
            val resolvedRate = when {
                draft.unitPtr > 0.0 -> draft.unitPtr
                resolvedVariant != null && resolvedVariant.ptr > 0.0 -> resolvedVariant.ptr
                resolvedVariant != null && resolvedVariant.sellingPrice > 0.0 -> resolvedVariant.sellingPrice
                else -> 0.0
            }
            val effectiveConfidence = when {
                variantMatch != null && variantMatch.confidence == MatchConfidence.HIGH -> MatchConfidence.HIGH
                draft.matchConfidence == MatchConfidence.HIGH -> MatchConfidence.HIGH
                variantMatch != null && variantMatch.confidence == MatchConfidence.MEDIUM -> MatchConfidence.MEDIUM
                draft.matchConfidence == MatchConfidence.MEDIUM -> MatchConfidence.MEDIUM
                variantMatch != null -> variantMatch.confidence
                else -> draft.matchConfidence
            }
            return StockistPurchaseEditableRow(
                rowId = draft.rowId,
                productId = resolvedVariant?.productId ?: fallbackId,
                packSizeId = resolvedVariant?.packSizeId ?: fallbackPackId,
                productCode = draft.productCode.ifBlank { resolvedVariant?.productCode.orEmpty() },
                productName = draft.productName.ifBlank { resolvedVariant?.productName.orEmpty() },
                matchedCatalogLabel = resolvedVariant?.let { "${it.productName} (${it.packSizeLabel})" }.orEmpty(),
                packSize = effectivePack,
                batchNumber = draft.batchNumber.trim(),
                purchaseQty = draft.purchaseQty.coerceAtLeast(0L),
                freeQty = draft.freeQty.coerceAtLeast(0L),
                unitRate = resolvedRate,
                unitMrp = if (draft.unitMrp > 0.0) draft.unitMrp else (resolvedVariant?.mrp ?: 0.0),
                matchConfidence = effectiveConfidence,
                note = draft.uncertaintyReason,
                isManuallyVerified = draft.isConfirmedByUser
            )
        }

        fun hasDuplicateInvoiceForStockist(
            stockistId: String,
            invoiceNumber: String,
            existingOrders: List<PrimaryOrder>
        ): Boolean {
            val key = PrimaryOrder.buildNormalizedInvoiceKey(stockistId, invoiceNumber)
            if (key.isBlank()) return false
            return existingOrders.any { order ->
                !order.isCancelled && (
                    order.normalizedInvoiceKey == key ||
                        PrimaryOrder.buildNormalizedInvoiceKey(order.stockistId, order.invoiceNumber) == key
                    )
            }
        }

        fun findDuplicateInvoiceWarning(
            stockistId: String,
            invoiceNumber: String,
            existingOrders: List<PrimaryOrder>
        ): String {
            if (stockistId.isBlank() || invoiceNumber.isBlank()) return ""
            return if (hasDuplicateInvoiceForStockist(stockistId, invoiceNumber, existingOrders)) {
                "Duplicate bill detected: Invoice #${invoiceNumber.trim()} is already saved for this stockist."
            } else ""
        }

        fun hasDuplicateHash(
            documentHash: String,
            mrId: String,
            existingOrders: List<PrimaryOrder>
        ): Boolean {
            if (documentHash.isBlank()) return false
            return existingOrders.any { order ->
                !order.isCancelled && order.mrId == mrId && order.sourceDocumentHash == documentHash
            }
        }

        fun findDuplicateHashWarning(
            documentHash: String,
            stockistId: String,
            mrId: String,
            existingOrders: List<PrimaryOrder>
        ): String {
            if (documentHash.isBlank()) return ""
            val match = existingOrders.firstOrNull { order ->
                !order.isCancelled && order.mrId == mrId && order.sourceDocumentHash == documentHash
            } ?: return ""
            val stockistLabel = if (match.stockistId == stockistId || match.stockistName.isNotBlank()) {
                match.stockistName.ifBlank { "this stockist" }
            } else "your account"
            return "Duplicate PDF detected: this exact file was already uploaded (${match.orderDate}) for $stockistLabel."
        }

        fun buildPrimaryOrderItems(rows: List<StockistPurchaseEditableRow>): List<PrimaryOrderItem> =
            rows.map { row ->
                val qtyForStock = row.totalUnitsForStock.coerceAtLeast(1L)
                // Preserve exact billed rupee total even when free/scheme units are included.
                val effectiveRate = if (row.freeQty > 0L) {
                    row.billedLineAmount / qtyForStock
                } else {
                    row.unitRate.coerceAtLeast(0.0)
                }
                val resolvedProductId = row.productId.ifBlank {
                    normalizeIdentifierKey(row.productCode.ifBlank { row.productName }).ifBlank { "item" }
                }
                val resolvedPackId = row.packSizeId.ifBlank {
                    normalizeIdentifierKey(row.packSize).ifBlank { "std" }
                }
                val keyPair = productPackCompositeKey(resolvedProductId, resolvedPackId)
                PrimaryOrderItem.create(
                    productId = resolvedProductId.ifBlank { keyPair },
                    packSizeId = resolvedPackId,
                    productCode = row.productCode.trim(),
                    productName = row.productName.trim(),
                    packSizeLabel = row.packSize.trim().ifBlank { "Standard" },
                    quantity = qtyForStock,
                    rate = effectiveRate,
                    batchNumber = row.batchNumber.trim()
                )
            }

        private fun Double.ifZero(fallback: Double): Double = if (this > 0.0) this else fallback
    }
}
