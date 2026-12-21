package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.model.MrFilterOption
import com.example.data.model.MrStaff
import com.example.data.model.UserProfile
import com.example.data.repository.AppReleaseRepository
import com.example.data.repository.FirestoreAppRelease
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DownloadLatestAppScreen
import com.example.ui.theme.VaidyaratnamTheme
import com.example.util.ApkActionResult
import com.example.util.AppReleaseManager
import com.example.util.PreviousVersionEntry
import com.example.util.ReleaseVersionInfo
import com.example.viewmodel.DashboardMetrics
import com.example.viewmodel.MrPerformanceSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class DownloadLatestAppUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleInfo = ReleaseVersionInfo(
        appName = "Vaidyaratnam ASM",
        versionName = "1.0.2",
        buildNumber = 2,
        lastUpdatedDate = "2026-12-20",
        apkFileName = "Vaidyaratnam_ASM_v1.0.2.apk",
        apkFileSizeBytes = 31961410L,
        sha256 = "27bc9cacc747173d8e12e251085d1b23337e2badfd23a40de9d5fd2d25da8ffc",
        downloadUrl = "",
        whatsNew = listOf(
            "Redesigned Red & White dashboard",
            "Simplified single-button APK download"
        ),
        isLatest = true,
        previousVersions = listOf(
            PreviousVersionEntry(
                versionName = "1.0.1",
                buildNumber = 1,
                lastUpdatedDate = "2026-12-19",
                apkFileName = "Vaidyaratnam_ASM_v1.0.1.apk",
                apkFileSizeBytes = 30761217L
            )
        )
    )

    @Test
    fun downloadLatestAppScreen_showsAllMetadataAndSingleDownloadButton() {
        var clickedInfo: ReleaseVersionInfo? = null
        composeRule.setContent {
            VaidyaratnamTheme {
                DownloadLatestAppScreen(
                    onBack = {},
                    releaseInfoOverride = sampleInfo,
                    isAdmin = false,
                    onDownloadClicked = { info ->
                        clickedInfo = info
                        ApkActionResult.LocalShareReady(info.apkFileName, AppReleaseManager.formatFileSize(info.apkFileSizeBytes))
                    }
                )
            }
        }

        composeRule.onNodeWithText("Download Latest App").assertIsDisplayed()
        composeRule.onNodeWithText("Vaidyaratnam ASM").assertIsDisplayed()
        composeRule.onNodeWithText("LATEST STABLE").assertIsDisplayed()
        composeRule.onNodeWithTag("current_app_version_cell").assertIsDisplayed()
        composeRule.onNodeWithTag("latest_app_version_cell").assertIsDisplayed()
        composeRule.onNodeWithText("v1.0.2").assertIsDisplayed()
        composeRule.onNodeWithText("Build 2").assertIsDisplayed()
        composeRule.onNodeWithText("2026-12-20").assertIsDisplayed()
        composeRule.onNodeWithText("30.5 MB").assertIsDisplayed()
        composeRule.onNodeWithText("Vaidyaratnam_ASM_v1.0.2.apk").assertIsDisplayed()
        composeRule.onNodeWithText("Redesigned Red & White dashboard").assertIsDisplayed()

        // Admin upload card is strictly hidden for non-admin MR users
        assertTrue(composeRule.onAllNodesWithTag("admin_apk_management_card").fetchSemanticsNodes().isEmpty())

        // Exactly ONE download button
        assertEquals(1, composeRule.onAllNodesWithText("DOWNLOAD LATEST APK").fetchSemanticsNodes().size)

        composeRule.onNodeWithTag("download_latest_apk_button").performScrollTo().performClick()
        assertEquals("Vaidyaratnam_ASM_v1.0.2.apk", clickedInfo?.apkFileName)
        composeRule.onNodeWithTag("download_action_feedback").assertIsDisplayed()

        // Previous Versions starts collapsed, expands cleanly with clear label
        assertTrue(composeRule.onAllNodesWithText("Previous Version").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("previous_versions_toggle").performScrollTo().performClick()
        composeRule.onNodeWithText("Previous Version").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("v1.0.1 (Build 1) • 2026-12-19").performScrollTo().assertIsDisplayed()

        // Installation instructions and hosting status are clearly shown
        composeRule.onNodeWithTag("download_install_instructions_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Installation Instructions").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("download_hosting_status").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun downloadLatestAppScreen_showsAdminUploadCardOnlyForAsmAdmin() {
        val firestoreReleases = listOf(
            FirestoreAppRelease(
                id = "v1_0_3_b3",
                versionName = "1.0.3",
                buildNumber = 3,
                apkFileName = "Vaidyaratnam_ASM_v1.0.3.apk",
                storagePath = "apk_releases/Vaidyaratnam_ASM_v1.0.3.apk",
                downloadUrl = "https://firebasestorage.googleapis.com/v0/b/demo/o/apk_releases%2FVaidyaratnam_ASM_v1.0.3.apk?alt=media",
                apkFileSizeBytes = 32120278L,
                sha256 = "b".repeat(64),
                whatsNew = listOf("Firebase Storage direct download"),
                lastUpdatedDate = "2026-12-21",
                isLatest = true
            ),
            FirestoreAppRelease(
                id = "v1_0_2_b2",
                versionName = "1.0.2",
                buildNumber = 2,
                apkFileName = "Vaidyaratnam_ASM_v1.0.2.apk",
                storagePath = "apk_releases/Vaidyaratnam_ASM_v1.0.2.apk",
                downloadUrl = "https://firebasestorage.googleapis.com/v0/b/demo/o/apk_releases%2FVaidyaratnam_ASM_v1.0.2.apk?alt=media",
                apkFileSizeBytes = 31961410L,
                sha256 = "a".repeat(64),
                whatsNew = listOf("Prior build"),
                lastUpdatedDate = "2026-12-20",
                isLatest = false
            )
        )

        composeRule.setContent {
            VaidyaratnamTheme {
                DownloadLatestAppScreen(
                    onBack = {},
                    isAdmin = true,
                    firestoreReleases = firestoreReleases
                )
            }
        }

        composeRule.onNodeWithText("UPDATE AVAILABLE").assertIsDisplayed()
        composeRule.onNodeWithTag("current_app_version_cell").assertIsDisplayed()
        composeRule.onNodeWithTag("latest_app_version_cell").assertIsDisplayed()
        composeRule.onNodeWithText("Vaidyaratnam_ASM_v1.0.3.apk").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_apk_management_card").performScrollTo().assertIsDisplayed()
        assertEquals(1, composeRule.onAllNodesWithText("DOWNLOAD LATEST APK").fetchSemanticsNodes().size)
    }

    @Test
    fun dashboard_showsUpdateAvailableBannerWhenNewerHttpsReleaseExists() {
        var openedDownloadScreen = false
        val newerRelease = sampleInfo.copy(
            versionName = "1.0.9",
            buildNumber = BuildConfig.VERSION_CODE + 10,
            apkFileName = "Vaidyaratnam_ASM_v1.0.9.apk",
            downloadUrl = "https://firebasestorage.googleapis.com/v0/b/gen-lang-client-0967000526.firebasestorage.app/o/apk_releases%2FVaidyaratnam_ASM_v1.0.9.apk?alt=media"
        )
        val metrics = DashboardMetrics(
            monthKey = "2026-12",
            totalSecondarySales = 10000.0,
            totalSecondaryTarget = 50000.0,
            totalPobAmount = 5000.0,
            totalPobTarget = 20000.0,
            totalDoctorCalls = 2L,
            totalRetailCalls = 1L,
            totalReportsCount = 1,
            totalDoctorsCount = 5,
            totalVisitsCount = 2,
            dayanandSummary = MrPerformanceSummary(MrStaff.DAYANAND, 10000.0, 50000.0, 5000.0, 20000.0, 2L, 1L, 1, 5, 2),
            sureshSummary = MrPerformanceSummary(MrStaff.SURESH, 0.0, 50000.0, 0.0, 20000.0, 0L, 0L, 0, 0, 0),
            dailySalesSeries = emptyList()
        )

        composeRule.setContent {
            VaidyaratnamTheme {
                DashboardScreen(
                    userProfile = UserProfile(userId = "mr1", email = "mr@example.com", name = "Dayanand Hatkar", role = "MR", mrId = MrStaff.DAYANAND.id),
                    metrics = metrics,
                    users = emptyList(),
                    mrAccounts = emptyList(),
                    selectedMonth = "2026-12",
                    selectedMrFilter = MrFilterOption.DAYANAND,
                    recentReports = emptyList(),
                    isSubmitting = false,
                    isGeneratingPdf = false,
                    onChangeMonth = {},
                    onSelectMrFilter = {},
                    onOpenNewReport = {},
                    onOpenNewPob = {},
                    onOpenDoctorCrm = {},
                    onDownloadPdf = {},
                    onSaveTarget = { _, _, _, _, _, _, _ -> },
                    onSaveTeamSettings = { _, _, _, _, _, _, _, _, _, _ -> },
                    onSignOut = {},
                    latestAvailableRelease = newerRelease,
                    onOpenDownloadLatestApp = { openedDownloadScreen = true }
                )
            }
        }

        composeRule.onNodeWithTag("dashboard_update_available_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_update_available_banner").performClick()
        assertTrue(openedDownloadScreen)
    }

    @Test
    fun dashboard_hidesUpdateBannerWhenAlreadyUpToDate() {
        val currentRelease = sampleInfo.copy(
            buildNumber = BuildConfig.VERSION_CODE,
            downloadUrl = "https://firebasestorage.googleapis.com/v0/b/gen-lang-client-0967000526.firebasestorage.app/o/apk_releases%2FVaidyaratnam_ASM_v1.0.2.apk?alt=media"
        )
        val metrics = DashboardMetrics(
            monthKey = "2026-12",
            totalSecondarySales = 0.0,
            totalSecondaryTarget = 50000.0,
            totalPobAmount = 0.0,
            totalPobTarget = 20000.0,
            totalDoctorCalls = 0L,
            totalRetailCalls = 0L,
            totalReportsCount = 0,
            totalDoctorsCount = 0,
            totalVisitsCount = 0,
            dayanandSummary = MrPerformanceSummary(MrStaff.DAYANAND, 0.0, 50000.0, 0.0, 20000.0, 0L, 0L, 0, 0, 0),
            sureshSummary = MrPerformanceSummary(MrStaff.SURESH, 0.0, 50000.0, 0.0, 20000.0, 0L, 0L, 0, 0, 0),
            dailySalesSeries = emptyList()
        )

        composeRule.setContent {
            VaidyaratnamTheme {
                DashboardScreen(
                    userProfile = UserProfile(userId = "mr1", email = "mr@example.com", name = "Dayanand Hatkar", role = "MR", mrId = MrStaff.DAYANAND.id),
                    metrics = metrics,
                    users = emptyList(),
                    mrAccounts = emptyList(),
                    selectedMonth = "2026-12",
                    selectedMrFilter = MrFilterOption.DAYANAND,
                    recentReports = emptyList(),
                    isSubmitting = false,
                    isGeneratingPdf = false,
                    onChangeMonth = {},
                    onSelectMrFilter = {},
                    onOpenNewReport = {},
                    onOpenNewPob = {},
                    onOpenDoctorCrm = {},
                    onDownloadPdf = {},
                    onSaveTarget = { _, _, _, _, _, _, _ -> },
                    onSaveTeamSettings = { _, _, _, _, _, _, _, _, _, _ -> },
                    onSignOut = {},
                    latestAvailableRelease = currentRelease
                )
            }
        }

        assertTrue(composeRule.onAllNodesWithTag("dashboard_update_available_banner").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun appReleaseRepositoryHelpers_mapLatestArchiveAndNaming() {
        assertEquals("Vaidyaratnam_ASM_v1.0.5.apk", AppReleaseRepository.canonicalApkFileName("1.0.5"))
        assertEquals("v1_0_5_b5", AppReleaseRepository.releaseDocId("1.0.5", 5))
        assertEquals("1.0.3", AppReleaseRepository.suggestNextVersion("1.0.2"))
        assertTrue(AppReleaseRepository.isValidVersionName("1.2.10"))
        assertFalse(AppReleaseRepository.isValidVersionName("1.2"))

        val mapped = AppReleaseRepository.toReleaseVersionInfo(
            listOf(
                FirestoreAppRelease(id = "v1_0_2_b2", versionName = "1.0.2", buildNumber = 2, apkFileName = "Vaidyaratnam_ASM_v1.0.2.apk", isLatest = false),
                FirestoreAppRelease(
                    id = "v1_0_3_b3",
                    versionName = "1.0.3",
                    buildNumber = 3,
                    apkFileName = "Vaidyaratnam_ASM_v1.0.3.apk",
                    downloadUrl = "https://firebasestorage.googleapis.com/v0/b/demo/o/v1.0.3.apk?alt=media",
                    isLatest = true,
                    whatsNew = listOf("Storage sync")
                )
            )
        )
        assertNotNull(mapped)
        assertEquals("1.0.3", mapped!!.versionName)
        assertEquals(3, mapped.buildNumber)
        assertEquals(1, mapped.previousVersions.size)
        assertEquals("1.0.2", mapped.previousVersions.first().versionName)
        assertTrue(mapped.isFromRemoteManifest)
    }

    @Test
    fun verifyApkIntegrity_passesForExactMatchAndRejectsMismatch() {
        val tmp = java.io.File.createTempFile("Vaidyaratnam_ASM_test", ".apk")
        try {
            tmp.writeText("verified-apk-bytes")
            val sha = AppReleaseManager.computeSha256(tmp)
            val good = AppReleaseManager.verifyApkIntegrity(tmp, tmp.length(), sha)
            assertTrue(good.isFullyVerified)
            assertTrue(good.sizeMatches)
            assertTrue(good.sha256Matches)

            val badHash = AppReleaseManager.verifyApkIntegrity(tmp, tmp.length(), "0000000000000000")
            assertFalse(badHash.isFullyVerified)
            assertFalse(badHash.sha256Matches)

            val badSize = AppReleaseManager.verifyApkIntegrity(tmp, tmp.length() + 10L, sha)
            assertFalse(badSize.isFullyVerified)
            assertFalse(badSize.sizeMatches)
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun parseReleaseManifestJson_andUrlValidation_workCorrectly() {
        val json = """
            {
              "appName": "Vaidyaratnam ASM",
              "versionName": "1.0.5",
              "buildNumber": 5,
              "lastUpdatedDate": "2026-12-25",
              "apkFileName": "Vaidyaratnam_ASM_v1.0.5.apk",
              "apkFileSizeBytes": 32505856,
              "sha256": "abcdef1234567890",
              "downloadUrl": "https://example.com/Vaidyaratnam_ASM_v1.0.5.apk",
              "whatsNew": ["Bug fixes", "Faster sync"],
              "isLatest": true,
              "previousVersions": [
                {
                  "versionName": "1.0.4",
                  "buildNumber": 4,
                  "lastUpdatedDate": "2026-12-22",
                  "apkFileName": "Vaidyaratnam_ASM_v1.0.4.apk",
                  "apkFileSizeBytes": 31000000
                }
              ]
            }
        """.trimIndent()
        val parsed = AppReleaseManager.parseReleaseManifestJson(json)
        assertEquals("1.0.5", parsed.versionName)
        assertEquals(5, parsed.buildNumber)
        assertEquals("Vaidyaratnam_ASM_v1.0.5.apk", parsed.apkFileName)
        assertEquals("31.0 MB", AppReleaseManager.formatFileSize(parsed.apkFileSizeBytes))
        assertEquals(1, parsed.previousVersions.size)
        assertEquals("1.0.4", parsed.previousVersions.first().versionName)
        assertTrue(AppReleaseManager.isVerifiedHttpsDownloadUrl(parsed.downloadUrl))
        assertFalse(AppReleaseManager.isVerifiedHttpsDownloadUrl("http://insecure.example.com/a.apk"))
        assertFalse(AppReleaseManager.isVerifiedHttpsDownloadUrl(""))
    }
}
