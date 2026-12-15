package com.example.famekodriver.backend.services

import com.google.gson.Gson
import com.google.gson.JsonObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object PhotonLocationService {

    private val gson = Gson()

    fun searchPhoton(query: String, biasLat: Double? = null, biasLng: Double? = null, limit: Int = 15): List<Map<String, Any?>> {
        val cleanQuery = query.trim()
        if (cleanQuery.length < 2) return emptyList()

        val cached = RedisManager.getPhotonCache(cleanQuery, biasLat, biasLng, limit)
        if (!cached.isNullOrEmpty()) {
            return cached
        }

        try {
            val encodedQuery = URLEncoder.encode(cleanQuery, StandardCharsets.UTF_8.name())
            val baseUrl = "https://photon.komoot.io/api/?q=$encodedQuery&limit=$limit&bbox=-3.25,4.7,1.25,11.2"
            val fullUrl = if (biasLat != null && biasLng != null && biasLat != 0.0 && biasLng != 0.0) {
                "$baseUrl&lat=$biasLat&lon=$biasLng"
            } else {
                baseUrl
            }

            val url = URL(fullUrl)
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 3000
            connection.readTimeout = 3000
            connection.setRequestProperty("User-Agent", "FamekoRide/2.0 (Ghana Location Discovery Engine)")

            val responseCode = connection.responseCode
            if (responseCode != 200) {
                connection.disconnect()
                return emptyList()
            }

            val responseBody = connection.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            connection.disconnect()

            val jsonObject = gson.fromJson(responseBody, JsonObject::class.java)
            val features = jsonObject.getAsJsonArray("features") ?: return emptyList()

            val results = mutableListOf<Map<String, Any?>>()

            for (element in features) {
                try {
                    val feature = element.asJsonObject
                    val properties = feature.getAsJsonObject("properties") ?: continue
                    val geometry = feature.getAsJsonObject("geometry") ?: continue
                    val coords = geometry.getAsJsonArray("coordinates") ?: continue

                    val lng = coords.get(0).asDouble
                    val lat = coords.get(1).asDouble

                    // Enforce Ghana geographical boundary check
                    if (lng < -3.3 || lng > 1.3 || lat < 4.5 || lat > 11.5) {
                        continue
                    }

                    val name = properties.get("name")?.asString
                        ?: properties.get("street")?.asString
                        ?: properties.get("district")?.asString
                        ?: properties.get("city")?.asString
                        ?: cleanQuery

                    val street = properties.get("street")?.asString
                    val houseNumber = properties.get("housenumber")?.asString
                    val city = properties.get("city")?.asString ?: properties.get("district")?.asString ?: "Accra"
                    val state = properties.get("state")?.asString ?: "Greater Accra"
                    val country = properties.get("country")?.asString ?: "Ghana"
                    val osmType = properties.get("osm_type")?.asString ?: "N"
                    val osmId = properties.get("osm_id")?.asLong ?: 0L
                    val osmKey = properties.get("osm_key")?.asString ?: ""
                    val osmValue = properties.get("osm_value")?.asString ?: ""

                    // Infer categories for Ghanaian destinations
                    val category = inferCategory(osmKey, osmValue, name)

                    // Format display address
                    val addressComponents = listOfNotNull(
                        name,
                        houseNumber?.let { "No. $it" },
                        street,
                        city,
                        state,
                        country
                    ).distinct()

                    val displayAddress = addressComponents.joinToString(", ")

                    results.add(
                        mapOf(
                            "name" to name,
                            "normalized_name" to name.lowercase().trim(),
                            "display_name" to displayAddress,
                            "lat" to lat.toString(),
                            "lon" to lng.toString(),
                            "latitude" to lat,
                            "longitude" to lng,
                            "region" to state,
                            "district" to (properties.get("district")?.asString ?: city),
                            "locality" to city,
                            "category" to category,
                            "source" to "PHOTON_OSM",
                            "osm_type" to osmType,
                            "osm_id" to osmId,
                            "type" to "address"
                        )
                    )
                } catch (_: Exception) {}
            }

            if (results.isNotEmpty()) {
                RedisManager.setPhotonCache(cleanQuery, results, biasLat, biasLng, limit)
            }

            return results
        } catch (e: Exception) {
            println("Photon API Search Exception: ${e.message}")
            return emptyList()
        }
    }

    private fun inferCategory(key: String, value: String, name: String): String {
        val lowerName = name.lowercase()
        return when {
            lowerName.contains("station") || lowerName.contains("terminal") || lowerName.contains("rank") -> "STATION"
            lowerName.contains("market") || lowerName.contains("mall") || lowerName.contains("supermarket") || key == "shop" -> "MARKET"
            lowerName.contains("chop") || lowerName.contains("restaurant") || lowerName.contains("hotel") || lowerName.contains("lodge") -> "HOTEL"
            lowerName.contains("hospital") || lowerName.contains("clinic") || lowerName.contains("pharmacy") -> "HOSPITAL"
            lowerName.contains("church") || lowerName.contains("mosque") || lowerName.contains("cathedral") -> "CHURCH"
            lowerName.contains("estate") || lowerName.contains("villa") || lowerName.contains("court") -> "ESTATE"
            lowerName.contains("filling") || lowerName.contains("shell") || lowerName.contains("total") || lowerName.contains("goil") -> "FUEL"
            key == "highway" && (value == "bus_stop" || value == "junction") -> "STATION"
            else -> "GENERAL"
        }
    }
}
