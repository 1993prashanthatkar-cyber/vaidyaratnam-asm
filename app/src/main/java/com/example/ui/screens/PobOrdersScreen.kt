package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.MainStockItem
import com.example.data.model.MrFilterOption
import com.example.data.model.MrStaff
import com.example.data.model.PobLineItem
import com.example.data.model.PobOrder
import com.example.data.model.ProductPackVariant
import com.example.data.model.ScannedPriceList
import com.example.data.model.Stockist
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.VaidyaratnamCatalog
import com.example.data.model.normalizeStockDocId
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SavingButtonContent
import com.example.ui.components.formatInrExact
import com.example.ui.components.rememberDebouncedClick
import com.example.ui.components.rememberTapDebouncer
import com.example.util.MasterCatalogEntry
import com.example.util.ProductCatalogMatcher
import com.example.viewmodel.SalesViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PobOrdersScreen(
    userProfile: UserProfile,
    ordersState: UiState<List<PobOrder>>,
    selectedMrFilter: MrFilterOption,
    isSubmitting: Boolean,
    openEditorSignal: Int,
    onSelectMrFilter: (MrFilterOption) -> Unit,
    onSaveOrder: (
        existingId: String?,
        mrStaff: MrStaff,
        orderDate: String,
        partyName: String,
        items: List<PobLineItem>,
        remarks: String,
        submissionKey: String,
        onError: () -> Unit,
        onComplete: () -> Unit
    ) -> Unit,
    onDeleteOrder: (orderId: String, onError: () -> Unit, onComplete: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    onConsumeEditorSignal: () -> Unit = {},
    onOpenOrderScanner: () -> Unit = {},
    mainStockItems: List<MainStockItem> = emptyList(),
    onCancelOrder: ((orderId: String, reason: String, onError: () -> Unit, onComplete: () -> Unit) -> Unit)? = null,
    latestPriceList: ScannedPriceList? = null,
    stockists: List<Stockist> = emptyList(),
    variants: List<ProductPackVariant> = emptyList(),
    onSaveOrderWithStockist: ((
        existingId: String?,
        mrStaff: MrStaff,
        orderDate: String,
        partyName: String,
        stockistId: String,
        stockistName: String,
        items: List<PobLineItem>,
        remarks: String,
        onComplete: () -> Unit
    ) -> Unit)? = null
) {
    val isAdmin = UserRole.fromString(userProfile.role) == UserRole.ASM
    var showFormSheet by rememberSaveable { mutableStateOf(false) }
    var editingOrder by remember { mutableStateOf<PobOrder?>(null) }
    var deleteCandidate by remember { mutableStateOf<PobOrder?>(null) }
    var cancelCandidate by remember { mutableStateOf<PobOrder?>(null) }
    val screenDebouncer = rememberTapDebouncer(debounceMillis = 450L)

    LaunchedEffect(openEditorSignal) {
        if (openEditorSignal > 0) {
            editingOrder = null
            showFormSheet = true
            onConsumeEditorSignal()
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Product-wise POB Entry",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Personal Order Booking with Automatic 20% Trade Discount",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = rememberDebouncedClick(debouncer = screenDebouncer, onClick = onOpenOrderScanner),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("pob_scan_order_button")
                ) {
                    Icon(Icons.Filled.DocumentScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scan Order")
                }
            }

            if (isAdmin) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MrFilterOption.entries.forEach { option ->
                        FilterChip(
                            selected = selectedMrFilter == option,
                            onClick = rememberDebouncedClick(debounceMillis = 300L) {
                                onSelectMrFilter(option)
                            },
                            label = { Text(option.label) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            when (ordersState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    EmptyStateCard(
                        icon = Icons.Filled.ShoppingBag,
                        title = "Unable to Load POB Orders",
                        description = ordersState.message
                    )
                }
                is UiState.Success -> {
                    val filtered = remember(ordersState.data, selectedMrFilter, isAdmin) {
                        ordersState.data
                            .filter { ord ->
                                if (!isAdmin) true
                                else selectedMrFilter.mrStaff == null || ord.mrId == selectedMrFilter.mrStaff.id
                            }
                            .sortedByDescending { it.orderDate }
                    }

                    if (filtered.isEmpty()) {
                        EmptyStateCard(
                            icon = Icons.Filled.ShoppingBag,
                            title = "No POB Orders Recorded",
                            description = "Tap + to book Vaidyaratnam products by quantity and MRP with automatic 20% discount calculation."
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 84.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filtered, key = { it.id }) { order ->
                                PobOrderCard(
                                    order = order,
                                    isSubmitting = isSubmitting,
                                    canCancel = onCancelOrder != null && !order.isCancelled(),
                                    onEdit = rememberDebouncedClick(
                                        debouncer = screenDebouncer,
                                        enabled = !isSubmitting && !order.isCancelled()
                                    ) {
                                        editingOrder = order
                                        showFormSheet = true
                                    },
                                    onCancel = rememberDebouncedClick(
                                        debouncer = screenDebouncer,
                                        enabled = !isSubmitting && !order.isCancelled()
                                    ) {
                                        cancelCandidate = order
                                    },
                                    onDelete = rememberDebouncedClick(
                                        debouncer = screenDebouncer,
                                        enabled = !isSubmitting
                                    ) {
                                        deleteCandidate = order
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = rememberDebouncedClick(
                debouncer = screenDebouncer,
                enabled = !isSubmitting
            ) {
                editingOrder = null
                showFormSheet = true
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_pob_order_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "New POB Order")
        }
    }

    if (showFormSheet) {
        PobOrderFormSheet(
            isAdmin = isAdmin,
            defaultMr = if (isAdmin) {
                selectedMrFilter.mrStaff ?: MrStaff.DAYANAND
            } else {
                MrStaff.fromId(userProfile.mrId)
            },
            existing = editingOrder,
            mainStockItems = mainStockItems,
            latestPriceList = latestPriceList,
            stockists = stockists,
            variants = variants,
            isSubmitting = isSubmitting,
            onDismiss = {
                if (!isSubmitting) {
                    showFormSheet = false
                    editingOrder = null
                }
            },
            onSave = { mr, date, party, stockistId, stockistName, items, remarks, submissionKey, onError ->
                if (onSaveOrderWithStockist != null && stockistId.isNotBlank()) {
                    onSaveOrderWithStockist(editingOrder?.id, mr, date, party, stockistId, stockistName, items, remarks) {
                        showFormSheet = false
                        editingOrder = null
                    }
                    onError()
                } else {
                    onSaveOrder(editingOrder?.id, mr, date, party, items, remarks, submissionKey, onError) {
                        showFormSheet = false
                        editingOrder = null
                    }
                }
            }
        )
    }

    cancelCandidate?.let { order ->
        var reason by remember(order.id) { mutableStateOf("") }
        var localCancelling by remember(order.id) { mutableStateOf(false) }
        val lock = isSubmitting || localCancelling
        AlertDialog(
            onDismissRequest = { if (!lock) cancelCandidate = null },
            title = { Text("Cancel POB & Reverse Stock?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Cancelling order for ${order.partyName} (${order.orderDate}) will automatically restore all deducted quantities back to Main Stock."
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Cancellation Reason") },
                        placeholder = { Text("e.g., Party requested cancellation") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pob_cancel_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = rememberDebouncedClick(debounceMillis = 800L, enabled = !lock) {
                        if (localCancelling) return@rememberDebouncedClick
                        localCancelling = true
                        onCancelOrder?.invoke(
                            order.id,
                            reason.trim().ifBlank { "Cancelled by user" },
                            { localCancelling = false }
                        ) {
                            cancelCandidate = null
                        }
                    },
                    enabled = !lock,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_cancel_pob_button")
                ) {
                    if (lock) {
                        SavingButtonContent(label = "Reversing...", color = MaterialTheme.colorScheme.error)
                    } else {
                        Text("Confirm Cancellation")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = rememberDebouncedClick(enabled = !lock) { cancelCandidate = null },
                    enabled = !lock
                ) { Text("Keep Order") }
            }
        )
    }

    deleteCandidate?.let { order ->
        var localDeleting by remember(order.id) { mutableStateOf(false) }
        val deleteLocked = isSubmitting || localDeleting
        AlertDialog(
            onDismissRequest = { if (!deleteLocked) deleteCandidate = null },
            title = { Text("Delete POB Order?") },
            text = { Text("Delete order for ${order.partyName} (${order.orderDate}) worth ${formatInrExact(order.totalNetAmount)}? Any active deducted stock will be reversed.") },
            confirmButton = {
                Button(
                    onClick = rememberDebouncedClick(debounceMillis = 800L, enabled = !deleteLocked) {
                        if (localDeleting) return@rememberDebouncedClick
                        localDeleting = true
                        onDeleteOrder(
                            order.id,
                            { localDeleting = false }
                        ) {
                            deleteCandidate = null
                        }
                    },
                    enabled = !deleteLocked,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    if (deleteLocked) {
                        SavingButtonContent(
                            label = "Deleting...",
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        Text("Delete")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = rememberDebouncedClick(enabled = !deleteLocked) {
                        deleteCandidate = null
                    },
                    enabled = !deleteLocked
                ) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PobOrderCard(
    order: PobOrder,
    isSubmitting: Boolean,
    canCancel: Boolean,
    onEdit: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val cancelled = order.isCancelled()
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pob_order_card_${order.id}"),
        colors = CardDefaults.cardColors(
            containerColor = if (cancelled) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = order.partyName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            color = if (cancelled) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = when {
                                    cancelled && order.stockReversed -> "CANCELLED • Reversed"
                                    cancelled -> "CANCELLED"
                                    order.stockDeducted -> "CONFIRMED • Stock Deducted"
                                    else -> "CONFIRMED"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (cancelled) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            append("${order.orderDate} • ${order.mrName}")
                            if (order.stockistName.isNotBlank()) append(" • Stockist: ${order.stockistName}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    if (!cancelled) {
                        IconButton(onClick = onEdit, enabled = !isSubmitting) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit POB", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    if (canCancel) {
                        IconButton(
                            onClick = onCancel,
                            enabled = !isSubmitting,
                            modifier = Modifier.testTag("cancel_pob_button_${order.id}")
                        ) {
                            Icon(Icons.Filled.Cancel, contentDescription = "Cancel & Reverse POB Stock", tint = MaterialTheme.colorScheme.tertiary)
                        }
                    }
                    IconButton(onClick = onDelete, enabled = !isSubmitting) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete POB", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            if (cancelled && order.cancelledReason.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Cancelled: ${order.cancelledReason}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            order.items.forEach { item ->
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = buildString {
                                append(item.productName)
                                if (item.packSizeLabel.isNotBlank()) append(" (${item.packSizeLabel})")
                                append(" × ${item.quantity}")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (item.ptr > 0.0) {
                                "MRP ${formatInrExact(item.mrp)} | PTR ${formatInrExact(item.ptr)} → Net ${formatInrExact(item.netAmount)}"
                            } else {
                                "MRP ${formatInrExact(item.mrp)} → Net ${formatInrExact(item.netAmount)}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (item.openingStockSnapshot > 0L || item.remainingStockSnapshot > 0L) {
                        Text(
                            text = "Opening: ${item.openingStockSnapshot} | POB Qty: ${item.quantity} | Stock Balance: ${item.remainingStockSnapshot}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Gross: ${formatInrExact(order.totalGrossAmount)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "20% Discount: -${formatInrExact(order.totalDiscountAmount)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "Net: ${formatInrExact(order.totalNetAmount)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PobOrderFormSheet(
    isAdmin: Boolean,
    defaultMr: MrStaff,
    existing: PobOrder?,
    mainStockItems: List<MainStockItem>,
    latestPriceList: ScannedPriceList?,
    stockists: List<Stockist>,
    variants: List<ProductPackVariant>,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        mrStaff: MrStaff,
        orderDate: String,
        partyName: String,
        stockistId: String,
        stockistName: String,
        items: List<PobLineItem>,
        remarks: String,
        submissionKey: String,
        onError: () -> Unit
    ) -> Unit
) {
    val submissionKey = rememberSaveable(existing?.id) { UUID.randomUUID().toString() }
    var localSubmitting by rememberSaveable(submissionKey) { mutableStateOf(false) }
    val isLocked = isSubmitting || localSubmitting
    val latestLocked by rememberUpdatedState(isLocked)
    val focusManager = LocalFocusManager.current
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { !latestLocked || it != SheetValue.Hidden }
    )
    var selectedMr by remember {
        mutableStateOf(if (existing != null) MrStaff.fromId(existing.mrId) else defaultMr)
    }
    var orderDate by remember { mutableStateOf(existing?.orderDate ?: SalesViewModel.todayIso()) }
    var partyName by remember { mutableStateOf(existing?.partyName ?: "") }
    val scopedStockists = remember(stockists, selectedMr, isAdmin) {
        stockists.filter { !isAdmin || it.mrId == selectedMr.id }.ifEmpty { stockists }
    }
    var selectedStockistId by remember(scopedStockists, existing) {
        mutableStateOf(existing?.stockistId?.takeIf { it.isNotBlank() } ?: scopedStockists.firstOrNull()?.id.orEmpty())
    }
    var stockistDropdownOpen by remember { mutableStateOf(false) }
    val selectedStockist = scopedStockists.firstOrNull { it.id == selectedStockistId }
    var remarks by remember { mutableStateOf(existing?.remarks ?: "") }
    var showDatePicker by remember { mutableStateOf(false) }

    val lineItems = remember {
        mutableStateListOf<PobLineItem>().apply {
            if (existing != null && existing.items.isNotEmpty()) {
                addAll(existing.items)
            }
        }
    }

    val effectiveCatalog: List<MasterCatalogEntry> = remember(latestPriceList) {
        ProductCatalogMatcher.buildEffectiveCatalog(latestPriceList)
    }
    val initialProduct: MasterCatalogEntry = effectiveCatalog.firstOrNull() ?: MasterCatalogEntry(
        code = VaidyaratnamCatalog.products.first().code,
        name = VaidyaratnamCatalog.products.first().name,
        mrp = VaidyaratnamCatalog.products.first().mrp,
        ptr = VaidyaratnamCatalog.products.first().mrp * 0.8,
        sellingPrice = VaidyaratnamCatalog.products.first().mrp * 0.8,
        category = VaidyaratnamCatalog.products.first().category
    )

    // Current product entry fields
    var productExpanded by remember { mutableStateOf(false) }
    var selectedCatalogCode by remember(effectiveCatalog) { mutableStateOf(initialProduct.code) }
    var productNameInput by remember(effectiveCatalog) { mutableStateOf(initialProduct.name) }
    var selectedPackSizeId by remember { mutableStateOf("") }
    var selectedPackSizeLabel by remember { mutableStateOf("") }
    var qtyInput by remember { mutableStateOf("10") }
    var freeQtyInput by remember { mutableStateOf("0") }
    var mrpInput by remember(effectiveCatalog) { mutableStateOf(initialProduct.mrp.toString()) }
    var ptrInput by remember(effectiveCatalog) {
        mutableStateOf(if (initialProduct.ptr > 0.0) initialProduct.ptr.toString() else "")
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val stockByCode = remember(mainStockItems) { mainStockItems.associateBy { it.productCode } }
    val resolvedCode = remember(selectedCatalogCode, productNameInput, latestPriceList) {
        val matched = ProductCatalogMatcher.matchProduct(selectedCatalogCode, productNameInput, latestPriceList).entry
        normalizeStockDocId(matched?.code ?: selectedCatalogCode, matched?.name ?: productNameInput)
    }
    val liveStockItem = stockByCode[resolvedCode]
    val existingOrderQtyForSku = remember(existing, resolvedCode) {
        if (existing != null && existing.stockDeducted && !existing.stockReversed) {
            existing.items.filter {
                normalizeStockDocId(
                    it.productCode.ifBlank { ProductCatalogMatcher.matchProduct("", it.productName, latestPriceList).entry?.code.orEmpty() },
                    it.productName
                ) == resolvedCode
            }.sumOf { it.quantity }
        } else 0L
    }
    val alreadyAddedDraftQty = lineItems.filter {
        normalizeStockDocId(it.productCode, it.productName) == resolvedCode
    }.sumOf { it.quantity }

    val previewQty = qtyInput.toIntOrNull()?.coerceAtLeast(1) ?: 1
    val previewFreeQty = freeQtyInput.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val previewStockQty = previewQty + previewFreeQty
    val effectiveAvailable = liveStockItem?.let { it.availableStock + existingOrderQtyForSku - alreadyAddedDraftQty }
    val projectedBalance = effectiveAvailable?.minus(previewStockQty.toLong())
    val previewMrp = mrpInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val previewPtr = ptrInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val previewLine = PobLineItem.calculate(
        productName = productNameInput,
        quantity = previewQty,
        mrp = previewMrp,
        productCode = resolvedCode,
        openingStockSnapshot = liveStockItem?.openingStock ?: 0L,
        remainingStockSnapshot = (projectedBalance ?: 0L).coerceAtLeast(0L),
        ptr = previewPtr,
        paidQuantity = previewQty,
        freeQuantity = previewFreeQty
    )

    val totalGross = lineItems.sumOf { it.grossAmount }
    val totalDisc = lineItems.sumOf { it.discountAmount }
    val totalNet = lineItems.sumOf { it.netAmount }

    ModalBottomSheet(
        onDismissRequest = { if (!isLocked) onDismiss() },
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !isLocked)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (existing == null) "New Product-wise POB Entry" else "Edit POB Order",
                style = MaterialTheme.typography.headlineSmall
            )

            if (isAdmin) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MrStaff.entries.forEach { mr ->
                        FilterChip(
                            selected = selectedMr == mr,
                            onClick = rememberDebouncedClick(debounceMillis = 250L, enabled = !isSubmitting) {
                                selectedMr = mr
                            },
                            enabled = !isSubmitting,
                            label = { Text(mr.displayName) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = orderDate,
                onValueChange = { orderDate = it },
                label = { Text("Order Date (YYYY-MM-DD)") },
                enabled = !isSubmitting,
                trailingIcon = {
                    IconButton(
                        onClick = rememberDebouncedClick(enabled = !isSubmitting) { showDatePicker = true },
                        enabled = !isSubmitting
                    ) {
                        Icon(Icons.Filled.CalendarToday, contentDescription = "Pick Date")
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (scopedStockists.isNotEmpty()) {
                ExposedDropdownMenuBox(
                    expanded = stockistDropdownOpen && !isSubmitting,
                    onExpandedChange = { if (!isSubmitting) stockistDropdownOpen = !stockistDropdownOpen }
                ) {
                    OutlinedTextField(
                        value = selectedStockist?.stockistName ?: "Select Stockist *",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Stockist * (Mandatory)") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = stockistDropdownOpen) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor()
                            .testTag("pob_stockist_dropdown")
                    )
                    ExposedDropdownMenu(
                        expanded = stockistDropdownOpen && !isSubmitting,
                        onDismissRequest = { stockistDropdownOpen = false }
                    ) {
                        scopedStockists.forEach { st ->
                            DropdownMenuItem(
                                text = { Text("${st.stockistName} (${st.ownerName.ifBlank { st.mrName }})") },
                                onClick = {
                                    selectedStockistId = st.id
                                    stockistDropdownOpen = false
                                }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = partyName,
                onValueChange = { partyName = it },
                label = { Text("Medical Store / Clinic / Doctor Name *") },
                placeholder = { Text("e.g., Dhanwantari Ayurvedic Medicals") },
                enabled = !isSubmitting,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pob_party_input")
            )

            // Product Builder Card
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "ADD PRODUCT (AUTO 20% DISCOUNT)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )

                    ExposedDropdownMenuBox(
                        expanded = productExpanded && !isSubmitting,
                        onExpandedChange = { if (!isSubmitting) productExpanded = !productExpanded }
                    ) {
                        OutlinedTextField(
                            value = productNameInput,
                            onValueChange = { productNameInput = it },
                            label = { Text("Select or Type Product") },
                            enabled = !isSubmitting,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = productExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor()
                        )
                        ExposedDropdownMenu(
                            expanded = productExpanded && !isSubmitting,
                            onDismissRequest = { productExpanded = false }
                        ) {
                            effectiveCatalog.forEach { product ->
                                val itemStock = stockByCode[product.code]
                                val availLabel = if (itemStock != null) " • Stock: ${itemStock.availableStock}" else ""
                                val ptrSuffix = if (product.ptr > 0.0) " | PTR ₹${product.ptr}" else ""
                                DropdownMenuItem(
                                    text = { Text("${product.code} • ${product.name} — MRP ₹${product.mrp}$ptrSuffix$availLabel") },
                                    onClick = {
                                        selectedCatalogCode = product.code
                                        productNameInput = product.name
                                        mrpInput = product.mrp.toString()
                                        ptrInput = if (product.ptr > 0.0) product.ptr.toString() else ""
                                        selectedPackSizeId = ""
                                        selectedPackSizeLabel = ""
                                        productExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    val matchingVariants = remember(variants, productNameInput) {
                        val base = productNameInput.substringBefore(" (").trim().lowercase()
                        if (base.length < 3) emptyList()
                        else variants.filter { it.productName.lowercase().contains(base) }
                    }
                    if (matchingVariants.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            matchingVariants.forEach { v ->
                                FilterChip(
                                    selected = selectedPackSizeId == v.packSizeId,
                                    onClick = {
                                        selectedPackSizeId = v.packSizeId
                                        selectedPackSizeLabel = v.packSizeLabel
                                        selectedCatalogCode = v.productCode
                                        productNameInput = v.productName
                                        mrpInput = v.mrp.toString()
                                        ptrInput = v.ptr.toString()
                                    },
                                    label = { Text("${v.packSizeLabel} (₹${v.ptr.toInt()})") }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = qtyInput,
                            onValueChange = { qtyInput = it.filter(Char::isDigit) },
                            label = { Text("Qty") },
                            enabled = !isSubmitting,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                        OutlinedTextField(
                            value = freeQtyInput,
                            onValueChange = { freeQtyInput = it.filter(Char::isDigit) },
                            label = { Text("Free Qty") },
                            enabled = !isSubmitting,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                        OutlinedTextField(
                            value = mrpInput,
                            onValueChange = { mrpInput = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("MRP (₹)") },
                            enabled = !isSubmitting,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pob_mrp_input")
                        )
                        OutlinedTextField(
                            value = ptrInput,
                            onValueChange = { ptrInput = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("PTR (₹)") },
                            enabled = !isSubmitting,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pob_ptr_input")
                        )
                    }

                    // Live Stock Visibility Card (Opening, Available, POB Qty, Stock Balance)
                    if (liveStockItem != null && effectiveAvailable != null && projectedBalance != null) {
                        val insufficient = projectedBalance < 0L
                        Surface(
                            color = if (insufficient) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pob_stock_preview_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Opening: ${liveStockItem.openingStock}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (insufficient) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = "Available: $effectiveAvailable",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (insufficient) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = "Stock Qty: $previewStockQty",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (insufficient) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = "Balance: $projectedBalance",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (insufficient) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (insufficient) {
                                    Text(
                                        text = "Insufficient stock: Requested $previewStockQty (Paid + Free) exceeds available $effectiveAvailable.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }

                    // Live 20% calculation preview
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Percent,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Gross ${formatInrExact(previewLine.grossAmount)} - 20% (${formatInrExact(previewLine.discountAmount)})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            Text(
                                text = formatInrExact(previewLine.netAmount),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = rememberDebouncedClick(debounceMillis = 450L, enabled = !isSubmitting) {
                            val cleanProd = productNameInput.trim()
                            val qty = qtyInput.toIntOrNull() ?: 0
                            val mrp = mrpInput.toDoubleOrNull() ?: 0.0
                            val freeQty = freeQtyInput.toIntOrNull()?.coerceAtLeast(0) ?: 0
                            val ptr = ptrInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                            if (cleanProd.isEmpty() || qty <= 0 || mrp <= 0.0) {
                                errorMsg = "Enter valid product name, quantity (>0), and MRP (>0)."
                                return@rememberDebouncedClick
                            }
                            if (liveStockItem != null && effectiveAvailable != null && (qty + freeQty).toLong() > effectiveAvailable) {
                                errorMsg = "Insufficient stock for $cleanProd: Available $effectiveAvailable, Requested " + (qty + freeQty) + " (Paid + Free)."
                                return@rememberDebouncedClick
                            }
                            errorMsg = null
                            lineItems.add(
                                PobLineItem.calculate(
                                    productName = cleanProd,
                                    quantity = qty,
                                    mrp = mrp,
                                    productCode = resolvedCode,
                                    openingStockSnapshot = liveStockItem?.openingStock ?: 0L,
                                    remainingStockSnapshot = ((effectiveAvailable ?: 0L) - (qty + freeQty).toLong()).coerceAtLeast(0L),
                                    ptr = ptr,
                                    paidQuantity = qty,
                                    freeQuantity = freeQty
                                ).copy(
                                    productId = resolvedCode,
                                    packSizeId = selectedPackSizeId,
                                    packSizeLabel = selectedPackSizeLabel,
                                    rate = if (ptr > 0.0) ptr else mrp * 0.8
                                )
                            )
                        },
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("add_pob_line_item_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Product to Order")
                    }
                }
            }

            // Added Line Items
            if (lineItems.isNotEmpty()) {
                Text(
                    text = "Order Line Items (${lineItems.size})",
                    style = MaterialTheme.typography.titleSmall
                )
                lineItems.forEachIndexed { idx, item ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${item.productName} × ${item.billedQuantity} Paid + ${if (item.paidQuantity >= 0L) item.freeQuantity else 0L} Free",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "MRP ${formatInrExact(item.mrp)} | Gross ${formatInrExact(item.grossAmount)} | -20% ${formatInrExact(item.discountAmount)} | Net ${formatInrExact(item.netAmount)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = rememberDebouncedClick(debounceMillis = 350L, enabled = !isSubmitting) {
                                    if (idx in lineItems.indices) {
                                        lineItems.removeAt(idx)
                                    }
                                },
                                enabled = !isSubmitting
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Remove Item", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                // Order Totals Summary
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total Gross MRP", style = MaterialTheme.typography.bodyMedium)
                            Text(formatInrExact(totalGross), style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Automatic 20% Trade Discount", style = MaterialTheme.typography.bodyMedium)
                            Text("-${formatInrExact(totalDisc)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.tertiary)
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Net Payable POB", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(formatInrExact(totalNet), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            OutlinedTextField(
                value = remarks,
                onValueChange = { remarks = it },
                label = { Text("Order Remarks (Optional)") },
                enabled = !isSubmitting,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            if (!errorMsg.isNullOrBlank()) {
                Text(text = errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = rememberDebouncedClick(debounceMillis = 1000L, enabled = !isLocked) {
                    if (localSubmitting) return@rememberDebouncedClick
                    val cleanDate = orderDate.trim()
                    if (!cleanDate.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) {
                        errorMsg = "Order date must be YYYY-MM-DD."
                        return@rememberDebouncedClick
                    }
                    if (partyName.trim().length < 2) {
                        errorMsg = "Party / Pharmacy name is required."
                        return@rememberDebouncedClick
                    }
                    if (lineItems.isEmpty()) {
                        errorMsg = "Please add at least one product to the order."
                        return@rememberDebouncedClick
                    }
                    if (scopedStockists.isNotEmpty() && selectedStockist == null) {
                        errorMsg = "Please select a Stockist before saving POB."
                        return@rememberDebouncedClick
                    }
                    errorMsg = null
                    localSubmitting = true
                    focusManager.clearFocus(force = true)
                    onSave(
                        selectedMr,
                        cleanDate,
                        partyName.trim(),
                        selectedStockist?.id.orEmpty(),
                        selectedStockist?.stockistName.orEmpty(),
                        lineItems.toList(),
                        remarks.trim(),
                        submissionKey,
                        { localSubmitting = false }
                    )
                },
                enabled = !isLocked,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_pob_order_button")
            ) {
                if (isLocked) {
                    SavingButtonContent(
                        label = if (existing == null) "Saving Order..." else "Updating Order...",
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text(if (existing == null) "Save POB Order" else "Update POB Order")
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = rememberDebouncedClick {
                    datePickerState.selectedDateMillis?.let { millis ->
                        orderDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = rememberDebouncedClick { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
