package com.example

import com.example.data.model.ASM_ADMIN_EMAIL
import com.example.data.model.ASM_ADMIN_NAME
import com.example.data.model.DailyReport
import com.example.data.model.Doctor
import com.example.data.model.DoctorVisit
import com.example.data.model.MonthlyTarget
import com.example.data.model.MrAccountConfig
import com.example.data.model.MrFilterOption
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
import com.example.data.repository.ProfileResolution
import com.example.data.repository.SalesGateway
import com.example.viewmodel.SalesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

private class InMemoryRoleAwareGateway(
    private val activeProfile: UserProfile
) : SalesGateway {
    val reportsFlow = MutableStateFlow<List<DailyReport>>(emptyList())
    val targetsFlow = MutableStateFlow<List<MonthlyTarget>>(emptyList())
    val mrAccountsFlow = MutableStateFlow<List<MrAccountConfig>>(emptyList())
    val savedReports = mutableListOf<DailyReport>()
    var savedTeamAccountEmails = mutableMapOf<String, String>()

    override suspend fun loadOrProvisionUserProfile(): Result<ProfileResolution> =
        Result.success(ProfileResolution.Ready(activeProfile))

    override suspend fun registerMrProfile(mrStaff: MrStaff): Result<UserProfile> =
        Result.success(activeProfile)

    override fun observeUsers(isAdmin: Boolean, userId: String): Flow<List<UserProfile>> =
        flowOf(listOf(activeProfile))

    override fun observeMrAccounts(isAdmin: Boolean, userMrId: String): Flow<List<MrAccountConfig>> =
        if (isAdmin) mrAccountsFlow else mrAccountsFlow.map { list -> list.filter { it.mrId == userMrId } }

    override suspend fun saveMrAccountConfig(
        mrStaff: MrStaff,
        assignedEmail: String,
        defaultMonthlyTarget: Double,
        defaultPobTarget: Double
    ): Result<Unit> {
        savedTeamAccountEmails[mrStaff.id] = assignedEmail.trim().lowercase()
        val updated = mrAccountsFlow.value.filterNot { it.mrId == mrStaff.id } + MrAccountConfig(
            id = mrStaff.id,
            mrId = mrStaff.id,
            mrName = mrStaff.displayName,
            territory = mrStaff.territory,
            assignedEmail = assignedEmail.trim().lowercase(),
            defaultMonthlyTarget = defaultMonthlyTarget,
            defaultPobTarget = defaultPobTarget
        )
        mrAccountsFlow.value = updated
        return Result.success(Unit)
    }

    override fun observeDailyReports(isAdmin: Boolean, userMrId: String): Flow<List<DailyReport>> =
        if (isAdmin) reportsFlow else reportsFlow.map { list -> list.filter { it.mrId == userMrId } }

    override fun observeDoctors(isAdmin: Boolean, userMrId: String): Flow<List<Doctor>> =
        flowOf(emptyList())

    override fun observeDoctorVisits(isAdmin: Boolean, userMrId: String): Flow<List<DoctorVisit>> =
        flowOf(emptyList())

    override fun observePobOrders(isAdmin: Boolean, userMrId: String): Flow<List<PobOrder>> =
        flowOf(emptyList())

    override fun observeMonthlyTargets(isAdmin: Boolean, userMrId: String): Flow<List<MonthlyTarget>> =
        if (isAdmin) targetsFlow else targetsFlow.map { list -> list.filter { it.mrId == userMrId } }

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
        val doc = DailyReport(
            id = existingId ?: clientDocId ?: "rep_${savedReports.size + 1}",
            ownerUid = activeProfile.userId,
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
        savedReports.add(doc)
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
    ): Result<Unit> {
        val id = "${mrStaff.id}_$monthKey"
        val updated = targetsFlow.value.filterNot { it.id == id } + MonthlyTarget(
            id = id,
            ownerUid = activeProfile.userId,
            mrId = mrStaff.id,
            mrName = mrStaff.displayName,
            monthKey = monthKey,
            secondarySalesTarget = secondarySalesTarget,
            pobTarget = pobTarget
        )
        targetsFlow.value = updated
        return Result.success(Unit)
    }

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

@OptIn(ExperimentalCoroutinesApi::class)
class RoleIsolationAndTargetsTest {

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
    fun defaultTargetsAre3LForDayanandAnd3_8LForSureshWithPendingAndPercentCalculated() = runTest {
        val adminProfile = UserProfile(
            id = "asm-uid",
            userId = "asm-uid",
            name = ASM_ADMIN_NAME,
            email = ASM_ADMIN_EMAIL,
            role = "ASM",
            mrId = "asm_prashant"
        )
        val gateway = InMemoryRoleAwareGateway(adminProfile)
        val month = SalesViewModel.currentMonthIso()
        gateway.reportsFlow.value = listOf(
            DailyReport(
                id = "r1",
                ownerUid = "mr1",
                mrId = MrStaff.DAYANAND.id,
                mrName = MrStaff.DAYANAND.displayName,
                reportDate = "$month-05",
                monthKey = month,
                route = "Kothrud",
                doctorCalls = 10,
                retailCalls = 6,
                pobAmount = 20_000.0,
                secondarySales = 150_000.0
            ),
            DailyReport(
                id = "r2",
                ownerUid = "mr2",
                mrId = MrStaff.SURESH.id,
                mrName = MrStaff.SURESH.displayName,
                reportDate = "$month-06",
                monthKey = month,
                route = "Hadapsar",
                doctorCalls = 12,
                retailCalls = 8,
                pobAmount = 30_000.0,
                secondarySales = 190_000.0
            )
        )

        val vm = SalesViewModel(gateway, "asm-uid")
        advanceUntilIdle()

        val metrics = vm.dashboardMetrics.first { it.totalReportsCount == 2 }

        assertEquals(300_000.0, metrics.dayanandSummary.secondaryTarget, 0.01)
        assertEquals(150_000.0, metrics.dayanandSummary.secondarySales, 0.01)
        assertEquals(150_000.0, metrics.dayanandSummary.pendingSecondaryTarget, 0.01)
        assertEquals(50.0, metrics.dayanandSummary.secondaryAchievementPercent, 0.01)

        assertEquals(380_000.0, metrics.sureshSummary.secondaryTarget, 0.01)
        assertEquals(190_000.0, metrics.sureshSummary.secondarySales, 0.01)
        assertEquals(190_000.0, metrics.sureshSummary.pendingSecondaryTarget, 0.01)
        assertEquals(50.0, metrics.sureshSummary.secondaryAchievementPercent, 0.01)

        assertEquals(680_000.0, metrics.totalSecondaryTarget, 0.01)
        assertEquals(340_000.0, metrics.totalSecondarySales, 0.01)
        assertEquals(340_000.0, metrics.pendingSecondaryTarget, 0.01)
        assertEquals(50.0, metrics.secondaryAchievementPercent, 0.01)

        // Isolate Suresh filter via ASM Admin
        vm.setMrFilter(MrFilterOption.SURESH)
        advanceUntilIdle()
        val sureshMetrics = vm.dashboardMetrics.first { it.totalSecondaryTarget == 380_000.0 }
        assertEquals(190_000.0, sureshMetrics.totalSecondarySales, 0.01)
        assertEquals(190_000.0, sureshMetrics.pendingSecondaryTarget, 0.01)
    }

    @Test
    fun mrUserIsLockedToOwnMrIdAndCannotModifyTargets() = runTest {
        val dayanandProfile = UserProfile(
            id = "mr1-uid",
            userId = "mr1-uid",
            name = MrStaff.DAYANAND.displayName,
            email = "dayanand@example.com",
            role = "MR",
            mrId = MrStaff.DAYANAND.id
        )
        val gateway = InMemoryRoleAwareGateway(dayanandProfile)
        val vm = SalesViewModel(gateway, "mr1-uid")
        advanceUntilIdle()

        // MR cannot switch filter to ALL or SURESH
        vm.setMrFilter(MrFilterOption.ALL)
        assertEquals(MrFilterOption.DAYANAND, vm.selectedMrFilter.value)

        // Even if MR2 is passed, ViewModel forces logged-in MR's own MrStaff
        val month = SalesViewModel.currentMonthIso()
        vm.saveDailyReport(
            existingId = null,
            mrStaff = MrStaff.SURESH,
            reportDate = "$month-10",
            route = "Warje",
            doctorCalls = 8,
            retailCalls = 4,
            pobAmount = 5000.0,
            secondarySales = 12000.0,
            remarks = "Test",
            submissionKey = "key_mr1_test"
        )
        advanceUntilIdle()

        assertEquals(1, gateway.savedReports.size)
        assertEquals(MrStaff.DAYANAND.id, gateway.savedReports.single().mrId)

        // MR cannot update monthly target
        var errorTriggered = false
        vm.saveMonthlyTarget(
            mrStaff = MrStaff.DAYANAND,
            monthKey = month,
            secondarySalesTarget = 100.0,
            pobTarget = 100.0,
            submissionKey = "tgt_attempt",
            onError = { errorTriggered = true }
        )
        advanceUntilIdle()
        assertEquals(true, errorTriggered)
        assertEquals(0, gateway.targetsFlow.value.size)
    }

    @Test
    fun asmAdminSaveTeamSettingsPersistsSeparateMrEmailsAndTargets() = runTest {
        val adminProfile = UserProfile(
            id = "asm-uid",
            userId = "asm-uid",
            name = ASM_ADMIN_NAME,
            email = ASM_ADMIN_EMAIL,
            role = "ASM",
            mrId = "asm_prashant"
        )
        val gateway = InMemoryRoleAwareGateway(adminProfile)
        val vm = SalesViewModel(gateway, "asm-uid")
        advanceUntilIdle()

        val month = SalesViewModel.currentMonthIso()
        var completed = false
        vm.saveTeamSettings(
            monthKey = month,
            dayanandEmail = "dayanand.hatkar@gmail.com",
            dayanandSecTarget = 300_000.0,
            dayanandPobTarget = 150_000.0,
            sureshEmail = "suresh.ghorpade@gmail.com",
            sureshSecTarget = 380_000.0,
            sureshPobTarget = 160_000.0,
            submissionKey = "team_cfg_1",
            onComplete = { completed = true }
        )
        advanceUntilIdle()

        assertEquals(true, completed)
        assertEquals("dayanand.hatkar@gmail.com", gateway.savedTeamAccountEmails[MrStaff.DAYANAND.id])
        assertEquals("suresh.ghorpade@gmail.com", gateway.savedTeamAccountEmails[MrStaff.SURESH.id])
        assertEquals(2, gateway.targetsFlow.value.size)
    }
}
