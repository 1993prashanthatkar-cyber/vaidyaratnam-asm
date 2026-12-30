package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.DailyReport
import com.example.data.model.Doctor
import com.example.data.model.MrFilterOption
import com.example.data.model.MrStaff
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SavingButtonContent
import com.example.ui.components.formatInr
import com.example.ui.components.rememberDebouncedClick
import com.example.ui.components.rememberTapDebouncer
import com.example.viewmodel.SalesViewModel
import com.example.util.GpsLocationHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyReportsScreen(
    userProfile: UserProfile,
    reportsState: UiState<List<DailyReport>>,
    selectedMrFilter: MrFilterOption,
    isSubmitting: Boolean,
    openEditorSignal: Int,
    onSelectMrFilter: (MrFilterOption) -> Unit,
    onSaveReport: (
        existingId: String?,
        mrStaff: MrStaff,
        reportDate: String,
        route: String,
        doctorCalls: Long,
        retailCalls: Long,
        pobAmount: Double,
        secondarySales: Double,
        remarks: String,
        selectedDoctorIds: List<String>,
        status: String,
        submissionKey: String,
        onError: () -> Unit,
        onComplete: () -> Unit
    ) -> Unit,
    onDeleteReport: (reportId: String, onError: () -> Unit, onComplete: () -> Unit) -> Unit,
    onReopenReport: ((reportId: String, onError: () -> Unit, onComplete: () -> Unit) -> Unit)? = null,
    availableRoutes: List<String> = emptyList(),
    availableDoctors: List<Doctor> = emptyList(),
    onLogDoctorVisitWithGps: ((Doctor, String, String, String, String, String, Double, Double, Double, Double, String, String, () -> Unit) -> Unit)? = null,
    modifier: Modifier = Modifier,
    onConsumeEditorSignal: () -> Unit = {}
) {
    val isAdmin = UserRole.fromString(userProfile.role) == UserRole.ASM
    var searchQuery by remember { mutableStateOf("") }
    var showFormSheet by rememberSaveable { mutableStateOf(false) }
    var editingReport by remember { mutableStateOf<DailyReport?>(null) }
    var deleteCandidate by remember { mutableStateOf<DailyReport?>(null) }
    var doctorForGpsCheckIn by remember { mutableStateOf<Doctor?>(null) }
    val screenDebouncer = rememberTapDebouncer(debounceMillis = 450L)

    LaunchedEffect(openEditorSignal) {
        if (openEditorSignal > 0) {
            editingReport = null
            showFormSheet = true
            onConsumeEditorSignal()
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Daily Field Reporting",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Date, Route & Doctor Visits",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search by route, date, or remarks...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (isAdmin) {
                Spacer(modifier = Modifier.height(8.dp))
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
                            label = { Text(option.label) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            when (reportsState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    EmptyStateCard(
                        icon = Icons.Filled.Assignment,
                        title = "Unable to Load Reports",
                        description = reportsState.message
                    )
                }
                is UiState.Success -> {
                    val filtered = remember(reportsState.data, selectedMrFilter, searchQuery, isAdmin) {
                        reportsState.data
                            .filter { rep ->
                                if (!isAdmin) true
                                else selectedMrFilter.mrStaff == null || rep.mrId == selectedMrFilter.mrStaff.id
                            }
                            .filter { rep ->
                                if (searchQuery.isBlank()) true
                                else rep.route.contains(searchQuery, ignoreCase = true) ||
                                    rep.reportDate.contains(searchQuery, ignoreCase = true) ||
                                    rep.mrName.contains(searchQuery, ignoreCase = true) ||
                                    rep.remarks.contains(searchQuery, ignoreCase = true)
                            }
                            .sortedByDescending { it.reportDate }
                    }

                    if (filtered.isEmpty()) {
                        EmptyStateCard(
                            icon = Icons.Filled.Assignment,
                            title = "No Daily Reports Found",
                            description = "Tap the + button to submit your daily route and doctor visit report."
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 84.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filtered, key = { it.id }) { report ->
                                DailyReportCard(
                                    report = report,
                                    isSubmitting = isSubmitting,
                                    isAdmin = isAdmin,
                                    onReopen = { onReopenReport?.invoke(report.id, {}, {}) },
                                    onEdit = rememberDebouncedClick(
                                        debouncer = screenDebouncer,
                                        enabled = !isSubmitting
                                    ) {
                                        editingReport = report
                                        showFormSheet = true
                                    },
                                    onDelete = rememberDebouncedClick(
                                        debouncer = screenDebouncer,
                                        enabled = !isSubmitting
                                    ) {
                                        deleteCandidate = report
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = rememberDebouncedClick(
                debouncer = screenDebouncer,
                enabled = !isSubmitting
            ) {
                editingReport = null
                showFormSheet = true
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_daily_report_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Add Daily Report")
        }
    }

    if (showFormSheet) {
        DailyReportFormSheet(
            isAdmin = isAdmin,
            defaultMr = if (isAdmin) {
                selectedMrFilter.mrStaff ?: MrStaff.DAYANAND
            } else {
                MrStaff.fromId(userProfile.mrId)
            },
            existing = editingReport,
            availableRoutes = availableRoutes,
            availableDoctors = availableDoctors,
            onStartGpsCheckIn = { doctorForGpsCheckIn = it },
            isSubmitting = isSubmitting,
            onDismiss = {
                if (!isSubmitting) {
                    showFormSheet = false
                    editingReport = null
                }
            },
            onSave = { mr, date, route, docCalls, retCalls, pob, secSales, remarks, selectedDoctorIds, status, submissionKey, onError ->
                onSaveReport(
                    editingReport?.id,
                    mr,
                    date,
                    route,
                    docCalls,
                    retCalls,
                    pob,
                    secSales,
                    remarks,
                    selectedDoctorIds,
                    status,
                    submissionKey,
                    onError
                ) {
                    showFormSheet = false
                    editingReport = null
                }
            }
        )
    }

    doctorForGpsCheckIn?.let { doctor ->
        GpsDoctorCheckInDialog(
            doctor = doctor,
            geofenceRadiusMeters = GpsLocationHelper.DEFAULT_GEOFENCE_RADIUS_METERS,
            onDismiss = { doctorForGpsCheckIn = null },
            onSubmitVisit = { date, time, remarks, products, lat, lng, accuracy, distance, status, reason ->
                onLogDoctorVisitWithGps?.invoke(
                    doctor, date, time, doctor.route.ifBlank { doctor.area },
                    remarks, products, lat, lng, accuracy, distance, status, reason
                ) { doctorForGpsCheckIn = null }
            }
        )
    }

    deleteCandidate?.let { report ->
        var localDeleting by remember(report.id) { mutableStateOf(false) }
        val deleteLocked = isSubmitting || localDeleting
        AlertDialog(
            onDismissRequest = { if (!deleteLocked) deleteCandidate = null },
            title = { Text("Delete Daily Report?") },
            text = {
                Text("Are you sure you want to delete ${report.mrName}'s report for ${report.reportDate} (${report.route})?")
            },
            confirmButton = {
                Button(
                    onClick = rememberDebouncedClick(debounceMillis = 800L, enabled = !deleteLocked) {
                        if (localDeleting) return@rememberDebouncedClick
                        localDeleting = true
                        onDeleteReport(
                            report.id,
                            { localDeleting = false }
                        ) {
                            deleteCandidate = null
                        }
                    },
                    enabled = !deleteLocked,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    if (deleteLocked) {
                        SavingButtonContent(
                            label = "Deleting...",
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        Text("Delete")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = rememberDebouncedClick(enabled = !deleteLocked) {
                        deleteCandidate = null
                    },
                    enabled = !deleteLocked
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun DailyReportCard(
    report: DailyReport,
    isSubmitting: Boolean,
    isAdmin: Boolean,
    onReopen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = report.reportDate,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = report.mrName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Row {
                    IconButton(
                        onClick = onEdit,
                        enabled = !isSubmitting && !report.status.equals("CLOSED", ignoreCase = true),
                        modifier = Modifier.testTag("edit_report_${report.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit Report",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        enabled = !isSubmitting && !report.status.equals("CLOSED", ignoreCase = true),
                        modifier = Modifier.testTag("delete_report_${report.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Delete Report",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = report.route,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    color = if (report.status.equals("CLOSED", ignoreCase = true)) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = if (report.status.equals("CLOSED", ignoreCase = true)) "CLOSED" else "DRAFT",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            if (isAdmin && report.status.equals("CLOSED", ignoreCase = true)) {
                TextButton(onClick = onReopen, enabled = !isSubmitting, modifier = Modifier.testTag("reopen_report_${report.id}")) {
                    Text("Reopen for Editing")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricPill(label = "Doctor Calls", value = "${report.doctorCalls}")
                MetricPill(label = "Retail Calls", value = "${report.retailCalls}")
            }

            if (report.remarks.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Remarks: ${report.remarks}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MetricPill(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DailyReportFormSheet(
    isAdmin: Boolean,
    defaultMr: MrStaff,
    existing: DailyReport?,
    availableRoutes: List<String>,
    availableDoctors: List<Doctor>,
    onStartGpsCheckIn: (Doctor) -> Unit,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        mrStaff: MrStaff,
        reportDate: String,
        route: String,
        doctorCalls: Long,
        retailCalls: Long,
        pobAmount: Double,
        secondarySales: Double,
        remarks: String,
        selectedDoctorIds: List<String>,
        status: String,
        submissionKey: String,
        onError: () -> Unit
    ) -> Unit
) {
    val submissionKey = rememberSaveable(existing?.id) { UUID.randomUUID().toString() }
    var localSubmitting by rememberSaveable(submissionKey) { mutableStateOf(false) }
    val isLocked = isSubmitting || localSubmitting
    val latestLocked by rememberUpdatedState(isLocked)
    val focusManager = LocalFocusManager.current

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { !latestLocked || it != SheetValue.Hidden }
    )
    var selectedMr by remember {
        mutableStateOf(if (existing != null) MrStaff.fromId(existing.mrId) else defaultMr)
    }
    var reportDate by remember { mutableStateOf(existing?.reportDate ?: SalesViewModel.todayIso()) }
    var route by remember { mutableStateOf(existing?.route ?: "") }
    var routeMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var doctorMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var selectedDoctorIds by rememberSaveable(existing?.id) {
        mutableStateOf(existing?.selectedDoctorIds?.toSet().orEmpty())
    }
    var doctorCalls by remember { mutableStateOf(existing?.doctorCalls?.toString() ?: "") }
    var doctorSelectionChanged by remember { mutableStateOf(false) }
    var retailCalls by remember { mutableStateOf(existing?.retailCalls?.toString() ?: "") }
    var pobAmount by remember { mutableStateOf(existing?.pobAmount?.toInt()?.toString() ?: "") }
    var secondarySales by remember { mutableStateOf(existing?.secondarySales?.toInt()?.toString() ?: "") }
    var remarks by remember { mutableStateOf(existing?.remarks ?: "") }
    var showDatePicker by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    fun submitReport(status: String) {
        if (localSubmitting) return
        val cleanRoute = route.trim()
        val cleanDate = reportDate.trim()
        if (!cleanDate.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) {
            validationError = "Please enter date in YYYY-MM-DD format."
            return
        }
        if (cleanRoute.isEmpty()) {
            validationError = "Route worked is required."
            return
        }
        validationError = null
        localSubmitting = true
        focusManager.clearFocus(force = true)
        onSave(
            selectedMr, cleanDate, cleanRoute,
            selectedDoctorIds.size.toLong(),
            retailCalls.toLongOrNull() ?: 0L,
            pobAmount.toDoubleOrNull() ?: 0.0,
            secondarySales.toDoubleOrNull() ?: 0.0,
            remarks.trim(), selectedDoctorIds.toList().sorted(), status, submissionKey
        ) { localSubmitting = false }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isLocked) onDismiss() },
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !isLocked)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (existing == null) "Log Daily Field Report" else "Edit Daily Field Report",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (isAdmin) {
                Text(
                    text = "Assign to Medical Representative",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MrStaff.entries.forEach { mr ->
                        FilterChip(
                            selected = selectedMr == mr,
                            onClick = rememberDebouncedClick(debounceMillis = 250L, enabled = !isLocked) {
                                selectedMr = mr
                            },
                            enabled = !isLocked,
                            label = { Text(mr.displayName) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = reportDate,
                onValueChange = { reportDate = it },
                label = { Text("Report Date (YYYY-MM-DD)") },
                enabled = !isLocked,
                trailingIcon = {
                    IconButton(
                        onClick = rememberDebouncedClick(enabled = !isLocked) { showDatePicker = true },
                        enabled = !isLocked
                    ) {
                        Icon(Icons.Filled.CalendarToday, contentDescription = "Pick Date")
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("report_date_input")
            )

            Text("Select Route *", style = MaterialTheme.typography.labelMedium)
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = route,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Select Route") },
                    placeholder = { Text("Choose route") },
                    enabled = !isLocked,
                    trailingIcon = { Text("▼", modifier = Modifier.padding(end = 12.dp)) },
                    modifier = Modifier.fillMaxWidth()
                )
                // Put the click target above the read-only TextField. Material TextField
                // consumes pointer input, which prevented the parent click handler from
                // opening the route list in UI tests and on some devices.
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clickable(enabled = !isLocked) { routeMenuExpanded = true }
                        .testTag("daily_report_route_dropdown")
                )
                if (routeMenuExpanded) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                    ) {
                        Column {
                            if (availableRoutes.isEmpty()) {
                                Text(
                                    text = "No routes assigned. Please contact your ASM.",
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                availableRoutes.forEach { routeOption ->
                                    Text(
                                        text = routeOption,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = !isLocked) {
                                                route = routeOption
                                                selectedDoctorIds = emptySet()
                                                routeMenuExpanded = false
                                            }
                                            .testTag("daily_report_route_option")
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val doctorsOnRoute = remember(availableDoctors, route, selectedMr) {
                availableDoctors
                    .filter { it.isApproved }
                    .filter { it.mrId == selectedMr.id }
                    .filter { route.isNotBlank() && (it.route.ifBlank { it.area }).equals(route, ignoreCase = true) }
                    .sortedBy { it.doctorName.lowercase(Locale.getDefault()) }
            }
            if (route.isNotBlank()) {
                val selectedDoctorNames = doctorsOnRoute
                    .filter { it.id in selectedDoctorIds }
                    .joinToString(", ") { it.doctorName }
                Text("Doctor Calls *", style = MaterialTheme.typography.labelMedium)
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = selectedDoctorNames,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Doctor Calls - Select Doctors") },
                        placeholder = { Text("Choose doctors from $route") },
                        enabled = !isLocked,
                        trailingIcon = { Text("▼", modifier = Modifier.padding(end = 12.dp)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("daily_report_doctor_dropdown")
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable(enabled = !isLocked) {
                                doctorMenuExpanded = !doctorMenuExpanded
                            }
                    )
                }
                Text(
                    text = "${selectedDoctorIds.size} doctor(s) selected • ${doctorsOnRoute.size} CRM doctors available",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (doctorMenuExpanded) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (doctorsOnRoute.isEmpty()) {
                                Text(
                                    "No approved CRM doctors are mapped to this route for ${selectedMr.displayName}.",
                                    modifier = Modifier.padding(8.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                doctorsOnRoute.forEach { doctor ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = !isLocked) {
                                                val updatedDoctorIds = if (doctor.id in selectedDoctorIds) {
                                                    selectedDoctorIds - doctor.id
                                                } else {
                                                    selectedDoctorIds + doctor.id
                                                }
                                                doctorSelectionChanged = true
                                                selectedDoctorIds = updatedDoctorIds
                                                doctorCalls = updatedDoctorIds.size.toString()
                                            }
                                            .testTag("daily_report_doctor_row_${doctor.id}"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        androidx.compose.material3.Checkbox(
                                            modifier = Modifier.testTag("daily_report_doctor_checkbox_${doctor.id}"),
                                            checked = doctor.id in selectedDoctorIds,
                                            onCheckedChange = { checked ->
                                                doctorSelectionChanged = true
                                                val updatedDoctorIds = if (checked) {
                                                    selectedDoctorIds + doctor.id
                                                } else {
                                                    selectedDoctorIds - doctor.id
                                                }
                                                selectedDoctorIds = updatedDoctorIds
                                                doctorCalls = updatedDoctorIds.size.toString()
                                            },
                                            enabled = !isLocked
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                doctor.doctorName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            val clinic = doctor.clinicName.ifBlank { doctor.address }
                                            if (clinic.isNotBlank()) {
                                                Text(
                                                    clinic,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        TextButton(
                                            onClick = { if (!isLocked && doctor.id in selectedDoctorIds) onStartGpsCheckIn(doctor) },
                                            enabled = !isLocked && doctor.id in selectedDoctorIds
                                        ) {
                                            Text("Verify Visit")
                                        }
                                    }
                                }
                            }
                            TextButton(
                                onClick = { doctorMenuExpanded = false },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("Done")
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = retailCalls,
                onValueChange = { retailCalls = it.filter(Char::isDigit) },
                label = { Text("Retail Calls") },
                enabled = !isLocked,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("report_retail_calls_input")
            )

            OutlinedTextField(
                value = remarks,
                onValueChange = { remarks = it },
                label = { Text("Field Remarks") },
                enabled = !isLocked,
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("report_remarks_input")
            )

            if (!validationError.isNullOrBlank()) {
                Text(
                    text = validationError!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Button(
                onClick = rememberDebouncedClick(debounceMillis = 1000L, enabled = !isLocked) { submitReport("DRAFT") },
                enabled = !isLocked,
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_daily_report_button")
            ) {
                if (isLocked) {
                    SavingButtonContent(
                        label = if (existing == null) "Saving Draft..." else "Updating Draft...",
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text("Save Draft")
                }
            }
            Button(
                onClick = rememberDebouncedClick(debounceMillis = 1000L, enabled = !isLocked) { submitReport("CLOSED") },
                enabled = !isLocked,
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("close_daily_report_button")
            ) {
                Text("Close Day / Submit Report")
            }

            Spacer(modifier = Modifier.height(18.dp))
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = rememberDebouncedClick {
                        datePickerState.selectedDateMillis?.let { millis ->
                            reportDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))
                        }
                        showDatePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = rememberDebouncedClick { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
