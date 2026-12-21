package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.MrStaff
import com.example.data.model.PrimaryOrder
import com.example.data.model.PrimaryOrderItem
import com.example.data.model.ProductPackVariant
import com.example.data.model.ScannedPriceList
import com.example.data.model.ScannedStockStatement
import com.example.data.model.Stockist
import com.example.data.model.StockistProductStock
import com.example.ui.components.formatInrExact
import com.example.viewmodel.PreparedPurchaseConfirmation
import com.example.viewmodel.StockistPurchasePdfViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class MrStockistRollup(
    val mrStaff: MrStaff,
    val stockistCount: Int,
    val openingValue: Double,
    val purchaseValue: Double,
    val secondarySalesValue: Double,
    val closingValue: Double,
    val purchaseOrderCount: Int,
    val statementCount: Int
)

fun computeMrStockistRollup(
    mr: MrStaff,
    monthKey: String,
    stockists: List<Stockist>,
    stockEntries: List<StockistProductStock>,
    primaryOrders: List<PrimaryOrder>,
    stockStatements: List<ScannedStockStatement>
): MrStockistRollup {
    val mrStockists = stockists.filter { it.mrId == mr.id }
    val mrStock = stockEntries.filter { it.mrId == mr.id && it.month == monthKey }
    val mrOrders = primaryOrders.filter { it.mrId == mr.id && it.month == monthKey }
    val mrStatements = stockStatements.filter { it.mrId == mr.id && it.monthKey == monthKey }

    val opening = mrStock.sumOf { it.openingValue }
    val purchaseFromStock = mrStock.sumOf { it.primaryPurchaseValue }
    val purchaseVal = if (purchaseFromStock > 0.0) purchaseFromStock else mrOrders.sumOf { it.totalAmount }
    val sales = mrStock.sumOf { it.secondarySalesValue }
    val closing = mrStock.sumOf { it.computedClosingValue() }

    return MrStockistRollup(
        mrStaff = mr,
        stockistCount = mrStockists.size,
        openingValue = opening,
        purchaseValue = purchaseVal,
        secondarySalesValue = sales,
        closingValue = closing,
        purchaseOrderCount = mrOrders.size,
        statementCount = mrStatements.size
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MrWiseStockistHubScreen(
    isAdmin: Boolean,
    assignedMr: MrStaff,
    selectedMonth: String,
    stockists: List<Stockist>,
    stockEntries: List<StockistProductStock>,
    primaryOrders: List<PrimaryOrder>,
    stockStatements: List<ScannedStockStatement>,
    variants: List<ProductPackVariant>,
    onSaveStockist: (
        existingId: String?,
        mrStaff: MrStaff,
        stockistName: String,
        ownerName: String,
        mobile: String,
        address: String,
        status: String,
        onError: (String) -> Unit,
        onComplete: () -> Unit
    ) -> Unit,
    onOpenStockEntry: (Stockist) -> Unit,
    onOpenPrimaryOrders: () -> Unit,
    onUploadStatement: () -> Unit,
    onCarryForward: (Stockist, String) -> Unit,
    onBack: () -> Unit,
    latestPriceList: ScannedPriceList? = null,
    onSavePurchasePdf: (PreparedPurchaseConfirmation, onError: (String) -> Unit, onComplete: () -> Unit) -> Unit = { _, onError, _ ->
        onError("Purchase bill PDF saving is not connected.")
    },
    purchasePdfViewModel: StockistPurchasePdfViewModel = viewModel(),
    initialTab: Int = 0
) {
    // Non-admin MR is strictly locked to their own assigned MR ID.
    var selectedMrFilter by remember(isAdmin, assignedMr) {
        mutableStateOf<MrStaff?>(if (isAdmin) null else assignedMr)
    }
    var selectedStockistId by remember { mutableStateOf<String?>(null) }
    var activeTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 4)) }
    LaunchedEffect(initialTab) {
        activeTab = initialTab.coerceIn(0, 4)
    }
    var showAddEditDialog by remember { mutableStateOf(false) }
    var editingStockist by remember { mutableStateOf<Stockist?>(null) }
    val pdfState by purchasePdfViewModel.uiState.collectAsState()
    val todayDate = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }

    val visibleStockists = remember(stockists, selectedMrFilter, isAdmin, assignedMr) {
        stockists.filter {
            if (!isAdmin) it.mrId == assignedMr.id
            else selectedMrFilter == null || it.mrId == selectedMrFilter?.id
        }.sortedWith(compareBy({ it.mrName }, { it.stockistName }))
    }

    val activeStockist = remember(visibleStockists, selectedStockistId) {
        visibleStockists.firstOrNull { it.id == selectedStockistId }
    }

    val scopedStock = remember(stockEntries, selectedMonth, selectedMrFilter, activeStockist, isAdmin, assignedMr) {
        stockEntries.filter { entry ->
            entry.month == selectedMonth &&
                (if (!isAdmin) entry.mrId == assignedMr.id else selectedMrFilter == null || entry.mrId == selectedMrFilter?.id) &&
                (activeStockist == null || entry.stockistId == activeStockist.id)
        }.sortedWith(compareBy({ it.stockistName }, { it.productName }, { it.packSizeLabel }))
    }

    val scopedPurchases = remember(primaryOrders, selectedMonth, selectedMrFilter, activeStockist, isAdmin, assignedMr) {
        primaryOrders.filter { order ->
            order.month == selectedMonth &&
                (if (!isAdmin) order.mrId == assignedMr.id else selectedMrFilter == null || order.mrId == selectedMrFilter?.id) &&
                (activeStockist == null || order.stockistId == activeStockist.id)
        }.sortedByDescending { it.orderDate }
    }

    val scopedStatements = remember(stockStatements, selectedMonth, selectedMrFilter, activeStockist, isAdmin, assignedMr) {
        stockStatements.filter { stmt ->
            stmt.monthKey == selectedMonth &&
                (if (!isAdmin) stmt.mrId == assignedMr.id else selectedMrFilter == null || stmt.mrId == selectedMrFilter?.id) &&
                (activeStockist == null || stmt.stockistName.equals(activeStockist.stockistName, ignoreCase = true))
        }.sortedByDescending { it.statementDate }
    }

    val mrRollups = remember(stockists, stockEntries, primaryOrders, stockStatements, selectedMonth) {
        MrStaff.entries.map { mr ->
            computeMrStockistRollup(mr, selectedMonth, stockists, stockEntries, primaryOrders, stockStatements)
        }
    }

    val totalOpening = scopedStock.sumOf { it.openingValue }
    val totalPurchase = scopedStock.sumOf { it.primaryPurchaseValue }.takeIf { it > 0.0 }
        ?: scopedPurchases.sumOf { it.totalAmount }
    val totalSales = scopedStock.sumOf { it.secondarySalesValue }
    val totalClosing = scopedStock.sumOf { it.computedClosingValue() }

    val tabs = listOf("Stockists", "Stock", "Purchases", "Statements", "Closing")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TopAppBar(
            title = {
                Column {
                    Text("MR Wise Stockist Management", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "$selectedMonth • ${if (isAdmin) (selectedMrFilter?.displayName ?: "All MRs") else assignedMr.displayName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("mr_stockist_hub_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            windowInsets = WindowInsets(0.dp),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
        )

        PrimaryTabRow(selectedTabIndex = activeTab) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = activeTab == idx,
                    onClick = { activeTab = idx },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("mr_stockist_tab_${label.lowercase(Locale.US)}")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (activeTab == idx) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // ASM MR Selector & Side-by-Side Comparison
                if (isAdmin) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedMrFilter == null,
                                onClick = {
                                    selectedMrFilter = null
                                    selectedStockistId = null
                                },
                                label = { Text("All MRs") },
                                modifier = Modifier.testTag("mr_hub_filter_all")
                            )
                            MrStaff.entries.forEach { mr ->
                                FilterChip(
                                    selected = selectedMrFilter == mr,
                                    onClick = {
                                        selectedMrFilter = mr
                                        selectedStockistId = null
                                    },
                                    label = { Text(mr.displayName) },
                                    modifier = Modifier.testTag("mr_hub_filter_${mr.id}")
                                )
                            }
                        }
                    }

                    if (selectedMrFilter == null) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                mrRollups.forEach { rollup ->
                                    Card(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                selectedMrFilter = rollup.mrStaff
                                                selectedStockistId = null
                                            },
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                rollup.mrStaff.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text("${rollup.stockistCount} Stockist(s) • ${rollup.purchaseOrderCount} Purchase(s)", style = MaterialTheme.typography.labelSmall)
                                            Text("Closing: ${formatInrExact(rollup.closingValue)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                            Text("${rollup.statementCount} Statement(s)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Active Stockist Filter Chips (when MR has stockists)
                if (visibleStockists.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = activeStockist == null,
                                onClick = { selectedStockistId = null },
                                label = { Text("All Stockists (${visibleStockists.size})") }
                            )
                            visibleStockists.forEach { st ->
                                FilterChip(
                                    selected = activeStockist?.id == st.id,
                                    onClick = { selectedStockistId = st.id },
                                    label = { Text(st.stockistName) }
                                )
                            }
                        }
                    }
                }

                // Live Summary Card (Closing = Opening + Purchase - Secondary Sales)
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Stock Summary (Closing = Opening + Purchase - Sales)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                SummaryCell("Opening", formatInrExact(totalOpening))
                                SummaryCell("Purchase", formatInrExact(totalPurchase))
                                SummaryCell("Sales", formatInrExact(totalSales))
                                SummaryCell("Closing", formatInrExact(totalClosing), highlight = true)
                            }
                        }
                    }
                }

                // Tab Body
                when (activeTab) {
                    0 -> { // Stockists
                        item {
                            Button(
                                onClick = {
                                    editingStockist = null
                                    showAddEditDialog = true
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("mr_hub_add_stockist_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add Stockist")
                            }
                        }
                        if (visibleStockists.isEmpty()) {
                            item { EmptyHubCard(Icons.Filled.Store, "No Stockists Found", "Add a stockist to track independent stock, purchases, statements, and closing balances.") }
                        } else {
                            items(visibleStockists, key = { it.id }) { st ->
                                val stStock = stockEntries.filter { it.stockistId == st.id && it.month == selectedMonth }
                                val stClosing = stStock.sumOf { it.computedClosingValue() }
                                val stPurchCount = primaryOrders.count { it.stockistId == st.id && it.month == selectedMonth }
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedStockistId = st.id
                                            activeTab = 1
                                        },
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(st.stockistName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                                Text("MR: ${st.mrName} • Owner: ${st.ownerName.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            IconButton(onClick = {
                                                editingStockist = st
                                                showAddEditDialog = true
                                            }) {
                                                Icon(Icons.Filled.Edit, contentDescription = "Edit Stockist", tint = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                        Text("Closing: ${formatInrExact(stClosing)} • Primary Orders: $stPurchCount • Status: ${st.status}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(onClick = { onOpenStockEntry(st) }, modifier = Modifier.height(48.dp)) {
                                                Text("Edit Stock")
                                            }
                                            OutlinedButton(onClick = { onCarryForward(st, selectedMonth) }, modifier = Modifier.height(48.dp)) {
                                                Text("Carry Fwd")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> { // Stock Details
                        item {
                            if (activeStockist != null) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { onOpenStockEntry(activeStockist) }, modifier = Modifier.weight(1f).height(48.dp)) {
                                        Icon(Icons.Filled.Warehouse, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Update Stock")
                                    }
                                    OutlinedButton(onClick = { onCarryForward(activeStockist, selectedMonth) }, modifier = Modifier.weight(1f).height(48.dp)) {
                                        Text("Carry Fwd")
                                    }
                                }
                            } else {
                                Text("Select a stockist chip above to update or carry forward stock.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (scopedStock.isEmpty()) {
                            item { EmptyHubCard(Icons.Filled.Warehouse, "No Stock Records for $selectedMonth", "Add opening stock or carry forward from the previous month.") }
                        } else {
                            items(scopedStock, key = { it.id }) { row ->
                                StockBreakdownCard(row)
                            }
                        }
                    }

                    2 -> { // Purchases
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        val defaultMrForBill = selectedMrFilter ?: assignedMr
                                        val defaultDate = if (todayDate.startsWith(selectedMonth)) todayDate else "$selectedMonth-01"
                                        purchasePdfViewModel.open(
                                            stockist = activeStockist ?: visibleStockists.firstOrNull(),
                                            defaultMr = defaultMrForBill,
                                            defaultDate = defaultDate
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("mr_hub_upload_purchase_pdf_button")
                                ) {
                                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Upload Purchase Bill PDF")
                                }
                                OutlinedButton(
                                    onClick = onOpenPrimaryOrders,
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("mr_hub_open_purchases_button")
                                ) {
                                    Icon(Icons.Filled.LocalShipping, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add / Manage Primary Purchases")
                                }
                            }
                        }
                        if (scopedPurchases.isEmpty()) {
                            item { EmptyHubCard(Icons.Filled.LocalShipping, "No Purchase Entries for $selectedMonth", "Upload a Purchase Bill PDF or add a primary order for a stockist. Primary purchases stay separate from secondary sales.") }
                        } else {
                            items(scopedPurchases, key = { it.id }) { po ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(po.stockistName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(formatInrExact(po.totalAmount), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        }
                                        Text("${po.orderDate} • MR: ${po.mrName} • ${po.items.size} item(s) • ${po.totalQuantity} units", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (po.invoiceNumber.isNotBlank() || po.supplierName.isNotBlank()) {
                                            Text(
                                                listOfNotNull(
                                                    po.invoiceNumber.takeIf { it.isNotBlank() }?.let { "Invoice #$it" },
                                                    po.supplierName.takeIf { it.isNotBlank() }?.let { "Supplier: $it" }
                                                ).joinToString(" • "),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        if (po.batchSummary.isNotBlank()) {
                                            Text("Batches: ${po.batchSummary}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        if (po.sourceFileName.isNotBlank()) {
                                            Text(
                                                "PDF: ${po.sourceFileName}${if (po.sourcePageCount > 0) " (${po.sourcePageCount}p)" else ""}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        po.items.take(4).forEach { item ->
                                            val batchSuffix = if (item.batchNumber.isNotBlank()) " [${item.batchNumber}]" else ""
                                            Text("• ${item.productName} (${item.packSizeLabel})$batchSuffix × ${item.quantity} = ${formatInrExact(item.total)}", style = MaterialTheme.typography.labelSmall)
                                        }
                                        if (po.items.size > 4) {
                                            Text("+${po.items.size - 4} more item(s)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    3 -> { // Stock Statements
                        item {
                            Button(
                                onClick = onUploadStatement,
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("mr_hub_upload_statement_button")
                            ) {
                                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Upload Stock Statement (PDF / Image / Excel)")
                            }
                        }
                        if (scopedStatements.isEmpty()) {
                            item { EmptyHubCard(Icons.Filled.Description, "No Stock Statements for $selectedMonth", "Upload stockist statements to compare physical closing balances.") }
                        } else {
                            items(scopedStatements, key = { it.id }) { stmt ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(stmt.stockistName.ifBlank { "Unnamed Stockist" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(formatInrExact(stmt.totalStockValue), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        }
                                        Text("${stmt.statementDate} • MR: ${stmt.mrName} • ${stmt.items.size} SKU(s) • ${stmt.totalQuantity} units", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (stmt.sourceFileName.isNotBlank()) {
                                            Text("File: ${stmt.sourceFileName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    4 -> { // Closing Stock Calculations
                        if (scopedStock.isEmpty()) {
                            item { EmptyHubCard(Icons.Filled.Calculate, "No Closing Stock Data Yet", "Once opening stock, purchases, and secondary sales are recorded, closing calculations appear here.") }
                        } else {
                            items(scopedStock, key = { "closing_${it.id}" }) { row ->
                                StockBreakdownCard(row, emphasizeFormula = true)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddEditDialog) {
        var mrChoice by remember(editingStockist, selectedMrFilter, assignedMr) {
            mutableStateOf(
                when {
                    editingStockist != null -> MrStaff.fromId(editingStockist!!.mrId)
                    isAdmin -> selectedMrFilter ?: MrStaff.DAYANAND
                    else -> assignedMr
                }
            )
        }
        var name by remember(editingStockist) { mutableStateOf(editingStockist?.stockistName.orEmpty()) }
        var owner by remember(editingStockist) { mutableStateOf(editingStockist?.ownerName.orEmpty()) }
        var mobile by remember(editingStockist) { mutableStateOf(editingStockist?.mobile.orEmpty()) }
        var address by remember(editingStockist) { mutableStateOf(editingStockist?.address.orEmpty()) }
        var status by remember(editingStockist) { mutableStateOf(editingStockist?.status ?: "ACTIVE") }
        var isSaving by remember(editingStockist) { mutableStateOf(false) }
        var dialogError by remember(editingStockist) { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { if (!isSaving) showAddEditDialog = false },
            title = { Text(if (editingStockist == null) "Add Stockist" else "Edit Stockist") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isAdmin) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MrStaff.entries.forEach { mr ->
                                FilterChip(
                                    selected = mrChoice == mr,
                                    onClick = {
                                        mrChoice = mr
                                        dialogError = null
                                    },
                                    enabled = !isSaving,
                                    label = { Text(mr.displayName.substringBefore(" ")) }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            dialogError = null
                        },
                        enabled = !isSaving,
                        label = { Text("Stockist Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("mr_hub_stockist_name_input")
                    )
                    OutlinedTextField(
                        value = owner,
                        onValueChange = {
                            owner = it
                            dialogError = null
                        },
                        enabled = !isSaving,
                        label = { Text("Owner Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("mr_hub_stockist_owner_input")
                    )
                    OutlinedTextField(
                        value = mobile,
                        onValueChange = {
                            mobile = it.filter { ch -> ch.isDigit() || ch == '+' }.take(13)
                            dialogError = null
                        },
                        enabled = !isSaving,
                        label = { Text("Mobile Number *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("mr_hub_stockist_mobile_input")
                    )
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        enabled = !isSaving,
                        label = { Text("Address") },
                        modifier = Modifier.fillMaxWidth().testTag("mr_hub_stockist_address_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ACTIVE", "INACTIVE").forEach { st ->
                            FilterChip(
                                selected = status == st,
                                onClick = { status = st },
                                enabled = !isSaving,
                                label = { Text(st) }
                            )
                        }
                    }
                    dialogError?.let { errText ->
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().testTag("mr_hub_stockist_error_banner")
                        ) {
                            Text(
                                text = errText,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSaving,
                    modifier = Modifier.testTag("mr_hub_save_stockist_button"),
                    onClick = {
                        val cleanName = name.trim()
                        val cleanOwner = owner.trim()
                        val cleanMobile = mobile.trim()
                        val digitCount = cleanMobile.count { it.isDigit() }
                        when {
                            cleanName.length < 2 -> dialogError = "Enter a valid stockist name (at least 2 characters)."
                            cleanOwner.length < 2 -> dialogError = "Owner name is required (at least 2 characters)."
                            digitCount < 10 -> dialogError = "Enter a valid 10-digit mobile number."
                            else -> {
                                dialogError = null
                                isSaving = true
                                onSaveStockist(
                                    editingStockist?.id,
                                    mrChoice,
                                    cleanName,
                                    cleanOwner,
                                    cleanMobile,
                                    address.trim(),
                                    status,
                                    { errMsg ->
                                        isSaving = false
                                        dialogError = errMsg
                                    },
                                    {
                                        isSaving = false
                                        dialogError = null
                                        showAddEditDialog = false
                                        editingStockist = null
                                    }
                                )
                            }
                        }
                    }
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Saving...")
                    } else {
                        Text("Save")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSaving,
                    onClick = { showAddEditDialog = false }
                ) { Text("Cancel") }
            }
        )
    }

    StockistPurchasePdfSheet(
        state = pdfState,
        pdfViewModel = purchasePdfViewModel,
        isAdmin = isAdmin,
        assignedMr = assignedMr,
        visibleStockists = visibleStockists,
        existingOrders = primaryOrders,
        variants = variants,
        latestPriceList = latestPriceList,
        onConfirmSave = { prepared ->
            onSavePurchasePdf(
                prepared,
                { errMsg -> purchasePdfViewModel.onSaveError(errMsg) },
                { purchasePdfViewModel.onSaveSuccess(prepared) }
            )
        },
        onDismiss = { purchasePdfViewModel.close() }
    )
}

@Composable
private fun SummaryCell(label: String, value: String, highlight: Boolean = false) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun StockBreakdownCard(row: StockistProductStock, emphasizeFormula: Boolean = false) {
    val closingQty = row.computedClosingQty()
    val closingVal = row.computedClosingValue()
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${row.productName} ${if (row.packSizeLabel.isNotBlank()) "(${row.packSizeLabel})" else ""}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text("${row.stockistName} • MR: ${row.mrName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = "Close: $closingQty | ${formatInrExact(closingVal)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            HorizontalDivider()
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SummaryCell("Opening", "${row.openingQty} (${formatInrExact(row.openingValue)})")
                SummaryCell("+ Purchase", "${row.primaryPurchaseQty} (${formatInrExact(row.primaryPurchaseValue)})")
                SummaryCell("- Sales", "${row.secondarySalesQty} (${formatInrExact(row.secondarySalesValue)})")
            }
            if (emphasizeFormula) {
                Text(
                    text = "Formula: ${formatInrExact(row.openingValue)} + ${formatInrExact(row.primaryPurchaseValue)} - ${formatInrExact(row.secondarySalesValue)} = ${formatInrExact(closingVal)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun EmptyHubCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
