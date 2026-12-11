package com.example.famekodriver

import android.widget.Toast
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FleetUIStatesScreen(
    onOpenDrawer: () -> Unit = {},
    onBack: () -> Unit = {},
    onAddVehicle: () -> Unit = {},
    onNavigateToNotifications: () -> Unit = {},
    unreadCount: Int = 0
) {
    val context = LocalContext.current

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
                            text = "Fleet UI States",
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
                // System States Showcase Header
                item {
                    Surface(shape = RoundedCornerShape(16.dp), color = Color(0xFFEFF6FF), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(color = Color(0xFFDBEAFE), shape = RoundedCornerShape(6.dp)) {
                                Text("System States Reference", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                            Text("Empty, Error & Confirmation States", fontWeight = FontWeight.Black, fontSize = 17.sp, color = Color(0xFF0F172A))
                            Text("Standardized feedback patterns for the Fameko Fleet Owner App, ensuring clarity across empty queues, operational blockers, and critical confirmations.", fontSize = 11.sp, color = Color(0xFF64748B), lineHeight = 15.sp)
                        }
                    }
                }

                // Section 1. Empty States
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("1. Empty States", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                            Text("4 States", fontSize = 11.sp, color = Color(0xFF64748B))
                        }

                        // 01 Inventory Empty
                        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
                            Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(shape = CircleShape, color = Color(0xFFEFF6FF), modifier = Modifier.size(48.dp)) {
                                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(24.dp)) }
                                }
                                Text("01 • INVENTORY", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                                Text("No vehicles listed", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                Text("Add your first vehicle to start receiving verified rental bookings in Accra and Kumasi.", fontSize = 12.sp, color = Color(0xFF64748B), textAlign = TextAlign.Center)
                                Button(onClick = onAddVehicle, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)), modifier = Modifier.fillMaxWidth().height(46.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                        Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Add Vehicle", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    }
                                }
                            }
                        }

                        // 02 Requests Empty
                        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
                            Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(shape = CircleShape, color = Color(0xFFEFF6FF), modifier = Modifier.size(48.dp)) {
                                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Inbox, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(24.dp)) }
                                }
                                Text("02 • REQUESTS", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                                Text("No pending booking requests", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                Text("You're all caught up. New customer trip requests will appear here for your approval.", fontSize = 12.sp, color = Color(0xFF64748B), textAlign = TextAlign.Center)
                            }
                        }
                    }
                }

                // Section 2. Warnings, Blockers & Error States
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("2. Warnings, Blockers & Error States", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                            Text("5 States", fontSize = 11.sp, color = Color(0xFF64748B))
                        }

                        // Warning 05 Availability
                        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
                            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(color = Color(0xFFFFEDD5), shape = RoundedCornerShape(6.dp)) {
                                    Text("Warning 05 • AVAILABILITY", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFC2410C), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                }
                                Text("Vehicle unavailable for requested dates", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF9A3412))
                                Text("Toyota Corolla (GR-4821-22) is already booked for Oct 14 – Oct 17. Suggest alternative dates or decline.", fontSize = 12.sp, color = Color(0xFF9A3412), lineHeight = 16.sp)
                                Surface(onClick = {}, shape = RoundedCornerShape(10.dp), color = Color(0xFFEFF6FF), modifier = Modifier.fillMaxWidth().height(42.dp)) {
                                    Box(contentAlignment = Alignment.Center) { Text("View Calendar", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8)) }
                                }
                            }
                        }

                        // Error 06 Handover Code
                        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
                            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(color = Color(0xFFFEE2E2), shape = RoundedCornerShape(6.dp)) {
                                    Text("Error 06 • HANDOVER", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB91C1C), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                }
                                Text("Invalid handover code", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF991B1B))
                                Text("The 6-digit pickup code entered does not match this booking. Ask the renter to verify their trip pass.", fontSize = 12.sp, color = Color(0xFF991B1B), lineHeight = 16.sp)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Surface(color = Color(0xFFFEE2E2), shape = RoundedCornerShape(6.dp)) { Text("Code: 482-810", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF991B1B), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) }
                                    TextButton(onClick = {}) { Text("Try Again", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFFB91C1C)) }
                                }
                            }
                        }
                    }
                }

                // Section 3. Confirmation Dialogs
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("3. Confirmation Dialogs", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                            Text("4 Actions", fontSize = 11.sp, color = Color(0xFF64748B))
                        }

                        // Approval Dialog Card
                        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
                            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Approve booking request?", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                Text("Confirming will reserve Hyundai Tucson (GW-2041-23) for Kwame Mensah from Oct 18 – Oct 21 (GH₵ 2,400).", fontSize = 12.sp, color = Color(0xFF64748B), lineHeight = 16.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Surface(onClick = {}, shape = RoundedCornerShape(10.dp), color = Color(0xFFF1F5F9), modifier = Modifier.weight(0.5f).height(42.dp)) { Box(contentAlignment = Alignment.Center) { Text("Cancel", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF475569)) } }
                                    Button(onClick = {}, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)), modifier = Modifier.weight(1f).height(42.dp)) { Text("Approve Booking", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
