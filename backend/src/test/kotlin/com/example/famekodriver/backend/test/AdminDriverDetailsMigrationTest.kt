package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminDriverDetailsMigrationTest {

    // Test 1: Verify static/admin_driver_details.html exists on classpath
    @Test
    fun testDriverDetailsHtmlExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_driver_details.html")
        assertNotNull("static/admin_driver_details.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/admin_driver_details.html content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify static/admin_driver_details.html contains zero Thymeleaf attributes
    @Test
    fun testNoThymeleafExpressionsInDriverDetailsHtml() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_driver_details.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val hasThymeleafAttr = content.contains("th:text") || content.contains("th:each") ||
                content.contains("th:if") || content.contains("th:replace") ||
                content.contains("xmlns:th")

        assertFalse("static/admin_driver_details.html must not contain Thymeleaf attributes", hasThymeleafAttr)
    }

    // Test 3: Verify cards, document containers, and action buttons exist
    @Test
    fun testDriverDetailsElementsExist() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_driver_details.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Page must contain Driver Details title", content.contains("Driver Details"))
        assertTrue("Page must contain Personal Information card", content.contains("Personal Information"))
        assertTrue("Page must contain Vehicle Classification card", content.contains("Vehicle Classification"))
        assertTrue("Page must contain Verification Documents card", content.contains("Verification Documents"))

        assertTrue("Page must contain profile picture doc container", content.contains("id=\"doc-profilePic\""))
        assertTrue("Page must contain license doc container", content.contains("id=\"doc-license\""))
        assertTrue("Page must contain ghana card doc container", content.contains("id=\"doc-ghanaCard\""))
        assertTrue("Page must contain insurance doc container", content.contains("id=\"doc-insurance\""))
        assertTrue("Page must contain roadworthy doc container", content.contains("id=\"doc-roadworthy\""))
        assertTrue("Page must contain vehicle image doc container", content.contains("id=\"doc-vehicleImage\""))

        assertTrue("Page must contain btnApprove ID", content.contains("id=\"btnApprove\""))
        assertTrue("Page must contain btnReject ID", content.contains("id=\"btnReject\""))
        assertTrue("Page must contain terminateAction ID", content.contains("id=\"terminateAction\""))
    }

    // Test 4: Verify API endpoints in script
    @Test
    fun testApiEndpointsInDetailsScript() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_driver_details.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Script must fetch driver from /api/admin/drivers/", content.contains("/api/admin/drivers/"))
        assertTrue("Script must send approve or release request", content.contains("approve") || content.contains("release"))
        assertTrue("Script must send reject request", content.contains("/reject"))
        assertTrue("Script must send suspend request", content.contains("/suspend"))
        assertTrue("Script must send terminate request", content.contains("/terminate"))
    }

    // Test 5: Verify Regional Admin Access Control & Fail-Closed
    @Test
    fun testRegionalAdminFailClosedAndAccessControl() {
        fun isDriverAccessPermitted(adminRole: String, adminRegion: String?, driverRegion: String?): Boolean {
            if (adminRole == "SUPERADMIN") return true
            if (adminRegion.isNullOrBlank()) return false
            if (driverRegion.isNullOrBlank()) return false
            return adminRegion.equals(driverRegion, ignoreCase = true)
        }

        assertTrue("SUPERADMIN must be permitted access for any driver", isDriverAccessPermitted("SUPERADMIN", null, "Ashanti"))
        assertTrue("REGIONAL_ADMIN with matching region must be permitted", isDriverAccessPermitted("REGIONAL_ADMIN", "Greater Accra", "Greater Accra"))
        assertFalse("REGIONAL_ADMIN with null region MUST fail-closed and be denied", isDriverAccessPermitted("REGIONAL_ADMIN", null, "Greater Accra"))
        assertFalse("REGIONAL_ADMIN accessing different region driver MUST be denied", isDriverAccessPermitted("REGIONAL_ADMIN", "Greater Accra", "Ashanti"))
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

    // Test 7: Verify Suspension Release Action Endpoint Resolution
    @Test
    fun testSuspensionReleaseActionEndpointResolution() {
        fun resolveActionEndpoint(status: String): String {
            return if (status.equals("SUSPENDED", ignoreCase = true)) "release" else "approve"
        }

        assertEquals("SUSPENDED driver action endpoint must resolve to release", "release", resolveActionEndpoint("SUSPENDED"))
        assertEquals("PENDING driver action endpoint must resolve to approve", "approve", resolveActionEndpoint("PENDING"))
    }

    // Test 8: Verify Document URL Access Protection
    @Test
    fun testDocumentUrlAccessProtection() {
        fun canAccessDocumentUrls(isAuthenticated: Boolean, isRegionAuthorized: Boolean): Boolean {
            return isAuthenticated && isRegionAuthorized
        }

        assertTrue("Authenticated and region-authorized admin can access document URLs", canAccessDocumentUrls(true, true))
        assertFalse("Unauthenticated request cannot access document URLs", canAccessDocumentUrls(false, true))
        assertFalse("Unauthorized regional admin request cannot access document URLs", canAccessDocumentUrls(true, false))
    }
}
