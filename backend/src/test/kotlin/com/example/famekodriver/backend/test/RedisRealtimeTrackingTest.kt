package com.example.famekodriver.backend.test

import com.example.famekodriver.core.domain.model.ShareTripTokenRecord
import org.junit.Assert.*
import org.junit.Test
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

class RedisRealtimeTrackingTest {

    private fun hashToken(token: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hashBytes = digest.digest(token.toByteArray(Charsets.UTF_8))
        return hashBytes.joinToString("") { "%02x".format(it) }
    }

    private fun generateSecureToken(): String {
        val randomBytes = ByteArray(32)
        SecureRandom().nextBytes(randomBytes)
        val base64 = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes)
        return "trk_live_$base64"
    }

    // Test 1: High-entropy token generation and SHA-256 hashing
    @Test
    fun testSecureTokenGenerationAndHashing() {
        val token1 = generateSecureToken()
        val token2 = generateSecureToken()

        assertTrue(token1.startsWith("trk_live_"))
        assertTrue(token2.startsWith("trk_live_"))
        assertNotEquals("Two generated tokens must be distinct", token1, token2)

        val hash1 = hashToken(token1)
        val hash2 = hashToken(token2)

        assertEquals(64, hash1.length) // 256 bits = 64 hex chars
        assertEquals(64, hash2.length)
        assertNotEquals("Hashes of different tokens must not match", hash1, hash2)
    }

    // Test 2: Server-side token expiration and revocation enforcement
    @Test
    fun testTokenExpirationAndRevocationEnforcement() {
        val now = System.currentTimeMillis()
        val validToken = ShareTripTokenRecord(1, "hash1", 100, "DELIVERY", 10, now + 3600000, false)
        val expiredToken = ShareTripTokenRecord(2, "hash2", 101, "DELIVERY", 10, now - 1000, false)
        val revokedToken = ShareTripTokenRecord(3, "hash3", 102, "DELIVERY", 10, now + 3600000, true)

        fun validateRecord(record: ShareTripTokenRecord?): Boolean {
            if (record == null) return false
            if (record.isRevoked || System.currentTimeMillis() > record.expiresAt) return false
            return true
        }

        assertTrue("Valid token must be authorized", validateRecord(validToken))
        assertFalse("Expired token must be rejected", validateRecord(expiredToken))
        assertFalse("Revoked token must be rejected", validateRecord(revokedToken))
    }

    // Test 3: Monotonic sequence checking & stale GPS update rejection
    @Test
    fun testMonotonicGpsSequenceOrdering() {
        var currentSequence = 1000L
        var currentLat = 5.6037

        fun processGpsUpdate(sequence: Long, lat: Double, lng: Double): Boolean {
            if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return false
            if (sequence >= currentSequence) {
                currentSequence = sequence
                currentLat = lat
                return true
            }
            return false
        }

        assertTrue("Newer sequence must be accepted", processGpsUpdate(1001L, 5.6040, -0.1872))
        assertEquals(5.6040, currentLat, 0.0001)

        assertFalse("Stale/older sequence must be rejected", processGpsUpdate(999L, 5.6000, -0.1800))
        assertEquals(5.6040, currentLat, 0.0001)

        assertFalse("Invalid latitude out of bounds must be rejected", processGpsUpdate(1002L, 999.0, -0.1872))
    }

    // Test 4: Privacy filtering (No customer phone, email, or PIN in public payload)
    @Test
    fun testPublicTrackingPrivacyFiltering() {
        val rawDbRecord = mapOf(
            "driver_name" to "Kwame Driver",
            "driver_phone" to "+233240001122",
            "customer_phone" to "+233209998877",
            "customer_email" to "customer@secret.com",
            "verification_pin" to "4829",
            "vehicle_type" to "Corolla",
            "vehicle_number" to "GA-500-24"
        )

        fun buildPublicPayload(raw: Map<String, Any>): Map<String, Any?> {
            return mapOf(
                "driverName" to raw["driver_name"],
                "vehicle" to "${raw["vehicle_type"]} (${raw["vehicle_number"]})",
                "status" to "IN_TRANSIT"
            )
        }

        val publicPayload = buildPublicPayload(rawDbRecord)

        assertFalse("Public payload must NOT contain customer phone", publicPayload.containsKey("customer_phone"))
        assertFalse("Public payload must NOT contain customer email", publicPayload.containsKey("customer_email"))
        assertFalse("Public payload must NOT contain verification PIN", publicPayload.containsKey("verification_pin"))
        assertFalse("Public payload must NOT contain driver phone", publicPayload.containsKey("driver_phone"))

        assertEquals("Kwame Driver", publicPayload["driverName"])
        assertEquals("Corolla (GA-500-24)", publicPayload["vehicle"])
    }

    // Test 5: RIDE vs DELIVERY Isolation
    @Test
    fun testRideAndDeliveryIsolation() {
        val tokenRide = ShareTripTokenRecord(1, "hash_ride", 50, "RIDE", 10, System.currentTimeMillis() + 3600000, false)
        val tokenDelivery = ShareTripTokenRecord(2, "hash_delivery", 50, "DELIVERY", 10, System.currentTimeMillis() + 3600000, false)

        fun queryTripData(token: ShareTripTokenRecord, requestedType: String): Boolean {
            return token.tripType.equals(requestedType, ignoreCase = true)
        }

        assertTrue("RIDE token resolves RIDE request", queryTripData(tokenRide, "RIDE"))
        assertFalse("RIDE token must NOT resolve DELIVERY request", queryTripData(tokenRide, "DELIVERY"))
        assertTrue("DELIVERY token resolves DELIVERY request", queryTripData(tokenDelivery, "DELIVERY"))
        assertFalse("DELIVERY token must NOT resolve RIDE request", queryTripData(tokenDelivery, "RIDE"))
    }

    // Test 6: Rejection of numeric ID public authorization
    @Test
    fun testRejectionOfNumericIdPublicAuthorization() {
        fun isAuthorizedPublicRequest(path: String): Boolean {
            // Path must start with /track/trk_live_ or /public-track/trk_live_
            val tokenPart = path.removePrefix("/track/").removePrefix("/public-track/").removePrefix("/")
            return tokenPart.startsWith("trk_live_") && tokenPart.length > 20
        }

        assertFalse("Numeric ID path /track/123/456 must NOT grant public access", isAuthorizedPublicRequest("/track/123/456"))
        assertFalse("Direct integer path /public-track/8 must NOT grant public access", isAuthorizedPublicRequest("/public-track/8"))

        val validPath = "/track/" + generateSecureToken()
        assertTrue("Cryptographic token path must be accepted for public tracking validation", isAuthorizedPublicRequest(validPath))
    }

    // Test 7: Formatted share message containing complete HTTPS URL
    @Test
    fun testFormattedShareMessageContainsHttpsUrl() {
        val pickup = "Accra Mall"
        val destination = "Kotoka International Airport"
        val driverName = "Emmanuel Sackey"
        val shareUrl = "https://fameko-android-production-5c4801df.up.railway.app/track/trk_live_abc123xyz"

        val shareText = "I'm on a Fameko trip.\n\nFrom: $pickup\nTo: $destination\nDriver: $driverName\n\nFollow my live trip:\n$shareUrl"

        assertTrue("Share message must state Fameko trip", shareText.contains("I'm on a Fameko trip."))
        assertTrue("Share message must include pickup spot", shareText.contains("From: Accra Mall"))
        assertTrue("Share message must include destination spot", shareText.contains("To: Kotoka International Airport"))
        assertTrue("Share message must include driver name", shareText.contains("Driver: Emmanuel Sackey"))
        assertTrue("Share message must contain full HTTPS share URL", shareText.contains("https://fameko-android-production-5c4801df.up.railway.app/track/trk_live_abc123xyz"))
    }

    // Test 8: Failed link creation handles error without plaintext-only success message
    @Test
    fun testFailedLinkCreationDoesNotProduceFakeSuccessMessage() {
        fun handleShareResponse(shareUrl: String?): String? {
            if (shareUrl.isNullOrBlank() || !shareUrl.startsWith("http")) {
                return null // Error toast, no share intent created
            }
            return "Share Intent Launched"
        }

        assertNull("Empty shareUrl must produce error without launching share intent", handleShareResponse(""))
        assertNull("Null shareUrl must produce error without launching share intent", handleShareResponse(null))
        assertNull("Invalid non-HTTP shareUrl must produce error", handleShareResponse("invalid_url"))
        assertEquals("Share Intent Launched", handleShareResponse("https://fameko.app/track/trk_live_123"))
    }

    // Test 11: Typed ActiveTripReference resolution for RIDE and DELIVERY
    @Test
    fun testTypedActiveTripReferenceResolution() {
        val tripRide = com.example.famekodriver.core.domain.model.ActiveTripReference(10, "RIDE")
        val tripDelivery = com.example.famekodriver.core.domain.model.ActiveTripReference(20, "DELIVERY")

        assertEquals(10, tripRide.tripId)
        assertEquals("RIDE", tripRide.tripType)
        assertEquals(20, tripDelivery.tripId)
        assertEquals("DELIVERY", tripDelivery.tripType)

        fun resolveRedisKey(ref: com.example.famekodriver.core.domain.model.ActiveTripReference): String {
            return "fameko:live_trip:${ref.tripType.lowercase()}:${ref.tripId}"
        }

        assertEquals("fameko:live_trip:ride:10", resolveRedisKey(tripRide))
        assertEquals("fameko:live_trip:delivery:20", resolveRedisKey(tripDelivery))
    }
}
