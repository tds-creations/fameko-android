package com.example.famekodriver.backend.test

import com.example.famekodriver.backend.services.GhanaRegionDetector
import org.junit.Assert.*
import org.junit.Test

class CrossRegionMovementTest {

    // Test 1: Driver remains in registered region (Greater Accra) -> No alert
    @Test
    fun testDriverInRegisteredRegionProducesNoAlert() {
        val registeredRegion = "Greater Accra"

        // Latitude & Longitude in central Accra (Ridge / Osu)
        val lat = 5.5560
        val lng = -0.1969

        val detectedRegion = GhanaRegionDetector.detectRegion(lat, lng)
        assertNotNull("Accra coordinates must be detected", detectedRegion)
        assertEquals("Greater Accra", detectedRegion)

        val isCrossRegion = !detectedRegion.equals(registeredRegion, ignoreCase = true)
        assertFalse("Driver in home region must NOT trigger cross-region alert", isCrossRegion)
    }

    // Test 2: Driver registered in Greater Accra enters Eastern Region -> Exactly 1 Alert
    @Test
    fun testDriverEnteringForeignRegionTriggersAlert() {
        val registeredRegion = "Greater Accra"

        // Latitude & Longitude in Koforidua, Eastern Region
        val lat = 6.0941
        val lng = -0.2591

        val detectedRegion = GhanaRegionDetector.detectRegion(lat, lng)
        assertNotNull("Koforidua coordinates must detect Eastern Region", detectedRegion)
        assertEquals("Eastern Region", detectedRegion)

        val isCrossRegion = !detectedRegion.equals(registeredRegion, ignoreCase = true)
        assertTrue("Driver in Eastern Region must trigger cross-region alert", isCrossRegion)
    }

    // Test 3: State lock prevents duplicate alerts while driver stays in same foreign region
    @Test
    fun testNoDuplicateAlertsWhileStayingInSameForeignRegion() {
        val regionStateMap = mutableMapOf<Int, String>()

        fun checkAndSetRegionState(driverId: Int, currentRegion: String): Boolean {
            val lastRegion = regionStateMap[driverId]
            return if (lastRegion.equals(currentRegion, ignoreCase = true)) {
                false // Already alerted, suppress duplicate
            } else {
                regionStateMap[driverId] = currentRegion
                true // Transition, trigger alert
            }
        }

        val driverId = 101
        val foreignRegion = "Eastern Region"

        // Update 1: First entry into Eastern Region
        assertTrue("First location update in Eastern Region MUST generate alert", checkAndSetRegionState(driverId, foreignRegion))

        // Updates 2..10: Subsequent updates in Eastern Region
        for (i in 2..10) {
            assertFalse("Subsequent location update $i in Eastern Region MUST NOT generate duplicate alert", checkAndSetRegionState(driverId, foreignRegion))
        }
    }

    // Test 4: Driver leaves foreign region to home, then re-enters foreign region -> Triggers new alert
    @Test
    fun testReenteringForeignRegionTriggersNewAlert() {
        val regionStateMap = mutableMapOf<Int, String>()

        fun processMovement(driverId: Int, registeredRegion: String, lat: Double, lng: Double): Boolean {
            val detected = GhanaRegionDetector.detectRegion(lat, lng) ?: return false
            return if (!detected.equals(registeredRegion, ignoreCase = true)) {
                val lastRegion = regionStateMap[driverId]
                if (lastRegion.equals(detected, ignoreCase = true)) {
                    false
                } else {
                    regionStateMap[driverId] = detected
                    true
                }
            } else {
                regionStateMap[driverId] = registeredRegion
                false
            }
        }

        val driverId = 202
        val registered = "Greater Accra"

        // 1. In Greater Accra -> No alert
        assertFalse(processMovement(driverId, registered, 5.5560, -0.1969))

        // 2. Enters Eastern Region -> Alert
        assertTrue("Entering Eastern Region triggers alert", processMovement(driverId, registered, 6.0941, -0.2591))

        // 3. Returns to Greater Accra -> Reset state
        assertFalse(processMovement(driverId, registered, 5.5560, -0.1969))

        // 4. Re-enters Eastern Region -> New Alert!
        assertTrue("Re-entering Eastern Region triggers new alert", processMovement(driverId, registered, 6.0941, -0.2591))
    }

    // Test 5: Invalid or zero coordinates produce no alerts
    @Test
    fun testInvalidCoordinatesProduceNoAlert() {
        assertNull("Zero coordinates must return null region", GhanaRegionDetector.detectRegion(0.0, 0.0))
        assertNull("Off-shore coordinates must return null region", GhanaRegionDetector.detectRegion(1.0, 1.0))
    }

    // Test 6: Ashanti Region driver entering Greater Accra -> Alert
    @Test
    fun testAshantiDriverEnteringAccraTriggersAlert() {
        val registeredRegion = "Ashanti Region"
        val lat = 5.5560 // Accra
        val lng = -0.1969

        val detectedRegion = GhanaRegionDetector.detectRegion(lat, lng)
        assertEquals("Greater Accra", detectedRegion)
        assertTrue("Ashanti driver in Accra must trigger cross-region alert", !detectedRegion.equals(registeredRegion, ignoreCase = true))
    }

    // Test 7: Kumasi coordinates detect Ashanti Region
    @Test
    fun testKumasiCoordinatesDetectAshantiRegion() {
        val lat = 6.6885 // Kumasi
        val lng = -1.6244

        val detectedRegion = GhanaRegionDetector.detectRegion(lat, lng)
        assertEquals("Ashanti Region", detectedRegion)
    }

    // Test 8: Single active cross-region record per driver and active list management
    @Test
    fun testSingleActiveRecordPerDriverInActiveList() {
        data class ActiveDriverRecord(
            val driverId: Int,
            var currentRegion: String,
            var lat: Double,
            var lng: Double,
            var lastUpdate: Long = System.currentTimeMillis()
        )

        val activeList = mutableMapOf<Int, ActiveDriverRecord>()

        fun processMovement(driverId: Int, registeredRegion: String, lat: Double, lng: Double) {
            val detected = GhanaRegionDetector.detectRegion(lat, lng) ?: return
            if (!detected.equals(registeredRegion, ignoreCase = true)) {
                val existing = activeList[driverId]
                if (existing != null) {
                    existing.currentRegion = detected
                    existing.lat = lat
                    existing.lng = lng
                    existing.lastUpdate = System.currentTimeMillis()
                } else {
                    activeList[driverId] = ActiveDriverRecord(driverId, detected, lat, lng)
                }
            } else {
                activeList.remove(driverId)
            }
        }

        val driverId = 303
        val homeRegion = "Greater Accra"

        // 1. Enter Eastern Region -> Added to active list
        processMovement(driverId, homeRegion, 6.0941, -0.2591) // Koforidua
        assertEquals(1, activeList.size)
        assertEquals("Eastern Region", activeList[driverId]?.currentRegion)

        // 2. Move to Ashanti Region -> Single record updated to Ashanti Region
        processMovement(driverId, homeRegion, 6.6885, -1.6244) // Kumasi
        assertEquals(1, activeList.size)
        assertEquals("Ashanti Region", activeList[driverId]?.currentRegion)

        // 3. Return to Greater Accra -> Removed from active list
        processMovement(driverId, homeRegion, 5.5560, -0.1969) // Accra
        assertEquals(0, activeList.size)
        assertNull(activeList[driverId])
    }

    // Test 9: Stale GPS location calculation (> 10 minutes threshold)
    @Test
    fun testStaleLocationThresholdCalculation() {
        fun isLocationStale(lastUpdateMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
            return (nowMs - lastUpdateMs) > (10 * 60 * 1000L)
        }

        val now = System.currentTimeMillis()
        val recentUpdate = now - (2 * 60 * 1000L) // 2 minutes ago
        val staleUpdate = now - (15 * 60 * 1000L) // 15 minutes ago

        assertFalse("Recent GPS update (< 10 mins) must NOT be marked stale", isLocationStale(recentUpdate, now))
        assertTrue("Old GPS update (> 10 mins) MUST be marked stale", isLocationStale(staleUpdate, now))
    }
}
