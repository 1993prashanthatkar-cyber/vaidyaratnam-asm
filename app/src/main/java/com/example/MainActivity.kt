package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.material.icons.outlined.Inventory
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOut
import com.example.data.model.InventoryTab
import com.example.data.model.MrStaff
import com.example.data.model.ScannerSection
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.AppReleaseRepository
import com.example.data.repository.SalesRepository
import com.example.ui.components.rememberDebouncedClick
import com.example.ui.components.rememberTapDebouncer
import com.example.ui.screens.AnalyticsAndPdfScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DailyReportsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DoctorCrmScreen
import com.example.ui.screens.DownloadLatestAppScreen
import com.example.ui.screens.MrRoleSelectionScreen
import com.example.ui.screens.MrWiseStockistHubScreen
import com.example.ui.screens.PobOrdersScreen
import com.example.ui.screens.PrimaryOrdersScreen
import com.example.ui.screens.ProductAnalysisScreen
import com.example.ui.screens.ReportsCenterScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StockistStockScreen
import com.example.ui.screens.StockistsScreen
import com.example.ui.screens.TourProgrammeScreen
import com.example.ui.screens.UnauthorizedAccountScreen
import com.example.ui.screens.computeMrStockistRollup
import com.example.ui.screens.inventory.InventoryScreen
import com.example.ui.theme.VaidyaratnamTheme
import com.example.util.PdfExportResult
import com.example.util.PdfReportGenerator
import com.example.viewmodel.ProfileGateState
import com.example.viewmodel.SalesViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

sealed class AppRoute(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    data object Dashboard : AppRoute("dashboard", "Dashboard", Icons.Filled.Dashboard, Icons.Outlined.Dashboard)
    data object Reports : AppRoute("reports", "Daily Entry", Icons.Filled.Assignment, Icons.Outlined.Assignment)
    data object DoctorCrm : AppRoute("doctor_crm", "Doctors", Icons.Filled.LocalHospital, Icons.Outlined.LocalHospital)
    data object PobOrders : AppRoute("pob_orders", "POB", Icons.Filled.ShoppingBag, Icons.Outlined.ShoppingBag)
    data object Analytics : AppRoute("analytics", "Analytics", Icons.Filled.BarChart, Icons.Outlined.BarChart)
    data object Scanner : AppRoute("scanner", "Scanner", Icons.Filled.DocumentScanner, Icons.Outlined.DocumentScanner)
    data object Inventory : AppRoute("inventory", "Inventory", Icons.Filled.Inventory, Icons.Outlined.Inventory)
    data object Stockists : AppRoute("stockists", "Stockists", Icons.Filled.Store, Icons.Filled.Store)
    data object MrWiseStockistHub : AppRoute("mr_wise_stockist_hub", "MR Wise Stockist Management", Icons.Filled.Store, Icons.Filled.Store)
    data object StockistStock : AppRoute("stockist_stock", "Stock Mgmt", Icons.Filled.Warehouse, Icons.Filled.Warehouse)
    data object PrimaryOrders : AppRoute("primary_orders", "Primary Ord", Icons.Filled.LocalShipping, Icons.Filled.LocalShipping)
    data object ProductAnalysis : AppRoute("product_analysis", "Products", Icons.Filled.TrendingUp, Icons.Filled.TrendingUp)
    data object TourProgramme : AppRoute("tour_programme", "Tour Plan", Icons.Filled.CalendarMonth, Icons.Filled.CalendarMonth)
    data object ReportsCenter : AppRoute("reports_center", "Reports", Icons.Filled.Description, Icons.Filled.Description)
    data object DownloadLatestApp : AppRoute("download_latest_app", "Download Latest App", Icons.Filled.SystemUpdate, Icons.Filled.SystemUpdate)
    data object Settings : AppRoute("settings", "Settings", Icons.Filled.Settings, Icons.Filled.Settings)

    companion object {
        val navItems = listOf(Dashboard, Reports, DoctorCrm, PobOrders)
        // Keep the More menu focused on standalone modules.
        // Stockists, stock management and primary purchases are available inside MR Wise Stockist Management.
        val moreItems = listOf(
            MrWiseStockistHub,
            ProductAnalysis,
            TourProgramme,
            ReportsCenter,
            Scanner,
            Inventory,
            Analytics,
            DownloadLatestApp,
            Settings
        )
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.example.data.firebase.configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            VaidyaratnamTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var checkingAutoSignIn by remember { mutableStateOf(Firebase.auth.currentUser == null) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
            if (auth.currentUser != null) {
                checkingAutoSignIn = false
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    currentUser = Firebase.auth.currentUser
                    checkingAutoSignIn = false
                },
                onUnauthenticated = {
                    checkingAutoSignIn = false
                },
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        if (checkingAutoSignIn) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            AuthScreen(
                onAuthSuccess = { currentUser = Firebase.auth.currentUser }
            )
        }
    } else {
        val uid = user.uid
        val email = user.email.orEmpty()
        key(uid) {
            AuthenticatedWorkspace(
                currentUserId = uid,
                currentUserEmail = email,
                onSignOut = {
                    signOut(
                        credentialManager = credentialManager,
                        scope = scope,
                        onSignOutComplete = { currentUser = null }
                    )
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedWorkspace(
    currentUserId: String,
    currentUserEmail: String,
    onSignOut: () -> Unit
) {
    val salesViewModel: SalesViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                SalesViewModel(SalesRepository(db), currentUserId)
            }
        }
    )

    val profileState by salesViewModel.profileState.collectAsStateWithLifecycle()
    val isSubmitting by salesViewModel.isSubmitting.collectAsStateWithLifecycle()
    val feedbackMessage by salesViewModel.feedbackMessage.collectAsStateWithLifecycle()

    when (val state = profileState) {
        is ProfileGateState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Synchronizing Vaidyaratnam workspace...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        is ProfileGateState.NeedsMrSelection -> {
            MrRoleSelectionScreen(
                userEmail = currentUserEmail,
                availableMrs = state.availableMrs,
                mrAccounts = state.mrAccounts,
                isSubmitting = isSubmitting,
                errorMessage = feedbackMessage,
                onSelectMr = { mr -> salesViewModel.selectMrProfile(mr) },
                onSignOut = onSignOut
            )
        }
        is ProfileGateState.Unauthorized -> {
            UnauthorizedAccountScreen(
                userEmail = state.email.ifBlank { currentUserEmail },
                reason = state.reason,
                onRetry = { salesViewModel.loadUserProfile() },
                onSignOut = onSignOut
            )
        }
        is ProfileGateState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Unable to Load Profile",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                    com.example.ui.components.AppCheckDebugRecoveryCard(
                        errorMessage = state.message
                    )
                    Button(onClick = rememberDebouncedClick { salesViewModel.loadUserProfile() }) {
                        Text("Retry")
                    }
                    OutlinedButton(onClick = rememberDebouncedClick(onClick = onSignOut)) {
                        Text("Sign Out")
                    }
                }
            }
        }
        is ProfileGateState.Ready -> {
            MainScaffold(
                userProfile = state.profile,
                viewModel = salesViewModel,
                onSignOut = onSignOut
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScaffold(
    userProfile: UserProfile,
    viewModel: SalesViewModel,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val navDebouncer = rememberTapDebouncer(debounceMillis = 350L)

    val selectedMonth by viewModel.selectedMonth.collectAsStateWithLifecycle()
    val selectedMrFilter by viewModel.selectedMrFilter.collectAsStateWithLifecycle()
    val metrics by viewModel.dashboardMetrics.collectAsStateWithLifecycle()
    val usersState by viewModel.usersState.collectAsStateWithLifecycle()
    val mrAccountsState by viewModel.mrAccountsState.collectAsStateWithLifecycle()
    val reportsState by viewModel.dailyReportsState.collectAsStateWithLifecycle()
    val doctorsState by viewModel.doctorsState.collectAsStateWithLifecycle()
    val visitsState by viewModel.doctorVisitsState.collectAsStateWithLifecycle()
    val pobState by viewModel.pobOrdersState.collectAsStateWithLifecycle()
    val scannedPriceListsState by viewModel.scannedPriceListsState.collectAsStateWithLifecycle()
    val scannedStockStatementsState by viewModel.scannedStockStatementsState.collectAsStateWithLifecycle()
    val scannedOrderDocsState by viewModel.scannedOrderDocumentsState.collectAsStateWithLifecycle()
    val mainStockState by viewModel.mainStockState.collectAsStateWithLifecycle()
    val stockLedgerState by viewModel.stockLedgerState.collectAsStateWithLifecycle()
    val purchaseBillsState by viewModel.purchaseBillsState.collectAsStateWithLifecycle()
    val stockReconciliationsState by viewModel.stockReconciliationsState.collectAsStateWithLifecycle()
    val inventoryMetrics by viewModel.inventoryMetrics.collectAsStateWithLifecycle()
    val stockistsState by viewModel.stockistsState.collectAsStateWithLifecycle()
    val effectiveProductVariants by viewModel.effectiveProductVariants.collectAsStateWithLifecycle()
    val stockistStocksState by viewModel.stockistStocksState.collectAsStateWithLifecycle()
    val primaryOrdersState by viewModel.primaryOrdersState.collectAsStateWithLifecycle()
    val tourProgrammesState by viewModel.tourProgrammesState.collectAsStateWithLifecycle()
    val appSettingsState by viewModel.appSettingsState.collectAsStateWithLifecycle()
    val productMovementAnalysis by viewModel.productMovementAnalysis.collectAsStateWithLifecycle()
    val doctorVisitReminders by viewModel.doctorVisitReminders.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

    val isAsmAdmin = UserRole.fromString(userProfile.role) == UserRole.ASM
    val assignedMr = remember(userProfile.mrId) { MrStaff.fromId(userProfile.mrId) }
    val appReleaseRepository = remember(context) { AppReleaseRepository(context.applicationContext) }
    val firestoreReleases by appReleaseRepository.observeReleases().collectAsStateWithLifecycle(initialValue = emptyList())
    val latestAvailableRelease = remember(firestoreReleases) {
        AppReleaseRepository.toReleaseVersionInfo(firestoreReleases)
    }
    val allStockists = (stockistsState as? UiState.Success)?.data.orEmpty()
    val allStockistStocks = (stockistStocksState as? UiState.Success)?.data.orEmpty()
    val allPrimaryOrders = (primaryOrdersState as? UiState.Success)?.data.orEmpty()
    val allTourProgrammes = (tourProgrammesState as? UiState.Success)?.data.orEmpty()
    val allDoctors = (doctorsState as? UiState.Success)?.data.orEmpty()
    val allVisits = (visitsState as? UiState.Success)?.data.orEmpty()
    val allReports = (reportsState as? UiState.Success)?.data.orEmpty()
    val allPobOrders = (pobState as? UiState.Success)?.data.orEmpty()
    val allStockStatements = (scannedStockStatementsState as? UiState.Success)?.data.orEmpty()
    val mrStockistRollups = remember(allStockists, allStockistStocks, allPrimaryOrders, allStockStatements, selectedMonth) {
        MrStaff.entries.map { mr ->
            computeMrStockistRollup(mr, selectedMonth, allStockists, allStockistStocks, allPrimaryOrders, allStockStatements)
        }
    }

    var openReportEditorSignal by remember { mutableIntStateOf(0) }
    var openPobEditorSignal by remember { mutableIntStateOf(0) }
    var initialScannerSection by remember { mutableStateOf(ScannerSection.PRICE_LIST) }
    var initialInventoryTab by remember { mutableStateOf(InventoryTab.MAIN_STOCK) }
    var preselectedStockistId by remember { mutableStateOf<String?>(null) }
    var hubInitialTab by remember { mutableIntStateOf(0) }
    val pendingDoctorsCount = remember(allDoctors, isAsmAdmin, assignedMr) {
        allDoctors.count {
            it.approvalStatus.equals("PENDING_APPROVAL", ignoreCase = true) &&
                (isAsmAdmin || it.mrId == assignedMr.id)
        }
    }
    val pendingTourCount = remember(allTourProgrammes, isAsmAdmin, assignedMr) {
        allTourProgrammes.count {
            it.approvalStatus.equals("PENDING_APPROVAL", ignoreCase = true) &&
                (isAsmAdmin || it.mrId == assignedMr.id)
        }
    }
    var showMoreSheet by remember { mutableStateOf(false) }
    var lastPdfExport by remember { mutableStateOf<PdfExportResult?>(null) }
    var isGeneratingPdf by remember { mutableStateOf(false) }
    val pdfLock = remember { AtomicBoolean(false) }

    LaunchedEffect(feedbackMessage) {
        feedbackMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    fun navigateToTab(route: String) {
        if (currentDestination?.route == route) return
        if (!navDebouncer.tryAcquire()) return
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun triggerPdfDownload() {
        if (!pdfLock.compareAndSet(false, true)) return
        isGeneratingPdf = true
        val isAdmin = UserRole.fromString(userProfile.role) == UserRole.ASM
        val allReports = (reportsState as? UiState.Success)?.data.orEmpty()
            .filter { it.monthKey == selectedMonth }
            .filter { !isAdmin || selectedMrFilter.mrStaff == null || it.mrId == selectedMrFilter.mrStaff?.id }
        val allOrders = (pobState as? UiState.Success)?.data.orEmpty()
            .filter { it.monthKey == selectedMonth }
            .filter { !isAdmin || selectedMrFilter.mrStaff == null || it.mrId == selectedMrFilter.mrStaff?.id }
        val allVisits = (visitsState as? UiState.Success)?.data.orEmpty()
            .filter { it.visitDate.startsWith(selectedMonth) }
            .filter { !isAdmin || selectedMrFilter.mrStaff == null || it.mrId == selectedMrFilter.mrStaff?.id }

        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    PdfReportGenerator.generateAndSaveReport(
                        context = context,
                        scopeFilter = selectedMrFilter,
                        generatedByName = userProfile.name,
                        metrics = metrics,
                        reports = allReports,
                        pobOrders = allOrders,
                        visits = allVisits
                    )
                }
                result.onSuccess { pdfRes ->
                    lastPdfExport = pdfRes
                    viewModel.notifyMessage(pdfRes.savedLocationLabel)
                    if (currentDestination?.route != AppRoute.Analytics.route) {
                        navController.navigate(AppRoute.Analytics.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }.onFailure { err ->
                    viewModel.notifyMessage(err.localizedMessage ?: "PDF export failed")
                }
            } finally {
                isGeneratingPdf = false
                pdfLock.set(false)
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 700.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                // The SFA launcher is a full-screen home page, matching the HiDoctor layout.
                // Keep the standard navigation bar only on the other app sections.
                if (!useNavRail && currentDestination?.route != AppRoute.Dashboard.route) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        AppRoute.navItems.filterNotNull().forEach { item ->
                            val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${item.route}")
                            )
                        }
                        NavigationBarItem(
                            selected = showMoreSheet || AppRoute.moreItems.filterNotNull().any { it.route == currentDestination?.route },
                            onClick = { showMoreSheet = true },
                            icon = { Icon(Icons.Filled.Menu, contentDescription = "More Sections") },
                            label = { Text("More", maxLines = 1) },
                            modifier = Modifier.testTag("nav_more")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (useNavRail && currentDestination?.route != AppRoute.Dashboard.route) {
                        NavigationRail(
                            modifier = Modifier
                                .fillMaxHeight()
                                .windowInsetsPadding(WindowInsets.navigationBars),
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            AppRoute.navItems.filterNotNull().forEach { item ->
                                val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTab(item.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = { Text(item.label) },
                                    modifier = Modifier.testTag("rail_${item.route}")
                                )
                            }
                            NavigationRailItem(
                                selected = showMoreSheet || AppRoute.moreItems.any { it.route == currentDestination?.route },
                                onClick = { showMoreSheet = true },
                                icon = { Icon(Icons.Filled.Menu, contentDescription = "More Sections") },
                                label = { Text("More") },
                                modifier = Modifier.testTag("rail_more")
                            )
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = AppRoute.Dashboard.route,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable(AppRoute.Dashboard.route) {
                            DashboardScreen(
                                userProfile = userProfile,
                                metrics = metrics,
                                users = (usersState as? UiState.Success)?.data.orEmpty(),
                                mrAccounts = (mrAccountsState as? UiState.Success)?.data.orEmpty(),
                                selectedMonth = selectedMonth,
                                selectedMrFilter = selectedMrFilter,
                                recentReports = (reportsState as? UiState.Success)?.data.orEmpty(),
                                isSubmitting = isSubmitting,
                                isGeneratingPdf = isGeneratingPdf,
                                onChangeMonth = viewModel::setSelectedMonth,
                                onSelectMrFilter = viewModel::setMrFilter,
                                onOpenNewReport = {
                                    if (navDebouncer.tryAcquire()) {
                                        openReportEditorSignal++
                                        navController.navigate(AppRoute.Reports.route) {
                                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                onOpenNewPob = {
                                    if (navDebouncer.tryAcquire()) {
                                        openPobEditorSignal++
                                        navController.navigate(AppRoute.PobOrders.route) {
                                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                onOpenDoctorCrm = { navigateToTab(AppRoute.DoctorCrm.route) },
                                onDownloadPdf = { triggerPdfDownload() },
                                onSaveTarget = { mr, month, secTarget, pobTarget, submissionKey, onError, onDone ->
                                    viewModel.saveMonthlyTarget(
                                        mrStaff = mr,
                                        monthKey = month,
                                        secondarySalesTarget = secTarget,
                                        pobTarget = pobTarget,
                                        submissionKey = submissionKey,
                                        onError = onError,
                                        onComplete = onDone
                                    )
                                },
                                onSaveTeamSettings = { month, dEmail, dSec, dPob, sEmail, sSec, sPob, submissionKey, onError, onDone ->
                                    viewModel.saveTeamSettings(
                                        monthKey = month,
                                        dayanandEmail = dEmail,
                                        dayanandSecTarget = dSec,
                                        dayanandPobTarget = dPob,
                                        sureshEmail = sEmail,
                                        sureshSecTarget = sSec,
                                        sureshPobTarget = sPob,
                                        submissionKey = submissionKey,
                                        onError = onError,
                                        onComplete = onDone
                                    )
                                },
                                onSignOut = onSignOut,
                                onOpenScanner = {
                                    if (navDebouncer.tryAcquire()) {
                                        initialScannerSection = ScannerSection.PRICE_LIST
                                        navController.navigate(AppRoute.Scanner.route) {
                                            launchSingleTop = true
                                        }
                                    }
                                },
                                onOpenScannerSection = { section ->
                                    if (navDebouncer.tryAcquire()) {
                                        initialScannerSection = section
                                        navController.navigate(AppRoute.Scanner.route) {
                                            launchSingleTop = true
                                        }
                                    }
                                },
                                inventoryMetrics = inventoryMetrics,
                                onOpenInventory = { tab ->
                                    if (navDebouncer.tryAcquire()) {
                                        initialInventoryTab = tab
                                        navController.navigate(AppRoute.Inventory.route) {
                                            launchSingleTop = true
                                        }
                                    }
                                },
                                totalStockistsCount = allStockists.size,
                                movingProductsCount = productMovementAnalysis.count { it.isMoving },
                                nonMovingProductsCount = productMovementAnalysis.count { !it.isMoving },
                                overdueRemindersCount = doctorVisitReminders.size,
                                onOpenStockists = { navigateToTab(AppRoute.Stockists.route) },
                                onOpenStockistStock = { navigateToTab(AppRoute.StockistStock.route) },
                                onOpenPrimaryOrders = { navigateToTab(AppRoute.PrimaryOrders.route) },
                                onOpenProductAnalysis = { navigateToTab(AppRoute.ProductAnalysis.route) },
                                onOpenTourProgramme = { navigateToTab(AppRoute.TourProgramme.route) },
                                onOpenReportsCenter = { navigateToTab(AppRoute.ReportsCenter.route) },
                                onOpenSettings = { navigateToTab(AppRoute.Settings.route) },
                                onOpenMrWiseStockistHub = {
                                    hubInitialTab = 0
                                    navController.navigate(AppRoute.MrWiseStockistHub.route) {
                                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onOpenMrWiseStockistHubTab = { tab ->
                                    hubInitialTab = tab.coerceIn(0, 4)
                                    navController.navigate(AppRoute.MrWiseStockistHub.route) {
                                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                pendingDoctorsCount = pendingDoctorsCount,
                                pendingTourCount = pendingTourCount,
                                mrStockistRollups = mrStockistRollups,
                                latestAvailableRelease = latestAvailableRelease,
                                onOpenDownloadLatestApp = { navigateToTab(AppRoute.DownloadLatestApp.route) }
                            )
                        }

                            composable(AppRoute.Reports.route) {
                                DailyReportsScreen(
                                    userProfile = userProfile,
                                    reportsState = reportsState,
                                    selectedMrFilter = selectedMrFilter,
                                    isSubmitting = isSubmitting,
                                    openEditorSignal = openReportEditorSignal,
                                    onSelectMrFilter = viewModel::setMrFilter,
                                    availableRoutes = (doctorsState as? UiState.Success)?.data.orEmpty()
                                        .filter { doctor -> userProfile.role.equals("ASM", ignoreCase = true) || doctor.mrId == userProfile.mrId }
                                        .filter { it.isApproved }
                                        .map { it.route.ifBlank { it.area } }
                                        .filter { it.isNotBlank() }
                                        .distinct()
                                        .sorted(),
                                    availableDoctors = (doctorsState as? UiState.Success)?.data.orEmpty()
                                        .filter { doctor -> userProfile.role.equals("ASM", ignoreCase = true) || doctor.mrId == userProfile.mrId }
                                        .filter { it.isApproved },
                                    onLogDoctorVisitWithGps = { doc, date, time, route, remarks, products, lat, lng, accuracy, distance, status, reason, done ->
                                        viewModel.logDoctorVisitWithGps(
                                            doctor = doc,
                                            visitDate = date,
                                            checkInTime = time,
                                            route = route,
                                            remarks = remarks,
                                            productsDetailed = products,
                                            gpsLat = lat,
                                            gpsLng = lng,
                                            gpsAccuracyMeters = accuracy,
                                            distanceFromDoctorMeters = distance,
                                            verificationStatus = status,
                                            exceptionReason = reason,
                                            onComplete = done
                                        )
                                    },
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
                                            submissionKey = submissionKey,
                                            status = status,
                                            selectedDoctorIds = selectedDoctorIds,
                                            onError = onError,
                                            onComplete = onDone
                                        )
                                    },
                                    onDeleteReport = { reportId, onError, onDone ->
                                        viewModel.deleteDailyReport(reportId, onError = onError, onComplete = onDone)
                                    },
                                    onReopenReport = { reportId, onError, onDone ->
                                        viewModel.reopenDailyReport(reportId, onError = onError, onComplete = onDone)
                                    },
                                    onConsumeEditorSignal = { openReportEditorSignal = 0 }
                                )
                            }

                            composable(AppRoute.DoctorCrm.route) {
                                DoctorCrmScreen(
                                    userProfile = userProfile,
                                    doctorsState = doctorsState,
                                    visitsState = visitsState,
                                    selectedMrFilter = selectedMrFilter,
                                    isSubmitting = isSubmitting,
                                    onSelectMrFilter = viewModel::setMrFilter,
                                    onSaveDoctor = { id, mr, name, loc, spec, phone, submissionKey, onError, onDone ->
                                        viewModel.saveDoctor(
                                            existingId = id,
                                            mrStaff = mr,
                                            doctorName = name,
                                            location = loc,
                                            specialty = spec,
                                            phone = phone,
                                            submissionKey = submissionKey,
                                            onError = onError,
                                            onComplete = onDone
                                        )
                                    },
                                    onDeleteDoctor = { docId, onError, onDone ->
                                        viewModel.deleteDoctor(docId, onError = onError, onComplete = onDone)
                                    },
                                    onLogDoctorVisit = { doc, date, remarks, products, submissionKey, onError, onDone ->
                                        viewModel.logDoctorVisit(
                                            doctor = doc,
                                            visitDate = date,
                                            remarks = remarks,
                                            productsDetailed = products,
                                            submissionKey = submissionKey,
                                            onError = onError,
                                            onComplete = onDone
                                        )
                                    },
                                    onDeleteDoctorVisit = { visitId, onError, onDone ->
                                        viewModel.deleteDoctorVisit(visitId, onError = onError, onComplete = onDone)
                                    },
                                    reminders = doctorVisitReminders,
                                    geofenceRadiusMeters = appSettingsState.geofenceRadiusMeters,
                                    onSaveDoctorExtended = { existingId, mr, name, clinic, spec, phone, addr, city, area, route, lat, lng, done ->
                                        viewModel.saveDoctorExtended(
                                            existingId = existingId,
                                            requestedMr = mr,
                                            doctorName = name,
                                            clinicName = clinic,
                                            specialty = spec,
                                            phone = phone,
                                            address = addr,
                                            city = city,
                                            area = area,
                                            route = route,
                                            gpsLat = lat,
                                            gpsLng = lng,
                                            onComplete = done
                                        )
                                    },
                                    onApproveOrRejectDoctor = { id, approve, reason ->
                                        viewModel.approveOrRejectDoctor(id, approve, reason)
                                    },
                                    onBulkImportDoctors = { mr, rows ->
                                        viewModel.bulkImportDoctors(mr, rows)
                                    },
                                    onLogDoctorVisitWithGps = { doc, date, time, route, remarks, prods, lat, lng, acc, dist, status, reason, done ->
                                        viewModel.logDoctorVisitWithGps(
                                            doctor = doc,
                                            visitDate = date,
                                            checkInTime = time,
                                            route = route,
                                            remarks = remarks,
                                            productsDetailed = prods,
                                            gpsLat = lat,
                                            gpsLng = lng,
                                            gpsAccuracyMeters = acc,
                                            distanceFromDoctorMeters = dist,
                                            verificationStatus = status,
                                            exceptionReason = reason,
                                            onComplete = done
                                        )
                                    },
                                    onDecideVisitException = { visitId, docId, visitDate, approve ->
                                        viewModel.decideVisitException(visitId, docId, visitDate, approve)
                                    }
                                )
                            }

                            composable(AppRoute.PobOrders.route) {
                                val allPriceLists = (scannedPriceListsState as? UiState.Success)?.data.orEmpty()
                                val filterStaff = selectedMrFilter.mrStaff
                                val latestApprovedPriceList = remember(allPriceLists, filterStaff, userProfile.mrId, userProfile.role) {
                                    val scoped = when {
                                        filterStaff != null -> allPriceLists.filter { it.mrId == filterStaff.id }
                                        userProfile.role.equals("MR", ignoreCase = true) -> allPriceLists.filter { it.mrId == userProfile.mrId }
                                        else -> allPriceLists
                                    }
                                    scoped.firstOrNull { it.isLatest }
                                        ?: scoped.maxByOrNull { it.effectiveDate }
                                        ?: allPriceLists.firstOrNull { it.isLatest }
                                        ?: allPriceLists.maxByOrNull { it.effectiveDate }
                                }
                                PobOrdersScreen(
                                    userProfile = userProfile,
                                    ordersState = pobState,
                                    selectedMrFilter = selectedMrFilter,
                                    isSubmitting = isSubmitting,
                                    openEditorSignal = openPobEditorSignal,
                                    onSelectMrFilter = viewModel::setMrFilter,
                                    onSaveOrder = { id, mr, date, party, items, remarks, submissionKey, onError, onDone ->
                                        viewModel.savePobOrder(
                                            existingId = id,
                                            mrStaff = mr,
                                            orderDate = date,
                                            partyName = party,
                                            items = items,
                                            remarks = remarks,
                                            submissionKey = submissionKey,
                                            onError = onError,
                                            onComplete = onDone
                                        )
                                    },
                                    onDeleteOrder = { orderId, onError, onDone ->
                                        viewModel.deletePobOrder(orderId, onError = onError, onComplete = onDone)
                                    },
                                    onConsumeEditorSignal = { openPobEditorSignal = 0 },
                                    onOpenOrderScanner = {
                                        if (navDebouncer.tryAcquire()) {
                                            initialScannerSection = ScannerSection.ORDER_IMAGE
                                            navController.navigate(AppRoute.Scanner.route) {
                                                launchSingleTop = true
                                            }
                                        }
                                    },
                                    mainStockItems = (mainStockState as? UiState.Success)?.data.orEmpty(),
                                    onCancelOrder = { orderId, reason, onError, onDone ->
                                        viewModel.cancelPobOrder(orderId, reason, onError = onError, onComplete = onDone)
                                    },
                                    latestPriceList = latestApprovedPriceList,
                                    stockists = allStockists,
                                    variants = effectiveProductVariants,
                                    onSaveOrderWithStockist = { existingId, mr, date, party, stId, stName, items, remarks, done ->
                                        viewModel.savePobOrderWithStockist(
                                            existingId = existingId,
                                            requestedMr = mr,
                                            orderDate = date,
                                            partyName = party,
                                            stockistId = stId,
                                            stockistName = stName,
                                            items = items,
                                            remarks = remarks,
                                            onComplete = done
                                        )
                                    }
                                )
                            }

                        composable(AppRoute.Analytics.route) {
                            AnalyticsAndPdfScreen(
                                userProfile = userProfile,
                                metrics = metrics,
                                selectedMonth = selectedMonth,
                                selectedMrFilter = selectedMrFilter,
                                lastPdfExport = lastPdfExport,
                                isGeneratingPdf = isGeneratingPdf,
                                onChangeMonth = viewModel::setSelectedMonth,
                                onSelectMrFilter = viewModel::setMrFilter,
                                onGeneratePdf = { triggerPdfDownload() },
                                onOpenPdf = { pdf -> PdfReportGenerator.openOrSharePdf(context, pdf.shareUri, shareOnly = false) },
                                onSharePdf = { pdf -> PdfReportGenerator.openOrSharePdf(context, pdf.shareUri, shareOnly = true) }
                            )
                        }

                        composable(AppRoute.Scanner.route) {
                            ScannerScreen(
                                userProfile = userProfile,
                                selectedMrFilter = selectedMrFilter,
                                initialSection = initialScannerSection,
                                priceListsState = scannedPriceListsState,
                                stockStatementsState = scannedStockStatementsState,
                                orderDocumentsState = scannedOrderDocsState,
                                isSubmitting = isSubmitting,
                                onSelectMrFilter = viewModel::setMrFilter,
                                onSavePriceList = { mr, effDate, title, fileName, mime, hash, items, remarks, allowDup, key, done ->
                                    viewModel.saveScannedPriceList(
                                        mrStaff = mr,
                                        effectiveDate = effDate,
                                        title = title,
                                        sourceFileName = fileName,
                                        sourceMimeType = mime,
                                        documentHash = hash,
                                        items = items,
                                        remarks = remarks,
                                        allowDuplicate = allowDup,
                                        submissionKey = key,
                                        onComplete = done
                                    )
                                },
                                onDeletePriceList = { id -> viewModel.deleteScannedPriceList(id) },
                                onSaveStockStatement = { mr, stmtDate, stockist, fileName, mime, hash, items, remarks, allowDup, key, done ->
                                    viewModel.saveScannedStockStatement(
                                        mrStaff = mr,
                                        statementDate = stmtDate,
                                        stockistName = stockist,
                                        sourceFileName = fileName,
                                        sourceMimeType = mime,
                                        documentHash = hash,
                                        items = items,
                                        remarks = remarks,
                                        allowDuplicate = allowDup,
                                        submissionKey = key,
                                        onComplete = done
                                    )
                                },
                                onDeleteStockStatement = { id -> viewModel.deleteScannedStockStatement(id) },
                                onSaveOrderWithPob = { mr, ordDate, party, fileName, mime, hash, items, remarks, allowDup, key, done ->
                                    viewModel.saveScannedOrderWithPob(
                                        mrStaff = mr,
                                        orderDate = ordDate,
                                        partyName = party,
                                        sourceFileName = fileName,
                                        sourceMimeType = mime,
                                        documentHash = hash,
                                        items = items,
                                        remarks = remarks,
                                        allowDuplicate = allowDup,
                                        submissionKey = key,
                                        onComplete = { done() }
                                    )
                                },
                                onDeleteOrderDoc = { id -> viewModel.deleteScannedOrderDocument(id) },
                                onBack = { navController.popBackStack() },
                                stockists = allStockists,
                                primaryOrders = allPrimaryOrders,
                                onSavePrimaryOrder = { mr, stockist, ordDate, items, remarks, hash, done ->
                                    viewModel.savePrimaryOrder(
                                        requestedMr = mr,
                                        stockist = stockist,
                                        orderDate = ordDate,
                                        items = items,
                                        remarks = remarks,
                                        sourceDocumentHash = hash,
                                        onComplete = done
                                    )
                                }
                            )
                        }

                        composable(AppRoute.Inventory.route) {
                            val latestPriceList = (scannedPriceListsState as? UiState.Success)?.data
                                ?.let { list -> list.firstOrNull { it.isLatest } ?: list.maxByOrNull { it.effectiveDate } }
                            InventoryScreen(
                                userProfile = userProfile,
                                mainStockState = mainStockState,
                                purchaseBillsState = purchaseBillsState,
                                reconciliationsState = stockReconciliationsState,
                                stockLedgerState = stockLedgerState,
                                inventoryMetrics = inventoryMetrics,
                                latestPriceList = latestPriceList,
                                isSubmitting = isSubmitting,
                                initialTab = initialInventoryTab,
                                onInitializeCatalog = { viewModel.initializeCatalogStock(0L) },
                                onSaveOpeningStock = { code, name, cat, pack, qty, thresh, mrp, ptr, remarks, key, done ->
                                    viewModel.saveOpeningStockItem(
                                        productCode = code,
                                        productName = name,
                                        category = cat,
                                        packSize = pack,
                                        stockQty = qty,
                                        lowStockThreshold = thresh,
                                        unitMrp = mrp,
                                        unitPtr = ptr,
                                        remarks = remarks,
                                        submissionKey = key,
                                        onComplete = done
                                    )
                                },
                                onUploadPurchaseBill = { billDate, supplier, inv, file, mime, hash, items, remarks, allowDup, key, done ->
                                    viewModel.uploadPurchaseBill(
                                        billDate = billDate,
                                        supplierName = supplier,
                                        invoiceNumber = inv,
                                        sourceFileName = file,
                                        sourceMimeType = mime,
                                        documentHash = hash,
                                        items = items,
                                        remarks = remarks,
                                        allowDuplicate = allowDup,
                                        submissionKey = key,
                                        onComplete = done
                                    )
                                },
                                onApprovePurchaseBill = { billId -> viewModel.approvePurchaseBill(billId) },
                                onRejectPurchaseBill = { billId, reason -> viewModel.rejectPurchaseBill(billId, reason) },
                                onUploadReconciliation = { stmtDate, stockist, file, mime, hash, items, remarks, allowDup, key, done ->
                                    viewModel.uploadStockReconciliation(
                                        statementDate = stmtDate,
                                        stockistName = stockist,
                                        sourceFileName = file,
                                        sourceMimeType = mime,
                                        documentHash = hash,
                                        physicalItems = items,
                                        remarks = remarks,
                                        allowDuplicate = allowDup,
                                        submissionKey = key,
                                        onComplete = done
                                    )
                                },
                                onApproveReconciliation = { recId -> viewModel.approveStockReconciliation(recId) },
                                onRejectReconciliation = { recId, reason -> viewModel.rejectStockReconciliation(recId, reason) },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(AppRoute.Stockists.route) {
                            StockistsScreen(
                                isAdmin = isAsmAdmin,
                                assignedMr = assignedMr,
                                stockists = allStockists,
                                onSaveStockist = { id, mr, name, owner, mobile, addr, status, onError, done ->
                                    viewModel.saveStockist(id, mr, name, owner, mobile, addr, status, onError, done)
                                },
                                onOpenStockForStockist = { st ->
                                    preselectedStockistId = st.id
                                    navigateToTab(AppRoute.StockistStock.route)
                                }
                            )
                        }

                        composable(AppRoute.MrWiseStockistHub.route) {
                            val latestPriceList = (scannedPriceListsState as? UiState.Success)?.data
                                ?.let { list -> list.firstOrNull { it.isLatest } ?: list.maxByOrNull { it.effectiveDate } }
                            MrWiseStockistHubScreen(
                                isAdmin = isAsmAdmin,
                                assignedMr = assignedMr,
                                selectedMonth = selectedMonth,
                                stockists = allStockists,
                                stockEntries = allStockistStocks,
                                primaryOrders = allPrimaryOrders,
                                stockStatements = allStockStatements,
                                variants = effectiveProductVariants,
                                onSaveStockist = { id, mr, name, owner, mobile, addr, status, onError, done ->
                                    viewModel.saveStockist(id, mr, name, owner, mobile, addr, status, onError, done)
                                },
                                onOpenStockEntry = { st ->
                                    preselectedStockistId = st.id
                                    navigateToTab(AppRoute.StockistStock.route)
                                },
                                onOpenPrimaryOrders = { navigateToTab(AppRoute.PrimaryOrders.route) },
                                onUploadStatement = {
                                    initialScannerSection = ScannerSection.STOCK_STATEMENT
                                    navController.navigate(AppRoute.Scanner.route) { launchSingleTop = true }
                                },
                                onCarryForward = { st, targetMonth ->
                                    viewModel.carryForwardStockistStock(st, targetMonth)
                                },
                                onBack = { navController.popBackStack() },
                                latestPriceList = latestPriceList,
                                onSavePurchasePdf = { prepared, onError, onComplete ->
                                    viewModel.savePrimaryOrder(
                                        requestedMr = prepared.mrStaff,
                                        stockist = prepared.stockist,
                                        orderDate = prepared.orderDate,
                                        items = prepared.items,
                                        remarks = prepared.remarks,
                                        sourceDocumentHash = prepared.sourceDocumentHash,
                                        billMetadata = prepared.billMetadata,
                                        onError = onError,
                                        onComplete = onComplete
                                    )
                                },
                                initialTab = hubInitialTab
                            )
                        }

                        composable(AppRoute.StockistStock.route) {
                            StockistStockScreen(
                                selectedMonth = selectedMonth,
                                stockists = allStockists,
                                preselectedStockistId = preselectedStockistId,
                                variants = effectiveProductVariants,
                                allStockEntries = allStockistStocks,
                                onUpsertStock = { st, variant, monthKey, oq, ov, pq, pv, sq, sv, lastSale, done ->
                                    viewModel.upsertStockistProductStock(st, variant, monthKey, oq, ov, pq, pv, sq, sv, lastSale, done)
                                },
                                onCarryForward = { st, targetMonth ->
                                    viewModel.carryForwardStockistStock(st, targetMonth)
                                }
                            )
                        }

                        composable(AppRoute.PrimaryOrders.route) {
                            PrimaryOrdersScreen(
                                assignedMr = assignedMr,
                                selectedMonth = selectedMonth,
                                stockists = allStockists,
                                variants = effectiveProductVariants,
                                primaryOrders = allPrimaryOrders,
                                onSavePrimaryOrder = { mr, st, date, items, remarks, done ->
                                    viewModel.savePrimaryOrder(mr, st, date, items, remarks, "", onComplete = done)
                                }
                            )
                        }

                        composable(AppRoute.ProductAnalysis.route) {
                            ProductAnalysisScreen(
                                isAdmin = isAsmAdmin,
                                generatedByName = userProfile.name,
                                monthKey = selectedMonth,
                                nonMovingThresholdDays = appSettingsState.nonMovingThresholdDays,
                                analysisList = productMovementAnalysis,
                                variants = effectiveProductVariants,
                                onSaveVariant = { variant, done ->
                                    viewModel.saveProductPackVariant(variant, done)
                                },
                                onFeedback = { msg -> viewModel.notifyMessage(msg) }
                            )
                        }

                        composable(AppRoute.TourProgramme.route) {
                            TourProgrammeScreen(
                                isAdmin = isAsmAdmin,
                                assignedMr = assignedMr,
                                selectedMonth = selectedMonth,
                                doctors = allDoctors,
                                programmes = allTourProgrammes,
                                onSaveProgramme = { id, mr, month, hq, title, entries, pdfName, pdfPath, pdfHash, remarks, done ->
                                    viewModel.saveTourProgramme(id, mr, month, hq, title, entries, pdfName, pdfPath, pdfHash, remarks, done)
                                },
                                onApproveOrReject = { id, approve, reason ->
                                    viewModel.approveOrRejectTourProgramme(id, approve, reason)
                                },
                                onFeedback = { msg -> viewModel.notifyMessage(msg) }
                            )
                        }

                        composable(AppRoute.ReportsCenter.route) {
                            ReportsCenterScreen(
                                generatedByName = userProfile.name,
                                scopeFilter = selectedMrFilter,
                                monthKey = selectedMonth,
                                dailyReports = allReports,
                                pobOrders = allPobOrders,
                                primaryOrders = allPrimaryOrders,
                                stockistStocks = allStockistStocks,
                                movementAnalysis = productMovementAnalysis,
                                doctorVisits = allVisits,
                                tourProgrammes = allTourProgrammes,
                                onFeedback = { msg -> viewModel.notifyMessage(msg) }
                            )
                        }

                        composable(AppRoute.DownloadLatestApp.route) {
                            DownloadLatestAppScreen(
                                onBack = { navController.popBackStack() },
                                isAdmin = isAsmAdmin,
                                firestoreReleases = firestoreReleases,
                                releaseRepository = appReleaseRepository
                            )
                        }

                        composable(AppRoute.Settings.route) {
                            SettingsScreen(
                                profile = userProfile,
                                isAdmin = isAsmAdmin,
                                settings = appSettingsState,
                                onSaveSettings = { radius, remDays, nonMovDays ->
                                    viewModel.saveAppSettings(radius, remDays, nonMovDays)
                                },
                                onOpenMrAccounts = { navigateToTab(AppRoute.Dashboard.route) },
                                onOpenTargets = { navigateToTab(AppRoute.Dashboard.route) },
                                onSignOut = onSignOut,
                                onOpenDownloadLatestApp = { navigateToTab(AppRoute.DownloadLatestApp.route) },
                                latestAvailableRelease = latestAvailableRelease
                            )
                        }
                    }
                }

                if (showMoreSheet) {
                    val moreSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    ModalBottomSheet(
                        onDismissRequest = { showMoreSheet = false },
                        sheetState = moreSheetState
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(bottom = 28.dp)
                        ) {
                            Text(
                                text = "All Management Sections",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                            )
                            AppRoute.moreItems.filterNotNull().forEach { dest ->
                                val isHub = dest == AppRoute.MrWiseStockistHub
                                ListItem(
                                    headlineContent = { Text(dest.label) },
                                    supportingContent = if (isHub) {
                                        { Text("Stockists • Stock • Purchases • Statements • Closing") }
                                    } else null,
                                    leadingContent = {
                                        Icon(dest.selectedIcon, contentDescription = dest.label, tint = MaterialTheme.colorScheme.primary)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            showMoreSheet = false
                                            if (currentDestination?.route != dest.route) {
                                                navController.navigate(dest.route) {
                                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            }
                                        }
                                        .testTag("more_${dest.route}")
                                )
                            }
                        }
                    }
                }

                if (isSubmitting || isGeneratingPdf) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter),
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
        }
    }
}
