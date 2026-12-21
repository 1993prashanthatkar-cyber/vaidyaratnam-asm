package com.example.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.MrFilterOption
import com.example.data.model.MrStaff
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.components.DailySecondarySalesChart
import com.example.ui.components.SavingButtonContent
import com.example.ui.components.TargetVsAchievementBarChart
import com.example.ui.components.formatInr
import com.example.ui.components.rememberDebouncedClick
import com.example.ui.components.rememberTapDebouncer
import com.example.util.PdfExportResult
import com.example.viewmodel.DashboardMetrics
import java.util.Locale

@Composable
fun AnalyticsAndPdfScreen(
    userProfile: UserProfile,
    metrics: DashboardMetrics,
    selectedMonth: String,
    selectedMrFilter: MrFilterOption,
    lastPdfExport: PdfExportResult?,
    isGeneratingPdf: Boolean,
    onChangeMonth: (String) -> Unit,
    onSelectMrFilter: (MrFilterOption) -> Unit,
    onGeneratePdf: () -> Unit,
    onOpenPdf: (PdfExportResult) -> Unit,
    onSharePdf: (PdfExportResult) -> Unit,
    modifier: Modifier = Modifier
) {
    val isAdmin = UserRole.fromString(userProfile.role) == UserRole.ASM
    val pdfActionDebouncer = rememberTapDebouncer(debounceMillis = 500L)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Analytics & PDF Reports",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Monthly Target vs Achievement, Secondary Sales & Printable PDF",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Reporting Period",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        MonthSelectorRow(monthKey = selectedMonth, onChangeMonth = onChangeMonth)
                    }
                }
            }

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
                                onClick = rememberDebouncedClick(debounceMillis = 300L) {
                                    onSelectMrFilter(option)
                                },
                                label = { Text(option.label) }
                            )
                        }
                    }
                }
            }

            // PDF Export Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.PictureAsPdf,
                                contentDescription = "PDF Report",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Download PDF Sales Report",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Includes Target vs Achievement, Daily Secondary Sales, POB (20% Disc.) & Doctor Visits for ${if (isAdmin) selectedMrFilter.label else userProfile.name}.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Button(
                            onClick = rememberDebouncedClick(
                                debouncer = pdfActionDebouncer,
                                enabled = !isGeneratingPdf,
                                onClick = onGeneratePdf
                            ),
                            enabled = !isGeneratingPdf,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("generate_pdf_button")
                        ) {
                            if (isGeneratingPdf) {
                                SavingButtonContent(
                                    label = "Generating PDF...",
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Generate & Download PDF")
                            }
                        }

                        if (lastPdfExport != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = lastPdfExport.savedLocationLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedButton(
                                            onClick = rememberDebouncedClick(debouncer = pdfActionDebouncer) {
                                                onOpenPdf(lastPdfExport)
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Open PDF")
                                        }
                                        OutlinedButton(
                                            onClick = rememberDebouncedClick(debouncer = pdfActionDebouncer) {
                                                onSharePdf(lastPdfExport)
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Share")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Target vs Achievement Chart
            item {
                val chartItems = when {
                    !isAdmin -> {
                        val mr = MrStaff.fromId(userProfile.mrId)
                        listOf(if (mr == MrStaff.DAYANAND) metrics.dayanandSummary else metrics.sureshSummary)
                    }
                    selectedMrFilter == MrFilterOption.DAYANAND -> listOf(metrics.dayanandSummary)
                    selectedMrFilter == MrFilterOption.SURESH -> listOf(metrics.sureshSummary)
                    else -> listOf(metrics.dayanandSummary, metrics.sureshSummary)
                }
                TargetVsAchievementBarChart(items = chartItems)
            }

            // Daily Secondary Sales Chart
            item {
                DailySecondarySalesChart(dailySeries = metrics.dailySalesSeries)
            }

            // Comparison Table Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Performance Summary Table",
                            style = MaterialTheme.typography.titleMedium
                        )
                        HorizontalDivider()

                        val rows = if (!isAdmin) {
                            val mr = MrStaff.fromId(userProfile.mrId)
                            listOf(if (mr == MrStaff.DAYANAND) metrics.dayanandSummary else metrics.sureshSummary)
                        } else {
                            listOf(metrics.dayanandSummary, metrics.sureshSummary)
                        }

                        rows.forEach { s ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = s.mrStaff.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = MaterialTheme.shapes.small
                                    ) {
                                        Text(
                                            text = "${String.format(Locale.US, "%.1f%%", s.secondaryAchievementPercent)} Achieved",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text("Target", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(formatInr(s.secondaryTarget), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    }
                                    Column {
                                        Text("Achieved", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(formatInr(s.secondarySales), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                                    }
                                    Column {
                                        Text("Pending", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = if (s.pendingSecondaryTarget > 0) formatInr(s.pendingSecondaryTarget) else "₹0 (Met)",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (s.pendingSecondaryTarget > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Column {
                                        Text("POB Net", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(formatInr(s.pobTotal), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.tertiary)
                                    }
                                }
                            }
                            HorizontalDivider()
                        }

                        if (isAdmin) {
                            val combinedTarget = metrics.dayanandSummary.secondaryTarget + metrics.sureshSummary.secondaryTarget
                            val combinedAchieved = metrics.dayanandSummary.secondarySales + metrics.sureshSummary.secondarySales
                            val combinedPending = (combinedTarget - combinedAchieved).coerceAtLeast(0.0)
                            val combinedPct = if (combinedTarget > 0) (combinedAchieved / combinedTarget) * 100.0 else 0.0
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Combined Team Total", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = String.format(Locale.US, "%.1f%% Achieved", combinedPct),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "Target: ${formatInr(combinedTarget)} • Achieved: ${formatInr(combinedAchieved)} • Pending: ${formatInr(combinedPending)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
