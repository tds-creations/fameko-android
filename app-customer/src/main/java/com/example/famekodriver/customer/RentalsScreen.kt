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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.famekodriver.core.data.SessionManager
import com.example.famekodriver.core.data.repository.RentalRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RentalsScreen(
    onBack: () -> Unit = {},
    onSearchVehicles: (location: String, pickupDate: String, returnDate: String, category: String) -> Unit = { _, _, _, _ -> },
    onSelectCategory: (category: String) -> Unit = {},
    onVehicleDetails: (Map<String, Any>) -> Unit = {},
    onNavigateToDetails: (Map<String, Any>) -> Unit = {},
    onRebook: (Map<String, Any>) -> Unit = {}
) {
    val context = LocalContext.current
    val repository = remember { RentalRepository() }
    val sessionManager = remember { SessionManager(context) }
    val scope = rememberCoroutineScope()

    var isSelfDrive by remember { mutableStateOf(true) }
    var pickupLocation by remember { mutableStateOf("Accra, East Legon, Airport City...") }
    var pickupDateTime by remember { mutableStateOf("05/15/2025, 09:00 AM") }
    var returnDateTime by remember { mutableStateOf("05/18/2025, 06:00 PM") }
    var selectedCategory by remember { mutableStateOf("All") }

    var catalogVehicles by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var userRentals by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var showMyBookingsSheet by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }

    // Load live catalog vehicles and customer rentals
    LaunchedEffect(Unit) {
        isLoading = true
        val customerId = sessionManager.getCustomerId() ?: "1"
        repository.getRentalVehicles().onSuccess { vehicles ->
            catalogVehicles = vehicles
            isLoading = false
        }.onFailure {
            catalogVehicles = emptyList()
            isLoading = false
        }
        if (customerId.isNotBlank()) {
            repository.getCustomerRentals(customerId).onSuccess { list ->
                userRentals = list
            }
        }
    }

    val featuredVehicles = remember(catalogVehicles) {
        catalogVehicles.filter { (it["status"]?.toString() ?: "AVAILABLE").uppercase() == "AVAILABLE" }.take(5)
    }

    val recentlyViewed = remember(catalogVehicles) {
        catalogVehicles.takeLast(4)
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
                        Icon(
                            imageVector = Icons.Default.DirectionsCar,
                            contentDescription = "Fameko Logo",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Fameko",
                            fontWeight = FontWeight.Black,
                            fontSize = 22.sp,
                            color = Color.White
                        )
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            color = Color.White.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = "RENTALS",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(onClick = { showMyBookingsSheet = true }) {
                            BadgedBox(
                                badge = {
                                    if (userRentals.isNotEmpty()) {
                                        Badge(containerColor = Color(0xFFEF4444)) { Text("${userRentals.size}") }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.NotificationsNone, contentDescription = "My Bookings", tint = Color.White)
                            }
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
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Banner Heading
                item {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Rent a Vehicle",
                            fontWeight = FontWeight.Black,
                            fontSize = 26.sp,
                            color = Color(0xFF0F172A)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Reliable cars across Accra, Kumasi, and Takoradi.",
                            fontSize = 13.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                }

                // Primary Rental Configuration Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(2.dp),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Self-drive vs Chauffeur Mode Selector
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFF1F5F9),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(4.dp)
                                ) {
                                    Surface(
                                        onClick = { isSelfDrive = true },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelfDrive) Color(0xFF1D4ED8) else Color.Transparent,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(vertical = 10.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DirectionsCar,
                                                contentDescription = null,
                                                tint = if (isSelfDrive) Color.White else Color(0xFF475569),
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "Self-drive",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = if (isSelfDrive) Color.White else Color(0xFF475569)
                                            )
                                        }
                                    }

                                    Surface(
                                        onClick = { isSelfDrive = false },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (!isSelfDrive) Color(0xFF1D4ED8) else Color.Transparent,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(vertical = 10.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Person,
                                                contentDescription = null,
                                                tint = if (!isSelfDrive) Color.White else Color(0xFF475569),
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "Chauffeur",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = if (!isSelfDrive) Color.White else Color(0xFF475569)
                                            )
                                        }
                                    }
                                }
                            }

                            // Pickup Location
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Pickup Location", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                                OutlinedTextField(
                                    value = pickupLocation,
                                    onValueChange = { pickupLocation = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    leadingIcon = { Icon(Icons.Default.LocationOn, null, tint = Color(0xFF1D4ED8)) },
                                    singleLine = true,
                                    textStyle = LocalTextStyle.current.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                )
                            }

                            // Dates Row
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Pickup Date & Time", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                                    OutlinedTextField(
                                        value = pickupDateTime,
                                        onValueChange = { pickupDateTime = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        trailingIcon = { Icon(Icons.Default.CalendarToday, null, tint = Color(0xFF64748B), modifier = Modifier.size(18.dp)) },
                                        singleLine = true,
                                        textStyle = LocalTextStyle.current.copy(fontSize = 11.sp)
                                    )
                                }

                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Return Date & Time", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                                    OutlinedTextField(
                                        value = returnDateTime,
                                        onValueChange = { returnDateTime = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        trailingIcon = { Icon(Icons.Default.CalendarToday, null, tint = Color(0xFF64748B), modifier = Modifier.size(18.dp)) },
                                        singleLine = true,
                                        textStyle = LocalTextStyle.current.copy(fontSize = 11.sp)
                                    )
                                }
                            }

                            // Search Button
                            Button(
                                onClick = {
                                    onSearchVehicles(pickupLocation, pickupDateTime, returnDateTime, selectedCategory)
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(Icons.Default.Search, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Search Available Vehicles", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                                }
                            }
                        }
                    }
                }

                // Category Quick Filter Row
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val categories = listOf("All", "Sedan", "SUV", "Luxury", "Pickup", "Van")
                        items(categories) { category ->
                            val isSelected = selectedCategory == category
                            Surface(
                                onClick = {
                                    selectedCategory = category
                                    onSelectCategory(category)
                                },
                                shape = RoundedCornerShape(20.dp),
                                color = if (isSelected) Color(0xFF1D4ED8) else Color.White,
                                border = if (isSelected) null else BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                shadowElevation = if (isSelected) 2.dp else 0.dp
                            ) {
                                Text(
                                    text = category,
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else Color(0xFF334155)
                                )
                            }
                        }
                    }
                }

                // Featured Vehicles Section
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Featured Rental Vehicles", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFF0F172A))
                            TextButton(onClick = { onSearchVehicles(pickupLocation, pickupDateTime, returnDateTime, "All") }) {
                                Text("See all", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8))
                            }
                        }

                        if (isLoading) {
                            Box(modifier = Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = Color(0xFF1D4ED8))
                            }
                        } else if (featuredVehicles.isEmpty()) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                            ) {
                                Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("No vehicles available in marketplace", fontSize = 13.sp, color = Color(0xFF64748B))
                                }
                            }
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(featuredVehicles) { vehicle ->
                                    val name = vehicle["name"]?.toString() ?: vehicle["model"]?.toString() ?: "Toyota RAV4"
                                    val type = vehicle["vehicle_type"]?.toString() ?: "SUV"
                                    val dailyRate = (vehicle["daily_rate"] as? Number)?.toDouble() ?: 650.0
                                    val imageUrl = (vehicle["image_urls"]?.toString() ?: "").split(",").firstOrNull { it.isNotBlank() } ?: ""

                                    Card(
                                        modifier = Modifier
                                            .width(220.dp)
                                            .clickable { onVehicleDetails(vehicle) },
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color.White),
                                        elevation = CardDefaults.cardElevation(2.dp),
                                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(110.dp)
                                                    .clip(RoundedCornerShape(12.dp))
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
                                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                                        Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(32.dp))
                                                    }
                                                }

                                                Surface(
                                                    color = Color(0xFFDCFCE7),
                                                    shape = RoundedCornerShape(6.dp),
                                                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                                                ) {
                                                    Text("AVAILABLE", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF166534), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                                }
                                            }

                                            Text(name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(type, fontSize = 11.sp, color = Color(0xFF64748B))

                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                Text("GH₵ ${dailyRate.toInt()}/day", fontWeight = FontWeight.Black, fontSize = 13.sp, color = Color(0xFF1D4ED8))
                                                Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(6.dp)) {
                                                    Text("View", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Recently Viewed / Popular Choices
                if (recentlyViewed.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Recently Viewed Vehicles", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFF0F172A))

                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                recentlyViewed.forEach { vehicle ->
                                    val name = vehicle["name"]?.toString() ?: vehicle["model"]?.toString() ?: "Toyota Corolla"
                                    val type = vehicle["vehicle_type"]?.toString() ?: "Sedan"
                                    val dailyRate = (vehicle["daily_rate"] as? Number)?.toDouble() ?: 450.0
                                    val imageUrl = (vehicle["image_urls"]?.toString() ?: "").split(",").firstOrNull { it.isNotBlank() } ?: ""

                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onVehicleDetails(vehicle) },
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color.White),
                                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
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
                                                if (imageUrl.isNotBlank()) {
                                                    AsyncImage(
                                                        model = imageUrl,
                                                        contentDescription = name,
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
                                                Text(name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                                                Spacer(Modifier.height(2.dp))
                                                Text("$type • Automatic", fontSize = 11.sp, color = Color(0xFF64748B))
                                            }

                                            Column(horizontalAlignment = Alignment.End) {
                                                Text("GH₵ ${dailyRate.toInt()}", fontWeight = FontWeight.Black, fontSize = 15.sp, color = Color(0xFF0F172A))
                                                Text("/ day", fontSize = 10.sp, color = Color(0xFF64748B))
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
    }

    // Modal Sheet for Customer Active/Past Bookings
    if (showMyBookingsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMyBookingsSheet = false },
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
                    Text("My Rental Bookings", fontWeight = FontWeight.Black, fontSize = 20.sp, color = Color(0xFF0F172A))
                    IconButton(onClick = { showMyBookingsSheet = false }) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                if (userRentals.isEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("No rental bookings yet", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                            Text("Search and reserve your first car rental across Accra, Kumasi, or Takoradi.", fontSize = 12.sp, color = Color(0xFF64748B), textAlign = TextAlign.Center)
                        }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.heightIn(max = 350.dp)) {
                        items(userRentals) { rental ->
                            val code = rental["booking_code"]?.toString() ?: "FMK-84920"
                            val vName = rental["vehicle_name"]?.toString() ?: "Toyota RAV4 XLE"
                            val status = (rental["status"]?.toString() ?: "ACTIVE").uppercase()
                            val price = (rental["total_price"] as? Number)?.toDouble() ?: 1950.0

                            Surface(
                                onClick = {
                                    showMyBookingsSheet = false
                                    onNavigateToDetails(rental)
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFEFF6FF),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("#$code", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                                        Text(vName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                                        Text("GH₵ ${price.toInt()} • $status", fontSize = 11.sp, color = Color(0xFF64748B))
                                    }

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
