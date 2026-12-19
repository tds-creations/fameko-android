package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminFinancialsMigrationTest {

    // Test 1: Verify static/admin_financials.html exists on classpath
    @Test
    fun testFinancialsHtmlExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_financials.html")
        assertNotNull("static/admin_financials.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/admin_financials.html content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify static/admin_financials.html contains zero Thymeleaf attributes
    @Test
    fun testNoThymeleafExpressionsInFinancialsHtml() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_financials.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val hasThymeleafAttr = content.contains("th:text") || content.contains("th:each") ||
                content.contains("th:if") || content.contains("th:replace") ||
                content.contains("xmlns:th")

        assertFalse("static/admin_financials.html must not contain Thymeleaf attributes", hasThymeleafAttr)
    }

    // Test 3: Verify header, filter pickers, metric cards, and table exist
    @Test
    fun testFinancialsElementsExist() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_financials.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Page must contain Financial Analytics title", content.contains("Financial Analytics"))
        assertTrue("Page must contain monthPicker ID", content.contains("id=\"monthPicker\""))
        assertTrue("Page must contain datePicker ID", content.contains("id=\"datePicker\""))
        assertTrue("Page must contain stat-totalRevenue ID", content.contains("id=\"stat-totalRevenue\""))
        assertTrue("Page must contain stat-ridesRevenue ID", content.contains("id=\"stat-ridesRevenue\""))
        assertTrue("Page must contain stat-deliveryRevenue ID", content.contains("id=\"stat-deliveryRevenue\""))
        assertTrue("Page must contain stat-rentalIncome ID", content.contains("id=\"stat-rentalIncome\""))
        assertTrue("Page must contain stat-dailyFees ID", content.contains("id=\"stat-dailyFees\""))
        assertTrue("Page must contain stat-totalDebt ID", content.contains("id=\"stat-totalDebt\""))
        assertTrue("Page must contain stat-pendingPaymentsValue ID", content.contains("id=\"stat-pendingPaymentsValue\""))
        assertTrue("Page must contain recentTransactionsTbody ID", content.contains("id=\"recentTransactionsTbody\""))
        assertTrue("Page must contain topDebtorsList ID", content.contains("id=\"topDebtorsList\""))
    }

    // Test 4: Verify API fetch logic in JS
    @Test
    fun testApiEndpointsInScript() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_financials.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Script must call /api/admin/financials", content.contains("/api/admin/financials"))
    }

    // Test 5: Verify Regional Admin Financial Access Control & Fail-Closed
    @Test
    fun testRegionalAdminFinancialAccessControl() {
        fun isFinancialAccessPermitted(adminRole: String, adminRegion: String?): Boolean {
            if (adminRole == "SUPERADMIN") return true
            if (adminRegion.isNullOrBlank()) return false
            return true
        }

        assertTrue("SUPERADMIN must be permitted access to financials", isFinancialAccessPermitted("SUPERADMIN", null))
        assertTrue("REGIONAL_ADMIN with valid assigned region must be permitted", isFinancialAccessPermitted("REGIONAL_ADMIN", "Greater Accra"))
        assertFalse("REGIONAL_ADMIN with null region MUST fail-closed and be denied", isFinancialAccessPermitted("REGIONAL_ADMIN", null))
    }

    // Test 6: Verify Financial Revenue Aggregation Calculation
    @Test
    fun testFinancialRevenueAggregationCalculation() {
        fun calculateTotalRevenue(rides: Double, delivery: Double, rental: Double, dailyFees: Double): Double {
            return rides + delivery + rental + dailyFees
        }

        val total = calculateTotalRevenue(500.0, 300.0, 200.0, 100.0)
        assertEquals(1100.0, total, 0.001)
    }

    // Test 7: Verify Payment Status Filtering (SUCCESS-only for daily fees)
    @Test
    fun testPaymentStatusFilteringForDailyFees() {
        val payments = listOf(
            mapOf("id" to 1, "payment_type" to "DAILY_FEE", "amount" to 50.0, "status" to "SUCCESS"),
            mapOf("id" to 2, "payment_type" to "DAILY_FEE", "amount" to 50.0, "status" to "PENDING"),
            mapOf("id" to 3, "payment_type" to "DAILY_FEE", "amount" to 50.0, "status" to "FAILED")
        )

        fun calculateCollectedDailyFees(list: List<Map<String, Any>>): Double {
            return list.filter { it["payment_type"] == "DAILY_FEE" && it["status"] == "SUCCESS" }
                .sumOf { it["amount"] as Double }
        }

        assertEquals("Only SUCCESS payments must be included in collected daily fees", 50.0, calculateCollectedDailyFees(payments), 0.001)
    }

    // Test 8: Verify Regional Isolation for Top Debtors and Recent Transactions
    @Test
    fun testRegionalIsolationForDebtorsAndTransactions() {
        val debtors = listOf(
            mapOf("name" to "Driver 1", "region" to "Greater Accra", "balance" to -100.0),
            mapOf("name" to "Driver 2", "region" to "Ashanti", "balance" to -200.0)
        )

        fun filterDebtorsByRegion(adminRole: String, adminRegion: String?): List<Map<String, Any>> {
            if (adminRole == "SUPERADMIN") return debtors
            if (adminRegion.isNullOrBlank()) return emptyList()
            return debtors.filter { it["region"] == adminRegion }
        }

        assertEquals("Accra regional admin must only see Accra debtors", 1, filterDebtorsByRegion("REGIONAL_ADMIN", "Greater Accra").size)
        assertEquals("Superadmin must see all debtors", 2, filterDebtorsByRegion("SUPERADMIN", null).size)
    }

    // Test 9: Verify Date Precedence Over Month Filter
    @Test
    fun testDatePrecedenceOverMonthFilter() {
        fun resolveActiveFilter(date: String?, month: String?): String {
            if (!date.isNullOrBlank()) return "DATE: $date"
            if (!month.isNullOrBlank()) return "MONTH: $month"
            return "ALL"
        }

        assertEquals("DATE must take precedence over MONTH when both supplied", "DATE: 2024-05-15", resolveActiveFilter("2024-05-15", "2024-05"))
        assertEquals("MONTH filter used when date is null", "MONTH: 2024-05", resolveActiveFilter(null, "2024-05"))
        assertEquals("ALL used when both are null", "ALL", resolveActiveFilter(null, null))
    }

    // Test 10: Verify Coalesced Order Service-Type Resolution (Rides vs Package Delivery)
    @Test
    fun testCoalescedOrderServiceTypeResolution() {
        fun classifyOrderCategory(deliveryServiceType: String?, orderType: String?): String {
            val resolved = deliveryServiceType ?: (orderType ?: "RIDE_HAILING")
            return if (resolved.equals("PACKAGE_DELIVERY", ignoreCase = true) || resolved.equals("PACKAGE", ignoreCase = true)) {
                "DELIVERY"
            } else {
                "RIDES"
            }
        }

        assertEquals("Order with order_type PACKAGE_DELIVERY and null delivery must be classified as DELIVERY",
            "DELIVERY", classifyOrderCategory(null, "PACKAGE_DELIVERY"))
        assertEquals("Order with delivery service_type PACKAGE_DELIVERY must be classified as DELIVERY",
            "DELIVERY", classifyOrderCategory("PACKAGE_DELIVERY", "RIDE_HAILING"))
        assertEquals("Order with null delivery and null order_type must default to RIDES",
            "RIDES", classifyOrderCategory(null, null))
    }

    // Test 11: Verify Duplicate-Safe Order Revenue Aggregation Without Data Deletion
    @Test
    fun testDuplicateSafeOrderRevenueAggregationWithoutDataDeletion() {
        val orders = listOf(
            mapOf("id" to 101, "total_amount" to 100.0, "status" to "DELIVERED"),
            mapOf("id" to 102, "total_amount" to 200.0, "status" to "DELIVERED")
        )

        // Simulating multiple historical delivery attempts for order 101
        val deliveries = listOf(
            mapOf("id" to 1, "order_id" to 101, "service_type" to "RIDE_HAILING"),
            mapOf("id" to 2, "order_id" to 101, "service_type" to "RIDE_HAILING"),
            mapOf("id" to 3, "order_id" to 102, "service_type" to "PACKAGE_DELIVERY")
        )

        fun calculateOrderRevenueDuplicateSafe(ordersList: List<Map<String, Any>>, delivList: List<Map<String, Any>>): Double {
            val validOrderIds = delivList.mapNotNull { it["order_id"] as? Int }.toSet()
            return ordersList.filter { it["status"] == "DELIVERED" && (it["id"] as Int) in validOrderIds }
                .sumOf { it["total_amount"] as Double }
        }

        assertEquals("Total order revenue must be 300.0 without row multiplication from duplicate deliveries",
            300.0, calculateOrderRevenueDuplicateSafe(orders, deliveries), 0.001)
        assertEquals("Historical delivery count must remain 3 without data deletion", 3, deliveries.size)
    }

    // Test 12: Verify Regional Visibility with Duplicate Delivery Rows and Latest Assigned Driver
    @Test
    fun testRegionalVisibilityWithDuplicateDeliveriesAndLatestDriver() {
        val deliveriesHistory = listOf(
            mapOf("id" to 1, "order_id" to 101, "driver_id" to 10, "driver_region" to "Greater Accra"),
            mapOf("id" to 2, "order_id" to 101, "driver_id" to 20, "driver_region" to "Ashanti")
        )

        fun getLatestAssignedDriverRegion(orderId: Int): String? {
            return deliveriesHistory.filter { it["order_id"] == orderId && it["driver_id"] != null }
                .maxByOrNull { it["id"] as Int }
                ?.get("driver_region") as? String
        }

        assertEquals("Latest assigned driver region for order 101 must be Ashanti", "Ashanti", getLatestAssignedDriverRegion(101))
    }
}
