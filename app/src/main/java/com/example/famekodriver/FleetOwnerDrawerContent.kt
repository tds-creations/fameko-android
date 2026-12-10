package com.example.famekodriver

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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

@Composable
fun FleetOwnerDrawerContent(
    currentTab: String,
    unreadCount: Int = 0,
    onSelectTab: (String) -> Unit,
    onLogout: () -> Unit,
    onNavigateToProfile: () -> Unit = {},
    profileName: String = "Fameko Fleet Owner",
    profileRole: String = "Verified Fleet Owner",
    profileImage: String = ""
) {
    val context = LocalContext.current

    ModalDrawerSheet(
        drawerContainerColor = Color.White,
        modifier = Modifier.width(310.dp)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Fleet Owner Profile Header
            item {
                Surface(
                    color = Color(0xFFF8FAFC),
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .clickable { onNavigateToProfile() }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (profileImage.isNotEmpty()) {
                            AsyncImage(
                                model = profileImage,
                                contentDescription = "Profile",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .border(2.dp, Color(0xFF1D4ED8), CircleShape)
                            )
                        } else {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFF1D4ED8),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.DirectionsCar,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profileName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = Color(0xFF0F172A)
                            )
                            Spacer(Modifier.height(2.dp))
                            Surface(
                                color = Color(0xFFEFF6FF),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "• $profileRole",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1D4ED8),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Category: MAIN MANAGEMENT
            item {
                Text(
                    text = "FLEET MANAGEMENT",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF64748B),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            item {
                DrawerMenuItem(
                    label = "Rental Dashboard",
                    icon = Icons.Default.Dashboard,
                    isSelected = currentTab == "DASHBOARD",
                    onClick = { onSelectTab("DASHBOARD") }
                )
            }

            item {
                DrawerMenuItem(
                    label = "Fleet Vehicle Inventory",
                    icon = Icons.Default.DirectionsCar,
                    isSelected = currentTab == "INVENTORY",
                    onClick = { onSelectTab("INVENTORY") }
                )
            }

            item {
                DrawerMenuItem(
                    label = "Booking Requests",
                    icon = Icons.Default.Assignment,
                    isSelected = currentTab == "REQUESTS",
                    onClick = { onSelectTab("REQUESTS") }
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
                    label = "Expected Vehicle Returns",
                    icon = Icons.Default.Event,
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
                    badgeCount = unreadCount,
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
    badgeCount: Int = 0,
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
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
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

            if (badgeCount > 0) {
                Surface(
                    color = Color(0xFFEF4444),
                    shape = CircleShape
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}
