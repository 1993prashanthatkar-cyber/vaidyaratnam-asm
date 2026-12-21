package com.example.util

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

data class PreviousVersionEntry(
    val versionName: String,
    val buildNumber: Int,
    val lastUpdatedDate: String,
    val apkFileName: String,
    val apkFileSizeBytes: Long,
    val whatsNew: List<String> = emptyList()
)

data class ReleaseVersionInfo(
    val appName: String,
    val versionName: String,
    val buildNumber: Int,
    val lastUpdatedDate: String,
    val apkFileName: String,
    val apkFileSizeBytes: Long,
    val sha256: String,
    val downloadUrl: String,
    val whatsNew: List<String>,
    val isLatest: Boolean = true,
    val previousVersions: List<PreviousVersionEntry> = emptyList(),
    val isFromRemoteManifest: Boolean = false
)

data class ApkIntegrityResult(
    val fileName: String,
    val actualSizeBytes: Long,
    val actualSha256: String,
    val sizeMatches: Boolean,
    val sha256Matches: Boolean
) {
    val isFullyVerified: Boolean get() = sizeMatches && sha256Matches
}

sealed class ApkDownloadState {
    data object Idle : ApkDownloadState()
    data object Checking : ApkDownloadState()
    data class Downloading(
        val percent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : ApkDownloadState()
    data class Verifying(val fileName: String) : ApkDownloadState()
    data class VerifiedComplete(
        val fileName: String,
        val sizeDisplay: String,
        val sha256Prefix: String,
        val verified: Boolean,
        val note: String
    ) : ApkDownloadState()
    data class LocalShareReady(
        val fileName: String,
        val sizeDisplay: String,
        val sha256Prefix: String
    ) : ApkDownloadState()
    data class Error(val message: String) : ApkDownloadState()
}

sealed class ApkActionResult {
    data class DownloadStarted(val fileName: String, val targetUrl: String, val downloadId: Long = -1L) : ApkActionResult()
    data class LocalShareReady(val fileName: String, val sizeDisplay: String, val sha256: String = "") : ApkActionResult()
    data class Error(val message: String) : ApkActionResult()
}

object AppReleaseManager {

    const val APP_DISPLAY_NAME = "Vaidyaratnam ASM"

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "Unknown"
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            val kb = bytes.toDouble() / 1024.0
            String.format(Locale.US, "%.0f KB", kb)
        }
    }

    fun permanentLatestUrl(baseUrl: String = BuildConfig.HOSTING_BASE_URL): String {
        val clean = baseUrl.trim().trimEnd('/')
        return if (clean.startsWith("https://", ignoreCase = true)) "$clean/latest.apk" else ""
    }

    fun manifestUrl(baseUrl: String = BuildConfig.HOSTING_BASE_URL): String {
        val clean = baseUrl.trim().trimEnd('/')
        return if (clean.startsWith("https://", ignoreCase = true)) "$clean/latest/release-manifest.json" else ""
    }

    fun loadCurrentReleaseInfo(context: Context): ReleaseVersionInfo {
        val manifestInfo = runCatching {
            val raw = context.assets.open("release_manifest.json").bufferedReader().use { it.readText() }
            parseReleaseManifestJson(raw)
        }.getOrNull()

        val installedApkSize = runCatching {
            val sourceDir = context.applicationInfo?.sourceDir
            if (!sourceDir.isNullOrBlank()) {
                val f = File(sourceDir)
                if (f.exists() && f.length() > 0L) f.length() else 0L
            } else 0L
        }.getOrDefault(0L)

        val defaultWhatsNew = BuildConfig.WHATS_NEW
            .split("|")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf("Latest stable build of Vaidyaratnam ASM.") }

        if (manifestInfo != null && manifestInfo.buildNumber >= BuildConfig.VERSION_CODE) {
            val resolvedSize = if (manifestInfo.apkFileSizeBytes > 0L) manifestInfo.apkFileSizeBytes else installedApkSize
            val resolvedUrl = manifestInfo.downloadUrl.ifBlank { BuildConfig.LATEST_APK_URL }
            return manifestInfo.copy(
                appName = APP_DISPLAY_NAME,
                apkFileSizeBytes = resolvedSize,
                downloadUrl = resolvedUrl,
                isLatest = true
            )
        }

        return ReleaseVersionInfo(
            appName = APP_DISPLAY_NAME,
            versionName = BuildConfig.VERSION_NAME,
            buildNumber = BuildConfig.VERSION_CODE,
            lastUpdatedDate = BuildConfig.BUILD_DATE,
            apkFileName = BuildConfig.APK_FILE_NAME,
            apkFileSizeBytes = installedApkSize,
            sha256 = "",
            downloadUrl = BuildConfig.LATEST_APK_URL,
            whatsNew = defaultWhatsNew,
            isLatest = true,
            previousVersions = manifestInfo?.previousVersions.orEmpty()
        )
    }

    suspend fun fetchRemoteLatestManifest(
        baseUrl: String = BuildConfig.HOSTING_BASE_URL
    ): ReleaseVersionInfo? = withContext(Dispatchers.IO) {
        val urlStr = manifestUrl(baseUrl)
        if (!isVerifiedHttpsDownloadUrl(urlStr)) return@withContext null
        runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                useCaches = false
                setRequestProperty("Cache-Control", "no-cache")
            }
            try {
                if (conn.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                parseReleaseManifestJson(body).copy(isFromRemoteManifest = true)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    fun parseReleaseManifestJson(json: String): ReleaseVersionInfo {
        val obj = JSONObject(json)
        val whatsNewArr = obj.optJSONArray("whatsNew")
        val notes = buildList {
            if (whatsNewArr != null) {
                for (i in 0 until whatsNewArr.length()) {
                    val item = whatsNewArr.optString(i).trim()
                    if (item.isNotEmpty()) add(item)
                }
            }
        }
        val prevArr = obj.optJSONArray("previousVersions")
        val previous = buildList {
            if (prevArr != null) {
                for (i in 0 until prevArr.length()) {
                    val p = prevArr.optJSONObject(i) ?: continue
                    val pNotesArr = p.optJSONArray("whatsNew")
                    val pNotes = buildList {
                        if (pNotesArr != null) {
                            for (j in 0 until pNotesArr.length()) {
                                val line = pNotesArr.optString(j).trim()
                                if (line.isNotEmpty()) add(line)
                            }
                        }
                    }
                    add(
                        PreviousVersionEntry(
                            versionName = p.optString("versionName", "1.0.0"),
                            buildNumber = p.optInt("buildNumber", 1),
                            lastUpdatedDate = p.optString("lastUpdatedDate", ""),
                            apkFileName = p.optString("apkFileName", ""),
                            apkFileSizeBytes = p.optLong("apkFileSizeBytes", 0L),
                            whatsNew = pNotes
                        )
                    )
                }
            }
        }
        val versionName = obj.optString("versionName", BuildConfig.VERSION_NAME)
        return ReleaseVersionInfo(
            appName = obj.optString("appName", APP_DISPLAY_NAME),
            versionName = versionName,
            buildNumber = obj.optInt("buildNumber", BuildConfig.VERSION_CODE),
            lastUpdatedDate = obj.optString("lastUpdatedDate", BuildConfig.BUILD_DATE),
            apkFileName = obj.optString("apkFileName", "Vaidyaratnam_ASM_v$versionName.apk"),
            apkFileSizeBytes = obj.optLong("apkFileSizeBytes", 0L),
            sha256 = obj.optString("sha256", ""),
            downloadUrl = obj.optString("downloadUrl", ""),
            whatsNew = notes,
            isLatest = obj.optBoolean("isLatest", true),
            previousVersions = previous
        )
    }

    fun isVerifiedHttpsDownloadUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("https://", ignoreCase = true) && !trimmed.contains(" ")
    }

    fun verifyApkIntegrity(
        file: File,
        expectedSizeBytes: Long,
        expectedSha256: String
    ): ApkIntegrityResult {
        val actualSize = if (file.exists()) file.length() else 0L
        val actualHash = if (file.exists() && actualSize > 0L) computeSha256(file) else ""
        val sizeMatches = expectedSizeBytes <= 0L || actualSize == expectedSizeBytes
        val shaMatches = expectedSha256.isBlank() || actualHash.equals(expectedSha256.trim(), ignoreCase = true)
        return ApkIntegrityResult(
            fileName = file.name,
            actualSizeBytes = actualSize,
            actualSha256 = actualHash,
            sizeMatches = sizeMatches,
            sha256Matches = shaMatches
        )
    }

    fun triggerLatestApkAction(context: Context, info: ReleaseVersionInfo): ApkActionResult {
        val cleanFileName = info.apkFileName.ifBlank { "Vaidyaratnam_ASM_v${info.versionName}.apk" }
        val url = info.downloadUrl.trim()

        if (isVerifiedHttpsDownloadUrl(url)) {
            return runCatching {
                val request = DownloadManager.Request(Uri.parse(url))
                    .setTitle("${info.appName} v${info.versionName}")
                    .setDescription("Downloading latest stable APK (Build ${info.buildNumber})")
                    .setMimeType("application/vnd.android.package-archive")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(
                        Environment.DIRECTORY_DOWNLOADS,
                        cleanFileName
                    )
                val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                val downloadId = dm.enqueue(request)
                ApkActionResult.DownloadStarted(cleanFileName, url, downloadId)
            }.getOrElse {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    ApkActionResult.DownloadStarted(cleanFileName, url, -1L)
                }.getOrElse { err ->
                    ApkActionResult.Error("Unable to start APK download: ${err.localizedMessage ?: "Unknown error"}")
                }
            }
        }

        // Fallback when permanent HTTPS hosting URL is not yet deployed: export the verified local APK copy
        return runCatching {
            val sourcePath = context.applicationInfo?.sourceDir
                ?: return ApkActionResult.Error("APK source file is not available in this environment.")
            val srcFile = File(sourcePath)
            if (!srcFile.exists() || srcFile.length() <= 0L) {
                return ApkActionResult.Error("Verified APK file could not be read from device.")
            }
            val exportDir = File(context.cacheDir, "apk_exports").apply { mkdirs() }
            exportDir.listFiles()?.forEach { existing ->
                if (existing.name != cleanFileName) existing.delete()
            }
            val targetFile = File(exportDir, cleanFileName)
            srcFile.copyTo(targetFile, overwrite = true)
            val sha = computeSha256(targetFile)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                targetFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "${info.appName} v${info.versionName} (Build ${info.buildNumber})")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Latest stable APK: $cleanFileName (${formatFileSize(targetFile.length())}) • SHA-256: ${sha.take(16)}"
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(shareIntent, "Save or Share $cleanFileName").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            ApkActionResult.LocalShareReady(cleanFileName, formatFileSize(targetFile.length()), sha)
        }.getOrElse { err ->
            ApkActionResult.Error("Could not prepare APK file: ${err.localizedMessage ?: "Unknown error"}")
        }
    }

    fun observeDownloadProgress(
        context: Context,
        downloadId: Long,
        expectedInfo: ReleaseVersionInfo
    ): Flow<ApkDownloadState> = flow {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val cleanFileName = expectedInfo.apkFileName.ifBlank { "Vaidyaratnam_ASM_v${expectedInfo.versionName}.apk" }
        var finished = false

        while (!finished) {
            val cursor = dm.query(DownloadManager.Query().setFilterById(downloadId))
            if (cursor == null || !cursor.moveToFirst()) {
                cursor?.close()
                emit(ApkDownloadState.Error("Download was cancelled or could not be found."))
                return@flow
            }
            val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            val localUriStr = cursor.getString(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI))
            cursor.close()

            when (status) {
                DownloadManager.STATUS_PENDING,
                DownloadManager.STATUS_PAUSED,
                DownloadManager.STATUS_RUNNING -> {
                    val effectiveTotal = if (total > 0L) total else expectedInfo.apkFileSizeBytes
                    val pct = if (effectiveTotal > 0L) {
                        ((downloaded.toDouble() / effectiveTotal.toDouble()) * 100.0).toInt().coerceIn(0, 99)
                    } else 0
                    emit(ApkDownloadState.Downloading(pct, downloaded, effectiveTotal))
                }
                DownloadManager.STATUS_SUCCESSFUL -> {
                    finished = true
                    emit(ApkDownloadState.Verifying(cleanFileName))
                    val downloadedFile = localUriStr?.let { runCatching { File(Uri.parse(it).path ?: "") }.getOrNull() }
                        ?.takeIf { it.exists() }
                    if (downloadedFile != null) {
                        val check = verifyApkIntegrity(downloadedFile, expectedInfo.apkFileSizeBytes, expectedInfo.sha256)
                        if (check.isFullyVerified) {
                            emit(
                                ApkDownloadState.VerifiedComplete(
                                    fileName = cleanFileName,
                                    sizeDisplay = formatFileSize(check.actualSizeBytes),
                                    sha256Prefix = check.actualSha256.take(16),
                                    verified = true,
                                    note = "Saved to Downloads/$cleanFileName. Size & SHA-256 verified."
                                )
                            )
                        } else {
                            emit(
                                ApkDownloadState.Error(
                                    "Integrity check failed for $cleanFileName (expected ${formatFileSize(expectedInfo.apkFileSizeBytes)}, got ${formatFileSize(check.actualSizeBytes)}). Please re-download."
                                )
                            )
                        }
                    } else {
                        emit(
                            ApkDownloadState.VerifiedComplete(
                                fileName = cleanFileName,
                                sizeDisplay = formatFileSize(expectedInfo.apkFileSizeBytes),
                                sha256Prefix = expectedInfo.sha256.take(16),
                                verified = false,
                                note = "Download completed to Downloads/$cleanFileName. Tap the notification to install."
                            )
                        )
                    }
                }
                DownloadManager.STATUS_FAILED -> {
                    finished = true
                    emit(ApkDownloadState.Error("APK download failed. Check internet connection and try again."))
                }
            }
            if (!finished) delay(500L)
        }
    }.flowOn(Dispatchers.IO)

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
