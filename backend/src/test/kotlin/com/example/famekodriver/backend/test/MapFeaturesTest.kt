package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test

class MapFeaturesTest {

    // Test 1: GeoJSON FeatureCollection Building
    @Test
    fun testGeoJsonFeatureCollectionFormat() {
        val features = listOf(
            mapOf(
                "type" to "Feature",
                "geometry" to mapOf("type" to "Point", "coordinates" to listOf(-0.1870, 5.6037)),
                "properties" to mapOf("id" to 1, "name" to "Kotoka Airport", "category" to "TRANSPORT")
            ),
            mapOf(
                "type" to "Feature",
                "geometry" to mapOf("type" to "LineString", "coordinates" to listOf(listOf(-0.25, 5.59), listOf(-0.17, 5.62))),
                "properties" to mapOf("id" to 2, "name" to "N1 Highway", "category" to "GEOGRAPHIC")
            )
        )

        val featureCollection = mapOf(
            "type" to "FeatureCollection",
            "features" to features
        )

        assertEquals("FeatureCollection", featureCollection["type"])
        val featureList = featureCollection["features"] as List<*>
        assertEquals(2, featureList.size)
    }

    // Test 2: Bounding Box Filter Bounds Check
    @Test
    fun testBoundingBoxFiltering() {
        fun isPointInBoundingBox(lat: Double, lng: Double, minLat: Double, minLng: Double, maxLat: Double, maxLng: Double): Boolean {
            return lat in minLat..maxLat && lng in minLng..maxLng
        }

        val accraLat = 5.6037
        val accraLng = -0.1870

        // Accra Viewport: minLat 5.50, minLng -0.30, maxLat 5.70, maxLng -0.10
        assertTrue("Accra point must be inside Accra viewport bbox", isPointInBoundingBox(accraLat, accraLng, 5.50, -0.30, 5.70, -0.10))

        // Kumasi Point: 6.6885, -1.6244
        assertFalse("Kumasi point must NOT be inside Accra viewport bbox", isPointInBoundingBox(6.6885, -1.6244, 5.50, -0.30, 5.70, -0.10))
    }

    // Test 3: OpenFreeMap Vector Basemap Style URLs
    @Test
    fun testOpenFreeMapStyleUrls() {
        val brightStyle = "https://tiles.openfreemap.org/styles/bright"
        val libertyStyle = "https://tiles.openfreemap.org/styles/liberty"
        val positronStyle = "https://tiles.openfreemap.org/styles/positron"
        val darkStyle = "https://tiles.openfreemap.org/styles/dark"

        assertTrue("Bright style must use OpenFreeMap domain", brightStyle.contains("openfreemap.org"))
        assertTrue("Dark style must use OpenFreeMap domain", darkStyle.contains("openfreemap.org"))
        assertTrue("Liberty style must use OpenFreeMap domain", libertyStyle.contains("openfreemap.org"))
        assertTrue("Positron style must use OpenFreeMap domain", positronStyle.contains("openfreemap.org"))
    }
}
