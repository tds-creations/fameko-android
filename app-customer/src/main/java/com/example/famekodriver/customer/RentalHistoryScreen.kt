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
    var selectedFilter by remember { mutableStateOf("All") }

    val historyItems = remember {
        listOf(
            mapOf(
                "id" to 84920,
                "booking_code" to "FMK-84920",
                "vehicle_name" to "Toyota Corolla SE",
                "status" to "COMPLETED",
                "dates_duration" to "12 Oct – 15 Oct 2024 • 3 Days",
                "location" to "Kotoka Int. Airport, Accra",
                "total_paid" to 1950.0,
                "vehicle_image" to ""
            ),
            mapOf(
                "id" to 83104,
                "booking_code" to "FMK-83104",
                "vehicle_name" to "Hyundai Tucson 4WD",
                "status" to "COMPLETED",
                "dates_duration" to "28 Sep – 02 Oct 2024 • 4 Days",
                "location" to "East Legon Hub, Accra",
                "total_paid" to 3600.0,
                "vehicle_image" to ""
            ),
            mapOf(
                "id" to 81055,
                "booking_code" to "FMK-81055",
                "vehicle_name" to "Kia Sportage LX",
                "status" to "CANCELLED",
                "dates_duration" to "14 Sep – 16 Sep 2024 • 2 Days",
                "location" to "Adum Center, Kumasi",
                "refunded" to 1500.0,
                "vehicle_image" to ""
            ),
            mapOf(
                "id" to 79412,
                "booking_code" to "FMK-79412",
                "vehicle_name" to "Toyota Fortuner 4x4",
                "status" to "COMPLETED",
                "dates_duration" to "02 Aug – 05 Aug 2024 • 3 Days",
                "location" to "Market Circle, Takoradi",
                "total_paid" to 4200.0,
                "vehicle_image" to ""
            )
        )
    }

    val filteredList = remember(historyItems, selectedFilter) {
        historyItems.filter { item ->
            val status = item["status"]?.toString() ?: ""
            when (selectedFilter) {
                "Completed" -> status == "COMPLETED"
                "Cancelled" -> status == "CANCELLED"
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
                        val filters = listOf("All (4)", "Completed (3)", "Cancelled (1)")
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
