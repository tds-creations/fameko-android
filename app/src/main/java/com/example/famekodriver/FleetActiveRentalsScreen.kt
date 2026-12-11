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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.famekodriver.core.data.SessionManager
import com.example.famekodriver.core.data.repository.RentalRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FleetActiveRentalsScreen(
    onOpenDrawer: () -> Unit = {},
    onBack: () -> Unit = {},
    onActiveRentalDetails: (Map<String, Any>) -> Unit = {},
    onNavigateToDashboard: () -> Unit = {},
    onNavigateToInventory: () -> Unit = {},
    onNavigateToRequests: () -> Unit = {},
    onNavigateToEarnings: () -> Unit = {},
    onNavigateToNotifications: () -> Unit = {},
    unreadCount: Int = 0
) {
    val context = LocalContext.current
    val repository = remember { RentalRepository() }
    val sessionManager = remember { SessionManager(context) }

    var selectedFilter by remember { mutableStateOf("All") }
    var dbActiveRentals by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var isLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val driverId = sessionManager.getDriverId()
        if (!driverId.isNullOrBlank()) {
            repository.getDriverRentals(driverId).onSuccess { list ->
                dbActiveRentals = list.filter { (it["status"]?.toString() ?: "").uppercase() in listOf("ACTIVE", "IN_PROGRESS", "UNLOCKED") }
                isLoaded = true
            }.onFailure {
                isLoaded = true
            }
        } else {
            dbActiveRentals = emptyList()
            isLoaded = true
        }
    }

    val filteredList = remember(dbActiveRentals, selectedFilter) {
        dbActiveRentals.filter { item ->
            val drive = item["drive_type"]?.toString() ?: (if (item["is_self_drive"] == true) "Self-drive" else "Chauffeur")
            when (selectedFilter) {
                "Self-drive" -> drive == "Self-drive"
                "Chauffeur" -> drive == "Chauffeur"
                else -> true
            }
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
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(6.dp)) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(modifier = Modifier.size(6.dp).background(Color(0xFF1D4ED8), CircleShape))
                                Text("Live Fleet Operations", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                            }
                        }

                        Text(
                            text = "Active Rentals",
                            fontWeight = FontWeight.Black,
                            fontSize = 26.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "Monitor vehicles currently on the road, return schedules, and verified payments.",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B),
                            lineHeight = 16.sp
                        )
                    }
                }

                // Stats Row (3 Cards)
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Card(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("On Road", fontSize = 11.sp, color = Color(0xFF64748B))
                                Spacer(Modifier.height(4.dp))
                                Text("${dbActiveRentals.size}", fontWeight = FontWeight.Black, fontSize = 20.sp, color = Color(0xFF1D4ED8))
                            }
                        }

                        Card(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Self-drive", fontSize = 11.sp, color = Color(0xFF64748B))
                                Spacer(Modifier.height(4.dp))
                                Text("${dbActiveRentals.count { it["drive_type"] == "Self-drive" || it["is_self_drive"] == true }}", fontWeight = FontWeight.Black, fontSize = 20.sp, color = Color(0xFF0F172A))
                            }
                        }

                        Card(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Chauffeur", fontSize = 11.sp, color = Color(0xFF64748B))
                                Spacer(Modifier.height(4.dp))
                                Text("${dbActiveRentals.count { it["drive_type"] == "Chauffeur" || it["is_self_drive"] == false }}", fontWeight = FontWeight.Black, fontSize = 20.sp, color = Color(0xFF0F172A))
                            }
                        }
                    }
                }

                // Filter Chips Row
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val filters = listOf("All (${dbActiveRentals.size})", "Self-drive", "Chauffeur")
                        items(filters) { filterLabel ->
                            val baseFilter = filterLabel.substringBefore(" (")
                            val isSelected = (selectedFilter == "All" && baseFilter == "All") || selectedFilter == baseFilter

                            Surface(
                                onClick = { selectedFilter = baseFilter },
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
                                        Icon(Icons.Default.VpnKey, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(24.dp))
                                    }
                                }

                                Text("No active rentals", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                                Text("None of your vehicles are currently out on a trip. Confirmed handovers will show here.", fontSize = 12.sp, color = Color(0xFF64748B), textAlign = TextAlign.Center, lineHeight = 16.sp)
                            }
                        }
                    }
                } else {
                    items(filteredList) { item ->
                        val vehicleName = item["vehicle_name"]?.toString() ?: "Rental Vehicle"
                        val renterName = item["renter_name"]?.toString() ?: item["customer_name"]?.toString() ?: "Customer"
                        val driveType = item["drive_type"]?.toString() ?: (if (item["is_self_drive"] == true) "Self-drive" else "Chauffeur")
                        val startTime = item["start_time"]?.toString() ?: ""
                        val expectedReturn = item["expected_return"]?.toString() ?: ""
                        val imgUrl = item["image_url"]?.toString() ?: item["vehicle_image"]?.toString() ?: ""

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            elevation = CardDefaults.cardElevation(2.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(180.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color(0xFFF1F5F9))
                                ) {
                                    if (imgUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = imgUrl,
                                            contentDescription = vehicleName,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(48.dp))
                                        }
                                    }

                                    Surface(
                                        color = Color(0xFF1D4ED8),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
                                    ) {
                                        Text("ACTIVE", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                                    }

                                    Surface(
                                        color = Color.White,
                                        shape = RoundedCornerShape(20.dp),
                                        modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                                    ) {
                                        Text(driveType, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A), modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                                    }
                                }

                                Text(vehicleName, fontWeight = FontWeight.Black, fontSize = 18.sp, color = Color(0xFF0F172A))

                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.Person, null, tint = Color(0xFF64748B), modifier = Modifier.size(16.dp))
                                    Text(renterName, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                }

                                Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFEFF6FF), modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text("Rental Start", fontSize = 11.sp, color = Color(0xFF64748B))
                                            Text(startTime, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))
                                        }

                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("Expected Return", fontSize = 11.sp, color = Color(0xFF64748B))
                                            Text(expectedReturn, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(8.dp)) {
                                        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(14.dp))
                                            Text("PAYMENT CONFIRMED", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                                        }
                                    }

                                    Text(driveType, fontSize = 12.sp, color = Color(0xFF64748B))
                                }

                                Surface(
                                    onClick = { onActiveRentalDetails(item) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFFEFF6FF),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 12.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("View Details", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8))
                                        Spacer(Modifier.width(6.dp))
                                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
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

                    // Requests
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { onNavigateToRequests() }
                    ) {
                        Icon(Icons.Default.Inbox, null, tint = Color(0xFF64748B), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.height(2.dp))
                        Text("Requests", fontSize = 11.sp, color = Color(0xFF64748B))
                    }

                    // Active (Selected)
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = Color(0xFFEFF6FF)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.VpnKey, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                            Text("Active", color = Color(0xFF1D4ED8), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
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
