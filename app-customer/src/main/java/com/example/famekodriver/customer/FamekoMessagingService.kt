package com.example.famekodriver.customer

import android.content.Intent
import com.example.famekodriver.core.data.SessionManager
import com.example.famekodriver.core.data.repository.DriverRepository
import com.example.famekodriver.core.domain.model.NotificationNavigationContract
import com.example.famekodriver.core.utils.NotificationHelper
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class FamekoMessagingService : FirebaseMessagingService() {
    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        val intent = Intent(applicationContext, CustomerSplashActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }

        val dataMap = remoteMessage.data
        val contract = NotificationNavigationContract.fromMap(dataMap)

        val title = dataMap["title"] ?: remoteMessage.notification?.title ?: "Fameko"
        val message = dataMap["message"] ?: dataMap["body"] ?: remoteMessage.notification?.body ?: ""
        val type = dataMap["type"] ?: dataMap["event_type"] ?: "GENERAL"

        if (title.isNotEmpty() || message.isNotEmpty()) {
            NotificationHelper.showNotification(
                context = applicationContext,
                title = title,
                message = message,
                intent = intent,
                type = type,
                notificationId = contract.notificationId ?: 0,
                contract = contract
            )
        }
    }

    override fun onNewToken(token: String) {
        val sessionManager = SessionManager(applicationContext)
        val userId = sessionManager.getCustomerId()
        if (userId != null) {
            CoroutineScope(Dispatchers.IO).launch {
                DriverRepository.getInstance().updateFcmToken(userId, token, "customer")
            }
        }
    }
}
