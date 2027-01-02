package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.ApprovalStatus
import com.example.data.model.Doctor
import com.example.data.model.MrStaff
import com.example.data.model.TourProgramme
import com.example.data.model.TourProgrammeEntry
import com.example.util.DocumentMediaLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun TourProgrammeScreen(
    isAdmin: Boolean,
    assignedMr: MrStaff,
    selectedMonth: String,
    doctors: List<Doctor>,
    programmes: List<TourProgramme>,
    onSaveProgramme: (
        existingId: String?,
        mrStaff: MrStaff,
        monthKey: String,
        hq: String,
        title: String,
        entries: List<TourProgrammeEntry>,
        pdfFileName: String,
        pdfLocalPath: String,
        pdfHash: String,
        remarks: String,
        onComplete: () -> Unit
    ) -> Unit,
    onApproveOrReject: (programmeId: String, approve: Boolean, reason: String) -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    var showCreate by remember { mutableStateOf(false) }
    var previewPdfPath by remember { mutableStateOf<String?>(null) }
    var visibleMonth by remember(selectedMonth) { mutableStateOf(selectedMonth) }
    var selectedDate by remember(selectedMonth) { mutableStateOf("$selectedMonth-01") }

    val sorted = remember(programmes) {
        programmes.sortedWith(compareByDescending<TourProgramme> { it.month }.thenByDescending { it.createdAt?.seconds ?: 0L })
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreate = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_tour_programme_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Tour Programme")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                "MR Tour Programme",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Date-wise HQ, Route & Doctor Plan • PDF Preview • ASM Approval",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))

            TourMonthCalendar(
                monthKey = visibleMonth,
                selectedDate = selectedDate,
                programmes = sorted,
                onSelectDate = { selectedDate = it },
                onMonthChange = { newMonth ->
                    visibleMonth = newMonth
                    selectedDate = "$newMonth-01"
                }
            )
            Spacer(Modifier.height(10.dp))

            if (sorted.isEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "No Tour Programmes submitted yet. Tap + to create or upload PDF.",
                        modifier = Modifier.padding(20.dp)
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(sorted, key = { it.id }) { tp ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tp.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                                        Text("${tp.mrName} • Month: ${tp.month} • HQ: ${tp.hq}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    val statusColor = when (tp.statusEnum) {
                                        ApprovalStatus.APPROVED -> MaterialTheme.colorScheme.primaryContainer
                                        ApprovalStatus.REJECTED -> MaterialTheme.colorScheme.errorContainer
                                        ApprovalStatus.PENDING_APPROVAL -> MaterialTheme.colorScheme.secondaryContainer
                                    }
                                    Surface(color = statusColor, shape = RoundedCornerShape(8.dp)) {
                                        Text(
                                            tp.statusEnum.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text("Planned Visits: ${tp.totalPlannedVisits} • Entries: ${tp.entries.size}", style = MaterialTheme.typography.bodySmall)
                                tp.entries.take(4).forEach { e ->
                                    Text("• ${e.date} | ${e.route} (${e.plannedVisits} visits)", style = MaterialTheme.typography.labelSmall)
                                }
                                if (tp.pdfFileName.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    OutlinedButton(onClick = {
                                        val file = tp.pdfLocalPath.takeIf { it.isNotBlank() }?.let { File(it) }
                                        if (file != null && file.exists()) {
                                            previewPdfPath = file.absolutePath
                                        } else {
                                            onFeedback("PDF '${tp.pdfFileName}' was saved on the uploader's device.")
                                        }
                                    }) {
                                        Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                                        Text(" Preview ${tp.pdfFileName.take(20)}")
                                    }
                                }
                                if (isAdmin && tp.statusEnum == ApprovalStatus.PENDING_APPROVAL) {
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { onApproveOrReject(tp.id, true, "") },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null)
                                            Text(" Approve")
                                        }
                                        OutlinedButton(
                                            onClick = { onApproveOrReject(tp.id, false, "Please revise route plan") },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = null)
                                            Text(" Reject")
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(72.dp)) }
                }
            }
        }
    }

    if (showCreate) {
        CreateTourProgrammeDialog(
            assignedMr = assignedMr,
            defaultMonth = visibleMonth,
            doctors = doctors.filter { it.isApproved },
            onDismiss = { showCreate = false },
            onSave = { month, hq, title, entries, pdfName, pdfPath, pdfHash, remarks ->
                onSaveProgramme(null, assignedMr, month, hq, title, entries, pdfName, pdfPath, pdfHash, remarks) {
                    showCreate = false
                }
            },
            onError = onFeedback
        )
    }

    previewPdfPath?.let { path ->
        PdfPreviewDialog(pdfPath = path, onDismiss = { previewPdfPath = null })
    }
}

@Composable
// Monthly calendar and HiDoctor-inspired work-type form are kept together in the Tour Programme flow.
private fun TourMonthCalendar(
    monthKey: String,
    selectedDate: String,
    programmes: List<TourProgramme>,
    onSelectDate: (String) -> Unit,
    onMonthChange: (String) -> Unit
) {
    val parts = monthKey.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: Calendar.getInstance().get(Calendar.YEAR)
    val month = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 12) ?: (Calendar.getInstance().get(Calendar.MONTH) + 1)
    val firstDay = remember(year, month) {
        Calendar.getInstance().apply { set(year, month - 1, 1, 12, 0, 0) }
    }
    val daysInMonth = remember(year, month) { firstDay.getActualMaximum(Calendar.DAY_OF_MONTH) }
    val mondayOffset = (firstDay.get(Calendar.DAY_OF_WEEK) + 5) % 7
    val cells = (0 until 42).map { index ->
        val day = index - mondayOffset + 1
        day.takeIf { it in 1..daysInMonth }
    }
    val monthLabel = remember(year, month) {
        SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(firstDay.time)
    }
    val entriesByDate = remember(programmes, monthKey) {
        programmes.flatMap { programme ->
            programme.entries.map { entry -> entry.date to programme.statusEnum }
        }.filter { it.first.startsWith("$monthKey-") }.groupBy({ it.first }, { it.second })
    }
    val weekdays = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = {
                    val cal = (firstDay.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
                    onMonthChange(SimpleDateFormat("yyyy-MM", Locale.US).format(cal.time))
                }) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Previous month")
                }
                Text(monthLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                IconButton(onClick = {
                    val cal = (firstDay.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
                    onMonthChange(SimpleDateFormat("yyyy-MM", Locale.US).format(cal.time))
                }) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Next month")
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                weekdays.forEach { day ->
                    Text(
                        day,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            cells.chunked(7).forEach { week ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    week.forEach { day ->
                        val date = day?.let { String.format(Locale.US, "%04d-%02d-%02d", year, month, it) }
                        val hasPlan = date != null && entriesByDate.containsKey(date)
                        val selected = date == selectedDate
                        val status = date?.let { entriesByDate[it]?.firstOrNull() }
                        val markerColor = when (status) {
                            ApprovalStatus.APPROVED -> Color(0xFF2E7D32)
                            ApprovalStatus.REJECTED -> MaterialTheme.colorScheme.error
                            ApprovalStatus.PENDING_APPROVAL -> Color(0xFFF9A825)
                            else -> MaterialTheme.colorScheme.primary
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .padding(2.dp)
                                .then(
                                    if (selected) Modifier.background(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        RoundedCornerShape(9.dp)
                                    ) else Modifier
                                )
                                .then(if (date != null) Modifier.clickable { onSelectDate(date) } else Modifier),
                            contentAlignment = Alignment.Center
                        ) {
                            if (day != null) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        day.toString(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                    if (hasPlan) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .background(markerColor, CircleShape)
                                        )
                                    } else {
                                        Spacer(Modifier.size(5.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("● Approved", style = MaterialTheme.typography.labelSmall, color = Color(0xFF2E7D32))
                Text("● Pending", style = MaterialTheme.typography.labelSmall, color = Color(0xFFF9A825))
                Text("● Rejected", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }
            val selectedEntries = programmes.flatMap { programme ->
                programme.entries.filter { it.date == selectedDate }.map { programme to it }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Plan for $selectedDate",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            if (selectedEntries.isEmpty()) {
                Text(
                    "No tour plan for this date.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                selectedEntries.forEach { (programme, entry) ->
                    Text(
                        "${entry.route} • ${entry.plannedVisits} planned visits • ${programme.statusEnum.label}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
private fun CreateTourProgrammeDialog(
    assignedMr: MrStaff,
    defaultMonth: String,
    doctors: List<Doctor>,
    onDismiss: () -> Unit,
    onSave: (String, String, String, List<TourProgrammeEntry>, String, String, String, String) -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navy = Color(0xFF174A78)
    val paleBlue = Color(0xFFEAF2F8)
    var month by remember { mutableStateOf(defaultMonth) }
    var hq by remember { mutableStateOf(assignedMr.territory.substringBefore(" ")) }
    var title by remember { mutableStateOf("$defaultMonth Tour Plan") }
    var remarks by remember { mutableStateOf("") }
    var workType by remember { mutableStateOf("Field RCPA") }
    var entryDate by remember { mutableStateOf("$defaultMonth-01") }
    var route by remember { mutableStateOf("") }
    var accompanist by remember { mutableStateOf("") }
    var copyFromAccompanist by remember { mutableStateOf(false) }
    var meetingPoint by remember { mutableStateOf("") }
    var meetingTime by remember { mutableStateOf("") }
    var workplace by remember { mutableStateOf("") }
    var travelDetails by remember { mutableStateOf("") }
    var dayActivity by remember { mutableStateOf("") }
    var leaveType by remember { mutableStateOf("Casual Leave") }
    var plannedVisits by remember { mutableStateOf("6") }
    var selectedDoctorIds by remember { mutableStateOf(setOf<String>()) }
    val entries = remember { mutableStateListOf<TourProgrammeEntry>() }
    var pdfName by remember { mutableStateOf("") }
    var pdfLocalPath by remember { mutableStateOf("") }
    var pdfHash by remember { mutableStateOf("") }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val res = DocumentMediaLoader.loadFromUri(context, uri)
            res.onSuccess { media ->
                pdfName = media.fileName
                pdfLocalPath = media.cachedPdfFilePath.orEmpty()
                pdfHash = media.documentHash
            }.onFailure { err -> onError(err.localizedMessage ?: "Failed to attach PDF") }
        }
    }
    val routes = remember(doctors) { doctors.map { it.route.trim() }.filter { it.isNotBlank() }.distinct().sorted() }
    val routeDoctors = remember(doctors, route) {
        if (route.isBlank()) emptyList() else doctors.filter { it.route.equals(route, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Tour Programme", color = navy, fontWeight = FontWeight.Bold)
                Text("Plan your working days", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().height(520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Work Type", style = MaterialTheme.typography.titleSmall, color = navy, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("Field RCPA", "Attendance", "Leave").forEach { type ->
                        FilterChip(
                            selected = workType == type,
                            onClick = { workType = type; selectedDoctorIds = emptySet() },
                            label = { Text(type, style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(
                                    imageVector = when (type) {
                                        "Field RCPA" -> Icons.Filled.Assignment
                                        "Attendance" -> Icons.Filled.EventAvailable
                                        else -> Icons.Filled.BeachAccess
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(month, { month = it }, label = { Text("Month") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(hq, { hq = it }, label = { Text("HQ *") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(entryDate, { entryDate = it }, label = { Text("Date (YYYY-MM-DD) *") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                when (workType) {
                    "Field RCPA" -> {
                        Text("Field RCPA Details", style = MaterialTheme.typography.titleSmall, color = navy, fontWeight = FontWeight.Bold)
                        OutlinedTextField(accompanist, { accompanist = it }, label = { Text("Accompanist") }, leadingIcon = { Icon(Icons.Filled.Group, null) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(copyFromAccompanist, { copyFromAccompanist = it })
                            Text("Copy TP from Accompanist", style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedTextField(meetingPoint, { meetingPoint = it }, label = { Text("Meeting Point") }, leadingIcon = { Icon(Icons.Filled.LocationOn, null) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(meetingTime, { meetingTime = it }, label = { Text("Meeting Time") }, leadingIcon = { Icon(Icons.Filled.AccessTime, null) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Text("Route & Doctor Selection", style = MaterialTheme.typography.titleSmall, color = navy, fontWeight = FontWeight.Bold)
                        if (routes.isNotEmpty()) Text("Available Routes: ${routes.joinToString(" • ")}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedTextField(route, { route = it; selectedDoctorIds = emptySet() }, label = { Text("Route *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        if (routeDoctors.isNotEmpty()) {
                            Text("Select Doctors (${selectedDoctorIds.size} selected)", style = MaterialTheme.typography.titleSmall, color = navy)
                            routeDoctors.forEach { doctor ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        selectedDoctorIds = if (doctor.id in selectedDoctorIds) selectedDoctorIds - doctor.id else selectedDoctorIds + doctor.id
                                    }.padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(doctor.id in selectedDoctorIds, { checked ->
                                        selectedDoctorIds = if (checked) selectedDoctorIds + doctor.id else selectedDoctorIds - doctor.id
                                    })
                                    Column {
                                        Text(doctor.doctorName, style = MaterialTheme.typography.bodyMedium)
                                        Text(doctor.location, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        } else if (route.isNotBlank()) {
                            Text("No approved doctors found for this route.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        OutlinedTextField(plannedVisits, { plannedVisits = it.filter(Char::isDigit) }, label = { Text("Planned Visits") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    "Attendance" -> {
                        Text("Attendance Details", style = MaterialTheme.typography.titleSmall, color = navy, fontWeight = FontWeight.Bold)
                        OutlinedTextField(workplace, { workplace = it }, label = { Text("Workplace Details") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(travelDetails, { travelDetails = it }, label = { Text("Travel Details") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(dayActivity, { dayActivity = it }, label = { Text("Activity for the Day") }, modifier = Modifier.fillMaxWidth())
                    }
                    "Leave" -> {
                        Text("Leave Details", style = MaterialTheme.typography.titleSmall, color = navy, fontWeight = FontWeight.Bold)
                        Text("Leave Type", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("Casual Leave", "Sick Leave", "Other").forEach { leave ->
                                FilterChip(selected = leaveType == leave, onClick = { leaveType = leave }, label = { Text(leave, style = MaterialTheme.typography.labelSmall) })
                            }
                        }
                    }
                }
                OutlinedTextField(remarks, { remarks = it }, label = { Text("Remarks") }, modifier = Modifier.fillMaxWidth())
                OutlinedButton(
                    onClick = {
                        val date = entryDate.trim()
                        if (!date.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
                            onError("Enter date in YYYY-MM-DD format.")
                            return@OutlinedButton
                        }
                        if (hq.isBlank()) {
                            onError("HQ is required.")
                            return@OutlinedButton
                        }
                        if (workType == "Field RCPA" && route.isBlank()) {
                            onError("Route is required for Field RCPA.")
                            return@OutlinedButton
                        }
                        val details = when (workType) {
                            "Field RCPA" -> "Work Type: Field RCPA | Accompanist: $accompanist | Copy TP: $copyFromAccompanist | Meeting Point: $meetingPoint | Meeting Time: $meetingTime | Remarks: $remarks"
                            "Attendance" -> "Work Type: Attendance | Workplace: $workplace | Travel: $travelDetails | Activity: $dayActivity | Remarks: $remarks"
                            else -> "Work Type: Leave | Leave Type: $leaveType | Remarks: $remarks"
                        }
                        val selectedDocs = routeDoctors.filter { it.id in selectedDoctorIds }
                        entries.add(
                            TourProgrammeEntry(
                                date = date,
                                hq = hq.trim(),
                                route = when (workType) {
                                    "Field RCPA" -> route.trim()
                                    "Attendance" -> "Attendance"
                                    else -> "Leave - $leaveType"
                                },
                                doctorIds = selectedDocs.map { it.id },
                                doctorNames = selectedDocs.map { it.doctorName },
                                plannedVisits = if (workType == "Field RCPA") plannedVisits.toLongOrNull() ?: selectedDocs.size.toLong() else 0L,
                                notes = details
                            )
                        )
                        route = ""
                        selectedDoctorIds = emptySet()
                        onError("$workType date added to plan.")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("+ Add $workType Date (${entries.size} added)") }

                if (entries.isNotEmpty()) {
                    Surface(color = paleBlue, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp)) {
                            Text("Added Dates", color = navy, fontWeight = FontWeight.Bold)
                            entries.forEachIndexed { index, entry ->
                                Text("${index + 1}. ${entry.date} • ${entry.route} • ${entry.plannedVisits} visits", style = MaterialTheme.typography.bodySmall, color = Color(0xFF173B5E))
                            }
                        }
                    }
                }
                OutlinedButton(onClick = { pdfPicker.launch(arrayOf("application/pdf")) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                    Text(if (pdfName.isBlank()) " Upload Tour Plan PDF (optional)" else " Attached: ${pdfName.take(24)}")
                }
                Text("Your Tour Programme will be sent to ASM for approval after submission.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            Button(
                enabled = hq.isNotBlank() && entries.isNotEmpty(),
                onClick = { onSave(month, hq, title, entries.toList(), pdfName, pdfLocalPath, pdfHash, remarks) }
            ) { Text("Submit to ASM") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun PdfPreviewDialog(pdfPath: String, onDismiss: () -> Unit) {
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pageInfo by remember { mutableStateOf("Loading PDF...") }

    androidx.compose.runtime.LaunchedEffect(pdfPath) {
        withContext(Dispatchers.IO) {
            runCatching {
                val pfd = ParcelFileDescriptor.open(File(pdfPath), ParcelFileDescriptor.MODE_READ_ONLY)
                pfd.use { d ->
                    PdfRenderer(d).use { r ->
                        if (r.pageCount > 0) {
                            r.openPage(0).use { page ->
                                val bmp = Bitmap.createBitmap(
                                    page.width.coerceAtLeast(300),
                                    page.height.coerceAtLeast(400),
                                    Bitmap.Config.ARGB_8888
                                )
                                bmp.eraseColor(android.graphics.Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                previewBitmap = bmp
                                pageInfo = "Page 1 of ${r.pageCount}"
                            }
                        }
                    }
                }
            }.onFailure { pageInfo = "Could not render PDF preview." }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tour PDF Preview ($pageInfo)") },
        text = {
            val bmp = previewBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Tour Programme PDF Page 1",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().height(360.dp)
                )
            } else {
                Text(pageInfo)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
