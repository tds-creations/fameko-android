package com.example.famekodriver.customer

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleDetailsScreen(
    vehicle: Map<String, Any>,
    onBack: () -> Unit = {},
    onBookNow: (Map<String, Any>) -> Unit = {}
) {
    val context = LocalContext.current
    val name = vehicle["name"]?.toString() ?: vehicle["vehicle_name"]?.toString() ?: "Vehicle"
    val type = vehicle["vehicle_type"]?.toString() ?: vehicle["type"]?.toString() ?: ""
    val dailyRate = ((vehicle["daily_rate"] ?: vehicle["rate"]) as? Number)?.toDouble() ?: 0.0
    val status = (vehicle["status"]?.toString() ?: "AVAILABLE").uppercase()
    val isAvailable = status == "AVAILABLE" || status == "ACTIVE"

    val rawSeats = (vehicle["seats"] as? Number)?.toInt()
        ?: (vehicle["seating_capacity"] as? Number)?.toInt()
        ?: vehicle["seats"]?.toString()?.toDoubleOrNull()?.toInt()
        ?: vehicle["seats"]?.toString()?.toIntOrNull()
        ?: vehicle["seating_capacity"]?.toString()?.toDoubleOrNull()?.toInt()
    val seats = if (rawSeats != null && rawSeats > 0) "$rawSeats Seats" else ""
    val transmission = vehicle["transmission"]?.toString() ?: ""
    val fuelType = vehicle["fuel_type"]?.toString() ?: ""
    val location = vehicle["location"]?.toString() ?: vehicle["pickup_location"]?.toString() ?: vehicle["region"]?.toString() ?: ""
    val description = vehicle["description"]?.toString()
    val ownerName = (vehicle["owner_name"] ?: vehicle["driver_name"] ?: vehicle["company_name"] ?: vehicle["full_name"])?.toString() ?: ""
    val ownerInitials = if (ownerName.length >= 2) ownerName.take(2).uppercase() else ownerName.uppercase()

    val vehicleImages = extractVehicleImages(vehicle)
    var selectedImageIndex by remember(vehicle) { mutableStateOf(0) }
    val mainImageUrl = vehicleImages.getOrNull(selectedImageIndex) ?: vehicleImages.firstOrNull() ?: ""

    // Interactive Rental Selection State
    var selectedDurationDays by remember { mutableIntStateOf(1) }
    var isSelfDrive by remember { mutableStateOf(true) }
    val totalPrice = dailyRate * selectedDurationDays

    Scaffold(
        bottomBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shadowElevation = 12.dp,
                color = Color.White
            ) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                        .navigationBarsPadding(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Est. Total (${selectedDurationDays}d)", fontSize = 11.sp, color = Color(0xFF64748B))
                        Text(
                            text = if (totalPrice > 0) "GH₵ ${totalPrice.toInt()}" else "Request Quote",
                            fontWeight = FontWeight.Black,
                            fontSize = 20.sp,
                            color = Color(0xFF1D4ED8)
                        )
                    }

                    Button(
                        onClick = {
                            if (isAvailable) {
                                val selectedVehicleMap = vehicle + mapOf(
                                    "selected_days" to selectedDurationDays,
                                    "is_self_drive" to isSelfDrive,
                                    "total_price" to totalPrice
                                )
                                onBookNow(selectedVehicleMap)
                            } else {
                                Toast.makeText(context, "This vehicle is currently $status and cannot be booked.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = isAvailable,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isAvailable) Color(0xFF1D4ED8) else Color(0xFF94A3B8)
                        ),
                        modifier = Modifier
                            .height(50.dp)
                            .width(180.dp)
                    ) {
                        Text(
                            text = if (isAvailable) "Book Vehicle" else status,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color.White
                        )
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color(0xFFF8FAFC)),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Main Hero Gallery Image
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .background(Color(0xFFE2E8F0))
                ) {
                    if (mainImageUrl.isNotBlank()) {
                        AsyncImage(
                            model = mainImageUrl,
                            contentDescription = name,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF94A3B8), modifier = Modifier.size(48.dp))
                                Text("No vehicle images uploaded yet", fontSize = 12.sp, color = Color(0xFF64748B))
                            }
                        }
                    }

                    // Back Navigation Button
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(16.dp)
                            .size(40.dp)
                            .align(Alignment.TopStart)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = Color(0xFF0F172A),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // Status Badge
                    Surface(
                        color = if (isAvailable) Color(0xFFDCFCE7) else Color(0xFFFEE2E2),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(16.dp)
                            .align(Alignment.TopEnd)
                    ) {
                        Text(
                            text = "• $status",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isAvailable) Color(0xFF166534) else Color(0xFFB91C1C),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Image Thumbnails Row (if multiple images uploaded)
            if (vehicleImages.size > 1) {
                item {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(vehicleImages.size) { idx ->
                            val url = vehicleImages[idx]
                            val isSelected = idx == selectedImageIndex
                            Surface(
                                onClick = { selectedImageIndex = idx },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(2.dp, if (isSelected) Color(0xFF1D4ED8) else Color.Transparent),
                                modifier = Modifier.size(80.dp, 60.dp)
                            ) {
                                AsyncImage(
                                    model = url,
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }
                    }
                }
            }

            // Vehicle Header & Specs Card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(name, fontWeight = FontWeight.Black, fontSize = 20.sp, color = Color(0xFF0F172A))
                                if (location.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                                        Text(location, fontSize = 13.sp, color = Color(0xFF64748B))
                                    }
                                }
                            }

                            if (type.isNotBlank()) {
                                Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(8.dp)) {
                                    Text(type, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF1D4ED8), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                }
                            }
                        }

                        val hasSpecs = seats.isNotBlank() || transmission.isNotBlank() || fuelType.isNotBlank()
                        if (hasSpecs) {
                            HorizontalDivider(color = Color(0xFFF1F5F9))

                            // Specs Grid
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (seats.isNotBlank()) {
                                    SpecCard(icon = Icons.Default.EventSeat, title = "Capacity", value = seats, modifier = Modifier.weight(1f))
                                }
                                if (transmission.isNotBlank()) {
                                    SpecCard(icon = Icons.Default.Settings, title = "Gearbox", value = transmission, modifier = Modifier.weight(1f))
                                }
                                if (fuelType.isNotBlank()) {
                                    SpecCard(icon = Icons.Default.LocalGasStation, title = "Fuel", value = fuelType, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // Rental Service Mode & Duration Selector Card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("Rental Options", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))

                        // 1. Service Type Toggle
                        Surface(
                            shape = RoundedCornerShape(14.dp),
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
                                    color = if (isSelfDrive) Color(0xFF1D4ED8) else Color.Transparent
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.DirectionsCar, null, tint = if (isSelfDrive) Color.White else Color(0xFF475569), modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Self-drive", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (isSelfDrive) Color.White else Color(0xFF475569))
                                    }
                                }

                                Surface(
                                    onClick = { isSelfDrive = false },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (!isSelfDrive) Color(0xFF1D4ED8) else Color.Transparent
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Person, null, tint = if (!isSelfDrive) Color.White else Color(0xFF475569), modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Chauffeur", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (!isSelfDrive) Color.White else Color(0xFF475569))
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        // 2. Duration Selector Chips
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Select Duration", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF64748B))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(1, 3, 7, 14).forEach { days ->
                                    val isSelected = selectedDurationDays == days
                                    Surface(
                                        onClick = { selectedDurationDays = days },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSelected) Color(0xFFEFF6FF) else Color(0xFFF8FAFC),
                                        border = BorderStroke(1.5.dp, if (isSelected) Color(0xFF1D4ED8) else Color(0xFFE2E8F0)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "$days ${if (days == 1) "Day" else "Days"}",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) Color(0xFF1D4ED8) else Color(0xFF475569)
                                            )
                                        }
                                    }
                                }
                            }

                            // Custom Day Counter Stepper
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Custom Days", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        onClick = { if (selectedDurationDays > 1) selectedDurationDays-- },
                                        shape = CircleShape,
                                        color = Color(0xFFF1F5F9),
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Remove, null, tint = Color(0xFF0F172A), modifier = Modifier.size(16.dp))
                                        }
                                    }

                                    Text(
                                        text = "$selectedDurationDays Day${if (selectedDurationDays == 1) "" else "s"}",
                                        fontWeight = FontWeight.Black,
                                        fontSize = 14.sp,
                                        color = Color(0xFF1D4ED8)
                                    )

                                    Surface(
                                        onClick = { if (selectedDurationDays < 30) selectedDurationDays++ },
                                        shape = CircleShape,
                                        color = Color(0xFFEFF6FF),
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Add, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Dynamic Rental Pricing Summary Card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Rental Pricing Summary", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Daily Rate", fontSize = 13.sp, color = Color(0xFF64748B))
                            Text(if (dailyRate > 0) "GH₵ ${dailyRate.toInt()} / day" else "Quote", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Selected Duration", fontSize = 13.sp, color = Color(0xFF64748B))
                            Text("$selectedDurationDays Day${if (selectedDurationDays == 1) "" else "s"}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Service Option", fontSize = 13.sp, color = Color(0xFF64748B))
                            Text(if (isSelfDrive) "Self-Drive" else "Chauffeur Driven", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Estimated Total Fare", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                            Text(
                                text = if (totalPrice > 0) "GH₵ ${totalPrice.toInt()}" else "Quote",
                                fontWeight = FontWeight.Black,
                                fontSize = 20.sp,
                                color = Color(0xFF1D4ED8)
                            )
                        }
                    }
                }
            }

            // About Vehicle Description Card (if present)
            if (!description.isNullOrBlank()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("About This Vehicle", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                            Text(description, fontSize = 13.sp, color = Color(0xFF475569), lineHeight = 18.sp)
                        }
                    }
                }
            }

            // Fleet Owner Card
            if (ownerName.isNotBlank()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Fleet Owner", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFFDBEAFE),
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(ownerInitials, fontWeight = FontWeight.Black, fontSize = 16.sp, color = Color(0xFF1D4ED8))
                                        }
                                    }

                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(ownerName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                                            Icon(Icons.Default.Verified, contentDescription = null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                                        }
                                        if (location.isNotBlank()) {
                                            Spacer(Modifier.height(2.dp))
                                            Text("Verified Partner • $location", fontSize = 12.sp, color = Color(0xFF64748B))
                                        }
                                    }
                                }

                                Button(
                                    onClick = { Toast.makeText(context, "Opening chat with owner...", Toast.LENGTH_SHORT).show() },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEFF6FF)),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text("Message", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8))
                                }
                            }
                        }
                    }
                }
            }

            // Booking Availability Info Box
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFF1F5F9)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFF64748B), modifier = Modifier.size(20.dp))
                        Text(
                            text = "Booking Availability: Vehicles marked as BOOKED, RENTED, or MAINTENANCE automatically disable the Request Rental button with a clear reason so you never double-book.",
                            fontSize = 12.sp,
                            color = Color(0xFF475569),
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SpecCard(icon: ImageVector, title: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFEFF6FF),
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                }
            }

            Column {
                Text(title, fontSize = 11.sp, color = Color(0xFF64748B))
                Spacer(Modifier.height(2.dp))
                Text(value, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
            }
        }
    }
}

private fun extractVehicleImages(vehicle: Map<String, Any>): List<String> {
    val list = mutableListOf<String>()
    val rawUrls = (vehicle["image_urls"] ?: vehicle["images"] ?: vehicle["vehicle_images"] ?: vehicle["image_url"] ?: vehicle["image"] ?: vehicle["vehicle_image"])
    
    if (rawUrls is List<*>) {
        rawUrls.forEach { item ->
            val str = item?.toString()?.trim() ?: ""
            if (str.isNotBlank() && (str.startsWith("http") || str.startsWith("content://") || str.startsWith("file://"))) {
                list.add(str)
            }
        }
    } else if (rawUrls is String) {
        rawUrls.split(",").forEach { item ->
            val str = item.trim()
            if (str.isNotBlank() && (str.startsWith("http") || str.startsWith("content://") || str.startsWith("file://"))) {
                list.add(str)
            }
        }
    }
    
    return list.distinct()
}
