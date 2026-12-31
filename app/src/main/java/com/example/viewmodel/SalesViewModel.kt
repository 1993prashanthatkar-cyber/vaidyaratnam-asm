package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ASM_ADMIN_EMAIL
import com.example.data.model.AppSettingsConfig
import com.example.data.model.ApprovalStatus
import com.example.data.model.CompanyPurchaseBill
import com.example.data.model.DailyReport
import com.example.data.model.Doctor
import com.example.data.model.DoctorVisit
import com.example.data.model.DoctorVisitReminder
import com.example.data.model.InventorySummaryMetrics
import com.example.data.model.MainStockItem
import com.example.data.model.MonthlyTarget
import com.example.data.model.MrAccountConfig
import com.example.data.model.MrFilterOption
import com.example.data.model.MrStaff
import com.example.data.model.PobLineItem
import com.example.data.model.PobOrder
import com.example.data.model.PriceListItem
import com.example.data.model.PrimaryOrder
import com.example.data.model.PrimaryOrderItem
import com.example.data.model.ProductMovementAnalysis
import com.example.data.model.ProductPackVariant
import com.example.data.model.PurchaseBillItem
import com.example.data.model.PurchaseBillMetadata
import com.example.data.model.ReconciliationItem
import com.example.data.model.ScannedOrderDocument
import com.example.data.model.ScannedOrderItem
import com.example.data.model.ScannedPriceList
import com.example.data.model.ScannedStockStatement
import com.example.data.model.StockLedgerEntry
import com.example.data.model.StockReconciliation
import com.example.data.model.StockStatementItem
import com.example.data.model.Stockist
import com.example.data.model.StockistProductStock
import com.example.data.model.TourProgramme
import com.example.data.model.TourProgrammeEntry
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.VaidyaratnamProductVariants
import com.example.data.repository.ProfileResolution
import com.example.data.repository.SalesGateway
import com.example.util.ProductMovementAnalyzer
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

data class MrPerformanceSummary(
    val mrStaff: MrStaff,
    val secondarySales: Double,
    val secondaryTarget: Double,
    val pobTotal: Double,
    val pobTarget: Double,
    val doctorCalls: Long,
    val retailCalls: Long,
    val reportCount: Int,
    val doctorCount: Int,
    val visitCount: Int
) {
    val pendingSecondaryTarget: Double
        get() = (secondaryTarget - secondarySales).coerceAtLeast(0.0)

    val exceededSecondaryTarget: Double
        get() = (secondarySales - secondaryTarget).coerceAtLeast(0.0)

    val secondaryAchievementPercent: Double
        get() = if (secondaryTarget > 0) (secondarySales / secondaryTarget) * 100.0 else 0.0

    val pendingPobTarget: Double
        get() = (pobTarget - pobTotal).coerceAtLeast(0.0)

    val pobAchievementPercent: Double
        get() = if (pobTarget > 0) (pobTotal / pobTarget) * 100.0 else 0.0
}

data class DashboardMetrics(
    val monthKey: String,
    val totalSecondarySales: Double,
    val totalSecondaryTarget: Double,
    val totalPobAmount: Double,
    val totalPobTarget: Double,
    val totalDoctorCalls: Long,
    val totalRetailCalls: Long,
    val totalReportsCount: Int,
    val totalDoctorsCount: Int,
    val totalVisitsCount: Int,
    val dayanandSummary: MrPerformanceSummary,
    val sureshSummary: MrPerformanceSummary,
    val dailySalesSeries: List<Pair<String, Double>>
) {
    val pendingSecondaryTarget: Double
        get() = (totalSecondaryTarget - totalSecondarySales).coerceAtLeast(0.0)

    val exceededSecondaryTarget: Double
        get() = (totalSecondarySales - totalSecondaryTarget).coerceAtLeast(0.0)

    val secondaryAchievementPercent: Double
        get() = if (totalSecondaryTarget > 0) (totalSecondarySales / totalSecondaryTarget) * 100.0 else 0.0

    val pendingPobTarget: Double
        get() = (totalPobTarget - totalPobAmount).coerceAtLeast(0.0)

    val pobAchievementPercent: Double
        get() = if (totalPobTarget > 0) (totalPobAmount / totalPobTarget) * 100.0 else 0.0
}

sealed interface ProfileGateState {
    data object Loading : ProfileGateState
    data class NeedsMrSelection(
        val availableMrs: List<MrStaff>,
        val mrAccounts: List<MrAccountConfig>
    ) : ProfileGateState
    data class Unauthorized(val email: String, val reason: String) : ProfileGateState
    data class Ready(val profile: UserProfile) : ProfileGateState
    data class Error(val message: String) : ProfileGateState
}

@OptIn(ExperimentalCoroutinesApi::class)
class SalesViewModel(
    private val repository: SalesGateway,
    private val currentUserId: String
) : ViewModel() {

    private val _profileState = MutableStateFlow<ProfileGateState>(ProfileGateState.Loading)
    val profileState: StateFlow<ProfileGateState> = _profileState.asStateFlow()

    private val _selectedMonth = MutableStateFlow(currentMonthIso())
    val selectedMonth: StateFlow<String> = _selectedMonth.asStateFlow()

    private val _selectedMrFilter = MutableStateFlow(MrFilterOption.ALL)
    val selectedMrFilter: StateFlow<MrFilterOption> = _selectedMrFilter.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _submittingLabel = MutableStateFlow<String?>(null)
    val submittingLabel: StateFlow<String?> = _submittingLabel.asStateFlow()

    private val submissionLock = AtomicBoolean(false)
    private val inFlightSubmissionKeys = Collections.synchronizedSet(mutableSetOf<String>())
    private val completedSubmissionKeys = Collections.synchronizedSet(mutableSetOf<String>())
    private var profileLoadJob: Job? = null

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    init {
        loadUserProfile()
    }

    fun loadUserProfile() {
        if (profileLoadJob?.isActive == true) return
        profileLoadJob = viewModelScope.launch {
            _profileState.value = ProfileGateState.Loading
            val result = repository.loadOrProvisionUserProfile()
            result.onSuccess { resolution ->
                when (resolution) {
                    is ProfileResolution.Ready -> {
                        val profile = resolution.profile
                        _profileState.value = ProfileGateState.Ready(profile)
                        if (UserRole.fromString(profile.role) == UserRole.MR) {
                            val mr = MrStaff.fromId(profile.mrId)
                            _selectedMrFilter.value = if (mr == MrStaff.DAYANAND) {
                                MrFilterOption.DAYANAND
                            } else {
                                MrFilterOption.SURESH
                            }
                        }
                    }
                    is ProfileResolution.NeedsMrSelection -> {
                        _profileState.value = ProfileGateState.NeedsMrSelection(
                            availableMrs = resolution.availableMrs,
                            mrAccounts = resolution.mrAccounts
                        )
                    }
                    is ProfileResolution.Unauthorized -> {
                        _profileState.value = ProfileGateState.Unauthorized(
                            email = resolution.email,
                            reason = resolution.reason
                        )
                    }
                }
            }.onFailure { err ->
                _profileState.value = ProfileGateState.Error(
                    err.localizedMessage ?: "Failed to load user profile"
                )
            }
        }
    }

    private fun currentReadyProfile(): UserProfile? =
        (_profileState.value as? ProfileGateState.Ready)?.profile

    private fun resolveEffectiveMr(requestedMr: MrStaff): MrStaff {
        val profile = currentReadyProfile()
        return if (profile != null && UserRole.fromString(profile.role) == UserRole.MR) {
            MrStaff.fromId(profile.mrId)
        } else {
            requestedMr
        }
    }

    private fun launchSubmission(
        label: String,
        submissionKey: String? = null,
        block: suspend () -> Unit
    ) {
        if (submissionKey != null) {
            synchronized(completedSubmissionKeys) {
                if (completedSubmissionKeys.contains(submissionKey) || !inFlightSubmissionKeys.add(submissionKey)) {
                    return
                }
            }
        }
        if (!submissionLock.compareAndSet(false, true)) {
            if (submissionKey != null) {
                inFlightSubmissionKeys.remove(submissionKey)
            }
            return
        }
        _submittingLabel.value = label
        _isSubmitting.value = true
        viewModelScope.launch {
            try {
                block()
            } finally {
                if (submissionKey != null) {
                    inFlightSubmissionKeys.remove(submissionKey)
                }
                _isSubmitting.value = false
                _submittingLabel.value = null
                submissionLock.set(false)
            }
        }
    }

    fun selectMrProfile(mrStaff: MrStaff) {
        launchSubmission("Saving MR profile...") {
            val result = repository.registerMrProfile(mrStaff)
            result.onSuccess { profile ->
                _profileState.value = ProfileGateState.Ready(profile)
                _selectedMrFilter.value = if (mrStaff == MrStaff.DAYANAND) {
                    MrFilterOption.DAYANAND
                } else {
                    MrFilterOption.SURESH
                }
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to save MR profile"
            }
        }
    }

    fun setSelectedMonth(monthKey: String) {
        _selectedMonth.value = monthKey
    }

    fun setMrFilter(option: MrFilterOption) {
        val ready = currentReadyProfile() ?: return
        if (UserRole.fromString(ready.role) == UserRole.ASM) {
            _selectedMrFilter.value = option
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun notifyMessage(msg: String) {
        _feedbackMessage.value = msg
    }

    private fun <T> observeRoleScoped(
        streamFactory: (isAdmin: Boolean, userMrId: String) -> Flow<List<T>>,
        errorLabel: String
    ): StateFlow<UiState<List<T>>> =
        _profileState
            .flatMapLatest { state ->
                when (state) {
                    is ProfileGateState.Ready -> {
                        val isAdmin = UserRole.fromString(state.profile.role) == UserRole.ASM &&
                            state.profile.email.equals(ASM_ADMIN_EMAIL, ignoreCase = true)
                        streamFactory(isAdmin, state.profile.mrId)
                            .map<List<T>, UiState<List<T>>> { UiState.Success(it) }
                            .catch { error ->
                                val firestoreError = generateSequence(error) { it.cause }
                                    .filterIsInstance<FirebaseFirestoreException>()
                                    .firstOrNull()
                                if (firestoreError == null && error is CancellationException) throw error
                                val rootError = firestoreError ?: error
                                Log.w(TAG, "Error observing $errorLabel", rootError)
                                emit(UiState.Error(rootError.message ?: "Failed to observe $errorLabel"))
                            }
                    }
                    else -> flowOf(UiState.Loading)
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val usersState: StateFlow<UiState<List<UserProfile>>> =
        _profileState
            .flatMapLatest { state ->
                when (state) {
                    is ProfileGateState.Ready -> {
                        val isAdmin = UserRole.fromString(state.profile.role) == UserRole.ASM &&
                            state.profile.email.equals(ASM_ADMIN_EMAIL, ignoreCase = true)
                        repository.observeUsers(isAdmin, state.profile.userId)
                            .map<List<UserProfile>, UiState<List<UserProfile>>> { UiState.Success(it) }
                            .catch { error ->
                                val firestoreError = generateSequence(error) { it.cause }
                                    .filterIsInstance<FirebaseFirestoreException>()
                                    .firstOrNull()
                                if (firestoreError == null && error is CancellationException) throw error
                                val rootError = firestoreError ?: error
                                Log.w(TAG, "Error observing users", rootError)
                                emit(UiState.Error(rootError.message ?: "Failed to observe users"))
                            }
                    }
                    else -> flowOf(UiState.Loading)
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val mrAccountsState: StateFlow<UiState<List<MrAccountConfig>>> =
        observeRoleScoped({ isAdmin, userMrId -> repository.observeMrAccounts(isAdmin, userMrId) }, "MR accounts")

    val dailyReportsState: StateFlow<UiState<List<DailyReport>>> =
        observeRoleScoped({ isAdmin, userMrId -> repository.observeDailyReports(isAdmin, userMrId) }, "daily reports")

    val doctorsState: StateFlow<UiState<List<Doctor>>> =
        observeRoleScoped({ isAdmin, userMrId -> repository.observeDoctors(isAdmin, userMrId) }, "doctors")

    val doctorVisitsState: StateFlow<UiState<List<DoctorVisit>>> =
        observeRoleScoped({ isAdmin, userMrId -> repository.observeDoctorVisits(isAdmin, userMrId) }, "doctor visits")

    val pobOrdersState: StateFlow<UiState<List<PobOrder>>> =
        observeRoleScoped({ isAdmin, userMrId -> repository.observePobOrders(isAdmin, userMrId) }, "POB orders")

    val monthlyTargetsState: StateFlow<UiState<List<MonthlyTarget>>> =
        observeRoleScoped({ isAdmin, userMrId -> repository.observeMonthlyTargets(isAdmin, userMrId) }, "monthly targets")

    val scannedPriceListsState: StateFlow<UiState<List<ScannedPriceList>>> =
        observeRoleScoped({ isAdmin, userMrId -> repository.observeScannedPriceLists(isAdmin, userMrId) }, "scanned price lists")

    val scannedStockStatementsState: StateFlow<UiState<List<ScannedStockStatement>>> =
        observeRoleScoped({ isAdmin, userMrId -> repository.observeScannedStockStatements(isAdmin, userMrId) }, "scanned stock statements")

    val scannedOrderDocumentsState: StateFlow<UiState<List<ScannedOrderDocument>>> =
        observeRoleScoped({ isAdmin, userMrId -> repository.observeScannedOrderDocuments(isAdmin, userMrId) }, "scanned order documents")

    val mainStockState: StateFlow<UiState<List<MainStockItem>>> =
        observeRoleScoped({ _, _ -> repository.observeMainStock() }, "main stock")

    val stockLedgerState: StateFlow<UiState<List<StockLedgerEntry>>> =
        observeRoleScoped({ isAdmin, userMrId -> repository.observeStockLedger(isAdmin, userMrId) }, "stock ledger")

    val purchaseBillsState: StateFlow<UiState<List<CompanyPurchaseBill>>> =
        observeRoleScoped({ isAdmin, _ -> repository.observePurchaseBills(isAdmin) }, "company purchase bills")

    val stockReconciliationsState: StateFlow<UiState<List<StockReconciliation>>> =
        observeRoleScoped({ isAdmin, _ -> repository.observeStockReconciliations(isAdmin) }, "stock reconciliations")

    // --- Enterprise 15-Section StateFlows ---

    val stockistsState: StateFlow<UiState<List<Stockist>>> =
        observeRoleScoped({ isAdmin, userMrId -> repository.observeStockists(isAdmin, userMrId) }, "stockists")

    val productMasterState: StateFlow<UiState<List<ProductPackVariant>>> =
        observeRoleScoped({ _, _ -> repository.observeProductMaster() }, "product master")

    val effectiveProductVariants: StateFlow<List<ProductPackVariant>> =
        productMasterState.map { state ->
            val remote = (state as? UiState.Success)?.data.orEmpty()
            val merged = linkedMapOf<String, ProductPackVariant>()
            VaidyaratnamProductVariants.defaults.forEach { merged[it.id] = it }
            remote.forEach { item ->
                val key = item.id.ifBlank { ProductPackVariant.buildDocId(item.productId, item.packSizeId) }
                merged[key] = item.copy(id = key)
            }
            merged.values.toList().sortedWith(compareBy({ it.productName }, { it.mrp }))
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = VaidyaratnamProductVariants.defaults
        )

    val stockistStocksState: StateFlow<UiState<List<StockistProductStock>>> =
        observeRoleScoped({ isAdmin, userMrId -> repository.observeStockistStocks(isAdmin, userMrId) }, "stockist stocks")

    val primaryOrdersState: StateFlow<UiState<List<PrimaryOrder>>> =
        observeRoleScoped({ isAdmin, userMrId -> repository.observePrimaryOrders(isAdmin, userMrId) }, "primary orders")

    val tourProgrammesState: StateFlow<UiState<List<TourProgramme>>> =
        observeRoleScoped({ isAdmin, userMrId -> repository.observeTourProgrammes(isAdmin, userMrId) }, "tour programmes")

    val appSettingsState: StateFlow<AppSettingsConfig> =
        _profileState
            .flatMapLatest { state ->
                if (state is ProfileGateState.Ready) repository.observeAppSettings()
                else flowOf(AppSettingsConfig())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = AppSettingsConfig()
            )

    val productMovementAnalysis: StateFlow<List<ProductMovementAnalysis>> =
        combine(
            effectiveProductVariants,
            pobOrdersState,
            dailyReportsState,
            stockistStocksState,
            doctorsState,
            _selectedMrFilter,
            appSettingsState
        ) { flows ->
            @Suppress("UNCHECKED_CAST")
            val variants = flows[0] as List<ProductPackVariant>
            @Suppress("UNCHECKED_CAST")
            val pobs = (flows[1] as? UiState.Success<List<PobOrder>>)?.data.orEmpty()
            @Suppress("UNCHECKED_CAST")
            val reports = (flows[2] as? UiState.Success<List<DailyReport>>)?.data.orEmpty()
            @Suppress("UNCHECKED_CAST")
            val stStocks = (flows[3] as? UiState.Success<List<StockistProductStock>>)?.data.orEmpty()
            @Suppress("UNCHECKED_CAST")
            val docs = (flows[4] as? UiState.Success<List<Doctor>>)?.data.orEmpty()
            val mrFilter = (flows[5] as MrFilterOption).mrStaff
            val settings = flows[6] as AppSettingsConfig
            ProductMovementAnalyzer.analyzeProductMovement(
                catalogVariants = variants,
                pobOrders = pobs,
                dailyReports = reports,
                stockistStocks = stStocks,
                doctors = docs,
                mrFilter = mrFilter,
                nonMovingThresholdDays = settings.nonMovingThresholdDays
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val doctorVisitReminders: StateFlow<List<DoctorVisitReminder>> =
        combine(
            doctorsState,
            _selectedMrFilter,
            appSettingsState
        ) { docsUi, filter, settings ->
            val docs = (docsUi as? UiState.Success)?.data.orEmpty()
            ProductMovementAnalyzer.computeDoctorVisitReminders(
                doctors = docs,
                reminderThresholdDays = settings.doctorReminderDays,
                mrFilter = filter.mrStaff
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val inventoryMetrics: StateFlow<InventorySummaryMetrics> =
        combine(
            mainStockState,
            purchaseBillsState,
            stockReconciliationsState
        ) { stockUi, billsUi, recUi ->
            val items = (stockUi as? UiState.Success)?.data.orEmpty()
            val bills = (billsUi as? UiState.Success)?.data.orEmpty()
            val recs = (recUi as? UiState.Success)?.data.orEmpty()
            val lowStock = items.filter { it.isLowStock() }.sortedBy { it.availableStock }
            InventorySummaryMetrics(
                totalProducts = items.size,
                totalOpeningStock = items.sumOf { it.openingStock },
                totalAvailableStock = items.sumOf { it.availableStock },
                lowStockCount = lowStock.size,
                outOfStockCount = items.count { it.availableStock <= 0L },
                lowStockItems = lowStock.take(5),
                totalPurchasedQty = items.sumOf { it.totalPurchasedQty },
                totalPobDeductedQty = items.sumOf { it.totalPobDeductedQty },
                totalAdjustedQty = items.sumOf { it.totalAdjustedQty },
                pendingPurchaseBillsCount = bills.count { it.approvalStatus == ApprovalStatus.PENDING_APPROVAL.name },
                pendingReconciliationsCount = recs.count { it.approvalStatus == ApprovalStatus.PENDING_APPROVAL.name }
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = InventorySummaryMetrics()
        )

    val dashboardMetrics: StateFlow<DashboardMetrics> =
        combine(
            dailyReportsState,
            doctorsState,
            doctorVisitsState,
            pobOrdersState,
            monthlyTargetsState,
            mrAccountsState,
            _selectedMonth,
            _selectedMrFilter
        ) { flows ->
            @Suppress("UNCHECKED_CAST")
            val reports = (flows[0] as? UiState.Success<List<DailyReport>>)?.data.orEmpty()
            @Suppress("UNCHECKED_CAST")
            val doctors = (flows[1] as? UiState.Success<List<Doctor>>)?.data.orEmpty()
            @Suppress("UNCHECKED_CAST")
            val visits = (flows[2] as? UiState.Success<List<DoctorVisit>>)?.data.orEmpty()
            @Suppress("UNCHECKED_CAST")
            val orders = (flows[3] as? UiState.Success<List<PobOrder>>)?.data.orEmpty()
            @Suppress("UNCHECKED_CAST")
            val targets = (flows[4] as? UiState.Success<List<MonthlyTarget>>)?.data.orEmpty()
            @Suppress("UNCHECKED_CAST")
            val mrAccounts = (flows[5] as? UiState.Success<List<MrAccountConfig>>)?.data.orEmpty()
            val monthKey = flows[6] as String
            val filter = flows[7] as MrFilterOption

            val monthReports = reports.filter { it.monthKey == monthKey }
            val monthOrders = orders.filter { it.monthKey == monthKey }
            val monthVisits = visits.filter { it.visitDate.startsWith(monthKey) }
            val monthTargets = targets.filter { it.monthKey == monthKey }

            fun summarizeMr(mr: MrStaff): MrPerformanceSummary {
                val mrReps = monthReports.filter { it.mrId == mr.id }
                val mrOrds = monthOrders.filter { it.mrId == mr.id && !it.isCancelled() }
                val mrDocs = doctors.filter { it.mrId == mr.id }
                val mrVis = monthVisits.filter { it.mrId == mr.id }
                val mrTgt = monthTargets.firstOrNull { it.mrId == mr.id }
                val mrAcc = mrAccounts.firstOrNull { it.mrId == mr.id }

                val reportPob = mrReps.sumOf { it.pobAmount }
                val orderPob = mrOrds.sumOf { it.totalNetAmount }
                val effectivePob = maxOf(reportPob, orderPob)

                val resolvedSecondaryTarget = mrTgt?.secondarySalesTarget
                    ?: mrAcc?.defaultMonthlyTarget
                    ?: mr.defaultMonthlyTarget
                val resolvedPobTarget = mrTgt?.pobTarget
                    ?: mrAcc?.defaultPobTarget
                    ?: mr.defaultPobTarget

                return MrPerformanceSummary(
                    mrStaff = mr,
                    secondarySales = mrReps.sumOf { it.secondarySales },
                    secondaryTarget = resolvedSecondaryTarget,
                    pobTotal = effectivePob,
                    pobTarget = resolvedPobTarget,
                    doctorCalls = mrReps.sumOf { it.doctorCalls },
                    retailCalls = mrReps.sumOf { it.retailCalls },
                    reportCount = mrReps.size,
                    doctorCount = mrDocs.size,
                    visitCount = mrVis.size
                )
            }

            val dayanandSummary = summarizeMr(MrStaff.DAYANAND)
            val sureshSummary = summarizeMr(MrStaff.SURESH)

            val scopedReports = when (filter.mrStaff) {
                null -> monthReports
                else -> monthReports.filter { it.mrId == filter.mrStaff.id }
            }
            val scopedDoctors = when (filter.mrStaff) {
                null -> doctors
                else -> doctors.filter { it.mrId == filter.mrStaff.id }
            }
            val scopedVisits = when (filter.mrStaff) {
                null -> monthVisits
                else -> monthVisits.filter { it.mrId == filter.mrStaff.id }
            }

            val totalSecSales = when (filter.mrStaff) {
                null -> dayanandSummary.secondarySales + sureshSummary.secondarySales
                MrStaff.DAYANAND -> dayanandSummary.secondarySales
                MrStaff.SURESH -> sureshSummary.secondarySales
            }
            val totalSecTarget = when (filter.mrStaff) {
                null -> dayanandSummary.secondaryTarget + sureshSummary.secondaryTarget
                MrStaff.DAYANAND -> dayanandSummary.secondaryTarget
                MrStaff.SURESH -> sureshSummary.secondaryTarget
            }
            val totalPob = when (filter.mrStaff) {
                null -> dayanandSummary.pobTotal + sureshSummary.pobTotal
                MrStaff.DAYANAND -> dayanandSummary.pobTotal
                MrStaff.SURESH -> sureshSummary.pobTotal
            }
            val totalPobTgt = when (filter.mrStaff) {
                null -> dayanandSummary.pobTarget + sureshSummary.pobTarget
                MrStaff.DAYANAND -> dayanandSummary.pobTarget
                MrStaff.SURESH -> sureshSummary.pobTarget
            }

            val dailySeries = scopedReports
                .groupBy { it.reportDate }
                .entries
                .sortedBy { it.key }
                .map { (date, list) -> date.takeLast(2) to list.sumOf { it.secondarySales } }

            DashboardMetrics(
                monthKey = monthKey,
                totalSecondarySales = totalSecSales,
                totalSecondaryTarget = totalSecTarget,
                totalPobAmount = totalPob,
                totalPobTarget = totalPobTgt,
                totalDoctorCalls = scopedReports.sumOf { it.doctorCalls },
                totalRetailCalls = scopedReports.sumOf { it.retailCalls },
                totalReportsCount = scopedReports.size,
                totalDoctorsCount = scopedDoctors.size,
                totalVisitsCount = scopedVisits.size,
                dayanandSummary = dayanandSummary,
                sureshSummary = sureshSummary,
                dailySalesSeries = dailySeries
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = DashboardMetrics(
                monthKey = currentMonthIso(),
                totalSecondarySales = 0.0,
                totalSecondaryTarget = DEFAULT_DAYANAND_TARGET + DEFAULT_SURESH_TARGET,
                totalPobAmount = 0.0,
                totalPobTarget = DEFAULT_POB_TARGET * 2,
                totalDoctorCalls = 0L,
                totalRetailCalls = 0L,
                totalReportsCount = 0,
                totalDoctorsCount = 0,
                totalVisitsCount = 0,
                dayanandSummary = MrPerformanceSummary(
                    mrStaff = MrStaff.DAYANAND,
                    secondarySales = 0.0,
                    secondaryTarget = DEFAULT_DAYANAND_TARGET,
                    pobTotal = 0.0,
                    pobTarget = DEFAULT_POB_TARGET,
                    doctorCalls = 0,
                    retailCalls = 0,
                    reportCount = 0,
                    doctorCount = 0,
                    visitCount = 0
                ),
                sureshSummary = MrPerformanceSummary(
                    mrStaff = MrStaff.SURESH,
                    secondarySales = 0.0,
                    secondaryTarget = DEFAULT_SURESH_TARGET,
                    pobTotal = 0.0,
                    pobTarget = DEFAULT_POB_TARGET,
                    doctorCalls = 0,
                    retailCalls = 0,
                    reportCount = 0,
                    doctorCount = 0,
                    visitCount = 0
                ),
                dailySalesSeries = emptyList()
            )
        )

    // --- Actions ---

    fun saveDailyReport(
        existingId: String?,
        mrStaff: MrStaff,
        reportDate: String,
        route: String,
        doctorCalls: Long,
        retailCalls: Long,
        pobAmount: Double,
        secondarySales: Double,
        remarks: String,
        submissionKey: String? = null,
        status: String = "DRAFT",
        selectedDoctorIds: List<String> = emptyList(),
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        val effectiveMr = resolveEffectiveMr(mrStaff)
        val label = if (status == "CLOSED") "Closing daily report..." else if (existingId == null) "Saving daily report..." else "Updating daily report..."
        launchSubmission(label, submissionKey) {
            val res = repository.saveDailyReport(
                existingId = existingId,
                mrStaff = effectiveMr,
                reportDate = reportDate,
                route = route,
                // Selected route doctors are the source of truth for current daily-report doctor calls.
                // Keep the supplied count only for legacy reports that have no selected doctor IDs.
                doctorCalls = if (selectedDoctorIds.isNotEmpty()) selectedDoctorIds.distinct().size.toLong() else doctorCalls,
                retailCalls = retailCalls,
                pobAmount = pobAmount,
                secondarySales = secondarySales,
                remarks = remarks,
                clientDocId = if (existingId == null) submissionKey else null,
                status = status,
                selectedDoctorIds = selectedDoctorIds
            )
            res.onSuccess {
                if (submissionKey != null) completedSubmissionKeys.add(submissionKey)
                _feedbackMessage.value = if (status == "CLOSED") "Daily report closed successfully" else if (existingId == null) "Daily report draft saved" else "Daily report draft updated"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to save daily report"
                onError()
            }
        }
    }

    fun reopenDailyReport(
        reportId: String,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        launchSubmission("Reopening daily report...", submissionKey = "reopen_report_$reportId") {
            val result = repository.reopenDailyReport(reportId)
            result.onSuccess {
                _feedbackMessage.value = "Daily report reopened for editing"
                onComplete()
            }.onFailure { error ->
                _feedbackMessage.value = error.localizedMessage ?: "Failed to reopen daily report"
                onError()
            }
        }
    }

    fun deleteDailyReport(
        reportId: String,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        launchSubmission("Deleting daily report...", submissionKey = "delete_report_$reportId") {
            val res = repository.deleteDailyReport(reportId)
            res.onSuccess {
                completedSubmissionKeys.add("delete_report_$reportId")
                _feedbackMessage.value = "Daily report deleted"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to delete report"
                onError()
            }
        }
    }

    fun saveDoctor(
        existingId: String?,
        mrStaff: MrStaff,
        doctorName: String,
        location: String,
        specialty: String,
        phone: String,
        submissionKey: String? = null,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        val effectiveMr = resolveEffectiveMr(mrStaff)
        val label = if (existingId == null) "Saving doctor profile..." else "Updating doctor profile..."
        launchSubmission(label, submissionKey) {
            val res = repository.saveDoctor(
                existingId = existingId,
                mrStaff = effectiveMr,
                doctorName = doctorName,
                location = location,
                specialty = specialty,
                phone = phone,
                clientDocId = if (existingId == null) submissionKey else null
            )
            res.onSuccess {
                if (submissionKey != null) completedSubmissionKeys.add(submissionKey)
                _feedbackMessage.value = if (existingId == null) "Doctor added to CRM" else "Doctor profile updated"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to save doctor"
                onError()
            }
        }
    }

    fun deleteDoctor(
        doctorId: String,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        launchSubmission("Removing doctor...", submissionKey = "delete_doctor_$doctorId") {
            val res = repository.deleteDoctor(doctorId)
            res.onSuccess {
                completedSubmissionKeys.add("delete_doctor_$doctorId")
                _feedbackMessage.value = "Doctor removed from CRM"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to remove doctor"
                onError()
            }
        }
    }

    fun logDoctorVisit(
        doctor: Doctor,
        visitDate: String,
        remarks: String,
        productsDetailed: String,
        submissionKey: String? = null,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        val profile = currentReadyProfile()
        if (profile != null && UserRole.fromString(profile.role) == UserRole.MR && doctor.mrId != profile.mrId) {
            _feedbackMessage.value = "You can only log visits for your own CRM doctors."
            onError()
            return
        }
        launchSubmission("Saving doctor visit...", submissionKey) {
            val res = repository.logDoctorVisit(
                doctor = doctor,
                visitDate = visitDate,
                remarks = remarks,
                productsDetailed = productsDetailed,
                clientDocId = submissionKey
            )
            res.onSuccess {
                if (submissionKey != null) completedSubmissionKeys.add(submissionKey)
                _feedbackMessage.value = "Doctor visit logged"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to log doctor visit"
                onError()
            }
        }
    }

    fun deleteDoctorVisit(
        visitId: String,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        launchSubmission("Deleting visit record...", submissionKey = "delete_visit_$visitId") {
            val res = repository.deleteDoctorVisit(visitId)
            res.onSuccess {
                completedSubmissionKeys.add("delete_visit_$visitId")
                _feedbackMessage.value = "Visit record deleted"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to delete visit"
                onError()
            }
        }
    }

    fun savePobOrder(
        existingId: String?,
        mrStaff: MrStaff,
        orderDate: String,
        partyName: String,
        items: List<PobLineItem>,
        remarks: String,
        submissionKey: String? = null,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        val effectiveMr = resolveEffectiveMr(mrStaff)
        val label = if (existingId == null) "Saving POB order..." else "Updating POB order..."
        launchSubmission(label, submissionKey) {
            val res = repository.savePobOrder(
                existingId = existingId,
                mrStaff = effectiveMr,
                orderDate = orderDate,
                partyName = partyName,
                items = items,
                remarks = remarks,
                clientDocId = if (existingId == null) submissionKey else null
            )
            res.onSuccess {
                if (submissionKey != null) completedSubmissionKeys.add(submissionKey)
                _feedbackMessage.value = if (existingId == null) "POB order saved (20% discount applied)" else "POB order updated"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to save POB order"
                onError()
            }
        }
    }

    fun deletePobOrder(
        orderId: String,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        launchSubmission("Deleting POB order...", submissionKey = "delete_pob_$orderId") {
            val res = repository.deletePobOrder(orderId)
            res.onSuccess {
                completedSubmissionKeys.add("delete_pob_$orderId")
                _feedbackMessage.value = "POB order deleted & stock restored"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to delete POB order"
                onError()
            }
        }
    }

    fun cancelPobOrder(
        orderId: String,
        reason: String,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        launchSubmission("Cancelling POB & restoring stock...", submissionKey = "cancel_pob_$orderId") {
            val res = repository.cancelPobOrder(orderId, reason)
            res.onSuccess {
                completedSubmissionKeys.add("cancel_pob_$orderId")
                _feedbackMessage.value = "POB cancelled and stock returned to Main Stock"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to cancel POB order"
                onError()
            }
        }
    }

    fun saveMonthlyTarget(
        mrStaff: MrStaff,
        monthKey: String,
        secondarySalesTarget: Double,
        pobTarget: Double,
        submissionKey: String? = null,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        val profile = currentReadyProfile()
        if (profile != null && UserRole.fromString(profile.role) != UserRole.ASM) {
            _feedbackMessage.value = "Only ASM Admin can update monthly targets."
            onError()
            return
        }
        launchSubmission("Saving monthly target...", submissionKey) {
            val res = repository.saveMonthlyTarget(mrStaff, monthKey, secondarySalesTarget, pobTarget)
            res.onSuccess {
                if (submissionKey != null) completedSubmissionKeys.add(submissionKey)
                _feedbackMessage.value = "Monthly target updated for ${mrStaff.displayName}"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to save monthly target"
                onError()
            }
        }
    }

    fun saveTeamSettings(
        monthKey: String,
        dayanandEmail: String,
        dayanandSecTarget: Double,
        dayanandPobTarget: Double,
        sureshEmail: String,
        sureshSecTarget: Double,
        sureshPobTarget: Double,
        submissionKey: String? = null,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        val profile = currentReadyProfile()
        if (profile != null && UserRole.fromString(profile.role) != UserRole.ASM) {
            _feedbackMessage.value = "Only ASM Admin can update MR account and target settings."
            onError()
            return
        }
        launchSubmission("Saving MR accounts & targets...", submissionKey) {
            val acc1 = repository.saveMrAccountConfig(
                mrStaff = MrStaff.DAYANAND,
                assignedEmail = dayanandEmail,
                defaultMonthlyTarget = dayanandSecTarget,
                defaultPobTarget = dayanandPobTarget
            )
            if (acc1.isFailure) {
                _feedbackMessage.value = acc1.exceptionOrNull()?.localizedMessage ?: "Failed to save Dayanand settings"
                onError()
                return@launchSubmission
            }
            val acc2 = repository.saveMrAccountConfig(
                mrStaff = MrStaff.SURESH,
                assignedEmail = sureshEmail,
                defaultMonthlyTarget = sureshSecTarget,
                defaultPobTarget = sureshPobTarget
            )
            if (acc2.isFailure) {
                _feedbackMessage.value = acc2.exceptionOrNull()?.localizedMessage ?: "Failed to save Suresh settings"
                onError()
                return@launchSubmission
            }
            val tgt1 = repository.saveMonthlyTarget(MrStaff.DAYANAND, monthKey, dayanandSecTarget, dayanandPobTarget)
            if (tgt1.isFailure) {
                _feedbackMessage.value = tgt1.exceptionOrNull()?.localizedMessage ?: "Failed to save Dayanand monthly target"
                onError()
                return@launchSubmission
            }
            val tgt2 = repository.saveMonthlyTarget(MrStaff.SURESH, monthKey, sureshSecTarget, sureshPobTarget)
            if (tgt2.isFailure) {
                _feedbackMessage.value = tgt2.exceptionOrNull()?.localizedMessage ?: "Failed to save Suresh monthly target"
                onError()
                return@launchSubmission
            }
            if (submissionKey != null) completedSubmissionKeys.add(submissionKey)
            _feedbackMessage.value = "MR accounts and monthly targets saved"
            onComplete()
        }
    }

    // --- Smart Image Scanner Actions ---

    private fun requireAsmAdminForPriceList(onError: () -> Unit): Boolean {
        val profile = currentReadyProfile()
        val isAsmAdmin = profile == null || (
            UserRole.fromString(profile.role) == UserRole.ASM &&
                profile.email.equals(ASM_ADMIN_EMAIL, ignoreCase = true)
            )
        if (!isAsmAdmin) {
            _feedbackMessage.value = "Only ASM Admin can approve, save, or delete official Price Lists."
            onError()
            return false
        }
        return true
    }

    fun saveScannedPriceList(
        mrStaff: MrStaff,
        effectiveDate: String,
        title: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<PriceListItem>,
        remarks: String,
        allowDuplicate: Boolean,
        submissionKey: String? = null,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        if (!requireAsmAdminForPriceList(onError)) return
        val profile = currentReadyProfile()
        val effectiveMr = resolveEffectiveMr(mrStaff)
        val approvedRemarks = remarks.trim().ifBlank { "ASM Admin Approved" }
        launchSubmission("Saving ASM-approved Price List...", submissionKey) {
            val res = repository.saveScannedPriceList(
                mrStaff = effectiveMr,
                uploadedByName = profile?.name ?: effectiveMr.displayName,
                uploadedByEmail = profile?.email.orEmpty(),
                uploadDate = todayIso(),
                effectiveDate = effectiveDate,
                title = title,
                sourceFileName = sourceFileName,
                sourceMimeType = sourceMimeType,
                documentHash = documentHash,
                items = items,
                remarks = approvedRemarks,
                allowDuplicate = allowDuplicate,
                clientDocId = submissionKey
            )
            res.onSuccess {
                if (submissionKey != null) completedSubmissionKeys.add(submissionKey)
                _feedbackMessage.value = "ASM-approved Price List saved & set as latest for ${effectiveMr.displayName}"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to save scanned price list"
                onError()
            }
        }
    }

    fun deleteScannedPriceList(
        listId: String,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        if (!requireAsmAdminForPriceList(onError)) return
        launchSubmission("Deleting price list...", submissionKey = "del_pl_$listId") {
            val res = repository.deleteScannedPriceList(listId)
            res.onSuccess {
                completedSubmissionKeys.add("del_pl_$listId")
                _feedbackMessage.value = "Price list removed from history"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to delete price list"
                onError()
            }
        }
    }

    fun saveScannedStockStatement(
        mrStaff: MrStaff,
        statementDate: String,
        stockistName: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<StockStatementItem>,
        remarks: String,
        allowDuplicate: Boolean,
        submissionKey: String? = null,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        val profile = currentReadyProfile()
        val effectiveMr = resolveEffectiveMr(mrStaff)
        launchSubmission("Saving Stock Statement...", submissionKey) {
            val res = repository.saveScannedStockStatement(
                mrStaff = effectiveMr,
                uploadedByName = profile?.name ?: effectiveMr.displayName,
                uploadedByEmail = profile?.email.orEmpty(),
                uploadDate = todayIso(),
                statementDate = statementDate,
                stockistName = stockistName,
                sourceFileName = sourceFileName,
                sourceMimeType = sourceMimeType,
                documentHash = documentHash,
                items = items,
                remarks = remarks,
                allowDuplicate = allowDuplicate,
                clientDocId = submissionKey
            )
            res.onSuccess {
                if (submissionKey != null) completedSubmissionKeys.add(submissionKey)
                _feedbackMessage.value = "Stock statement saved for ${effectiveMr.displayName}"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to save stock statement"
                onError()
            }
        }
    }

    fun deleteScannedStockStatement(
        statementId: String,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        launchSubmission("Deleting stock statement...", submissionKey = "del_ss_$statementId") {
            val res = repository.deleteScannedStockStatement(statementId)
            res.onSuccess {
                completedSubmissionKeys.add("del_ss_$statementId")
                _feedbackMessage.value = "Stock statement deleted"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to delete stock statement"
                onError()
            }
        }
    }

    fun saveScannedOrderWithPob(
        mrStaff: MrStaff,
        orderDate: String,
        partyName: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<ScannedOrderItem>,
        remarks: String,
        allowDuplicate: Boolean,
        submissionKey: String? = null,
        onError: () -> Unit = {},
        onComplete: (linkedPobOrderId: String) -> Unit = {}
    ) {
        val profile = currentReadyProfile()
        val effectiveMr = resolveEffectiveMr(mrStaff)
        launchSubmission("Confirming order & updating POB...", submissionKey) {
            val res = repository.saveScannedOrderWithPob(
                mrStaff = effectiveMr,
                uploadedByName = profile?.name ?: effectiveMr.displayName,
                uploadedByEmail = profile?.email.orEmpty(),
                uploadDate = todayIso(),
                orderDate = orderDate,
                partyName = partyName,
                sourceFileName = sourceFileName,
                sourceMimeType = sourceMimeType,
                documentHash = documentHash,
                items = items,
                remarks = remarks,
                allowDuplicate = allowDuplicate,
                clientDocId = submissionKey
            )
            res.onSuccess { pobId ->
                if (submissionKey != null) completedSubmissionKeys.add(submissionKey)
                _feedbackMessage.value = "Order saved & added to ${effectiveMr.displayName}'s POB (20% discount applied)"
                onComplete(pobId)
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to confirm scanned order"
                onError()
            }
        }
    }

    fun deleteScannedOrderDocument(
        scanOrderId: String,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        launchSubmission("Deleting scanned order history...", submissionKey = "del_so_$scanOrderId") {
            val res = repository.deleteScannedOrderDocument(scanOrderId)
            res.onSuccess {
                completedSubmissionKeys.add("del_so_$scanOrderId")
                _feedbackMessage.value = "Scanned order record removed"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to delete scanned order"
                onError()
            }
        }
    }

    // --- Automatic Inventory Management Actions (ASM Admin only for stock setup, purchases, reconciliation) ---

    private fun requireAsmAdminForInventory(onError: () -> Unit): Boolean {
        val profile = currentReadyProfile()
        val isAsmAdmin = profile == null || (
            UserRole.fromString(profile.role) == UserRole.ASM &&
                profile.email.equals(ASM_ADMIN_EMAIL, ignoreCase = true)
            )
        if (!isAsmAdmin) {
            _feedbackMessage.value = "Only ASM Admin can modify Main Stock, Purchase Bills, or Stock Adjustments."
            onError()
            return false
        }
        return true
    }

    fun initializeCatalogStock(
        defaultOpeningQty: Long = 0L,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        if (!requireAsmAdminForInventory(onError)) return
        launchSubmission("Initializing Vaidyaratnam catalog stock...") {
            val res = repository.initializeCatalogOpeningStock(defaultOpeningQty)
            res.onSuccess { count ->
                _feedbackMessage.value = if (count > 0) {
                    "Added $count Vaidyaratnam catalog products to Main Stock"
                } else {
                    "All catalog products are already in Main Stock"
                }
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to initialize catalog stock"
                onError()
            }
        }
    }

    fun saveOpeningStockItem(
        productCode: String,
        productName: String,
        category: String,
        packSize: String,
        stockQty: Long,
        lowStockThreshold: Long,
        unitMrp: Double,
        unitPtr: Double,
        remarks: String,
        submissionKey: String? = null,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        if (!requireAsmAdminForInventory(onError)) return
        launchSubmission("Updating Main Stock...", submissionKey) {
            val res = repository.upsertMainStockOpening(
                productCode = productCode,
                productName = productName,
                category = category,
                packSize = packSize,
                stockQty = stockQty,
                lowStockThreshold = lowStockThreshold,
                unitMrp = unitMrp,
                unitPtr = unitPtr,
                remarks = remarks
            )
            res.onSuccess {
                if (submissionKey != null) completedSubmissionKeys.add(submissionKey)
                _feedbackMessage.value = "Main Stock updated for $productName"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to update Main Stock"
                onError()
            }
        }
    }

    fun uploadPurchaseBill(
        billDate: String,
        supplierName: String,
        invoiceNumber: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<PurchaseBillItem>,
        remarks: String,
        allowDuplicate: Boolean,
        submissionKey: String? = null,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        if (!requireAsmAdminForInventory(onError)) return
        val profile = currentReadyProfile()
        launchSubmission("Submitting purchase bill for approval...", submissionKey) {
            val res = repository.uploadCompanyPurchaseBill(
                uploadedByName = profile?.name ?: "ASM Admin",
                uploadedByEmail = profile?.email.orEmpty(),
                billDate = billDate,
                supplierName = supplierName,
                invoiceNumber = invoiceNumber,
                sourceFileName = sourceFileName,
                sourceMimeType = sourceMimeType,
                documentHash = documentHash,
                items = items,
                remarks = remarks,
                allowDuplicate = allowDuplicate,
                clientDocId = submissionKey
            )
            res.onSuccess {
                if (submissionKey != null) completedSubmissionKeys.add(submissionKey)
                _feedbackMessage.value = "Purchase bill saved as Pending Approval (Main Stock unchanged until approved)"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to upload purchase bill"
                onError()
            }
        }
    }

    fun approvePurchaseBill(
        billId: String,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        if (!requireAsmAdminForInventory(onError)) return
        launchSubmission("Approving bill & updating Main Stock...", submissionKey = "approve_bill_$billId") {
            val res = repository.approveCompanyPurchaseBill(billId)
            res.onSuccess {
                completedSubmissionKeys.add("approve_bill_$billId")
                _feedbackMessage.value = "Purchase bill approved & added to Main Stock"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to approve purchase bill"
                onError()
            }
        }
    }

    fun rejectPurchaseBill(
        billId: String,
        reason: String,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        if (!requireAsmAdminForInventory(onError)) return
        launchSubmission("Rejecting purchase bill...", submissionKey = "reject_bill_$billId") {
            val res = repository.rejectCompanyPurchaseBill(billId, reason)
            res.onSuccess {
                completedSubmissionKeys.add("reject_bill_$billId")
                _feedbackMessage.value = "Purchase bill rejected"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to reject purchase bill"
                onError()
            }
        }
    }

    fun uploadStockReconciliation(
        statementDate: String,
        stockistName: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        physicalItems: List<ReconciliationItem>,
        remarks: String,
        allowDuplicate: Boolean,
        submissionKey: String? = null,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        if (!requireAsmAdminForInventory(onError)) return
        val profile = currentReadyProfile()
        launchSubmission("Saving month-end comparison...", submissionKey) {
            val res = repository.uploadStockReconciliation(
                uploadedByName = profile?.name ?: "ASM Admin",
                uploadedByEmail = profile?.email.orEmpty(),
                statementDate = statementDate,
                stockistName = stockistName,
                sourceFileName = sourceFileName,
                sourceMimeType = sourceMimeType,
                documentHash = documentHash,
                physicalItems = physicalItems,
                remarks = remarks,
                allowDuplicate = allowDuplicate,
                clientDocId = submissionKey
            )
            res.onSuccess {
                if (submissionKey != null) completedSubmissionKeys.add(submissionKey)
                _feedbackMessage.value = "Month-end comparison saved for ASM approval (Main Stock untouched)"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to save stock reconciliation"
                onError()
            }
        }
    }

    fun approveStockReconciliation(
        recId: String,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        if (!requireAsmAdminForInventory(onError)) return
        launchSubmission("Approving & reconciling Main Stock...", submissionKey = "approve_rec_$recId") {
            val res = repository.approveStockReconciliation(recId)
            res.onSuccess {
                completedSubmissionKeys.add("approve_rec_$recId")
                _feedbackMessage.value = "Month-end adjustment approved & applied to Main Stock"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to apply stock reconciliation"
                onError()
            }
        }
    }

    fun rejectStockReconciliation(
        recId: String,
        reason: String,
        onError: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        if (!requireAsmAdminForInventory(onError)) return
        launchSubmission("Rejecting stock reconciliation...", submissionKey = "reject_rec_$recId") {
            val res = repository.rejectStockReconciliation(recId, reason)
            res.onSuccess {
                completedSubmissionKeys.add("reject_rec_$recId")
                _feedbackMessage.value = "Stock reconciliation rejected"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to reject reconciliation"
                onError()
            }
        }
    }

    // --- Enterprise 15-Section Actions ---

    fun isCurrentUserAsmAdmin(): Boolean {
        val p = currentReadyProfile() ?: return false
        return UserRole.fromString(p.role) == UserRole.ASM &&
            p.email.equals(ASM_ADMIN_EMAIL, ignoreCase = true)
    }

    fun saveStockist(
        existingId: String?,
        requestedMr: MrStaff,
        stockistName: String,
        ownerName: String,
        mobile: String,
        address: String,
        status: String,
        onError: (String) -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        val effMr = resolveEffectiveMr(requestedMr)
        launchSubmission("Saving stockist...") {
            repository.saveStockist(
                existingId = existingId,
                mrStaff = effMr,
                stockistName = stockistName,
                ownerName = ownerName,
                mobile = mobile,
                address = address,
                status = status,
                monthKey = _selectedMonth.value
            ).onSuccess {
                _feedbackMessage.value = if (existingId.isNullOrBlank()) "Stockist added" else "Stockist updated"
                onComplete()
            }.onFailure { err ->
                val message = err.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: err.message?.takeIf { it.isNotBlank() }
                    ?: "Failed to save stockist"
                _feedbackMessage.value = message
                onError(message)
            }
        }
    }

    fun saveProductPackVariant(
        variant: ProductPackVariant,
        onComplete: () -> Unit = {}
    ) {
        if (!requireAsmAdminForInventory {}) return
        launchSubmission("Saving product pack size...") {
            repository.saveProductPackVariant(variant).onSuccess {
                _feedbackMessage.value = "${variant.displayTitle} saved to Product Master"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to save pack size variant"
            }
        }
    }

    fun upsertStockistProductStock(
        stockist: Stockist,
        variant: ProductPackVariant,
        monthKey: String,
        openingQty: Long,
        openingValue: Double,
        primaryPurchaseQty: Long,
        primaryPurchaseValue: Double,
        secondarySalesQty: Long,
        secondarySalesValue: Double,
        lastSaleDate: String = "",
        onComplete: () -> Unit = {}
    ) {
        launchSubmission("Updating stockist stock...") {
            repository.upsertStockistProductStock(
                stockist = stockist,
                variant = variant,
                monthKey = monthKey,
                openingQty = openingQty,
                openingValue = openingValue,
                primaryPurchaseQty = primaryPurchaseQty,
                primaryPurchaseValue = primaryPurchaseValue,
                secondarySalesQty = secondarySalesQty,
                secondarySalesValue = secondarySalesValue,
                lastSaleDate = lastSaleDate
            ).onSuccess {
                _feedbackMessage.value = "Stock saved for ${stockist.stockistName} ($monthKey)"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to update stockist stock"
            }
        }
    }

    fun carryForwardStockistStock(
        stockist: Stockist,
        targetMonthKey: String
    ) {
        launchSubmission("Carrying forward closing stock...") {
            repository.carryForwardClosingToNextOpening(stockist, targetMonthKey).onSuccess { count ->
                _feedbackMessage.value = "Carried forward $count product(s) into $targetMonthKey opening stock"
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "No previous closing stock found to carry forward"
            }
        }
    }

    fun savePrimaryOrder(
        requestedMr: MrStaff,
        stockist: Stockist,
        orderDate: String,
        items: List<PrimaryOrderItem>,
        remarks: String,
        sourceDocumentHash: String = "",
        billMetadata: PurchaseBillMetadata = PurchaseBillMetadata(),
        onError: (String) -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        val effMr = resolveEffectiveMr(requestedMr)
        launchSubmission("Saving Primary Order...") {
            repository.savePrimaryOrder(
                mrStaff = effMr,
                stockist = stockist,
                orderDate = orderDate,
                items = items,
                remarks = remarks,
                sourceDocumentHash = sourceDocumentHash,
                billMetadata = billMetadata
            ).onSuccess {
                _feedbackMessage.value = "Primary Order saved & stockist purchase updated"
                onComplete()
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to save Primary Order"
                _feedbackMessage.value = msg
                onError(msg)
            }
        }
    }

    fun savePobOrderWithStockist(
        existingId: String?,
        requestedMr: MrStaff,
        orderDate: String,
        partyName: String,
        stockistId: String,
        stockistName: String,
        items: List<PobLineItem>,
        remarks: String,
        onComplete: () -> Unit = {}
    ) {
        if (stockistId.isBlank() || stockistName.isBlank()) {
            _feedbackMessage.value = "Please select a Stockist before saving POB."
            return
        }
        val effMr = resolveEffectiveMr(requestedMr)
        launchSubmission("Saving POB order...") {
            repository.savePobOrderWithStockist(
                existingId = existingId,
                mrStaff = effMr,
                orderDate = orderDate,
                partyName = partyName,
                stockistId = stockistId,
                stockistName = stockistName,
                items = items,
                remarks = remarks
            ).onSuccess {
                _feedbackMessage.value = "POB saved for $stockistName"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to save POB"
            }
        }
    }

    fun saveDoctorExtended(
        existingId: String?,
        requestedMr: MrStaff,
        doctorName: String,
        clinicName: String,
        specialty: String,
        phone: String,
        address: String,
        city: String,
        area: String,
        route: String,
        gpsLat: Double,
        gpsLng: Double,
        onComplete: () -> Unit = {}
    ) {
        val effMr = resolveEffectiveMr(requestedMr)
        val isAdmin = isCurrentUserAsmAdmin()
        launchSubmission("Saving doctor...") {
            repository.saveDoctorExtended(
                existingId = existingId,
                mrStaff = effMr,
                doctorName = doctorName,
                clinicName = clinicName,
                specialty = specialty,
                phone = phone,
                address = address,
                city = city,
                area = area,
                route = route,
                gpsLat = gpsLat,
                gpsLng = gpsLng,
                isAdmin = isAdmin
            ).onSuccess {
                _feedbackMessage.value = if (isAdmin) {
                    "Doctor saved & approved"
                } else {
                    "Doctor submitted (Pending ASM Approval)"
                }
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to save doctor"
            }
        }
    }

    fun approveOrRejectDoctor(doctorId: String, approve: Boolean, reason: String = "") {
        if (!requireAsmAdminForInventory {}) return
        launchSubmission(if (approve) "Approving doctor..." else "Rejecting doctor...") {
            repository.approveOrRejectDoctor(doctorId, approve, reason).onSuccess {
                _feedbackMessage.value = if (approve) "Doctor approved & active in CRM" else "Doctor rejected"
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to update doctor status"
            }
        }
    }

    fun bulkImportDoctors(
        requestedMr: MrStaff,
        rows: List<List<String>>,
        onComplete: (Int, Int) -> Unit = { _, _ -> }
    ) {
        val effMr = resolveEffectiveMr(requestedMr)
        val isAdmin = isCurrentUserAsmAdmin()
        launchSubmission("Importing doctors...") {
            var added = 0
            var skipped = 0
            val header = rows.firstOrNull()?.map { it.trim().lowercase() }.orEmpty()
            fun col(vararg keys: String): Int = header.indexOfFirst { h -> keys.any { k -> h.contains(k) } }
            val nameIdx = col("doctor", "name")
            val clinicIdx = col("clinic", "hospital")
            val phoneIdx = col("mobile", "phone", "contact")
            val specIdx = col("spec")
            val addrIdx = col("address")
            val cityIdx = col("city", "town")
            val areaIdx = col("area", "locality")
            val routeIdx = col("route", "hq")
            val startIdx = if (nameIdx >= 0 || clinicIdx >= 0 || phoneIdx >= 0) 1 else 0
            for (r in rows.drop(startIdx)) {
                val docName = r.getOrElse(if (nameIdx >= 0) nameIdx else 0) { "" }.trim()
                if (docName.length < 2) { skipped++; continue }
                val res = repository.saveDoctorExtended(
                    existingId = null,
                    mrStaff = effMr,
                    doctorName = docName,
                    clinicName = if (clinicIdx >= 0) r.getOrElse(clinicIdx) { "" } else r.getOrElse(1) { "" },
                    specialty = if (specIdx >= 0) r.getOrElse(specIdx) { "General Ayurveda" } else "General Ayurveda",
                    phone = if (phoneIdx >= 0) r.getOrElse(phoneIdx) { "" } else r.getOrElse(2) { "" },
                    address = if (addrIdx >= 0) r.getOrElse(addrIdx) { "" } else "",
                    city = if (cityIdx >= 0) r.getOrElse(cityIdx) { "" } else "",
                    area = if (areaIdx >= 0) r.getOrElse(areaIdx) { "" } else "",
                    route = if (routeIdx >= 0) r.getOrElse(routeIdx) { "" } else r.getOrElse(3) { "" },
                    gpsLat = 0.0,
                    gpsLng = 0.0,
                    isAdmin = isAdmin
                )
                if (res.isSuccess) added++ else skipped++
            }
            _feedbackMessage.value = "Doctor import complete: $added added, $skipped skipped/duplicates"
            onComplete(added, skipped)
        }
    }

    fun logDoctorVisitWithGps(
        doctor: Doctor,
        visitDate: String,
        checkInTime: String,
        route: String,
        remarks: String,
        productsDetailed: String,
        gpsLat: Double,
        gpsLng: Double,
        gpsAccuracyMeters: Double,
        distanceFromDoctorMeters: Double,
        verificationStatus: String,
        exceptionReason: String,
        onComplete: () -> Unit = {}
    ) {
        launchSubmission("Saving doctor visit...") {
            repository.logDoctorVisitWithGps(
                doctor = doctor,
                visitDate = visitDate,
                checkInTime = checkInTime,
                route = route,
                remarks = remarks,
                productsDetailed = productsDetailed,
                gpsLat = gpsLat,
                gpsLng = gpsLng,
                gpsAccuracyMeters = gpsAccuracyMeters,
                distanceFromDoctorMeters = distanceFromDoctorMeters,
                verificationStatus = verificationStatus,
                exceptionReason = exceptionReason
            ).onSuccess {
                _feedbackMessage.value = when (verificationStatus) {
                    "VERIFIED_GPS" -> "GPS-verified visit saved for ${doctor.doctorName}"
                    "EXCEPTION_PENDING" -> "Visit exception submitted for ASM approval"
                    else -> "Visit saved for ${doctor.doctorName}"
                }
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to save visit"
            }
        }
    }

    fun decideVisitException(visitId: String, doctorId: String, visitDate: String, approve: Boolean) {
        if (!requireAsmAdminForInventory {}) return
        launchSubmission(if (approve) "Approving visit exception..." else "Rejecting exception...") {
            repository.decideVisitException(visitId, doctorId, visitDate, approve).onSuccess {
                _feedbackMessage.value = if (approve) "Visit exception approved" else "Visit exception rejected"
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to update visit exception"
            }
        }
    }

    fun saveTourProgramme(
        existingId: String?,
        requestedMr: MrStaff,
        monthKey: String,
        hq: String,
        title: String,
        entries: List<TourProgrammeEntry>,
        pdfFileName: String,
        pdfLocalPath: String,
        pdfHash: String,
        remarks: String,
        onComplete: () -> Unit = {}
    ) {
        val effMr = resolveEffectiveMr(requestedMr)
        val isAdmin = isCurrentUserAsmAdmin()
        launchSubmission("Saving tour programme...") {
            repository.saveTourProgramme(
                existingId = existingId,
                mrStaff = effMr,
                monthKey = monthKey,
                hq = hq,
                title = title,
                entries = entries,
                pdfFileName = pdfFileName,
                pdfLocalPath = pdfLocalPath,
                pdfHash = pdfHash,
                remarks = remarks,
                isAdmin = isAdmin
            ).onSuccess {
                _feedbackMessage.value = if (isAdmin) "Tour programme saved & approved" else "Tour programme submitted for ASM approval"
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to save tour programme"
            }
        }
    }

    fun approveOrRejectTourProgramme(programmeId: String, approve: Boolean, reason: String = "") {
        if (!requireAsmAdminForInventory {}) return
        val approver = currentReadyProfile()?.name.orEmpty().ifBlank { "ASM Admin" }
        launchSubmission(if (approve) "Approving tour programme..." else "Rejecting tour programme...") {
            repository.approveOrRejectTourProgramme(programmeId, approve, approver, reason).onSuccess {
                _feedbackMessage.value = if (approve) "Tour programme approved" else "Tour programme rejected"
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to update tour programme"
            }
        }
    }

    fun saveAppSettings(
        geofenceRadiusMeters: Double,
        doctorReminderDays: Long,
        nonMovingThresholdDays: Long
    ) {
        if (!requireAsmAdminForInventory {}) return
        val actor = currentReadyProfile()?.name.orEmpty().ifBlank { "ASM Admin" }
        launchSubmission("Saving settings...") {
            repository.saveAppSettings(geofenceRadiusMeters, doctorReminderDays, nonMovingThresholdDays, actor).onSuccess {
                _feedbackMessage.value = "Settings saved"
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to save settings"
            }
        }
    }

    companion object {
        private const val TAG = "SalesVM"
        private const val STOP_TIMEOUT_MILLIS = 5000L
        const val DEFAULT_DAYANAND_TARGET = 300_000.0
        const val DEFAULT_SURESH_TARGET = 380_000.0
        const val DEFAULT_POB_TARGET = 150_000.0

        fun currentMonthIso(): String =
            SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

        fun todayIso(): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }
}
