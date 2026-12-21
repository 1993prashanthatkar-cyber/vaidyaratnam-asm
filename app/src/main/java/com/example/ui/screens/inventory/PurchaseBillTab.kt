package com.example.ui.screens.inventory

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.model.ApprovalStatus
import com.example.data.model.CompanyPurchaseBill
import com.example.data.model.PurchaseBillItem
import com.example.data.model.ScannedPriceList
import com.example.data.model.UiState
import com.example.data.model.VaidyaratnamCatalog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SavingButtonContent
import com.example.ui.components.rememberDebouncedClick
import com.example.ui.components.rememberTapDebouncer
import com.example.viewmodel.InventoryUploadViewModel
import com.example.viewmodel.PurchaseBillDraftState
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurchaseBillTab(
    billsState: UiState<List<CompanyPurchaseBill>>,
    draft: PurchaseBillDraftState,
    latestPriceList: ScannedPriceList?,
    isSubmitting: Boolean,
    uploadViewModel: InventoryUploadViewModel,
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
    onApproveBill: (billId: String) -> Unit,
    onRejectBill: (billId: String, reason: String) -> Unit
) {
    val context = LocalContext.current
    val debouncer = rememberTapDebouncer(debounceMillis = 450L)
    val allBills = (billsState as? UiState.Success)?.data.orEmpty()
    val existingHashes = remember(allBills) { allBills.map { it.documentHash }.toSet() }
    var pendingCameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    var showUploadOptions by rememberSaveable { mutableStateOf(false) }
    var rejectTarget by remember { mutableStateOf<CompanyPurchaseBill?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
        pendingCameraUri = null
        if (success && uri != null) {
            uploadViewModel.loadPurchaseBillUri(context, uri, existingHashes)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { uploadViewModel.loadPurchaseBillUri(context, it, existingHashes) }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            uploadViewModel.loadPurchaseBillUri(context, it, existingHashes)
        }
    }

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = rememberDebouncedClick(debounceMillis = 250L) {
                                showUploadOptions = !showUploadOptions
                            },
                            enabled = !isSubmitting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("upload_purchase_bill_button")
                        ) {
                            Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Upload Purchase Bill",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        AnimatedVisibility(visible = showUploadOptions || draft.media != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = rememberDebouncedClick(debouncer = debouncer, enabled = !isSubmitting) {
                                            runCatching {
                                                val dir = File(context.cacheDir, "scanner_captures").apply { mkdirs() }
                                                val file = File.createTempFile("bill_${System.currentTimeMillis()}_", ".jpg", dir)
                                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                                pendingCameraUri = uri.toString()
                                                cameraLauncher.launch(uri)
                                            }.onFailure { err ->
                                                pendingCameraUri = null
                                                uploadViewModel.reportBillError(err.localizedMessage ?: "Camera unavailable.")
                                            }
                                        },
                                        enabled = !isSubmitting && draft.extractionState !is UiState.Loading,
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("purchase_bill_camera_button")
                                    ) {
                                        Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Camera", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = rememberDebouncedClick(debouncer = debouncer, enabled = !isSubmitting) {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        enabled = !isSubmitting && draft.extractionState !is UiState.Loading,
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("purchase_bill_gallery_button")
                                    ) {
                                        Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Gallery", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = rememberDebouncedClick(debouncer = debouncer, enabled = !isSubmitting) {
                                            filePickerLauncher.launch(arrayOf("application/pdf", "application/x-pdf", "image/jpeg", "image/png"))
                                        },
                                        enabled = !isSubmitting && draft.extractionState !is UiState.Loading,
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("purchase_bill_pdf_button")
                                    ) {
                                        Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("PDF", maxLines = 1)
                                    }
                                }

                                if (draft.rows.isEmpty()) {
                                    TextButton(
                                        onClick = rememberDebouncedClick { uploadViewModel.addManualBillRow() },
                                        enabled = !isSubmitting,
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Enter Bill Manually")
                                    }
                                }
                            }
                        }

                        draft.media?.let { media ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${media.fileName} (${media.totalPageCount} page)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = rememberDebouncedClick { uploadViewModel.clearBillDraft() }) {
                                    Icon(Icons.Filled.Clear, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Clear")
                                }
                            }

                            if (media.pageBitmaps.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(media.pageBitmaps) { bmp ->
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "Purchase bill page",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(width = 100.dp, height = 130.dp)
                                                .clip(MaterialTheme.shapes.small)
                                        )
                                    }
                                }
                            }

                            val extracting = draft.extractionState is UiState.Loading
                            Button(
                                onClick = rememberDebouncedClick(debouncer = debouncer, enabled = !extracting && !isSubmitting) {
                                    uploadViewModel.extractPurchaseBill(latestPriceList)
                                },
                                enabled = !extracting && !isSubmitting,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("extract_purchase_bill_button")
                            ) {
                                if (extracting) {
                                    val label = if (draft.pdfProgress.totalPages > 1) {
                                        "Reading Page ${draft.pdfProgress.currentPage.coerceAtLeast(1)} of ${draft.pdfProgress.totalPages}..."
                                    } else {
                                        "Reading Bill..."
                                    }
                                    SavingButtonContent(label = label, color = MaterialTheme.colorScheme.primary)
                                } else {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Read Bill with AI", fontWeight = FontWeight.Bold)
                                }
                            }

                            com.example.ui.components.PdfBatchProgressBanner(
                                progress = draft.pdfProgress,
                                extractedRowCount = draft.rows.size,
                                tagPrefix = "purchase_bill",
                                isSubmitting = isSubmitting,
                                onRetryFailed = { uploadViewModel.retryFailedBillBatches(latestPriceList) }
                            )
                        }

                        if (draft.extractionState is UiState.Loading && draft.media == null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Loading file...")
                            }
                        }

                        (draft.extractionState as? UiState.Error)?.let { err ->
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = err.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (draft.rows.isNotEmpty() || draft.extractionState is UiState.Success) {
                item {
                    PurchaseBillEditablePreviewCard(
                        draft = draft,
                        isSubmitting = isSubmitting,
                        uploadViewModel = uploadViewModel,
                        onSubmitForApproval = {
                            val media = draft.media
                            onUploadPurchaseBill(
                                draft.billDate.trim(),
                                draft.supplierName.trim(),
                                draft.invoiceNumber.trim(),
                                media?.fileName ?: "manual_purchase_bill",
                                media?.mimeType ?: "application/octet-stream",
                                media?.documentHash ?: "manual_bill_${draft.invoiceNumber.trim()}_${draft.billDate.trim()}".take(64),
                                uploadViewModel.toPurchaseBillItems(),
                                draft.remarks.trim(),
                                draft.allowDuplicateOverride,
                                draft.submissionKey
                            ) {
                                uploadViewModel.clearBillDraft()
                                showUploadOptions = false
                            }
                        }
                    )
                }
            }

            when (billsState) {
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
                            icon = Icons.Filled.Receipt,
                            title = "Could Not Load Bills",
                            description = billsState.message
                        )
                    }
                }
                is UiState.Success -> {
                    val pendingBills = billsState.data
                        .filter { ApprovalStatus.fromString(it.approvalStatus) == ApprovalStatus.PENDING_APPROVAL }
                        .sortedByDescending { it.billDate }
                    val approvedBills = billsState.data
                        .filter { ApprovalStatus.fromString(it.approvalStatus) == ApprovalStatus.APPROVED }
                        .sortedByDescending { it.billDate }
                    val rejectedBills = billsState.data
                        .filter { ApprovalStatus.fromString(it.approvalStatus) == ApprovalStatus.REJECTED }
                        .sortedByDescending { it.billDate }

                    item {
                        Text(
                            text = "Pending Approval (${pendingBills.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.testTag("pending_approval_header")
                        )
                    }

                    if (pendingBills.isEmpty()) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No purchase bills waiting for approval.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    } else {
                        items(pendingBills, key = { it.id }) { bill ->
                            PurchaseBillHistoryCard(
                                bill = bill,
                                isSubmitting = isSubmitting,
                                onApprove = { onApproveBill(bill.id) },
                                onReject = { rejectTarget = bill }
                            )
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Approved Bills (${approvedBills.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("approved_bills_header")
                        )
                    }

                    if (approvedBills.isEmpty()) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Approved bills will appear here after adding to Main Stock.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    } else {
                        items(approvedBills, key = { it.id }) { bill ->
                            PurchaseBillHistoryCard(
                                bill = bill,
                                isSubmitting = isSubmitting,
                                onApprove = {},
                                onReject = {}
                            )
                        }
                    }

                    if (rejectedBills.isNotEmpty()) {
                        item {
                            Text(
                                text = "Rejected (${rejectedBills.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        items(rejectedBills, key = { it.id }) { bill ->
                            PurchaseBillHistoryCard(
                                bill = bill,
                                isSubmitting = isSubmitting,
                                onApprove = {},
                                onReject = {}
                            )
                        }
                    }
                }
            }
        }
    }

    rejectTarget?.let { bill ->
        var reason by remember(bill.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) rejectTarget = null },
            title = { Text("Reject Bill?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Reject invoice #${bill.invoiceNumber}. Stock will not change.")
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Reason (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = rememberDebouncedClick(enabled = !isSubmitting) {
                        onRejectBill(bill.id, reason.ifBlank { "Rejected by ASM Admin" })
                        rejectTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Reject")
                }
            },
            dismissButton = {
                TextButton(onClick = { rejectTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PurchaseBillEditablePreviewCard(
    draft: PurchaseBillDraftState,
    isSubmitting: Boolean,
    uploadViewModel: InventoryUploadViewModel,
    onSubmitForApproval: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Check Bill Details",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            if (draft.isDuplicateDocument) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = draft.allowDuplicateOverride,
                            onCheckedChange = uploadViewModel::setBillAllowDuplicate
                        )
                        Text(
                            text = "This bill was uploaded before. Tick to allow anyway.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            OutlinedTextField(
                value = draft.supplierName,
                onValueChange = uploadViewModel::updateBillSupplier,
                label = { Text("Supplier Name *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = draft.invoiceNumber,
                    onValueChange = uploadViewModel::updateBillInvoice,
                    label = { Text("Invoice No. *") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("purchase_bill_invoice_input")
                )
                OutlinedTextField(
                    value = draft.billDate,
                    onValueChange = uploadViewModel::updateBillDate,
                    label = { Text("Date *") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            draft.rows.forEachIndexed { idx, row ->
                var expanded by remember(row.rowId) { mutableStateOf(false) }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Item #${idx + 1} • Total: ${row.totalQty}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            IconButton(onClick = { uploadViewModel.removeBillRow(row.rowId) }) {
                                Icon(Icons.Filled.Close, contentDescription = "Remove Item", tint = MaterialTheme.colorScheme.error)
                            }
                        }

                        ExposedDropdownMenuBox(
                            expanded = expanded,
                            onExpandedChange = { expanded = !expanded }
                        ) {
                            OutlinedTextField(
                                value = row.productName,
                                onValueChange = { text ->
                                    uploadViewModel.updateBillRow(row.rowId) { it.copy(productName = text) }
                                },
                                label = { Text("Product Name") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                                modifier = Modifier.fillMaxWidth().menuAnchor()
                            )
                            ExposedDropdownMenu(
                                expanded = expanded,
                                onDismissRequest = { expanded = false }
                            ) {
                                VaidyaratnamCatalog.products.forEach { prod ->
                                    DropdownMenuItem(
                                        text = { Text(prod.name) },
                                        onClick = {
                                            uploadViewModel.assignCatalogProductToBillRow(row.rowId, prod)
                                            expanded = false
                                        }
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = row.purchaseQty.toString(),
                                onValueChange = { v ->
                                    val q = v.filter(Char::isDigit).toLongOrNull() ?: 0L
                                    uploadViewModel.updateBillRow(row.rowId) { it.copy(purchaseQty = q) }
                                },
                                label = { Text("Purchase") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = row.freeQty.toString(),
                                onValueChange = { v ->
                                    val f = v.filter(Char::isDigit).toLongOrNull() ?: 0L
                                    uploadViewModel.updateBillRow(row.rowId) { it.copy(freeQty = f) }
                                },
                                label = { Text("Free") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.weight(0.9f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("Total", style = MaterialTheme.typography.labelSmall)
                                    Text("${row.totalQty}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = rememberDebouncedClick { uploadViewModel.addManualBillRow() },
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add Product")
            }

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Buy: ${draft.totalPurchaseQty}", style = MaterialTheme.typography.bodyMedium)
                    Text("Free: ${draft.totalFreeQty}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Total Qty: ${draft.totalQuantity}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Button(
                onClick = rememberDebouncedClick(debounceMillis = 900L, enabled = draft.canSubmit && !isSubmitting) {
                    onSubmitForApproval()
                },
                enabled = draft.canSubmit && !isSubmitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("submit_purchase_bill_button")
            ) {
                if (isSubmitting) {
                    SavingButtonContent(label = "Saving...", color = MaterialTheme.colorScheme.primary)
                } else {
                    Text("Save for Approval", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun PurchaseBillHistoryCard(
    bill: CompanyPurchaseBill,
    isSubmitting: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    val status = ApprovalStatus.fromString(bill.approvalStatus)
    val badgeBg = when (status) {
        ApprovalStatus.PENDING_APPROVAL -> MaterialTheme.colorScheme.tertiaryContainer
        ApprovalStatus.APPROVED -> MaterialTheme.colorScheme.primaryContainer
        ApprovalStatus.REJECTED -> MaterialTheme.colorScheme.errorContainer
    }
    val badgeFg = when (status) {
        ApprovalStatus.PENDING_APPROVAL -> MaterialTheme.colorScheme.onTertiaryContainer
        ApprovalStatus.APPROVED -> MaterialTheme.colorScheme.onPrimaryContainer
        ApprovalStatus.REJECTED -> MaterialTheme.colorScheme.onErrorContainer
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("purchase_bill_card_${bill.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${bill.supplierName} • #${bill.invoiceNumber}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${bill.billDate} • ${bill.items.size} item(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(color = badgeBg, shape = MaterialTheme.shapes.small) {
                    Text(
                        text = status.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            bill.items.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = item.productName,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${item.purchaseQty} + ${item.freeQty} Free = ${item.totalQty}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Total Qty: ${bill.totalQuantity} (${bill.totalPurchaseQty} + ${bill.totalFreeQty} Free)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (status == ApprovalStatus.PENDING_APPROVAL) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = rememberDebouncedClick(enabled = !isSubmitting, onClick = onReject),
                        enabled = !isSubmitting,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Reject")
                    }
                    Button(
                        onClick = rememberDebouncedClick(debounceMillis = 800L, enabled = !isSubmitting, onClick = onApprove),
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .weight(1.6f)
                            .height(48.dp)
                            .testTag("approve_bill_button_${bill.id}")
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Approve & Add Stock")
                    }
                }
            } else if (status == ApprovalStatus.APPROVED) {
                Text(
                    text = "Added to Main Stock",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            } else if (bill.rejectedReason.isNotBlank()) {
                Text(
                    text = "Rejected: ${bill.rejectedReason}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
