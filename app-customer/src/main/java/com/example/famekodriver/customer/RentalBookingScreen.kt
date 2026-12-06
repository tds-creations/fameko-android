package com.example.famekodriver.customer

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RentalBookingScreen(
    vehicle: Map<String, Any>,
    onBack: () -> Unit = {},
    onConfirm: (days: Int, vehicleId: Int, vehicleType: String, totalPrice: Double, scheduledDate: String?, tripNotes: String?, stops: String?, isSelfDrive: Boolean, paymentMethod: String) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onViewBooking: (Map<String, Any>) -> Unit = {}
) {
    val context = LocalContext.current
    var currentStep by remember { mutableIntStateOf(1) } // 1: Form, 2: Review, 3: Success

    var isSelfDrive by remember { mutableStateOf(true) }
    var startDate by remember { mutableStateOf("05/12/2025, 09:00 AM") }
    var endDate by remember { mutableStateOf("05/15/2025, 09:00 AM") }
    var pickupLocation by remember { mutableStateOf("East Legon, Lagos Ave, Accra") }
    var returnLocation by remember { mutableStateOf("East Legon, Lagos Ave, Accra") }
    var fullName by remember { mutableStateOf("Kwame Mensah") }
    var phoneNumber by remember { mutableStateOf("24 123 4567") }
    var licenceNumber by remember { mutableStateOf("GHA-000000000-0") }
    var licenceExpiry by remember { mutableStateOf("12/31/2028") }
    var specialInstructions by remember { mutableStateOf("") }
    var isUploaded by remember { mutableStateOf(false) }

    val name = vehicle["name"]?.toString() ?: "2023 Toyota RAV4 XLE"
    val type = vehicle["vehicle_type"]?.toString() ?: vehicle["type"]?.toString() ?: "SUV"
    val dailyRate = (vehicle["daily_rate"] as? Number)?.toDouble()
        ?: (vehicle["rate"] as? Number)?.toDouble() ?: 650.0
    val imageUrl = vehicle["image_urls"]?.toString()?.split(",")?.firstOrNull { it.isNotBlank() }
        ?: "https://images.unsplash.com/photo-1568605117036-5fe5e7bab0b7?w=800&auto=format&fit=crop&q=80"

    val totalDays = 3
    val totalPrice = dailyRate * totalDays
    val vehicleId = (vehicle["id"] as? Number)?.toInt() ?: 1
    val bookingRef = "FMK-84920"

    val createdRentalObj = remember(currentStep) {
        mapOf(
            "id" to 84920,
            "booking_code" to bookingRef,
            "vehicle_name" to name,
            "vehicle_type" to type,
            "vehicle_image" to imageUrl,
            "status" to "REQUESTED",
            "total_price" to totalPrice,
            "pickup_location" to pickupLocation,
            "destination_location" to returnLocation,
            "duration_hours" to "72",
            "is_self_drive" to isSelfDrive
        )
    }

    if (currentStep == 3) {
        // STEP 3: BOOKING REQUEST SUBMITTED CONFIRMATION SCREEN (Screenshot 1)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF8FAFC))
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Header Circular Graphic
                Box(
                    modifier = Modifier.size(110.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFDBEAFE),
                        modifier = Modifier.size(100.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Send,
                                contentDescription = null,
                                tint = Color(0xFF1D4ED8),
                                modifier = Modifier.size(44.dp)
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFFEF3C7),
                        border = BorderStroke(2.dp, Color.White),
                        modifier = Modifier
                            .size(36.dp)
                            .align(Alignment.BottomEnd)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.HourglassEmpty,
                                contentDescription = null,
                                tint = Color(0xFFB45309),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))

                Text(
                    text = "Booking Request Submitted",
                    fontWeight = FontWeight.Black,
                    fontSize = 24.sp,
                    color = Color(0xFF0F172A),
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(10.dp))

                // Ref Pill
                Surface(
                    color = Color(0xFFEFF6FF),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.ConfirmationNumber, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                        Text(
                            text = "Ref: #$bookingRef",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Color(0xFF1D4ED8)
                        )
                    }
                }

                Spacer(Modifier.height(28.dp))

                // Summary Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(90.dp, 70.dp)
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
                                Surface(
                                    color = Color(0xFFFEF3C7),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(modifier = Modifier.size(5.dp).background(Color(0xFFB45309), CircleShape))
                                        Text(
                                            text = "REQUESTED",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFFB45309)
                                        )
                                    }
                                }

                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = name,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 16.sp,
                                    color = Color(0xFF0F172A)
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "📅 Oct 12 – Oct 15 • 3 Days",
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.VerifiedUser, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                                Text("Awaiting fleet owner approval", fontSize = 12.sp, color = Color(0xFF475569))
                            }

                            Text("Pending", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8))
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Informational Info Box
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFEFF6FF)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(Icons.Default.Info, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                        Text(
                            text = "Your request has been sent to the fleet owner. They must review and approve it before your booking is confirmed.",
                            fontSize = 13.sp,
                            color = Color(0xFF334155),
                            lineHeight = 18.sp
                        )
                    }
                }

                Spacer(Modifier.height(32.dp))

                // Primary Button: View Booking
                Button(
                    onClick = { onViewBooking(createdRentalObj) },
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
                            text = "View Booking",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = Color.White
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Secondary Text Button: Back to Rentals
                TextButton(onClick = onBack) {
                    Text(
                        text = "Back to Rentals",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color(0xFF1D4ED8)
                    )
                }
            }
        }
    } else {
        Scaffold(
            topBar = {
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
                        IconButton(onClick = {
                            if (currentStep == 2) currentStep = 1 else onBack()
                        }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White
                            )
                        }

                        Text(
                            text = if (currentStep == 2) "Review Booking" else "Booking Request",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = Color.White
                        )

                        if (currentStep == 1) {
                            IconButton(onClick = {
                                Toast.makeText(context, "Contact Support 24/7", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(
                                    imageVector = Icons.Default.HelpOutline,
                                    contentDescription = "Help",
                                    tint = Color.White
                                )
                            }
                        } else {
                            Spacer(Modifier.width(48.dp))
                        }
                    }
                }
            },
            bottomBar = {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shadowElevation = 12.dp,
                    color = Color.White
                ) {
                    if (currentStep == 1) {
                        // Bottom Bar for Step 1: Booking Request
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 20.dp, vertical = 14.dp)
                                .navigationBarsPadding(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Estimated Total", fontSize = 12.sp, color = Color(0xFF64748B))
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "GH₵ ${totalPrice.toInt()}",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 22.sp,
                                    color = Color(0xFF0F172A)
                                )
                            }

                            Button(
                                onClick = { currentStep = 2 },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Review Booking Request",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = Color.White
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    } else {
                        // Bottom Bar for Step 2: Review Booking
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 20.dp, vertical = 14.dp)
                                .navigationBarsPadding()
                        ) {
                            Button(
                                onClick = {
                                    onConfirm(
                                        totalDays,
                                        vehicleId,
                                        type,
                                        totalPrice,
                                        startDate,
                                        specialInstructions,
                                        null,
                                        isSelfDrive,
                                        "CASH"
                                    )
                                    currentStep = 3 // Transitions to Confirmation Success Screen (Screenshot 1)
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
                                    Text(
                                        text = "Submit Booking Request",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = Color.White
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        ) { padding ->
            if (currentStep == 1) {
                // STEP 1: BOOKING REQUEST FORM (Screenshot 3 from previous prompt)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .background(Color(0xFFF8FAFC)),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Vehicle Summary Header Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(90.dp, 70.dp)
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
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            color = Color(0xFFEFF6FF),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "Available",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF1D4ED8),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }

                                        Text(
                                            text = "GH₵ ${dailyRate.toInt()}/day",
                                            fontWeight = FontWeight.Black,
                                            fontSize = 14.sp,
                                            color = Color(0xFF1D4ED8)
                                        )
                                    }

                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = name,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 16.sp,
                                        color = Color(0xFF0F172A)
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "Automatic • Petrol • 5 Seats",
                                        fontSize = 12.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                            }
                        }
                    }

                    // Service Type Toggle Card
                    item {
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
                                    Row(
                                        modifier = Modifier.padding(vertical = 12.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.DirectionsCar, null, tint = if (isSelfDrive) Color.White else Color(0xFF475569), modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Self-drive",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelfDrive) Color.White else Color(0xFF475569)
                                        )
                                    }
                                }

                                Surface(
                                    onClick = { isSelfDrive = false },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (!isSelfDrive) Color(0xFF1D4ED8) else Color.Transparent,
                                    shadowElevation = if (!isSelfDrive) 2.dp else 0.dp
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 12.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Person, null, tint = if (!isSelfDrive) Color.White else Color(0xFF475569), modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Chauffeur",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (!isSelfDrive) Color.White else Color(0xFF475569)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Rental Period Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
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
                                    Text("Rental Period", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                                    Surface(
                                        color = Color(0xFFEFF6FF),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Default.Schedule, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(14.dp))
                                            Text("3 Days", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                                        }
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Start Date & Time", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF64748B))
                                    OutlinedTextField(
                                        value = startDate,
                                        onValueChange = { startDate = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        trailingIcon = { Icon(Icons.Default.CalendarMonth, null, tint = Color(0xFF64748B)) },
                                        singleLine = true
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("End Date & Time", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF64748B))
                                    OutlinedTextField(
                                        value = endDate,
                                        onValueChange = { endDate = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        trailingIcon = { Icon(Icons.Default.CalendarMonth, null, tint = Color(0xFF64748B)) },
                                        singleLine = true
                                    )
                                }
                            }
                        }
                    }

                    // Pickup & Return Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("Pickup & Return", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Pickup Location", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF64748B))
                                    OutlinedTextField(
                                        value = pickupLocation,
                                        onValueChange = { pickupLocation = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        leadingIcon = { Icon(Icons.Default.LocationOn, null, tint = Color(0xFF1D4ED8)) },
                                        singleLine = true
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Return Location", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF64748B))
                                    OutlinedTextField(
                                        value = returnLocation,
                                        onValueChange = { returnLocation = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        leadingIcon = { Icon(Icons.Default.LocationOn, null, tint = Color(0xFF1D4ED8)) },
                                        singleLine = true
                                    )
                                }
                            }
                        }
                    }

                    // Customer Information Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("Customer Information", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Full Name", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF64748B))
                                    OutlinedTextField(
                                        value = fullName,
                                        onValueChange = { fullName = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        singleLine = true
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Phone Number", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF64748B))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color(0xFFF1F5F9),
                                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                            modifier = Modifier.height(56.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                                                Text("+233", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                                            }
                                        }

                                        OutlinedTextField(
                                            value = phoneNumber,
                                            onValueChange = { phoneNumber = it },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(12.dp),
                                            singleLine = true
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Driver & Licence Information (Self-Drive) Card
                    if (isSelfDrive) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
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
                                        Text("Driver & Licence Information (Self-Drive)", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                        Icon(Icons.Default.Badge, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                    }

                                    Text("Chauffeur bookings show pickup & journey requirements instead", fontSize = 11.sp, color = Color(0xFF64748B))

                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("Driver's Licence Number", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF64748B))
                                        OutlinedTextField(
                                            value = licenceNumber,
                                            onValueChange = { licenceNumber = it },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(12.dp),
                                            singleLine = true
                                        )
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("Licence Expiry Date", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF64748B))
                                        OutlinedTextField(
                                            value = licenceExpiry,
                                            onValueChange = { licenceExpiry = it },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(12.dp),
                                            trailingIcon = { Icon(Icons.Default.CalendarMonth, null, tint = Color(0xFF64748B)) },
                                            singleLine = true
                                        )
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("ID Upload", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF64748B))

                                        // Dashed Border Box for Licence Upload
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(100.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(Color(0xFFEFF6FF))
                                                .clickable {
                                                    isUploaded = true
                                                    Toast.makeText(context, "Licence document selected", Toast.LENGTH_SHORT).show()
                                                }
                                                .padding(12.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Icon(
                                                    imageVector = if (isUploaded) Icons.Default.CheckCircle else Icons.Default.FileUpload,
                                                    contentDescription = null,
                                                    tint = if (isUploaded) Color(0xFF166534) else Color(0xFF1D4ED8),
                                                    modifier = Modifier.size(28.dp)
                                                )
                                                Spacer(Modifier.height(6.dp))
                                                Text(
                                                    text = if (isUploaded) "Licence Document Uploaded ✔" else "Upload Driver's Licence or Ghana Card",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = Color(0xFF1D4ED8)
                                                )
                                                Text(
                                                    text = "PNG, JPG or PDF (max. 5MB)",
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

                    // Special Instructions (Optional) Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Special Instructions (Optional)", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))

                                OutlinedTextField(
                                    value = specialInstructions,
                                    onValueChange = { specialInstructions = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(100.dp),
                                    placeholder = {
                                        Text(
                                            "Add any requests such as a child seat, airport meet & greet, or preferred contact time...",
                                            fontSize = 12.sp,
                                            color = Color(0xFF94A3B8)
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                // STEP 2: REVIEW BOOKING CONFIRMATION SCREEN (Screenshot 4 from previous prompt)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .background(Color(0xFFF8FAFC)),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Vehicle Summary Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(90.dp, 70.dp)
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
                                    Surface(
                                        color = Color(0xFFEFF6FF),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "$type • 2023",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF1D4ED8),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }

                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = name,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 17.sp,
                                        color = Color(0xFF0F172A)
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "Automatic • Petrol • 5 Seats",
                                        fontSize = 12.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                            }
                        }
                    }

                    // Trip Details Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Text("Trip Details", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))

                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFFEFF6FF),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Icon(Icons.Default.Event, contentDescription = null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                            Column {
                                                Text("Rental Dates & Duration", fontSize = 11.sp, color = Color(0xFF64748B))
                                                Spacer(Modifier.height(2.dp))
                                                Text("Oct 12 – Oct 15 • 3 Days", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                                            }
                                        }

                                        HorizontalDivider(color = Color(0xFFCBD5E1).copy(alpha = 0.5f))

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                            Column {
                                                Text("Rental Type", fontSize = 11.sp, color = Color(0xFF64748B))
                                                Spacer(Modifier.height(2.dp))
                                                Text(if (isSelfDrive) "Self-drive" else "Chauffeur", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                                            }
                                        }

                                        HorizontalDivider(color = Color(0xFFCBD5E1).copy(alpha = 0.5f))

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Icon(Icons.Default.LocationOn, contentDescription = null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                            Column {
                                                Text("Pickup Details", fontSize = 11.sp, color = Color(0xFF64748B))
                                                Spacer(Modifier.height(2.dp))
                                                Text("$pickupLocation • 10:00 AM", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Price Breakdown Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("Price Breakdown", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("GH₵ ${dailyRate.toInt()} × 3 days", fontSize = 14.sp, color = Color(0xFF475569))
                                    Text("GH₵ ${totalPrice.toInt()}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                                }

                                HorizontalDivider(color = Color(0xFFF1F5F9))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Total Amount", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                                    Text("GH₵ ${totalPrice.toInt()}", fontWeight = FontWeight.Black, fontSize = 22.sp, color = Color(0xFF1D4ED8))
                                }
                            }
                        }
                    }

                    // Payment Method Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Default.Payments, contentDescription = null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                        Text("Payment Method", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                                    }

                                    Surface(
                                        color = Color(0xFFEFF6FF),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "CASH AT HANDOVER",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF1D4ED8),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFFF1F5F9),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "No online payment. Cash is paid directly to the fleet owner at vehicle handover.",
                                        fontSize = 12.sp,
                                        color = Color(0xFF475569),
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Approval Required Warning Card
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFFFFF7ED),
                            border = BorderStroke(1.dp, Color(0xFFFFEDD5))
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFFC2410C), modifier = Modifier.size(20.dp))
                                Column {
                                    Text("Approval Required:", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFFC2410C))
                                    Spacer(Modifier.height(2.dp))
                                    Text("Your request will be sent to the fleet owner for review. It becomes a confirmed booking only after owner approval.", fontSize = 12.sp, color = Color(0xFF9A3412), lineHeight = 16.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
