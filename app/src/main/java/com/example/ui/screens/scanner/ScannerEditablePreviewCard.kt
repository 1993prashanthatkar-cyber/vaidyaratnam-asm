package com.example.ui.screens.scanner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AyurvedicProduct
import com.example.data.model.EditableScanRow
import com.example.data.model.MatchConfidence
import com.example.data.model.MrStaff
import com.example.data.model.POB_DISCOUNT_PERCENT
import com.example.data.model.ScannedPriceList
import com.example.data.model.ScannerSection
import com.example.data.model.VaidyaratnamCatalog
import com.example.ui.components.SavingButtonContent
import com.example.ui.components.formatInrExact
import com.example.ui.components.rememberDebouncedClick
import com.example.util.MasterCatalogEntry
import com.example.util.ProductCatalogMatcher
import com.example.viewmodel.ScannerDraftState

@Composable
fun ScannerEditablePreviewCard(
    draft: ScannerDraftState,
    isAdmin: Boolean,
    selectedMr: MrStaff,
    isSubmitting: Boolean,
    onSelectMr: (MrStaff) -> Unit,
    onHeaderChange: (String) -> Unit,
    onDateChange: (String) -> Unit,
    onRemarksChange: (String) -> Unit,
    onAllowDuplicateChange: (Boolean) -> Unit,
    onRowUpdate: (String, (EditableScanRow) -> EditableScanRow) -> Unit,
    onAssignProduct: (String, AyurvedicProduct) -> Unit,
    onToggleRowConfirmed: (String, Boolean) -> Unit,
    onRemoveRow: (String) -> Unit,
    onAddManualRow: () -> Unit,
    onToggleUserReviewedAll: (Boolean) -> Unit,
    onConfirmAndSave: () -> Unit,
    onAsmApprovalChange: (Boolean) -> Unit = {},
    latestPriceList: ScannedPriceList? = null
) {
    val section = draft.section
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scanner_editable_preview_card"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "EDITABLE EXTRACTION PREVIEW",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )

            if (draft.isDuplicateDocument) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Duplicate document detected in history (matching file checksum).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Allow duplicate re-save",
                                style = MaterialTheme.typography.labelMedium
                            )
                            Switch(
                                checked = draft.allowDuplicateOverride,
                                onCheckedChange = onAllowDuplicateChange,
                                modifier = Modifier.testTag("allow_duplicate_switch")
                            )
                        }
                    }
                }
            }

            if (isAdmin) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MrStaff.entries.forEach { mr ->
                        FilterChip(
                            selected = selectedMr == mr,
                            onClick = rememberDebouncedClick(debounceMillis = 250L, enabled = !isSubmitting) {
                                onSelectMr(mr)
                            },
                            enabled = !isSubmitting,
                            label = { Text(mr.displayName) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = draft.headerNameOrTitle,
                onValueChange = onHeaderChange,
                label = {
                    Text(
                        when (section) {
                            ScannerSection.PRICE_LIST -> "Price List Title *"
                            ScannerSection.STOCK_STATEMENT -> "Stockist / Depot Name *"
                            ScannerSection.PRIMARY_ORDER -> "Stockist / Party Name *"
                            ScannerSection.ORDER_IMAGE -> "Party / Pharmacy Name *"
                        }
                    )
                },
                enabled = !isSubmitting,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("scanner_header_input")
            )

            OutlinedTextField(
                value = draft.documentDate,
                onValueChange = onDateChange,
                label = {
                    Text(
                        when (section) {
                            ScannerSection.PRICE_LIST -> "Effective Date (YYYY-MM-DD) *"
                            ScannerSection.STOCK_STATEMENT -> "Statement Date (YYYY-MM-DD) *"
                            ScannerSection.PRIMARY_ORDER -> "Primary Order Date (YYYY-MM-DD) *"
                            ScannerSection.ORDER_IMAGE -> "Order Date (YYYY-MM-DD) *"
                        }
                    )
                },
                enabled = !isSubmitting,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("scanner_date_input")
            )

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Extracted Products (${draft.rows.size})",
                    style = MaterialTheme.typography.titleSmall
                )
                OutlinedButton(
                    onClick = rememberDebouncedClick(enabled = !isSubmitting, onClick = onAddManualRow),
                    enabled = !isSubmitting,
                    modifier = Modifier.testTag("scanner_add_row_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Row")
                }
            }

            if (section == ScannerSection.PRICE_LIST && draft.rows.isNotEmpty()) {
                PriceListValidationSummaryCard(draft = draft)
            }

            if (draft.unconfirmedCount > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${draft.unconfirmedCount} row(s) have highlighted uncertain fields. Review & verify those rows before saving.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            val catalogOptions = remember(latestPriceList) {
                ProductCatalogMatcher.buildEffectiveCatalog(latestPriceList)
            }

            draft.rows.forEachIndexed { idx, row ->
                EditableScanRowCard(
                    index = idx + 1,
                    section = section,
                    row = row,
                    catalogOptions = catalogOptions,
                    isSubmitting = isSubmitting,
                    onUpdate = { transform -> onRowUpdate(row.rowId, transform) },
                    onAssignProduct = { prod -> onAssignProduct(row.rowId, prod) },
                    onToggleConfirmed = { confirmed -> onToggleRowConfirmed(row.rowId, confirmed) },
                    onRemove = { onRemoveRow(row.rowId) }
                )
            }

            if (draft.rows.isNotEmpty()) {
                ScannerSummaryTotalsCard(section = section, rows = draft.rows)
            }

            OutlinedTextField(
                value = draft.remarks,
                onValueChange = onRemarksChange,
                label = { Text("Remarks / Notes (Optional)") },
                enabled = !isSubmitting,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = draft.userReviewedAllValues,
                    onCheckedChange = onToggleUserReviewedAll,
                    enabled = !isSubmitting,
                    modifier = Modifier.testTag("scanner_confirm_checkbox")
                )
                Text(
                    text = "I have reviewed and confirmed all extracted product names, codes, categories, and prices.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }

            if (section == ScannerSection.PRICE_LIST) {
                if (isAdmin) {
                    Surface(
                        color = if (draft.asmApprovedForSave) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                        },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "ASM Admin Approval Required",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Approve to save this Price List & update future POB MRP/PTR.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = draft.asmApprovedForSave,
                                onCheckedChange = onAsmApprovalChange,
                                enabled = !isSubmitting,
                                modifier = Modifier.testTag("price_list_asm_approval_switch")
                            )
                        }
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("price_list_asm_only_banner")
                    ) {
                        Text(
                            text = "Only ASM Admin can approve and save official Price Lists.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            val saveButtonEnabled = draft.canSaveForRole(isAdmin) && !isSubmitting
            Button(
                onClick = rememberDebouncedClick(
                    debounceMillis = 1000L,
                    enabled = saveButtonEnabled,
                    onClick = onConfirmAndSave
                ),
                enabled = saveButtonEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("scanner_confirm_save_button")
            ) {
                if (isSubmitting) {
                    SavingButtonContent(
                        label = "Saving to Firebase...",
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text(
                        when (section) {
                            ScannerSection.PRICE_LIST -> "Approve & Save Latest Price List"
                            ScannerSection.STOCK_STATEMENT -> "Confirm & Save Stock Statement"
                            ScannerSection.PRIMARY_ORDER -> "Confirm & Save Primary Order"
                            ScannerSection.ORDER_IMAGE -> "Confirm Order & Update POB"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PriceListValidationSummaryCard(draft: ScannerDraftState) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        shape = MaterialTheme.shapes.small,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("price_list_validation_summary")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "PRICE LIST VALIDATION SUMMARY",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Total Products: ${draft.rows.size}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Valid Rows: ${draft.validRowCount}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Uncertain Rows: ${draft.uncertainRowCount}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (draft.uncertainRowCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (draft.pdfProgress.secondPassAttemptedCount > 0) {
                Text(
                    text = "Pass-2 OCR Auto-Retry: ${draft.pdfProgress.secondPassResolvedCount} of ${draft.pdfProgress.secondPassAttemptedCount} unclear row(s) resolved",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditableScanRowCard(
    index: Int,
    section: ScannerSection,
    row: EditableScanRow,
    catalogOptions: List<MasterCatalogEntry>,
    isSubmitting: Boolean,
    onUpdate: ((EditableScanRow) -> EditableScanRow) -> Unit,
    onAssignProduct: (AyurvedicProduct) -> Unit,
    onToggleConfirmed: (Boolean) -> Unit,
    onRemove: () -> Unit
) {
    val fieldErrors = remember(row, section) { row.effectiveUncertainFields(section) }
    val needsAttention = row.needsUserConfirmation(section) || fieldErrors.isNotEmpty()
    var catalogExpanded by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (needsAttention) {
                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            }
        ),
        border = if (needsAttention) BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary) else null,
        shape = MaterialTheme.shapes.small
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
                Surface(
                    color = when (row.matchConfidence) {
                        MatchConfidence.HIGH -> MaterialTheme.colorScheme.primaryContainer
                        MatchConfidence.MEDIUM -> MaterialTheme.colorScheme.secondaryContainer
                        else -> MaterialTheme.colorScheme.errorContainer
                    },
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = buildString {
                            append("#$index • ${row.matchConfidence.label}")
                            if (section == ScannerSection.PRICE_LIST && row.sourcePageNumber > 0) {
                                append(" • Pg ${row.sourcePageNumber}")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = row.isConfirmedByUser,
                        onClick = rememberDebouncedClick(debounceMillis = 250L, enabled = !isSubmitting) {
                            onToggleConfirmed(!row.isConfirmedByUser)
                        },
                        enabled = !isSubmitting,
                        leadingIcon = if (row.isConfirmedByUser) {
                            { Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        label = { Text(if (row.isConfirmedByUser) "Verified" else "Verify Row") },
                        modifier = Modifier.testTag("verify_row_${index}")
                    )
                    IconButton(onClick = onRemove, enabled = !isSubmitting) {
                        Icon(Icons.Filled.Close, contentDescription = "Remove row", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            if (row.uncertaintyReason.isNotBlank()) {
                Text(
                    text = "Review note: ${row.uncertaintyReason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (section == ScannerSection.PRICE_LIST) {
                Text(
                    text = "Original OCR: ${row.formatOriginalOcrSummary()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("original_ocr_summary_$index")
                )
            }

            ExposedDropdownMenuBox(
                expanded = catalogExpanded && !isSubmitting,
                onExpandedChange = { if (!isSubmitting) catalogExpanded = !catalogExpanded }
            ) {
                OutlinedTextField(
                    value = row.matchedProductName.ifBlank { "Map to Product Master (Optional)" },
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Product Master Match") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catalogExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor()
                )
                ExposedDropdownMenu(
                    expanded = catalogExpanded && !isSubmitting,
                    onDismissRequest = { catalogExpanded = false }
                ) {
                    catalogOptions.forEach { prod ->
                        DropdownMenuItem(
                            text = { Text("${prod.code} • ${prod.name} (MRP ₹${prod.mrp} | PTR ₹${prod.ptr})") },
                            onClick = {
                                onAssignProduct(
                                    AyurvedicProduct(
                                        code = prod.code,
                                        name = prod.name,
                                        category = prod.category.ifBlank { "Proprietary" },
                                        mrp = prod.mrp
                                    )
                                )
                                catalogExpanded = false
                            }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = row.productCode,
                    onValueChange = { code -> onUpdate { it.copy(productCode = code) } },
                    label = { Text("Code") },
                    isError = EditableScanRow.FIELD_PRODUCT_CODE in fieldErrors,
                    enabled = !isSubmitting,
                    singleLine = true,
                    modifier = Modifier.weight(0.35f)
                )
                OutlinedTextField(
                    value = row.productName,
                    onValueChange = { name -> onUpdate { it.copy(productName = name) } },
                    label = { Text("Product Name *") },
                    isError = EditableScanRow.FIELD_PRODUCT_NAME in fieldErrors,
                    enabled = !isSubmitting,
                    singleLine = true,
                    modifier = Modifier.weight(0.65f)
                )
            }

            if (section == ScannerSection.PRICE_LIST || section == ScannerSection.PRIMARY_ORDER) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = row.category,
                        onValueChange = { cat -> onUpdate { it.copy(category = cat) } },
                        label = { Text("Category") },
                        isError = EditableScanRow.FIELD_CATEGORY in fieldErrors,
                        enabled = !isSubmitting,
                        singleLine = true,
                        modifier = Modifier.weight(0.6f)
                    )
                    OutlinedTextField(
                        value = row.packSize,
                        onValueChange = { pack -> onUpdate { it.copy(packSize = pack) } },
                        label = { Text("Pack Size") },
                        enabled = !isSubmitting,
                        singleLine = true,
                        modifier = Modifier.weight(0.4f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (section != ScannerSection.PRICE_LIST) {
                    OutlinedTextField(
                        value = if (row.quantity == 0L) "" else row.quantity.toString(),
                        onValueChange = { raw ->
                            val qty = raw.filter(Char::isDigit).toLongOrNull() ?: 0L
                            onUpdate { it.copy(quantity = qty) }
                        },
                        label = {
                            Text(
                                when (section) {
                                    ScannerSection.STOCK_STATEMENT -> "Avail Stock"
                                    ScannerSection.PRIMARY_ORDER -> "Primary Qty *"
                                    else -> "Order Qty *"
                                }
                            )
                        },
                        enabled = !isSubmitting,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = if (row.mrp == 0.0) "" else row.mrp.toString(),
                    onValueChange = { raw ->
                        val mrp = raw.filter { c -> c.isDigit() || c == '.' }.toDoubleOrNull() ?: 0.0
                        onUpdate { it.copy(mrp = mrp) }
                    },
                    label = { Text("MRP (₹)") },
                    isError = EditableScanRow.FIELD_MRP in fieldErrors,
                    enabled = !isSubmitting,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )

                OutlinedTextField(
                    value = if (row.ptr == 0.0) "" else row.ptr.toString(),
                    onValueChange = { raw ->
                        val ptr = raw.filter { c -> c.isDigit() || c == '.' }.toDoubleOrNull() ?: 0.0
                        onUpdate { it.copy(ptr = ptr) }
                    },
                    label = { Text("PTR (₹)") },
                    isError = EditableScanRow.FIELD_PTR in fieldErrors,
                    enabled = !isSubmitting,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            if (section == ScannerSection.ORDER_IMAGE) {
                val gross = row.quantity * row.mrp
                val net = gross * (1.0 - POB_DISCOUNT_PERCENT / 100.0)
                Text(
                    text = "Order Line: Qty ${row.quantity} × MRP ${formatInrExact(row.mrp)} = Gross ${formatInrExact(gross)} → Net (20% Off) ${formatInrExact(net)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            } else if (section == ScannerSection.PRIMARY_ORDER) {
                val unitRate = if (row.ptr > 0.0) row.ptr else row.mrp
                val lineVal = row.quantity * unitRate
                Text(
                    text = "Primary Order Line: Qty ${row.quantity} × Rate ${formatInrExact(unitRate)} = ${formatInrExact(lineVal)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            } else if (section == ScannerSection.STOCK_STATEMENT) {
                val lineVal = if (row.stockValue > 0.0) row.stockValue else row.quantity * (if (row.ptr > 0.0) row.ptr else row.mrp)
                Text(
                    text = "Stock Value: ${formatInrExact(lineVal)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun ScannerSummaryTotalsCard(
    section: ScannerSection,
    rows: List<EditableScanRow>
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            when (section) {
                ScannerSection.PRICE_LIST -> {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total Extracted Products", style = MaterialTheme.typography.bodyMedium)
                        Text("${rows.size} SKUs", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                }
                ScannerSection.STOCK_STATEMENT -> {
                    val totalQty = rows.sumOf { it.quantity }
                    val totalVal = rows.sumOf { if (it.stockValue > 0.0) it.stockValue else it.quantity * (if (it.ptr > 0.0) it.ptr else it.mrp) }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total Available Stock", style = MaterialTheme.typography.bodyMedium)
                        Text("$totalQty units", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Estimated Stock Value", style = MaterialTheme.typography.bodyMedium)
                        Text(formatInrExact(totalVal), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                }
                ScannerSection.PRIMARY_ORDER -> {
                    val totalQty = rows.sumOf { it.quantity }
                    val totalAmt = rows.sumOf { it.quantity * (if (it.ptr > 0.0) it.ptr else it.mrp) }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total Primary Units", style = MaterialTheme.typography.bodyMedium)
                        Text("$totalQty units", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total Primary Order Value", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(formatInrExact(totalAmt), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
                ScannerSection.ORDER_IMAGE -> {
                    val gross = rows.sumOf { it.quantity * it.mrp }
                    val disc = gross * (POB_DISCOUNT_PERCENT / 100.0)
                    val net = gross - disc
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Order Gross MRP", style = MaterialTheme.typography.bodySmall)
                        Text(formatInrExact(gross), style = MaterialTheme.typography.bodySmall)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("20% POB Trade Discount", style = MaterialTheme.typography.bodySmall)
                        Text("-${formatInrExact(disc)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total Net Order Value (Auto-adds to POB)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(formatInrExact(net), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
