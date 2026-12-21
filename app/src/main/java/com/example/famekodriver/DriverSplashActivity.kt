package com.example.famekodriver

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
class DriverSplashActivity : ComponentActivity() {
    private lateinit var sessionManager: SessionManager
    private var hasProceeded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sessionManager = SessionManager(this)

        setContent {
            DriverSplashScreen(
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
            val mainIntent = Intent(this, MainActivity::class.java).apply {
                intent.extras?.let { putExtras(it) }
            }
            startActivity(mainIntent)
            finish()
        } else {
            val loginIntent = Intent(this, DriverLoginActivity::class.java).apply {
                intent.extras?.let { putExtras(it) }
            }
            startActivity(loginIntent)
            finish()
        }
    }
}

@Composable
fun DriverSplashScreen(
    onImageLoaded: () -> Unit,
    onImageError: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
    ) {
        AsyncImage(
            model = ImageLinks.DRIVER_SPLASH_SCREEN,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            onSuccess = { onImageLoaded() },
            onError = { onImageError() }
        )
    }
}
