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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.famekodriver.core.data.SessionManager
import com.example.famekodriver.core.data.repository.RentalRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RentalInventoryScreen(
    onBack: () -> Unit = {},
    onNavigateToAddVehicle: () -> Unit = {},
    onNavigateToDashboard: () -> Unit = {},
    onNavigateToRequests: () -> Unit = {},
    onNavigateToActiveRentals: () -> Unit = {},
    onNavigateToEarnings: () -> Unit = {},
    onVehicleDetails: (Map<String, Any>) -> Unit = {},
    onEditVehicle: (Map<String, Any>) -> Unit = {}
) {
    val context = LocalContext.current
    val repository = remember { RentalRepository() }
    val sessionManager = remember { SessionManager(context) }

    var selectedFilter by remember { mutableStateOf("All") }
    var inventoryVehicles by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }

    val defaultVehicles = remember {
        listOf(
            mapOf(
                "id" to 1,
                "name" to "2023 Toyota RAV4 XLE",
                "model" to "RAV4 XLE",
                "vehicle_type" to "SUV",
                "status" to "AVAILABLE",
                "plate_number" to "GW-4821-23",
                "daily_rate" to 650.0,
                "image_urls" to "https://images.unsplash.com/photo-1568605117036-5fe5e7bab0b7?w=800&auto=format&fit=crop&q=80"
            ),
            mapOf(
                "id" to 2,
                "name" to "2022 Toyota Corolla",
                "model" to "Corolla",
                "vehicle_type" to "Sedan",
                "status" to "BOOKED",
                "plate_number" to "GR-1092-22",
                "daily_rate" to 420.0,
                "image_urls" to "https://images.unsplash.com/photo-1590362891991-f776e747a588?w=800&auto=format&fit=crop&q=80"
            ),
            mapOf(
                "id" to 3,
                "name" to "2021 Honda CR-V",
                "model" to "CR-V",
                "vehicle_type" to "SUV",
                "status" to "RENTED",
                "plate_number" to "GT-7734-21",
                "daily_rate" to 580.0,
                "image_urls" to "https://images.unsplash.com/photo-1618843479313-40f8afb4b4d8?w=800&auto=format&fit=crop&q=80"
            ),
            mapOf(
                "id" to 4,
                "name" to "2022 Toyota Hilux 4x4",
                "model" to "Hilux",
                "vehicle_type" to "Pickup",
                "status" to "MAINTENANCE",
                "plate_number" to "GN-5510-22",
                "daily_rate" to 750.0,
                "image_urls" to "https://images.unsplash.com/photo-1559416523-140ddc3d238c?w=800&auto=format&fit=crop&q=80"
            ),
            mapOf(
                "id" to 5,
                "name" to "2020 Kia Sportage",
                "model" to "Sportage",
                "vehicle_type" to "SUV",
                "status" to "INACTIVE",
                "plate_number" to "GE-3308-20",
                "daily_rate" to 520.0,
                "image_urls" to "https://images.unsplash.com/photo-1583121274602-3e2820c69888?w=800&auto=format&fit=crop&q=80"
            )
        )
    }

    LaunchedEffect(Unit) {
        val ownerId = sessionManager.getDriverId()?.toIntOrNull() ?: 1
        repository.getFleetVehicles(ownerId).onSuccess { list ->
            if (list.isNotEmpty()) {
                inventoryVehicles = list
            }
        }
    }

    val displayList = if (inventoryVehicles.isNotEmpty()) inventoryVehicles else defaultVehicles

    val filteredList = remember(displayList, selectedFilter) {
        displayList.filter { v ->
            val status = (v["status"]?.toString() ?: "AVAILABLE").uppercase()
            when (selectedFilter) {
                "Available" -> status == "AVAILABLE"
                "Booked" -> status == "BOOKED"
                "Rented" -> status == "RENTED"
                "Maintenance" -> status == "MAINTENANCE"
                "Inactive" -> status == "INACTIVE"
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
                        Icon(
                            imageVector = Icons.Default.DirectionsCar,
                            contentDescription = "Logo",
                            tint = Color(0xFF1D4ED8),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Fameko Fleet",
                            fontWeight = FontWeight.Black,
                            fontSize = 20.sp,
                            color = Color(0xFF1D4ED8)
                        )
                    }

                    IconButton(onClick = {
                        Toast.makeText(context, "No new notifications", Toast.LENGTH_SHORT).show()
                    }) {
                        BadgedBox(
                            badge = { Badge(containerColor = Color(0xFFEF4444)) }
                        ) {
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
                // Title Row + Search + Add Buttons
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Rental Inventory",
                                fontWeight = FontWeight.Black,
                                fontSize = 24.sp,
                                color = Color(0xFF0F172A)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Manage your fleet availability, rates, and vehicle status",
                                fontSize = 12.sp,
                                color = Color(0xFF64748B)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IconButton(onClick = {
                                Toast.makeText(context, "Search fleet", Toast.LENGTH_SHORT).show()
                            }) {
                                Surface(shape = CircleShape, color = Color(0xFFF1F5F9), modifier = Modifier.size(40.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Search, contentDescription = "Search", tint = Color(0xFF0F172A), modifier = Modifier.size(20.dp))
                                    }
                                }
                            }

                            Button(
                                onClick = onNavigateToAddVehicle,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Text("Add", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                                }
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
                        val filters = listOf("All (${displayList.size})", "Available", "Booked", "Rented", "Maintenance", "Inactive")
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

                // Cards List
                items(filteredList) { vehicle ->
                    val name = vehicle["name"]?.toString() ?: vehicle["model"]?.toString() ?: ""
                    val type = vehicle["vehicle_type"]?.toString() ?: "SUV"
                    val status = (vehicle["status"]?.toString() ?: "AVAILABLE").uppercase()
                    val plate = vehicle["plate_number"]?.toString() ?: vehicle["vehicle_number"]?.toString() ?: ""
                    val dailyRate = (vehicle["daily_rate"] as? Number)?.toDouble() ?: 650.0
                    val imageUrl = vehicle["image_urls"]?.toString()?.split(",")?.firstOrNull { it.isNotBlank() } ?: ""

                    val (badgeBg, badgeText) = when (status) {
                        "AVAILABLE" -> Color(0xFFDCFCE7) to Color(0xFF166534)
                        "BOOKED" -> Color(0xFFFEF3C7) to Color(0xFFB45309)
                        "RENTED" -> Color(0xFFDBEAFE) to Color(0xFF1D4ED8)
                        "MAINTENANCE" -> Color(0xFFFEE2E2) to Color(0xFFB91C1C)
                        else -> Color(0xFFF1F5F9) to Color(0xFF475569)
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onVehicleDetails(vehicle) },
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(2.dp),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Image with Badge
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFFF1F5F9))
                            ) {
                                AsyncImage(
                                    model = imageUrl,
                                    contentDescription = name,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )

                                Surface(
                                    color = badgeBg,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(12.dp)
                                ) {
                                    Text(
                                        text = status,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = badgeText,
                                        letterSpacing = 0.5.sp
                                    )
                                }
                            }

                            // Title & Tag Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(name, fontWeight = FontWeight.Black, fontSize = 18.sp, color = Color(0xFF0F172A))
                                    Spacer(Modifier.height(2.dp))
                                    Text(plate, fontSize = 12.sp, color = Color(0xFF64748B))
                                }

                                Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(6.dp)) {
                                    Text(type, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                }
                            }

                            HorizontalDivider(color = Color(0xFFF1F5F9))

                            // Daily Rate + Buttons Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Daily Rate", fontSize = 11.sp, color = Color(0xFF64748B))
                                    Row(verticalAlignment = Alignment.Bottom) {
                                        Text("GH₵ ${dailyRate.toInt()}", fontWeight = FontWeight.Black, fontSize = 18.sp, color = Color(0xFF0F172A))
                                        Text("/day", fontSize = 11.sp, color = Color(0xFF64748B))
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onEditVehicle(vehicle) },
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, Color(0xFF1D4ED8)),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(Icons.Default.Edit, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(14.dp))
                                            Text("Edit", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8))
                                        }
                                    }

                                    Button(
                                        onClick = { onVehicleDetails(vehicle) },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEFF6FF)),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        Text("View Details", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8))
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

                    // Inventory (Selected)
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = Color(0xFFEFF6FF)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                            Text("Inventory", color = Color(0xFF1D4ED8), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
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
