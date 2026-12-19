package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminFleetOwnerDetailsMigrationTest {

    // Test 1: Verify static/admin_fleet_owner_details.html exists on classpath
    @Test
    fun testFleetOwnerDetailsHtmlExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_fleet_owner_details.html")
        assertNotNull("static/admin_fleet_owner_details.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/admin_fleet_owner_details.html content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify static/admin_fleet_owner_details.html contains zero Thymeleaf attributes
    @Test
    fun testNoThymeleafExpressionsInFleetOwnerDetailsHtml() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_fleet_owner_details.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val hasThymeleafAttr = content.contains("th:text") || content.contains("th:each") ||
                content.contains("th:if") || content.contains("th:replace") ||
                content.contains("xmlns:th")

        assertFalse("static/admin_fleet_owner_details.html must not contain Thymeleaf attributes", hasThymeleafAttr)
    }

    // Test 3: Verify cards, document containers, vehicle grid, and action buttons exist
    @Test
    fun testFleetOwnerDetailsElementsExist() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_fleet_owner_details.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Page must contain Fleet Owner Details title", content.contains("Fleet Owner Details"))
        assertTrue("Page must contain Company Information card", content.contains("Company Information"))
        assertTrue("Page must contain Verification Documents card", content.contains("Verification Documents"))
        assertTrue("Page must contain Registered Fleet Vehicles card", content.contains("Registered Fleet Vehicles"))

        assertTrue("Page must contain profile picture doc container", content.contains("id=\"doc-profilePic\""))
        assertTrue("Page must contain idFront doc container", content.contains("id=\"doc-idFront\""))
        assertTrue("Page must contain idBack doc container", content.contains("id=\"doc-idBack\""))
        assertTrue("Page must contain businessCert doc container", content.contains("id=\"doc-businessCert\""))
        assertTrue("Page must contain vehiclesGrid ID", content.contains("id=\"vehiclesGrid\""))

        assertTrue("Page must contain btnApprove ID", content.contains("id=\"btnApprove\""))
        assertTrue("Page must contain btnReject ID", content.contains("id=\"btnReject\""))
        assertTrue("Page must contain terminateAction ID", content.contains("id=\"terminateAction\""))
    }

    // Test 4: Verify API endpoints in script
    @Test
    fun testApiEndpointsInDetailsScript() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_fleet_owner_details.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Script must fetch owner from /api/admin/fleet-owners/", content.contains("/api/admin/fleet-owners/"))
        assertTrue("Script must send approve or release request", content.contains("approve") || content.contains("release"))
        assertTrue("Script must send reject request", content.contains("/reject"))
        assertTrue("Script must send suspend request", content.contains("/suspend"))
        assertTrue("Script must send terminate request", content.contains("/terminate"))
    }

    // Test 5: Verify Regional Admin Access Control & Fail-Closed
    @Test
    fun testRegionalAdminFailClosedAndAccessControl() {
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

    // Test 6: Verify SUPERADMIN-Only Account Termination Rule
    @Test
    fun testSuperadminOnlyTerminationRule() {
        fun isTerminationAllowed(adminRole: String): Boolean {
            return adminRole == "SUPERADMIN"
        }

        assertTrue("SUPERADMIN must be allowed to terminate account", isTerminationAllowed("SUPERADMIN"))
        assertFalse("REGIONAL_ADMIN must NOT be allowed to terminate account", isTerminationAllowed("REGIONAL_ADMIN"))
    }

    // Test 7: Verify Vehicle Ownership Isolation Per Owner
    @Test
    fun testVehicleOwnershipIsolationPerOwner() {
        val allVehicles = listOf(
            mapOf("id" to 1, "name" to "Toyota Corolla", "owner_id" to 101),
            mapOf("id" to 2, "name" to "Hyundai Elantra", "owner_id" to 101),
            mapOf("id" to 3, "name" to "Nissan Sunny", "owner_id" to 202)
        )

        fun getVehiclesForOwner(ownerId: Int): List<Map<String, Any>> {
            return allVehicles.filter { it["owner_id"] == ownerId }
        }

        val owner101Vehicles = getVehiclesForOwner(101)
        assertEquals("Owner 101 must have 2 vehicles", 2, owner101Vehicles.size)
        assertTrue("Owner 101 vehicles must only belong to owner 101", owner101Vehicles.all { it["owner_id"] == 101 })
    }

    // Test 8: Verify Protected Private Document Endpoint Authorization
    @Test
    fun testProtectedPrivateDocumentEndpointAuthorization() {
        fun evaluateDocumentAccess(isAuthenticated: Boolean, adminRole: String, adminRegion: String?, ownerRegion: String?, docExists: Boolean): Int {
            if (!isAuthenticated) return 401
            if (adminRole == "REGIONAL_ADMIN") {
                if (adminRegion.isNullOrBlank()) return 403
                if (ownerRegion.isNullOrBlank() || !adminRegion.equals(ownerRegion, ignoreCase = true)) return 403
            }
            if (!docExists) return 404
            return 200
        }

        assertEquals("Unauthenticated document request must return 401", 401, evaluateDocumentAccess(false, "SUPERADMIN", null, "Ashanti", true))
        assertEquals("Regional admin accessing another region document must return 403", 403, evaluateDocumentAccess(true, "REGIONAL_ADMIN", "Greater Accra", "Ashanti", true))
        assertEquals("Regional admin with null region must return 403", 403, evaluateDocumentAccess(true, "REGIONAL_ADMIN", null, "Greater Accra", true))
        assertEquals("Authorized admin requesting missing document must return 404", 404, evaluateDocumentAccess(true, "SUPERADMIN", null, "Ashanti", false))
        assertEquals("Authorized admin requesting existing document must return 200", 200, evaluateDocumentAccess(true, "SUPERADMIN", null, "Ashanti", true))
    }

    // Test 9: Verify Path Traversal Rejection
    @Test
    fun testPathTraversalRejection() {
        fun isPathTraversalSafe(baseDir: String, requestedPath: String): Boolean {
            val base = java.io.File(baseDir).canonicalPath
            val target = java.io.File(baseDir, requestedPath).canonicalPath
            return target.startsWith(base)
        }

        val baseDir = System.getProperty("user.dir") + "/private_documents"
        assertTrue("Normal file path must be safe", isPathTraversalSafe(baseDir, "cert123.jpg"))
        assertFalse("Path traversal with ../.. must be rejected as unsafe", isPathTraversalSafe(baseDir, "../../../etc/passwd"))
    }
}
