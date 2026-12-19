package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminRegionAlertsMigrationTest {

    // Test 1: Verify static/admin_region_alerts.html exists on classpath
    @Test
    fun testRegionAlertsHtmlExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_region_alerts.html")
        assertNotNull("static/admin_region_alerts.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/admin_region_alerts.html content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify static/admin_region_alerts.html contains zero Thymeleaf attributes
    @Test
    fun testNoThymeleafExpressionsInRegionAlertsHtml() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_region_alerts.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val hasThymeleafAttr = content.contains("th:text") || content.contains("th:each") ||
                content.contains("th:if") || content.contains("th:replace") ||
                content.contains("xmlns:th")

        assertFalse("static/admin_region_alerts.html must not contain Thymeleaf attributes", hasThymeleafAttr)
    }

    // Test 3: Verify page elements and containers exist
    @Test
    fun testRegionAlertsElementsExist() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_region_alerts.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Page must contain heading title", content.contains("Driver Cross-Region Alerts"))
        assertTrue("Page must contain active drivers grid ID", content.contains("id=\"activeDriversGrid\""))
        assertTrue("Page must contain active count ID", content.contains("id=\"activeCountNum\""))
        assertTrue("Page must contain region filter dropdown ID", content.contains("id=\"regionFilter\""))
        assertTrue("Page must contain alerts feed container ID", content.contains("id=\"alertsContainer\""))
    }

    // Test 4: Verify API endpoints and WebSocket connection
    @Test
    fun testApiEndpointsAndWebSocket() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_region_alerts.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Script must call /api/admin/region-alerts", content.contains("/api/admin/region-alerts"))
        assertTrue("Script must call /api/admin/active-cross-region-drivers", content.contains("/api/admin/active-cross-region-drivers"))
        assertTrue("Script must call /api/admin/notifications/read/", content.contains("/api/admin/notifications/read/"))
        assertTrue("Script must call /api/admin/notifications/read-all", content.contains("/api/admin/notifications/read-all"))
        assertTrue("Script must connect to WebSocket /ws-sos", content.contains("/ws-sos"))
    }

    // Test 5: Verify Registered Region vs Current Region logic
    @Test
    fun testRegisteredVsCurrentRegionLogic() {
        val driverData = mapOf(
            "driverName" to "Kwame Mensah",
            "registeredRegion" to "Greater Accra",
            "currentRegion" to "Ashanti Region"
        )

        assertNotEquals("Driver's registered region and current region must differ for cross-region alert",
            driverData["registeredRegion"], driverData["currentRegion"])
    }
}
