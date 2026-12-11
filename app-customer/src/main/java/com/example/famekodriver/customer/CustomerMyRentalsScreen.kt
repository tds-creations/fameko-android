package com.example.famekodriver.customer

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerMyRentalsScreen(
    onBack: () -> Unit = {},
    onNavigateToDetails: (Map<String, Any>) -> Unit = {}
) {
    val context = LocalContext.current
    val repository = remember { RentalRepository() }
    val sessionManager = remember { SessionManager(context) }
    val scope = rememberCoroutineScope()

    var selectedFilter by remember { mutableStateOf("All") }
    var rentalsList by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    fun loadRentals() {
        isLoading = true
        scope.launch {
            val customerId = sessionManager.getCustomerId()
            if (!customerId.isNullOrBlank()) {
                repository.getCustomerRentals(customerId).onSuccess { list ->
                    rentalsList = list
                    isLoading = false
                }.onFailure {
                    rentalsList = emptyList()
                    isLoading = false
                }
            } else {
                rentalsList = emptyList()
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) { loadRentals() }

    val filteredRentals = remember(rentalsList, selectedFilter) {
        rentalsList.filter { item ->
            val status = (item["status"]?.toString() ?: "ACTIVE").uppercase()
            when (selectedFilter) {
                "Active" -> status in listOf("ACTIVE", "UNLOCKED", "IN_PROGRESS")
                "Pending" -> status in listOf("REQUESTED", "PENDING", "PENDING_OWNER_APPROVAL")
                "Booked" -> status in listOf("BOOKED", "APPROVED", "CONFIRMED")
                "Completed" -> status == "COMPLETED"
                "Cancelled" -> status in listOf("CANCELLED", "REJECTED", "EXPIRED")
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
                color = Color(0xFF1D4ED8),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "My Rentals",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = Color.White
                        )
                    }

                    IconButton(onClick = { loadRentals() }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint = Color.White
                        )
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
                // Filter Chips Row
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val filters = listOf("All (${rentalsList.size})", "Active", "Pending", "Booked", "Completed", "Cancelled")
                        items(filters) { filterLabel ->
                            val baseFilter = filterLabel.substringBefore(" (")
                            val isSelected = selectedFilter == baseFilter || (selectedFilter == "All" && baseFilter == "All")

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

                // Loading Indicator, Empty State, or Rentals List
                if (isLoading) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = Color(0xFF1D4ED8))
                        }
                    }
                } else if (filteredRentals.isEmpty()) {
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
                                    .padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(shape = CircleShape, color = Color(0xFFEFF6FF), modifier = Modifier.size(56.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(28.dp))
                                    }
                                }

                                Text("No rental bookings yet", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                                Text("Your active, upcoming, and past rental bookings in Accra and Kumasi will appear here.", fontSize = 13.sp, color = Color(0xFF64748B), textAlign = TextAlign.Center, lineHeight = 18.sp)

                                Button(
                                    onClick = onBack,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                                    modifier = Modifier.fillMaxWidth().height(46.dp)
                                ) {
                                    Text("Browse Rental Vehicles", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                } else {
                    items(filteredRentals) { rental ->
                        val code = rental["booking_code"]?.toString() ?: rental["code"]?.toString() ?: ""
                        val vehicleName = rental["vehicle_name"]?.toString() ?: "Rental Vehicle"
                        val vehicleImage = (rental["vehicle_image"]?.toString() ?: rental["image_url"]?.toString() ?: "").split(",").firstOrNull { it.isNotBlank() } ?: ""
                        val status = (rental["status"]?.toString() ?: "ACTIVE").uppercase()
                        val totalPrice = (rental["total_price"] as? Number)?.toDouble() ?: 0.0
                        val pickupLoc = rental["pickup_location"]?.toString() ?: "East Legon, Accra"
                        val dates = rental["rental_dates"]?.toString() ?: rental["start_time"]?.toString() ?: "Oct 12 – Oct 15, 2025"

                        val (badgeBg, badgeText) = when (status) {
                            "ACTIVE", "UNLOCKED", "IN_PROGRESS" -> Color(0xFFEFF6FF) to Color(0xFF1D4ED8)
                            "BOOKED", "APPROVED", "CONFIRMED" -> Color(0xFFEFF6FF) to Color(0xFF1D4ED8)
                            "REQUESTED", "PENDING", "PENDING_OWNER_APPROVAL" -> Color(0xFFFEF3C7) to Color(0xFFB45309)
                            "COMPLETED" -> Color(0xFFDCFCE7) to Color(0xFF166534)
                            else -> Color(0xFFFEE2E2) to Color(0xFFB91C1C)
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateToDetails(rental) },
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            elevation = CardDefaults.cardElevation(2.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("#$code", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF1D4ED8))
                                    Surface(color = badgeBg, shape = RoundedCornerShape(6.dp)) {
                                        Text(status, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = badgeText, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                    }
                                }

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
                                            if (vehicleImage.isNotBlank()) {
                                                AsyncImage(
                                                    model = vehicleImage,
                                                    contentDescription = vehicleName,
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop
                                                )
                                            } else {
                                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                                    Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(24.dp))
                                                }
                                            }
                                        }

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(vehicleName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                            Spacer(Modifier.height(2.dp))
                                            Text(pickupLoc, fontSize = 11.sp, color = Color(0xFF64748B))
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(dates, fontSize = 12.sp, color = Color(0xFF64748B))
                                    Text("GH₵ ${totalPrice.toInt()}", fontWeight = FontWeight.Black, fontSize = 17.sp, color = Color(0xFF0F172A))
                                }

                                Surface(
                                    onClick = { onNavigateToDetails(rental) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFFEFF6FF),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 12.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("View Rental Details", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8))
                                        Spacer(Modifier.width(6.dp))
                                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
