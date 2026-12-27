package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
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
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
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
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.scanner.ScannerEditablePreviewCard
import com.example.ui.theme.VaidyaratnamTheme
import com.example.util.DocumentMediaLoader
import com.example.util.LoadedDocumentMedia
import com.example.util.ProductCatalogMatcher
import com.example.viewmodel.DashboardMetrics
import com.example.viewmodel.MrPerformanceSummary
import com.example.viewmodel.SalesViewModel
import com.example.viewmodel.ScannerDraftState
import com.example.viewmodel.ScannerViewModel
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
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
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

private class ScannerFakeSalesGateway(
    private val profile: UserProfile
) : SalesGateway {
    val pobFlow = MutableStateFlow<List<PobOrder>>(emptyList())
    val priceListsFlow = MutableStateFlow<List<ScannedPriceList>>(emptyList())
    val stockStatementsFlow = MutableStateFlow<List<ScannedStockStatement>>(emptyList())
    val orderDocsFlow = MutableStateFlow<List<ScannedOrderDocument>>(emptyList())
    val savedHashes = mutableSetOf<String>()

    override suspend fun loadOrProvisionUserProfile(): Result<ProfileResolution> =
        Result.success(ProfileResolution.Ready(profile))

    override suspend fun registerMrProfile(mrStaff: MrStaff): Result<UserProfile> = Result.success(profile)
    override fun observeUsers(isAdmin: Boolean, userId: String): Flow<List<UserProfile>> = flowOf(listOf(profile))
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
    override fun observeScannedStockStatements(isAdmin: Boolean, userMrId: String) = stockStatementsFlow
    override fun observeScannedOrderDocuments(isAdmin: Boolean, userMrId: String) = orderDocsFlow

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
        if (!allowDuplicate && savedHashes.contains("pl_$documentHash")) {
            return Result.failure(IllegalStateException("Duplicate document detected"))
        }
        savedHashes.add("pl_$documentHash")
        val updatedOld = priceListsFlow.value.map { it.copy(isLatest = false) }
        val newList = ScannedPriceList(
            id = clientDocId ?: "pl_${updatedOld.size + 1}",
            ownerUid = profile.userId,
            mrId = mrStaff.id,
            mrName = mrStaff.displayName,
            uploadedByName = uploadedByName,
            uploadedByEmail = uploadedByEmail,
            uploadDate = uploadDate,
            effectiveDate = effectiveDate,
            monthKey = effectiveDate.take(7),
            title = title,
            sourceFileName = sourceFileName,
            sourceMimeType = sourceMimeType,
            documentHash = documentHash,
            isLatest = true,
            items = items,
            totalItems = items.size.toLong()
        )
        priceListsFlow.value = updatedOld + newList
        return Result.success(Unit)
    }

    override suspend fun deleteScannedPriceList(listId: String) = Result.success(Unit)

    override suspend fun saveScannedStockStatement(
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
    ): Result<Unit> = Result.success(Unit)

    override suspend fun deleteScannedStockStatement(statementId: String) = Result.success(Unit)

    override suspend fun saveScannedOrderWithPob(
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
        if (!allowDuplicate && savedHashes.contains("ord_$documentHash")) {
            return Result.failure(IllegalStateException("Duplicate order image"))
        }
        savedHashes.add("ord_$documentHash")
        val pobId = "pob_${orderDocsFlow.value.size + 1}"
        val pobItems = items.map {
            PobLineItem.calculate(it.matchedProductName.ifBlank { it.productName }, it.quantity.toInt(), it.mrp)
        }
        val gross = pobItems.sumOf { it.grossAmount }
        val disc = pobItems.sumOf { it.discountAmount }
        val net = pobItems.sumOf { it.netAmount }

        pobFlow.value = pobFlow.value + PobOrder(
            id = pobId,
            ownerUid = profile.userId,
            mrId = mrStaff.id,
            mrName = mrStaff.displayName,
            orderDate = orderDate,
            monthKey = orderDate.take(7),
            partyName = partyName,
            items = pobItems,
            totalGrossAmount = gross,
            totalDiscountAmount = disc,
            totalNetAmount = net
        )
        orderDocsFlow.value = orderDocsFlow.value + ScannedOrderDocument(
            id = clientDocId ?: "so_${orderDocsFlow.value.size + 1}",
            ownerUid = profile.userId,
            mrId = mrStaff.id,
            mrName = mrStaff.displayName,
            uploadedByName = uploadedByName,
            uploadedByEmail = uploadedByEmail,
            uploadDate = uploadDate,
            orderDate = orderDate,
            monthKey = orderDate.take(7),
            partyName = partyName,
            sourceFileName = sourceFileName,
            sourceMimeType = sourceMimeType,
            documentHash = documentHash,
            items = items,
            totalGrossAmount = gross,
            totalDiscountAmount = disc,
            totalNetAmount = net,
            linkedPobOrderId = pobId
        )
        return Result.success(pobId)
    }

    override suspend fun deleteScannedOrderDocument(scanOrderId: String) = Result.success(Unit)
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ScannerFeatureTest {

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

    @Test
    fun productCatalogMatcher_resolvesLatestPriceListOverridesAndFuzzyNames() {
        val latestPriceList = ScannedPriceList(
            id = "pl_latest",
            mrId = MrStaff.DAYANAND.id,
            effectiveDate = "2026-12-10",
            isLatest = true,
            items = listOf(
                PriceListItem(
                    productCode = "VR-01",
                    productName = "Dhanwantharam Thailam (200ml)",
                    matchedProductCode = "VR-01",
                    matchedProductName = "Dhanwantharam Thailam (200ml)",
                    mrp = 260.0,
                    ptr = 208.0,
                    sellingPrice = 208.0
                )
            )
        )

        val matchByCode = ProductCatalogMatcher.matchProduct("vr01", "", latestPriceList)
        assertEquals(MatchConfidence.HIGH, matchByCode.confidence)
        val matchedEntry = requireNotNull(matchByCode.entry)
        assertEquals(260.0, matchedEntry.mrp, 0.01)
        assertTrue(matchedEntry.fromSavedPriceList)

        val matchByFuzzyName = ProductCatalogMatcher.matchProduct("", "Chyavanprash 500g", latestPriceList)
        assertTrue(matchByFuzzyName.confidence == MatchConfidence.HIGH || matchByFuzzyName.confidence == MatchConfidence.MEDIUM)
        assertEquals("VR-02", matchByFuzzyName.entry?.code)
    }

    @Test
    fun parseExtractedJson_flagsUncertainRowsAndPreventsSavingWithoutConfirmation() {
        val json = """
            {
              "documentTitle": "Pharmacy Order Slip",
              "partyOrStockistName": "Dhanwantari Medicals",
              "documentDate": "2026-12-16",
              "remarks": "Handwritten qty on line 2",
              "overallUncertain": true,
              "rows": [
                {
                  "productCode": "VR-01",
                  "productName": "Dhanwantharam Thailam (200ml)",
                  "quantity": 10,
                  "mrp": 240.0,
                  "ptr": 192.0,
                  "isUncertain": false,
                  "uncertaintyNote": ""
                },
                {
                  "productCode": "",
                  "productName": "Unknown Syrup",
                  "quantity": 0,
                  "mrp": 0.0,
                  "ptr": 0.0,
                  "isUncertain": true,
                  "uncertaintyNote": "Quantity illegible"
                }
              ]
            }
        """.trimIndent()

        val result = AiDocumentExtractor.parseExtractedJson(json, ScannerSection.ORDER_IMAGE, null)
        assertEquals("Dhanwantari Medicals", result.partyOrStockistName)
        assertEquals(2, result.rows.size)
        assertTrue(result.overallUncertain)
        assertTrue(result.rows[1].needsUserConfirmation(ScannerSection.ORDER_IMAGE))

        val draft = ScannerDraftState(
            section = ScannerSection.ORDER_IMAGE,
            media = LoadedDocumentMedia(
                uriString = "content://test/order.jpg",
                fileName = "order.jpg",
                mimeType = "image/jpeg",
                documentHash = DocumentMediaLoader.sha256Hex("sample-order".toByteArray()),
                pageBitmaps = emptyList(),
                totalPageCount = 1,
                fileSizeBytes = 1234L
            ),
            headerNameOrTitle = result.partyOrStockistName,
            documentDate = result.documentDate,
            rows = result.rows,
            userReviewedAllValues = false
        )
        // Must NOT allow save while uncertain row or user checkbox unconfirmed
        assertFalse(draft.canSave)
        assertTrue(draft.unconfirmedCount >= 1)

        // Confirm after user edits row 2
        val editedRows = draft.rows.mapIndexed { idx, row ->
            if (idx == 1) row.copy(quantity = 5, mrp = 150.0, isConfirmedByUser = true)
            else row.copy(isConfirmedByUser = true)
        }
        val confirmedDraft = draft.copy(rows = editedRows, userReviewedAllValues = true)
        assertTrue(confirmedDraft.canSave)
    }

    @Test
    fun confirmedOrderScan_createsLinkedPobOrderAndUpdatesDashboardMetrics() = runTest {
        val profile = UserProfile(
            id = "mr1-uid",
            userId = "mr1-uid",
            name = MrStaff.DAYANAND.displayName,
            email = "dayanand@example.com",
            role = "MR",
            mrId = MrStaff.DAYANAND.id
        )
        val gateway = ScannerFakeSalesGateway(profile)
        val salesVm = SalesViewModel(gateway, "mr1-uid")
        advanceUntilIdle()

        val month = SalesViewModel.currentMonthIso()
        val orderDate = "$month-16"
        val items = listOf(
            ScannedOrderItem.calculate(
                productCode = "VR-01",
                productName = "Dhanwantharam Thailam (200ml)",
                matchedProductCode = "VR-01",
                matchedProductName = "Dhanwantharam Thailam (200ml)",
                quantity = 10L,
                mrp = 240.0
            )
        )

        var linkedPobId = ""
        salesVm.saveScannedOrderWithPob(
            mrStaff = MrStaff.DAYANAND,
            orderDate = orderDate,
            partyName = "Sahyadri Herbals",
            sourceFileName = "order_slip.png",
            sourceMimeType = "image/png",
            documentHash = "e".repeat(64),
            items = items,
            remarks = "Verified scan",
            allowDuplicate = false,
            submissionKey = "scan_ord_test_1"
        ) { pobId ->
            linkedPobId = pobId
        }
        advanceUntilIdle()

        assertTrue(linkedPobId.isNotBlank())
        assertEquals(1, gateway.pobFlow.value.size)
        assertEquals(1920.0, gateway.pobFlow.value.single().totalNetAmount, 0.01)

        val updatedMetrics = salesVm.dashboardMetrics.first { it.totalPobAmount > 0.0 }
        assertEquals(1920.0, updatedMetrics.dayanandSummary.pobTotal, 0.01)
    }

    @Test
    fun stockComparison_computesProductWiseVarianceBetweenTwoDates() {
        val dec01 = ScannedStockStatement(
            id = "s1",
            statementDate = "2026-12-01",
            stockistName = "Pune Depot",
            items = listOf(
                StockStatementItem("VR-01", "Dhanwantharam Thailam (200ml)", "VR-01", "Dhanwantharam Thailam (200ml)", availableStock = 50, stockValue = 9600.0),
                StockStatementItem("VR-02", "Chyavanaprasam (500g)", "VR-02", "Chyavanaprasam (500g)", availableStock = 20, stockValue = 6080.0)
            )
        )
        val dec15 = ScannedStockStatement(
            id = "s2",
            statementDate = "2026-12-15",
            stockistName = "Pune Depot",
            items = listOf(
                StockStatementItem("VR-01", "Dhanwantharam Thailam (200ml)", "VR-01", "Dhanwantharam Thailam (200ml)", availableStock = 32, stockValue = 6144.0),
                StockStatementItem("VR-02", "Chyavanaprasam (500g)", "VR-02", "Chyavanaprasam (500g)", availableStock = 45, stockValue = 13680.0)
            )
        )

        val diffs = ProductCatalogMatcher.compareStockStatements(dec01, dec15)
        assertEquals(2, diffs.size)
        val vr02 = diffs.first { it.productCode == "VR-02" }
        assertEquals(20L, vr02.stockBefore)
        assertEquals(45L, vr02.stockAfter)
        assertEquals(25L, vr02.deltaStock)
    }

    @Test
    fun duplicateFileHash_rejectedUnlessOverrideEnabled() = runTest {
        val profile = UserProfile(
            id = "mr1-uid",
            userId = "mr1-uid",
            name = MrStaff.DAYANAND.displayName,
            email = "dayanand@example.com",
            role = "MR",
            mrId = MrStaff.DAYANAND.id
        )
        val gateway = ScannerFakeSalesGateway(profile)
        val item = PriceListItem("VR-01", "Dhanwantharam", "VR-01", "Dhanwantharam Thailam (200ml)", 240.0, 192.0, 192.0)
        val hash = "f".repeat(64)

        val first = gateway.saveScannedPriceList(
            mrStaff = MrStaff.DAYANAND,
            uploadedByName = "Dayanand Hatkar",
            uploadedByEmail = "dayanand@example.com",
            uploadDate = "2026-12-16",
            effectiveDate = "2026-12-16",
            title = "Dec Price List",
            sourceFileName = "pl.pdf",
            sourceMimeType = "application/pdf",
            documentHash = hash,
            items = listOf(item),
            remarks = "",
            allowDuplicate = false
        )
        assertTrue(first.isSuccess)

        val duplicate = gateway.saveScannedPriceList(
            mrStaff = MrStaff.DAYANAND,
            uploadedByName = "Dayanand Hatkar",
            uploadedByEmail = "dayanand@example.com",
            uploadDate = "2026-12-16",
            effectiveDate = "2026-12-16",
            title = "Dec Price List Duplicate",
            sourceFileName = "pl.pdf",
            sourceMimeType = "application/pdf",
            documentHash = hash,
            items = listOf(item),
            remarks = "",
            allowDuplicate = false
        )
        assertTrue(duplicate.isFailure)
    }

    @Test
    fun editablePreview_blocksUncertainSaveUntilReviewedAndConfirmedOnce() {
        val saveCount = AtomicInteger(0)
        val uncertainRow = EditableScanRow(
            rowId = "r1",
            productCode = "VR-01",
            productName = "Dhanwantharam Thailam (200ml)",
            matchedProductCode = "VR-01",
            matchedProductName = "Dhanwantharam Thailam (200ml)",
            quantity = 6L,
            mrp = 240.0,
            ptr = 192.0,
            matchConfidence = MatchConfidence.LOW,
            uncertaintyReason = "Check handwritten qty",
            isConfirmedByUser = false
        )
        val initialDraft = ScannerDraftState(
            section = ScannerSection.ORDER_IMAGE,
            media = LoadedDocumentMedia(
                uriString = "content://test/order.jpg",
                fileName = "order.jpg",
                mimeType = "image/jpeg",
                documentHash = "a".repeat(64),
                pageBitmaps = emptyList(),
                totalPageCount = 1,
                fileSizeBytes = 2048L
            ),
            headerNameOrTitle = "Kottakkal Medicals",
            documentDate = "2026-12-16",
            rows = listOf(uncertainRow),
            userReviewedAllValues = false
        )

        composeRule.setContent {
            VaidyaratnamTheme {
                var draft by remember { mutableStateOf(initialDraft) }
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    ScannerEditablePreviewCard(
                        draft = draft,
                        isAdmin = false,
                        selectedMr = MrStaff.DAYANAND,
                        isSubmitting = false,
                        onSelectMr = {},
                        onHeaderChange = { v -> draft = draft.copy(headerNameOrTitle = v) },
                        onDateChange = { v -> draft = draft.copy(documentDate = v) },
                        onRemarksChange = { v -> draft = draft.copy(remarks = v) },
                        onAllowDuplicateChange = { v -> draft = draft.copy(allowDuplicateOverride = v) },
                        onRowUpdate = { id, transform ->
                            draft = draft.copy(rows = draft.rows.map { if (it.rowId == id) transform(it) else it })
                        },
                        onAssignProduct = { _, _ -> },
                        onToggleRowConfirmed = { id, confirmed ->
                            draft = draft.copy(
                                rows = draft.rows.map { if (it.rowId == id) it.copy(isConfirmedByUser = confirmed) else it }
                            )
                        },
                        onRemoveRow = {},
                        onAddManualRow = {},
                        onToggleUserReviewedAll = { checked -> draft = draft.copy(userReviewedAllValues = checked) },
                        onConfirmAndSave = {
                            saveCount.incrementAndGet()
                        }
                    )
                }
            }
        }

        // Disabled while uncertain row and overall review checkbox are unconfirmed
        composeRule.onNodeWithTag("scanner_confirm_save_button")
            .performScrollTo()
            .assertIsNotEnabled()

        // Confirm the uncertain row via its "Verify Row" chip and check overall confirmation
        composeRule.onNodeWithTag("verify_row_1")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("scanner_confirm_checkbox")
            .performScrollTo()
            .performClick()

        composeRule.onNodeWithTag("scanner_confirm_save_button")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
            .performClick()

        composeRule.waitForIdle()
        assertEquals(1, saveCount.get())
    }

    private fun sampleDashboardMetrics(): DashboardMetrics {
        val d = MrPerformanceSummary(
            mrStaff = MrStaff.DAYANAND,
            secondarySales = 150000.0,
            secondaryTarget = 300000.0,
            pobTotal = 40000.0,
            pobTarget = 100000.0,
            doctorCalls = 12L,
            retailCalls = 8L,
            reportCount = 4,
            doctorCount = 5,
            visitCount = 6
        )
        val s = MrPerformanceSummary(
            mrStaff = MrStaff.SURESH,
            secondarySales = 190000.0,
            secondaryTarget = 380000.0,
            pobTotal = 55000.0,
            pobTarget = 120000.0,
            doctorCalls = 14L,
            retailCalls = 9L,
            reportCount = 5,
            doctorCount = 6,
            visitCount = 7
        )
        return DashboardMetrics(
            monthKey = "2026-12",
            totalSecondarySales = 340000.0,
            totalSecondaryTarget = 680000.0,
            totalPobAmount = 95000.0,
            totalPobTarget = 220000.0,
            totalDoctorCalls = 26L,
            totalRetailCalls = 17L,
            totalReportsCount = 9,
            totalDoctorsCount = 11,
            totalVisitsCount = 13,
            dayanandSummary = d,
            sureshSummary = s,
            dailySalesSeries = listOf("2026-12-15" to 12000.0, "2026-12-16" to 18000.0)
        )
    }

    @Test
    fun asmAdminDashboard_showsThreeScannerButtonsAndRoutesToCorrectSections() {
        val openedSections = mutableListOf<ScannerSection>()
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
                DashboardScreen(
                    userProfile = asmProfile,
                    metrics = sampleDashboardMetrics(),
                    users = emptyList(),
                    mrAccounts = emptyList(),
                    selectedMonth = "2026-12",
                    selectedMrFilter = MrFilterOption.ALL,
                    recentReports = emptyList(),
                    isSubmitting = false,
                    isGeneratingPdf = false,
                    onChangeMonth = {},
                    onSelectMrFilter = {},
                    onOpenNewReport = {},
                    onOpenNewPob = {},
                    onOpenDoctorCrm = {},
                    onDownloadPdf = {},
                    onSaveTarget = { _, _, _, _, _, _, _ -> },
                    onSaveTeamSettings = { _, _, _, _, _, _, _, _, _, _ -> },
                    onSignOut = {},
                    onOpenScanner = {},
                    onOpenScannerSection = { section -> openedSections.add(section) }
                )
            }
        }

        composeRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("asm_scanner_price_list_button"))
        composeRule.onNodeWithTag("asm_scanner_price_list_button")
            .assertIsDisplayed()
            .performClick()
        ShadowSystemClock.advanceBy(Duration.ofMillis(600L))

        composeRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("asm_scanner_stock_statement_button"))
        composeRule.onNodeWithTag("asm_scanner_stock_statement_button")
            .assertIsDisplayed()
            .performClick()
        ShadowSystemClock.advanceBy(Duration.ofMillis(600L))

        composeRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("asm_scanner_order_image_button"))
        composeRule.onNodeWithTag("asm_scanner_order_image_button")
            .assertIsDisplayed()
            .performClick()

        composeRule.waitForIdle()
        assertEquals(
            listOf(
                ScannerSection.PRICE_LIST,
                ScannerSection.STOCK_STATEMENT,
                ScannerSection.ORDER_IMAGE
            ),
            openedSections
        )
    }

    @Test
    fun mrDashboard_hidesAsmAdminScannerSectionWhilePreservingRoleIsolation() {
        val mrProfile = UserProfile(
            id = "mr1-uid",
            userId = "mr1-uid",
            name = MrStaff.DAYANAND.displayName,
            email = "dayanand@example.com",
            role = "MR",
            mrId = MrStaff.DAYANAND.id
        )

        composeRule.setContent {
            VaidyaratnamTheme {
                DashboardScreen(
                    userProfile = mrProfile,
                    metrics = sampleDashboardMetrics(),
                    users = emptyList(),
                    mrAccounts = emptyList(),
                    selectedMonth = "2026-12",
                    selectedMrFilter = MrFilterOption.DAYANAND,
                    recentReports = emptyList(),
                    isSubmitting = false,
                    isGeneratingPdf = false,
                    onChangeMonth = {},
                    onSelectMrFilter = {},
                    onOpenNewReport = {},
                    onOpenNewPob = {},
                    onOpenDoctorCrm = {},
                    onDownloadPdf = {},
                    onSaveTarget = { _, _, _, _, _, _, _ -> },
                    onSaveTeamSettings = { _, _, _, _, _, _, _, _, _, _ -> },
                    onSignOut = {}
                )
            }
        }

        assertTrue(
            composeRule.onAllNodesWithTag("asm_smart_scanner_section").fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun scannerScreen_rendersCameraGalleryPdfButtonsAndEditablePreviewAfterExtraction() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fakeExtractor = object : DocumentExtractionService {
            override suspend fun extractDocument(
                section: ScannerSection,
                pageBitmaps: List<Bitmap>,
                latestPriceList: ScannedPriceList?
            ): Result<ExtractedDocumentResult> {
                return Result.success(
                    ExtractedDocumentResult(
                        documentTitle = "Captured Price List",
                        partyOrStockistName = "Vaidyaratnam Official Price List",
                        documentDate = "2026-12-16",
                        remarks = "OCR verified",
                        overallUncertain = false,
                        rows = listOf(
                            EditableScanRow(
                                rowId = "row-1",
                                productCode = "VR-01",
                                productName = "Dhanwantharam Thailam (200ml)",
                                matchedProductCode = "VR-01",
                                matchedProductName = "Dhanwantharam Thailam (200ml)",
                                quantity = 1L,
                                mrp = 240.0,
                                ptr = 192.0,
                                sellingPrice = 192.0,
                                matchConfidence = MatchConfidence.HIGH,
                                isConfirmedByUser = true
                            )
                        )
                    )
                )
            }
        }
        val scannerVm = ScannerViewModel(extractor = fakeExtractor)
        val asmProfile = UserProfile(
            id = "asm-uid",
            userId = "asm-uid",
            name = "Prashant Hatkar",
            email = ASM_ADMIN_EMAIL,
            role = "ASM",
            mrId = "asm_prashant"
        )

        // Create a real image in FileProvider's scanner_captures cache directory to test camera/image URI loading
        val captureDir = File(context.cacheDir, "scanner_captures").apply { mkdirs() }
        val captureFile = File(captureDir, "test_capture.png")
        FileOutputStream(captureFile).use { out ->
            val bmp = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            bmp.recycle()
        }
        val fileProviderUri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            captureFile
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
                    scannerViewModel = scannerVm
                )
            }
        }

        composeRule.onNodeWithTag("scanner_capture_camera_button").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithTag("scanner_pick_image_button").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithTag("scanner_pick_pdf_button").assertIsDisplayed().assertIsEnabled()

        scannerVm.loadPickedUri(context, fileProviderUri, emptySet())
        composeRule.waitUntil(timeoutMillis = 5000L) {
            advanceUntilIdle()
            scannerVm.draft.value.media != null
        }
        composeRule.waitForIdle()

        composeRule.onAllNodes(hasScrollToNodeAction())
            .onFirst()
            .performTouchInput { swipeUp() }
        composeRule.onNodeWithTag("scanner_extract_ai_button")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitUntil(timeoutMillis = 5000L) {
            advanceUntilIdle()
            scannerVm.draft.value.rows.isNotEmpty()
        }
        composeRule.waitForIdle()

        composeRule.onAllNodes(hasScrollToNodeAction())
            .onFirst()
            .performScrollToNode(hasTestTag("scanner_editable_preview_card"))
        composeRule.onNodeWithTag("scanner_editable_preview_card")
            .assertExists()
        composeRule.onAllNodesWithText("Dhanwantharam Thailam (200ml)")
            .onFirst()
            .assertExists()
    }
}
