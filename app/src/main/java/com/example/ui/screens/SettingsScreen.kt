package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.model.AppSettingsConfig
import com.example.data.model.UserProfile
import com.example.util.AppReleaseManager
import com.example.util.ReleaseVersionInfo

@Composable
fun SettingsScreen(
    profile: UserProfile,
    isAdmin: Boolean,
    settings: AppSettingsConfig,
    onSaveSettings: (Double, Long, Long) -> Unit,
    onOpenMrAccounts: () -> Unit,
    onOpenTargets: () -> Unit,
    onSignOut: () -> Unit,
    onOpenDownloadLatestApp: () -> Unit = {},
    latestAvailableRelease: ReleaseVersionInfo? = null
) {
    var radius by remember(settings.geofenceRadiusMeters) { mutableStateOf(settings.geofenceRadiusMeters.toLong().toString()) }
    var reminderDays by remember(settings.doctorReminderDays) { mutableStateOf(settings.doctorReminderDays.toString()) }
    var nonMovingDays by remember(settings.nonMovingThresholdDays) { mutableStateOf(settings.nonMovingThresholdDays.toString()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "Settings",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(profile.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text("${profile.role} • ${profile.email}", style = MaterialTheme.typography.bodySmall)
                if (profile.territory.isNotBlank()) {
                    Text("Territory: ${profile.territory}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Tracking, Reminders & Analysis Thresholds",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = radius,
                    onValueChange = { radius = it.filter(Char::isDigit) },
                    enabled = isAdmin,
                    label = { Text("GPS Geofence Radius (meters)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("settings_geofence_input")
                )
                OutlinedTextField(
                    value = reminderDays,
                    onValueChange = { reminderDays = it.filter(Char::isDigit) },
                    enabled = isAdmin,
                    label = { Text("Doctor Visit Reminder Interval (days)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("settings_reminder_input")
                )
                OutlinedTextField(
                    value = nonMovingDays,
                    onValueChange = { nonMovingDays = it.filter(Char::isDigit) },
                    enabled = isAdmin,
                    label = { Text("Non-Moving Product Threshold (days)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("settings_nonmoving_input")
                )
                if (isAdmin) {
                    Button(
                        onClick = {
                            onSaveSettings(
                                radius.toDoubleOrNull() ?: 200.0,
                                reminderDays.toLongOrNull() ?: 15L,
                                nonMovingDays.toLongOrNull() ?: 60L
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("save_settings_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Text(" Save Settings")
                    }
                } else {
                    Text(
                        "Only ASM Admin can edit geofence and reminder intervals.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (isAdmin) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onOpenMrAccounts, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.ManageAccounts, contentDescription = null)
                    Text(" MR Accounts")
                }
                OutlinedButton(onClick = onOpenTargets, modifier = Modifier.weight(1f)) {
                    Text("Monthly Targets")
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Download Latest App",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                val hasUpdate = latestAvailableRelease != null &&
                    latestAvailableRelease.buildNumber > BuildConfig.VERSION_CODE &&
                    AppReleaseManager.isVerifiedHttpsDownloadUrl(latestAvailableRelease.downloadUrl)
                Text(
                    text = if (hasUpdate && latestAvailableRelease != null) {
                        "Update available: v${latestAvailableRelease.versionName} (Build ${latestAvailableRelease.buildNumber}) • Current v${BuildConfig.VERSION_NAME}"
                    } else {
                        "Vaidyaratnam ASM • v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) • ${BuildConfig.BUILD_DATE}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hasUpdate) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (hasUpdate) FontWeight.SemiBold else FontWeight.Normal
                )
                Button(
                    onClick = onOpenDownloadLatestApp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_open_download_latest_button")
                ) {
                    Icon(Icons.Default.SystemUpdate, contentDescription = null)
                    Text(if (hasUpdate) " Download Latest APK" else " Open Download Latest App")
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth().testTag("settings_signout_button")) {
            Icon(Icons.Default.Logout, contentDescription = null)
            Text(" Sign Out")
        }
        Spacer(Modifier.height(24.dp))
    }
}
