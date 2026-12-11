package com.example.famekodriver.backend.plugins

import com.example.famekodriver.backend.db.DatabaseRepository
import io.ktor.server.application.*
import kotlinx.coroutines.*
import java.time.LocalDateTime
import kotlin.time.Duration.Companion.seconds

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
            delay(300.seconds) // Check every 5 minutes
        }
    }

    // Configure asynchronous outbox processor worker
    configureNotificationOutboxProcessor()

    // Configure customer rental licence Redis TTL & cleanup scheduler
    configureCustomerLicenceCleanupScheduler()
}

fun Application.configureCustomerLicenceCleanupScheduler() {
    launch(Dispatchers.IO) {
        while (isActive) {
            try {
                if (com.example.famekodriver.backend.services.RedisManager.tryDistributedLock("licence_cleanup_lock", ttlSeconds = 55)) {
                    DatabaseRepository.processPendingLicenceCleanups()
                    DatabaseRepository.renewActiveRentalLicenceTTLs()
                }
            } catch (e: Exception) {
                log.error("Error in licence cleanup scheduler: ${e.message}", e)
            }
            delay(60.seconds)
        }
    }
}

fun Application.configureNotificationOutboxProcessor() {
    launch(Dispatchers.IO) {
        while (isActive) {
            try {
                if (com.example.famekodriver.backend.services.RedisManager.tryDistributedLock("outbox_processor_lock", ttlSeconds = 8)) {
                    processPendingNotificationOutbox()
                }
            } catch (e: Exception) {
                log.error("Error in notification outbox processor: ${e.message}", e)
            }
            delay(5.seconds)
        }
    }
}

suspend fun processPendingNotificationOutbox() {
    val pendingEvents = DatabaseRepository.claimPendingOutboxEvents(limit = 50, staleLeaseMinutes = 5)
    if (pendingEvents.isEmpty()) return

    val gson = com.google.gson.Gson()

    for (event in pendingEvents) {
        val outboxId = (event["id"] as? Number)?.toInt() ?: continue
        val recipientUserId = (event["recipient_user_id"] as? Number)?.toInt() ?: continue
        val recipientRole = (event["recipient_role"]?.toString() ?: "customer").lowercase()
        val eventType = event["event_type"]?.toString() ?: "GENERAL"
        val payloadStr = event["payload"]?.toString() ?: "{}"
        val attemptCount = (event["attempt_count"] as? Number)?.toInt() ?: 0

        val alreadyDeliveredWs = (event["already_delivered_ws"] as? Boolean) ?: false
        val alreadyDeliveredFcm = (event["already_delivered_fcm"] as? Boolean) ?: false

        var wsDelivered = alreadyDeliveredWs
        var fcmDelivered = alreadyDeliveredFcm
        var lastError: String? = null

        try {
            @Suppress("UNCHECKED_CAST")
            val payloadMap = try {
                gson.fromJson(payloadStr, Map::class.java) as Map<String, Any>
            } catch (_: Exception) {
                emptyMap()
            }

            val title = payloadMap["title"]?.toString() ?: "Fameko"
            val body = payloadMap["message"]?.toString() ?: payloadMap["text"]?.toString() ?: "New notification"

            // 1. WebSocket Delivery (only if not already delivered in a previous attempt)
            if (!alreadyDeliveredWs) {
                val userWsTarget = if (recipientRole == "fleet" || recipientRole == "driver") "DRIVER_$recipientUserId" else "CUSTOMER_$recipientUserId"
                try {
                    sendToUser(userWsTarget, eventType, payloadStr)
                    wsDelivered = true
                } catch (e: Exception) {
                    lastError = "WS Delivery failed: ${e.message}"
                }
            }

            // 2. FCM Push Delivery (only if not already delivered in a previous attempt)
            if (!alreadyDeliveredFcm) {
                try {
                    val fcmToken = DatabaseRepository.getUserFcmToken(recipientUserId, recipientRole)
                    if (!fcmToken.isNullOrBlank()) {
                        val stringDataMap = payloadMap.mapValues { it.value.toString() }
                        val pushSuccess = PushNotificationHelper.sendNotification(fcmToken, title, body, stringDataMap)
                        if (pushSuccess) {
                            fcmDelivered = true
                        } else {
                            if (lastError == null) lastError = "FCM delivery returned error"
                        }
                    } else {
                        fcmDelivered = true // No active token registered
                    }
                } catch (e: Exception) {
                    if (lastError == null) lastError = "FCM Delivery failed: ${e.message}"
                    else lastError += " | FCM failed: ${e.message}"
                }
            }

            val nextStatus = when {
                wsDelivered && fcmDelivered -> "DISPATCHED"
                attemptCount >= 5 -> "FAILED"
                else -> "PENDING"
            }

            DatabaseRepository.updateOutboxEventStatus(outboxId, nextStatus, lastError, wsDelivered, fcmDelivered)
        } catch (e: Exception) {
            val nextStatus = if (attemptCount >= 5) "FAILED" else "PENDING"
            DatabaseRepository.updateOutboxEventStatus(outboxId, nextStatus, e.message, wsDelivered = false, fcmDelivered = false)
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
                println("DEBUG: Rental $rentalId is overdue. Sending overdue reminder.")
                notifyRentalOverdue(rentalId)
            }
        }
    }
}

suspend fun notifyRentalOverdue(rentalId: Int) {
    val participants = DatabaseRepository.getRentalParticipants(rentalId) ?: return
    val rentalMap = DatabaseRepository.getRentalById(rentalId) ?: emptyMap()
    val bookingCode = rentalMap["booking_code"]?.toString() ?: "FMK-$rentalId"
    val vehicleId = (rentalMap["vehicle_id"] as? Number)?.toInt() ?: 0

    val title = "Rental Return Overdue"
    val body = "The scheduled duration for ${participants.vehicleName} ($bookingCode) has ended. Please initiate return or request an extension."

    DatabaseRepository.createPersistentNotificationWithOutbox(
        userId = participants.customerId,
        userType = "customer",
        title = title,
        message = body,
        type = "RENTAL_OVERDUE",
        rentalId = rentalId,
        bookingCode = bookingCode,
        vehicleId = vehicleId,
        targetScreen = "CUSTOMER_ACTIVE_RENTAL"
    )

    DatabaseRepository.createPersistentNotificationWithOutbox(
        userId = participants.ownerId,
        userType = "fleet",
        title = title,
        message = body,
        type = "RENTAL_OVERDUE",
        rentalId = rentalId,
        bookingCode = bookingCode,
        vehicleId = vehicleId,
        targetScreen = "FLEET_ACTIVE_RENTAL"
    )

    sendToUser("CUSTOMER_${participants.customerId}", "NOTIFICATION_RECEIVED", mapOf("title" to title, "message" to body, "type" to "RENTAL_OVERDUE", "rentalId" to rentalId))
    sendToUser("DRIVER_${participants.ownerId}", "NOTIFICATION_RECEIVED", mapOf("title" to title, "message" to body, "type" to "RENTAL_OVERDUE", "rentalId" to rentalId))
}

suspend fun notifyRentalEnded(rentalId: Int, isManual: Boolean) {
    val participants = DatabaseRepository.getRentalParticipants(rentalId) ?: return
    val rentalMap = DatabaseRepository.getRentalById(rentalId) ?: emptyMap()
    val bookingCode = rentalMap["booking_code"]?.toString() ?: "FMK-$rentalId"
    val vehicleId = (rentalMap["vehicle_id"] as? Number)?.toInt() ?: 0

    val title = if (isManual) "Rental Ended" else "Rental Period Over"
    val body = if (isManual) 
        "The rental for ${participants.vehicleName} ($bookingCode) has been completed and ended. Earnings settled."
    else 
        "The rental period for ${participants.vehicleName} ($bookingCode) has ended."

    DatabaseRepository.createPersistentNotificationWithOutbox(
        userId = participants.customerId,
        userType = "customer",
        title = title,
        message = body,
        type = "RENTAL_ENDED",
        rentalId = rentalId,
        bookingCode = bookingCode,
        vehicleId = vehicleId,
        targetScreen = "CUSTOMER_RENTAL_DETAILS"
    )

    DatabaseRepository.createPersistentNotificationWithOutbox(
        userId = participants.ownerId,
        userType = "fleet",
        title = title,
        message = body,
        type = "RENTAL_ENDED",
        rentalId = rentalId,
        bookingCode = bookingCode,
        vehicleId = vehicleId,
        targetScreen = "FLEET_RENTAL_DETAILS"
    )

    sendToUser("CUSTOMER_${participants.customerId}", "NOTIFICATION_RECEIVED", mapOf("title" to title, "message" to body, "type" to "RENTAL_ENDED", "rentalId" to rentalId))
    sendToUser("DRIVER_${participants.ownerId}", "NOTIFICATION_RECEIVED", mapOf("title" to title, "message" to body, "type" to "RENTAL_ENDED", "rentalId" to rentalId))

    val adminMsg = if (isManual) "Rental #$rentalId ($bookingCode) ended manually." else "Rental #$rentalId ($bookingCode) ended automatically."
    PushNotificationHelper.broadcastToTopic("admins", "$title: ${participants.vehicleName}", adminMsg)
}

suspend fun notifyRentalStatusUpdate(rentalId: Int, status: String) {
    val participants = DatabaseRepository.getRentalParticipants(rentalId) ?: return
    val rentalMap = DatabaseRepository.getRentalById(rentalId) ?: emptyMap()
    val bookingCode = rentalMap["booking_code"]?.toString() ?: "FMK-$rentalId"
    val vehicleId = (rentalMap["vehicle_id"] as? Number)?.toInt() ?: 0

    val (custTitle, custBody, custTarget) = when (status) {
        "PENDING_OWNER_APPROVAL" -> Triple("Rental Submitted", "Your request for ${participants.vehicleName} was submitted. Awaiting owner approval.", "CUSTOMER_RENTAL_DETAILS")
        "APPROVED_AWAITING_PAYMENT" -> Triple("Rental Approved!", "Your booking for ${participants.vehicleName} is approved! Please proceed with cash payment.", "CUSTOMER_RENTAL_DETAILS")
        "REJECTED" -> Triple("Rental Request Update", "Your request for ${participants.vehicleName} was declined by owner.", "CUSTOMER_RENTAL_DETAILS")
        "BOOKED" -> Triple("Payment Confirmed", "Payment for ${participants.vehicleName} confirmed. Show booking code $bookingCode at pickup.", "CUSTOMER_RENTAL_DETAILS")
        "ACTIVE" -> Triple("Rental Active", "Handover completed for ${participants.vehicleName}. Enjoy your trip!", "CUSTOMER_ACTIVE_RENTAL")
        "RETURN_PENDING" -> Triple("Return Initiated", "Return request submitted for ${participants.vehicleName}. Pending owner inspection.", "CUSTOMER_RENTAL_DETAILS")
        "COMPLETED" -> Triple("Rental Completed", "Vehicle return confirmed for ${participants.vehicleName}. Thank you!", "CUSTOMER_RENTAL_DETAILS")
        "CANCELLED" -> Triple("Rental Cancelled", "Booking $bookingCode has been cancelled.", "CUSTOMER_RENTAL_DETAILS")
        "EXPIRED" -> Triple("Request Expired", "Rental request $bookingCode expired.", "CUSTOMER_RENTAL_DETAILS")
        else -> Triple("Rental Update", "Status for ${participants.vehicleName} updated to $status", "CUSTOMER_RENTAL_DETAILS")
    }

    val (ownerTitle, ownerBody, ownerTarget) = when (status) {
        "PENDING_OWNER_APPROVAL" -> Triple("New Booking Request", "New rental request for ${participants.vehicleName} ($bookingCode). Tap to review.", "REVIEW_RENTAL_REQUEST")
        "APPROVED_AWAITING_PAYMENT" -> Triple("Booking Approved", "Booking $bookingCode approved. Awaiting cash payment.", "FLEET_RENTAL_DETAILS")
        "REJECTED" -> Triple("Request Declined", "Rental request $bookingCode was declined.", "FLEET_RENTAL_DETAILS")
        "BOOKED" -> Triple("Payment Recorded", "Cash payment recorded for $bookingCode. Prepare vehicle for handover.", "FLEET_ACTIVE_RENTAL")
        "ACTIVE" -> Triple("Rental Activated", "Vehicle ${participants.vehicleName} handed over. Trip active.", "FLEET_ACTIVE_RENTAL")
        "RETURN_PENDING" -> Triple("Return Inspection Needed", "Renter initiated return for ${participants.vehicleName}. Perform inspection.", "FLEET_RETURN_INSPECTION")
        "COMPLETED" -> Triple("Return Completed", "Vehicle ${participants.vehicleName} return confirmed. Earnings settled.", "FLEET_RENTAL_DETAILS")
        "CANCELLED" -> Triple("Booking Cancelled", "Booking $bookingCode was cancelled.", "FLEET_RENTAL_DETAILS")
        "EXPIRED" -> Triple("Request Expired", "Booking $bookingCode expired before confirmation.", "FLEET_RENTAL_DETAILS")
        else -> Triple("Rental Status Update", "Booking $bookingCode updated to $status", "FLEET_RENTAL_DETAILS")
    }

    DatabaseRepository.createPersistentNotificationWithOutbox(
        userId = participants.customerId,
        userType = "customer",
        title = custTitle,
        message = custBody,
        type = "RENTAL_STATUS_UPDATED",
        rentalId = rentalId,
        bookingCode = bookingCode,
        vehicleId = vehicleId,
        targetScreen = custTarget
    )

    DatabaseRepository.createPersistentNotificationWithOutbox(
        userId = participants.ownerId,
        userType = "fleet",
        title = ownerTitle,
        message = ownerBody,
        type = "RENTAL_STATUS_UPDATED",
        rentalId = rentalId,
        bookingCode = bookingCode,
        vehicleId = vehicleId,
        targetScreen = ownerTarget
    )

    sendToUser("CUSTOMER_${participants.customerId}", "RENTAL_STATUS_UPDATED", mapOf("rentalId" to rentalId, "status" to status, "message" to custBody))
    sendToUser("DRIVER_${participants.ownerId}", "RENTAL_STATUS_UPDATED", mapOf("rentalId" to rentalId, "status" to status, "message" to ownerBody))
}
