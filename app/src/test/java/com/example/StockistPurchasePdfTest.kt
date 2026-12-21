package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.AiDocumentExtractor
import com.example.data.ai.DocumentExtractionService
import com.example.data.ai.ExtractedDocumentResult
import com.example.data.ai.ExtractedPurchaseBillResult
import com.example.data.ai.PurchaseBillDraftRow
import com.example.data.model.MatchConfidence
import com.example.data.model.MrStaff
import com.example.data.model.PrimaryOrder
import com.example.data.model.PrimaryOrderItem
import com.example.data.model.ProductPackVariant
import com.example.data.model.ScannedPriceList
import com.example.data.model.ScannerSection
import com.example.data.model.Stockist
import com.example.data.model.StockistProductStock
import com.example.ui.screens.MrWiseStockistHubScreen
import com.example.ui.theme.VaidyaratnamTheme
import com.example.util.DocumentMediaLoader
import com.example.util.LoadedDocumentMedia
import com.example.util.ProductCatalogMatcher
import com.example.viewmodel.StockistPurchasePdfViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StockistPurchasePdfTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testVariants = listOf(
        ProductPackVariant("sw_200", "swasamitram", "200ml", "SW-200", "Swasamitram", "Kashayam", "200 ml", 200.0, 160.0, 160.0),
        ProductPackVariant("sw_450", "swasamitram", "450ml", "SW-450", "Swasamitram", "Kashayam", "450 ml", 400.0, 320.0, 320.0),
        ProductPackVariant("sw_5000", "swasamitram", "5000ml", "SW-5000", "Swasamitram", "Kashayam", "5000 ml", 2400.0, 1960.0, 1960.0),
        ProductPackVariant("vr_01", "vr_01", "200ml", "VR-01", "Dhanwantharam Thailam", "Thailam", "200 ml", 240.0, 192.0, 192.0)
    )

    private val dayanandStockist = Stockist(
        id = "st_d1",
        mrId = "mr_dayanand",
        mrName = "Dayanand Hatkar",
        stockistName = "Dhanwantari Agency"
    )
    private val sureshStockist = Stockist(
        id = "st_s1",
        mrId = "mr_suresh",
        mrName = "Suresh Ghorpade",
        stockistName = "Charaka Depot"
    )

    private fun waitForCondition(timeoutMs: Long = 5_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            if (predicate()) return
            Thread.sleep(25L)
        }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue("Timed out waiting for async ViewModel state condition.", predicate())
    }

    @Test
    fun parsePurchaseBillJson_extractsBatchNumberAndPackSize() {
        val json = """
            {
              "supplierName": "Vaidyaratnam Depot Pune",
              "invoiceNumber": "INV-2026-884",
              "billDate": "2026-12-18",
              "totalAmount": 3200.0,
              "remarks": "Clean tax invoice",
              "overallUncertain": false,
              "rows": [
                {
                  "productCode": "SW-200",
                  "productName": "Swasamitram",
                  "packSize": "200 ml",
                  "batchNumber": "B-26A12",
                  "purchaseQty": 10,
                  "freeQty": 2,
                  "totalQty": 12,
                  "unitMrp": 200.0,
                  "unitPtr": 160.0,
                  "lineAmount": 1600.0,
                  "isUncertain": false,
                  "uncertaintyNote": ""
                },
                {
                  "productCode": "SW-450",
                  "productName": "Swasamitram",
                  "packSize": "450 ml",
                  "batchNumber": "B-26B99",
                  "purchaseQty": 5,
                  "freeQty": 0,
                  "totalQty": 5,
                  "unitMrp": 400.0,
                  "unitPtr": 320.0,
                  "lineAmount": 1600.0,
                  "isUncertain": false,
                  "uncertaintyNote": ""
                }
              ]
            }
        """.trimIndent()

        val parsed = AiDocumentExtractor.parsePurchaseBillJson(json, null)
        assertEquals("INV-2026-884", parsed.invoiceNumber)
        assertEquals("2026-12-18", parsed.billDate)
        assertEquals("Vaidyaratnam Depot Pune", parsed.supplierName)
        assertEquals(2, parsed.rows.size)
        assertEquals("B-26A12", parsed.rows[0].batchNumber)
        assertEquals("200 ml", parsed.rows[0].packSize)
        assertEquals(10L, parsed.rows[0].purchaseQty)
        assertEquals(2L, parsed.rows[0].freeQty)
        assertEquals("B-26B99", parsed.rows[1].batchNumber)
        assertEquals("450 ml", parsed.rows[1].packSize)
    }

    @Test
    fun mergePurchaseBillRows_keepsDistinctPackSizesAndBatchesSeparate() {
        val batch1 = listOf(
            PurchaseBillDraftRow(
                rowId = "r1", productCode = "SW-200", productName = "Swasamitram",
                packSize = "200 ml", batchNumber = "B1", purchaseQty = 10, unitPtr = 160.0, lineAmount = 1600.0
            ),
            PurchaseBillDraftRow(
                rowId = "r2", productCode = "SW-450", productName = "Swasamitram",
                packSize = "450 ml", batchNumber = "B2", purchaseQty = 5, unitPtr = 320.0, lineAmount = 1600.0
            )
        )
        val batch2 = listOf(
            // Same product + pack size, DIFFERENT batch -> must stay separate
            PurchaseBillDraftRow(
                rowId = "r3", productCode = "SW-200", productName = "Swasamitram",
                packSize = "200 ml", batchNumber = "B3", purchaseQty = 4, unitPtr = 160.0, lineAmount = 640.0
            ),
            // Exact duplicate of r1 -> merged
            PurchaseBillDraftRow(
                rowId = "r4", productCode = "SW-200", productName = "Swasamitram",
                packSize = "200 ml", batchNumber = "B1", purchaseQty = 10, unitPtr = 160.0, lineAmount = 1600.0
            )
        )

        val merged = ProductCatalogMatcher.mergeAndDeduplicatePurchaseBillRows(batch1, batch2, null)
        assertEquals(3, merged.rows.size)
        assertEquals(1, merged.duplicatesMergedCount)
        assertTrue(merged.rows.any { it.packSize == "200 ml" && it.batchNumber == "B1" && it.purchaseQty == 10L })
        assertTrue(merged.rows.any { it.packSize == "450 ml" && it.batchNumber == "B2" && it.purchaseQty == 5L })
        assertTrue(merged.rows.any { it.packSize == "200 ml" && it.batchNumber == "B3" && it.purchaseQty == 4L })
    }

    @Test
    fun multiPagePdfExtraction_preservesPartialRowsAndRetriesOnlyFailedBatch() {
        val context: Context = ApplicationProvider.getApplicationContext()
        var failPage3 = true
        val fakeExtractor = object : DocumentExtractionService {
            override suspend fun extractDocument(
                section: ScannerSection,
                pageBitmaps: List<Bitmap>,
                latestPriceList: ScannedPriceList?
            ): Result<ExtractedDocumentResult> = Result.failure(UnsupportedOperationException())

            override suspend fun extractPurchaseBill(
                media: LoadedDocumentMedia,
                latestPriceList: ScannedPriceList?
            ): Result<ExtractedPurchaseBillResult> = Result.failure(UnsupportedOperationException())

            override suspend fun extractPurchaseBillBatch(
                pageBitmaps: List<Bitmap>,
                startPage: Int,
                endPage: Int,
                totalPages: Int,
                latestPriceList: ScannedPriceList?
            ): Result<ExtractedPurchaseBillResult> {
                return if (startPage == 1) {
                    Result.success(
                        ExtractedPurchaseBillResult(
                            supplierName = "Vaidyaratnam Depot",
                            invoiceNumber = "INV-MP-01",
                            billDate = "2026-12-19",
                            totalAmount = 1600.0,
                            remarks = "",
                            overallUncertain = false,
                            rows = listOf(
                                PurchaseBillDraftRow(
                                    rowId = "p1_row1",
                                    productCode = "SW-200",
                                    productName = "Swasamitram",
                                    packSize = "200 ml",
                                    batchNumber = "BAT-01",
                                    purchaseQty = 10,
                                    unitPtr = 160.0,
                                    lineAmount = 1600.0,
                                    matchConfidence = MatchConfidence.HIGH
                                )
                            )
                        )
                    )
                } else if (failPage3) {
                    Result.failure(RuntimeException("Simulated network timeout on page 3"))
                } else {
                    Result.success(
                        ExtractedPurchaseBillResult(
                            supplierName = "Vaidyaratnam Depot",
                            invoiceNumber = "INV-MP-01",
                            billDate = "2026-12-19",
                            totalAmount = 960.0,
                            remarks = "",
                            overallUncertain = false,
                            rows = listOf(
                                PurchaseBillDraftRow(
                                    rowId = "p3_row1",
                                    productCode = "VR-01",
                                    productName = "Dhanwantharam Thailam",
                                    packSize = "200 ml",
                                    batchNumber = "BAT-02",
                                    purchaseQty = 5,
                                    unitPtr = 192.0,
                                    lineAmount = 960.0,
                                    matchConfidence = MatchConfidence.HIGH
                                )
                            )
                        )
                    )
                }
            }
        }

        val fakeMedia = LoadedDocumentMedia(
            uriString = "",
            fileName = "multi_page_bill.pdf",
            mimeType = "application/pdf",
            documentHash = "abc123hash",
            pageBitmaps = listOf(
                Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888),
                Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888),
                Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
            ),
            totalPageCount = 3,
            fileSizeBytes = 2048L,
            pdfBytes = null
        )

        val realPdfMedia = fakeMedia.copy(pdfBytes = "%PDF-1.4 sample purchase bill content".toByteArray())
        val persistedPath = DocumentMediaLoader.persistOriginalPdf(context, "purchase_bill_pdfs", "st_d1_inv_mp_01", realPdfMedia)
        assertNotNull(persistedPath)
        assertTrue(File(persistedPath!!).exists())

        val vm = StockistPurchasePdfViewModel(
            extractor = fakeExtractor,
            mediaLoader = { _, _ -> Result.success(fakeMedia) },
            pdfPersister = { _, _, _ -> persistedPath }
        )
        vm.open(dayanandStockist, MrStaff.DAYANAND, "2026-12-19")
        vm.loadAndExtractPdf(context, Uri.parse("content://test/bill.pdf"), null, testVariants, emptyList())

        waitForCondition { !vm.uiState.value.pdfProgress.isExtracting }
        val partialState = vm.uiState.value
        assertEquals("INV-MP-01", partialState.invoiceNumber)
        assertEquals(1, partialState.rows.size) // Batch 1 preserved
        assertTrue(partialState.pdfProgress.hasFailedBatches)
        assertEquals(1, partialState.pdfProgress.failedBatches.size)

        // Now retry only failed batch (page 3)
        failPage3 = false
        vm.retryFailedBatches(null, testVariants, emptyList())
        waitForCondition { !vm.uiState.value.pdfProgress.isExtracting && !vm.uiState.value.pdfProgress.hasFailedBatches }

        val finalState = vm.uiState.value
        assertEquals(2, finalState.rows.size)
        assertEquals(setOf(1, 2, 3), finalState.pdfProgress.completedPages)
        assertEquals(15L, finalState.totalUnitsForStock)

        // Manual edit + verify stock calculation + original PDF persistence
        val firstRowId = finalState.rows.first().rowId
        vm.updateRow(firstRowId, testVariants) { it.copy(purchaseQty = 12L, batchNumber = "BAT-01-FIX") }
        assertEquals(17L, vm.uiState.value.totalUnitsForStock)

        val prepared = vm.validateAndPrepareSave(
            context = context,
            visibleStockists = listOf(dayanandStockist),
            existingOrders = emptyList(),
            isAdmin = false,
            assignedMr = MrStaff.DAYANAND
        ).getOrThrow()

        assertEquals("INV-MP-01", prepared.billMetadata.invoiceNumber)
        assertEquals("BAT-01-FIX, BAT-02", prepared.billMetadata.batchSummary)
        assertTrue(File(prepared.billMetadata.sourcePdfPath).exists())
        assertEquals(12L, prepared.items[0].quantity)
        assertEquals(1920.0, prepared.items[0].total, 0.01)

        // Verify Closing Stock formula after adding purchase (+2880 value, +17 units)
        val openingQty = 5L
        val openingVal = 800.0
        val secondaryQty = 4L
        val secondaryVal = 640.0
        val closingQty = StockistProductStock.calculateClosingQty(openingQty, prepared.items[0].quantity, secondaryQty)
        val closingVal = StockistProductStock.calculateClosing(openingVal, prepared.items[0].total, secondaryVal)
        assertEquals(13L, closingQty)
        assertEquals(2080.0, closingVal, 0.01)
    }

    @Test
    fun duplicateInvoiceAndHash_blockSaveAndIsolateByStockist() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val existingOrder = PrimaryOrder(
            id = "po_existing",
            mrId = "mr_dayanand",
            mrName = "Dayanand Hatkar",
            stockistId = "st_d1",
            stockistName = "Dhanwantari Agency",
            orderDate = "2026-12-10",
            month = "2026-12",
            invoiceNumber = "INV-DUP-100",
            normalizedInvoiceKey = PrimaryOrder.buildNormalizedInvoiceKey("st_d1", "INV-DUP-100"),
            sourceDocumentHash = "deadbeefhash"
        )

        // Same invoice number on SAME stockist -> blocked (case/space insensitive)
        assertTrue(StockistPurchasePdfViewModel.hasDuplicateInvoiceForStockist("st_d1", " inv-dup-100 ", listOf(existingOrder)))
        // Same invoice number on DIFFERENT stockist -> allowed
        assertFalse(StockistPurchasePdfViewModel.hasDuplicateInvoiceForStockist("st_s1", "INV-DUP-100", listOf(existingOrder)))
        // Same PDF hash under same MR -> blocked
        assertTrue(StockistPurchasePdfViewModel.hasDuplicateHash("deadbeefhash", "mr_dayanand", listOf(existingOrder)))

        val vm = StockistPurchasePdfViewModel()
        vm.open(dayanandStockist, MrStaff.DAYANAND, "2026-12-19")
        vm.updateInvoiceNumber("INV-DUP-100", listOf(existingOrder))
        vm.addBlankRow()
        vm.applyCatalogVariant(vm.uiState.value.rows.first().rowId, testVariants.first())

        assertTrue(vm.uiState.value.hasDuplicateBlock)
        val saveAttempt = vm.validateAndPrepareSave(
            context = context,
            visibleStockists = listOf(dayanandStockist),
            existingOrders = listOf(existingOrder),
            isAdmin = false,
            assignedMr = MrStaff.DAYANAND
        )
        assertTrue(saveAttempt.isFailure)

        // Cross-MR security block: MR Dayanand cannot upload to Suresh's stockist
        val crossMrVm = StockistPurchasePdfViewModel()
        crossMrVm.open(sureshStockist, MrStaff.DAYANAND, "2026-12-19")
        crossMrVm.updateInvoiceNumber("INV-NEW-99", listOf(existingOrder))
        crossMrVm.addBlankRow()
        crossMrVm.applyCatalogVariant(crossMrVm.uiState.value.rows.first().rowId, testVariants.first())
        val crossMrAttempt = crossMrVm.validateAndPrepareSave(
            context = context,
            visibleStockists = listOf(sureshStockist),
            existingOrders = listOf(existingOrder),
            isAdmin = false,
            assignedMr = MrStaff.DAYANAND
        )
        assertTrue(crossMrAttempt.isFailure)
        assertTrue(crossMrAttempt.exceptionOrNull() is SecurityException)
    }

    @Test
    fun purchasesTab_showsUploadPdfButtonHistoryDetailsAndBlocksUnverifiedSave() {
        val existingOrder = PrimaryOrder(
            id = "po_hist_1",
            mrId = "mr_dayanand",
            mrName = "Dayanand Hatkar",
            stockistId = "st_d1",
            stockistName = "Dhanwantari Agency",
            orderDate = "2026-12-12",
            month = "2026-12",
            totalQuantity = 10L,
            totalAmount = 1600.0,
            invoiceNumber = "INV-HIST-77",
            supplierName = "Vaidyaratnam Depot",
            sourceFileName = "december_bill.pdf",
            sourcePageCount = 3,
            batchSummary = "B-7701",
            items = listOf(
                PrimaryOrderItem.create("swasamitram", "200ml", "SW-200", "Swasamitram", "200 ml", 10L, 160.0, "B-7701")
            )
        )

        composeRule.setContent {
            VaidyaratnamTheme {
                MrWiseStockistHubScreen(
                    isAdmin = false,
                    assignedMr = MrStaff.DAYANAND,
                    selectedMonth = "2026-12",
                    stockists = listOf(dayanandStockist),
                    stockEntries = emptyList(),
                    primaryOrders = listOf(existingOrder),
                    stockStatements = emptyList(),
                    variants = testVariants,
                    onSaveStockist = { _, _, _, _, _, _, _, _, _ -> },
                    onOpenStockEntry = {},
                    onOpenPrimaryOrders = {},
                    onUploadStatement = {},
                    onCarryForward = { _, _ -> },
                    onBack = {}
                )
            }
        }

        // Open Purchases tab
        composeRule.onNodeWithTag("mr_stockist_tab_purchases").performClick()
        composeRule.onNodeWithTag("mr_hub_upload_purchase_pdf_button").assertIsDisplayed()
        composeRule.onNodeWithText("Upload Purchase Bill PDF").assertIsDisplayed()

        // History card displays invoice, batch summary, and PDF filename
        composeRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText("INV-HIST-77", substring = true))
        composeRule.onNodeWithText("Invoice #INV-HIST-77 • Supplier: Vaidyaratnam Depot").assertIsDisplayed()
        composeRule.onNodeWithText("Batches: B-7701").assertIsDisplayed()
        composeRule.onNodeWithText("PDF: december_bill.pdf (3p)").assertIsDisplayed()

        // Launch PDF upload dialog
        composeRule.onNodeWithTag("mr_hub_upload_purchase_pdf_button").performClick()
        composeRule.onNodeWithTag("purchase_pdf_dialog").assertIsDisplayed()
        // Never auto-saves; Confirm button starts disabled until invoice + rows exist
        composeRule.onNodeWithTag("purchase_pdf_confirm_save_button").assertIsNotEnabled()

        // Entering duplicate invoice shows duplicate warning banner and keeps Confirm disabled
        composeRule.onNodeWithTag("purchase_pdf_invoice_input").performTextInput("INV-HIST-77")
        composeRule.onNodeWithTag("purchase_pdf_duplicate_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("purchase_pdf_confirm_save_button").assertIsNotEnabled()
    }
}
