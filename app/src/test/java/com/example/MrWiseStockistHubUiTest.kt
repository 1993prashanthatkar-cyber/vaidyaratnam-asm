package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.example.data.model.MrFilterOption
import com.example.data.model.MrStaff
import com.example.data.model.PrimaryOrder
import com.example.data.model.ScannedStockStatement
import com.example.data.model.Stockist
import com.example.data.model.StockistProductStock
import com.example.data.model.UserProfile
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MrWiseStockistHubScreen
import com.example.ui.screens.computeMrStockistRollup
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MrWiseStockistHubUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleStockists = listOf(
        Stockist(id = "st_d1", mrId = "mr_dayanand", mrName = "Dayanand Hatkar", stockistName = "Dhanwantari Agency"),
        Stockist(id = "st_s1", mrId = "mr_suresh", mrName = "Suresh Ghorpade", stockistName = "Charaka Depot")
    )

    private val sampleStock = listOf(
        StockistProductStock(
            id = "e1", mrId = "mr_dayanand", mrName = "Dayanand Hatkar",
            stockistId = "st_d1", stockistName = "Dhanwantari Agency",
            productName = "Swasamitram", packSizeLabel = "200 ml", month = "2026-12",
            openingQty = 10, openingValue = 100.0,
            primaryPurchaseQty = 10, primaryPurchaseValue = 100.0,
            secondarySalesQty = 5, secondarySalesValue = 75.0
        ),
        StockistProductStock(
            id = "e2", mrId = "mr_suresh", mrName = "Suresh Ghorpade",
            stockistId = "st_s1", stockistName = "Charaka Depot",
            productName = "Dashamoolarishtam", packSizeLabel = "450 ml", month = "2026-12",
            openingQty = 20, openingValue = 500.0,
            primaryPurchaseQty = 0, primaryPurchaseValue = 0.0,
            secondarySalesQty = 5, secondarySalesValue = 100.0
        )
    )

    private val sampleOrders = listOf(
        PrimaryOrder(id = "p1", mrId = "mr_dayanand", mrName = "Dayanand Hatkar", stockistId = "st_d1", stockistName = "Dhanwantari Agency", month = "2026-12", orderDate = "2026-12-10", totalAmount = 100.0)
    )

    private val sampleStatements = listOf(
        ScannedStockStatement(id = "s1", mrId = "mr_suresh", mrName = "Suresh Ghorpade", stockistName = "Charaka Depot", monthKey = "2026-12", statementDate = "2026-12-15", totalQuantity = 15, totalStockValue = 400.0)
    )

    private fun emptyMetrics(monthKey: String = "2026-12") = DashboardMetrics(
        monthKey = monthKey,
        totalSecondarySales = 0.0,
        totalSecondaryTarget = 100000.0,
        totalPobAmount = 0.0,
        totalPobTarget = 50000.0,
        totalDoctorCalls = 0L,
        totalRetailCalls = 0L,
        totalReportsCount = 0,
        totalDoctorsCount = 0,
        totalVisitsCount = 0,
        dayanandSummary = MrPerformanceSummary(MrStaff.DAYANAND, 0.0, 50000.0, 0.0, 25000.0, 0L, 0L, 0, 0, 0),
        sureshSummary = MrPerformanceSummary(MrStaff.SURESH, 0.0, 50000.0, 0.0, 25000.0, 0L, 0L, 0, 0, 0),
        dailySalesSeries = emptyList()
    )

    @Test
    fun dashboard_displaysMrWiseStockistManagementCardAndTriggersNavigation() {
        var openedCount = 0
        val rollups = MrStaff.entries.map {
            computeMrStockistRollup(it, "2026-12", sampleStockists, sampleStock, sampleOrders, sampleStatements)
        }
        composeRule.setContent {
            VaidyaratnamTheme {
                DashboardScreen(
                    userProfile = UserProfile(name = "Prashant Hatkar", email = "1993prashanthatkar@gmail.com", role = "ASM"),
                    metrics = emptyMetrics(),
                    users = emptyList(),
                    mrAccounts = emptyList(),
                    selectedMonth = "2026-12",
                    selectedMrFilter = MrFilterOption.ALL,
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
                    onOpenMrWiseStockistHub = { openedCount++ },
                    mrStockistRollups = rollups
                )
            }
        }

        composeRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("dashboard_mr_stockist_card"))
        composeRule.onNodeWithTag("dashboard_mr_stockist_card")
            .assertIsDisplayed()
        composeRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("dashboard_open_mr_stockist_hub_button"))
        composeRule.onNodeWithTag("dashboard_open_mr_stockist_hub_button")
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, openedCount)
    }

    @Test
    fun hub_asmAdmin_seesAllFiveTabsAndBothMrsData() {
        composeRule.setContent {
            VaidyaratnamTheme {
                MrWiseStockistHubScreen(
                    isAdmin = true,
                    assignedMr = MrStaff.DAYANAND,
                    selectedMonth = "2026-12",
                    stockists = sampleStockists,
                    stockEntries = sampleStock,
                    primaryOrders = sampleOrders,
                    stockStatements = sampleStatements,
                    variants = emptyList(),
                    onSaveStockist = { _, _, _, _, _, _, _, _, _ -> },
                    onOpenStockEntry = {},
                    onOpenPrimaryOrders = {},
                    onUploadStatement = {},
                    onCarryForward = { _, _ -> },
                    onBack = {}
                )
            }
        }

        // All 5 tabs exist and are immediately displayed side-by-side without scrolling
        listOf("stockists", "stock", "purchases", "statements", "closing").forEach { tab ->
            composeRule.onNodeWithTag("mr_stockist_tab_$tab").assertIsDisplayed()
        }

        // ASM sees both MRs' filter chips and stockists
        composeRule.onNodeWithTag("mr_hub_filter_all").assertIsDisplayed()
        composeRule.onNodeWithTag("mr_hub_filter_mr_dayanand").assertIsDisplayed()
        composeRule.onNodeWithTag("mr_hub_filter_mr_suresh").performScrollTo().assertIsDisplayed()

        composeRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText("Dhanwantari Agency", substring = true))
        composeRule.onNodeWithText("Dhanwantari Agency", substring = true).assertIsDisplayed()

        composeRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText("Charaka Depot", substring = true))
        composeRule.onNodeWithText("Charaka Depot", substring = true).assertIsDisplayed()

        // Navigate through all 5 tabs
        composeRule.onNodeWithTag("mr_stockist_tab_stock").performClick()
        composeRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText("Swasamitram", substring = true))
        composeRule.onNodeWithText("Swasamitram", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("mr_stockist_tab_purchases").performClick()
        composeRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText("Add / Manage Primary Purchases"))
        composeRule.onNodeWithText("Add / Manage Primary Purchases").assertIsDisplayed()

        composeRule.onNodeWithTag("mr_stockist_tab_statements").performClick()
        composeRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText("Upload Stock Statement", substring = true))
        composeRule.onNodeWithText("Upload Stock Statement", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("mr_stockist_tab_closing").performClick()
        composeRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText("Formula:", substring = true))
        composeRule.onNodeWithText("Formula:", substring = true).assertIsDisplayed()
    }

    @Test
    fun hub_mrUserDayanand_seesOnlyOwnStockistDataAndNoCrossMrFilter() {
        composeRule.setContent {
            VaidyaratnamTheme {
                MrWiseStockistHubScreen(
                    isAdmin = false,
                    assignedMr = MrStaff.DAYANAND,
                    selectedMonth = "2026-12",
                    stockists = sampleStockists,
                    stockEntries = sampleStock,
                    primaryOrders = sampleOrders,
                    stockStatements = sampleStatements,
                    variants = emptyList(),
                    onSaveStockist = { _, _, _, _, _, _, _, _, _ -> },
                    onOpenStockEntry = {},
                    onOpenPrimaryOrders = {},
                    onUploadStatement = {},
                    onCarryForward = { _, _ -> },
                    onBack = {}
                )
            }
        }

        // MR sees own stockist and NO other MR's stockist or ASM filter chips
        assertTrue(composeRule.onAllNodesWithText("All MRs").fetchSemanticsNodes().isEmpty())
        composeRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText("Dhanwantari Agency", substring = true))
        val dNodes = composeRule.onAllNodesWithText("Dhanwantari Agency", substring = true)
        assertTrue(dNodes.fetchSemanticsNodes().isNotEmpty())
        dNodes[0].assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Charaka Depot", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun hub_mrUserSuresh_seesOnlyOwnStockistDataAndNoCrossMrFilter() {
        composeRule.setContent {
            VaidyaratnamTheme {
                MrWiseStockistHubScreen(
                    isAdmin = false,
                    assignedMr = MrStaff.SURESH,
                    selectedMonth = "2026-12",
                    stockists = sampleStockists,
                    stockEntries = sampleStock,
                    primaryOrders = sampleOrders,
                    stockStatements = sampleStatements,
                    variants = emptyList(),
                    onSaveStockist = { _, _, _, _, _, _, _, _, _ -> },
                    onOpenStockEntry = {},
                    onOpenPrimaryOrders = {},
                    onUploadStatement = {},
                    onCarryForward = { _, _ -> },
                    onBack = {}
                )
            }
        }

        assertTrue(composeRule.onAllNodesWithText("All MRs").fetchSemanticsNodes().isEmpty())
        composeRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText("Charaka Depot", substring = true))
        val cNodes = composeRule.onAllNodesWithText("Charaka Depot", substring = true)
        assertTrue(cNodes.fetchSemanticsNodes().isNotEmpty())
        cNodes[0].assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Dhanwantari Agency", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun hub_addStockistDialog_showsInlineValidationAndFirestoreErrors() {
        var saveCalls = 0
        composeRule.setContent {
            VaidyaratnamTheme {
                MrWiseStockistHubScreen(
                    isAdmin = true,
                    assignedMr = MrStaff.DAYANAND,
                    selectedMonth = "2026-12",
                    stockists = emptyList(),
                    stockEntries = emptyList(),
                    primaryOrders = emptyList(),
                    stockStatements = emptyList(),
                    variants = emptyList(),
                    onSaveStockist = { _, _, _, _, _, _, _, onError, _ ->
                        saveCalls++
                        onError("PERMISSION_DENIED: Missing or insufficient permissions.")
                    },
                    onOpenStockEntry = {},
                    onOpenPrimaryOrders = {},
                    onUploadStatement = {},
                    onCarryForward = { _, _ -> },
                    onBack = {}
                )
            }
        }

        composeRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("mr_hub_add_stockist_button"))
        composeRule.onNodeWithTag("mr_hub_add_stockist_button").performClick()

        // Missing owner/mobile should show inline validation error without invoking repository
        composeRule.onNodeWithTag("mr_hub_stockist_name_input").performScrollTo().performTextInput("Shree Ayurveda Depot")
        composeRule.onNodeWithTag("mr_hub_save_stockist_button").performClick()
        assertEquals(0, saveCalls)
        composeRule.onNodeWithTag("mr_hub_stockist_error_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Owner name is required", substring = true).performScrollTo().assertIsDisplayed()

        // Fill owner + valid 10-digit mobile -> invokes callback -> surfaces exact Firestore error in dialog
        composeRule.onNodeWithTag("mr_hub_stockist_owner_input").performScrollTo().performTextInput("Rajesh Kulkarni")
        composeRule.onNodeWithTag("mr_hub_stockist_mobile_input").performScrollTo().performTextInput("9876543210")
        composeRule.onNodeWithTag("mr_hub_save_stockist_button").performClick()
        assertEquals(1, saveCalls)
        composeRule.onNodeWithTag("mr_hub_stockist_error_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("PERMISSION_DENIED", substring = true).performScrollTo().assertIsDisplayed()
    }
}
