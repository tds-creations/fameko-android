package com.example.famekodriver

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.famekodriver.core.data.SessionManager
import com.example.famekodriver.core.data.repository.DriverRepository
import com.example.famekodriver.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RentalsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repository = remember { DriverRepository.getInstance() }
    val sessionManager = remember { SessionManager(context) }
    val scope = rememberCoroutineScope()
    
    var rentals by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    
    var showVerifyDialog by remember { mutableStateOf<Int?>(null) } // rentalId
    var verificationCode by remember { mutableStateOf("") }
    var isVerifying by remember { mutableStateOf(false) }

    var showReturnDialog by remember { mutableStateOf<Int?>(null) } // rentalId
    var postReturnStatus by remember { mutableStateOf("AVAILABLE") }
    var isConfirmingReturn by remember { mutableStateOf(false) }

    fun fetchRentals() {
        isLoading = true
        val driverId = sessionManager.getDriverId() ?: ""
        scope.launch {
            repository.getDriverRentals(driverId).onSuccess { list ->
                rentals = list
                isLoading = false
            }.onFailure {
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        fetchRentals()
    }

    LaunchedEffect(Unit) {
        repository.events.collect { event ->
            if (event is com.example.famekodriver.core.domain.model.FamekoEvent.RentalDestinationUpdated) {
                fetchRentals()
            }
        }
    }

    if (showVerifyDialog != null) {
        AlertDialog(
            onDismissRequest = { if (!isVerifying) showVerifyDialog = null },
            title = { Text("Verify Rental Handshake Code") },
            text = {
                Column {
                    Text("Ensure Cash Payment has been recorded before verifying the customer's handshake code.")
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = verificationCode,
                        onValueChange = { verificationCode = it.uppercase() },
                        label = { Text("Booking Code (4 Digits)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isVerifying = true
                        scope.launch {
                            repository.verifyRentalCode(showVerifyDialog!!, verificationCode).onSuccess { success ->
                                if (success) {
                                    Toast.makeText(context, "Handshake Successful! Trip Activated.", Toast.LENGTH_LONG).show()
                                    showVerifyDialog = null
                                    verificationCode = ""
                                    fetchRentals()
                                } else {
                                    Toast.makeText(context, "Handshake failed. Ensure cash payment is recorded & code is correct.", Toast.LENGTH_LONG).show()
                                }
                                isVerifying = false
                            }.onFailure {
                                Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_SHORT).show()
                                isVerifying = false
                            }
                        }
                    },
                    enabled = verificationCode.length >= 4 && !isVerifying
                ) {
                    if (isVerifying) CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White)
                    else Text("Verify & Activate")
                }
            },
            dismissButton = {
                TextButton(onClick = { showVerifyDialog = null }, enabled = !isVerifying) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showReturnDialog != null) {
        AlertDialog(
            onDismissRequest = { if (!isConfirmingReturn) showReturnDialog = null },
            title = { Text("Confirm Vehicle Return") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Confirm physical receipt of returned vehicle and select post-return condition:")
                    
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = postReturnStatus == "AVAILABLE",
                            onClick = { postReturnStatus = "AVAILABLE" }
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Available (Ready for next booking)", fontWeight = FontWeight.Bold)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = postReturnStatus == "MAINTENANCE",
                            onClick = { postReturnStatus = "MAINTENANCE" }
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Maintenance (Vehicle requires repairs)", fontWeight = FontWeight.Bold, color = Color(0xFFD9480F))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isConfirmingReturn = true
                        val ownerId = sessionManager.getDriverId()?.removePrefix("OWNER:")?.removePrefix("DRIVER:")?.toIntOrNull() ?: 0
                        scope.launch {
                            repository.confirmVehicleReturn(showReturnDialog!!, ownerId, postReturnStatus).onSuccess { success ->
                                if (success) {
                                    Toast.makeText(context, "Return confirmed successfully!", Toast.LENGTH_LONG).show()
                                    showReturnDialog = null
                                    fetchRentals()
                                } else {
                                    Toast.makeText(context, "Failed to confirm return", Toast.LENGTH_SHORT).show()
                                }
                                isConfirmingReturn = false
                            }.onFailure {
                                Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_SHORT).show()
                                isConfirmingReturn = false
                            }
                        }
                    },
                    enabled = !isConfirmingReturn
                ) {
                    if (isConfirmingReturn) CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White)
                    else Text("Confirm Return")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReturnDialog = null }, enabled = !isConfirmingReturn) {
                    Text("Cancel")
                }
            }
        )
    }

    val activeRentalJobs = remember(rentals) {
        rentals.filter { rental ->
            val status = (rental["status"]?.toString() ?: "").uppercase()
            status != "CANCELLED" && status != "REJECTED"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Rental Jobs", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                    }
                }
            )
        }
    ) { padding ->
        if (isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color(0xFF004E89))
            }
        } else if (activeRentalJobs.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Key, null, modifier = Modifier.size(64.dp), tint = Color.LightGray)
                    Spacer(Modifier.height(16.dp))
                    Text("No active assigned rental jobs", color = Color.Gray)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(activeRentalJobs) { rental ->
                    val rId = (rental["id"] as? Number)?.toInt() ?: 0
                    val rStatus = (rental["status"]?.toString() ?: "PENDING").uppercase()
                    val pStatus = (rental["payment_status"]?.toString() ?: "PENDING").uppercase()
                    val ownerId = sessionManager.getDriverId()?.removePrefix("OWNER:")?.removePrefix("DRIVER:")?.toIntOrNull() ?: 0
                    
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        elevation = CardDefaults.cardElevation(4.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFFF0F2F5),
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    val pic = rental["customer_profile_pic"]?.toString()
                                    if (!pic.isNullOrEmpty()) {
                                        AsyncImage(
                                            model = pic,
                                            contentDescription = null,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                        )
                                    } else {
                                        Icon(Icons.Default.Person, null, modifier = Modifier.padding(12.dp), tint = Color.Gray)
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = rental["customer_name"].toString(),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    )
                                    Text(
                                        text = "Payment: $pStatus (CASH)",
                                        fontSize = 12.sp,
                                        color = if (pStatus == "PAID") Color(0xFF2B8A3E) else Color(0xFFD97706),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.weight(1f))
                                Surface(
                                    color = when (rStatus) {
                                        "ACTIVE" -> Color(0xFFE6F4EA)
                                        "BOOKED" -> Color(0xFFFEF3C7)
                                        "RETURN_PENDING" -> Color(0xFFFED7AA)
                                        else -> Color(0xFFF1F5F9)
                                    },
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = rStatus,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = when (rStatus) {
                                            "ACTIVE" -> Color(0xFF2B8A3E)
                                            "BOOKED" -> Color(0xFFD97706)
                                            "RETURN_PENDING" -> Color(0xFFC2410C)
                                            else -> Color.DarkGray
                                        }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                            
                            DetailRow(Icons.Default.DirectionsCar, "Vehicle", rental["vehicle_name"].toString())
                            DetailRow(Icons.Default.LocationOn, "Pickup", rental["pickup_location"].toString())

                            val dest = rental["destination_location"]?.toString()
                            if (!dest.isNullOrBlank()) {
                                DetailRow(Icons.Default.Flag, "Destination", dest)
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Action Row per Status
                            when (rStatus) {
                                "PENDING_OWNER_APPROVAL", "PENDING" -> {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    repository.approveRental(rId, ownerId).onSuccess {
                                                        Toast.makeText(context, "Booking Approved!", Toast.LENGTH_SHORT).show()
                                                        fetchRentals()
                                                    }
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2B8A3E)),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text("Approve Request")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    repository.rejectRental(rId, ownerId).onSuccess {
                                                        Toast.makeText(context, "Booking Rejected", Toast.LENGTH_SHORT).show()
                                                        fetchRentals()
                                                    }
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text("Reject", color = Color.Red)
                                        }
                                    }
                                }
                                "APPROVED_AWAITING_PAYMENT", "BOOKED" -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (pStatus != "PAID") {
                                            Button(
                                                onClick = {
                                                    val amount = (rental["total_price"] as? Number)?.toDouble() ?: 0.0
                                                    scope.launch {
                                                        repository.recordCashPayment(rId, ownerId, amount).onSuccess {
                                                            Toast.makeText(context, "Cash Payment Recorded!", Toast.LENGTH_SHORT).show()
                                                            fetchRentals()
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Icon(Icons.Default.Payments, null)
                                                Spacer(Modifier.width(8.dp))
                                                Text("Record Cash Payment")
                                            }
                                        }
                                        Button(
                                            onClick = { showVerifyDialog = rId },
                                            modifier = Modifier.fillMaxWidth(),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF004E89)),
                                            enabled = pStatus == "PAID",
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Icon(Icons.Default.LockOpen, null)
                                            Spacer(Modifier.width(8.dp))
                                            Text(if (pStatus == "PAID") "Verify Booking Code & Activate" else "Awaiting Cash Payment")
                                        }
                                    }
                                }
                                "ACTIVE", "IN_PROGRESS", "RETURN_PENDING" -> {
                                    Button(
                                        onClick = { showReturnDialog = rId },
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF004E89)),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Icon(Icons.Default.AssignmentTurnedIn, null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Confirm Vehicle Return & Inspect")
                                    }
                                }
                                else -> {
                                    Text("Status: $rStatus", fontSize = 12.sp, color = Color.Gray)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DetailRow(icon: ImageVector, label: String, value: String) {
    Row(modifier = Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, modifier = Modifier.size(16.dp), tint = Color.Gray)
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = "$label: ", fontSize = 13.sp, color = Color.Gray)
        Text(text = value, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
    }
}
