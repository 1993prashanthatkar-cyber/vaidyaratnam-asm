package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.File
import com.example.data.model.MrFilterOption
import com.example.data.model.MrStaff
import com.example.data.model.PriceListItem
import com.example.data.model.PrimaryOrder
import com.example.data.model.PrimaryOrderItem
import com.example.data.model.ScannedOrderDocument
import com.example.data.model.ScannedOrderItem
import com.example.data.model.ScannedPriceList
import com.example.data.model.ScannedStockStatement
import com.example.data.model.ScannerSection
import com.example.data.model.StockStatementItem
import com.example.data.model.Stockist
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.components.SavingButtonContent
import com.example.ui.components.rememberDebouncedClick
import com.example.ui.components.rememberTapDebouncer
import com.example.ui.screens.scanner.OrderHistorySection
import com.example.ui.screens.scanner.PriceListHistorySection
import com.example.ui.screens.scanner.ScannerEditablePreviewCard
import com.example.ui.screens.scanner.StockStatementHistorySection
import com.example.viewmodel.ScannerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerScreen(
    userProfile: UserProfile,
    selectedMrFilter: MrFilterOption,
    initialSection: ScannerSection,
    priceListsState: UiState<List<ScannedPriceList>>,
    stockStatementsState: UiState<List<ScannedStockStatement>>,
    orderDocumentsState: UiState<List<ScannedOrderDocument>>,
    isSubmitting: Boolean,
    onSelectMrFilter: (MrFilterOption) -> Unit,
    onSavePriceList: (
        mrStaff: MrStaff,
        effectiveDate: String,
        title: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<PriceListItem>,
        remarks: String,
        allowDuplicate: Boolean,
        submissionKey: String,
        onDone: () -> Unit
    ) -> Unit,
    onDeletePriceList: (String) -> Unit,
    onSaveStockStatement: (
        mrStaff: MrStaff,
        statementDate: String,
        stockistName: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<StockStatementItem>,
        remarks: String,
        allowDuplicate: Boolean,
        submissionKey: String,
        onDone: () -> Unit
    ) -> Unit,
    onDeleteStockStatement: (String) -> Unit,
    onSaveOrderWithPob: (
        mrStaff: MrStaff,
        orderDate: String,
        partyName: String,
        sourceFileName: String,
        sourceMimeType: String,
        documentHash: String,
        items: List<ScannedOrderItem>,
        remarks: String,
        allowDuplicate: Boolean,
        submissionKey: String,
        onDone: () -> Unit
    ) -> Unit,
    onDeleteOrderDoc: (String) -> Unit,
    onBack: () -> Unit,
    scannerViewModel: ScannerViewModel = viewModel(),
    stockists: List<Stockist> = emptyList(),
    primaryOrders: List<PrimaryOrder> = emptyList(),
    onSavePrimaryOrder: (
        mrStaff: MrStaff,
        stockist: Stockist,
        orderDate: String,
        items: List<PrimaryOrderItem>,
        remarks: String,
        documentHash: String,
        onDone: () -> Unit
    ) -> Unit = { _, _, _, _, _, _, done -> done() }
) {
    val context = LocalContext.current
    val draft by scannerViewModel.draft.collectAsStateWithLifecycle()
    val isAdmin = UserRole.fromString(userProfile.role) == UserRole.ASM
    val screenDebouncer = rememberTapDebouncer(debounceMillis = 450L)

    var selectedTargetMr by remember(userProfile.mrId, selectedMrFilter) {
        mutableStateOf(
            if (isAdmin) selectedMrFilter.mrStaff ?: MrStaff.DAYANAND
            else MrStaff.fromId(userProfile.mrId)
        )
    }

    LaunchedEffect(initialSection) {
        scannerViewModel.selectSection(initialSection)
    }

    val allPriceLists = (priceListsState as? UiState.Success)?.data.orEmpty()
    val allStockStatements = (stockStatementsState as? UiState.Success)?.data.orEmpty()
    val allOrderDocs = (orderDocumentsState as? UiState.Success)?.data.orEmpty()

    val filteredPriceLists = remember(allPriceLists, selectedMrFilter, isAdmin) {
        allPriceLists.filter {
            !isAdmin || selectedMrFilter.mrStaff == null || it.mrId == selectedMrFilter.mrStaff.id
        }
    }
    val filteredStockStatements = remember(allStockStatements, selectedMrFilter, isAdmin) {
        allStockStatements.filter {
            !isAdmin || selectedMrFilter.mrStaff == null || it.mrId == selectedMrFilter.mrStaff.id
        }
    }
    val filteredOrderDocs = remember(allOrderDocs, selectedMrFilter, isAdmin) {
        allOrderDocs.filter {
            !isAdmin || selectedMrFilter.mrStaff == null || it.mrId == selectedMrFilter.mrStaff.id
        }
    }

    val latestMrPriceList = remember(allPriceLists, selectedTargetMr) {
        val scoped = allPriceLists.filter { it.mrId == selectedTargetMr.id }
        scoped.firstOrNull { it.isLatest }
            ?: scoped.maxByOrNull { it.effectiveDate }
    }

    var selectedPrimaryStockistId by remember(stockists, selectedTargetMr) {
        mutableStateOf(
            stockists.firstOrNull { it.mrId == selectedTargetMr.id }?.id
                ?: stockists.firstOrNull()?.id.orEmpty()
        )
    }

    val existingHashesForSection = remember(draft.section, selectedTargetMr, allPriceLists, allStockStatements, allOrderDocs, primaryOrders) {
        when (draft.section) {
            ScannerSection.PRICE_LIST -> allPriceLists.filter { it.mrId == selectedTargetMr.id }.map { it.documentHash }.toSet()
            ScannerSection.STOCK_STATEMENT -> allStockStatements.filter { it.mrId == selectedTargetMr.id }.map { it.documentHash }.toSet()
            ScannerSection.PRIMARY_ORDER -> primaryOrders.filter { it.mrId == selectedTargetMr.id && it.sourceDocumentHash.isNotBlank() }.map { it.sourceDocumentHash }.toSet()
            ScannerSection.ORDER_IMAGE -> allOrderDocs.filter { it.mrId == selectedTargetMr.id }.map { it.documentHash }.toSet()
        }
    }

    var pendingCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val capturedUri = pendingCameraUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
        pendingCameraUriString = null
        if (success && capturedUri != null) {
            scannerViewModel.loadPickedUri(context, capturedUri, existingHashesForSection)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { scannerViewModel.loadPickedUri(context, it, existingHashesForSection) }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            scannerViewModel.loadPickedUri(context, it, existingHashesForSection)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = "Smart Image Scanner",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "OCR & AI Table Extraction",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            navigationIcon = {
                IconButton(
                    onClick = rememberDebouncedClick(debouncer = screenDebouncer, onClick = onBack),
                    modifier = Modifier.testTag("scanner_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        )

        PrimaryTabRow(
            selectedTabIndex = ScannerSection.entries.indexOf(draft.section)
        ) {
            ScannerSection.entries.forEach { section ->
                Tab(
                    selected = draft.section == section,
                    onClick = rememberDebouncedClick(debounceMillis = 250L) {
                        scannerViewModel.selectSection(section)
                    },
                    text = { Text(section.shortLabel, maxLines = 1) },
                    modifier = Modifier.testTag("scanner_tab_${section.name.lowercase()}")
                )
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
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (isAdmin) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MrFilterOption.entries.forEach { option ->
                                FilterChip(
                                    selected = selectedMrFilter == option,
                                    onClick = rememberDebouncedClick(debounceMillis = 250L) {
                                        onSelectMrFilter(option)
                                        option.mrStaff?.let { selectedTargetMr = it }
                                    },
                                    label = { Text(option.label) }
                                )
                            }
                        }
                    }
                }

                // Upload & AI Extract Control Card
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
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.DocumentScanner,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = draft.section.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = when (draft.section) {
                                            ScannerSection.PRICE_LIST -> "Scan Vaidyaratnam price sheets (JPG/PNG/PDF/Excel) to maintain latest rates & history."
                                            ScannerSection.STOCK_STATEMENT -> "Scan stockist statements (JPG/PNG/PDF/Excel) to view stock & compare between dates."
                                            ScannerSection.PRIMARY_ORDER -> "Upload primary orders (JPG/PNG/PDF/Excel), select stockist & update primary purchase."
                                            ScannerSection.ORDER_IMAGE -> "Scan pharmacy/doctor orders, match Price List MRP/PTR & add directly to POB."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = rememberDebouncedClick(debouncer = screenDebouncer, enabled = !isSubmitting) {
                                        runCatching {
                                            val captureDir = File(context.cacheDir, "scanner_captures").apply { mkdirs() }
                                            val captureFile = File.createTempFile("scan_${System.currentTimeMillis()}_", ".jpg", captureDir)
                                            val uri = FileProvider.getUriForFile(
                                                context,
                                                "${context.packageName}.fileprovider",
                                                captureFile
                                            )
                                            pendingCameraUriString = uri.toString()
                                            cameraLauncher.launch(uri)
                                        }.onFailure { err ->
                                            pendingCameraUriString = null
                                            scannerViewModel.reportMediaError(
                                                err.localizedMessage ?: "Camera unavailable on this device. Please use Gallery or PDF."
                                            )
                                        }
                                    },
                                    enabled = !isSubmitting && draft.extractionState !is UiState.Loading,
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("scanner_capture_camera_button")
                                ) {
                                    Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Camera", maxLines = 1)
                                }

                                OutlinedButton(
                                    onClick = rememberDebouncedClick(debouncer = screenDebouncer, enabled = !isSubmitting) {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    enabled = !isSubmitting && draft.extractionState !is UiState.Loading,
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("scanner_pick_image_button")
                                ) {
                                    Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Gallery", maxLines = 1)
                                }

                                OutlinedButton(
                                    onClick = rememberDebouncedClick(debouncer = screenDebouncer, enabled = !isSubmitting) {
                                        filePickerLauncher.launch(
                                            arrayOf(
                                                "application/pdf",
                                                "application/x-pdf",
                                                "image/jpeg",
                                                "image/png",
                                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                                "application/vnd.ms-excel",
                                                "text/csv",
                                                "text/comma-separated-values"
                                            )
                                        )
                                    },
                                    enabled = !isSubmitting && draft.extractionState !is UiState.Loading,
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("scanner_pick_pdf_button")
                                ) {
                                    Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("PDF/XLSX", maxLines = 1)
                                }
                            }

                            draft.media?.let { media ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (media.totalPageCount > media.pageBitmaps.size && media.pageBitmaps.isNotEmpty()) {
                                            "${media.fileName} (${media.totalPageCount} pages • previewing ${media.pageBitmaps.size})"
                                        } else {
                                            "${media.fileName} (${media.totalPageCount} page(s))"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = rememberDebouncedClick { scannerViewModel.clearDraft() },
                                        enabled = !isSubmitting
                                    ) {
                                        Icon(Icons.Filled.Clear, contentDescription = "Clear file", modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Clear")
                                    }
                                }

                                if (media.pageBitmaps.isNotEmpty()) {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        items(media.pageBitmaps) { bmp ->
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "Uploaded document preview page",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(width = 120.dp, height = 150.dp)
                                                    .clip(MaterialTheme.shapes.small)
                                            )
                                        }
                                    }
                                } else {
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Filled.Description,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = if (media.isSpreadsheet) {
                                                    "Spreadsheet loaded (${(media.fileSizeBytes / 1024).coerceAtLeast(1)} KB) — ready for Excel/CSV parsing."
                                                } else {
                                                    "PDF loaded (${(media.fileSizeBytes / 1024).coerceAtLeast(1)} KB, ${media.totalPageCount} pages) — ready for AI table extraction."
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                    }
                                }

                                val extracting = draft.extractionState is UiState.Loading
                                Button(
                                    onClick = rememberDebouncedClick(
                                        debounceMillis = 700L,
                                        enabled = !extracting && !isSubmitting
                                    ) {
                                        scannerViewModel.startExtraction(latestMrPriceList)
                                    },
                                    enabled = !extracting && !isSubmitting,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("scanner_extract_ai_button")
                                ) {
                                    if (extracting) {
                                        val progressLabel = if (draft.pdfProgress.totalPages > 1) {
                                            "Extracting Page ${draft.pdfProgress.currentPage.coerceAtLeast(1)} of ${draft.pdfProgress.totalPages}..."
                                        } else {
                                            "Extracting Table with AI..."
                                        }
                                        SavingButtonContent(
                                            label = progressLabel,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    } else {
                                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            when {
                                                media.isPdf && media.totalPageCount > 1 && draft.section == ScannerSection.PRICE_LIST ->
                                                    "Extract ${media.totalPageCount} Pages Independently"
                                                media.isPdf && media.totalPageCount > 2 ->
                                                    "Extract All ${media.totalPageCount} Pages in Batches"
                                                else ->
                                                    "Extract Table & Match Products"
                                            }
                                        )
                                    }
                                }

                                com.example.ui.components.PdfBatchProgressBanner(
                                    progress = draft.pdfProgress,
                                    extractedRowCount = draft.rows.size,
                                    tagPrefix = "scanner",
                                    isSubmitting = isSubmitting,
                                    onRetryFailed = { scannerViewModel.retryFailedBatches(latestMrPriceList) }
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
                                    Text("Loading document pages...")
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
                                com.example.ui.components.AppCheckDebugRecoveryCard(
                                    errorMessage = err.message,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Editable Preview Card (Shown once document rows exist or extraction finished so manual additions are always possible)
                if (draft.media != null && (draft.rows.isNotEmpty() || draft.extractionState is UiState.Success || draft.extractionState is UiState.Error)) {
                    item {
                                if (draft.section == ScannerSection.PRIMARY_ORDER && stockists.isNotEmpty()) {
                                    val targetStockists = stockists.filter { !isAdmin || it.mrId == selectedTargetMr.id }.ifEmpty { stockists }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(bottom = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        targetStockists.forEach { st ->
                                            FilterChip(
                                                selected = selectedPrimaryStockistId == st.id,
                                                onClick = {
                                                    selectedPrimaryStockistId = st.id
                                                    scannerViewModel.updateHeaderName(st.stockistName)
                                                },
                                                label = { Text(st.stockistName) }
                                            )
                                        }
                                    }
                                }
                                ScannerEditablePreviewCard(
                                    draft = draft,
                                    isAdmin = isAdmin,
                                    selectedMr = selectedTargetMr,
                                    isSubmitting = isSubmitting,
                                    onSelectMr = { selectedTargetMr = it },
                                    onHeaderChange = scannerViewModel::updateHeaderName,
                                    onDateChange = scannerViewModel::updateDocumentDate,
                                    onRemarksChange = scannerViewModel::updateRemarks,
                                    onAllowDuplicateChange = scannerViewModel::setAllowDuplicateOverride,
                                    onRowUpdate = { id, transform ->
                                        scannerViewModel.updateRow(id, latestMrPriceList, transform)
                                    },
                                    onAssignProduct = { rowId, prod ->
                                        scannerViewModel.assignCatalogProduct(rowId, prod, latestMrPriceList)
                                    },
                                    onToggleRowConfirmed = scannerViewModel::confirmRow,
                                    onRemoveRow = scannerViewModel::removeRow,
                                    onAddManualRow = { scannerViewModel.addManualRow(latestMrPriceList) },
                                    onToggleUserReviewedAll = scannerViewModel::setUserReviewedAllValues,
                                    onAsmApprovalChange = scannerViewModel::setAsmApprovalForPriceList,
                                    latestPriceList = latestMrPriceList,
                                    onConfirmAndSave = {
                                        val media = draft.media ?: return@ScannerEditablePreviewCard
                                        when (draft.section) {
                                            ScannerSection.PRICE_LIST -> {
                                                onSavePriceList(
                                                    selectedTargetMr,
                                                    draft.documentDate.trim(),
                                                    draft.headerNameOrTitle.trim(),
                                                    media.fileName,
                                                    media.mimeType,
                                                    media.documentHash,
                                                    scannerViewModel.toPriceListItems(),
                                                    draft.remarks.trim(),
                                                    draft.allowDuplicateOverride,
                                                    draft.submissionKey
                                                ) {
                                                    scannerViewModel.clearDraft()
                                                }
                                            }
                                            ScannerSection.STOCK_STATEMENT -> {
                                                onSaveStockStatement(
                                                    selectedTargetMr,
                                                    draft.documentDate.trim(),
                                                    draft.headerNameOrTitle.trim(),
                                                    media.fileName,
                                                    media.mimeType,
                                                    media.documentHash,
                                                    scannerViewModel.toStockStatementItems(),
                                                    draft.remarks.trim(),
                                                    draft.allowDuplicateOverride,
                                                    draft.submissionKey
                                                ) {
                                                    scannerViewModel.clearDraft()
                                                }
                                            }
                                            ScannerSection.PRIMARY_ORDER -> {
                                                val chosen = stockists.firstOrNull { it.id == selectedPrimaryStockistId }
                                                    ?: stockists.firstOrNull { it.mrId == selectedTargetMr.id }
                                                    ?: stockists.firstOrNull()
                                                if (chosen == null) {
                                                    scannerViewModel.reportMediaError("Please add a Stockist in Stockists screen first before saving a Primary Order.")
                                                    return@ScannerEditablePreviewCard
                                                }
                                                onSavePrimaryOrder(
                                                    selectedTargetMr,
                                                    chosen,
                                                    draft.documentDate.trim(),
                                                    scannerViewModel.toPrimaryOrderItems(),
                                                    draft.remarks.trim(),
                                                    media.documentHash
                                                ) {
                                                    scannerViewModel.clearDraft()
                                                }
                                            }
                                            ScannerSection.ORDER_IMAGE -> {
                                                onSaveOrderWithPob(
                                                    selectedTargetMr,
                                                    draft.documentDate.trim(),
                                                    draft.headerNameOrTitle.trim(),
                                                    media.fileName,
                                                    media.mimeType,
                                                    media.documentHash,
                                                    scannerViewModel.toScannedOrderItems(),
                                                    draft.remarks.trim(),
                                                    draft.allowDuplicateOverride,
                                                    draft.submissionKey
                                                ) {
                                                    scannerViewModel.clearDraft()
                                                }
                                            }
                                        }
                                    }
                                )
                    }
                }

                // Section-Specific History & Comparison Views
                item {
                    when (draft.section) {
                        ScannerSection.PRICE_LIST -> {
                            PriceListHistorySection(
                                priceLists = filteredPriceLists,
                                isSubmitting = isSubmitting,
                                onDelete = onDeletePriceList,
                                isAdmin = isAdmin
                            )
                        }
                        ScannerSection.STOCK_STATEMENT -> {
                            StockStatementHistorySection(
                                statements = filteredStockStatements,
                                isSubmitting = isSubmitting,
                                onDelete = onDeleteStockStatement
                            )
                        }
                        ScannerSection.PRIMARY_ORDER -> {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Primary Order Upload History", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    val scopedPrimary = primaryOrders.filter { !isAdmin || selectedMrFilter.mrStaff == null || it.mrId == selectedMrFilter.mrStaff.id }
                                    if (scopedPrimary.isEmpty()) {
                                        Text("No primary orders uploaded yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    } else {
                                        scopedPrimary.sortedByDescending { it.orderDate }.take(10).forEach { po ->
                                            Text("• ${po.orderDate} — ${po.stockistName} (${po.items.size} items, ₹${po.totalAmount.toInt()})", style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                        }
                        ScannerSection.ORDER_IMAGE -> {
                            OrderHistorySection(
                                orders = filteredOrderDocs,
                                isSubmitting = isSubmitting,
                                onDelete = onDeleteOrderDoc
                            )
                        }
                    }
                }
            }
        }
    }
}
