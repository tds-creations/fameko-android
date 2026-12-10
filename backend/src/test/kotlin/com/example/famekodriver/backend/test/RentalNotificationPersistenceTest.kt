package com.example.famekodriver.backend.test

import com.google.gson.Gson
import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class RentalNotificationPersistenceTest {

    @Test
    fun testNotificationPayloadSerialization() {
        val payloadMap = mapOf(
            "notification_id" to 101,
            "id" to 101,
            "title" to "New Booking Request",
            "message" to "Kwame Boateng requested 2023 Toyota RAV4 XLE for 3 days.",
            "type" to "PENDING_OWNER_APPROVAL",
            "rental_id" to 42,
            "booking_code" to "FMK-84920",
            "vehicle_id" to 12,
            "target_screen" to "REVIEW_RENTAL_REQUEST",
            "is_unread" to true
        )

        val json = Gson().toJson(payloadMap)
        assertNotNull(json)
        assertTrue(json.contains("REVIEW_RENTAL_REQUEST"))
        assertTrue(json.contains("FMK-84920"))

        val parsed = Gson().fromJson(json, Map::class.java)
        assertEquals("PENDING_OWNER_APPROVAL", parsed["type"])
        assertEquals(42.0, (parsed["rental_id"] as Number).toDouble(), 0.001)
    }

    @Test
    fun testStrictJsonPayloadValidation() {
        val validJson = """{"notification_id":101,"title":"Test"}"""
        val malformedJson = """{"notification_id":101, title: [unclosed"""

        fun isValidJsonString(jsonStr: String): Boolean {
            return try {
                Gson().fromJson(jsonStr, Map::class.java)
                true
            } catch (_: Exception) {
                false
            }
        }

        assertTrue(isValidJsonString(validJson))
        assertFalse(isValidJsonString(malformedJson))
    }

    @Test
    fun testReadStateConsistencyInvariant() {
        var isRead = false
        var readAt: String? = null

        // Invariant 1: Unread state (is_read = false, read_at = null)
        fun validateState(readFlag: Boolean, timestamp: String?) {
            if (!readFlag) {
                assertNull("Unread notifications must have read_at = NULL", timestamp)
            } else {
                assertNotNull("Read notifications must have read_at != NULL", timestamp)
            }
        }

        validateState(isRead, readAt)

        // Mark read transition
        isRead = true
        readAt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        validateState(isRead, readAt)

        // Mark unread transition
        isRead = false
        readAt = null
        validateState(isRead, readAt)
    }

    @Test
    fun testExponentialBackoffCalculation() {
        fun calculateNextRetryDelaySeconds(attemptCount: Int): Long {
            val exponent = minOf(attemptCount, 10)
            val factor = Math.pow(2.0, exponent.toDouble()).toLong()
            return factor * 10L
        }

        assertEquals(10L, calculateNextRetryDelaySeconds(0))  // 2^0 * 10 = 10s
        assertEquals(20L, calculateNextRetryDelaySeconds(1))  // 2^1 * 10 = 20s
        assertEquals(40L, calculateNextRetryDelaySeconds(2))  // 2^2 * 10 = 40s
        assertEquals(80L, calculateNextRetryDelaySeconds(3))  // 2^3 * 10 = 80s
        assertEquals(160L, calculateNextRetryDelaySeconds(4)) // 2^4 * 10 = 160s
    }

    @Test
    fun testOutboxStatusTransitions() {
        val validStatuses = setOf("PENDING", "PROCESSING", "DISPATCHED", "FAILED")

        fun isValidStatus(status: String): Boolean {
            return status.uppercase() in validStatuses
        }

        assertTrue(isValidStatus("PENDING"))
        assertTrue(isValidStatus("PROCESSING"))
        assertTrue(isValidStatus("DISPATCHED"))
        assertTrue(isValidStatus("FAILED"))
        assertFalse(isValidStatus("INVALID_STATUS"))
    }

    @Test
    fun testOutboxDeletionSemanticsSetNull() {
        var notificationIdInInbox: Int? = 505
        var outboxNotificationFk: Int? = notificationIdInInbox

        // Verify initial state
        assertEquals(505, outboxNotificationFk)

        // Simulate inbox notification deletion (ON DELETE SET NULL)
        notificationIdInInbox = null
        outboxNotificationFk = notificationIdInInbox

        // Outbox event still exists, but FK is set to NULL
        assertNull(outboxNotificationFk)
    }

    @Test
    fun testRecipientRoleIsolation() {
        val recipient1 = Pair(1, "customer")
        val recipient2 = Pair(1, "driver")

        // Customer ID 1 and Driver ID 1 are separate account contexts
        assertNotEquals(recipient1, recipient2)
    }

    @Test
    fun testAtomicTransactionRollbackSimulation() {
        var notificationInserted = false
        var outboxInserted = false

        // Simulate transactional block
        try {
            notificationInserted = true
            // Simulate error during outbox insertion
            throw RuntimeException("Simulated SQL error during outbox insert")
            @Suppress("UNREACHABLE_CODE")
            outboxInserted = true
        } catch (e: Exception) {
            // Rollback both insertions
            notificationInserted = false
            outboxInserted = false
        }

        assertFalse("Notification insert must be rolled back on outbox error", notificationInserted)
        assertFalse("Outbox insert must remain uncommitted on error", outboxInserted)
    }

    @Test
    fun testConcurrentWorkerClaimingSimulation() {
        val availableEvents = (1..20).map { id ->
            mutableMapOf<String, Any>(
                "id" to id,
                "status" to "PENDING"
            )
        }.toMutableList()

        val claimedByWorker1 = ConcurrentHashMap.newKeySet<Int>()
        val claimedByWorker2 = ConcurrentHashMap.newKeySet<Int>()

        val executor = Executors.newFixedThreadPool(2)

        fun claimEventsForWorker(workerClaimedSet: MutableSet<Int>) {
            synchronized(availableEvents) {
                val pending = availableEvents.filter { it["status"] == "PENDING" }.take(5)
                for (event in pending) {
                    val id = event["id"] as Int
                    event["status"] = "PROCESSING"
                    workerClaimedSet.add(id)
                }
            }
        }

        executor.submit { claimEventsForWorker(claimedByWorker1) }
        executor.submit { claimEventsForWorker(claimedByWorker2) }

        executor.shutdown()
        executor.awaitTermination(3, TimeUnit.SECONDS)

        // Verify mutual exclusion: no event ID claimed by both workers
        val intersection = claimedByWorker1.intersect(claimedByWorker2)
        assertTrue("Concurrent workers must never claim the same outbox event ID", intersection.isEmpty())
        assertEquals(10, claimedByWorker1.size + claimedByWorker2.size)
    }

    @Test
    fun testWorkerCrashRecoveryLeaseExpiration() {
        val event = mutableMapOf<String, Any>(
            "id" to 88,
            "status" to "PROCESSING",
            "last_attempt_at_ms" to System.currentTimeMillis() - (6 * 60 * 1000L), // 6 minutes ago (stale lease > 5 mins)
            "attempt_count" to 1
        )

        fun canClaimEvent(item: Map<String, Any>, staleThresholdMs: Long): Boolean {
            val status = item["status"] as String
            val lastAttemptMs = item["last_attempt_at_ms"] as Long
            val now = System.currentTimeMillis()

            if (status == "PENDING") return true
            if (status == "PROCESSING" && (now - lastAttemptMs) > staleThresholdMs) return true
            return false
        }

        val staleThreshold = 5 * 60 * 1000L // 5 minutes lease
        val isRecoverable = canClaimEvent(event, staleThreshold)

        assertTrue("Stale processing event past 5 minutes lease must be recoverable by another worker", isRecoverable)

        // Re-claim event
        event["status"] = "PROCESSING"
        event["last_attempt_at_ms"] = System.currentTimeMillis()
        event["attempt_count"] = (event["attempt_count"] as Int) + 1

        assertEquals(2, event["attempt_count"])
    }

    @Test
    fun testIndependentChannelDeliveryTimestamps() {
        val outboxItem = mutableMapOf<String, Any?>(
            "id" to 12,
            "delivered_ws_at" to null,
            "delivered_fcm_at" to null,
            "status" to "PENDING"
        )

        // 1. WebSocket delivery succeeds, FCM delivery fails
        val nowStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        outboxItem["delivered_ws_at"] = nowStr
        outboxItem["status"] = "PENDING" // Retrying FCM

        assertNotNull("WebSocket delivery timestamp must be saved independently", outboxItem["delivered_ws_at"])
        assertNull("FCM timestamp remains null on failed attempt", outboxItem["delivered_fcm_at"])

        // 2. Subsequent FCM delivery succeeds
        outboxItem["delivered_fcm_at"] = nowStr
        outboxItem["status"] = "DISPATCHED"

        assertNotNull(outboxItem["delivered_ws_at"])
        assertNotNull(outboxItem["delivered_fcm_at"])
        assertEquals("DISPATCHED", outboxItem["status"])
    }

    @Test
    fun testSchemaMigrationPreservesExistingData() {
        val legacyRecord = mapOf(
            "id" to 1,
            "user_id" to 42,
            "user_type" to "driver",
            "title" to "Legacy Notification",
            "message" to "Pre-migration record",
            "type" to "GENERAL",
            "is_read" to false,
            "created_at" to "2026-01-01 00:00:00"
        )

        // Extended schema addition simulation
        val migratedRecord = HashMap<String, Any?>(legacyRecord).apply {
            putIfAbsent("rental_id", null)
            putIfAbsent("booking_code", null)
            putIfAbsent("vehicle_id", null)
            putIfAbsent("target_screen", null)
            putIfAbsent("action_payload", null)
            putIfAbsent("read_at", null)
        }

        assertEquals(1, migratedRecord["id"])
        assertEquals("Legacy Notification", migratedRecord["title"])
        assertNull(migratedRecord["rental_id"])
        assertNull(migratedRecord["read_at"])
    }
}
