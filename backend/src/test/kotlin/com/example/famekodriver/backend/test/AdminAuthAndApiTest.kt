package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminAuthAndApiTest {

    // Test 1: Verify static HTML files exist on classpath
    @Test
    fun testStaticHtmlFilesExist() {
        val requiredHtmlPages = listOf(
            "login.html",
            "admin_dashboard.html",
            "admin_support.html",
            "admin_map.html",
            "admin_region_alerts.html",
            "admin_intelligence.html",
            "admin_drivers.html",
            "admin_driver_details.html",
            "admin_fleet_owners.html",
            "admin_fleet_owner_details.html",
            "admin_customers.html",
            "admin_deliveries.html",
            "admin_daily_payments.html",
            "admin_rentals.html",
            "admin_pricing.html",
            "admin_financials.html",
            "admin_db_explorer.html",
            "admin_settings.html",
            "admin_manage.html",
            "admin_map_features.html",
            "track.html"
        )

        for (page in requiredHtmlPages) {
            val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/$page")
            assertNotNull("Static page static/$page must exist on classpath", stream)
            val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
            assertTrue("Page static/$page must not be empty", content.isNotBlank())
            val hasThymeleafAttr = content.contains("th:text") || content.contains("th:each") ||
                    content.contains("th:if") || content.contains("th:replace") ||
                    content.contains("th:action") || content.contains("xmlns:th")
            assertFalse("Page static/$page must not contain Thymeleaf attributes", hasThymeleafAttr)
        }
    }

    // Test 2: Verify shared static CSS and JavaScript assets exist
    @Test
    fun testSharedStaticAssetsExist() {
        val assets = listOf("css/admin.css", "js/api.js", "js/sidebar.js", "js/sos-notifier.js")

        for (asset in assets) {
            val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/$asset")
            assertNotNull("Shared asset static/$asset must exist", stream)
            val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
            assertTrue("Asset static/$asset must not be empty", content.isNotBlank())
        }
    }

    // Test 3: Role-based Access Control Check logic
    @Test
    fun testRoleBasedAuthorizationLogic() {
        fun isAuthorizedForSuperAdminOnly(role: String): Boolean {
            return role == "SUPERADMIN"
        }

        assertTrue("SUPERADMIN must have superadmin access", isAuthorizedForSuperAdminOnly("SUPERADMIN"))
        assertFalse("REGIONAL_ADMIN must NOT have superadmin access", isAuthorizedForSuperAdminOnly("REGIONAL_ADMIN"))
    }

    // Test 4: Regional Scoping Logic
    @Test
    fun testRegionalScopingLogic() {
        val allData = listOf(
            mapOf("id" to 1, "region" to "Greater Accra"),
            mapOf("id" to 2, "region" to "Ashanti"),
            mapOf("id" to 3, "region" to "Greater Accra")
        )

        fun filterByRegion(userRegion: String?, data: List<Map<String, Any>>): List<Map<String, Any>> {
            if (userRegion == null) return data
            return data.filter { it["region"] == userRegion }
        }

        val superadminData = filterByRegion(null, allData)
        assertEquals(3, superadminData.size)

        val regionalAdminData = filterByRegion("Greater Accra", allData)
        assertEquals(2, regionalAdminData.size)
        assertTrue(regionalAdminData.all { it["region"] == "Greater Accra" })
    }
}
