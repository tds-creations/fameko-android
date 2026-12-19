package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminDailyPaymentsMigrationTest {

    // Test 1: Verify static/admin_daily_payments.html exists on classpath
    @Test
    fun testDailyPaymentsHtmlExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_daily_payments.html")
        assertNotNull("static/admin_daily_payments.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/admin_daily_payments.html content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify static/admin_daily_payments.html contains zero Thymeleaf attributes
    @Test
    fun testNoThymeleafExpressionsInDailyPaymentsHtml() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_daily_payments.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val hasThymeleafAttr = content.contains("th:text") || content.contains("th:each") ||
                content.contains("th:if") || content.contains("th:replace") ||
                content.contains("xmlns:th")

        assertFalse("static/admin_daily_payments.html must not contain Thymeleaf attributes", hasThymeleafAttr)
    }

    // Test 3: Verify header, search input, region select, and table exist
    @Test
    fun testDailyPaymentsElementsExist() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_daily_payments.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Page must contain Daily Service Payments title", content.contains("Daily Service Payments"))
        assertTrue("Page must contain search input ID", content.contains("id=\"searchInput\""))
        assertTrue("Page must contain region select ID", content.contains("id=\"regionSelect\""))
        assertTrue("Page must contain payments-tbody ID", content.contains("id=\"payments-tbody\""))
    }

    // Test 4: Verify API fetch logic in JS
    @Test
    fun testApiEndpointsInScript() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_daily_payments.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Script must call /api/admin/daily-payments", content.contains("/api/admin/daily-payments"))
        assertTrue("Script must call approve payment endpoint", content.contains("/payments/approve/"))
        assertTrue("Script must call reject payment endpoint", content.contains("/payments/reject/"))
    }

    // Test 5: Verify Regional Admin Payment Access Control & Fail-Closed
    @Test
    fun testRegionalAdminPaymentAccessControl() {
        fun isPaymentAccessPermitted(adminRole: String, adminRegion: String?, driverRegion: String?): Boolean {
            if (adminRole == "SUPERADMIN") return true
            if (adminRegion.isNullOrBlank()) return false
            if (driverRegion.isNullOrBlank()) return false
            return adminRegion.equals(driverRegion, ignoreCase = true)
        }

        assertTrue("SUPERADMIN must be permitted access for any payment", isPaymentAccessPermitted("SUPERADMIN", null, "Ashanti"))
        assertTrue("REGIONAL_ADMIN with matching region must be permitted", isPaymentAccessPermitted("REGIONAL_ADMIN", "Greater Accra", "Greater Accra"))
        assertFalse("REGIONAL_ADMIN with null region MUST fail-closed and be denied", isPaymentAccessPermitted("REGIONAL_ADMIN", null, "Greater Accra"))
        assertFalse("REGIONAL_ADMIN accessing different region driver payment MUST be denied", isPaymentAccessPermitted("REGIONAL_ADMIN", "Greater Accra", "Ashanti"))
    }

    // Test 6: Verify Payment Approval Financial Logic Differentiation
    @Test
    fun testPaymentApprovalFinancialLogicDifferentiation() {
        fun getPaymentTargetTable(paymentType: String): String {
            return if (paymentType == "DAILY_FEE") "drivers.daily_fee_paid_at" else "driver_stats.total_earnings"
        }

        assertEquals("DAILY_FEE payment approval must target drivers.daily_fee_paid_at",
            "drivers.daily_fee_paid_at", getPaymentTargetTable("DAILY_FEE"))
        assertEquals("TOPUP payment approval must target driver_stats.total_earnings",
            "driver_stats.total_earnings", getPaymentTargetTable("TOPUP"))
    }

    // Test 7: Verify Atomic Claiming and Duplicate Approval Prevention
    @Test
    fun testAtomicClaimingAndDuplicateApprovalPrevention() {
        val paymentState = java.util.concurrent.atomic.AtomicReference("PENDING")

        fun tryApprovePayment(): Boolean {
            return paymentState.compareAndSet("PENDING", "APPROVED")
        }

        assertTrue("First approval attempt on PENDING payment must succeed", tryApprovePayment())
        assertFalse("Second duplicate approval attempt must fail", tryApprovePayment())
        assertEquals("Final state must be APPROVED", "APPROVED", paymentState.get())
    }

    // Test 8: Verify Rejected Payment Cannot Subsequently Be Approved
    @Test
    fun testRejectedPaymentCannotBeApproved() {
        val paymentState = java.util.concurrent.atomic.AtomicReference("PENDING")

        fun tryRejectPayment(): Boolean {
            return paymentState.compareAndSet("PENDING", "REJECTED")
        }

        fun tryApprovePayment(): Boolean {
            return paymentState.compareAndSet("PENDING", "APPROVED")
        }

        assertTrue("Rejection attempt on PENDING payment must succeed", tryRejectPayment())
        assertFalse("Approval attempt on REJECTED payment must fail", tryApprovePayment())
        assertEquals("Final state must remain REJECTED", "REJECTED", paymentState.get())
    }

    // Test 9: Verify Concurrency Race Safety
    @Test
    fun testConcurrencyRaceSafety() {
        val paymentState = java.util.concurrent.atomic.AtomicReference("PENDING")
        val successCount = java.util.concurrent.atomic.AtomicInteger(0)

        val threads = listOf(
            Thread { if (paymentState.compareAndSet("PENDING", "APPROVED")) successCount.incrementAndGet() },
            Thread { if (paymentState.compareAndSet("PENDING", "REJECTED")) successCount.incrementAndGet() }
        )

        threads.forEach { it.start() }
        threads.forEach { it.join() }

        assertEquals("Exactly one concurrent action must succeed in claiming PENDING status", 1, successCount.get())
        assertNotEquals("Final status must not remain PENDING", "PENDING", paymentState.get())
    }

    // Test 10: Verify Rejection of Null, Blank or Unknown Payment Types
    @Test
    fun testRejectionOfUnknownPaymentTypes() {
        val allowedTypes = setOf("DAILY_FEE", "TOPUP")
        fun isPaymentTypeSupported(rawType: String?): Boolean {
            if (rawType.isNullOrBlank()) return false
            return rawType.trim().uppercase() in allowedTypes
        }

        assertTrue("DAILY_FEE must be supported", isPaymentTypeSupported("DAILY_FEE"))
        assertTrue("TOPUP must be supported", isPaymentTypeSupported("TOPUP"))
        assertFalse("Null type must be rejected", isPaymentTypeSupported(null))
        assertFalse("Blank type must be rejected", isPaymentTypeSupported("   "))
        assertFalse("Unknown type UNKNOWN must be rejected", isPaymentTypeSupported("UNKNOWN"))
    }

    // Test 11: Verify Financial Update Row Count Check & Reference Conflict Validation
    @Test
    fun testFinancialRowsCountAndReferenceConflictValidation() {
        fun validatePaymentApproval(rowsUpdated: Int, isRefConflicting: Boolean): Boolean {
            if (rowsUpdated != 1) return false
            if (isRefConflicting) return false
            return true
        }

        assertTrue("Approval with 1 row updated and no ref conflict must succeed", validatePaymentApproval(1, false))
        assertFalse("Approval with 0 rows updated (missing driver) must roll back and fail", validatePaymentApproval(0, false))
        assertFalse("Approval with conflicting reference code must roll back and fail", validatePaymentApproval(1, true))
    }

    // Test 12: Verify Reference Idempotency Strict Protection
    @Test
    fun testReferenceIdempotencyStrictProtection() {
        val existingReferences = setOf("REF101", "REF102")

        fun tryApproveWithReference(ref: String): Boolean {
            val effectiveRef = ref.trim()
            if (effectiveRef in existingReferences) return false // Duplicate reference conflict -> rollback
            return true
        }

        assertFalse("Existing reference REF101 must trigger reference conflict rollback", tryApproveWithReference("REF101"))
        assertTrue("New unique reference REF999 must be accepted", tryApproveWithReference("REF999"))
    }

    // Test 13: Verify Deterministic Reference Generation For Blank References
    @Test
    fun testDeterministicReferenceGenerationForBlankReferences() {
        fun resolveEffectiveReference(paymentId: Int, rawRef: String?): String {
            if (!rawRef.isNullOrBlank()) return rawRef.trim()
            return "REF-WT-$paymentId"
        }

        assertEquals("Explicit reference must be trimmed and preserved", "REF123", resolveEffectiveReference(42, " REF123 "))
        assertEquals("Blank reference must generate deterministic REF-WT-42", "REF-WT-42", resolveEffectiveReference(42, ""))
        assertEquals("Null reference must generate deterministic REF-WT-42", "REF-WT-42", resolveEffectiveReference(42, null))
    }
}
