package com.example.ui.screens.scanner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import com.example.data.model.ScannedOrderDocument
import com.example.data.model.ScannedPriceList
import com.example.data.model.ScannedStockStatement
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.formatInrExact
import com.example.util.ProductCatalogMatcher

@Composable
fun PriceListHistorySection(
    priceLists: List<ScannedPriceList>,
    isSubmitting: Boolean,
    onDelete: (String) -> Unit,
    isAdmin: Boolean = true
) {
    val sorted = remember(priceLists) {
        priceLists.sortedWith(
            compareByDescending<ScannedPriceList> { it.isLatest }
                .thenByDescending { it.effectiveDate }
                .thenByDescending { it.uploadDate }
        )
    }

    if (sorted.isEmpty()) {
        EmptyStateCard(
            icon = Icons.Filled.History,
            title = "No Price Lists Scanned Yet",
            description = "Upload a JPG, PNG, or PDF price list above to extract MRP/PTR and track historical revisions."
        )
        return
    }

    val latest = sorted.firstOrNull { it.isLatest } ?: sorted.first()
    val previous = sorted.filter { it.id != latest.id }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "LATEST ACTIVE PRICE LIST",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
        PriceListHistoryCard(
            priceList = latest,
            highlightLatest = true,
            isAdmin = isAdmin,
            isSubmitting = isSubmitting,
            onDelete = { onDelete(latest.id) }
        )

        if (previous.isNotEmpty()) {
            Text(
                text = "PREVIOUS PRICE LIST HISTORY (${previous.size})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold
            )
            previous.forEach { older ->
                PriceListHistoryCard(
                    priceList = older,
                    highlightLatest = false,
                    isAdmin = isAdmin,
                    isSubmitting = isSubmitting,
                    onDelete = { onDelete(older.id) }
                )
            }
        }
    }
}

@Composable
private fun PriceListHistoryCard(
    priceList: ScannedPriceList,
    highlightLatest: Boolean,
    isAdmin: Boolean,
    isSubmitting: Boolean,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (highlightLatest) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (highlightLatest) 2.dp else 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = priceList.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (highlightLatest) {
                            Surface(color = MaterialTheme.colorScheme.primary, shape = MaterialTheme.shapes.small) {
                                Text(
                                    text = "LATEST • ASM",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "Effective: ${priceList.effectiveDate} • Uploaded: ${priceList.uploadDate}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "By ${priceList.uploadedByName} (${priceList.mrName}) • ${priceList.sourceFileName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isAdmin) {
                    IconButton(onClick = onDelete, enabled = !isSubmitting) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete price list", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            HorizontalDivider()

            priceList.items.take(12).forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val catSuffix = if (item.category.isNotBlank()) " [${item.category}]" else ""
                    Text(
                        text = "${item.productCode.ifBlank { item.matchedProductCode }} ${item.productName}$catSuffix",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "MRP ${formatInrExact(item.mrp)} • PTR ${formatInrExact(item.ptr)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (priceList.items.size > 12) {
                Text(
                    text = "+${priceList.items.size - 12} more items",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockStatementHistorySection(
    statements: List<ScannedStockStatement>,
    isSubmitting: Boolean,
    onDelete: (String) -> Unit
) {
    val sorted = remember(statements) {
        statements.sortedWith(
            compareByDescending<ScannedStockStatement> { it.statementDate }
                .thenByDescending { it.uploadDate }
        )
    }

    if (sorted.isEmpty()) {
        EmptyStateCard(
            icon = Icons.Filled.Inventory,
            title = "No Stock Statements Scanned Yet",
            description = "Upload stockist stock reports (JPG, PNG, PDF) to track available stock and compare dates."
        )
        return
    }

    var olderSelection by remember(sorted) {
        mutableStateOf(sorted.getOrNull(1) ?: sorted.first())
    }
    var newerSelection by remember(sorted) {
        mutableStateOf(sorted.first())
    }
    var olderMenuExpanded by remember { mutableStateOf(false) }
    var newerMenuExpanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (sorted.size >= 2) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("stock_comparison_card")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.CompareArrows, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "STOCK COMPARISON BETWEEN DATES",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExposedDropdownMenuBox(
                            expanded = olderMenuExpanded,
                            onExpandedChange = { olderMenuExpanded = !olderMenuExpanded },
                            modifier = Modifier.weight(1f)
                        ) {
                            OutlinedTextField(
                                value = "${olderSelection.statementDate} (${olderSelection.stockistName.take(14)})",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Date A (Before)") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = olderMenuExpanded) },
                                modifier = Modifier.menuAnchor()
                            )
                            ExposedDropdownMenu(
                                expanded = olderMenuExpanded,
                                onDismissRequest = { olderMenuExpanded = false }
                            ) {
                                sorted.forEach { stmt ->
                                    DropdownMenuItem(
                                        text = { Text("${stmt.statementDate} • ${stmt.stockistName}") },
                                        onClick = {
                                            olderSelection = stmt
                                            olderMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        ExposedDropdownMenuBox(
                            expanded = newerMenuExpanded,
                            onExpandedChange = { newerMenuExpanded = !newerMenuExpanded },
                            modifier = Modifier.weight(1f)
                        ) {
                            OutlinedTextField(
                                value = "${newerSelection.statementDate} (${newerSelection.stockistName.take(14)})",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Date B (After)") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = newerMenuExpanded) },
                                modifier = Modifier.menuAnchor()
                            )
                            ExposedDropdownMenu(
                                expanded = newerMenuExpanded,
                                onDismissRequest = { newerMenuExpanded = false }
                            ) {
                                sorted.forEach { stmt ->
                                    DropdownMenuItem(
                                        text = { Text("${stmt.statementDate} • ${stmt.stockistName}") },
                                        onClick = {
                                            newerSelection = stmt
                                            newerMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    val comparison = remember(olderSelection, newerSelection) {
                        ProductCatalogMatcher.compareStockStatements(olderSelection, newerSelection)
                    }

                    HorizontalDivider()
                    comparison.forEach { diff ->
                        val deltaSign = if (diff.deltaStock > 0) "+" else ""
                        val deltaColor = when {
                            diff.deltaStock > 0 -> MaterialTheme.colorScheme.primary
                            diff.deltaStock < 0 -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = diff.productName,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${diff.stockBefore} → ${diff.stockAfter} ($deltaSign${diff.deltaStock})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = deltaColor
                            )
                        }
                    }
                }
            }
        }

        Text(
            text = "PRODUCT-WISE AVAILABLE STOCK & HISTORY (${sorted.size})",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )

        sorted.forEach { stmt ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stmt.stockistName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Stock Date: ${stmt.statementDate} • Uploaded: ${stmt.uploadDate}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "By ${stmt.uploadedByName} (${stmt.mrName}) • Qty: ${stmt.totalQuantity} • Value: ${formatInrExact(stmt.totalStockValue)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = { onDelete(stmt.id) }, enabled = !isSubmitting) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete stock statement", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                    HorizontalDivider()
                    stmt.items.forEach { item ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = "${item.productCode.ifBlank { item.matchedProductCode }} ${item.productName}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Avail: ${item.availableStock} • ${formatInrExact(item.stockValue)}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OrderHistorySection(
    orders: List<ScannedOrderDocument>,
    isSubmitting: Boolean,
    onDelete: (String) -> Unit
) {
    val sorted = remember(orders) {
        orders.sortedWith(
            compareByDescending<ScannedOrderDocument> { it.orderDate }
                .thenByDescending { it.uploadDate }
        )
    }

    if (sorted.isEmpty()) {
        EmptyStateCard(
            icon = Icons.Filled.ReceiptLong,
            title = "No Order Images Scanned Yet",
            description = "Upload an order sheet image or PDF above to extract quantities, compute order value, and auto-create POB."
        )
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "SCANNED ORDER HISTORY (${sorted.size})",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
        sorted.forEach { doc ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(doc.partyName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.small) {
                                    Text(
                                        text = "POB LINKED",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Order: ${doc.orderDate} • Uploaded: ${doc.uploadDate}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "By ${doc.uploadedByName} (${doc.mrName}) • ${doc.sourceFileName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onDelete(doc.id) }, enabled = !isSubmitting) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete scanned order", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                    HorizontalDivider()
                    doc.items.forEach { item ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = "${item.productName} × ${item.quantity}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = formatInrExact(item.netAmount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Total Order Net Value: ${formatInrExact(doc.totalNetAmount)} (Gross ${formatInrExact(doc.totalGrossAmount)})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
