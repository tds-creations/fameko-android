package com.example.famekodriver.backend.services

object GhanaRegionDetector {

    data class RegionBoundary(
        val name: String,
        val minLat: Double,
        val maxLat: Double,
        val minLng: Double,
        val maxLng: Double,
        val polygon: List<Pair<Double, Double>> // Pair(lat, lng)
    )

    private val regions = listOf(
        RegionBoundary(
            name = "Greater Accra",
            minLat = 5.50, maxLat = 6.05, minLng = -0.55, maxLng = 0.65,
            polygon = listOf(
                5.50 to -0.50, 5.75 to -0.55, 6.05 to -0.10,
                6.00 to 0.40, 5.80 to 0.65, 5.70 to 0.60,
                5.52 to 0.00, 5.50 to -0.50
            )
        ),
        RegionBoundary(
            name = "Eastern Region",
            minLat = 5.70, maxLat = 7.25, minLng = -1.30, maxLng = 0.35,
            polygon = listOf(
                5.70 to -0.50, 5.95 to -1.25, 6.60 to -1.30,
                7.25 to -0.80, 7.10 to 0.15, 6.20 to 0.35,
                5.85 to 0.10, 5.70 to -0.50
            )
        ),
        RegionBoundary(
            name = "Ashanti Region",
            minLat = 5.80, maxLat = 7.65, minLng = -2.45, maxLng = -0.80,
            polygon = listOf(
                5.80 to -1.90, 6.20 to -2.45, 7.20 to -2.40,
                7.65 to -1.30, 7.10 to -0.80, 6.30 to -1.10,
                5.80 to -1.90
            )
        ),
        RegionBoundary(
            name = "Central Region",
            minLat = 5.00, maxLat = 6.10, minLng = -2.25, maxLng = -0.45,
            polygon = listOf(
                5.05 to -1.30, 5.25 to -2.25, 6.05 to -2.10,
                6.10 to -0.90, 5.50 to -0.45, 5.05 to -1.30
            )
        ),
        RegionBoundary(
            name = "Western Region",
            minLat = 4.70, maxLat = 6.10, minLng = -3.20, maxLng = -1.30,
            polygon = listOf(
                4.70 to -2.10, 4.90 to -3.20, 5.90 to -3.15,
                6.10 to -2.10, 5.20 to -1.30, 4.70 to -2.10
            )
        ),
        RegionBoundary(
            name = "Volta Region",
            minLat = 5.75, maxLat = 7.55, minLng = 0.00, maxLng = 1.25,
            polygon = listOf(
                5.75 to 0.60, 6.10 to 0.00, 7.30 to 0.10,
                7.55 to 0.70, 6.80 to 1.25, 6.00 to 1.20,
                5.75 to 0.60
            )
        ),
        RegionBoundary(
            name = "Northern Region",
            minLat = 8.50, maxLat = 10.30, minLng = -1.80, maxLng = 0.60,
            polygon = listOf(
                8.50 to -1.20, 9.20 to -1.80, 10.10 to -1.50,
                10.30 to 0.20, 9.50 to 0.60, 8.50 to -1.20
            )
        ),
        RegionBoundary(
            name = "Upper East Region",
            minLat = 10.30, maxLat = 11.20, minLng = -1.60, maxLng = 0.10,
            polygon = listOf(
                10.30 to -1.60, 11.15 to -1.50, 11.20 to 0.10,
                10.40 to 0.00, 10.30 to -1.60
            )
        ),
        RegionBoundary(
            name = "Upper West Region",
            minLat = 9.80, maxLat = 11.20, minLng = -2.90, maxLng = -1.40,
            polygon = listOf(
                9.80 to -2.50, 10.10 to -2.90, 11.15 to -2.80,
                11.20 to -1.40, 10.00 to -1.50, 9.80 to -2.50
            )
        ),
        RegionBoundary(
            name = "Bono Region",
            minLat = 7.00, maxLat = 8.50, minLng = -3.10, maxLng = -1.80,
            polygon = listOf(
                7.00 to -2.50, 7.30 to -3.10, 8.30 to -3.00,
                8.50 to -2.00, 7.50 to -1.80, 7.00 to -2.50
            )
        ),
        RegionBoundary(
            name = "Bono East Region",
            minLat = 7.20, maxLat = 8.90, minLng = -2.00, maxLng = -0.30,
            polygon = listOf(
                7.20 to -1.80, 7.80 to -2.00, 8.80 to -1.50,
                8.90 to -0.30, 7.60 to -0.50, 7.20 to -1.80
            )
        ),
        RegionBoundary(
            name = "Ahafo Region",
            minLat = 6.60, maxLat = 7.30, minLng = -2.80, maxLng = -2.00,
            polygon = listOf(
                6.60 to -2.50, 6.80 to -2.80, 7.30 to -2.60,
                7.20 to -2.00, 6.60 to -2.50
            )
        ),
        RegionBoundary(
            name = "Oti Region",
            minLat = 7.30, maxLat = 8.80, minLng = 0.00, maxLng = 0.90,
            polygon = listOf(
                7.30 to 0.10, 7.80 to 0.00, 8.70 to 0.20,
                8.80 to 0.80, 7.80 to 0.90, 7.30 to 0.10
            )
        ),
        RegionBoundary(
            name = "Savannah Region",
            minLat = 8.20, maxLat = 9.80, minLng = -2.80, maxLng = -0.50,
            polygon = listOf(
                8.20 to -2.00, 8.50 to -2.80, 9.60 to -2.60,
                9.80 to -1.00, 8.80 to -0.50, 8.20 to -2.00
            )
        ),
        RegionBoundary(
            name = "North East Region",
            minLat = 9.80, maxLat = 10.70, minLng = -1.20, maxLng = 0.40,
            polygon = listOf(
                9.80 to -1.00, 10.20 to -1.20, 10.70 to -0.50,
                10.60 to 0.40, 9.90 to 0.20, 9.80 to -1.00
            )
        ),
        RegionBoundary(
            name = "Western North Region",
            minLat = 5.80, maxLat = 7.00, minLng = -3.20, maxLng = -2.20,
            polygon = listOf(
                5.80 to -2.80, 6.00 to -3.20, 7.00 to -3.10,
                6.90 to -2.20, 5.80 to -2.80
            )
        )
    )

    fun detectRegion(lat: Double, lng: Double): String? {
        if (lat == 0.0 && lng == 0.0) return null

        // 1. Ray Casting Point-In-Polygon Check
        for (region in regions) {
            if (lat in region.minLat..region.maxLat && lng in region.minLng..region.maxLng) {
                if (isPointInPolygon(lat, lng, region.polygon)) {
                    return region.name
                }
            }
        }

        // 2. Fallback Bounding-Box Check for border areas
        for (region in regions) {
            if (lat in region.minLat..region.maxLat && lng in region.minLng..region.maxLng) {
                return region.name
            }
        }

        return null
    }

    private fun isPointInPolygon(lat: Double, lng: Double, polygon: List<Pair<Double, Double>>): Boolean {
        var intersectCount = 0
        val size = polygon.size
        for (i in 0 until size) {
            val j = (i + 1) % size
            val (lat1, lng1) = polygon[i]
            val (lat2, lng2) = polygon[j]

            if ((lat1 > lat) != (lat2 > lat)) {
                val intersectLng = (lng2 - lng1) * (lat - lat1) / (lat2 - lat1) + lng1
                if (lng < intersectLng) {
                    intersectCount++
                }
            }
        }
        return intersectCount % 2 != 0
    }
}
