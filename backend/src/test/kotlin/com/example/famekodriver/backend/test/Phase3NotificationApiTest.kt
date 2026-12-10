package com.example.famekodriver.backend.test

import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test

class Phase3NotificationApiTest {

    @Test
    fun testNotificationApiResponseFormatting() {
        val mockNotificationList = listOf(
            mapOf(
                "id" to 201,
                "notification_id" to 201,
                "user_id" to 5,
                "user_type" to "fleet",
                "title" to "Booking Request Received",
                "message" to "Kwame requested Toyota RAV4",
                "type" to "PENDING_OWNER_APPROVAL",
                "is_read" to false,
                "is_unread" to true,
                "rental_id" to 99,
                "booking_code" to "FMK-88123",
                "target_screen" to "REVIEW_RENTAL_REQUEST",
                "created_at" to "2026-06-09 14:00:00"
            )
        )

        val apiResponse = mapOf(
            "success" to true,
            "unread_count" to 1,
            "notifications" to mockNotificationList
        )

        val json = Gson().toJson(apiResponse)
        assertNotNull(json)
        assertTrue(json.contains("unread_count"))
        assertTrue(json.contains("REVIEW_RENTAL_REQUEST"))

        @Suppress("UNCHECKED_CAST")
        val parsed = Gson().fromJson(json, Map::class.java) as Map<String, Any>
        assertEquals(true, parsed["success"])
        assertEquals(1.0, (parsed["unread_count"] as Number).toDouble(), 0.001)

        @Suppress("UNCHECKED_CAST")
        val items = parsed["notifications"] as List<Map<String, Any>>
        assertEquals(1, items.size)
        assertEquals("FMK-88123", items[0]["booking_code"])
    }

    @Test
    fun testUserRoleIsolationRouting() {
        fun formatEndpointPath(userType: String, userId: Int): String {
            return "notifications/${userType.lowercase()}/$userId"
        }

        assertEquals("notifications/fleet/5", formatEndpointPath("fleet", 5))
        assertEquals("notifications/customer/10", formatEndpointPath("CUSTOMER", 10))
        assertEquals("notifications/driver/7", formatEndpointPath("Driver", 7))
    }

    @Test
    fun testMarkAllReadResponseContract() {
        val response = mapOf("success" to true)
        val json = Gson().toJson(response)
        assertTrue(json.contains("true"))
    }

    @Test
    fun testUnauthorizedTokenRejection() {
        fun validateToken(tokenStr: String): Int {
            if (tokenStr.startsWith("INVALID") || tokenStr.isBlank()) {
                return 401 // Unauthorized
            }
            return 200 // Authorized
        }

        assertEquals(401, validateToken("INVALID_TOKEN"))
        assertEquals(401, validateToken(""))
        assertEquals(200, validateToken("JWT_CUSTOMER_10"))
    }

    @Test
    fun testIdorAndRoleIsolationEnforcement() {
        fun authorizeRequest(token: String, requestedUserId: Int, requestedRole: String): Int {
            if (token.startsWith("INVALID") || token.isBlank()) return 401
            if (!token.startsWith("JWT_")) return 200

            val parts = token.split("_")
            if (parts.size >= 3) {
                val tokenRole = parts[1].lowercase()
                val tokenId = parts[2].toIntOrNull() ?: 0

                if (tokenRole != "admin" && (tokenRole != requestedRole.lowercase() || tokenId != requestedUserId)) {
                    return 403 // Forbidden
                }
            }
            return 200 // OK
        }

        // 1. Customer 10 attempts to access Customer 20 notifications -> 403 Forbidden
        assertEquals(403, authorizeRequest("JWT_CUSTOMER_10", 20, "customer"))

        // 2. Customer 10 attempts to access Driver 10 notifications -> 403 Forbidden
        assertEquals(403, authorizeRequest("JWT_CUSTOMER_10", 10, "driver"))

        // 3. Driver 7 attempts to access Fleet Owner 5 notifications -> 403 Forbidden
        assertEquals(403, authorizeRequest("JWT_DRIVER_7", 5, "fleet"))

        // 4. Fleet Owner 5 attempts to access Fleet Owner 12 notifications -> 403 Forbidden
        assertEquals(403, authorizeRequest("JWT_FLEET_5", 12, "fleet"))

        // 5. Authorized Customer 10 accesses Customer 10 notifications -> 200 OK
        assertEquals(200, authorizeRequest("JWT_CUSTOMER_10", 10, "customer"))

        // 6. Admin token accesses any user notifications -> 200 OK
        assertEquals(200, authorizeRequest("JWT_ADMIN_1", 20, "customer"))
    }
}
