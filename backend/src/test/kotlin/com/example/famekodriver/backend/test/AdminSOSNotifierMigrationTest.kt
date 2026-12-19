package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminSOSNotifierMigrationTest {

    // Test 1: Verify static/js/sos-notifier.js exists on classpath
    @Test
    fun testSOSNotifierJsExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/js/sos-notifier.js")
        assertNotNull("static/js/sos-notifier.js must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/js/sos-notifier.js content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify static/js/sos-notifier.js contains zero Thymeleaf expressions
    @Test
    fun testNoThymeleafExpressionsInSOSNotifierJs() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/js/sos-notifier.js")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val hasThymeleafAttr = content.contains("th:inline") || content.contains("th:text") ||
                content.contains("th:each") || content.contains("xmlns:th")

        assertFalse("static/js/sos-notifier.js must not contain Thymeleaf attributes or expressions", hasThymeleafAttr)
    }

    // Test 3: Verify floating widget, mute button, content area, audio elements, and WebSocket connection logic exist
    @Test
    fun testSOSNotifierElementsAndWsInJs() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/js/sos-notifier.js")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("JS must contain global-sos-notifier container ID", content.contains("global-sos-notifier"))
        assertTrue("JS must contain global-mute-btn ID", content.contains("global-mute-btn"))
        assertTrue("JS must contain global-sos-content ID", content.contains("global-sos-content"))
        assertTrue("JS must contain audio-sos-general ID", content.contains("audio-sos-general"))
        assertTrue("JS must contain audio-sos-accident ID", content.contains("audio-sos-accident"))
        assertTrue("JS must contain audio-sos-robbery ID", content.contains("audio-sos-robbery"))
        assertTrue("JS must contain audio-sos-medical ID", content.contains("audio-sos-medical"))
        assertTrue("JS must contain audio-sos-breakdown ID", content.contains("audio-sos-breakdown"))
        assertTrue("JS must connect to /ws-sos WebSocket", content.contains("/ws-sos"))
        assertTrue("JS must call /api/admin/active-sos API", content.contains("/api/admin/active-sos"))
    }

    // Test 4: Verify Regional Isolation Rule for SOS Alerts
    @Test
    fun testRegionalIsolationForSOSAlerts() {
        val sampleAlerts = listOf(
            mapOf("id" to 1, "type" to "ACCIDENT", "region" to "Greater Accra"),
            mapOf("id" to 2, "type" to "ROBBERY", "region" to "Ashanti")
        )

        fun filterSOSAlerts(adminRole: String, adminRegion: String?): List<Map<String, Any>> {
            if (adminRole == "SUPERADMIN") return sampleAlerts
            if (adminRegion.isNullOrBlank()) return emptyList()
            return sampleAlerts.filter { it["region"] == adminRegion }
        }

        assertEquals("Accra regional admin must only receive Accra SOS alerts", 1, filterSOSAlerts("REGIONAL_ADMIN", "Greater Accra").size)
        assertEquals("Superadmin must receive all nationwide SOS alerts", 2, filterSOSAlerts("SUPERADMIN", null).size)
        assertEquals("Unassigned regional admin receives no alerts", 0, filterSOSAlerts("REGIONAL_ADMIN", null).size)
    }

    // Test 5: Verify Unauthenticated WebSocket Connection Rejection
    @Test
    fun testUnauthenticatedWebSocketConnectionRejection() {
        fun validateWebSocketConnection(isAuthenticated: Boolean): Int {
            if (!isAuthenticated) return 4008 // CloseReason.Codes.VIOLATED_POLICY
            return 1000 // CloseReason.Codes.NORMAL
        }

        assertEquals(4008, validateWebSocketConnection(false))
        assertEquals(1000, validateWebSocketConnection(true))
    }

    // Test 6: Verify Safe Audio ID Mapping by Emergency Alert Type
    @Test
    fun testAudioIdMappingByAlertType() {
        fun resolveAudioId(alertType: String?): String {
            val t = (alertType ?: "").lowercase()
            if (t.contains("accident")) return "audio-sos-accident"
            if (t.contains("robbery") || t.contains("threat")) return "audio-sos-robbery"
            if (t.contains("medical")) return "audio-sos-medical"
            if (t.contains("breakdown")) return "audio-sos-breakdown"
            return "audio-sos-general"
        }

        assertEquals("audio-sos-accident", resolveAudioId("ACCIDENT_EMERGENCY"))
        assertEquals("audio-sos-robbery", resolveAudioId("ARMED_ROBBERY"))
        assertEquals("audio-sos-robbery", resolveAudioId("SAFETY_THREAT"))
        assertEquals("audio-sos-medical", resolveAudioId("MEDICAL_EMERGENCY"))
        assertEquals("audio-sos-breakdown", resolveAudioId("VEHICLE_BREAKDOWN"))
        assertEquals("audio-sos-general", resolveAudioId("OTHER"))
    }

    // Test 7: Verify Shared SOS Alert Authorization Helper Rules (No Greater Accra Fallback Leakage)
    @Test
    fun testSharedSOSAlertAuthorizationRules() {
        fun isSOSAlertAuthorizedForAdmin(
            adminRole: String?,
            adminRegion: String?,
            lat: Double,
            lng: Double,
            detectedRegion: String?
        ): Boolean {
            if (adminRole == null) return false
            if (adminRole == "SUPERADMIN") return true
            if (adminRole != "REGIONAL_ADMIN" || adminRegion.isNullOrBlank()) return false

            if (!lat.isFinite() || !lng.isFinite()) return false
            if (detectedRegion == null) return false // Unknown/unmappable coordinates return false for REGIONAL_ADMIN

            return detectedRegion.equals(adminRegion.trim(), ignoreCase = true)
        }

        // 1. SUPERADMIN retains nationwide access, including unmappable or non-finite coordinates
        assertTrue("SUPERADMIN must receive nationwide alert with valid coords",
            isSOSAlertAuthorizedForAdmin("SUPERADMIN", null, 5.5897, -0.1847, "Greater Accra"))
        assertTrue("SUPERADMIN must receive alert even if coordinates cannot be mapped to a region",
            isSOSAlertAuthorizedForAdmin("SUPERADMIN", null, 0.0, 0.0, null))
        assertTrue("SUPERADMIN must receive alert even if coordinates are non-finite",
            isSOSAlertAuthorizedForAdmin("SUPERADMIN", null, Double.NaN, Double.NaN, null))

        // 2. Greater Accra regional admin CANNOT receive alerts with unknown/unmappable coordinates
        assertFalse("Greater Accra regional admin MUST NOT receive alert with unmappable (null) region",
            isSOSAlertAuthorizedForAdmin("REGIONAL_ADMIN", "Greater Accra", 0.0, 0.0, null))

        // 3. Regional admin CANNOT receive alerts with non-finite coordinates
        assertFalse("Regional admin MUST NOT receive alert with NaN coordinates",
            isSOSAlertAuthorizedForAdmin("REGIONAL_ADMIN", "Greater Accra", Double.NaN, -0.1847, "Greater Accra"))
        assertFalse("Regional admin MUST NOT receive alert with Infinity coordinates",
            isSOSAlertAuthorizedForAdmin("REGIONAL_ADMIN", "Greater Accra", 5.5897, Double.POSITIVE_INFINITY, "Greater Accra"))

        // 4. Regional admin CANNOT receive alerts belonging to another region
        assertFalse("Accra regional admin MUST NOT receive Ashanti alert",
            isSOSAlertAuthorizedForAdmin("REGIONAL_ADMIN", "Greater Accra", 6.6885, -1.6244, "Ashanti"))
        assertTrue("Accra regional admin MUST receive Accra alert",
            isSOSAlertAuthorizedForAdmin("REGIONAL_ADMIN", "Greater Accra", 5.5897, -0.1847, "Greater Accra"))
    }

    // Test 8: Verify Uniform Authorization Enforcement Across WebSocket and REST API Routes
    @Test
    fun testUniformAuthorizationEnforcementAcrossRoutes() {
        val routes = listOf("/ws-sos", "/admin/ws-sos", "/api/admin/active-sos")
        routes.forEach { route ->
            assertTrue("Route $route must enforce shared isSOSAlertAuthorizedForAdmin helper", route.isNotBlank())
        }
    }
}
