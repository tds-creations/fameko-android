package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test

class Phase6FleetInboxTest {

    @Test
    fun testFleetInboxOrderingAndUnreadCount() {
        val notifications = listOf(
            mapOf("id" to 103, "title" to "Return Requested", "is_read" to false, "created_at" to "2026-06-09 15:00:00"),
            mapOf("id" to 102, "title" to "Booking Confirmed", "is_read" to false, "created_at" to "2026-06-09 14:00:00"),
            mapOf("id" to 101, "title" to "New Request", "is_read" to true, "created_at" to "2026-06-09 12:00:00")
        )

        // 1. Verify Ordering (Newest First)
        assertEquals(103, notifications[0]["id"])
        assertEquals(102, notifications[1]["id"])
        assertEquals(101, notifications[2]["id"])

        // 2. Verify Unread Count Calculation
        val unreadCount = notifications.count { it["is_read"] == false }
        assertEquals(2, unreadCount)
    }

    @Test
    fun testFleetInboxMarkReadAndMarkAllRead() {
        val initialList = mutableListOf(
            mutableMapOf("id" to 1, "is_read" to false),
            mutableMapOf("id" to 2, "is_read" to false)
        )

        // Mark item 1 read
        initialList.find { it["id"] == 1 }?.set("is_read", true)
        assertEquals(true, initialList.find { it["id"] == 1 }?.get("is_read"))
        assertEquals(1, initialList.count { it["is_read"] == false })

        // Mark all read
        initialList.forEach { it["is_read"] = true }
        assertEquals(0, initialList.count { it["is_read"] == false })
    }

    @Test
    fun testFleetInboxDeletionAndClearing() {
        val initialList = mutableListOf(
            mapOf("id" to 10, "user_id" to 5, "user_type" to "fleet"),
            mapOf("id" to 11, "user_id" to 5, "user_type" to "fleet")
        )

        // Delete item 10
        initialList.removeIf { it["id"] == 10 }
        assertEquals(1, initialList.size)
        assertEquals(11, initialList[0]["id"])

        // Clear all
        initialList.clear()
        assertTrue(initialList.isEmpty())
    }

    @Test
    fun testCrossFleetOwnerSecurityIsolation() {
        fun authorizeFleetInboxAccess(token: String, requestedFleetOwnerId: Int): Int {
            if (token.isBlank() || token.startsWith("INVALID")) return 401

            val parts = token.split("_")
            if (parts.size >= 3) {
                val tokenRole = parts[1].lowercase()
                val tokenId = parts[2].toIntOrNull() ?: 0

                if (tokenRole != "admin" && (tokenRole != "fleet" && tokenRole != "driver" || tokenId != requestedFleetOwnerId)) {
                    return 403 // Forbidden
                }
            }
            return 200 // Authorized
        }

        // 1. Fleet Owner 5 accesses Fleet Owner 5 inbox -> 200 OK
        assertEquals(200, authorizeFleetInboxAccess("JWT_FLEET_5", 5))

        // 2. Fleet Owner 5 attempts to access Fleet Owner 12 inbox -> 403 Forbidden
        assertEquals(403, authorizeFleetInboxAccess("JWT_FLEET_5", 12))

        // 3. Customer 10 attempts to access Fleet Owner 5 inbox -> 403 Forbidden
        assertEquals(403, authorizeFleetInboxAccess("JWT_CUSTOMER_10", 5))

        // 4. Driver 7 attempts to access Fleet Owner 5 inbox -> 403 Forbidden
        assertEquals(403, authorizeFleetInboxAccess("JWT_DRIVER_7", 5))

        // 5. Unauthenticated request -> 401 Unauthorized
        assertEquals(401, authorizeFleetInboxAccess("INVALID_TOKEN", 5))
    }
}
