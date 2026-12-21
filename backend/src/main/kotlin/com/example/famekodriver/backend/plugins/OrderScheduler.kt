package com.example.famekodriver.backend.plugins

import com.example.famekodriver.backend.db.DatabaseRepository
import io.ktor.server.application.*
import kotlinx.coroutines.*
import kotlin.time.Duration.Companion.minutes

fun Application.configureOrderScheduler() {
    launch(Dispatchers.IO) {
        while (isActive) {
            try {
                // Ensure only 1 cluster instance runs background order scheduler across replicas
                if (com.example.famekodriver.backend.services.RedisManager.tryDistributedLock("order_scheduler_lock", ttlSeconds = 55)) {
                    try {
                        checkAndTimeoutOrders()
                    } catch (e: Exception) {
                        log.error("OrderScheduler: Error checking order timeouts: ${e.message}", e)
                    }

                    try {
                        autoCompleteReachedTrips()
                    } catch (e: Exception) {
                        log.error("OrderScheduler: Error auto-completing reached trips: ${e.message}", e)
                    }
                }
            } catch (e: Exception) {
                log.error("OrderScheduler: Error in order scheduler loop: ${e.message}", e)
            }
            delay(1.minutes) // Check every minute
        }
    }
}

internal suspend fun autoCompleteReachedTrips() {
    val reached = try {
        DatabaseRepository.getReachedDeliveries()
    } catch (e: Exception) {
        println("ERROR [OrderScheduler]: Failed to fetch reached deliveries: ${e.message}")
        throw e
    }

    for (trip in reached) {
        try {
            val deliveryId = trip["deliveryId"] as Int
            val orderId = trip["orderId"] as Int
            val driverId = trip["driverId"] as Int
            val customerId = trip["customerId"] as Int

            println("DEBUG [OrderScheduler]: Auto-completing Trip $deliveryId for Order $orderId (Destination Reached)")

            DatabaseRepository.updateDeliveryStatus(deliveryId, "DELIVERED")

            // Notify Driver
            sendToUser("DRIVER_$driverId", "ORDER_STATUS_UPDATE", mapOf(
                "orderId" to orderId,
                "status" to "DELIVERED",
                "message" to "Trip completed automatically (Destination Reached)"
            ))

            // Notify Customer
            sendToUser("CUSTOMER_$customerId", "ORDER_STATUS_UPDATE", mapOf(
                "orderId" to orderId,
                "status" to "DELIVERED",
                "message" to "Your trip has been completed."
            ))
        } catch (e: Exception) {
            println("ERROR [OrderScheduler]: Failed processing delivery auto-completion for trip $trip: ${e.message}")
        }
    }
}

internal suspend fun checkAndTimeoutOrders() {
    val timedOutOrders = try {
        DatabaseRepository.getTimedOutOrders()
    } catch (e: Exception) {
        println("ERROR [OrderScheduler]: Failed to fetch timed out orders: ${e.message}")
        throw e
    }

    for ((orderId, customerId) in timedOutOrders) {
        try {
            println("DEBUG [OrderScheduler]: Order $orderId has timed out. Cancelling automatically.")

            DatabaseRepository.cancelOrder(orderId)

            sendToUser("CUSTOMER_$customerId", "NOTIFICATION_RECEIVED", mapOf(
                "id" to (System.currentTimeMillis() % Int.MAX_VALUE).toInt(),
                "title" to "Ride Request Timed Out",
                "message" to "We couldn't find a driver for your request. Please try again.",
                "type" to "ORDER_TIMEOUT",
                "orderId" to orderId
            ))

            sendToUser("CUSTOMER_$customerId", "ORDER_STATUS_UPDATE", mapOf(
                "orderId" to orderId,
                "status" to "CANCELLED",
                "reason" to "TIMEOUT"
            ))
        } catch (e: Exception) {
            println("ERROR [OrderScheduler]: Failed processing timeout for order $orderId: ${e.message}")
        }
    }
}
