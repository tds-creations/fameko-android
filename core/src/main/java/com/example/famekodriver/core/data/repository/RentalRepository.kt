package com.example.famekodriver.core.data.repository

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.famekodriver.core.domain.model.RentalBookRequest
import com.example.famekodriver.core.domain.model.RentalBookingResponse
import com.example.famekodriver.core.network.NetworkClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream

class RentalRepository {

    suspend fun getRentalVehicles(): Result<List<Map<String, Any>>> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.getRentalVehicles()
            Result.success(response)
        } catch (e: Exception) {
            Log.e("RentalRepo", "Failed to fetch rental vehicles", e)
            Result.failure(e)
        }
    }

    suspend fun getRentalRates(): Result<List<Map<String, Any>>> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.getRentalRates()
            Result.success(response)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getPricingConfig(): Result<com.example.famekodriver.core.domain.model.PricingConfig> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.getPricingConfig()
            Result.success(response)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun bookRental(
        customerId: Int,
        vehicleId: Int,
        pickupLocation: String,
        pickupLat: Double,
        pickupLng: Double,
        durationHours: Int,
        totalPrice: Double,
        startTime: String? = null,
        tripNotes: String? = null,
        stops: String? = null,
        isSelfDrive: Boolean = false,
        paymentMethod: String = "ELECTRONIC"
    ): Result<RentalBookingResponse> = withContext(Dispatchers.IO) {
        try {
            val request = RentalBookRequest(
                customerId = customerId,
                vehicleId = vehicleId,
                pickupLocation = pickupLocation,
                pickupLat = pickupLat,
                pickupLng = pickupLng,
                durationHours = durationHours,
                totalPrice = totalPrice,
                startTime = startTime,
                tripNotes = tripNotes,
                stops = stops,
                isSelfDrive = isSelfDrive,
                paymentMethod = paymentMethod
            )
            
            val response = NetworkClient.famekoApi.bookRental(request)
            val success = response["success"] as? Boolean ?: false
            if (success) {
                Result.success(RentalBookingResponse(
                    success = true,
                    rentalId = (response["rentalId"] as? Double)?.toInt(),
                    bookingCode = response["bookingCode"] as? String,
                    checkoutUrl = response["checkoutUrl"] as? String,
                    accessCode = response["accessCode"] as? String
                ))
            } else {
                Result.failure(Exception(response["message"]?.toString() ?: "Booking failed"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getActiveRental(customerId: Int): Result<Map<String, Any>?> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.getActiveRental(customerId)
            if (response["success"] == true) {
                Result.success(response["rental"] as? Map<String, Any>)
            } else {
                Result.success(null)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateRentalLocation(vehicleId: Int, lat: Double, lng: Double): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.updateRentalLocation(vehicleId, lat, lng)
            if (response["success"] == true) {
                Result.success(Unit)
            } else {
                Result.failure(Exception("Failed to update rental location"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateRentalStatus(rentalId: Int, status: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.updateRentalStatus(rentalId, status)
            if (response["success"] == true) {
                Result.success(Unit)
            } else {
                Result.failure(Exception("Failed to update rental status"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getCustomerRentals(customerId: String): Result<List<Map<String, Any>>> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.getCustomerRentals(customerId)
            Result.success(response)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun cancelRental(id: Int): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.cancelRental(id)
            Result.success(response["success"] == true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun endRental(id: Int): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.endRental(id)
            Result.success(response["success"] == true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateRentalDestination(rentalId: Int, location: String, lat: Double, lng: Double, stops: String? = null): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.updateRentalDestination(rentalId, location, lat, lng, stops)
            Result.success(response["success"] == true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getDriverRentals(driverId: String): Result<List<Map<String, Any>>> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.getDriverRentals(driverId)
            Result.success(response)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun verifyRentalCode(rentalId: Int, code: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.verifyRentalHandshake(rentalId, code)
            Result.success(response["success"] == true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun approveRental(id: Int, ownerId: Int): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.approveRental(id, ownerId)
            Result.success(response["success"] == true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun rejectRental(id: Int, ownerId: Int): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.rejectRental(id, ownerId)
            Result.success(response["success"] == true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recordCashPayment(rentalId: Int, ownerId: Int, amount: Double): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.recordCashPayment(rentalId, ownerId, amount)
            Result.success(response["success"] == true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun requestRentalReturn(id: Int, customerId: Int): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.requestRentalReturn(id, customerId)
            Result.success(response["success"] == true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun confirmVehicleReturn(rentalId: Int, ownerId: Int, postReturnStatus: String = "AVAILABLE"): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.confirmVehicleReturn(rentalId, ownerId, postReturnStatus)
            Result.success(response["success"] == true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getFleetVehicles(ownerId: Int): Result<List<Map<String, Any>>> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.getFleetVehicles(ownerId.toString())
            Result.success(response)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addFleetVehicle(
        ownerId: Int, name: String, model: String, type: String, number: String, rate: Double,
        description: String? = null, features: String? = null, imageUrls: String? = null,
        location: String? = null, lat: Double? = null, lng: Double? = null,
        seats: Int? = null, transmission: String? = null, fuelType: String? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.addFleetVehicle(
                ownerId.toString(), name, model, type, number, rate, description, features, imageUrls, location, lat, lng, seats, transmission, fuelType
            )
            if (response["success"] == true) Result.success(Unit)
            else Result.failure(Exception("Failed to add vehicle"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateFleetVehicle(
        vehicleId: Int, name: String, model: String, type: String, number: String, rate: Double,
        description: String? = null, features: String? = null, imageUrls: String? = null,
        status: String? = null, seats: Int? = null, transmission: String? = null, fuelType: String? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.updateFleetVehicle(
                vehicleId, name, model, type, number, rate, description, features, imageUrls, status, seats, transmission, fuelType
            )
            if (response["success"] == true) Result.success(Unit)
            else Result.failure(Exception("Failed to update vehicle"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun getUserNotifications(
        userId: Int,
        userType: String,
        category: String? = null,
        limit: Int = 50,
        offset: Int = 0
    ): Result<List<Map<String, Any>>> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.getUserNotifications(userType, userId, category, limit, offset)
            val notifs = (response["notifications"] as? List<Map<String, Any>>) ?: emptyList()
            Result.success(notifs)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getUnreadNotificationCount(userId: Int, userType: String): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.getUnreadNotificationCount(userType, userId)
            val count = (response["unread_count"] as? Number)?.toInt() ?: 0
            Result.success(count)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markNotificationAsRead(notificationId: Int, userId: Int, userType: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.markNotificationAsRead(notificationId, userId, userType)
            Result.success(response["success"] == true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsAsRead(userId: Int, userType: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.markAllNotificationsAsRead(userId, userType)
            Result.success(response["success"] == true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteNotification(notificationId: Int, userId: Int, userType: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.deleteNotification(notificationId, userId, userType)
            Result.success(response["success"] == true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun clearUserNotifications(userId: Int, userType: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val response = NetworkClient.famekoApi.clearUserNotifications(userId, userType)
            Result.success(response["success"] == true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadVehicleImage(file: File): Result<String> = withContext(Dispatchers.IO) {
        DriverRepository.getInstance().uploadImage(file, preset = "fameko_docs", folder = "fleet_vehicles")
    }

    suspend fun uploadVehicleImageUri(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val contentResolver = context.contentResolver
            val inputStream = contentResolver.openInputStream(uri) ?: throw Exception("Cannot open image stream")
            val tempFile = File.createTempFile("fleet_vehicle_", ".jpg", context.cacheDir)
            FileOutputStream(tempFile).use { output ->
                inputStream.copyTo(output)
            }
            val result = DriverRepository.getInstance().uploadImage(tempFile, preset = "fameko_docs", folder = "fleet_vehicles")
            tempFile.delete()
            result
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadCustomerRentalLicence(rentalId: Int, customerId: Int, file: File): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val userBody = customerId.toString().toRequestBody("text/plain".toMediaTypeOrNull())
            val requestFile = file.asRequestBody("image/*".toMediaTypeOrNull())
            val part = MultipartBody.Part.createFormData("licence_image", file.name, requestFile)
            val response = NetworkClient.famekoApi.uploadCustomerRentalLicence(rentalId, userBody, part)
            Result.success(response["success"] == true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
