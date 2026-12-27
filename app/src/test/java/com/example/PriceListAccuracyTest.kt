package com.example

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.example.data.ai.AiDocumentExtractor
import com.example.data.ai.DocumentExtractionService
import com.example.data.ai.ExtractedDocumentResult
import com.example.data.model.ASM_ADMIN_EMAIL
import com.example.data.model.EditableScanRow
import com.example.data.model.MatchConfidence
import com.example.data.model.MrFilterOption
import com.example.data.model.MrStaff
import com.example.data.model.PobLineItem
import com.example.data.model.PobOrder
import com.example.data.model.PriceListItem
import com.example.data.model.ScannedOrderDocument
import com.example.data.model.ScannedOrderItem
import com.example.data.model.ScannedPriceList
import com.example.data.model.ScannedStockStatement
import com.example.data.model.ScannerSection
import com.example.data.model.StockStatementItem
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.ProfileResolution
import com.example.data.repository.SalesGateway
import com.example.ui.screens.PobOrdersScreen
import com.example.ui.screens.scanner.ScannerEditablePreviewCard
import com.example.ui.theme.VaidyaratnamTheme
import com.example.util.DocumentMediaLoader
import com.example.util.LoadedDocumentMedia
import com.example.util.ProductCatalogMatcher
import com.example.viewmodel.PdfBatchRenderer
import com.example.viewmodel.SalesViewModel
import com.example.viewmodel.ScannerDraftState
import com.example.viewmodel.ScannerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger

private class PriceListFakeGateway(
    private val profile: UserProfile
) : SalesGateway {
    val priceListsFlow = MutableStateFlow<List<ScannedPriceList>>(emptyList())
    val pobFlow = MutableStateFlow<List<PobOrder>>(emptyList())
    var savePriceListCallCount = 0

    override suspend fun loadOrProvisionUserProfile() = Result.success(ProfileResolution.Ready(profile))
    override suspend fun registerMrProfile(mrStaff: MrStaff) = Result.success(profile)
    override fun observeUsers(isAdmin: Boolean, userId: String) = flowOf(listOf(profile))
    override fun observeMrAccounts(isAdmin: Boolean, userMrId: String) = flowOf(emptyList<com.example.data.model.MrAccountConfig>())
    override suspend fun saveMrAccountConfig(mrStaff: MrStaff, assignedEmail: String, defaultMonthlyTarget: Double, defaultPobTarget: Double) = Result.success(Unit)
    override fun observeDailyReports(isAdmin: Boolean, userMrId: String) = flowOf(emptyList<com.example.data.model.DailyReport>())
    override fun observeDoctors(isAdmin: Boolean, userMrId: String) = flowOf(emptyList<com.example.data.model.Doctor>())
    override fun observeDoctorVisits(isAdmin: Boolean, userMrId: String) = flowOf(emptyList<com.example.data.model.DoctorVisit>())
    override fun observePobOrders(isAdmin: Boolean, userMrId: String): Flow<List<PobOrder>> = pobFlow
    override fun observeMonthlyTargets(isAdmin: Boolean, userMrId: String) = flowOf(emptyList<com.example.data.model.MonthlyTarget>())
    override suspend fun saveDailyReport(existingId: String?, mrStaff: MrStaff, reportDate: String, route: String, doctorCalls: Long, retailCalls: Long, pobAmount: Double, secondarySales: Double, remarks: String, clientDocId: String?, status: String, selectedDoctorIds: List<String>) = Result.success(Unit)
    override suspend fun deleteDailyReport(reportId: String) = Result.success(Unit)
    override suspend fun saveDoctor(existingId: String?, mrStaff: MrStaff, doctorName: String, location: String, specialty: String, phone: String, clientDocId: String?) = Result.success(Unit)
    override suspend fun deleteDoctor(doctorId: String) = Result.success(Unit)
    override suspend fun logDoctorVisit(doctor: com.example.data.model.Doctor, visitDate: String, remarks: String, productsDetailed: String, clientDocId: String?) = Result.success(Unit)
    override suspend fun deleteDoctorVisit(visitId: String) = Result.success(Unit)
    override suspend fun savePobOrder(existingId: String?, mrStaff: MrStaff, orderDate: String, partyName: String, items: List<PobLineItem>, remarks: String, clientDocId: String?) = Result.success(Unit)
    override suspend fun deletePobOrder(orderId: String) = Result.success(Unit)
    override suspend fun saveMonthlyTarget(mrStaff: MrStaff, monthKey: String, secondarySalesTarget: Double, pobTarget: Double) = Result.success(Unit)
    override fun observeScannedPriceLists(isAdmin: Boolean, userMrId: String) = priceListsFlow
    override fun observeScannedStockStatements(isAdmin: Boolean, userMrId: String) = flowOf(emptyList<ScannedStockStatement>())
    override fun observeScannedOrderDocuments(isAdmin: Boolean, userMrId: String) = flowOf(emptyList<ScannedOrderDocument>())

    override suspend fun saveScannedPriceList(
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
        savePriceListCallCount += 1
        return Result.success(Unit)
    }

    override suspend fun deleteScannedPriceList(listId: String) = Result.success(Unit)
    override suspend fun saveScannedStockStatement(mrStaff: MrStaff, uploadedByName: String, uploadedByEmail: String, uploadDate: String, statementDate: String, stockistName: String, sourceFileName: String, sourceMimeType: String, documentHash: String, items: List<StockStatementItem>, remarks: String, allowDuplicate: Boolean, clientDocId: String?) = Result.success(Unit)
    override suspend fun deleteScannedStockStatement(statementId: String) = Result.success(Unit)
    override suspend fun saveScannedOrderWithPob(mrStaff: MrStaff, uploadedByName: String, uploadedByEmail: String, uploadDate: String, orderDate: String, partyName: String, sourceFileName: String, sourceMimeType: String, documentHash: String, items: List<ScannedOrderItem>, remarks: String, allowDuplicate: Boolean, clientDocId: String?) = Result.success("pob_1")
    override suspend fun deleteScannedOrderDocument(scanOrderId: String) = Result.success(Unit)
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PriceListAccuracyTest {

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

    private fun fakeMedia(pages: Int = 1): LoadedDocumentMedia =
        LoadedDocumentMedia(
            uriString = "content://test/pricelist.pdf",
            fileName = "vaidyaratnam_pricelist.pdf",
            mimeType = "application/pdf",
            documentHash = DocumentMediaLoader.sha256Hex("vaidyaratnam-pl-$pages".toByteArray()),
            pageBitmaps = listOf(Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)),
            totalPageCount = pages,
            fileSizeBytes = 120_000L
        )

    private val syntheticBatchRenderer: PdfBatchRenderer = { _, _, start, end, onPrepared ->
        val list = mutableListOf<Bitmap>()
        for (p in start..end) {
            onPrepared(p)
            list.add(Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888))
        }
        Result.success(list)
    }

    @Test
    fun enhanceBitmapForTableOcr_sharpenedCopyPreservesDimensions() {
        val src = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
            setPixel(10, 10, Color.DKGRAY)
        }
        val enhanced = DocumentMediaLoader.enhanceBitmapForTableOcr(src)
        assertEquals(120, enhanced.width)
        assertEquals(80, enhanced.height)
    }

    @Test
    fun parseExtractedJson_priceListExtractsCategoryPreservesMrpPtrNeverInventsMissingAndIsolatesUncertainFields() {
        val json = """
            {
              "documentTitle": "Vaidyaratnam Rate Card 2026",
              "partyOrStockistName": "Vaidyaratnam Oushadhasala",
              "documentDate": "2026-12-17",
              "remarks": "1 uncertain row",
              "overallUncertain": true,
              "rows": [
                {
                  "productCode": "VR-01",
                  "productName": "Dhanwantharam Thailam",
                  "category": "Thailam",
                  "packSize": "200ml",
                  "mrp": 255.0,
                  "ptr": 204.0,
                  "isUncertain": false,
                  "uncertaintyNote": "",
                  "uncertainFields": []
                },
                {
                  "productCode": "",
                  "productName": "Ksheerabala 101",
                  "category": "Thailam",
                  "packSize": "10ml",
                  "mrp": 180.0,
                  "ptr": 0.0,
                  "isUncertain": true,
                  "uncertaintyNote": "PTR illegible",
                  "uncertainFields": ["productCode", "ptr"]
                }
              ]
            }
        """.trimIndent()

        val result = AiDocumentExtractor.parseExtractedJson(
            jsonString = json,
            section = ScannerSection.PRICE_LIST,
            latestPriceList = null,
            sourcePageNumber = 2
        )

        assertEquals(2, result.rows.size)

        // Row 1 is valid: clean row MUST NOT be marked uncertain just because overallUncertain is true
        val row1 = result.rows[0]
        assertEquals("VR-01", row1.productCode)
        assertEquals("Thailam", row1.category)
        assertEquals(255.0, row1.mrp, 0.01)
        assertEquals(204.0, row1.ptr, 0.01)
        assertEquals(2, row1.sourcePageNumber)
        assertFalse(row1.requiresReview(ScannerSection.PRICE_LIST))
        assertTrue(row1.effectiveUncertainFields(ScannerSection.PRICE_LIST).isEmpty())

        // Row 2 has missing productCode & PTR: MUST NEVER fabricate/invent them!
        val row2 = result.rows[1]
        assertEquals("", row2.productCode)
        assertEquals(180.0, row2.mrp, 0.01)
        assertEquals(0.0, row2.ptr, 0.01)
        assertEquals("Ksheerabala 101", row2.originalProductName)
        assertTrue(row2.requiresReview(ScannerSection.PRICE_LIST))
        val badFields = row2.effectiveUncertainFields(ScannerSection.PRICE_LIST)
        assertTrue(EditableScanRow.FIELD_PRODUCT_CODE in badFields)
        assertTrue(EditableScanRow.FIELD_PTR in badFields)
        assertFalse(EditableScanRow.FIELD_MRP in badFields)
    }

    @Test
    fun parseExtractedJson_priceListFlagsPtrExceedingMrpWithoutSwappingColumns() {
        val json = """
            {
              "documentTitle": "Swapped Check",
              "partyOrStockistName": "Vaidyaratnam",
              "documentDate": "2026-12-17",
              "overallUncertain": false,
              "rows": [
                {
                  "productCode": "VR-03",
                  "productName": "Dasamoolarishtam",
                  "category": "Arishtam",
                  "packSize": "450ml",
                  "mrp": 190.0,
                  "ptr": 240.0,
                  "isUncertain": false,
                  "uncertaintyNote": ""
                }
              ]
            }
        """.trimIndent()

        val result = AiDocumentExtractor.parseExtractedJson(json, ScannerSection.PRICE_LIST, null)
        val row = result.rows.single()
        assertEquals(190.0, row.mrp, 0.01)
        assertEquals(240.0, row.ptr, 0.01)
        val errors = row.effectiveUncertainFields(ScannerSection.PRICE_LIST)
        assertTrue(EditableScanRow.FIELD_MRP in errors)
        assertTrue(EditableScanRow.FIELD_PTR in errors)
        assertTrue(row.requiresReview(ScannerSection.PRICE_LIST))
    }

    @Test
    fun priceListMatchingAndDedup_matchesByCodePrimaryAndDoesNotMergeSimilarNamesOrDifferingPrices() {
        val rows = listOf(
            EditableScanRow(
                rowId = "1",
                productCode = "VR-101",
                productName = "Ashwagandhadi Lehyam",
                category = "Lehyam",
                packSize = "250g",
                mrp = 210.0,
                ptr = 168.0,
                sellingPrice = 168.0,
                isConfirmedByUser = true
            ),
            // Different Product Code with very similar name -> MUST NOT merge!
            EditableScanRow(
                rowId = "2",
                productCode = "VR-102",
                productName = "Ashwagandhadi Lehyam (Sugar Free)",
                category = "Lehyam",
                packSize = "250g",
                mrp = 250.0,
                ptr = 200.0,
                sellingPrice = 200.0,
                isConfirmedByUser = true
            ),
            // Same Product Code & Pack/Name & Price -> strict exact duplicate -> MUST merge!
            EditableScanRow(
                rowId = "3",
                productCode = "vr101",
                productName = "Ashwagandhadi Lehyam",
                category = "Lehyam",
                packSize = "250g",
                mrp = 210.0,
                ptr = 168.0,
                sellingPrice = 168.0,
                isConfirmedByUser = true
            ),
            // Same Product Code but different MRP/PTR (e.g., variant or conflicting scan) -> MUST NOT silently drop!
            EditableScanRow(
                rowId = "4",
                productCode = "VR-101",
                productName = "Ashwagandhadi Lehyam",
                category = "Lehyam",
                packSize = "500g",
                mrp = 395.0,
                ptr = 316.0,
                sellingPrice = 316.0,
                isConfirmedByUser = true
            )
        )

        val merged = ProductCatalogMatcher.mergeAndDeduplicateScanRows(
            existingRows = emptyList(),
            incomingRows = rows,
            section = ScannerSection.PRICE_LIST,
            latestPriceList = null
        )

        assertEquals(1, merged.duplicatesMergedCount)
        assertEquals(3, merged.rows.size)
        assertTrue(merged.rows.any { it.productCode == "VR-102" })
        assertTrue(merged.rows.any { it.productCode == "VR-101" && it.mrp == 395.0 })
    }

    @Test
    fun scannerViewModel_priceListRunsSecondPassRetryAutomaticallyForUnclearRowsAndPreservesOriginals() = runTest {
        var retryInvocationCount = 0
        val fakeExtractor = object : DocumentExtractionService {
            override suspend fun extractDocument(section: ScannerSection, pageBitmaps: List<Bitmap>, latestPriceList: ScannedPriceList?) =
                Result.failure<ExtractedDocumentResult>(IllegalStateException("Expected single-page batch"))

            override suspend fun extractDocumentBatch(
                section: ScannerSection,
                pageBitmaps: List<Bitmap>,
                startPage: Int,
                endPage: Int,
                totalPages: Int,
                latestPriceList: ScannedPriceList?
            ): Result<ExtractedDocumentResult> {
                assertEquals(startPage, endPage) // Every page processed independently!
                return Result.success(
                    ExtractedDocumentResult(
                        documentTitle = "Multi Page Rate Sheet",
                        partyOrStockistName = "Vaidyaratnam",
                        documentDate = "2026-12-17",
                        remarks = "",
                        overallUncertain = true,
                        rows = listOf(
                            EditableScanRow(
                                rowId = "row_clean_$startPage",
                                productCode = "VR-01",
                                productName = "Dhanwantharam Thailam",
                                category = "Thailam",
                                mrp = 260.0,
                                ptr = 208.0,
                                sellingPrice = 208.0,
                                originalProductCode = "VR-01",
                                originalProductName = "Dhanwantharam Thailam",
                                originalCategory = "Thailam",
                                originalMrp = 260.0,
                                originalPtr = 208.0,
                                sourcePageNumber = startPage,
                                matchConfidence = MatchConfidence.HIGH,
                                isConfirmedByUser = true
                            ),
                            EditableScanRow(
                                rowId = "row_unclear_$startPage",
                                productCode = "VR-90$startPage",
                                productName = "Karpooradi Thailam $startPage",
                                category = "Thailam",
                                mrp = 150.0,
                                ptr = 0.0, // Pass 1 missed PTR
                                originalProductCode = "VR-90$startPage",
                                originalProductName = "Karpooradi Thailam $startPage",
                                originalCategory = "Thailam",
                                originalMrp = 150.0,
                                originalPtr = 0.0,
                                sourcePageNumber = startPage,
                                uncertainFields = setOf(EditableScanRow.FIELD_PTR),
                                uncertaintyReason = "PTR unclear on pass 1",
                                matchConfidence = MatchConfidence.UNMATCHED,
                                isConfirmedByUser = false
                            )
                        )
                    )
                )
            }

            override suspend fun retryUnclearPriceListRows(
                pageBitmap: Bitmap,
                unclearRows: List<EditableScanRow>,
                pageNumber: Int,
                totalPages: Int,
                latestPriceList: ScannedPriceList?
            ): Result<List<EditableScanRow>> {
                retryInvocationCount += 1
                assertEquals(1, unclearRows.size) // Only unclear row sent to Pass 2!
                val row = unclearRows.single()
                return Result.success(
                    listOf(
                        row.copy(
                            ptr = 120.0,
                            sellingPrice = 120.0,
                            uncertainFields = emptySet(),
                            uncertaintyReason = "",
                            isConfirmedByUser = true
                        )
                    )
                )
            }
        }

        val vm = ScannerViewModel(extractor = fakeExtractor, batchRenderer = syntheticBatchRenderer)
        vm.selectSection(ScannerSection.PRICE_LIST)
        val draftField = ScannerViewModel::class.java.getDeclaredField("_draft").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val mutableDraft = draftField.get(vm) as MutableStateFlow<ScannerDraftState>
        mutableDraft.value = mutableDraft.value.copy(media = fakeMedia(pages = 2), headerNameOrTitle = "Rate Sheet")

        vm.startExtraction(null)
        advanceUntilIdle()

        assertEquals(2, retryInvocationCount)
        val draft = vm.draft.value
        assertEquals(3, draft.rows.size) // VR-01 deduplicated across page 1 & page 2 + 2 unique Karpooradi rows
        assertEquals(2, draft.pdfProgress.secondPassAttemptedCount)
        assertEquals(2, draft.pdfProgress.secondPassResolvedCount)
        val karp1 = draft.rows.first { it.productCode == "VR-901" }
        assertEquals(120.0, karp1.ptr, 0.01)
        assertEquals(0.0, karp1.originalPtr, 0.01) // Original Pass-1 OCR value retained!
        assertFalse(draft.canSave) // Still blocked until ASM Admin toggles approval!

        vm.setAsmApprovalForPriceList(true)
        vm.setUserReviewedAllValues(true)
        assertTrue(vm.draft.value.canSaveForRole(isAdmin = true))
        assertFalse(vm.draft.value.canSaveForRole(isAdmin = false))
    }

    @Test
    fun salesViewModel_blocksMrFromSavingPriceListAndPreservesAsmIsolation() = runTest {
        val mrProfile = UserProfile(
            id = "mr1",
            userId = "mr1",
            name = MrStaff.DAYANAND.displayName,
            email = "dayanand@example.com",
            role = "MR",
            mrId = MrStaff.DAYANAND.id
        )
        val gateway = PriceListFakeGateway(mrProfile)
        val vm = SalesViewModel(gateway, "mr1")
        advanceUntilIdle()

        var errCalled = false
        vm.saveScannedPriceList(
            mrStaff = MrStaff.DAYANAND,
            effectiveDate = "2026-12-17",
            title = "Attempted MR Price List",
            sourceFileName = "pl.pdf",
            sourceMimeType = "application/pdf",
            documentHash = "a".repeat(64),
            items = listOf(PriceListItem("VR-01", "Test", "VR-01", "Test", 240.0, 192.0, 192.0)),
            remarks = "",
            allowDuplicate = false,
            submissionKey = "mr_blocked_pl",
            onError = { errCalled = true }
        )
        advanceUntilIdle()

        assertTrue(errCalled)
        assertEquals(0, gateway.savePriceListCallCount)
    }

    @Test
    fun previewCard_displaysValidationSummaryOriginalsAndRequiresAsmApproval() {
        val clicks = AtomicInteger(0)
        val cleanRow = EditableScanRow(
            rowId = "r1",
            productCode = "VR-01",
            productName = "Dhanwantharam Thailam",
            category = "Thailam",
            mrp = 260.0,
            ptr = 208.0,
            originalProductCode = "VR-01",
            originalProductName = "Dhanwantharam Thailam",
            originalCategory = "Thailam",
            originalMrp = 260.0,
            originalPtr = 208.0,
            sourcePageNumber = 1,
            matchConfidence = MatchConfidence.HIGH,
            isConfirmedByUser = true
        )
        val initialDraft = ScannerDraftState(
            section = ScannerSection.PRICE_LIST,
            media = fakeMedia(1),
            headerNameOrTitle = "Official Rate List 2026",
            documentDate = "2026-12-17",
            rows = listOf(cleanRow),
            userReviewedAllValues = true,
            asmApprovedForSave = false
        )

        composeRule.setContent {
            VaidyaratnamTheme {
                var draft by remember { mutableStateOf(initialDraft) }
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    ScannerEditablePreviewCard(
                        draft = draft,
                        isAdmin = true,
                        selectedMr = MrStaff.DAYANAND,
                        isSubmitting = false,
                        onSelectMr = {},
                        onHeaderChange = { draft = draft.copy(headerNameOrTitle = it) },
                        onDateChange = { draft = draft.copy(documentDate = it) },
                        onRemarksChange = { draft = draft.copy(remarks = it) },
                        onAllowDuplicateChange = { draft = draft.copy(allowDuplicateOverride = it) },
                        onRowUpdate = { _, _ -> },
                        onAssignProduct = { _, _ -> },
                        onToggleRowConfirmed = { _, _ -> },
                        onRemoveRow = {},
                        onAddManualRow = {},
                        onToggleUserReviewedAll = { draft = draft.copy(userReviewedAllValues = it) },
                        onAsmApprovalChange = { draft = draft.copy(asmApprovedForSave = it) },
                        onConfirmAndSave = { clicks.incrementAndGet() }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("price_list_validation_summary").assertIsDisplayed()
        composeRule.onNodeWithText("Total Products: 1").assertIsDisplayed()
        composeRule.onNodeWithText("Valid Rows: 1").assertIsDisplayed()
        composeRule.onNodeWithText("Uncertain Rows: 0").assertIsDisplayed()
        composeRule.onNodeWithTag("original_ocr_summary_1")
            .performScrollTo()
            .assertIsDisplayed()

        // Disabled until ASM Admin flips the approval switch
        composeRule.onNodeWithTag("scanner_confirm_save_button")
            .performScrollTo()
            .assertIsNotEnabled()

        composeRule.onNodeWithTag("price_list_asm_approval_switch")
            .performScrollTo()
            .performClick()

        composeRule.onNodeWithTag("scanner_confirm_save_button")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        composeRule.waitForIdle()
        assertEquals(1, clicks.get())
    }

    @Test
    fun pobOrders_usesLatestApprovedMrpAndPtrWithoutModifyingHistoricalOrders() {
        val approvedPriceList = ScannedPriceList(
            id = "pl_approved",
            mrId = MrStaff.DAYANAND.id,
            effectiveDate = "2026-12-17",
            isLatest = true,
            items = listOf(
                PriceListItem(
                    productCode = "VR-01",
                    productName = "Dhanwantharam Thailam (200ml)",
                    matchedProductCode = "VR-01",
                    matchedProductName = "Dhanwantharam Thailam (200ml)",
                    mrp = 300.0,
                    ptr = 225.0,
                    sellingPrice = 225.0,
                    category = "Thailam"
                )
            )
        )
        // Historical POB with older MRP=240, Net=1920 -> must stay completely untouched!
        val historicalOrder = PobOrder(
            id = "pob_old",
            mrId = MrStaff.DAYANAND.id,
            mrName = MrStaff.DAYANAND.displayName,
            orderDate = "2026-11-01",
            monthKey = "2026-11",
            partyName = "Historical Store",
            items = listOf(PobLineItem.calculate("Dhanwantharam Thailam (200ml)", 10, 240.0, "VR-01")),
            totalGrossAmount = 2400.0,
            totalDiscountAmount = 480.0,
            totalNetAmount = 1920.0
        )

        var savedItems: List<PobLineItem> = emptyList()
        composeRule.setContent {
            VaidyaratnamTheme {
                PobOrdersScreen(
                    userProfile = UserProfile(
                        id = "asm1",
                        userId = "asm1",
                        name = "Prashant Hatkar",
                        email = ASM_ADMIN_EMAIL,
                        role = "ASM",
                        mrId = "asm"
                    ),
                    ordersState = UiState.Success(listOf(historicalOrder)),
                    selectedMrFilter = MrFilterOption.DAYANAND,
                    isSubmitting = false,
                    openEditorSignal = 0,
                    onSelectMrFilter = {},
                    onSaveOrder = { _, _, _, _, items, _, _, _, done ->
                        savedItems = items
                        done()
                    },
                    onDeleteOrder = { _, _, done -> done() },
                    latestPriceList = approvedPriceList
                )
            }
        }

        // Open new POB order sheet and verify latest approved MRP (300) and PTR (225) auto-load for new order
        composeRule.onNodeWithTag("add_pob_order_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pob_party_input").performScrollTo().performTextReplacement("New Life Pharmacy")
        composeRule.onNodeWithTag("add_pob_line_item_button").performScrollTo().performClick()
        Shadows.shadowOf(android.os.Looper.getMainLooper())
        org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMillis(1200L))
        composeRule.onNodeWithTag("save_pob_order_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(1, savedItems.size)
        val line = savedItems.single()
        assertEquals(300.0, line.mrp, 0.01)
        assertEquals(225.0, line.ptr, 0.01)
        assertEquals(3000.0, line.grossAmount, 0.01)
        assertEquals(2250.0, line.netAmount, 0.01) // 10 × 225 approved PTR!
        // Verify historical POB order values remained unaltered
        assertEquals(1920.0, historicalOrder.totalNetAmount, 0.01)
    }
}
