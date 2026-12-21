package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import com.example.data.model.MrStaff
import com.example.data.model.Stockist

@Composable
fun StockistsScreen(
    isAdmin: Boolean,
    assignedMr: MrStaff,
    stockists: List<Stockist>,
    onSaveStockist: (
        existingId: String?,
        mrStaff: MrStaff,
        stockistName: String,
        ownerName: String,
        mobile: String,
        address: String,
        status: String,
        onError: (String) -> Unit,
        onComplete: () -> Unit
    ) -> Unit,
    onOpenStockForStockist: (Stockist) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var mrFilter by remember { mutableStateOf<MrStaff?>(if (isAdmin) null else assignedMr) }
    var showDialog by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Stockist?>(null) }

    val filtered = remember(stockists, search, mrFilter) {
        stockists.filter { st ->
            val mrOk = mrFilter == null || st.mrId == mrFilter?.id
            val q = search.trim().lowercase()
            val qOk = q.isEmpty() ||
                st.stockistName.lowercase().contains(q) ||
                st.ownerName.lowercase().contains(q) ||
                st.mobile.contains(q)
            mrOk && qOk
        }.sortedBy { it.stockistName }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editing = null
                    showDialog = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_stockist_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Stockist")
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
                text = "MR-Wise Stockists",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${filtered.size} stockist(s) • Duplicate prevention enabled",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                label = { Text("Search stockist, owner, or mobile") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("stockist_search_input")
            )

            if (isAdmin) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mrFilter == null,
                        onClick = { mrFilter = null },
                        label = { Text("All MRs") }
                    )
                    MrStaff.entries.forEach { mr ->
                        FilterChip(
                            selected = mrFilter == mr,
                            onClick = { mrFilter = mr },
                            label = { Text(mr.displayName.substringBefore(" ")) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            if (filtered.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.Store, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(8.dp))
                        Text("No stockists added yet", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Tap + to add a stockist profile.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { it.id }) { st ->
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("stockist_card_${st.id}"),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = st.stockistName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "Owner: ${st.ownerName} • MR: ${st.mrName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Surface(
                                        color = if (st.isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = if (st.isActive) "Active" else "Inactive",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (st.isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Phone, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                    Spacer(Modifier.width(4.dp))
                                    Text(st.mobile, style = MaterialTheme.typography.bodySmall)
                                }
                                if (st.address.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                        Spacer(Modifier.width(4.dp))
                                        Text(st.address, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(onClick = { onOpenStockForStockist(st) }) {
                                        Text("View Stock Statement")
                                    }
                                    IconButton(
                                        onClick = {
                                            editing = st
                                            showDialog = true
                                        }
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit Stockist")
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(72.dp)) }
                }
            }
        }
    }

    if (showDialog) {
        StockistEditorDialog(
            isAdmin = isAdmin,
            defaultMr = editing?.let { MrStaff.fromId(it.mrId) } ?: assignedMr,
            existing = editing,
            onDismiss = { showDialog = false },
            onSave = { mr, name, owner, mobile, addr, status, onError, onDone ->
                onSaveStockist(editing?.id, mr, name, owner, mobile, addr, status, onError) {
                    onDone()
                    showDialog = false
                }
            }
        )
    }
}

@Composable
private fun StockistEditorDialog(
    isAdmin: Boolean,
    defaultMr: MrStaff,
    existing: Stockist?,
    onDismiss: () -> Unit,
    onSave: (
        MrStaff,
        String,
        String,
        String,
        String,
        String,
        onError: (String) -> Unit,
        onDone: () -> Unit
    ) -> Unit
) {
    var selectedMr by remember { mutableStateOf(defaultMr) }
    var name by remember { mutableStateOf(existing?.stockistName.orEmpty()) }
    var owner by remember { mutableStateOf(existing?.ownerName.orEmpty()) }
    var mobile by remember { mutableStateOf(existing?.mobile.orEmpty()) }
    var address by remember { mutableStateOf(existing?.address.orEmpty()) }
    var isActive by remember { mutableStateOf(existing?.isActive ?: true) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(if (existing == null) "Add Stockist" else "Edit Stockist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isAdmin) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MrStaff.entries.forEach { mr ->
                            FilterChip(
                                selected = selectedMr == mr,
                                onClick = {
                                    selectedMr = mr
                                    errorMessage = null
                                },
                                enabled = !isSaving,
                                label = { Text(mr.displayName.substringBefore(" ")) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorMessage = null
                    },
                    enabled = !isSaving,
                    label = { Text("Stockist Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("stockist_name_input")
                )
                OutlinedTextField(
                    value = owner,
                    onValueChange = {
                        owner = it
                        errorMessage = null
                    },
                    enabled = !isSaving,
                    label = { Text("Owner Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("stockist_owner_input")
                )
                OutlinedTextField(
                    value = mobile,
                    onValueChange = {
                        mobile = it.filter { ch -> ch.isDigit() || ch == '+' }.take(13)
                        errorMessage = null
                    },
                    enabled = !isSaving,
                    label = { Text("Mobile Number *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("stockist_mobile_input")
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    enabled = !isSaving,
                    label = { Text("Address") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isActive,
                        onClick = { isActive = true },
                        enabled = !isSaving,
                        label = { Text("Active") }
                    )
                    FilterChip(
                        selected = !isActive,
                        onClick = { isActive = false },
                        enabled = !isSaving,
                        label = { Text("Inactive") }
                    )
                }
                errorMessage?.let { errText ->
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().testTag("stockist_error_banner")
                    ) {
                        Text(
                            text = errText,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    val cleanName = name.trim()
                    val cleanOwner = owner.trim()
                    val cleanMobile = mobile.trim()
                    val digits = cleanMobile.count { it.isDigit() }
                    when {
                        cleanName.length < 2 -> errorMessage = "Enter a valid stockist name (at least 2 characters)."
                        cleanOwner.length < 2 -> errorMessage = "Owner name is required (at least 2 characters)."
                        digits < 10 -> errorMessage = "Enter a valid 10-digit mobile number."
                        else -> {
                            errorMessage = null
                            isSaving = true
                            onSave(
                                selectedMr,
                                cleanName,
                                cleanOwner,
                                cleanMobile,
                                address.trim(),
                                if (isActive) "ACTIVE" else "INACTIVE",
                                { err ->
                                    isSaving = false
                                    errorMessage = err
                                },
                                {
                                    isSaving = false
                                    errorMessage = null
                                }
                            )
                        }
                    }
                },
                modifier = Modifier.testTag("save_stockist_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Saving...")
                } else {
                    Text("Save")
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) { Text("Cancel") }
        }
    )
}
