package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.repository.AppReleaseRepository
import com.example.data.repository.FirestoreAppRelease
import com.example.ui.theme.VaidyaInfoBlue
import com.example.ui.theme.VaidyaInfoContainer
import com.example.ui.theme.VaidyaSuccessContainer
import com.example.ui.theme.VaidyaSuccessGreen
import com.example.ui.theme.VaidyaWarningAmber
import com.example.ui.theme.VaidyaWarningContainer
import com.example.util.ApkActionResult
import com.example.util.ApkDownloadState
import com.example.util.AppReleaseManager
import com.example.util.ReleaseVersionInfo
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadLatestAppScreen(
    onBack: () -> Unit,
    releaseInfoOverride: ReleaseVersionInfo? = null,
    onDownloadClicked: ((ReleaseVersionInfo) -> ApkActionResult)? = null,
    isAdmin: Boolean = false,
    firestoreReleases: List<FirestoreAppRelease> = emptyList(),
    releaseRepository: AppReleaseRepository? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val firestoreLatest = remember(firestoreReleases) {
        AppReleaseRepository.toReleaseVersionInfo(firestoreReleases)
    }
    val localInfo = remember(releaseInfoOverride) {
        releaseInfoOverride ?: AppReleaseManager.loadCurrentReleaseInfo(context)
    }
    var remoteFallbackInfo by remember { mutableStateOf<ReleaseVersionInfo?>(null) }
    val releaseInfo = when {
        releaseInfoOverride != null -> releaseInfoOverride
        firestoreLatest != null -> firestoreLatest
        remoteFallbackInfo != null && (remoteFallbackInfo?.buildNumber ?: 0) >= localInfo.buildNumber -> remoteFallbackInfo!!
        else -> localInfo
    }
    var downloadState by remember { mutableStateOf<ApkDownloadState>(ApkDownloadState.Idle) }
    var showPreviousVersions by remember { mutableStateOf(false) }

    // Fallback check against Firebase Hosting manifest only if Firestore has no release yet.
    LaunchedEffect(releaseInfoOverride, firestoreLatest) {
        if (releaseInfoOverride == null && firestoreLatest == null) {
            remoteFallbackInfo = AppReleaseManager.fetchRemoteLatestManifest()
        }
    }

    val isHostingLive = AppReleaseManager.isVerifiedHttpsDownloadUrl(releaseInfo.downloadUrl)
    val updateAvailable = releaseInfo.buildNumber > BuildConfig.VERSION_CODE && isHostingLive
    val isBusy = downloadState is ApkDownloadState.Checking ||
        downloadState is ApkDownloadState.Downloading ||
        downloadState is ApkDownloadState.Verifying

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Download Latest App",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("download_screen_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Single Clear Latest App Card
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("download_latest_hero_card"),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White,
                                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                                modifier = Modifier.size(64.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.vaidyaratnam_icon_fg),
                                    contentDescription = "Vaidyaratnam ASM App Icon",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.clip(RoundedCornerShape(16.dp))
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Surface(
                                    color = if (updateAvailable) VaidyaInfoContainer else VaidyaSuccessContainer,
                                    shape = CircleShape
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Verified,
                                            contentDescription = "Latest Stable Version",
                                            tint = if (updateAvailable) VaidyaInfoBlue else VaidyaSuccessGreen,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = if (updateAvailable) "UPDATE AVAILABLE" else "LATEST STABLE",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (updateAvailable) VaidyaInfoBlue else VaidyaSuccessGreen
                                        )
                                    }
                                }
                                Text(
                                    text = releaseInfo.appName,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Version v${releaseInfo.versionName} • Build ${releaseInfo.buildNumber}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Current vs Latest Available Comparison
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ReleaseMetaCell(
                                label = "Current App Version",
                                value = "v${BuildConfig.VERSION_NAME} (B${BuildConfig.VERSION_CODE})",
                                modifier = Modifier.weight(1f).testTag("current_app_version_cell")
                            )
                            ReleaseMetaCell(
                                label = "Latest Available",
                                value = "v${releaseInfo.versionName} (B${releaseInfo.buildNumber})",
                                modifier = Modifier.weight(1f).testTag("latest_app_version_cell")
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ReleaseMetaCell("Version Number", "v${releaseInfo.versionName}", Modifier.weight(1f))
                            ReleaseMetaCell("Build Number", "Build ${releaseInfo.buildNumber}", Modifier.weight(1f))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ReleaseMetaCell("Last Updated", releaseInfo.lastUpdatedDate, Modifier.weight(1f))
                            ReleaseMetaCell("APK File Size", AppReleaseManager.formatFileSize(releaseInfo.apkFileSizeBytes), Modifier.weight(1f))
                        }

                        // Clean Versioned File Name & Hosting Status
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "APK FILE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = releaseInfo.apkFileName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("download_latest_filename")
                                )
                                if (releaseInfo.sha256.isNotBlank()) {
                                    Text(
                                        text = "SHA-256: ${releaseInfo.sha256.take(16)}…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = if (isHostingLive) {
                                        if (firestoreLatest != null) {
                                            "Synced from Firestore & Firebase Storage • Direct Download Ready"
                                        } else {
                                            "Hosted over HTTPS • Direct Download Ready"
                                        }
                                    } else {
                                        "Firebase Storage APK not uploaded yet • Exporting verified local APK"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isHostingLive) VaidyaSuccessGreen else VaidyaWarningAmber,
                                    modifier = Modifier.testTag("download_hosting_status")
                                )
                            }
                        }

                        // What's New Section
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.NewReleases,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "What's New in v${releaseInfo.versionName}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                releaseInfo.whatsNew.forEach { note ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = VaidyaSuccessGreen,
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .size(16.dp)
                                        )
                                        Text(
                                            text = note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        // ONE Large Primary Download Button
                        Button(
                            onClick = {
                                val result = onDownloadClicked?.invoke(releaseInfo)
                                    ?: AppReleaseManager.triggerLatestApkAction(context, releaseInfo)
                                when (result) {
                                    is ApkActionResult.DownloadStarted -> {
                                        if (result.downloadId > 0L) {
                                            downloadState = ApkDownloadState.Downloading(0, 0L, releaseInfo.apkFileSizeBytes)
                                            scope.launch {
                                                AppReleaseManager.observeDownloadProgress(context, result.downloadId, releaseInfo)
                                                    .collect { state -> downloadState = state }
                                            }
                                        } else {
                                            downloadState = ApkDownloadState.VerifiedComplete(
                                                fileName = result.fileName,
                                                sizeDisplay = AppReleaseManager.formatFileSize(releaseInfo.apkFileSizeBytes),
                                                sha256Prefix = releaseInfo.sha256.take(16),
                                                verified = false,
                                                note = "Downloading ${result.fileName} via browser."
                                            )
                                        }
                                    }
                                    is ApkActionResult.LocalShareReady -> {
                                        downloadState = ApkDownloadState.LocalShareReady(
                                            fileName = result.fileName,
                                            sizeDisplay = result.sizeDisplay,
                                            sha256Prefix = result.sha256.take(16)
                                        )
                                    }
                                    is ApkActionResult.Error -> {
                                        downloadState = ApkDownloadState.Error(result.message)
                                    }
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("download_latest_apk_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(
                                Icons.Filled.Download,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "DOWNLOAD LATEST APK",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        // Live Progress / Verification Feedback
                        when (val st = downloadState) {
                            ApkDownloadState.Idle -> Unit
                            ApkDownloadState.Checking -> {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().clip(CircleShape))
                                Text("Checking latest stable version…", style = MaterialTheme.typography.bodySmall)
                            }
                            is ApkDownloadState.Downloading -> {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("download_progress_section")) {
                                    LinearProgressIndicator(
                                        progress = { (st.percent / 100f).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Downloading ${st.percent}% • ${AppReleaseManager.formatFileSize(st.downloadedBytes)} / ${AppReleaseManager.formatFileSize(st.totalBytes)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            is ApkDownloadState.Verifying -> {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().clip(CircleShape))
                                Text("Verifying file size & SHA-256 for ${st.fileName}…", style = MaterialTheme.typography.bodySmall)
                            }
                            is ApkDownloadState.VerifiedComplete -> {
                                Surface(
                                    color = VaidyaSuccessContainer,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "${st.note}${if (st.sha256Prefix.isNotBlank()) " (SHA-256: ${st.sha256Prefix}…)" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = VaidyaSuccessGreen,
                                        modifier = Modifier.padding(12.dp).testTag("download_action_feedback")
                                    )
                                }
                            }
                            is ApkDownloadState.LocalShareReady -> {
                                Surface(
                                    color = VaidyaWarningContainer,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Verified ${st.fileName} (${st.sizeDisplay}) is ready to save or share.${if (st.sha256Prefix.isNotBlank()) " SHA-256: ${st.sha256Prefix}…" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(12.dp).testTag("download_action_feedback")
                                    )
                                }
                            }
                            is ApkDownloadState.Error -> {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = st.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(12.dp).testTag("download_action_feedback")
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Only this latest verified release is shown as the main download.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Installation Instructions Card
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("download_install_instructions_card"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Filled.InstallMobile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Installation Instructions",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        InstallStepRow("1", "Tap DOWNLOAD LATEST APK and wait until the verification badge appears.")
                        InstallStepRow("2", "Tap the completed download notification (or open Files → Downloads → ${releaseInfo.apkFileName}).")
                        InstallStepRow("3", "If Android asks, enable 'Allow from this source', then tap Update / Install. All Firebase data stays safe.")
                    }
                }

                // Clearly Separated, Collapsed Previous Versions Section (No competing download links)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showPreviousVersions = !showPreviousVersions }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("previous_versions_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Filled.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Previous Versions (${releaseInfo.previousVersions.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Icon(
                                if (showPreviousVersions) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (showPreviousVersions) "Collapse" else "Expand",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AnimatedVisibility(visible = showPreviousVersions) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                                if (releaseInfo.previousVersions.isEmpty()) {
                                    Text(
                                        text = "No older versions archived.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    releaseInfo.previousVersions.forEach { old ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "v${old.versionName} (Build ${old.buildNumber}) • ${old.lastUpdatedDate}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "${old.apkFileName} • ${AppReleaseManager.formatFileSize(old.apkFileSizeBytes)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                shape = CircleShape
                                            ) {
                                                Text(
                                                    text = "Previous Version",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                            if (isAdmin && releaseRepository != null) {
                                                val matchDoc = firestoreReleases.firstOrNull {
                                                    !it.isLatest && it.versionName == old.versionName && it.buildNumber == old.buildNumber
                                                }
                                                if (matchDoc != null) {
                                                    IconButton(
                                                        onClick = {
                                                            scope.launch {
                                                                releaseRepository.deleteArchivedRelease(matchDoc)
                                                            }
                                                        }
                                                    ) {
                                                        Icon(
                                                            Icons.Filled.DeleteOutline,
                                                            contentDescription = "Delete archived version v${old.versionName}",
                                                            tint = MaterialTheme.colorScheme.error
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ASM Admin-Only APK Upload & Version Management Section
                if (isAdmin) {
                    AdminApkManagerCard(
                        existingReleases = firestoreReleases,
                        repository = releaseRepository
                    )
                }
            }
        }
    }
}

@Composable
private fun InstallStepRow(number: String, text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = CircleShape,
            modifier = Modifier.size(22.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ReleaseMetaCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
