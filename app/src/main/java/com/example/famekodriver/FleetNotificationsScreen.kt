package com.example.famekodriver

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FleetNotificationsScreen(
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    var selectedFilter by remember { mutableStateOf("All") }

    val notifications = remember {
        listOf(
            mapOf(
                "title" to "New Booking Request",
                "text" to "Kwame Boateng requested 2023 Toyota RAV4 XLE for 3 days.",
                "type" to "Pending Action",
                "time" to "2 mins ago",
                "is_unread" to true
            ),
            mapOf(
                "title" to "Booking Approved",
                "text" to "#FMK-84920 confirmed. Cash payment due at vehicle handover.",
                "type" to "Confirmed",
                "time" to "18 mins ago",
                "is_unread" to true
            ),
            mapOf(
                "title" to "Booking Rejected",
                "text" to "Request #FMK-84915 for 2022 Hyundai Tucson was declined due to scheduled maintenance.",
                "type" to "Declined",
                "time" to "1 hr ago",
                "is_unread" to false
            ),
            mapOf(
                "title" to "Upcoming Handover",
                "text" to "Today 10:00 AM at East Legon — A&C Mall pickup point for #FMK-84920.",
                "type" to "Upcoming Handover",
                "time" to "2 hrs ago",
                "is_unread" to true
            ),
            mapOf(
                "title" to "Rental Activated",
                "text" to "#FMK-84920 is now ACTIVE. Vehicle handover checklist signed by renter.",
                "type" to "Active",
                "time" to "3 hrs ago",
                "is_unread" to false
            ),
            mapOf(
                "title" to "Upcoming Vehicle Return",
                "text" to "2021 Honda CR-V due in 2h at Kotoka Airport Terminal 3.",
                "type" to "Due Soon",
                "time" to "4 hrs ago",
                "is_unread" to false
            ),
            mapOf(
                "title" to "Return Completed",
                "text" to "2020 Toyota Corolla (#FMK-84890) returned in good condition. Earnings settled.",
                "type" to "Completed",
                "time" to "Yesterday",
                "is_unread" to false
            ),
            mapOf(
                "title" to "Booking Cancelled",
                "text" to "Ama Serwaa cancelled booking #FMK-84877 prior to pickup window.",
                "type" to "Cancelled",
                "time" to "Yesterday",
                "is_unread" to false
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header Bar
            Surface(
                color = Color.White,
                modifier = Modifier.fillMaxWidth(),
                shadowElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color(0xFF0F172A)
                        )
                    }

                    Text(
                        text = "Rental Notifications",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = Color(0xFF0F172A)
                    )

                    TextButton(onClick = {
                        Toast.makeText(context, "All notifications marked as read", Toast.LENGTH_SHORT).show()
                    }) {
                        Text("Mark all read", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8))
                    }
                }
            }

            // Scrollable Content
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Filter Chips Row
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val filters = listOf("All 8", "Requests", "Handover & Active", "Returns & Completed")
                        items(filters) { filterLabel ->
                            val isSelected = (selectedFilter == "All" && filterLabel.startsWith("All")) || selectedFilter == filterLabel

                            Surface(
                                onClick = { selectedFilter = if (filterLabel.startsWith("All")) "All" else filterLabel },
                                shape = RoundedCornerShape(20.dp),
                                color = if (isSelected) Color(0xFF1D4ED8) else Color.White,
                                border = if (isSelected) null else BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                shadowElevation = if (isSelected) 2.dp else 0.dp
                            ) {
                                Text(
                                    text = filterLabel,
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else Color(0xFF334155)
                                )
                            }
                        }
                    }
                }

                // Notifications List
                items(notifications) { item ->
                    val title = item["title"]?.toString() ?: ""
                    val text = item["text"]?.toString() ?: ""
                    val type = item["type"]?.toString() ?: ""
                    val time = item["time"]?.toString() ?: ""
                    val isUnread = item["is_unread"] as? Boolean ?: false

                    val (icon, iconBg, badgeBg, badgeColor) = when (type) {
                        "Pending Action" -> Quadruple(Icons.Default.NotificationsActive, Color(0xFFFFEDD5), Color(0xFFFFEDD5), Color(0xFFC2410C))
                        "Confirmed" -> Quadruple(Icons.Default.CheckCircle, Color(0xFFEFF6FF), Color(0xFFEFF6FF), Color(0xFF1D4ED8))
                        "Declined" -> Quadruple(Icons.Default.Cancel, Color(0xFFFEE2E2), Color(0xFFFEE2E2), Color(0xFFB91C1C))
                        "Upcoming Handover" -> Quadruple(Icons.Default.Schedule, Color(0xFFEFF6FF), Color(0xFFEFF6FF), Color(0xFF1D4ED8))
                        "Active" -> Quadruple(Icons.Default.VpnKey, Color(0xFFEFF6FF), Color(0xFFEFF6FF), Color(0xFF1D4ED8))
                        "Due Soon" -> Quadruple(Icons.Default.AssignmentReturn, Color(0xFFFFEDD5), Color(0xFFFFEDD5), Color(0xFFC2410C))
                        "Completed" -> Quadruple(Icons.Default.CheckCircle, Color(0xFFEFF6FF), Color(0xFFEFF6FF), Color(0xFF1D4ED8))
                        else -> Quadruple(Icons.Default.EventBusy, Color(0xFFFEE2E2), Color(0xFFFEE2E2), Color(0xFFB91C1C))
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Surface(shape = RoundedCornerShape(12.dp), color = iconBg, modifier = Modifier.size(42.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(icon, null, tint = badgeColor, modifier = Modifier.size(20.dp))
                                }
                            }

                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(color = badgeBg, shape = RoundedCornerShape(6.dp)) {
                                        Text("• $type", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = badgeColor, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(time, fontSize = 11.sp, color = Color(0xFF64748B))
                                        if (isUnread) {
                                            Box(modifier = Modifier.size(8.dp).background(Color(0xFF1D4ED8), CircleShape))
                                        }
                                    }
                                }

                                Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                Text(text, fontSize = 12.sp, color = Color(0xFF475569), lineHeight = 16.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
