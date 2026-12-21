package com.example.ui.screens.inventory

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.PlaylistAddCheck
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.ASM_ADMIN_EMAIL
import com.example.data.model.CompanyPurchaseBill
import com.example.data.model.InventorySummaryMetrics
import com.example.data.model.InventoryTab
import com.example.data.model.MainStockItem
import com.example.data.model.POB_DISCOUNT_PERCENT
import com.example.data.model.PurchaseBillItem
import com.example.data.model.ReconciliationItem
import com.example.data.model.ScannedPriceList
import com.example.data.model.StockLedgerEntry
import com.example.data.model.StockReconciliation
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.VaidyaratnamCatalog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SavingButtonContent
import com.example.ui.components.rememberDebouncedClick
import com.example.ui.components.rememberTapDebouncer
import com.example.viewmodel.InventoryUploadViewModel
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryScreen(
    userProfile: UserProfile,
    mainStockState: UiState<List<MainStockItem>>,
    purchaseBillsState: UiState<List<CompanyPurchaseBill>>,
    reconciliationsState: UiState<List<StockReconciliation>>,
    stockLedgerState: UiState<List<StockLedgerEntry>>,
    inventoryMetrics: InventorySummaryMetrics,
    latestPriceList: ScannedPriceList?,
    isSubmitting: Boolean,
    initialTab: InventoryTab = InventoryTab.MAIN_STOCK,
    onInitializeCatalog: () -> Unit,
    onSaveOpeningStock: (
        productCode: String,
        productName: String,
        category: String,
        packSize: String,
        stockQty: Long,
        lowStockThreshold: Long,
        unitMrp: Double,
        unitPtr: Double,
        remarks: String,
        submissionKey: String,
        onDone: () -> Unit
    ) -> Unit,
    onUploadPurchaseBill: (
        billDate: String,
        supplierName: String,
        invoiceNumber: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<PurchaseBillItem>,
        remarks: String,
        allowDuplicate: Boolean,
        submissionKey: String,
        onDone: () -> Unit
    ) -> Unit,
    onApprovePurchaseBill: (String) -> Unit,
    onRejectPurchaseBill: (String, String) -> Unit,
    onUploadReconciliation: (
        statementDate: String,
        stockistName: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        physicalItems: List<ReconciliationItem>,
        remarks: String,
        allowDuplicate: Boolean,
        submissionKey: String,
        onDone: () -> Unit
    ) -> Unit,
    onApproveReconciliation: (String) -> Unit,
    onRejectReconciliation: (String, String) -> Unit,
    onBack: () -> Unit,
    uploadViewModel: InventoryUploadViewModel = viewModel()
) {
    val isAdmin = UserRole.fromString(userProfile.role) == UserRole.ASM &&
        userProfile.email.equals(ASM_ADMIN_EMAIL, ignoreCase = true)

    val visibleTabs = remember(isAdmin) {
        if (isAdmin) InventoryTab.entries
        else listOf(InventoryTab.MAIN_STOCK, InventoryTab.STOCK_LEDGER)
    }

    var selectedTab by remember(initialTab, visibleTabs) {
        mutableStateOf(if (initialTab in visibleTabs) initialTab else InventoryTab.MAIN_STOCK)
    }
    var showStockEditor by rememberSaveable { mutableStateOf(false) }
    var editingStockItem by remember { mutableStateOf<MainStockItem?>(null) }

    val billDraft by uploadViewModel.billDraft.collectAsStateWithLifecycle()
    val recDraft by uploadViewModel.recDraft.collectAsStateWithLifecycle()
    val mainStockList = (mainStockState as? UiState.Success)?.data.orEmpty()
    val debouncer = rememberTapDebouncer(debounceMillis = 400L)

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = "Stock & Inventory",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            navigationIcon = {
                IconButton(
                    onClick = rememberDebouncedClick(debouncer = debouncer, onClick = onBack),
                    modifier = Modifier.testTag("inventory_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        )

        val selectedIndex = visibleTabs.indexOf(selectedTab).coerceAtLeast(0)
        PrimaryTabRow(selectedTabIndex = selectedIndex) {
            visibleTabs.forEach { tab ->
                Tab(
                    selected = selectedTab == tab,
                    onClick = rememberDebouncedClick(debounceMillis = 200L) { selectedTab = tab },
                    modifier = Modifier.testTag("inventory_tab_${tab.name.lowercase()}")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.title,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            when (selectedTab) {
                InventoryTab.MAIN_STOCK -> MainStockTabContent(
                    isAdmin = isAdmin,
                    mainStockState = mainStockState,
                    metrics = inventoryMetrics,
                    isSubmitting = isSubmitting,
                    onInitializeCatalog = onInitializeCatalog,
                    onAddStockItem = {
                        editingStockItem = null
                        showStockEditor = true
                    },
                    onEditStockItem = { item ->
                        editingStockItem = item
                        showStockEditor = true
                    }
                )
                InventoryTab.PURCHASE_BILLS -> if (isAdmin) {
                    PurchaseBillTab(
                        billsState = purchaseBillsState,
                        draft = billDraft,
                        latestPriceList = latestPriceList,
                        isSubmitting = isSubmitting,
                        uploadViewModel = uploadViewModel,
                        onUploadPurchaseBill = onUploadPurchaseBill,
                        onApproveBill = onApprovePurchaseBill,
                        onRejectBill = onRejectPurchaseBill
                    )
                }
                InventoryTab.RECONCILIATION -> if (isAdmin) {
                    ReconciliationTab(
                        reconciliationsState = reconciliationsState,
                        draft = recDraft,
                        mainStockItems = mainStockList,
                        latestPriceList = latestPriceList,
                        isSubmitting = isSubmitting,
                        uploadViewModel = uploadViewModel,
                        onUploadReconciliation = onUploadReconciliation,
                        onApproveReconciliation = onApproveReconciliation,
                        onRejectReconciliation = onRejectReconciliation
                    )
                }
                InventoryTab.STOCK_LEDGER -> StockLedgerTab(
                    ledgerState = stockLedgerState,
                    mainStockItems = mainStockList
                )
            }
        }
    }

    if (showStockEditor && isAdmin) {
        OpeningStockDialog(
            existing = editingStockItem,
            isSubmitting = isSubmitting,
            onDismiss = {
                if (!isSubmitting) {
                    showStockEditor = false
                    editingStockItem = null
                }
            },
            onSave = { code, name, cat, pack, qty, threshold, mrp, ptr, remarks, key ->
                onSaveOpeningStock(code, name, cat, pack, qty, threshold, mrp, ptr, remarks, key) {
                    showStockEditor = false
                    editingStockItem = null
                }
            }
        )
    }
}

@Composable
private fun MainStockTabContent(
    isAdmin: Boolean,
    mainStockState: UiState<List<MainStockItem>>,
    metrics: InventorySummaryMetrics,
    isSubmitting: Boolean,
    onInitializeCatalog: () -> Unit,
    onAddStockItem: () -> Unit,
    onEditStockItem: (MainStockItem) -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showLowStockOnly by rememberSaveable { mutableStateOf(false) }
    val debouncer = rememberTapDebouncer(debounceMillis = 450L)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            SimpleSummaryStat(
                                label = "Products",
                                value = "${metrics.totalProducts}",
                                valueColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            SimpleSummaryStat(
                                label = "Available",
                                value = "${metrics.totalAvailableStock}",
                                valueColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            SimpleSummaryStat(
                                label = "Low Stock",
                                value = "${metrics.lowStockCount}",
                                valueColor = if (metrics.lowStockCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (isAdmin) {
                            Button(
                                onClick = rememberDebouncedClick(debouncer = debouncer, enabled = !isSubmitting, onClick = onAddStockItem),
                                enabled = !isSubmitting,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("add_opening_stock_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Add Opening Stock",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (metrics.totalProducts == 0) {
                                OutlinedButton(
                                    onClick = rememberDebouncedClick(debouncer = debouncer, enabled = !isSubmitting, onClick = onInitializeCatalog),
                                    enabled = !isSubmitting,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("seed_catalog_stock_button")
                                ) {
                                    Icon(Icons.Filled.PlaylistAddCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Load All Vaidyaratnam Products")
                                }
                            }
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search product by name...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("main_stock_search_input")
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !showLowStockOnly,
                        onClick = rememberDebouncedClick(debounceMillis = 200L) { showLowStockOnly = false },
                        label = { Text("All (${metrics.totalProducts})") },
                        modifier = Modifier.testTag("main_stock_filter_all")
                    )
                    FilterChip(
                        selected = showLowStockOnly,
                        onClick = rememberDebouncedClick(debounceMillis = 200L) { showLowStockOnly = true },
                        label = { Text("Low Stock (${metrics.lowStockCount})") },
                        modifier = Modifier.testTag("main_stock_filter_low")
                    )
                }
            }

            when (mainStockState) {
                is UiState.Loading -> {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.Inventory,
                            title = "Could Not Load Stock",
                            description = mainStockState.message
                        )
                    }
                }
                is UiState.Success -> {
                    val trimmedQuery = searchQuery.trim()
                    val items = mainStockState.data
                        .filter { !showLowStockOnly || it.isLowStock() }
                        .filter { item ->
                            trimmedQuery.isEmpty() ||
                                item.productName.contains(trimmedQuery, ignoreCase = true) ||
                                item.productCode.contains(trimmedQuery, ignoreCase = true)
                        }
                        .sortedBy { it.productName }

                    if (items.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.Inventory,
                                title = when {
                                    trimmedQuery.isNotEmpty() -> "No Product Found"
                                    showLowStockOnly -> "No Low Stock Items"
                                    else -> "No Stock Added Yet"
                                },
                                description = when {
                                    trimmedQuery.isNotEmpty() -> "Try a different product name."
                                    showLowStockOnly -> "All products have enough stock."
                                    isAdmin -> "Tap 'Add Opening Stock' or 'Load All Vaidyaratnam Products' to begin."
                                    else -> "Stock will appear here once ASM Admin adds opening stock."
                                }
                            )
                        }
                    } else {
                        items(items, key = { it.productCode }) { item ->
                            MainStockProductCard(
                                item = item,
                                isAdmin = isAdmin,
                                isSubmitting = isSubmitting,
                                onEdit = { onEditStockItem(item) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SimpleSummaryStat(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MainStockProductCard(
    item: MainStockItem,
    isAdmin: Boolean,
    isSubmitting: Boolean,
    onEdit: () -> Unit
) {
    val isOut = item.availableStock <= 0L
    val isLow = item.isLowStock()
    val statusBg = when {
        isLow -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val statusFg = when {
        isLow -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    val statusLabel = when {
        isOut -> "Out of Stock"
        isLow -> "Low Stock"
        else -> "In Stock"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("main_stock_card_${item.productCode}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.productName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(color = statusBg, shape = MaterialTheme.shapes.small) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isLow) Icons.Filled.Warning else Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = statusFg,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = statusFg
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${item.availableStock}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isLow) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Available",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (isAdmin) {
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = rememberDebouncedClick(enabled = !isSubmitting, onClick = onEdit),
                        enabled = !isSubmitting,
                        modifier = Modifier.testTag("edit_stock_${item.productCode}")
                    ) {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = "Edit Stock for ${item.productName}",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OpeningStockDialog(
    existing: MainStockItem?,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        productCode: String,
        productName: String,
        category: String,
        packSize: String,
        stockQty: Long,
        lowStockThreshold: Long,
        unitMrp: Double,
        unitPtr: Double,
        remarks: String,
        submissionKey: String
    ) -> Unit
) {
    val submissionKey = rememberSaveable(existing?.productCode) { UUID.randomUUID().toString() }
    val defaultProd = VaidyaratnamCatalog.products.first()
    var expanded by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf(existing?.productCode ?: defaultProd.code) }
    var name by remember { mutableStateOf(existing?.productName ?: defaultProd.name) }
    var category by remember { mutableStateOf(existing?.category ?: defaultProd.category) }
    var stockQty by remember { mutableStateOf((existing?.availableStock ?: 100L).toString()) }
    var threshold by remember { mutableStateOf((existing?.lowStockThreshold ?: 15L).toString()) }
    var mrpText by remember { mutableStateOf((existing?.unitMrp ?: defaultProd.mrp).toString()) }
    var remarks by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = {
            Text(if (existing == null) "Add Opening Stock" else "Update Stock (${existing.productName})")
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (existing == null) {
                    ExposedDropdownMenuBox(
                        expanded = expanded,
                        onExpandedChange = { expanded = !expanded }
                    ) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Product Name *") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor()
                        )
                        ExposedDropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false }
                        ) {
                            VaidyaratnamCatalog.products.forEach { prod ->
                                DropdownMenuItem(
                                    text = { Text("${prod.code} • ${prod.name}") },
                                    onClick = {
                                        code = prod.code
                                        name = prod.name
                                        category = prod.category
                                        mrpText = prod.mrp.toString()
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it },
                        label = { Text("Product Code *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = stockQty,
                        onValueChange = { stockQty = it.filter(Char::isDigit) },
                        label = { Text(if (existing == null) "Opening Qty" else "Available Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("opening_stock_qty_input")
                    )
                    OutlinedTextField(
                        value = threshold,
                        onValueChange = { threshold = it.filter(Char::isDigit) },
                        label = { Text("Low Alert Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = mrpText,
                    onValueChange = { mrpText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("MRP (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = remarks,
                    onValueChange = { remarks = it },
                    label = { Text("Note (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (!errorMsg.isNullOrBlank()) {
                    Text(text = errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = rememberDebouncedClick(debounceMillis = 800L, enabled = !isSubmitting) {
                    val qty = stockQty.toLongOrNull()
                    val low = threshold.toLongOrNull() ?: 15L
                    val mrp = mrpText.toDoubleOrNull() ?: 0.0
                    if (name.trim().length < 2 || code.trim().isEmpty() || qty == null || qty < 0L) {
                        errorMsg = "Enter valid product name, code, and quantity."
                        return@rememberDebouncedClick
                    }
                    val ptr = mrp * (1.0 - POB_DISCOUNT_PERCENT / 100.0)
                    onSave(code.trim(), name.trim(), category.trim(), "", qty, low, mrp, ptr, remarks.trim(), submissionKey)
                },
                enabled = !isSubmitting,
                modifier = Modifier.testTag("save_opening_stock_button")
            ) {
                if (isSubmitting) {
                    SavingButtonContent(label = "Saving...", color = MaterialTheme.colorScheme.primary)
                } else {
                    Text("Save Stock")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("Cancel") }
        }
    )
}
