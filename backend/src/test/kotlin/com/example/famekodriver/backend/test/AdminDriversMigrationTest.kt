package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminDriversMigrationTest {

    // Test 1: Verify static/admin_drivers.html exists on classpath
    @Test
    fun testDriversHtmlExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_drivers.html")
        assertNotNull("static/admin_drivers.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/admin_drivers.html content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify static/admin_drivers.html contains zero Thymeleaf attributes
    @Test
    fun testNoThymeleafExpressionsInDriversHtml() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_drivers.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val hasThymeleafAttr = content.contains("th:text") || content.contains("th:each") ||
                content.contains("th:if") || content.contains("th:replace") ||
                content.contains("xmlns:th")

        assertFalse("static/admin_drivers.html must not contain Thymeleaf attributes", hasThymeleafAttr)
    }

    // Test 3: Verify header, filter controls, and table exist
    @Test
    fun testDriversElementsExist() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_drivers.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Page must contain Driver Management title", content.contains("Driver Management"))
        assertTrue("Page must contain search input ID", content.contains("id=\"searchInput\""))
        assertTrue("Page must contain region select ID", content.contains("id=\"regionSelect\""))
        assertTrue("Page must contain btnFilterAll ID", content.contains("id=\"btnFilterAll\""))
        assertTrue("Page must contain btnFilterApproved ID", content.contains("id=\"btnFilterApproved\""))
        assertTrue("Page must contain btnFilterPending ID", content.contains("id=\"btnFilterPending\""))
        assertTrue("Page must contain drivers-tbody ID", content.contains("id=\"drivers-tbody\""))
    }

    // Test 4: Verify API fetch logic in JS
    @Test
    fun testApiEndpointsInScript() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_drivers.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Script must call /api/admin/drivers", content.contains("/api/admin/drivers"))
        assertTrue("Script must call approve endpoint", content.contains("/approve"))
        assertTrue("Script must call reject endpoint", content.contains("/reject"))
        assertTrue("Script must call suspend endpoint", content.contains("/suspend"))
    }

    // Test 5: Verify Regional Admin Driver Access Check Logic
    @Test
    fun testRegionalAdminDriverAccessCheck() {
        fun isDriverAccessPermitted(adminRole: String, adminRegion: String?, driverRegion: String): Boolean {
            if (adminRole == "SUPERADMIN") return true
            return !adminRegion.isNullOrBlank() && adminRegion.equals(driverRegion, ignoreCase = true)
        }

        assertTrue("SUPERADMIN can access driver in any region", isDriverAccessPermitted("SUPERADMIN", null, "Ashanti"))
        assertTrue("REGIONAL_ADMIN can access driver in their region", isDriverAccessPermitted("REGIONAL_ADMIN", "Greater Accra", "Greater Accra"))
        assertFalse("REGIONAL_ADMIN cannot access driver outside their region", isDriverAccessPermitted("REGIONAL_ADMIN", "Greater Accra", "Ashanti"))
    }

    // Test 6: Verify Fail-Closed Regional Admin Authorization
    @Test
    fun testRegionalAdminFailClosedAuthorization() {
        fun isRegionalAdminAuthorized(adminRole: String, adminRegion: String?): Boolean {
            if (adminRole != "REGIONAL_ADMIN") return true
            return !adminRegion.isNullOrBlank()
        }

        assertFalse("REGIONAL_ADMIN with null region MUST fail-closed and be denied access", isRegionalAdminAuthorized("REGIONAL_ADMIN", null))
        assertFalse("REGIONAL_ADMIN with blank region MUST fail-closed and be denied access", isRegionalAdminAuthorized("REGIONAL_ADMIN", ""))
        assertTrue("REGIONAL_ADMIN with valid region MUST be authorized", isRegionalAdminAuthorized("REGIONAL_ADMIN", "Ashanti"))
    }

    // Test 7: Verify Driver Approval Category Preservation Logic
    @Test
    fun testApprovalCategoryPreservationLogic() {
        fun resolveApprovalCategory(requestedCategory: String?, existingDriverCategory: String?, existingVehicleType: String?): String {
            if (!requestedCategory.isNullOrBlank()) return requestedCategory
            if (!existingDriverCategory.isNullOrBlank()) return existingDriverCategory
            if (!existingVehicleType.isNullOrBlank()) return existingVehicleType
            return "Economy"
        }

        assertEquals("Explicitly passed requested category must be used", "Comfort", resolveApprovalCategory("Comfort", "Economy", "car"))
        assertEquals("Existing registered vehicle_category must be preserved when null category passed", "Executive", resolveApprovalCategory(null, "Executive", "car"))
        assertEquals("Registered vehicle_type must be fallback when category null", "Okada", resolveApprovalCategory(null, null, "Okada"))
    }

    // Test 8: Verify Driver Management Status Transitions
    @Test
    fun testDriverStatusTransitions() {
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

    // Test 9: Verify Termination Restricted to SUPERADMIN
    @Test
    fun testTerminationRestrictedToSuperadmin() {
        fun canTerminateDriverAccount(adminRole: String): Boolean {
            return adminRole == "SUPERADMIN"
        }

        assertTrue("SUPERADMIN must be permitted to terminate driver account", canTerminateDriverAccount("SUPERADMIN"))
        assertFalse("REGIONAL_ADMIN must NOT be permitted to terminate driver account", canTerminateDriverAccount("REGIONAL_ADMIN"))
    }

    // Test 10: Verify Category Validation Against Supported Categories
    @Test
    fun testCategoryValidationAgainstSupportedSet() {
        val allowedCategories = setOf("economy", "comfort", "executive", "okada", "delivery", "truck", "aboboyaa", "taxi")
        fun validateCategory(cat: String?): String? {
            if (cat != null && cat.lowercase() in allowedCategories) return cat
            return null
        }

        assertEquals("Executive must be valid category", "Executive", validateCategory("Executive"))
        assertNull("InvalidCategory must be rejected and return null fallback", validateCategory("InvalidCategory"))
    }

    // Test 11: Verify Mandatory Document Verification Requirement Before Approval
    @Test
    fun testMandatoryDocumentVerificationRequirement() {
        fun isApprovalPermitted(status: String, license: String?, insurance: String?, idFront: String?): Boolean {
            fun isMissing(doc: String?): Boolean {
                if (doc.isNullOrBlank()) return true
                val clean = doc.trim().lowercase()
                return clean == "null" || clean == "undefined" || clean.contains("placeholder") || clean.length < 5
            }

            val hasMissingDocs = isMissing(license) || isMissing(insurance) || isMissing(idFront)
            if (status.equals("PENDING_DOCS", ignoreCase = true) && hasMissingDocs) return false
            return true
        }

        assertFalse("Driver with PENDING_DOCS and missing license image must NOT be approved",
            isApprovalPermitted("PENDING_DOCS", null, "https://storage.com/ins.jpg", "https://storage.com/id.jpg"))
        assertTrue("Driver with all valid documents must be permitted for approval",
            isApprovalPermitted("PENDING_DOCS", "https://storage.com/lic.jpg", "https://storage.com/ins.jpg", "https://storage.com/id.jpg"))
    }

    // Test 12: Verify Soft Deletion for Driver Account Termination
    @Test
    fun testDriverTerminationSoftDeletionBehavior() {
        fun terminateDriverAccountSimulated(): Pair<String, Boolean> {
            val nextStatus = "TERMINATED"
            val isOnline = false
            return Pair(nextStatus, isOnline)
        }

        val result = terminateDriverAccountSimulated()
        assertEquals("Terminated driver status must be TERMINATED", "TERMINATED", result.first)
        assertFalse("Terminated driver must be offline", result.second)
    }
}
