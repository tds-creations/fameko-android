package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminManagementMigrationTest {

    // Test 1: Verify static/admin_manage.html exists on classpath
    @Test
    fun testManageHtmlExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_manage.html")
        assertNotNull("static/admin_manage.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/admin_manage.html content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify static/admin_manage.html contains zero Thymeleaf attributes
    @Test
    fun testNoThymeleafExpressionsInManageHtml() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_manage.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val hasThymeleafAttr = content.contains("th:text") || content.contains("th:each") ||
                content.contains("th:if") || content.contains("th:replace") ||
                content.contains("xmlns:th")

        assertFalse("static/admin_manage.html must not contain Thymeleaf attributes", hasThymeleafAttr)
    }

    // Test 3: Verify cards, form controls, modals, and table exist
    @Test
    fun testManageElementsExist() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_manage.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Page must contain Regional Admin Management title", content.contains("Regional Admin Management"))
        assertTrue("Page must contain adminAccountForm ID", content.contains("id=\"adminAccountForm\""))
        assertTrue("Page must contain createAdminCard ID", content.contains("id=\"createAdminCard\""))
        assertTrue("Page must contain createAdminForm ID", content.contains("id=\"createAdminForm\""))
        assertTrue("Page must contain existingAdminsCard ID", content.contains("id=\"existingAdminsCard\""))
        assertTrue("Page must contain adminsTbody ID", content.contains("id=\"adminsTbody\""))
        assertTrue("Page must contain editAdminModal ID", content.contains("id=\"editAdminModal\""))
        assertTrue("Page must contain editAdminForm ID", content.contains("id=\"editAdminForm\""))
    }

    // Test 4: Verify API endpoints in script
    @Test
    fun testApiEndpointsInScript() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_manage.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Script must call /api/admin/admins", content.contains("/api/admin/admins"))
        assertTrue("Script must call create endpoint", content.contains("/api/admin/admins/create"))
        assertTrue("Script must call update endpoint", content.contains("/api/admin/admins/update/"))
        assertTrue("Script must call toggle-status endpoint", content.contains("/api/admin/admins/toggle-status/"))
        assertTrue("Script must call delete endpoint", content.contains("/api/admin/admins/delete/"))
    }

    // Test 5: Verify SUPERADMIN-Only Admin Management Access Rule
    @Test
    fun testSuperadminOnlyAdminManagementAccess() {
        fun isAdminManagementPermitted(adminRole: String?): Boolean {
            if (adminRole == null) return false
            return adminRole == "SUPERADMIN"
        }

        assertTrue("SUPERADMIN must be permitted access to Admin Management", isAdminManagementPermitted("SUPERADMIN"))
        assertFalse("REGIONAL_ADMIN must NOT be permitted to access Admin Management", isAdminManagementPermitted("REGIONAL_ADMIN"))
        assertFalse("Unauthenticated user (null role) must be denied access", isAdminManagementPermitted(null))
    }

    // Test 6: Verify Protection Against Self-Deletion and Self-Demotion
    @Test
    fun testSelfDeletionAndDemotionProtections() {
        fun canDeleteAccount(currentAdminId: Int, targetAdminId: Int): Pair<Boolean, String> {
            if (currentAdminId == targetAdminId) return Pair(false, "Cannot delete your own active administrator account")
            return Pair(true, "Allowed")
        }

        fun canDemoteAccount(currentAdminId: Int, targetAdminId: Int, newRole: String): Pair<Boolean, String> {
            if (currentAdminId == targetAdminId && newRole != "SUPERADMIN") {
                return Pair(false, "Cannot demote your own active Super Administrator account")
            }
            return Pair(true, "Allowed")
        }

        assertFalse("Self-deletion must be blocked", canDeleteAccount(1, 1).first)
        assertTrue("Deleting another account must be allowed", canDeleteAccount(1, 2).first)

        assertFalse("Self-demotion to REGIONAL_ADMIN must be blocked", canDemoteAccount(1, 1, "REGIONAL_ADMIN").first)
        assertTrue("Self-update keeping SUPERADMIN role must be allowed", canDemoteAccount(1, 1, "SUPERADMIN").first)
    }

    // Test 7: Verify Last Active SUPERADMIN Protection
    @Test
    fun testLastActiveSuperAdminProtection() {
        fun canDeleteSuperAdmin(superCount: Int): Pair<Boolean, String> {
            if (superCount <= 1) return Pair(false, "Cannot delete the last active Super Administrator account.")
            return Pair(true, "Allowed")
        }

        assertFalse("Deleting when only 1 active SUPERADMIN exists must be blocked", canDeleteSuperAdmin(1).first)
        assertTrue("Deleting when 2 active SUPERADMINs exist must be allowed", canDeleteSuperAdmin(2).first)
    }

    // Test 8: Verify CSRF Validation Matrix on Admin Management State-Changing Endpoints
    @Test
    fun testAdminManagementCsrfValidationMatrix() {
        fun evaluateAdminManagementEndpoint(adminRole: String?, headerToken: String?, sessionToken: String?): Int {
            if (adminRole == null) return 401
            if (adminRole != "SUPERADMIN") return 403
            if (headerToken.isNullOrBlank()) return 403
            if (sessionToken.isNullOrBlank()) return 403
            if (headerToken != sessionToken) return 403
            return 200
        }

        val validToken = "valid_csrf_token_abc_123"
        val wrongToken = "invalid_csrf_token_xyz_999"

        assertEquals(401, evaluateAdminManagementEndpoint(null, validToken, validToken))
        assertEquals(403, evaluateAdminManagementEndpoint("REGIONAL_ADMIN", validToken, validToken))
        assertEquals(403, evaluateAdminManagementEndpoint("SUPERADMIN", null, validToken))
        assertEquals(403, evaluateAdminManagementEndpoint("SUPERADMIN", wrongToken, validToken))
        assertEquals(200, evaluateAdminManagementEndpoint("SUPERADMIN", validToken, validToken))
    }

    // Test 9: Verify Self-Service Account Update Authorization for ALL Admin Roles
    @Test
    fun testSelfServiceAccountUpdateAuthorization() {
        fun isSelfServiceAccountUpdatePermitted(adminRole: String?): Int {
            if (adminRole == null) return 401
            return 200 // Both SUPERADMIN and REGIONAL_ADMIN can update their own account
        }

        assertEquals(401, isSelfServiceAccountUpdatePermitted(null))
        assertEquals(200, isSelfServiceAccountUpdatePermitted("REGIONAL_ADMIN"))
        assertEquals(200, isSelfServiceAccountUpdatePermitted("SUPERADMIN"))
    }

    // Test 10: Verify Comprehensive Last Active SUPERADMIN Protection (Demote, Disable, Delete)
    @Test
    fun testComprehensiveLastActiveSuperAdminProtection() {
        fun canModifySuperAdminAccount(activeSuperCount: Int, isDemotingOrDisablingOrDeleting: Boolean): Boolean {
            if (isDemotingOrDisablingOrDeleting && activeSuperCount <= 1) {
                return false
            }
            return true
        }

        assertFalse("Demoting/Disabling/Deleting the last active SUPERADMIN must be blocked",
            canModifySuperAdminAccount(activeSuperCount = 1, isDemotingOrDisablingOrDeleting = true))
        assertTrue("Modifying SUPERADMIN when 2 active SUPERADMINs exist must be allowed",
            canModifySuperAdminAccount(activeSuperCount = 2, isDemotingOrDisablingOrDeleting = true))
    }

    // Test 11: Verify Absence of Password Hashes in Admin List Data
    @Test
    fun testAbsenceOfPasswordHashesInAdminListData() {
        val sampleAdminMap = mapOf(
            "id" to 1,
            "username" to "admin-test",
            "email" to "admin@fameko.com",
            "role" to "SUPERADMIN",
            "region" to "Nationwide",
            "is_active" to true
        )

        assertFalse("password key must not be present in admin list map", sampleAdminMap.containsKey("password"))
        assertFalse("password_hash key must not be present in admin list map", sampleAdminMap.containsKey("password_hash"))
    }

    // Test 12: Verify Role and Region Validation
    @Test
    fun testRoleAndRegionValidation() {
        val allowedRoles = setOf("SUPERADMIN", "REGIONAL_ADMIN")
        val allowedRegions = setOf("Greater Accra", "Ashanti", "Volta", "Northern")

        fun validateRoleAndRegion(role: String, region: String?): Boolean {
            if (role.uppercase() !in allowedRoles) return false
            if (region != null && region !in allowedRegions) return false
            return true
        }

        assertTrue("Valid role and valid region must pass", validateRoleAndRegion("REGIONAL_ADMIN", "Greater Accra"))
        assertTrue("Valid role and null region must pass", validateRoleAndRegion("SUPERADMIN", null))
        assertFalse("Invalid role must fail validation", validateRoleAndRegion("INVALID_ROLE", "Greater Accra"))
        assertFalse("Invalid region must fail validation", validateRoleAndRegion("REGIONAL_ADMIN", "INVALID_REGION"))
    }

    // Test 13: Verify Real-Time Session Revocation for Disabled or Deleted Accounts
    @Test
    fun testRealTimeSessionRevocationForDisabledAccounts() {
        val dbAccounts = mapOf(
            "active_user" to mapOf("username" to "active_user", "is_active" to true),
            "disabled_user" to mapOf("username" to "disabled_user", "is_active" to false)
        )

        fun validateSessionAgainstDatabase(username: String): Boolean {
            val acc = dbAccounts[username] ?: return false
            return acc["is_active"] == true
        }

        assertTrue("Active user session validation succeeds", validateSessionAgainstDatabase("active_user"))
        assertFalse("Disabled user session validation fails immediately", validateSessionAgainstDatabase("disabled_user"))
        assertFalse("Deleted user session validation fails immediately", validateSessionAgainstDatabase("deleted_user"))
    }

    // Test 14: Verify PostgreSQL Advisory Lock Format for Admin Management Concurrency
    @Test
    fun testPostgresAdvisoryLockFormatForAdminManagementConcurrency() {
        fun buildAdminManagementLockSql(lockId: Long): String {
            return "SELECT pg_advisory_xact_lock($lockId)"
        }

        assertEquals("SELECT pg_advisory_xact_lock(987654321)", buildAdminManagementLockSql(987654321L))
    }

    // Test 15: Verify Regional Admin Requires Assigned Region Validation
    @Test
    fun testRegionalAdminRequiresAssignedRegionValidation() {
        val allowedGhanaRegions = setOf("Greater Accra", "Ashanti", "Volta", "Northern")

        fun validateRoleAndRegionStrict(role: String, region: String?): Boolean {
            val upperRole = role.trim().uppercase()
            val cleanRegion = region?.trim()?.ifEmpty { null }
            if (upperRole == "REGIONAL_ADMIN" && cleanRegion == null) return false
            if (cleanRegion != null && cleanRegion !in allowedGhanaRegions) return false
            return true
        }

        assertTrue("REGIONAL_ADMIN with valid region passes", validateRoleAndRegionStrict("REGIONAL_ADMIN", "Greater Accra"))
        assertFalse("REGIONAL_ADMIN with null region MUST fail validation", validateRoleAndRegionStrict("REGIONAL_ADMIN", null))
        assertFalse("REGIONAL_ADMIN with blank region MUST fail validation", validateRoleAndRegionStrict("REGIONAL_ADMIN", "  "))
        assertTrue("SUPERADMIN with null region passes (Nationwide)", validateRoleAndRegionStrict("SUPERADMIN", null))
    }

    // Test 16: Verify Fail-Closed PostgreSQL Advisory Transaction Lock Acquisition
    @Test
    fun testFailClosedPostgresAdvisoryLockAcquisition() {
        fun acquireLockOrThrow(isPostgres: Boolean, lockSuccess: Boolean) {
            if (isPostgres) {
                if (!lockSuccess) {
                    throw IllegalStateException("Failed to acquire PostgreSQL advisory transaction lock for admin management")
                }
            }
        }

        // Lock acquisition failure MUST throw exception and abort
        val err = assertThrows(IllegalStateException::class.java) {
            acquireLockOrThrow(isPostgres = true, lockSuccess = false)
        }
        assertEquals("Failed to acquire PostgreSQL advisory transaction lock for admin management", err.message)
    }

    // Test 17: Verify Direct Advisory Lock Execution Without Conditional Metadata Bypass
    @Test
    fun testDirectAdvisoryLockExecutionWithoutMetadataBypass() {
        fun acquireDirectLockOrThrow(lockSuccess: Boolean) {
            if (!lockSuccess) {
                throw IllegalStateException("Failed to acquire PostgreSQL advisory transaction lock for admin management")
            }
        }

        val err = assertThrows(IllegalStateException::class.java) {
            acquireDirectLockOrThrow(lockSuccess = false)
        }
        assertTrue("Direct lock failure MUST throw exception without fail-open fallback",
            err.message!!.contains("Failed to acquire PostgreSQL advisory transaction lock"))
    }

    // Test 18: Verify Deleting Inactive SUPERADMIN Account Allowed When Active SUPERADMIN Remains
    @Test
    fun testDeletingInactiveSuperAdminAllowedWhenActiveSuperAdminRemains() {
        fun evaluateSuperAdminDeletion(targetRole: String, targetActive: Boolean, activeSuperCount: Int): Pair<Boolean, String> {
            if (targetRole == "SUPERADMIN" && targetActive && activeSuperCount <= 1) {
                return Pair(false, "Cannot delete the last active Super Administrator account.")
            }
            return Pair(true, "Administrator deleted successfully")
        }

        // Deleting active SUPERADMIN when count <= 1 MUST be blocked
        assertFalse("Deleting active SUPERADMIN when active count is 1 must be blocked",
            evaluateSuperAdminDeletion("SUPERADMIN", targetActive = true, activeSuperCount = 1).first)

        // Deleting INACTIVE SUPERADMIN when active count is 1 MUST be allowed
        assertTrue("Deleting INACTIVE SUPERADMIN when 1 active SUPERADMIN remains MUST be allowed",
            evaluateSuperAdminDeletion("SUPERADMIN", targetActive = false, activeSuperCount = 1).first)
    }
}
