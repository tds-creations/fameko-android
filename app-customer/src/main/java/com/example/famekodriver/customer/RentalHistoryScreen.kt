package com.example.famekodriver.customer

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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RentalHistoryScreen(
    onBack: () -> Unit = {},
    onViewReceipt: (Map<String, Any>) -> Unit = {},
    onViewDetails: (Map<String, Any>) -> Unit = {},
    onNavigateToNotifications: () -> Unit = {},
    unreadCount: Int = 0
) {
    val context = LocalContext.current
    val repository = remember { com.example.famekodriver.core.data.repository.RentalRepository() }
    val sessionManager = remember { com.example.famekodriver.core.data.SessionManager(context) }
    var selectedFilter by remember { mutableStateOf("All") }
    var dbRentals by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val customerId = sessionManager.getCustomerId()
        if (!customerId.isNullOrBlank()) {
            repository.getCustomerRentals(customerId).onSuccess { list ->
                dbRentals = list.filter { (it["status"]?.toString() ?: "").uppercase() in listOf("COMPLETED", "CANCELLED", "REJECTED", "EXPIRED", "RETURNED") }
                isLoading = false
            }.onFailure {
                dbRentals = emptyList()
                isLoading = false
            }
        } else {
            dbRentals = emptyList()
            isLoading = false
        }
    }

    val completedCount = remember(dbRentals) { dbRentals.count { (it["status"]?.toString() ?: "").uppercase() in listOf("COMPLETED", "RETURNED") } }
    val cancelledCount = remember(dbRentals) { dbRentals.count { (it["status"]?.toString() ?: "").uppercase() in listOf("CANCELLED", "REJECTED", "EXPIRED") } }

    val filteredList = remember(dbRentals, selectedFilter) {
        dbRentals.filter { item ->
            val status = (item["status"]?.toString() ?: "").uppercase()
            when (selectedFilter) {
                "Completed" -> status in listOf("COMPLETED", "RETURNED")
                "Cancelled" -> status in listOf("CANCELLED", "REJECTED", "EXPIRED")
                else -> true
            }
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.DirectionsCar,
                            contentDescription = "Logo",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Rental History",
                            fontWeight = FontWeight.Black,
                            fontSize = 20.sp,
                            color = Color.White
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
                                    tint = Color.White
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Default.NotificationsNone,
                                contentDescription = "Notifications",
                                tint = Color.White
                            )
                        }
                    }
                }
            }

            // Main Content
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header Subtitle Text
                item {
                    Text(
                        text = "Review your past trips, download receipts, or rebook your favorite vehicles across Ghana.",
                        fontSize = 13.sp,
                        color = Color(0xFF475569),
                        lineHeight = 18.sp
                    )
                }

                // Filter Chips Row
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val filters = listOf("All (${dbRentals.size})", "Completed ($completedCount)", "Cancelled ($cancelledCount)")
                        items(filters) { filterLabel ->
                            val isSelected = (selectedFilter == "All" && filterLabel.startsWith("All")) ||
                                    (selectedFilter == "Completed" && filterLabel.startsWith("Completed")) ||
                                    (selectedFilter == "Cancelled" && filterLabel.startsWith("Cancelled"))

                            val baseFilter = when {
                                filterLabel.startsWith("Completed") -> "Completed"
                                filterLabel.startsWith("Cancelled") -> "Cancelled"
                                else -> "All"
                            }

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

                // History Items List
                items(filteredList) { item ->
                    val code = item["booking_code"]?.toString() ?: ""
                    val name = item["vehicle_name"]?.toString() ?: ""
                    val status = item["status"]?.toString() ?: "COMPLETED"
                    val dates = item["dates_duration"]?.toString() ?: ""
                    val location = item["location"]?.toString() ?: ""
                    val totalPaid = item["total_paid"] as? Double
                    val refunded = item["refunded"] as? Double
                    val imageUrl = item["vehicle_image"]?.toString() ?: ""

                    val isCompleted = status == "COMPLETED"

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        elevation = CardDefaults.cardElevation(2.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFFF1F5F9))
                            ) {
                                if (imageUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = imageUrl,
                                        contentDescription = name,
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
                                Text("#$code", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))

                                Surface(
                                    color = if (isCompleted) Color(0xFFDCFCE7) else Color(0xFFFEE2E2),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = status,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isCompleted) Color(0xFF166534) else Color(0xFFB91C1C),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Text(name, fontWeight = FontWeight.Black, fontSize = 18.sp, color = Color(0xFF0F172A))

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.Event, null, tint = Color(0xFF64748B), modifier = Modifier.size(15.dp))
                                    Text(dates, fontSize = 12.sp, color = Color(0xFF475569))
                                }

                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.LocationOn, null, tint = Color(0xFF64748B), modifier = Modifier.size(15.dp))
                                    Text(location, fontSize = 12.sp, color = Color(0xFF475569))
                                }
                            }

                            HorizontalDivider(color = Color(0xFFF1F5F9))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(if (isCompleted) "Total Paid" else "Refunded", fontSize = 11.sp, color = Color(0xFF64748B))
                                    Text(
                                        text = "GH₵ ${String.format("%.2f", totalPaid ?: refunded ?: 0.0)}",
                                        fontWeight = FontWeight.Black,
                                        fontSize = 17.sp,
                                        color = Color(0xFF0F172A)
                                    )
                                }

                                if (isCompleted) {
                                    Surface(
                                        onClick = { onViewReceipt(item) },
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFFEFF6FF)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.Default.ReceiptLong, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                                            Text("View Receipt", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8))
                                        }
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { onViewDetails(item) },
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, Color(0xFF1D4ED8)),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(Icons.Default.Info, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(16.dp))
                                            Text("View Details", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8))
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
