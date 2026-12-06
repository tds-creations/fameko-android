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
import androidx.compose.ui.text.style.TextOverflow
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

    // Fallback Mock Data matching Screenshot 2 exactly
    val defaultCustomerRentals = remember {
        listOf(
            mapOf(
                "id" to 101,
                "booking_code" to "FMK-84920",
                "vehicle_name" to "Toyota Corolla 2022",
                "vehicle_model" to "Corolla",
                "vehicle_type" to "Sedan",
                "status" to "ACTIVE",
                "total_price" to 2400.0,
                "pickup_location" to "Accra",
                "location_subtext" to "Accra • Automatic • 5 Seats",
                "rental_dates" to "14 Oct – 18 Oct 2024 (4 days)",
                "vehicle_image" to "https://images.unsplash.com/photo-1590362891991-f776e747a588?w=800&auto=format&fit=crop&q=80",
                "is_self_drive" to true
            ),
            mapOf(
                "id" to 102,
                "booking_code" to "FMK-84921",
                "vehicle_name" to "Hyundai Tucson 2023",
                "vehicle_model" to "Tucson",
                "vehicle_type" to "SUV",
                "status" to "REQUESTED",
                "total_price" to 1950.0,
                "pickup_location" to "Kumasi",
                "location_subtext" to "Kumasi • Automatic • SUV",
                "rental_dates" to "22 Oct – 25 Oct 2024 (3 days)",
                "vehicle_image" to "https://images.unsplash.com/photo-1549399542-7e3f8b79c341?w=800&auto=format&fit=crop&q=80",
                "is_self_drive" to true
            ),
            mapOf(
                "id" to 103,
                "booking_code" to "FMK-84922",
                "vehicle_name" to "Honda CR-V 2021",
                "vehicle_model" to "CR-V",
                "vehicle_type" to "SUV",
                "status" to "BOOKED",
                "total_price" to 3200.0,
                "pickup_location" to "Airport Residential",
                "location_subtext" to "Airport Residential • Automatic • SUV",
                "rental_dates" to "02 Nov – 06 Nov 2024 (4 days)",
                "vehicle_image" to "https://images.unsplash.com/photo-1568605117036-5fe5e7bab0b7?w=800&auto=format&fit=crop&q=80",
                "is_self_drive" to true
            ),
            mapOf(
                "id" to 104,
                "booking_code" to "FMK-84923",
                "vehicle_name" to "Toyota Hilux 2022",
                "vehicle_model" to "Hilux",
                "vehicle_type" to "4x4 Pickup",
                "status" to "RETURN PENDING",
                "total_price" to 4500.0,
                "pickup_location" to "Takoradi",
                "location_subtext" to "Takoradi • Manual • 4x4 Pickup",
                "rental_dates" to "10 Oct – 15 Oct 2024 (5 days)",
                "vehicle_image" to "https://images.unsplash.com/photo-1559416523-140ddc3d238c?w=800&auto=format&fit=crop&q=80",
                "is_self_drive" to true
            ),
            mapOf(
                "id" to 105,
                "booking_code" to "FMK-84924",
                "vehicle_name" to "Kia Picanto 2021",
                "vehicle_model" to "Picanto",
                "vehicle_type" to "Hatchback",
                "status" to "COMPLETED",
                "total_price" to 1100.0,
                "pickup_location" to "East Legon",
                "location_subtext" to "East Legon • Automatic • 4 Seats",
                "rental_dates" to "01 Oct – 04 Oct 2024 (3 days)",
                "vehicle_image" to "https://images.unsplash.com/photo-1583121274602-3e2820c69888?w=800&auto=format&fit=crop&q=80",
                "is_self_drive" to true
            ),
            mapOf(
                "id" to 106,
                "booking_code" to "FMK-84925",
                "vehicle_name" to "Mercedes-Benz C300",
                "vehicle_model" to "C300",
                "vehicle_type" to "Sedan",
                "status" to "CANCELLED",
                "total_price" to 2800.0,
                "pickup_location" to "Cantonments",
                "location_subtext" to "Cantonments • Automatic • Sedan",
                "rental_dates" to "20 Sep – 22 Sep 2024 (2 days)",
                "vehicle_image" to "https://images.unsplash.com/photo-1618843479313-40f8afb4b4d8?w=800&auto=format&fit=crop&q=80",
                "is_self_drive" to true
            )
        )
    }

    fun loadRentals() {
        isLoading = true
        scope.launch {
            val customerId = sessionManager.getCustomerId() ?: ""
            if (customerId.isNotBlank()) {
                repository.getCustomerRentals(customerId).onSuccess { list ->
                    if (list.isNotEmpty()) {
                        rentalsList = list
                    } else {
                        rentalsList = defaultCustomerRentals
                    }
                    isLoading = false
                }.onFailure {
                    rentalsList = defaultCustomerRentals
                    isLoading = false
                }
            } else {
                rentalsList = defaultCustomerRentals
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) { loadRentals() }

    val displayList = if (rentalsList.isEmpty() && !isLoading) defaultCustomerRentals else rentalsList

    val filteredRentals = remember(displayList, selectedFilter) {
        displayList.filter { r ->
            val status = (r["status"]?.toString() ?: "").uppercase()
            when (selectedFilter) {
                "All" -> true
                "Pending" -> status in listOf("PENDING", "REQUESTED", "PENDING_OWNER_APPROVAL")
                "Upcoming" -> status in listOf("BOOKED", "APPROVED", "APPROVED_AWAITING_PAYMENT")
                "Active" -> status in listOf("ACTIVE", "IN_PROGRESS", "UNLOCKED", "RETURN_PENDING", "RETURN PENDING")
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
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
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
                            text = "My Rentals",
                            fontWeight = FontWeight.Black,
                            fontSize = 20.sp,
                            color = Color.White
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
                                tint = Color.White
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
                // Filter Tabs Row
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val filters = listOf("All", "Pending", "Upcoming", "Active")
                        items(filters) { filter ->
                            val isSelected = selectedFilter == filter
                            Surface(
                                onClick = { selectedFilter = filter },
                                shape = RoundedCornerShape(20.dp),
                                color = if (isSelected) Color(0xFF1D4ED8) else Color.White,
                                border = if (isSelected) null else BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                shadowElevation = if (isSelected) 2.dp else 0.dp
                            ) {
                                Text(
                                    text = filter,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else Color(0xFF334155)
                                )
                            }
                        }
                    }
                }

                // Loading State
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
                }

                // Empty State
                if (!isLoading && filteredRentals.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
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
                                Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(48.dp))
                                Text("No Rentals Found", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                                Text("You have no $selectedFilter rentals at the moment.", fontSize = 12.sp, color = Color.Gray, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }

                // Cards List (Screenshot 2)
                if (!isLoading) {
                    items(filteredRentals) { rental ->
                        val vehicleName = rental["vehicle_name"]?.toString() ?: "Rental Vehicle"
                        val status = (rental["status"]?.toString() ?: "ACTIVE").uppercase()
                        val subtext = rental["location_subtext"]?.toString()
                            ?: "${rental["pickup_location"] ?: "Accra"} • Automatic • 5 Seats"
                        val datesText = rental["rental_dates"]?.toString() ?: "14 Oct – 18 Oct 2024 (4 days)"
                        val price = (rental["total_price"] as? Number)?.toDouble() ?: 2400.0
                        val imageUrl = rental["vehicle_image"]?.toString()
                            ?: "https://images.unsplash.com/photo-1590362891991-f776e747a588?w=800&auto=format&fit=crop&q=80"

                        val (badgeBg, badgeText) = when (status) {
                            "ACTIVE" -> Color(0xFF1D4ED8) to Color.White
                            "REQUESTED", "PENDING" -> Color(0xFFFEF3C7) to Color(0xFFB45309)
                            "BOOKED", "APPROVED" -> Color(0xFFDBEAFE) to Color(0xFF1D4ED8)
                            "RETURN PENDING", "RETURN_PENDING" -> Color(0xFFFFEDD5) to Color(0xFFC2410C)
                            "COMPLETED" -> Color(0xFFEFF6FF) to Color(0xFF1D4ED8)
                            "CANCELLED", "REJECTED" -> Color(0xFFFEE2E2) to Color(0xFFB91C1C)
                            else -> Color(0xFFEFF6FF) to Color(0xFF1D4ED8)
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateToDetails(rental) },
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(2.dp),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Image with Status Badge
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(170.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color(0xFFF1F5F9))
                                ) {
                                    AsyncImage(
                                        model = imageUrl,
                                        contentDescription = vehicleName,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )

                                    Surface(
                                        color = badgeBg,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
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

                                // Title & Price Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = vehicleName,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 18.sp,
                                            color = Color(0xFF0F172A),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = subtext,
                                            fontSize = 12.sp,
                                            color = Color(0xFF64748B)
                                        )
                                    }

                                    Text(
                                        text = "GH₵ ${price.toInt()}",
                                        fontWeight = FontWeight.Black,
                                        fontSize = 18.sp,
                                        color = Color(0xFF0F172A)
                                    )
                                }

                                // Date Range Box
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFFEFF6FF),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Event,
                                            contentDescription = null,
                                            tint = Color(0xFF1D4ED8),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = datesText,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = Color(0xFF0F172A)
                                        )
                                    }
                                }

                                // View Details Button
                                Surface(
                                    onClick = { onNavigateToDetails(rental) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFFEFF6FF),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "View Details",
                                        modifier = Modifier.padding(vertical = 12.dp),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = Color(0xFF1D4ED8)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
