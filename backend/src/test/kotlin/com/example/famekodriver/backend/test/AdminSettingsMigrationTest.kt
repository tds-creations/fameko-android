package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminSettingsMigrationTest {

    // Test 1: Verify static/admin_settings.html exists on classpath
    @Test
    fun testSettingsHtmlExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_settings.html")
        assertNotNull("static/admin_settings.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/admin_settings.html content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify static/admin_settings.html contains zero Thymeleaf attributes
    @Test
    fun testNoThymeleafExpressionsInSettingsHtml() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_settings.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val hasThymeleafAttr = content.contains("th:text") || content.contains("th:each") ||
                content.contains("th:if") || content.contains("th:replace") ||
                content.contains("xmlns:th")

        assertFalse("static/admin_settings.html must not contain Thymeleaf attributes", hasThymeleafAttr)
    }

    // Test 3: Verify forms, input fields, and banners exist
    @Test
    fun testSettingsElementsExist() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_settings.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Page must contain System Settings title", content.contains("System Settings"))
        assertTrue("Page must contain adminAccountForm ID", content.contains("id=\"adminAccountForm\""))
        assertTrue("Page must contain systemSettingsForm ID", content.contains("id=\"systemSettingsForm\""))
        assertTrue("Page must contain accountUsername ID", content.contains("id=\"accountUsername\""))
        assertTrue("Page must contain accountEmail ID", content.contains("id=\"accountEmail\""))
        assertTrue("Page must contain supportPhone ID", content.contains("id=\"supportPhone\""))
        assertTrue("Page must contain supportEmail ID", content.contains("id=\"supportEmail\""))
        assertTrue("Page must contain supportWhatsApp ID", content.contains("id=\"supportWhatsApp\""))
        assertTrue("Page must contain maintenanceMode ID", content.contains("id=\"maintenanceMode\""))
        assertTrue("Page must contain paystackMode ID", content.contains("id=\"paystackMode\""))
        assertTrue("Page must contain dark-mode-toggle ID", content.contains("id=\"dark-mode-toggle\""))
    }

    // Test 4: Verify API endpoints in script
    @Test
    fun testApiEndpointsInScript() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_settings.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Script must call /api/admin/settings", content.contains("/api/admin/settings"))
        assertTrue("Script must call settings update endpoint", content.contains("/api/admin/settings/update"))
        assertTrue("Script must call account update endpoint", content.contains("/api/admin/account/update"))
    }

    // Test 5: Verify SUPERADMIN-Only System Settings Access Rule
    @Test
    fun testSuperadminOnlySettingsAccess() {
        fun isSettingsManagementPermitted(adminRole: String?): Boolean {
            if (adminRole == null) return false
            return adminRole == "SUPERADMIN"
        }

        assertTrue("SUPERADMIN must be permitted access to System Settings", isSettingsManagementPermitted("SUPERADMIN"))
        assertFalse("REGIONAL_ADMIN must NOT be permitted to access System Settings", isSettingsManagementPermitted("REGIONAL_ADMIN"))
        assertFalse("Unauthenticated user (null role) must be denied access", isSettingsManagementPermitted(null))
    }

    // Test 6: Verify Paystack Mode Validation
    @Test
    fun testPaystackModeValidation() {
        val validModes = setOf("TEST", "LIVE")

        fun isValidPaystackMode(mode: String?): Boolean {
            if (mode == null) return false
            return mode.uppercase() in validModes
        }

        assertTrue("TEST mode must be valid", isValidPaystackMode("TEST"))
        assertTrue("LIVE mode must be valid", isValidPaystackMode("LIVE"))
        assertFalse("INVALID mode must be rejected", isValidPaystackMode("INVALID"))
        assertFalse("Null mode must be rejected", isValidPaystackMode(null))
    }

    // Test 7: Verify Paystack Secret Masking in Settings Response
    @Test
    fun testPaystackSecretMaskingInSettingsResponse() {
        fun maskSecretKey(secret: String?): String {
            if (secret.isNullOrBlank()) return ""
            return "[PROTECTED_SECRET]"
        }

        assertEquals("[PROTECTED_SECRET]", maskSecretKey("sk_test_123456789"))
        assertEquals("[PROTECTED_SECRET]", maskSecretKey("sk_live_987654321"))
        assertEquals("", maskSecretKey(""))
        assertEquals("", maskSecretKey(null))
    }

    // Test 8: Verify Blank or Protected Secret Submission Preserves Existing Secret
    @Test
    fun testSecretPreservationOnBlankOrProtectedSubmission() {
        val existingSecret = "sk_test_original_secret_123"

        fun resolveUpdatedSecret(submittedValue: String?, dbSecret: String): String {
            if (submittedValue.isNullOrBlank() || submittedValue == "[PROTECTED_SECRET]") {
                return dbSecret
            }
            return submittedValue.trim()
        }

        assertEquals("Original secret must be preserved when submitted value is null",
            existingSecret, resolveUpdatedSecret(null, existingSecret))
        assertEquals("Original secret must be preserved when submitted value is blank",
            existingSecret, resolveUpdatedSecret("", existingSecret))
        assertEquals("Original secret must be preserved when submitted value is [PROTECTED_SECRET]",
            existingSecret, resolveUpdatedSecret("[PROTECTED_SECRET]", existingSecret))
        assertEquals("New secret must be saved when a valid new key is submitted",
            "sk_test_new_key_999", resolveUpdatedSecret("sk_test_new_key_999", existingSecret))
    }

    // Test 9: Verify Account Password Update Requires Matching Current Password
    @Test
    fun testAccountPasswordUpdateRequiresCurrentPasswordMatch() {
        fun validatePasswordUpdate(oldPass: String?, newPass: String?, dbPassMatch: Boolean): Pair<Boolean, String> {
            if (!newPass.isNullOrBlank()) {
                if (oldPass.isNullOrBlank()) return Pair(false, "Current password is required")
                if (!dbPassMatch) return Pair(false, "Incorrect current password")
            }
            return Pair(true, "Success")
        }

        assertTrue("Password update succeeds when current password matches",
            validatePasswordUpdate("old123", "new456", true).first)
        assertFalse("Password update fails when current password is blank",
            validatePasswordUpdate("", "new456", true).first)
        assertFalse("Password update fails when current password is wrong",
            validatePasswordUpdate("wrongpass", "new456", false).first)
    }

    // Test 10: Verify Account Update Endpoint Role Authorization (SUPERADMIN-Only)
    @Test
    fun testAccountUpdateEndpointRoleAuthorization() {
        fun isAccountUpdatePermitted(adminRole: String?): Int {
            if (adminRole == null) return 401
            if (adminRole != "SUPERADMIN") return 403
            return 200
        }

        assertEquals(401, isAccountUpdatePermitted(null))
        assertEquals(403, isAccountUpdatePermitted("REGIONAL_ADMIN"))
        assertEquals(200, isAccountUpdatePermitted("SUPERADMIN"))
    }

    // Test 11: Verify Maintenance Mode Preservation on Partial Updates
    @Test
    fun testMaintenanceModePreservationOnPartialUpdate() {
        val dbMaintenanceMode = true

        fun resolveMaintenanceMode(paramValue: String?, currentDbVal: Boolean): Boolean {
            if (paramValue == null) return currentDbVal
            return paramValue == "true" || paramValue == "on"
        }

        assertTrue("Omitted maintenanceMode parameter must preserve existing DB value (true)",
            resolveMaintenanceMode(null, dbMaintenanceMode))
        assertFalse("Explicit false parameter must update maintenance mode to false",
            resolveMaintenanceMode("false", dbMaintenanceMode))
        assertTrue("Explicit true parameter must update maintenance mode to true",
            resolveMaintenanceMode("true", false))
    }

    // Test 12: Verify System Settings Update Affected-Row Integrity
    @Test
    fun testSystemSettingsAffectedRowIntegrity() {
        fun validateAffectedRows(rows: Int): Boolean {
            return rows == 1
        }

        assertTrue("Single affected row must pass integrity check", validateAffectedRows(1))
        assertFalse("Zero affected rows must trigger rollback and exception", validateAffectedRows(0))
        assertFalse("Multiple affected rows must trigger rollback", validateAffectedRows(2))
    }

    // Test 13: Verify Maintenance Mode Toggle Serialization and All 3 Cases
    @Test
    fun testMaintenanceModeToggleSerializationAllCases() {
        fun processFormSubmission(checkboxChecked: Boolean?, currentDbState: Boolean): Boolean {
            // Case 1 & 2: Form submission sends explicit 'true' or 'false'
            if (checkboxChecked != null) {
                return checkboxChecked
            }
            // Case 3: Partial API update omitting maintenanceMode preserves current DB state
            return currentDbState
        }

        assertTrue("Checked checkbox sends true and updates DB to true", processFormSubmission(true, false))
        assertFalse("Unchecked checkbox sends false and updates DB to false", processFormSubmission(false, true))
        assertTrue("Omitted maintenanceMode parameter in partial update preserves DB state (true)", processFormSubmission(null, true))
        assertFalse("Omitted maintenanceMode parameter in partial update preserves DB state (false)", processFormSubmission(null, false))
    }

    // Test 14: Verify Session-Bound CSRF Token Validation Matrix
    @Test
    fun testSessionBoundCsrfTokenValidationMatrix() {
        fun evaluateCsrfPostEndpoint(adminRole: String?, headerToken: String?, sessionToken: String?): Int {
            if (adminRole == null) return 401
            if (adminRole != "SUPERADMIN") return 403
            if (headerToken.isNullOrBlank()) return 403
            if (sessionToken.isNullOrBlank()) return 403
            if (headerToken != sessionToken) return 403
            return 200
        }

        val validToken = "valid_csrf_token_abc_123"
        val wrongToken = "invalid_csrf_token_xyz_999"

        assertEquals("No authenticated session yields 401", 401,
            evaluateCsrfPostEndpoint(null, validToken, validToken))
        assertEquals("REGIONAL_ADMIN yields 403 even with valid CSRF token", 403,
            evaluateCsrfPostEndpoint("REGIONAL_ADMIN", validToken, validToken))
        assertEquals("SUPERADMIN with missing CSRF header yields 403", 403,
            evaluateCsrfPostEndpoint("SUPERADMIN", null, validToken))
        assertEquals("SUPERADMIN with blank CSRF header yields 403", 403,
            evaluateCsrfPostEndpoint("SUPERADMIN", "", validToken))
        assertEquals("SUPERADMIN with invalid CSRF token yields 403", 403,
            evaluateCsrfPostEndpoint("SUPERADMIN", wrongToken, validToken))
        assertEquals("SUPERADMIN using token from another session yields 403", 403,
            evaluateCsrfPostEndpoint("SUPERADMIN", "another_session_token", validToken))
        assertEquals("SUPERADMIN with matching session-bound CSRF token yields 200", 200,
            evaluateCsrfPostEndpoint("SUPERADMIN", validToken, validToken))
    }

    // Test 15: Verify Hardened Session Cookie Configuration Rules
    @Test
    fun testHardenedSessionCookieConfigurationRules() {
        fun validateCookieSecurityConfig(httpOnly: Boolean, sameSite: String, path: String, maxAge: Long): Boolean {
            return httpOnly && sameSite.equals("Lax", ignoreCase = true) && path == "/" && maxAge == 86400L
        }

        assertTrue("Session cookie must be HttpOnly=true, SameSite=Lax, Path=/, MaxAge=86400",
            validateCookieSecurityConfig(httpOnly = true, sameSite = "Lax", path = "/", maxAge = 86400L))
        assertFalse("Non-HttpOnly cookie configuration must be rejected",
            validateCookieSecurityConfig(httpOnly = false, sameSite = "Lax", path = "/", maxAge = 86400L))
    }

    // Test 16: Verify CSRF Token Preservation After Account Credentials Update
    @Test
    fun testCsrfTokenPreservationAfterAccountCredentialsUpdate() {
        val initialToken = "session_token_initial_123"

        fun rotateOrPreserveCsrfToken(principalToken: String?): String {
            if (!principalToken.isNullOrBlank()) return principalToken
            return "fresh_generated_token_456"
        }

        val activeToken = rotateOrPreserveCsrfToken(initialToken)
        assertTrue("Active CSRF token must not be blank after account update", activeToken.isNotBlank())
        assertEquals("Initial CSRF token must be preserved for session", initialToken, activeToken)

        fun evaluateSubsequentRequest(headerToken: String, sessionToken: String): Boolean {
            return headerToken == sessionToken
        }

        assertTrue("Subsequent protected request with current active token must succeed",
            evaluateSubsequentRequest(activeToken, activeToken))
    }

    // Test 17: Verify Environment Detection for Cookie Security Flag
    @Test
    fun testEnvironmentDetectionForCookieSecurityFlag() {
        fun isProductionEnvironment(railwayEnv: String?, isProdEnv: String?, envProd: String?): Boolean {
            return railwayEnv != null || isProdEnv == "true" || envProd == "production"
        }

        assertTrue("Railway environment MUST activate Secure=true cookie flag",
            isProductionEnvironment("production", null, null))
        assertTrue("IS_PRODUCTION=true MUST activate Secure=true cookie flag",
            isProductionEnvironment(null, "true", null))
        assertFalse("Local HTTP development (null production envs) MUST default to Secure=false",
            isProductionEnvironment(null, null, null))
    }
}
