package com.example.famekodriver.backend.db

import java.sql.Connection
import java.sql.ResultSet

object SchemaValidator {

    fun checkSchemaIntegrity(conn: Connection) {
        println("SchemaValidator: Starting non-destructive database schema drift check...")
        val expectedTables = mapOf(
            "customers" to listOf("id", "name", "email", "phone", "password", "region", "default_address", "profile_picture", "wallet_balance", "rewards_points", "rating", "fcm_token", "is_active"),
            "drivers" to listOf("id", "full_name", "email", "phone", "region", "password", "license_number", "vehicle_type", "vehicle_number", "status", "is_online", "rating", "daily_fee_expires_at"),
            "fleet_owners" to listOf("id", "full_name", "email", "phone", "password", "company_name", "status", "is_active"),
            "rental_vehicles" to listOf("id", "owner_id", "name", "model", "vehicle_type", "vehicle_number", "daily_rate", "description", "features", "image_urls", "is_available", "status", "location", "seats", "transmission", "fuel_type"),
            "rentals" to listOf("id", "customer_id", "vehicle_id", "driver_id", "fleet_owner_id", "pickup_location", "total_price", "status", "booking_code", "start_time", "is_self_drive", "duration_hours", "handover_checklist", "return_checklist", "handover_verification_code"),
            "orders" to listOf("id", "customer_id", "total_amount", "status", "pickup_location", "dropoff_location", "verification_pin", "scheduled_time", "recipient_name", "recipient_phone", "package_category"),
            "deliveries" to listOf("id", "order_id", "driver_id", "pickup_location", "dropoff_location", "status", "service_type", "estimated_earnings"),
            "payments" to listOf("id", "user_id", "user_type", "amount", "payment_type", "reference", "status"),
            "pricing_config" to listOf("id", "base_fare", "per_km_rate", "per_minute_rate", "min_fare", "driver_commission_percent", "rental_owner_commission_percent", "rental_customer_service_fee_percent", "version"),
            "ride_categories" to listOf("id", "service_id", "name", "service_type", "base_fare", "per_km_rate", "per_minute_rate", "min_fare", "driver_commission_percent", "is_active"),
            "driver_stats" to listOf("driver_id", "total_trips", "completed_trips", "cancelled_trips", "total_earnings", "rating"),
            "notifications" to listOf("id", "user_id", "user_type", "title", "message", "type", "is_read", "rental_id", "booking_code", "vehicle_id", "target_screen", "action_payload", "read_at"),
            "notification_outbox" to listOf("id", "notification_id", "event_type", "recipient_user_id", "recipient_role", "payload", "status"),
            "share_trip_tokens" to listOf("id", "token_hash", "trip_id", "trip_type", "created_by_user_id", "expires_at", "revoked_at", "is_revoked", "created_at")
        )

        var missingCount = 0
        val metaData = conn.metaData

        expectedTables.forEach { (tableName, columns) ->
            var rsTable: ResultSet? = null
            try {
                rsTable = metaData.getTables(null, null, tableName, arrayOf("TABLE"))
                if (!rsTable.next()) {
                    println("SchemaValidator WARNING: Table '$tableName' is missing from PostgreSQL!")
                    missingCount++
                } else {
                    val existingColumns = mutableSetOf<String>()
                    metaData.getColumns(null, null, tableName, null).use { rsCol ->
                        while (rsCol.next()) {
                            existingColumns.add(rsCol.getString("COLUMN_NAME").lowercase())
                        }
                    }

                    columns.forEach { col ->
                        if (!existingColumns.contains(col.lowercase())) {
                            println("SchemaValidator WARNING: Column '$tableName.$col' is missing from PostgreSQL!")
                            missingCount++
                        }
                    }
                }
            } catch (e: Exception) {
                println("SchemaValidator Notice: Error validating '$tableName': ${e.message}")
            } finally {
                rsTable?.close()
            }
        }

        if (missingCount == 0) {
            println("SchemaValidator: All expected core tables and columns are present in PostgreSQL. Schema integrity verified.")
        } else {
            println("SchemaValidator: Schema drift check complete with $missingCount notices. Existing columns preserved without destructive DDL.")
        }
    }
}
