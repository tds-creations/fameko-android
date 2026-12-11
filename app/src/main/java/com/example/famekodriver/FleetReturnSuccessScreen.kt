package com.example.famekodriver

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun FleetReturnSuccessScreen(
    rental: Map<String, Any> = emptyMap(),
    onPlaceInMaintenance: () -> Unit = {},
    onBackToDashboard: () -> Unit = {}
) {
    val context = LocalContext.current

    val code = rental["code"]?.toString() ?: (rental["booking_code"]?.toString() ?: "")
    val renterName = rental["renter_name"]?.toString() ?: (rental["customer_name"]?.toString() ?: "Customer")
    val vehicleName = rental["vehicle_name"]?.toString() ?: "Rental Vehicle"
    val cashPaid = ((rental["expected_amount"] ?: rental["total_price"]) as? Number)?.toDouble() ?: 0.0

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item { Spacer(Modifier.height(16.dp)) }

            // 1. Top Checkmark Circle + Title
            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFDCFCE7),
                        modifier = Modifier.size(80.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF166534),
                                modifier = Modifier.size(48.dp)
                            )
                        }
                    }

                    Text(
                        text = "Return Completed",
                        fontWeight = FontWeight.Black,
                        fontSize = 26.sp,
                        color = Color(0xFF0F172A),
                        textAlign = TextAlign.Center
                    )

                    Surface(
                        color = Color(0xFFDCFCE7),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(modifier = Modifier.size(6.dp).background(Color(0xFF166534), CircleShape))
                            Text("COMPLETED", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF166534))
                        }
                    }
                }
            }

            // 2. Return Record Summary Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFEFF6FF), modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Surface(shape = CircleShape, color = Color.White, modifier = Modifier.size(38.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.DirectionsCar, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                    }
                                }
                                Column {
                                    Text("#$code", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                                    Text(vehicleName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                    Text("Renter: $renterName", fontSize = 12.sp, color = Color(0xFF64748B))
                                }
                            }
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Schedule, null, tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
                                Text("Return Confirmation Time", fontSize = 12.sp, color = Color(0xFF64748B))
                            }
                            Text("Oct 15, 2025 at 10:12 AM", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Verified, null, tint = Color(0xFF166534), modifier = Modifier.size(18.dp))
                                Text("Inspection Summary", fontSize = 12.sp, color = Color(0xFF64748B))
                            }
                            Text("Passed • No new damage", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Payments, null, tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
                                Text("Cash Payment Record", fontSize = 12.sp, color = Color(0xFF64748B))
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("GH₵ ${cashPaid.toInt()}", fontWeight = FontWeight.Black, fontSize = 16.sp, color = Color(0xFF0F172A))
                                Surface(color = Color(0xFFDCFCE7), shape = RoundedCornerShape(4.dp)) {
                                    Text("PAYMENT CONFIRMED", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF166534), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                        }
                    }
                }
            }

            // 3. Vehicle Availability Outcome Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFFEFF6FF)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Surface(shape = RoundedCornerShape(10.dp), color = Color.White, modifier = Modifier.size(36.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Storefront, null, tint = Color(0xFF166534), modifier = Modifier.size(20.dp))
                                }
                            }
                            Text("Vehicle Availability Outcome", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                        }

                        Text(
                            text = "$vehicleName is now AVAILABLE in the customer marketplace",
                            fontSize = 13.sp,
                            color = Color(0xFF334155),
                            lineHeight = 18.sp
                        )

                        OutlinedButton(
                            onClick = {
                                Toast.makeText(context, "$vehicleName placed in MAINTENANCE mode", Toast.LENGTH_SHORT).show()
                                onPlaceInMaintenance()
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFDC2626)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                Icon(Icons.Default.Build, null, tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Place Vehicle in MAINTENANCE", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFFDC2626))
                            }
                        }
                    }
                }
            }

            // 4. Bottom Action Button
            item {
                Button(
                    onClick = onBackToDashboard,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Text("Back to Dashboard", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                }
            }
        }
    }
}
