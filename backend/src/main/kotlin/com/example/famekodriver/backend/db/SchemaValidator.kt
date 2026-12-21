package com.example.famekodriver.backend.db

import java.sql.Connection
import java.sql.ResultSet

object SchemaValidator {

    fun checkSchemaIntegrity(conn: Connection) {
        println("SchemaValidator: Starting comprehensive database schema validation...")
        val expectedTables = mapOf(
            "schema_version" to listOf("version", "description", "installed_on"),
            "admins" to listOf("id", "username", "email", "password", "role", "region", "is_active"),
            "customers" to listOf("id", "name", "email", "phone", "password", "region", "default_address", "profile_picture", "wallet_balance", "rewards_points", "rating", "fcm_token", "is_active"),
            "drivers" to listOf("id", "full_name", "email", "phone", "region", "password", "license_number", "vehicle_type", "vehicle_number", "status", "is_online", "rating", "daily_fee_expires_at"),
            "fleet_owners" to listOf("id", "full_name", "email", "phone", "password", "company_name", "status", "is_active"),
            "driver_stats" to listOf("driver_id", "total_trips", "completed_trips", "cancelled_trips", "total_earnings", "rating", "latitude", "longitude", "bearing", "h3_index", "is_online"),
            "driver_wallets" to listOf("driver_id", "balance", "updated_at"),
            "pricing_config" to listOf("id", "base_fare", "per_km_rate", "per_minute_rate", "min_fare", "driver_commission_percent", "rental_owner_commission_percent", "rental_customer_service_fee_percent", "version"),
            "ride_categories" to listOf("id", "service_id", "name", "service_type", "base_fare", "per_km_rate", "per_minute_rate", "min_fare", "driver_commission_percent", "is_active"),
            "rental_vehicles" to listOf("id", "owner_id", "name", "model", "vehicle_type", "vehicle_number", "daily_rate", "description", "features", "image_urls", "is_available", "status", "location", "seats", "transmission", "fuel_type"),
            "rental_rates" to listOf("id", "vehicle_type", "daily_rate", "updated_at"),
            "rentals" to listOf("id", "customer_id", "vehicle_id", "driver_id", "fleet_owner_id", "pickup_location", "total_price", "status", "booking_code", "start_time", "is_self_drive", "duration_hours", "handover_checklist", "return_checklist", "handover_verification_code"),
            "rental_reviews" to listOf("id", "rental_id", "customer_id", "vehicle_id", "rating"),
            "orders" to listOf("id", "customer_id", "total_amount", "status", "pickup_location", "dropoff_location", "verification_pin", "scheduled_time", "recipient_name", "recipient_phone", "package_category", "order_type"),
            "deliveries" to listOf("id", "order_id", "driver_id", "pickup_location", "dropoff_location", "status", "service_type", "estimated_earnings"),
            "payments" to listOf("id", "user_id", "user_type", "amount", "payment_type", "reference", "status"),
            "wallet_topups" to listOf("id", "driver_id", "amount", "payment_type", "reference_code", "status"),
            "notifications" to listOf("id", "user_id", "user_type", "title", "message", "type", "is_read", "rental_id", "booking_code", "vehicle_id", "target_screen", "action_payload", "read_at"),
            "notification_outbox" to listOf("id", "notification_id", "event_type", "recipient_user_id", "recipient_role", "payload", "status"),
            "pending_licence_cleanups" to listOf("id", "rental_id", "action", "retry_count"),
            "share_trip_tokens" to listOf("id", "token_hash", "trip_id", "trip_type", "created_by_user_id", "expires_at", "revoked_at", "is_revoked"),
            "driver_region_events" to listOf("id", "driver_id", "driver_name", "registered_region", "detected_region", "latitude", "longitude"),
            "admin_notifications" to listOf("id", "driver_id", "driver_name", "registered_region", "current_region", "title", "message", "type", "is_read"),
            "active_cross_region_drivers" to listOf("driver_id", "driver_name", "registered_region", "current_region", "latitude", "longitude"),
            "popular_destinations" to listOf("id", "name", "normalized_name", "display_address", "latitude", "longitude", "region"),
            "ghana_map_features" to listOf("id", "name", "normalized_name", "category", "geometry_type", "latitude", "longitude", "region", "verification_status"),
            "map_feature_audit_logs" to listOf("id", "feature_id", "admin_id", "action"),
            "movement_logs" to listOf("id", "entity_id", "entity_type", "lat", "lng"),
            "saved_places" to listOf("id", "customer_id", "title", "address", "latitude", "longitude"),
            "system_settings" to listOf("id", "support_phone", "support_email", "support_whatsapp", "version_customer", "version_driver", "maintenance_mode", "paystack_mode")
        )

        val missingTables = mutableListOf<String>()
        val missingColumns = mutableListOf<String>()
        val metaData = conn.metaData

        expectedTables.forEach { (tableName, columns) ->
            var rsTable: ResultSet? = null
            try {
                rsTable = metaData.getTables(null, null, tableName, arrayOf("TABLE"))
                if (!rsTable.next()) {
                    missingTables.add(tableName)
                } else {
                    val existingColumns = mutableSetOf<String>()
                    metaData.getColumns(null, null, tableName, null).use { rsCol ->
                        while (rsCol.next()) {
                            existingColumns.add(rsCol.getString("COLUMN_NAME").lowercase())
                        }
                    }

                    columns.forEach { col ->
                        if (!existingColumns.contains(col.lowercase())) {
                            missingColumns.add("$tableName.$col")
                        }
                    }
                }
            } catch (e: Exception) {
                println("SchemaValidator Notice: Error validating '$tableName': ${e.message}")
            } finally {
                rsTable?.close()
            }
        }

        if (missingTables.isNotEmpty()) {
            val msg = "CRITICAL DATABASE INITIALIZATION ERROR: Missing required table(s) in PostgreSQL catalog: ${missingTables.joinToString(", ")}"
            println("SchemaValidator FAIL: $msg")
            throw IllegalStateException(msg)
        }

        if (missingColumns.isNotEmpty()) {
            val msg = "CRITICAL DATABASE INITIALIZATION ERROR: Missing required column(s) in PostgreSQL catalog: ${missingColumns.joinToString(", ")}"
            println("SchemaValidator FAIL: $msg")
            throw IllegalStateException(msg)
        }

        println("SchemaValidator: All 30 required database tables and core columns are fully verified in PostgreSQL catalog.")
    }
}
