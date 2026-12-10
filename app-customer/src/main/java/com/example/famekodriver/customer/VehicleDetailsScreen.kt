package com.example.famekodriver.customer

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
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

    val rawImageUrls = vehicle["image_urls"]?.toString()?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() } ?: emptyList()
    val imageUrl = rawImageUrls.firstOrNull()
        ?: vehicle["vehicle_image"]?.toString()
        ?: vehicle["image_url"]?.toString()
        ?: ""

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
                        Text("Total (3 Days)", fontSize = 12.sp, color = Color(0xFF64748B))
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "GH₵ ${totalPrice.toInt()}",
                            fontWeight = FontWeight.Black,
                            fontSize = 22.sp,
                            color = Color(0xFF0F172A)
                        )
                    }

                    Button(
                        onClick = {
                            if (isAvailable) {
                                onBookNow(vehicle)
                            } else {
                                Toast.makeText(context, "This vehicle is currently unavailable", Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isAvailable) Color(0xFF1D4ED8) else Color(0xFF94A3B8)
                        ),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (isAvailable) "Request Rental" else "Unavailable",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = Color.White
                            )
                            if (isAvailable) {
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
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
            contentPadding = PaddingValues(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Full Width Hero Image Box
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .background(Color(0xFFE2E8F0))
                ) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )

                    // Top Floating Back Button
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .padding(16.dp)
                            .align(Alignment.TopStart)
                            .background(Color.White, CircleShape)
                            .size(40.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color(0xFF0F172A))
                    }

                    // Top Floating Share Button
                    IconButton(
                        onClick = {
                            Toast.makeText(context, "Share vehicle link", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .padding(16.dp)
                            .align(Alignment.TopEnd)
                            .background(Color.White, CircleShape)
                            .size(40.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Share", tint = Color(0xFF0F172A))
                    }

                    // Pagination Dots Indicator
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                            .background(Color.Black.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.size(8.dp).background(Color.White, CircleShape))
                        Box(modifier = Modifier.size(6.dp).background(Color.White.copy(alpha = 0.5f), CircleShape))
                        Box(modifier = Modifier.size(6.dp).background(Color.White.copy(alpha = 0.5f), CircleShape))
                    }
                }
            }

            // Title & Price Section Card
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

                            Surface(
                                color = if (isAvailable) Color(0xFFEFF6FF) else Color(0xFFFEF3C7),
                                border = BorderStroke(1.dp, if (isAvailable) Color(0xFF1D4ED8) else Color(0xFFB45309)),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = if (isAvailable) "✔ AVAILABLE" else status,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isAvailable) Color(0xFF1D4ED8) else Color(0xFFB45309),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Text(
                            text = name,
                            fontWeight = FontWeight.Black,
                            fontSize = 24.sp,
                            color = Color(0xFF0F172A)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = "GH₵ ${dailyRate.toInt()}",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 22.sp,
                                    color = Color(0xFF0F172A)
                                )
                                Text(
                                    text = " / day",
                                    fontSize = 13.sp,
                                    color = Color(0xFF64748B),
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                            }

                            Text(
                                text = "Includes standard insurance",
                                fontSize = 12.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                    }
                }
            }

            // Vehicle Specifications Grid
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Vehicle Specifications",
                        fontWeight = FontWeight.Black,
                        fontSize = 17.sp,
                        color = Color(0xFF0F172A)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SpecCard(Icons.Default.Settings, "Transmission", transmission, Modifier.weight(1f))
                        SpecCard(Icons.Default.Person, "Capacity", seats, Modifier.weight(1f))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SpecCard(Icons.Default.LocalGasStation, "Fuel Type", fuelType, Modifier.weight(1f))
                        SpecCard(Icons.Default.AcUnit, "Climate", "AC", Modifier.weight(1f))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SpecCard(Icons.Default.Bluetooth, "Audio", "Bluetooth", Modifier.weight(1f))
                        Spacer(Modifier.weight(1f))
                    }
                }
            }

            // Trip Dates Card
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Trip Dates", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                            TextButton(onClick = { Toast.makeText(context, "Select trip dates", Toast.LENGTH_SHORT).show() }) {
                                Text("Change Dates", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8))
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFEFF6FF),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Event, contentDescription = null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text("Oct 12, 10:00 AM → Oct 15, 10:00 AM", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                    Spacer(Modifier.height(2.dp))
                                    Text("Pickup & Return: $location", fontSize = 12.sp, color = Color(0xFF64748B))
                                }
                            }
                        }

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

            // Rental Terms & Drive Options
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
                        Text("Rental Terms & Drive Options", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                            Column {
                                Text("Self-Drive or Chauffeur Available", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                Spacer(Modifier.height(2.dp))
                                Text("Valid Ghanaian Driver's License or International Driving Permit required for self-drive. Chauffeur option available at checkout.", fontSize = 12.sp, color = Color(0xFF64748B), lineHeight = 16.sp)
                            }
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(Icons.Default.LocalGasStation, contentDescription = null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                            Column {
                                Text("Fuel Policy: Same-to-Same", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                Spacer(Modifier.height(2.dp))
                                Text("Return the vehicle with the same fuel level as at pickup. Free cancellation up to 24 hours before trip start.", fontSize = 12.sp, color = Color(0xFF64748B), lineHeight = 16.sp)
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
