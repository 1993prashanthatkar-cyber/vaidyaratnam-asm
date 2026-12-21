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
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.ProductPackVariant
import com.example.data.model.Stockist
import com.example.data.model.StockistProductStock
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockistStockScreen(
    selectedMonth: String,
    stockists: List<Stockist>,
    preselectedStockistId: String?,
    variants: List<ProductPackVariant>,
    allStockEntries: List<StockistProductStock>,
    onUpsertStock: (
        stockist: Stockist,
        variant: ProductPackVariant,
        monthKey: String,
        openingQty: Long,
        openingValue: Double,
        primaryPurchaseQty: Long,
        primaryPurchaseValue: Double,
        secondarySalesQty: Long,
        secondarySalesValue: Double,
        lastSaleDate: String,
        onComplete: () -> Unit
    ) -> Unit,
    onCarryForward: (Stockist, String) -> Unit
) {
    var selectedStockistId by remember(preselectedStockistId, stockists) {
        mutableStateOf(
            preselectedStockistId?.takeIf { id -> stockists.any { it.id == id } }
                ?: stockists.firstOrNull()?.id.orEmpty()
        )
    }
    var monthInput by remember(selectedMonth) { mutableStateOf(selectedMonth) }
    var stockistMenuOpen by remember { mutableStateOf(false) }
    var showEntryDialog by remember { mutableStateOf(false) }

    val selectedStockist = stockists.firstOrNull { it.id == selectedStockistId }
    val monthEntries = remember(allStockEntries, selectedStockistId, monthInput) {
        allStockEntries.filter { it.stockistId == selectedStockistId && it.month == monthInput }
            .sortedBy { "${it.productName} ${it.packSizeLabel}" }
    }
    val monthlyHistory = remember(allStockEntries, selectedStockistId) {
        allStockEntries.filter { it.stockistId == selectedStockistId }
            .groupBy { it.month }
            .entries
            .sortedByDescending { it.key }
    }

    val totalOpening = monthEntries.sumOf { it.openingValue }
    val totalPurchase = monthEntries.sumOf { it.primaryPurchaseValue }
    val totalSecondary = monthEntries.sumOf { it.secondarySalesValue }
    val totalClosing = StockistProductStock.calculateClosing(totalOpening, totalPurchase, totalSecondary)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            text = "Stockist-Wise Stock",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Closing = Opening + Primary Purchase − Secondary Sales",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))

        if (stockists.isEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Please add a stockist in the Stockists section first.",
                    modifier = Modifier.padding(20.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            return@Column
        }

        // Stockist & Month selectors
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ExposedDropdownMenuBox(
                expanded = stockistMenuOpen,
                onExpandedChange = { stockistMenuOpen = it },
                modifier = Modifier.weight(1.6f)
            ) {
                OutlinedTextField(
                    value = selectedStockist?.stockistName.orEmpty(),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Stockist") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = stockistMenuOpen) },
                    modifier = Modifier.menuAnchor().fillMaxWidth().testTag("stockist_stock_selector")
                )
                ExposedDropdownMenu(
                    expanded = stockistMenuOpen,
                    onDismissRequest = { stockistMenuOpen = false }
                ) {
                    stockists.forEach { st ->
                        DropdownMenuItem(
                            text = { Text("${st.stockistName} (${st.mrName.substringBefore(" ")})") },
                            onClick = {
                                selectedStockistId = st.id
                                stockistMenuOpen = false
                            }
                        )
                    }
                }
            }
            OutlinedTextField(
                value = monthInput,
                onValueChange = { if (it.length <= 7) monthInput = it },
                label = { Text("Month") },
                placeholder = { Text("YYYY-MM") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(10.dp))

        // Summary Card showing ₹ formula
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    SummaryMetric("Opening", totalOpening)
                    SummaryMetric("+ Purchase", totalPurchase)
                    SummaryMetric("− Sec. Sales", totalSecondary)
                }
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Closing Stock ($monthInput)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Text(
                            "₹${String.format(Locale.US, "%,.0f", totalClosing)}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { showEntryDialog = true },
                modifier = Modifier.weight(1f).testTag("add_stockist_stock_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text(" Add / Update")
            }
            OutlinedButton(
                onClick = {
                    if (selectedStockist != null) onCarryForward(selectedStockist, monthInput)
                },
                modifier = Modifier.weight(1f).testTag("carry_forward_button")
            ) {
                Icon(Icons.Default.FastForward, contentDescription = null)
                Text(" Carry Forward")
            }
        }

        Spacer(Modifier.height(12.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
            item {
                Text(
                    "Product-Wise Stock (${monthEntries.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            items(monthEntries, key = { it.id }) { row ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "${row.productName} ${row.packSizeLabel}".trim(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (row.carriedForwardFromMonth.isNotBlank()) {
                            Text(
                                "Carried forward from ${row.carriedForwardFromMonth}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Open: ${row.openingQty} (₹${row.openingValue.toLong()})", style = MaterialTheme.typography.bodySmall)
                            Text("Pur: +${row.primaryPurchaseQty} (₹${row.primaryPurchaseValue.toLong()})", style = MaterialTheme.typography.bodySmall)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Sec: −${row.secondarySalesQty} (₹${row.secondarySalesValue.toLong()})", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "Close: ${row.computedClosingQty()} (₹${row.computedClosingValue().toLong()})",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (monthlyHistory.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Monthly History",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                items(monthlyHistory, key = { it.key }) { (mKey, list) ->
                    val o = list.sumOf { it.openingValue }
                    val p = list.sumOf { it.primaryPurchaseValue }
                    val s = list.sumOf { it.secondarySalesValue }
                    val c = StockistProductStock.calculateClosing(o, p, s)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(mKey, fontWeight = FontWeight.SemiBold)
                            Text("O:₹${o.toLong()} P:₹${p.toLong()} S:₹${s.toLong()} C:₹${c.toLong()}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showEntryDialog && selectedStockist != null) {
        StockistStockEntryDialog(
            stockist = selectedStockist,
            monthKey = monthInput,
            variants = variants,
            onDismiss = { showEntryDialog = false },
            onSave = { variant, oQ, oV, pQ, pV, sQ, sV, saleDate ->
                onUpsertStock(selectedStockist, variant, monthInput, oQ, oV, pQ, pV, sQ, sV, saleDate) {
                    showEntryDialog = false
                }
            }
        )
    }
}

@Composable
private fun SummaryMetric(label: String, value: Double) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            "₹${String.format(Locale.US, "%,.0f", value)}",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StockistStockEntryDialog(
    stockist: Stockist,
    monthKey: String,
    variants: List<ProductPackVariant>,
    onDismiss: () -> Unit,
    onSave: (ProductPackVariant, Long, Double, Long, Double, Long, Double, String) -> Unit
) {
    var selectedVariant by remember { mutableStateOf(variants.firstOrNull()) }
    var menuOpen by remember { mutableStateOf(false) }
    var openQty by remember { mutableStateOf("0") }
    var openVal by remember { mutableStateOf("0") }
    var purQty by remember { mutableStateOf("0") }
    var purVal by remember { mutableStateOf("0") }
    var secQty by remember { mutableStateOf("0") }
    var secVal by remember { mutableStateOf("0") }
    var saleDate by remember { mutableStateOf("${monthKey}-15") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${stockist.stockistName} ($monthKey)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(expanded = menuOpen, onExpandedChange = { menuOpen = it }) {
                    OutlinedTextField(
                        value = selectedVariant?.displayTitle.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Product & Pack Size") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuOpen) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        variants.forEach { v ->
                            DropdownMenuItem(
                                text = { Text("${v.displayTitle} (₹${v.resolvedPtr().toLong()})") },
                                onClick = {
                                    selectedVariant = v
                                    menuOpen = false
                                }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = openQty, onValueChange = { openQty = it },
                        label = { Text("Open Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = openVal, onValueChange = { openVal = it },
                        label = { Text("Open ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = purQty, onValueChange = { purQty = it },
                        label = { Text("Pur. Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = purVal, onValueChange = { purVal = it },
                        label = { Text("Pur. ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = secQty, onValueChange = { secQty = it },
                        label = { Text("Sec. Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = secVal, onValueChange = { secVal = it },
                        label = { Text("Sec. ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = saleDate, onValueChange = { saleDate = it },
                    label = { Text("Last Sale Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val v = selectedVariant ?: return@Button
                onSave(
                    v,
                    openQty.toLongOrNull() ?: 0L,
                    openVal.toDoubleOrNull() ?: 0.0,
                    purQty.toLongOrNull() ?: 0L,
                    purVal.toDoubleOrNull() ?: 0.0,
                    secQty.toLongOrNull() ?: 0L,
                    secVal.toDoubleOrNull() ?: 0.0,
                    if ((secQty.toLongOrNull() ?: 0L) > 0L) saleDate else ""
                )
            }) {
                Text("Save Stock")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
