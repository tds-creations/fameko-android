package com.example.famekodriver.customer

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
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
import androidx.core.net.toUri

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RentalSupportScreen(
    rental: Map<String, Any> = emptyMap(),
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current

    val code = rental["booking_code"]?.toString() ?: "FMK-84920"
    val vehicleName = rental["vehicle_name"]?.toString() ?: "2023 Toyota RAV4 XLE"

    var selectedTopic by remember { mutableStateOf("Handover Issue") }
    var issueDetails by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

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
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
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
                        text = "Rental Support",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = Color.White
                    )

                    IconButton(onClick = {
                        val intent = Intent(Intent.ACTION_DIAL, "tel:0241234567".toUri())
                        context.startActivity(intent)
                    }) {
                        Icon(
                            imageVector = Icons.Default.HeadsetMic,
                            contentDescription = "Support Hotline",
                            tint = Color.White
                        )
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
                // 1. Booking Reference Summary Card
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
                                Text("Booking Reference", fontSize = 12.sp, color = Color(0xFF64748B))
                                Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(8.dp)) {
                                    Text("Active Rental", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                }
                            }

                            Text("#$code", fontWeight = FontWeight.Black, fontSize = 18.sp, color = Color(0xFF1D4ED8))

                            Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFEFF6FF), modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Surface(shape = RoundedCornerShape(8.dp), color = Color.White, modifier = Modifier.size(36.dp)) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    Column {
                                        Text(vehicleName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                                        Text("Accra • Automatic • Petrol", fontSize = 11.sp, color = Color(0xFF64748B))
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Topic Chips Selection
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("What do you need help with?", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val topics = listOf("Handover Issue", "Vehicle Condition", "Return Dispute", "Owner Unreachable", "Other")
                            topics.forEach { topic ->
                                val isSelected = selectedTopic == topic
                                Surface(
                                    onClick = { selectedTopic = topic },
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (isSelected) Color(0xFF1D4ED8) else Color.White,
                                    border = if (isSelected) null else BorderStroke(1.dp, Color(0xFFCBD5E1))
                                ) {
                                    Text(
                                        text = topic,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White else Color(0xFF334155)
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Issue Details Input Box
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Issue Details", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))

                        OutlinedTextField(
                            value = issueDetails,
                            onValueChange = { issueDetails = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp),
                            placeholder = { Text("Describe your issue...", fontSize = 13.sp, color = Color(0xFF94A3B8)) },
                            shape = RoundedCornerShape(14.dp)
                        )

                        Text("Our Ghana support team typically responds within 15 minutes.", fontSize = 12.sp, color = Color(0xFF64748B))
                    }
                }

                // 4. Contact Support Button
                item {
                    Button(
                        onClick = {
                            if (issueDetails.isBlank()) {
                                Toast.makeText(context, "Please enter issue details", Toast.LENGTH_SHORT).show()
                            } else {
                                isSubmitting = true
                                Toast.makeText(context, "Support ticket created! We will contact you shortly.", Toast.LENGTH_LONG).show()
                                isSubmitting = false
                                onBack()
                            }
                        },
                        enabled = !isSubmitting,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            Icon(Icons.AutoMirrored.Filled.Send, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Contact Support", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                        }
                    }
                }

                // 5. 24/7 Emergency Support Card
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFFFEE2E2),
                        border = BorderStroke(1.dp, Color(0xFFFECACA))
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                                Surface(shape = CircleShape, color = Color(0xFFB91C1C).copy(alpha = 0.15f), modifier = Modifier.size(42.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.PhoneInTalk, null, tint = Color(0xFFB91C1C), modifier = Modifier.size(20.dp))
                                    }
                                }

                                Column {
                                    Text("24/7 Emergency Support", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF991B1B))
                                    Spacer(Modifier.height(2.dp))
                                    Text("Immediate roadside or safety assistance", fontSize = 11.sp, color = Color(0xFFB91C1C))
                                }
                            }

                            Button(
                                onClick = {
                                    val intent = Intent(Intent.ACTION_DIAL, "tel:0800100911".toUri())
                                    context.startActivity(intent)
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C1C)),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.Call, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    Text("Call Now", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
