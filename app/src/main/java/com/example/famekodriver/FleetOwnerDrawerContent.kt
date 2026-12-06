package com.example.famekodriver

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import coil.compose.AsyncImage
import com.example.famekodriver.core.data.SessionManager
import com.example.famekodriver.core.data.repository.DriverRepository

@Composable
fun FleetOwnerDrawerContent(
    currentTab: String,
    onSelectTab: (String) -> Unit,
    onNavigateToProfile: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onLogout: () -> Unit = {}
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    val repository = remember { DriverRepository.getInstance() }
    val ownerId = sessionManager.getDriverId() ?: ""

    var ownerName by remember { mutableStateOf(sessionManager.getDriverName() ?: "Fleet Partner") }
    var companyName by remember { mutableStateOf(sessionManager.getCompanyName() ?: "Fameko Fleet Services") }
    var profilePicUrl by remember { mutableStateOf<String?>(sessionManager.getProfilePicture()) }

    LaunchedEffect(Unit) {
        if (ownerId.isNotEmpty()) {
            repository.getDriverProfile(ownerId, "OWNER").onSuccess { profile ->
                if (profile["success"] == true) {
                    profilePicUrl = profile["profile_picture"]?.toString()
                    ownerName = profile["name"]?.toString()?.ifEmpty { ownerName } ?: ownerName
                    companyName = profile["company_name"]?.toString()?.ifEmpty { companyName } ?: companyName
                }
            }
        }
    }

    val initials = ownerName.split(" ").mapNotNull { it.firstOrNull() }.take(2).joinToString("").uppercase().ifEmpty { "FO" }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1. Drawer Header - Fameko Fleet Branding & Profile Card
        Surface(
            color = Color(0xFF1D4ED8),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.DirectionsCar,
                            contentDescription = "Logo",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Fameko Fleet",
                            fontWeight = FontWeight.Black,
                            fontSize = 20.sp,
                            color = Color.White
                        )
                    }

                    Surface(
                        color = Color.White.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "ENTERPRISE",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                // Profile Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateToProfile() }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        ) {
                            if (!profilePicUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = profilePicUrl,
                                    contentDescription = ownerName,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    Text(
                                        text = initials,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 18.sp,
                                        color = Color(0xFF1D4ED8)
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ownerName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = Color.White
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = companyName,
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }

                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = "Verified",
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // 2. Menu Navigation Items List
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Category: OPERATIONS
            item {
                Text(
                    text = "OPERATIONS",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF64748B),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            item {
                DrawerMenuItem(
                    label = "Fleet Dashboard",
                    icon = Icons.Default.GridView,
                    isSelected = currentTab == "DASHBOARD",
                    onClick = { onSelectTab("DASHBOARD") }
                )
            }

            item {
                DrawerMenuItem(
                    label = "My Vehicles & Inventory",
                    icon = Icons.Default.DirectionsCar,
                    isSelected = currentTab == "INVENTORY",
                    onClick = { onSelectTab("INVENTORY") }
                )
            }

            item {
                DrawerMenuItem(
                    label = "Booking Requests",
                    icon = Icons.Default.Inbox,
                    isSelected = currentTab == "REQUESTS",
                    onClick = { onSelectTab("REQUESTS") }
                )
            }

            item {
                DrawerMenuItem(
                    label = "Confirmed Handovers",
                    icon = Icons.Default.EventAvailable,
                    isSelected = currentTab == "CONFIRMED_BOOKINGS",
                    onClick = { onSelectTab("CONFIRMED_BOOKINGS") }
                )
            }

            item {
                DrawerMenuItem(
                    label = "Active Rentals",
                    icon = Icons.Default.VpnKey,
                    isSelected = currentTab == "ACTIVE_RENTALS",
                    onClick = { onSelectTab("ACTIVE_RENTALS") }
                )
            }

            item {
                DrawerMenuItem(
                    label = "Expected Returns",
                    icon = Icons.AutoMirrored.Filled.AssignmentReturn,
                    isSelected = currentTab == "EXPECTED_RETURNS",
                    onClick = { onSelectTab("EXPECTED_RETURNS") }
                )
            }

            item {
                DrawerMenuItem(
                    label = "Rental History",
                    icon = Icons.Default.History,
                    isSelected = currentTab == "RENTAL_HISTORY",
                    onClick = { onSelectTab("RENTAL_HISTORY") }
                )
            }

            // Category: FINANCIALS & SYSTEM
            item {
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = Color(0xFFF1F5F9))
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "FINANCIALS & SYSTEM",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF64748B),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            item {
                DrawerMenuItem(
                    label = "Rental Earnings",
                    icon = Icons.Default.Payments,
                    isSelected = currentTab == "EARNINGS",
                    onClick = { onSelectTab("EARNINGS") }
                )
            }

            item {
                DrawerMenuItem(
                    label = "Notifications & Alerts",
                    icon = Icons.Default.NotificationsNone,
                    isSelected = currentTab == "NOTIFICATIONS",
                    onClick = { onSelectTab("NOTIFICATIONS") }
                )
            }

            item {
                DrawerMenuItem(
                    label = "System UI Reference",
                    icon = Icons.Default.Layers,
                    isSelected = currentTab == "UI_STATES",
                    onClick = { onSelectTab("UI_STATES") }
                )
            }

            // Category: ACCOUNT & SUPPORT
            item {
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = Color(0xFFF1F5F9))
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "ACCOUNT & SUPPORT",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF64748B),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            item {
                DrawerMenuItem(
                    label = "My Profile",
                    icon = Icons.Default.Person,
                    isSelected = false,
                    onClick = { onNavigateToProfile() }
                )
            }

            item {
                DrawerMenuItem(
                    label = "Fleet Settings",
                    icon = Icons.Default.Settings,
                    isSelected = currentTab == "SETTINGS",
                    onClick = { onSelectTab("SETTINGS") }
                )
            }

            item {
                DrawerMenuItem(
                    label = "Fleet Support (24/7)",
                    icon = Icons.Default.HeadsetMic,
                    isSelected = false,
                    onClick = {
                        val intent = Intent(Intent.ACTION_DIAL, "tel:0241234567".toUri())
                        context.startActivity(intent)
                    }
                )
            }

            item {
                Spacer(Modifier.height(8.dp))
                DrawerMenuItem(
                    label = "Sign Out",
                    icon = Icons.AutoMirrored.Filled.Logout,
                    isSelected = false,
                    iconTint = Color(0xFFDC2626),
                    textColor = Color(0xFFDC2626),
                    onClick = {
                        onLogout()
                    }
                )
            }
        }
    }
}

@Composable
fun DrawerMenuItem(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    iconTint: Color = if (isSelected) Color(0xFF1D4ED8) else Color(0xFF475569),
    textColor: Color = if (isSelected) Color(0xFF1D4ED8) else Color(0xFF0F172A),
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) Color(0xFFEFF6FF) else Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )

            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = textColor
            )
        }
    }
}
