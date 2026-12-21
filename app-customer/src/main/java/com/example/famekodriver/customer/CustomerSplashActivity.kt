package com.example.famekodriver.customer

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.lifecycle.lifecycleScope
import coil.compose.AsyncImage
import com.example.famekodriver.core.data.SessionManager
import com.example.famekodriver.core.utils.ImageLinks
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@SuppressLint("CustomSplashScreen")
class CustomerSplashActivity : ComponentActivity() {
    private lateinit var sessionManager: SessionManager
    private var hasProceeded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sessionManager = SessionManager(this)

        setContent {
            CustomerSplashScreen(
                onImageLoaded = {
                    lifecycleScope.launch {
                        delay(2000)
                        proceed()
                    }
                },
                onImageError = {
                    proceed()
                }
            )
        }
    }

    private fun proceed() {
        if (hasProceeded) return
        hasProceeded = true
        if (sessionManager.isLoggedIn()) {
            navigateToCustomerMap()
        } else {
            val loginIntent = Intent(this, CustomerLoginActivity::class.java).apply {
                intent.extras?.let { putExtras(it) }
            }
            startActivity(loginIntent)
            finish()
        }
    }

    private fun navigateToCustomerMap() {
        val mapIntent = Intent().setClassName(this, "com.example.famekodriver.customer.CustomerMapActivity").apply {
            intent.extras?.let { putExtras(it) }
        }
        startActivity(mapIntent)
        finish()
    }
}

@Composable
fun CustomerSplashScreen(
    onImageLoaded: () -> Unit,
    onImageError: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
    ) {
        AsyncImage(
            model = ImageLinks.CUSTOMER_SPLASH_SCREEN,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            onSuccess = { onImageLoaded() },
            onError = { onImageError() }
        )
    }
}
