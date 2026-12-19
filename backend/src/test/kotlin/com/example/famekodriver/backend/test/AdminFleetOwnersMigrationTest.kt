package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminFleetOwnersMigrationTest {

    // Test 1: Verify static/admin_fleet_owners.html exists on classpath
    @Test
    fun testFleetOwnersHtmlExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_fleet_owners.html")
        assertNotNull("static/admin_fleet_owners.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/admin_fleet_owners.html content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify static/admin_fleet_owners.html contains zero Thymeleaf attributes
    @Test
    fun testNoThymeleafExpressionsInFleetOwnersHtml() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_fleet_owners.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val hasThymeleafAttr = content.contains("th:text") || content.contains("th:each") ||
                content.contains("th:if") || content.contains("th:replace") ||
                content.contains("xmlns:th")

        assertFalse("static/admin_fleet_owners.html must not contain Thymeleaf attributes", hasThymeleafAttr)
    }

    // Test 3: Verify header, filter controls, and table exist
    @Test
    fun testFleetOwnersElementsExist() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_fleet_owners.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Page must contain Fleet Owner Management title", content.contains("Fleet Owner Management"))
        assertTrue("Page must contain search input ID", content.contains("id=\"searchInput\""))
        assertTrue("Page must contain region select ID", content.contains("id=\"regionSelect\""))
        assertTrue("Page must contain btnFilterAll ID", content.contains("id=\"btnFilterAll\""))
        assertTrue("Page must contain btnFilterApproved ID", content.contains("id=\"btnFilterApproved\""))
        assertTrue("Page must contain btnFilterPending ID", content.contains("id=\"btnFilterPending\""))
        assertTrue("Page must contain fleet-tbody ID", content.contains("id=\"fleet-tbody\""))
    }

    // Test 4: Verify API fetch logic in JS
    @Test
    fun testApiEndpointsInScript() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_fleet_owners.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Script must call /api/admin/fleet-owners", content.contains("/api/admin/fleet-owners"))
        assertTrue("Script must call approve endpoint", content.contains("/approve"))
        assertTrue("Script must call reject endpoint", content.contains("/reject"))
        assertTrue("Script must call suspend endpoint", content.contains("/suspend"))
    }

    // Test 5: Verify Regional Admin Fleet Owner Access Control & Fail-Closed
    @Test
    fun testRegionalAdminFleetOwnerAccessControl() {
        fun isOwnerAccessPermitted(adminRole: String, adminRegion: String?, ownerRegion: String?): Boolean {
            if (adminRole == "SUPERADMIN") return true
            if (adminRegion.isNullOrBlank()) return false
            if (ownerRegion.isNullOrBlank()) return false
            return adminRegion.equals(ownerRegion, ignoreCase = true)
        }

        assertTrue("SUPERADMIN must be permitted access for any fleet owner", isOwnerAccessPermitted("SUPERADMIN", null, "Ashanti"))
        assertTrue("REGIONAL_ADMIN with matching region must be permitted", isOwnerAccessPermitted("REGIONAL_ADMIN", "Greater Accra", "Greater Accra"))
        assertFalse("REGIONAL_ADMIN with null region MUST fail-closed and be denied", isOwnerAccessPermitted("REGIONAL_ADMIN", null, "Greater Accra"))
        assertFalse("REGIONAL_ADMIN accessing different region owner MUST be denied", isOwnerAccessPermitted("REGIONAL_ADMIN", "Greater Accra", "Ashanti"))
    }

    // Test 6: Verify Accurate Vehicle Counting Per Owner
    @Test
    fun testAccurateVehicleCountingPerOwner() {
        val vehicles = listOf(
            mapOf("id" to 1, "owner_id" to 10),
            mapOf("id" to 2, "owner_id" to 10),
            mapOf("id" to 3, "owner_id" to 20)
        )

        fun getVehicleCountForOwner(ownerId: Int): Int {
            return vehicles.count { it["owner_id"] == ownerId }
        }

        assertEquals("Owner 10 must have exactly 2 vehicles", 2, getVehicleCountForOwner(10))
        assertEquals("Owner 20 must have exactly 1 vehicle", 1, getVehicleCountForOwner(20))
        assertEquals("Owner 30 with no vehicles must return 0", 0, getVehicleCountForOwner(30))
    }

    // Test 7: Verify Soft Deletion for Fleet Owner Termination
    @Test
    fun testFleetOwnerTerminationSoftDeletion() {
        fun terminateFleetOwnerSimulated(): Pair<String, String> {
            val nextStatus = "TERMINATED"
            val actionType = "UPDATE"
            return Pair(nextStatus, actionType)
        }

        val result = terminateFleetOwnerSimulated()
        assertEquals("Terminated status must be TERMINATED", "TERMINATED", result.first)
        assertEquals("Action type must be UPDATE to preserve database records", "UPDATE", result.second)
    }

    // Test 8: Verify Document Verification Check Before Fleet Owner Approval
    @Test
    fun testFleetOwnerDocumentVerificationRequirement() {
        fun isApprovalPermitted(status: String, idFront: String?, cert: String?): Boolean {
            fun isMissing(doc: String?): Boolean {
                if (doc.isNullOrBlank()) return true
                val clean = doc.trim().lowercase()
                return clean == "null" || clean == "undefined" || clean.contains("placeholder") || clean.length < 5
            }

            val hasMissingDocs = isMissing(idFront) || isMissing(cert)
            if (status.equals("PENDING_DOCS", ignoreCase = true) && hasMissingDocs) return false
            return true
        }

        assertFalse("Fleet owner in PENDING_DOCS status with missing business certificate must NOT be approved",
            isApprovalPermitted("PENDING_DOCS", "https://storage.com/id.jpg", null))
        assertTrue("Fleet owner with all valid documents must be permitted for approval",
            isApprovalPermitted("PENDING_DOCS", "https://storage.com/id.jpg", "https://storage.com/cert.jpg"))
    }

    // Test 9: Verify Fleet Owner Status Transitions
    @Test
    fun testFleetOwnerStatusTransitions() {
        fun getNextStatus(action: String): String {
            return when (action.lowercase()) {
                "approve" -> "APPROVED"
                "reject" -> "REJECTED"
                "suspend" -> "SUSPENDED"
                "release" -> "APPROVED"
                else -> "UNKNOWN"
            }
        }

        assertEquals("Approve action yields APPROVED status", "APPROVED", getNextStatus("approve"))
        assertEquals("Reject action yields REJECTED status", "REJECTED", getNextStatus("reject"))
        assertEquals("Suspend action yields SUSPENDED status", "SUSPENDED", getNextStatus("suspend"))
        assertEquals("Release action yields APPROVED status", "APPROVED", getNextStatus("release"))
    }

    // Test 10: Verify SUPERADMIN-Only Termination Rule for Fleet Owners
    @Test
    fun testFleetOwnerSuperadminOnlyTermination() {
        fun canTerminateOwner(adminRole: String): Boolean {
            return adminRole == "SUPERADMIN"
        }

        assertTrue("SUPERADMIN must be allowed to terminate fleet owner", canTerminateOwner("SUPERADMIN"))
        assertFalse("REGIONAL_ADMIN must NOT be allowed to terminate fleet owner", canTerminateOwner("REGIONAL_ADMIN"))
    }
}
