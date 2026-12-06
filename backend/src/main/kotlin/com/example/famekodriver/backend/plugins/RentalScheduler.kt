package com.example.famekodriver.backend.plugins

import com.example.famekodriver.backend.db.DatabaseInitializer
import com.example.famekodriver.backend.db.DatabaseRepository
import io.ktor.server.application.*
import kotlinx.coroutines.*
import java.time.LocalDateTime
import kotlin.time.Duration.Companion.minutes

fun Application.configureRentalScheduler() {
    launch(Dispatchers.IO) {
        while (isActive) {
            try {
                // Ensure only 1 cluster instance runs background rental expiry scheduler
                if (com.example.famekodriver.backend.services.RedisManager.tryDistributedLock("rental_scheduler_lock", ttlSeconds = 280)) {
                    checkAndEndExpiredRentals()
                }
            } catch (e: Exception) {
                log.error("Error in rental expiry scheduler: ${e.message}", e)
            }
            delay(5.minutes) // Check every 5 minutes
        }
    }
}

private suspend fun checkAndEndExpiredRentals() {
    val expiredRentals = DatabaseRepository.getExpiredRentals()
    
    for (rental in expiredRentals) {
        val rentalId = rental["id"] as Int
        val status = (rental["status"]?.toString() ?: "").uppercase()
        val startTime = (rental["start_time"] as? java.sql.Timestamp)?.toLocalDateTime() ?: LocalDateTime.now()
        val durationHours = (rental["duration_hours"] as? Number)?.toInt() ?: 24
        
        val expiryTime = startTime.plusHours(durationHours.toLong())
        val now = LocalDateTime.now()
        
        if (now.isAfter(expiryTime)) {
            if (status == "PENDING_OWNER_APPROVAL" || status == "APPROVED_AWAITING_PAYMENT" || status == "PENDING") {
                println("DEBUG: Rental $rentalId request expired before confirmation. Setting status EXPIRED.")
                DatabaseRepository.updateRentalStatus(rentalId, "EXPIRED")
                notifyRentalStatusUpdate(rentalId, "EXPIRED")
            } else if (status == "ACTIVE" || status == "IN_PROGRESS") {
                // Overdue active rental notification - DO NOT auto-complete unreturned vehicles
                println("DEBUG: Rental $rentalId is overdue. Sending overdue reminder.")
                notifyRentalOverdue(rentalId)
            }
        }
    }
}

suspend fun notifyRentalOverdue(rentalId: Int) {
    val participants = DatabaseRepository.getRentalParticipants(rentalId) ?: return
    val title = "Rental Return Overdue"
    val body = "The scheduled duration for ${participants.vehicleName} has ended. Please initiate return or request an extension."
    
    sendToUser("CUSTOMER_${participants.customerId}", "NOTIFICATION_RECEIVED", mapOf(
        "title" to title,
        "message" to body,
        "type" to "RENTAL_OVERDUE",
        "rentalId" to rentalId
    ))
    
    sendToUser("DRIVER_${participants.ownerId}", "NOTIFICATION_RECEIVED", mapOf(
        "title" to title,
        "message" to body,
        "type" to "RENTAL_OVERDUE",
        "rentalId" to rentalId
    ))
}

suspend fun notifyRentalEnded(rentalId: Int, isManual: Boolean) {
    val participants = DatabaseRepository.getRentalParticipants(rentalId) ?: return
    
    val title = if (isManual) "Rental Ended" else "Rental Period Over"
    val body = if (isManual) 
        "The rental for ${participants.vehicleName} has been ended. The vehicle is now available for the next booking."
    else 
        "The rental period for ${participants.vehicleName} has ended. The vehicle is now available for the next booking."
    
    // Notify Customer
    sendToUser("CUSTOMER_${participants.customerId}", "NOTIFICATION_RECEIVED", mapOf(
        "title" to title,
        "message" to body,
        "type" to "RENTAL_ENDED",
        "rentalId" to rentalId,
        "isManual" to isManual
    ))
    
    // Notify Vehicle Owner (Driver)
    sendToUser("DRIVER_${participants.ownerId}", "NOTIFICATION_RECEIVED", mapOf(
        "title" to title,
        "message" to body,
        "type" to "RENTAL_ENDED",
        "rentalId" to rentalId,
        "isManual" to isManual
    ))
    
    // Notify Admin via topic
    val adminMsg = if (isManual) "Rental #$rentalId has been ended manually." else "Rental #$rentalId has ended automatically (expired)."
    PushNotificationHelper.broadcastToTopic("admins", "$title: ${participants.vehicleName}", adminMsg)
}

suspend fun notifyRentalStatusUpdate(rentalId: Int, status: String) {
    val participants = DatabaseRepository.getRentalParticipants(rentalId) ?: return
    
    val title = "Rental Update"
    val body = when(status) {
        "ACTIVE", "BOOKED" -> "Your rental booking for ${participants.vehicleName} has been approved!"
        "REJECTED" -> "Your rental booking for ${participants.vehicleName} was not approved."
        else -> "Your rental status has been updated to $status"
    }
    
    // Notify Customer
    sendToUser("CUSTOMER_${participants.customerId}", "RENTAL_STATUS_UPDATED", mapOf(
        "rentalId" to rentalId,
        "status" to status,
        "message" to body
    ))
    
    // Notify Driver (Owner)
    sendToUser("DRIVER_${participants.ownerId}", "RENTAL_STATUS_UPDATED", mapOf(
        "rentalId" to rentalId,
        "status" to status,
        "message" to body
    ))

    if (status == "ACTIVE" || status == "BOOKED") {
        val customerToken = DatabaseRepository.getUserFcmToken(participants.customerId, "customer")
        if (customerToken != null) {
            PushNotificationHelper.sendNotification(customerToken, "Rental Approved", body)
        }
    }
}
