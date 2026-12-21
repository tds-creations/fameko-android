package com.example.famekodriver.customer

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.famekodriver.core.data.SessionManager

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        val sessionManager = SessionManager(this)
        if (sessionManager.isLoggedIn()) {
            startActivity(Intent(this, CustomerMapActivity::class.java))
            finish()
            return
        }

        setContent {
            CustomerHomeScreen(
                onDriverPortalClick = {
                    Toast.makeText(this, "Please use the Fameko Driver app", Toast.LENGTH_SHORT).show()
                },
                onCustomerPortalClick = {
                    try {
                        val intent = Intent(this, CustomerLoginActivity::class.java)
                        startActivity(intent)
                    } catch (e: Exception) {
                        Toast.makeText(this, "Error starting login: ${e.message}", Toast.LENGTH_LONG).show()
                        Log.e("Fameko", "Failed to start CustomerLoginActivity", e)
                    }
                }
            )
        }
    }
}

@Composable
fun CustomerHomeScreen(
    onDriverPortalClick: () -> Unit,
    onCustomerPortalClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF7F7F7))
            .verticalScroll(rememberScrollState())
    ) {
        // Hero Section
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF004E89))
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Welcome to Fameko",
                color = Color.White,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Fast, reliable, and affordable transport and delivery services",
                color = Color.White,
                fontSize = 16.sp,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onDriverPortalClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black
                    )
                ) {
                    Text(text = "Driver Portal")
                }
                Spacer(modifier = Modifier.width(12.dp))
                OutlinedButton(
                    onClick = onCustomerPortalClick,
                    border = BorderStroke(2.dp, Color.White),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Color.White
                    )
                ) {
                    Text(text = "Customer Portal")
                }
            }
        }

        // Features List
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            FeatureCard(
                iconRes = android.R.drawable.ic_menu_send,
                title = "Fast Transport & Delivery",
                description = "Get your packages and passengers transported quickly and safely."
            )
            Spacer(modifier = Modifier.height(16.dp))
            FeatureCard(
                iconRes = android.R.drawable.ic_menu_mylocation,
                title = "Real-Time Tracking",
                description = "Track your delivery in real-time with GPS technology."
            )
            Spacer(modifier = Modifier.height(16.dp))
            FeatureCard(
                iconRes = android.R.drawable.ic_menu_save,
                title = "Affordable Rates",
                description = "Competitive pricing with transparent billing."
            )
        }
    }
}

@Composable
fun FeatureCard(
    iconRes: Int,
    title: String,
    description: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = iconRes),
                contentDescription = title,
                modifier = Modifier.size(60.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1A1C1E)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = description,
                fontSize = 14.sp,
                color = Color(0xFF44474E),
                textAlign = TextAlign.Center
            )
        }
    }
}