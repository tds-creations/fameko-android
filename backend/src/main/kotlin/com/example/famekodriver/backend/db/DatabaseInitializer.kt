package com.example.famekodriver.backend.db

import com.example.famekodriver.core.network.DatabaseConfig
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import java.sql.Connection
import javax.sql.DataSource
import org.mindrot.jbcrypt.BCrypt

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
                        println("Database connection established. Running migrations...")
                        createTables(conn)
                        migrateTables(conn)
                        migrateFleetOwners(conn)
                        seedAdmin(conn)
                        seedTestCustomer(conn)
                        seedRideCategories(conn)
                        seedRentalVehicles(conn)
                        seedRentals(conn)
                        SchemaValidator.checkSchemaIntegrity(conn)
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

    private fun createTables(conn: Connection) {
        val statements = listOf(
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
                status TEXT DEFAULT 'PENDING',
                is_online BOOLEAN DEFAULT FALSE,
                service_types TEXT DEFAULT 'BOTH',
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
                date_joined TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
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
                is_active BOOLEAN DEFAULT TRUE,
                date_joined TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS pricing_config (
                id SERIAL PRIMARY KEY,
                base_fare NUMERIC(12, 2) DEFAULT 0.0,
                per_km_rate NUMERIC(12, 2) DEFAULT 0.0,
                per_minute_rate NUMERIC(12, 2) DEFAULT 0.0,
                min_fare NUMERIC(12, 2) DEFAULT 0.0,
                milestone_interval INTEGER DEFAULT 0,
                milestone_discount_percent INTEGER DEFAULT 0,
                everyday_discount_enabled BOOLEAN DEFAULT TRUE,
                everyday_discount_percent INTEGER DEFAULT 10,
                driver_commission_percent DOUBLE PRECISION DEFAULT 0.0,
                peak_multiplier DOUBLE PRECISION DEFAULT 1.0,
                daily_service_fee NUMERIC(12, 2) DEFAULT 0.0,
                rental_daily_rate NUMERIC(12, 2) DEFAULT 400.0,
                rental_commission_percent DOUBLE PRECISION DEFAULT 15.0,
                rental_owner_commission_percent DOUBLE PRECISION DEFAULT 7.5,
                rental_customer_service_fee_percent DOUBLE PRECISION DEFAULT 7.5,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS rental_vehicles (
                id SERIAL PRIMARY KEY,
                owner_id INTEGER NOT NULL,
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
                customer_id INTEGER REFERENCES customers(id) NOT NULL,
                vehicle_id INTEGER REFERENCES rental_vehicles(id) NOT NULL,
                driver_id INTEGER REFERENCES drivers(id),
                pickup_location TEXT,
                destination_location TEXT,
                pickup_lat DOUBLE PRECISION,
                pickup_lng DOUBLE PRECISION,
                destination_lat DOUBLE PRECISION,
                destination_lng DOUBLE PRECISION,
                stops TEXT,
                total_price NUMERIC(12, 2) NOT NULL,
                status TEXT DEFAULT 'PENDING',
                booking_code TEXT UNIQUE,
                trip_notes TEXT,
                start_time TIMESTAMP,
                is_self_drive BOOLEAN DEFAULT FALSE,
                is_unlocked BOOLEAN DEFAULT FALSE,
                payment_method TEXT DEFAULT 'ELECTRONIC',
                payment_status TEXT DEFAULT 'PENDING',
                duration_hours INTEGER DEFAULT 24,
                handover_checklist TEXT,
                handover_fuel_level TEXT,
                handover_damage_notes TEXT,
                handover_photos TEXT,
                return_checklist TEXT,
                return_fuel_level TEXT,
                return_odometer_km DOUBLE PRECISION,
                return_damage_notes TEXT,
                return_photos TEXT,
                handover_verification_code TEXT,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS rental_reviews (
                id SERIAL PRIMARY KEY,
                rental_id INTEGER REFERENCES rentals(id) NOT NULL,
                customer_id INTEGER REFERENCES customers(id) NOT NULL,
                vehicle_id INTEGER REFERENCES rental_vehicles(id) NOT NULL,
                rating DOUBLE PRECISION NOT NULL,
                review_text TEXT,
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
                type TEXT NOT NULL,
                is_read BOOLEAN DEFAULT FALSE,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS orders (
                id SERIAL PRIMARY KEY,
                customer_id INTEGER REFERENCES customers(id) NOT NULL,
                total_amount NUMERIC(12, 2) NOT NULL,
                original_fare NUMERIC(12, 2),
                discount_type TEXT DEFAULT 'NONE',
                discount_percent INTEGER DEFAULT 0,
                discount_amount NUMERIC(12, 2) DEFAULT 0.0,
                status TEXT DEFAULT 'Pending',
                pickup_location TEXT,
                dropoff_location TEXT,
                verification_pin VARCHAR(4),
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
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
                fcm_token TEXT,
                is_active BOOLEAN DEFAULT TRUE,
                date_joined TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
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
            "ALTER TABLE rental_vehicles ADD COLUMN IF NOT EXISTS owner_id INTEGER REFERENCES drivers(id);",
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
            "ALTER TABLE notifications ADD COLUMN IF NOT EXISTS rental_id INTEGER REFERENCES rentals(id) ON DELETE SET NULL;",
            "ALTER TABLE notifications ADD COLUMN IF NOT EXISTS booking_code TEXT;",
            "ALTER TABLE notifications ADD COLUMN IF NOT EXISTS vehicle_id INTEGER REFERENCES rental_vehicles(id) ON DELETE SET NULL;",
            "ALTER TABLE notifications ADD COLUMN IF NOT EXISTS target_screen TEXT;",
            "ALTER TABLE notifications ADD COLUMN IF NOT EXISTS action_payload TEXT;",
            "ALTER TABLE notifications ADD COLUMN IF NOT EXISTS read_at TIMESTAMP;",
            "CREATE TABLE IF NOT EXISTS notification_outbox (id SERIAL PRIMARY KEY, notification_id INTEGER REFERENCES notifications(id) ON DELETE SET NULL, event_type TEXT NOT NULL, recipient_user_id INTEGER NOT NULL, recipient_role TEXT NOT NULL, payload TEXT NOT NULL, created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, attempt_count INTEGER DEFAULT 0, last_attempt_at TIMESTAMP, next_retry_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, status TEXT DEFAULT 'PENDING', last_error TEXT, delivered_ws_at TIMESTAMP, delivered_fcm_at TIMESTAMP);",
            "CREATE INDEX IF NOT EXISTS idx_notifications_user ON notifications(user_id, user_type);",
            "CREATE INDEX IF NOT EXISTS idx_notifications_is_read ON notifications(user_id, user_type, is_read);",
            "CREATE INDEX IF NOT EXISTS idx_notifications_rental ON notifications(rental_id);",
            "CREATE INDEX IF NOT EXISTS idx_outbox_status_retry ON notification_outbox(status, next_retry_at);",
            "UPDATE rental_vehicles SET status = 'AVAILABLE' WHERE status IS NULL;",
            "UPDATE rental_vehicles SET is_available = TRUE WHERE is_available IS NULL;"
        )
        conn.createStatement().use { stmt ->
            migrations.forEach { 
                try { stmt.execute(it) } catch (e: Exception) { /* Ignore */ }
            }
        }
    }

    private fun seedTestCustomer(conn: Connection) {
        try {
            val passHash = org.mindrot.jbcrypt.BCrypt.hashpw("password123", org.mindrot.jbcrypt.BCrypt.gensalt())
            val sql = """
                INSERT INTO customers (id, name, email, phone, password, region, default_address)
                VALUES (1, 'Kwame Boateng', 'testcustomer@fameko.com', '+233241234567', '$passHash', 'Greater Accra', 'East Legon, Accra')
                ON CONFLICT (id) DO UPDATE SET
                    name = EXCLUDED.name,
                    email = EXCLUDED.email,
                    phone = EXCLUDED.phone,
                    password = EXCLUDED.password
            """.trimIndent()
            conn.createStatement().execute(sql)
            println("Database: Test customer (id=1, Kwame Boateng) seeded successfully.")
        } catch (e: Exception) {
            println("Database: Customer seeding notice: ${e.message}")
        }
    }

    private fun migrateFleetOwners(conn: Connection) {
        try {
            println("Migration: Moving fleet owners from drivers to fleet_owners table...")
            val insertSql = """
                INSERT INTO fleet_owners (full_name, email, phone, password, company_name, registration_number, region, status, profile_picture, id_front_image, id_back_image, fcm_token)
                SELECT full_name, email, phone, password, COALESCE(company_name, 'My Fleet'), registration_number, region, status, profile_picture, id_front_image, id_back_image, fcm_token
                FROM drivers 
                WHERE (user_role = 'OWNER' OR user_role = 'BOTH')
                AND email NOT IN (SELECT email FROM fleet_owners)
            """.trimIndent()
            conn.createStatement().execute(insertSql)

            val linkSql = """
                UPDATE drivers d
                SET fleet_owner_id = fo.id
                FROM fleet_owners fo
                WHERE d.email = fo.email
                AND (d.user_role = 'OWNER' OR d.user_role = 'BOTH')
                AND d.fleet_owner_id IS NULL
            """.trimIndent()
            try {
                conn.createStatement().execute(linkSql)
            } catch (_: Exception) {}

            conn.createStatement().execute("DELETE FROM orders WHERE id = 0; SELECT setval('orders_id_seq', GREATEST((SELECT COALESCE(MAX(id), 1) FROM orders), 1), true); UPDATE rental_vehicles SET owner_id = 1 WHERE owner_id IS NULL OR owner_id = 0; UPDATE drivers SET id_front_image = 'https://res.cloudinary.com/df3jnubvy/image/upload/v1791741320/dwxrif1bfvyzhohq35cf.jpg' WHERE id = 1 AND (id_front_image IS NULL OR id_front_image = ''); UPDATE drivers SET profile_picture = 'https://res.cloudinary.com/df3jnubvy/image/upload/v1791762553/fm2wfzoew2flpxqmule6.jpg' WHERE id = 1 AND (profile_picture IS NULL OR profile_picture = ''); UPDATE drivers SET vehicle_image = 'https://res.cloudinary.com/df3jnubvy/image/upload/v1791741351/fleet_vehicles/l2lqzyaouzhbkcfxf98q.jpg' WHERE id = 1 AND (vehicle_image IS NULL OR vehicle_image = '');")

            println("Migration: Fleet owner data migration complete.")
        } catch (e: Exception) {
            println("Migration error (migrateFleetOwners): ${e.message}")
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

    private fun seedRentalVehicles(conn: Connection) {
        try {
            val res = conn.createStatement().executeQuery("SELECT COUNT(*) FROM rental_vehicles")
            if (res.next() && res.getInt(1) == 0) {
                println("Seeding initial rental vehicles...")
                val sql = """
                    INSERT INTO rental_vehicles 
                    (owner_id, name, model, vehicle_type, vehicle_number, daily_rate, description, features, image_urls, is_available, status, location, seats, transmission, fuel_type)
                    VALUES 
                    (1, '2023 Toyota RAV4 XLE', 'RAV4 XLE', 'SUV', 'GW-4821-23', 650.00, 'Clean, well-maintained 2023 Toyota RAV4 XLE with ice-cold dual-zone AC, reverse camera, and spacious boot for Accra city or uncountry trips.', 'Air Conditioning, GPS Navigation, Backup Camera, Bluetooth', 'https://images.unsplash.com/photo-1568605117036-5fe5e7bab0b7?w=800&auto=format&fit=crop&q=80', true, 'AVAILABLE', 'East Legon, Lagos Ave, Accra', 5, 'Automatic', 'Petrol'),
                    (1, '2022 Toyota Corolla', 'Corolla', 'Sedan', 'GR-1092-22', 420.00, 'Reliable and fuel-efficient 2022 Toyota Corolla Sedan for smooth daily commuting in Accra.', 'Air Conditioning, Bluetooth, USB Charger, Eco Mode', 'https://images.unsplash.com/photo-1590362891991-f776e747a588?w=800&auto=format&fit=crop&q=80', true, 'AVAILABLE', 'Osu, Oxford St, Accra', 5, 'Automatic', 'Petrol'),
                    (1, '2021 Honda CR-V', 'CR-V', 'SUV', 'GT-7734-21', 580.00, 'Spacious 2021 Honda CR-V with leather interior, sunroof, and all-wheel drive.', 'Air Conditioning, Leather Seats, GPS, Sunroof', 'https://images.unsplash.com/photo-1618843479313-40f8afb4b4d8?w=800&auto=format&fit=crop&q=80', true, 'AVAILABLE', 'Cantonments, Accra', 5, 'Automatic', 'Petrol'),
                    (1, '2022 Toyota Hilux 4x4', 'Hilux', 'Pickup', 'GN-5510-22', 750.00, 'Rugged 4x4 Toyota Hilux Double Cab pickup truck for heavy duty and upcountry journeys.', 'Air Conditioning, 4x4 Drive, Tow Hitch, Bluetooth', 'https://images.unsplash.com/photo-1559416523-140ddc3d238c?w=800&auto=format&fit=crop&q=80', false, 'MAINTENANCE', 'Airport Residential, Accra', 5, 'Manual', 'Diesel'),
                    (1, '2020 Kia Sportage', 'Sportage', 'SUV', 'GE-3308-20', 520.00, 'Compact crossover SUV with comfortable seats and Bluetooth connectivity.', 'Air Conditioning, Bluetooth, Backup Camera', 'https://images.unsplash.com/photo-1583121274602-3e2820c69888?w=800&auto=format&fit=crop&q=80', false, 'INACTIVE', 'Spintex, Accra', 5, 'Automatic', 'Petrol'),
                    (1, '2024 Hyundai Tucson', 'Tucson', 'SUV', 'GT-1094-24', 680.00, 'Modern 2024 Hyundai Tucson Hybrid with digital dashboard and advanced safety features.', 'Air Conditioning, Digital Dash, Apple CarPlay, Adaptive Cruise', 'https://images.unsplash.com/photo-1549399542-7e3f8b79c341?w=800&auto=format&fit=crop&q=80', true, 'AVAILABLE', 'Adum, Kumasi', 5, 'Automatic', 'Hybrid')
                """.trimIndent()
                conn.createStatement().execute(sql)
                println("Initial rental vehicles seeded successfully.")
            }
        } catch (e: Exception) {
            println("Database: Rental vehicles seeding notice: ${e.message}")
        }
    }

    private fun seedRentals(conn: Connection) {
        try {
            val res = conn.createStatement().executeQuery("SELECT COUNT(*) FROM rentals")
            if (res.next() && res.getInt(1) == 0) {
                println("Seeding initial rental bookings...")
                val sql = """
                    INSERT INTO rentals 
                    (customer_id, vehicle_id, driver_id, pickup_location, destination_location, total_price, status, booking_code, trip_notes, start_time, is_self_drive, payment_method, payment_status, duration_hours, handover_verification_code)
                    VALUES 
                    (1, 1, 1, 'East Legon, Lagos Ave, Accra', 'Kotoka Int Airport, Accra', 1950.00, 'BOOKED', 'FMK-84920', 'Arriving at 9:45 AM', CURRENT_TIMESTAMP, true, 'CASH', 'PAID', 72, '482915'),
                    (1, 2, 1, 'Airport Residential Area, Accra', 'Osu Oxford Street, Accra', 1500.00, 'BOOKED', 'FMK-83104', 'Chauffeur requested', CURRENT_TIMESTAMP, false, 'CASH', 'PAID', 48, '849210'),
                    (1, 6, 1, 'Osu Oxford Street, Accra', 'East Legon, Accra', 3200.00, 'ACTIVE', 'FMK-81055', 'Long distance travel to Kumasi', CURRENT_TIMESTAMP, true, 'CASH', 'PAID', 120, '109424'),
                    (1, 3, 1, 'Market Circle, Takoradi', 'Kotoka Int Airport, Accra', 2400.00, 'COMPLETED', 'FMK-79412', 'Family trip', CURRENT_TIMESTAMP - INTERVAL '7 days', true, 'CASH', 'PAID', 72, '794120')
                """.trimIndent()
                conn.createStatement().execute(sql)
                println("Initial rental bookings seeded successfully.")
            }
        } catch (e: Exception) {
            println("Database: Rental bookings seeding notice: ${e.message}")
        }
    }

    private fun seedAdmin(conn: Connection) {
        try {
            val res = conn.createStatement().executeQuery("SELECT COUNT(*) FROM admins WHERE username = 'admin'")
            if (res.next() && res.getInt(1) == 0) {
                val hashedPass = BCrypt.hashpw("feroA5002", BCrypt.gensalt())
                val sql = "INSERT INTO admins (username, email, password, role, can_manage_admins) VALUES ('admin', 'niiodartei24@gmail.com', ?, 'SUPERADMIN', true)"
                val stmt = conn.prepareStatement(sql)
                stmt.setString(1, hashedPass)
                stmt.executeUpdate()
                println("Superadmin seeded.")
            }
        } catch (e: Exception) {
            println("Seeding error: ${e.message}")
        }
    }
}
