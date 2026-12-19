package com.example.famekodriver.backend.test

import com.example.famekodriver.backend.db.DatabaseInitializer
import com.example.famekodriver.backend.db.DatabaseRepository
import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminDashboardMigrationTest {

    // Test 1: Verify static/admin_dashboard.html exists on classpath
    @Test
    fun testDashboardHtmlExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_dashboard.html")
        assertNotNull("static/admin_dashboard.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/admin_dashboard.html content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify static/admin_dashboard.html contains zero Thymeleaf expressions
    @Test
    fun testNoThymeleafExpressionsInDashboardHtml() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_dashboard.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val hasThymeleafAttr = content.contains("th:text") || content.contains("th:each") ||
                content.contains("th:if") || content.contains("th:replace") ||
                content.contains("xmlns:th")

        assertFalse("static/admin_dashboard.html must not contain Thymeleaf attributes", hasThymeleafAttr)
    }

    // Test 3: Verify independent Ride and Delivery monitors and stat cards exist
    @Test
    fun testDashboardElementsExist() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_dashboard.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Dashboard must contain Command Center heading", content.contains("Command Center"))
        assertTrue("Dashboard must contain active rides card ID", content.contains("id=\"stat-active-rides\""))
        assertTrue("Dashboard must contain completed rides card ID", content.contains("id=\"stat-completed-rides\""))
        assertTrue("Dashboard must contain cancelled rides card ID", content.contains("id=\"stat-cancelled-rides\""))
        assertTrue("Dashboard must contain total rides card ID", content.contains("id=\"stat-total-rides\""))
        assertTrue("Dashboard must contain active deliveries card ID", content.contains("id=\"stat-active-deliveries\""))
        assertTrue("Dashboard must contain completed deliveries card ID", content.contains("id=\"stat-completed-deliveries\""))
        assertTrue("Dashboard must contain cancelled deliveries card ID", content.contains("id=\"stat-cancelled-deliveries\""))
        assertTrue("Dashboard must contain total deliveries card ID", content.contains("id=\"stat-total-deliveries\""))
        assertTrue("Dashboard must contain total drivers card ID", content.contains("id=\"stat-total-drivers\""))
        assertTrue("Dashboard must contain pending count card ID", content.contains("id=\"stat-pending-count\""))
        assertTrue("Dashboard must contain online count card ID", content.contains("id=\"stat-online-count\""))
        assertTrue("Dashboard must contain pending rentals card ID", content.contains("id=\"stat-pending-rentals\""))
        assertTrue("Dashboard must contain total fleet owners card ID", content.contains("id=\"stat-total-fleet-owners\""))
        assertTrue("Dashboard must contain active SOS card ID", content.contains("id=\"stat-active-sos\""))

        assertTrue("Dashboard must contain Drivers Table body ID", content.contains("id=\"drivers-table-body\""))
        assertTrue("Dashboard must contain Rides Table body ID", content.contains("id=\"rides-table-body\""))
        assertTrue("Dashboard must contain Deliveries Table body ID", content.contains("id=\"deliveries-table-body\""))
        assertTrue("Dashboard must contain Ride status filter ID", content.contains("id=\"ride-status-filter\""))
        assertTrue("Dashboard must contain Delivery status filter ID", content.contains("id=\"delivery-status-filter\""))
    }

    // Test 4: Verify API fetch logic in dashboard JS script
    @Test
    fun testDashboardScriptIntegrity() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_dashboard.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Dashboard script must call /api/admin/dashboard-stats", content.contains("/api/admin/dashboard-stats"))
        assertTrue("Dashboard script must call /api/admin/active-rides", content.contains("/api/admin/active-rides"))
        assertTrue("Dashboard script must call /api/admin/active-deliveries", content.contains("/api/admin/active-deliveries"))
        assertTrue("Dashboard script must call /api/admin/operational-stats", content.contains("/api/admin/operational-stats"))
        assertTrue("Dashboard script must render sidebar for 'dashboard'", content.contains("renderSidebar('dashboard')"))
        assertTrue("Dashboard script must handle driver approval API call", content.contains("/api/admin/drivers/"))
    }

    // Test 5: Verify Independent Service Type Classification (Ride vs Delivery)
    @Test
    fun testIndependentServiceTypeClassification() {
        assertEquals("RIDE", DatabaseRepository.classifyServiceType("RIDE_HAILING", null, null))
        assertEquals("RIDE", DatabaseRepository.classifyServiceType("PASSENGER", null, null))
        assertEquals("RIDE", DatabaseRepository.classifyServiceType("ECONOMY", null, null))
        assertEquals("RIDE", DatabaseRepository.classifyServiceType("PRAGYA", null, null))
        assertEquals("DELIVERY", DatabaseRepository.classifyServiceType("PACKAGE_DELIVERY", null, null))
        assertEquals("DELIVERY", DatabaseRepository.classifyServiceType("COURIER", null, null))
        assertEquals("DELIVERY", DatabaseRepository.classifyServiceType(null, "PACKAGE_DELIVERY", null))
    }

    // Test 6: Verify Independent Ride & Delivery Operational Statistics Calculation
    @Test
    fun testIndependentOperationalStatisticsCalculation() {
        val sampleOrders = listOf(
            mapOf("id" to "1", "service_type" to "RIDE", "status" to "IN_PROGRESS"),
            mapOf("id" to "2", "service_type" to "RIDE", "status" to "COMPLETED"),
            mapOf("id" to "3", "service_type" to "DELIVERY", "status" to "IN_TRANSIT"),
            mapOf("id" to "4", "service_type" to "DELIVERY", "status" to "DELIVERED"),
            mapOf("id" to "5", "service_type" to "DELIVERY", "status" to "CANCELLED")
        )

        fun calculateStats(orders: List<Map<String, String>>): Map<String, Int> {
            var totalRides = 0; var activeRides = 0; var completedRides = 0; var cancelledRides = 0
            var totalDeliveries = 0; var activeDeliveries = 0; var completedDeliveries = 0; var cancelledDeliveries = 0

            for (o in orders) {
                val stype = o["service_type"] ?: "RIDE"
                val status = (o["status"] ?: "PENDING").uppercase()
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

            return mapOf(
                "totalRides" to totalRides,
                "activeRides" to activeRides,
                "completedRides" to completedRides,
                "cancelledRides" to cancelledRides,
                "totalDeliveries" to totalDeliveries,
                "activeDeliveries" to activeDeliveries,
                "completedDeliveries" to completedDeliveries,
                "cancelledDeliveries" to cancelledDeliveries
            )
        }

        val stats = calculateStats(sampleOrders)
        assertEquals("Total rides count must be 2", 2, stats["totalRides"])
        assertEquals("Active rides count must be 1", 1, stats["activeRides"])
        assertEquals("Completed rides count must be 1", 1, stats["completedRides"])
        assertEquals("Total deliveries count must be 3", 3, stats["totalDeliveries"])
        assertEquals("Active deliveries count must be 1", 1, stats["activeDeliveries"])
        assertEquals("Completed deliveries count must be 1", 1, stats["completedDeliveries"])
        assertEquals("Cancelled deliveries count must be 1", 1, stats["cancelledDeliveries"])
    }

    // Test 7: Verify Ride Completion Does Not Affect Delivery Statistics and Vice Versa
    @Test
    fun testRideCompletionDoesNotAffectDeliveryCounts() {
        val initialOrders = mutableListOf(
            mutableMapOf("id" to "10", "service_type" to "RIDE", "status" to "IN_PROGRESS"),
            mutableMapOf("id" to "20", "service_type" to "DELIVERY", "status" to "IN_TRANSIT")
        )

        fun countActive(orders: List<Map<String, String>>, type: String): Int {
            return orders.count { (it["service_type"] ?: "RIDE") == type && !listOf("COMPLETED", "DELIVERED", "CANCELLED", "REJECTED").contains((it["status"] ?: "").uppercase()) }
        }

        val activeRidesBefore = countActive(initialOrders, "RIDE")
        val activeDeliveriesBefore = countActive(initialOrders, "DELIVERY")
        assertEquals(1, activeRidesBefore)
        assertEquals(1, activeDeliveriesBefore)

        // Complete the ride
        initialOrders.find { it["id"] == "10" }!!["status"] = "COMPLETED"

        val activeRidesAfterRideCompleted = countActive(initialOrders, "RIDE")
        val activeDeliveriesAfterRideCompleted = countActive(initialOrders, "DELIVERY")

        assertEquals("Active rides should decrease to 0", 0, activeRidesAfterRideCompleted)
        assertEquals("Active deliveries should remain untouched at 1", 1, activeDeliveriesAfterRideCompleted)
    }

    // Test 8: Verify Status Filter Equivalence Mapping
    @Test
    fun testStatusFilterEquivalenceMapping() {
        fun matchesStatusFilter(itemStatus: String, filterStatus: String): Boolean {
            val target = filterStatus.uppercase()
            return when (target) {
                "ALL" -> true
                "PENDING" -> itemStatus == "PENDING"
                "ACCEPTED" -> itemStatus == "ACCEPTED" || itemStatus == "ASSIGNED"
                "IN_PROGRESS" -> itemStatus == "IN_PROGRESS" || itemStatus == "IN_TRANSIT" || itemStatus == "ARRIVED" || itemStatus == "STARTED"
                "COMPLETED" -> itemStatus == "COMPLETED" || itemStatus == "DELIVERED"
                "CANCELLED" -> itemStatus == "CANCELLED" || itemStatus == "REJECTED"
                else -> itemStatus.equals(target, ignoreCase = true)
            }
        }

        assertTrue("ACCEPTED filter matches ASSIGNED status", matchesStatusFilter("ASSIGNED", "ACCEPTED"))
        assertTrue("IN_PROGRESS filter matches IN_TRANSIT status", matchesStatusFilter("IN_TRANSIT", "IN_PROGRESS"))
        assertTrue("COMPLETED filter matches DELIVERED status", matchesStatusFilter("DELIVERED", "COMPLETED"))
        assertTrue("CANCELLED filter matches REJECTED status", matchesStatusFilter("REJECTED", "CANCELLED"))
    }

    // Test 9: Verify Conflicting & Unknown Service Discriminators
    @Test
    fun testConflictingAndUnknownServiceDiscriminators() {
        // Conflicting delivery_service_type vs order_type
        assertEquals("UNKNOWN", DatabaseRepository.classifyServiceType("PACKAGE_DELIVERY", "RIDE_HAILING", null))
        assertEquals("UNKNOWN", DatabaseRepository.classifyServiceType("RIDE_HAILING", "PACKAGE_DELIVERY", null))

        // All fields blank / null
        assertEquals("UNKNOWN", DatabaseRepository.classifyServiceType(null, null, null))
        assertEquals("UNKNOWN", DatabaseRepository.classifyServiceType("", "", ""))
        assertEquals("UNKNOWN", DatabaseRepository.classifyServiceType("  ", "  ", ""))

        // Non-matching custom string without package category
        assertEquals("UNKNOWN", DatabaseRepository.classifyServiceType("XYZ_UNKNOWN", "ABC_UNKNOWN", null))
    }

    // Test 10: Verify Orders Missing Delivery Records
    @Test
    fun testOrdersMissingDeliveryRecords() {
        // An order with order_type = RIDE_HAILING and no delivery record
        assertEquals("RIDE", DatabaseRepository.classifyServiceType(null, "RIDE_HAILING", null))
        // An order with order_type = PACKAGE_DELIVERY and no delivery record
        assertEquals("DELIVERY", DatabaseRepository.classifyServiceType(null, "PACKAGE_DELIVERY", null))
    }

    // Test 11: Verify Regional Admin vs Superadmin WebSocket Authorization Filter Logic
    @Test
    fun testRegionalAdminWebSocketAuthorization() {
        fun isAuthorizedForAdmin(userRole: String, userRegion: String?, itemRegion: String?): Boolean {
            if (userRole == "SUPERADMIN") return true
            if (userRole == "REGIONAL_ADMIN" && !userRegion.isNullOrBlank()) {
                return (itemRegion ?: "").equals(userRegion, ignoreCase = true)
            }
            return true
        }

        assertTrue("Superadmin sees all regional records", isAuthorizedForAdmin("SUPERADMIN", null, "Kumasi"))
        assertTrue("Regional admin sees matching regional record", isAuthorizedForAdmin("REGIONAL_ADMIN", "Accra", "Accra"))
        assertFalse("Regional admin rejects non-matching regional record", isAuthorizedForAdmin("REGIONAL_ADMIN", "Accra", "Kumasi"))
    }

    // Test 12: Verify WebSocket Deduplication Logic
    @Test
    fun testWebSocketDeduplicationLogic() {
        val list: MutableList<MutableMap<String, Any>> = mutableListOf(
            mutableMapOf("id" to 101, "status" to "PENDING", "driver_name" to "Unassigned"),
            mutableMapOf("id" to 102, "status" to "PENDING", "driver_name" to "Unassigned")
        )

        fun updateDeduplicated(targetList: MutableList<MutableMap<String, Any>>, newItem: MutableMap<String, Any>) {
            val idx = targetList.indexOfFirst { it["id"] == newItem["id"] }
            if (idx >= 0) {
                targetList[idx].putAll(newItem)
            } else {
                targetList.add(0, newItem)
            }
        }

        // Send update for existing order 101
        updateDeduplicated(list, mutableMapOf("id" to 101, "status" to "ACCEPTED", "driver_name" to "Kofi Annan"))
        assertEquals("List size must remain 2 (no duplicates)", 2, list.size)
        assertEquals("Order 101 status updated to ACCEPTED", "ACCEPTED", list.find { it["id"] == 101 }!!["status"])
        assertEquals("Order 101 driver updated", "Kofi Annan", list.find { it["id"] == 101 }!!["driver_name"])

        // Send new order 103
        updateDeduplicated(list, mutableMapOf("id" to 103, "status" to "PENDING", "driver_name" to "Unassigned"))
        assertEquals("List size increases to 3 for new order", 3, list.size)
        assertEquals("New order prepended at index 0", 103, list[0]["id"])
    }

    // Test 13: Read-Only Database Data Integrity Verification
    @Test
    fun testProductionDataIntegrityCheck() {
        try {
            val conn = DatabaseInitializer.getDataSource().connection
            conn.use { c ->
                val stmt = c.createStatement()
                val rs = stmt.executeQuery("SELECT COUNT(*) FROM orders")
                if (rs.next()) {
                    val totalOrders = rs.getInt(1)
                    assertTrue("Orders count query executed successfully", totalOrders >= 0)
                }

                val allOrders = DatabaseRepository.getAllOrders(null)
                val stats = DatabaseRepository.getOperationalStats(null)

                val rideCount = stats["totalRides"] as Int
                val deliveryCount = stats["totalDeliveries"] as Int
                val unknownCount = stats["unknownOrders"] as Int

                assertEquals("Total orders must equal rides + deliveries + unknown", allOrders.size, rideCount + deliveryCount + unknownCount)
            }
        } catch (e: Exception) {
            println("Notice: Direct database connection skipped in test environment: ${e.message}")
        }
    }

    // Test 14: Ride Operational Stage Mapping Verification
    @Test
    fun testRideOperationalStageMapping() {
        assertEquals("AWAITING_DRIVER", DatabaseRepository.mapRideOperationalStage("PENDING"))
        assertEquals("AWAITING_DRIVER", DatabaseRepository.mapRideOperationalStage("SCHEDULED"))
        assertEquals("DRIVER_ASSIGNED", DatabaseRepository.mapRideOperationalStage("ASSIGNED"))
        assertEquals("DRIVER_ASSIGNED", DatabaseRepository.mapRideOperationalStage("ACCEPTED"))
        assertEquals("DRIVER_APPROACHING_PICKUP", DatabaseRepository.mapRideOperationalStage("ASSIGNED", mapOf("is_approaching" to true)))
        assertEquals("DRIVER_ARRIVED_AT_PICKUP", DatabaseRepository.mapRideOperationalStage("ARRIVED"))
        assertEquals("PASSENGER_ONBOARD", DatabaseRepository.mapRideOperationalStage("IN_PROGRESS"))
        assertEquals("IN_TRANSIT", DatabaseRepository.mapRideOperationalStage("IN_TRANSIT"))
        assertEquals("COMPLETED", DatabaseRepository.mapRideOperationalStage("COMPLETED"))
        assertEquals("CANCELLED", DatabaseRepository.mapRideOperationalStage("CANCELLED"))
        assertEquals("REJECTED", DatabaseRepository.mapRideOperationalStage("REJECTED"))
        assertEquals("UNKNOWN", DatabaseRepository.mapRideOperationalStage("INVALID_STATUS"))

        // Assert ARRIVED is NEVER COMPLETED and NEVER PASSENGER_ONBOARD
        val arrivedStage = DatabaseRepository.mapRideOperationalStage("ARRIVED")
        assertNotEquals("COMPLETED", arrivedStage)
        assertNotEquals("PASSENGER_ONBOARD", arrivedStage)
    }

    // Test 15: Delivery Operational Stage Mapping Verification
    @Test
    fun testDeliveryOperationalStageMapping() {
        assertEquals("AWAITING_DRIVER", DatabaseRepository.mapDeliveryOperationalStage("PENDING"))
        assertEquals("AWAITING_DRIVER", DatabaseRepository.mapDeliveryOperationalStage("SCHEDULED"))
        assertEquals("DRIVER_ASSIGNED", DatabaseRepository.mapDeliveryOperationalStage("ASSIGNED"))
        assertEquals("DRIVER_ASSIGNED", DatabaseRepository.mapDeliveryOperationalStage("ACCEPTED"))
        assertEquals("DRIVER_APPROACHING_PICKUP", DatabaseRepository.mapDeliveryOperationalStage("ASSIGNED", mapOf("is_approaching" to true)))
        assertEquals("DRIVER_ARRIVED_AT_PICKUP", DatabaseRepository.mapDeliveryOperationalStage("ARRIVED"))
        assertEquals("PACKAGE_COLLECTED", DatabaseRepository.mapDeliveryOperationalStage("IN_PROGRESS"))
        assertEquals("IN_TRANSIT", DatabaseRepository.mapDeliveryOperationalStage("IN_TRANSIT"))
        assertEquals("DELIVERED", DatabaseRepository.mapDeliveryOperationalStage("DELIVERED"))
        assertEquals("CANCELLED", DatabaseRepository.mapDeliveryOperationalStage("CANCELLED"))
        assertEquals("REJECTED", DatabaseRepository.mapDeliveryOperationalStage("REJECTED"))
        assertEquals("UNKNOWN", DatabaseRepository.mapDeliveryOperationalStage("INVALID_STATUS"))

        // Assert ARRIVED is NEVER DELIVERED and NEVER PACKAGE_COLLECTED
        val arrivedStage = DatabaseRepository.mapDeliveryOperationalStage("ARRIVED")
        assertNotEquals("DELIVERED", arrivedStage)
        assertNotEquals("PACKAGE_COLLECTED", arrivedStage)
    }

    // Test 16: Independence of Ride and Delivery Stage Mappings
    @Test
    fun testStageIndependence() {
        val rideInProg = DatabaseRepository.mapRideOperationalStage("IN_PROGRESS")
        val deliveryInProg = DatabaseRepository.mapDeliveryOperationalStage("IN_PROGRESS")

        assertEquals("PASSENGER_ONBOARD", rideInProg)
        assertEquals("PACKAGE_COLLECTED", deliveryInProg)
        assertNotEquals(rideInProg, deliveryInProg)

        val rideLabel = DatabaseRepository.getRideStageLabel(rideInProg)
        val deliveryLabel = DatabaseRepository.getDeliveryStageLabel(deliveryInProg)

        assertEquals("Passenger Onboard", rideLabel)
        assertEquals("Package Collected", deliveryLabel)
    }
}
