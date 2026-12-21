package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.repository.ApkUploadState
import com.example.data.repository.AppReleaseRepository
import com.example.data.repository.FirestoreAppRelease
import com.example.data.repository.PickedApkFile
import com.example.ui.theme.VaidyaSuccessContainer
import com.example.ui.theme.VaidyaSuccessGreen
import com.example.util.AppReleaseManager
import kotlinx.coroutines.launch

@Composable
fun AdminApkManagerCard(
    existingReleases: List<FirestoreAppRelease>,
    repository: AppReleaseRepository?,
    onPublishSuccess: (FirestoreAppRelease) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val highestVersion = remember(existingReleases) {
        existingReleases.maxByOrNull { it.buildNumber }?.versionName ?: BuildConfig.VERSION_NAME
    }
    val highestBuild = remember(existingReleases) {
        maxOf(existingReleases.maxOfOrNull { it.buildNumber } ?: 0, BuildConfig.VERSION_CODE)
    }

    var versionInput by remember(highestVersion) {
        mutableStateOf(AppReleaseRepository.suggestNextVersion(highestVersion))
    }
    var buildInput by remember(highestBuild) {
        mutableStateOf((highestBuild + 1).toString())
    }
    var notesInput by remember { mutableStateOf("") }
    var pickedApk by remember { mutableStateOf<PickedApkFile?>(null) }
    var uploadState by remember { mutableStateOf<ApkUploadState>(ApkUploadState.Idle) }

    val apkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (repository == null) {
            uploadState = ApkUploadState.Error("Firebase Storage repository is not connected.")
            return@rememberLauncherForActivityResult
        }
        uploadState = ApkUploadState.Preparing("Validating APK file & computing SHA-256…")
        scope.launch {
            repository.inspectPickedApk(uri).fold(
                onSuccess = { picked ->
                    pickedApk = picked
                    uploadState = ApkUploadState.Idle
                },
                onFailure = { err ->
                    pickedApk = null
                    uploadState = ApkUploadState.Error(err.localizedMessage ?: "Invalid APK file.")
                }
            )
        }
    }

    val isUploading = uploadState is ApkUploadState.Preparing ||
        uploadState is ApkUploadState.Uploading ||
        uploadState is ApkUploadState.SavingMetadata

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_apk_management_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Filled.AdminPanelSettings,
                    contentDescription = "ASM Admin Only",
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = "Admin: Upload & Publish APK",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Uploads to Firebase Storage & updates all users via Firestore",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = versionInput,
                    onValueChange = { versionInput = it.trim() },
                    label = { Text("Version (X.Y.Z)") },
                    singleLine = true,
                    enabled = !isUploading,
                    modifier = Modifier.weight(1f).testTag("admin_apk_version_input")
                )
                OutlinedTextField(
                    value = buildInput,
                    onValueChange = { buildInput = it.filter(Char::isDigit) },
                    label = { Text("Build #") },
                    singleLine = true,
                    enabled = !isUploading,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(0.7f).testTag("admin_apk_build_input")
                )
            }

            OutlinedTextField(
                value = notesInput,
                onValueChange = { notesInput = it },
                label = { Text("What's New (one point per line)") },
                minLines = 2,
                maxLines = 4,
                enabled = !isUploading,
                modifier = Modifier.fillMaxWidth().testTag("admin_apk_notes_input")
            )

            OutlinedButton(
                onClick = {
                    apkPicker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream"))
                },
                enabled = !isUploading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("admin_pick_apk_button")
            ) {
                Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (pickedApk == null) "Select APK File (.apk)" else "Change Selected APK")
            }

            pickedApk?.let { apk ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Ready: ${apk.displayName} (${AppReleaseManager.formatFileSize(apk.sizeBytes)})",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Will publish as: ${AppReleaseRepository.canonicalApkFileName(versionInput)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "SHA-256: ${apk.sha256.take(16)}…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Button(
                onClick = {
                    val apk = pickedApk
                    val buildNum = buildInput.toIntOrNull() ?: 0
                    if (apk == null) {
                        uploadState = ApkUploadState.Error("Please select an APK file first.")
                        return@Button
                    }
                    if (repository == null) {
                        uploadState = ApkUploadState.Error("Firebase Storage repository is not connected.")
                        return@Button
                    }
                    val lines = notesInput.lines().map { it.trim() }.filter { it.isNotEmpty() }
                    scope.launch {
                        repository.uploadAndPublishApk(
                            picked = apk,
                            versionName = versionInput,
                            buildNumber = buildNum,
                            whatsNewLines = lines,
                            existingReleases = existingReleases,
                            onProgress = { state -> uploadState = state }
                        ).onSuccess { published ->
                            pickedApk = null
                            notesInput = ""
                            onPublishSuccess(published)
                        }
                    }
                },
                enabled = !isUploading && pickedApk != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("admin_upload_apk_button")
            ) {
                Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Upload & Publish Latest APK", fontWeight = FontWeight.Bold)
            }

            when (val st = uploadState) {
                ApkUploadState.Idle -> Unit
                is ApkUploadState.Preparing -> {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().clip(CircleShape))
                    Text(st.message, style = MaterialTheme.typography.bodySmall)
                }
                is ApkUploadState.Uploading -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { (st.percent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape)
                        )
                        Text(
                            "Uploading ${st.percent}% (${AppReleaseManager.formatFileSize(st.transferredBytes)} / ${AppReleaseManager.formatFileSize(st.totalBytes)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                ApkUploadState.SavingMetadata -> {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().clip(CircleShape))
                    Text("Archiving previous version & saving latest URL to Firestore…", style = MaterialTheme.typography.bodySmall)
                }
                is ApkUploadState.Published -> {
                    Surface(color = VaidyaSuccessContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Published ${st.release.apkFileName} (Build ${st.release.buildNumber}). Previous versions archived automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = VaidyaSuccessGreen,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                is ApkUploadState.Error -> {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            st.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }
    }
}
