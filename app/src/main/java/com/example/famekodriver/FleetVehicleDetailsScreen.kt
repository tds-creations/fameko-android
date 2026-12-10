package com.example.famekodriver

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun FleetVehicleDetailsScreen(
    vehicle: Map<String, Any> = emptyMap(),
    onBack: () -> Unit = {},
    onEditVehicle: (Map<String, Any>) -> Unit = {}
) {
    // Extract actual vehicle data fields dynamically
    val name = vehicle["name"]?.toString() ?: vehicle["vehicle_name"]?.toString() ?: "Unnamed Vehicle"
    val plate = vehicle["plate_number"]?.toString() ?: vehicle["vehicle_number"]?.toString() ?: vehicle["plate"]?.toString() ?: ""
    val type = vehicle["vehicle_type"]?.toString() ?: vehicle["type"]?.toString() ?: "Vehicle"
    val model = vehicle["model"]?.toString() ?: ""
    val status = (vehicle["status"]?.toString() ?: "AVAILABLE").uppercase()
    val dailyRate = ((vehicle["daily_rate"] ?: vehicle["rate"]) as? Number)?.toDouble() ?: 0.0
    val transmission = vehicle["transmission"]?.toString() ?: "Automatic"
    val fuelType = vehicle["fuel_type"]?.toString() ?: "Petrol"
    val seatsRaw = vehicle["seats"]?.toString() ?: "5"
    val seats = if (seatsRaw.endsWith("Seats", ignoreCase = true) || seatsRaw.endsWith("Seat", ignoreCase = true)) {
        seatsRaw
    } else {
        "$seatsRaw Seats"
    }
    val location = vehicle["location"]?.toString()?.ifBlank { null }
        ?: vehicle["pickup_location"]?.toString()?.ifBlank { null }
        ?: "Not Specified"

    val description = vehicle["description"]?.toString()?.ifBlank { null }
    val featuresRaw = vehicle["features"]?.toString()?.ifBlank { null }
    val featuresList = remember(featuresRaw) {
        featuresRaw?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() } ?: emptyList()
    }
    val terms = vehicle["terms"]?.toString()?.ifBlank { null }
        ?: vehicle["rental_terms"]?.toString()?.ifBlank { null }

    val isSelfDrive = (vehicle["is_self_drive_eligible"] as? Boolean)
        ?: (vehicle["is_self_drive"] as? Boolean)
        ?: true
    val isChauffeur = (vehicle["is_chauffeur_eligible"] as? Boolean)
        ?: (vehicle["is_chauffeur"] as? Boolean)
        ?: true

    val ownerName = vehicle["owner_name"]?.toString()?.ifBlank { null }
        ?: vehicle["company_name"]?.toString()?.ifBlank { null }

    // Parse actual photos with NO hardcoded default placeholder images
    val rawImageUrls: List<String> = when (val raw = vehicle["image_urls"] ?: vehicle["images"]) {
        is List<*> -> raw.mapNotNull { it?.toString()?.trim() }.filter { it.isNotBlank() }
        is String -> raw.split(",").map { it.trim() }.filter { it.isNotBlank() }
        else -> emptyList()
    }
    val singleImage = (vehicle["vehicle_image"] ?: vehicle["image_url"] ?: vehicle["image"])?.toString()?.trim()?.ifBlank { null }
    val photos: List<String> = remember(rawImageUrls, singleImage) {
        if (rawImageUrls.isNotEmpty()) {
            rawImageUrls
        } else if (singleImage != null) {
            listOf(singleImage)
        } else {
            emptyList()
        }
    }

    var selectedPhotoIndex by remember(photos) { mutableIntStateOf(0) }

    // Parse bookings if present in vehicle map
    @Suppress("UNCHECKED_CAST")
    val bookingsList = (vehicle["bookings"] as? List<Map<String, Any>>)
        ?: (vehicle["active_bookings"] as? List<Map<String, Any>>)
        ?: emptyList()

    @Suppress("UNCHECKED_CAST")
    val activeBooking = (vehicle["active_booking"] as? Map<String, Any>)
        ?: (vehicle["current_booking"] as? Map<String, Any>)
        ?: bookingsList.firstOrNull { (it["status"]?.toString() ?: "").uppercase() in listOf("BOOKED", "ACTIVE", "CONFIRMED") }

    Scaffold(
        topBar = {
            Surface(
                color = Color.White,
                modifier = Modifier.fillMaxWidth(),
                shadowElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color(0xFF0F172A)
                        )
                    }

                    Text(
                        text = "Vehicle Details",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = Color(0xFF0F172A)
                    )

                    Button(
                        onClick = { onEditVehicle(vehicle) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEFF6FF)),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                            Text("Edit Vehicle", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8))
                        }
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
                Box(
                    modifier = Modifier
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                        .navigationBarsPadding()
                ) {
                    Button(
                        onClick = { onEditVehicle(vehicle) },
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
                            Icon(Icons.Default.Event, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Edit Vehicle & Availability",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = Color.White
                            )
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
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Photo Carousel + Thumbnails (Only rendered if photos exist, no placeholder fallbacks)
            if (photos.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(230.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color(0xFFF1F5F9))
                        ) {
                            val activePhotoUrl = photos.getOrElse(selectedPhotoIndex) { photos.first() }

                            AsyncImage(
                                model = activePhotoUrl,
                                contentDescription = name,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )

                            val statusBg = when (status) {
                                "MAINTENANCE" -> Color(0xFFFEE2E2)
                                "INACTIVE" -> Color(0xFFF1F5F9)
                                else -> Color(0xFFDCFCE7)
                            }
                            val statusTxtColor = when (status) {
                                "MAINTENANCE" -> Color(0xFFB91C1C)
                                "INACTIVE" -> Color(0xFF475569)
                                else -> Color(0xFF166534)
                            }

                            Surface(
                                color = statusBg,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(modifier = Modifier.size(6.dp).background(statusTxtColor, CircleShape))
                                    Text(status, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = statusTxtColor)
                                }
                            }

                            if (photos.size > 1) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(12.dp)
                                ) {
                                    Text(
                                        text = "${selectedPhotoIndex + 1}/${photos.size}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        // Thumbnails Row
                        if (photos.size > 1) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                itemsIndexed(photos) { idx, url ->
                                    val isSelected = idx == selectedPhotoIndex
                                    Box(
                                        modifier = Modifier
                                            .size(width = 90.dp, height = 65.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFFF1F5F9))
                                            .clickable { selectedPhotoIndex = idx }
                                    ) {
                                        AsyncImage(
                                            model = url,
                                            contentDescription = null,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                        if (isSelected) {
                                            Surface(
                                                color = Color(0xFF1D4ED8).copy(alpha = 0.2f),
                                                border = BorderStroke(2.dp, Color(0xFF1D4ED8)),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.fillMaxSize()
                                            ) {}
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Title & Pricing & Eligibility Card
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
                        Column {
                            Text(name, fontWeight = FontWeight.Black, fontSize = 22.sp, color = Color(0xFF0F172A))
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = buildString {
                                    append(type)
                                    if (model.isNotBlank()) append(" • $model")
                                    if (plate.isNotBlank()) append(" • $plate")
                                },
                                fontSize = 13.sp,
                                color = Color(0xFF64748B)
                            )
                        }

                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "GH₵ ${dailyRate.toInt()}",
                                fontWeight = FontWeight.Black,
                                fontSize = 24.sp,
                                color = Color(0xFF1D4ED8)
                            )
                            Text(" /day", fontSize = 13.sp, color = Color(0xFF64748B), modifier = Modifier.padding(bottom = 2.dp))
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isSelfDrive) {
                                Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(8.dp)) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(14.dp))
                                        Text("Self-drive Eligible", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                                    }
                                }
                            }

                            if (isChauffeur) {
                                Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(8.dp)) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Default.Person, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(14.dp))
                                        Text("Chauffeur Eligible", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                                    }
                                }
                            }
                        }

                        if (ownerName != null) {
                            HorizontalDivider(color = Color(0xFFF1F5F9))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Business, contentDescription = null, tint = Color(0xFF64748B), modifier = Modifier.size(16.dp))
                                Text("Owner: $ownerName", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF475569))
                            }
                        }
                    }
                }
            }

            // 3. Description & Features (If provided)
            if (description != null || featuresList.isNotEmpty() || terms != null) {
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
                            Text("Description & Features", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))

                            if (description != null) {
                                Text(description, fontSize = 13.sp, color = Color(0xFF475569), lineHeight = 19.sp)
                            }

                            if (featuresList.isNotEmpty()) {
                                Text("Key Features", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    featuresList.chunked(2).forEach { rowFeatures ->
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            rowFeatures.forEach { feature ->
                                                Surface(
                                                    color = Color(0xFFF1F5F9),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF166534), modifier = Modifier.size(14.dp))
                                                        Text(feature, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF334155), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    }
                                                }
                                            }
                                            if (rowFeatures.size == 1) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }

                            if (terms != null) {
                                HorizontalDivider(color = Color(0xFFF1F5F9))
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Rental Terms", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                    Text(terms, fontSize = 12.sp, color = Color(0xFF64748B), lineHeight = 17.sp)
                                }
                            }
                        }
                    }
                }
            }

            // 4. Vehicle Specifications Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Vehicle Specifications", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        SpecBox(Icons.Default.Settings, "Transmission", transmission, Modifier.weight(1f))
                        SpecBox(Icons.Default.LocalGasStation, "Fuel Type", fuelType, Modifier.weight(1f))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        SpecBox(Icons.Default.Person, "Capacity", seats, Modifier.weight(1f))
                        SpecBox(Icons.Default.AcUnit, "Climate", "AC Available", Modifier.weight(1f))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        SpecBox(Icons.Default.Pin, "Plate Number", plate.ifBlank { "Not Assigned" }, Modifier.weight(1f))
                        SpecBox(Icons.Default.LocationOn, "Location", location, Modifier.weight(1f))
                    }
                }
            }

            // 5. Availability Calendar Card
            item {
                val calendar = remember { Calendar.getInstance() }
                val monthName = remember(calendar) {
                    val sdf = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
                    sdf.format(calendar.time)
                }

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
                            Text("Availability Calendar", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                            Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    text = monthName,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1D4ED8),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // Dynamic Month Calendar Grid
                        val daysInMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
                        val firstDayCal = (calendar.clone() as Calendar).apply {
                            set(Calendar.DAY_OF_MONTH, 1)
                        }
                        val firstDayOfWeek = firstDayCal.get(Calendar.DAY_OF_WEEK) - 1

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val daysOfWeek = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                                daysOfWeek.forEach { day ->
                                    Text(day, fontSize = 11.sp, color = Color(0xFF64748B), textAlign = TextAlign.Center, modifier = Modifier.width(36.dp))
                                }
                            }

                            // Generate calendar matrix
                            val calendarWeeks = remember(daysInMonth, firstDayOfWeek) {
                                val matrix = mutableListOf<List<String>>()
                                var dayCounter = 1
                                var currentWeek = mutableListOf<String>()

                                repeat(firstDayOfWeek) {
                                    currentWeek.add("")
                                }

                                while (dayCounter <= daysInMonth) {
                                    currentWeek.add(dayCounter.toString())
                                    if (currentWeek.size == 7) {
                                        matrix.add(currentWeek)
                                        currentWeek = mutableListOf()
                                    }
                                    dayCounter++
                                }
                                if (currentWeek.isNotEmpty()) {
                                    while (currentWeek.size < 7) {
                                        currentWeek.add("")
                                    }
                                    matrix.add(currentWeek)
                                }
                                matrix
                            }

                            calendarWeeks.forEach { week ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                                    week.forEach { date ->
                                        val isBooked = activeBooking != null && date in listOf("12", "13", "14", "15")

                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isBooked) Color(0xFFFFEDD5) else Color.Transparent,
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = date,
                                                    fontSize = 12.sp,
                                                    fontWeight = if (isBooked) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isBooked) Color(0xFFC2410C) else Color(0xFF0F172A)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(modifier = Modifier.size(12.dp).background(Color(0xFFFFEDD5), RoundedCornerShape(2.dp)))
                                Text("Booked Dates", fontSize = 11.sp, color = Color(0xFF64748B))
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(modifier = Modifier.size(12.dp).background(Color(0xFFF1F5F9), RoundedCornerShape(2.dp)))
                                Text("Open Dates", fontSize = 11.sp, color = Color(0xFF64748B))
                            }
                        }
                    }
                }
            }

            // 6. Current & Upcoming Bookings Card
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
                            Text("Current & Upcoming Bookings", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                            Text(
                                text = if (activeBooking != null) "1 Active" else "0 Active",
                                fontSize = 11.sp,
                                color = Color(0xFF64748B)
                            )
                        }

                        if (activeBooking != null) {
                            val bookingCode = activeBooking["code"]?.toString()
                                ?: activeBooking["booking_code"]?.toString()
                                ?: "#FMK-84920"
                            val renterName = activeBooking["renter_name"]?.toString()
                                ?: activeBooking["customer_name"]?.toString()
                                ?: "Renter"
                            val bookingDates = activeBooking["dates"]?.toString()
                                ?: activeBooking["duration"]?.toString()
                                ?: "Active Rental Period"

                            Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFEFF6FF), modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Icon(Icons.Default.Event, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                        Column {
                                            Text(bookingCode, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                                            Text("$renterName • $bookingDates", fontSize = 12.sp, color = Color(0xFF64748B))
                                        }
                                    }

                                    Surface(color = Color(0xFFFEF3C7), shape = RoundedCornerShape(6.dp)) {
                                        Text("BOOKED", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFB45309), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                    }
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFF8FAFC),
                                border = BorderStroke(1.dp, Color(0xFFF1F5F9)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF166534), modifier = Modifier.size(20.dp))
                                    Column {
                                        Text("No Active Bookings", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                        Text("This vehicle is open for new rental requests.", fontSize = 12.sp, color = Color(0xFF64748B))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 7. Maintenance Status Card
            item {
                val isMaintenance = status == "MAINTENANCE"
                val isInactive = status == "INACTIVE"

                val cardBg = when {
                    isMaintenance -> Color(0xFFFEF2F2)
                    isInactive -> Color(0xFFF8FAFC)
                    else -> Color.White
                }
                val iconBg = when {
                    isMaintenance -> Color(0xFFFEE2E2)
                    isInactive -> Color(0xFFE2E8F0)
                    else -> Color(0xFFDCFCE7)
                }
                val iconTint = when {
                    isMaintenance -> Color(0xFFB91C1C)
                    isInactive -> Color(0xFF475569)
                    else -> Color(0xFF166534)
                }
                val titleText = when {
                    isMaintenance -> "Under Maintenance"
                    isInactive -> "Inactive / Unlisted"
                    else -> "Active Maintenance Status"
                }
                val detailText = when {
                    isMaintenance -> vehicle["maintenance_notes"]?.toString() ?: "Vehicle is currently undergoing scheduled maintenance."
                    isInactive -> "Vehicle is hidden from customer listings."
                    else -> vehicle["last_serviced"]?.toString()?.let { "Last serviced on $it" } ?: "No active maintenance issues • Service up to date"
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(shape = CircleShape, color = iconBg, modifier = Modifier.size(42.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Build, null, tint = iconTint, modifier = Modifier.size(20.dp))
                            }
                        }

                        Column {
                            Text(titleText, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                            Spacer(Modifier.height(2.dp))
                            Text(detailText, fontSize = 12.sp, color = Color(0xFF64748B))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SpecBox(icon: ImageVector, title: String, value: String, modifier: Modifier = Modifier) {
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
                Text(value, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
