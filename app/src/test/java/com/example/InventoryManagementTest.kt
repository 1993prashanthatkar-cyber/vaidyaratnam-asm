package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration
import com.example.data.ai.AiDocumentExtractor
import com.example.data.model.ASM_ADMIN_EMAIL
import com.example.data.model.ApprovalStatus
import com.example.data.model.CompanyPurchaseBill
import com.example.data.model.DailyReport
import com.example.data.model.Doctor
import com.example.data.model.DoctorVisit
import com.example.data.model.InventorySummaryMetrics
import com.example.data.model.InventoryTab
import com.example.data.model.MainStockItem
import com.example.data.model.MonthlyTarget
import com.example.data.model.MrAccountConfig
import com.example.data.model.MrFilterOption
import com.example.data.model.MrStaff
import com.example.data.model.PobLineItem
import com.example.data.model.PobOrder
import com.example.data.model.PriceListItem
import com.example.data.model.PurchaseBillItem
import com.example.data.model.ReconciliationDiffStatus
import com.example.data.model.ReconciliationItem
import com.example.data.model.ScannedOrderDocument
import com.example.data.model.ScannedOrderItem
import com.example.data.model.ScannedPriceList
import com.example.data.model.ScannedStockStatement
import com.example.data.model.StockLedgerEntry
import com.example.data.model.StockReconciliation
import com.example.data.model.StockStatementItem
import com.example.data.model.StockTransactionType
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.VaidyaratnamCatalog
import com.example.data.model.normalizeStockDocId
import com.example.data.repository.ProfileResolution
import com.example.data.repository.SalesGateway
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.PobOrdersScreen
import com.example.ui.screens.inventory.InventoryScreen
import com.example.ui.theme.VaidyaratnamTheme
import com.example.viewmodel.DashboardMetrics
import com.example.viewmodel.MrPerformanceSummary
import com.example.viewmodel.SalesViewModel
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class InMemoryInventoryGateway(
    private val activeProfile: UserProfile
) : SalesGateway {
    val pobFlow = MutableStateFlow<List<PobOrder>>(emptyList())
    val stockFlow = MutableStateFlow<List<MainStockItem>>(emptyList())
    val billsFlow = MutableStateFlow<List<CompanyPurchaseBill>>(emptyList())
    val reconciliationsFlow = MutableStateFlow<List<StockReconciliation>>(emptyList())
    val ledgerFlow = MutableStateFlow<List<StockLedgerEntry>>(emptyList())

    override suspend fun loadOrProvisionUserProfile(): Result<ProfileResolution> =
        Result.success(ProfileResolution.Ready(activeProfile))

    override suspend fun registerMrProfile(mrStaff: MrStaff): Result<UserProfile> =
        Result.success(activeProfile)

    override fun observeUsers(isAdmin: Boolean, userId: String): Flow<List<UserProfile>> =
        flowOf(listOf(activeProfile))

    override fun observeMrAccounts(isAdmin: Boolean, userMrId: String): Flow<List<MrAccountConfig>> =
        flowOf(emptyList())

    override suspend fun saveMrAccountConfig(
        mrStaff: MrStaff,
        assignedEmail: String,
        defaultMonthlyTarget: Double,
        defaultPobTarget: Double
    ): Result<Unit> = Result.success(Unit)

    override fun observeDailyReports(isAdmin: Boolean, userMrId: String): Flow<List<DailyReport>> =
        flowOf(emptyList())

    override fun observeDoctors(isAdmin: Boolean, userMrId: String): Flow<List<Doctor>> =
        flowOf(emptyList())

    override fun observeDoctorVisits(isAdmin: Boolean, userMrId: String): Flow<List<DoctorVisit>> =
        flowOf(emptyList())

    override fun observePobOrders(isAdmin: Boolean, userMrId: String): Flow<List<PobOrder>> =
        pobFlow

    override fun observeMonthlyTargets(isAdmin: Boolean, userMrId: String): Flow<List<MonthlyTarget>> =
        flowOf(emptyList())

    override fun observeMainStock(): Flow<List<MainStockItem>> = stockFlow
    override fun observePurchaseBills(isAdmin: Boolean): Flow<List<CompanyPurchaseBill>> = billsFlow
    override fun observeStockReconciliations(isAdmin: Boolean): Flow<List<StockReconciliation>> = reconciliationsFlow
    override fun observeStockLedger(isAdmin: Boolean, userMrId: String): Flow<List<StockLedgerEntry>> = ledgerFlow

    override suspend fun saveDailyReport(
        existingId: String?,
        mrStaff: MrStaff,
        reportDate: String,
        route: String,
        doctorCalls: Long,
        retailCalls: Long,
        pobAmount: Double,
        secondarySales: Double,
        remarks: String,
        clientDocId: String?,
        status: String,
        selectedDoctorIds: List<String>
    ): Result<Unit> = Result.success(Unit)

    override suspend fun deleteDailyReport(reportId: String): Result<Unit> = Result.success(Unit)

    override suspend fun saveDoctor(
        existingId: String?,
        mrStaff: MrStaff,
        doctorName: String,
        location: String,
        specialty: String,
        phone: String,
        clientDocId: String?
    ): Result<Unit> = Result.success(Unit)

    override suspend fun deleteDoctor(doctorId: String): Result<Unit> = Result.success(Unit)

    override suspend fun logDoctorVisit(
        doctor: Doctor,
        visitDate: String,
        remarks: String,
        productsDetailed: String,
        clientDocId: String?
    ): Result<Unit> = Result.success(Unit)

    override suspend fun deleteDoctorVisit(visitId: String): Result<Unit> = Result.success(Unit)

    override suspend fun saveMonthlyTarget(
        mrStaff: MrStaff,
        monthKey: String,
        secondarySalesTarget: Double,
        pobTarget: Double
    ): Result<Unit> = Result.success(Unit)

    override fun observeScannedPriceLists(isAdmin: Boolean, userMrId: String): Flow<List<ScannedPriceList>> =
        flowOf(emptyList())

    override fun observeScannedStockStatements(isAdmin: Boolean, userMrId: String): Flow<List<ScannedStockStatement>> =
        flowOf(emptyList())

    override fun observeScannedOrderDocuments(isAdmin: Boolean, userMrId: String): Flow<List<ScannedOrderDocument>> =
        flowOf(emptyList())

    override suspend fun saveScannedPriceList(
        mrStaff: MrStaff,
        uploadedByName: String,
        uploadedByEmail: String,
        uploadDate: String,
        effectiveDate: String,
        title: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<PriceListItem>,
        remarks: String,
        allowDuplicate: Boolean,
        clientDocId: String?
    ): Result<Unit> = Result.success(Unit)

    override suspend fun deleteScannedPriceList(listId: String): Result<Unit> = Result.success(Unit)

    override suspend fun saveScannedStockStatement(
        mrStaff: MrStaff,
        uploadedByName: String,
        uploadedByEmail: String,
        uploadDate: String,
        statementDate: String,
        stockistName: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<StockStatementItem>,
        remarks: String,
        allowDuplicate: Boolean,
        clientDocId: String?
    ): Result<Unit> = Result.success(Unit)

    override suspend fun deleteScannedStockStatement(statementId: String): Result<Unit> = Result.success(Unit)

    override suspend fun saveScannedOrderWithPob(
        mrStaff: MrStaff,
        uploadedByName: String,
        uploadedByEmail: String,
        uploadDate: String,
        orderDate: String,
        partyName: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<ScannedOrderItem>,
        remarks: String,
        allowDuplicate: Boolean,
        clientDocId: String?
    ): Result<String> = Result.success("scan_pob_1")

    override suspend fun deleteScannedOrderDocument(scanOrderId: String): Result<Unit> = Result.success(Unit)

    override suspend fun initializeCatalogOpeningStock(defaultOpeningQty: Long): Result<Int> {
        val existingIds = stockFlow.value.map { it.productCode }.toSet()
        val added = VaidyaratnamCatalog.products.filter { normalizeStockDocId(it.code, it.name) !in existingIds }
        val newItems = added.map { entry ->
            val sku = normalizeStockDocId(entry.code, entry.name)
            MainStockItem(
                id = sku,
                productCode = sku,
                productName = entry.name,
                category = entry.category,
                packSize = "",
                openingStock = defaultOpeningQty,
                availableStock = defaultOpeningQty,
                lowStockThreshold = 10L,
                unitMrp = entry.mrp,
                unitPtr = entry.mrp * 0.8,
                lastTransactionType = StockTransactionType.OPENING_STOCK.name
            )
        }
        stockFlow.value = stockFlow.value + newItems
        ledgerFlow.value = ledgerFlow.value + newItems.mapIndexed { i, item ->
            StockLedgerEntry(
                id = "init_${i}_${item.productCode}",
                productCode = item.productCode,
                productName = item.productName,
                transactionType = StockTransactionType.OPENING_STOCK.name,
                openingBalance = 0L,
                quantityChange = defaultOpeningQty,
                closingBalance = defaultOpeningQty,
                performedByUid = activeProfile.userId,
                performedByName = activeProfile.name,
                createdAt = Timestamp.now()
            )
        }
        return Result.success(newItems.size)
    }

    override suspend fun upsertMainStockOpening(
        productCode: String,
        productName: String,
        category: String,
        packSize: String,
        stockQty: Long,
        lowStockThreshold: Long,
        unitMrp: Double,
        unitPtr: Double,
        remarks: String
    ): Result<Unit> {
        val sku = normalizeStockDocId(productCode, productName)
        val existing = stockFlow.value.firstOrNull { it.productCode == sku }
        val prevAvail = existing?.availableStock ?: 0L
        val txType = if (existing == null) StockTransactionType.OPENING_STOCK else StockTransactionType.STOCK_ADJUSTMENT
        val updated = if (existing == null) {
            MainStockItem(
                id = sku,
                productCode = sku,
                productName = productName,
                category = category,
                packSize = packSize,
                openingStock = stockQty,
                availableStock = stockQty,
                lowStockThreshold = lowStockThreshold,
                unitMrp = unitMrp,
                unitPtr = unitPtr,
                lastTransactionType = txType.name
            )
        } else {
            val delta = stockQty - prevAvail
            existing.copy(
                availableStock = stockQty,
                totalAdjustedQty = existing.totalAdjustedQty + delta,
                lowStockThreshold = lowStockThreshold,
                unitMrp = unitMrp,
                unitPtr = unitPtr,
                lastTransactionType = txType.name
            )
        }
        stockFlow.value = stockFlow.value.filterNot { it.productCode == sku } + updated
        ledgerFlow.value = ledgerFlow.value + StockLedgerEntry(
            id = "open_${ledgerFlow.value.size + 1}",
            productCode = sku,
            productName = productName,
            transactionType = txType.name,
            openingBalance = prevAvail,
            quantityChange = stockQty - prevAvail,
            closingBalance = stockQty,
            remarks = remarks,
            performedByUid = activeProfile.userId,
            performedByName = activeProfile.name,
            createdAt = Timestamp.now()
        )
        return Result.success(Unit)
    }

    override suspend fun savePobOrder(
        existingId: String?,
        mrStaff: MrStaff,
        orderDate: String,
        partyName: String,
        items: List<PobLineItem>,
        remarks: String,
        clientDocId: String?
    ): Result<Unit> {
        val docId = existingId ?: clientDocId ?: "pob_${pobFlow.value.size + 1}"
        if (pobFlow.value.any { it.id == docId }) {
            return Result.success(Unit)
        }
        val currentMap = stockFlow.value.associateBy { it.productCode }.toMutableMap()
        val stamped = mutableListOf<PobLineItem>()
        val ledgerEntries = mutableListOf<StockLedgerEntry>()

        for (line in items) {
            val sku = normalizeStockDocId(line.productCode, line.productName)
            val stock = currentMap[sku]
                ?: return Result.failure(IllegalStateException("Product $sku not in Main Stock"))
            if (stock.availableStock < line.quantity) {
                return Result.failure(IllegalStateException("Insufficient stock for ${line.productName}"))
            }
            val before = stock.availableStock
            val after = before - line.quantity
            currentMap[sku] = stock.copy(
                availableStock = after,
                totalPobDeductedQty = stock.totalPobDeductedQty + line.quantity,
                lastTransactionType = StockTransactionType.POB_DEDUCTION.name
            )
            stamped += line.copy(
                productCode = sku,
                openingStockSnapshot = before,
                remainingStockSnapshot = after
            )
            ledgerEntries += StockLedgerEntry(
                id = "pob_ded_${docId}_$sku",
                productCode = sku,
                productName = line.productName,
                transactionType = StockTransactionType.POB_DEDUCTION.name,
                referenceId = docId,
                openingBalance = before,
                quantityChange = -line.quantity,
                closingBalance = after,
                performedByUid = activeProfile.userId,
                performedByName = activeProfile.name,
                createdAt = Timestamp.now()
            )
        }
        stockFlow.value = currentMap.values.toList()
        ledgerFlow.value = ledgerFlow.value + ledgerEntries
        pobFlow.value = pobFlow.value + PobOrder(
            id = docId,
            ownerUid = activeProfile.userId,
            mrId = mrStaff.id,
            mrName = mrStaff.displayName,
            orderDate = orderDate,
            monthKey = orderDate.take(7),
            partyName = partyName,
            items = stamped,
            totalGrossAmount = stamped.sumOf { it.grossAmount },
            totalDiscountAmount = stamped.sumOf { it.discountAmount },
            totalNetAmount = stamped.sumOf { it.netAmount },
            remarks = remarks,
            status = "CONFIRMED",
            stockDeducted = true,
            stockReversed = false
        )
        return Result.success(Unit)
    }

    override suspend fun cancelPobOrder(orderId: String, reason: String): Result<Unit> {
        val existing = pobFlow.value.firstOrNull { it.id == orderId }
            ?: return Result.failure(IllegalArgumentException("Order not found"))
        if (existing.isCancelled() || existing.stockReversed) {
            return Result.failure(IllegalStateException("Already cancelled"))
        }
        val currentMap = stockFlow.value.associateBy { it.productCode }.toMutableMap()
        val reversalEntries = mutableListOf<StockLedgerEntry>()
        for (line in existing.items) {
            val sku = normalizeStockDocId(line.productCode, line.productName)
            val stock = currentMap[sku] ?: continue
            val before = stock.availableStock
            val after = before + line.quantity
            currentMap[sku] = stock.copy(
                availableStock = after,
                totalPobDeductedQty = (stock.totalPobDeductedQty - line.quantity).coerceAtLeast(0L),
                lastTransactionType = StockTransactionType.POB_REVERSAL.name
            )
            reversalEntries += StockLedgerEntry(
                id = "pob_rev_${orderId}_$sku",
                productCode = sku,
                productName = line.productName,
                transactionType = StockTransactionType.POB_REVERSAL.name,
                referenceId = orderId,
                openingBalance = before,
                quantityChange = line.quantity,
                closingBalance = after,
                remarks = reason,
                performedByUid = activeProfile.userId,
                performedByName = activeProfile.name,
                createdAt = Timestamp.now()
            )
        }
        stockFlow.value = currentMap.values.toList()
        ledgerFlow.value = ledgerFlow.value + reversalEntries
        pobFlow.value = pobFlow.value.map {
            if (it.id == orderId) {
                it.copy(
                    status = "CANCELLED",
                    stockReversed = true,
                    cancelledReason = reason,
                    cancelledByUid = activeProfile.userId
                )
            } else it
        }
        return Result.success(Unit)
    }

    override suspend fun deletePobOrder(orderId: String): Result<Unit> {
        val existing = pobFlow.value.firstOrNull { it.id == orderId }
        if (existing != null && existing.stockDeducted && !existing.stockReversed) {
            cancelPobOrder(orderId, "Deleted order stock reversal")
        }
        pobFlow.value = pobFlow.value.filterNot { it.id == orderId }
        return Result.success(Unit)
    }

    override suspend fun uploadCompanyPurchaseBill(
        uploadedByName: String,
        uploadedByEmail: String,
        billDate: String,
        supplierName: String,
        invoiceNumber: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<PurchaseBillItem>,
        remarks: String,
        allowDuplicate: Boolean,
        clientDocId: String?
    ): Result<String> {
        if (!allowDuplicate && billsFlow.value.any {
                it.documentHash == documentHash && it.approvalStatus != ApprovalStatus.REJECTED.name
            }
        ) {
            return Result.failure(IllegalStateException("Duplicate company purchase bill already uploaded"))
        }
        val billId = clientDocId ?: "bill_${billsFlow.value.size + 1}"
        billsFlow.value = billsFlow.value + CompanyPurchaseBill(
            id = billId,
            ownerUid = activeProfile.userId,
            uploadedByName = uploadedByName,
            uploadedByEmail = uploadedByEmail,
            billDate = billDate,
            monthKey = billDate.take(7),
            supplierName = supplierName,
            invoiceNumber = invoiceNumber,
            sourceFileName = sourceFileName,
            sourceMimeType = sourceMimeType,
            documentHash = documentHash,
            items = items,
            totalPurchaseQty = items.sumOf { it.purchaseQty },
            totalFreeQty = items.sumOf { it.freeQty },
            totalQuantity = items.sumOf { it.totalQty },
            approvalStatus = ApprovalStatus.PENDING_APPROVAL.name,
            stockApplied = false,
            remarks = remarks
        )
        return Result.success(billId)
    }

    override suspend fun approveCompanyPurchaseBill(billId: String): Result<Unit> {
        val bill = billsFlow.value.firstOrNull { it.id == billId }
            ?: return Result.failure(IllegalArgumentException("Bill not found"))
        if (bill.stockApplied || bill.approvalStatus == ApprovalStatus.APPROVED.name) {
            return Result.failure(IllegalStateException("Bill already approved"))
        }
        val currentMap = stockFlow.value.associateBy { it.productCode }.toMutableMap()
        val entries = mutableListOf<StockLedgerEntry>()
        for (item in bill.items) {
            val codeRaw = item.matchedProductCode.ifBlank { item.productCode }
            val nameRaw = item.matchedProductName.ifBlank { item.productName }
            val sku = normalizeStockDocId(codeRaw, nameRaw)
            val qty = item.purchaseQty + item.freeQty
            val existing = currentMap[sku] ?: MainStockItem(
                id = sku,
                productCode = sku,
                productName = nameRaw
            )
            val before = existing.availableStock
            val after = before + qty
            currentMap[sku] = existing.copy(
                availableStock = after,
                totalPurchasedQty = existing.totalPurchasedQty + qty,
                lastTransactionType = StockTransactionType.COMPANY_PURCHASE.name
            )
            entries += StockLedgerEntry(
                id = "pur_${billId}_$sku",
                productCode = sku,
                productName = existing.productName,
                transactionType = StockTransactionType.COMPANY_PURCHASE.name,
                referenceId = billId,
                openingBalance = before,
                quantityChange = qty,
                freeQtyIncluded = item.freeQty,
                closingBalance = after,
                performedByUid = activeProfile.userId,
                performedByName = activeProfile.name,
                createdAt = Timestamp.now()
            )
        }
        stockFlow.value = currentMap.values.toList()
        ledgerFlow.value = ledgerFlow.value + entries
        billsFlow.value = billsFlow.value.map {
            if (it.id == billId) it.copy(approvalStatus = ApprovalStatus.APPROVED.name, stockApplied = true) else it
        }
        return Result.success(Unit)
    }

    override suspend fun rejectCompanyPurchaseBill(billId: String, reason: String): Result<Unit> {
        billsFlow.value = billsFlow.value.map {
            if (it.id == billId) it.copy(approvalStatus = ApprovalStatus.REJECTED.name, rejectedReason = reason) else it
        }
        return Result.success(Unit)
    }

    override suspend fun uploadStockReconciliation(
        uploadedByName: String,
        uploadedByEmail: String,
        statementDate: String,
        stockistName: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        physicalItems: List<ReconciliationItem>,
        remarks: String,
        allowDuplicate: Boolean,
        clientDocId: String?
    ): Result<String> {
        val currentMap = stockFlow.value.associateBy { it.productCode }
        val compared = physicalItems.map { row ->
            val sku = normalizeStockDocId(row.productCode, row.productName)
            val sysStock = currentMap[sku]?.availableStock ?: 0L
            ReconciliationItem.compare(
                productCode = sku,
                productName = row.productName,
                systemStock = sysStock,
                physicalStock = row.physicalStock
            )
        }
        val recId = clientDocId ?: "rec_${reconciliationsFlow.value.size + 1}"
        reconciliationsFlow.value = reconciliationsFlow.value + StockReconciliation(
            id = recId,
            ownerUid = activeProfile.userId,
            uploadedByName = uploadedByName,
            uploadedByEmail = uploadedByEmail,
            statementDate = statementDate,
            monthKey = statementDate.take(7),
            stockistName = stockistName,
            sourceFileName = sourceFileName,
            sourceMimeType = sourceMimeType,
            documentHash = documentHash,
            items = compared,
            matchedCount = compared.count { it.status == ReconciliationDiffStatus.MATCHED.name }.toLong(),
            shortageCount = compared.count { it.status == ReconciliationDiffStatus.SHORTAGE.name }.toLong(),
            excessCount = compared.count { it.status == ReconciliationDiffStatus.EXCESS.name }.toLong(),
            totalNetDifference = compared.sumOf { it.stockDifference },
            approvalStatus = ApprovalStatus.PENDING_APPROVAL.name,
            stockAdjusted = false,
            remarks = remarks
        )
        return Result.success(recId)
    }

    override suspend fun approveStockReconciliation(recId: String): Result<Unit> {
        val rec = reconciliationsFlow.value.firstOrNull { it.id == recId }
            ?: return Result.failure(IllegalArgumentException("Not found"))
        if (rec.stockAdjusted || rec.approvalStatus == ApprovalStatus.APPROVED.name) {
            return Result.failure(IllegalStateException("Already applied"))
        }
        val currentMap = stockFlow.value.associateBy { it.productCode }.toMutableMap()
        val entries = mutableListOf<StockLedgerEntry>()
        for (item in rec.items) {
            val sku = normalizeStockDocId(item.productCode, item.productName)
            val existing = currentMap[sku] ?: MainStockItem(
                id = sku,
                productCode = sku,
                productName = item.productName
            )
            val before = existing.availableStock
            val delta = item.physicalStock - before
            if (delta != 0L || sku !in currentMap) {
                currentMap[sku] = existing.copy(
                    availableStock = item.physicalStock,
                    totalAdjustedQty = existing.totalAdjustedQty + delta,
                    lastTransactionType = StockTransactionType.STOCK_ADJUSTMENT.name
                )
                entries += StockLedgerEntry(
                    id = "adj_${recId}_$sku",
                    productCode = sku,
                    productName = existing.productName,
                    transactionType = StockTransactionType.STOCK_ADJUSTMENT.name,
                    referenceId = recId,
                    openingBalance = before,
                    quantityChange = delta,
                    closingBalance = item.physicalStock,
                    performedByUid = activeProfile.userId,
                    performedByName = activeProfile.name,
                    createdAt = Timestamp.now()
                )
            }
        }
        stockFlow.value = currentMap.values.toList()
        ledgerFlow.value = ledgerFlow.value + entries
        reconciliationsFlow.value = reconciliationsFlow.value.map {
            if (it.id == recId) it.copy(approvalStatus = ApprovalStatus.APPROVED.name, stockAdjusted = true) else it
        }
        return Result.success(Unit)
    }

    override suspend fun rejectStockReconciliation(recId: String, reason: String): Result<Unit> {
        reconciliationsFlow.value = reconciliationsFlow.value.map {
            if (it.id == recId) it.copy(approvalStatus = ApprovalStatus.REJECTED.name, rejectedReason = reason) else it
        }
        return Result.success(Unit)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InventoryManagementTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testDispatcher = StandardTestDispatcher()

    private val asmAdminProfile = UserProfile(
        id = "asm-uid",
        userId = "asm-uid",
        name = "Prashant Hatkar",
        email = ASM_ADMIN_EMAIL,
        role = "ASM",
        mrId = "asm_prashant"
    )

    private val mrProfile = UserProfile(
        id = "mr1-uid",
        userId = "mr1-uid",
        name = MrStaff.DAYANAND.displayName,
        email = "dayanand@example.com",
        role = "MR",
        mrId = MrStaff.DAYANAND.id
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun parsePurchaseBillJson_extractsPurchaseFreeAndTotalQtyWithCatalogMatch() {
        val json = """
            {
              "supplierName": "Vaidyaratnam Oushadhasala Depot",
              "invoiceNumber": "INV-2026-881",
              "billDate": "2026-12-16",
              "remarks": "Scheme 10+2 free",
              "overallUncertain": false,
              "rows": [
                {
                  "productCode": "VR-01",
                  "productName": "Dhanwantharam Thailam 200ml",
                  "purchaseQty": 10,
                  "freeQty": 2,
                  "totalQty": 0,
                  "unitMrp": 240.0,
                  "unitPtr": 192.0,
                  "isUncertain": false,
                  "uncertaintyNote": ""
                }
              ]
            }
        """.trimIndent()

        val parsed = AiDocumentExtractor.parsePurchaseBillJson(json, null)
        assertEquals("INV-2026-881", parsed.invoiceNumber)
        assertEquals(1, parsed.rows.size)
        val row = parsed.rows.single()
        assertEquals(10L, row.purchaseQty)
        assertEquals(2L, row.freeQty)
        assertEquals(12L, row.totalQty)
        assertEquals("VR-01", row.matchedProductCode)
    }

    @Test
    fun pobDeductionAndCancellation_updatesMainStockLedgerAndExcludesCancelledFromDashboard() = runTest {
        val gateway = InMemoryInventoryGateway(mrProfile)
        gateway.upsertMainStockOpening(
            productCode = "VR-01",
            productName = "Dhanwantharam Thailam (200ml)",
            category = "Thailam",
            packSize = "200ml",
            stockQty = 25L,
            lowStockThreshold = 5L,
            unitMrp = 240.0,
            unitPtr = 192.0,
            remarks = "Opening"
        )
        val vm = SalesViewModel(gateway, mrProfile.userId)
        advanceUntilIdle()

        val month = SalesViewModel.currentMonthIso()
        val lineItem = PobLineItem.calculate(
            productName = "Dhanwantharam Thailam (200ml)",
            quantity = 10,
            mrp = 240.0,
            productCode = "VR-01"
        )

        // Insufficient stock (> 25) must fail without modifying Main Stock
        var failed = false
        val overItem = lineItem.copy(quantity = 30)
        vm.savePobOrder(
            existingId = null,
            mrStaff = MrStaff.DAYANAND,
            orderDate = "$month-17",
            partyName = "Kottakkal Medicals",
            items = listOf(overItem),
            remarks = "",
            submissionKey = "pob_over_1",
            onError = { failed = true }
        )
        advanceUntilIdle()
        assertTrue(failed)
        assertEquals(25L, gateway.stockFlow.value.single().availableStock)

        // Valid POB confirmation deducts 10 units & snapshots 25 -> 15
        vm.savePobOrder(
            existingId = null,
            mrStaff = MrStaff.DAYANAND,
            orderDate = "$month-17",
            partyName = "Kottakkal Medicals",
            items = listOf(lineItem),
            remarks = "Confirmed POB",
            submissionKey = "pob_valid_1"
        )
        advanceUntilIdle()

        // Duplicate retry with identical submissionKey must not double-deduct
        vm.savePobOrder(
            existingId = null,
            mrStaff = MrStaff.DAYANAND,
            orderDate = "$month-17",
            partyName = "Kottakkal Medicals",
            items = listOf(lineItem),
            remarks = "Confirmed POB",
            submissionKey = "pob_valid_1"
        )
        advanceUntilIdle()

        assertEquals(1, gateway.pobFlow.value.size)
        val savedPob = gateway.pobFlow.value.single()
        assertEquals(25L, savedPob.items.single().openingStockSnapshot)
        assertEquals(15L, savedPob.items.single().remainingStockSnapshot)
        assertEquals(15L, gateway.stockFlow.value.single().availableStock)

        val metricsWithPob = vm.dashboardMetrics.first { it.totalPobAmount > 0.0 }
        assertEquals(lineItem.netAmount, metricsWithPob.totalPobAmount, 0.01)

        // Cancel & reverse stock
        vm.cancelPobOrder(
            orderId = savedPob.id,
            reason = "Party requested cancellation"
        )
        advanceUntilIdle()

        assertEquals(25L, gateway.stockFlow.value.single().availableStock)
        assertTrue(gateway.pobFlow.value.single().isCancelled())
        assertTrue(gateway.pobFlow.value.single().stockReversed)
        assertTrue(
            gateway.ledgerFlow.value.any {
                it.transactionType == StockTransactionType.POB_REVERSAL.name && it.quantityChange == 10L
            }
        )

        val metricsAfterCancel = vm.dashboardMetrics.first { it.totalPobAmount == 0.0 }
        assertEquals(0.0, metricsAfterCancel.dayanandSummary.pobTotal, 0.01)
    }

    @Test
    fun purchaseBillAndMonthEndReconciliation_requireAdminApprovalAndBlockMr() = runTest {
        // 1) MR role is blocked from Admin inventory operations
        val mrGateway = InMemoryInventoryGateway(mrProfile)
        val mrVm = SalesViewModel(mrGateway, mrProfile.userId)
        advanceUntilIdle()

        var mrBlocked = false
        mrVm.approvePurchaseBill("bill_1", onError = { mrBlocked = true })
        advanceUntilIdle()
        assertTrue(mrBlocked)

        var mrStockBlocked = false
        mrVm.saveOpeningStockItem(
            productCode = "VR-01",
            productName = "Dhanwantharam",
            category = "Thailam",
            packSize = "200ml",
            stockQty = 99L,
            lowStockThreshold = 10L,
            unitMrp = 240.0,
            unitPtr = 192.0,
            remarks = "",
            submissionKey = "mr_hack",
            onError = { mrStockBlocked = true }
        )
        advanceUntilIdle()
        assertTrue(mrStockBlocked)
        assertTrue(mrGateway.stockFlow.value.isEmpty())

        // 2) ASM Admin: Upload purchase bill -> PENDING_APPROVAL (no stock change yet) -> Approve (adds purchase+free)
        val asmGateway = InMemoryInventoryGateway(asmAdminProfile)
        asmGateway.upsertMainStockOpening(
            productCode = "VR-01",
            productName = "Dhanwantharam Thailam (200ml)",
            category = "Thailam",
            packSize = "200ml",
            stockQty = 20L,
            lowStockThreshold = 5L,
            unitMrp = 240.0,
            unitPtr = 192.0,
            remarks = "Opening"
        )
        val asmVm = SalesViewModel(asmGateway, asmAdminProfile.userId)
        advanceUntilIdle()

        val billItems = listOf(
            PurchaseBillItem.create(
                productCode = "VR-01",
                productName = "Dhanwantharam Thailam (200ml)",
                matchedProductCode = "VR-01",
                matchedProductName = "Dhanwantharam Thailam (200ml)",
                purchaseQty = 10L,
                freeQty = 2L,
                unitMrp = 240.0,
                unitPtr = 192.0
            )
        )
        asmVm.uploadPurchaseBill(
            billDate = "2026-12-17",
            supplierName = "Vaidyaratnam Depot",
            invoiceNumber = "INV-101",
            sourceFileName = "bill.pdf",
            sourceMimeType = "application/pdf",
            documentHash = "b".repeat(64),
            items = billItems,
            remarks = "",
            allowDuplicate = false,
            submissionKey = "bill_up_1"
        )
        advanceUntilIdle()
        val billId = asmGateway.billsFlow.value.single().id
        assertTrue(billId.isNotBlank())
        assertEquals(20L, asmGateway.stockFlow.value.single().availableStock)

        // Duplicate hash must be rejected
        var dupRejected = false
        asmVm.uploadPurchaseBill(
            billDate = "2026-12-17",
            supplierName = "Vaidyaratnam Depot",
            invoiceNumber = "INV-101",
            sourceFileName = "bill.pdf",
            sourceMimeType = "application/pdf",
            documentHash = "b".repeat(64),
            items = billItems,
            remarks = "",
            allowDuplicate = false,
            submissionKey = "bill_up_dup",
            onError = { dupRejected = true }
        )
        advanceUntilIdle()
        assertTrue(dupRejected)

        // Approve adds 10 + 2 = 12 units -> 32 units
        asmVm.approvePurchaseBill(billId)
        advanceUntilIdle()
        assertEquals(32L, asmGateway.stockFlow.value.single().availableStock)

        // 3) Month-End Stock Statement: physical 28 vs system 32 -> SHORTAGE (-4), does not overwrite until approved
        asmVm.uploadStockReconciliation(
            statementDate = "2026-12-31",
            stockistName = "Pune Stockist",
            sourceFileName = "dec_close.pdf",
            sourceMimeType = "application/pdf",
            documentHash = "c".repeat(64),
            physicalItems = listOf(
                ReconciliationItem(
                    productCode = "VR-01",
                    productName = "Dhanwantharam Thailam (200ml)",
                    physicalStock = 28L
                )
            ),
            remarks = "Month-end audit",
            allowDuplicate = false,
            submissionKey = "rec_up_1"
        )
        advanceUntilIdle()
        val rec = asmGateway.reconciliationsFlow.value.single()
        assertEquals(32L, rec.items.single().systemStock)
        assertEquals(28L, rec.items.single().physicalStock)
        assertEquals(-4L, rec.items.single().stockDifference)
        assertEquals(ReconciliationDiffStatus.SHORTAGE.name, rec.items.single().status)
        assertEquals(32L, asmGateway.stockFlow.value.single().availableStock)

        asmVm.approveStockReconciliation(rec.id)
        advanceUntilIdle()
        assertEquals(28L, asmGateway.stockFlow.value.single().availableStock)
        assertTrue(
            asmGateway.ledgerFlow.value.any {
                it.transactionType == StockTransactionType.STOCK_ADJUSTMENT.name && it.quantityChange == -4L
            }
        )
    }

    @Test
    fun inventoryScreen_showsAllTabsForAsmAdminAndReadOnlyTabsForMr() {
        val sampleItems = listOf(
            MainStockItem(
                id = "VR-01",
                productCode = "VR-01",
                productName = "Dhanwantharam Thailam (200ml)",
                availableStock = 8L,
                lowStockThreshold = 10L
            ),
            MainStockItem(
                id = "VR-02",
                productCode = "VR-02",
                productName = "Chyavanaprasam (500g)",
                availableStock = 40L,
                lowStockThreshold = 10L
            )
        )
        composeRule.setContent {
            VaidyaratnamTheme {
                InventoryScreen(
                    userProfile = asmAdminProfile,
                    mainStockState = UiState.Success(sampleItems),
                    purchaseBillsState = UiState.Success(emptyList()),
                    reconciliationsState = UiState.Success(emptyList()),
                    stockLedgerState = UiState.Success(emptyList()),
                    inventoryMetrics = InventorySummaryMetrics(
                        totalProducts = 2,
                        totalAvailableStock = 48L,
                        lowStockCount = 1
                    ),
                    latestPriceList = null,
                    isSubmitting = false,
                    onInitializeCatalog = {},
                    onSaveOpeningStock = { _, _, _, _, _, _, _, _, _, _, done -> done() },
                    onUploadPurchaseBill = { _, _, _, _, _, _, _, _, _, _, done -> done() },
                    onApprovePurchaseBill = {},
                    onRejectPurchaseBill = { _, _ -> },
                    onUploadReconciliation = { _, _, _, _, _, _, _, _, _, done -> done() },
                    onApproveReconciliation = {},
                    onRejectReconciliation = { _, _ -> },
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithTag("inventory_tab_main_stock").assertIsDisplayed()
        composeRule.onNodeWithTag("inventory_tab_purchase_bills").assertIsDisplayed()
        composeRule.onNodeWithTag("inventory_tab_reconciliation").assertIsDisplayed()
        composeRule.onNodeWithTag("inventory_tab_stock_ledger").assertIsDisplayed()
        composeRule.onNodeWithText("Main Stock").assertIsDisplayed()
        composeRule.onNodeWithText("Purchase").assertIsDisplayed()
        composeRule.onNodeWithText("Stock Statement").assertIsDisplayed()
        composeRule.onNodeWithText("Ledger").assertIsDisplayed()

        // Main Stock essentials: Add Opening Stock, Search, Product Name, Available, Low Stock Status
        composeRule.onNodeWithTag("add_opening_stock_button").assertIsDisplayed()
        composeRule.onNodeWithTag("main_stock_search_input").assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("main_stock_card_VR-01"))
        composeRule.onNodeWithText("Dhanwantharam Thailam (200ml)").assertIsDisplayed()
        composeRule.onNodeWithText("Low Stock").assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("main_stock_card_VR-02"))
        composeRule.onNodeWithText("In Stock").assertIsDisplayed()

        // Purchase tab: single Upload Purchase Bill button + Pending & Approved sections
        ShadowSystemClock.advanceBy(Duration.ofMillis(600L))
        composeRule.onNodeWithTag("inventory_tab_purchase_bills").performClick()
        composeRule.waitForIdle()
        ShadowSystemClock.advanceBy(Duration.ofMillis(600L))
        composeRule.onNodeWithTag("upload_purchase_bill_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("purchase_bill_camera_button").assertIsDisplayed()
        composeRule.onNodeWithTag("purchase_bill_gallery_button").assertIsDisplayed()
        composeRule.onNodeWithTag("purchase_bill_pdf_button").assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("pending_approval_header"))
        composeRule.onNodeWithTag("pending_approval_header").assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("approved_bills_header"))
        composeRule.onNodeWithTag("approved_bills_header").assertIsDisplayed()

        // Stock Statement tab: Upload Statement & Compare Stock buttons
        ShadowSystemClock.advanceBy(Duration.ofMillis(600L))
        composeRule.onNodeWithTag("inventory_tab_reconciliation").performClick()
        composeRule.waitForIdle()
        ShadowSystemClock.advanceBy(Duration.ofMillis(600L))
        composeRule.onNodeWithTag("upload_statement_button").assertIsDisplayed()
        composeRule.onNodeWithTag("compare_stock_button").assertIsDisplayed().performClick()
        testDispatcher.scheduler.advanceUntilIdle()
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("submit_reconciliation_button"))
        composeRule.onNodeWithText("System Stock").assertExists()
        composeRule.onNodeWithText("Difference").assertExists()
    }

    @Test
    fun inventoryScreen_mrCannotSeePurchaseOrAdjustmentTabsOrSeedButton() {
        composeRule.setContent {
            VaidyaratnamTheme {
                InventoryScreen(
                    userProfile = mrProfile,
                    mainStockState = UiState.Success(emptyList()),
                    purchaseBillsState = UiState.Success(emptyList()),
                    reconciliationsState = UiState.Success(emptyList()),
                    stockLedgerState = UiState.Success(emptyList()),
                    inventoryMetrics = InventorySummaryMetrics(),
                    latestPriceList = null,
                    isSubmitting = false,
                    onInitializeCatalog = {},
                    onSaveOpeningStock = { _, _, _, _, _, _, _, _, _, _, done -> done() },
                    onUploadPurchaseBill = { _, _, _, _, _, _, _, _, _, _, done -> done() },
                    onApprovePurchaseBill = {},
                    onRejectPurchaseBill = { _, _ -> },
                    onUploadReconciliation = { _, _, _, _, _, _, _, _, _, done -> done() },
                    onApproveReconciliation = {},
                    onRejectReconciliation = { _, _ -> },
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithTag("inventory_tab_main_stock").assertIsDisplayed()
        composeRule.onNodeWithTag("inventory_tab_stock_ledger").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("inventory_tab_purchase_bills").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("inventory_tab_reconciliation").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("add_opening_stock_button").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("seed_catalog_stock_button").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun pobOrdersScreen_displaysLiveStockPreviewInSheetAndCancelButtonOnConfirmedOrder() {
        val sampleStock = MainStockItem(
            id = "VR-01",
            productCode = "VR-01",
            productName = "Dhanwantharam Thailam (200ml)",
            openingStock = 40L,
            availableStock = 30L,
            lowStockThreshold = 10L,
            unitMrp = 240.0,
            unitPtr = 192.0
        )
        val sampleOrder = PobOrder(
            id = "pob_100",
            ownerUid = mrProfile.userId,
            mrId = MrStaff.DAYANAND.id,
            mrName = MrStaff.DAYANAND.displayName,
            orderDate = "2026-12-17",
            monthKey = "2026-12",
            partyName = "Sushruta Ayurvedic Pharmacy",
            items = listOf(
                PobLineItem.calculate(
                    productName = "Dhanwantharam Thailam (200ml)",
                    quantity = 5,
                    mrp = 240.0,
                    productCode = "VR-01",
                    openingStockSnapshot = 35L,
                    remainingStockSnapshot = 30L
                )
            ),
            totalGrossAmount = 1200.0,
            totalDiscountAmount = 240.0,
            totalNetAmount = 960.0,
            status = "CONFIRMED",
            stockDeducted = true
        )

        composeRule.setContent {
            VaidyaratnamTheme {
                PobOrdersScreen(
                    userProfile = mrProfile,
                    ordersState = UiState.Success(listOf(sampleOrder)),
                    selectedMrFilter = MrFilterOption.DAYANAND,
                    isSubmitting = false,
                    openEditorSignal = 0,
                    onSelectMrFilter = {},
                    onSaveOrder = { _, _, _, _, _, _, _, _, done -> done() },
                    onDeleteOrder = { _, _, done -> done() },
                    mainStockItems = listOf(sampleStock),
                    onCancelOrder = { _, _, _, done -> done() }
                )
            }
        }

        composeRule.onNodeWithTag("pob_order_card_pob_100").assertIsDisplayed()
        composeRule.onNodeWithTag("cancel_pob_button_pob_100").assertIsDisplayed()
        composeRule.onNodeWithTag("add_pob_order_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pob_stock_preview_card").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun dashboardScreen_rendersInventoryCardAndOpensInventoryOnClick() {
        var openedTab: InventoryTab? = null
        val metrics = DashboardMetrics(
            monthKey = "2026-12",
            totalSecondarySales = 150000.0,
            totalSecondaryTarget = 300000.0,
            totalPobAmount = 40000.0,
            totalPobTarget = 100000.0,
            totalDoctorCalls = 10L,
            totalRetailCalls = 5L,
            totalReportsCount = 3,
            totalDoctorsCount = 4,
            totalVisitsCount = 5,
            dayanandSummary = MrPerformanceSummary(MrStaff.DAYANAND, 150000.0, 300000.0, 40000.0, 100000.0, 10L, 5L, 3, 4, 5),
            sureshSummary = MrPerformanceSummary(MrStaff.SURESH, 0.0, 380000.0, 0.0, 120000.0, 0L, 0L, 0, 0, 0),
            dailySalesSeries = emptyList()
        )
        val invMetrics = InventorySummaryMetrics(
            totalProducts = 22,
            totalOpeningStock = 567L,
            totalAvailableStock = 640L,
            lowStockCount = 3,
            outOfStockCount = 1,
            totalPurchasedQty = 120L,
            totalPobDeductedQty = 45L,
            totalAdjustedQty = -2L,
            pendingPurchaseBillsCount = 2,
            pendingReconciliationsCount = 1
        )

        composeRule.setContent {
            VaidyaratnamTheme {
                DashboardScreen(
                    userProfile = asmAdminProfile,
                    metrics = metrics,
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
                    inventoryMetrics = invMetrics,
                    onOpenInventory = { openedTab = it }
                )
            }
        }

        composeRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("dashboard_inventory_card"))
        composeRule.onNodeWithTag("dashboard_inventory_card").assertIsDisplayed()
        composeRule.onNodeWithText("22").assertIsDisplayed()
        composeRule.onNodeWithText("640 units").assertIsDisplayed()
        composeRule.onNodeWithTag("open_inventory_button").performClick()
        composeRule.waitForIdle()
        assertEquals(InventoryTab.MAIN_STOCK, openedTab)
    }
}
