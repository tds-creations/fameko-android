package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminMapMigrationTest {

    // Test 1: Verify static/admin_map.html exists on classpath
    @Test
    fun testMapHtmlExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_map.html")
        assertNotNull("static/admin_map.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/admin_map.html content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify static/admin_map.html contains zero Thymeleaf attributes
    @Test
    fun testNoThymeleafExpressionsInMapHtml() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_map.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val hasThymeleafAttr = content.contains("th:text") || content.contains("th:each") ||
                content.contains("th:if") || content.contains("th:replace") ||
                content.contains("xmlns:th")

        assertFalse("static/admin_map.html must not contain Thymeleaf attributes", hasThymeleafAttr)
    }

    // Test 3: Verify map element, overlay containers, and weather widget exist
    @Test
    fun testMapContainerAndOverlayElementsExist() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_map.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Map HTML must contain heading title", content.contains("Live Fleet Tracking"))
        assertTrue("Map HTML must contain live-map container ID", content.contains("id=\"live-map\""))
        assertTrue("Map HTML must contain SOS alert container ID", content.contains("id=\"sos-alert-container\""))
        assertTrue("Map HTML must contain SOS list ID", content.contains("id=\"sos-list\""))
        assertTrue("Map HTML must contain weather widget ID", content.contains("id=\"weather-widget\""))
        assertTrue("Map HTML must contain online drivers count ID", content.contains("id=\"online-drivers-count\""))
        assertTrue("Map HTML must contain active SOS count ID", content.contains("id=\"active-sos-count\""))
    }

    // Test 4: Verify map tile sources, rain radar, weather and API endpoints
    @Test
    fun testMapTileSourcesAndApis() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_map.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Script must use OpenStreetMap tile layer", content.contains("tile.openstreetmap.org"))
        assertTrue("Script must use RainViewer radar API", content.contains("tilecache.rainviewer.com"))
        assertTrue("Script must call /api/admin/live-locations", content.contains("/api/admin/live-locations"))
        assertTrue("Script must call /api/admin/active-sos", content.contains("/api/admin/active-sos"))
        assertTrue("Script must define getTopDownCarSvg() function", content.contains("function getTopDownCarSvg"))
        assertTrue("Script must define focusSOS() function", content.contains("window.focusSOS ="))
        assertTrue("Script must define resolveSOS() function", content.contains("window.resolveSOS ="))
    }
}
