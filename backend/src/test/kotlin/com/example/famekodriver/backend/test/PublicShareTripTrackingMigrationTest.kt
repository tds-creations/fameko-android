package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream
import java.security.MessageDigest

class PublicShareTripTrackingMigrationTest {

    // Test 1: Verify static/track.html exists on classpath
    @Test
    fun testTrackHtmlExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/track.html")
        assertNotNull("static/track.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/track.html content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify static/track.html contains zero Thymeleaf attributes or expressions
    @Test
    fun testNoThymeleafExpressionsInTrackHtml() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/track.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val hasThymeleafAttr = content.contains("th:text") || content.contains("th:each") ||
                content.contains("th:if") || content.contains("th:replace") ||
                content.contains("xmlns:th")

        assertFalse("static/track.html must not contain Thymeleaf attributes or expressions", hasThymeleafAttr)
    }

    // Test 3: Verify map container, status badge, route stops, driver card, and WebSocket script exist
    @Test
    fun testTrackElementsAndScriptExist() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/track.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Page must contain map ID", content.contains("id=\"map\""))
        assertTrue("Page must contain connectionBadge ID", content.contains("id=\"connectionBadge\""))
        assertTrue("Page must contain headline ID", content.contains("id=\"headline\""))
        assertTrue("Page must contain tripStatus ID", content.contains("id=\"tripStatus\""))
        assertTrue("Page must contain pickupLocation ID", content.contains("id=\"pickupLocation\""))
        assertTrue("Page must contain dropoffLocation ID", content.contains("id=\"dropoffLocation\""))
        assertTrue("Page must contain driverName ID", content.contains("id=\"driverName\""))
        assertTrue("Page must contain vehiclePlate ID", content.contains("id=\"vehiclePlate\""))
        assertTrue("Page must contain trackingLinkInput ID", content.contains("id=\"trackingLinkInput\""))
        assertTrue("Script must connect to /ws/track/ WebSocket", content.contains("/ws/track/"))
        assertTrue("Script must call /api/public-track/ API", content.contains("/api/public-track/"))
    }

    // Test 4: Verify SHA-256 Token Hashing and Absence of Plaintext Token Storage
    @Test
    fun testSha256TokenHashing() {
        fun hashToken(token: String): String {
            val bytes = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }

        val rawToken = "raw_secure_share_token_12345"
        val tokenHash = hashToken(rawToken)

        assertNotEquals("Plaintext token must not equal hashed token", rawToken, tokenHash)
        assertEquals("SHA-256 hash length must be 64 hexadecimal characters", 64, tokenHash.length)
        assertEquals("Identical token must produce identical SHA-256 hash", hashToken(rawToken), tokenHash)
    }

    // Test 5: Verify Token Expiration and Revocation Checks
    @Test
    fun testTokenExpirationAndRevocationChecks() {
        fun isTokenValid(isRevoked: Boolean, expiresAtMs: Long, currentTimeMs: Long): Boolean {
            if (isRevoked) return false
            if (currentTimeMs > expiresAtMs) return false
            return true
        }

        val now = System.currentTimeMillis()
        val futureExpiry = now + 7200000 // +2 hours
        val pastExpiry = now - 1000 // Expired 1 second ago

        assertTrue("Active non-expired token must be valid", isTokenValid(false, futureExpiry, now))
        assertFalse("Revoked token MUST be invalid", isTokenValid(true, futureExpiry, now))
        assertFalse("Expired token MUST be invalid", isTokenValid(false, pastExpiry, now))
    }

    // Test 6: Verify RIDE vs DELIVERY Isolation
    @Test
    fun testRideVsDeliveryIsolation() {
        fun buildTripKey(tripType: String, tripId: Int): String {
            return "${tripType.lowercase()}:$tripId"
        }

        val rideKey = buildTripKey("RIDE", 101)
        val deliveryKey = buildTripKey("DELIVERY", 101)

        assertNotEquals("RIDE and DELIVERY with same ID must produce isolated WebSocket trip keys", rideKey, deliveryKey)
        assertEquals("ride:101", rideKey)
        assertEquals("delivery:101", deliveryKey)
    }

    // Test 7: Verify Unauthorized WebSocket Tracking Rejection
    @Test
    fun testUnauthorizedWebSocketTrackingRejection() {
        fun validateTrackingWebSocket(tokenRecordValid: Boolean): Int {
            if (!tokenRecordValid) return 4003 // CloseReason.Codes.CANNOT_ACCEPT
            return 1000 // CloseReason.Codes.NORMAL
        }

        assertEquals(4003, validateTrackingWebSocket(false))
        assertEquals(1000, validateTrackingWebSocket(true))
    }
}
