package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiDocumentExtractor
import com.example.data.ai.DocumentExtractionService
import com.example.data.model.AyurvedicProduct
import com.example.data.model.EditableScanRow
import com.example.data.model.MatchConfidence
import com.example.data.model.POB_DISCOUNT_PERCENT
import com.example.data.model.PriceListItem
import com.example.data.model.PrimaryOrderItem
import com.example.data.model.ScannedOrderItem
import com.example.data.model.ScannedPriceList
import com.example.data.model.ScannerSection
import com.example.data.model.StockStatementItem
import com.example.data.model.UiState
import com.example.data.model.extractPackSizeLabel
import com.example.data.model.normalizeIdentifierKey
import com.example.util.DocumentMediaLoader
import com.example.util.ExcelIoHelper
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

data class ScannerDraftState(
    val section: ScannerSection = ScannerSection.PRICE_LIST,
    val media: LoadedDocumentMedia? = null,
    val extractionState: UiState<Unit>? = null,
    val pdfProgress: PdfBatchExtractionProgress = PdfBatchExtractionProgress(),
    val isDuplicateDocument: Boolean = false,
    val allowDuplicateOverride: Boolean = false,
    val headerNameOrTitle: String = "",
    val documentDate: String = SalesViewModel.todayIso(),
    val remarks: String = "",
    val rows: List<EditableScanRow> = emptyList(),
    val userReviewedAllValues: Boolean = false,
    val asmApprovedForSave: Boolean = false,
    val submissionKey: String = UUID.randomUUID().toString()
) {
    val unconfirmedCount: Int
        get() = rows.count { it.needsUserConfirmation(section) }

    val validRowCount: Int
        get() = rows.count { !it.requiresReview(section) }

    val uncertainRowCount: Int
        get() = rows.count { it.requiresReview(section) }

    val hasAnyRows: Boolean
        get() = rows.isNotEmpty()

    val canSave: Boolean
        get() = media != null &&
            hasAnyRows &&
            unconfirmedCount == 0 &&
            userReviewedAllValues &&
            (!isDuplicateDocument || allowDuplicateOverride) &&
            (section != ScannerSection.PRICE_LIST || asmApprovedForSave) &&
            headerNameOrTitle.trim().length >= 2 &&
            documentDate.trim().matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))

    fun canSaveForRole(isAdmin: Boolean): Boolean =
        canSave && (section != ScannerSection.PRICE_LIST || isAdmin)
}

class ScannerViewModel(
    private val extractor: DocumentExtractionService = AiDocumentExtractor(),
    private val batchRenderer: PdfBatchRenderer = defaultPdfBatchRenderer
) : ViewModel() {

    private val _draft = MutableStateFlow(ScannerDraftState())
    val draft: StateFlow<ScannerDraftState> = _draft.asStateFlow()

    private var appContext: Context? = null
    private var loadJob: Job? = null
    private var extractionJob: Job? = null

    fun selectSection(section: ScannerSection) {
        if (_draft.value.section == section) return
        loadJob?.cancel()
        extractionJob?.cancel()
        _draft.value = ScannerDraftState(section = section)
    }

    fun clearDraft() {
        loadJob?.cancel()
        extractionJob?.cancel()
        val activeSection = _draft.value.section
        _draft.value = ScannerDraftState(section = activeSection)
    }

    fun reportMediaError(message: String) {
        _draft.update { it.copy(extractionState = UiState.Error(message)) }
    }

    fun loadPickedUri(
        context: Context,
        uri: Uri,
        existingHashesForSection: Set<String>
    ) {
        appContext = context.applicationContext
        loadJob?.cancel()
        extractionJob?.cancel()
        loadJob = viewModelScope.launch {
            _draft.update {
                it.copy(
                    extractionState = UiState.Loading,
                    pdfProgress = PdfBatchExtractionProgress(),
                    rows = emptyList(),
                    isDuplicateDocument = false,
                    allowDuplicateOverride = false,
                    userReviewedAllValues = false,
                    asmApprovedForSave = false,
                    submissionKey = UUID.randomUUID().toString()
                )
            }
            val loaded = DocumentMediaLoader.loadFromUri(context, uri)
            loaded.onSuccess { media ->
                val isDuplicate = media.documentHash in existingHashesForSection
                _draft.update {
                    val effectiveBatchSize = effectivePdfBatchSize(it.section)
                    it.copy(
                        media = media,
                        extractionState = null,
                        pdfProgress = PdfBatchExtractionProgress(
                            totalPages = media.totalPageCount,
                            totalBatches = if (media.isPdf && media.totalPageCount > effectiveBatchSize) {
                                DocumentMediaLoader.createPdfBatches(media.totalPageCount, batchSize = effectiveBatchSize).size
                            } else {
                                1
                            }
                        ),
                        isDuplicateDocument = isDuplicate,
                        headerNameOrTitle = when (it.section) {
                            ScannerSection.PRICE_LIST -> media.fileName.substringBeforeLast('.').ifBlank { "Vaidyaratnam Price List" }
                            else -> it.headerNameOrTitle
                        }
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.e(TAG, "Failed to load document URI", err)
                _draft.update {
                    it.copy(
                        media = null,
                        pdfProgress = PdfBatchExtractionProgress(),
                        extractionState = UiState.Error(err.localizedMessage ?: "Failed to read selected file.")
                    )
                }
            }
        }
    }

    private fun effectivePdfBatchSize(section: ScannerSection): Int =
        if (section == ScannerSection.PRICE_LIST) 1 else DocumentMediaLoader.DEFAULT_PDF_BATCH_SIZE

    fun startExtraction(latestPriceList: ScannedPriceList?) {
        val current = _draft.value
        val media = current.media ?: return
        if (current.extractionState is UiState.Loading) return

        extractionJob?.cancel()
        extractionJob = viewModelScope.launch {
            if (media.isSpreadsheet && media.spreadsheetBytes != null) {
                runSpreadsheetExtraction(current, media, latestPriceList)
                return@launch
            }
            val totalPages = media.totalPageCount.coerceAtLeast(1)
            val batchSize = effectivePdfBatchSize(current.section)
            val useBatchedPdfPipeline = media.isPdf && totalPages > batchSize

            if (!useBatchedPdfPipeline) {
                runSinglePassExtraction(current, media, totalPages, latestPriceList)
            } else {
                val batches = DocumentMediaLoader.createPdfBatches(
                    totalPages = totalPages,
                    batchSize = batchSize
                )
                _draft.update {
                    it.copy(
                        extractionState = UiState.Loading,
                        rows = emptyList(),
                        userReviewedAllValues = false,
                        asmApprovedForSave = false,
                        pdfProgress = PdfBatchExtractionProgress(
                            isExtracting = true,
                            currentPage = 1,
                            totalPages = totalPages,
                            currentBatchIndex = 1,
                            totalBatches = batches.size,
                            completedPages = emptySet(),
                            failedBatches = emptyList(),
                            duplicatesMergedCount = 0,
                            secondPassAttemptedCount = 0,
                            secondPassResolvedCount = 0,
                            statusText = if (current.section == ScannerSection.PRICE_LIST) {
                                "Page 1 of $totalPages • Scanning each Price List page independently..."
                            } else {
                                "Page 1 of $totalPages • Starting ${batches.size} batches..."
                            }
                        )
                    )
                }
                executeBatchSequence(
                    media = media,
                    batchesToRun = batches,
                    totalPages = totalPages,
                    totalBatchCount = batches.size,
                    latestPriceList = latestPriceList
                )
            }
        }
    }

    fun retryFailedBatches(latestPriceList: ScannedPriceList?) {
        val current = _draft.value
        val media = current.media ?: return
        if (current.extractionState is UiState.Loading) return
        val failedList = current.pdfProgress.failedBatches
        if (failedList.isEmpty()) {
            startExtraction(latestPriceList)
            return
        }

        val totalPages = media.totalPageCount.coerceAtLeast(1)
        val batchesToRetry = failedList.map { it.batch }

        extractionJob?.cancel()
        extractionJob = viewModelScope.launch {
            _draft.update { state ->
                state.copy(
                    extractionState = UiState.Loading,
                    pdfProgress = state.pdfProgress.copy(
                        isExtracting = true,
                        failedBatches = emptyList(),
                        currentPage = batchesToRetry.first().startPage,
                        currentBatchIndex = 1,
                        totalBatches = batchesToRetry.size,
                        statusText = "Retrying ${batchesToRetry.first().formatLabel(totalPages)}..."
                    )
                )
            }
            executeBatchSequence(
                media = media,
                batchesToRun = batchesToRetry,
                totalPages = totalPages,
                totalBatchCount = batchesToRetry.size,
                latestPriceList = latestPriceList
            )
        }
    }

    private fun runSpreadsheetExtraction(
        current: ScannerDraftState,
        media: LoadedDocumentMedia,
        latestPriceList: ScannedPriceList?
    ) {
        _draft.update {
            it.copy(
                extractionState = UiState.Loading,
                pdfProgress = PdfBatchExtractionProgress(
                    isExtracting = true,
                    currentPage = 1,
                    totalPages = 1,
                    currentBatchIndex = 1,
                    totalBatches = 1,
                    statusText = "Reading Excel / CSV spreadsheet..."
                )
            )
        }
        try {
            val rawRows = ExcelIoHelper.parseSpreadsheetBytes(media.spreadsheetBytes!!, media.fileName)
            require(rawRows.isNotEmpty()) { "Spreadsheet has no readable rows." }
            val header = rawRows.first().map { it.trim().lowercase() }
            fun colIdx(vararg keys: String): Int =
                header.indexOfFirst { h -> keys.any { k -> h.contains(k) } }
            val codeIdx = colIdx("code", "sku", "id")
            val nameIdx = colIdx("product", "item", "name", "particular")
            val packIdx = colIdx("pack", "size", "unit")
            val catIdx = colIdx("category", "group", "type")
            val qtyIdx = colIdx("qty", "quantity", "stock", "closing", "available")
            val freeIdx = colIdx("free", "scheme")
            val mrpIdx = colIdx("mrp")
            val ptrIdx = colIdx("ptr", "rate", "price")
            val valIdx = colIdx("value", "amount", "total")
            val startRow = if (codeIdx >= 0 || nameIdx >= 0 || qtyIdx >= 0 || mrpIdx >= 0 || ptrIdx >= 0) 1 else 0

            val parsed = rawRows.drop(startRow).mapNotNull { cells ->
                val rawCode = if (codeIdx >= 0) cells.getOrElse(codeIdx) { "" }.trim() else ""
                val rawName = when {
                    nameIdx >= 0 -> cells.getOrElse(nameIdx) { "" }.trim()
                    cells.size >= 2 && codeIdx == 0 -> cells[1].trim()
                    else -> cells.firstOrNull()?.trim().orEmpty()
                }
                if (rawName.isBlank() && rawCode.isBlank()) return@mapNotNull null
                val rawPack = if (packIdx >= 0) cells.getOrElse(packIdx) { "" }.trim() else extractPackSizeLabel(rawName)
                val rawCat = if (catIdx >= 0) cells.getOrElse(catIdx) { "" }.trim() else ""
                val rawQty = if (qtyIdx >= 0) cells.getOrElse(qtyIdx) { "" }.replace(",", "").toDoubleOrNull()?.toLong() ?: 0L else 0L
                val rawFree = if (freeIdx >= 0) cells.getOrElse(freeIdx) { "" }.replace(",", "").toDoubleOrNull()?.toLong() ?: 0L else 0L
                val rawMrp = if (mrpIdx >= 0) cells.getOrElse(mrpIdx) { "" }.replace(",", "").replace("₹", "").toDoubleOrNull() ?: 0.0 else 0.0
                val rawPtr = if (ptrIdx >= 0) cells.getOrElse(ptrIdx) { "" }.replace(",", "").replace("₹", "").toDoubleOrNull() ?: 0.0 else 0.0
                val rawVal = if (valIdx >= 0) cells.getOrElse(valIdx) { "" }.replace(",", "").replace("₹", "").toDoubleOrNull() ?: 0.0 else 0.0

                EditableScanRow(
                    rowId = UUID.randomUUID().toString(),
                    productCode = rawCode,
                    productName = rawName,
                    packSize = rawPack,
                    category = rawCat,
                    quantity = rawQty.coerceAtLeast(0L),
                    freeQuantity = rawFree.coerceAtLeast(0L),
                    mrp = rawMrp.coerceAtLeast(0.0),
                    ptr = rawPtr.coerceAtLeast(0.0),
                    stockValue = rawVal.coerceAtLeast(0.0),
                    originalProductCode = rawCode,
                    originalProductName = rawName,
                    originalCategory = rawCat,
                    originalMrp = rawMrp.coerceAtLeast(0.0),
                    originalPtr = rawPtr.coerceAtLeast(0.0),
                    isConfirmedByUser = false
                )
            }
            val merged = ProductCatalogMatcher.mergeAndDeduplicateScanRows(
                existingRows = emptyList(),
                incomingRows = parsed,
                section = current.section,
                latestPriceList = latestPriceList
            )
            _draft.update {
                it.copy(
                    extractionState = UiState.Success(Unit),
                    pdfProgress = it.pdfProgress.copy(
                        isExtracting = false,
                        currentPage = 1,
                        totalPages = 1,
                        completedPages = setOf(1),
                        duplicatesMergedCount = merged.duplicatesMergedCount,
                        statusText = "Imported ${merged.rows.size} rows from ${media.fileName}"
                    ),
                    headerNameOrTitle = it.headerNameOrTitle.ifBlank { media.fileName.substringBeforeLast('.') },
                    rows = merged.rows,
                    userReviewedAllValues = false,
                    submissionKey = UUID.randomUUID().toString()
                )
            }
        } catch (e: Exception) {
            _draft.update {
                it.copy(
                    extractionState = UiState.Error(e.localizedMessage ?: "Failed to read Excel / CSV spreadsheet."),
                    pdfProgress = it.pdfProgress.copy(isExtracting = false, statusText = "Import failed")
                )
            }
        }
    }

    private suspend fun runSinglePassExtraction(
        current: ScannerDraftState,
        media: LoadedDocumentMedia,
        totalPages: Int,
        latestPriceList: ScannedPriceList?
    ) {
        _draft.update {
            it.copy(
                extractionState = UiState.Loading,
                pdfProgress = PdfBatchExtractionProgress(
                    isExtracting = true,
                    currentPage = 1,
                    totalPages = totalPages,
                    currentBatchIndex = 1,
                    totalBatches = 1,
                    statusText = if (totalPages > 1) "Scanning Pages 1–$totalPages of $totalPages..." else "Page 1 of 1 • Extracting table..."
                )
            )
        }
        try {
            val res = extractor.extractDocument(
                section = current.section,
                media = media,
                latestPriceList = latestPriceList
            )
            res.onSuccess { extracted ->
                var finalExtracted = extracted
                var pass2Attempted = 0
                var pass2Resolved = 0
                if (current.section == ScannerSection.PRICE_LIST && media.pageBitmaps.isNotEmpty()) {
                    val unclearRows = extracted.rows.filter {
                        it.effectiveUncertainFields(ScannerSection.PRICE_LIST).isNotEmpty() || !it.isConfirmedByUser
                    }
                    if (unclearRows.isNotEmpty()) {
                        pass2Attempted = unclearRows.size
                        _draft.update {
                            it.copy(
                                pdfProgress = it.pdfProgress.copy(
                                    statusText = "Page 1 of $totalPages • Pass 2: Re-checking ${unclearRows.size} unclear row(s)..."
                                )
                            )
                        }
                        val retryRes = extractor.retryUnclearPriceListRows(
                            pageBitmap = media.pageBitmaps.first(),
                            unclearRows = unclearRows,
                            pageNumber = 1,
                            totalPages = totalPages,
                            latestPriceList = latestPriceList
                        )
                        retryRes.getOrNull()?.let { retriedRows ->
                            val (mergedPass2Rows, resolvedCount) = applySecondPassCorrections(
                                pass1Rows = extracted.rows,
                                retriedRows = retriedRows,
                                latestPriceList = latestPriceList
                            )
                            pass2Resolved = resolvedCount
                            finalExtracted = extracted.copy(
                                rows = mergedPass2Rows,
                                overallUncertain = mergedPass2Rows.any { !it.isConfirmedByUser }
                            )
                        }
                    }
                }
                val merged = ProductCatalogMatcher.mergeAndDeduplicateScanRows(
                    existingRows = emptyList(),
                    incomingRows = finalExtracted.rows,
                    section = current.section,
                    latestPriceList = latestPriceList
                )
                val defaultHeader = resolveHeaderName(
                    existingHeader = current.headerNameOrTitle,
                    extractedParty = finalExtracted.partyOrStockistName,
                    extractedTitle = finalExtracted.documentTitle
                )
                _draft.update {
                    it.copy(
                        extractionState = UiState.Success(Unit),
                        pdfProgress = it.pdfProgress.copy(
                            isExtracting = false,
                            currentPage = totalPages,
                            completedPages = (1..totalPages).toSet(),
                            failedBatches = emptyList(),
                            duplicatesMergedCount = merged.duplicatesMergedCount,
                            secondPassAttemptedCount = pass2Attempted,
                            secondPassResolvedCount = pass2Resolved,
                            statusText = if (pass2Attempted > 0) {
                                "Completed $totalPages page(s) • Pass 2 resolved $pass2Resolved/$pass2Attempted row(s)"
                            } else {
                                "Completed $totalPages of $totalPages page(s)"
                            }
                        ),
                        headerNameOrTitle = defaultHeader,
                        documentDate = finalExtracted.documentDate.ifBlank { it.documentDate },
                        remarks = finalExtracted.remarks,
                        rows = merged.rows,
                        userReviewedAllValues = !finalExtracted.overallUncertain && merged.rows.none { r -> r.needsUserConfirmation(it.section) },
                        submissionKey = UUID.randomUUID().toString()
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.e(TAG, "AI extraction returned failure", err)
                _draft.update {
                    it.copy(
                        extractionState = UiState.Error(err.localizedMessage ?: "Failed to extract table from document."),
                        pdfProgress = it.pdfProgress.copy(
                            isExtracting = false,
                            statusText = "Extraction failed"
                        )
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected extraction error", e)
            _draft.update {
                it.copy(
                    extractionState = UiState.Error(e.localizedMessage ?: "Extraction failed."),
                    pdfProgress = it.pdfProgress.copy(isExtracting = false)
                )
            }
        }
    }

    private suspend fun executeBatchSequence(
        media: LoadedDocumentMedia,
        batchesToRun: List<PdfPageBatch>,
        totalPages: Int,
        totalBatchCount: Int,
        latestPriceList: ScannedPriceList?
    ) {
        val newlyFailed = mutableListOf<FailedPageBatch>()
        var abortRemainingFatal: Throwable? = null

        for ((idx, batch) in batchesToRun.withIndex()) {
            if (abortRemainingFatal != null) {
                newlyFailed.add(
                    FailedPageBatch(
                        batch = batch,
                        errorMessage = abortRemainingFatal.localizedMessage ?: "Aborted due to critical error."
                    )
                )
                continue
            }

            _draft.update { state ->
                state.copy(
                    pdfProgress = state.pdfProgress.copy(
                        isExtracting = true,
                        currentPage = batch.startPage,
                        totalPages = totalPages,
                        currentBatchIndex = idx + 1,
                        totalBatches = totalBatchCount,
                        statusText = "Page ${batch.startPage} of $totalPages • ${batch.formatLabel(totalPages)}"
                    )
                )
            }

            val batchOutcome = processSingleBatch(
                media = media,
                batch = batch,
                totalPages = totalPages,
                latestPriceList = latestPriceList
            )

            when (batchOutcome) {
                is BatchOutcome.Success -> {
                    mergeExtractedBatchResult(
                        batch = batch,
                        totalPages = totalPages,
                        extracted = batchOutcome.result,
                        latestPriceList = latestPriceList
                    )
                }
                is BatchOutcome.SplitRecoverable -> {
                    // Dense 2-3 page batch hit output token limit -> retry individual pages in the batch
                    for (singlePage in batch.pageNumbers) {
                        val subBatch = PdfPageBatch(
                            batchIndex = batch.batchIndex,
                            startPage = singlePage,
                            endPage = singlePage
                        )
                        _draft.update { state ->
                            state.copy(
                                pdfProgress = state.pdfProgress.copy(
                                    currentPage = singlePage,
                                    statusText = "Page $singlePage of $totalPages • Retrying dense page..."
                                )
                            )
                        }
                        when (val subOutcome = processSingleBatch(media, subBatch, totalPages, latestPriceList)) {
                            is BatchOutcome.Success -> mergeExtractedBatchResult(
                                batch = subBatch,
                                totalPages = totalPages,
                                extracted = subOutcome.result,
                                latestPriceList = latestPriceList
                            )
                            is BatchOutcome.Fatal -> {
                                abortRemainingFatal = subOutcome.error
                                newlyFailed.add(FailedPageBatch(subBatch, subOutcome.error.localizedMessage ?: "Fatal extraction error."))
                            }
                            is BatchOutcome.Failed, is BatchOutcome.SplitRecoverable -> {
                                val err = (subOutcome as? BatchOutcome.Failed)?.error
                                newlyFailed.add(
                                    FailedPageBatch(
                                        batch = subBatch,
                                        errorMessage = err?.localizedMessage ?: "Failed extracting Page $singlePage of $totalPages."
                                    )
                                )
                            }
                        }
                    }
                }
                is BatchOutcome.Fatal -> {
                    abortRemainingFatal = batchOutcome.error
                    newlyFailed.add(
                        FailedPageBatch(
                            batch = batch,
                            errorMessage = batchOutcome.error.localizedMessage ?: "Extraction failed."
                        )
                    )
                }
                is BatchOutcome.Failed -> {
                    newlyFailed.add(
                        FailedPageBatch(
                            batch = batch,
                            errorMessage = batchOutcome.error.localizedMessage ?: "Failed on ${batch.formatLabel(totalPages)}."
                        )
                    )
                }
            }
        }

        _draft.update { state ->
            val completedCount = state.pdfProgress.completedPages.size
            if (newlyFailed.isEmpty()) {
                val allConfirmed = state.rows.isNotEmpty() &&
                    state.rows.none { it.needsUserConfirmation(state.section) }
                state.copy(
                    extractionState = UiState.Success(Unit),
                    userReviewedAllValues = state.userReviewedAllValues || allConfirmed,
                    submissionKey = UUID.randomUUID().toString(),
                    pdfProgress = state.pdfProgress.copy(
                        isExtracting = false,
                        currentPage = totalPages,
                        failedBatches = emptyList(),
                        statusText = "Completed all $totalPages pages (${state.rows.size} unique products)"
                    )
                )
            } else {
                val failedSummary = newlyFailed.joinToString(", ") { it.batch.formatLabel(totalPages) }
                val message = if (abortRemainingFatal != null) {
                    abortRemainingFatal.localizedMessage ?: "Extraction stopped on $failedSummary."
                } else {
                    "Extracted $completedCount of $totalPages page(s). Failed: $failedSummary. Partial results kept — tap Retry Failed Pages."
                }
                state.copy(
                    extractionState = UiState.Error(message),
                    pdfProgress = state.pdfProgress.copy(
                        isExtracting = false,
                        failedBatches = newlyFailed,
                        statusText = "$completedCount of $totalPages pages done • ${newlyFailed.size} batch(es) need retry"
                    )
                )
            }
        }
    }

    private sealed interface BatchOutcome {
        data class Success(val result: com.example.data.ai.ExtractedDocumentResult) : BatchOutcome
        data class SplitRecoverable(val error: Throwable) : BatchOutcome
        data class Failed(val error: Throwable) : BatchOutcome
        data class Fatal(val error: Throwable) : BatchOutcome
    }

    private suspend fun processSingleBatch(
        media: LoadedDocumentMedia,
        batch: PdfPageBatch,
        totalPages: Int,
        latestPriceList: ScannedPriceList?
    ): BatchOutcome {
        val currentSection = _draft.value.section
        val activeRenderer: PdfBatchRenderer = if (
            currentSection == ScannerSection.PRICE_LIST && batchRenderer === defaultPdfBatchRenderer
        ) {
            highDetailPdfBatchRenderer
        } else {
            batchRenderer
        }
        val renderResult = activeRenderer(appContext, media, batch.startPage, batch.endPage) { pageNum ->
            _draft.update { state ->
                state.copy(
                    pdfProgress = state.pdfProgress.copy(
                        currentPage = pageNum,
                        statusText = "Page $pageNum of $totalPages • Preparing high-detail OCR..."
                    )
                )
            }
        }
        val renderedBitmaps = renderResult.getOrElse { err ->
            if (err is CancellationException) throw err
            return BatchOutcome.Failed(err)
        }

        return try {
            _draft.update { state ->
                state.copy(
                    pdfProgress = state.pdfProgress.copy(
                        currentPage = batch.endPage.coerceAtMost(totalPages),
                        statusText = "Page ${batch.startPage} of $totalPages • Extracting ${batch.formatLabel(totalPages)}..."
                    )
                )
            }
            val res = extractor.extractDocumentBatch(
                section = currentSection,
                pageBitmaps = renderedBitmaps,
                startPage = batch.startPage,
                endPage = batch.endPage,
                totalPages = totalPages,
                latestPriceList = latestPriceList
            )
            res.fold(
                onSuccess = { extracted ->
                    var finalResult = extracted
                    if (currentSection == ScannerSection.PRICE_LIST && renderedBitmaps.isNotEmpty()) {
                        val unclearRows = extracted.rows.filter {
                            it.effectiveUncertainFields(ScannerSection.PRICE_LIST).isNotEmpty() || !it.isConfirmedByUser
                        }
                        if (unclearRows.isNotEmpty()) {
                            _draft.update { state ->
                                state.copy(
                                    pdfProgress = state.pdfProgress.copy(
                                        secondPassAttemptedCount = state.pdfProgress.secondPassAttemptedCount + unclearRows.size,
                                        statusText = "Page ${batch.startPage} of $totalPages • Pass 2: Re-checking ${unclearRows.size} unclear row(s)..."
                                    )
                                )
                            }
                            val retryRes = extractor.retryUnclearPriceListRows(
                                pageBitmap = renderedBitmaps.first(),
                                unclearRows = unclearRows,
                                pageNumber = batch.startPage,
                                totalPages = totalPages,
                                latestPriceList = latestPriceList
                            )
                            retryRes.getOrNull()?.let { retriedRows ->
                                val (mergedPass2, resolvedCount) = applySecondPassCorrections(
                                    pass1Rows = extracted.rows,
                                    retriedRows = retriedRows,
                                    latestPriceList = latestPriceList
                                )
                                if (resolvedCount > 0) {
                                    _draft.update { state ->
                                        state.copy(
                                            pdfProgress = state.pdfProgress.copy(
                                                secondPassResolvedCount = state.pdfProgress.secondPassResolvedCount + resolvedCount
                                            )
                                        )
                                    }
                                }
                                finalResult = extracted.copy(
                                    rows = mergedPass2,
                                    overallUncertain = mergedPass2.any { !it.isConfirmedByUser }
                                )
                            }
                        }
                    }
                    BatchOutcome.Success(finalResult)
                },
                onFailure = { err ->
                    if (err is CancellationException) throw err
                    when {
                        AiDocumentExtractor.isFatalSessionFailure(err) -> BatchOutcome.Fatal(err)
                        batch.pageCount > 1 && AiDocumentExtractor.isTokenLimitFailure(err) ->
                            BatchOutcome.SplitRecoverable(err)
                        else -> BatchOutcome.Failed(err)
                    }
                }
            )
        } finally {
            recycleTemporaryBatchBitmaps(media, renderedBitmaps)
        }
    }

    private fun applySecondPassCorrections(
        pass1Rows: List<EditableScanRow>,
        retriedRows: List<EditableScanRow>,
        latestPriceList: ScannedPriceList?
    ): Pair<List<EditableScanRow>, Int> {
        if (retriedRows.isEmpty()) return pass1Rows to 0
        val retryById = retriedRows.associateBy { it.rowId }
        var resolvedCount = 0
        val updated = pass1Rows.map { row1 ->
            val row2 = retryById[row1.rowId] ?: return@map row1
            val wasUnclear = row1.effectiveUncertainFields(ScannerSection.PRICE_LIST).isNotEmpty() || !row1.isConfirmedByUser
            val merged = row1.copy(
                productCode = row2.productCode.takeIf { it.isNotBlank() } ?: row1.productCode,
                productName = row2.productName.takeIf { it.isNotBlank() } ?: row1.productName,
                category = row2.category.takeIf { it.isNotBlank() } ?: row1.category,
                packSize = row2.packSize.takeIf { it.isNotBlank() } ?: row1.packSize,
                mrp = if (row2.mrp > 0.0) row2.mrp else row1.mrp,
                ptr = if (row2.ptr > 0.0) row2.ptr else row1.ptr,
                sellingPrice = if (row2.sellingPrice > 0.0) row2.sellingPrice else row1.sellingPrice,
                uncertainFields = row2.uncertainFields,
                uncertaintyReason = row2.uncertaintyReason,
                // Keep immutable Pass-1 originals for manual audit/comparison
                originalProductCode = row1.originalProductCode.ifBlank { row1.productCode },
                originalProductName = row1.originalProductName.ifBlank { row1.productName },
                originalCategory = row1.originalCategory.ifBlank { row1.category },
                originalMrp = if (row1.originalMrp > 0.0) row1.originalMrp else row1.mrp,
                originalPtr = if (row1.originalPtr > 0.0) row1.originalPtr else row1.ptr
            )
            val enriched = ProductCatalogMatcher.enrichRowWithCatalog(
                row = merged,
                latestPriceList = latestPriceList,
                section = ScannerSection.PRICE_LIST
            )
            val nowClean = enriched.effectiveUncertainFields(ScannerSection.PRICE_LIST).isEmpty() && !enriched.requiresReview(ScannerSection.PRICE_LIST)
            if (wasUnclear && nowClean) {
                resolvedCount += 1
            }
            enriched.copy(isConfirmedByUser = row2.isConfirmedByUser || nowClean)
        }
        return updated to resolvedCount
    }

    private fun mergeExtractedBatchResult(
        batch: PdfPageBatch,
        totalPages: Int,
        extracted: com.example.data.ai.ExtractedDocumentResult,
        latestPriceList: ScannedPriceList?
    ) {
        _draft.update { state ->
            val merged = ProductCatalogMatcher.mergeAndDeduplicateScanRows(
                existingRows = state.rows,
                incomingRows = extracted.rows,
                section = state.section,
                latestPriceList = latestPriceList
            )
            val resolvedHeader = resolveHeaderName(
                existingHeader = state.headerNameOrTitle,
                extractedParty = extracted.partyOrStockistName,
                extractedTitle = extracted.documentTitle
            )
            val combinedRemarks = listOf(state.remarks, extracted.remarks)
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(" | ")
            val updatedCompleted = state.pdfProgress.completedPages + batch.pageNumbers
            state.copy(
                headerNameOrTitle = resolvedHeader,
                documentDate = extracted.documentDate.ifBlank { state.documentDate },
                remarks = combinedRemarks,
                rows = merged.rows,
                userReviewedAllValues = false,
                pdfProgress = state.pdfProgress.copy(
                    currentPage = batch.endPage.coerceAtMost(totalPages),
                    completedPages = updatedCompleted,
                    duplicatesMergedCount = state.pdfProgress.duplicatesMergedCount + merged.duplicatesMergedCount,
                    statusText = "Page ${batch.endPage} of $totalPages • ${merged.rows.size} products extracted"
                )
            )
        }
    }

    private fun resolveHeaderName(
        existingHeader: String,
        extractedParty: String,
        extractedTitle: String
    ): String = when {
        existingHeader.isNotBlank() -> existingHeader
        extractedParty.isNotBlank() -> extractedParty
        extractedTitle.isNotBlank() -> extractedTitle
        else -> ""
    }

    fun updateHeaderName(value: String) {
        _draft.update { it.copy(headerNameOrTitle = value) }
    }

    fun updateDocumentDate(value: String) {
        _draft.update { it.copy(documentDate = value) }
    }

    fun updateRemarks(value: String) {
        _draft.update { it.copy(remarks = value) }
    }

    fun setAllowDuplicateOverride(allowed: Boolean) {
        _draft.update { it.copy(allowDuplicateOverride = allowed) }
    }

    fun setUserReviewedAllValues(checked: Boolean) {
        _draft.update { state ->
            val updatedRows = if (checked) {
                state.rows.map { it.copy(isConfirmedByUser = true) }
            } else {
                state.rows
            }
            state.copy(
                rows = updatedRows,
                userReviewedAllValues = checked
            )
        }
    }

    fun setAsmApprovalForPriceList(approved: Boolean) {
        _draft.update { it.copy(asmApprovedForSave = approved) }
    }

    fun updateRow(
        rowId: String,
        latestPriceList: ScannedPriceList?,
        transform: (EditableScanRow) -> EditableScanRow
    ) {
        _draft.update { state ->
            val updated = state.rows.map { row ->
                if (row.rowId == rowId) {
                    val edited = transform(row)
                    val reMatched = ProductCatalogMatcher.enrichRowWithCatalog(
                        row = edited,
                        latestPriceList = latestPriceList,
                        section = state.section
                    )
                    reMatched.copy(isConfirmedByUser = edited.isConfirmedByUser)
                } else {
                    row
                }
            }
            state.copy(rows = updated)
        }
    }

    fun assignCatalogProduct(
        rowId: String,
        product: AyurvedicProduct,
        latestPriceList: ScannedPriceList?
    ) {
        _draft.update { state ->
            val updated = state.rows.map { row ->
                if (row.rowId == rowId) {
                    ProductCatalogMatcher.enrichRowWithCatalog(
                        row = row,
                        latestPriceList = latestPriceList,
                        overrideProduct = product,
                        section = state.section
                    )
                } else {
                    row
                }
            }
            state.copy(rows = updated)
        }
    }

    fun confirmRow(rowId: String, confirmed: Boolean) {
        _draft.update { state ->
            val updated = state.rows.map { row ->
                if (row.rowId == rowId) row.copy(isConfirmedByUser = confirmed) else row
            }
            state.copy(rows = updated)
        }
    }

    fun addManualRow(latestPriceList: ScannedPriceList?) {
        val defaultProduct = ProductCatalogMatcher.buildEffectiveCatalog(latestPriceList).firstOrNull()
        val newRow = EditableScanRow(
            rowId = UUID.randomUUID().toString(),
            productCode = defaultProduct?.code.orEmpty(),
            productName = defaultProduct?.name.orEmpty(),
            matchedProductCode = defaultProduct?.code.orEmpty(),
            matchedProductName = defaultProduct?.name.orEmpty(),
            quantity = 1L,
            mrp = defaultProduct?.mrp ?: 0.0,
            ptr = defaultProduct?.ptr ?: 0.0,
            sellingPrice = defaultProduct?.sellingPrice ?: 0.0,
            matchConfidence = if (defaultProduct != null) MatchConfidence.HIGH else MatchConfidence.UNMATCHED,
            isConfirmedByUser = true,
            category = defaultProduct?.category.orEmpty()
        )
        _draft.update { it.copy(rows = it.rows + newRow) }
    }

    fun removeRow(rowId: String) {
        _draft.update { state ->
            state.copy(rows = state.rows.filterNot { it.rowId == rowId })
        }
    }

    fun toPriceListItems(): List<PriceListItem> =
        _draft.value.rows.map { row ->
            val resolvedMrp = row.mrp.coerceAtLeast(0.0)
            val resolvedPtr = row.ptr.coerceAtLeast(0.0)
            val resolvedSelling = if (row.sellingPrice > 0.0) row.sellingPrice else resolvedPtr
            PriceListItem(
                productCode = row.productCode.trim(),
                productName = row.productName.trim(),
                matchedProductCode = row.matchedProductCode,
                matchedProductName = row.matchedProductName,
                mrp = resolvedMrp,
                ptr = resolvedPtr,
                sellingPrice = resolvedSelling,
                packSize = row.packSize.trim(),
                matchConfidence = row.matchConfidence.name,
                verified = true,
                category = row.category.trim()
            )
        }

    fun toStockStatementItems(): List<StockStatementItem> =
        _draft.value.rows.map { row ->
            val resolvedPtr = if (row.ptr > 0.0) row.ptr else row.mrp * (1.0 - POB_DISCOUNT_PERCENT / 100.0)
            val resolvedVal = if (row.stockValue > 0.0) row.stockValue else row.quantity * resolvedPtr
            StockStatementItem(
                productCode = row.productCode.trim(),
                productName = row.productName.trim(),
                matchedProductCode = row.matchedProductCode,
                matchedProductName = row.matchedProductName,
                availableStock = row.quantity.coerceAtLeast(0L),
                freeStock = row.freeQuantity.coerceAtLeast(0L),
                mrp = row.mrp.coerceAtLeast(0.0),
                ptr = resolvedPtr,
                stockValue = resolvedVal,
                batchNumber = row.batchNumber.trim(),
                matchConfidence = row.matchConfidence.name,
                verified = true
            )
        }

    fun toScannedOrderItems(): List<ScannedOrderItem> =
        _draft.value.rows.map { row ->
            ScannedOrderItem.calculate(
                productCode = row.productCode.trim(),
                productName = row.productName.trim(),
                matchedProductCode = row.matchedProductCode,
                matchedProductName = row.matchedProductName,
                quantity = row.quantity.coerceAtLeast(1L),
                mrp = row.mrp.coerceAtLeast(0.0),
                ptr = row.ptr,
                matchConfidence = row.matchConfidence.name,
                verified = true
            )
        }

    fun toPrimaryOrderItems(): List<PrimaryOrderItem> =
        _draft.value.rows.map { row ->
            val resolvedCode = row.matchedProductCode.ifBlank { row.productCode.trim() }
            val resolvedName = row.matchedProductName.ifBlank { row.productName.trim() }
            val resolvedPack = row.packSize.ifBlank { extractPackSizeLabel(resolvedName) }
            val resolvedRate = when {
                row.ptr > 0.0 -> row.ptr
                row.sellingPrice > 0.0 -> row.sellingPrice
                else -> row.mrp * (1.0 - POB_DISCOUNT_PERCENT / 100.0)
            }
            PrimaryOrderItem.create(
                productId = normalizeIdentifierKey(resolvedCode.ifBlank { resolvedName }),
                packSizeId = normalizeIdentifierKey(resolvedPack).ifBlank { "std" },
                productCode = resolvedCode,
                productName = resolvedName,
                packSizeLabel = resolvedPack,
                quantity = row.quantity.coerceAtLeast(1L),
                rate = resolvedRate
            )
        }

    companion object {
        private const val TAG = "ScannerViewModel"
    }
}
