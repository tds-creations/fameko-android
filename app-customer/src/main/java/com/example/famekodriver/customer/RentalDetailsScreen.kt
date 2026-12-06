package com.example.famekodriver.customer

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import coil.compose.AsyncImage
import com.example.famekodriver.core.data.repository.RentalRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RentalDetailsScreen(
    rental: Map<String, Any>,
    onBack: () -> Unit = {},
    onNavigateToMainMap: () -> Unit = {},
    onStartNavigation: (Map<String, Any>) -> Unit = {}
) {
    val context = LocalContext.current
    val repository = remember { RentalRepository() }
    val scope = rememberCoroutineScope()

    val viewStack = remember { mutableStateListOf<String>("DETAILS") }
    val currentView = viewStack.lastOrNull() ?: "DETAILS"

    fun navigateToView(view: String) {
        if (currentView != view) {
            viewStack.add(view)
        }
    }

    fun popView(): Boolean {
        if (viewStack.size > 1) {
            viewStack.removeAt(viewStack.size - 1)
            return true
        }
        return false
    }

    BackHandler(enabled = viewStack.size > 1) {
        popView()
    }

    val rentalId = (rental["id"] as? Number)?.toInt() ?: 84920
    var currentStatus by remember { mutableStateOf((rental["status"]?.toString() ?: "BOOKED").uppercase()) }

    val bookingCode = rental["booking_code"]?.toString() ?: "FMK-84920"
    val vehicleName = rental["vehicle_name"]?.toString() ?: "2023 Toyota RAV4 XLE"
    val vehicleType = rental["vehicle_type"]?.toString() ?: "Compact SUV"
    val totalPrice = (rental["total_price"] as? Number)?.toDouble() ?: 1950.0
    val pickupLocation = rental["pickup_location"]?.toString() ?: "East Legon, Lagos Ave, Accra"
    val imageUrl = rental["vehicle_image"]?.toString()
        ?: "https://images.unsplash.com/photo-1568605117036-5fe5e7bab0b7?w=800&auto=format&fit=crop&q=80"

    val isRequested = currentStatus in listOf("REQUESTED", "PENDING", "PENDING_OWNER_APPROVAL")
    val isOutcome = currentStatus in listOf("REJECTED", "CANCELLED", "EXPIRED")
    val isActiveTrip = currentStatus in listOf("ACTIVE", "IN_PROGRESS", "UNLOCKED")
    val isReturnPending = currentStatus in listOf("RETURN_PENDING", "RETURN PENDING")
    val isCompleted = currentStatus == "COMPLETED"

    var isCancelling by remember { mutableStateOf(false) }

    when (currentView) {
        "HANDOVER_PREP" -> {
            RentalHandoverPrepScreen(
                rental = rental,
                onBack = { popView() },
                onViewHandoverCode = { navigateToView("VERIFICATION") }
            )
        }
        "VERIFICATION" -> {
            RentalHandoverVerificationScreen(
                rental = rental,
                onBack = { popView() }
            )
        }
        "RETURN_INFO" -> {
            RentalReturnInfoScreen(
                rental = rental,
                onBack = { popView() },
                onNotifyOwner = { navigateToView("RETURN_STATUS") }
            )
        }
        "RETURN_STATUS" -> {
            RentalReturnStatusScreen(
                rental = rental,
                onBack = { popView() },
                onContactSupport = { navigateToView("SUPPORT") }
            )
        }
        "RECEIPT" -> {
            RentalReceiptScreen(
                rental = rental,
                onBack = onBack,
                onBookAgain = onBack
            )
        }
        "SUPPORT" -> {
            RentalSupportScreen(
                rental = rental,
                onBack = { popView() }
            )
        }
        else -> {
            if (isCompleted) {
                RentalReceiptScreen(
                    rental = rental,
                    onBack = onBack,
                    onBookAgain = onBack
                )
            } else if (isReturnPending) {
                RentalReturnStatusScreen(
                    rental = rental,
                    onBack = onBack,
                    onContactSupport = { navigateToView("SUPPORT") }
                )
            } else if (isOutcome) {
                RentalBookingOutcomeScreen(
                    onBack = onBack,
                    onReturnToMarketplace = onBack
                )
            } else if (isActiveTrip) {
                ActiveRentalDashboardScreen(
                    rental = rental,
                    onBack = onBack,
                    onInitiateReturn = { navigateToView("RETURN_INFO") }
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFFF8FAFC))
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Header Bar
                        Surface(
                            color = Color(0xFF1D4ED8),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = onBack) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        tint = Color.White
                                    )
                                }

                                Text(
                                    text = "Booking #$bookingCode",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = Color.White
                                )

                                if (isRequested) {
                                    Surface(
                                        color = Color(0xFFFEF3C7),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Box(modifier = Modifier.size(6.dp).background(Color(0xFFB45309), CircleShape))
                                            Text("REQUESTED", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFB45309))
                                        }
                                    }
                                } else {
                                    IconButton(onClick = {
                                        navigateToView("SUPPORT")
                                    }) {
                                        Icon(Icons.Default.HeadsetMic, contentDescription = "Support", tint = Color.White)
                                    }
                                }
                            }
                        }

                        // Scrollable Content
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            if (isRequested) {
                                // REQUESTED / PENDING STATE
                                item {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(18.dp),
                                        color = Color(0xFFFFF7ED),
                                        border = BorderStroke(1.dp, Color(0xFFFFEDD5))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = Color(0xFFB45309).copy(alpha = 0.15f),
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Default.HourglassEmpty, null, tint = Color(0xFFB45309), modifier = Modifier.size(20.dp))
                                                }
                                            }

                                            Column {
                                                Text("Awaiting Owner Decision", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF9A3412))
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    text = "The fleet owner has not yet approved this request. You will be notified once they respond.",
                                                    fontSize = 13.sp,
                                                    color = Color(0xFF9A3412),
                                                    lineHeight = 18.sp
                                                )
                                            }
                                        }
                                    }
                                }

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
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(180.dp)
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(Color(0xFFF1F5F9))
                                            ) {
                                                AsyncImage(
                                                    model = imageUrl,
                                                    contentDescription = vehicleName,
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop
                                                )
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(vehicleName, fontWeight = FontWeight.Black, fontSize = 20.sp, color = Color(0xFF0F172A))
                                                    Spacer(Modifier.height(2.dp))
                                                    Text("$vehicleType • Accra, Ghana", fontSize = 13.sp, color = Color(0xFF64748B))
                                                }

                                                Column(horizontalAlignment = Alignment.End) {
                                                    Text("GH₵ ${(totalPrice / 3).toInt()}", fontWeight = FontWeight.Black, fontSize = 20.sp, color = Color(0xFF0F172A))
                                                    Text("/ day", fontSize = 11.sp, color = Color(0xFF64748B))
                                                }
                                            }

                                            HorizontalDivider(color = Color(0xFFF1F5F9))

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Icon(Icons.Default.Settings, null, tint = Color(0xFF64748B), modifier = Modifier.size(15.dp))
                                                    Text("Automatic", fontSize = 12.sp, color = Color(0xFF475569))
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Icon(Icons.Default.LocalGasStation, null, tint = Color(0xFF64748B), modifier = Modifier.size(15.dp))
                                                    Text("Petrol", fontSize = 12.sp, color = Color(0xFF475569))
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Icon(Icons.Default.Person, null, tint = Color(0xFF64748B), modifier = Modifier.size(15.dp))
                                                    Text("5 Seats", fontSize = 12.sp, color = Color(0xFF475569))
                                                }
                                            }
                                        }
                                    }
                                }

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
                                            Text("Booking Summary", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))

                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = Color(0xFFEFF6FF),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(14.dp),
                                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                        Icon(Icons.Default.Event, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                                        Column {
                                                            Text("Rental Dates & Duration", fontSize = 11.sp, color = Color(0xFF64748B))
                                                            Text("Oct 12 – Oct 15 • 3 Days", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                                        }
                                                    }

                                                    HorizontalDivider(color = Color(0xFFCBD5E1).copy(alpha = 0.5f))

                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                        Icon(Icons.Default.Payments, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                                        Column {
                                                            Text("Total Price", fontSize = 11.sp, color = Color(0xFF64748B))
                                                            Text("GH₵ ${totalPrice.toInt()} • Cash at Handover", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                                        }
                                                    }

                                                    HorizontalDivider(color = Color(0xFFCBD5E1).copy(alpha = 0.5f))

                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                        Icon(Icons.Default.Schedule, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                                        Column {
                                                            Text("Submission Date", fontSize = 11.sp, color = Color(0xFF64748B))
                                                            Text("Oct 10, 2025 at 2:15 PM", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                item {
                                    OutlinedButton(
                                        onClick = {
                                            isCancelling = true
                                            scope.launch {
                                                repository.cancelRental(rentalId).onSuccess {
                                                    Toast.makeText(context, "Booking Request Cancelled", Toast.LENGTH_SHORT).show()
                                                    onBack()
                                                }
                                                isCancelling = false
                                            }
                                        },
                                        enabled = !isCancelling,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, Color(0xFFDC2626)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                            Icon(Icons.Default.Close, null, tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("Cancel Request", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFFDC2626))
                                        }
                                    }
                                }
                            } else {
                                // BOOKED / CONFIRMED STATE
                                item {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(20.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color.White),
                                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(16.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(8.dp)) {
                                                    Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        Icon(Icons.Default.Check, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(14.dp))
                                                        Text("BOOKED", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF1D4ED8))
                                                    }
                                                }

                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Icon(Icons.Default.VerifiedUser, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                                                    Text("Owner Confirmed", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                                                }
                                            }

                                            Text("Ready for pickup", fontSize = 12.sp, color = Color(0xFF64748B))
                                        }
                                    }
                                }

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
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(180.dp)
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(Color(0xFFF1F5F9))
                                            ) {
                                                AsyncImage(
                                                    model = imageUrl,
                                                    contentDescription = vehicleName,
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop
                                                )
                                            }

                                            Text(vehicleName, fontWeight = FontWeight.Black, fontSize = 20.sp, color = Color(0xFF0F172A))

                                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Icon(Icons.Default.Settings, null, tint = Color(0xFF64748B), modifier = Modifier.size(15.dp))
                                                    Text("Automatic", fontSize = 12.sp, color = Color(0xFF475569))
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Icon(Icons.Default.LocalGasStation, null, tint = Color(0xFF64748B), modifier = Modifier.size(15.dp))
                                                    Text("Petrol", fontSize = 12.sp, color = Color(0xFF475569))
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Icon(Icons.Default.Person, null, tint = Color(0xFF64748B), modifier = Modifier.size(15.dp))
                                                    Text("5 Seats", fontSize = 12.sp, color = Color(0xFF475569))
                                                }
                                            }

                                            Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFEFF6FF), modifier = Modifier.fillMaxWidth()) {
                                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Icon(Icons.Default.Event, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                                                        Text("Rental Dates: Oct 12 – Oct 15 • 3 Days", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF0F172A))
                                                    }
                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Icon(Icons.Default.Payments, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                                                        Text("Total Amount Due: GH₵ ${totalPrice.toInt()}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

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
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Icon(Icons.Default.Payments, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                                    Text("Payment Method", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                                }

                                                Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(6.dp)) {
                                                    Text("CASH AT HANDOVER", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF1D4ED8), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                                }
                                            }

                                            Text("Pay GH₵ ${totalPrice.toInt()} in cash directly to the fleet owner when the vehicle is handed over.", fontSize = 12.sp, color = Color(0xFF475569), lineHeight = 16.sp)
                                        }
                                    }
                                }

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
                                                Text("Handover Location", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                                                Icon(Icons.Default.LocationOn, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                            }

                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(130.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(Color(0xFFE2E8F0)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Default.Map, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(36.dp))
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = Color.White,
                                                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                                                ) {
                                                    Text("Navigate", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color(0xFF1D4ED8), modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                                                }
                                            }

                                            Text(pickupLocation, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                            Text("Meet at the main entrance forecourt near the fuel station.", fontSize = 12.sp, color = Color(0xFF64748B))

                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = Color(0xFFEFF6FF),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(14.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Text("Handover Instructions", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Icon(Icons.Default.Badge, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                                                        Text("Present your valid Ghana Driver's License and Ghana Card for verification.", fontSize = 12.sp, color = Color(0xFF475569))
                                                    }
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                                                        Text("Inspect the vehicle exterior, fuel level, and odometer together with the owner.", fontSize = 12.sp, color = Color(0xFF475569))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Surface(
                                            onClick = {
                                                val intent = Intent(Intent.ACTION_DIAL, "tel:0241234567".toUri())
                                                context.startActivity(intent)
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                            color = Color(0xFFEFF6FF),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(vertical = 14.dp),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Default.Call, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(8.dp))
                                                Text("Contact Owner", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF1D4ED8))
                                            }
                                        }

                                        TextButton(
                                            onClick = {
                                                scope.launch {
                                                    repository.cancelRental(rentalId)
                                                    onBack()
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Cancel Booking", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFFDC2626))
                                        }
                                    }
                                }

                                item {
                                    Button(
                                        onClick = {
                                            navigateToView("HANDOVER_PREP")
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
                                            Text("Prepare for Handover", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                                            Spacer(Modifier.width(8.dp))
                                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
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
