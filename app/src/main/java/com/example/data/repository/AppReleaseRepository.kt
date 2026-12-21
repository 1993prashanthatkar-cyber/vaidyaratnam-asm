package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.Keep
import com.example.BuildConfig
import com.example.R
import com.example.util.AppReleaseManager
import com.example.util.PreviousVersionEntry
import com.example.util.ReleaseVersionInfo
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Keep
@IgnoreExtraProperties
data class FirestoreAppRelease(
    val id: String = "",
    val appName: String = AppReleaseManager.APP_DISPLAY_NAME,
    val versionName: String = "",
    val buildNumber: Int = 0,
    val apkFileName: String = "",
    val storagePath: String = "",
    val downloadUrl: String = "",
    val apkFileSizeBytes: Long = 0L,
    val sha256: String = "",
    val whatsNew: List<String> = emptyList(),
    val lastUpdatedDate: String = "",
    val isLatest: Boolean = false,
    val uploadedByUid: String = "",
    val uploadedByEmail: String = "",
    val createdAtMillis: Long = 0L
)

data class PickedApkFile(
    val displayName: String,
    val tempFile: File,
    val sizeBytes: Long,
    val sha256: String
)

sealed class ApkUploadState {
    data object Idle : ApkUploadState()
    data class Preparing(val message: String) : ApkUploadState()
    data class Uploading(val percent: Int, val transferredBytes: Long, val totalBytes: Long) : ApkUploadState()
    data object SavingMetadata : ApkUploadState()
    data class Published(val release: FirestoreAppRelease) : ApkUploadState()
    data class Error(val message: String) : ApkUploadState()
}

class AppReleaseRepository(
    private val context: Context,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    ),
    private val storage: FirebaseStorage = FirebaseStorage.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {

    companion object {
        const val COLLECTION_APP_RELEASES = "app_releases"
        const val STORAGE_FOLDER = "apk_releases"
        const val MAX_APK_BYTES = 150L * 1024L * 1024L // 150 MB
        private val VERSION_REGEX = Regex("^[0-9]+\\.[0-9]+\\.[0-9]+$")
        private val APK_NAME_REGEX = Regex("^Vaidyaratnam_ASM_v[0-9]+\\.[0-9]+\\.[0-9]+\\.apk$")

        fun canonicalApkFileName(versionName: String): String =
            "Vaidyaratnam_ASM_v${versionName.trim()}.apk"

        fun releaseDocId(versionName: String, buildNumber: Int): String =
            "v${versionName.trim().replace(".", "_")}_b$buildNumber"

        fun isValidVersionName(versionName: String): Boolean =
            VERSION_REGEX.matches(versionName.trim())

        fun suggestNextVersion(currentVersion: String): String {
            val parts = currentVersion.trim().split(".")
            if (parts.size != 3) return "1.0.${BuildConfig.VERSION_CODE + 1}"
            val major = parts[0].toIntOrNull() ?: 1
            val minor = parts[1].toIntOrNull() ?: 0
            val patch = (parts[2].toIntOrNull() ?: 0) + 1
            return "$major.$minor.$patch"
        }

        fun toReleaseVersionInfo(releases: List<FirestoreAppRelease>): ReleaseVersionInfo? {
            if (releases.isEmpty()) return null
            val sorted = releases.sortedWith(compareByDescending<FirestoreAppRelease> { it.isLatest }.thenByDescending { it.buildNumber })
            val latest = sorted.first()
            val archived = sorted.drop(1).map { old ->
                PreviousVersionEntry(
                    versionName = old.versionName,
                    buildNumber = old.buildNumber,
                    lastUpdatedDate = old.lastUpdatedDate,
                    apkFileName = old.apkFileName,
                    apkFileSizeBytes = old.apkFileSizeBytes,
                    whatsNew = old.whatsNew
                )
            }
            return ReleaseVersionInfo(
                appName = latest.appName.ifBlank { AppReleaseManager.APP_DISPLAY_NAME },
                versionName = latest.versionName,
                buildNumber = latest.buildNumber,
                lastUpdatedDate = latest.lastUpdatedDate,
                apkFileName = latest.apkFileName,
                apkFileSizeBytes = latest.apkFileSizeBytes,
                sha256 = latest.sha256,
                downloadUrl = latest.downloadUrl,
                whatsNew = latest.whatsNew.ifEmpty { listOf("Latest stable build of Vaidyaratnam ASM.") },
                isLatest = true,
                previousVersions = archived,
                isFromRemoteManifest = true
            )
        }
    }

    fun observeReleases(): Flow<List<FirestoreAppRelease>> = callbackFlow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val listener = db.collection(COLLECTION_APP_RELEASES)
            .orderBy("buildNumber", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    // Fail safely without disrupting existing app modules.
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snapshot?.documents.orEmpty().mapNotNull { doc ->
                    val data = doc.data ?: return@mapNotNull null
                    val rawNotes = (data["whatsNew"] as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }.orEmpty()
                    FirestoreAppRelease(
                        id = doc.id,
                        appName = data["appName"] as? String ?: AppReleaseManager.APP_DISPLAY_NAME,
                        versionName = data["versionName"] as? String ?: "",
                        buildNumber = (data["buildNumber"] as? Number)?.toInt() ?: 0,
                        apkFileName = data["apkFileName"] as? String ?: "",
                        storagePath = data["storagePath"] as? String ?: "",
                        downloadUrl = data["downloadUrl"] as? String ?: "",
                        apkFileSizeBytes = (data["apkFileSizeBytes"] as? Number)?.toLong() ?: 0L,
                        sha256 = data["sha256"] as? String ?: "",
                        whatsNew = rawNotes,
                        lastUpdatedDate = data["lastUpdatedDate"] as? String ?: "",
                        isLatest = data["isLatest"] as? Boolean ?: false,
                        uploadedByUid = data["uploadedByUid"] as? String ?: "",
                        uploadedByEmail = data["uploadedByEmail"] as? String ?: "",
                        createdAtMillis = (data["createdAtMillis"] as? Number)?.toLong() ?: 0L
                    )
                }
                trySend(list)
            }
        awaitClose { listener.remove() }
    }

    suspend fun inspectPickedApk(uri: Uri): Result<PickedApkFile> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            var displayName = "selected.apk"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = c.getString(idx)
                        if (!name.isNullOrBlank()) displayName = name
                    }
                }
            }

            val uploadDir = File(context.cacheDir, "apk_uploads").apply { mkdirs() }
            val tempFile = File(uploadDir, "staging_${System.currentTimeMillis()}.apk")
            resolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_APK_BYTES) {
                            tempFile.delete()
                            return@withContext Result.failure(IllegalArgumentException("APK exceeds 150 MB limit."))
                        }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: return@withContext Result.failure(IllegalStateException("Unable to read selected APK file."))

            if (tempFile.length() <= 4L) {
                tempFile.delete()
                return@withContext Result.failure(IllegalArgumentException("Selected file is empty or invalid."))
            }

            // Verify APK/ZIP magic bytes (PK\x03\x04) so non-APK files are rejected before upload.
            val header = ByteArray(4)
            tempFile.inputStream().use { it.read(header) }
            val isZip = header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() &&
                header[2] == 0x03.toByte() && header[3] == 0x04.toByte()
            if (!isZip || !displayName.endsWith(".apk", ignoreCase = true)) {
                tempFile.delete()
                return@withContext Result.failure(IllegalArgumentException("Please select a valid Android .apk file."))
            }

            val sha256 = AppReleaseManager.computeSha256(tempFile)
            Result.success(
                PickedApkFile(
                    displayName = displayName,
                    tempFile = tempFile,
                    sizeBytes = tempFile.length(),
                    sha256 = sha256
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadAndPublishApk(
        picked: PickedApkFile,
        versionName: String,
        buildNumber: Int,
        whatsNewLines: List<String>,
        existingReleases: List<FirestoreAppRelease>,
        onProgress: (ApkUploadState) -> Unit
    ): Result<FirestoreAppRelease> = withContext(Dispatchers.IO) {
        try {
            val user = auth.currentUser
                ?: return@withContext Result.failure(IllegalStateException("Sign in as ASM Admin to upload APKs."))
            val email = user.email?.trim()?.lowercase(Locale.US).orEmpty()
            if (email != com.example.data.model.ASM_ADMIN_EMAIL.lowercase(Locale.US)) {
                return@withContext Result.failure(SecurityException("Only ASM Admin can upload and publish APK releases."))
            }

            val cleanVersion = versionName.trim()
            if (!isValidVersionName(cleanVersion)) {
                return@withContext Result.failure(IllegalArgumentException("Use format X.Y.Z (for example 1.0.3)."))
            }
            if (buildNumber < 1) {
                return@withContext Result.failure(IllegalArgumentException("Build number must be 1 or greater."))
            }
            if (!picked.tempFile.exists() || picked.sizeBytes <= 0L || picked.sizeBytes > MAX_APK_BYTES) {
                return@withContext Result.failure(IllegalArgumentException("APK file is missing or exceeds 150 MB."))
            }

            val apkFileName = canonicalApkFileName(cleanVersion)
            if (!APK_NAME_REGEX.matches(apkFileName)) {
                return@withContext Result.failure(IllegalArgumentException("Invalid APK filename format."))
            }
            val storagePath = "$STORAGE_FOLDER/$apkFileName"
            val docId = releaseDocId(cleanVersion, buildNumber)
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val notes = whatsNewLines.map { it.trim() }.filter { it.isNotEmpty() }.take(30)
                .ifEmpty { listOf("Updated stable release v$cleanVersion (Build $buildNumber).") }

            // 1. Upload APK to Firebase Storage
            val ref = storage.reference.child(storagePath)
            val metadata = StorageMetadata.Builder()
                .setContentType("application/vnd.android.package-archive")
                .setCustomMetadata("versionName", cleanVersion)
                .setCustomMetadata("buildNumber", buildNumber.toString())
                .setCustomMetadata("sha256", picked.sha256)
                .build()

            onProgress(ApkUploadState.Uploading(0, 0L, picked.sizeBytes))
            val uploadTask = ref.putFile(Uri.fromFile(picked.tempFile), metadata)
            uploadTask.addOnProgressListener { snap ->
                val total = if (snap.totalByteCount > 0L) snap.totalByteCount else picked.sizeBytes
                val pct = if (total > 0L) ((snap.bytesTransferred.toDouble() / total) * 100.0).toInt().coerceIn(0, 99) else 0
                onProgress(ApkUploadState.Uploading(pct, snap.bytesTransferred, total))
            }
            uploadTask.await()

            // 2. Retrieve verified HTTPS download URL
            val downloadUrl = ref.downloadUrl.await().toString()
            if (!AppReleaseManager.isVerifiedHttpsDownloadUrl(downloadUrl)) {
                return@withContext Result.failure(IllegalStateException("Firebase Storage did not return a valid HTTPS URL."))
            }

            // 3. Archive previous releases & save new latest release atomically in Firestore
            onProgress(ApkUploadState.SavingMetadata)
            val newRelease = FirestoreAppRelease(
                id = docId,
                appName = AppReleaseManager.APP_DISPLAY_NAME,
                versionName = cleanVersion,
                buildNumber = buildNumber,
                apkFileName = apkFileName,
                storagePath = storagePath,
                downloadUrl = downloadUrl,
                apkFileSizeBytes = picked.sizeBytes,
                sha256 = picked.sha256,
                whatsNew = notes,
                lastUpdatedDate = today,
                isLatest = true,
                uploadedByUid = user.uid,
                uploadedByEmail = email,
                createdAtMillis = System.currentTimeMillis()
            )

            val batch = db.batch()
            existingReleases.filter { it.isLatest && it.id != docId }.forEach { old ->
                batch.update(db.collection(COLLECTION_APP_RELEASES).document(old.id), "isLatest", false)
            }
            val payload = hashMapOf(
                "appName" to newRelease.appName,
                "versionName" to newRelease.versionName,
                "buildNumber" to newRelease.buildNumber,
                "apkFileName" to newRelease.apkFileName,
                "storagePath" to newRelease.storagePath,
                "downloadUrl" to newRelease.downloadUrl,
                "apkFileSizeBytes" to newRelease.apkFileSizeBytes,
                "sha256" to newRelease.sha256,
                "whatsNew" to newRelease.whatsNew,
                "lastUpdatedDate" to newRelease.lastUpdatedDate,
                "isLatest" to true,
                "uploadedByUid" to newRelease.uploadedByUid,
                "uploadedByEmail" to newRelease.uploadedByEmail,
                "createdAtMillis" to newRelease.createdAtMillis
            )
            batch.set(db.collection(COLLECTION_APP_RELEASES).document(docId), payload)
            batch.commit().await()

            picked.tempFile.delete()
            onProgress(ApkUploadState.Published(newRelease))
            Result.success(newRelease)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val friendly = when {
                e.message?.contains("Object does not exist", ignoreCase = true) == true ||
                    e.message?.contains("bucket", ignoreCase = true) == true ->
                    "Firebase Storage bucket is not active yet. Enable Storage in Firebase Console and deploy storage.rules."
                e.message?.contains("permission", ignoreCase = true) == true ||
                    e.message?.contains("not authorized", ignoreCase = true) == true ->
                    "Permission denied. Ensure you are signed in as ASM Admin and storage.rules / firestore.rules are deployed."
                else -> e.localizedMessage ?: "Failed to upload APK release."
            }
            onProgress(ApkUploadState.Error(friendly))
            Result.failure(Exception(friendly, e))
        }
    }

    suspend fun deleteArchivedRelease(release: FirestoreAppRelease): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val user = auth.currentUser
                ?: return@withContext Result.failure(IllegalStateException("Authentication required."))
            val email = user.email?.trim()?.lowercase(Locale.US).orEmpty()
            if (email != com.example.data.model.ASM_ADMIN_EMAIL.lowercase(Locale.US)) {
                return@withContext Result.failure(SecurityException("Only ASM Admin can delete archived releases."))
            }
            if (release.isLatest) {
                return@withContext Result.failure(IllegalStateException("Cannot delete the active latest release. Upload a newer version first."))
            }
            db.collection(COLLECTION_APP_RELEASES).document(release.id).delete().await()
            if (release.storagePath.startsWith("$STORAGE_FOLDER/")) {
                runCatching { storage.reference.child(release.storagePath).delete().await() }
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
