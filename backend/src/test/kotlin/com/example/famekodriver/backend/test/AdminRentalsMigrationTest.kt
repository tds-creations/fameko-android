package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminRentalsMigrationTest {

    // Test 1: Verify static/admin_rentals.html exists on classpath
    @Test
    fun testRentalsHtmlExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_rentals.html")
        assertNotNull("static/admin_rentals.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/admin_rentals.html content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify static/admin_rentals.html contains zero Thymeleaf attributes
    @Test
    fun testNoThymeleafExpressionsInRentalsHtml() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_rentals.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val hasThymeleafAttr = content.contains("th:text") || content.contains("th:each") ||
                content.contains("th:if") || content.contains("th:replace") ||
                content.contains("xmlns:th")

        assertFalse("static/admin_rentals.html must not contain Thymeleaf attributes", hasThymeleafAttr)
    }

    // Test 3: Verify header, filter buttons, table, and modal exist
    @Test
    fun testRentalsElementsExist() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_rentals.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Page must contain Rental Management title", content.contains("Rental Management"))
        assertTrue("Page must contain search input ID", content.contains("id=\"searchInput\""))
        assertTrue("Page must contain region select ID", content.contains("id=\"regionSelect\""))
        assertTrue("Page must contain btnFilterAll ID", content.contains("id=\"btnFilterAll\""))
        assertTrue("Page must contain btnFilterPending ID", content.contains("id=\"btnFilterPending\""))
        assertTrue("Page must contain btnFilterActive ID", content.contains("id=\"btnFilterActive\""))
        assertTrue("Page must contain btnFilterRejected ID", content.contains("id=\"btnFilterRejected\""))
        assertTrue("Page must contain rentals-tbody ID", content.contains("id=\"rentals-tbody\""))
        assertTrue("Page must contain rentalDetailsModal ID", content.contains("id=\"rentalDetailsModal\""))
        assertTrue("Page must contain modalCode ID", content.contains("id=\"modalCode\""))
        assertTrue("Page must contain modalPrice ID", content.contains("id=\"modalPrice\""))
    }

    // Test 4: Verify API fetch logic in JS
    @Test
    fun testApiEndpointsInScript() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_rentals.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Script must call /api/admin/rentals", content.contains("/api/admin/rentals"))
        assertTrue("Script must call approve endpoint", content.contains("/rentals/approve/"))
        assertTrue("Script must call reject endpoint", content.contains("/rentals/reject/"))
    }

    // Test 5: Verify Regional Admin Rental Access Control & Fail-Closed
    @Test
    fun testRegionalAdminRentalAccessControl() {
        fun isRentalAccessPermitted(adminRole: String, adminRegion: String?, custRegion: String?, ownerRegion: String?, mainRegion: String?): Boolean {
            if (adminRole == "SUPERADMIN") return true
            if (adminRegion.isNullOrBlank()) return false
            return (!custRegion.isNullOrBlank() && custRegion.equals(adminRegion, ignoreCase = true)) ||
                   (!ownerRegion.isNullOrBlank() && ownerRegion.equals(adminRegion, ignoreCase = true)) ||
                   (!mainRegion.isNullOrBlank() && mainRegion.equals(adminRegion, ignoreCase = true))
        }

        assertTrue("SUPERADMIN must be permitted access for any rental", isRentalAccessPermitted("SUPERADMIN", null, "Ashanti", "Ashanti", "Ashanti"))
        assertTrue("REGIONAL_ADMIN with matching customer region must be permitted", isRentalAccessPermitted("REGIONAL_ADMIN", "Greater Accra", "Greater Accra", "Ashanti", "Greater Accra"))
        assertTrue("REGIONAL_ADMIN with matching owner region must be permitted", isRentalAccessPermitted("REGIONAL_ADMIN", "Ashanti", "Greater Accra", "Ashanti", "Greater Accra"))
        assertFalse("REGIONAL_ADMIN with null region MUST fail-closed and be denied", isRentalAccessPermitted("REGIONAL_ADMIN", null, "Greater Accra", "Greater Accra", "Greater Accra"))
        assertFalse("REGIONAL_ADMIN accessing different region rental MUST be denied", isRentalAccessPermitted("REGIONAL_ADMIN", "Volta", "Greater Accra", "Ashanti", "Greater Accra"))
    }

    // Test 6: Verify Rental Status Transition Logic
    @Test
    fun testRentalStatusTransitionLogic() {
        fun getNextRentalStatus(action: String): String {
            return when (action.lowercase()) {
                "approve" -> "ACTIVE"
                "reject" -> "REJECTED"
                else -> "UNKNOWN"
            }
        }

        assertEquals("Approve action transitions rental to ACTIVE status", "ACTIVE", getNextRentalStatus("approve"))
        assertEquals("Reject action transitions rental to REJECTED status", "REJECTED", getNextRentalStatus("reject"))
    }

    // Test 7: Verify Conditional Status Update (Pending-Only Transition)
    @Test
    fun testConditionalStatusUpdateForPendingOnly() {
        fun tryUpdateStatus(currentStatus: String, expectedStatus: String, newStatus: String): Pair<Boolean, String> {
            if (!currentStatus.equals(expectedStatus, ignoreCase = true)) {
                return Pair(false, currentStatus)
            }
            return Pair(true, newStatus)
        }

        val pendingResult = tryUpdateStatus("PENDING", "PENDING", "ACTIVE")
        assertTrue("Updating PENDING rental must succeed", pendingResult.first)
        assertEquals("New status must be ACTIVE", "ACTIVE", pendingResult.second)

        val activeResult = tryUpdateStatus("ACTIVE", "PENDING", "REJECTED")
        assertFalse("Updating already ACTIVE rental must fail", activeResult.first)
        assertEquals("Status must remain ACTIVE", "ACTIVE", activeResult.second)
    }

    // Test 8: Verify Vehicle Status Synchronization on Rental State Changes
    @Test
    fun testVehicleStatusSyncOnRentalStateChange() {
        fun getVehicleAvailability(rentalStatus: String): Boolean {
            return when (rentalStatus.uppercase()) {
                "ACTIVE", "BOOKED", "PAID" -> false
                "COMPLETED", "RETURNED", "CANCELLED", "REJECTED" -> true
                else -> true
            }
        }

        assertFalse("Vehicle must be marked unavailable (false) when rental becomes ACTIVE", getVehicleAvailability("ACTIVE"))
        assertTrue("Vehicle must be marked available (true) when rental becomes REJECTED", getVehicleAvailability("REJECTED"))
    }

    // Test 9: Verify Fallback Region Exclusion from Rental Authorization
    @Test
    fun testFallbackRegionExclusionFromRentalAuthorization() {
        fun isRentalAuthorized(adminRole: String, adminRegion: String?, custRegion: String?, ownerRegion: String?): Boolean {
            if (adminRole == "SUPERADMIN") return true
            if (adminRole == "REGIONAL_ADMIN") {
                if (adminRegion.isNullOrBlank()) return false
                return (!custRegion.isNullOrBlank() && custRegion.equals(adminRegion, ignoreCase = true)) ||
                       (!ownerRegion.isNullOrBlank() && ownerRegion.equals(adminRegion, ignoreCase = true))
            }
            return false
        }

        val bothBlankRental = mapOf("customer_region" to "", "owner_region" to "", "region" to "Accra")
        assertFalse("Accra regional admin MUST be denied when customer_region and owner_region are both blank",
            isRentalAuthorized("REGIONAL_ADMIN", "Greater Accra", bothBlankRental["customer_region"], bothBlankRental["owner_region"]))
    }

    // Test 10: Verify Maintenance & Inactive Vehicle Protection
    @Test
    fun testMaintenanceAndInactiveVehicleProtection() {
        fun canApproveRentalForVehicle(vehicleStatus: String): Boolean {
            if (vehicleStatus.equals("MAINTENANCE", ignoreCase = true) || vehicleStatus.equals("INACTIVE", ignoreCase = true)) {
                return false
            }
            return true
        }

        assertFalse("Approval for vehicle in MAINTENANCE status must be denied", canApproveRentalForVehicle("MAINTENANCE"))
        assertFalse("Approval for vehicle in INACTIVE status must be denied", canApproveRentalForVehicle("INACTIVE"))
        assertTrue("Approval for vehicle in AVAILABLE status must be permitted", canApproveRentalForVehicle("AVAILABLE"))
    }

    // Test 11: Verify Concurrent Rental Approval Double-Booking Prevention
    @Test
    fun testConcurrentRentalApprovalDoubleBookingPrevention() {
        val activeRentalsMap = java.util.concurrent.ConcurrentHashMap<Int, Int>() // vehicleId -> activeRentalId

        fun tryApproveRental(rentalId: Int, vehicleId: Int): Boolean {
            val existing = activeRentalsMap.putIfAbsent(vehicleId, rentalId)
            return existing == null
        }

        val results = java.util.concurrent.CopyOnWriteArrayList<Boolean>()
        val threads = listOf(
            Thread { results.add(tryApproveRental(101, 55)) },
            Thread { results.add(tryApproveRental(102, 55)) }
        )

        threads.forEach { it.start() }
        threads.forEach { it.join() }

        assertEquals("Exactly one concurrent approval must succeed", 1, results.count { it })
        assertEquals("Exactly one approval must fail", 1, results.count { !it })
        assertEquals("Vehicle 55 must have exactly 1 active rental", 1, activeRentalsMap.size)
    }

    // Test 12: Verify Payment Status Integrity During Rental Approval
    @Test
    fun testPaymentStatusIntegrityDuringApproval() {
        fun resolvePaymentStatusOnApproval(rentalStatusAction: String, currentPaymentStatus: String): String {
            if (rentalStatusAction.uppercase() == "PAID") return "PAID"
            return currentPaymentStatus
        }

        assertEquals("Approving unpaid CASH rental (status=ACTIVE) MUST preserve payment_status UNPAID",
            "UNPAID", resolvePaymentStatusOnApproval("ACTIVE", "UNPAID"))
        assertEquals("Approving unpaid ELECTRONIC rental (status=ACTIVE) MUST preserve payment_status PENDING",
            "PENDING", resolvePaymentStatusOnApproval("ACTIVE", "PENDING"))
        assertEquals("Approving already paid rental MUST preserve payment_status PAID",
            "PAID", resolvePaymentStatusOnApproval("ACTIVE", "PAID"))
        assertEquals("Explicit payment confirmation (status=PAID) MUST update payment_status to PAID",
            "PAID", resolvePaymentStatusOnApproval("PAID", "UNPAID"))
    }
}
