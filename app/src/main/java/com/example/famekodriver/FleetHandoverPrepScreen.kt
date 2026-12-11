package com.example.famekodriver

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FleetHandoverPrepScreen(
    booking: Map<String, Any> = emptyMap(),
    onBack: () -> Unit = {},
    onProceedToCashPayment: () -> Unit = {}
) {
    val context = LocalContext.current

    val code = booking["code"]?.toString() ?: (booking["booking_code"]?.toString() ?: "")
    val renterName = booking["renter_name"]?.toString() ?: (booking["customer_name"]?.toString() ?: "Customer")
    val vehicleName = booking["vehicle_name"]?.toString() ?: "Rental Vehicle"
    val plate = booking["plate_number"]?.toString() ?: ""

    var checkExterior by remember { mutableStateOf(false) }
    var checkTyres by remember { mutableStateOf(false) }
    var checkLights by remember { mutableStateOf(false) }
    var checkInterior by remember { mutableStateOf(false) }

    var checkSpareTyre by remember { mutableStateOf(false) }
    var checkJack by remember { mutableStateOf(false) }
    var checkRoadworthy by remember { mutableStateOf(false) }
    var checkInsurance by remember { mutableStateOf(false) }

    var damageNotes by remember { mutableStateOf("Minor scratch on rear bumper") }
    var selectedFuelLevel by remember { mutableStateOf("Full") }

    val checkedCount = (if (checkExterior) 1 else 0) +
            (if (checkTyres) 1 else 0) +
            (if (checkLights) 1 else 0) +
            (if (checkInterior) 1 else 0) +
            (if (checkSpareTyre) 1 else 0) +
            (if (checkJack) 1 else 0) +
            (if (checkRoadworthy) 1 else 0) +
            (if (checkInsurance) 1 else 0)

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
                                text = "Handover Preparation",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = Color(0xFF0F172A)
                            )
                            Text("#$code", fontSize = 12.sp, color = Color(0xFF1D4ED8), fontWeight = FontWeight.Bold)
                        }
                    }

                    IconButton(onClick = {
                        Toast.makeText(context, "Handover help & guidelines", Toast.LENGTH_SHORT).show()
                    }) {
                        Surface(shape = CircleShape, color = Color(0xFFF1F5F9), modifier = Modifier.size(36.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.HelpOutline, contentDescription = "Help", tint = Color(0xFF0F172A), modifier = Modifier.size(20.dp))
                            }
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
                            Toast.makeText(context, "Checklist saved! Proceeding to cash collection.", Toast.LENGTH_SHORT).show()
                            onProceedToCashPayment()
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
                            Text("Proceed to Cash Payment", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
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
            // 1. Top Customer & Booking Summary Card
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(shape = CircleShape, color = Color(0xFFEFF6FF), modifier = Modifier.size(48.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Person, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(24.dp))
                                }
                            }

                            Column {
                                Text(renterName, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                                Spacer(Modifier.height(2.dp))
                                Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(6.dp)) {
                                    Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(Icons.Default.Verified, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(12.dp))
                                        Text("Ghana Card Verified", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Text("$vehicleName • $plate", fontSize = 12.sp, color = Color(0xFF64748B))
                            }
                        }

                        Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFEFF6FF), modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Default.Event, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                Column {
                                    Text("Agreed Period", fontSize = 11.sp, color = Color(0xFF64748B))
                                    Text("Oct 12–15 (3 Days)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                                }
                            }
                        }

                        Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFEFF6FF), modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Default.Payments, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                Column {
                                    Text("Cash Amount Expected", fontSize = 11.sp, color = Color(0xFF64748B))
                                    Text("GH₵ 1,950", fontWeight = FontWeight.Black, fontSize = 18.sp, color = Color(0xFF1D4ED8))
                                }
                            }
                        }
                    }
                }
            }

            // 2. Practical Handover Checklist Section
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Practical Handover Checklist", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                    Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(8.dp)) {
                        Text("$checkedCount / 8 Checked", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8), modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                    }
                }
            }

            // Group 1: Vehicle Condition Checklist
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                            Text("1. Vehicle Condition Checklist", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                        }

                        // Checkbox Item: Exterior
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { checkExterior = !checkExterior },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
                                Text("Exterior", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Color(0xFF0F172A))
                            }
                            Checkbox(checked = checkExterior, onCheckedChange = { checkExterior = it }, colors = CheckboxDefaults.colors(checkedColor = Color(0xFF1D4ED8)))
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        // Checkbox Item: Tyres
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { checkTyres = !checkTyres },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Default.Adjust, null, tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
                                Text("Tyres", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Color(0xFF0F172A))
                            }
                            Checkbox(checked = checkTyres, onCheckedChange = { checkTyres = it }, colors = CheckboxDefaults.colors(checkedColor = Color(0xFF1D4ED8)))
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        // Checkbox Item: Lights
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { checkLights = !checkLights },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Default.Lightbulb, null, tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
                                Text("Lights", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Color(0xFF0F172A))
                            }
                            Checkbox(checked = checkLights, onCheckedChange = { checkLights = it }, colors = CheckboxDefaults.colors(checkedColor = Color(0xFF1D4ED8)))
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        // Checkbox Item: Interior
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { checkInterior = !checkInterior },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Default.AirlineSeatReclineNormal, null, tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
                                Text("Interior", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Color(0xFF0F172A))
                            }
                            Checkbox(checked = checkInterior, onCheckedChange = { checkInterior = it }, colors = CheckboxDefaults.colors(checkedColor = Color(0xFF1D4ED8)))
                        }
                    }
                }
            }

            // Group 2: Existing Damage Documentation
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Warning, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                            Text("2. Existing Damage Documentation", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Damage Notes", fontSize = 12.sp, color = Color(0xFF64748B))
                            OutlinedTextField(
                                value = damageNotes,
                                onValueChange = { damageNotes = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(90.dp),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    Toast.makeText(context, "Opening camera...", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEFF6FF)),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.AddAPhoto, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                                    Text("Add Photo", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8))
                                }
                            }

                            Text("No new photos attached", fontSize = 11.sp, color = Color(0xFF64748B))
                        }
                    }
                }
            }

            // Group 3: Fuel Level
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.LocalGasStation, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                            Text("3. Fuel Level", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                        }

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
                                    Text(level, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = if (isSelected) Color.White else Color(0xFF0F172A))
                                }
                            }
                        }
                    }
                }
            }

            // Group 4: Accessories & Documents
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Folder, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                            Text("4. Accessories & Documents", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                        }

                        // Spare tyre
                        Row(modifier = Modifier.fillMaxWidth().clickable { checkSpareTyre = !checkSpareTyre }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Default.RadioButtonUnchecked, null, tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
                                Text("Spare tyre", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Color(0xFF0F172A))
                            }
                            Checkbox(checked = checkSpareTyre, onCheckedChange = { checkSpareTyre = it }, colors = CheckboxDefaults.colors(checkedColor = Color(0xFF1D4ED8)))
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        // Jack
                        Row(modifier = Modifier.fillMaxWidth().clickable { checkJack = !checkJack }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Default.Build, null, tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
                                Text("Jack", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Color(0xFF0F172A))
                            }
                            Checkbox(checked = checkJack, onCheckedChange = { checkJack = it }, colors = CheckboxDefaults.colors(checkedColor = Color(0xFF1D4ED8)))
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        // Roadworthy
                        Row(modifier = Modifier.fillMaxWidth().clickable { checkRoadworthy = !checkRoadworthy }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Default.Description, null, tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
                                Text("Roadworthy", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Color(0xFF0F172A))
                            }
                            Checkbox(checked = checkRoadworthy, onCheckedChange = { checkRoadworthy = it }, colors = CheckboxDefaults.colors(checkedColor = Color(0xFF1D4ED8)))
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        // Insurance
                        Row(modifier = Modifier.fillMaxWidth().clickable { checkInsurance = !checkInsurance }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Default.Shield, null, tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
                                Text("Insurance", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Color(0xFF0F172A))
                            }
                            Checkbox(checked = checkInsurance, onCheckedChange = { checkInsurance = it }, colors = CheckboxDefaults.colors(checkedColor = Color(0xFF1D4ED8)))
                        }
                    }
                }
            }
        }
    }
}
