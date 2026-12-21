package com.example.ui.screens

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Phone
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.Doctor
import com.example.data.model.DoctorVisit
import com.example.data.model.MrFilterOption
import com.example.data.model.MrStaff
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.VaidyaratnamCatalog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SavingButtonContent
import com.example.ui.components.rememberDebouncedClick
import com.example.ui.components.rememberTapDebouncer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.ui.platform.LocalContext
import com.example.data.model.DoctorVisitReminder
import com.example.util.ExcelIoHelper
import com.example.viewmodel.SalesViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DoctorCrmScreen(
    userProfile: UserProfile,
    doctorsState: UiState<List<Doctor>>,
    visitsState: UiState<List<DoctorVisit>>,
    selectedMrFilter: MrFilterOption,
    isSubmitting: Boolean,
    onSelectMrFilter: (MrFilterOption) -> Unit,
    onSaveDoctor: (
        existingId: String?,
        mrStaff: MrStaff,
        doctorName: String,
        location: String,
        specialty: String,
        phone: String,
        submissionKey: String,
        onError: () -> Unit,
        onComplete: () -> Unit
    ) -> Unit,
    onDeleteDoctor: (String, () -> Unit, () -> Unit) -> Unit,
    onLogDoctorVisit: (
        doctor: Doctor,
        visitDate: String,
        remarks: String,
        productsDetailed: String,
        submissionKey: String,
        onError: () -> Unit,
        onComplete: () -> Unit
    ) -> Unit,
    onDeleteDoctorVisit: (String, () -> Unit, () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    reminders: List<DoctorVisitReminder> = emptyList(),
    geofenceRadiusMeters: Double = 250.0,
    onSaveDoctorExtended: ((
        existingId: String?,
        mrStaff: MrStaff,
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
        onComplete: () -> Unit
    ) -> Unit)? = null,
    onApproveOrRejectDoctor: ((doctorId: String, approve: Boolean, reason: String) -> Unit)? = null,
    onBulkImportDoctors: ((mrStaff: MrStaff, rows: List<List<String>>) -> Unit)? = null,
    onLogDoctorVisitWithGps: ((
        doctor: Doctor,
        visitDate: String,
        checkInTime: String,
        route: String,
        remarks: String,
        productsDetailed: String,
        gpsLat: Double,
        gpsLng: Double,
        gpsAccuracyMeters: Double,
        distanceMeters: Double,
        verificationStatus: String,
        exceptionReason: String,
        onComplete: () -> Unit
    ) -> Unit)? = null,
    onDecideVisitException: ((visitId: String, doctorId: String, visitDate: String, approve: Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    val isAdmin = UserRole.fromString(userProfile.role) == UserRole.ASM
    var searchQuery by remember { mutableStateOf("") }
    var selectedRouteFilter by remember { mutableStateOf("All") }
    var showDoctorForm by remember { mutableStateOf(false) }
    var editingDoctor by remember { mutableStateOf<Doctor?>(null) }
    var selectedDoctorForDetail by remember { mutableStateOf<Doctor?>(null) }
    var doctorForNewVisit by remember { mutableStateOf<Doctor?>(null) }
    var doctorForGpsVisit by remember { mutableStateOf<Doctor?>(null) }
    var deleteDoctorCandidate by remember { mutableStateOf<Doctor?>(null) }
    val screenDebouncer = rememberTapDebouncer(debounceMillis = 450L)

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && onBulkImportDoctors != null) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching
                val name = uri.lastPathSegment ?: "doctors.csv"
                val rows = ExcelIoHelper.parseSpreadsheetBytes(bytes, name)
                if (rows.isNotEmpty()) {
                    val targetMr = if (isAdmin) selectedMrFilter.mrStaff ?: MrStaff.DAYANAND else MrStaff.fromId(userProfile.mrId)
                    onBulkImportDoctors(targetMr, rows)
                }
            }
        }
    }

    val allVisits = (visitsState as? UiState.Success)?.data.orEmpty()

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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Doctor CRM & Visits",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Ayurvedic Physicians, Approvals & GPS Check-In",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (onBulkImportDoctors != null) {
                    OutlinedButton(
                        onClick = {
                            importLauncher.launch(
                                arrayOf(
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "text/csv",
                                    "text/comma-separated-values"
                                )
                            )
                        },
                        modifier = Modifier.height(48.dp).testTag("import_doctors_button")
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = "Import Doctor List", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import")
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search doctor name, clinic location, or specialty...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search Doctors") },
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

            when (doctorsState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    EmptyStateCard(
                        icon = Icons.Filled.LocalHospital,
                        title = "Unable to Load Doctors",
                        description = doctorsState.message
                    )
                }
                is UiState.Success -> {
                    val scopedAll = remember(doctorsState.data, selectedMrFilter, isAdmin) {
                        doctorsState.data.filter { doc ->
                            if (!isAdmin) true
                            else selectedMrFilter.mrStaff == null || doc.mrId == selectedMrFilter.mrStaff.id
                        }
                    }
                    val pendingDocs = remember(scopedAll) {
                        scopedAll.filter { it.approvalStatus == "PENDING_APPROVAL" }
                    }
                    val pendingExceptions = remember(allVisits, selectedMrFilter, isAdmin) {
                        allVisits.filter {
                            it.verificationStatus == "EXCEPTION_PENDING" &&
                                (!isAdmin || selectedMrFilter.mrStaff == null || it.mrId == selectedMrFilter.mrStaff.id)
                        }
                    }
                    val availableRoutes = remember(scopedAll) {
                        listOf("All") + scopedAll.map { it.route.ifBlank { it.area } }.filter { it.isNotBlank() }.distinct().sorted()
                    }
                    val filtered = remember(scopedAll, searchQuery, selectedRouteFilter, isAdmin) {
                        scopedAll
                            .filter { doc -> isAdmin || doc.approvalStatus != "REJECTED" }
                            .filter { doc -> selectedRouteFilter == "All" || doc.route.equals(selectedRouteFilter, true) || doc.area.equals(selectedRouteFilter, true) }
                            .filter { doc ->
                                if (searchQuery.isBlank()) true
                                else doc.doctorName.contains(searchQuery, ignoreCase = true) ||
                                    doc.clinicName.contains(searchQuery, ignoreCase = true) ||
                                    doc.location.contains(searchQuery, ignoreCase = true) ||
                                    doc.route.contains(searchQuery, ignoreCase = true) ||
                                    doc.specialty.contains(searchQuery, ignoreCase = true)
                            }
                            .sortedBy { it.doctorName }
                    }

                    if (availableRoutes.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            availableRoutes.forEach { route ->
                                FilterChip(
                                    selected = selectedRouteFilter == route,
                                    onClick = { selectedRouteFilter = route },
                                    label = { Text(route) }
                                )
                            }
                        }
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 84.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (reminders.isNotEmpty()) {
                            item {
                                DoctorRemindersCard(reminders = reminders)
                            }
                        }
                        if (isAdmin && (pendingDocs.isNotEmpty() || pendingExceptions.isNotEmpty()) && onApproveOrRejectDoctor != null && onDecideVisitException != null) {
                            item {
                                PendingDoctorApprovalsSection(
                                    pendingDoctors = pendingDocs,
                                    pendingExceptions = pendingExceptions,
                                    onApproveDoctor = { id -> onApproveOrRejectDoctor(id, true, "") },
                                    onRejectDoctor = { id -> onApproveOrRejectDoctor(id, false, "Rejected by ASM") },
                                    onDecideException = onDecideVisitException
                                )
                            }
                        }
                        if (filtered.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Filled.LocalHospital,
                                    title = "No Doctors in CRM",
                                    description = "Tap + to add doctors or Import an Excel/CSV list."
                                )
                            }
                        } else {
                            items(filtered, key = { it.id }) { doctor ->
                                val visitCount = allVisits.count { it.doctorId == doctor.id }
                                DoctorCard(
                                    doctor = doctor,
                                    recordedVisitCount = maxOf(visitCount, doctor.totalVisits.toInt()),
                                    isSubmitting = isSubmitting,
                                    onClick = rememberDebouncedClick(
                                        debouncer = screenDebouncer,
                                        enabled = !isSubmitting
                                    ) {
                                        selectedDoctorForDetail = doctor
                                    },
                                    onLogVisit = rememberDebouncedClick(
                                        debouncer = screenDebouncer,
                                        enabled = !isSubmitting
                                    ) {
                                        if (onLogDoctorVisitWithGps != null) doctorForGpsVisit = doctor
                                        else doctorForNewVisit = doctor
                                    },
                                    onEdit = rememberDebouncedClick(
                                        debouncer = screenDebouncer,
                                        enabled = !isSubmitting
                                    ) {
                                        editingDoctor = doctor
                                        showDoctorForm = true
                                    },
                                    onDelete = rememberDebouncedClick(
                                        debouncer = screenDebouncer,
                                        enabled = !isSubmitting
                                    ) {
                                        deleteDoctorCandidate = doctor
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
                editingDoctor = null
                showDoctorForm = true
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_doctor_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Add Doctor")
        }
    }

    if (showDoctorForm) {
        DoctorFormSheet(
            isAdmin = isAdmin,
            defaultMr = if (isAdmin) {
                selectedMrFilter.mrStaff ?: MrStaff.DAYANAND
            } else {
                MrStaff.fromId(userProfile.mrId)
            },
            existing = editingDoctor,
            isSubmitting = isSubmitting,
            onDismiss = {
                if (!isSubmitting) {
                    showDoctorForm = false
                    editingDoctor = null
                }
            },
            onSave = { mr, name, loc, spec, phone, clinic, addr, city, area, route, submissionKey, onError ->
                if (onSaveDoctorExtended != null) {
                    onSaveDoctorExtended(
                        editingDoctor?.id, mr, name, clinic.ifBlank { loc }, spec, phone,
                        addr, city, area.ifBlank { loc }, route.ifBlank { city.ifBlank { loc } },
                        editingDoctor?.gpsLat ?: 0.0, editingDoctor?.gpsLng ?: 0.0
                    ) {
                        showDoctorForm = false
                        editingDoctor = null
                    }
                    onError()
                } else {
                    onSaveDoctor(editingDoctor?.id, mr, name, loc, spec, phone, submissionKey, onError) {
                        showDoctorForm = false
                        editingDoctor = null
                    }
                }
            }
        )
    }

    selectedDoctorForDetail?.let { doc ->
        val freshDoc = (doctorsState as? UiState.Success)?.data?.firstOrNull { it.id == doc.id } ?: doc
        val docVisits = allVisits
            .filter { it.doctorId == freshDoc.id }
            .sortedByDescending { it.visitDate }

        DoctorDetailHistorySheet(
            doctor = freshDoc,
            visits = docVisits,
            isSubmitting = isSubmitting,
            onDismiss = { if (!isSubmitting) selectedDoctorForDetail = null },
            onLogVisit = rememberDebouncedClick(
                debouncer = screenDebouncer,
                enabled = !isSubmitting
            ) {
                doctorForNewVisit = freshDoc
            },
            onDeleteVisit = onDeleteDoctorVisit
        )
    }

    doctorForNewVisit?.let { doc ->
        DoctorVisitEntrySheet(
            doctor = doc,
            isSubmitting = isSubmitting,
            onDismiss = { if (!isSubmitting) doctorForNewVisit = null },
            onSave = { date, remarks, products, submissionKey, onError ->
                onLogDoctorVisit(doc, date, remarks, products, submissionKey, onError) {
                    doctorForNewVisit = null
                }
            }
        )
    }

    doctorForGpsVisit?.let { doc ->
        GpsDoctorCheckInDialog(
            doctor = doc,
            geofenceRadiusMeters = geofenceRadiusMeters,
            onDismiss = { doctorForGpsVisit = null },
            onSubmitVisit = { visitDate, checkInTime, remarks, products, lat, lng, acc, dist, status, reason ->
                onLogDoctorVisitWithGps?.invoke(
                    doc, visitDate, checkInTime, doc.route.ifBlank { doc.location },
                    remarks, products, lat, lng, acc, dist, status, reason
                ) {
                    doctorForGpsVisit = null
                }
            }
        )
    }

    deleteDoctorCandidate?.let { doc ->
        var localDeleting by remember(doc.id) { mutableStateOf(false) }
        val deleteLocked = isSubmitting || localDeleting
        AlertDialog(
            onDismissRequest = { if (!deleteLocked) deleteDoctorCandidate = null },
            title = { Text("Remove Doctor?") },
            text = { Text("Remove ${doc.doctorName} (${doc.location}) from CRM?") },
            confirmButton = {
                Button(
                    onClick = rememberDebouncedClick(debounceMillis = 800L, enabled = !deleteLocked) {
                        if (localDeleting) return@rememberDebouncedClick
                        localDeleting = true
                        onDeleteDoctor(
                            doc.id,
                            { localDeleting = false }
                        ) {
                            deleteDoctorCandidate = null
                        }
                    },
                    enabled = !deleteLocked,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    if (deleteLocked) {
                        SavingButtonContent(
                            label = "Removing...",
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        Text("Remove")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = rememberDebouncedClick(enabled = !deleteLocked) {
                        deleteDoctorCandidate = null
                    },
                    enabled = !deleteLocked
                ) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DoctorCard(
    doctor: Doctor,
    recordedVisitCount: Int,
    isSubmitting: Boolean,
    onClick: () -> Unit,
    onLogVisit: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isSubmitting, onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = doctor.doctorName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.MedicalServices,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${doctor.specialty} • ${doctor.mrName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Row {
                    IconButton(onClick = onEdit, enabled = !isSubmitting) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit Doctor", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onDelete, enabled = !isSubmitting) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete Doctor", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = doctor.location,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (doctor.phone.isNotBlank()) {
                    Spacer(modifier = Modifier.width(12.dp))
                    Icon(
                        imageVector = Icons.Filled.Phone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = doctor.phone,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "Visits: $recordedVisitCount" + if (doctor.lastVisitDate.isNotBlank()) " • Last: ${doctor.lastVisitDate}" else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                OutlinedButton(
                    onClick = onLogVisit,
                    enabled = !isSubmitting,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("log_visit_${doctor.id}")
                ) {
                    Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Check-In", style = MaterialTheme.typography.labelLarge)
                }
            }
            if (doctor.approvalStatus == "PENDING_APPROVAL") {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.small) {
                    Text(
                        "Pending ASM Approval",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DoctorFormSheet(
    isAdmin: Boolean,
    defaultMr: MrStaff,
    existing: Doctor?,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (MrStaff, String, String, String, String, String, String, String, String, String, String, () -> Unit) -> Unit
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
    var name by remember { mutableStateOf(existing?.doctorName ?: "") }
    var clinicName by remember { mutableStateOf(existing?.clinicName ?: "") }
    var location by remember { mutableStateOf(existing?.location ?: "") }
    var address by remember { mutableStateOf(existing?.address ?: "") }
    var city by remember { mutableStateOf(existing?.city ?: "") }
    var area by remember { mutableStateOf(existing?.area ?: "") }
    var route by remember { mutableStateOf(existing?.route ?: "") }
    var specialty by remember { mutableStateOf(existing?.specialty ?: VaidyaratnamCatalog.specialties.first()) }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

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
                text = if (existing == null) "Add Doctor to CRM" else "Edit Doctor Profile",
                style = MaterialTheme.typography.headlineSmall
            )

            if (isAdmin) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MrStaff.entries.forEach { mr ->
                        FilterChip(
                            selected = selectedMr == mr,
                            onClick = rememberDebouncedClick(debounceMillis = 250L, enabled = !isSubmitting) {
                                selectedMr = mr
                            },
                            enabled = !isSubmitting,
                            label = { Text(mr.displayName) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Doctor Name *") },
                placeholder = { Text("e.g., Dr. Kulkarni / Vaidya Deshmukh") },
                enabled = !isSubmitting,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("doctor_name_input")
            )

            OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                label = { Text("Clinic Location / Area *") },
                placeholder = { Text("e.g., Kothrud, Pune") },
                enabled = !isSubmitting,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("doctor_location_input")
            )

            Text(
                text = "Specialty",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VaidyaratnamCatalog.specialties.forEach { spec ->
                    FilterChip(
                        selected = specialty == spec,
                        onClick = rememberDebouncedClick(debounceMillis = 250L, enabled = !isSubmitting) {
                            specialty = spec
                        },
                        enabled = !isSubmitting,
                        label = { Text(spec) }
                    )
                }
            }

            OutlinedTextField(
                value = specialty,
                onValueChange = { specialty = it },
                label = { Text("Specialty *") },
                enabled = !isSubmitting,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = clinicName,
                onValueChange = { clinicName = it },
                label = { Text("Clinic / Hospital Name") },
                enabled = !isSubmitting,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("Address") },
                enabled = !isSubmitting,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it },
                    label = { Text("City") },
                    enabled = !isSubmitting,
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = area,
                    onValueChange = { area = it },
                    label = { Text("Area") },
                    enabled = !isSubmitting,
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = route,
                onValueChange = { route = it },
                label = { Text("Route / HQ") },
                enabled = !isSubmitting,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it.filter { c -> c.isDigit() || c == '+' || c == ' ' } },
                label = { Text("Phone Number (Optional)") },
                enabled = !isSubmitting,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (!errorMsg.isNullOrBlank()) {
                Text(text = errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = rememberDebouncedClick(debounceMillis = 1000L, enabled = !isLocked) {
                    if (localSubmitting) return@rememberDebouncedClick
                    if (name.trim().length < 2) {
                        errorMsg = "Doctor name must be at least 2 characters."
                        return@rememberDebouncedClick
                    }
                    if (location.trim().length < 2) {
                        errorMsg = "Clinic location must be at least 2 characters."
                        return@rememberDebouncedClick
                    }
                    if (specialty.trim().length < 2) {
                        errorMsg = "Specialty is required."
                        return@rememberDebouncedClick
                    }
                    errorMsg = null
                    localSubmitting = true
                    focusManager.clearFocus(force = true)
                    onSave(
                        selectedMr,
                        name.trim(),
                        location.trim(),
                        specialty.trim(),
                        phone.trim(),
                        clinicName.trim(),
                        address.trim(),
                        city.trim(),
                        area.trim(),
                        route.trim(),
                        submissionKey
                    ) {
                        localSubmitting = false
                    }
                },
                enabled = !isLocked,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_doctor_button")
            ) {
                if (isLocked) {
                    SavingButtonContent(
                        label = if (existing == null) "Saving Doctor..." else "Updating Doctor...",
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text(if (existing == null) "Save Doctor" else "Update Doctor")
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DoctorDetailHistorySheet(
    doctor: Doctor,
    visits: List<DoctorVisit>,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onLogVisit: () -> Unit,
    onDeleteVisit: (String, () -> Unit, () -> Unit) -> Unit
) {
    val latestSubmitting by rememberUpdatedState(isSubmitting)
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { !latestSubmitting || it != SheetValue.Hidden }
    )
    var deleteVisitCandidate by remember { mutableStateOf<DoctorVisit?>(null) }
    val detailDebouncer = rememberTapDebouncer(debounceMillis = 450L)

    ModalBottomSheet(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !isSubmitting)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = doctor.doctorName,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${doctor.specialty} • ${doctor.location}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Assigned MR: ${doctor.mrName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Button(
                    onClick = rememberDebouncedClick(debouncer = detailDebouncer, enabled = !isSubmitting, onClick = onLogVisit),
                    enabled = !isSubmitting
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Visit")
                }
            }

            HorizontalDivider()

            Text(
                text = "Visit History (${visits.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            if (visits.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Filled.EventNote,
                    title = "No Visits Logged Yet",
                    description = "Tap 'Visit' above to record your first call with date and remarks."
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visits, key = { it.id }) { visit ->
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            )
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = MaterialTheme.shapes.small
                                    ) {
                                        Text(
                                            text = visit.visitDate,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = rememberDebouncedClick(debouncer = detailDebouncer, enabled = !isSubmitting) {
                                            deleteVisitCandidate = visit
                                        },
                                        enabled = !isSubmitting,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = "Delete Visit",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = visit.remarks,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (visit.productsDetailed.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Products: ${visit.productsDetailed}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    deleteVisitCandidate?.let { visit ->
        var localDeleting by remember(visit.id) { mutableStateOf(false) }
        val deleteLocked = isSubmitting || localDeleting
        AlertDialog(
            onDismissRequest = { if (!deleteLocked) deleteVisitCandidate = null },
            title = { Text("Delete Visit Record?") },
            text = { Text("Delete visit on ${visit.visitDate} for ${doctor.doctorName}?") },
            confirmButton = {
                Button(
                    onClick = rememberDebouncedClick(debounceMillis = 800L, enabled = !deleteLocked) {
                        if (localDeleting) return@rememberDebouncedClick
                        localDeleting = true
                        onDeleteVisit(
                            visit.id,
                            { localDeleting = false }
                        ) {
                            deleteVisitCandidate = null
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
                        deleteVisitCandidate = null
                    },
                    enabled = !deleteLocked
                ) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DoctorVisitEntrySheet(
    doctor: Doctor,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (visitDate: String, remarks: String, productsDetailed: String, submissionKey: String, onError: () -> Unit) -> Unit
) {
    val submissionKey = rememberSaveable(doctor.id) { UUID.randomUUID().toString() }
    var localSubmitting by rememberSaveable(submissionKey) { mutableStateOf(false) }
    val isLocked = isSubmitting || localSubmitting
    val latestLocked by rememberUpdatedState(isLocked)
    val focusManager = LocalFocusManager.current
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { !latestLocked || it != SheetValue.Hidden }
    )
    var visitDate by remember { mutableStateOf(SalesViewModel.todayIso()) }
    var remarks by remember { mutableStateOf("") }
    var productsDetailed by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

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
                text = "Doctor Visit Entry",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "${doctor.doctorName} • ${doctor.specialty}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )

            OutlinedTextField(
                value = visitDate,
                onValueChange = { visitDate = it },
                label = { Text("Visit Date (YYYY-MM-DD)") },
                enabled = !isSubmitting,
                trailingIcon = {
                    IconButton(
                        onClick = rememberDebouncedClick(enabled = !isSubmitting) { showDatePicker = true },
                        enabled = !isSubmitting
                    ) {
                        Icon(Icons.Filled.CalendarToday, contentDescription = "Pick Date")
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "Quick Add Vaidyaratnam Products Detailed",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VaidyaratnamCatalog.products.take(6).forEach { prod ->
                    val shortName = prod.name.substringBefore(" (")
                    FilterChip(
                        selected = productsDetailed.contains(shortName, ignoreCase = true),
                        onClick = rememberDebouncedClick(debounceMillis = 250L, enabled = !isSubmitting) {
                            productsDetailed = if (productsDetailed.isBlank()) shortName
                            else if (productsDetailed.contains(shortName, ignoreCase = true)) productsDetailed
                            else "$productsDetailed, $shortName"
                        },
                        enabled = !isSubmitting,
                        label = { Text(shortName) }
                    )
                }
            }

            OutlinedTextField(
                value = productsDetailed,
                onValueChange = { productsDetailed = it },
                label = { Text("Products Detailed (Optional)") },
                enabled = !isSubmitting,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = remarks,
                onValueChange = { remarks = it },
                label = { Text("Visit Remarks & Prescription Feedback *") },
                placeholder = { Text("e.g., Doctor assured prescription for Dhanwantharam Thailam") },
                enabled = !isSubmitting,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("visit_remarks_input")
            )

            if (!errorMsg.isNullOrBlank()) {
                Text(text = errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = rememberDebouncedClick(debounceMillis = 1000L, enabled = !isLocked) {
                    if (localSubmitting) return@rememberDebouncedClick
                    val cleanDate = visitDate.trim()
                    if (!cleanDate.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) {
                        errorMsg = "Visit date must be YYYY-MM-DD."
                        return@rememberDebouncedClick
                    }
                    if (remarks.trim().isEmpty()) {
                        errorMsg = "Visit remarks are required."
                        return@rememberDebouncedClick
                    }
                    errorMsg = null
                    localSubmitting = true
                    focusManager.clearFocus(force = true)
                    onSave(cleanDate, remarks.trim(), productsDetailed.trim(), submissionKey) {
                        localSubmitting = false
                    }
                },
                enabled = !isLocked,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_visit_button")
            ) {
                if (isLocked) {
                    SavingButtonContent(
                        label = "Saving Visit...",
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text("Save Doctor Visit")
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = rememberDebouncedClick {
                    datePickerState.selectedDateMillis?.let { millis ->
                        visitDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = rememberDebouncedClick { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
