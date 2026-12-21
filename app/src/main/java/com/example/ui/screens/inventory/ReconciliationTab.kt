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
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.model.ApprovalStatus
import com.example.data.model.MainStockItem
import com.example.data.model.ReconciliationDiffStatus
import com.example.data.model.ReconciliationItem
import com.example.data.model.ScannedPriceList
import com.example.data.model.StockReconciliation
import com.example.data.model.UiState
import com.example.data.model.VaidyaratnamCatalog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SavingButtonContent
import com.example.ui.components.rememberDebouncedClick
import com.example.ui.components.rememberTapDebouncer
import com.example.viewmodel.InventoryUploadViewModel
import com.example.viewmodel.ReconciliationDraftState
import java.io.File

@Composable
fun ReconciliationTab(
    reconciliationsState: UiState<List<StockReconciliation>>,
    draft: ReconciliationDraftState,
    mainStockItems: List<MainStockItem>,
    latestPriceList: ScannedPriceList?,
    isSubmitting: Boolean,
    uploadViewModel: InventoryUploadViewModel,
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
    onApproveReconciliation: (recId: String) -> Unit,
    onRejectReconciliation: (recId: String, reason: String) -> Unit
) {
    val context = LocalContext.current
    val debouncer = rememberTapDebouncer(debounceMillis = 450L)
    val allRecs = (reconciliationsState as? UiState.Success)?.data.orEmpty()
    val existingHashes = remember(allRecs) { allRecs.map { it.documentHash }.toSet() }
    var pendingCameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    var showUploadOptions by rememberSaveable { mutableStateOf(false) }
    var rejectTarget by remember { mutableStateOf<StockReconciliation?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
        pendingCameraUri = null
        if (success && uri != null) {
            uploadViewModel.loadReconciliationUri(context, uri, existingHashes)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { uploadViewModel.loadReconciliationUri(context, it, existingHashes) }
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
            uploadViewModel.loadReconciliationUri(context, it, existingHashes)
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
                        val extracting = draft.extractionState is UiState.Loading
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = rememberDebouncedClick(debounceMillis = 250L) {
                                    showUploadOptions = !showUploadOptions
                                },
                                enabled = !isSubmitting && !extracting,
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("upload_statement_button")
                            ) {
                                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Upload Statement", maxLines = 1, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = rememberDebouncedClick(debouncer = debouncer, enabled = !isSubmitting && !extracting) {
                                    if (draft.media != null) {
                                        uploadViewModel.extractReconciliationStatement(latestPriceList, mainStockItems)
                                    } else {
                                        uploadViewModel.addManualRecRow(mainStockItems)
                                    }
                                },
                                enabled = !isSubmitting && !extracting,
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("compare_stock_button")
                            ) {
                                if (extracting && draft.media != null) {
                                    SavingButtonContent(label = "Comparing...", color = MaterialTheme.colorScheme.primary)
                                } else {
                                    Icon(Icons.Filled.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Compare Stock", maxLines = 1, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        AnimatedVisibility(visible = showUploadOptions || draft.media != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = rememberDebouncedClick(debouncer = debouncer, enabled = !isSubmitting) {
                                        runCatching {
                                            val dir = File(context.cacheDir, "scanner_captures").apply { mkdirs() }
                                            val file = File.createTempFile("rec_${System.currentTimeMillis()}_", ".jpg", dir)
                                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                            pendingCameraUri = uri.toString()
                                            cameraLauncher.launch(uri)
                                        }.onFailure { err ->
                                            pendingCameraUri = null
                                            uploadViewModel.reportRecError(err.localizedMessage ?: "Camera unavailable.")
                                        }
                                    },
                                    enabled = !isSubmitting && !extracting,
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("reconciliation_camera_button")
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
                                    enabled = !isSubmitting && !extracting,
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("reconciliation_gallery_button")
                                ) {
                                    Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Gallery", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = rememberDebouncedClick(debouncer = debouncer, enabled = !isSubmitting) {
                                        filePickerLauncher.launch(arrayOf("application/pdf", "application/x-pdf", "image/jpeg", "image/png"))
                                    },
                                    enabled = !isSubmitting && !extracting,
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("reconciliation_pdf_button")
                                ) {
                                    Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("PDF", maxLines = 1)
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
                                TextButton(onClick = rememberDebouncedClick { uploadViewModel.clearReconciliationDraft() }) {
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
                                            contentDescription = "Stock statement preview page",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(width = 100.dp, height = 130.dp)
                                                .clip(MaterialTheme.shapes.small)
                                        )
                                    }
                                }
                            }

                            com.example.ui.components.PdfBatchProgressBanner(
                                progress = draft.pdfProgress,
                                extractedRowCount = draft.rows.size,
                                tagPrefix = "reconciliation",
                                isSubmitting = isSubmitting,
                                onRetryFailed = {
                                    uploadViewModel.retryFailedReconciliationBatches(latestPriceList, mainStockItems)
                                }
                            )
                        }

                        if (extracting && draft.media == null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Loading statement...")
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
                    ReconciliationEditablePreviewCard(
                        draft = draft,
                        mainStockItems = mainStockItems,
                        isSubmitting = isSubmitting,
                        uploadViewModel = uploadViewModel,
                        onSubmitReconciliation = {
                            val media = draft.media
                            onUploadReconciliation(
                                draft.statementDate.trim(),
                                draft.stockistName.trim(),
                                media?.fileName ?: "manual_reconciliation",
                                media?.mimeType ?: "application/octet-stream",
                                media?.documentHash ?: "manual_rec_${draft.statementDate.trim()}".take(64),
                                uploadViewModel.toReconciliationItems(),
                                draft.remarks.trim(),
                                draft.allowDuplicateOverride,
                                draft.submissionKey
                            ) {
                                uploadViewModel.clearReconciliationDraft()
                                showUploadOptions = false
                            }
                        }
                    )
                }
            }

            item {
                Text(
                    text = "Saved Stock Statements",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            when (reconciliationsState) {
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
                            icon = Icons.Filled.CompareArrows,
                            title = "Could Not Load Statements",
                            description = reconciliationsState.message
                        )
                    }
                }
                is UiState.Success -> {
                    val sorted = reconciliationsState.data.sortedWith(
                        compareBy<StockReconciliation> {
                            when (ApprovalStatus.fromString(it.approvalStatus)) {
                                ApprovalStatus.PENDING_APPROVAL -> 0
                                ApprovalStatus.APPROVED -> 1
                                ApprovalStatus.REJECTED -> 2
                            }
                        }.thenByDescending { it.statementDate }
                    )
                    if (sorted.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.CompareArrows,
                                title = "No Stock Statements Yet",
                                description = "Tap 'Upload Statement' to scan a closing stock sheet, or 'Compare Stock' to check stock."
                            )
                        }
                    } else {
                        items(sorted, key = { it.id }) { rec ->
                            ReconciliationHistoryCard(
                                rec = rec,
                                isSubmitting = isSubmitting,
                                onApprove = { onApproveReconciliation(rec.id) },
                                onReject = { rejectTarget = rec }
                            )
                        }
                    }
                }
            }
        }
    }

    rejectTarget?.let { rec ->
        var reason by remember(rec.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) rejectTarget = null },
            title = { Text("Reject Statement?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Reject ${rec.stockistName}. Main Stock will not change.")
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
                        onRejectReconciliation(rec.id, reason.ifBlank { "Rejected by ASM Admin" })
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
private fun ReconciliationEditablePreviewCard(
    draft: ReconciliationDraftState,
    mainStockItems: List<MainStockItem>,
    isSubmitting: Boolean,
    uploadViewModel: InventoryUploadViewModel,
    onSubmitReconciliation: () -> Unit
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
                text = "Stock Comparison",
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
                            onCheckedChange = uploadViewModel::setRecAllowDuplicate
                        )
                        Text(
                            text = "This statement was uploaded before. Tick to allow.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = draft.stockistName,
                    onValueChange = uploadViewModel::updateRecStockist,
                    label = { Text("Stockist Name *") },
                    singleLine = true,
                    modifier = Modifier.weight(1.3f).testTag("reconciliation_stockist_input")
                )
                OutlinedTextField(
                    value = draft.statementDate,
                    onValueChange = uploadViewModel::updateRecDate,
                    label = { Text("Date *") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            draft.rows.forEach { row ->
                var expanded by remember(row.rowId) { mutableStateOf(false) }
                val diffPrefix = if (row.stockDifference > 0L) "+" else ""
                val statusColor = when (row.status) {
                    ReconciliationDiffStatus.MATCHED -> MaterialTheme.colorScheme.primary
                    ReconciliationDiffStatus.SHORTAGE -> MaterialTheme.colorScheme.error
                    ReconciliationDiffStatus.EXCESS -> MaterialTheme.colorScheme.tertiary
                }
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
                                text = row.productName.ifBlank { "Select Product" },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { uploadViewModel.removeRecRow(row.rowId) }) {
                                Icon(Icons.Filled.Close, contentDescription = "Remove Item", tint = MaterialTheme.colorScheme.error)
                            }
                        }

                        ExposedDropdownMenuBox(
                            expanded = expanded,
                            onExpandedChange = { expanded = !expanded }
                        ) {
                            OutlinedTextField(
                                value = row.productName,
                                onValueChange = { txt ->
                                    uploadViewModel.updateRecRow(row.rowId, mainStockItems) { it.copy(productName = txt) }
                                },
                                label = { Text("Product") },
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
                                            uploadViewModel.assignCatalogProductToRecRow(row.rowId, prod, mainStockItems)
                                            expanded = false
                                        }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("System Stock", style = MaterialTheme.typography.labelSmall)
                                    Text("${row.systemStock}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                            }
                            OutlinedTextField(
                                value = row.physicalStock.toString(),
                                onValueChange = { v ->
                                    val phys = v.filter(Char::isDigit).toLongOrNull() ?: 0L
                                    uploadViewModel.updateRecRow(row.rowId, mainStockItems) { it.copy(physicalStock = phys) }
                                },
                                label = { Text("Physical Stock") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("Difference", style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        text = "$diffPrefix${row.stockDifference}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = statusColor
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = rememberDebouncedClick { uploadViewModel.addManualRecRow(mainStockItems) },
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add Product")
            }

            Button(
                onClick = rememberDebouncedClick(debounceMillis = 900L, enabled = draft.canSubmit && !isSubmitting) {
                    onSubmitReconciliation()
                },
                enabled = draft.canSubmit && !isSubmitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("submit_reconciliation_button")
            ) {
                if (isSubmitting) {
                    SavingButtonContent(label = "Saving...", color = MaterialTheme.colorScheme.primary)
                } else {
                    Text("Save Comparison", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ReconciliationHistoryCard(
    rec: StockReconciliation,
    isSubmitting: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    val status = ApprovalStatus.fromString(rec.approvalStatus)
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
            .testTag("reconciliation_card_${rec.id}"),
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
                        text = rec.stockistName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = rec.statementDate,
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Product", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.6f))
                Text("System", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(0.7f))
                Text("Physical", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(0.7f))
                Text("Diff", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(0.7f))
            }
            HorizontalDivider()

            rec.items.forEach { item ->
                val diffStatus = ReconciliationDiffStatus.fromString(item.status)
                val diffColor = when (diffStatus) {
                    ReconciliationDiffStatus.MATCHED -> MaterialTheme.colorScheme.primary
                    ReconciliationDiffStatus.SHORTAGE -> MaterialTheme.colorScheme.error
                    ReconciliationDiffStatus.EXCESS -> MaterialTheme.colorScheme.tertiary
                }
                val prefix = if (item.stockDifference > 0L) "+" else ""
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.productName,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1.6f)
                    )
                    Text(
                        text = "${item.systemStock}",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(0.7f)
                    )
                    Text(
                        text = "${item.physicalStock}",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(0.7f)
                    )
                    Text(
                        text = "$prefix${item.stockDifference}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = diffColor,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(0.7f)
                    )
                }
            }

            HorizontalDivider()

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
                            .testTag("approve_reconciliation_button_${rec.id}")
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Approve & Update Stock")
                    }
                }
            } else if (status == ApprovalStatus.APPROVED) {
                Text(
                    text = "Stock updated by ${rec.approvedByName.ifBlank { "ASM Admin" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            } else if (rec.rejectedReason.isNotBlank()) {
                Text(
                    text = "Rejected: ${rec.rejectedReason}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
