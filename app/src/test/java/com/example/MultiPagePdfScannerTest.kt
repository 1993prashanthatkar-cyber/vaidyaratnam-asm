package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.DocumentExtractionService
import com.example.data.ai.ExtractedDocumentResult
import com.example.data.model.ASM_ADMIN_EMAIL
import com.example.data.model.EditableScanRow
import com.example.data.model.MainStockItem
import com.example.data.model.MatchConfidence
import com.example.data.model.MrFilterOption
import com.example.data.model.ScannedPriceList
import com.example.data.model.ScannerSection
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.screens.ScannerScreen
import com.example.ui.theme.VaidyaratnamTheme
import com.example.util.DocumentMediaLoader
import com.example.util.LoadedDocumentMedia
import com.example.util.ProductCatalogMatcher
import com.example.viewmodel.InventoryUploadViewModel
import com.example.viewmodel.PdfBatchRenderer
import com.example.viewmodel.ScannerViewModel
import com.google.firebase.ai.type.ResponseStoppedException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MultiPagePdfScannerTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun fakeMedia(pages: Int, name: String = "catalog_${pages}p.pdf"): LoadedDocumentMedia =
        LoadedDocumentMedia(
            uriString = "content://test/$name",
            fileName = name,
            mimeType = "application/pdf",
            documentHash = DocumentMediaLoader.sha256Hex(name.toByteArray()),
            pageBitmaps = List(minOf(pages, 4)) { Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888) },
            totalPageCount = pages,
            fileSizeBytes = pages * 50_000L
        )

    private val syntheticBatchRenderer: PdfBatchRenderer = { _, _, start, end, onPrepared ->
        val list = mutableListOf<Bitmap>()
        for (p in start..end) {
            onPrepared(p)
            list.add(Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888))
        }
        Result.success(list)
    }

    private fun makeScanRow(
        id: String,
        code: String,
        name: String,
        qty: Long = 10L,
        mrp: Double = 240.0,
        ptr: Double = 192.0,
        batch: String = ""
    ) = EditableScanRow(
        rowId = id,
        productCode = code,
        productName = name,
        matchedProductCode = "",
        matchedProductName = "",
        batchNumber = batch,
        quantity = qty,
        mrp = mrp,
        ptr = ptr,
        sellingPrice = ptr,
        matchConfidence = MatchConfidence.UNMATCHED,
        isConfirmedByUser = true
    )

    @Test
    fun createPdfBatches_divides14And20PagePdfsIntoSmallTwoPageBatches() {
        val batches14 = DocumentMediaLoader.createPdfBatches(14, batchSize = 2)
        assertEquals(7, batches14.size)
        assertEquals(1..2, batches14.first().startPage..batches14.first().endPage)
        assertEquals(13..14, batches14.last().startPage..batches14.last().endPage)

        val batches20 = DocumentMediaLoader.createPdfBatches(20, batchSize = 2)
        assertEquals(10, batches20.size)
        assertEquals(19..20, batches20.last().startPage..batches20.last().endPage)
    }

    @Test
    fun scannerViewModel_14PagePriceListPdf_combinesAndDeduplicatesAcrossPagesWithCatalogMatching() = runTest {
        val calledRanges = mutableListOf<Pair<Int, Int>>()
        val fakeExtractor = object : DocumentExtractionService {
            override suspend fun extractDocument(
                section: ScannerSection,
                pageBitmaps: List<Bitmap>,
                latestPriceList: ScannedPriceList?
            ): Result<ExtractedDocumentResult> = Result.failure(IllegalStateException("Expected batch mode"))

            override suspend fun extractDocumentBatch(
                section: ScannerSection,
                pageBitmaps: List<Bitmap>,
                startPage: Int,
                endPage: Int,
                totalPages: Int,
                latestPriceList: ScannedPriceList?
            ): Result<ExtractedDocumentResult> {
                calledRanges.add(startPage to endPage)
                val rows = when (startPage) {
                    1 -> listOf(
                        makeScanRow("r1", "VR-01", "Dhanwantharam Thailam", mrp = 240.0, ptr = 192.0),
                        makeScanRow("r2", "", "Chyavanaprasam 500g", mrp = 380.0, ptr = 304.0)
                    )
                    3 -> listOf(
                        // Repeated product from page 1-2 header/overlap should be merged cleanly
                        makeScanRow("r3", "vr01", "Dhanwantharam Thailam (200ml)", mrp = 240.0, ptr = 192.0),
                        makeScanRow("r4", "VR-03", "Dasamoolarishtam (450ml)", mrp = 220.0, ptr = 176.0)
                    )
                    else -> listOf(
                        makeScanRow("rx_$startPage", "CUSTOM-$startPage", "Herbal Lehyam Page $startPage", mrp = 150.0 + startPage, ptr = 120.0)
                    )
                }
                return Result.success(
                    ExtractedDocumentResult(
                        documentTitle = "Vaidyaratnam Price List 2026",
                        partyOrStockistName = "Vaidyaratnam Official",
                        documentDate = "2026-12-17",
                        remarks = "Batch $startPage-$endPage",
                        overallUncertain = false,
                        rows = rows
                    )
                )
            }
        }

        val vm = ScannerViewModel(extractor = fakeExtractor, batchRenderer = syntheticBatchRenderer)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val media = fakeMedia(14, "price_list_14p.pdf")
        vm.selectSection(ScannerSection.PRICE_LIST)

        // Inject loaded media via reflection or loadUri? Simpler: verify via startExtraction after seeding draft with helper or public API
        // Let's seed via DocumentMediaLoader? Wait: synthetic URI won't have 14 pages without a real file; let's verify we can create a real 14-page PdfDocument or inspect via Field!
        val draftField = ScannerViewModel::class.java.getDeclaredField("_draft").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val mutableDraft = draftField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<com.example.viewmodel.ScannerDraftState>
        mutableDraft.value = mutableDraft.value.copy(media = media, headerNameOrTitle = "Price List 14p")

        vm.startExtraction(null)
        advanceUntilIdle()

        assertEquals(14, calledRanges.size)
        assertEquals((1..14).map { it to it }, calledRanges)
        val state = vm.draft.value
        assertTrue(state.extractionState is UiState.Success)
        assertEquals((1..14).toSet(), state.pdfProgress.completedPages)
        assertEquals(1, state.pdfProgress.duplicatesMergedCount)
        assertEquals(15, state.rows.size) // 3 distinct catalog products + 12 unique page products from pages 2,4,5..14
        // Verify VR-02 matched in catalog without fabricating a missing printed productCode
        val vr02 = state.rows.first { it.matchedProductCode == "VR-02" }
        assertEquals("", vr02.productCode)
        assertTrue(state.rows.any { it.rowId == "r1" || it.matchedProductCode == "VR-01" })
        assertTrue(context.packageName.isNotBlank())
    }

    @Test
    fun scannerViewModel_partialBatchFailure_preservesExtractedRowsAndRetriesOnlyFailedBatch() = runTest {
        val calledRanges = mutableListOf<Pair<Int, Int>>()
        var failPages7To8 = true

        val fakeExtractor = object : DocumentExtractionService {
            override suspend fun extractDocument(
                section: ScannerSection,
                pageBitmaps: List<Bitmap>,
                latestPriceList: ScannedPriceList?
            ): Result<ExtractedDocumentResult> = Result.failure(IllegalStateException("Expected batch mode"))

            override suspend fun extractDocumentBatch(
                section: ScannerSection,
                pageBitmaps: List<Bitmap>,
                startPage: Int,
                endPage: Int,
                totalPages: Int,
                latestPriceList: ScannedPriceList?
            ): Result<ExtractedDocumentResult> {
                calledRanges.add(startPage to endPage)
                if (startPage == 7 && failPages7To8) {
                    return Result.failure(IllegalStateException("Temporary timeout on pages 7-8"))
                }
                return Result.success(
                    ExtractedDocumentResult(
                        documentTitle = "Stock Statement",
                        partyOrStockistName = "Kottakkal Depot",
                        documentDate = "2026-12-17",
                        remarks = "P$startPage-$endPage",
                        overallUncertain = false,
                        rows = listOf(
                            makeScanRow("s_$startPage", "SKU-$startPage", "Item Batch $startPage", qty = 10L + startPage)
                        )
                    )
                )
            }
        }

        val vm = ScannerViewModel(extractor = fakeExtractor, batchRenderer = syntheticBatchRenderer)
        vm.selectSection(ScannerSection.STOCK_STATEMENT)
        val draftField = ScannerViewModel::class.java.getDeclaredField("_draft").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val mutableDraft = draftField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<com.example.viewmodel.ScannerDraftState>
        mutableDraft.value = mutableDraft.value.copy(media = fakeMedia(14, "stock_14p.pdf"))

        vm.startExtraction(null)
        advanceUntilIdle()

        // First pass: all 7 batches attempted; pages 7-8 failed, other 12 pages preserved!
        assertEquals(7, calledRanges.size)
        val partialState = vm.draft.value
        assertTrue(partialState.extractionState is UiState.Error)
        assertEquals(6, partialState.rows.size)
        assertEquals((1..14).toSet() - setOf(7, 8), partialState.pdfProgress.completedPages)
        assertEquals(1, partialState.pdfProgress.failedBatches.size)
        assertEquals(7..8, partialState.pdfProgress.failedBatches.single().batch.pageNumbers)

        // Retry failed batch only (succeeds now)
        calledRanges.clear()
        failPages7To8 = false
        vm.retryFailedBatches(null)
        advanceUntilIdle()

        // CRITICAL: Only pages 7-8 were retried; already completed pages 1-6 and 9-14 were NOT re-processed!
        assertEquals(listOf(7 to 8), calledRanges)
        val finalState = vm.draft.value
        assertTrue(finalState.extractionState is UiState.Success)
        assertTrue(finalState.pdfProgress.failedBatches.isEmpty())
        assertEquals((1..14).toSet(), finalState.pdfProgress.completedPages)
        assertEquals(7, finalState.rows.size)
    }

    @Test
    fun scannerViewModel_tokenLimitOnBatch_automaticallySplitsIntoSinglePageRecovery() = runTest {
        val calledRanges = mutableListOf<Pair<Int, Int>>()
        val fakeExtractor = object : DocumentExtractionService {
            override suspend fun extractDocument(
                section: ScannerSection,
                pageBitmaps: List<Bitmap>,
                latestPriceList: ScannedPriceList?
            ): Result<ExtractedDocumentResult> = Result.failure(IllegalStateException("Expected batch mode"))

            override suspend fun extractDocumentBatch(
                section: ScannerSection,
                pageBitmaps: List<Bitmap>,
                startPage: Int,
                endPage: Int,
                totalPages: Int,
                latestPriceList: ScannedPriceList?
            ): Result<ExtractedDocumentResult> {
                calledRanges.add(startPage to endPage)
                if (startPage == 3 && endPage == 4) {
                    return Result.failure(
                        IllegalStateException("Output token limit reached (ResponseStoppedException)")
                    )
                }
                return Result.success(
                    ExtractedDocumentResult(
                        documentTitle = "Large Order",
                        partyOrStockistName = "Ayur Pharmacy",
                        documentDate = "2026-12-17",
                        remarks = "",
                        overallUncertain = false,
                        rows = listOf(makeScanRow("o_${startPage}_$endPage", "ORD-$startPage", "Order Item $startPage", qty = 5L))
                    )
                )
            }
        }

        val vm = ScannerViewModel(extractor = fakeExtractor, batchRenderer = syntheticBatchRenderer)
        vm.selectSection(ScannerSection.ORDER_IMAGE)
        val draftField = ScannerViewModel::class.java.getDeclaredField("_draft").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val mutableDraft = draftField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<com.example.viewmodel.ScannerDraftState>
        mutableDraft.value = mutableDraft.value.copy(media = fakeMedia(6, "order_6p.pdf"))

        vm.startExtraction(null)
        advanceUntilIdle()

        assertEquals(listOf(1 to 2, 3 to 4, 3 to 3, 4 to 4, 5 to 6), calledRanges)
        assertTrue(vm.draft.value.extractionState is UiState.Success)
        assertEquals((1..6).toSet(), vm.draft.value.pdfProgress.completedPages)
        assertEquals(4, vm.draft.value.rows.size)
    }

    @Test
    fun productCatalogMatcher_orderImageDeduplication_preventsDuplicateProductsAcrossPages() {
        val page1 = listOf(
            makeScanRow("a", "VR-01", "Dhanwantharam Thailam", qty = 5L),
            makeScanRow("b", "", "Chyavanprash 500g", qty = 8L)
        )
        val page2 = listOf(
            // Exact duplicate carry-forward row on page break -> should NOT double count!
            makeScanRow("c", "vr-01", "Dhanwantharam Thailam (200ml)", qty = 5L),
            // Same product with additional separate order qty on page 10 -> summed into 1 row without duplicates
            makeScanRow("d", "VR-02", "Chyavanaprasam (500g)", qty = 4L)
        )

        val merged = ProductCatalogMatcher.mergeAndDeduplicateScanRows(
            existingRows = page1,
            incomingRows = page2,
            section = ScannerSection.ORDER_IMAGE,
            latestPriceList = null
        )

        assertEquals(2, merged.rows.size)
        assertEquals(2, merged.duplicatesMergedCount)
        assertEquals(5L, merged.rows.first { it.matchedProductCode == "VR-01" }.quantity)
        assertEquals(12L, merged.rows.first { it.matchedProductCode == "VR-02" }.quantity)
    }

    @Test
    fun inventoryUploadViewModel_multiPageStockStatement_retainsPartialDataAndRetriesFailedBatch() = runTest {
        val calledRanges = mutableListOf<Pair<Int, Int>>()
        var failSecondBatch = true
        val fakeExtractor = object : DocumentExtractionService {
            override suspend fun extractDocument(
                section: ScannerSection,
                pageBitmaps: List<Bitmap>,
                latestPriceList: ScannedPriceList?
            ): Result<ExtractedDocumentResult> = Result.failure(IllegalStateException("Expected batch mode"))

            override suspend fun extractDocumentBatch(
                section: ScannerSection,
                pageBitmaps: List<Bitmap>,
                startPage: Int,
                endPage: Int,
                totalPages: Int,
                latestPriceList: ScannedPriceList?
            ): Result<ExtractedDocumentResult> {
                calledRanges.add(startPage to endPage)
                if (startPage == 5 && failSecondBatch) {
                    return Result.failure(IllegalStateException("Network hiccup on pages 5-6"))
                }
                return Result.success(
                    ExtractedDocumentResult(
                        documentTitle = "Month End Closing",
                        partyOrStockistName = "Central Warehouse",
                        documentDate = "2026-12-17",
                        remarks = "",
                        overallUncertain = false,
                        rows = when (startPage) {
                            1 -> listOf(makeScanRow("m1", "VR-01", "Dhanwantharam Thailam (200ml)", qty = 42L))
                            3 -> listOf(makeScanRow("m3", "VR-02", "Chyavanaprasam (500g)", qty = 15L))
                            else -> listOf(makeScanRow("m5", "VR-03", "Dasamoolarishtam (450ml)", qty = 25L))
                        }
                    )
                )
            }
        }

        val vm = InventoryUploadViewModel(extractor = fakeExtractor, batchRenderer = syntheticBatchRenderer)
        val mainStock = listOf(
            MainStockItem(productCode = "VR-01", productName = "Dhanwantharam Thailam (200ml)", availableStock = 50L),
            MainStockItem(productCode = "VR-02", productName = "Chyavanaprasam (500g)", availableStock = 15L),
            MainStockItem(productCode = "VR-03", productName = "Dasamoolarishtam (450ml)", availableStock = 20L)
        )
        val recField = InventoryUploadViewModel::class.java.getDeclaredField("_recDraft").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val mutableRec = recField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<com.example.viewmodel.ReconciliationDraftState>
        mutableRec.value = mutableRec.value.copy(media = fakeMedia(6, "closing_stock_6p.pdf"))

        vm.extractReconciliationStatement(null, mainStock)
        advanceUntilIdle()

        assertTrue(vm.recDraft.value.extractionState is UiState.Error)
        assertEquals(2, vm.recDraft.value.rows.size)
        assertEquals("VR-01", vm.recDraft.value.rows.first().productCode)
        assertEquals(-8L, vm.recDraft.value.rows.first().stockDifference)

        calledRanges.clear()
        failSecondBatch = false
        vm.retryFailedReconciliationBatches(null, mainStock)
        advanceUntilIdle()

        assertEquals(listOf(5 to 6), calledRanges)
        assertTrue(vm.recDraft.value.extractionState is UiState.Success)
        assertEquals(3, vm.recDraft.value.rows.size)
        assertFalse(vm.recDraft.value.pdfProgress.hasFailedBatches)
    }

    @Test
    fun scannerScreen_showsRetryButtonOnPartialBatchFailureAndAllowsRetryToComplete() {
        var failBatch2 = true
        val fakeExtractor = object : DocumentExtractionService {
            override suspend fun extractDocument(
                section: ScannerSection,
                pageBitmaps: List<Bitmap>,
                latestPriceList: ScannedPriceList?
            ): Result<ExtractedDocumentResult> = Result.failure(IllegalStateException("Expected batch mode"))

            override suspend fun extractDocumentBatch(
                section: ScannerSection,
                pageBitmaps: List<Bitmap>,
                startPage: Int,
                endPage: Int,
                totalPages: Int,
                latestPriceList: ScannedPriceList?
            ): Result<ExtractedDocumentResult> {
                if (startPage == 3 && failBatch2) {
                    return Result.failure(IllegalStateException("Failed page 3-4"))
                }
                return Result.success(
                    ExtractedDocumentResult(
                        documentTitle = "Multi-page Price List",
                        partyOrStockistName = "Vaidyaratnam",
                        documentDate = "2026-12-17",
                        remarks = "",
                        overallUncertain = false,
                        rows = listOf(makeScanRow("ui_$startPage", "VR-01", "Dhanwantharam Thailam (200ml)", mrp = 240.0, ptr = 192.0))
                    )
                )
            }
        }

        val vm = ScannerViewModel(extractor = fakeExtractor, batchRenderer = syntheticBatchRenderer)
        val draftField = ScannerViewModel::class.java.getDeclaredField("_draft").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val mutableDraft = draftField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<com.example.viewmodel.ScannerDraftState>
        mutableDraft.value = mutableDraft.value.copy(media = fakeMedia(4, "pricelist_4p.pdf"))

        val asmProfile = UserProfile(
            id = "asm-uid",
            userId = "asm-uid",
            name = "Prashant Hatkar",
            email = ASM_ADMIN_EMAIL,
            role = "ASM",
            mrId = "asm_prashant"
        )

        composeRule.setContent {
            VaidyaratnamTheme {
                ScannerScreen(
                    userProfile = asmProfile,
                    selectedMrFilter = MrFilterOption.ALL,
                    initialSection = ScannerSection.PRICE_LIST,
                    priceListsState = UiState.Success(emptyList()),
                    stockStatementsState = UiState.Success(emptyList()),
                    orderDocumentsState = UiState.Success(emptyList()),
                    isSubmitting = false,
                    onSelectMrFilter = {},
                    onSavePriceList = { _, _, _, _, _, _, _, _, _, _, done -> done() },
                    onDeletePriceList = {},
                    onSaveStockStatement = { _, _, _, _, _, _, _, _, _, _, done -> done() },
                    onDeleteStockStatement = {},
                    onSaveOrderWithPob = { _, _, _, _, _, _, _, _, _, _, done -> done() },
                    onDeleteOrderDoc = {},
                    onBack = {},
                    scannerViewModel = vm
                )
            }
        }

        ShadowSystemClock.advanceBy(Duration.ofMillis(1000L))
        composeRule.onNodeWithTag("scanner_extract_ai_button")
            .performScrollTo()
            .performClick()
        composeRule.waitUntil(timeoutMillis = 5000L) {
            testDispatcher.scheduler.advanceUntilIdle()
            vm.draft.value.pdfProgress.hasFailedBatches
        }
        composeRule.waitForIdle()

        // Partial results preserved + retry failed pages button visible
        composeRule.onNodeWithTag("scanner_retry_failed_button")
            .performScrollTo()
            .assertIsDisplayed()

        // Advance debouncer and retry failed batch
        ShadowSystemClock.advanceBy(Duration.ofMillis(700L))
        failBatch2 = false
        composeRule.onNodeWithTag("scanner_retry_failed_button")
            .performScrollTo()
            .performClick()
        composeRule.waitUntil(timeoutMillis = 5000L) {
            testDispatcher.scheduler.advanceUntilIdle()
            vm.draft.value.extractionState is UiState.Success
        }
        composeRule.waitForIdle()

        // Duplicate from batch 2 merged cleanly -> dedup info banner + editable preview visible
        composeRule.onNodeWithTag("scanner_dedup_info_banner")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onAllNodes(hasScrollToNodeAction())
            .onFirst()
            .performScrollToNode(hasTestTag("scanner_editable_preview_card"))
        composeRule.onNodeWithTag("scanner_editable_preview_card").assertIsDisplayed()
    }
}
