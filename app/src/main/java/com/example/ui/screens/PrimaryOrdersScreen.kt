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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.MrStaff
import com.example.data.model.PrimaryOrder
import com.example.data.model.PrimaryOrderItem
import com.example.data.model.ProductPackVariant
import com.example.data.model.Stockist
import com.example.viewmodel.SalesViewModel
import java.util.Locale

@Composable
fun PrimaryOrdersScreen(
    assignedMr: MrStaff,
    selectedMonth: String,
    stockists: List<Stockist>,
    variants: List<ProductPackVariant>,
    primaryOrders: List<PrimaryOrder>,
    onSavePrimaryOrder: (
        mrStaff: MrStaff,
        stockist: Stockist,
        orderDate: String,
        items: List<PrimaryOrderItem>,
        remarks: String,
        onComplete: () -> Unit
    ) -> Unit
) {
    var showCreate by remember { mutableStateOf(false) }
    val monthOrders = remember(primaryOrders, selectedMonth) {
        primaryOrders.filter { it.month == selectedMonth }.sortedByDescending { it.orderDate }
    }
    val monthTotal = monthOrders.sumOf { it.totalAmount }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreate = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_primary_order_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "New Primary Order")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                "Primary Orders",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Kept strictly separate from Secondary Sales • Month $selectedMonth total: ₹${String.format(Locale.US, "%,.0f", monthTotal)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))

            if (monthOrders.isEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "No Primary Orders recorded for $selectedMonth. Tap + to create one.",
                        modifier = Modifier.padding(20.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(monthOrders, key = { it.id }) { order ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        order.stockistName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        "₹${String.format(Locale.US, "%,.0f", order.totalAmount)}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    "${order.orderDate} • ${order.mrName} • ${order.items.size} item(s) • Qty ${order.totalQuantity}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(6.dp))
                                order.items.forEach { item ->
                                    Text(
                                        "• ${item.productName} ${item.packSizeLabel}: ${item.quantity} × ₹${item.rate.toLong()} = ₹${item.total.toLong()}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(72.dp)) }
                }
            }
        }
    }

    if (showCreate) {
        CreatePrimaryOrderDialog(
            stockists = stockists,
            variants = variants,
            onDismiss = { showCreate = false },
            onSave = { st, date, items, remarks ->
                onSavePrimaryOrder(MrStaff.fromId(st.mrId), st, date, items, remarks) {
                    showCreate = false
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreatePrimaryOrderDialog(
    stockists: List<Stockist>,
    variants: List<ProductPackVariant>,
    onDismiss: () -> Unit,
    onSave: (Stockist, String, List<PrimaryOrderItem>, String) -> Unit
) {
    var selectedStockist by remember { mutableStateOf(stockists.firstOrNull()) }
    var stockistOpen by remember { mutableStateOf(false) }
    var orderDate by remember { mutableStateOf(SalesViewModel.todayIso()) }
    var remarks by remember { mutableStateOf("") }

    var activeVariant by remember { mutableStateOf(variants.firstOrNull()) }
    var prodOpen by remember { mutableStateOf(false) }
    var qtyInput by remember { mutableStateOf("1") }
    val draftItems = remember { mutableStateListOf<PrimaryOrderItem>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Primary Order") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (stockists.isEmpty()) {
                    Text("Add a stockist first to record Primary Orders.", color = MaterialTheme.colorScheme.error)
                } else {
                    ExposedDropdownMenuBox(expanded = stockistOpen, onExpandedChange = { stockistOpen = it }) {
                        OutlinedTextField(
                            value = selectedStockist?.stockistName.orEmpty(),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Stockist *") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = stockistOpen) },
                            modifier = Modifier.menuAnchor().fillMaxWidth().testTag("primary_stockist_selector")
                        )
                        ExposedDropdownMenu(expanded = stockistOpen, onDismissRequest = { stockistOpen = false }) {
                            stockists.forEach { st ->
                                DropdownMenuItem(
                                    text = { Text(st.stockistName) },
                                    onClick = {
                                        selectedStockist = st
                                        stockistOpen = false
                                    }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = orderDate,
                        onValueChange = { orderDate = it },
                        label = { Text("Order Date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ExposedDropdownMenuBox(expanded = prodOpen, onExpandedChange = { prodOpen = it }) {
                        OutlinedTextField(
                            value = activeVariant?.displayTitle.orEmpty(),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Product & Pack Size") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = prodOpen) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = prodOpen, onDismissRequest = { prodOpen = false }) {
                            variants.forEach { v ->
                                DropdownMenuItem(
                                    text = { Text("${v.displayTitle} (₹${v.resolvedPtr().toLong()})") },
                                    onClick = {
                                        activeVariant = v
                                        prodOpen = false
                                    }
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = qtyInput,
                            onValueChange = { qtyInput = it.filter(Char::isDigit) },
                            label = { Text("Qty") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = {
                            val v = activeVariant ?: return@OutlinedButton
                            val q = qtyInput.toLongOrNull()?.coerceAtLeast(1L) ?: 1L
                            draftItems.add(
                                PrimaryOrderItem.create(
                                    productId = v.productId,
                                    packSizeId = v.packSizeId,
                                    productCode = v.productCode,
                                    productName = v.productName,
                                    packSizeLabel = v.packSizeLabel,
                                    quantity = q,
                                    rate = v.resolvedPtr()
                                )
                            )
                        }) {
                            Text("+ Add")
                        }
                    }
                    draftItems.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${item.productName} ${item.packSizeLabel} × ${item.quantity} = ₹${item.total.toLong()}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { draftItems.removeAt(idx) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove Item")
                            }
                        }
                    }
                    Text(
                        "Total: ₹${String.format(Locale.US, "%,.0f", draftItems.sumOf { it.total })}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        value = remarks,
                        onValueChange = { remarks = it },
                        label = { Text("Remarks") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedStockist != null && draftItems.isNotEmpty(),
                onClick = {
                    val st = selectedStockist ?: return@Button
                    onSave(st, orderDate, draftItems.toList(), remarks)
                },
                modifier = Modifier.testTag("save_primary_order_button")
            ) {
                Text("Save Order")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
