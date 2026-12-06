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

    var userRentals by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var showMyBookingsSheet by remember { mutableStateOf(false) }

    // Featured Vehicles Fallback Data matching screenshots
    val featuredVehicles = remember {
        listOf(
            mapOf(
                "id" to 5,
                "name" to "Toyota Corolla",
                "model" to "Corolla",
                "vehicle_type" to "Sedan",
                "status" to "AVAILABLE",
                "rating" to 4.8,
                "seats" to 5,
                "fuel_type" to "Petrol",
                "transmission" to "Automatic",
                "daily_rate" to 450.0,
                "image_urls" to "https://images.unsplash.com/photo-1590362891991-f776e747a588?w=800&auto=format&fit=crop&q=80"
            ),
            mapOf(
                "id" to 6,
                "name" to "Hyundai Tucson",
                "model" to "Tucson",
                "vehicle_type" to "SUV",
                "status" to "AVAILABLE",
                "rating" to 4.8,
                "seats" to 5,
                "fuel_type" to "Petrol",
                "transmission" to "Automatic",
                "daily_rate" to 680.0,
                "image_urls" to "https://images.unsplash.com/photo-1549399542-7e3f8b79c341?w=800&auto=format&fit=crop&q=80"
            ),
            mapOf(
                "id" to 7,
                "name" to "Toyota Hilux 4x4",
                "model" to "Hilux",
                "vehicle_type" to "Pickup",
                "status" to "AVAILABLE",
                "rating" to 4.9,
                "seats" to 5,
                "fuel_type" to "Diesel",
                "transmission" to "Automatic",
                "daily_rate" to 850.0,
                "image_urls" to "https://images.unsplash.com/photo-1559416523-140ddc3d238c?w=800&auto=format&fit=crop&q=80"
            )
        )
    }

    // Recently Viewed Vehicles Fallback Data matching screenshots
    val recentlyViewed = remember {
        listOf(
            mapOf(
                "id" to 8,
                "name" to "Kia Sportage",
                "vehicle_type" to "SUV",
                "transmission" to "Automatic",
                "daily_rate" to 620.0,
                "image_urls" to "https://images.unsplash.com/photo-1583121274602-3e2820c69888?w=800&auto=format&fit=crop&q=80"
            ),
            mapOf(
                "id" to 1,
                "name" to "Toyota Camry",
                "vehicle_type" to "Sedan",
                "transmission" to "Automatic",
                "daily_rate" to 650.0,
                "image_urls" to "https://images.unsplash.com/photo-1621007947382-bb3c3994e3fb?w=800&auto=format&fit=crop&q=80"
            )
        )
    }

    // Load customer active/past rentals
    LaunchedEffect(Unit) {
        val customerId = sessionManager.getCustomerId() ?: ""
        if (customerId.isNotBlank()) {
            repository.getCustomerRentals(customerId).onSuccess { list ->
                userRentals = list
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
                            contentDescription = "Fameko Logo",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Fameko",
                            fontWeight = FontWeight.Black,
                            fontSize = 20.sp,
                            color = Color.White
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (userRentals.isNotEmpty()) {
                            IconButton(onClick = { showMyBookingsSheet = true }) {
                                BadgedBox(
                                    badge = {
                                        Badge(containerColor = Color(0xFFEF4444)) {
                                            Text(userRentals.size.toString(), color = Color.White)
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ReceiptLong,
                                        contentDescription = "My Rentals",
                                        tint = Color.White
                                    )
                                }
                            }
                        }

                        IconButton(onClick = {
                            Toast.makeText(context, "No new notifications", Toast.LENGTH_SHORT).show()
                        }) {
                            BadgedBox(
                                badge = {
                                    Badge(containerColor = Color(0xFFEF4444))
                                }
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
            }

            // Main Content Scroll Column
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Title & Subtitle Section
                item {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Rent a Vehicle",
                            fontWeight = FontWeight.Black,
                            fontSize = 26.sp,
                            color = Color(0xFF0F172A)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Reliable cars across Accra, Kumasi, and Takoradi.",
                            fontSize = 14.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                }

                // Search & Booking Parameters Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(2.dp),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Mode Segmented Toggle (Self-drive vs Chauffeur)
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFFF1F5F9),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Surface(
                                        onClick = { isSelfDrive = true },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelfDrive) Color(0xFF1D4ED8) else Color.Transparent,
                                        shadowElevation = if (isSelfDrive) 2.dp else 0.dp
                                    ) {
                                        Text(
                                            text = "⚡ Self-drive",
                                            modifier = Modifier.padding(vertical = 10.dp),
                                            textAlign = TextAlign.Center,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelfDrive) Color.White else Color(0xFF475569)
                                        )
                                    }

                                    Surface(
                                        onClick = { isSelfDrive = false },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (!isSelfDrive) Color(0xFF1D4ED8) else Color.Transparent,
                                        shadowElevation = if (!isSelfDrive) 2.dp else 0.dp
                                    ) {
                                        Text(
                                            text = "🧑‍✈️ Chauffeur",
                                            modifier = Modifier.padding(vertical = 10.dp),
                                            textAlign = TextAlign.Center,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (!isSelfDrive) Color.White else Color(0xFF475569)
                                        )
                                    }
                                }
                            }

                            // Pickup Location Field
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Pickup Location",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF334155)
                                )

                                OutlinedTextField(
                                    value = pickupLocation,
                                    onValueChange = { pickupLocation = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.LocationOn,
                                            contentDescription = null,
                                            tint = Color(0xFF1D4ED8)
                                        )
                                    },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Color(0xFF1D4ED8),
                                        unfocusedBorderColor = Color(0xFFCBD5E1)
                                    ),
                                    singleLine = true
                                )
                            }

                            // Pickup Date & Time Field
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Pickup Date & Time",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF334155)
                                )

                                Surface(
                                    onClick = {
                                        Toast.makeText(context, "Selected Pickup Date", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Default.Event,
                                                contentDescription = null,
                                                tint = Color(0xFF64748B),
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                text = pickupDateTime,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = Color(0xFF0F172A)
                                            )
                                        }
                                        Icon(
                                            Icons.Default.CalendarMonth,
                                            contentDescription = null,
                                            tint = Color(0xFF64748B),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            // Return Date & Time Field
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Return Date & Time",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF334155)
                                )

                                Surface(
                                    onClick = {
                                        Toast.makeText(context, "Selected Return Date", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Default.Event,
                                                contentDescription = null,
                                                tint = Color(0xFF64748B),
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                text = returnDateTime,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = Color(0xFF0F172A)
                                            )
                                        }
                                        Icon(
                                            Icons.Default.CalendarMonth,
                                            contentDescription = null,
                                            tint = Color(0xFF64748B),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            // Search Action Button
                            Button(
                                onClick = {
                                    onSearchVehicles(pickupLocation, pickupDateTime, returnDateTime, selectedCategory)
                                },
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
                                    Icon(
                                        Icons.Default.Search,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Search Available Vehicles",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }

                // Category Filter Chips
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val categories = listOf("All", "Sedan", "SUV", "Luxury", "Pickup")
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
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else Color(0xFF334155)
                                )
                            }
                        }
                    }
                }

                // Featured Rental Vehicles Header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Featured Rental Vehicles",
                            fontWeight = FontWeight.Black,
                            fontSize = 18.sp,
                            color = Color(0xFF0F172A)
                        )
                        TextButton(onClick = {
                            onSearchVehicles(pickupLocation, pickupDateTime, returnDateTime, selectedCategory)
                        }) {
                            Text(
                                text = "See all",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = Color(0xFF1D4ED8)
                            )
                        }
                    }
                }

                // Featured Rental Vehicles Cards
                val filteredFeatured = featuredVehicles.filter { v ->
                    selectedCategory == "All" || (v["vehicle_type"]?.toString() ?: "").equals(selectedCategory, ignoreCase = true)
                }

                items(filteredFeatured) { vehicle ->
                    val name = vehicle["name"]?.toString() ?: "Rental Car"
                    val type = vehicle["vehicle_type"]?.toString() ?: "Sedan"
                    val fuel = vehicle["fuel_type"]?.toString() ?: "Petrol"
                    val transmission = vehicle["transmission"]?.toString() ?: "Automatic"
                    val seats = (vehicle["seats"] as? Number)?.toInt() ?: 5
                    val price = (vehicle["daily_rate"] as? Number)?.toDouble() ?: 450.0
                    val imageUrl = vehicle["image_urls"]?.toString() ?: "https://images.unsplash.com/photo-1590362891991-f776e747a588?w=800&auto=format&fit=crop&q=80"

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
                            // Image with • AVAILABLE badge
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

                                Surface(
                                    color = Color(0xFFDCFCE7),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .background(Color(0xFF166534), CircleShape)
                                        )
                                        Text(
                                            text = "AVAILABLE",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF166534),
                                            letterSpacing = 0.5.sp
                                        )
                                    }
                                }
                            }

                            // Vehicle Title & Category Tag
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = name,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 19.sp,
                                    color = Color(0xFF0F172A)
                                )

                                Surface(
                                    color = Color(0xFFF1F5F9),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = type,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF475569),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            // Specs Row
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
                                    Text(transmission, fontSize = 12.sp, color = Color(0xFF475569))
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Default.LocalGasStation,
                                        contentDescription = null,
                                        tint = Color(0xFF64748B),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(fuel, fontSize = 12.sp, color = Color(0xFF475569))
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Person,
                                        contentDescription = null,
                                        tint = Color(0xFF64748B),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text("$seats Seats", fontSize = 12.sp, color = Color(0xFF475569))
                                }
                            }

                            HorizontalDivider(color = Color(0xFFF1F5F9), thickness = 1.dp)

                            // Price & Book Now Button Row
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
                                        text = " /day",
                                        fontSize = 12.sp,
                                        color = Color(0xFF64748B),
                                        modifier = Modifier.padding(bottom = 2.dp)
                                    )
                                }

                                Surface(
                                    onClick = { onVehicleDetails(vehicle) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFFEFF6FF)
                                ) {
                                    Text(
                                        text = "Book Now",
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = Color(0xFF1D4ED8)
                                    )
                                }
                            }
                        }
                    }
                }

                // Recently Viewed Vehicles Section Header
                item {
                    Text(
                        text = "Recently Viewed Vehicles",
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        color = Color(0xFF0F172A)
                    )
                }

                // Recently Viewed Vehicles Horizontal Row
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(recentlyViewed) { vehicle ->
                            val name = vehicle["name"]?.toString() ?: "Car"
                            val type = vehicle["vehicle_type"]?.toString() ?: "SUV"
                            val trans = vehicle["transmission"]?.toString() ?: "Automatic"
                            val price = (vehicle["daily_rate"] as? Number)?.toDouble() ?: 620.0
                            val imageUrl = vehicle["image_urls"]?.toString() ?: "https://images.unsplash.com/photo-1583121274602-3e2820c69888?w=800&auto=format&fit=crop&q=80"

                            Card(
                                modifier = Modifier
                                    .width(260.dp)
                                    .clickable { onVehicleDetails(vehicle) },
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                elevation = CardDefaults.cardElevation(1.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(70.dp, 60.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFFF1F5F9))
                                    ) {
                                        AsyncImage(
                                            model = imageUrl,
                                            contentDescription = name,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = Color(0xFF0F172A),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "$type • $trans",
                                            fontSize = 11.sp,
                                            color = Color(0xFF64748B)
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = "GH₵ ${price.toInt()}/day",
                                            fontWeight = FontWeight.ExtraBold,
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

    // Modal Sheet for Active/Past Bookings (if requested or clicked)
    if (showMyBookingsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMyBookingsSheet = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "My Rental Bookings",
                    fontWeight = FontWeight.Black,
                    fontSize = 20.sp,
                    color = Color(0xFF0F172A)
                )

                if (userRentals.isEmpty()) {
                    Text("No rental bookings found.", fontSize = 14.sp, color = Color.Gray)
                } else {
                    userRentals.forEach { rental ->
                        val vName = rental["vehicle_name"]?.toString() ?: rental["name"]?.toString() ?: "Rental Car"
                        val code = rental["booking_code"]?.toString() ?: "FAM-${rental["id"]}"
                        val status = rental["status"]?.toString() ?: "ACTIVE"
                        val price = (rental["total_price"] as? Number)?.toDouble() ?: 0.0

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showMyBookingsSheet = false
                                    onNavigateToDetails(rental)
                                },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(vName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                    Text("#$code • $status", fontSize = 12.sp, color = Color(0xFF1D4ED8), fontWeight = FontWeight.Medium)
                                }
                                Text(
                                    text = com.example.famekodriver.core.utils.CurrencyUtils.formatCedi(price),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 15.sp,
                                    color = Color(0xFF0F172A)
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = { showMyBookingsSheet = false },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8))
                ) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
