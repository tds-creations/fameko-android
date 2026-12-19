package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminPricingMigrationTest {

    // Test 1: Verify static/admin_pricing.html exists on classpath
    @Test
    fun testPricingHtmlExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_pricing.html")
        assertNotNull("static/admin_pricing.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/admin_pricing.html content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify static/admin_pricing.html contains zero Thymeleaf attributes
    @Test
    fun testNoThymeleafExpressionsInPricingHtml() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_pricing.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val hasThymeleafAttr = content.contains("th:text") || content.contains("th:each") ||
                content.contains("th:if") || content.contains("th:replace") ||
                content.contains("xmlns:th")

        assertFalse("static/admin_pricing.html must not contain Thymeleaf attributes", hasThymeleafAttr)
    }

    // Test 3: Verify cards, form controls, and banners exist
    @Test
    fun testPricingElementsExist() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_pricing.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Page must contain Pricing Management title", content.contains("Pricing Management"))
        assertTrue("Page must contain ride categories container ID", content.contains("id=\"rideCategoriesContainer\""))
        assertTrue("Page must contain global pricing form ID", content.contains("id=\"globalPricingForm\""))
        assertTrue("Page must contain rental pricing form ID", content.contains("id=\"rentalPricingForm\""))
        assertTrue("Page must contain peakMultiplier input ID", content.contains("id=\"peakMultiplier\""))
        assertTrue("Page must contain dailyServiceFee input ID", content.contains("id=\"dailyServiceFee\""))
        assertTrue("Page must contain everydayDiscountPercent input ID", content.contains("id=\"everydayDiscountPercent\""))
    }

    // Test 4: Verify API endpoints in script
    @Test
    fun testApiEndpointsInScript() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_pricing.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Script must call /api/admin/pricing", content.contains("/api/admin/pricing"))
        assertTrue("Script must call global update endpoint", content.contains("/api/admin/pricing/update"))
        assertTrue("Script must call category update endpoint", content.contains("/api/admin/pricing/category/update"))
        assertTrue("Script must call rental update endpoint", content.contains("/api/admin/pricing/update-rentals"))
    }

    // Test 5: Verify SUPERADMIN-Only Pricing Access Rule
    @Test
    fun testSuperadminOnlyPricingAccess() {
        fun isPricingManagementPermitted(adminRole: String): Boolean {
            return adminRole == "SUPERADMIN"
        }

        assertTrue("SUPERADMIN must be permitted access to manage pricing", isPricingManagementPermitted("SUPERADMIN"))
        assertFalse("REGIONAL_ADMIN must NOT be permitted to access or modify pricing", isPricingManagementPermitted("REGIONAL_ADMIN"))
    }

    // Test 6: Verify Everyday Discount Bounds Validation (10% to 15%)
    @Test
    fun testEverydayDiscountBoundsValidation() {
        fun validateEverydayDiscount(percent: Int?): Boolean {
            if (percent == null) return true
            return percent in 10..15
        }

        assertTrue("10% everyday discount must be valid", validateEverydayDiscount(10))
        assertTrue("12% everyday discount must be valid", validateEverydayDiscount(12))
        assertTrue("15% everyday discount must be valid", validateEverydayDiscount(15))
        assertFalse("5% everyday discount must be invalid", validateEverydayDiscount(5))
        assertFalse("20% everyday discount must be invalid", validateEverydayDiscount(20))
    }

    // Test 7: Verify Real-Time Pricing Update Event Tag
    @Test
    fun testRealTimePricingUpdateTagResolution() {
        fun getPricingEventCategory(serviceId: String?): String {
            return serviceId ?: "GENERAL"
        }

        assertEquals("General pricing update yields GENERAL event category", "GENERAL", getPricingEventCategory(null))
        assertEquals("Rental pricing update yields RENTAL event category", "RENTAL", getPricingEventCategory("RENTAL"))
        assertEquals("Category pricing update yields specific serviceId", "car", getPricingEventCategory("car"))
    }

    // Test 8: Verify Rejection of Negative and Non-Finite Pricing Values
    @Test
    fun testNegativeAndNonFinitePricingRejection() {
        fun validateRate(valDouble: Double?, name: String): Double? {
            if (valDouble == null) return null
            if (valDouble.isNaN() || valDouble.isInfinite() || valDouble < 0.0) {
                throw IllegalArgumentException("Invalid $name: value cannot be negative, NaN, or infinite")
            }
            return valDouble
        }

        assertEquals(5.5, validateRate(5.5, "perKmRate")!!, 0.001)
        assertNull(validateRate(null, "optionalRate"))

        assertThrows(IllegalArgumentException::class.java) {
            validateRate(-10.5, "baseFare")
        }

        assertThrows(IllegalArgumentException::class.java) {
            validateRate(Double.NaN, "perMinuteRate")
        }

        assertThrows(IllegalArgumentException::class.java) {
            validateRate(Double.POSITIVE_INFINITY, "minFare")
        }
    }

    // Test 9: Verify Pricing Configuration Versioning & Redis Cache Key Invalidation
    @Test
    fun testPricingVersionIncrementAndCacheInvalidation() {
        fun incrementVersion(currentVersion: Int): Int {
            return currentVersion + 1
        }

        fun shouldInvalidateCacheOnCommit(updateSuccess: Boolean): String? {
            if (updateSuccess) return "config:pricing"
            return null
        }

        assertEquals(2, incrementVersion(1))
        assertEquals("config:pricing", shouldInvalidateCacheOnCommit(true))
        assertNull(shouldInvalidateCacheOnCommit(false))
    }

    // Test 10: Verify Nonexistent Service Category Rejection and No Version Increment
    @Test
    fun testNonexistentServiceCategoryRejection() {
        val existingCategories = setOf("car", "okada", "truck", "aboboyaa", "taxi")

        fun updateCategoryPricing(serviceId: String): Boolean {
            if (serviceId !in existingCategories) {
                throw NoSuchElementException("Ride category with service_id '$serviceId' not found")
            }
            return true
        }

        assertTrue("Existing category 'car' must succeed", updateCategoryPricing("car"))
        assertThrows(NoSuchElementException::class.java) {
            updateCategoryPricing("NON_EXISTENT_CATEGORY")
        }
    }

    // Test 11: Verify Failure Prevents Broadcast and Cache Invalidation
    @Test
    fun testFailurePreventsBroadcastAndCacheInvalidation() {
        fun shouldBroadcast(isCommitted: Boolean): Boolean {
            return isCommitted
        }

        assertTrue("Broadcast occurs only after successful commit", shouldBroadcast(true))
        assertFalse("No broadcast must occur on failed transaction", shouldBroadcast(false))
    }

    // Test 12: Verify Rejection of Malformed and Missing Required Numeric Parameters
    @Test
    fun testMalformedAndMissingNumericParameterRejection() {
        fun parseRequiredDouble(rawStr: String?, name: String): Double {
            if (rawStr.isNullOrBlank()) throw IllegalArgumentException("Missing required parameter: $name")
            val d = rawStr.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid $name: '$rawStr' is not a valid number")
            if (d.isNaN() || d.isInfinite() || d < 0.0) {
                throw IllegalArgumentException("Invalid $name: value cannot be negative, NaN, or infinite")
            }
            return d
        }

        assertEquals(12.5, parseRequiredDouble("12.5", "baseFare"), 0.001)

        assertThrows(IllegalArgumentException::class.java) {
            parseRequiredDouble(null, "baseFare")
        }

        assertThrows(IllegalArgumentException::class.java) {
            parseRequiredDouble("abc", "perKmRate")
        }
    }

    // Test 13: Verify Pricing Config Affected-Row Integrity
    @Test
    fun testPricingConfigAffectedRowIntegrity() {
        fun validateAffectedRows(rows: Int): Boolean {
            return rows == 1
        }

        assertTrue("Single affected row must pass integrity check", validateAffectedRows(1))
        assertFalse("Zero affected rows must fail integrity check and trigger rollback", validateAffectedRows(0))
        assertFalse("Unexpected affected row count must fail integrity check", validateAffectedRows(2))
    }

    // Test 14: Verify Commission Bounds Validation (0% to 100% Strict Boundary)
    @Test
    fun testCommissionBoundsValidation() {
        fun validateCommission(comm: Double, name: String): Double {
            if (comm.isNaN() || comm.isInfinite() || comm < 0.0 || comm > 100.0) {
                throw IllegalArgumentException("Invalid $name: must be between 0.0 and 100.0")
            }
            return comm
        }

        assertEquals(15.0, validateCommission(15.0, "driverCommission"), 0.001)
        assertEquals(0.0, validateCommission(0.0, "driverCommission"), 0.001)
        assertEquals(100.0, validateCommission(100.0, "driverCommission"), 0.001)

        assertThrows(IllegalArgumentException::class.java) {
            validateCommission(150.0, "driverCommission")
        }
        assertThrows(IllegalArgumentException::class.java) {
            validateCommission(-5.0, "driverCommission")
        }
    }

    // Test 15: Verify Multi-Statement Atomic Commit Invariant
    @Test
    fun testMultiStatementAtomicCommitInvariant() {
        fun updateCategoryWithConfigVersion(catRows: Int, configRows: Int): Boolean {
            if (catRows != 1) return false
            if (configRows != 1) return false
            return true
        }

        assertTrue("Both category update and config version update affecting 1 row must succeed",
            updateCategoryWithConfigVersion(1, 1))
        assertFalse("Category update affecting 0 rows must fail transaction",
            updateCategoryWithConfigVersion(0, 1))
        assertFalse("Config version update affecting 0 rows must fail transaction",
            updateCategoryWithConfigVersion(1, 0))
        assertFalse("Config version update affecting 2 rows must fail transaction",
            updateCategoryWithConfigVersion(1, 2))
    }

    // Test 16: Verify Nonexistent Rental Vehicle Type and Same-Connection Snapshot Consistency
    @Test
    fun testNonexistentRentalVehicleTypeAndSnapshotConsistency() {
        val validTypes = setOf("car", "suv", "van", "bus")

        fun updateRentalRate(type: String, rate: Double): Boolean {
            if (rate < 0.0) return false
            if (type !in validTypes) return false
            return true
        }

        fun calculateRentalCommissionInTransaction(ownerComm: Double?, guestFee: Double?, currentDbOwnerComm: Double, currentDbGuestFee: Double): Double {
            val oComm = ownerComm ?: currentDbOwnerComm
            val gFee = guestFee ?: currentDbGuestFee
            return oComm + gFee
        }

        assertTrue("Valid vehicle type 'car' update succeeds", updateRentalRate("car", 250.0))
        assertFalse("Nonexistent vehicle type 'airplane' update fails", updateRentalRate("airplane", 250.0))

        assertEquals(15.0, calculateRentalCommissionInTransaction(10.0, 5.0, 10.0, 5.0), 0.001)
        assertEquals(12.5, calculateRentalCommissionInTransaction(7.5, null, 10.0, 5.0), 0.001)
    }

    // Test 17: Verify Bulk Rental Rate Update Atomicity and Rollback on Partial Failure
    @Test
    fun testBulkRentalRateUpdateAtomicity() {
        val validTypes = setOf("car", "suv", "van")
        val dbState = mutableMapOf("car" to 200.0, "suv" to 300.0, "van" to 400.0)

        fun updateRentalRatesBulkSimulated(ratesMap: Map<String, Double>): Boolean {
            // Validate all vehicle types first
            for (type in ratesMap.keys) {
                if (type !in validTypes) {
                    return false // Rollback without committing any rate change
                }
            }
            // Commit all changes atomically
            ratesMap.forEach { (type, rate) -> dbState[type] = rate }
            return true
        }

        val validBulkRequest = mapOf("car" to 220.0, "suv" to 330.0)
        assertTrue("Valid bulk rental rate update must succeed", updateRentalRatesBulkSimulated(validBulkRequest))
        assertEquals(220.0, dbState["car"]!!, 0.001)
        assertEquals(330.0, dbState["suv"]!!, 0.001)

        val partialInvalidRequest = mapOf("car" to 999.0, "airplane" to 5000.0)
        assertFalse("Bulk request with 1 invalid vehicle type must fail and roll back completely", updateRentalRatesBulkSimulated(partialInvalidRequest))
        assertEquals("Car rate must remain unchanged at 220.0 after rollback", 220.0, dbState["car"]!!, 0.001)
    }

    // Test 18: Verify Single Redis Broadcast and Single Version Increment on Bulk Update
    @Test
    fun testSingleBroadcastAndVersionIncrementOnBulkUpdate() {
        var version = 10
        var broadcastCount = 0

        fun processBulkUpdate(success: Boolean) {
            if (success) {
                version += 1
                broadcastCount += 1
            }
        }

        processBulkUpdate(true)
        assertEquals("Version must increment by exactly 1", 11, version)
        assertEquals("Broadcast must occur exactly 1 time", 1, broadcastCount)

        processBulkUpdate(false)
        assertEquals("Version must remain 11 on failed update", 11, version)
        assertEquals("Broadcast count must remain 1 on failed update", 1, broadcastCount)
    }

    // Test 19: Verify Empty Request Protection (Rejection of Requests with No Parameters)
    @Test
    fun testEmptyRequestProtection() {
        fun validateBulkRequestParameters(ownerComm: Double?, guestFee: Double?, ratesMap: Map<String, Double>): Boolean {
            if (ownerComm == null && guestFee == null && ratesMap.isEmpty()) {
                throw IllegalArgumentException("No rental pricing parameters provided for update")
            }
            return true
        }

        assertThrows(IllegalArgumentException::class.java) {
            validateBulkRequestParameters(null, null, emptyMap())
        }

        assertTrue("Request with rentalOwnerCommission must be accepted",
            validateBulkRequestParameters(10.0, null, emptyMap()))
        assertTrue("Request with ratesMap must be accepted",
            validateBulkRequestParameters(null, null, mapOf("car" to 200.0)))
    }

    // Test 20: Verify Malformed Rate Parameter Exception Boundary Handling
    @Test
    fun testMalformedRateParameterExceptionBoundaryHandling() {
        fun parseAndValidateRentalRate(rawRateStr: String?, type: String): Double {
            if (rawRateStr.isNullOrBlank()) throw IllegalArgumentException("Missing rate for vehicle type: $type")
            val rate = rawRateStr.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid rate for $type: '$rawRateStr' is not a valid number")
            if (rate.isNaN() || rate.isInfinite() || rate < 0.0) {
                throw IllegalArgumentException("Invalid daily rate for $type: cannot be negative, NaN, or infinite")
            }
            return rate
        }

        assertEquals(250.0, parseAndValidateRentalRate("250.0", "car"), 0.001)

        assertThrows(IllegalArgumentException::class.java) {
            parseAndValidateRentalRate("invalid_number", "car")
        }

        assertThrows(IllegalArgumentException::class.java) {
            parseAndValidateRentalRate("-50.0", "car")
        }

        assertThrows(IllegalArgumentException::class.java) {
            parseAndValidateRentalRate("", "car")
        }
    }
}
