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

    fun loadVehicles() {
        isLoading = true
        scope.launch {
            repository.getRentalVehicles().onSuccess { fetched ->
                vehicles = fetched
                isLoading = false
            }.onFailure {
                vehicles = emptyList()
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) { loadVehicles() }

    val filteredVehicles = remember(
        vehicles,
        selectedFilter,
        filterCategories,
        filterMaxPrice,
        filterTransmission,
        filterSeating,
        filterAvailability,
        filterLocation
    ) {
        vehicles.filter { v ->
            val status = (v["status"]?.toString() ?: "AVAILABLE").uppercase()
            val type = (v["vehicle_type"]?.toString() ?: v["type"]?.toString() ?: "").uppercase()
            val rate = (v["daily_rate"] as? Number)?.toDouble() ?: (v["rate"] as? Number)?.toDouble() ?: 0.0
            val trans = (v["transmission"]?.toString() ?: "Automatic").uppercase()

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
                        .padding(horizontal = 16.dp, vertical = 8.dp)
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

            // Scrollable Content
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Top Filter Chips Row
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val filters = listOf(
                            "All Vehicles (${vehicles.size})",
                            "Available Only",
                            "SUV & 4x4",
                            "Sedans",
                            "Luxury Cars",
                            "Pickups"
                        )
                        items(filters) { filterLabel ->
                            val isSelected = selectedFilter == filterLabel || (selectedFilter.startsWith("All Vehicles") && filterLabel.startsWith("All Vehicles"))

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

                // Loading Indicator, Empty State, or Vehicles List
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
                } else if (filteredVehicles.isEmpty()) {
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

                                Text("No vehicles available", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                                Text("There are no vehicles matching your search criteria at this location.", fontSize = 13.sp, color = Color(0xFF64748B), textAlign = TextAlign.Center, lineHeight = 18.sp)

                                Button(
                                    onClick = { selectedFilter = "All Vehicles" },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                                    modifier = Modifier.fillMaxWidth().height(46.dp)
                                ) {
                                    Text("Clear Filters", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                } else {
                    items(filteredVehicles) { vehicle ->
                        val name = vehicle["name"]?.toString() ?: vehicle["model"]?.toString() ?: "Toyota RAV4"
                        val type = vehicle["vehicle_type"]?.toString() ?: "SUV"
                        val status = (vehicle["status"]?.toString() ?: "AVAILABLE").uppercase()
                        val rating = (vehicle["rating"] as? Number)?.toDouble() ?: 4.8
                        val seats = (vehicle["seats"] as? Number)?.toInt() ?: 5
                        val transmission = vehicle["transmission"]?.toString() ?: "Automatic"
                        val location = vehicle["location"]?.toString() ?: "Greater Accra"
                        val dailyRate = (vehicle["daily_rate"] as? Number)?.toDouble() ?: 650.0
                        val imageUrl = (vehicle["image_urls"]?.toString() ?: vehicle["image"]?.toString() ?: "").split(",").firstOrNull { it.isNotBlank() } ?: ""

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
                                // Photo + Availability Badge
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(180.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color(0xFFF1F5F9))
                                ) {
                                    if (imageUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = imageUrl,
                                            contentDescription = name,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(48.dp))
                                        }
                                    }

                                    Surface(
                                        color = if (status == "AVAILABLE") Color(0xFFDCFCE7) else Color(0xFFFEF3C7),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
                                    ) {
                                        Text(
                                            text = status,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (status == "AVAILABLE") Color(0xFF166534) else Color(0xFFB45309),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                // Name + Rating
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(name, fontWeight = FontWeight.Black, fontSize = 18.sp, color = Color(0xFF0F172A))
                                        Spacer(Modifier.height(2.dp))
                                        Text(type, fontSize = 12.sp, color = Color(0xFF64748B))
                                    }

                                    Surface(color = Color(0xFFF8FAFC), shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
                                        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(String.format("%.1f", rating), fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))
                                            Icon(Icons.Default.Star, null, tint = Color(0xFFF59E0B), modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }

                                // Specs Row
                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(Icons.Default.Settings, null, tint = Color(0xFF64748B), modifier = Modifier.size(15.dp))
                                        Text("$transmission • $seats Seats", fontSize = 12.sp, color = Color(0xFF475569))
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(Icons.Default.LocationOn, null, tint = Color(0xFF64748B), modifier = Modifier.size(15.dp))
                                        Text(location.take(18), fontSize = 12.sp, color = Color(0xFF475569), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }

                                HorizontalDivider(color = Color(0xFFF1F5F9))

                                // Price + View Details Button
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.Bottom) {
                                        Text("GH₵ ${dailyRate.toInt()}", fontWeight = FontWeight.Black, fontSize = 20.sp, color = Color(0xFF0F172A))
                                        Text(" / day", fontSize = 12.sp, color = Color(0xFF64748B))
                                    }

                                    Button(
                                        onClick = { onVehicleDetails(vehicle) },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                                    ) {
                                        Text("View Details", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Filter Sheet Modal
    if (showFilterSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color.White,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Filter Vehicles", fontWeight = FontWeight.Black, fontSize = 20.sp, color = Color(0xFF0F172A))
                    TextButton(onClick = {
                        filterCategories = setOf("Sedan")
                        filterMaxPrice = 1350f
                        filterTransmission = "All"
                        filterAvailability = "Available Only"
                        showFilterSheet = false
                    }) {
                        Text("Reset All", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8))
                    }
                }

                HorizontalDivider(color = Color(0xFFF1F5F9))

                // Max Price Slider
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Max Daily Rate: GH₵ ${filterMaxPrice.toInt()}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                    Slider(
                        value = filterMaxPrice,
                        onValueChange = { filterMaxPrice = it },
                        valueRange = 200f..2500f,
                        colors = SliderDefaults.colors(thumbColor = Color(0xFF1D4ED8), activeTrackColor = Color(0xFF1D4ED8))
                    )
                }

                // Transmission Filter
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Transmission", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("All", "Automatic", "Manual").forEach { trans ->
                            val isSelected = filterTransmission == trans
                            Surface(
                                onClick = { filterTransmission = trans },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) Color(0xFF1D4ED8) else Color(0xFFF1F5F9),
                                modifier = Modifier.weight(1f).height(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(trans, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = if (isSelected) Color.White else Color(0xFF0F172A))
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = { showFilterSheet = false },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Apply Filters", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                }
            }
        }
    }
}
