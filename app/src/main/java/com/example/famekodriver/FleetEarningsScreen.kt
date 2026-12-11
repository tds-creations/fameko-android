package com.example.famekodriver

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.famekodriver.core.data.SessionManager
import com.example.famekodriver.core.data.repository.RentalRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FleetEarningsScreen(
    onOpenDrawer: () -> Unit = {},
    onBack: () -> Unit = {},
    onNavigateToDashboard: () -> Unit = {},
    onNavigateToInventory: () -> Unit = {},
    onNavigateToRequests: () -> Unit = {},
    onNavigateToActiveRentals: () -> Unit = {},
    onNavigateToNotifications: () -> Unit = {},
    unreadCount: Int = 0
) {
    val context = LocalContext.current
    val repository = remember { RentalRepository() }
    val sessionManager = remember { SessionManager(context) }

    var selectedMonth by remember { mutableStateOf("Oct 2024") }
    var selectedFilter by remember { mutableStateOf("All") }
    var dbTransactions by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var isLoaded by remember { mutableStateOf(false) }
    var rentalOwnerCommPercent by remember { mutableDoubleStateOf(7.5) }
    var showDatePicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val driverId = sessionManager.getDriverId()
        if (!driverId.isNullOrBlank()) {
            repository.getDriverRentals(driverId).onSuccess { list ->
                dbTransactions = list
                isLoaded = true
            }.onFailure {
                isLoaded = true
            }
        } else {
            dbTransactions = emptyList()
            isLoaded = true
        }

        repository.getPricingConfig().onSuccess { config ->
            if (config.rentalOwnerCommissionPercent > 0) {
                rentalOwnerCommPercent = config.rentalOwnerCommissionPercent
            }
        }
    }

    val confirmedCollections = remember(dbTransactions) {
        dbTransactions.filter { 
            (it["status"]?.toString() ?: "").uppercase() in listOf("COMPLETED", "ACTIVE", "IN_PROGRESS", "BOOKED", "APPROVED") 
        }.sumOf { ((it["total_price"] ?: it["total_amount"] ?: 0.0) as? Number)?.toDouble() ?: 0.0 }
    }

    val pendingCash = remember(dbTransactions) {
        dbTransactions.filter { 
            (it["status"]?.toString() ?: "").uppercase() in listOf("PENDING", "REQUESTED", "PENDING_OWNER_APPROVAL") 
        }.sumOf { ((it["total_price"] ?: it["total_amount"] ?: 0.0) as? Number)?.toDouble() ?: 0.0 }
    }

    val grossRentalAmounts = remember(dbTransactions) {
        dbTransactions.sumOf { ((it["total_price"] ?: it["total_amount"] ?: 0.0) as? Number)?.toDouble() ?: 0.0 }
    }

    val platformFees = remember(dbTransactions, rentalOwnerCommPercent) {
        if (dbTransactions.isNotEmpty()) {
            dbTransactions.sumOf { item ->
                val gross = ((item["total_price"] ?: item["total_amount"] ?: 0.0) as? Number)?.toDouble() ?: 0.0
                val fee = (item["fee"] ?: item["owner_commission_amount"] ?: (gross * (rentalOwnerCommPercent / 100.0))) as? Number
                fee?.toDouble() ?: (gross * (rentalOwnerCommPercent / 100.0))
            }
        } else 0.0
    }

    val netOwnerEarnings = remember(dbTransactions, platformFees, rentalOwnerCommPercent) {
        if (dbTransactions.isNotEmpty()) {
            dbTransactions.sumOf { item ->
                val gross = ((item["total_price"] ?: item["total_amount"] ?: 0.0) as? Number)?.toDouble() ?: 0.0
                val fee = (item["fee"] ?: item["owner_commission_amount"] ?: (gross * (rentalOwnerCommPercent / 100.0))) as? Number
                val feeVal = fee?.toDouble() ?: (gross * (rentalOwnerCommPercent / 100.0))
                val net = (item["net"] ?: item["owner_earnings"] ?: (gross - feeVal)) as? Number
                net?.toDouble() ?: (gross - feeVal)
            }
        } else 0.0
    }

    val ownerCommLabel = remember(rentalOwnerCommPercent) {
        val formatted = if (rentalOwnerCommPercent % 1.0 == 0.0) {
            "${rentalOwnerCommPercent.toInt()}%"
        } else {
            "${String.format(java.util.Locale.US, "%.1f", rentalOwnerCommPercent)}%"
        }
        "$formatted Fameko Fleet service fee"
    }

    val netOwnerLabel = remember(rentalOwnerCommPercent) {
        val netPercent = 100.0 - rentalOwnerCommPercent
        val formatted = if (netPercent % 1.0 == 0.0) {
            "${netPercent.toInt()}%"
        } else {
            "${String.format(java.util.Locale.US, "%.1f", netPercent)}%"
        }
        "$formatted net payout to fleet owner"
    }

    val filteredList = remember(dbTransactions, selectedFilter) {
        dbTransactions.filter { item ->
            val status = (item["status"]?.toString() ?: "").uppercase()
            when (selectedFilter) {
                "CASH RECEIVED" -> status in listOf("CASH RECEIVED", "COMPLETED", "APPROVED", "BOOKED")
                "PENDING" -> status in listOf("PENDING", "REQUESTED", "ACTIVE")
                else -> true
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    showDatePicker = false
                    datePickerState.selectedDateMillis?.let { millis ->
                        val sdf = java.text.SimpleDateFormat("MMM yyyy", java.util.Locale.US)
                        selectedMonth = sdf.format(java.util.Date(millis))
                    }
                }) {
                    Text("Select Month", fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel", color = Color(0xFF64748B))
                }
            }
        ) {
            DatePicker(
                state = datePickerState,
                colors = DatePickerDefaults.colors(
                    selectedDayContainerColor = Color(0xFF1D4ED8),
                    selectedDayContentColor = Color.White,
                    todayDateBorderColor = Color(0xFF1D4ED8),
                    todayContentColor = Color(0xFF1D4ED8)
                )
            )
        }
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
                            text = "Rental Earnings",
                            fontWeight = FontWeight.Black,
                            fontSize = 26.sp,
                            color = Color(0xFF0F172A)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Track collected cash, platform commissions, and pending handover balances.",
                            fontSize = 13.sp,
                            color = Color(0xFF64748B),
                            lineHeight = 17.sp
                        )
                    }
                }

                // Date Selector & Export Bar
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { showDatePicker = true },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.Event, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                                Text(selectedMonth, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                Icon(Icons.Default.ArrowDropDown, null, tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
                            }
                        }

                        Button(
                            onClick = { Toast.makeText(context, "Exporting earnings report PDF...", Toast.LENGTH_SHORT).show() },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.Download, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Text("Export", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                            }
                        }
                    }
                }

                // Card 1: Confirmed Cash Collections
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        elevation = CardDefaults.cardElevation(2.dp)
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Surface(shape = CircleShape, color = Color(0xFFEFF6FF), modifier = Modifier.size(36.dp)) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                        }
                                    }
                                    Column {
                                        Text("Confirmed Cash Collections", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                        Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(6.dp)) {
                                            Text("• Verified & Collected", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                    }
                                }
                                Icon(Icons.Default.Payments, null, tint = Color(0xFF64748B), modifier = Modifier.size(20.dp))
                            }

                            Text("GH₵ ${confirmedCollections.toInt()}", fontWeight = FontWeight.Black, fontSize = 28.sp, color = Color(0xFF0F172A))
                            Text("Cash payments collected and confirmed at handover", fontSize = 11.sp, color = Color(0xFF64748B))
                        }
                    }
                }

                // Card 2: Expected / Pending Cash at Handover
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF7ED)),
                        border = BorderStroke(1.dp, Color(0xFFFFEDD5))
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Surface(shape = CircleShape, color = Color(0xFFFFEDD5), modifier = Modifier.size(36.dp)) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Schedule, null, tint = Color(0xFFC2410C), modifier = Modifier.size(20.dp))
                                        }
                                    }
                                    Column {
                                        Text("Expected / Pending Cash at Handover", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF9A3412))
                                        Surface(color = Color(0xFFFFEDD5), shape = RoundedCornerShape(6.dp)) {
                                            Text("• Not yet collected", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFC2410C), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                    }
                                }
                                Icon(Icons.Default.HourglassBottom, null, tint = Color(0xFFC2410C), modifier = Modifier.size(20.dp))
                            }

                            Text("GH₵ ${pendingCash.toInt()}", fontWeight = FontWeight.Black, fontSize = 28.sp, color = Color(0xFF9A3412))
                            Text("Due from active rentals upon vehicle return or handover", fontSize = 11.sp, color = Color(0xFF9A3412))
                        }
                    }
                }

                // Cards 3, 4, 5: Breakdown Cards
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Gross Rental Amounts
                        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
                            Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text("Gross Rental Amounts", fontSize = 12.sp, color = Color(0xFF64748B))
                                    Spacer(Modifier.height(4.dp))
                                    Text("GH₵ ${grossRentalAmounts.toInt()}", fontWeight = FontWeight.Black, fontSize = 20.sp, color = Color(0xFF0F172A))
                                    Text("Total booking value before fees", fontSize = 11.sp, color = Color(0xFF64748B))
                                }
                                Icon(Icons.Default.AccountBalanceWallet, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(22.dp))
                            }
                        }

                        // Platform Fees / Commission
                        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
                            Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text("Platform Fees / Commission", fontSize = 12.sp, color = Color(0xFF64748B))
                                    Spacer(Modifier.height(4.dp))
                                    Text("GH₵ ${platformFees.toInt()}", fontWeight = FontWeight.Black, fontSize = 20.sp, color = Color(0xFF0F172A))
                                    Text(ownerCommLabel, fontSize = 11.sp, color = Color(0xFF64748B))
                                }
                                Icon(Icons.Default.Percent, null, tint = Color(0xFF64748B), modifier = Modifier.size(22.dp))
                            }
                        }

                        // Net Owner Earnings
                        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
                            Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text("Net Owner Earnings", fontSize = 12.sp, color = Color(0xFF64748B))
                                    Spacer(Modifier.height(4.dp))
                                    Text("GH₵ ${netOwnerEarnings.toInt()}", fontWeight = FontWeight.Black, fontSize = 20.sp, color = Color(0xFF1D4ED8))
                                    Text(netOwnerLabel, fontSize = 11.sp, color = Color(0xFF64748B))
                                }
                                Icon(Icons.AutoMirrored.Filled.TrendingUp, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }

                // Rental Transaction History Section
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Rental Transaction History", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                        Text("Detailed breakdown of completed and pending cash handovers", fontSize = 12.sp, color = Color(0xFF64748B))

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            val filters = listOf("All (${dbTransactions.size})", "CASH RECEIVED", "PENDING")
                            items(filters) { filterLabel ->
                                val baseFilter = filterLabel.substringBefore(" (")
                                val isSelected = (selectedFilter == "All" && baseFilter == "All") || selectedFilter == baseFilter

                                Surface(
                                    onClick = { selectedFilter = baseFilter },
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (isSelected) Color(0xFF1D4ED8) else Color.White,
                                    border = if (isSelected) null else BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                    shadowElevation = if (isSelected) 2.dp else 0.dp
                                ) {
                                    Text(
                                        text = filterLabel,
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White else Color(0xFF334155)
                                    )
                                }
                            }
                        }
                    }
                }

                // Empty State or List
                if (isLoaded && filteredList.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(shape = CircleShape, color = Color(0xFFEFF6FF), modifier = Modifier.size(52.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Payments, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(24.dp))
                                    }
                                }

                                Text("No rental transactions recorded yet", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                                Text("Completed cash handovers and rental payout records will appear here.", fontSize = 12.sp, color = Color(0xFF64748B), textAlign = TextAlign.Center, lineHeight = 16.sp)
                            }
                        }
                    }
                } else {
                    items(filteredList) { item ->
                        val code = item["code"]?.toString() ?: item["booking_code"]?.toString() ?: ""
                        val vehicle = item["vehicle"]?.toString() ?: item["vehicle_name"]?.toString() ?: ""
                        val date = item["date"]?.toString() ?: item["created_at"]?.toString() ?: "14 Oct 2024"
                        val gross = (item["gross"] ?: item["total_price"]) as? Number ?: 4500.0
                        val fee = (item["fee"] ?: item["owner_commission_amount"] ?: (gross.toDouble() * (rentalOwnerCommPercent / 100.0))) as? Number ?: (gross.toDouble() * (rentalOwnerCommPercent / 100.0))
                        val net = (item["net"] ?: item["owner_earnings"] ?: (gross.toDouble() - fee.toDouble())) as? Number ?: (gross.toDouble() - fee.toDouble())
                        val status = (item["status"]?.toString() ?: "CASH RECEIVED").uppercase()

                        val isPending = status in listOf("PENDING", "REQUESTED", "ACTIVE")

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text("#$code", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                                        Text(vehicle, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                        Text(date, fontSize = 11.sp, color = Color(0xFF64748B))
                                    }

                                    Surface(color = if (isPending) Color(0xFFFFEDD5) else Color(0xFFEFF6FF), shape = RoundedCornerShape(8.dp)) {
                                        Text(
                                            text = if (isPending) "• PENDING" else "• CASH RECEIVED",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isPending) Color(0xFFC2410C) else Color(0xFF1D4ED8),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFEFF6FF), modifier = Modifier.fillMaxWidth()) {
                                    Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column {
                                            Text("Gross GH₵", fontSize = 10.sp, color = Color(0xFF64748B))
                                            Text("${gross.toDouble().toInt()}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                        }

                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("Fee", fontSize = 10.sp, color = Color(0xFF64748B))
                                            Text("${fee.toDouble().toInt()}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF64748B))
                                        }

                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("Net GH₵", fontSize = 10.sp, color = Color(0xFF64748B))
                                            Text("${net.toDouble().toInt()}", fontWeight = FontWeight.Black, fontSize = 14.sp, color = if (isPending) Color(0xFFC2410C) else Color(0xFF1D4ED8))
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
                    // Dashboard
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { onNavigateToDashboard() }
                    ) {
                        Icon(Icons.Default.GridView, null, tint = Color(0xFF64748B), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.height(2.dp))
                        Text("Dashboard", fontSize = 11.sp, color = Color(0xFF64748B))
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

                    // Earnings (Selected)
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = Color(0xFFEFF6FF)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Payments, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                            Text("Earnings", color = Color(0xFF1D4ED8), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}
