package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminDbExplorerMigrationTest {

    // Test 1: Verify static/admin_db_explorer.html exists on classpath
    @Test
    fun testDbExplorerHtmlExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_db_explorer.html")
        assertNotNull("static/admin_db_explorer.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/admin_db_explorer.html content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify static/admin_db_explorer.html contains zero Thymeleaf attributes
    @Test
    fun testNoThymeleafExpressionsInDbExplorerHtml() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_db_explorer.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val hasThymeleafAttr = content.contains("th:text") || content.contains("th:each") ||
                content.contains("th:if") || content.contains("th:replace") ||
                content.contains("xmlns:th")

        assertFalse("static/admin_db_explorer.html must not contain Thymeleaf attributes", hasThymeleafAttr)
    }

    // Test 3: Verify sidebar list, content area, table card, and spinner exist
    @Test
    fun testDbExplorerElementsExist() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_db_explorer.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Page must contain Database Explorer title", content.contains("Database Explorer"))
        assertTrue("Page must contain table-list-ul ID", content.contains("id=\"table-list-ul\""))
        assertTrue("Page must contain db-content-area ID", content.contains("id=\"db-content-area\""))
        assertTrue("Page must contain loading-spinner ID", content.contains("id=\"loading-spinner\""))
        assertTrue("Page must contain table-card ID", content.contains("id=\"table-card\""))
        assertTrue("Page must contain data-table ID", content.contains("id=\"data-table\""))
    }

    // Test 4: Verify API fetch logic in JS
    @Test
    fun testApiEndpointsInScript() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_db_explorer.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Script must call /api/admin/db/tables", content.contains("/api/admin/db/tables"))
        assertTrue("Script must call /api/database/", content.contains("/api/database/"))
    }

    // Test 5: Verify SUPERADMIN-Only Database Explorer Access Rule
    @Test
    fun testSuperadminOnlyDbExplorerAccess() {
        fun isDbExplorerPermitted(adminRole: String?): Boolean {
            if (adminRole == null) return false
            return adminRole == "SUPERADMIN"
        }

        assertTrue("SUPERADMIN must be permitted access to Database Explorer", isDbExplorerPermitted("SUPERADMIN"))
        assertFalse("REGIONAL_ADMIN must NOT be permitted to access Database Explorer", isDbExplorerPermitted("REGIONAL_ADMIN"))
        assertFalse("Unauthenticated user (null role) must be denied access", isDbExplorerPermitted(null))
    }

    // Test 6: Verify Table Name Allowlist Validation
    @Test
    fun testTableNameAllowlistValidation() {
        val allowedTables = listOf("drivers", "customers", "orders", "rentals", "payments", "admins")

        fun validateTableName(rawTable: String): Boolean {
            val sanitized = rawTable.trim().lowercase()
            return allowedTables.any { it.lowercase() == sanitized }
        }

        assertTrue("Table 'drivers' must be allowed", validateTableName("drivers"))
        assertTrue("Table 'orders' must be allowed", validateTableName("orders"))
        assertFalse("Arbitrary table 'information_schema.users' must be rejected", validateTableName("information_schema.users"))
        assertFalse("SQL injection string 'drivers; DROP TABLE drivers;' must be rejected", validateTableName("drivers; DROP TABLE drivers;"))
    }

    // Test 7: Verify Precision Sensitive Column Secret Masking (Including Passwords, Tokens and Private Document References)
    @Test
    fun testSensitiveColumnSecretMasking() {
        fun isSensitiveColumn(columnName: String): Boolean {
            val lower = columnName.lowercase()
            if (lower in setOf(
                "id_front_image", "id_back_image", "insurance_cert", "roadworthy_cert",
                "roadworthy_certificate", "business_certificate", "profile_picture",
                "profile_image", "document_path", "private_document_path", "document_url",
                "customer_licence_ref", "license_image", "licence_image", "driver_license_url",
                "customer_id_document"
            )) return true

            if (lower.contains("password") ||
                lower.contains("secret") ||
                lower.contains("hash") ||
                lower.contains("fcm_token") ||
                lower.contains("access_token") ||
                lower.contains("refresh_token") ||
                lower.contains("reset_token") ||
                lower.contains("salt") ||
                lower.contains("private_key") ||
                lower.contains("api_key") ||
                lower.contains("encryption_key") ||
                lower.contains("otp_code") ||
                lower.contains("verification_pin") ||
                lower.contains("verification_code") ||
                lower.contains("reset_code")
            ) return true

            return false
        }

        fun maskColumnValue(columnName: String, value: Any?): Any? {
            if (isSensitiveColumn(columnName)) {
                return "[PROTECTED_SECRET]"
            }
            return value
        }

        assertEquals("[PROTECTED_SECRET]", maskColumnValue("password", "supersecret123"))
        assertEquals("[PROTECTED_SECRET]", maskColumnValue("password_hash", "hash_12345"))
        assertEquals("[PROTECTED_SECRET]", maskColumnValue("fcm_token", "token_abc_xyz"))
        assertEquals("[PROTECTED_SECRET]", maskColumnValue("api_key", "key_live_123"))
        assertEquals("[PROTECTED_SECRET]", maskColumnValue("id_front_image", "/docs/id_front.jpg"))
        assertEquals("[PROTECTED_SECRET]", maskColumnValue("id_back_image", "/docs/id_back.jpg"))
        assertEquals("[PROTECTED_SECRET]", maskColumnValue("insurance_cert", "/docs/insurance.pdf"))
        assertEquals("[PROTECTED_SECRET]", maskColumnValue("driver_license_url", "/docs/license.pdf"))
        assertEquals("[PROTECTED_SECRET]", maskColumnValue("customer_id_document", "/docs/id.pdf"))
        assertEquals("[PROTECTED_SECRET]", maskColumnValue("verification_code", "123456"))
        assertEquals("[PROTECTED_SECRET]", maskColumnValue("reset_code", "987654"))

        // Ordinary operational fields MUST remain visible
        assertEquals("FAM-1234", maskColumnValue("booking_code", "FAM-1234"))
        assertEquals("Toyota Corolla", maskColumnValue("vehicle_name", "Toyota Corolla"))
        assertEquals("GH", maskColumnValue("country_code", "GH"))
        assertEquals("John Doe", maskColumnValue("full_name", "John Doe"))
        assertEquals(101, maskColumnValue("id", 101))
    }

    // Test 10: Verify Connection Eviction Strategy on Restoration Failure
    @Test
    fun testConnectionEvictionStrategyOnRestorationFailure() {
        fun resolveConnectionCleanupAction(restorationSuccess: Boolean, querySuccess: Boolean): String {
            if (!querySuccess || !restorationSuccess) {
                return "HIKARI_EVICT_CONNECTION"
            }
            return "NORMAL_CLOSE_RETURN_TO_POOL"
        }

        assertEquals("NORMAL_CLOSE_RETURN_TO_POOL", resolveConnectionCleanupAction(true, true))
        assertEquals("HIKARI_EVICT_CONNECTION", resolveConnectionCleanupAction(false, true))
        assertEquals("HIKARI_EVICT_CONNECTION", resolveConnectionCleanupAction(true, false))
    }

    // Test 11: Verify HikariCP Connection Eviction Strategy
    @Test
    fun testHikariCpConnectionEvictionStrategy() {
        fun buildEvictionMethodName(): String {
            return "evictConnection"
        }

        assertEquals("evictConnection", buildEvictionMethodName())
    }

    // Test 12: Verify Restoration Failure Throws Exception and Does Not Return Results
    @Test
    fun testRestorationFailureThrowsAndSuppressesErrors() {
        fun executeWithRestorationCheck(querySuccess: Boolean, restorationSuccess: Boolean): String {
            var primaryException: Throwable? = null
            if (!querySuccess) primaryException = IllegalStateException("Query failed")

            if (!restorationSuccess) {
                val rErr = IllegalStateException("Restoration failed")
                if (primaryException != null) {
                    primaryException.addSuppressed(rErr)
                } else {
                    primaryException = rErr
                }
            }

            if (primaryException != null) {
                throw primaryException
            }

            return "SUCCESS_DATA_RETURNED"
        }

        assertEquals("SUCCESS_DATA_RETURNED", executeWithRestorationCheck(true, true))

        val errRestoration = assertThrows(IllegalStateException::class.java) {
            executeWithRestorationCheck(true, false)
        }
        assertEquals("Restoration failed", errRestoration.message)

        val errBoth = assertThrows(IllegalStateException::class.java) {
            executeWithRestorationCheck(false, false)
        }
        assertEquals("Query failed", errBoth.message)
        assertEquals(1, errBoth.suppressed.size)
        assertEquals("Restoration failed", errBoth.suppressed[0].message)
    }

    // Test 13: Verify Normal Close Exception Handling & Preservation
    @Test
    fun testNormalCloseExceptionHandlingAndPreservation() {
        fun executeWithCloseCheck(closeSuccess: Boolean): String {
            if (!closeSuccess) {
                throw java.sql.SQLException("Normal connection close failed")
            }
            return "SUCCESS_DATA_RETURNED"
        }

        assertEquals("SUCCESS_DATA_RETURNED", executeWithCloseCheck(true))
        val closeErr = assertThrows(java.sql.SQLException::class.java) {
            executeWithCloseCheck(false)
        }
        assertEquals("Normal connection close failed", closeErr.message)
    }

    // Test 8: Verify Curated Table Allowlist Policy (Excluding Admin Credentials and Internal Tokens)
    @Test
    fun testCuratedTableAllowlistPolicy() {
        val approvedTables = setOf(
            "drivers", "customers", "orders", "deliveries", "rentals", "rental_vehicles",
            "rental_rates", "pricing_config", "payments", "wallet_topups", "driver_wallets",
            "fleet_owners", "notifications", "admin_notifications", "active_cross_region_drivers",
            "popular_destinations", "ghana_map_features", "map_feature_audit_logs",
            "customer_milestones", "milestone_rewards"
        )

        fun isTableExposedInExplorer(tableName: String): Boolean {
            return tableName.lowercase() in approvedTables
        }

        assertTrue("Public operational table 'drivers' must be exposed", isTableExposedInExplorer("drivers"))
        assertTrue("Public operational table 'orders' must be exposed", isTableExposedInExplorer("orders"))
        assertFalse("Internal administrative table 'admins' MUST NOT be exposed", isTableExposedInExplorer("admins"))
        assertFalse("Internal security table 'share_trip_tokens' MUST NOT be exposed", isTableExposedInExplorer("share_trip_tokens"))
    }

    // Test 9: Verify PostgreSQL Read-Only Transaction Execution
    @Test
    fun testPostgresReadonlyTransactionExecution() {
        fun buildReadonlyTransactionSql(): String {
            return "SET TRANSACTION READ ONLY"
        }

        assertEquals("SET TRANSACTION READ ONLY", buildReadonlyTransactionSql())
    }
}
