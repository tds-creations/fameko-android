package com.example.famekodriver.core.domain.model

data class NotificationNavigationContract(
    val notificationId: Int? = null,
    val eventType: String? = null,
    val targetScreen: String? = null,
    val rentalId: Int? = null,
    val bookingCode: String? = null,
    val vehicleId: Int? = null,
    val recipientUserId: Int? = null,
    val recipientRole: String? = null,
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1

        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_EVENT_TYPE = "extra_event_type"
        const val EXTRA_TARGET_SCREEN = "extra_target_screen"
        const val EXTRA_RENTAL_ID = "extra_rental_id"
        const val EXTRA_BOOKING_CODE = "extra_booking_code"
        const val EXTRA_VEHICLE_ID = "extra_vehicle_id"
        const val EXTRA_RECIPIENT_USER_ID = "extra_recipient_user_id"
        const val EXTRA_RECIPIENT_ROLE = "extra_recipient_role"
        const val EXTRA_SCHEMA_VERSION = "extra_schema_version"

        val ALLOWED_EVENT_TYPES = setOf(
            "PENDING_OWNER_APPROVAL",
            "APPROVED_AWAITING_PAYMENT",
            "REJECTED",
            "BOOKED",
            "ACTIVE",
            "RETURN_PENDING",
            "COMPLETED",
            "RENTAL_ENDED",
            "RENTAL_OVERDUE",
            "EXPIRED",
            "CANCELLED",
            "RENTAL_STATUS_UPDATED",
            "SYSTEM",
            "ADMIN"
        )

        val ALLOWED_TARGET_SCREENS = setOf(
            "REVIEW_RENTAL_REQUEST", "REVIEW_REQUEST",
            "FLEET_ACTIVE_RENTAL", "ACTIVE_RENTALS",
            "FLEET_RETURN_INSPECTION", "RETURN_INSPECTION",
            "FLEET_VEHICLE_DETAILS", "VEHICLE_DETAILS", "DETAILS",
            "FLEET_RENTAL_DETAILS", "FLEET_RENTALS", "REQUESTS",
            "CUSTOMER_ACTIVE_RENTAL", "ACTIVE_RENTAL",
            "CUSTOMER_RENTAL_DETAILS", "RENTAL_DETAILS",
            "CUSTOMER_RENTAL_CATALOGUE", "RENTALS",
            "NOTIFICATIONS", "DASHBOARD"
        )

        val ALLOWED_ROLES = setOf("customer", "driver", "fleet", "admin")

        fun fromMap(map: Map<String, Any?>): NotificationNavigationContract {
            return NotificationNavigationContract(
                notificationId = (map["notification_id"] ?: map["notificationId"])?.toString()?.toIntOrNull(),
                eventType = map["event_type"]?.toString() ?: map["eventType"]?.toString(),
                targetScreen = map["target_screen"]?.toString() ?: map["targetScreen"]?.toString(),
                rentalId = (map["rental_id"] ?: map["rentalId"])?.toString()?.toIntOrNull(),
                bookingCode = map["booking_code"]?.toString() ?: map["bookingCode"]?.toString(),
                vehicleId = (map["vehicle_id"] ?: map["vehicleId"])?.toString()?.toIntOrNull(),
                recipientUserId = (map["recipient_user_id"] ?: map["recipientUserId"] ?: map["userId"])?.toString()?.toIntOrNull(),
                recipientRole = map["recipient_role"]?.toString() ?: map["recipientRole"]?.toString() ?: map["userType"]?.toString(),
                schemaVersion = (map["schema_version"] ?: map["schemaVersion"])?.toString()?.toIntOrNull() ?: CURRENT_SCHEMA_VERSION
            )
        }
    }

    fun isValid(): Boolean {
        if (schemaVersion != CURRENT_SCHEMA_VERSION) return false
        if (notificationId != null && notificationId <= 0) return false
        if (rentalId != null && rentalId <= 0) return false
        if (vehicleId != null && vehicleId <= 0) return false
        if (recipientUserId != null && recipientUserId <= 0) return false

        if (!eventType.isNullOrBlank() && eventType.uppercase() !in ALLOWED_EVENT_TYPES) return false
        if (!targetScreen.isNullOrBlank() && targetScreen.uppercase() !in ALLOWED_TARGET_SCREENS) return false
        if (!recipientRole.isNullOrBlank() && recipientRole.lowercase() !in ALLOWED_ROLES) return false

        return (!targetScreen.isNullOrBlank() || rentalId != null) && isValidCombo()
    }

    fun isValidCombo(): Boolean {
        val role = recipientRole?.lowercase() ?: return true
        val event = eventType?.uppercase() ?: return true
        val target = targetScreen?.uppercase() ?: return true

        return when (role) {
            "customer" -> {
                when (event) {
                    "PENDING_OWNER_APPROVAL", "APPROVED_AWAITING_PAYMENT", "REJECTED", "BOOKED",
                    "COMPLETED", "RENTAL_ENDED", "CANCELLED", "EXPIRED", "RENTAL_STATUS_UPDATED" -> {
                        target in setOf("CUSTOMER_RENTAL_DETAILS", "RENTAL_DETAILS", "CUSTOMER_RENTAL_CATALOGUE", "RENTALS", "NOTIFICATIONS", "DASHBOARD")
                    }
                    "ACTIVE", "RENTAL_OVERDUE" -> {
                        target in setOf("CUSTOMER_ACTIVE_RENTAL", "ACTIVE_RENTAL", "CUSTOMER_RENTAL_DETAILS", "RENTAL_DETAILS", "RENTALS", "NOTIFICATIONS", "DASHBOARD")
                    }
                    "RETURN_PENDING" -> {
                        target in setOf("CUSTOMER_RENTAL_DETAILS", "RENTAL_DETAILS", "RENTALS", "NOTIFICATIONS", "DASHBOARD")
                    }
                    "SYSTEM", "ADMIN" -> true
                    else -> false
                }
            }
            "fleet", "driver" -> {
                when (event) {
                    "PENDING_OWNER_APPROVAL" -> {
                        target in setOf("REVIEW_RENTAL_REQUEST", "REVIEW_REQUEST", "FLEET_RENTAL_DETAILS", "REQUESTS", "NOTIFICATIONS", "DASHBOARD")
                    }
                    "APPROVED_AWAITING_PAYMENT", "REJECTED", "COMPLETED", "RENTAL_ENDED", "CANCELLED", "EXPIRED", "RENTAL_STATUS_UPDATED" -> {
                        target in setOf("FLEET_RENTAL_DETAILS", "FLEET_VEHICLE_DETAILS", "VEHICLE_DETAILS", "DETAILS", "REQUESTS", "NOTIFICATIONS", "DASHBOARD")
                    }
                    "BOOKED", "ACTIVE", "RENTAL_OVERDUE" -> {
                        target in setOf("FLEET_ACTIVE_RENTAL", "ACTIVE_RENTALS", "FLEET_RENTAL_DETAILS", "DETAILS", "REQUESTS", "NOTIFICATIONS", "DASHBOARD")
                    }
                    "RETURN_PENDING" -> {
                        target in setOf("FLEET_RETURN_INSPECTION", "RETURN_INSPECTION", "FLEET_RENTAL_DETAILS", "REQUESTS", "NOTIFICATIONS", "DASHBOARD")
                    }
                    "SYSTEM", "ADMIN" -> true
                    else -> false
                }
            }
            "admin" -> true
            else -> false
        }
    }

    fun resolveFleetOwnerScreenRoute(): String {
        if (!isValid()) return "REQUESTS"
        return when (targetScreen?.uppercase()) {
            "REVIEW_RENTAL_REQUEST", "REVIEW_REQUEST" -> "REVIEW_REQUEST"
            "FLEET_ACTIVE_RENTAL", "ACTIVE_RENTALS" -> "ACTIVE_RENTALS"
            "FLEET_RETURN_INSPECTION", "RETURN_INSPECTION" -> "RETURN_INSPECTION"
            "FLEET_VEHICLE_DETAILS", "VEHICLE_DETAILS", "DETAILS" -> "DETAILS"
            "FLEET_RENTAL_DETAILS", "FLEET_RENTALS", "REQUESTS" -> "REQUESTS"
            else -> if (rentalId != null) "DETAILS" else "REQUESTS"
        }
    }

    fun resolveCustomerScreenRoute(): String {
        if (!isValid()) return "RENTALS"
        return when (targetScreen?.uppercase()) {
            "CUSTOMER_ACTIVE_RENTAL", "ACTIVE_RENTAL" -> "ACTIVE_RENTAL"
            "CUSTOMER_RENTAL_DETAILS", "RENTAL_DETAILS" -> "RENTAL_DETAILS"
            "CUSTOMER_RENTAL_CATALOGUE", "RENTALS" -> "RENTALS"
            else -> if (rentalId != null) "RENTAL_DETAILS" else "RENTALS"
        }
    }

    fun toDataMap(): Map<String, String> {
        val map = mutableMapOf<String, String>(
            "schema_version" to schemaVersion.toString()
        )
        notificationId?.let { map["notification_id"] = it.toString() }
        eventType?.let { map["event_type"] = it }
        targetScreen?.let { map["target_screen"] = it }
        rentalId?.let { map["rental_id"] = it.toString() }
        bookingCode?.let { map["booking_code"] = it }
        vehicleId?.let { map["vehicle_id"] = it.toString() }
        recipientUserId?.let { map["recipient_user_id"] = it.toString() }
        recipientRole?.let { map["recipient_role"] = it }
        return map
    }
}
