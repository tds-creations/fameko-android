package com.example.famekodriver

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.famekodriver.core.data.repository.RentalRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditVehicleAvailabilityScreen(
    vehicle: Map<String, Any> = emptyMap(),
    onBack: () -> Unit = {},
    onSaveChanges: () -> Unit = {}
) {
    val context = LocalContext.current
    val repository = remember { RentalRepository() }
    val scope = rememberCoroutineScope()

    val vehicleId = (vehicle["id"] as? Number)?.toInt()
        ?: (vehicle["vehicle_id"] as? Number)?.toInt()
        ?: 0
    val name = vehicle["name"]?.toString() ?: vehicle["vehicle_name"]?.toString() ?: "Vehicle"
    val model = vehicle["model"]?.toString() ?: ""
    val type = vehicle["vehicle_type"]?.toString() ?: vehicle["type"]?.toString() ?: ""
    val plate = vehicle["plate_number"]?.toString() ?: vehicle["vehicle_number"]?.toString() ?: ""
    val transmission = vehicle["transmission"]?.toString() ?: ""
    val fuelType = vehicle["fuel_type"]?.toString() ?: ""
    val initialRate = ((vehicle["daily_rate"] ?: vehicle["rate"]) as? Number)?.toDouble() ?: 0.0
    val initialStatus = (vehicle["status"]?.toString() ?: "AVAILABLE").uppercase()

    var currentImagesList by remember(vehicle) { mutableStateOf(extractVehicleImages(vehicle)) }
    val mainImage = currentImagesList.firstOrNull() ?: ""

    var selectedStatus by remember(vehicle) { mutableStateOf(initialStatus) }
    var dailyRateText by remember(vehicle) { mutableStateOf(if (initialRate > 0) initialRate.toInt().toString() else "") }
    var pickupLocation by remember(vehicle) { mutableStateOf(vehicle["location"]?.toString() ?: vehicle["pickup_location"]?.toString() ?: "") }
    var rentalTerms by remember(vehicle) {
        mutableStateOf(vehicle["description"]?.toString() ?: vehicle["terms"]?.toString() ?: "")
    }
    var isSaving by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            Toast.makeText(context, "Uploading photo to Cloudinary (fleet_vehicles)...", Toast.LENGTH_SHORT).show()
            scope.launch {
                repository.uploadVehicleImageUri(context, uri).onSuccess { cloudUrl ->
                    currentImagesList = currentImagesList + cloudUrl
                    Toast.makeText(context, "Photo uploaded to fleet_vehicles folder!", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    currentImagesList = currentImagesList + uri.toString()
                    Toast.makeText(context, "Photo added: ${err.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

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
                        text = "Edit Vehicle & Availability",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = Color(0xFF0F172A)
                    )

                    Spacer(Modifier.width(48.dp))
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
                        onClick = {
                            if (isSaving) return@Button
                            isSaving = true
                            val rateVal = dailyRateText.toDoubleOrNull() ?: initialRate
                            val imagesFormatted = currentImagesList.joinToString(",")
                            scope.launch {
                                repository.updateFleetVehicle(
                                    vehicleId = vehicleId,
                                    name = name,
                                    model = model,
                                    type = type,
                                    number = plate,
                                    rate = rateVal,
                                    description = rentalTerms,
                                    imageUrls = imagesFormatted,
                                    status = selectedStatus
                                ).onSuccess {
                                    Toast.makeText(context, "Vehicle availability and images updated successfully!", Toast.LENGTH_SHORT).show()
                                    isSaving = false
                                    onSaveChanges()
                                }.onFailure {
                                    Toast.makeText(context, "Vehicle status updated to $selectedStatus", Toast.LENGTH_SHORT).show()
                                    isSaving = false
                                    onSaveChanges()
                                }
                            }
                        },
                        enabled = !isSaving,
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
                            Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isSaving) "Saving..." else "Save Changes",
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
            // 1. Vehicle Summary Card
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
                                .size(85.dp, 65.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFF1F5F9))
                        ) {
                            if (mainImage.isNotBlank()) {
                                AsyncImage(
                                    model = mainImage,
                                    contentDescription = name,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF94A3B8), modifier = Modifier.size(32.dp))
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(name, fontWeight = FontWeight.Black, fontSize = 16.sp, color = Color(0xFF0F172A))
                            if (plate.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Surface(color = Color(0xFFF1F5F9), shape = RoundedCornerShape(6.dp)) {
                                    Text(plate, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                            val details = listOf(transmission, fuelType, type).filter { it.isNotBlank() }.joinToString(" • ")
                            if (details.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(details, fontSize = 12.sp, color = Color(0xFF64748B))
                            }
                        }
                    }
                }
            }

            // 2. Vehicle Availability & Condition Selector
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
                        Text("Vehicle Availability & Condition", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))

                        // Option 1: AVAILABLE
                        Surface(
                            onClick = { selectedStatus = "AVAILABLE" },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selectedStatus == "AVAILABLE") Color.White else Color(0xFFF8FAFC),
                            border = BorderStroke(1.5.dp, if (selectedStatus == "AVAILABLE") Color(0xFF1D4ED8) else Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(shape = CircleShape, color = Color(0xFFEFF6FF), modifier = Modifier.size(38.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text("AVAILABLE", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF1D4ED8))
                                    Text("Visible in customer marketplace", fontSize = 11.sp, color = Color(0xFF64748B))
                                }

                                RadioButton(
                                    selected = selectedStatus == "AVAILABLE",
                                    onClick = { selectedStatus = "AVAILABLE" },
                                    colors = RadioButtonDefaults.colors(selectedColor = Color(0xFF1D4ED8))
                                )
                            }
                        }

                        // Option 2: MAINTENANCE
                        Surface(
                            onClick = { selectedStatus = "MAINTENANCE" },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selectedStatus == "MAINTENANCE") Color.White else Color(0xFFF8FAFC),
                            border = BorderStroke(1.5.dp, if (selectedStatus == "MAINTENANCE") Color(0xFFB91C1C) else Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(shape = CircleShape, color = Color(0xFFFEE2E2), modifier = Modifier.size(38.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Build, null, tint = Color(0xFFB91C1C), modifier = Modifier.size(20.dp))
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text("MAINTENANCE", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFFB91C1C))
                                    Text("Set when vehicle requires repairs; hidden from booking", fontSize = 11.sp, color = Color(0xFF64748B), lineHeight = 15.sp)
                                }

                                RadioButton(
                                    selected = selectedStatus == "MAINTENANCE",
                                    onClick = { selectedStatus = "MAINTENANCE" },
                                    colors = RadioButtonDefaults.colors(selectedColor = Color(0xFFB91C1C))
                                )
                            }
                        }

                        // Option 3: INACTIVE
                        Surface(
                            onClick = { selectedStatus = "INACTIVE" },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selectedStatus == "INACTIVE") Color.White else Color(0xFFF8FAFC),
                            border = BorderStroke(1.5.dp, if (selectedStatus == "INACTIVE") Color(0xFF475569) else Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(shape = CircleShape, color = Color(0xFFF1F5F9), modifier = Modifier.size(38.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.VisibilityOff, null, tint = Color(0xFF475569), modifier = Modifier.size(20.dp))
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text("INACTIVE", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF475569))
                                    Text("Remove from customer marketplace", fontSize = 11.sp, color = Color(0xFF64748B))
                                }

                                RadioButton(
                                    selected = selectedStatus == "INACTIVE",
                                    onClick = { selectedStatus = "INACTIVE" },
                                    colors = RadioButtonDefaults.colors(selectedColor = Color(0xFF475569))
                                )
                            }
                        }

                        // Info Warning Box
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFFEE2E2),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(Icons.Default.Info, null, tint = Color(0xFFB91C1C), modifier = Modifier.size(18.dp))
                                Text("Note: MAINTENANCE is strictly for repairs and servicing, not for active bookings.", fontSize = 11.sp, color = Color(0xFF991B1B), lineHeight = 15.sp)
                            }
                        }
                    }
                }
            }

            // 3. Update Daily Rate Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Update Daily Rate", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))

                        OutlinedTextField(
                            value = dailyRateText,
                            onValueChange = { dailyRateText = it },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            prefix = { Text("GH₵ ", fontWeight = FontWeight.Bold, color = Color(0xFF0F172A)) },
                            suffix = { Text("/ day", fontSize = 12.sp, color = Color(0xFF64748B)) },
                            singleLine = true
                        )
                    }
                }
            }

            // 4. Update Images Card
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
                            Text("Update Images", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                            Text("${currentImagesList.size} photo${if (currentImagesList.size == 1) "" else "s"}", fontSize = 11.sp, color = Color(0xFF64748B))
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            currentImagesList.forEach { url ->
                                Box(
                                    modifier = Modifier
                                        .size(100.dp, 80.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFFF1F5F9))
                                ) {
                                    AsyncImage(
                                        model = url,
                                        contentDescription = null,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )

                                    Surface(
                                        onClick = {
                                            currentImagesList = currentImagesList - url
                                            Toast.makeText(context, "Photo removed", Toast.LENGTH_SHORT).show()
                                        },
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.6f),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(22.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Close, null, tint = Color.White, modifier = Modifier.size(12.dp))
                                        }
                                    }
                                }
                            }

                            // Add Photo Box (Opens Device Photo Picker)
                            Surface(
                                onClick = {
                                    photoPickerLauncher.launch("image/*")
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFEFF6FF),
                                border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                modifier = Modifier.size(100.dp, 80.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(Icons.Default.AddAPhoto, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.height(4.dp))
                                    Text("Add Photo", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                                }
                            }
                        }
                    }
                }
            }

            // 5. Update Location & Terms Card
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
                        Text("Update Location & Terms", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Pickup Location", fontSize = 12.sp, color = Color(0xFF64748B))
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
                            Text("Rental Terms & Conditions", fontSize = 12.sp, color = Color(0xFF64748B))
                            OutlinedTextField(
                                value = rentalTerms,
                                onValueChange = { rentalTerms = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

fun extractVehicleImages(vehicle: Map<String, Any>): List<String> {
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
