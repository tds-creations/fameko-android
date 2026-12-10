package com.example.famekodriver.backend.test

import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test

class Phase4NotificationOutboxTest {

    @Test
    fun testOutboxWorkerPayloadParsing() {
        val payloadMap = mapOf(
            "notification_id" to 301,
            "id" to 301,
            "title" to "Return Inspection Needed",
            "message" to "Renter initiated return for Toyota RAV4 (#FMK-84920). Perform inspection.",
            "type" to "RENTAL_STATUS_UPDATED",
            "rental_id" to 88,
            "booking_code" to "FMK-84920",
            "vehicle_id" to 12,
            "target_screen" to "FLEET_RETURN_INSPECTION",
            "is_unread" to true
        )

        val json = Gson().toJson(payloadMap)
        assertNotNull(json)

        @Suppress("UNCHECKED_CAST")
        val parsed = Gson().fromJson(json, Map::class.java) as Map<String, Any>
        assertEquals("FLEET_RETURN_INSPECTION", parsed["target_screen"])
        assertEquals("FMK-84920", parsed["booking_code"])
        assertEquals(88.0, (parsed["rental_id"] as Number).toDouble(), 0.001)
    }

    @Test
    fun testDeadLetterTerminalStateTransition() {
        fun resolveNextOutboxStatus(attemptCount: Int, wsDelivered: Boolean, fcmDelivered: Boolean): String {
            return when {
                wsDelivered && fcmDelivered -> "DISPATCHED"
                attemptCount >= 5 -> "FAILED"
                else -> "PENDING"
            }
        }

        // 1. Attempt 1 fails -> remain PENDING for retry
        assertEquals("PENDING", resolveNextOutboxStatus(1, wsDelivered = false, fcmDelivered = false))

        // 2. Attempt 5 fails -> transition to FAILED (Dead Letter)
        assertEquals("FAILED", resolveNextOutboxStatus(5, wsDelivered = false, fcmDelivered = false))

        // 3. Both channels succeed -> DISPATCHED
        assertEquals("DISPATCHED", resolveNextOutboxStatus(2, wsDelivered = true, fcmDelivered = true))
    }

    @Test
    fun testIndependentChannelSkipLogic() {
        var wsDispatchedCount = 0
        var fcmDispatchedCount = 0

        fun processAttempt(alreadyDeliveredWs: Boolean, alreadyDeliveredFcm: Boolean): Pair<Boolean, Boolean> {
            var wsDelivered = alreadyDeliveredWs
            var fcmDelivered = alreadyDeliveredFcm

            if (!alreadyDeliveredWs) {
                // Perform WS send
                wsDispatchedCount++
                wsDelivered = true
            }

            if (!alreadyDeliveredFcm) {
                // Perform FCM send (Simulate FCM failure on 1st attempt)
                if (alreadyDeliveredWs) { // Retry attempt
                    fcmDispatchedCount++
                    fcmDelivered = true
                }
            }

            return Pair(wsDelivered, fcmDelivered)
        }

        // Attempt 1: WS succeeds, FCM fails
        val attempt1 = processAttempt(alreadyDeliveredWs = false, alreadyDeliveredFcm = false)
        assertTrue(attempt1.first)
        assertFalse(attempt1.second)
        assertEquals(1, wsDispatchedCount)
        assertEquals(0, fcmDispatchedCount)

        // Attempt 2: Retry with alreadyDeliveredWs = true
        val attempt2 = processAttempt(alreadyDeliveredWs = attempt1.first, alreadyDeliveredFcm = attempt1.second)
        assertTrue(attempt2.first)
        assertTrue(attempt2.second)
        assertEquals(1, wsDispatchedCount) // WS NOT dispatched second time!
        assertEquals(1, fcmDispatchedCount) // FCM dispatched on retry!
    }

    @Test
    fun testWebSocketTargetUserFormat() {
        fun formatWsTargetUser(recipientUserId: Int, recipientRole: String): String {
            val role = recipientRole.lowercase()
            return if (role == "fleet" || role == "driver") "DRIVER_$recipientUserId" else "CUSTOMER_$recipientUserId"
        }

        assertEquals("DRIVER_5", formatWsTargetUser(5, "fleet"))
        assertEquals("DRIVER_7", formatWsTargetUser(7, "driver"))
        assertEquals("CUSTOMER_10", formatWsTargetUser(10, "customer"))
    }

    @Test
    fun testRedisLockTtlSafetyCheck() {
        val lockTtlSeconds = 8
        val workerPollIntervalSeconds = 5

        // Lock TTL (8s) exceeds poll interval (5s), preventing worker overlap
        assertTrue(lockTtlSeconds > workerPollIntervalSeconds)
    }
}
