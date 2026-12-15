package com.example.famekodriver.core.data.repository

import android.util.Log
import com.example.famekodriver.core.domain.model.*
import com.example.famekodriver.core.network.NetworkClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*
import kotlin.coroutines.cancellation.CancellationException

class OrderRepository {

    suspend fun createOrder(request: OrderCreateRequest): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.createOrder(request)
            if (response["success"] == true) {
                val orderId = (response["orderId"] as? Double)?.toInt() ?: 0

                // Record destination selection into Auto-Learning Database
                try {
                    val pName = request.pickupLocation.split(",").firstOrNull() ?: request.pickupLocation
                    val dName = request.dropOffLocation.split(",").firstOrNull() ?: request.dropOffLocation
                    if (request.pickupLat != 0.0 && request.pickupLng != 0.0) {
                        NetworkClient.famekoApi.confirmLocationSelection(pName, request.pickupLocation, request.pickupLat, request.pickupLng)
                    }
                    if (request.dropOffLat != 0.0 && request.dropOffLng != 0.0) {
                        NetworkClient.famekoApi.confirmLocationSelection(dName, request.dropOffLocation, request.dropOffLat, request.dropOffLng)
                    }
                } catch (_: Exception) {}

                Result.success(orderId)
            } else {
                Result.failure(Exception(response["message"]?.toString() ?: "Failed to create order"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun confirmLocationSelection(suggestion: LocationSuggestion, isTripCompleted: Boolean = false) = withContext(Dispatchers.IO) {
        try {
            val lat = suggestion.latitude.toDoubleOrNull() ?: 0.0
            val lng = suggestion.longitude.toDoubleOrNull() ?: 0.0
            val name = suggestion.name ?: suggestion.displayName.split(",").firstOrNull() ?: ""
            if (name.isNotBlank() && lat != 0.0 && lng != 0.0) {
                NetworkClient.famekoApi.confirmLocationSelection(
                    name = name,
                    displayAddress = suggestion.displayName,
                    latitude = lat,
                    longitude = lng,
                    isTripCompleted = isTripCompleted
                )
            }
        } catch (_: Exception) {}
    }

    suspend fun getOrderStatus(orderId: Int): Result<OrderStatusResponse> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.getOrderStatus(orderId)
            Result.success(response)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getActiveOrder(customerId: String): Result<OrderStatusResponse?> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.getActiveOrder(customerId)
            if (response.success && response.status.isNotEmpty()) {
                Result.success(response)
            } else {
                Result.success(null)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun cancelOrder(orderId: Int, reason: String? = null): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.cancelOrder(orderId, reason)
            Result.success(response["success"] == true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getCustomerTrips(customerId: String): Result<List<Map<String, Any>>> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.getCustomerTrips(customerId)
            Result.success(response)
        } catch (e: Exception) {
            Log.e("OrderRepo", "API getCustomerTrips failed", e)
            Result.failure(e)
        }
    }

    suspend fun deleteTrip(tripId: Int): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.deleteTrip(tripId)
            Result.success(response["success"] == true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun clearAllTrips(customerId: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.clearAllTrips(customerId)
            Result.success(response["success"] == true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getPromotions(): Result<List<Map<String, Any>>> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.getPromotions()
            Result.success(response)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getDiscountRate(customerId: String): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.getDiscountRate(customerId)
            Result.success(response["discountRate"] ?: response["discount_percentage"] ?: 0)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getMilestoneProgress(customerId: String): Result<com.example.famekodriver.core.domain.model.MilestoneProgressResponse> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.getMilestoneProgress(customerId)
            Result.success(response)
        } catch (e: Exception) {
            Log.e("OrderRepo", "API getMilestoneProgress failed", e)
            Result.failure(e)
        }
    }

    suspend fun getNearbyDrivers(
        lat: Double, lng: Double, radius: Double = 10.0, vehicleType: String? = null, serviceMode: String? = "RIDE_HAILING"
    ): Result<List<DriverLocation>> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.getNearbyDrivers(lat, lng, radius, vehicleType, serviceMode)
            Result.success(response)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getRideEstimates(lat: Double, lng: Double, dist: Double, dur: Double, region: String? = null, customerId: String? = null): Result<List<RideEstimateResponse>> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.getRideEstimates(lat, lng, dist, dur, region, customerId)
            Result.success(response)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getPricingConfig(): Result<PricingConfig> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.getPricingConfig()
            Result.success(response)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getShareableTripLink(driverId: String, deliveryId: String, userId: Int = 1, tripType: String = "DELIVERY"): Result<ShareTripResponse> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.getShareableTripLink(driverId, deliveryId, userId, tripType)
            Result.success(response)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun revokeShareTripToken(tokenId: Int, userId: Int): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.revokeShareTripToken(tokenId, userId)
            val success = response["success"] as? Boolean ?: false
            Result.success(success)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun submitRating(driverId: String, orderId: Int, rating: Float, comment: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.submitRating(driverId, orderId, rating, comment)
            Result.success(response.success)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun calculateRoute(request: RouteRequest): Result<RouteResponse> = withContext(Dispatchers.IO) {
        Log.d("OrderRepo", "Calculating route from (${request.start.lat}, ${request.start.lng}) to (${request.end.lat}, ${request.end.lng}) with ${request.stops.size} stops")
        
        // Priority 1: OSRM (Often more reliable for local road data)
        try {
            val waypointsStr = mutableListOf<String>()
            waypointsStr.add("${request.start.lng},${request.start.lat}")
            request.stops.forEach { waypointsStr.add("${it.lng},${it.lat}") }
            waypointsStr.add("${request.end.lng},${request.end.lat}")
            
            val url = "https://router.project-osrm.org/route/v1/driving/" +
                    waypointsStr.joinToString(";") +
                    "?overview=full&geometries=geojson"
            
            Log.d("OrderRepo", "Trying OSRM: $url")
            val osrmResponse = NetworkClient.osmService.getRoute(url)
            
            if (osrmResponse.code == "Ok" && osrmResponse.routes.isNotEmpty()) {
                val route = osrmResponse.routes[0]
                var filteredCount = 0
                val coordinates = route.geometry.coordinates.mapNotNull { point ->
                    if (point.size < 2 || (point[0] == 0.0 && point[1] == 0.0)) {
                        filteredCount++
                        null
                    } else point
                }
                
                if (coordinates.isNotEmpty()) {
                    Log.d("OrderRepo", "OSRM route found. Waypoints: ${coordinates.size}, Filtered: $filteredCount")
                    val response = RouteResponse(
                        fromCache = false,
                        routeCoords = coordinates,
                        distanceM = route.distance.toInt(),
                        etaMin = route.duration / 60.0,
                        vehicleType = request.vehicleType,
                        routeType = request.routeType,
                        waypoints = coordinates.size,
                        computedAt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                            timeZone = TimeZone.getTimeZone("UTC")
                        }.format(Date()),
                        instructions = emptyList()
                    )
                    return@withContext Result.success(response)
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("OrderRepo", "OSM Routing failed, falling back to TomTom", e)
        }

        // Priority 2: TomTom
        try {
            val points = mutableListOf<String>()
            points.add("${request.start.lat},${request.start.lng}")
            request.stops.forEach { points.add("${it.lat},${it.lng}") }
            points.add("${request.end.lat},${request.end.lng}")

            val locations = points.joinToString(":")
            Log.d("OrderRepo", "Trying TomTom: $locations")
            val tomTomResponse = NetworkClient.tomTomService.calculateRoute(
                locations = locations,
                apiKey = NetworkClient.TOMTOM_API_KEY
            )

            if (!tomTomResponse.routes.isNullOrEmpty()) {
                val route = tomTomResponse.routes!![0]
                val summary = route.summary ?: route.legs?.firstOrNull()?.summary
                
                if (summary != null) {
                    var filteredCount = 0
                    val coordinates = route.legs?.flatMap { leg ->
                        leg.points?.mapNotNull { point ->
                            val lat = point.lat
                            val lon = point.lon
                            if (lat == null || lon == null || (lat == 0.0 && lon == 0.0)) {
                                filteredCount++
                                null
                            } else listOf(lon, lat)
                        } ?: emptyList()
                    } ?: emptyList()

                    if (coordinates.isNotEmpty()) {
                        Log.d("OrderRepo", "TomTom route found. Waypoints: ${coordinates.size}, Filtered (0,0) or null: $filteredCount")
                        val response = RouteResponse(
                            fromCache = false,
                            routeCoords = coordinates,
                            distanceM = summary.lengthInMeters ?: 0,
                            etaMin = (summary.travelTimeInSeconds ?: 0) / 60.0,
                            vehicleType = request.vehicleType,
                            routeType = request.routeType,
                            waypoints = coordinates.size,
                            computedAt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                                timeZone = TimeZone.getTimeZone("UTC")
                            }.format(Date()),
                            instructions = emptyList()
                        )
                        return@withContext Result.success(response)
                    }
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("OrderRepo", "TomTom Routing failed: ${e.message}", e)
        }

        // Fallback: Internal Routing Service
        try {
            Log.d("OrderRepo", "Falling back to Internal Routing Service")
            val response = NetworkClient.routingApi.calculateRoute(request)
            // Handle Python/Go backend nesting
            val primary = response.primary
            if (primary != null && primary.coordinates.isNotEmpty()) {
                Log.d("OrderRepo", "Internal route found (primary). Points: ${primary.coordinates.size}")
                val flatResponse = response.copy(
                    routeCoords = primary.coordinates,
                    distanceM = primary.distanceM.toInt(),
                    etaMin = primary.durationMin
                )
                return@withContext Result.success(flatResponse)
            } else if (response.routeCoords.isNotEmpty()) {
                Log.d("OrderRepo", "Internal route found. Points: ${response.routeCoords.size}")
                return@withContext Result.success(response)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("OrderRepo", "Internal Routing failed: ${e.message}", e)
        }
        
        Result.failure(Exception("All routing providers failed"))
    }
}
