package com.example.famekodriver

import android.content.Intent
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import coil.compose.AsyncImage
import com.example.famekodriver.core.data.SessionManager
import com.example.famekodriver.core.data.repository.RentalRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FleetExpectedReturnsScreen(
    onBack: () -> Unit = {},
    onInspectReturn: (Map<String, Any>) -> Unit = {},
    onNavigateToDashboard: () -> Unit = {},
    onNavigateToInventory: () -> Unit = {},
    onNavigateToRequests: () -> Unit = {},
    onNavigateToActiveRentals: () -> Unit = {},
    onNavigateToEarnings: () -> Unit = {}
) {
    val context = LocalContext.current
    val repository = remember { RentalRepository() }
    val sessionManager = remember { SessionManager(context) }

    var selectedFilter by remember { mutableStateOf("All Due") }
    var dbExpectedReturns by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }

    val defaultExpectedReturns = remember {
        listOf(
            mapOf(
                "id" to 1,
                "code" to "FMK-84920",
                "vehicle_name" to "2021 Honda CR-V",
                "plate_number" to "GR-4821-21",
                "specs" to "Automatic",
                "drive_type" to "Self-drive",
                "due_badge" to "Due in 2h",
                "is_overdue" to false,
                "renter_name" to "Kojo Antwi",
                "renter_subtitle" to "Verified Renter • +233 24 555 0192",
                "phone" to "+233 24 555 0192",
                "initials" to "KA",
                "expected_return" to "Today, 4:00 PM • Due in 2h",
                "return_location" to "Osu, Oxford St, Accra",
                "image_url" to "https://images.unsplash.com/photo-1618843479313-40f8afb4b4d8?w=800&auto=format&fit=crop&q=80"
            ),
            mapOf(
                "id" to 2,
                "code" to "FMK-83104",
                "vehicle_name" to "2023 Toyota RAV4 XLE",
                "plate_number" to "GW-1094-23",
                "specs" to "Hybrid",
                "drive_type" to "Chauffeur",
                "due_badge" to "Due in 4h",
                "is_overdue" to false,
                "renter_name" to "Kwame Boateng",
                "renter_subtitle" to "Corporate Account • +233 50 812 3341",
                "phone" to "+233 50 812 3341",
                "initials" to "KB",
                "expected_return" to "Today, 6:00 PM • Due in 4h",
                "return_location" to "East Legon, Accra",
                "image_url" to "https://images.unsplash.com/photo-1568605117036-5fe5e7bab0b7?w=800&auto=format&fit=crop&q=80"
            ),
            mapOf(
                "id" to 3,
                "code" to "FMK-81055",
                "vehicle_name" to "2022 Hyundai Tucson",
                "plate_number" to "GE-7730-22",
                "specs" to "Automatic",
                "drive_type" to "Self-drive",
                "due_badge" to "Overdue by 30m",
                "is_overdue" to true,
                "renter_name" to "Abena Mensah",
                "renter_subtitle" to "Verified Renter • +233 20 994 1120",
                "phone" to "+233 20 994 1120",
                "initials" to "AM",
                "expected_return" to "Today, 1:30 PM • Overdue 30m",
                "return_location" to "Airport Residential, Accra",
                "image_url" to "https://images.unsplash.com/photo-1549399542-7e3f8b79c341?w=800&auto=format&fit=crop&q=80"
            ),
            mapOf(
                "id" to 4,
                "code" to "FMK-79412",
                "vehicle_name" to "2020 Toyota Corolla",
                "plate_number" to "GT-3319-20",
                "specs" to "Automatic",
                "drive_type" to "Self-drive",
                "due_badge" to "Due in 6h",
                "is_overdue" to false,
                "renter_name" to "Yaw Osei",
                "renter_subtitle" to "Verified Renter • +233 27 441 8890",
                "phone" to "+233 27 441 8890",
                "initials" to "YO",
                "expected_return" to "Today, 8:00 PM • Due in 6h",
                "return_location" to "Cantonments, Accra",
                "image_url" to "https://images.unsplash.com/photo-1590362891991-f776e747a588?w=800&auto=format&fit=crop&q=80"
            )
        )
    }

    LaunchedEffect(Unit) {
        val driverId = sessionManager.getDriverId() ?: "1"
        repository.getDriverRentals(driverId).onSuccess { list ->
            val returnsList = list.filter { (it["status"]?.toString() ?: "").uppercase() in listOf("ACTIVE", "RETURN_PENDING", "DUE_SOON") }
            if (returnsList.isNotEmpty()) {
                dbExpectedReturns = returnsList
            }
        }
    }

    val displayExpectedReturns = if (dbExpectedReturns.isNotEmpty()) dbExpectedReturns else defaultExpectedReturns

    val filteredList = remember(displayExpectedReturns, selectedFilter) {
        displayExpectedReturns.filter { item ->
            val isOverdue = item["is_overdue"] as? Boolean ?: false
            when (selectedFilter) {
                "Overdue" -> isOverdue
                "Today" -> !isOverdue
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
                            text = "Expected Returns",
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
                // Title Subtext
                item {
                    Text(
                        text = "${displayExpectedReturns.size} vehicles scheduled for return soon",
                        fontSize = 13.sp,
                        color = Color(0xFF64748B)
                    )
                }

                // Filter Chips Row
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val filters = listOf("All Due (${displayExpectedReturns.size})", "Today", "Overdue")
                        items(filters) { filterLabel ->
                            val baseFilter = filterLabel.substringBefore(" (")
                            val isSelected = (selectedFilter == "All Due" && baseFilter == "All Due") || selectedFilter == baseFilter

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

                // Expected Return Cards List
                items(filteredList) { item ->
                    val vehicleName = item["vehicle_name"]?.toString() ?: "2021 Honda CR-V"
                    val plate = item["plate_number"]?.toString() ?: "GR-4821-21"
                    val specs = item["specs"]?.toString() ?: "Automatic"
                    val driveType = item["drive_type"]?.toString() ?: (if (item["is_self_drive"] == true) "Self-drive" else "Chauffeur")
                    val dueBadge = item["due_badge"]?.toString() ?: "Due in 2h"
                    val isOverdue = item["is_overdue"] as? Boolean ?: false
                    val renterName = item["renter_name"]?.toString() ?: item["customer_name"]?.toString() ?: "Kojo Antwi"
                    val renterSubtitle = item["renter_subtitle"]?.toString() ?: "Verified Renter"
                    val phone = item["phone"]?.toString() ?: "+233 24 555 0192"
                    val initials = item["initials"]?.toString() ?: (if (renterName.length >= 2) renterName.take(2).uppercase() else "KA")
                    val expectedReturn = item["expected_return"]?.toString() ?: "Today, 4:00 PM • Due in 2h"
                    val returnLocation = item["return_location"]?.toString() ?: "Osu, Oxford St, Accra"
                    val imgUrl = item["image_url"]?.toString() ?: "https://images.unsplash.com/photo-1618843479313-40f8afb4b4d8?w=800&auto=format&fit=crop&q=80"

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
                            // Photo + Overlay Badges
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFFF1F5F9))
                            ) {
                                AsyncImage(
                                    model = imgUrl,
                                    contentDescription = vehicleName,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )

                                Surface(
                                    color = if (isOverdue) Color(0xFFFEE2E2) else Color(0xFFFFEDD5),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isOverdue) Icons.Default.Warning else Icons.Default.Schedule,
                                            contentDescription = null,
                                            tint = if (isOverdue) Color(0xFFB91C1C) else Color(0xFFC2410C),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = dueBadge,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isOverdue) Color(0xFFB91C1C) else Color(0xFFC2410C)
                                        )
                                    }
                                }

                                Surface(
                                    color = Color.White.copy(alpha = 0.9f),
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                                ) {
                                    Text(driveType, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A), modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                                }
                            }

                            // Title & Specs
                            Column {
                                Text(vehicleName, fontWeight = FontWeight.Black, fontSize = 18.sp, color = Color(0xFF0F172A))
                                Spacer(Modifier.height(2.dp))
                                Text("Plate: $plate • $specs", fontSize = 12.sp, color = Color(0xFF64748B))
                            }

                            // Renter Info Row
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(shape = CircleShape, color = Color(0xFFEFF6FF), modifier = Modifier.size(40.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(initials, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF1D4ED8))
                                    }
                                }
                                Column {
                                    Text(renterName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                                    Text(renterSubtitle, fontSize = 11.sp, color = Color(0xFF64748B))
                                }
                            }

                            // Return Box Info
                            Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFEFF6FF), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Default.Event, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                                        Column {
                                            Text("Expected Return", fontSize = 10.sp, color = Color(0xFF64748B))
                                            Text(expectedReturn, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = if (isOverdue) Color(0xFFB91C1C) else Color(0xFF0F172A))
                                        }
                                    }

                                    HorizontalDivider(color = Color(0xFFCBD5E1).copy(alpha = 0.5f))

                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Default.LocationOn, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                                        Column {
                                            Text("Return Location", fontSize = 10.sp, color = Color(0xFF64748B))
                                            Text(returnLocation, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                        }
                                    }
                                }
                            }

                            // Buttons Row
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_DIAL, "tel:$phone".toUri())
                                        context.startActivity(intent)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, Color(0xFF1D4ED8)),
                                    modifier = Modifier.weight(1f).height(46.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                        Icon(Icons.Default.Call, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Contact Customer", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF1D4ED8))
                                    }
                                }

                                Button(
                                    onClick = { onInspectReturn(item) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                                    modifier = Modifier.weight(1f).height(46.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                        Icon(Icons.Default.VpnKey, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Inspect Return", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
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
