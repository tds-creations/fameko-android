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
    val type = vehicle["vehicle_type"]?.toString() ?: vehicle["type"]?.toString() ?: "SUV"
    val dailyRate = (vehicle["daily_rate"] as? Number)?.toDouble()
        ?: (vehicle["rate"] as? Number)?.toDouble() ?: 0.0
    val status = (vehicle["status"]?.toString() ?: "AVAILABLE").uppercase()
    val isAvailable = status == "AVAILABLE" || status == "ACTIVE"

    val seatsVal = vehicle["seats"]?.toString() ?: "5"
    val seats = if (seatsVal.endsWith("Seats") || seatsVal.endsWith("Seat")) seatsVal else "$seatsVal Seats"
    val transmission = vehicle["transmission"]?.toString() ?: "Automatic"
    val fuelType = vehicle["fuel_type"]?.toString() ?: "Petrol"
    val location = vehicle["location"]?.toString() ?: "Greater Accra Metro"
    val description = vehicle["description"]?.toString()
    val ownerName = vehicle["owner_name"]?.toString() 
        ?: vehicle["company_name"]?.toString() 
        ?: vehicle["owner_company"]?.toString() 
        ?: "Fameko Fleet Partner"
    val ownerInitials = if (ownerName.length >= 2) ownerName.take(2).uppercase() else "FF"

    val vehicleImages = extractVehicleImages(vehicle)
    var selectedImageIndex by remember(vehicle) { mutableStateOf(0) }
    val mainImageUrl = vehicleImages.getOrNull(selectedImageIndex) ?: vehicleImages.firstOrNull() ?: ""

    val totalDays = 3
    val totalPrice = dailyRate * totalDays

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
                        Text("Daily Rate", fontSize = 12.sp, color = Color(0xFF64748B))
                        Text(
                            text = "GH₵ ${dailyRate.toInt()}",
                            fontWeight = FontWeight.Black,
                            fontSize = 20.sp,
                            color = Color(0xFF1D4ED8)
                        )
                    }

                    Button(
                        onClick = {
                            if (isAvailable) {
                                onBookNow(vehicle)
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
                                Spacer(Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                                    Text(location, fontSize = 13.sp, color = Color(0xFF64748B))
                                }
                            }

                            Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(8.dp)) {
                                Text(type, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF1D4ED8), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                            }
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        // Specs Grid
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SpecCard(icon = Icons.Default.EventSeat, title = "Capacity", value = seats, modifier = Modifier.weight(1f))
                            SpecCard(icon = Icons.Default.Settings, title = "Gearbox", value = transmission, modifier = Modifier.weight(1f))
                            SpecCard(icon = Icons.Default.LocalGasStation, title = "Fuel", value = fuelType, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Booking Price Estimation Card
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
                        Text("Rental Pricing Summary", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                        
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Daily Rental Rate", fontSize = 13.sp, color = Color(0xFF64748B))
                            Text("GH₵ ${dailyRate.toInt()} / day", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Estimated Total Price (3 Days)", fontSize = 13.sp, color = Color(0xFF64748B))
                            Text("GH₵ ${totalPrice.toInt()}", fontWeight = FontWeight.Black, fontSize = 17.sp, color = Color(0xFF0F172A))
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
                                    Spacer(Modifier.height(2.dp))
                                    Text("Verified Partner • $location", fontSize = 12.sp, color = Color(0xFF64748B))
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
