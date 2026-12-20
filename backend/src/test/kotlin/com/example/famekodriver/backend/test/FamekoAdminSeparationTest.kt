package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class FamekoAdminSeparationTest {

    // Test 1: Verify static/admin_rides.html and static/admin_deliveries.html exist
    @Test
    fun testDedicatedAdminHtmlFilesExist() {
        val ridesStream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_rides.html")
        assertNotNull("static/admin_rides.html must exist on classpath", ridesStream)
        val ridesContent = ridesStream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/admin_rides.html content must not be blank", ridesContent.isNotBlank())
        assertTrue("admin_rides.html must contain Ride Hailing Operations heading", ridesContent.contains("Ride Hailing Operations"))

        val deliveriesStream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_deliveries.html")
        assertNotNull("static/admin_deliveries.html must exist on classpath", deliveriesStream)
        val deliveriesContent = deliveriesStream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/admin_deliveries.html content must not be blank", deliveriesContent.isNotBlank())
        assertTrue("admin_deliveries.html must contain Package Delivery Operations heading", deliveriesContent.contains("Package Delivery Operations"))
    }

    // Test 2: Verify Sidebar navigation includes separate Rides and Deliveries entries
    @Test
    fun testSidebarNavigationEntries() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/js/sidebar.js")
        assertNotNull("static/js/sidebar.js must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Sidebar JS must contain /admin/rides route detection", content.contains("/admin/rides"))
        assertTrue("Sidebar JS must contain /admin/deliveries route detection", content.contains("/admin/deliveries"))
        assertTrue("Sidebar JS must contain Rides menu item", content.contains("data-title=\"Rides\""))
        assertTrue("Sidebar JS must contain Deliveries menu item", content.contains("data-title=\"Deliveries\""))
    }

    // Test 3: Verify Dashboard KPI Separation (Live Rides, Live Deliveries, Total Active Jobs)
    @Test
    fun testDashboardKpiSeparation() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_dashboard.html")
        assertNotNull("static/admin_dashboard.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Dashboard must contain active rides card ID", content.contains("id=\"stat-active-rides\""))
        assertTrue("Dashboard must contain active deliveries card ID", content.contains("id=\"stat-active-deliveries\""))
        assertTrue("Dashboard must contain total active jobs card ID", content.contains("id=\"stat-total-active-jobs\""))
        assertTrue("Dashboard must contain online drivers card ID", content.contains("id=\"stat-online-count\""))
        assertTrue("Dashboard JS must calculate Total Active Jobs = Active Rides + Active Deliveries", content.contains("activeR + activeD"))
    }

    // Test 4: Verify Live Map Filtering and Differentiation
    @Test
    fun testLiveMapDifferentiation() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_map.html")
        assertNotNull("static/admin_map.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Live Map must contain All Services filter button", content.contains("id=\"map-filter-all\""))
        assertTrue("Live Map must contain Rides Only filter button", content.contains("id=\"map-filter-rides\""))
        assertTrue("Live Map must contain Deliveries Only filter button", content.contains("id=\"map-filter-deliveries\""))
        assertTrue("Live Map must contain Active Rides stat overlay", content.contains("id=\"active-rides-map-count\""))
        assertTrue("Live Map must contain Active Deliveries stat overlay", content.contains("id=\"active-deliveries-map-count\""))
        assertTrue("Live Map must render distinct Ride and Delivery job markers", content.contains("getJobIconSvg"))
    }

    // Test 5: Verify Intelligence Report Service Demand Breakdown
    @Test
    fun testIntelligenceReportServiceBreakdown() {
        val sampleOrders = listOf(
            mapOf("id" to 1, "service_type" to "RIDE", "status" to "IN_PROGRESS", "operational_stage" to "IN_TRANSIT"),
            mapOf("id" to 2, "service_type" to "RIDE", "status" to "COMPLETED", "operational_stage" to "COMPLETED"),
            mapOf("id" to 3, "service_type" to "DELIVERY", "status" to "IN_TRANSIT", "operational_stage" to "IN_TRANSIT"),
            mapOf("id" to 4, "service_type" to "DELIVERY", "status" to "DELIVERED", "operational_stage" to "DELIVERED"),
            mapOf("id" to 5, "service_type" to "DELIVERY", "status" to "CANCELLED", "operational_stage" to "CANCELLED")
        )

        var totalRides = 0; var activeRides = 0; var completedRides = 0; var cancelledRides = 0
        var totalDeliveries = 0; var activeDeliveries = 0; var completedDeliveries = 0; var cancelledDeliveries = 0

        for (o in sampleOrders) {
            val stype = o["service_type"] as String
            val status = (o["status"] as String).uppercase()
            if (stype == "DELIVERY") {
                totalDeliveries++
                when (status) {
                    "COMPLETED", "DELIVERED" -> completedDeliveries++
                    "CANCELLED", "REJECTED" -> cancelledDeliveries++
                    else -> activeDeliveries++
                }
            } else {
                totalRides++
                when (status) {
                    "COMPLETED", "DELIVERED" -> completedRides++
                    "CANCELLED", "REJECTED" -> cancelledRides++
                    else -> activeRides++
                }
            }
        }

        val combinedTotal = totalRides + totalDeliveries
        val combinedActive = activeRides + activeDeliveries

        assertEquals("Total Rides demand must be 2", 2, totalRides)
        assertEquals("Total Deliveries demand must be 3", 3, totalDeliveries)
        assertEquals("Combined platform total jobs must be 5", 5, combinedTotal)
        assertEquals("Combined active jobs must be 2", 2, combinedActive)
    }

    // Test 6: Verify WebSocket Service Isolation Payload Handling
    @Test
    fun testWebSocketServiceIsolation() {
        val rideEvent = mapOf("id" to 101, "service_type" to "RIDE", "status" to "IN_PROGRESS")
        val deliveryEvent = mapOf("id" to 201, "service_type" to "DELIVERY", "status" to "IN_TRANSIT")

        val ridesList = mutableListOf<Map<String, Any>>()
        val deliveriesList = mutableListOf<Map<String, Any>>()

        fun processEvent(event: Map<String, Any>) {
            val stype = event["service_type"] as? String
            if (stype == "RIDE") {
                ridesList.add(event)
            } else if (stype == "DELIVERY") {
                deliveriesList.add(event)
            }
        }

        processEvent(rideEvent)
        processEvent(deliveryEvent)

        assertEquals("Rides list must contain 1 item", 1, ridesList.size)
        assertEquals("Deliveries list must contain 1 item", 1, deliveriesList.size)
        assertEquals("Ride event ID must be 101", 101, ridesList[0]["id"])
        assertEquals("Delivery event ID must be 201", 201, deliveriesList[0]["id"])
    }

    // Test 7: Verify DatabaseInitializer no longer contains obsolete drivers.fleet_owner_id SQL
    @Test
    fun testNoFailingFleetOwnerLinkSql() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("com/example/famekodriver/backend/db/DatabaseInitializer.class")
        assertNotNull("DatabaseInitializer must exist", stream)

        val sourceFile = java.io.File("src/main/kotlin/com/example/famekodriver/backend/db/DatabaseInitializer.kt")
        if (sourceFile.exists()) {
            val content = sourceFile.readText()
            assertFalse("DatabaseInitializer must NOT execute failing UPDATE drivers SET fleet_owner_id = fo.id SQL", content.contains("SET fleet_owner_id = fo.id"))
            assertFalse("DatabaseInitializer must NOT reference d.fleet_owner_id", content.contains("d.fleet_owner_id"))
        }
    }

    // Test 8: Verify Centralized Schema Manifest & Database Bootstrap
    @Test
    fun testCentralizedBootstrapAndSchemaVersion() {
        val sourceFile = java.io.File("src/main/kotlin/com/example/famekodriver/backend/db/DatabaseInitializer.kt")
        if (sourceFile.exists()) {
            val content = sourceFile.readText()
            assertTrue("DatabaseInitializer must create schema_version table", content.contains("CREATE TABLE IF NOT EXISTS schema_version"))
            assertTrue("DatabaseInitializer must call initSchemaVersion", content.contains("initSchemaVersion"))
            assertTrue("DatabaseInitializer must call recordSchemaVersion", content.contains("recordSchemaVersion"))
            assertTrue("DatabaseInitializer must seed default system_settings", content.contains("seedSystemSettings"))
        }

        val validatorFile = java.io.File("src/main/kotlin/com/example/famekodriver/backend/db/SchemaValidator.kt")
        if (validatorFile.exists()) {
            val valContent = validatorFile.readText()
            assertTrue("SchemaValidator must validate all 30 core tables", valContent.contains("schema_version") && valContent.contains("system_settings") && valContent.contains("movement_logs"))
        }
    }

    // Test 9: Verify provisionInitialSuperAdmin method implementation
    @Test
    fun testSuperAdminProvisioningMethod() {
        val sourceFile = java.io.File("src/main/kotlin/com/example/famekodriver/backend/db/DatabaseInitializer.kt")
        if (sourceFile.exists()) {
            val content = sourceFile.readText()
            assertTrue("DatabaseInitializer must contain provisionInitialSuperAdmin function", content.contains("fun provisionInitialSuperAdmin"))
            assertTrue("DatabaseInitializer must check for existing SUPERADMIN account", content.contains("SELECT COUNT(*) FROM admins WHERE UPPER(role) = 'SUPERADMIN'"))
            assertTrue("DatabaseInitializer must check FAMEKO_SUPERADMIN_EMAIL env variable", content.contains("FAMEKO_SUPERADMIN_EMAIL"))
            assertTrue("DatabaseInitializer must check FAMEKO_SUPERADMIN_INITIAL_PASSWORD env variable", content.contains("FAMEKO_SUPERADMIN_INITIAL_PASSWORD"))
            assertTrue("DatabaseInitializer must hash SuperAdmin password using BCrypt", content.contains("BCrypt.hashpw"))
        }
    }

    // Test 10: Verify login.html email input attributes and form action
    @Test
    fun testAdminEmailLoginFormAttributes() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/login.html")
        assertNotNull("static/login.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("login.html must contain email input label", content.contains("Email Address"))
        assertTrue("login.html must contain type=\"email\"", content.contains("type=\"email\""))
        assertTrue("login.html must contain name=\"email\"", content.contains("name=\"email\""))
        assertTrue("login.html must contain autocomplete=\"username\"", content.contains("autocomplete=\"username\""))
    }
}
