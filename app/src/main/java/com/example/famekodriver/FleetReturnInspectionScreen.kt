package com.example.famekodriver

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FleetReturnInspectionScreen(
    rental: Map<String, Any> = emptyMap(),
    onBack: () -> Unit = {},
    onReviewAndConfirmReturn: () -> Unit = {}
) {
    val context = LocalContext.current

    val code = rental["code"]?.toString() ?: (rental["booking_code"]?.toString() ?: "")
    val renterName = rental["renter_name"]?.toString() ?: (rental["customer_name"]?.toString() ?: "Customer")
    val vehicleName = rental["vehicle_name"]?.toString() ?: "Rental Vehicle"
    val plate = rental["plate_number"]?.toString() ?: ""

    var checkExterior by remember { mutableStateOf(true) }
    var checkTyres by remember { mutableStateOf(true) }
    var checkLights by remember { mutableStateOf(true) }
    var checkInterior by remember { mutableStateOf(true) }

    var selectedFuelLevel by remember { mutableStateOf("Full") }
    var odometerText by remember { mutableStateOf("42,850") }

    var checkSpareTyre by remember { mutableStateOf(true) }
    var checkJack by remember { mutableStateOf(true) }
    var checkRoadworthy by remember { mutableStateOf(true) }
    var checkInsurance by remember { mutableStateOf(true) }

    var damageNotes by remember { mutableStateOf("") }

    var photoRear by remember { mutableStateOf<Uri?>(null) }
    var photoInterior by remember { mutableStateOf<Uri?>(null) }
    var activeSlot by remember { mutableStateOf<String?>(null) }

    val imagePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            when (activeSlot) {
                "rear" -> photoRear = it
                "interior" -> photoInterior = it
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color(0xFF0F172A)
                            )
                        }

                        Column {
                            Text(
                                text = "Return Inspection",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = Color(0xFF0F172A)
                            )
                            Text("#$code", fontSize = 12.sp, color = Color(0xFF1D4ED8), fontWeight = FontWeight.Bold)
                        }
                    }

                    Surface(
                        color = Color(0xFFEFF6FF),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(modifier = Modifier.size(6.dp).background(Color(0xFF1D4ED8), CircleShape))
                            Text("In Progress", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF1D4ED8))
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
                        onClick = {
                            Toast.makeText(context, "Inspection saved! Reviewing return summary.", Toast.LENGTH_SHORT).show()
                            onReviewAndConfirmReturn()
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
                            Text("Review & Confirm Return", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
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
            // 1. Vehicle Header Summary Card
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
                        val vehicleImage = (rental["vehicle_image"] ?: rental["image_url"] ?: rental["image"])?.toString() ?: ""
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFFF1F5F9))
                        ) {
                            if (vehicleImage.isNotBlank()) {
                                AsyncImage(
                                    model = vehicleImage,
                                    contentDescription = vehicleName,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF94A3B8), modifier = Modifier.size(48.dp))
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(vehicleName, fontWeight = FontWeight.Black, fontSize = 18.sp, color = Color(0xFF0F172A))
                            Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(6.dp)) {
                                Text(plate, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.Person, null, tint = Color(0xFF64748B), modifier = Modifier.size(15.dp))
                                Text(renterName, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.Schedule, null, tint = Color(0xFF64748B), modifier = Modifier.size(15.dp))
                                Text("Return: Oct 15, 2025 • 10:05 AM", fontSize = 12.sp, color = Color(0xFF64748B))
                            }
                        }
                    }
                }
            }

            // 2. 1. Vehicle Condition Checklist
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("1. Vehicle Condition Checklist", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                                Text("Compare current state against pickup baseline", fontSize = 11.sp, color = Color(0xFF64748B))
                            }

                            Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(8.dp)) {
                                Text("4 items", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                            }
                        }

                        // Exterior
                        Row(modifier = Modifier.fillMaxWidth().clickable { checkExterior = !checkExterior }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFFEFF6FF), modifier = Modifier.size(36.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                                    }
                                }
                                Column {
                                    Text("Exterior", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                                    Text("Pickup: Clean, no dents", fontSize = 11.sp, color = Color(0xFF64748B))
                                }
                            }
                            Checkbox(checked = checkExterior, onCheckedChange = { checkExterior = it }, colors = CheckboxDefaults.colors(checkedColor = Color(0xFF1D4ED8)))
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        // Tyres
                        Row(modifier = Modifier.fillMaxWidth().clickable { checkTyres = !checkTyres }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFFEFF6FF), modifier = Modifier.size(36.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Adjust, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                                    }
                                }
                                Column {
                                    Text("Tyres", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                                    Text("Pickup: Good tread (all 4)", fontSize = 11.sp, color = Color(0xFF64748B))
                                }
                            }
                            Checkbox(checked = checkTyres, onCheckedChange = { checkTyres = it }, colors = CheckboxDefaults.colors(checkedColor = Color(0xFF1D4ED8)))
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        // Lights
                        Row(modifier = Modifier.fillMaxWidth().clickable { checkLights = !checkLights }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFFEFF6FF), modifier = Modifier.size(36.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Lightbulb, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                                    }
                                }
                                Column {
                                    Text("Lights", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                                    Text("Pickup: Headlights & indicators OK", fontSize = 11.sp, color = Color(0xFF64748B))
                                }
                            }
                            Checkbox(checked = checkLights, onCheckedChange = { checkLights = it }, colors = CheckboxDefaults.colors(checkedColor = Color(0xFF1D4ED8)))
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        // Interior
                        Row(modifier = Modifier.fillMaxWidth().clickable { checkInterior = !checkInterior }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFFEFF6FF), modifier = Modifier.size(36.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.AirlineSeatReclineNormal, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                                    }
                                }
                                Column {
                                    Text("Interior", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                                    Text("Pickup: Clean upholstery, AC cold", fontSize = 11.sp, color = Color(0xFF64748B))
                                }
                            }
                            Checkbox(checked = checkInterior, onCheckedChange = { checkInterior = it }, colors = CheckboxDefaults.colors(checkedColor = Color(0xFF1D4ED8)))
                        }
                    }
                }
            }

            // 3. 2. Fuel Level & Odometer
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("2. Fuel Level & Odometer", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Fuel Level at Return", fontSize = 12.sp, color = Color(0xFF64748B))

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                listOf("Full", "3/4", "1/2").forEach { level ->
                                    val isSelected = selectedFuelLevel == level
                                    Button(
                                        onClick = { selectedFuelLevel = level },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isSelected) Color(0xFF1D4ED8) else Color.White
                                        ),
                                        border = if (isSelected) null else BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                        modifier = Modifier.weight(1f).height(46.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(Icons.Default.LocalGasStation, null, tint = if (isSelected) Color.White else Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                                            Text(level, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = if (isSelected) Color.White else Color(0xFF0F172A))
                                        }
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Current Mileage / Odometer", fontSize = 12.sp, color = Color(0xFF64748B))
                            OutlinedTextField(
                                value = odometerText,
                                onValueChange = { odometerText = it },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                leadingIcon = { Icon(Icons.Default.Speed, null, tint = Color(0xFF1D4ED8)) },
                                suffix = { Text("km", fontSize = 12.sp, color = Color(0xFF64748B)) },
                                singleLine = true
                            )
                            Text("Pickup reading: 42,410 km (+440 km driven)", fontSize = 11.sp, color = Color(0xFF64748B))
                        }
                    }
                }
            }

            // 4. 3. Accessories & Documents
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("3. Accessories & Documents", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))

                        Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFEFF6FF), modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(12.dp).clickable { checkSpareTyre = !checkSpareTyre }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Default.RadioButtonUnchecked, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                                    Text("Spare tyre", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Color(0xFF0F172A))
                                }
                                Checkbox(checked = checkSpareTyre, onCheckedChange = { checkSpareTyre = it }, colors = CheckboxDefaults.colors(checkedColor = Color(0xFF1D4ED8)))
                            }
                        }

                        Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFEFF6FF), modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(12.dp).clickable { checkJack = !checkJack }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Default.Build, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                                    Text("Jack", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Color(0xFF0F172A))
                                }
                                Checkbox(checked = checkJack, onCheckedChange = { checkJack = it }, colors = CheckboxDefaults.colors(checkedColor = Color(0xFF1D4ED8)))
                            }
                        }

                        Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFEFF6FF), modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(12.dp).clickable { checkRoadworthy = !checkRoadworthy }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Default.Verified, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                                    Text("Roadworthy", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Color(0xFF0F172A))
                                }
                                Checkbox(checked = checkRoadworthy, onCheckedChange = { checkRoadworthy = it }, colors = CheckboxDefaults.colors(checkedColor = Color(0xFF1D4ED8)))
                            }
                        }

                        Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFEFF6FF), modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(12.dp).clickable { checkInsurance = !checkInsurance }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Default.Description, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                                    Text("Insurance", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Color(0xFF0F172A))
                                }
                                Checkbox(checked = checkInsurance, onCheckedChange = { checkInsurance = it }, colors = CheckboxDefaults.colors(checkedColor = Color(0xFF1D4ED8)))
                            }
                        }
                    }
                }
            }

            // 5. 4. Damage / Issue Notes
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("4. Damage / Issue Notes", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                        OutlinedTextField(
                            value = damageNotes,
                            onValueChange = { damageNotes = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(100.dp),
                            placeholder = { Text("Note any new scratches, dents, interior stains, or missing items...", fontSize = 12.sp, color = Color(0xFF94A3B8)) },
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }
            }

            // 6. 5. Inspection Photographs
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("5. Inspection Photographs", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                            Text("2 / 4 added", fontSize = 11.sp, color = Color(0xFF64748B))
                        }

                        // 2x2 Photo Upload Grid
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                // Photo 1: Front
                                val frontPhoto = (rental["front_photo"] ?: rental["vehicle_image"] ?: rental["image_url"])?.toString() ?: ""
                                val odoPhoto = (rental["odometer_photo"] ?: rental["dashboard_image"])?.toString() ?: ""

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(110.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFFF1F5F9))
                                ) {
                                    if (frontPhoto.isNotBlank()) {
                                        AsyncImage(
                                            model = frontPhoto,
                                            contentDescription = null,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF94A3B8), modifier = Modifier.size(32.dp))
                                        }
                                    }
                                    Surface(color = Color.Black.copy(alpha = 0.6f), shape = RoundedCornerShape(6.dp), modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)) {
                                        Text("Front", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                }

                                // Photo 2: Odometer
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(110.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFFF1F5F9))
                                ) {
                                    if (odoPhoto.isNotBlank()) {
                                        AsyncImage(
                                            model = odoPhoto,
                                            contentDescription = null,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Speed, null, tint = Color(0xFF94A3B8), modifier = Modifier.size(32.dp))
                                        }
                                    }
                                    Surface(color = Color.Black.copy(alpha = 0.6f), shape = RoundedCornerShape(6.dp), modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)) {
                                        Text("Odometer", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                // Photo 3: Rear
                                Surface(
                                    onClick = {
                                        activeSlot = "rear"
                                        imagePickerLauncher.launch("image/*")
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFFEFF6FF),
                                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                    modifier = Modifier.weight(1f).height(110.dp)
                                ) {
                                    if (photoRear != null) {
                                        AsyncImage(model = photoRear, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                    } else {
                                        Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                            Icon(Icons.Default.AddAPhoto, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                            Spacer(Modifier.height(4.dp))
                                            Text("Rear", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF1D4ED8))
                                        }
                                    }
                                }

                                // Photo 4: Interior
                                Surface(
                                    onClick = {
                                        activeSlot = "interior"
                                        imagePickerLauncher.launch("image/*")
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFFEFF6FF),
                                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                    modifier = Modifier.weight(1f).height(110.dp)
                                ) {
                                    if (photoInterior != null) {
                                        AsyncImage(model = photoInterior, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                    } else {
                                        Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                            Icon(Icons.Default.AddAPhoto, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                            Spacer(Modifier.height(4.dp))
                                            Text("Interior", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF1D4ED8))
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
