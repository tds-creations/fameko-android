package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminSidebarMigrationTest {

    // Test 1: Verify static/js/sidebar.js exists on classpath
    @Test
    fun testSidebarJsExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/js/sidebar.js")
        assertNotNull("static/js/sidebar.js must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/js/sidebar.js content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify all 17 original navigation items are present in sidebar.js
    @Test
    fun testAllOriginalNavigationItemsPresent() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/js/sidebar.js")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val expectedTitles = listOf(
            "Dashboard",
            "Support Chat",
            "Live Map",
            "Regional Alerts",
            "Intelligence",
            "Drivers",
            "Fleet Owners",
            "Customers",
            "Deliveries",
            "Daily Payments",
            "Rental Requests",
            "Pricing",
            "Financials",
            "Database",
            "Settings",
            "Regional Admins",
            "Logout"
        )

        for (title in expectedTitles) {
            assertTrue("Sidebar must contain navigation item title '$title'", content.contains(title))
        }
    }

    // Test 3: Verify all original destination routes are present
    @Test
    fun testAllOriginalDestinationRoutesPresent() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/js/sidebar.js")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val expectedRoutes = listOf(
            "/admin/dashboard",
            "/admin/support",
            "/admin/map",
            "/admin/region-alerts",
            "/admin/intelligence",
            "/admin/drivers",
            "/admin/fleet-owners",
            "/admin/customers",
            "/admin/deliveries",
            "/admin/daily-payments",
            "/admin/rentals",
            "/admin/pricing",
            "/admin/financials",
            "/admin/database",
            "/admin/settings",
            "/admin/admins",
            "/admin/logout"
        )

        for (route in expectedRoutes) {
            assertTrue("Sidebar must contain route '$route'", content.contains("window.location='$route'"))
        }
    }

    // Test 4: Verify Superadmin role check and superadmin-only class
    @Test
    fun testRoleBasedVisibilityLogic() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/js/sidebar.js")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Sidebar must fetch user info from getAdminUser()", content.contains("getAdminUser()"))
        assertTrue("Sidebar must check for SUPERADMIN role", content.contains("user.role === 'SUPERADMIN'"))
        assertTrue("Sidebar must toggle superadmin-only class", content.contains("superadmin-only"))
    }

    // Test 5: Verify collapse toggle & state persistence in localStorage
    @Test
    fun testToggleSidebarAndLocalStorage() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/js/sidebar.js")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Sidebar must define toggleSidebar() function", content.contains("function toggleSidebar()"))
        assertTrue("Sidebar must store collapsed state in localStorage", content.contains("localStorage.setItem('sidebarCollapsed'"))
    }
}
