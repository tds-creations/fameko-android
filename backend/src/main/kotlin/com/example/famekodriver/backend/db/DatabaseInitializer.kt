package com.example.famekodriver.backend.db

import com.example.famekodriver.core.network.DatabaseConfig
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.mindrot.jbcrypt.BCrypt
import java.sql.Connection
import javax.sql.DataSource

object DatabaseInitializer {
    private var dataSource: HikariDataSource? = null

    fun init(): DataSource {
        if (dataSource == null) {
            println("Initializing Database connection...")
            try {
                val envUrl = System.getenv("DATABASE_URL") ?: System.getenv("DB_URL")
                
                var finalUrl: String
                var finalUser: String? = System.getenv("DB_USER")
                var finalPass: String? = System.getenv("DB_PASS")

                if (envUrl != null && (envUrl.startsWith("postgresql://") || envUrl.startsWith("postgres://"))) {
                    println("Parsing DATABASE_URL from environment...")
                    try {
                        val cleanUrl = envUrl.replace("postgresql://", "http://").replace("postgres://", "http://")
                        val uri = java.net.URI(cleanUrl)
                        val userInfo = uri.userInfo
                        if (userInfo != null && userInfo.contains(":")) {
                            val parts = userInfo.split(":")
                            finalUser = parts[0]
                            finalPass = parts[1]
                        }
                        
                        val host = uri.host
                        val port = if (uri.port != -1) uri.port else 5432
                        val path = uri.path
                        finalUrl = "jdbc:postgresql://$host:$port$path"
                        
                        if (uri.query != null) {
                            finalUrl += "?" + uri.query
                        } else {
                            if (envUrl.contains("localhost") || envUrl.contains("127.0.0.1")) {
                                finalUrl += "?sslmode=disable"
                            }
                        }
                    } catch (e: Exception) {
                        println("Failed to parse URI, using raw URL as JDBC: ${e.message}")
                        finalUrl = if (envUrl.startsWith("jdbc:")) envUrl else "jdbc:$envUrl"
                    }
                } else {
                    finalUrl = envUrl ?: DatabaseConfig.getJdbcUrl()
                }

                finalUser = finalUser ?: DatabaseConfig.DB_USER
                finalPass = finalPass ?: DatabaseConfig.DB_PASS

                println("Connecting to database at: ${finalUrl.split("?")[0]} (user: $finalUser)")

                Class.forName("org.postgresql.Driver")
                val config = HikariConfig().apply {
                    jdbcUrl = finalUrl
                    username = finalUser
                    password = finalPass
                    driverClassName = "org.postgresql.Driver"
                    maximumPoolSize = 10
                    connectionTimeout = 30000
                    idleTimeout = 600000
                    maxLifetime = 1800000
                    isAutoCommit = true
                }
                dataSource = HikariDataSource(config)
                
                dataSource!!.connection.use { conn ->
                    val isPostgres = try { conn.metaData.driverName.contains("PostgreSQL", ignoreCase = true) } catch (_: Exception) { false }
                    val lockId = 74635291L
                    if (isPostgres) {
                        println("Acquiring PostgreSQL advisory lock for migration serialization (lockId=$lockId)...")
                        try {
                            conn.prepareStatement("SELECT pg_advisory_lock(?)").use { stmt ->
                                stmt.setLong(1, lockId)
                                stmt.executeQuery().close()
                            }
                        } catch (e: Exception) {
                            println("Notice: Advisory lock acquisition skipped: ${e.message}")
                        }
                    }

                    try {
                        println("Database connection established. Running centralized bootstrap & migrations...")
                        initSchemaVersion(conn)
                        createTables(conn)
                        migrateTables(conn)
                        migrateFleetOwners(conn)
                        seedPricingConfig(conn)
                        seedRideCategories(conn)
                        seedSystemSettings(conn)
                        seedGhanaMapFeatures(conn)
                        provisionInitialSuperAdmin(conn)
                        SchemaValidator.checkSchemaIntegrity(conn)
                        recordSchemaVersion(conn, 1, "Centralized Baseline Schema V1")
                        println("Database initialization complete.")
                    } finally {
                        if (isPostgres) {
                            try {
                                conn.prepareStatement("SELECT pg_advisory_unlock(?)").use { stmt ->
                                    stmt.setLong(1, lockId)
                                    stmt.executeQuery().close()
                                }
                                println("PostgreSQL advisory lock released.")
                            } catch (_: Exception) {}
                        }
                    }
                }
            } catch (e: Exception) {
                println("DATABASE CRITICAL ERROR: ${e.message}")
                e.printStackTrace()
                throw e
            }
        }
        return dataSource!!
    }

    fun getDataSource(): DataSource = dataSource ?: init()

    private fun initSchemaVersion(conn: Connection) {
        val sql = """
            CREATE TABLE IF NOT EXISTS schema_version (
                version INTEGER PRIMARY KEY,
                description TEXT NOT NULL,
                installed_on TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
        """.trimIndent()
        conn.createStatement().execute(sql)
    }

    private fun recordSchemaVersion(conn: Connection, version: Int, description: String) {
        val sql = """
            INSERT INTO schema_version (version, description)
            VALUES (?, ?)
            ON CONFLICT (version) DO UPDATE SET description = EXCLUDED.description
        """.trimIndent()
        conn.prepareStatement(sql).use { stmt ->
            stmt.setInt(1, version)
            stmt.setString(2, description)
            stmt.executeUpdate()
        }
    }

    private fun createTables(conn: Connection) {
        val statements = listOf(
            """
            CREATE TABLE IF NOT EXISTS schema_version (
                version INTEGER PRIMARY KEY,
                description TEXT NOT NULL,
                installed_on TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS admins (
                id SERIAL PRIMARY KEY,
                username TEXT UNIQUE NOT NULL,
                email TEXT UNIQUE NOT NULL,
                password TEXT NOT NULL,
                role TEXT DEFAULT 'REGIONAL_ADMIN',
                region TEXT,
                can_manage_drivers BOOLEAN DEFAULT TRUE,
                can_view_analytics BOOLEAN DEFAULT TRUE,
                can_manage_orders BOOLEAN DEFAULT TRUE,
                can_manage_admins BOOLEAN DEFAULT FALSE,
                is_active BOOLEAN DEFAULT TRUE,
                date_joined TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS customers (
                id SERIAL PRIMARY KEY,
                name TEXT NOT NULL,
                email TEXT UNIQUE NOT NULL,
                phone TEXT UNIQUE NOT NULL,
                password TEXT NOT NULL,
                region TEXT,
                default_address TEXT,
                profile_picture TEXT,
                wallet_balance DOUBLE PRECISION DEFAULT 0.0,
                rewards_points INTEGER DEFAULT 0,
                completed_rides INTEGER DEFAULT 0,
                unlocked_rewards INTEGER DEFAULT 0,
                redeemed_rewards INTEGER DEFAULT 0,
                rating DOUBLE PRECISION DEFAULT 5.0,
                fcm_token TEXT,
                firebase_uid TEXT UNIQUE,
                is_active BOOLEAN DEFAULT TRUE,
                date_joined TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS drivers (
                id SERIAL PRIMARY KEY,
                full_name TEXT NOT NULL,
                email TEXT UNIQUE NOT NULL,
                phone TEXT UNIQUE NOT NULL,
                region TEXT NOT NULL,
                password TEXT NOT NULL,
                license_number TEXT UNIQUE NOT NULL,
                vehicle_type TEXT,
                vehicle_number TEXT,
                vehicle_model TEXT,
                vehicle_category TEXT DEFAULT 'Basic',
                status TEXT DEFAULT 'PENDING',
                is_online BOOLEAN DEFAULT FALSE,
                service_types TEXT DEFAULT 'BOTH',
                user_role TEXT DEFAULT 'DRIVER',
                company_name TEXT,
                registration_number TEXT,
                profile_picture TEXT,
                license_image TEXT,
                id_front_image TEXT,
                id_back_image TEXT,
                vehicle_image TEXT,
                insurance_cert TEXT,
                roadworthy_cert TEXT,
                emergency_contact_1 TEXT,
                emergency_contact_2 TEXT,
                rating DOUBLE PRECISION DEFAULT 5.0,
                rating_count INTEGER DEFAULT 0,
                daily_fee_paid_at DATE,
                daily_fee_expires_at TIMESTAMP,
                fcm_token TEXT,
                firebase_uid TEXT UNIQUE,
                is_active BOOLEAN DEFAULT TRUE,
                date_joined TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS fleet_owners (
                id SERIAL PRIMARY KEY,
                full_name TEXT NOT NULL,
                email TEXT UNIQUE NOT NULL,
                phone TEXT UNIQUE NOT NULL,
                password TEXT NOT NULL,
                company_name TEXT NOT NULL,
                registration_number TEXT,
                region TEXT,
                status TEXT DEFAULT 'PENDING',
                profile_picture TEXT,
                id_front_image TEXT,
                id_back_image TEXT,
                business_certificate TEXT,
                emergency_contact_1 TEXT,
                emergency_contact_2 TEXT,
                fcm_token TEXT,
                firebase_uid TEXT UNIQUE,
                is_active BOOLEAN DEFAULT TRUE,
                date_joined TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS driver_stats (
                driver_id INTEGER PRIMARY KEY REFERENCES drivers(id) ON DELETE CASCADE,
                total_trips INTEGER DEFAULT 0,
                completed_trips INTEGER DEFAULT 0,
                cancelled_trips INTEGER DEFAULT 0,
                total_earnings NUMERIC(12, 2) DEFAULT 0.0,
                rating DOUBLE PRECISION DEFAULT 5.0,
                acceptance_rate DOUBLE PRECISION DEFAULT 100.0,
                latitude DOUBLE PRECISION,
                longitude DOUBLE PRECISION,
                bearing DOUBLE PRECISION,
                h3_index TEXT,
                is_online BOOLEAN DEFAULT FALSE,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS driver_wallets (
                driver_id INTEGER PRIMARY KEY REFERENCES drivers(id) ON DELETE CASCADE,
                balance DOUBLE PRECISION DEFAULT 0.0,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS pricing_config (
                id SERIAL PRIMARY KEY,
                base_fare NUMERIC(12, 2) DEFAULT 5.0,
                per_km_rate NUMERIC(12, 2) DEFAULT 2.0,
                per_minute_rate NUMERIC(12, 2) DEFAULT 0.5,
                min_fare NUMERIC(12, 2) DEFAULT 10.0,
                milestone_interval INTEGER DEFAULT 50,
                milestone_discount_percent INTEGER DEFAULT 10,
                everyday_discount_enabled BOOLEAN DEFAULT TRUE,
                everyday_discount_percent INTEGER DEFAULT 13,
                peak_multiplier DOUBLE PRECISION DEFAULT 1.0,
                airport_toll_fee DOUBLE PRECISION DEFAULT 20.0,
                driver_commission_percent DOUBLE PRECISION DEFAULT 15.0,
                daily_service_fee NUMERIC(12, 2) DEFAULT 10.0,
                min_balance_to_online DOUBLE PRECISION DEFAULT -50.0,
                rental_daily_rate NUMERIC(12, 2) DEFAULT 400.0,
                rental_commission_percent DOUBLE PRECISION DEFAULT 15.0,
                rental_owner_commission_percent DOUBLE PRECISION DEFAULT 7.5,
                rental_customer_service_fee_percent DOUBLE PRECISION DEFAULT 7.5,
                version INTEGER DEFAULT 1,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS ride_categories (
                id SERIAL PRIMARY KEY,
                service_id TEXT UNIQUE NOT NULL,
                name TEXT NOT NULL,
                description TEXT,
                icon TEXT DEFAULT 'car',
                service_type TEXT DEFAULT 'RIDE_HAILING',
                base_fare NUMERIC(12, 2) DEFAULT 5.0,
                per_km_rate NUMERIC(12, 2) DEFAULT 2.0,
                per_minute_rate NUMERIC(12, 2) DEFAULT 0.5,
                min_fare NUMERIC(12, 2) DEFAULT 10.0,
                driver_commission_percent DOUBLE PRECISION DEFAULT 15.0,
                is_active BOOLEAN DEFAULT TRUE,
                display_order INTEGER DEFAULT 1,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS rental_vehicles (
                id SERIAL PRIMARY KEY,
                owner_id INTEGER REFERENCES fleet_owners(id) ON DELETE CASCADE,
                name TEXT NOT NULL,
                model TEXT,
                vehicle_type TEXT NOT NULL,
                vehicle_number TEXT UNIQUE,
                daily_rate NUMERIC(12, 2) NOT NULL,
                description TEXT,
                features TEXT,
                image_urls TEXT,
                is_available BOOLEAN DEFAULT TRUE,
                status TEXT DEFAULT 'AVAILABLE',
                location TEXT,
                latitude DOUBLE PRECISION,
                longitude DOUBLE PRECISION,
                seats INTEGER DEFAULT 5,
                transmission TEXT DEFAULT 'Automatic',
                fuel_type TEXT DEFAULT 'Petrol',
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS rental_rates (
                id SERIAL PRIMARY KEY,
                vehicle_type TEXT UNIQUE NOT NULL,
                daily_rate NUMERIC(12, 2) NOT NULL,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS rentals (
                id SERIAL PRIMARY KEY,
                booking_code TEXT UNIQUE,
                customer_id INTEGER REFERENCES customers(id) ON DELETE CASCADE NOT NULL,
                vehicle_id INTEGER REFERENCES rental_vehicles(id) ON DELETE CASCADE NOT NULL,
                driver_id INTEGER REFERENCES drivers(id) ON DELETE SET NULL,
                fleet_owner_id INTEGER REFERENCES fleet_owners(id) ON DELETE SET NULL,
                pickup_location TEXT NOT NULL,
                destination_location TEXT,
                pickup_lat DOUBLE PRECISION,
                pickup_lng DOUBLE PRECISION,
                destination_lat DOUBLE PRECISION,
                destination_lng DOUBLE PRECISION,
                stops TEXT,
                total_price NUMERIC(12, 2) NOT NULL,
                owner_earnings NUMERIC(12, 2),
                customer_service_fee NUMERIC(12, 2),
                status TEXT DEFAULT 'PENDING',
                trip_notes TEXT,
                start_time TIMESTAMP,
                is_self_drive BOOLEAN DEFAULT TRUE,
                is_unlocked BOOLEAN DEFAULT FALSE,
                payment_method TEXT DEFAULT 'ELECTRONIC',
                payment_status TEXT DEFAULT 'UNPAID',
                duration_hours INTEGER DEFAULT 24,
                handover_checklist TEXT,
                handover_fuel_level TEXT,
                handover_damage_notes TEXT,
                handover_photos TEXT,
                handover_verification_code TEXT,
                return_checklist TEXT,
                return_fuel_level TEXT,
                return_odometer_km DOUBLE PRECISION,
                return_damage_notes TEXT,
                return_photos TEXT,
                customer_licence_ref TEXT,
                customer_licence_uploaded_at TIMESTAMP,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS rental_reviews (
                id SERIAL PRIMARY KEY,
                rental_id INTEGER REFERENCES rentals(id) ON DELETE CASCADE NOT NULL,
                customer_id INTEGER REFERENCES customers(id) ON DELETE CASCADE NOT NULL,
                vehicle_id INTEGER REFERENCES rental_vehicles(id) ON DELETE CASCADE NOT NULL,
                rating DOUBLE PRECISION NOT NULL,
                comment TEXT,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS orders (
                id SERIAL PRIMARY KEY,
                customer_id INTEGER REFERENCES customers(id) ON DELETE CASCADE NOT NULL,
                total_amount NUMERIC(12, 2) NOT NULL,
                original_fare NUMERIC(12, 2),
                discount_type TEXT DEFAULT 'NONE',
                discount_percent INTEGER DEFAULT 0,
                discount_amount NUMERIC(12, 2) DEFAULT 0.0,
                status TEXT DEFAULT 'PENDING',
                pickup_location TEXT NOT NULL,
                dropoff_location TEXT NOT NULL,
                verification_pin VARCHAR(4),
                scheduled_time TIMESTAMP,
                recipient_name TEXT,
                recipient_phone TEXT,
                package_category TEXT,
                package_weight_size TEXT,
                is_fragile BOOLEAN DEFAULT FALSE,
                package_notes TEXT,
                order_type TEXT DEFAULT 'RIDE_HAILING',
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS deliveries (
                id SERIAL PRIMARY KEY,
                order_id INTEGER REFERENCES orders(id) ON DELETE CASCADE NOT NULL,
                driver_id INTEGER REFERENCES drivers(id) ON DELETE SET NULL,
                pickup_location TEXT NOT NULL,
                dropoff_location TEXT NOT NULL,
                pickup_lat DOUBLE PRECISION,
                pickup_lng DOUBLE PRECISION,
                dropoff_lat DOUBLE PRECISION,
                dropoff_lng DOUBLE PRECISION,
                status TEXT DEFAULT 'PENDING',
                service_type TEXT,
                distance_km DOUBLE PRECISION DEFAULT 0.0,
                estimated_earnings DOUBLE PRECISION DEFAULT 0.0,
                pickup_eta_min DOUBLE PRECISION,
                original_fare DOUBLE PRECISION,
                discount_type TEXT DEFAULT 'NONE',
                discount_percent INTEGER DEFAULT 0,
                discount_amount DOUBLE PRECISION DEFAULT 0.0,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS payments (
                id SERIAL PRIMARY KEY,
                user_id INTEGER NOT NULL,
                user_type TEXT NOT NULL DEFAULT 'CUSTOMER',
                amount NUMERIC(12, 2) NOT NULL,
                payment_type TEXT NOT NULL,
                reference TEXT UNIQUE NOT NULL,
                status TEXT DEFAULT 'PENDING',
                order_id INTEGER REFERENCES orders(id) ON DELETE SET NULL,
                rental_id INTEGER REFERENCES rentals(id) ON DELETE SET NULL,
                metadata TEXT,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS wallet_topups (
                id SERIAL PRIMARY KEY,
                driver_id INTEGER NOT NULL REFERENCES drivers(id) ON DELETE CASCADE,
                amount DOUBLE PRECISION NOT NULL,
                payment_type TEXT DEFAULT 'WALLET_TOPUP',
                reference_code TEXT UNIQUE NOT NULL,
                status TEXT DEFAULT 'PENDING',
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS notifications (
                id SERIAL PRIMARY KEY,
                user_id INTEGER NOT NULL,
                user_type TEXT NOT NULL,
                title TEXT NOT NULL,
                message TEXT NOT NULL,
                type TEXT DEFAULT 'GENERAL',
                is_read BOOLEAN DEFAULT FALSE,
                rental_id INTEGER REFERENCES rentals(id) ON DELETE SET NULL,
                booking_code TEXT,
                vehicle_id INTEGER REFERENCES rental_vehicles(id) ON DELETE SET NULL,
                target_screen TEXT,
                action_payload TEXT,
                read_at TIMESTAMP,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS notification_outbox (
                id SERIAL PRIMARY KEY,
                notification_id INTEGER REFERENCES notifications(id) ON DELETE SET NULL,
                event_type TEXT NOT NULL,
                recipient_user_id INTEGER NOT NULL,
                recipient_role TEXT NOT NULL,
                payload TEXT NOT NULL,
                status TEXT DEFAULT 'PENDING',
                attempt_count INTEGER DEFAULT 0,
                last_attempt_at TIMESTAMP,
                next_retry_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                last_error TEXT,
                delivered_ws_at TIMESTAMP,
                delivered_fcm_at TIMESTAMP,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS pending_licence_cleanups (
                id SERIAL PRIMARY KEY,
                rental_id INTEGER NOT NULL,
                action TEXT DEFAULT 'DELETE',
                retry_count INTEGER DEFAULT 0,
                last_error TEXT,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS share_trip_tokens (
                id SERIAL PRIMARY KEY,
                token_hash TEXT NOT NULL UNIQUE,
                trip_id INTEGER NOT NULL,
                trip_type TEXT NOT NULL,
                created_by_user_id INTEGER NOT NULL,
                expires_at TIMESTAMP NOT NULL,
                revoked_at TIMESTAMP,
                is_revoked BOOLEAN DEFAULT FALSE,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS driver_region_events (
                id SERIAL PRIMARY KEY,
                driver_id INTEGER NOT NULL REFERENCES drivers(id) ON DELETE CASCADE,
                driver_name TEXT NOT NULL,
                registered_region TEXT NOT NULL,
                detected_region TEXT NOT NULL,
                latitude DOUBLE PRECISION NOT NULL,
                longitude DOUBLE PRECISION NOT NULL,
                location_description TEXT,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS admin_notifications (
                id SERIAL PRIMARY KEY,
                driver_id INTEGER NOT NULL REFERENCES drivers(id) ON DELETE CASCADE,
                driver_name TEXT NOT NULL,
                registered_region TEXT NOT NULL,
                current_region TEXT NOT NULL,
                title TEXT NOT NULL,
                message TEXT NOT NULL,
                type TEXT NOT NULL DEFAULT 'CROSS_REGION_ENTRY',
                latitude DOUBLE PRECISION,
                longitude DOUBLE PRECISION,
                location_description TEXT,
                is_read BOOLEAN DEFAULT FALSE,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS active_cross_region_drivers (
                driver_id INTEGER PRIMARY KEY REFERENCES drivers(id) ON DELETE CASCADE,
                driver_name TEXT NOT NULL,
                registered_region TEXT NOT NULL,
                current_region TEXT NOT NULL,
                latitude DOUBLE PRECISION NOT NULL,
                longitude DOUBLE PRECISION NOT NULL,
                location_description TEXT,
                is_stale BOOLEAN DEFAULT FALSE,
                entry_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                last_location_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS popular_destinations (
                id SERIAL PRIMARY KEY,
                name TEXT NOT NULL,
                normalized_name TEXT NOT NULL,
                display_address TEXT NOT NULL,
                latitude DOUBLE PRECISION NOT NULL,
                longitude DOUBLE PRECISION NOT NULL,
                region TEXT DEFAULT 'Greater Accra',
                district TEXT,
                locality TEXT,
                category TEXT DEFAULT 'GENERAL',
                source TEXT DEFAULT 'USER_CONFIRMED',
                source_place_id TEXT,
                osm_type TEXT,
                osm_id BIGINT,
                search_count INTEGER DEFAULT 1,
                selection_count INTEGER DEFAULT 1,
                successful_trip_count INTEGER DEFAULT 0,
                confidence_score DOUBLE PRECISION DEFAULT 1.0,
                is_verified BOOLEAN DEFAULT FALSE,
                last_used_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS ghana_map_features (
                id SERIAL PRIMARY KEY,
                name TEXT NOT NULL,
                normalized_name TEXT NOT NULL,
                description TEXT,
                category TEXT NOT NULL,
                subcategory TEXT,
                geometry_type TEXT DEFAULT 'POINT',
                latitude DOUBLE PRECISION NOT NULL,
                longitude DOUBLE PRECISION NOT NULL,
                coordinates_json TEXT,
                region TEXT DEFAULT 'Greater Accra',
                district TEXT,
                locality TEXT,
                source TEXT DEFAULT 'OSM_GHANA',
                source_place_id TEXT,
                osm_type TEXT,
                osm_id BIGINT,
                verification_status TEXT DEFAULT 'IMPORTED',
                is_active BOOLEAN DEFAULT TRUE,
                properties_json TEXT,
                submitting_driver_id INTEGER,
                rejection_reason TEXT,
                order_id INTEGER,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                last_verified_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS map_feature_audit_logs (
                id SERIAL PRIMARY KEY,
                feature_id INTEGER NOT NULL REFERENCES ghana_map_features(id) ON DELETE CASCADE,
                admin_id INTEGER NOT NULL,
                admin_username TEXT,
                action TEXT NOT NULL,
                previous_status TEXT,
                new_status TEXT,
                previous_values TEXT,
                new_values TEXT,
                rejection_reason TEXT,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS movement_logs (
                id SERIAL PRIMARY KEY,
                entity_id INTEGER NOT NULL,
                entity_type TEXT NOT NULL DEFAULT 'DRIVER',
                lat DOUBLE PRECISION NOT NULL,
                lng DOUBLE PRECISION NOT NULL,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS saved_places (
                id SERIAL PRIMARY KEY,
                customer_id INTEGER NOT NULL REFERENCES customers(id) ON DELETE CASCADE,
                title TEXT NOT NULL,
                address TEXT NOT NULL,
                latitude DOUBLE PRECISION NOT NULL,
                longitude DOUBLE PRECISION NOT NULL,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS system_settings (
                id SERIAL PRIMARY KEY,
                support_phone TEXT DEFAULT '+233200000000',
                support_email TEXT DEFAULT 'support@famekodriver.com',
                support_whatsapp TEXT DEFAULT '+233200000000',
                version_customer TEXT DEFAULT '1.0.0',
                version_driver TEXT DEFAULT '1.0.0',
                maintenance_mode BOOLEAN DEFAULT FALSE,
                paystack_mode TEXT DEFAULT 'TEST',
                paystack_test_secret TEXT,
                paystack_live_secret TEXT,
                paystack_test_public TEXT,
                paystack_live_public TEXT,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent()
        )
        conn.createStatement().use { stmt ->
            statements.forEach { stmt.execute(it) }
        }
    }

    private fun migrateTables(conn: Connection) {
        val migrations = listOf(
            "DO $$ BEGIN IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='rentals' AND column_name='assigned_driver_id') THEN ALTER TABLE rentals RENAME COLUMN assigned_driver_id TO driver_id; END IF; END $$;",
            "ALTER TABLE rentals ADD COLUMN IF NOT EXISTS driver_id INTEGER REFERENCES drivers(id);",
            "ALTER TABLE rentals ADD COLUMN IF NOT EXISTS booking_code TEXT UNIQUE;",
            "ALTER TABLE rentals ADD COLUMN IF NOT EXISTS handover_checklist TEXT;",
            "ALTER TABLE rentals ADD COLUMN IF NOT EXISTS handover_fuel_level TEXT;",
            "ALTER TABLE rentals ADD COLUMN IF NOT EXISTS handover_damage_notes TEXT;",
            "ALTER TABLE rentals ADD COLUMN IF NOT EXISTS handover_photos TEXT;",
            "ALTER TABLE rentals ADD COLUMN IF NOT EXISTS return_checklist TEXT;",
            "ALTER TABLE rentals ADD COLUMN IF NOT EXISTS return_fuel_level TEXT;",
            "ALTER TABLE rentals ADD COLUMN IF NOT EXISTS return_odometer_km DOUBLE PRECISION;",
            "ALTER TABLE rentals ADD COLUMN IF NOT EXISTS return_damage_notes TEXT;",
            "ALTER TABLE rentals ADD COLUMN IF NOT EXISTS return_photos TEXT;",
            "ALTER TABLE rentals ADD COLUMN IF NOT EXISTS handover_verification_code TEXT;",
            "ALTER TABLE drivers ADD COLUMN IF NOT EXISTS insurance_cert TEXT;",
            "ALTER TABLE drivers ADD COLUMN IF NOT EXISTS roadworthy_cert TEXT;",
            "ALTER TABLE drivers ADD COLUMN IF NOT EXISTS user_role TEXT DEFAULT 'DRIVER';",
            "ALTER TABLE drivers ADD COLUMN IF NOT EXISTS company_name TEXT;",
            "ALTER TABLE drivers ADD COLUMN IF NOT EXISTS registration_number TEXT;",
            "ALTER TABLE rental_vehicles ADD COLUMN IF NOT EXISTS owner_id INTEGER REFERENCES fleet_owners(id);",
            "ALTER TABLE rental_vehicles ADD COLUMN IF NOT EXISTS description TEXT;",
            "ALTER TABLE rental_vehicles ADD COLUMN IF NOT EXISTS features TEXT;",
            "ALTER TABLE rental_vehicles ADD COLUMN IF NOT EXISTS image_urls TEXT;",
            "ALTER TABLE rental_vehicles ADD COLUMN IF NOT EXISTS location TEXT;",
            "ALTER TABLE rental_vehicles ADD COLUMN IF NOT EXISTS latitude DOUBLE PRECISION;",
            "ALTER TABLE rental_vehicles ADD COLUMN IF NOT EXISTS longitude DOUBLE PRECISION;",
            "ALTER TABLE rental_vehicles ADD COLUMN IF NOT EXISTS is_available BOOLEAN DEFAULT TRUE;",
            "ALTER TABLE rental_vehicles ADD COLUMN IF NOT EXISTS status TEXT DEFAULT 'AVAILABLE';",
            "ALTER TABLE rental_vehicles ADD COLUMN IF NOT EXISTS model TEXT;",
            "ALTER TABLE rental_vehicles ADD COLUMN IF NOT EXISTS vehicle_number TEXT UNIQUE;",
            "ALTER TABLE rental_vehicles ADD COLUMN IF NOT EXISTS seats INTEGER DEFAULT 5;",
            "ALTER TABLE rental_vehicles ADD COLUMN IF NOT EXISTS transmission TEXT DEFAULT 'Automatic';",
            "ALTER TABLE rental_vehicles ADD COLUMN IF NOT EXISTS fuel_type TEXT DEFAULT 'Petrol';",
            "ALTER TABLE pricing_config ADD COLUMN IF NOT EXISTS rental_commission_percent DOUBLE PRECISION DEFAULT 15.0;",
            "ALTER TABLE pricing_config ADD COLUMN IF NOT EXISTS rental_owner_commission_percent DOUBLE PRECISION DEFAULT 7.5;",
            "ALTER TABLE pricing_config ADD COLUMN IF NOT EXISTS rental_customer_service_fee_percent DOUBLE PRECISION DEFAULT 7.5;",
            "ALTER TABLE pricing_config ADD COLUMN IF NOT EXISTS version INTEGER DEFAULT 1;",
            "ALTER TABLE notifications ADD COLUMN IF NOT EXISTS rental_id INTEGER REFERENCES rentals(id) ON DELETE SET NULL;",
            "ALTER TABLE notifications ADD COLUMN IF NOT EXISTS booking_code TEXT;",
            "ALTER TABLE notifications ADD COLUMN IF NOT EXISTS vehicle_id INTEGER REFERENCES rental_vehicles(id) ON DELETE SET NULL;",
            "ALTER TABLE notifications ADD COLUMN IF NOT EXISTS target_screen TEXT;",
            "ALTER TABLE notifications ADD COLUMN IF NOT EXISTS action_payload TEXT;",
            "ALTER TABLE notifications ADD COLUMN IF NOT EXISTS read_at TIMESTAMP;",
            "ALTER TABLE driver_stats ADD COLUMN IF NOT EXISTS latitude DOUBLE PRECISION;",
            "ALTER TABLE driver_stats ADD COLUMN IF NOT EXISTS longitude DOUBLE PRECISION;",
            "ALTER TABLE driver_stats ADD COLUMN IF NOT EXISTS bearing DOUBLE PRECISION;",
            "ALTER TABLE driver_stats ADD COLUMN IF NOT EXISTS h3_index TEXT;",
            "ALTER TABLE driver_stats ADD COLUMN IF NOT EXISTS is_online BOOLEAN DEFAULT FALSE;",
            "CREATE INDEX IF NOT EXISTS idx_notifications_user ON notifications(user_id, user_type);",
            "CREATE INDEX IF NOT EXISTS idx_notifications_is_read ON notifications(user_id, user_type, is_read);",
            "CREATE INDEX IF NOT EXISTS idx_notifications_rental ON notifications(rental_id);",
            "CREATE INDEX IF NOT EXISTS idx_outbox_status_retry ON notification_outbox(status, next_retry_at);",
            "ALTER TABLE rentals ADD COLUMN IF NOT EXISTS customer_licence_ref TEXT;",
            "ALTER TABLE rentals ADD COLUMN IF NOT EXISTS customer_licence_uploaded_at TIMESTAMP;",
            "CREATE INDEX IF NOT EXISTS idx_pending_licence_cleanups ON pending_licence_cleanups(rental_id);",
            "UPDATE rental_vehicles SET status = 'AVAILABLE' WHERE status IS NULL;",
            "UPDATE rental_vehicles SET is_available = TRUE WHERE is_available IS NULL;",
            "CREATE UNIQUE INDEX IF NOT EXISTS idx_share_trip_tokens_hash ON share_trip_tokens(token_hash);",
            "CREATE INDEX IF NOT EXISTS idx_share_trip_tokens_trip ON share_trip_tokens(trip_id, trip_type);",
            "CREATE INDEX IF NOT EXISTS idx_driver_region_events_driver ON driver_region_events(driver_id);",
            "CREATE INDEX IF NOT EXISTS idx_admin_notifications_read ON admin_notifications(is_read);",
            "CREATE INDEX IF NOT EXISTS idx_active_cross_region_drivers_region ON active_cross_region_drivers(current_region);",
            "CREATE INDEX IF NOT EXISTS idx_popular_destinations_norm ON popular_destinations(normalized_name);",
            "CREATE INDEX IF NOT EXISTS idx_popular_destinations_coords ON popular_destinations(latitude, longitude);",
            "CREATE INDEX IF NOT EXISTS idx_popular_destinations_osm ON popular_destinations(osm_type, osm_id);",
            "CREATE UNIQUE INDEX IF NOT EXISTS idx_popular_destinations_unique ON popular_destinations(normalized_name, ROUND(latitude::numeric, 4), ROUND(longitude::numeric, 4));",
            "CREATE INDEX IF NOT EXISTS idx_ghana_map_features_norm ON ghana_map_features(normalized_name);",
            "CREATE INDEX IF NOT EXISTS idx_ghana_map_features_cat ON ghana_map_features(category, subcategory);",
            "CREATE INDEX IF NOT EXISTS idx_ghana_map_features_coords ON ghana_map_features(latitude, longitude);",
            "CREATE INDEX IF NOT EXISTS idx_ghana_map_features_region ON ghana_map_features(region);",
            "CREATE UNIQUE INDEX IF NOT EXISTS idx_ghana_map_features_unique ON ghana_map_features(normalized_name, ROUND(latitude::numeric, 4), ROUND(longitude::numeric, 4));",
            "ALTER TABLE ghana_map_features ADD COLUMN IF NOT EXISTS submitting_driver_id INTEGER;",
            "ALTER TABLE ghana_map_features ADD COLUMN IF NOT EXISTS rejection_reason TEXT;",
            "ALTER TABLE ghana_map_features ADD COLUMN IF NOT EXISTS order_id INTEGER;",
            "CREATE INDEX IF NOT EXISTS idx_map_feature_audit_feature ON map_feature_audit_logs(feature_id);",
            "CREATE INDEX IF NOT EXISTS idx_deliveries_order_id ON deliveries(order_id);",
            "ALTER TABLE orders ADD COLUMN IF NOT EXISTS order_type TEXT;",
            "UPDATE orders SET order_type = 'PACKAGE_DELIVERY' WHERE id IN (SELECT order_id FROM deliveries WHERE LOWER(service_type) LIKE '%delivery%' OR LOWER(service_type) LIKE '%package%' OR LOWER(service_type) LIKE '%okada%' OR LOWER(service_type) LIKE '%bike%' OR LOWER(service_type) LIKE '%courier%' OR LOWER(service_type) LIKE '%parcel%' OR LOWER(service_type) LIKE '%truck%' OR LOWER(service_type) LIKE '%aboboyaa%' OR LOWER(service_type) LIKE '%express%' OR LOWER(service_type) LIKE '%dispatch%') OR (package_category IS NOT NULL AND package_category != '') OR (recipient_name IS NOT NULL AND recipient_name != '') OR (recipient_phone IS NOT NULL AND recipient_phone != '');",
            "UPDATE orders SET order_type = 'RIDE_HAILING' WHERE (order_type IS NULL OR order_type = '' OR order_type = 'RIDE_HAILING') AND id NOT IN (SELECT order_id FROM deliveries WHERE LOWER(service_type) LIKE '%delivery%' OR LOWER(service_type) LIKE '%package%' OR LOWER(service_type) LIKE '%okada%' OR LOWER(service_type) LIKE '%bike%' OR LOWER(service_type) LIKE '%courier%' OR LOWER(service_type) LIKE '%parcel%' OR LOWER(service_type) LIKE '%truck%' OR LOWER(service_type) LIKE '%aboboyaa%' OR LOWER(service_type) LIKE '%express%' OR LOWER(service_type) LIKE '%dispatch%') AND (package_category IS NULL OR package_category = '') AND (recipient_name IS NULL OR recipient_name = '') AND (recipient_phone IS NULL OR recipient_phone = '');"
        )
        conn.createStatement().use { stmt ->
            migrations.forEach { sql ->
                try { 
                    stmt.execute(sql) 
                } catch (e: Exception) {
                    if (sql.contains("idx_ghana_map_features_unique", ignoreCase = true)) {
                        println("CRITICAL MIGRATION FAILURE: Failed to create required unique index idx_ghana_map_features_unique: ${e.message}")
                        throw IllegalStateException("CRITICAL DATABASE MIGRATION ERROR: Required unique index idx_ghana_map_features_unique could not be created.", e)
                    }
                }
            }
        }
    }

    private fun migrateFleetOwners(conn: Connection) {
        try {
            val insertSql = """
                INSERT INTO fleet_owners (full_name, email, phone, password, company_name, registration_number, region, status, profile_picture, id_front_image, id_back_image, fcm_token)
                SELECT full_name, email, phone, password, COALESCE(company_name, 'Fleet Owner'), registration_number, region, status, profile_picture, id_front_image, id_back_image, fcm_token
                FROM drivers 
                WHERE (user_role = 'OWNER' OR user_role = 'BOTH')
                AND email NOT IN (SELECT email FROM fleet_owners)
            """.trimIndent()
            conn.createStatement().execute(insertSql)

            val relinkVehiclesSql = """
                UPDATE rental_vehicles v
                SET owner_id = fo.id
                FROM fleet_owners fo, drivers d
                WHERE v.owner_id = d.id AND d.email = fo.email AND (d.user_role = 'OWNER' OR d.user_role = 'BOTH')
            """.trimIndent()
            try {
                conn.createStatement().execute(relinkVehiclesSql)
            } catch (_: Exception) {}

            conn.createStatement().execute("DELETE FROM orders WHERE id = 0; SELECT setval('orders_id_seq', GREATEST((SELECT COALESCE(MAX(id), 1) FROM orders), 1), true);")
        } catch (e: Exception) {
            println("Migration notice (migrateFleetOwners): ${e.message}")
        }
    }

    private fun seedPricingConfig(conn: Connection) {
        try {
            val res = conn.createStatement().executeQuery("SELECT COUNT(*) FROM pricing_config")
            if (res.next() && res.getInt(1) == 0) {
                println("Seeding default pricing_config...")
                val sql = """
                    INSERT INTO pricing_config 
                    (base_fare, per_km_rate, per_minute_rate, min_fare, driver_commission_percent, peak_multiplier, daily_service_fee, rental_daily_rate, rental_commission_percent, rental_owner_commission_percent, rental_customer_service_fee_percent, version)
                    VALUES (5.0, 2.0, 0.5, 10.0, 15.0, 1.0, 10.0, 400.0, 15.0, 7.5, 7.5, 1)
                """.trimIndent()
                conn.createStatement().execute(sql)
            }
        } catch (e: Exception) {
            println("Seeding error (pricing_config): ${e.message}")
        }
    }

    private fun seedRideCategories(conn: Connection) {
        try {
            val res = conn.createStatement().executeQuery("SELECT COUNT(*) FROM ride_categories")
            if (res.next() && res.getInt(1) == 0) {
                println("Seeding ride categories...")
                val categories = listOf(
                    "('Economy', 'Economy', 'Quick and affordable rides', 'car', 'RIDE_HAILING', 5.0, 2.0, 0.5, 10.0, 15.0, 1)",
                    "('Comfort', 'Comfort', 'Newer cars, extra legroom', 'car', 'RIDE_HAILING', 6.5, 2.6, 0.5, 10.0, 15.0, 2)",
                    "('Pragya', 'Pragya', 'Local tricycle trips', 'pragya', 'RIDE_HAILING', 3.5, 1.4, 0.5, 7.0, 15.0, 3)"
                )
                val sql = """
                    INSERT INTO ride_categories 
                    (service_id, name, description, icon, service_type, base_fare, per_km_rate, per_minute_rate, min_fare, driver_commission_percent, display_order)
                    VALUES ${categories.joinToString(",")}
                """.trimIndent()
                conn.createStatement().execute(sql)
                println("Ride categories seeded.")
            }
        } catch (e: Exception) {
            println("Seeding error (ride_categories): ${e.message}")
        }
    }

    private fun seedSystemSettings(conn: Connection) {
        try {
            val res = conn.createStatement().executeQuery("SELECT COUNT(*) FROM system_settings")
            if (res.next() && res.getInt(1) == 0) {
                println("Seeding default system_settings...")
                val sql = """
                    INSERT INTO system_settings 
                    (support_phone, support_email, support_whatsapp, version_customer, version_driver, maintenance_mode, paystack_mode)
                    VALUES ('+233200000000', 'support@famekodriver.com', '+233200000000', '1.0.0', '1.0.0', FALSE, 'TEST')
                """.trimIndent()
                conn.createStatement().execute(sql)
            }
        } catch (e: Exception) {
            println("Seeding error (system_settings): ${e.message}")
        }
    }

    private fun seedGhanaMapFeatures(conn: Connection) {
        try {
            val res = conn.createStatement().executeQuery("SELECT COUNT(*) FROM ghana_map_features")
            if (res.next() && res.getInt(1) == 0) {
                println("Seeding Ghana Map Features...")
                val features = listOf(
                    tuple("Korle Bu Teaching Hospital", "HEALTHCARE", "HOSPITAL", 5.5380, -0.2260, "Greater Accra", "Korle Klottey", "Korle Bu", "POINT"),
                    tuple("Ridge Hospital (Greater Accra Regional)", "HEALTHCARE", "HOSPITAL", 5.5570, -0.1980, "Greater Accra", "Accra Central", "Ridge", "POINT"),
                    tuple("Komfo Anokye Teaching Hospital (KATH)", "HEALTHCARE", "HOSPITAL", 6.6940, -1.6280, "Ashanti Region", "Kumasi Central", "Bantama", "POINT"),
                    tuple("Tamale Teaching Hospital", "HEALTHCARE", "HOSPITAL", 9.4007, -0.8393, "Northern Region", "Tamale Metro", "Tamale", "POINT"),
                    tuple("Cape Coast Teaching Hospital", "HEALTHCARE", "HOSPITAL", 5.1200, -1.2600, "Central Region", "Cape Coast", "Abura", "POINT"),
                    tuple("Koforidua Regional Hospital", "HEALTHCARE", "HOSPITAL", 6.0941, -0.2591, "Eastern Region", "New Juaben", "Koforidua", "POINT"),

                    tuple("Kotoka International Airport (ACC)", "TRANSPORT", "AIRPORT", 5.6037, -0.1870, "Greater Accra", "Airport City", "Accra", "POINT"),
                    tuple("Circle Kwame Nkrumah VIP Station", "TRANSPORT", "STATION", 5.5580, -0.2070, "Greater Accra", "Klottey Korle", "Circle", "POINT"),
                    tuple("Lapaz Main Trotro Station", "TRANSPORT", "STATION", 5.6088, -0.2325, "Greater Accra", "Okaikwei North", "Lapaz", "POINT"),
                    tuple("Kejetia Market Bus Terminal", "TRANSPORT", "STATION", 6.6900, -1.6230, "Ashanti Region", "Kumasi", "Kejetia", "POINT"),
                    tuple("Asafo VIP Transport Station", "TRANSPORT", "STATION", 6.6850, -1.6150, "Ashanti Region", "Kumasi", "Asafo", "POINT"),

                    tuple("Accra Mall", "COMMERCIAL", "MALL", 5.6225, -0.1772, "Greater Accra", "Ayawaso West", "Spintex", "POINT"),
                    tuple("Achimota Retail Centre", "COMMERCIAL", "MALL", 5.6220, -0.2240, "Greater Accra", "Okaikwei North", "Achimota", "POINT"),
                    tuple("Kumasi City Mall", "COMMERCIAL", "MALL", 6.6710, -1.6090, "Ashanti Region", "Asokwa", "Kumasi", "POINT"),
                    tuple("Kaneshie Market Complex", "COMMERCIAL", "MARKET", 5.5601, -0.2335, "Greater Accra", "Okaikwei South", "Kaneshie", "POINT"),
                    tuple("Kejetia Central Market", "COMMERCIAL", "MARKET", 6.6910, -1.6240, "Ashanti Region", "Kumasi", "Kejetia", "POINT"),

                    tuple("University of Ghana (Legon)", "EDUCATION", "UNIVERSITY", 5.6500, -0.1870, "Greater Accra", "Ayawaso West", "Legon", "POINT"),
                    tuple("Kwame Nkrumah University of Science and Technology (KNUST)", "EDUCATION", "UNIVERSITY", 6.6745, -1.5716, "Ashanti Region", "Oforikrom", "Kumasi", "POINT"),
                    tuple("University of Cape Coast (UCC)", "EDUCATION", "UNIVERSITY", 5.1055, -1.2828, "Central Region", "Cape Coast", "Cape Coast", "POINT"),

                    tuple("Ghana Police Headquarters", "PUBLIC_SERVICES", "POLICE", 5.5680, -0.1830, "Greater Accra", "Cantonments", "Accra", "POINT"),
                    tuple("Ghana National Fire Service HQ", "PUBLIC_SERVICES", "FIRE_STATION", 5.5520, -0.1990, "Greater Accra", "Ministries", "Accra", "POINT"),

                    tuple("N1 George W. Bush Highway", "GEOGRAPHIC", "ROAD", 5.6100, -0.2100, "Greater Accra", "Accra", "Lapaz-Mallam", "LINESTRING", "[[ -0.2500, 5.5900 ], [ -0.2325, 5.6088 ], [ -0.1772, 5.6225 ]]"),
                    tuple("Spintex Road", "GEOGRAPHIC", "ROAD", 5.6300, -0.1300, "Greater Accra", "Ledzokuku", "Spintex", "LINESTRING", "[[ -0.1772, 5.6225 ], [ -0.1300, 5.6300 ], [ -0.0800, 5.6350 ]]")
                )

                val insertSql = """
                    INSERT INTO ghana_map_features 
                    (name, normalized_name, category, subcategory, latitude, longitude, region, district, locality, geometry_type, coordinates_json, source, verification_status, is_active)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'OSM_GHANA_SEED', 'VERIFIED', TRUE)
                    ON CONFLICT (normalized_name, ROUND(latitude::numeric, 4), ROUND(longitude::numeric, 4)) DO NOTHING
                """.trimIndent()

                val stmt = conn.prepareStatement(insertSql)
                for (f in features) {
                    stmt.setString(1, f.name)
                    stmt.setString(2, f.name.lowercase().trim())
                    stmt.setString(3, f.category)
                    stmt.setString(4, f.subcategory)
                    stmt.setDouble(5, f.latitude)
                    stmt.setDouble(6, f.longitude)
                    stmt.setString(7, f.region)
                    stmt.setString(8, f.district)
                    stmt.setString(9, f.locality)
                    stmt.setString(10, f.geomType)
                    stmt.setString(11, f.coordsJson)
                    stmt.executeUpdate()
                }
                println("Seeded Ghana Map Features successfully.")
            }
        } catch (e: Exception) {
            println("Error seeding Ghana Map Features: ${e.message}")
        }
    }

    private fun provisionInitialSuperAdmin(conn: Connection) {
        try {
            val checkSql = "SELECT COUNT(*) FROM admins WHERE UPPER(role) = 'SUPERADMIN' AND is_active = TRUE"
            val rs = conn.createStatement().executeQuery(checkSql)
            if (rs.next() && rs.getInt(1) > 0) {
                println("DatabaseInitializer: Active SUPERADMIN account exists. Preserving existing SuperAdmin credentials.")
                return
            }

            println("DatabaseInitializer: No active SUPERADMIN account found. Provisioning initial SuperAdmin...")

            val email = System.getenv("FAMEKO_SUPERADMIN_EMAIL")
                ?: System.getenv("SUPERADMIN_EMAIL")
                ?: System.getenv("INITIAL_SUPERADMIN_EMAIL")

            val password = System.getenv("FAMEKO_SUPERADMIN_INITIAL_PASSWORD")
                ?: System.getenv("SUPERADMIN_INITIAL_PASSWORD")
                ?: System.getenv("INITIAL_SUPERADMIN_PASSWORD")

            val username = System.getenv("FAMEKO_SUPERADMIN_USERNAME")
                ?: System.getenv("SUPERADMIN_USERNAME")
                ?: System.getenv("INITIAL_SUPERADMIN_USERNAME")
                ?: "admin"

            if (email.isNullOrBlank() || password.isNullOrBlank()) {
                val msg = "CRITICAL CONFIGURATION ERROR: No active SUPERADMIN account exists in PostgreSQL, and required bootstrap environment variables (FAMEKO_SUPERADMIN_EMAIL and FAMEKO_SUPERADMIN_INITIAL_PASSWORD) are missing or blank."
                println("DatabaseInitializer FAIL: $msg")
                throw IllegalStateException(msg)
            }

            val cleanEmail = email.trim().lowercase()
            val cleanUser = username.trim()
            val cleanPass = password.trim()

            if (cleanPass.length < 8) {
                throw IllegalArgumentException("CRITICAL CONFIGURATION ERROR: Initial SuperAdmin password in FAMEKO_SUPERADMIN_INITIAL_PASSWORD must be at least 8 characters.")
            }

            val hashedPassword = BCrypt.hashpw(cleanPass, BCrypt.gensalt())

            val insertSql = """
                INSERT INTO admins (username, email, password, role, region, can_manage_drivers, can_view_analytics, can_manage_orders, can_manage_admins, is_active)
                VALUES (?, ?, ?, 'SUPERADMIN', NULL, TRUE, TRUE, TRUE, TRUE, TRUE)
                ON CONFLICT (username) DO NOTHING
            """.trimIndent()

            conn.prepareStatement(insertSql).use { stmt ->
                stmt.setString(1, cleanUser)
                stmt.setString(2, cleanEmail)
                stmt.setString(3, hashedPassword)
                val rows = stmt.executeUpdate()
                if (rows > 0) {
                    println("DatabaseInitializer: Initial SUPERADMIN account successfully provisioned for username '$cleanUser'.")
                } else {
                    println("DatabaseInitializer: SUPERADMIN provisioning skipped (username '$cleanUser' already exists).")
                }
            }
        } catch (e: Exception) {
            if (e is IllegalStateException || e is IllegalArgumentException) {
                throw e
            } else {
                println("DatabaseInitializer Error (provisionInitialSuperAdmin): ${e.message}")
                throw IllegalStateException("Failed to provision initial SuperAdmin account: ${e.message}", e)
            }
        }
    }

    private data class FeatureSeedTuple(
        val name: String,
        val category: String,
        val subcategory: String,
        val latitude: Double,
        val longitude: Double,
        val region: String,
        val district: String,
        val locality: String,
        val geomType: String = "POINT",
        val coordsJson: String? = null
    )

    private fun tuple(name: String, cat: String, subcat: String, lat: Double, lng: Double, reg: String, dist: String, loc: String, geomType: String = "POINT", coordsJson: String? = null) =
        FeatureSeedTuple(name, cat, subcat, lat, lng, reg, dist, loc, geomType, coordsJson)
}
