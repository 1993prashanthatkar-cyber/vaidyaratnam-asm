package com.example.ui.screens.inventory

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.MainStockItem
import com.example.data.model.StockLedgerEntry
import com.example.data.model.StockTransactionType
import com.example.data.model.UiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.rememberDebouncedClick

private fun simpleLedgerTypeLabel(type: StockTransactionType): String = when (type) {
    StockTransactionType.OPENING_STOCK -> "Opening"
    StockTransactionType.COMPANY_PURCHASE -> "Purchase"
    StockTransactionType.POB_DEDUCTION -> "POB Deduction"
    StockTransactionType.POB_REVERSAL -> "POB Return"
    StockTransactionType.STOCK_ADJUSTMENT -> "Adjustment"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockLedgerTab(
    ledgerState: UiState<List<StockLedgerEntry>>,
    mainStockItems: List<MainStockItem>
) {
    var selectedType by rememberSaveable { mutableStateOf<StockTransactionType?>(null) }
    var selectedProductCode by rememberSaveable { mutableStateOf<String?>(null) }
    var productMenuExpanded by remember { mutableStateOf(false) }

    val selectedProductLabel = remember(selectedProductCode, mainStockItems) {
        if (selectedProductCode == null) "All Products"
        else mainStockItems.firstOrNull { it.productCode == selectedProductCode }?.productName ?: selectedProductCode!!
    }

    val orderedChipTypes = remember {
        listOf(
            StockTransactionType.COMPANY_PURCHASE,
            StockTransactionType.POB_DEDUCTION,
            StockTransactionType.STOCK_ADJUSTMENT,
            StockTransactionType.POB_REVERSAL,
            StockTransactionType.OPENING_STOCK
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        when (ledgerState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                EmptyStateCard(
                    icon = Icons.Filled.History,
                    title = "Could Not Load Ledger",
                    description = ledgerState.message
                )
            }
            is UiState.Success -> {
                val sorted = remember(ledgerState.data, selectedType, selectedProductCode) {
                    ledgerState.data
                        .filter { selectedType == null || it.transactionType == selectedType?.name }
                        .filter { selectedProductCode == null || it.productCode == selectedProductCode }
                        .sortedWith(
                            compareByDescending<StockLedgerEntry> { it.transactionDate }
                                .thenByDescending { it.createdAt?.seconds ?: 0L }
                        )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExposedDropdownMenuBox(
                                expanded = productMenuExpanded,
                                onExpandedChange = { productMenuExpanded = !productMenuExpanded }
                            ) {
                                OutlinedTextField(
                                    value = selectedProductLabel,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Select Product") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = productMenuExpanded) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor()
                                        .testTag("ledger_product_selector")
                                )
                                ExposedDropdownMenu(
                                    expanded = productMenuExpanded,
                                    onDismissRequest = { productMenuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("All Products") },
                                        onClick = {
                                            selectedProductCode = null
                                            productMenuExpanded = false
                                        }
                                    )
                                    mainStockItems.sortedBy { it.productName }.forEach { stock ->
                                        DropdownMenuItem(
                                            text = { Text(stock.productName) },
                                            onClick = {
                                                selectedProductCode = stock.productCode
                                                productMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = selectedType == null,
                                    onClick = rememberDebouncedClick(debounceMillis = 200L) { selectedType = null },
                                    label = { Text("All") },
                                    modifier = Modifier.testTag("ledger_filter_all")
                                )
                                orderedChipTypes.forEach { type ->
                                    FilterChip(
                                        selected = selectedType == type,
                                        onClick = rememberDebouncedClick(debounceMillis = 200L) { selectedType = type },
                                        label = { Text(simpleLedgerTypeLabel(type)) },
                                        modifier = Modifier.testTag("ledger_filter_${type.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }

                    if (sorted.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.History,
                                title = "No History Yet",
                                description = "Purchases, POB deductions, and stock adjustments will show here automatically."
                            )
                        }
                    } else {
                        items(sorted, key = { it.id }) { entry ->
                            StockLedgerEntryCard(entry = entry)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StockLedgerEntryCard(entry: StockLedgerEntry) {
    val type = StockTransactionType.fromString(entry.transactionType)
    val isPositive = entry.quantityChange > 0L
    val isNegative = entry.quantityChange < 0L

    val badgeColor = when (type) {
        StockTransactionType.OPENING_STOCK -> MaterialTheme.colorScheme.secondaryContainer
        StockTransactionType.COMPANY_PURCHASE -> MaterialTheme.colorScheme.primaryContainer
        StockTransactionType.POB_DEDUCTION -> MaterialTheme.colorScheme.errorContainer
        StockTransactionType.POB_REVERSAL -> MaterialTheme.colorScheme.tertiaryContainer
        StockTransactionType.STOCK_ADJUSTMENT -> MaterialTheme.colorScheme.surfaceVariant
    }
    val badgeTextColor = when (type) {
        StockTransactionType.OPENING_STOCK -> MaterialTheme.colorScheme.onSecondaryContainer
        StockTransactionType.COMPANY_PURCHASE -> MaterialTheme.colorScheme.onPrimaryContainer
        StockTransactionType.POB_DEDUCTION -> MaterialTheme.colorScheme.onErrorContainer
        StockTransactionType.POB_REVERSAL -> MaterialTheme.colorScheme.onTertiaryContainer
        StockTransactionType.STOCK_ADJUSTMENT -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val deltaColor = when {
        isPositive -> MaterialTheme.colorScheme.primary
        isNegative -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val deltaPrefix = if (isPositive) "+" else ""

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stock_ledger_card_${entry.id}"),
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
                Surface(color = badgeColor, shape = MaterialTheme.shapes.small) {
                    Text(
                        text = simpleLedgerTypeLabel(type),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeTextColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = entry.transactionDate,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.productName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (entry.partyOrSupplierName.isNotBlank()) {
                        Text(
                            text = entry.partyOrSupplierName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = when {
                            isPositive -> Icons.Filled.ArrowUpward
                            isNegative -> Icons.Filled.ArrowDownward
                            else -> Icons.Filled.Tune
                        },
                        contentDescription = null,
                        tint = deltaColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "$deltaPrefix${entry.quantityChange}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = deltaColor
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (entry.freeQtyIncluded > 0L) {
                        "Opening: ${entry.openingBalance} (Free: +${entry.freeQtyIncluded})"
                    } else {
                        "Opening: ${entry.openingBalance}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Closing Stock: ${entry.closingBalance}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
