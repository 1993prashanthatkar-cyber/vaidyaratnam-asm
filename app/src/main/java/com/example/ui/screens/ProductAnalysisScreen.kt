package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.ProductMovementAnalysis
import com.example.data.model.ProductPackVariant
import com.example.data.model.normalizeIdentifierKey
import com.example.util.EnterpriseReportType
import com.example.util.ExcelIoHelper
import com.example.util.PdfReportGenerator
import com.example.util.TabularPdfExporter
import com.example.util.TabularReportData

@Composable
fun ProductAnalysisScreen(
    isAdmin: Boolean,
    generatedByName: String,
    monthKey: String,
    nonMovingThresholdDays: Long,
    analysisList: List<ProductMovementAnalysis>,
    variants: List<ProductPackVariant>,
    onSaveVariant: (ProductPackVariant, () -> Unit) -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Moving, 1=Non-Moving, 2=Product Master
    var showAddVariant by remember { mutableStateOf(false) }

    val moving = remember(analysisList) { analysisList.filter { it.isMoving } }
    val nonMoving = remember(analysisList) { analysisList.filter { !it.isMoving } }

    fun exportMovementReport(asExcel: Boolean, isMovingTab: Boolean) {
        val list = if (isMovingTab) moving else nonMoving
        val type = if (isMovingTab) EnterpriseReportType.MOVING_PRODUCTS else EnterpriseReportType.NON_MOVING_PRODUCTS
        val headers = listOf("MR", "Code", "Product", "Pack Size", "Qty Sold", "Value (Rs)", "Last Sale Date", "Days No Sale")
        val rows = list.map {
            listOf(
                it.mrName,
                it.productCode,
                it.productName,
                it.packSizeLabel,
                it.totalSoldQty.toString(),
                it.totalSoldValue.toLong().toString(),
                it.lastSaleDate.ifBlank { "No Sale" },
                if (it.daysSinceLastSale >= 999L) "Never" else it.daysSinceLastSale.toString()
            )
        }
        if (asExcel) {
            ExcelIoHelper.exportAndSaveXlsx(context, type.fileSlug, type.shortTitle, headers, rows)
                .onSuccess {
                    onFeedback(it.savedLocationLabel)
                    ExcelIoHelper.openOrShareXlsx(context, it.shareUri, shareOnly = true)
                }
                .onFailure { onFeedback(it.localizedMessage ?: "Excel export failed") }
        } else {
            TabularPdfExporter.exportPdf(
                context = context,
                report = TabularReportData(
                    type = type,
                    subtitle = "Threshold: $nonMovingThresholdDays days",
                    scopeLabel = if (isAdmin) "All MRs" else generatedByName,
                    monthKey = monthKey,
                    summaryLine = "Total ${if (isMovingTab) "Moving" else "Non-Moving"} items: ${list.size}",
                    headers = headers,
                    rows = rows
                ),
                generatedByName = generatedByName
            ).onSuccess {
                onFeedback(it.savedLocationLabel)
                PdfReportGenerator.openOrSharePdf(context, it.shareUri, shareOnly = true)
            }.onFailure { onFeedback(it.localizedMessage ?: "PDF export failed") }
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(
            "Product Analysis & Pack Master",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
        Text(
            "Based strictly on actual sales records • Non-Moving > $nonMovingThresholdDays days",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))

        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Moving (${moving.size})") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Non-Moving (${nonMoving.size})") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Pack Master") })
        }

        Spacer(Modifier.height(10.dp))

        if (selectedTab == 0 || selectedTab == 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { exportMovementReport(asExcel = false, isMovingTab = selectedTab == 0) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Text(" PDF")
                }
                OutlinedButton(
                    onClick = { exportMovementReport(asExcel = true, isMovingTab = selectedTab == 0) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Text(" Excel")
                }
            }
            Spacer(Modifier.height(8.dp))
            val list = if (selectedTab == 0) moving else nonMoving
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(list, key = { "${it.mrId}_${it.productId}_${it.packSizeId}" }) { item ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${item.productName} ${item.packSizeLabel}".trim(),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    color = if (item.isMoving) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        if (item.isMoving) "Moving" else "Non-Moving",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.isMoving) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                "MR: ${item.mrName} • Code: ${item.productCode} • Sold: ${item.totalSoldQty} (₹${item.totalSoldValue.toLong()})",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                "Last Sale: ${item.lastSaleDate.ifBlank { "No recorded sale" }} • Days without sale: ${if (item.daysSinceLastSale >= 999L) "Never" else item.daysSinceLastSale}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (item.doctorPurchases.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Purchased by Doctors:",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                item.doctorPurchases.take(4).forEach { dp ->
                                    Text(
                                        "• ${dp.doctorName}: ${dp.purchaseCount} order(s), Qty ${dp.totalQuantity}, Last ${dp.lastPurchaseDate}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        } else {
            if (isAdmin) {
                Button(
                    onClick = { showAddVariant = true },
                    modifier = Modifier.fillMaxWidth().testTag("add_pack_variant_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text(" Add Product Pack Size")
                }
                Spacer(Modifier.height(8.dp))
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(variants, key = { it.id }) { v ->
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(v.displayTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                            Text(
                                "Product ID: ${v.productId} | Pack ID: ${v.packSizeId} | Code: ${v.productCode}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "MRP: ₹${v.mrp} • PTR: ₹${v.resolvedPtr()} • Category: ${v.category.ifBlank { "General" }}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddVariant) {
        AddVariantDialog(
            onDismiss = { showAddVariant = false },
            onSave = { variant ->
                onSaveVariant(variant) { showAddVariant = false }
            }
        )
    }
}

@Composable
private fun AddVariantDialog(
    onDismiss: () -> Unit,
    onSave: (ProductPackVariant) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var packSize by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Arishtam") }
    var mrp by remember { mutableStateOf("") }
    var ptr by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Product Pack Variant") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Product Name (e.g. Swasamitram) *") }, singleLine = true)
                OutlinedTextField(value = packSize, onValueChange = { packSize = it }, label = { Text("Pack Size (e.g. 200 ml, 450 ml, 5000 ml) *") }, singleLine = true)
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Product Code (optional)") }, singleLine = true)
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = mrp, onValueChange = { mrp = it }, label = { Text("MRP ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = ptr, onValueChange = { ptr = it }, label = { Text("PTR ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val pid = normalizeIdentifierKey(name)
                val pkid = normalizeIdentifierKey(packSize)
                onSave(
                    ProductPackVariant(
                        id = ProductPackVariant.buildDocId(pid, pkid),
                        productId = pid,
                        packSizeId = pkid,
                        productCode = code.trim(),
                        productName = name.trim(),
                        category = category.trim(),
                        packSizeLabel = packSize.trim(),
                        mrp = mrp.toDoubleOrNull() ?: 0.0,
                        ptr = ptr.toDoubleOrNull() ?: 0.0,
                        sellingPrice = ptr.toDoubleOrNull() ?: 0.0
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
