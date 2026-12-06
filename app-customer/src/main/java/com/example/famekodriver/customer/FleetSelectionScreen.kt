package com.example.famekodriver.customer

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.famekodriver.core.data.repository.RentalRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FleetSelectionScreen(
    onBack: () -> Unit = {},
    onVehicleDetails: (Map<String, Any>) -> Unit = {},
    searchLocation: String = "Accra",
    searchDates: String = "Oct 12 - Oct 15"
) {
    val context = LocalContext.current
    val repository = remember { RentalRepository() }
    val scope = rememberCoroutineScope()

    var vehicles by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var selectedFilter by remember { mutableStateOf("All Vehicles") }
    var showFilterSheet by remember { mutableStateOf(false) }

    // Filter Sheet State
    var filterCategories by remember { mutableStateOf(setOf("Sedan")) }
    var filterMaxPrice by remember { mutableFloatStateOf(1350f) }
    var filterTransmission by remember { mutableStateOf("All") }
    var filterSeating by remember { mutableStateOf("5") }
    var filterServiceType by remember { mutableStateOf("All") }
    var filterAvailability by remember { mutableStateOf("Available Only") }
    var filterLocation by remember { mutableStateOf("Accra Central") }

    // Standard high-quality fallback vehicles matching screenshots exactly
    val defaultVehicles = remember {
        listOf(
            mapOf(
                "id" to 1,
                "name" to "2023 Toyota RAV4 XLE",
                "model" to "RAV4 XLE",
                "vehicle_type" to "SUV",
                "status" to "AVAILABLE",
                "rating" to 4.9,
                "seats" to 5,
                "transmission" to "Automatic",
                "fuel_type" to "Petrol",
                "location" to "East Legon, Lagos Ave, Accra",
                "daily_rate" to 650.0,
                "image_urls" to "https://images.unsplash.com/photo-1568605117036-5fe5e7bab0b7?w=800&auto=format&fit=crop&q=80"
            ),
            mapOf(
                "id" to 2,
                "name" to "Toyota Camry",
                "model" to "Camry",
                "vehicle_type" to "Sedan",
                "status" to "AVAILABLE",
                "rating" to 4.8,
                "seats" to 5,
                "transmission" to "Automatic",
                "fuel_type" to "Petrol",
                "location" to "Osu, Accra",
                "daily_rate" to 650.0,
                "image_urls" to "https://images.unsplash.com/photo-1621007947382-bb3c3994e3fb?w=800&auto=format&fit=crop&q=80"
            ),
            mapOf(
                "id" to 3,
                "name" to "Honda CR-V",
                "model" to "CR-V",
                "vehicle_type" to "SUV",
                "status" to "BOOKED",
                "rating" to 4.9,
                "seats" to 5,
                "transmission" to "Automatic",
                "fuel_type" to "Petrol",
                "location" to "Cantonments, Accra",
                "daily_rate" to 850.0,
                "image_urls" to "https://images.unsplash.com/photo-1568605117036-5fe5e7bab0b7?w=800&auto=format&fit=crop&q=80"
            ),
            mapOf(
                "id" to 4,
                "name" to "Mercedes C300",
                "model" to "C300",
                "vehicle_type" to "Luxury Sedan",
                "status" to "RENTED",
                "rating" to 4.7,
                "seats" to 5,
                "transmission" to "Automatic",
                "fuel_type" to "Petrol",
                "location" to "Spintex, Accra",
                "daily_rate" to 1200.0,
                "image_urls" to "https://images.unsplash.com/photo-1618843479313-40f8afb4b4d8?w=800&auto=format&fit=crop&q=80"
            ),
            mapOf(
                "id" to 5,
                "name" to "Ford Ranger",
                "model" to "Ranger",
                "vehicle_type" to "Pickup 4x4",
                "status" to "MAINTENANCE",
                "rating" to 4.6,
                "seats" to 5,
                "transmission" to "Automatic",
                "fuel_type" to "Diesel",
                "location" to "Kumasi",
                "daily_rate" to 950.0,
                "image_urls" to "https://images.unsplash.com/photo-1533473359331-0135ef1b58bf?w=800&auto=format&fit=crop&q=80"
            ),
            mapOf(
                "id" to 6,
                "name" to "Toyota Corolla",
                "model" to "Corolla",
                "vehicle_type" to "Sedan",
                "status" to "AVAILABLE",
                "rating" to 4.8,
                "seats" to 5,
                "transmission" to "Automatic",
                "fuel_type" to "Petrol",
                "location" to "East Legon, Accra",
                "daily_rate" to 450.0,
                "image_urls" to "https://images.unsplash.com/photo-1590362891991-f776e747a588?w=800&auto=format&fit=crop&q=80"
            ),
            mapOf(
                "id" to 7,
                "name" to "Hyundai Tucson",
                "model" to "Tucson",
                "vehicle_type" to "SUV",
                "status" to "AVAILABLE",
                "rating" to 4.8,
                "seats" to 5,
                "transmission" to "Automatic",
                "fuel_type" to "Petrol",
                "location" to "Airport City, Accra",
                "daily_rate" to 680.0,
                "image_urls" to "https://images.unsplash.com/photo-1549399542-7e3f8b79c341?w=800&auto=format&fit=crop&q=80"
            )
        )
    }

    fun loadVehicles() {
        isLoading = true
        scope.launch {
            repository.getRentalVehicles().onSuccess { fetched ->
                if (fetched.isNotEmpty()) {
                    vehicles = fetched
                } else {
                    vehicles = defaultVehicles
                }
                isLoading = false
            }.onFailure {
                vehicles = defaultVehicles
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) { loadVehicles() }

    val displayVehicles = if (vehicles.isEmpty() && !isLoading) defaultVehicles else vehicles

    val filteredVehicles = remember(
        displayVehicles,
        selectedFilter,
        filterCategories,
        filterMaxPrice,
        filterTransmission,
        filterSeating,
        filterAvailability,
        filterLocation
    ) {
        displayVehicles.filter { v ->
            val status = (v["status"]?.toString() ?: "AVAILABLE").uppercase()
            val type = (v["vehicle_type"]?.toString() ?: v["type"]?.toString() ?: "").uppercase()
            val rate = (v["daily_rate"] as? Number)?.toDouble() ?: (v["rate"] as? Number)?.toDouble() ?: 0.0
            val trans = (v["transmission"]?.toString() ?: "Automatic").uppercase()
            val seats = (v["seats"] as? Number)?.toInt() ?: 5
            val loc = (v["location"]?.toString() ?: "").uppercase()

            val matchesTopChip = when {
                selectedFilter.startsWith("All Vehicles") -> true
                selectedFilter == "Available Only" -> status == "AVAILABLE" || status == "ACTIVE"
                selectedFilter.contains("SUV", ignoreCase = true) -> type.contains("SUV") || type.contains("4X4")
                selectedFilter.contains("Sedan", ignoreCase = true) -> type.contains("SEDAN")
                selectedFilter.contains("Luxury", ignoreCase = true) -> type.contains("LUXURY")
                selectedFilter.contains("Pickup", ignoreCase = true) -> type.contains("PICKUP") || type.contains("TRUCK")
                else -> true
            }

            val matchesPrice = rate <= filterMaxPrice + 200
            val matchesTrans = filterTransmission == "All" || trans.contains(filterTransmission.uppercase())
            val matchesAvailability = when (filterAvailability) {
                "Available Only" -> status == "AVAILABLE" || status == "ACTIVE"
                "Booked" -> status == "BOOKED"
                "Rented" -> status == "RENTED"
                else -> true
            }

            matchesTopChip && matchesPrice && matchesTrans && matchesAvailability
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
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$searchLocation • $searchDates",
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                color = Color.White
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${filteredVehicles.size} vehicles found",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }

                        IconButton(onClick = { showFilterSheet = true }) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Filter",
                                tint = Color.White
                            )
                        }
                    }
                }
            }

            // Main Content List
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
                        val filterOptions = listOf(
                            "All Vehicles (${displayVehicles.size})",
                            "Available Only",
                            "SUV & 4x4",
                            "Sedan",
                            "Luxury",
                            "Pickup"
                        )
                        items(filterOptions) { filter ->
                            val isSelected = (selectedFilter.startsWith("All Vehicles") && filter.startsWith("All Vehicles")) || selectedFilter == filter
                            Surface(
                                onClick = { selectedFilter = filter },
                                shape = RoundedCornerShape(20.dp),
                                color = if (isSelected) Color(0xFF1D4ED8) else Color.White,
                                border = if (isSelected) null else BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                shadowElevation = if (isSelected) 2.dp else 0.dp
                            ) {
                                Text(
                                    text = filter,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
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

                // Empty Filter State
                if (!isLoading && filteredVehicles.isEmpty()) {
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
                                Text("No Vehicles Found", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                                Text("No rental vehicles matched the selected filter criteria.", fontSize = 12.sp, color = Color.Gray, textAlign = TextAlign.Center)
                                Button(
                                    onClick = {
                                        selectedFilter = "All Vehicles (${displayVehicles.size})"
                                        filterCategories = setOf("Sedan")
                                        filterMaxPrice = 2500f
                                        filterAvailability = "Show All"
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8))
                                ) {
                                    Text("Reset Filters")
                                }
                            }
                        }
                    }
                }

                // Vehicle Cards List
                if (!isLoading) {
                    items(filteredVehicles) { vehicle ->
                        val name = vehicle["name"]?.toString() ?: "Rental Vehicle"
                        val type = vehicle["vehicle_type"]?.toString() ?: vehicle["type"]?.toString() ?: "Car"
                        val status = (vehicle["status"]?.toString() ?: "AVAILABLE").uppercase()
                        val rating = vehicle["rating"]?.toString() ?: "4.8"
                        val seats = (vehicle["seats"] as? Number)?.toInt() ?: 5
                        val transmission = vehicle["transmission"]?.toString() ?: "Automatic"
                        val location = vehicle["location"]?.toString() ?: "Accra"
                        val price = (vehicle["daily_rate"] as? Number)?.toDouble()
                            ?: (vehicle["rate"] as? Number)?.toDouble() ?: 650.0
                        val imageUrl = vehicle["image_urls"]?.toString()?.split(",")?.firstOrNull { it.isNotBlank() }
                            ?: "https://images.unsplash.com/photo-1621007947382-bb3c3994e3fb?w=800&auto=format&fit=crop&q=80"

                        val isAvailable = status == "AVAILABLE" || status == "ACTIVE"

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = isAvailable) { onVehicleDetails(vehicle) },
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(2.dp),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Image with Top-Left Badge Overlay
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(170.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color(0xFFF1F5F9))
                                ) {
                                    AsyncImage(
                                        model = imageUrl,
                                        contentDescription = name,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )

                                    // Status Badge at top-left of image
                                    val (badgeBg, badgeText, statusLabel) = when (status) {
                                        "AVAILABLE" -> Triple(Color(0xFFDCFCE7), Color(0xFF166534), "AVAILABLE")
                                        "BOOKED" -> Triple(Color(0xFFFEF3C7), Color(0xFFB45309), "BOOKED")
                                        "RENTED" -> Triple(Color(0xFFDBEAFE), Color(0xFF1D4ED8), "RENTED")
                                        "MAINTENANCE" -> Triple(Color(0xFFFEE2E2), Color(0xFFB91C1C), "MAINTENANCE")
                                        else -> Triple(Color(0xFFDCFCE7), Color(0xFF166534), status)
                                    }

                                    Surface(
                                        color = badgeBg,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(12.dp)
                                    ) {
                                        Text(
                                            text = statusLabel,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = badgeText,
                                            letterSpacing = 0.5.sp
                                        )
                                    }
                                }

                                // Vehicle Title & Rating Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = name,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 19.sp,
                                            color = Color(0xFF0F172A),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = type,
                                            fontSize = 12.sp,
                                            color = Color(0xFF64748B)
                                        )
                                    }

                                    Surface(
                                        color = Color(0xFFF1F5F9),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "$rating ★",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = Color(0xFF0F172A)
                                            )
                                        }
                                    }
                                }

                                // Specs & Location Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Settings,
                                            contentDescription = null,
                                            tint = Color(0xFF64748B),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "$transmission • $seats Seats",
                                            fontSize = 12.sp,
                                            color = Color(0xFF475569)
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.LocationOn,
                                            contentDescription = null,
                                            tint = Color(0xFF64748B),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = location,
                                            fontSize = 12.sp,
                                            color = Color(0xFF475569),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                HorizontalDivider(color = Color(0xFFF1F5F9), thickness = 1.dp)

                                // Price & Action Button Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.Bottom) {
                                        Text(
                                            text = "GH₵ ${price.toInt()}",
                                            fontWeight = FontWeight.Black,
                                            fontSize = 20.sp,
                                            color = Color(0xFF0F172A)
                                        )
                                        Text(
                                            text = " / day",
                                            fontSize = 12.sp,
                                            color = Color(0xFF64748B),
                                            modifier = Modifier.padding(bottom = 2.dp)
                                        )
                                    }

                                    if (isAvailable) {
                                        Button(
                                            onClick = { onVehicleDetails(vehicle) },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                                        ) {
                                            Text(
                                                text = "View Details",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = Color.White
                                            )
                                        }
                                    } else {
                                        Column(horizontalAlignment = Alignment.End) {
                                            Button(
                                                onClick = {},
                                                enabled = false,
                                                shape = RoundedCornerShape(12.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    disabledContainerColor = Color(0xFFF1F5F9),
                                                    disabledContentColor = Color(0xFF94A3B8)
                                                ),
                                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                                            ) {
                                                Text(
                                                    text = "Unavailable",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp
                                                )
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = when (status) {
                                                    "BOOKED" -> "Booked for selected dates"
                                                    "RENTED" -> "Currently on active rental"
                                                    "MAINTENANCE" -> "In scheduled maintenance"
                                                    else -> "Booked for selected dates"
                                                },
                                                fontSize = 11.sp,
                                                color = Color(0xFF64748B)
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
    }

    // Filter Vehicles Modal Bottom Sheet (Screenshot 1)
    if (showFilterSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Top Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { showFilterSheet = false }) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF0F172A))
                    }

                    Text(
                        text = "Filter Vehicles",
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        color = Color(0xFF0F172A)
                    )

                    TextButton(onClick = {
                        filterCategories = setOf("Sedan")
                        filterMaxPrice = 1350f
                        filterTransmission = "All"
                        filterSeating = "5"
                        filterServiceType = "All"
                        filterAvailability = "Available Only"
                        filterLocation = "Accra Central"
                    }) {
                        Text("Reset", fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8), fontSize = 14.sp)
                    }
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    // 1. Vehicle Category Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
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
                                    Text("Vehicle Category", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                    Text("Select multiple", fontSize = 11.sp, color = Color(0xFF64748B))
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val catList = listOf(
                                        "🚘 Sedan" to "Sedan",
                                        "🚗 SUV" to "SUV",
                                        "🛻 Pickup" to "Pickup",
                                        "💎 Luxury" to "Luxury",
                                        "🚐 Van" to "Van"
                                    )
                                    catList.forEach { (label, value) ->
                                        val isSelected = filterCategories.contains(value)
                                        Surface(
                                            onClick = {
                                                filterCategories = if (isSelected) filterCategories - value else filterCategories + value
                                            },
                                            shape = RoundedCornerShape(20.dp),
                                            color = if (isSelected) Color(0xFF1D4ED8) else Color.White,
                                            border = if (isSelected) null else BorderStroke(1.dp, Color(0xFFCBD5E1))
                                        ) {
                                            Text(
                                                text = label,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                                fontSize = 13.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) Color.White else Color(0xFF334155)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. Daily Price Range Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Daily Price Range", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                    Surface(
                                        color = Color(0xFFEFF6FF),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "GH₵ 200 - GH₵ ${filterMaxPrice.toInt()}/day",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF1D4ED8),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Text("Adjust maximum daily rental rate in Ghana Cedis", fontSize = 11.sp, color = Color(0xFF64748B))

                                Slider(
                                    value = filterMaxPrice,
                                    onValueChange = { filterMaxPrice = it },
                                    valueRange = 200f..2500f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color(0xFF1D4ED8),
                                        activeTrackColor = Color(0xFF1D4ED8),
                                        inactiveTrackColor = Color(0xFFE2E8F0)
                                    )
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("GH₵ 200", fontSize = 11.sp, color = Color(0xFF64748B))
                                    Text("GH₵ ${filterMaxPrice.toInt()}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                                    Text("GH₵ 2,500/day", fontSize = 11.sp, color = Color(0xFF64748B))
                                }
                            }
                        }
                    }

                    // 3. Transmission Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Transmission", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))

                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFFF1F5F9),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(modifier = Modifier.padding(3.dp)) {
                                        val options = listOf("All", "Automatic", "Manual")
                                        options.forEach { option ->
                                            val isSel = filterTransmission == option
                                            Surface(
                                                onClick = { filterTransmission = option },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (isSel) Color(0xFF1D4ED8) else Color.Transparent
                                            ) {
                                                Text(
                                                    text = option,
                                                    modifier = Modifier.padding(vertical = 10.dp),
                                                    textAlign = TextAlign.Center,
                                                    fontSize = 13.sp,
                                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isSel) Color.White else Color(0xFF475569)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 4. Seating Capacity Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Seating Capacity", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    val seats = listOf("2", "4", "5", "7+ Seats")
                                    seats.forEach { seatVal ->
                                        val isSel = filterSeating == seatVal
                                        Surface(
                                            onClick = { filterSeating = seatVal },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(20.dp),
                                            color = if (isSel) Color(0xFF1D4ED8) else Color.White,
                                            border = if (isSel) null else BorderStroke(1.dp, Color(0xFFCBD5E1))
                                        ) {
                                            Text(
                                                text = seatVal,
                                                modifier = Modifier.padding(vertical = 10.dp),
                                                textAlign = TextAlign.Center,
                                                fontSize = 13.sp,
                                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSel) Color.White else Color(0xFF334155)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 5. Service Type Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Service Type", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))

                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFFF1F5F9),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(modifier = Modifier.padding(3.dp)) {
                                        val types = listOf("All", "Self-drive", "Chauffeur")
                                        types.forEach { t ->
                                            val isSel = filterServiceType == t
                                            Surface(
                                                onClick = { filterServiceType = t },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (isSel) Color(0xFF1D4ED8) else Color.Transparent
                                            ) {
                                                Text(
                                                    text = t,
                                                    modifier = Modifier.padding(vertical = 10.dp),
                                                    textAlign = TextAlign.Center,
                                                    fontSize = 13.sp,
                                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isSel) Color.White else Color(0xFF475569)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 6. Availability Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Availability", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val availOptions = listOf("Show All", "Available Only", "Booked", "Rented")
                                    availOptions.forEach { opt ->
                                        val isSel = filterAvailability == opt
                                        Surface(
                                            onClick = { filterAvailability = opt },
                                            shape = RoundedCornerShape(20.dp),
                                            color = if (isSel) Color(0xFF1D4ED8) else Color.White,
                                            border = if (isSel) null else BorderStroke(1.dp, Color(0xFFCBD5E1))
                                        ) {
                                            Text(
                                                text = opt,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                                fontSize = 13.sp,
                                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSel) Color.White else Color(0xFF334155)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 7. Location Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.LocationOn, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                                    Text("Location", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val locs = listOf("Accra Central", "East Legon", "Airport City", "Tema", "Kumasi")
                                    locs.forEach { loc ->
                                        val isSel = filterLocation == loc
                                        Surface(
                                            onClick = { filterLocation = loc },
                                            shape = RoundedCornerShape(20.dp),
                                            color = if (isSel) Color(0xFF1D4ED8) else Color.White,
                                            border = if (isSel) null else BorderStroke(1.dp, Color(0xFFCBD5E1))
                                        ) {
                                            Text(
                                                text = loc,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                                fontSize = 13.sp,
                                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSel) Color.White else Color(0xFF334155)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Apply Filters Action Button
                Button(
                    onClick = { showFilterSheet = false },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "Apply Filters",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color.White
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.25f)
                        ) {
                            Text(
                                text = "5",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}
