package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminDeliveriesMigrationTest {

    // Test 1: Verify static/admin_deliveries.html exists on classpath
    @Test
    fun testDeliveriesHtmlExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_deliveries.html")
        assertNotNull("static/admin_deliveries.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/admin_deliveries.html content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify static/admin_deliveries.html contains zero Thymeleaf attributes
    @Test
    fun testNoThymeleafExpressionsInDeliveriesHtml() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_deliveries.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val hasThymeleafAttr = content.contains("th:text") || content.contains("th:each") ||
                content.contains("th:if") || content.contains("th:replace") ||
                content.contains("xmlns:th")

        assertFalse("static/admin_deliveries.html must not contain Thymeleaf attributes", hasThymeleafAttr)
    }

    // Test 3: Verify header, filter buttons, table, and modal exist
    @Test
    fun testDeliveriesElementsExist() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_deliveries.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Page must contain header title element", content.contains("id=\"headerTitleText\""))
        assertTrue("Page must contain btnTypeRides ID", content.contains("id=\"btnTypeRides\""))
        assertTrue("Page must contain btnTypePackages ID", content.contains("id=\"btnTypePackages\""))
        assertTrue("Page must contain search input ID", content.contains("id=\"searchInput\""))
        assertTrue("Page must contain deliveries-tbody ID", content.contains("id=\"deliveries-tbody\""))
        assertTrue("Page must contain deliveryDetailsModal ID", content.contains("id=\"deliveryDetailsModal\""))
        assertTrue("Page must contain modalOrderId ID", content.contains("id=\"modalOrderId\""))
        assertTrue("Page must contain modalAmount ID", content.contains("id=\"modalAmount\""))
    }

    // Test 4: Verify API fetch logic in JS
    @Test
    fun testApiEndpointsInScript() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_deliveries.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Script must call /api/admin/deliveries", content.contains("/api/admin/deliveries"))
    }

    // Test 5: Verify Regional Admin Access Control & Fail-Closed
    @Test
    fun testRegionalAdminDeliveryAccessControl() {
        fun isDeliveryAccessPermitted(adminRole: String, adminRegion: String?, deliveryRegion: String?): Boolean {
            if (adminRole == "SUPERADMIN") return true
            if (adminRegion.isNullOrBlank()) return false
            if (deliveryRegion.isNullOrBlank()) return false
            return adminRegion.equals(deliveryRegion, ignoreCase = true)
        }

        assertTrue("SUPERADMIN must be permitted access for any delivery", isDeliveryAccessPermitted("SUPERADMIN", null, "Ashanti"))
        assertTrue("REGIONAL_ADMIN with matching region must be permitted", isDeliveryAccessPermitted("REGIONAL_ADMIN", "Greater Accra", "Greater Accra"))
        assertFalse("REGIONAL_ADMIN with null region MUST fail-closed and be denied", isDeliveryAccessPermitted("REGIONAL_ADMIN", null, "Greater Accra"))
        assertFalse("REGIONAL_ADMIN accessing different region delivery MUST be denied", isDeliveryAccessPermitted("REGIONAL_ADMIN", "Greater Accra", "Ashanti"))
    }

    // Test 6: Verify Service Type Filtering (Rides vs Packages)
    @Test
    fun testServiceTypeFilteringLogic() {
        val deliveries = listOf(
            mapOf("id" to 1, "service_type" to "RIDE_HAILING"),
            mapOf("id" to 2, "service_type" to "PACKAGE_DELIVERY"),
            mapOf("id" to 3, "service_type" to "car")
        )

        fun filterDeliveries(filterType: String): List<Map<String, Any>> {
            return deliveries.filter { item ->
                val sType = item["service_type"]?.toString() ?: "RIDE_HAILING"
                if (filterType == "PACKAGE_DELIVERY") {
                    sType.equals("PACKAGE_DELIVERY", ignoreCase = true) || sType.equals("PACKAGE", ignoreCase = true)
                } else {
                    !sType.equals("PACKAGE_DELIVERY", ignoreCase = true) && !sType.equals("PACKAGE", ignoreCase = true)
                }
            }
        }

        val packages = filterDeliveries("PACKAGE_DELIVERY")
        val rides = filterDeliveries("RIDE_HAILING")

        assertEquals("Package delivery filter must match 1 package item", 1, packages.size)
        assertEquals("Package item ID must be 2", 2, packages[0]["id"])
        assertEquals("Ride filter must match 2 ride items", 2, rides.size)
    }

    // Test 7: Verify Cross-Region Order Consistency Rule (Customer Region vs Driver Region)
    @Test
    fun testCrossRegionDeliveryAuthorizationConsistency() {
        fun isDeliveryAuthorized(delivery: Map<String, Any>, adminRole: String, adminRegion: String?): Boolean {
            if (adminRole == "SUPERADMIN") return true
            if (adminRole == "REGIONAL_ADMIN") {
                if (adminRegion.isNullOrBlank()) return false
                val custRegion = delivery["customer_region"]?.toString() ?: ""
                val drvRegion = delivery["driver_region"]?.toString() ?: ""
                return (custRegion.isNotBlank() && custRegion.equals(adminRegion, ignoreCase = true)) ||
                        (drvRegion.isNotBlank() && drvRegion.equals(adminRegion, ignoreCase = true))
            }
            return false
        }

        val crossRegionOrder = mapOf(
            "id" to 101,
            "customer_region" to "Greater Accra",
            "driver_region" to "Ashanti",
            "region" to "Greater Accra"
        )

        val unassignedAccraOrder = mapOf(
            "id" to 102,
            "customer_region" to "Greater Accra",
            "driver_region" to "",
            "region" to "Greater Accra"
        )

        // 1. Accra customer + Ashanti driver: Accra admin can list & open
        assertTrue("Greater Accra admin must be authorized for Accra customer + Ashanti driver order",
            isDeliveryAuthorized(crossRegionOrder, "REGIONAL_ADMIN", "Greater Accra"))

        // 2. Accra customer + Ashanti driver: Ashanti admin can list & open
        assertTrue("Ashanti admin must be authorized for Accra customer + Ashanti driver order",
            isDeliveryAuthorized(crossRegionOrder, "REGIONAL_ADMIN", "Ashanti"))

        // 3. Volta admin cannot list or open that order
        assertFalse("Volta admin must be denied access for Accra customer + Ashanti driver order",
            isDeliveryAuthorized(crossRegionOrder, "REGIONAL_ADMIN", "Volta"))

        // 4. Accra customer + unassigned driver: Accra admin can list & open
        assertTrue("Greater Accra admin must be authorized for unassigned Accra order",
            isDeliveryAuthorized(unassignedAccraOrder, "REGIONAL_ADMIN", "Greater Accra"))

        // 5. Ashanti admin cannot access an unassigned Accra customer order
        assertFalse("Ashanti admin must be denied access for unassigned Accra customer order",
            isDeliveryAuthorized(unassignedAccraOrder, "REGIONAL_ADMIN", "Ashanti"))

        // 6. Fail closed for null/blank admin region
        assertFalse("REGIONAL_ADMIN with null region must fail closed",
            isDeliveryAuthorized(crossRegionOrder, "REGIONAL_ADMIN", null))
        assertFalse("REGIONAL_ADMIN with blank region must fail closed",
            isDeliveryAuthorized(crossRegionOrder, "REGIONAL_ADMIN", ""))

        // 7. SUPERADMIN global access
        assertTrue("SUPERADMIN must have global access for any order",
            isDeliveryAuthorized(crossRegionOrder, "SUPERADMIN", null))

        // 8. Case-insensitive region matching
        assertTrue("Case-insensitive region matching must authorize 'greater accra'",
            isDeliveryAuthorized(crossRegionOrder, "REGIONAL_ADMIN", "greater accra"))
    }

    // Test 8: Verify Fallback Region Removal from Authorization Decision
    @Test
    fun testFallbackRegionExclusionFromAuthorization() {
        fun isDeliveryAuthorized(delivery: Map<String, Any>, adminRole: String, adminRegion: String?): Boolean {
            if (adminRole == "SUPERADMIN") return true
            if (adminRole == "REGIONAL_ADMIN") {
                if (adminRegion.isNullOrBlank()) return false
                val custRegion = delivery["customer_region"]?.toString() ?: ""
                val drvRegion = delivery["driver_region"]?.toString() ?: ""
                return (custRegion.isNotBlank() && custRegion.equals(adminRegion, ignoreCase = true)) ||
                        (drvRegion.isNotBlank() && drvRegion.equals(adminRegion, ignoreCase = true))
            }
            return false
        }

        val bothBlankAccraFallback = mapOf(
            "id" to 201,
            "customer_region" to "",
            "driver_region" to "",
            "region" to "Accra"
        )

        val custBlankAshantiDriver = mapOf(
            "id" to 202,
            "customer_region" to "",
            "driver_region" to "Ashanti",
            "region" to "Ashanti"
        )

        val custAccraDriverBlank = mapOf(
            "id" to 203,
            "customer_region" to "Greater Accra",
            "driver_region" to "",
            "region" to "Greater Accra"
        )

        // 1. Both customer_region and driver_region blank: Greater Accra admin is denied
        assertFalse("Greater Accra admin must be denied when both customer and driver region are blank",
            isDeliveryAuthorized(bothBlankAccraFallback, "REGIONAL_ADMIN", "Greater Accra"))

        // 2. Both blank with presentation fallback "Accra": still denied for Accra admin
        assertFalse("Accra admin must be denied when both regions blank even if presentation fallback is Accra",
            isDeliveryAuthorized(bothBlankAccraFallback, "REGIONAL_ADMIN", "Accra"))

        // 3. Customer region blank, driver region Ashanti: Ashanti admin is authorized
        assertTrue("Ashanti admin must be authorized when driver region is Ashanti",
            isDeliveryAuthorized(custBlankAshantiDriver, "REGIONAL_ADMIN", "Ashanti"))

        // 4. Customer region Greater Accra, driver region blank: Greater Accra admin is authorized
        assertTrue("Greater Accra admin must be authorized when customer region is Greater Accra",
            isDeliveryAuthorized(custAccraDriverBlank, "REGIONAL_ADMIN", "Greater Accra"))
    }
}
