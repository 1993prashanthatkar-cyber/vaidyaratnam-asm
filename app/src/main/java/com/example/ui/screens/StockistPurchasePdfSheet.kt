package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.MatchConfidence
import com.example.data.model.MrStaff
import com.example.data.model.PrimaryOrder
import com.example.data.model.ProductPackVariant
import com.example.data.model.ScannedPriceList
import com.example.data.model.Stockist
import com.example.ui.components.PdfBatchProgressBanner
import com.example.ui.components.formatInrExact
import com.example.data.model.UiState
import com.example.viewmodel.PreparedPurchaseConfirmation
import com.example.viewmodel.StockistPurchaseEditableRow
import com.example.viewmodel.StockistPurchasePdfUiState
import com.example.viewmodel.StockistPurchasePdfViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockistPurchasePdfSheet(
    state: StockistPurchasePdfUiState,
    pdfViewModel: StockistPurchasePdfViewModel,
    isAdmin: Boolean,
    assignedMr: MrStaff,
    visibleStockists: List<Stockist>,
    existingOrders: List<PrimaryOrder>,
    variants: List<ProductPackVariant>,
    latestPriceList: ScannedPriceList?,
    onConfirmSave: (PreparedPurchaseConfirmation) -> Unit,
    onDismiss: () -> Unit
) {
    if (!state.isOpen) return
    val context = LocalContext.current

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            pdfViewModel.loadAndExtractPdf(
                context = context,
                uri = uri,
                latestPriceList = latestPriceList,
                variants = variants,
                existingOrders = existingOrders
            )
        }
    }

    val isExtracting = state.pdfProgress.isExtracting
    val isBusy = isExtracting || state.isSaving
    val selectedStockist = remember(visibleStockists, state.selectedStockistId) {
        visibleStockists.firstOrNull { it.id == state.selectedStockistId }
    }
    val canConfirm = !isBusy &&
        state.saveSuccessSummary == null &&
        !state.hasDuplicateBlock &&
        selectedStockist != null &&
        state.invoiceNumber.trim().isNotBlank() &&
        state.purchaseDate.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$")) &&
        state.rows.isNotEmpty() &&
        state.rows.size <= 50 &&
        state.rows.all { it.productName.isNotBlank() && it.totalUnitsForStock > 0L }

    Dialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .testTag("purchase_pdf_dialog"),
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                "Upload Purchase Bill PDF",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                if (isAdmin) "ASM Admin • All MR Stockists" else "MR: ${assignedMr.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = { if (!isBusy) onDismiss() },
                            modifier = Modifier.testTag("purchase_pdf_close_button")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Close Purchase Bill PDF Upload")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )
            },
            bottomBar = {
                Surface(
                    tonalElevation = 3.dp,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (state.rows.isNotEmpty() && state.saveSuccessSummary == null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${state.rows.size} row(s) • +${state.totalUnitsForStock} units",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    formatInrExact(state.totalBilledAmount),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text(if (state.saveSuccessSummary != null) "Done" else "Cancel")
                            }
                            if (state.saveSuccessSummary == null) {
                                Button(
                                    enabled = canConfirm,
                                    modifier = Modifier
                                        .weight(1.6f)
                                        .height(48.dp)
                                        .testTag("purchase_pdf_confirm_save_button"),
                                    onClick = {
                                        pdfViewModel.validateAndPrepareSave(
                                            context = context,
                                            visibleStockists = visibleStockists,
                                            existingOrders = existingOrders,
                                            isAdmin = isAdmin,
                                            assignedMr = assignedMr
                                        ).onSuccess { prepared ->
                                            onConfirmSave(prepared)
                                        }.onFailure { err ->
                                            pdfViewModel.onSaveError(err.localizedMessage ?: "Check bill fields before saving.")
                                        }
                                    }
                                ) {
                                    if (state.isSaving) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Saving...")
                                    } else {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Confirm & Add Stock", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item { Spacer(Modifier.height(4.dp)) }

                // Success confirmation banner
                state.saveSuccessSummary?.let { msg ->
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("purchase_pdf_success_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = "Success", tint = MaterialTheme.colorScheme.primary)
                                Column {
                                    Text("Purchase Bill Saved & Stock Updated", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(msg, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }

                // Step 1: Mandatory stockist selection
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("1. Select Stockist *", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            if (visibleStockists.isEmpty()) {
                                Text(
                                    "No stockists available. Add a stockist first under the Stockists tab.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            } else {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    visibleStockists.forEach { st ->
                                        FilterChip(
                                            selected = st.id == state.selectedStockistId,
                                            enabled = !isBusy && state.saveSuccessSummary == null,
                                            onClick = { pdfViewModel.selectStockist(st, existingOrders) },
                                            label = {
                                                Text(
                                                    if (isAdmin) "${st.stockistName} (${st.mrName.substringBefore(" ")})" else st.stockistName,
                                                    maxLines = 1
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Step 2: Select PDF file & progress
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("2. Upload Purchase Bill PDF", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "Supports multi-page PDF bills. Extracted details stay in editable preview and are NEVER saved until you confirm.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                                enabled = !isBusy && state.saveSuccessSummary == null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("purchase_pdf_pick_file_button")
                            ) {
                                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (state.media == null) "Choose Purchase Bill PDF" else "Replace PDF File")
                            }

                            state.media?.let { media ->
                                val sizeKb = (media.fileSizeBytes / 1024L).coerceAtLeast(1L)
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Filled.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(media.fileName, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${media.totalPageCount} page(s) • $sizeKb KB • Saved locally on confirm",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            PdfBatchProgressBanner(
                                progress = state.pdfProgress,
                                extractedRowCount = state.rows.size,
                                tagPrefix = "stockist_purchase_pdf",
                                isSubmitting = state.isSaving,
                                onRetryFailed = {
                                    pdfViewModel.retryFailedBatches(latestPriceList, variants, existingOrders)
                                }
                            )
                        }
                    }
                }

                // Duplicate blocking banner
                if (state.hasDuplicateBlock) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("purchase_pdf_duplicate_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Warning, contentDescription = "Duplicate Warning", tint = MaterialTheme.colorScheme.error)
                                Column {
                                    Text("Duplicate Upload Blocked", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
                                    if (state.duplicateInvoiceMatch.isNotBlank()) {
                                        Text(state.duplicateInvoiceMatch, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                    }
                                    if (state.duplicateHashMatch.isNotBlank()) {
                                        Text(state.duplicateHashMatch, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                    }
                                }
                            }
                        }
                    }
                }

                // Error banner (extraction or save error)
                val errMessage = state.saveError ?: (state.extractionState as? UiState.Error)?.message
                if (!errMessage.isNullOrBlank()) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("purchase_pdf_error_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.ErrorOutline, contentDescription = "Error", tint = MaterialTheme.colorScheme.error)
                                Text(errMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    }
                }

                // Step 3: Invoice metadata
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("3. Invoice Details", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = state.invoiceNumber,
                                    onValueChange = { pdfViewModel.updateInvoiceNumber(it, existingOrders) },
                                    enabled = !isBusy && state.saveSuccessSummary == null,
                                    label = { Text("Invoice No. *") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("purchase_pdf_invoice_input")
                                )
                                OutlinedTextField(
                                    value = state.purchaseDate,
                                    onValueChange = { pdfViewModel.updatePurchaseDate(it) },
                                    enabled = !isBusy && state.saveSuccessSummary == null,
                                    label = { Text("Date (YYYY-MM-DD) *") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("purchase_pdf_date_input")
                                )
                            }
                            OutlinedTextField(
                                value = state.supplierName,
                                onValueChange = { pdfViewModel.updateSupplierName(it) },
                                enabled = !isBusy && state.saveSuccessSummary == null,
                                label = { Text("Supplier / Depot Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = state.remarks,
                                onValueChange = { pdfViewModel.updateRemarks(it) },
                                enabled = !isBusy && state.saveSuccessSummary == null,
                                label = { Text("Remarks") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Step 4: Editable preview header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("4. Editable Preview (${state.rows.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "Matched: ${state.matchedCount} • Unmatched: ${state.unmatchedCount} — verify before confirming",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = { pdfViewModel.addBlankRow() },
                            enabled = !isBusy && state.saveSuccessSummary == null,
                            modifier = Modifier.height(48.dp).testTag("purchase_pdf_add_row_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Row")
                        }
                    }
                }

                if (state.rows.size > 50) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "Maximum 50 line items per bill. Please remove ${state.rows.size - 50} extra row(s) or split into two bills.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }

                if (state.rows.isEmpty()) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Filled.UploadFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    if (isExtracting) "Extracting products from PDF..." else "No extracted items yet",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "Choose a Purchase Bill PDF above or tap Add Row to enter items manually.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(state.rows, key = { _, row -> row.rowId }) { index, row ->
                        EditablePurchaseRowCard(
                            index = index,
                            row = row,
                            variants = variants,
                            enabled = !isBusy && state.saveSuccessSummary == null,
                            onChange = { transform -> pdfViewModel.updateRow(row.rowId, variants, transform) },
                            onSelectVariant = { variant -> pdfViewModel.applyCatalogVariant(row.rowId, variant) },
                            onRemove = { pdfViewModel.removeRow(row.rowId) }
                        )
                    }
                }

                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun EditablePurchaseRowCard(
    index: Int,
    row: StockistPurchaseEditableRow,
    variants: List<ProductPackVariant>,
    enabled: Boolean,
    onChange: ((StockistPurchaseEditableRow) -> StockistPurchaseEditableRow) -> Unit,
    onSelectVariant: (ProductPackVariant) -> Unit,
    onRemove: () -> Unit
) {
    var showCatalogMenu by remember { mutableStateOf(false) }
    var qtyText by remember(row.rowId) { mutableStateOf(if (row.purchaseQty > 0L) row.purchaseQty.toString() else "") }
    var freeText by remember(row.rowId) { mutableStateOf(if (row.freeQty > 0L) row.freeQty.toString() else "0") }
    var rateText by remember(row.rowId) {
        mutableStateOf(if (row.unitRate > 0.0) String.format(Locale.US, "%.2f", row.unitRate) else "")
    }
    androidx.compose.runtime.LaunchedEffect(row.unitRate) {
        val current = rateText.toDoubleOrNull() ?: 0.0
        if (kotlin.math.abs(current - row.unitRate) > 0.009) {
            rateText = if (row.unitRate > 0.0) String.format(Locale.US, "%.2f", row.unitRate) else ""
        }
    }

    val badgeColor = when (row.matchConfidence) {
        MatchConfidence.HIGH, MatchConfidence.MEDIUM -> MaterialTheme.colorScheme.primaryContainer
        MatchConfidence.LOW -> MaterialTheme.colorScheme.tertiaryContainer
        MatchConfidence.UNMATCHED -> MaterialTheme.colorScheme.errorContainer
    }
    val badgeText = when (row.matchConfidence) {
        MatchConfidence.HIGH -> "Catalog Matched"
        MatchConfidence.MEDIUM -> "Likely Match"
        MatchConfidence.LOW -> "Verify Match"
        MatchConfidence.UNMATCHED -> "Unmatched"
    }

    Card(
        modifier = Modifier.fillMaxWidth().testTag("purchase_pdf_row_$index"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("#${index + 1}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Surface(color = badgeColor, shape = RoundedCornerShape(6.dp)) {
                        Text(
                            badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        TextButton(
                            onClick = { showCatalogMenu = true },
                            enabled = enabled && variants.isNotEmpty(),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Match")
                        }
                        DropdownMenu(
                            expanded = showCatalogMenu,
                            onDismissRequest = { showCatalogMenu = false }
                        ) {
                            variants.take(40).forEach { variant ->
                                DropdownMenuItem(
                                    text = {
                                        Text("${variant.productCode} • ${variant.productName} (${variant.packSizeLabel})")
                                    },
                                    onClick = {
                                        showCatalogMenu = false
                                        onSelectVariant(variant)
                                    }
                                )
                            }
                        }
                    }
                    IconButton(onClick = onRemove, enabled = enabled) {
                        Icon(Icons.Filled.Delete, contentDescription = "Remove Row", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            if (row.note.isNotBlank()) {
                Text(row.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
            }

            OutlinedTextField(
                value = row.productName,
                onValueChange = { valText -> onChange { it.copy(productName = valText) } },
                enabled = enabled,
                label = { Text("Product Name *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("purchase_pdf_row_name_$index")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = row.productCode,
                    onValueChange = { valText -> onChange { it.copy(productCode = valText) } },
                    enabled = enabled,
                    label = { Text("Code") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = row.packSize,
                    onValueChange = { valText -> onChange { it.copy(packSize = valText) } },
                    enabled = enabled,
                    label = { Text("Pack Size") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = row.batchNumber,
                    onValueChange = { valText -> onChange { it.copy(batchNumber = valText) } },
                    enabled = enabled,
                    label = { Text("Batch No.") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("purchase_pdf_row_batch_$index")
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { raw ->
                        val cleaned = raw.filter { it.isDigit() }.take(7)
                        qtyText = cleaned
                        onChange { it.copy(purchaseQty = cleaned.toLongOrNull() ?: 0L) }
                    },
                    enabled = enabled,
                    label = { Text("Qty *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f).testTag("purchase_pdf_row_qty_$index")
                )
                OutlinedTextField(
                    value = freeText,
                    onValueChange = { raw ->
                        val cleaned = raw.filter { it.isDigit() }.take(6)
                        freeText = cleaned
                        onChange { it.copy(freeQty = cleaned.toLongOrNull() ?: 0L) }
                    },
                    enabled = enabled,
                    label = { Text("Free Qty") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = rateText,
                    onValueChange = { raw ->
                        val cleaned = raw.filter { it.isDigit() || it == '.' }.take(10)
                        rateText = cleaned
                        onChange { it.copy(unitRate = cleaned.toDoubleOrNull() ?: 0.0) }
                    },
                    enabled = enabled,
                    label = { Text("Rate (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1.2f)
                )
            }
            HorizontalDivider()
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "Stock +${row.totalUnitsForStock}${if (row.freeQty > 0L) " (${row.purchaseQty}+${row.freeQty} free)" else ""}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    formatInrExact(row.billedLineAmount),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
