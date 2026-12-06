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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.famekodriver.core.data.SessionManager
import com.example.famekodriver.core.data.repository.RentalRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmedBookingsScreen(
    onBack: () -> Unit = {},
    onPrepareHandover: (Map<String, Any>) -> Unit = {},
    onNavigateToDashboard: () -> Unit = {},
    onNavigateToInventory: () -> Unit = {},
    onNavigateToActiveRentals: () -> Unit = {},
    onNavigateToEarnings: () -> Unit = {}
) {
    val context = LocalContext.current
    val repository = remember { RentalRepository() }
    val sessionManager = remember { SessionManager(context) }

    var selectedFilter by remember { mutableStateOf("All") }
    var dbBookings by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }

    val defaultBookings = remember {
        listOf(
            mapOf(
                "id" to 1,
                "code" to "FMK-84920",
                "renter_name" to "Kwame Boateng",
                "rating" to "4.9 ★",
                "vehicle_name" to "2023 Toyota RAV4 XLE",
                "plate_number" to "GW-4821-23",
                "specs" to "Automatic • Petrol",
                "rental_dates" to "Oct 12 – Oct 15, 2025",
                "handover_time" to "Today, 10:00 AM",
                "pickup_location" to "East Legon, Lagos Ave, Accra",
                "cash_to_collect" to 1950.0,
                "avatar_url" to "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=200&auto=format&fit=crop&q=80",
                "vehicle_image" to "https://images.unsplash.com/photo-1568605117036-5fe5e7bab0b7?w=800&auto=format&fit=crop&q=80"
            ),
            mapOf(
                "id" to 2,
                "code" to "FMK-83104",
                "renter_name" to "Ama Serwaa",
                "rating" to "5.0 ★",
                "vehicle_name" to "2022 Honda CR-V Touring",
                "plate_number" to "GR-7712-22",
                "specs" to "Automatic • Petrol",
                "rental_dates" to "Oct 12 – Oct 14, 2025",
                "handover_time" to "Today, 2:30 PM",
                "pickup_location" to "Airport Residential Area, Accra",
                "cash_to_collect" to 1500.0,
                "avatar_url" to "https://images.unsplash.com/photo-1517841905240-472988babdf9?w=200&auto=format&fit=crop&q=80",
                "vehicle_image" to "https://images.unsplash.com/photo-1618843479313-40f8afb4b4d8?w=800&auto=format&fit=crop&q=80"
            ),
            mapOf(
                "id" to 3,
                "code" to "FMK-81055",
                "renter_name" to "Kofi Mensah",
                "rating" to "4.8 ★",
                "vehicle_name" to "2024 Hyundai Tucson",
                "plate_number" to "GT-1094-24",
                "specs" to "Automatic • Hybrid",
                "rental_dates" to "Oct 13 – Oct 18, 2025",
                "handover_time" to "Tomorrow, 9:00 AM",
                "pickup_location" to "Osu Oxford Street, Accra",
                "cash_to_collect" to 3200.0,
                "avatar_url" to "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?w=200&auto=format&fit=crop&q=80",
                "vehicle_image" to "https://images.unsplash.com/photo-1549399542-7e3f8b79c341?w=800&auto=format&fit=crop&q=80"
            )
        )
    }

    LaunchedEffect(Unit) {
        val driverId = sessionManager.getDriverId() ?: "1"
        repository.getDriverRentals(driverId).onSuccess { list ->
            val bookedList = list.filter { (it["status"]?.toString() ?: "").uppercase() in listOf("BOOKED", "APPROVED", "CONFIRMED") }
            if (bookedList.isNotEmpty()) {
                dbBookings = bookedList
            }
        }
    }

    val displayBookings = if (dbBookings.isNotEmpty()) dbBookings else defaultBookings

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
                // Title Row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Confirmed Bookings",
                                fontWeight = FontWeight.Black,
                                fontSize = 24.sp,
                                color = Color(0xFF0F172A)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Upcoming reservations scheduled for vehicle handover.",
                                fontSize = 12.sp,
                                color = Color(0xFF64748B)
                            )
                        }

                        Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(12.dp)) {
                            Text("${displayBookings.size} Ready", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8), modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                        }
                    }
                }

                // Stats Cards Row
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        // Today's Handovers
                        Card(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFFEFF6FF), modifier = Modifier.size(38.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Event, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                    }
                                }
                                Column {
                                    Text("Today's Handovers", fontSize = 11.sp, color = Color(0xFF64748B))
                                    Text("${displayBookings.size} Vehicles", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                }
                            }
                        }

                        // Cash to Collect
                        Card(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFFFFEDD5), modifier = Modifier.size(38.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Payments, null, tint = Color(0xFFC2410C), modifier = Modifier.size(20.dp))
                                    }
                                }
                                Column {
                                    Text("Cash to Collect", fontSize = 11.sp, color = Color(0xFF64748B))
                                    Text("GH₵ 3,450", fontWeight = FontWeight.Black, fontSize = 15.sp, color = Color(0xFF0F172A))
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
                        val filters = listOf("All (${displayBookings.size})", "Today (2)", "Tomorrow (1)", "Cash at Handover")
                        items(filters) { filterLabel ->
                            val baseFilter = filterLabel.substringBefore(" (")
                            val isSelected = selectedFilter == baseFilter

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
                items(displayBookings) { booking ->
                    val renterName = booking["renter_name"]?.toString() ?: booking["customer_name"]?.toString() ?: "Kwame Boateng"
                    val rating = booking["rating"]?.toString() ?: "4.9 ★"
                    val vehicleName = booking["vehicle_name"]?.toString() ?: "2023 Toyota RAV4 XLE"
                    val plate = booking["plate_number"]?.toString() ?: "GW-4821-23"
                    val specs = booking["specs"]?.toString() ?: "Automatic • Petrol"
                    val rentalDates = booking["rental_dates"]?.toString() ?: "Oct 12 – Oct 15, 2025"
                    val handoverTime = booking["handover_time"]?.toString() ?: "Today, 10:00 AM"
                    val pickupLoc = booking["pickup_location"]?.toString() ?: "East Legon, Lagos Ave, Accra"
                    val cashToCollect = (booking["cash_to_collect"] ?: booking["total_price"]) as? Number ?: 1950.0
                    val avatarUrl = booking["avatar_url"]?.toString() ?: ""
                    val vehicleImg = booking["vehicle_image"]?.toString() ?: ""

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
                            // Renter Header Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFEFF6FF))
                                    ) {
                                        if (avatarUrl.isNotBlank()) {
                                            AsyncImage(
                                                model = avatarUrl,
                                                contentDescription = renterName,
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                                Icon(Icons.Default.Person, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(24.dp))
                                            }
                                        }
                                    }

                                    Column {
                                        Text(renterName, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                                        Spacer(Modifier.height(2.dp))
                                        Text("Verified Renter • $rating", fontSize = 12.sp, color = Color(0xFF64748B))
                                    }
                                }

                                Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(8.dp)) {
                                    Text("BOOKED", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF1D4ED8), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                }
                            }

                            // Vehicle Inner Box
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFEFF6FF),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(75.dp, 55.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFFF1F5F9))
                                    ) {
                                        AsyncImage(
                                            model = if (vehicleImg.isNotBlank()) vehicleImg else "https://images.unsplash.com/photo-1568605117036-5fe5e7bab0b7?w=800&auto=format&fit=crop&q=80",
                                            contentDescription = vehicleName,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(vehicleName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                        Spacer(Modifier.height(2.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Surface(color = Color.White, shape = RoundedCornerShape(4.dp)) {
                                                Text(plate, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                            }
                                            Text(specs, fontSize = 11.sp, color = Color(0xFF64748B))
                                        }
                                    }
                                }
                            }

                            // Details List
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.Event, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                                    Text("Rental Dates: ", fontSize = 12.sp, color = Color(0xFF64748B))
                                    Text(rentalDates, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                                }

                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.Schedule, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                                    Text("Handover Date & Time: ", fontSize = 12.sp, color = Color(0xFF64748B))
                                    Text(handoverTime, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                                }

                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.LocationOn, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                                    Text("Pickup Location: ", fontSize = 12.sp, color = Color(0xFF64748B))
                                    Text(pickupLoc, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF0F172A))
                                }
                            }

                            // Cash Alert Box
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFFFEDD5),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Default.Payments, null, tint = Color(0xFFC2410C), modifier = Modifier.size(18.dp))
                                        Text("CASH AT HANDOVER: GH₵ ${cashToCollect.toDouble().toInt()}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFFC2410C))
                                    }

                                    Text("Collect on arrival", fontSize = 11.sp, color = Color(0xFFC2410C))
                                }
                            }

                            // Prepare Handover Button
                            Button(
                                onClick = { onPrepareHandover(booking) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                    Icon(Icons.Default.VpnKey, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Prepare Handover", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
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
