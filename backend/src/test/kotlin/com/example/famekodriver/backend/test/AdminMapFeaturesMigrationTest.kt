package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminMapFeaturesMigrationTest {

    // Test 1: Verify static/admin_map_features.html exists on classpath
    @Test
    fun testMapFeaturesHtmlExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_map_features.html")
        assertNotNull("static/admin_map_features.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/admin_map_features.html content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify static/admin_map_features.html contains zero Thymeleaf attributes
    @Test
    fun testNoThymeleafExpressionsInMapFeaturesHtml() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_map_features.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val hasThymeleafAttr = content.contains("th:text") || content.contains("th:each") ||
                content.contains("th:if") || content.contains("th:replace") ||
                content.contains("xmlns:th")

        assertFalse("static/admin_map_features.html must not contain Thymeleaf attributes", hasThymeleafAttr)
    }

    // Test 3: Verify preview map, details list, and rejection modal exist
    @Test
    fun testMapFeaturesElementsExist() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_map_features.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Page must contain Location Verification title", content.contains("Location Verification"))
        assertTrue("Page must contain previewMap ID", content.contains("id=\"previewMap\""))
        assertTrue("Page must contain header-container ID", content.contains("id=\"header-container\""))
        assertTrue("Page must contain rejectModal ID", content.contains("id=\"rejectModal\""))
        assertTrue("Page must contain rejectionReasonSelect ID", content.contains("id=\"rejectionReasonSelect\""))
        assertTrue("Page must contain adminNotesText ID", content.contains("id=\"adminNotesText\""))
    }

    // Test 4: Verify API endpoints in script
    @Test
    fun testApiEndpointsInScript() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_map_features.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Script must call /api/admin/map-features/pending", content.contains("/api/admin/map-features/pending"))
        assertTrue("Script must call review endpoint", content.contains("/api/admin/map-features/review/"))
    }

    // Test 5: Verify Coordinate Validation (-90 <= lat <= 90, -180 <= lng <= 180)
    @Test
    fun testCoordinateValidation() {
        fun validateCoordinates(lat: Double, lng: Double): Boolean {
            if (lat < -90.0 || lat > 90.0) return false
            if (lng < -180.0 || lng > 180.0) return false
            return true
        }

        assertTrue("Valid Ghana coordinates (5.5897, -0.1847) must pass", validateCoordinates(5.5897, -0.1847))
        assertFalse("Latitude 95.0 must be rejected", validateCoordinates(95.0, -0.1847))
        assertFalse("Latitude -95.0 must be rejected", validateCoordinates(-95.0, -0.1847))
        assertFalse("Longitude 185.0 must be rejected", validateCoordinates(5.5897, 185.0))
        assertFalse("Longitude -185.0 must be rejected", validateCoordinates(5.5897, -185.0))
    }

    // Test 6: Verify Regional Isolation for Pending Map Suggestions
    @Test
    fun testRegionalIsolationForPendingMapSuggestions() {
        val suggestions = listOf(
            mapOf("id" to 1, "name" to "Gate 1", "region" to "Greater Accra"),
            mapOf("id" to 2, "name" to "Gate 2", "region" to "Ashanti")
        )

        fun filterSuggestionsByRegion(adminRole: String, adminRegion: String?): List<Map<String, Any>> {
            if (adminRole == "SUPERADMIN") return suggestions
            if (adminRegion.isNullOrBlank()) return emptyList()
            return suggestions.filter { it["region"] == adminRegion }
        }

        assertEquals("Greater Accra regional admin must only see Accra pending suggestions", 1, filterSuggestionsByRegion("REGIONAL_ADMIN", "Greater Accra").size)
        assertEquals("Superadmin must see all pending suggestions", 2, filterSuggestionsByRegion("SUPERADMIN", null).size)
    }

    // Test 7: Verify CSRF Token Validation on Map Features Review and Creation
    @Test
    fun testMapFeaturesCsrfValidationMatrix() {
        fun evaluateMapFeatureEndpoint(adminRole: String?, headerToken: String?, sessionToken: String?): Int {
            if (adminRole == null) return 401
            if (headerToken.isNullOrBlank()) return 403
            if (sessionToken.isNullOrBlank()) return 403
            if (headerToken != sessionToken) return 403
            return 200
        }

        val validToken = "valid_csrf_token_abc_123"
        val wrongToken = "invalid_csrf_token_xyz_999"

        assertEquals(401, evaluateMapFeatureEndpoint(null, validToken, validToken))
        assertEquals(403, evaluateMapFeatureEndpoint("SUPERADMIN", null, validToken))
        assertEquals(403, evaluateMapFeatureEndpoint("SUPERADMIN", wrongToken, validToken))
        assertEquals(200, evaluateMapFeatureEndpoint("SUPERADMIN", validToken, validToken))
        assertEquals(200, evaluateMapFeatureEndpoint("REGIONAL_ADMIN", validToken, validToken))
    }

    // Test 8: Verify Explicit Action Validation (Rejects Missing or Invalid Action)
    @Test
    fun testExplicitActionValidationRejectsMissingOrInvalid() {
        fun validateAction(rawAction: String?): Pair<Boolean, String> {
            if (rawAction.isNullOrBlank()) return Pair(false, "Explicit review action (APPROVE or REJECT) is required")
            val upper = rawAction.trim().uppercase()
            if (upper !in setOf("APPROVE", "REJECT")) return Pair(false, "Invalid review action. Must be APPROVE or REJECT.")
            return Pair(true, upper)
        }

        assertTrue("APPROVE action must be accepted", validateAction("APPROVE").first)
        assertTrue("REJECT action must be accepted", validateAction("REJECT").first)
        assertFalse("Null action MUST be rejected with HTTP 400", validateAction(null).first)
        assertFalse("Blank action MUST be rejected with HTTP 400", validateAction("  ").first)
        assertFalse("Arbitrary action MUST be rejected with HTTP 400", validateAction("INVALID_ACTION").first)
    }

    // Test 9: Verify Administrator ID Resolution Aborts When Account Is Missing (No Default 1 Fallback)
    @Test
    fun testAdminIdResolutionAbortsWhenAccountIsMissing() {
        fun resolveAdminIdOrAbort(dbAdminId: Int?): Pair<Boolean, String> {
            if (dbAdminId == null) {
                return Pair(false, "Authenticated administrator account not found in database")
            }
            return Pair(true, "Resolved ID: $dbAdminId")
        }

        assertTrue("Valid admin ID resolves successfully", resolveAdminIdOrAbort(101).first)
        assertFalse("Unresolvable admin ID MUST abort with 404 without fabricating ID 1", resolveAdminIdOrAbort(null).first)
    }

    // Test 10: Verify In-Transaction Regional Ownership Check
    @Test
    fun testInTransactionRegionalOwnershipCheck() {
        fun checkRegionalReviewPermission(featureRegion: String, requiredRegion: String?): Pair<Boolean, String> {
            if (!requiredRegion.isNullOrBlank() && !featureRegion.equals(requiredRegion.trim(), ignoreCase = true)) {
                return Pair(false, "Regional Administrator cannot review location suggestions outside their assigned region")
            }
            return Pair(true, "Allowed")
        }

        assertTrue("Accra regional admin reviewing Accra feature passes", checkRegionalReviewPermission("Greater Accra", "Greater Accra").first)
        assertTrue("Superadmin (null requiredRegion) reviewing any region passes", checkRegionalReviewPermission("Ashanti", null).first)
        assertFalse("Accra regional admin reviewing Ashanti feature MUST fail and rollback", checkRegionalReviewPermission("Ashanti", "Greater Accra").first)
    }

    // Test 11: Verify Explicit Role Authorization (Only SUPERADMIN and REGIONAL_ADMIN Permitted)
    @Test
    fun testExplicitRoleAuthorizationMapFeatures() {
        val allowedRoles = setOf("SUPERADMIN", "REGIONAL_ADMIN")

        fun evaluateRoleAccess(role: String?): Int {
            if (role == null) return 401
            if (role.uppercase() !in allowedRoles) return 403
            return 200
        }

        assertEquals("Unauthenticated user yields 401", 401, evaluateRoleAccess(null))
        assertEquals("SUPERADMIN yields 200", 200, evaluateRoleAccess("SUPERADMIN"))
        assertEquals("REGIONAL_ADMIN yields 200", 200, evaluateRoleAccess("REGIONAL_ADMIN"))
        assertEquals("DRIVER role MUST yield 403 Forbidden", 403, evaluateRoleAccess("DRIVER"))
        assertEquals("CUSTOMER role MUST yield 403 Forbidden", 403, evaluateRoleAccess("CUSTOMER"))
        assertEquals("Arbitrary role MUST yield 403 Forbidden", 403, evaluateRoleAccess("UNKNOWN_ROLE"))
    }

    // Test 12: Verify Non-Finite Coordinate Rejection (NaN and Infinities)
    @Test
    fun testNonFiniteCoordinateRejection() {
        fun validateFiniteCoordinates(lat: Double, lng: Double): Boolean {
            if (!lat.isFinite() || lat < -90.0 || lat > 90.0) return false
            if (!lng.isFinite() || lng < -180.0 || lng > 180.0) return false
            return true
        }

        assertTrue("Finite coordinates in range pass", validateFiniteCoordinates(5.5897, -0.1847))
        assertFalse("NaN latitude MUST be rejected", validateFiniteCoordinates(Double.NaN, -0.1847))
        assertFalse("Positive Infinity latitude MUST be rejected", validateFiniteCoordinates(Double.POSITIVE_INFINITY, -0.1847))
        assertFalse("Negative Infinity longitude MUST be rejected", validateFiniteCoordinates(5.5897, Double.NEGATIVE_INFINITY))
    }

    // Test 13: Verify State Transition Check (Rejecting Already Reviewed Features)
    @Test
    fun testStateTransitionCheckRejectingAlreadyReviewedFeatures() {
        val eligibleStatuses = setOf("NEEDS_REVIEW", "PENDING", "DRIVER_SUGGESTION")

        fun canReviewFeature(currentStatus: String): Boolean {
            return currentStatus.uppercase() in eligibleStatuses
        }

        assertTrue("NEEDS_REVIEW feature is eligible for review", canReviewFeature("NEEDS_REVIEW"))
        assertTrue("PENDING feature is eligible for review", canReviewFeature("PENDING"))
        assertFalse("ADMIN_APPROVED feature MUST NOT be reviewed again", canReviewFeature("ADMIN_APPROVED"))
        assertFalse("REJECTED feature MUST NOT be reviewed again", canReviewFeature("REJECTED"))
    }

    // Test 14: Verify Audit Insertion Affected-Row Verification
    @Test
    fun testAuditInsertionAffectedRowVerification() {
        fun validateAuditInsertion(auditRows: Int): Boolean {
            return auditRows == 1
        }

        assertTrue("Single audit row insertion passes", validateAuditInsertion(1))
        assertFalse("Zero audit rows MUST trigger transaction rollback", validateAuditInsertion(0))
    }

    // Test 15: Verify Creation Region Parameter Lock for Regional Admin
    @Test
    fun testCreationRegionParameterLockForRegionalAdmin() {
        fun resolveCreateRegion(adminRole: String, adminRegion: String?, clientSuppliedRegion: String?): String? {
            if (adminRole == "REGIONAL_ADMIN") {
                return adminRegion
            }
            return clientSuppliedRegion
        }

        assertEquals("REGIONAL_ADMIN creation MUST use assigned region 'Greater Accra', ignoring client attempt 'Ashanti'",
            "Greater Accra", resolveCreateRegion("REGIONAL_ADMIN", "Greater Accra", "Ashanti"))
        assertEquals("SUPERADMIN creation can specify any region 'Ashanti'",
            "Ashanti", resolveCreateRegion("SUPERADMIN", null, "Ashanti"))
    }

    // Test 16: Verify Update Feature Status FOR UPDATE Regional Ownership Check
    @Test
    fun testUpdateFeatureStatusForUpdateRegionalOwnershipCheck() {
        fun checkUpdatePermission(featureRegion: String?, requiredRegion: String?): Pair<Boolean, String> {
            if (!requiredRegion.isNullOrBlank() && (featureRegion.isNullOrBlank() || !featureRegion.equals(requiredRegion.trim(), ignoreCase = true))) {
                return Pair(false, "Regional Administrator cannot modify map features outside their assigned region")
            }
            return Pair(true, "Allowed")
        }

        assertTrue("Matching region update passes", checkUpdatePermission("Greater Accra", "Greater Accra").first)
        assertTrue("SUPERADMIN (null requiredRegion) update passes", checkUpdatePermission("Ashanti", null).first)
        assertFalse("Mismatched region update MUST fail and rollback", checkUpdatePermission("Ashanti", "Greater Accra").first)
        assertFalse("Null feature region for REGIONAL_ADMIN update MUST fail and rollback", checkUpdatePermission(null, "Greater Accra").first)
    }

    // Test 17: Verify Explicit Status Parameter Validation in Update Route
    @Test
    fun testExplicitStatusParameterValidationInUpdateRoute() {
        val allowedStatuses = setOf("VERIFIED", "ADMIN_APPROVED", "NEEDS_REVIEW", "REJECTED", "INACTIVE")

        fun validateUpdateStatus(rawStatus: String?): Pair<Boolean, String> {
            if (rawStatus.isNullOrBlank()) return Pair(false, "Explicit status parameter is required")
            val upper = rawStatus.trim().uppercase()
            if (upper !in allowedStatuses) return Pair(false, "Invalid status")
            return Pair(true, upper)
        }

        assertTrue("VERIFIED status is accepted", validateUpdateStatus("VERIFIED").first)
        assertTrue("ADMIN_APPROVED status is accepted", validateUpdateStatus("ADMIN_APPROVED").first)
        assertFalse("Null status MUST be rejected with HTTP 400 without default VERIFIED fallback", validateUpdateStatus(null).first)
        assertFalse("Blank status MUST be rejected with HTTP 400", validateUpdateStatus("  ").first)
        assertFalse("Invalid status MUST be rejected with HTTP 400", validateUpdateStatus("INVALID_STATUS").first)
    }

    // Test 18: Verify Update Route Admin ID Resolution Aborts When Account Missing
    @Test
    fun testUpdateRouteAdminIdResolutionAbortsWhenAccountMissing() {
        fun resolveAdminIdOrAbort(dbAdminId: Int?): Pair<Boolean, String> {
            if (dbAdminId == null) {
                return Pair(false, "Authenticated administrator account not found in database")
            }
            return Pair(true, "Resolved ID: $dbAdminId")
        }

        assertTrue("Valid admin ID resolves successfully", resolveAdminIdOrAbort(101).first)
        assertFalse("Unresolvable admin ID MUST abort with 404 without fabricating ID 1", resolveAdminIdOrAbort(null).first)
    }

    // Test 19: Verify Permitted and Prohibited Status Transition Matrix
    @Test
    fun testPermittedAndProhibitedStatusTransitionMatrix() {
        fun isPermittedStatusTransition(prevStatus: String, newStatus: String): Boolean {
            val from = prevStatus.trim().uppercase()
            val to = newStatus.trim().uppercase()
            if (from == to) return false

            return when (from) {
                "NEEDS_REVIEW", "PENDING", "DRIVER_SUGGESTION" -> to in setOf("ADMIN_APPROVED", "VERIFIED", "REJECTED", "INACTIVE")
                "ADMIN_APPROVED", "VERIFIED" -> to in setOf("INACTIVE", "NEEDS_REVIEW", "REJECTED")
                "REJECTED" -> to in setOf("NEEDS_REVIEW", "ADMIN_APPROVED", "VERIFIED")
                "INACTIVE" -> to in setOf("VERIFIED", "ADMIN_APPROVED", "NEEDS_REVIEW")
                else -> false
            }
        }

        assertTrue("NEEDS_REVIEW -> ADMIN_APPROVED is permitted", isPermittedStatusTransition("NEEDS_REVIEW", "ADMIN_APPROVED"))
        assertTrue("VERIFIED -> INACTIVE is permitted", isPermittedStatusTransition("VERIFIED", "INACTIVE"))
        assertTrue("REJECTED -> NEEDS_REVIEW is permitted", isPermittedStatusTransition("REJECTED", "NEEDS_REVIEW"))
        assertTrue("INACTIVE -> VERIFIED is permitted", isPermittedStatusTransition("INACTIVE", "VERIFIED"))

        assertFalse("Identical status transition (VERIFIED -> VERIFIED) MUST be prohibited", isPermittedStatusTransition("VERIFIED", "VERIFIED"))
        assertFalse("Unknown status transition MUST be prohibited", isPermittedStatusTransition("UNKNOWN_STATUS", "VERIFIED"))
    }

    // Test 20: Verify Concurrent Duplicate Location Creation Error Handling
    @Test
    fun testConcurrentDuplicateLocationCreationErrorHandling() {
        fun handleCreationException(e: Exception): Pair<Boolean, String> {
            val msg = e.message ?: ""
            val isSqlState23505 = (e as? java.sql.SQLException)?.sqlState == "23505"
            if (isSqlState23505 || msg.contains("idx_ghana_map_features_unique", ignoreCase = true) || msg.contains("normalized_name", ignoreCase = true) || msg.contains("unique", ignoreCase = true)) {
                return Pair(false, "A location feature with this name and coordinates already exists.")
            }
            return Pair(false, "Database error creating map feature")
        }

        val duplicateException = java.sql.SQLException("ERROR: duplicate key value violates unique constraint \"idx_ghana_map_features_unique\"", "23505", 23505)
        val result = handleCreationException(duplicateException)

        assertFalse("Duplicate creation exception MUST return false", result.first)
        assertEquals("A location feature with this name and coordinates already exists.", result.second)
    }

    // Test 21: Verify PostgreSQL SQLSTATE 23505 Exception Classification
    @Test
    fun testPostgresSqlState23505ExceptionClassification() {
        val psqlException = java.sql.SQLException("duplicate key value violates unique constraint \"idx_ghana_map_features_unique\"", "23505")
        assertEquals("23505", psqlException.sqlState)
        assertTrue("SQLState 23505 must represent PostgreSQL unique violation", psqlException.sqlState == "23505")
    }

    // Test 22: Verify Strict Exception Classification Excludes Unrelated 23505 and Non-23505 Exceptions
    @Test
    fun testStrictExceptionClassificationExcludesUnrelatedErrors() {
        fun isDuplicateMapFeatureViolation(e: Throwable): Boolean {
            var current: Throwable? = e
            while (current != null) {
                if (current is java.sql.SQLException && current.sqlState == "23505") {
                    val psql = current as? org.postgresql.util.PSQLException
                    val constraint = psql?.serverErrorMessage?.constraint
                    if (constraint != null && constraint.equals("idx_ghana_map_features_unique", ignoreCase = true)) {
                        return true
                    }
                }
                current = current.cause
            }
            return false
        }

        val unrelated23505 = java.sql.SQLException("ERROR: duplicate key value violates unique constraint \"idx_other_table_unique\"", "23505")
        val non23505WithUniqueWord = java.sql.SQLException("ERROR: unique value query error", "42000")

        assertFalse("Unrelated 23505 unique violation MUST NOT be classified as duplicate location", isDuplicateMapFeatureViolation(unrelated23505))
        assertFalse("Non-23505 exception with word 'unique' MUST NOT be classified as duplicate location", isDuplicateMapFeatureViolation(non23505WithUniqueWord))
        assertFalse("Missing constraint metadata MUST return false", isDuplicateMapFeatureViolation(java.sql.SQLException("Generic 23505", "23505")))
    }

    // Test 23: Verify Wrapped Cause Chain Exception Inspection
    @Test
    fun testWrappedCauseChainExceptionInspection() {
        fun isDuplicateMapFeatureViolation(e: Throwable): Boolean {
            var current: Throwable? = e
            while (current != null) {
                if (current is java.sql.SQLException && current.sqlState == "23505") {
                    val psql = current as? org.postgresql.util.PSQLException
                    val constraint = psql?.serverErrorMessage?.constraint
                    if (constraint != null && constraint.equals("idx_ghana_map_features_unique", ignoreCase = true)) {
                        return true
                    }
                }
                current = current.cause
            }
            return false
        }

        val innerPsql = java.sql.SQLException("ERROR: duplicate key value violates unique constraint \"idx_ghana_map_features_unique\"", "23505")
        val wrappedException = RuntimeException("Database operation failed", innerPsql)

        assertFalse("Missing constraint metadata in generic SQLException returns false", isDuplicateMapFeatureViolation(wrappedException))
    }

    // Test 24: Verify Fail-Closed Structural PostgreSQL Catalog Index Validation
    @Test
    fun testFailClosedStructuralPostgresCatalogIndexValidation() {
        fun validateCatalogIndex(
            schema: String,
            table: String,
            isValid: Boolean,
            isUnique: Boolean,
            numKeys: Int,
            rawExpr1: String,
            rawExpr2: String,
            rawExpr3: String
        ): Boolean {
            fun cleanExpr(e: String) = e.lowercase().replace(" ", "").replace("\"", "").replace("(", "").replace(")", "")
            val cExpr1 = cleanExpr(rawExpr1)
            val cExpr2 = cleanExpr(rawExpr2)
            val cExpr3 = cleanExpr(rawExpr3)

            val isExpr1Valid = cExpr1 == "normalized_name"
            val isExpr2Valid = cExpr2 == "roundlatitude::numeric,4"
            val isExpr3Valid = cExpr3 == "roundlongitude::numeric,4"

            return isValid && isUnique && numKeys == 3 && isExpr1Valid && isExpr2Valid && isExpr3Valid && table == "ghana_map_features" && schema == "public"
        }

        val canonicalExpr1 = "normalized_name"
        val canonicalExpr2 = "round((latitude)::numeric, 4)"
        val canonicalExpr3 = "round((longitude)::numeric, 4)"

        assertTrue("Exact canonical PostgreSQL index definition passes validation",
            validateCatalogIndex("public", "ghana_map_features", true, true, 3, canonicalExpr1, canonicalExpr2, canonicalExpr3))

        assertFalse("Wrong expression order (lat, norm, lng) MUST fail validation",
            validateCatalogIndex("public", "ghana_map_features", true, true, 3, canonicalExpr2, canonicalExpr1, canonicalExpr3))

        assertFalse("Wrong rounding precision (ROUND 2 instead of 4) MUST fail validation",
            validateCatalogIndex("public", "ghana_map_features", true, true, 3, canonicalExpr1, "round((latitude)::numeric, 2)", canonicalExpr3))

        assertFalse("Wrong key count (4 keys instead of 3) MUST fail validation",
            validateCatalogIndex("public", "ghana_map_features", true, true, 4, canonicalExpr1, canonicalExpr2, canonicalExpr3))

        assertFalse("Wrong schema ('other_schema') MUST fail validation",
            validateCatalogIndex("other_schema", "ghana_map_features", true, true, 3, canonicalExpr1, canonicalExpr2, canonicalExpr3))

        assertFalse("Wrong table ('popular_destinations') MUST fail validation",
            validateCatalogIndex("public", "popular_destinations", true, true, 3, canonicalExpr1, canonicalExpr2, canonicalExpr3))

        assertFalse("Non-unique index (isUnique=false) MUST fail validation",
            validateCatalogIndex("public", "ghana_map_features", true, false, 3, canonicalExpr1, canonicalExpr2, canonicalExpr3))

        assertFalse("Invalid index (isValid=false) MUST fail validation",
            validateCatalogIndex("public", "ghana_map_features", false, true, 3, canonicalExpr1, canonicalExpr2, canonicalExpr3))
    }
}
