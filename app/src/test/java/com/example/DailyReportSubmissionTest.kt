package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.DailyReport
import com.example.data.model.Doctor
import com.example.data.model.DoctorVisit
import com.example.data.model.MonthlyTarget
import com.example.data.model.MrStaff
import com.example.data.model.PobLineItem
import com.example.data.model.PobOrder
import com.example.data.model.PriceListItem
import com.example.data.model.ScannedOrderDocument
import com.example.data.model.ScannedOrderItem
import com.example.data.model.ScannedPriceList
import com.example.data.model.ScannedStockStatement
import com.example.data.model.StockStatementItem
import com.example.data.model.UserProfile
import com.example.data.repository.SalesGateway
import com.example.ui.components.TapDebouncer
import com.example.ui.screens.DailyReportsScreen
import com.example.ui.theme.VaidyaratnamTheme
import com.example.viewmodel.SalesViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

private class FakeSalesGateway(
    private val profile: UserProfile = UserProfile(
        id = "uid-dayanand",
        userId = "uid-dayanand",
        name = MrStaff.DAYANAND.displayName,
        email = "dayanand@example.com",
        role = "MR",
        mrId = MrStaff.DAYANAND.id,
        territory = MrStaff.DAYANAND.territory
    )
) : SalesGateway {

    val doctors = listOf(Doctor(id = "doctor-route-1", mrId = MrStaff.DAYANAND.id, doctorName = "Dr Test Route", route = "Kothrud - Karve Nagar - Warje"))
    val saveDailyReportCallCount = AtomicInteger(0)
    val savedReports = mutableListOf<DailyReport>()
    val capturedClientDocIds = mutableListOf<String?>()
    private val reportsFlow = MutableStateFlow<List<DailyReport>>(emptyList())
    var pendingSaveGate: CompletableDeferred<Unit>? = null

    override suspend fun loadOrProvisionUserProfile(): Result<com.example.data.repository.ProfileResolution> =
        Result.success(com.example.data.repository.ProfileResolution.Ready(profile))

    override suspend fun registerMrProfile(mrStaff: MrStaff): Result<UserProfile> = Result.success(profile)

    override fun observeUsers(isAdmin: Boolean, userId: String): Flow<List<UserProfile>> =
        flowOf(listOf(profile))

    override fun observeMrAccounts(isAdmin: Boolean, userMrId: String): Flow<List<com.example.data.model.MrAccountConfig>> =
        flowOf(emptyList())

    override suspend fun saveMrAccountConfig(
        mrStaff: MrStaff,
        assignedEmail: String,
        defaultMonthlyTarget: Double,
        defaultPobTarget: Double
    ): Result<Unit> = Result.success(Unit)

    override fun observeDailyReports(isAdmin: Boolean, userMrId: String): Flow<List<DailyReport>> =
        reportsFlow

    override fun observeDoctors(isAdmin: Boolean, userMrId: String): Flow<List<Doctor>> =
        flowOf(doctors)

    override fun observeDoctorVisits(isAdmin: Boolean, userMrId: String): Flow<List<DoctorVisit>> =
        flowOf(emptyList())

    override fun observePobOrders(isAdmin: Boolean, userMrId: String): Flow<List<PobOrder>> =
        flowOf(emptyList())

    override fun observeMonthlyTargets(isAdmin: Boolean, userMrId: String): Flow<List<MonthlyTarget>> =
        flowOf(emptyList())

    override suspend fun saveDailyReport(
        existingId: String?,
        mrStaff: MrStaff,
        reportDate: String,
        route: String,
        doctorCalls: Long,
        retailCalls: Long,
        pobAmount: Double,
        secondarySales: Double,
        remarks: String,
        clientDocId: String?,
        status: String,
        selectedDoctorIds: List<String>
    ): Result<Unit> {
        saveDailyReportCallCount.incrementAndGet()
        capturedClientDocIds.add(clientDocId)
        pendingSaveGate?.await()

        val id = existingId ?: clientDocId ?: "generated-${saveDailyReportCallCount.get()}"
        val entry = DailyReport(
            id = id,
            ownerUid = profile.userId,
            mrId = mrStaff.id,
            mrName = mrStaff.displayName,
            reportDate = reportDate,
            monthKey = reportDate.take(7),
            route = route,
            selectedDoctorIds = selectedDoctorIds,
            doctorCalls = doctorCalls,
            retailCalls = retailCalls,
            pobAmount = pobAmount,
            secondarySales = secondarySales,
            remarks = remarks
        )
        savedReports.removeAll { it.id == id }
        savedReports.add(entry)
        reportsFlow.value = savedReports.toList()
        return Result.success(Unit)
    }

    override suspend fun deleteDailyReport(reportId: String): Result<Unit> = Result.success(Unit)

    override suspend fun saveDoctor(
        existingId: String?,
        mrStaff: MrStaff,
        doctorName: String,
        location: String,
        specialty: String,
        phone: String,
        clientDocId: String?
    ): Result<Unit> = Result.success(Unit)

    override suspend fun deleteDoctor(doctorId: String): Result<Unit> = Result.success(Unit)

    override suspend fun logDoctorVisit(
        doctor: Doctor,
        visitDate: String,
        remarks: String,
        productsDetailed: String,
        clientDocId: String?
    ): Result<Unit> = Result.success(Unit)

    override suspend fun deleteDoctorVisit(visitId: String): Result<Unit> = Result.success(Unit)

    override suspend fun savePobOrder(
        existingId: String?,
        mrStaff: MrStaff,
        orderDate: String,
        partyName: String,
        items: List<PobLineItem>,
        remarks: String,
        clientDocId: String?
    ): Result<Unit> = Result.success(Unit)

    override suspend fun deletePobOrder(orderId: String): Result<Unit> = Result.success(Unit)

    override suspend fun saveMonthlyTarget(
        mrStaff: MrStaff,
        monthKey: String,
        secondarySalesTarget: Double,
        pobTarget: Double
    ): Result<Unit> = Result.success(Unit)

    override fun observeScannedPriceLists(isAdmin: Boolean, userMrId: String): Flow<List<ScannedPriceList>> =
        flowOf(emptyList())

    override fun observeScannedStockStatements(isAdmin: Boolean, userMrId: String): Flow<List<ScannedStockStatement>> =
        flowOf(emptyList())

    override fun observeScannedOrderDocuments(isAdmin: Boolean, userMrId: String): Flow<List<ScannedOrderDocument>> =
        flowOf(emptyList())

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
    ): Result<Unit> = Result.success(Unit)

    override suspend fun deleteScannedPriceList(listId: String): Result<Unit> = Result.success(Unit)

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

    override suspend fun deleteScannedStockStatement(statementId: String): Result<Unit> = Result.success(Unit)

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
    ): Result<String> = Result.success("fake-pob-id")

    override suspend fun deleteScannedOrderDocument(scanOrderId: String): Result<Unit> = Result.success(Unit)
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DailyReportSubmissionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun singleTapAfterFillingAllFields_triggersExactlyOneSaveAndOneRepositoryWrite() {
        val gateway = FakeSalesGateway()
        val viewModel = SalesViewModel(gateway, "uid-dayanand")
        val profile = UserProfile(
            id = "uid-dayanand",
            userId = "uid-dayanand",
            name = MrStaff.DAYANAND.displayName,
            email = "dayanand@example.com",
            role = "MR",
            mrId = MrStaff.DAYANAND.id,
            territory = MrStaff.DAYANAND.territory
        )

        composeTestRule.setContent {
            VaidyaratnamTheme {
                val reportsState by viewModel.dailyReportsState.collectAsStateWithLifecycle()
                val filter by viewModel.selectedMrFilter.collectAsStateWithLifecycle()
                val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
                var openSignal by remember { mutableIntStateOf(0) }

                DailyReportsScreen(
                    userProfile = profile,
                    reportsState = reportsState,
                    selectedMrFilter = filter,
                    isSubmitting = isSubmitting,
                    openEditorSignal = openSignal,
                    onSelectMrFilter = viewModel::setMrFilter,
                    onSaveReport = { id, mr, date, route, docCalls, retCalls, pob, secSales, remarks, selectedDoctorIds, status, submissionKey, onError, onDone ->
                        viewModel.saveDailyReport(
                            existingId = id,
                            mrStaff = mr,
                            reportDate = date,
                            route = route,
                            doctorCalls = docCalls,
                            retailCalls = retCalls,
                            pobAmount = pob,
                            secondarySales = secSales,
                            remarks = remarks,
                            selectedDoctorIds = selectedDoctorIds,
                            submissionKey = submissionKey,
                            status = status,
                            onError = onError,
                            onComplete = onDone
                        )
                    },
                    onDeleteReport = { reportId, onError, onDone ->
                        viewModel.deleteDailyReport(reportId, onError = onError, onComplete = onDone)
                    },
                    availableRoutes = listOf("Kothrud - Karve Nagar - Warje"),
                    availableDoctors = gateway.doctors,
                    onConsumeEditorSignal = { openSignal = 0 }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_daily_report_fab").performClick()
        composeTestRule.waitForIdle()

        // Fill all Daily Report fields
        composeTestRule.onNodeWithTag("report_date_input").performTextClearance()
        composeTestRule.onNodeWithTag("report_date_input").performTextInput("2026-04-12")
        composeTestRule.onNodeWithTag("daily_report_route_dropdown").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag(
                "daily_report_route_option",
                useUnmergedTree = true
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag(
            "daily_report_route_option",
            useUnmergedTree = true
        ).performClick()
        composeTestRule.onNodeWithTag("daily_report_doctor_dropdown").performClick()
        composeTestRule.onNodeWithText("Dr Test Route").assertExists()
        composeTestRule.onNodeWithTag("daily_report_doctor_row_doctor-route-1").performClick()
        // Verify the selected doctor's checkbox directly. The summary label is
        // presentation text and may vary with UI copy/localization.
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag(
                "daily_report_doctor_checkbox_doctor-route-1"
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("daily_report_doctor_checkbox_doctor-route-1").assertIsOn()
        composeTestRule.onNodeWithText("Done").performClick()
        composeTestRule.onNodeWithTag("report_retail_calls_input").performTextInput("8")
        // POB and Secondary Sales are intentionally managed in their own modules,
        // not entered through Daily Reporting.
        composeTestRule.onNodeWithTag("report_remarks_input").performScrollTo()
        composeTestRule.onNodeWithTag("report_remarks_input").performTextInput("Strong demand for Dhanwantharam")

        composeTestRule.onNodeWithTag("save_daily_report_button").performScrollTo()
        composeTestRule.onNodeWithTag("save_daily_report_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, gateway.saveDailyReportCallCount.get())
        assertEquals(1, gateway.savedReports.size)
        val saved = gateway.savedReports.single()
        assertEquals("2026-04-12", saved.reportDate)
        assertEquals("Kothrud - Karve Nagar - Warje", saved.route)
        assertEquals(1L, saved.doctorCalls)
        assertEquals(listOf("doctor-route-1"), saved.selectedDoctorIds)
        assertEquals(8L, saved.retailCalls)
        assertEquals(0.0, saved.pobAmount, 0.01)
        assertEquals(0.0, saved.secondarySales, 0.01)
        assertEquals("Strong demand for Dhanwantharam", saved.remarks)

        val clientDocId = gateway.capturedClientDocIds.single()
        assertNotNull(clientDocId)
        assertTrue(clientDocId!!.matches(Regex("^[a-zA-Z0-9_\\-]+$")))

        // Sheet dismissed and exactly one report card rendered
        composeTestRule.onNodeWithTag("save_daily_report_button").assertDoesNotExist()
        assertEquals(1, composeTestRule.onAllNodesWithText("Kothrud - Karve Nagar - Warje").fetchSemanticsNodes().size)
    }

    @Test
    fun inFlightLockAndDuplicateViewModelInvocation_blockDoubleSubmission() {
        val gate = CompletableDeferred<Unit>()
        val gateway = FakeSalesGateway().apply { pendingSaveGate = gate }
        val viewModel = SalesViewModel(gateway, "uid-dayanand")
        val profile = UserProfile(
            id = "uid-dayanand",
            userId = "uid-dayanand",
            name = MrStaff.DAYANAND.displayName,
            email = "dayanand@example.com",
            role = "MR",
            mrId = MrStaff.DAYANAND.id,
            territory = MrStaff.DAYANAND.territory
        )
        var capturedSubmissionKey: String? = null

        composeTestRule.setContent {
            VaidyaratnamTheme {
                val reportsState by viewModel.dailyReportsState.collectAsStateWithLifecycle()
                val filter by viewModel.selectedMrFilter.collectAsStateWithLifecycle()
                val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()

                DailyReportsScreen(
                    userProfile = profile,
                    reportsState = reportsState,
                    selectedMrFilter = filter,
                    isSubmitting = isSubmitting,
                    openEditorSignal = 1,
                    onSelectMrFilter = viewModel::setMrFilter,
                    onSaveReport = { id, mr, date, route, docCalls, retCalls, pob, secSales, remarks, selectedDoctorIds, status, submissionKey, onError, onDone ->
                        capturedSubmissionKey = submissionKey
                        viewModel.saveDailyReport(
                            existingId = id,
                            mrStaff = mr,
                            reportDate = date,
                            route = route,
                            doctorCalls = docCalls,
                            retailCalls = retCalls,
                            pobAmount = pob,
                            secondarySales = secSales,
                            remarks = remarks,
                            selectedDoctorIds = selectedDoctorIds,
                            submissionKey = submissionKey,
                            onError = onError,
                            onComplete = onDone
                        )
                    },
                    onDeleteReport = { reportId, onError, onDone ->
                        viewModel.deleteDailyReport(reportId, onError = onError, onComplete = onDone)
                    },
                    availableRoutes = listOf("Shivajinagar - Deccan")
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_report_route_dropdown").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag(
                "daily_report_route_option",
                useUnmergedTree = true
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag(
            "daily_report_route_option",
            useUnmergedTree = true
        ).performClick()
        composeTestRule.onNodeWithTag("save_daily_report_button").performScrollTo()
        composeTestRule.onNodeWithTag("save_daily_report_button").performClick()
        composeTestRule.waitForIdle()

        // Button must be disabled and show saving indicator while Firestore write is in flight
        composeTestRule.onNodeWithTag("save_daily_report_button").assertIsNotEnabled()
        composeTestRule.onNodeWithText("Saving Draft...").assertExists()

        // Duplicate ViewModel call with same key while in flight must be ignored
        viewModel.saveDailyReport(
            existingId = null,
            mrStaff = MrStaff.DAYANAND,
            reportDate = "2026-04-12",
            route = "Shivajinagar - Deccan",
            doctorCalls = 5,
            retailCalls = 4,
            pobAmount = 4000.0,
            secondarySales = 9000.0,
            remarks = "Duplicate attempt",
            submissionKey = capturedSubmissionKey
        )
        assertEquals(1, gateway.saveDailyReportCallCount.get())

        // Complete the Firestore write
        gate.complete(Unit)
        composeTestRule.waitForIdle()

        // Duplicate ViewModel call with same key after completion must also be ignored
        viewModel.saveDailyReport(
            existingId = null,
            mrStaff = MrStaff.DAYANAND,
            reportDate = "2026-04-12",
            route = "Shivajinagar - Deccan",
            doctorCalls = 5,
            retailCalls = 4,
            pobAmount = 4000.0,
            secondarySales = 9000.0,
            remarks = "Post-complete duplicate",
            submissionKey = capturedSubmissionKey
        )
        composeTestRule.waitForIdle()

        assertEquals(1, gateway.saveDailyReportCallCount.get())
        assertEquals(1, gateway.savedReports.size)
        composeTestRule.onNodeWithTag("save_daily_report_button").assertDoesNotExist()
    }

    @Test
    fun tapDebouncer_handlesZeroStartClockAndEnforcesCooldown() {
        var clockMs = 0L
        val debouncer = TapDebouncer(debounceMillis = 1000L, timeSource = { clockMs })

        assertTrue(debouncer.tryAcquire())
        assertFalse(debouncer.tryAcquire())

        clockMs = 999L
        assertFalse(debouncer.tryAcquire())

        clockMs = 1000L
        assertTrue(debouncer.tryAcquire())
    }
}
