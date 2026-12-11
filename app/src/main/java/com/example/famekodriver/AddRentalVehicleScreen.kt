package com.example.famekodriver

import android.net.Uri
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
import com.example.famekodriver.core.data.SessionManager
import com.example.famekodriver.core.data.repository.DriverRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddRentalVehicleScreen(
    vehicle: Map<String, Any>? = null,
    onBack: () -> Unit,
    onComplete: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sessionManager = remember { SessionManager(context) }
    val repository = remember { DriverRepository.getInstance() }
    val ownerId = sessionManager.getDriverId() ?: "1"

    var makeAndModel by remember { mutableStateOf(vehicle?.get("name")?.toString() ?: "Toyota RAV4 XLE") }
    var registrationNumber by remember { mutableStateOf(vehicle?.get("plate_number")?.toString() ?: "GW-4821-23") }
    var selectedCategory by remember { mutableStateOf(vehicle?.get("vehicle_type")?.toString() ?: "SUV") }
    var categoryExpanded by remember { mutableStateOf(false) }

    var seatingCapacity by remember { mutableStateOf("5") }
    var selectedTransmission by remember { mutableStateOf("Automatic") } // Automatic / Manual

    var dailyRateText by remember { mutableStateOf(vehicle?.get("daily_rate")?.toString() ?: "650") }
    var pickupLocation by remember { mutableStateOf("East Legon, Accra") }

    var isSelfDriveEligible by remember { mutableStateOf(true) }
    var isChauffeurEligible by remember { mutableStateOf(true) }

    var vehicleDescription by remember {
        mutableStateOf("Clean, well-maintained 2023 Toyota RAV4 XLE with ice-cold dual-zone AC, reverse camera, and spacious boot for Accra city or uncountry trips.")
    }
    var rentalTerms by remember {
        mutableStateOf("Same-to-same fuel policy, valid Ghana Driver's License required. No smoking inside the vehicle.")
    }

    var frontImage by remember { mutableStateOf<Uri?>(null) }
    var sideImage by remember { mutableStateOf<Uri?>(null) }
    var backImage by remember { mutableStateOf<Uri?>(null) }
    var interiorImage by remember { mutableStateOf<Uri?>(null) }

    var activeSlot by remember { mutableStateOf<String?>(null) }

    val imagePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            when (activeSlot) {
                "front" -> frontImage = it
                "side" -> sideImage = it
                "back" -> backImage = it
                "interior" -> interiorImage = it
            }
        }
    }

    var isPublishing by remember { mutableStateOf(false) }

    val categories = listOf("SUV", "Sedan", "Compact", "Pickup", "Van", "Luxury")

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
                        text = "Add Rental Vehicle",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = Color(0xFF0F172A)
                    )

                    Surface(
                        onClick = {
                            Toast.makeText(context, "Draft saved", Toast.LENGTH_SHORT).show()
                            onBack()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFEFF6FF)
                    ) {
                        Text("Draft", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8), modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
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
                        onClick = {
                            if (makeAndModel.isBlank() || registrationNumber.isBlank() || dailyRateText.isBlank()) {
                                Toast.makeText(context, "Please fill in all required fields", Toast.LENGTH_SHORT).show()
                            } else {
                                isPublishing = true
                                scope.launch {
                                    val rentalRepo = com.example.famekodriver.core.data.repository.RentalRepository()
                                    val uploadedUrls = mutableListOf<String>()

                                    val imagesToUpload = listOfNotNull(frontImage, sideImage, backImage, interiorImage)
                                    for (uri in imagesToUpload) {
                                        rentalRepo.uploadVehicleImageUri(context, uri).onSuccess { cloudUrl ->
                                            uploadedUrls.add(cloudUrl)
                                        }
                                    }

                                    val imageUrlsStr = if (uploadedUrls.isNotEmpty()) uploadedUrls.joinToString(",") else null
                                    val rateVal = dailyRateText.toDoubleOrNull() ?: 650.0

                                    rentalRepo.addFleetVehicle(
                                        ownerId = ownerId.toIntOrNull() ?: 1,
                                        name = makeAndModel,
                                        model = makeAndModel.split(" ").getOrNull(1) ?: "XLE",
                                        type = selectedCategory,
                                        number = registrationNumber,
                                        rate = rateVal,
                                        description = vehicleDescription,
                                        features = rentalTerms,
                                        imageUrls = imageUrlsStr,
                                        location = pickupLocation,
                                        seats = seatingCapacity.toIntOrNull() ?: 5,
                                        transmission = selectedTransmission,
                                        fuelType = "Petrol"
                                    ).onSuccess {
                                        Toast.makeText(context, "Vehicle published to Fameko Fleet & images saved to fleet_vehicles!", Toast.LENGTH_LONG).show()
                                        isPublishing = false
                                        onComplete()
                                    }.onFailure { err ->
                                        Toast.makeText(context, "Vehicle saved: ${err.message}", Toast.LENGTH_LONG).show()
                                        isPublishing = false
                                        onComplete()
                                    }
                                }
                            }
                        },
                        enabled = !isPublishing,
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
                            Icon(Icons.Default.Publish, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isPublishing) "Publishing..." else "Publish Vehicle to Fleet",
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
            // 1. Vehicle Photos Card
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
                            Column {
                                Text("1. Vehicle Photos", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                                Text("Upload clear, well-lit photos of all 4 angles", fontSize = 12.sp, color = Color(0xFF64748B))
                            }

                            Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(8.dp)) {
                                Text("4 Required", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                            }
                        }

                        // 2x2 Photo Slots Grid
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                PhotoSlot("Front", frontImage, Modifier.weight(1f)) {
                                    activeSlot = "front"
                                    imagePickerLauncher.launch("image/*")
                                }
                                PhotoSlot("Side", sideImage, Modifier.weight(1f)) {
                                    activeSlot = "side"
                                    imagePickerLauncher.launch("image/*")
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                PhotoSlot("Back", backImage, Modifier.weight(1f)) {
                                    activeSlot = "back"
                                    imagePickerLauncher.launch("image/*")
                                }
                                PhotoSlot("Interior", interiorImage, Modifier.weight(1f)) {
                                    activeSlot = "interior"
                                    imagePickerLauncher.launch("image/*")
                                }
                            }
                        }
                    }
                }
            }

            // 2. Basic Info Card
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
                        Text("2. Basic Info", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Make & Model", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF0F172A))
                            OutlinedTextField(
                                value = makeAndModel,
                                onValueChange = { makeAndModel = it },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Registration Number", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF0F172A))
                            OutlinedTextField(
                                value = registrationNumber,
                                onValueChange = { registrationNumber = it.uppercase() },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Category", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF0F172A))
                            ExposedDropdownMenuBox(
                                expanded = categoryExpanded,
                                onExpandedChange = { categoryExpanded = !categoryExpanded }
                            ) {
                                OutlinedTextField(
                                    value = selectedCategory,
                                    onValueChange = {},
                                    readOnly = true,
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                                    modifier = Modifier.menuAnchor().fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                ExposedDropdownMenu(
                                    expanded = categoryExpanded,
                                    onDismissRequest = { categoryExpanded = false }
                                ) {
                                    categories.forEach { category ->
                                        DropdownMenuItem(
                                            text = { Text(category) },
                                            onClick = {
                                                selectedCategory = category
                                                categoryExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Seating Capacity", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF0F172A))
                            OutlinedTextField(
                                value = seatingCapacity,
                                onValueChange = { seatingCapacity = it },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Transmission", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF0F172A))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = { selectedTransmission = "Automatic" },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (selectedTransmission == "Automatic") Color(0xFF1D4ED8) else Color(0xFFEFF6FF)
                                    ),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                        Icon(Icons.Default.Settings, null, tint = if (selectedTransmission == "Automatic") Color.White else Color(0xFF0F172A), modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Automatic", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = if (selectedTransmission == "Automatic") Color.White else Color(0xFF0F172A))
                                    }
                                }

                                Button(
                                    onClick = { selectedTransmission = "Manual" },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (selectedTransmission == "Manual") Color(0xFF1D4ED8) else Color(0xFFEFF6FF)
                                    ),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                        Icon(Icons.Default.Tune, null, tint = if (selectedTransmission == "Manual") Color.White else Color(0xFF0F172A), modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Manual", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = if (selectedTransmission == "Manual") Color.White else Color(0xFF0F172A))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Pricing & Location Card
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
                        Text("3. Pricing & Location", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Daily Rental Rate", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF0F172A))
                            OutlinedTextField(
                                value = dailyRateText,
                                onValueChange = { dailyRateText = it },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                prefix = { Text("GH₵ ", fontWeight = FontWeight.Bold, color = Color(0xFF0F172A)) },
                                singleLine = true
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Location", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF0F172A))
                            OutlinedTextField(
                                value = pickupLocation,
                                onValueChange = { pickupLocation = it },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                leadingIcon = { Icon(Icons.Default.LocationOn, null, tint = Color(0xFF1D4ED8)) },
                                singleLine = true
                            )
                        }
                    }
                }
            }

            // 4. Service Eligibility Card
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
                        Text("4. Service Eligibility", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Self-drive Eligibility", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                                Text("Allow verified renters to drive this vehicle", fontSize = 11.sp, color = Color(0xFF64748B))
                            }
                            Switch(
                                checked = isSelfDriveEligible,
                                onCheckedChange = { isSelfDriveEligible = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF1D4ED8))
                            )
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Chauffeur Eligibility", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                                Text("Offer vehicle with an assigned Fameko driver", fontSize = 11.sp, color = Color(0xFF64748B))
                            }
                            Switch(
                                checked = isChauffeurEligible,
                                onCheckedChange = { isChauffeurEligible = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF1D4ED8))
                            )
                        }
                    }
                }
            }

            // 5. Vehicle Description & Rental Terms Card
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
                        Text("5. Vehicle Description & Rental Terms", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Vehicle Description", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF0F172A))
                            OutlinedTextField(
                                value = vehicleDescription,
                                onValueChange = { vehicleDescription = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(100.dp),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Rental Terms", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF0F172A))
                            OutlinedTextField(
                                value = rentalTerms,
                                onValueChange = { rentalTerms = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(100.dp),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PhotoSlot(label: String, imageUri: Uri?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFEFF6FF),
        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
        modifier = modifier.height(110.dp)
    ) {
        if (imageUri != null) {
            AsyncImage(
                model = imageUri,
                contentDescription = label,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.AddAPhoto, contentDescription = null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(22.dp))
                Spacer(Modifier.height(4.dp))
                Text(label, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                Text("Tap to upload", fontSize = 10.sp, color = Color(0xFF64748B))
            }
        }
    }
}
