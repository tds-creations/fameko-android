package com.example.famekodriver

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.famekodriver.core.data.SessionManager
import com.example.famekodriver.core.data.repository.RentalRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FleetRentalHistoryScreen(
    onOpenDrawer: () -> Unit = {},
    onBack: () -> Unit = {},
    onViewReceipt: (Map<String, Any>) -> Unit = {},
    onViewDetails: (Map<String, Any>) -> Unit = {},
    onNavigateToDashboard: () -> Unit = {},
    onNavigateToInventory: () -> Unit = {},
    onNavigateToActiveRentals: () -> Unit = {},
    onNavigateToEarnings: () -> Unit = {},
    onNavigateToNotifications: () -> Unit = {},
    unreadCount: Int = 0
) {
    val context = LocalContext.current
    val repository = remember { RentalRepository() }
    val sessionManager = remember { SessionManager(context) }

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("All") }
    var dbHistory by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var isLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val driverId = sessionManager.getDriverId()
        if (!driverId.isNullOrBlank()) {
            repository.getDriverRentals(driverId).onSuccess { list ->
                dbHistory = list.filter { (it["status"]?.toString() ?: "").uppercase() in listOf("COMPLETED", "CANCELLED", "REJECTED", "EXPIRED") }
                isLoaded = true
            }.onFailure {
                isLoaded = true
            }
        } else {
            dbHistory = emptyList()
            isLoaded = true
        }
    }

    val filteredList = remember(dbHistory, searchQuery, selectedFilter) {
        dbHistory.filter { item ->
            val status = (item["status"]?.toString() ?: "").uppercase()
            val code = item["code"]?.toString() ?: item["booking_code"]?.toString() ?: ""
            val renter = item["renter_name"]?.toString() ?: item["customer_name"]?.toString() ?: ""
            val vehicle = item["vehicle_name"]?.toString() ?: ""

            val matchesSearch = searchQuery.isBlank() ||
                    code.contains(searchQuery, ignoreCase = true) ||
                    renter.contains(searchQuery, ignoreCase = true) ||
                    vehicle.contains(searchQuery, ignoreCase = true)

            val matchesFilter = when (selectedFilter) {
                "Completed" -> status == "COMPLETED"
                "Cancelled" -> status == "CANCELLED"
                "Rejected" -> status == "REJECTED"
                "Expired" -> status == "EXPIRED"
                else -> true
            }

            matchesSearch && matchesFilter
        }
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onOpenDrawer) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = "Menu",
                                tint = Color(0xFF1D4ED8),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Fameko Fleet",
                            fontWeight = FontWeight.Black,
                            fontSize = 20.sp,
                            color = Color(0xFF1D4ED8)
                        )
                    }

                    IconButton(onClick = onNavigateToNotifications) {
                        if (unreadCount > 0) {
                            BadgedBox(
                                badge = { Badge(containerColor = Color(0xFFEF4444)) }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsNone,
                                    contentDescription = "Notifications",
                                    tint = Color(0xFF0F172A)
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Default.NotificationsNone,
                                contentDescription = "Notifications",
                                tint = Color(0xFF0F172A)
                            )
                        }
                    }
                }
            }

            // Scrollable Content
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Title Section
                item {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Rental History",
                            fontWeight = FontWeight.Black,
                            fontSize = 26.sp,
                            color = Color(0xFF0F172A)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Review past bookings, completed trips, and cancelled requests.",
                            fontSize = 13.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                }

                // Search Box
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search #FMK, customer, or vehicle...", fontSize = 13.sp, color = Color(0xFF94A3B8)) },
                        leadingIcon = { Icon(Icons.Default.Search, null, tint = Color(0xFF64748B)) },
                        shape = RoundedCornerShape(14.dp),
                        singleLine = true
                    )
                }

                // Filter Chips Row
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val filters = listOf("All", "Completed", "Cancelled", "Rejected", "Expired")
                        items(filters) { filterLabel ->
                            val isSelected = selectedFilter == filterLabel

                            Surface(
                                onClick = { selectedFilter = filterLabel },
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

                // Empty State or List
                if (isLoaded && filteredList.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(shape = CircleShape, color = Color(0xFFEFF6FF), modifier = Modifier.size(52.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.History, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(24.dp))
                                    }
                                }

                                Text("No rental history", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                                Text("Completed, cancelled, or rejected rental records will appear here.", fontSize = 12.sp, color = Color(0xFF64748B), textAlign = TextAlign.Center, lineHeight = 16.sp)
                            }
                        }
                    }
                } else {
                    items(filteredList) { item ->
                        val code = item["code"]?.toString() ?: item["booking_code"]?.toString() ?: ""
                        val renterName = item["renter_name"]?.toString() ?: item["customer_name"]?.toString() ?: ""
                        val status = (item["status"]?.toString() ?: "COMPLETED").uppercase()
                        val vehicleName = item["vehicle_name"]?.toString() ?: ""
                        val dates = item["dates_duration"]?.toString() ?: item["rental_dates"]?.toString() ?: ""
                        val totalAmount = (item["total_amount"] ?: item["total_price"]) as? Number ?: 1800.0

                        val isCompleted = status == "COMPLETED"
                        val (badgeBg, badgeText, badgeLabel) = when (status) {
                            "COMPLETED" -> Triple(Color(0xFFEFF6FF), Color(0xFF1D4ED8), "✔ COMPLETED")
                            "CANCELLED" -> Triple(Color(0xFFFEE2E2), Color(0xFFB91C1C), "⊗ CANCELLED")
                            "REJECTED" -> Triple(Color(0xFFFEE2E2), Color(0xFFB91C1C), "🚫 REJECTED")
                            else -> Triple(Color(0xFFF1F5F9), Color(0xFF475569), "🕒 EXPIRED")
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            elevation = CardDefaults.cardElevation(2.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("#$code", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                                        Spacer(Modifier.height(2.dp))
                                        Text(renterName, fontWeight = FontWeight.Black, fontSize = 16.sp, color = Color(0xFF0F172A))
                                    }

                                    Surface(color = badgeBg, shape = RoundedCornerShape(8.dp)) {
                                        Text(badgeLabel, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = badgeText, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                    }
                                }

                                Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFEFF6FF), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                                            Text(vehicleName, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Default.Event, null, tint = Color(0xFF64748B), modifier = Modifier.size(16.dp))
                                            Text(dates, fontSize = 12.sp, color = Color(0xFF64748B))
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("Total Amount", fontSize = 11.sp, color = Color(0xFF64748B))
                                        Text("GH₵ ${totalAmount.toDouble().toInt()}", fontWeight = FontWeight.Black, fontSize = 17.sp, color = Color(0xFF0F172A))
                                    }

                                    if (isCompleted) {
                                        Button(
                                            onClick = { onViewReceipt(item) },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEFF6FF)),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            Text("View Receipt", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8))
                                        }
                                    } else {
                                        Button(
                                            onClick = { onViewDetails(item) },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEFF6FF)),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            Text("Details", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Navigation Bar
            Surface(
                color = Color.White,
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Dashboard
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { onNavigateToDashboard() }
                    ) {
                        Icon(Icons.Default.GridView, null, tint = Color(0xFF64748B), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.height(2.dp))
                        Text("Dashboard", fontSize = 11.sp, color = Color(0xFF64748B))
                    }

                    // Inventory
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { onNavigateToInventory() }
                    ) {
                        Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF64748B), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.height(2.dp))
                        Text("Inventory", fontSize = 11.sp, color = Color(0xFF64748B))
                    }

                    // Requests (Selected)
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = Color(0xFFEFF6FF)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Inbox, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                            Text("Requests", color = Color(0xFF1D4ED8), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }

                    // Active
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { onNavigateToActiveRentals() }
                    ) {
                        Icon(Icons.Default.VpnKey, null, tint = Color(0xFF64748B), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.height(2.dp))
                        Text("Active", fontSize = 11.sp, color = Color(0xFF64748B))
                    }

                    // Earnings
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { onNavigateToEarnings() }
                    ) {
                        Icon(Icons.Default.Payments, null, tint = Color(0xFF64748B), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.height(2.dp))
                        Text("Earnings", fontSize = 11.sp, color = Color(0xFF64748B))
                    }
                }
            }
        }
    }
}
