package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DailyReport
import com.example.data.model.MrStaff
import com.example.ui.components.DailySecondarySalesChart
import com.example.ui.components.TargetVsAchievementBarChart
import com.example.ui.components.formatCompactInr
import com.example.ui.components.formatInr
import com.example.ui.theme.VaidyaInfoBlue
import com.example.ui.theme.VaidyaInfoContainer
import com.example.ui.theme.VaidyaRedDark
import com.example.ui.theme.VaidyaSuccessContainer
import com.example.ui.theme.VaidyaSuccessGreen
import com.example.ui.theme.VaidyaWarningAmber
import com.example.ui.theme.VaidyaWarningContainer
import com.example.viewmodel.MrPerformanceSummary
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class DashboardQuickTile(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val tint: Color,
    val containerColor: Color,
    val badgeCount: Int = 0,
    val onClick: () -> Unit
)

data class DashboardPendingTask(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val onClick: () -> Unit
)

private enum class AnalyticsPeriod(val label: String) {
    TODAY("Today"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
}

@Composable
fun VaidyaratnamTopHeader(
    userName: String,
    roleLabel: String,
    territoryLabel: String,
    selectedMonth: String,
    isAdmin: Boolean,
    isGeneratingPdf: Boolean,
    isSubmitting: Boolean,
    notificationCount: Int,
    onChangeMonth: (String) -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTeamSettings: () -> Unit,
    onDownloadPdf: () -> Unit,
    onSignOut: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val gradientColors = listOf(primary, VaidyaRedDark)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard_brand_header"),
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(gradientColors))
                .drawBehind {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.08f),
                        radius = size.maxDimension * 0.42f,
                        center = Offset(size.width * 0.94f, size.height * 0.10f)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.05f),
                        radius = size.maxDimension * 0.28f,
                        center = Offset(size.width * 0.72f, size.height * 1.05f)
                    )
                }
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White,
                            border = BorderStroke(2.dp, Color.White.copy(alpha = 0.8f)),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.vaidyaratnam_icon_fg),
                                contentDescription = "Vaidyaratnam Logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.clip(CircleShape)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "VAIDYARATNAM",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White.copy(alpha = 0.92f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = userName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = roleLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.82f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            IconButton(
                                onClick = onOpenNotifications,
                                modifier = Modifier.testTag("dashboard_notifications_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Notifications,
                                    contentDescription = "Notifications & Pending Tasks",
                                    tint = Color.White
                                )
                            }
                            if (notificationCount > 0) {
                                Surface(
                                    color = MaterialTheme.colorScheme.tertiary,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .offset(x = (-6).dp, y = 6.dp)
                                ) {
                                    Text(
                                        text = if (notificationCount > 99) "99+" else "$notificationCount",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("dashboard_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = "Settings",
                                tint = Color.White
                            )
                        }
                    }
                }

                Text(
                    text = territoryLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MonthSelectorRow(
                        monthKey = selectedMonth,
                        onChangeMonth = onChangeMonth
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isAdmin) {
                        HeaderUtilityPill(
                            label = "MR Targets",
                            icon = Icons.Filled.ManageAccounts,
                            enabled = !isSubmitting,
                            testTag = "team_settings_icon_button",
                            onClick = onOpenTeamSettings,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HeaderUtilityPill(
                        label = "PDF Report",
                        icon = Icons.Filled.PictureAsPdf,
                        enabled = !isGeneratingPdf,
                        isLoading = isGeneratingPdf,
                        testTag = "dashboard_pdf_button",
                        onClick = onDownloadPdf,
                        modifier = Modifier.weight(1f)
                    )
                    HeaderUtilityPill(
                        label = "Sign Out",
                        icon = Icons.AutoMirrored.Filled.Logout,
                        enabled = true,
                        testTag = "sign_out_button",
                        onClick = onSignOut,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderUtilityPill(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false
) {
    Surface(
        color = Color.White.copy(alpha = 0.16f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = Color.White,
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SalesSummaryQuadGrid(
    scopeTitle: String,
    targetAmount: Double,
    achievedAmount: Double,
    pendingAmount: Double,
    exceededAmount: Double,
    achievementPercent: Double,
    isAdmin: Boolean,
    onConfigureTargets: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("target_achievement_summary_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Sales Summary",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = scopeTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isAdmin) {
                IconButton(
                    onClick = onConfigureTargets,
                    modifier = Modifier.testTag("dashboard_configure_targets_button")
                ) {
                    Icon(
                        Icons.Filled.TrackChanges,
                        contentDescription = "Configure Monthly Targets",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryMetricTile(
                label = "Monthly Target",
                value = formatInr(targetAmount),
                subtitle = "Goal for month",
                icon = Icons.Filled.TrackChanges,
                accentColor = MaterialTheme.colorScheme.primary,
                iconBg = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.weight(1f).testTag("summary_tile_target")
            )
            SummaryMetricTile(
                label = "Achievement",
                value = formatInr(achievedAmount),
                subtitle = "Secondary sales",
                icon = Icons.Filled.TrendingUp,
                accentColor = VaidyaSuccessGreen,
                iconBg = VaidyaSuccessContainer,
                modifier = Modifier.weight(1f).testTag("summary_tile_achievement")
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryMetricTile(
                label = if (exceededAmount > 0.0) "Surplus" else "Pending",
                value = if (exceededAmount > 0.0) "+${formatInr(exceededAmount)}" else formatInr(pendingAmount),
                subtitle = if (exceededAmount > 0.0) "Above target" else "Remaining goal",
                icon = Icons.Filled.Schedule,
                accentColor = if (exceededAmount > 0.0) VaidyaSuccessGreen else VaidyaWarningAmber,
                iconBg = if (exceededAmount > 0.0) VaidyaSuccessContainer else VaidyaWarningContainer,
                modifier = Modifier.weight(1f).testTag("summary_tile_pending")
            )
            SummaryMetricTile(
                label = "Achievement %",
                value = String.format(Locale.US, "%.1f%%", achievementPercent),
                subtitle = "Target completion",
                icon = Icons.Filled.PieChart,
                accentColor = MaterialTheme.colorScheme.primary,
                iconBg = MaterialTheme.colorScheme.primaryContainer,
                progressRatio = (achievementPercent / 100.0).toFloat().coerceIn(0f, 1f),
                modifier = Modifier.weight(1f).testTag("summary_tile_percentage")
            )
        }
    }
}

@Composable
private fun SummaryMetricTile(
    label: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    iconBg: Color,
    modifier: Modifier = Modifier,
    progressRatio: Float? = null
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = label, tint = accentColor, modifier = Modifier.size(18.dp))
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (progressRatio != null) {
                LinearProgressIndicator(
                    progress = { progressRatio },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                    color = accentColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            } else {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun QuickAccessModuleGrid(
    tiles: List<DashboardQuickTile>
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard_quick_access_grid"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Quick Access",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Direct access to all sales & stock modules",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val cols = if (maxWidth >= 560.dp) 4 else 3
            val rows = tiles.chunked(cols)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { rowTiles ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowTiles.forEach { tile ->
                            QuickTileCard(
                                tile = tile,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(cols - rowTiles.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickTileCard(
    tile: DashboardQuickTile,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .height(104.dp)
            .clickable(onClick = tile.onClick)
            .testTag("tile_${tile.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 10.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(contentAlignment = Alignment.TopEnd) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(tile.containerColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = tile.icon,
                            contentDescription = tile.label,
                            tint = tile.tint,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    if (tile.badgeCount > 0) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = CircleShape,
                            modifier = Modifier.offset(x = 4.dp, y = (-4).dp)
                        ) {
                            Text(
                                text = if (tile.badgeCount > 99) "99+" else "${tile.badgeCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = tile.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun PeriodSalesAnalyticsCard(
    reports: List<DailyReport>,
    dailyMonthlySeries: List<Pair<String, Double>>,
    chartItems: List<MrPerformanceSummary>,
    totalMonthlyTarget: Double,
    daysInMonth: Int = 30
) {
    var selectedPeriod by remember { mutableStateOf(AnalyticsPeriod.MONTHLY) }
    val todayIso = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().time)
    }

    val todayReports = remember(reports, todayIso) {
        reports.filter { it.reportDate == todayIso }
    }
    val todaySales = todayReports.sumOf { it.secondarySales }
    val todayPob = todayReports.sumOf { it.pobAmount }
    val todayDrCalls = todayReports.sumOf { it.doctorCalls }
    val todayRetailCalls = todayReports.sumOf { it.retailCalls }
    val dailyRunRateTarget = if (daysInMonth > 0) totalMonthlyTarget / daysInMonth else 0.0

    val weeklySeries = remember(reports) {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val labelSdf = SimpleDateFormat("EEE", Locale.US)
        val cal = Calendar.getInstance()
        val days = (6 downTo 0).map { delta ->
            val c = cal.clone() as Calendar
            c.add(Calendar.DAY_OF_YEAR, -delta)
            val iso = sdf.format(c.time)
            val dayLabel = labelSdf.format(c.time)
            val sum = reports.filter { it.reportDate == iso }.sumOf { it.secondarySales }
            Triple(iso, dayLabel, sum)
        }
        days
    }
    val weeklyTotal = weeklySeries.sumOf { it.third }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard_sales_analytics_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Sales Analytics",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Icon(
                    Icons.Filled.Analytics,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AnalyticsPeriod.entries.forEach { period ->
                    FilterChip(
                        selected = selectedPeriod == period,
                        onClick = { selectedPeriod = period },
                        label = { Text(period.label) },
                        modifier = Modifier.testTag("analytics_period_${period.name.lowercase(Locale.US)}")
                    )
                }
            }

            when (selectedPeriod) {
                AnalyticsPeriod.TODAY -> {
                    val primary = MaterialTheme.colorScheme.primary
                    val track = MaterialTheme.colorScheme.surfaceVariant
                    val pct = if (dailyRunRateTarget > 0) (todaySales / dailyRunRateTarget).toFloat().coerceIn(0f, 1f) else 0f
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MiniAnalyticsCell("Today's Sales", formatInr(todaySales), primary, Modifier.weight(1f))
                        MiniAnalyticsCell("POB Net", formatInr(todayPob), VaidyaInfoBlue, Modifier.weight(1f))
                        MiniAnalyticsCell("Calls (Dr/Ret)", "$todayDrCalls / $todayRetailCalls", VaidyaSuccessGreen, Modifier.weight(1f))
                    }
                    Text(
                        text = "Daily Pace vs Avg Goal (${formatCompactInr(dailyRunRateTarget)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LinearProgressIndicator(
                        progress = { pct },
                        modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
                        color = primary,
                        trackColor = track
                    )
                    if (todayReports.isEmpty()) {
                        Text(
                            text = "No daily reports logged for today ($todayIso) yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                AnalyticsPeriod.WEEKLY -> {
                    val primary = MaterialTheme.colorScheme.primary
                    val grid = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    val maxVal = weeklySeries.maxOfOrNull { it.third }?.coerceAtLeast(1.0) ?: 1.0
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Last 7 Days Secondary Sales", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatInr(weeklyTotal), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = primary)
                    }
                    Canvas(modifier = Modifier.fillMaxWidth().height(140.dp)) {
                        val chartH = size.height - 8f
                        for (i in 0..2) {
                            val y = chartH * (i / 2f)
                            drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                        }
                        val slotW = size.width / weeklySeries.size.coerceAtLeast(1)
                        val barW = (slotW * 0.56f).coerceIn(14f, 46f)
                        weeklySeries.forEachIndexed { idx, (_, _, value) ->
                            val barH = if (value > 0.0) ((value / maxVal).toFloat() * (chartH - 10f)).coerceAtLeast(6f) else 4f
                            val x = idx * slotW + (slotW - barW) / 2f
                            drawRoundRect(
                                color = if (value > 0.0) primary else grid,
                                topLeft = Offset(x, chartH - barH),
                                size = Size(barW, barH),
                                cornerRadius = CornerRadius(8f, 8f)
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        weeklySeries.forEach { (_, dayLabel, valAmt) ->
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(dayLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    if (valAmt > 0) formatCompactInr(valAmt) else "—",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (valAmt > 0) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                AnalyticsPeriod.MONTHLY -> {
                    DailySecondarySalesChart(dailySeries = dailyMonthlySeries)
                    if (chartItems.isNotEmpty()) {
                        TargetVsAchievementBarChart(items = chartItems)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniAnalyticsCell(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun PendingTasksSectionCard(
    tasks: List<DashboardPendingTask>
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard_pending_tasks_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.PendingActions, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Pending Tasks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Surface(
                    color = if (tasks.isEmpty()) VaidyaSuccessContainer else MaterialTheme.colorScheme.primaryContainer,
                    shape = CircleShape
                ) {
                    Text(
                        text = if (tasks.isEmpty()) "0" else "${tasks.size}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (tasks.isEmpty()) VaidyaSuccessGreen else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            if (tasks.isEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = "All caught up", tint = VaidyaSuccessGreen)
                    Text(
                        "All caught up! No pending approvals or overdue reminders.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                tasks.forEachIndexed { idx, task ->
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = task.onClick)
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(task.accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(task.icon, contentDescription = task.title, tint = task.accent, modifier = Modifier.size(20.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(task.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text(task.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("Open", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
fun NotificationsDialog(
    tasks: List<DashboardPendingTask>,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Notifications & Actions")
            }
        },
        text = {
            if (tasks.isEmpty()) {
                Text("No unread alerts. Everything is up to date!", style = MaterialTheme.typography.bodyMedium)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    tasks.forEach { task ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onDismiss()
                                    task.onClick()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(task.icon, contentDescription = task.title, tint = task.accent, modifier = Modifier.size(20.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(task.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    Text(task.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun buildStandardQuickTiles(
    overdueVisitsCount: Int,
    nonMovingCount: Int,
    onOpenNewReport: () -> Unit,
    onOpenDoctorCrm: () -> Unit,
    onOpenNewPob: () -> Unit,
    onOpenMrWiseStockistHubTab: (Int) -> Unit,
    onOpenPrimaryOrders: () -> Unit,
    onOpenStockistStock: () -> Unit,
    onOpenTourProgramme: () -> Unit,
    onOpenReportsCenter: () -> Unit,
    onOpenProductAnalysis: () -> Unit
): List<DashboardQuickTile> {
    val red = MaterialTheme.colorScheme.primary
    val redBg = MaterialTheme.colorScheme.primaryContainer
    return listOf(
        DashboardQuickTile("daily_reporting", "Daily Reporting", Icons.AutoMirrored.Filled.Assignment, red, redBg, onClick = onOpenNewReport),
        DashboardQuickTile("doctor_crm", "Doctor CRM", Icons.Filled.LocalHospital, VaidyaInfoBlue, VaidyaInfoContainer, onClick = onOpenDoctorCrm),
        DashboardQuickTile("pob_entry", "POB Entry", Icons.Filled.ShoppingBag, VaidyaSuccessGreen, VaidyaSuccessContainer, onClick = onOpenNewPob),
        DashboardQuickTile("stockist_mgmt", "Stockist Mgmt", Icons.Filled.Store, red, redBg, onClick = { onOpenMrWiseStockistHubTab(0) }),
        DashboardQuickTile("primary_purchase", "Primary Purchase", Icons.Filled.LocalShipping, VaidyaWarningAmber, VaidyaWarningContainer, onClick = onOpenPrimaryOrders),
        DashboardQuickTile("stock_mgmt", "Stock Mgmt", Icons.Filled.Warehouse, VaidyaInfoBlue, VaidyaInfoContainer, onClick = onOpenStockistStock),
        DashboardQuickTile("purchase_pdf_upload", "Purchase PDF", Icons.Filled.PictureAsPdf, red, redBg, onClick = { onOpenMrWiseStockistHubTab(2) }),
        DashboardQuickTile("stock_statement", "Stock Statement", Icons.Filled.UploadFile, VaidyaSuccessGreen, VaidyaSuccessContainer, onClick = { onOpenMrWiseStockistHubTab(3) }),
        DashboardQuickTile("tour_program", "Tour Program", Icons.Filled.CalendarMonth, VaidyaWarningAmber, VaidyaWarningContainer, onClick = onOpenTourProgramme),
        DashboardQuickTile("reports", "Reports", Icons.Filled.Description, red, redBg, onClick = onOpenReportsCenter),
        DashboardQuickTile("product_analysis", "Moving / Non-Moving", Icons.Filled.TrendingUp, VaidyaInfoBlue, VaidyaInfoContainer, badgeCount = nonMovingCount, onClick = onOpenProductAnalysis),
        DashboardQuickTile("doctor_visits", "Doctor Visits", Icons.Filled.MedicalServices, VaidyaSuccessGreen, VaidyaSuccessContainer, badgeCount = overdueVisitsCount, onClick = onOpenDoctorCrm)
    )
}
