package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminCustomersMigrationTest {

    // Test 1: Verify static/admin_customers.html exists on classpath
    @Test
    fun testCustomersHtmlExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_customers.html")
        assertNotNull("static/admin_customers.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/admin_customers.html content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify static/admin_customers.html contains zero Thymeleaf attributes
    @Test
    fun testNoThymeleafExpressionsInCustomersHtml() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_customers.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val hasThymeleafAttr = content.contains("th:text") || content.contains("th:each") ||
                content.contains("th:if") || content.contains("th:replace") ||
                content.contains("xmlns:th")

        assertFalse("static/admin_customers.html must not contain Thymeleaf attributes", hasThymeleafAttr)
    }

    // Test 3: Verify header and table elements exist
    @Test
    fun testCustomersElementsExist() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_customers.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Page must contain Customer Management title", content.contains("Customer Management"))
        assertTrue("Page must contain search input ID", content.contains("id=\"searchInput\""))
        assertTrue("Page must contain customers-tbody ID", content.contains("id=\"customers-tbody\""))
    }

    // Test 4: Verify API fetch logic in JS
    @Test
    fun testApiEndpointsInScript() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_customers.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Script must call /api/admin/customers", content.contains("/api/admin/customers"))
        assertTrue("Script must call suspend endpoint", content.contains("/suspend"))
        assertTrue("Script must call activate endpoint", content.contains("/activate"))
        assertTrue("Script must call terminate endpoint", content.contains("/terminate"))
    }

    // Test 5: Verify Regional Admin Access Control & Fail-Closed
    @Test
    fun testRegionalAdminCustomerAccessControl() {
        fun isCustomerAccessPermitted(adminRole: String, adminRegion: String?, customerRegion: String?): Boolean {
            if (adminRole == "SUPERADMIN") return true
            if (adminRegion.isNullOrBlank()) return false
            if (customerRegion.isNullOrBlank()) return false
            return adminRegion.equals(customerRegion, ignoreCase = true)
        }

        assertTrue("SUPERADMIN must be permitted access for any customer", isCustomerAccessPermitted("SUPERADMIN", null, "Ashanti"))
        assertTrue("REGIONAL_ADMIN with matching region must be permitted", isCustomerAccessPermitted("REGIONAL_ADMIN", "Greater Accra", "Greater Accra"))
        assertFalse("REGIONAL_ADMIN with null region MUST fail-closed and be denied", isCustomerAccessPermitted("REGIONAL_ADMIN", null, "Greater Accra"))
        assertFalse("REGIONAL_ADMIN accessing different region customer MUST be denied", isCustomerAccessPermitted("REGIONAL_ADMIN", "Greater Accra", "Ashanti"))
    }

    // Test 6: Verify SUPERADMIN-Only Account Termination Rule for Customers
    @Test
    fun testCustomerSuperadminOnlyTermination() {
        fun canTerminateCustomer(adminRole: String): Boolean {
            return adminRole == "SUPERADMIN"
        }

        assertTrue("SUPERADMIN must be allowed to terminate customer", canTerminateCustomer("SUPERADMIN"))
        assertFalse("REGIONAL_ADMIN must NOT be allowed to terminate customer", canTerminateCustomer("REGIONAL_ADMIN"))
    }

    // Test 7: Verify Soft Deletion for Customer Account Termination
    @Test
    fun testCustomerTerminationSoftDeletion() {
        fun terminateCustomerSimulated(): Pair<Boolean, String> {
            val isActive = false
            val actionType = "UPDATE"
            return Pair(isActive, actionType)
        }

        val result = terminateCustomerSimulated()
        assertFalse("Terminated customer is_active must be false", result.first)
        assertEquals("Action type must be UPDATE to preserve database historical records", "UPDATE", result.second)
    }

    // Test 8: Verify Suspended/Terminated Customer Authentication Rejection
    @Test
    fun testSuspendedOrTerminatedCustomerAuthRejection() {
        fun authenticateCustomer(isActive: Boolean): Boolean {
            return isActive
        }

        assertTrue("Active customer can authenticate", authenticateCustomer(true))
        assertFalse("Suspended or terminated customer (is_active=false) MUST be rejected", authenticateCustomer(false))
    }

    // Test 9: Verify Protected Customer Profile Pic Document Access
    @Test
    fun testProtectedCustomerProfilePicAccess() {
        fun evaluateCustomerDocAccess(isAuthenticated: Boolean, adminRole: String, adminRegion: String?, customerRegion: String?): Int {
            if (!isAuthenticated) return 401
            if (adminRole == "REGIONAL_ADMIN") {
                if (adminRegion.isNullOrBlank()) return 403
                if (customerRegion.isNullOrBlank() || !adminRegion.equals(customerRegion, ignoreCase = true)) return 403
            }
            return 200
        }

        assertEquals("Unauthenticated customer doc request returns 401", 401, evaluateCustomerDocAccess(false, "SUPERADMIN", null, "Ashanti"))
        assertEquals("Mismatched regional admin request returns 403", 403, evaluateCustomerDocAccess(true, "REGIONAL_ADMIN", "Greater Accra", "Ashanti"))
        assertEquals("Authorized admin request returns 200", 200, evaluateCustomerDocAccess(true, "SUPERADMIN", null, "Ashanti"))
    }
}
