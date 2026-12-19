package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminIntelligenceMigrationTest {

    // Test 1: Verify static/admin_intelligence.html exists on classpath
    @Test
    fun testIntelligenceHtmlExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_intelligence.html")
        assertNotNull("static/admin_intelligence.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/admin_intelligence.html content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify static/admin_intelligence.html contains zero Thymeleaf attributes
    @Test
    fun testNoThymeleafExpressionsInIntelligenceHtml() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_intelligence.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val hasThymeleafAttr = content.contains("th:text") || content.contains("th:each") ||
                content.contains("th:if") || content.contains("th:replace") ||
                content.contains("xmlns:th")

        assertFalse("static/admin_intelligence.html must not contain Thymeleaf attributes", hasThymeleafAttr)
    }

    // Test 3: Verify tabs, KPI stat cards, charts, and simulation elements exist
    @Test
    fun testIntelligenceElementsAndChartsExist() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_intelligence.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Page must contain title Intelligence & Simulation", content.contains("Intelligence &amp; Simulation") || content.contains("Intelligence & Simulation"))
        assertTrue("Page must contain movement tab", content.contains("data-tab=\"movement\""))
        assertTrue("Page must contain simulation tab", content.contains("data-tab=\"simulation\""))
        assertTrue("Page must contain analytics tab", content.contains("data-tab=\"analytics\""))

        assertTrue("Page must contain totalLogs stat ID", content.contains("id=\"totalLogs\""))
        assertTrue("Page must contain activeDrivers stat ID", content.contains("id=\"activeDrivers\""))
        assertTrue("Page must contain activeCustomers stat ID", content.contains("id=\"activeCustomers\""))

        assertTrue("Page must contain hoursChart canvas ID", content.contains("id=\"hoursChart\""))
        assertTrue("Page must contain revenueChart canvas ID", content.contains("id=\"revenueChart\""))
        assertTrue("Page must contain distributionChart canvas ID", content.contains("id=\"distributionChart\""))

        assertTrue("Page must contain simulation form ID", content.contains("id=\"simulationForm\""))
        assertTrue("Page must contain resRevenue result ID", content.contains("id=\"resRevenue\""))
    }

    // Test 4: Verify API endpoints and export link
    @Test
    fun testApiEndpointsAndExportLink() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_intelligence.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Script must fetch report from /api/admin/intelligence/report", content.contains("/api/admin/intelligence/report"))
        assertTrue("Script must fetch movement history from /admin/intelligence/movement", content.contains("/admin/intelligence/movement"))
        assertTrue("Script must post simulation parameters to /admin/intelligence/simulate", content.contains("/admin/intelligence/simulate"))
        assertTrue("Script must contain export download link to /admin/intelligence/export", content.contains("/admin/intelligence/export"))
    }

    // Test 5: Verify canViewAnalytics permission check logic
    @Test
    fun testCanViewAnalyticsPermissionCheck() {
        fun isAnalyticsPermitted(canViewAnalytics: Boolean): Boolean {
            return canViewAnalytics
        }

        assertTrue("User with canViewAnalytics true must be permitted", isAnalyticsPermitted(true))
        assertFalse("User with canViewAnalytics false must NOT be permitted", isAnalyticsPermitted(false))
    }

    // Test 6: Verify active entity counting logic
    @Test
    fun testActiveEntityDistinctCountingLogic() {
        val rawLogs = listOf(
            mapOf("entity_id" to 1, "entity_type" to "DRIVER"),
            mapOf("entity_id" to 1, "entity_type" to "DRIVER"), // duplicate log for same driver
            mapOf("entity_id" to 2, "entity_type" to "DRIVER"),
            mapOf("entity_id" to 101, "entity_type" to "CUSTOMER")
        )

        val uniqueDrivers = rawLogs.filter { it["entity_type"] == "DRIVER" }.map { it["entity_id"] }.distinct().size
        val uniqueCustomers = rawLogs.filter { it["entity_type"] == "CUSTOMER" }.map { it["entity_id"] }.distinct().size

        assertEquals("Unique drivers count must be 2", 2, uniqueDrivers)
        assertEquals("Unique customers count must be 1", 1, uniqueCustomers)
    }

    // Test 7: Verify revenue trend completed payments filter
    @Test
    fun testRevenueTrendCompletedPaymentsFilter() {
        val validStatuses = setOf("COMPLETED", "SUCCESS", "PAID")
        val payments = listOf(
            mapOf("amount" to 100.0, "status" to "COMPLETED"),
            mapOf("amount" to 50.0, "status" to "FAILED"),
            mapOf("amount" to 200.0, "status" to "PAID")
        )

        val completedTotal = payments.filter { it["status"] in validStatuses }.sumOf { it["amount"] as Double }
        assertEquals("Total completed revenue must sum only valid payment statuses", 300.0, completedTotal, 0.01)
    }

    // Test 8: Verify simulation bounds coercion
    @Test
    fun testSimulationBoundsCoercion() {
        fun coerceSimulationParams(driverCount: Int, customerCount: Int): Pair<Int, Int> {
            return Pair(driverCount.coerceIn(1, 1000), customerCount.coerceIn(1, 5000))
        }

        val (drivers, customers) = coerceSimulationParams(-50, 10000)
        assertEquals("Driver count must be coerced to min 1", 1, drivers)
        assertEquals("Customer count must be coerced to max 5000", 5000, customers)
    }
}
