package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AddChart
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PostAdd
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ASM_ADMIN_EMAIL
import com.example.data.model.DailyReport
import com.example.data.model.InventorySummaryMetrics
import com.example.data.model.InventoryTab
import com.example.data.model.MrAccountConfig
import com.example.data.model.MrFilterOption
import com.example.data.model.MrStaff
import com.example.data.model.ScannerSection
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.components.DailySecondarySalesChart
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.SavingButtonContent
import com.example.ui.components.TargetVsAchievementBarChart
import com.example.ui.components.formatCompactInr
import com.example.ui.components.formatInr
import com.example.ui.components.rememberDebouncedClick
import com.example.ui.components.rememberTapDebouncer
import com.example.BuildConfig
import com.example.ui.theme.VaidyaInfoBlue
import com.example.ui.theme.VaidyaWarningAmber
import com.example.util.AppReleaseManager
import com.example.util.ReleaseVersionInfo
import com.example.viewmodel.DashboardMetrics
import com.example.viewmodel.MrPerformanceSummary
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
fun DashboardScreen(
    userProfile: UserProfile,
    metrics: DashboardMetrics,
    users: List<UserProfile>,
    mrAccounts: List<MrAccountConfig>,
    selectedMonth: String,
    selectedMrFilter: MrFilterOption,
    recentReports: List<DailyReport>,
    isSubmitting: Boolean,
    isGeneratingPdf: Boolean,
    onChangeMonth: (String) -> Unit,
    onSelectMrFilter: (MrFilterOption) -> Unit,
    onOpenNewReport: () -> Unit,
    onOpenNewPob: () -> Unit,
    onOpenDoctorCrm: () -> Unit,
    onDownloadPdf: () -> Unit,
    onSaveTarget: (MrStaff, String, Double, Double, String, () -> Unit, () -> Unit) -> Unit,
    onSaveTeamSettings: (
        monthKey: String,
        dayanandEmail: String,
        dayanandSecTarget: Double,
        dayanandPobTarget: Double,
        sureshEmail: String,
        sureshSecTarget: Double,
        sureshPobTarget: Double,
        submissionKey: String,
        onError: () -> Unit,
        onComplete: () -> Unit
    ) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenScanner: () -> Unit = {},
    onOpenScannerSection: (ScannerSection) -> Unit = { onOpenScanner() },
    inventoryMetrics: InventorySummaryMetrics = InventorySummaryMetrics(),
    onOpenInventory: (InventoryTab) -> Unit = {},
    totalStockistsCount: Int = 0,
    movingProductsCount: Int = 0,
    nonMovingProductsCount: Int = 0,
    overdueRemindersCount: Int = 0,
    onOpenStockists: () -> Unit = {},
    onOpenStockistStock: () -> Unit = {},
    onOpenPrimaryOrders: () -> Unit = {},
    onOpenProductAnalysis: () -> Unit = {},
    onOpenTourProgramme: () -> Unit = {},
    onOpenReportsCenter: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenMrWiseStockistHub: () -> Unit = {},
    mrStockistRollups: List<MrStockistRollup> = emptyList(),
    pendingDoctorsCount: Int = 0,
    pendingTourCount: Int = 0,
    onOpenMrWiseStockistHubTab: (Int) -> Unit = { onOpenMrWiseStockistHub() },
    latestAvailableRelease: ReleaseVersionInfo? = null,
    onOpenDownloadLatestApp: () -> Unit = {}
) {
    val isAdmin = UserRole.fromString(userProfile.role) == UserRole.ASM
    var targetDialogMr by remember { mutableStateOf<MrStaff?>(null) }
    var showTeamSettingsDialog by remember { mutableStateOf(false) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    val actionDebouncer = rememberTapDebouncer(debounceMillis = 450L)

    val activeMrForHeader = when {
        !isAdmin -> MrStaff.fromId(userProfile.mrId)
        selectedMrFilter.mrStaff != null -> selectedMrFilter.mrStaff
        else -> null
    }

    val scopedReportsForAnalytics = remember(recentReports, selectedMrFilter, isAdmin, userProfile.mrId) {
        recentReports.filter { report ->
            if (!isAdmin) report.mrId == userProfile.mrId
            else selectedMrFilter.mrStaff == null || report.mrId == selectedMrFilter.mrStaff.id
        }
    }

    val filteredReports = remember(scopedReportsForAnalytics, selectedMonth) {
        scopedReportsForAnalytics
            .filter { it.monthKey == selectedMonth }
            .sortedByDescending { it.reportDate }
            .take(5)
    }

    val updateAvailableRelease = remember(latestAvailableRelease) {
        latestAvailableRelease?.takeIf {
            it.buildNumber > BuildConfig.VERSION_CODE &&
                AppReleaseManager.isVerifiedHttpsDownloadUrl(it.downloadUrl)
        }
    }

    // HiDoctor-inspired SFA launcher. Keep Daily Reporting implementation untouched.
    SfaHomeScreen(
        userProfile = userProfile,
        pendingCount = pendingDoctorsCount + pendingTourCount + overdueRemindersCount,
        onOpenDailyEntry = onOpenNewReport,
        onOpenDoctors = onOpenDoctorCrm,
        onOpenPob = onOpenNewPob,
        onOpenTour = onOpenTourProgramme,
        onOpenReports = onOpenReportsCenter,
        onOpenScanner = onOpenScanner,
        onOpenInventory = { onOpenInventory(InventoryTab.MAIN_STOCK) },
        onOpenStockists = onOpenMrWiseStockistHub,
        onOpenProducts = onOpenProductAnalysis,
        onOpenSettings = onOpenSettings,
        onDownloadPdf = onDownloadPdf,
        onSignOut = onSignOut,
        onOpenMore = onOpenReportsCenter,
        modifier = modifier
    )
    return

    val primaryColor = MaterialTheme.colorScheme.primary
    val pendingTasks = remember(
        pendingDoctorsCount,
        pendingTourCount,
        overdueRemindersCount,
        metrics.pendingSecondaryTarget,
        updateAvailableRelease,
        isAdmin,
        primaryColor
    ) {
        buildList {
            if (updateAvailableRelease != null) {
                add(
                    DashboardPendingTask(
                        id = "app_update_available",
                        title = "Update Available: v${updateAvailableRelease.versionName}",
                        subtitle = "Current v${BuildConfig.VERSION_NAME} → Latest Build ${updateAvailableRelease.buildNumber}",
                        icon = Icons.Filled.SystemUpdate,
                        accent = primaryColor,
                        onClick = onOpenDownloadLatestApp
                    )
                )
            }
            if (pendingDoctorsCount > 0) {
                add(
                    DashboardPendingTask(
                        id = "pending_doctors",
                        title = if (isAdmin) "$pendingDoctorsCount Doctor Approval(s)" else "$pendingDoctorsCount Doctor(s) Awaiting Approval",
                        subtitle = "Review pending Doctor CRM entries",
                        icon = Icons.Filled.LocalHospital,
                        accent = VaidyaInfoBlue,
                        onClick = onOpenDoctorCrm
                    )
                )
            }
            if (pendingTourCount > 0) {
                add(
                    DashboardPendingTask(
                        id = "pending_tours",
                        title = if (isAdmin) "$pendingTourCount Tour Plan Approval(s)" else "$pendingTourCount Tour Plan(s) Pending",
                        subtitle = "Check submitted monthly tour programmes",
                        icon = Icons.Filled.CalendarMonth,
                        accent = VaidyaWarningAmber,
                        onClick = onOpenTourProgramme
                    )
                )
            }
            if (overdueRemindersCount > 0) {
                add(
                    DashboardPendingTask(
                        id = "overdue_visits",
                        title = "$overdueRemindersCount Overdue Doctor Visit(s)",
                        subtitle = "Schedule follow-up calls in Doctor CRM",
                        icon = Icons.Filled.MedicalServices,
                        accent = primaryColor,
                        onClick = onOpenDoctorCrm
                    )
                )
            }
            if (metrics.pendingSecondaryTarget > 0.0) {
                add(
                    DashboardPendingTask(
                        id = "remaining_target",
                        title = "Pending Target: ${formatInr(metrics.pendingSecondaryTarget)}",
                        subtitle = "Log daily sales & POB to close the month strong",
                        icon = Icons.Filled.Schedule,
                        accent = VaidyaWarningAmber,
                        onClick = onOpenNewReport
                    )
                )
            }
        }
    }

    val chartItems = remember(metrics, isAdmin, userProfile.mrId, selectedMrFilter) {
        when {
            !isAdmin -> {
                val mr = MrStaff.fromId(userProfile.mrId)
                listOf(if (mr == MrStaff.DAYANAND) metrics.dayanandSummary else metrics.sureshSummary)
            }
            selectedMrFilter == MrFilterOption.DAYANAND -> listOf(metrics.dayanandSummary)
            selectedMrFilter == MrFilterOption.SURESH -> listOf(metrics.sureshSummary)
            else -> listOf(metrics.dayanandSummary, metrics.sureshSummary)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Vaidyaratnam Red & White Brand Header
            item {
                VaidyaratnamTopHeader(
                    userName = if (isAdmin && activeMrForHeader != null) {
                        activeMrForHeader.displayName
                    } else {
                        userProfile.name
                    },
                    roleLabel = if (isAdmin) {
                        if (activeMrForHeader != null) "ASM Admin • Viewing MR" else "ASM Admin Portal"
                    } else {
                        "Medical Representative Portal"
                    },
                    territoryLabel = activeMrForHeader?.territory
                        ?: "Vaidyaratnam Oushadhasala Pvt. Ltd. • Combined Division",
                    selectedMonth = selectedMonth,
                    isAdmin = isAdmin,
                    isGeneratingPdf = isGeneratingPdf,
                    isSubmitting = isSubmitting,
                    notificationCount = pendingTasks.size,
                    onChangeMonth = onChangeMonth,
                    onOpenNotifications = { showNotificationsDialog = true },
                    onOpenSettings = rememberDebouncedClick(debouncer = actionDebouncer, onClick = onOpenSettings),
                    onOpenTeamSettings = rememberDebouncedClick(
                        debouncer = actionDebouncer,
                        enabled = !isSubmitting
                    ) {
                        showTeamSettingsDialog = true
                    },
                    onDownloadPdf = rememberDebouncedClick(
                        debouncer = actionDebouncer,
                        enabled = !isGeneratingPdf,
                        onClick = onDownloadPdf
                    ),
                    onSignOut = rememberDebouncedClick(debouncer = actionDebouncer, onClick = onSignOut)
                )
            }

            // 1b. Real-time Update Available Notification Banner (from Firestore app_releases)
            if (updateAvailableRelease != null) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenDownloadLatestApp)
                            .testTag("dashboard_update_available_banner"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SystemUpdate,
                                contentDescription = "Update Available",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Update Available: v${updateAvailableRelease.versionName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Installed v${BuildConfig.VERSION_NAME} (B${BuildConfig.VERSION_CODE}) • Tap to download latest APK",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Text(
                                text = "Update",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // 2. ASM Reporting View Scope Switcher (Combined vs Dayanand vs Suresh)
            if (isAdmin) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "REPORTING VIEW SCOPE",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MrFilterOption.entries.forEach { option ->
                                FilterChip(
                                    selected = selectedMrFilter == option,
                                    onClick = rememberDebouncedClick(debounceMillis = 300L) {
                                        onSelectMrFilter(option)
                                    },
                                    label = { Text(option.label) },
                                    modifier = Modifier.testTag("mr_filter_${option.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }

            // 3. Sales Summary Quad Cards (Target, Achievement, Pending, %)
            item {
                SalesSummaryQuadGrid(
                    scopeTitle = if (isAdmin) selectedMrFilter.label else userProfile.name,
                    targetAmount = metrics.totalSecondaryTarget,
                    achievedAmount = metrics.totalSecondarySales,
                    pendingAmount = metrics.pendingSecondaryTarget,
                    exceededAmount = metrics.exceededSecondaryTarget,
                    achievementPercent = metrics.secondaryAchievementPercent,
                    isAdmin = isAdmin,
                    onConfigureTargets = rememberDebouncedClick(
                        debouncer = actionDebouncer,
                        enabled = !isSubmitting
                    ) {
                        if (selectedMrFilter.mrStaff != null) {
                            targetDialogMr = selectedMrFilter.mrStaff
                        } else {
                            showTeamSettingsDialog = true
                        }
                    }
                )
            }

            // 4. Icon-Based Quick Access Grid (12 direct modules)
            item {
                val quickTiles = buildStandardQuickTiles(
                    overdueVisitsCount = overdueRemindersCount,
                    nonMovingCount = nonMovingProductsCount,
                    onOpenNewReport = rememberDebouncedClick(debouncer = actionDebouncer, onClick = onOpenNewReport),
                    onOpenDoctorCrm = rememberDebouncedClick(debouncer = actionDebouncer, onClick = onOpenDoctorCrm),
                    onOpenNewPob = rememberDebouncedClick(debouncer = actionDebouncer, onClick = onOpenNewPob),
                    onOpenMrWiseStockistHubTab = { tab ->
                        if (actionDebouncer.tryAcquire()) {
                            onOpenMrWiseStockistHubTab(tab)
                        }
                    },
                    onOpenPrimaryOrders = rememberDebouncedClick(debouncer = actionDebouncer, onClick = onOpenPrimaryOrders),
                    onOpenStockistStock = rememberDebouncedClick(debouncer = actionDebouncer, onClick = onOpenStockistStock),
                    onOpenTourProgramme = rememberDebouncedClick(debouncer = actionDebouncer, onClick = onOpenTourProgramme),
                    onOpenReportsCenter = rememberDebouncedClick(debouncer = actionDebouncer, onClick = onOpenReportsCenter),
                    onOpenProductAnalysis = rememberDebouncedClick(debouncer = actionDebouncer, onClick = onOpenProductAnalysis)
                )
                QuickAccessModuleGrid(tiles = quickTiles)
            }

            // 5. MR-Wise Sales Dashboard (ASM Admin sees Dayanand & Suresh; MR sees only own summary)
            if (isAdmin) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "MR Wise Sales Dashboard",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "Tap an MR card to isolate • Configure emails & targets",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = rememberDebouncedClick(
                                    debouncer = actionDebouncer,
                                    enabled = !isSubmitting
                                ) {
                                    showTeamSettingsDialog = true
                                },
                                enabled = !isSubmitting,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("team_settings_button")
                            ) {
                                Icon(Icons.Filled.ManageAccounts, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Targets")
                            }
                        }

                        MrSummaryCard(
                            summary = metrics.dayanandSummary,
                            boundEmail = mrAccounts.firstOrNull { it.mrId == MrStaff.DAYANAND.id }?.assignedEmail.orEmpty(),
                            isSelected = selectedMrFilter == MrFilterOption.DAYANAND,
                            isSubmitting = isSubmitting,
                            onSelect = rememberDebouncedClick(debounceMillis = 300L) {
                                onSelectMrFilter(MrFilterOption.DAYANAND)
                            },
                            onEditTarget = rememberDebouncedClick(
                                debouncer = actionDebouncer,
                                enabled = !isSubmitting
                            ) {
                                targetDialogMr = MrStaff.DAYANAND
                            }
                        )

                        MrSummaryCard(
                            summary = metrics.sureshSummary,
                            boundEmail = mrAccounts.firstOrNull { it.mrId == MrStaff.SURESH.id }?.assignedEmail.orEmpty(),
                            isSelected = selectedMrFilter == MrFilterOption.SURESH,
                            isSubmitting = isSubmitting,
                            onSelect = rememberDebouncedClick(debounceMillis = 300L) {
                                onSelectMrFilter(MrFilterOption.SURESH)
                            },
                            onEditTarget = rememberDebouncedClick(
                                debouncer = actionDebouncer,
                                enabled = !isSubmitting
                            ) {
                                targetDialogMr = MrStaff.SURESH
                            }
                        )
                    }
                }
            }

            // 6. Dedicated MR Wise Stockist Management Card (preserves existing card & test tags)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_mr_stockist_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = CircleShape,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Storefront,
                                        contentDescription = "MR Wise Stockist Management",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "MR Wise Stockist Management",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = if (isAdmin) {
                                        "Stockists, stock, purchase PDF bills, statements & closing"
                                    } else {
                                        "Manage your stockists, purchases, statements & closing"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        val shownRollups = if (isAdmin) mrStockistRollups else mrStockistRollups.filter { it.mrStaff.id == userProfile.mrId }
                        if (shownRollups.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                shownRollups.forEach { rollup ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Text(
                                                text = rollup.mrStaff.displayName.substringBefore(" "),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${rollup.stockistCount} stockist(s) • ${rollup.purchaseOrderCount} buy • ${rollup.statementCount} stmt",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = "Closing: ${formatInr(rollup.closingValue)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onOpenMrWiseStockistHubTab(0) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("dashboard_open_mr_stockist_hub_button")
                            ) {
                                Icon(Icons.Filled.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Open Hub")
                            }
                            OutlinedButton(
                                onClick = { onOpenMrWiseStockistHubTab(2) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("dashboard_quick_upload_pdf_button")
                            ) {
                                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Upload PDF")
                            }
                        }
                    }
                }
            }

            // 7. Today / Weekly / Monthly Sales Analytics Charts
            item {
                PeriodSalesAnalyticsCard(
                    reports = scopedReportsForAnalytics,
                    dailyMonthlySeries = metrics.dailySalesSeries,
                    chartItems = chartItems,
                    totalMonthlyTarget = metrics.totalSecondaryTarget
                )
            }

            // 8. Centralized Main Stock & Inventory Alerts (preserves dashboard_inventory_card)
            item {
                DashboardInventoryCard(
                    isAdmin = isAdmin,
                    metrics = inventoryMetrics,
                    onOpenInventory = { tab ->
                        if (actionDebouncer.tryAcquire()) {
                            onOpenInventory(tab)
                        }
                    }
                )
            }

            // 9. ASM Admin Smart Document Scanner Section
            if (isAdmin) {
                item {
                    AsmSmartScannerSection(
                        onOpenPriceListScanner = rememberDebouncedClick(debouncer = actionDebouncer) {
                            onOpenScannerSection(ScannerSection.PRICE_LIST)
                        },
                        onOpenStockStatementScanner = rememberDebouncedClick(debouncer = actionDebouncer) {
                            onOpenScannerSection(ScannerSection.STOCK_STATEMENT)
                        },
                        onOpenOrderImageScanner = rememberDebouncedClick(debouncer = actionDebouncer) {
                            onOpenScannerSection(ScannerSection.ORDER_IMAGE)
                        }
                    )
                }
            }

            // 10. Pending Tasks & Action Center
            item {
                PendingTasksSectionCard(tasks = pendingTasks)
            }

            // 11. Recent Activity (Latest Daily Reports)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recent Activity",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    TextButton(
                        onClick = rememberDebouncedClick(debouncer = actionDebouncer, onClick = onOpenNewReport),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("+ New Report")
                    }
                }
            }

            if (filteredReports.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.AddChart,
                        title = "No Recent Activity Yet",
                        description = "Tap 'Daily Reporting' above to submit today's route, calls, POB, and secondary sales."
                    )
                }
            } else {
                items(filteredReports, key = { it.id }) { report ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenNewReport),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = report.route,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Text(
                                        text = report.reportDate,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${report.mrName} • Dr Calls: ${report.doctorCalls} • Retail: ${report.retailCalls}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Sec. Sales: ${formatInr(report.secondarySales)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "POB Net: ${formatInr(report.pobAmount)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNotificationsDialog) {
        NotificationsDialog(
            tasks = pendingTasks,
            onDismiss = { showNotificationsDialog = false }
        )
    }

    targetDialogMr?.let { mr ->
        val summary = if (mr == MrStaff.DAYANAND) metrics.dayanandSummary else metrics.sureshSummary
        EditTargetDialog(
            mrStaff = mr,
            monthKey = selectedMonth,
            currentSecTarget = summary.secondaryTarget,
            currentPobTarget = summary.pobTarget,
            isSubmitting = isSubmitting,
            onDismiss = {
                if (!isSubmitting) targetDialogMr = null
            },
            onSave = { secTarget, pobTarget, submissionKey, onError ->
                onSaveTarget(mr, selectedMonth, secTarget, pobTarget, submissionKey, onError) {
                    targetDialogMr = null
                }
            }
        )
    }

    if (showTeamSettingsDialog && isAdmin) {
        val dayanandAcc = mrAccounts.firstOrNull { it.mrId == MrStaff.DAYANAND.id }
        val sureshAcc = mrAccounts.firstOrNull { it.mrId == MrStaff.SURESH.id }
        val dayanandUser = users.firstOrNull { it.role == "MR" && it.mrId == MrStaff.DAYANAND.id }
        val sureshUser = users.firstOrNull { it.role == "MR" && it.mrId == MrStaff.SURESH.id }
        val asmUser = users.firstOrNull { it.role == "ASM" && it.email.equals(ASM_ADMIN_EMAIL, ignoreCase = true) }
        TeamSettingsDialog(
            monthKey = selectedMonth,
            asmVerifiedEmail = asmUser?.email ?: ASM_ADMIN_EMAIL,
            asmUserUid = asmUser?.userId ?: userProfile.userId,
            dayanandUserEmail = dayanandUser?.email.orEmpty(),
            dayanandClaimedUid = dayanandAcc?.claimedUid?.ifBlank { dayanandUser?.userId.orEmpty() }.orEmpty(),
            initialDayanandEmail = dayanandAcc?.assignedEmail?.ifBlank { dayanandUser?.email.orEmpty() }.orEmpty(),
            initialDayanandTarget = metrics.dayanandSummary.secondaryTarget,
            initialDayanandPob = metrics.dayanandSummary.pobTarget,
            sureshUserEmail = sureshUser?.email.orEmpty(),
            sureshClaimedUid = sureshAcc?.claimedUid?.ifBlank { sureshUser?.userId.orEmpty() }.orEmpty(),
            initialSureshEmail = sureshAcc?.assignedEmail?.ifBlank { sureshUser?.email.orEmpty() }.orEmpty(),
            initialSureshTarget = metrics.sureshSummary.secondaryTarget,
            initialSureshPob = metrics.sureshSummary.pobTarget,
            isSubmitting = isSubmitting,
            onDismiss = {
                if (!isSubmitting) showTeamSettingsDialog = false
            },
            onSave = { dEmail, dSec, dPob, sEmail, sSec, sPob, submissionKey, onError ->
                onSaveTeamSettings(
                    selectedMonth,
                    dEmail,
                    dSec,
                    dPob,
                    sEmail,
                    sSec,
                    sPob,
                    submissionKey,
                    onError
                ) {
                    showTeamSettingsDialog = false
                }
            }
        )
    }
}

@Composable
private fun TargetAchievementCard(
    scopeTitle: String,
    targetAmount: Double,
    achievedAmount: Double,
    pendingAmount: Double,
    exceededAmount: Double,
    achievementPercent: Double,
    isAdmin: Boolean,
    onConfigureTargets: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("target_achievement_summary_card"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MONTHLY TARGET STATUS",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = scopeTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.1f%% Achieved", achievementPercent),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    if (isAdmin) {
                        IconButton(
                            onClick = onConfigureTargets,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.TrackChanges,
                                contentDescription = "Configure Monthly Targets",
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { (achievementPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TargetStatCell(
                    label = "Monthly Target",
                    value = formatInr(targetAmount),
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                TargetStatCell(
                    label = "Achievement",
                    value = formatInr(achievedAmount),
                    valueColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                TargetStatCell(
                    label = if (exceededAmount > 0.0) "Surplus" else "Pending Target",
                    value = if (exceededAmount > 0.0) "+${formatInr(exceededAmount)}" else formatInr(pendingAmount),
                    valueColor = if (pendingAmount > 0.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TargetStatCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(end = 6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
    }
}

@Composable
fun MonthSelectorRow(
    monthKey: String,
    onChangeMonth: (String) -> Unit
) {
    val label = remember(monthKey) {
        try {
            val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
            val date = sdf.parse(monthKey)
            if (date != null) SimpleDateFormat("MMMM yyyy", Locale.US).format(date) else monthKey
        } catch (_: Exception) {
            monthKey
        }
    }

    fun shiftMonth(delta: Int): String {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
            val cal = Calendar.getInstance()
            cal.time = sdf.parse(monthKey) ?: Date()
            cal.add(Calendar.MONTH, delta)
            sdf.format(cal.time)
        } catch (_: Exception) {
            monthKey
        }
    }

    val monthDebouncer = rememberTapDebouncer(debounceMillis = 300L)

    Surface(
        color = Color.White.copy(alpha = 0.16f),
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = rememberDebouncedClick(debouncer = monthDebouncer) {
                    onChangeMonth(shiftMonth(-1))
                },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ChevronLeft,
                    contentDescription = "Previous Month",
                    tint = Color.White
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 10.dp)
            )
            IconButton(
                onClick = rememberDebouncedClick(debouncer = monthDebouncer) {
                    onChangeMonth(shiftMonth(1))
                },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = "Next Month",
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
private fun MrSummaryCard(
    summary: MrPerformanceSummary,
    boundEmail: String,
    isSelected: Boolean,
    isSubmitting: Boolean,
    onSelect: () -> Unit,
    onEditTarget: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 3.dp else 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = summary.mrStaff.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = summary.mrStaff.territory,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (boundEmail.isNotBlank()) "Login: $boundEmail" else "Login: Unassigned (Claims on 1st Sign-In)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (boundEmail.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                    )
                }
                IconButton(
                    onClick = onEditTarget,
                    enabled = !isSubmitting,
                    modifier = Modifier.testTag("edit_target_${summary.mrStaff.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.TrackChanges,
                        contentDescription = "Set Monthly Target",
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TargetStatCell(
                    label = "Target",
                    value = formatInr(summary.secondaryTarget),
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                TargetStatCell(
                    label = "Achieved",
                    value = formatInr(summary.secondarySales),
                    valueColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                TargetStatCell(
                    label = "Pending",
                    value = if (summary.pendingSecondaryTarget > 0) formatInr(summary.pendingSecondaryTarget) else "₹0",
                    valueColor = if (summary.pendingSecondaryTarget > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                TargetStatCell(
                    label = "Ach. %",
                    value = String.format(Locale.US, "%.1f%%", summary.secondaryAchievementPercent),
                    valueColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(0.75f)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { (summary.secondaryAchievementPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(CircleShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "POB Net: ${formatInr(summary.pobTotal)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Dr: ${summary.doctorCalls} | Ret: ${summary.retailCalls} | Docs: ${summary.doctorCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun EditTargetDialog(
    mrStaff: MrStaff,
    monthKey: String,
    currentSecTarget: Double,
    currentPobTarget: Double,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (Double, Double, String, () -> Unit) -> Unit
) {
    val submissionKey = rememberSaveable(mrStaff.id, monthKey) { UUID.randomUUID().toString() }
    var localSubmitting by rememberSaveable(submissionKey) { mutableStateOf(false) }
    val isLocked = isSubmitting || localSubmitting
    val focusManager = LocalFocusManager.current
    var secText by remember { mutableStateOf(currentSecTarget.toInt().toString()) }
    var pobText by remember { mutableStateOf(currentPobTarget.toInt().toString()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isLocked) onDismiss() },
        icon = { Icon(Icons.Filled.Edit, contentDescription = null) },
        title = { Text("Set Target — ${mrStaff.displayName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Month: $monthKey (Default: ${formatInr(mrStaff.defaultMonthlyTarget)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = secText,
                    onValueChange = { secText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Secondary Sales Target (₹)") },
                    enabled = !isLocked,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pobText,
                    onValueChange = { pobText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("POB Net Target (₹)") },
                    enabled = !isLocked,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(
                    onClick = {
                        secText = mrStaff.defaultMonthlyTarget.toInt().toString()
                        pobText = mrStaff.defaultPobTarget.toInt().toString()
                    },
                    enabled = !isLocked
                ) {
                    Text("Reset to Default (${formatInr(mrStaff.defaultMonthlyTarget)})")
                }
                if (!validationError.isNullOrBlank()) {
                    Text(
                        text = validationError!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = rememberDebouncedClick(debounceMillis = 1000L, enabled = !isLocked) {
                    if (localSubmitting) return@rememberDebouncedClick
                    val sec = secText.toDoubleOrNull()
                    val pob = pobText.toDoubleOrNull()
                    if (sec == null || pob == null || sec < 0.0 || pob < 0.0) {
                        validationError = "Please enter valid target amounts."
                        return@rememberDebouncedClick
                    }
                    validationError = null
                    localSubmitting = true
                    focusManager.clearFocus(force = true)
                    onSave(sec, pob, submissionKey) {
                        localSubmitting = false
                    }
                },
                enabled = !isLocked
            ) {
                if (isLocked) {
                    SavingButtonContent(
                        label = "Saving...",
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text("Save Target")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = rememberDebouncedClick(enabled = !isLocked, onClick = onDismiss),
                enabled = !isLocked
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun TeamSettingsDialog(
    monthKey: String,
    asmVerifiedEmail: String,
    asmUserUid: String,
    dayanandUserEmail: String,
    dayanandClaimedUid: String,
    initialDayanandEmail: String,
    initialDayanandTarget: Double,
    initialDayanandPob: Double,
    sureshUserEmail: String,
    sureshClaimedUid: String,
    initialSureshEmail: String,
    initialSureshTarget: Double,
    initialSureshPob: Double,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        dayanandEmail: String,
        dayanandSec: Double,
        dayanandPob: Double,
        sureshEmail: String,
        sureshSec: Double,
        sureshPob: Double,
        submissionKey: String,
        onError: () -> Unit
    ) -> Unit
) {
    val submissionKey = rememberSaveable(monthKey) { UUID.randomUUID().toString() }
    var localSubmitting by rememberSaveable(submissionKey) { mutableStateOf(false) }
    val isLocked = isSubmitting || localSubmitting
    val focusManager = LocalFocusManager.current

    var dEmail by remember { mutableStateOf(initialDayanandEmail) }
    var dSec by remember { mutableStateOf(initialDayanandTarget.toInt().toString()) }
    var dPob by remember { mutableStateOf(initialDayanandPob.toInt().toString()) }

    var sEmail by remember { mutableStateOf(initialSureshEmail) }
    var sSec by remember { mutableStateOf(initialSureshTarget.toInt().toString()) }
    var sPob by remember { mutableStateOf(initialSureshPob.toInt().toString()) }

    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isLocked) onDismiss() },
        icon = { Icon(Icons.Filled.ManageAccounts, contentDescription = null) },
        title = { Text("MR Logins & Monthly Targets") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "VERIFIED ROLE & ACCESS STATUS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "ASM Admin: $asmVerifiedEmail (UID: ${asmUserUid.take(8)}…)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "MR 1 (${MrStaff.DAYANAND.displayName}): " +
                                if (dayanandClaimedUid.isNotBlank()) "Verified (${dayanandUserEmail.ifBlank { initialDayanandEmail }})"
                                else if (initialDayanandEmail.isNotBlank()) "Assigned ($initialDayanandEmail • awaiting 1st login)"
                                else "Awaiting MR email or 1st login",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "MR 2 (${MrStaff.SURESH.displayName}): " +
                                if (sureshClaimedUid.isNotBlank()) "Verified (${sureshUserEmail.ifBlank { initialSureshEmail }})"
                                else if (initialSureshEmail.isNotBlank()) "Assigned ($initialSureshEmail • awaiting 1st login)"
                                else "Awaiting MR email or 1st login",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = "Assign separate Google login emails for each MR and set monthly sales targets for $monthKey.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = "MR 1: ${MrStaff.DAYANAND.displayName}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = dEmail,
                    onValueChange = { dEmail = it },
                    label = { Text("Dayanand Google Email (Optional)") },
                    placeholder = { Text("e.g., dayanand@gmail.com") },
                    enabled = !isLocked,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dayanand_email_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dSec,
                        onValueChange = { dSec = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Sales Target (₹)") },
                        enabled = !isLocked,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dayanand_target_input")
                    )
                    OutlinedTextField(
                        value = dPob,
                        onValueChange = { dPob = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("POB Target (₹)") },
                        enabled = !isLocked,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider()

                Text(
                    text = "MR 2: ${MrStaff.SURESH.displayName}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = sEmail,
                    onValueChange = { sEmail = it },
                    label = { Text("Suresh Google Email (Optional)") },
                    placeholder = { Text("e.g., suresh@gmail.com") },
                    enabled = !isLocked,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("suresh_email_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sSec,
                        onValueChange = { sSec = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Sales Target (₹)") },
                        enabled = !isLocked,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("suresh_target_input")
                    )
                    OutlinedTextField(
                        value = sPob,
                        onValueChange = { sPob = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("POB Target (₹)") },
                        enabled = !isLocked,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                TextButton(
                    onClick = {
                        dSec = MrStaff.DAYANAND.defaultMonthlyTarget.toInt().toString()
                        dPob = MrStaff.DAYANAND.defaultPobTarget.toInt().toString()
                        sSec = MrStaff.SURESH.defaultMonthlyTarget.toInt().toString()
                        sPob = MrStaff.SURESH.defaultPobTarget.toInt().toString()
                    },
                    enabled = !isLocked
                ) {
                    Text("Apply Default Targets (₹3,00,000 & ₹3,80,000)")
                }

                if (!errorText.isNullOrBlank()) {
                    Text(
                        text = errorText!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = rememberDebouncedClick(debounceMillis = 1000L, enabled = !isLocked) {
                    if (localSubmitting) return@rememberDebouncedClick
                    val cleanDEmail = dEmail.trim().lowercase()
                    val cleanSEmail = sEmail.trim().lowercase()
                    val dSecVal = dSec.toDoubleOrNull()
                    val dPobVal = dPob.toDoubleOrNull()
                    val sSecVal = sSec.toDoubleOrNull()
                    val sPobVal = sPob.toDoubleOrNull()

                    if (dSecVal == null || dPobVal == null || sSecVal == null || sPobVal == null ||
                        dSecVal < 0.0 || dPobVal < 0.0 || sSecVal < 0.0 || sPobVal < 0.0
                    ) {
                        errorText = "Enter valid target amounts for both MRs."
                        return@rememberDebouncedClick
                    }
                    if (cleanDEmail == ASM_ADMIN_EMAIL.lowercase() || cleanSEmail == ASM_ADMIN_EMAIL.lowercase()) {
                        errorText = "MR email cannot match ASM Admin email."
                        return@rememberDebouncedClick
                    }
                    if (cleanDEmail.isNotEmpty() && cleanDEmail == cleanSEmail) {
                        errorText = "Dayanand and Suresh must have separate Google emails."
                        return@rememberDebouncedClick
                    }
                    errorText = null
                    localSubmitting = true
                    focusManager.clearFocus(force = true)
                    onSave(
                        cleanDEmail,
                        dSecVal,
                        dPobVal,
                        cleanSEmail,
                        sSecVal,
                        sPobVal,
                        submissionKey
                    ) {
                        localSubmitting = false
                    }
                },
                enabled = !isLocked,
                modifier = Modifier.testTag("save_team_settings_button")
            ) {
                if (isLocked) {
                    SavingButtonContent(
                        label = "Saving...",
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text("Save Settings")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = rememberDebouncedClick(enabled = !isLocked, onClick = onDismiss),
                enabled = !isLocked
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun AsmSmartScannerSection(
    onOpenPriceListScanner: () -> Unit,
    onOpenStockStatementScanner: () -> Unit,
    onOpenOrderImageScanner: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("asm_smart_scanner_section"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(
                        imageVector = Icons.Filled.DocumentScanner,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SMART IMAGE SCANNER",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Camera, Gallery & PDF OCR Extraction",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Button(
                onClick = onOpenPriceListScanner,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("asm_scanner_price_list_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Price List Scanner",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Filled.ChevronRight, contentDescription = null, modifier = Modifier.size(20.dp))
            }

            FilledTonalButton(
                onClick = onOpenStockStatementScanner,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("asm_scanner_stock_statement_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(Icons.Filled.Inventory, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Stock Statement Scanner",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Filled.ChevronRight, contentDescription = null, modifier = Modifier.size(20.dp))
            }

            FilledTonalButton(
                onClick = onOpenOrderImageScanner,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("asm_scanner_order_image_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(Icons.Filled.ShoppingBag, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Order Image Scanner",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Filled.ChevronRight, contentDescription = null, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun DashboardInventoryCard(
    isAdmin: Boolean,
    metrics: InventorySummaryMetrics,
    onOpenInventory: (InventoryTab) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard_inventory_card"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Inventory,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(8.dp).size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "INVENTORY & STOCK MOVEMENT",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isAdmin) "Main Stock, Purchase Bills & Month-End" else "Live Main Stock & POB Ledger",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedButton(
                    onClick = { onOpenInventory(InventoryTab.MAIN_STOCK) },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("open_inventory_button")
                ) {
                    Text("Open Stock")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TargetStatCell(
                    label = "Total Products",
                    value = "${metrics.totalProducts}",
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                TargetStatCell(
                    label = "Available Stock",
                    value = "${metrics.totalAvailableStock} units",
                    valueColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1.2f)
                )
                TargetStatCell(
                    label = "Low-Stock Alerts",
                    value = "${metrics.lowStockCount}",
                    valueColor = if (metrics.lowStockCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "+Bought: ${metrics.totalPurchasedQty}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "-POB: ${metrics.totalPobDeductedQty}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                    val adjSign = if (metrics.totalAdjustedQty >= 0) "+" else ""
                    Text(
                        text = "Adj: $adjSign${metrics.totalAdjustedQty}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (metrics.lowStockItems.isNotEmpty()) {
                val alertSummary = metrics.lowStockItems.joinToString(" • ") {
                    "${it.productCode}: ${it.availableStock}"
                }
                Text(
                    text = "Low Stock: $alertSummary",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (isAdmin && (metrics.pendingPurchaseBillsCount > 0 || metrics.pendingReconciliationsCount > 0)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (metrics.pendingPurchaseBillsCount > 0) {
                        FilledTonalButton(
                            onClick = { onOpenInventory(InventoryTab.PURCHASE_BILLS) },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("${metrics.pendingPurchaseBillsCount} Pending Bills", maxLines = 1)
                        }
                    }
                    if (metrics.pendingReconciliationsCount > 0) {
                        FilledTonalButton(
                            onClick = { onOpenInventory(InventoryTab.RECONCILIATION) },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("${metrics.pendingReconciliationsCount} Month-End", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
