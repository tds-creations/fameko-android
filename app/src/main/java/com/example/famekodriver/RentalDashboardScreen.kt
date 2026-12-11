package com.example.famekodriver

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.famekodriver.core.data.SessionManager
import com.example.famekodriver.core.data.repository.RentalRepository
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RentalDashboardScreen(
    onOpenDrawer: () -> Unit = {},
    onNavigateToAddVehicle: () -> Unit = {},
    onNavigateToInventory: () -> Unit = {},
    onNavigateToRequests: () -> Unit = {},
    onNavigateToActiveRentals: () -> Unit = {},
    onNavigateToEarnings: () -> Unit = {},
    onNavigateToNotifications: () -> Unit = {},
    onVehicleDetails: (Map<String, Any>) -> Unit = {},
    onReviewRequest: (Map<String, Any>) -> Unit = {},
    unreadCount: Int = 0
) {
    val context = LocalContext.current
    val repository = remember { RentalRepository() }
    val sessionManager = remember { SessionManager(context) }

    var dbVehicles by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var dbRentals by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var isLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val ownerId = sessionManager.getDriverId()?.toIntOrNull()
        if (ownerId != null && ownerId > 0) {
            repository.getFleetVehicles(ownerId).onSuccess { list ->
                dbVehicles = list
            }
            repository.getDriverRentals(ownerId.toString()).onSuccess { list ->
                dbRentals = list
                isLoaded = true
            }.onFailure {
                isLoaded = true
            }
        } else {
            dbVehicles = emptyList()
            dbRentals = emptyList()
            isLoaded = true
        }
    }

    val totalVehiclesCount = dbVehicles.size.toString()
    val availableCount = dbVehicles.count { (it["status"]?.toString() ?: "AVAILABLE").uppercase() == "AVAILABLE" }.toString()
    val bookedCount = dbRentals.count { (it["status"]?.toString() ?: "").uppercase() in listOf("BOOKED", "APPROVED", "CONFIRMED") }.toString()
    val rentedCount = dbRentals.count { (it["status"]?.toString() ?: "").uppercase() in listOf("ACTIVE", "IN_PROGRESS", "UNLOCKED") }.toString()
    val maintenanceCount = dbVehicles.count { (it["status"]?.toString() ?: "").uppercase() == "MAINTENANCE" }.toString()
    val pendingCount = dbRentals.count { (it["status"]?.toString() ?: "").uppercase() in listOf("REQUESTED", "PENDING", "PENDING_OWNER_APPROVAL") }.toString()

    val completedAndActiveRentals = remember(dbRentals) {
        dbRentals.filter { (it["status"]?.toString() ?: "").uppercase() in listOf("COMPLETED", "ACTIVE", "IN_PROGRESS", "BOOKED") }
    }
    val totalRentalRevenue = remember(completedAndActiveRentals) {
        completedAndActiveRentals.sumOf { ((it["total_price"] ?: it["total_amount"] ?: 0.0) as? Number)?.toDouble() ?: 0.0 }
    }

    val pendingRequests = remember(dbRentals) {
        dbRentals.filter { (it["status"]?.toString() ?: "").uppercase() in listOf("REQUESTED", "PENDING", "PENDING_OWNER_APPROVAL") }
    }
    val upcomingHandovers = remember(dbRentals) {
        dbRentals.filter { (it["status"]?.toString() ?: "").uppercase() in listOf("BOOKED", "APPROVED", "CONFIRMED") }
    }
    val activeRentals = remember(dbRentals) {
        dbRentals.filter { (it["status"]?.toString() ?: "").uppercase() in listOf("ACTIVE", "IN_PROGRESS", "UNLOCKED") }
    }
    val expectedReturns = remember(dbRentals) {
        dbRentals.filter { (it["status"]?.toString() ?: "").uppercase() in listOf("ACTIVE", "RETURN_PENDING", "DUE_SOON") }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header Bar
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
                        IconButton(onClick = onOpenDrawer) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = "Menu",
                                tint = Color(0xFF1D4ED8),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Fameko Fleet",
                            fontWeight = FontWeight.Black,
                            fontSize = 20.sp,
                            color = Color(0xFF1D4ED8)
                        )
                    }

                    IconButton(onClick = onNavigateToNotifications) {
                        if (unreadCount > 0) {
                            BadgedBox(
                                badge = { Badge(containerColor = Color(0xFFEF4444)) }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsNone,
                                    contentDescription = "Notifications",
                                    tint = Color(0xFF0F172A)
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Default.NotificationsNone,
                                contentDescription = "Notifications",
                                tint = Color(0xFF0F172A)
                            )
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
                // Title Section
                item {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Rental Dashboard",
                            fontWeight = FontWeight.Black,
                            fontSize = 26.sp,
                            color = Color(0xFF0F172A)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Accra & Kumasi Fleet Operations • Today",
                            fontSize = 14.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                }

                // Top Primary + Add Vehicle Button
                item {
                    Button(
                        onClick = onNavigateToAddVehicle,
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
                            Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("+ Add Vehicle", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                        }
                    }
                }

                // RENTAL INCOME Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        elevation = CardDefaults.cardElevation(2.dp)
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
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFFEFF6FF),
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Payments, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    Text("RENTAL INCOME", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B), letterSpacing = 0.5.sp)
                                }

                                Surface(
                                    color = Color(0xFFEFF6FF),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Separate from driver ride earnings", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color(0xFF1D4ED8), modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                                }
                            }

                            Text(
                                text = "GH₵ ${String.format(Locale.US, "%.2f", totalRentalRevenue)}",
                                fontWeight = FontWeight.Black,
                                fontSize = 30.sp,
                                color = Color(0xFF0F172A)
                            )

                            Text(
                                text = "Net vehicle rental revenue • ${completedAndActiveRentals.size} completed & active bookings",
                                fontSize = 12.sp,
                                color = Color(0xFF64748B)
                            )

                            Surface(
                                onClick = onNavigateToEarnings,
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFEFF6FF),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("View Rental Statement", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8))
                                    Spacer(Modifier.width(6.dp))
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                // Metrics Grid (2x3 Grid)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            MetricCard(
                                title = "Total Vehicles",
                                count = totalVehiclesCount,
                                badgeText = null,
                                badgeBg = Color.Transparent,
                                badgeColor = Color.Transparent,
                                icon = Icons.Default.DirectionsCar,
                                modifier = Modifier.weight(1f)
                            )
                            MetricCard(
                                title = "Available",
                                count = availableCount,
                                badgeText = "Ready",
                                badgeBg = Color(0xFFDCFCE7),
                                badgeColor = Color(0xFF166534),
                                icon = Icons.Default.CheckCircle,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            MetricCard(
                                title = "Booked",
                                count = bookedCount,
                                badgeText = "Upcoming",
                                badgeBg = Color(0xFFFFEDD5),
                                badgeColor = Color(0xFFC2410C),
                                icon = Icons.Default.Event,
                                modifier = Modifier.weight(1f)
                            )
                            MetricCard(
                                title = "Currently Rented",
                                count = rentedCount,
                                badgeText = "On Road",
                                badgeBg = Color(0xFFEFF6FF),
                                badgeColor = Color(0xFF1D4ED8),
                                icon = Icons.Default.VpnKey,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            MetricCard(
                                title = "Under Maintenance",
                                count = maintenanceCount,
                                badgeText = "Service",
                                badgeBg = Color(0xFFFEE2E2),
                                badgeColor = Color(0xFFB91C1C),
                                icon = Icons.Default.Build,
                                modifier = Modifier.weight(1f)
                            )
                            MetricCard(
                                title = "Pending Requests",
                                count = pendingCount,
                                badgeText = "Action",
                                badgeBg = Color(0xFFFEF3C7),
                                badgeColor = Color(0xFFB45309),
                                icon = Icons.Default.MoveToInbox,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Quick Action Buttons Row
                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = onNavigateToAddVehicle,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                Icon(Icons.Default.AddCircle, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add Vehicle", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }

                        OutlinedButton(
                            onClick = onNavigateToInventory,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFF1D4ED8)),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("View Inventory", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8))
                            }
                        }
                    }
                }

                // Recent Booking Requests Section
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.Inbox, null, tint = Color(0xFFC2410C), modifier = Modifier.size(20.dp))
                                    Text("Recent Booking Requests", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                                }
                                TextButton(onClick = onNavigateToRequests) {
                                    Text("See all (${pendingRequests.size})", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8))
                                }
                            }

                            if (pendingRequests.isEmpty()) {
                                Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFF8FAFC), modifier = Modifier.fillMaxWidth()) {
                                    Box(modifier = Modifier.padding(16.dp), contentAlignment = Alignment.Center) {
                                        Text("No pending booking requests", fontSize = 13.sp, color = Color(0xFF64748B))
                                    }
                                }
                            } else {
                                pendingRequests.take(2).forEach { req ->
                                    val renterName = req["renter_name"]?.toString() ?: req["customer_name"]?.toString() ?: "Customer"
                                    val vehicleName = req["vehicle_name"]?.toString() ?: "Rental Vehicle"
                                    val dates = req["dates"]?.toString() ?: ""
                                    val expectedAmount = (req["expected_amount"] ?: req["total_price"] ?: 0.0) as? Number ?: 0.0

                                    Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFEFF6FF), modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                Text(renterName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                                Surface(color = Color(0xFFFEF3C7), shape = RoundedCornerShape(6.dp)) {
                                                    Text("REQUESTED", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFB45309), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                                }
                                            }
                                            Text("$vehicleName • $dates", fontSize = 12.sp, color = Color(0xFF64748B))
                                            Text("GH₵ ${expectedAmount.toDouble().toInt()}", fontWeight = FontWeight.Black, fontSize = 15.sp, color = Color(0xFF1D4ED8))

                                            Button(
                                                onClick = { onReviewRequest(req) },
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                                                modifier = Modifier.fillMaxWidth().height(42.dp)
                                            ) {
                                                Text("Review Request", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Upcoming Handovers Section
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
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.VpnKey, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                    Text("Upcoming Handovers", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                                }
                                Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(12.dp)) {
                                    Text("${upcomingHandovers.size} Ready", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8), modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                                }
                            }

                            if (upcomingHandovers.isEmpty()) {
                                Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFF8FAFC), modifier = Modifier.fillMaxWidth()) {
                                    Box(modifier = Modifier.padding(16.dp), contentAlignment = Alignment.Center) {
                                        Text("No upcoming handovers scheduled", fontSize = 13.sp, color = Color(0xFF64748B))
                                    }
                                }
                            } else {
                                upcomingHandovers.take(2).forEach { handover ->
                                    val vehicleName = handover["vehicle_name"]?.toString() ?: "Rental Vehicle"
                                    val pickupLoc = handover["pickup_location"]?.toString() ?: ""
                                    val renterName = handover["renter_name"]?.toString() ?: handover["customer_name"]?.toString() ?: "Customer"

                                    Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFF8FAFC), border = BorderStroke(1.dp, Color(0xFFE2E8F0)), modifier = Modifier.fillMaxWidth()) {
                                        Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Column {
                                                Text("Scheduled Handover", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                                                Spacer(Modifier.height(2.dp))
                                                Text(vehicleName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                                Spacer(Modifier.height(2.dp))
                                                Text("📍 $pickupLoc • $renterName", fontSize = 12.sp, color = Color(0xFF64748B))
                                            }
                                            Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFFEFF6FF), modifier = Modifier.size(36.dp)) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Active Rentals Section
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
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.VpnKey, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                    Text("Active Rentals", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                                }
                                TextButton(onClick = onNavigateToActiveRentals) {
                                    Text("View all (${activeRentals.size})", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8))
                                }
                            }

                            if (activeRentals.isEmpty()) {
                                Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFF8FAFC), modifier = Modifier.fillMaxWidth()) {
                                    Box(modifier = Modifier.padding(16.dp), contentAlignment = Alignment.Center) {
                                        Text("No active rentals currently on road", fontSize = 13.sp, color = Color(0xFF64748B))
                                    }
                                }
                            } else {
                                activeRentals.take(2).forEach { rental ->
                                    val vehicleName = rental["vehicle_name"]?.toString() ?: "Toyota Corolla"
                                    val renterName = rental["renter_name"]?.toString() ?: rental["customer_name"]?.toString() ?: "Kofi Owusu"
                                    val dailyRate = (rental["daily_rate"] ?: (rental["total_price"] as? Number)?.toDouble()?.div(3) ?: 450.0) as? Number ?: 450.0

                                    Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFEFF6FF), modifier = Modifier.fillMaxWidth()) {
                                        Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Column {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text(vehicleName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                                    Surface(color = Color(0xFFDBEAFE), shape = RoundedCornerShape(6.dp)) {
                                                        Text("ACTIVE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                                    }
                                                }
                                                Spacer(Modifier.height(2.dp))
                                                Text("Renter: $renterName", fontSize = 12.sp, color = Color(0xFF64748B))
                                            }
                                            Text("GH₵ ${dailyRate.toDouble().toInt()}/day", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Expected Returns Section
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
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.AutoMirrored.Filled.AssignmentReturn, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                    Text("Expected Returns", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                                }
                                Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(12.dp)) {
                                    Text("${expectedReturns.size} Scheduled", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8), modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                                }
                            }

                            if (expectedReturns.isEmpty()) {
                                Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFF8FAFC), modifier = Modifier.fillMaxWidth()) {
                                    Box(modifier = Modifier.padding(16.dp), contentAlignment = Alignment.Center) {
                                        Text("No vehicle returns scheduled for today", fontSize = 13.sp, color = Color(0xFF64748B))
                                    }
                                }
                            } else {
                                expectedReturns.take(2).forEach { ret ->
                                    val vehicleName = ret["vehicle_name"]?.toString() ?: "Honda CR-V"
                                    val returnLoc = ret["destination_location"] ?: ret["pickup_location"] ?: "Osu, Oxford St, Accra"
                                    val renterName = ret["renter_name"] ?: ret["customer_name"] ?: "Kojo Antwi"

                                    Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFF8FAFC), border = BorderStroke(1.dp, Color(0xFFE2E8F0)), modifier = Modifier.fillMaxWidth()) {
                                        Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Column {
                                                Text("Return Scheduled", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                                                Spacer(Modifier.height(2.dp))
                                                Text(vehicleName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                                Spacer(Modifier.height(2.dp))
                                                Text("📍 $returnLoc • $renterName", fontSize = 12.sp, color = Color(0xFF64748B))
                                            }

                                            Surface(
                                                onClick = {},
                                                shape = RoundedCornerShape(10.dp),
                                                color = Color(0xFFEFF6FF)
                                            ) {
                                                Text("Inspect", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8), modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Navigation Bar
            Surface(
                color = Color.White,
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Dashboard (Selected)
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = Color(0xFFEFF6FF)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.GridView, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                            Text("Dashboard", color = Color(0xFF1D4ED8), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }

                    // Inventory
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { onNavigateToInventory() }
                    ) {
                        Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF64748B), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.height(2.dp))
                        Text("Inventory", fontSize = 11.sp, color = Color(0xFF64748B))
                    }

                    // Requests
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { onNavigateToRequests() }
                    ) {
                        Icon(Icons.Default.Inbox, null, tint = Color(0xFF64748B), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.height(2.dp))
                        Text("Requests", fontSize = 11.sp, color = Color(0xFF64748B))
                    }

                    // Active
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { onNavigateToActiveRentals() }
                    ) {
                        Icon(Icons.Default.VpnKey, null, tint = Color(0xFF64748B), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.height(2.dp))
                        Text("Active", fontSize = 11.sp, color = Color(0xFF64748B))
                    }

                    // Earnings
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { onNavigateToEarnings() }
                    ) {
                        Icon(Icons.Default.Payments, null, tint = Color(0xFF64748B), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.height(2.dp))
                        Text("Earnings", fontSize = 11.sp, color = Color(0xFF64748B))
                    }
                }
            }
        }
    }
}

@Composable
fun MetricCard(
    title: String,
    count: String,
    badgeText: String?,
    badgeBg: Color,
    badgeColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, fontSize = 12.sp, color = Color(0xFF64748B), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Surface(
                    shape = CircleShape,
                    color = Color(0xFFF1F5F9),
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, null, tint = Color(0xFF475569), modifier = Modifier.size(14.dp))
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(count, fontWeight = FontWeight.Black, fontSize = 22.sp, color = Color(0xFF0F172A))
                if (badgeText != null) {
                    Surface(color = badgeBg, shape = RoundedCornerShape(6.dp)) {
                        Text(badgeText, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = badgeColor, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                }
            }
        }
    }
}
