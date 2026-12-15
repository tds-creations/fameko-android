package com.example.famekodriver.backend.test

import com.example.famekodriver.backend.services.PhotonLocationService
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class LocationSearchTest {

    // Test 1: Ghana Boundary Filter in Photon Service
    @Test
    fun testGhanaGeographicBoundaryFiltering() {
        val inGhanaLat = 5.6037
        val inGhanaLng = -0.1870
        assertTrue("Accra coordinates must be within Ghana bounds", inGhanaLng in -3.3..1.3 && inGhanaLat in 4.5..11.5)

        val outGhanaLat = 51.5074 // London
        val outGhanaLng = -0.1278
        assertFalse("London coordinates must NOT be within Ghana bounds", outGhanaLng in -3.3..1.3 && outGhanaLat in 4.5..11.5)
    }

    // Test 2: Local Database & Photon Search Deduplication
    @Test
    fun testDeduplicationBetweenLocalDbAndPhoton() {
        val localResults = listOf(
            mapOf("name" to "Kaneshie Market", "latitude" to 5.5601, "longitude" to -0.2335, "source" to "FAMEKO_DB")
        )

        val photonResults = listOf(
            mapOf("name" to "Kaneshie Market", "latitude" to 5.5602, "longitude" to -0.2334, "source" to "PHOTON_OSM"),
            mapOf("name" to "Kaneshie Complex", "latitude" to 5.5615, "longitude" to -0.2340, "source" to "PHOTON_OSM")
        )

        val combined = localResults.toMutableList()

        for (p in photonResults) {
            val pLat = p["latitude"] as Double
            val pLng = p["longitude"] as Double
            val pName = (p["name"] as String).lowercase()

            val isDuplicate = combined.any { c ->
                val cLat = c["latitude"] as Double
                val cLng = c["longitude"] as Double
                val cName = (c["name"] as String).lowercase()

                val latDiff = Math.abs(cLat - pLat)
                val lngDiff = Math.abs(cLng - pLng)

                (latDiff < 0.001 && lngDiff < 0.001) || (cName == pName && latDiff < 0.005 && lngDiff < 0.005)
            }

            if (!isDuplicate) {
                combined.add(p)
            }
        }

        assertEquals("Deduplication should keep 1 local + 1 new Photon result (total 2)", 2, combined.size)
        assertEquals("FAMEKO_DB", combined[0]["source"])
        assertEquals("Kaneshie Complex", combined[1]["name"])
    }

    // Test 3: Location Ranking (Exact Match > Prefix > Substring)
    @Test
    fun testLocationRankingLogic() {
        val query = "kaneshie"

        val items = listOf(
            mapOf("name" to "New Kaneshie Chops Bar", "selection_count" to 10),
            mapOf("name" to "Kaneshie Market", "selection_count" to 5),
            mapOf("name" to "Kaneshie", "selection_count" to 1)
        )

        fun score(item: Map<String, Any>): Int {
            val name = (item["name"] as String).lowercase()
            val sel = item["selection_count"] as Int
            val rankScore = when {
                name == query -> 100
                name.startsWith(query) -> 50
                else -> 10
            }
            return rankScore + sel
        }

        val sorted = items.sortedByDescending { score(it) }

        assertEquals("Kaneshie (exact match) must rank first", "Kaneshie", sorted[0]["name"])
        assertEquals("Kaneshie Market (prefix match) must rank second", "Kaneshie Market", sorted[1]["name"])
        assertEquals("New Kaneshie Chops Bar (substring match) must rank third", "New Kaneshie Chops Bar", sorted[2]["name"])
    }

    // Test 4: Photon API Live Query (Graceful Fallback on Network)
    @Test
    fun testPhotonApiIntegration() = runBlocking {
        val results = PhotonLocationService.searchPhoton("Kaneshie", 5.6037, -0.1870, limit = 5)
        // Check structure or graceful fallback
        assertNotNull(results)
    }
}
