package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DirectionsBike
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.UserProfile
import com.example.data.model.UserRole

private data class SfaHomeAction(
    val title: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

@Composable
internal fun SfaHomeScreen(
    userProfile: UserProfile,
    pendingCount: Int,
    onOpenDailyEntry: () -> Unit,
    onOpenDoctors: () -> Unit,
    onOpenPob: () -> Unit,
    onOpenTour: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenInventory: () -> Unit,
    onOpenStockists: () -> Unit,
    onOpenProducts: () -> Unit,
    onOpenSettings: () -> Unit,
    onDownloadPdf: () -> Unit,
    onSignOut: () -> Unit,
    onOpenMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isAdmin = UserRole.fromString(userProfile.role) == UserRole.ASM
    val navyBlue = Color(0xFF073B70)
    val logoGreen = Color(0xFF075B3C)

    // The eight shortcuts retain the exact approved icons, labels and order.
    val actions = listOf(
        SfaHomeAction("Daily Call Report", Icons.Filled.Assignment, onOpenDailyEntry),
        SfaHomeAction("Tour Plan", Icons.Filled.DirectionsBike, onOpenTour),
        SfaHomeAction("Approval", Icons.Filled.Notifications, onOpenReports),
        SfaHomeAction("Dashboard", Icons.Filled.BarChart, onOpenInventory),
        SfaHomeAction("Doctors/Customers", Icons.Filled.MedicalServices, onOpenDoctors),
        SfaHomeAction("Digital Assets", Icons.Filled.PlayCircleFilled, onOpenScanner),
        SfaHomeAction("Upload my DCR", Icons.Filled.CloudUpload, onOpenDailyEntry),
        SfaHomeAction("More", Icons.Filled.MoreHoriz, onOpenMore)
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(navyBlue)
    ) {
        // Dark-blue top header, with account actions aligned to the right.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(navyBlue)
                .padding(start = 22.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "VAIDYARATNAM",
                modifier = Modifier.weight(1f),
                color = Color.White,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = Color.White)
            }
            IconButton(onClick = onSignOut) {
                Icon(Icons.Filled.Logout, contentDescription = "Sign out", tint = Color.White)
            }
        }

        // White company-logo panel, matching the supplied HiDoctor-style reference.
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(238.dp)
                .padding(horizontal = 1.dp),
            color = Color.White,
            shape = MaterialTheme.shapes.extraSmall
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.vaidyaratnam_icon_fg),
                    contentDescription = "Vaidyaratnam logo",
                    modifier = Modifier.size(112.dp),
                    contentScale = ContentScale.Fit
                )
                Text(
                    text = "Vaidyaratnam®",
                    color = logoGreen,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Oushadhasala Pvt. Ltd.",
                    color = Color(0xFF252525),
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }

        // Lower navy panel contains the user identity, all eight shortcuts and footer.
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(navyBlue)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "${userProfile.name} ( ${if (isAdmin) "ASM Admin" else "Medical Representative"} )",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 16.dp),
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(226.dp),
                userScrollEnabled = false,
                contentPadding = PaddingValues(top = 2.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(actions) { action ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = action.onClick)
                            .padding(vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = navyBlue,
                            border = BorderStroke(2.dp, Color.White),
                            modifier = Modifier.size(66.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = action.icon,
                                    contentDescription = action.title,
                                    tint = Color.White,
                                    modifier = Modifier.size(35.dp)
                                )
                            }
                        }
                        Text(
                            text = action.title,
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.BottomCenter
            ) {
                Text(
                    text = "Vaidyaratnam Oushadhasala Pvt. Ltd.",
                    modifier = Modifier.padding(bottom = 8.dp),
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
