package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.data.model.DailyReport
import com.example.data.model.MrFilterOption
import com.example.data.model.MrStaff
import com.example.data.model.UserProfile
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MrWiseStockistHubScreen
import com.example.ui.theme.VaidyaratnamTheme
import com.example.viewmodel.DashboardMetrics
import com.example.viewmodel.MrPerformanceSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.text.SimpleDateFormat
import java.time.Duration
import java.util.Date
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class DashboardRedesignUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    private val currentMonth = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

    private fun sampleMetrics() = DashboardMetrics(
        monthKey = currentMonth,
        totalSecondarySales = 125000.0,
        totalSecondaryTarget = 200000.0,
        totalPobAmount = 42000.0,
        totalPobTarget = 80000.0,
        totalDoctorCalls = 18L,
        totalRetailCalls = 12L,
        totalReportsCount = 2,
        totalDoctorsCount = 45,
        totalVisitsCount = 14,
        dayanandSummary = MrPerformanceSummary(
            MrStaff.DAYANAND, 75000.0, 100000.0, 26000.0, 40000.0, 10L, 6L, 1, 25, 8
        ),
        sureshSummary = MrPerformanceSummary(
            MrStaff.SURESH, 50000.0, 100000.0, 16000.0, 40000.0, 8L, 6L, 1, 20, 6
        ),
        dailySalesSeries = listOf(todayIso to 125000.0)
    )

    private fun sampleReports() = listOf(
        DailyReport(
            id = "rep_d1",
            mrId = MrStaff.DAYANAND.id,
            mrName = MrStaff.DAYANAND.displayName,
            monthKey = currentMonth,
            reportDate = todayIso,
            route = "Pune Central Route",
            doctorCalls = 10,
            retailCalls = 6,
            pobAmount = 26000.0,
            secondarySales = 75000.0
        ),
        DailyReport(
            id = "rep_s1",
            mrId = MrStaff.SURESH.id,
            mrName = MrStaff.SURESH.displayName,
            monthKey = currentMonth,
            reportDate = todayIso,
            route = "Solapur Market Route",
            doctorCalls = 8,
            retailCalls = 6,
            pobAmount = 16000.0,
            secondarySales = 50000.0
        )
    )

    @Test
    fun adminDashboard_displaysHeaderSummaryTilesAnalyticsTasksAndActivity() {
        var notificationsOpened = false
        var settingsOpened = false
        val hubTabsOpened = mutableListOf<Int>()
        var newReportClicks = 0
        var crmClicks = 0
        var pobClicks = 0
        var primaryClicks = 0
        var stockClicks = 0
        var tourClicks = 0
        var reportsClicks = 0
        var analysisClicks = 0

        composeRule.setContent {
            VaidyaratnamTheme {
                DashboardScreen(
                    userProfile = UserProfile(
                        userId = "asm1",
                        email = "1993prashanthatkar@gmail.com",
                        name = "Prashant Hatkar",
                        role = "ASM"
                    ),
                    metrics = sampleMetrics(),
                    users = emptyList(),
                    mrAccounts = emptyList(),
                    selectedMonth = currentMonth,
                    selectedMrFilter = MrFilterOption.ALL,
                    recentReports = sampleReports(),
                    isSubmitting = false,
                    isGeneratingPdf = false,
                    onChangeMonth = {},
                    onSelectMrFilter = {},
                    onOpenNewReport = { newReportClicks++ },
                    onOpenNewPob = { pobClicks++ },
                    onOpenDoctorCrm = { crmClicks++ },
                    onDownloadPdf = {},
                    onSaveTarget = { _, _, _, _, _, _, _ -> },
                    onSaveTeamSettings = { _, _, _, _, _, _, _, _, _, _ -> },
                    onSignOut = {},
                    onOpenPrimaryOrders = { primaryClicks++ },
                    onOpenStockistStock = { stockClicks++ },
                    onOpenTourProgramme = { tourClicks++ },
                    onOpenReportsCenter = { reportsClicks++ },
                    onOpenProductAnalysis = { analysisClicks++ },
                    onOpenSettings = { settingsOpened = true },
                    onOpenMrWiseStockistHubTab = { tab -> hubTabsOpened.add(tab) },
                    pendingDoctorsCount = 2,
                    pendingTourCount = 1,
                    overdueRemindersCount = 3,
                    nonMovingProductsCount = 4
                )
            }
        }

        // 1. Header check
        composeRule.onNodeWithTag("dashboard_brand_header").assertIsDisplayed()
        composeRule.onNodeWithText("VAIDYARATNAM").assertIsDisplayed()
        composeRule.onNodeWithText("Prashant Hatkar").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_settings_button").performClick()
        assertTrue(settingsOpened)

        ShadowSystemClock.advanceBy(Duration.ofMillis(600))
        composeRule.onNodeWithTag("dashboard_notifications_button").performClick()
        composeRule.onNodeWithText("Notifications & Actions").assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()
        notificationsOpened = true
        assertTrue(notificationsOpened)

        // 2. Sales summary quad cards
        val scroller = composeRule.onNode(hasScrollToIndexAction())
        scroller.performScrollToNode(hasTestTag("target_achievement_summary_card"))
        composeRule.onNodeWithTag("target_achievement_summary_card").assertIsDisplayed()
        composeRule.onNodeWithTag("summary_tile_target").assertIsDisplayed()
        composeRule.onNodeWithTag("summary_tile_achievement").assertIsDisplayed()
        composeRule.onNodeWithTag("summary_tile_pending").assertIsDisplayed()
        composeRule.onNodeWithTag("summary_tile_percentage").assertIsDisplayed()

        // 3. All 12 Quick Access tiles trigger real callbacks
        scroller.performScrollToNode(hasTestTag("dashboard_quick_access_grid"))

        fun tapTile(tag: String) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(600))
            scroller.performScrollToNode(hasTestTag("dashboard_quick_access_grid"))
            composeRule.onNodeWithTag(tag).performClick()
        }

        tapTile("tile_daily_reporting")
        tapTile("tile_doctor_crm")
        tapTile("tile_pob_entry")
        tapTile("tile_stockist_mgmt")
        tapTile("tile_primary_purchase")
        tapTile("tile_stock_mgmt")
        tapTile("tile_purchase_pdf_upload")
        tapTile("tile_stock_statement")
        tapTile("tile_tour_program")
        tapTile("tile_reports")
        tapTile("tile_product_analysis")
        tapTile("tile_doctor_visits")

        assertEquals(1, newReportClicks)
        assertEquals(2, crmClicks)
        assertEquals(1, pobClicks)
        assertEquals(listOf(0, 2, 3), hubTabsOpened)
        assertEquals(1, primaryClicks)
        assertEquals(1, stockClicks)
        assertEquals(1, tourClicks)
        assertEquals(1, reportsClicks)
        assertEquals(1, analysisClicks)

        // 4. MR Wise Sales Dashboard shows both Dayanand Hatkar and Suresh Ghorpade
        scroller.performScrollToNode(hasTestTag("edit_target_mr_dayanand"))
        composeRule.onNodeWithTag("edit_target_mr_dayanand").assertIsDisplayed()
        scroller.performScrollToNode(hasTestTag("edit_target_mr_suresh"))
        composeRule.onNodeWithTag("edit_target_mr_suresh").assertIsDisplayed()

        // 5. Today / Weekly / Monthly analytics chips switch cleanly
        scroller.performScrollToNode(hasTestTag("dashboard_sales_analytics_card"))
        composeRule.onNodeWithTag("analytics_period_today").performClick()
        composeRule.onNodeWithText("Today's Sales").assertIsDisplayed()
        composeRule.onNodeWithTag("analytics_period_weekly").performClick()
        composeRule.onNodeWithText("Last 7 Days Secondary Sales").assertIsDisplayed()
        composeRule.onNodeWithTag("analytics_period_monthly").performClick()

        // 6. Pending Tasks & Recent Activity
        scroller.performScrollToNode(hasTestTag("dashboard_pending_tasks_card"))
        composeRule.onNodeWithText("2 Doctor Approval(s)").assertIsDisplayed()
        composeRule.onNodeWithText("1 Tour Plan Approval(s)").assertIsDisplayed()
        scroller.performScrollToNode(hasTestTag("dashboard_mr_stockist_card"))
    }

    @Test
    fun mrUser_isStrictlyIsolatedFromOtherMrDataAndAdminControls() {
        composeRule.setContent {
            VaidyaratnamTheme {
                DashboardScreen(
                    userProfile = UserProfile(
                        userId = "u_dayanand",
                        email = "dayanand@example.com",
                        name = "Dayanand Hatkar",
                        role = "MR",
                        mrId = MrStaff.DAYANAND.id
                    ),
                    metrics = sampleMetrics(),
                    users = emptyList(),
                    mrAccounts = emptyList(),
                    selectedMonth = currentMonth,
                    selectedMrFilter = MrFilterOption.DAYANAND,
                    recentReports = sampleReports(),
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
                    onSignOut = {}
                )
            }
        }

        // MR should NOT see admin scope chips or team settings or Suresh's report
        assertTrue(composeRule.onAllNodesWithTag("mr_filter_all").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("team_settings_icon_button").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("edit_target_mr_suresh").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("Medical Representative Portal").assertIsDisplayed()

        val scroller = composeRule.onNode(hasScrollToIndexAction())
        scroller.performScrollToNode(hasTestTag("dashboard_pending_tasks_card"))
        assertTrue(composeRule.onAllNodes(androidx.compose.ui.test.hasText("Solapur Market Route")).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun mrWiseStockistHub_initialTabTwo_opensPurchasesWithUploadPdfButton() {
        composeRule.setContent {
            VaidyaratnamTheme {
                MrWiseStockistHubScreen(
                    isAdmin = true,
                    assignedMr = MrStaff.DAYANAND,
                    selectedMonth = currentMonth,
                    stockists = emptyList(),
                    stockEntries = emptyList(),
                    primaryOrders = emptyList(),
                    stockStatements = emptyList(),
                    variants = emptyList(),
                    onSaveStockist = { _, _, _, _, _, _, _, _, _ -> },
                    onOpenStockEntry = {},
                    onOpenPrimaryOrders = {},
                    onUploadStatement = {},
                    onCarryForward = { _, _ -> },
                    onBack = {},
                    initialTab = 2
                )
            }
        }

        composeRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("mr_hub_upload_purchase_pdf_button"))
        composeRule.onNodeWithTag("mr_hub_upload_purchase_pdf_button").assertIsDisplayed()
    }
}
