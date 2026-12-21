package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.Doctor
import com.example.data.model.DoctorVisit
import com.example.data.model.DoctorVisitReminder
import com.example.util.CapturedGpsFix
import com.example.util.GeofenceCheckResult
import com.example.util.GpsLocationHelper
import com.example.viewmodel.SalesViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DoctorRemindersCard(reminders: List<DoctorVisitReminder>) {
    if (reminders.isEmpty()) return
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    "Doctor Visit Reminders (${reminders.size} overdue)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            reminders.take(4).forEach { r ->
                val daysText = if (r.daysSinceVisit >= 999L) "Never visited" else "${r.daysSinceVisit}d ago"
                Text(
                    "• ${r.doctorName} (${r.mrName.substringBefore(" ")}) — Last: ${r.lastVisitDate} ($daysText)",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
fun PendingDoctorApprovalsSection(
    pendingDoctors: List<Doctor>,
    pendingExceptions: List<DoctorVisit>,
    onApproveDoctor: (String) -> Unit,
    onRejectDoctor: (String) -> Unit,
    onDecideException: (visitId: String, doctorId: String, visitDate: String, approve: Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (pendingDoctors.isNotEmpty()) {
            Text("Pending Doctor Approvals (${pendingDoctors.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            pendingDoctors.forEach { doc ->
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(doc.doctorName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                        Text("${doc.clinicName.ifBlank { doc.location }} • ${doc.route} • MR: ${doc.mrName}", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onApproveDoctor(doc.id) }, modifier = Modifier.weight(1f).testTag("approve_doctor_${doc.id}")) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null)
                                Text(" Approve")
                            }
                            OutlinedButton(onClick = { onRejectDoctor(doc.id) }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Close, contentDescription = null)
                                Text(" Reject")
                            }
                        }
                    }
                }
            }
        }
        if (pendingExceptions.isNotEmpty()) {
            Text("Pending GPS Visit Exceptions (${pendingExceptions.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            pendingExceptions.forEach { vis ->
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("${vis.doctorName} • ${vis.visitDate}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text("MR: ${vis.mrName} • Distance: ${vis.distanceFromDoctorMeters.toInt()}m", style = MaterialTheme.typography.bodySmall)
                        if (vis.exceptionReason.isNotBlank()) {
                            Text("Reason: ${vis.exceptionReason}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onDecideException(vis.id, vis.doctorId, vis.visitDate, true) }, modifier = Modifier.weight(1f)) {
                                Text("Approve Visit")
                            }
                            OutlinedButton(onClick = { onDecideException(vis.id, vis.doctorId, vis.visitDate, false) }, modifier = Modifier.weight(1f)) {
                                Text("Reject")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GpsDoctorCheckInDialog(
    doctor: Doctor,
    geofenceRadiusMeters: Double,
    onDismiss: () -> Unit,
    onSubmitVisit: (
        visitDate: String,
        checkInTime: String,
        remarks: String,
        productsDetailed: String,
        gpsLat: Double,
        gpsLng: Double,
        gpsAccuracy: Double,
        distanceMeters: Double,
        verificationStatus: String,
        exceptionReason: String
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var visitDate by remember { mutableStateOf(SalesViewModel.todayIso()) }
    val checkInTime = remember { SimpleDateFormat("HH:mm", Locale.US).format(Date()) }
    var remarks by remember { mutableStateOf("") }
    var productsDetailed by remember { mutableStateOf("") }
    var exceptionReason by remember { mutableStateOf("") }
    var capturedFix by remember { mutableStateOf<CapturedGpsFix?>(null) }
    var geofenceStatus by remember { mutableStateOf<GeofenceCheckResult?>(null) }
    var gpsError by remember { mutableStateOf("") }
    var isLocating by remember { mutableStateOf(false) }

    fun runLocationFetch() {
        isLocating = true
        gpsError = ""
        scope.launch {
            GpsLocationHelper.fetchCurrentLocation(context)
                .onSuccess { fix ->
                    capturedFix = fix
                    geofenceStatus = GpsLocationHelper.evaluateGeofence(
                        fix = fix,
                        doctorLat = doctor.gpsLat,
                        doctorLng = doctor.gpsLng,
                        geofenceRadiusMeters = geofenceRadiusMeters
                    )
                    isLocating = false
                }
                .onFailure { err ->
                    gpsError = err.localizedMessage ?: "Unable to capture GPS location."
                    isLocating = false
                }
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            runLocationFetch()
        } else {
            gpsError = "Location permission denied. You can request an ASM-approved exception below."
        }
    }

    val statusText = when (val st = geofenceStatus) {
        is GeofenceCheckResult.Verified -> "Verified within ${st.distanceMeters.toInt()}m (allowed ${st.radiusMeters.toInt()}m)"
        is GeofenceCheckResult.OutsideGeofence -> "Outside geofence: ${st.distanceMeters.toInt()}m away (allowed ${st.radiusMeters.toInt()}m)"
        is GeofenceCheckResult.PoorAccuracy -> "Poor GPS accuracy (±${st.accuracyMeters.toInt()}m). Move outdoors or submit exception."
        GeofenceCheckResult.DoctorLocationMissing -> "Doctor clinic GPS not pinned yet — visit saved as ASM reviewable exception."
        null -> "Tap Capture GPS to verify clinic presence."
    }
    val needsException = geofenceStatus !is GeofenceCheckResult.Verified

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("GPS Check-In: ${doctor.doctorName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Route: ${doctor.route.ifBlank { doctor.location }} • Time: $checkInTime", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(
                    onClick = {
                        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        if (fine || coarse) runLocationFetch()
                        else permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    },
                    modifier = Modifier.fillMaxWidth().testTag("capture_gps_button")
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = null)
                    Text(if (isLocating) " Capturing GPS..." else " Capture Current GPS")
                }
                Surface(
                    color = if (!needsException) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (gpsError.isNotBlank()) gpsError else statusText,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(8.dp)
                    )
                }
                OutlinedTextField(value = visitDate, onValueChange = { visitDate = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
                OutlinedTextField(value = productsDetailed, onValueChange = { productsDetailed = it }, label = { Text("Products Detailed") }, singleLine = true)
                OutlinedTextField(value = remarks, onValueChange = { remarks = it }, label = { Text("Visit Remarks *") }, modifier = Modifier.fillMaxWidth())
                if (needsException) {
                    OutlinedTextField(
                        value = exceptionReason,
                        onValueChange = { exceptionReason = it },
                        label = { Text("Exception Reason (if GPS unavailable/outside) *") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = remarks.isNotBlank() && (!needsException || exceptionReason.isNotBlank()),
                onClick = {
                    val fix = capturedFix
                    val dist = when (val st = geofenceStatus) {
                        is GeofenceCheckResult.Verified -> st.distanceMeters
                        is GeofenceCheckResult.OutsideGeofence -> st.distanceMeters
                        else -> -1.0
                    }
                    val vStatus = if (geofenceStatus is GeofenceCheckResult.Verified) "VERIFIED_GPS" else "EXCEPTION_PENDING"
                    onSubmitVisit(
                        visitDate, checkInTime, remarks, productsDetailed,
                        fix?.latitude ?: 0.0, fix?.longitude ?: 0.0, fix?.accuracyMeters ?: 0.0,
                        dist, vStatus, exceptionReason
                    )
                }
            ) {
                Text(if (needsException) "Submit Exception" else "Verify & Save Visit")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
