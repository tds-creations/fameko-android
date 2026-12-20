package com.example.famekodriver.backend.db

import com.example.famekodriver.core.domain.model.*
import com.example.famekodriver.backend.services.RedisManager
import com.example.famekodriver.backend.services.H3Helper
import com.example.famekodriver.backend.plugins.AdminPrincipal
import com.google.firebase.auth.FirebaseAuth
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.mindrot.jbcrypt.BCrypt
import java.net.HttpURLConnection
import java.net.URL
import java.io.OutputStreamWriter
import java.sql.Connection
import java.sql.Timestamp
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.max
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object DatabaseRepository {

    fun normalizePhone(phone: String?): String {
        if (phone == null) return ""
        var cleaned = phone.trim().replace(" ", "").replace("-", "")
        if (cleaned.startsWith("0")) {
            cleaned = cleaned.substring(1)
        }
        if (cleaned.startsWith("+233")) {
            return cleaned
        }
        if (cleaned.startsWith("233")) {
            return "+$cleaned"
        }
        if (cleaned.startsWith("+")) {
            return cleaned
        }
        return "+233$cleaned"
    }

    fun getPhoneVariations(phone: String?): List<String> {
        if (phone.isNullOrBlank()) return emptyList()
        val trimmed = phone.trim().replace(" ", "").replace("-", "")
        val digits = trimmed.removePrefix("+").removePrefix("233").let {
            if (it.startsWith("0")) it.substring(1) else it
        }
        if (digits.isEmpty()) return listOf(phone)

        return listOf(
            "+233$digits",
            "233$digits",
            "0$digits",
            digits
        ).distinct()
    }

    fun getPricingConfig(): PricingConfig {
        val cached = RedisManager.get("config:pricing")
        if (cached != null) {
            try {
                return com.google.gson.Gson().fromJson(cached, PricingConfig::class.java)
            } catch (e: Exception) { }
        }

        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.createStatement().executeQuery("SELECT * FROM pricing_config LIMIT 1")
            if (rs.next()) {
                val everydayEnabled = try { rs.getBoolean("everyday_discount_enabled") } catch (e: Exception) { true }
                val everydayPercent = try { rs.getInt("everyday_discount_percent").let { if (it <= 0) 10 else it } } catch (e: Exception) { 10 }
                val ownerComm = try { rs.getDouble("rental_owner_commission_percent").let { if (it <= 0.0) 7.5 else it } } catch (e: Exception) { 7.5 }
                val guestFee = try { rs.getDouble("rental_customer_service_fee_percent").let { if (it <= 0.0) 7.5 else it } } catch (e: Exception) { 7.5 }
                val rentalComm = try { rs.getDouble("rental_commission_percent").let { if (it <= 0.0) (ownerComm + guestFee) else it } } catch (e: Exception) { ownerComm + guestFee }
                val ver = try { rs.getInt("version").let { if (it <= 0) 1 else it } } catch (e: Exception) { 1 }
                val updated = try { rs.getString("updated_at") } catch (e: Exception) { null }

                val config = PricingConfig(
                    baseFare = rs.getDouble("base_fare"), perKmRate = rs.getDouble("per_km_rate"), perMinuteRate = rs.getDouble("per_minute_rate"),
                    minFare = rs.getDouble("min_fare"), milestoneInterval = rs.getInt("milestone_interval"), milestoneDiscountPercent = rs.getInt("milestone_discount_percent"),
                    everydayDiscountEnabled = everydayEnabled,
                    everydayDiscountPercent = everydayPercent,
                    peakMultiplier = rs.getDouble("peak_multiplier"), driverCommissionPercent = rs.getDouble("driver_commission_percent"),
                    dailyServiceFee = rs.getDouble("daily_service_fee"), rentalDailyRate = rs.getDouble("rental_daily_rate"), 
                    rentalCommissionPercent = rentalComm,
                    rentalOwnerCommissionPercent = ownerComm,
                    rentalCustomerServiceFeePercent = guestFee,
                    version = ver,
                    updatedAt = updated
                )
                RedisManager.set("config:pricing", com.google.gson.Gson().toJson(config), 3600)
                return config
            }
        }
        return PricingConfig(0.0, 0.0, 0.0, 0.0, 10, 10, true, 10, 1.0, 20.0, 15.0, 50.0, -50.0, 400.0, 15.0, 7.5, 7.5, 1, null)
    }

    fun updatePricingConfig(
        baseFare: Double?, perKmRate: Double?, perMinuteRate: Double?, minFare: Double?, 
        milestoneInterval: Int?, milestoneDiscount: Int?, driverCommission: Double?, 
        peakMultiplier: Double?, dailyServiceFee: Double?,
        rentalOwnerComm: Double? = null, rentalGuestFee: Double? = null,
        everydayDiscountEnabled: Boolean? = null,
        everydayDiscountPercent: Int? = null,
        rentalCommission: Double? = null
    ): PricingConfig {
        fun validateRate(valDouble: Double?, name: String): Double? {
            if (valDouble == null) return null
            if (valDouble.isNaN() || valDouble.isInfinite() || valDouble < 0.0) {
                throw IllegalArgumentException("Invalid $name: value cannot be negative, NaN, or infinite")
            }
            return valDouble
        }

        fun validateCommission(comm: Double?, name: String): Double? {
            if (comm == null) return null
            if (comm.isNaN() || comm.isInfinite() || comm < 0.0 || comm > 100.0) {
                throw IllegalArgumentException("Invalid $name: must be between 0.0 and 100.0")
            }
            return comm
        }

        val cleanBaseFare = validateRate(baseFare, "baseFare")
        val cleanPerKm = validateRate(perKmRate, "perKmRate")
        val cleanPerMin = validateRate(perMinuteRate, "perMinuteRate")
        val cleanMinFare = validateRate(minFare, "minFare")
        val cleanDailyFee = validateRate(dailyServiceFee, "dailyServiceFee")
        val cleanDriverComm = validateCommission(driverCommission, "driverCommission")
        val cleanRentalOwnerComm = validateCommission(rentalOwnerComm, "rentalOwnerCommission")
        val cleanRentalGuestFee = validateCommission(rentalGuestFee, "rentalCustomerFee")
        val cleanPeak = if (peakMultiplier != null) {
            if (peakMultiplier.isNaN() || peakMultiplier.isInfinite() || peakMultiplier < 1.0) {
                throw IllegalArgumentException("Invalid peakMultiplier: must be >= 1.0")
            }
            peakMultiplier
        } else null

        DatabaseInitializer.getDataSource().connection.use { conn ->
            val initialAutoCommit = conn.autoCommit
            try {
                conn.autoCommit = false
                val calcRentalComm = if (rentalCommission != null) rentalCommission else {
                    if (cleanRentalOwnerComm != null || cleanRentalGuestFee != null) {
                        var dbOwnerComm = 10.0
                        var dbGuestFee = 5.0
                        conn.prepareStatement("SELECT rental_owner_commission_percent, rental_customer_service_fee_percent FROM pricing_config LIMIT 1").use { cStmt ->
                            cStmt.executeQuery().use { cRs ->
                                if (cRs.next()) {
                                    dbOwnerComm = cRs.getDouble("rental_owner_commission_percent")
                                    dbGuestFee = cRs.getDouble("rental_customer_service_fee_percent")
                                }
                            }
                        }
                        val oComm = cleanRentalOwnerComm ?: dbOwnerComm
                        val gFee = cleanRentalGuestFee ?: dbGuestFee
                        oComm + gFee
                    } else null
                }
                val sql = "UPDATE pricing_config SET base_fare=COALESCE(?, base_fare), per_km_rate=COALESCE(?, per_km_rate), per_minute_rate=COALESCE(?, per_minute_rate), min_fare=COALESCE(?, min_fare), milestone_interval=COALESCE(?, milestone_interval), milestone_discount_percent=COALESCE(?, milestone_discount_percent), driver_commission_percent=COALESCE(?, driver_commission_percent), peak_multiplier=COALESCE(?, peak_multiplier), daily_service_fee=COALESCE(?, daily_service_fee), rental_owner_commission_percent=COALESCE(?, rental_owner_commission_percent), rental_customer_service_fee_percent=COALESCE(?, rental_customer_service_fee_percent), everyday_discount_enabled=COALESCE(?, everyday_discount_enabled), everyday_discount_percent=COALESCE(?, everyday_discount_percent), rental_commission_percent=COALESCE(?, rental_commission_percent), version = COALESCE(version, 0) + 1, updated_at = CURRENT_TIMESTAMP"
                val stmt = conn.prepareStatement(sql)
                stmt.setObject(1, cleanBaseFare); stmt.setObject(2, cleanPerKm); stmt.setObject(3, cleanPerMin); stmt.setObject(4, cleanMinFare)
                stmt.setObject(5, milestoneInterval); stmt.setObject(6, milestoneDiscount); stmt.setObject(7, cleanDriverComm); stmt.setObject(8, cleanPeak); stmt.setObject(9, cleanDailyFee)
                stmt.setObject(10, cleanRentalOwnerComm); stmt.setObject(11, cleanRentalGuestFee)
                stmt.setObject(12, everydayDiscountEnabled); stmt.setObject(13, everydayDiscountPercent)
                stmt.setObject(14, calcRentalComm)
                val rows = stmt.executeUpdate()
                stmt.close()

                if (rows != 1) {
                    conn.rollback()
                    conn.autoCommit = initialAutoCommit
                    throw IllegalStateException("Failed to update pricing_config: affected $rows rows (expected 1)")
                }

                conn.commit()
                conn.autoCommit = initialAutoCommit
            } catch (e: Exception) {
                try { conn.rollback() } catch (_: Exception) {}
                try { conn.autoCommit = initialAutoCommit } catch (_: Exception) {}
                throw e
            }
        }
        RedisManager.delete("config:pricing")
        return getPricingConfig()
    }

    fun getCustomerMilestoneProgress(customerId: Int): com.example.famekodriver.core.domain.model.MilestoneProgressResponse {
        val config = getPricingConfig()
        val interval = if (config.milestoneInterval <= 0) 10 else config.milestoneInterval
        val milestoneDiscount = if (config.milestoneDiscountPercent <= 0) 10 else config.milestoneDiscountPercent

        var completedRides = 0
        var unlockedRewards = 0
        var redeemedRewards = 0

        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rsM = conn.prepareStatement("SELECT completed_rides, unlocked_rewards, redeemed_rewards FROM customer_milestones WHERE customer_id = ?").apply {
                setInt(1, customerId)
            }.executeQuery()

            if (rsM.next()) {
                completedRides = rsM.getInt("completed_rides")
                unlockedRewards = rsM.getInt("unlocked_rewards")
                redeemedRewards = rsM.getInt("redeemed_rewards")
            } else {
                val rsCount = conn.prepareStatement("""
                    SELECT COUNT(*) FROM deliveries d 
                    JOIN orders o ON d.order_id = o.id 
                    WHERE o.customer_id = ? AND (d.status = 'COMPLETED' OR d.status = 'DELIVERED') AND (d.service_type IS NULL OR d.service_type = 'RIDE_HAILING')
                """.trimIndent()).apply {
                    setInt(1, customerId)
                }.executeQuery()

                if (rsCount.next()) {
                    completedRides = rsCount.getInt(1)
                }
                unlockedRewards = completedRides / interval
                redeemedRewards = 0

                conn.prepareStatement("""
                    INSERT INTO customer_milestones (customer_id, completed_rides, unlocked_rewards, redeemed_rewards)
                    VALUES (?, ?, ?, ?)
                    ON CONFLICT (customer_id) DO UPDATE SET
                        completed_rides = EXCLUDED.completed_rides,
                        unlocked_rewards = EXCLUDED.unlocked_rewards
                """.trimIndent()).apply {
                    setInt(1, customerId)
                    setInt(2, completedRides)
                    setInt(3, unlockedRewards)
                    setInt(4, redeemedRewards)
                    executeUpdate()
                }
            }
        }

        val availableRewards = (unlockedRewards - redeemedRewards).coerceAtLeast(0)
        val remainder = completedRides % interval
        val ridesRemaining = if (availableRewards > 0) 0 else (interval - remainder)

        return com.example.famekodriver.core.domain.model.MilestoneProgressResponse(
            customerId = customerId,
            completedRides = completedRides,
            milestoneInterval = interval,
            milestoneDiscountPercent = milestoneDiscount,
            availableRewards = availableRewards,
            ridesRemaining = ridesRemaining,
            isRewardAvailable = availableRewards > 0,
            everydayDiscountEnabled = config.everydayDiscountEnabled,
            everydayDiscountPercent = config.everydayDiscountPercent
        )
    }

    fun recordCompletedRideAndMilestone(customerId: Int, orderId: Int) {
        val config = getPricingConfig()
        val interval = if (config.milestoneInterval <= 0) 10 else config.milestoneInterval

        DatabaseInitializer.getDataSource().connection.use { conn ->
            conn.autoCommit = false
            try {
                val rsOrder = conn.prepareStatement("SELECT discount_type FROM orders WHERE id = ?").apply {
                    setInt(1, orderId)
                }.executeQuery()

                var isMilestoneOrder = false
                if (rsOrder.next()) {
                    isMilestoneOrder = rsOrder.getString("discount_type")?.equals("MILESTONE", ignoreCase = true) == true
                }

                var completedRides = 0
                var unlockedRewards = 0
                var redeemedRewards = 0

                val rsM = conn.prepareStatement("SELECT completed_rides, unlocked_rewards, redeemed_rewards FROM customer_milestones WHERE customer_id = ?").apply {
                    setInt(1, customerId)
                }.executeQuery()

                if (rsM.next()) {
                    completedRides = rsM.getInt("completed_rides")
                    unlockedRewards = rsM.getInt("unlocked_rewards")
                    redeemedRewards = rsM.getInt("redeemed_rewards")
                } else {
                    val rsCount = conn.prepareStatement("SELECT COUNT(*) FROM deliveries d JOIN orders o ON d.order_id = o.id WHERE o.customer_id = ? AND (d.status = 'COMPLETED' OR d.status = 'DELIVERED') AND (d.service_type IS NULL OR d.service_type = 'RIDE_HAILING')").apply {
                        setInt(1, customerId)
                    }.executeQuery()
                    if (rsCount.next()) completedRides = rsCount.getInt(1)
                    unlockedRewards = completedRides / interval
                }

                completedRides += 1
                val newUnlocked = completedRides / interval
                if (newUnlocked > unlockedRewards) {
                    unlockedRewards = newUnlocked
                }
                if (isMilestoneOrder) {
                    redeemedRewards += 1
                }

                val upsertSql = """
                    INSERT INTO customer_milestones (customer_id, completed_rides, unlocked_rewards, redeemed_rewards, updated_at)
                    VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP)
                    ON CONFLICT (customer_id) DO UPDATE SET
                        completed_rides = EXCLUDED.completed_rides,
                        unlocked_rewards = EXCLUDED.unlocked_rewards,
                        redeemed_rewards = EXCLUDED.redeemed_rewards,
                        updated_at = CURRENT_TIMESTAMP
                """.trimIndent()
                conn.prepareStatement(upsertSql).apply {
                    setInt(1, customerId)
                    setInt(2, completedRides)
                    setInt(3, unlockedRewards)
                    setInt(4, redeemedRewards)
                    executeUpdate()
                }

                if (isMilestoneOrder) {
                    val rewardCode = "MS-${customerId}-${orderId}-${System.currentTimeMillis()}"
                    conn.prepareStatement("""
                        INSERT INTO milestone_rewards (reward_code, customer_id, milestone_number, discount_percent, status, order_id, redeemed_at)
                        VALUES (?, ?, ?, ?, 'REDEEMED', ?, CURRENT_TIMESTAMP)
                        ON CONFLICT DO NOTHING
                    """.trimIndent()).apply {
                        setString(1, rewardCode)
                        setInt(2, customerId)
                        setInt(3, completedRides)
                        setInt(4, config.milestoneDiscountPercent)
                        setInt(5, orderId)
                        executeUpdate()
                    }
                }

                conn.commit()
            } catch (e: Exception) {
                conn.rollback()
                println("Error in recordCompletedRideAndMilestone: ${e.message}")
            } finally {
                conn.autoCommit = true
            }
        }
    }

    fun updateRentalRate(type: String, rate: Double): Boolean {
        if (rate.isNaN() || rate.isInfinite() || rate < 0.0) {
            throw IllegalArgumentException("Invalid daily rate: value cannot be negative, NaN, or infinite")
        }
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val initialAutoCommit = conn.autoCommit
            try {
                conn.autoCommit = false
                val stmt = conn.prepareStatement("UPDATE rental_rates SET daily_rate = ?, updated_at = CURRENT_TIMESTAMP WHERE vehicle_type = ?")
                stmt.setDouble(1, rate)
                stmt.setString(2, type)
                val rows = stmt.executeUpdate()
                stmt.close()

                if (rows == 0) {
                    conn.rollback()
                    conn.autoCommit = initialAutoCommit
                    return false
                }

                val configStmt = conn.createStatement()
                configStmt.executeUpdate("UPDATE pricing_config SET version = COALESCE(version, 0) + 1, updated_at = CURRENT_TIMESTAMP")
                configStmt.close()

                conn.commit()
                conn.autoCommit = initialAutoCommit
                return true
            } catch (e: Exception) {
                try { conn.rollback() } catch (_: Exception) {}
                try { conn.autoCommit = initialAutoCommit } catch (_: Exception) {}
                throw e
            }
        }
    }

    fun updateRentalRatesBulk(
        rentalOwnerComm: Double?, 
        rentalGuestFee: Double?, 
        ratesMap: Map<String, Double>
    ): PricingConfig {
        fun validateCommission(comm: Double?, name: String): Double? {
            if (comm == null) return null
            if (comm.isNaN() || comm.isInfinite() || comm < 0.0 || comm > 100.0) {
                throw IllegalArgumentException("Invalid $name: must be between 0.0 and 100.0")
            }
            return comm
        }

        fun validateRate(rate: Double, type: String): Double {
            if (rate.isNaN() || rate.isInfinite() || rate < 0.0) {
                throw IllegalArgumentException("Invalid daily rate for vehicle type '$type': value cannot be negative, NaN, or infinite")
            }
            return rate
        }

        val cleanOwnerComm = validateCommission(rentalOwnerComm, "rentalOwnerCommission")
        val cleanGuestFee = validateCommission(rentalGuestFee, "rentalCustomerFee")

        val validatedRates = ratesMap.mapValues { (type, rate) ->
            validateRate(rate, type)
        }

        if (cleanOwnerComm == null && cleanGuestFee == null && validatedRates.isEmpty()) {
            throw IllegalArgumentException("No rental pricing parameters provided for update")
        }

        DatabaseInitializer.getDataSource().connection.use { conn ->
            val initialAutoCommit = conn.autoCommit
            try {
                conn.autoCommit = false

                var configUpdated = false
                val calcRentalComm = if (cleanOwnerComm != null || cleanGuestFee != null) {
                    var dbOwnerComm = 10.0
                    var dbGuestFee = 5.0
                    conn.prepareStatement("SELECT rental_owner_commission_percent, rental_customer_service_fee_percent FROM pricing_config LIMIT 1").use { cStmt ->
                        cStmt.executeQuery().use { cRs ->
                            if (cRs.next()) {
                                dbOwnerComm = cRs.getDouble("rental_owner_commission_percent")
                                dbGuestFee = cRs.getDouble("rental_customer_service_fee_percent")
                            }
                        }
                    }
                    val oComm = cleanOwnerComm ?: dbOwnerComm
                    val gFee = cleanGuestFee ?: dbGuestFee
                    oComm + gFee
                } else null

                if (cleanOwnerComm != null || cleanGuestFee != null) {
                    val sqlConfig = "UPDATE pricing_config SET rental_owner_commission_percent=COALESCE(?, rental_owner_commission_percent), rental_customer_service_fee_percent=COALESCE(?, rental_customer_service_fee_percent), rental_commission_percent=COALESCE(?, rental_commission_percent), version = COALESCE(version, 0) + 1, updated_at = CURRENT_TIMESTAMP"
                    val stmtConfig = conn.prepareStatement(sqlConfig)
                    stmtConfig.setObject(1, cleanOwnerComm)
                    stmtConfig.setObject(2, cleanGuestFee)
                    stmtConfig.setObject(3, calcRentalComm)
                    val rowsConfig = stmtConfig.executeUpdate()
                    stmtConfig.close()

                    if (rowsConfig != 1) {
                        conn.rollback()
                        conn.autoCommit = initialAutoCommit
                        throw IllegalStateException("Failed to update pricing_config: 0 rows affected")
                    }
                    configUpdated = true
                }

                if (validatedRates.isNotEmpty()) {
                    val stmtRate = conn.prepareStatement("UPDATE rental_rates SET daily_rate = ?, updated_at = CURRENT_TIMESTAMP WHERE vehicle_type = ?")
                    for ((type, rate) in validatedRates) {
                        stmtRate.setDouble(1, rate)
                        stmtRate.setString(2, type)
                        val rowsRate = stmtRate.executeUpdate()
                        if (rowsRate != 1) {
                            stmtRate.close()
                            conn.rollback()
                            conn.autoCommit = initialAutoCommit
                            throw NoSuchElementException("Rental vehicle type '$type' not found")
                        }
                    }
                    stmtRate.close()

                    if (!configUpdated) {
                        val configStmt = conn.createStatement()
                        val configRows = configStmt.executeUpdate("UPDATE pricing_config SET version = COALESCE(version, 0) + 1, updated_at = CURRENT_TIMESTAMP")
                        configStmt.close()

                        if (configRows != 1) {
                            conn.rollback()
                            conn.autoCommit = initialAutoCommit
                            throw IllegalStateException("Failed to update pricing_config version: affected $configRows rows (expected 1)")
                        }
                    }
                }

                conn.commit()
                conn.autoCommit = initialAutoCommit
            } catch (e: Exception) {
                try { conn.rollback() } catch (_: Exception) {}
                try { conn.autoCommit = initialAutoCommit } catch (_: Exception) {}
                throw e
            }
        }

        RedisManager.delete("config:pricing")
        return getPricingConfig()
    }

    fun getRideCategories(): List<RideCategory> {
        val list = mutableListOf<RideCategory>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.createStatement().executeQuery("SELECT * FROM ride_categories WHERE is_active = true ORDER BY display_order ASC")
            while (rs.next()) {
                list.add(RideCategory(
                    id = rs.getInt("id"),
                    serviceId = rs.getString("service_id"),
                    name = rs.getString("name"),
                    description = rs.getString("description"),
                    icon = rs.getString("icon"),
                    serviceType = rs.getString("service_type"),
                    baseFare = rs.getDouble("base_fare"),
                    perKmRate = rs.getDouble("per_km_rate"),
                    perMinuteRate = rs.getDouble("per_minute_rate"),
                    minFare = rs.getDouble("min_fare"),
                    driverCommissionPercent = rs.getDouble("driver_commission_percent"),
                    isActive = rs.getBoolean("is_active"),
                    displayOrder = rs.getInt("display_order")
                ))
            }
        }
        return list
    }

    fun updateRideCategoryPricing(
        serviceId: String, 
        baseFare: Double, 
        perKmRate: Double, 
        perMinuteRate: Double, 
        minFare: Double, 
        commission: Double
    ): PricingConfig {
        fun validateRate(valDouble: Double, name: String): Double {
            if (valDouble.isNaN() || valDouble.isInfinite() || valDouble < 0.0) {
                throw IllegalArgumentException("Invalid $name: value cannot be negative, NaN, or infinite")
            }
            return valDouble
        }

        val cleanBaseFare = validateRate(baseFare, "baseFare")
        val cleanPerKm = validateRate(perKmRate, "perKmRate")
        val cleanPerMin = validateRate(perMinuteRate, "perMinuteRate")
        val cleanMinFare = validateRate(minFare, "minFare")
        val cleanCommission = if (commission.isNaN() || commission.isInfinite() || commission < 0.0 || commission > 100.0) {
            throw IllegalArgumentException("Invalid driverCommission: must be between 0.0 and 100.0")
        } else commission

        DatabaseInitializer.getDataSource().connection.use { conn ->
            val initialAutoCommit = conn.autoCommit
            try {
                conn.autoCommit = false
                val sql = """
                    UPDATE ride_categories SET 
                    base_fare = ?, per_km_rate = ?, per_minute_rate = ?, 
                    min_fare = ?, driver_commission_percent = ?, updated_at = CURRENT_TIMESTAMP 
                    WHERE service_id = ?
                """.trimIndent()
                val stmt = conn.prepareStatement(sql)
                stmt.setDouble(1, cleanBaseFare)
                stmt.setDouble(2, cleanPerKm)
                stmt.setDouble(3, cleanPerMin)
                stmt.setDouble(4, cleanMinFare)
                stmt.setDouble(5, cleanCommission)
                stmt.setString(6, serviceId)
                val rows = stmt.executeUpdate()
                stmt.close()

                if (rows == 1) {
                    val configStmt = conn.createStatement()
                    val configRows = configStmt.executeUpdate("UPDATE pricing_config SET version = COALESCE(version, 0) + 1, updated_at = CURRENT_TIMESTAMP")
                    configStmt.close()

                    if (configRows != 1) {
                        conn.rollback()
                        conn.autoCommit = initialAutoCommit
                        throw IllegalStateException("Failed to update pricing_config version: affected $configRows rows (expected 1)")
                    }
                } else {
                    conn.rollback()
                    conn.autoCommit = initialAutoCommit
                    throw NoSuchElementException("Ride category with service_id '$serviceId' not found")
                }

                conn.commit()
                conn.autoCommit = initialAutoCommit
            } catch (e: Exception) {
                try { conn.rollback() } catch (_: Exception) {}
                try { conn.autoCommit = initialAutoCommit } catch (_: Exception) {}
                throw e
            }
        }
        RedisManager.delete("config:pricing")
        return getPricingConfig()
    }

    private val APPROVED_EXPLORER_TABLES = setOf(
        "drivers", "customers", "orders", "deliveries", "rentals", "rental_vehicles",
        "rental_rates", "pricing_config", "payments", "wallet_topups", "driver_wallets",
        "fleet_owners", "notifications", "admin_notifications", "active_cross_region_drivers",
        "popular_destinations", "ghana_map_features", "map_feature_audit_logs",
        "customer_milestones", "milestone_rewards"
    )

    private fun evictConnectionSafely(conn: java.sql.Connection, primaryException: Throwable? = null) {
        val ds = DatabaseInitializer.getDataSource()
        if (ds is com.zaxxer.hikari.HikariDataSource) {
            try {
                ds.evictConnection(conn)
            } catch (e: Exception) {
                println("ERROR: Failed to evict connection from HikariDataSource: ${e.message}")
                if (primaryException != null) {
                    try { primaryException.addSuppressed(e) } catch (_: Exception) {}
                } else {
                    throw IllegalStateException("Failed to evict connection from HikariDataSource", e)
                }
            }
        } else {
            val err = IllegalStateException("Cannot evict connection: DataSource is not a HikariDataSource instance")
            if (primaryException != null) {
                try { primaryException.addSuppressed(err) } catch (_: Exception) {}
            } else {
                throw err
            }
        }
    }

    fun isSensitiveColumn(columnName: String): Boolean {
        val lower = columnName.lowercase()

        // Exact sensitive document references
        if (lower in setOf(
            "id_front_image", "id_back_image", "insurance_cert", "roadworthy_cert", 
            "roadworthy_certificate", "business_certificate", "profile_picture", 
            "profile_image", "document_path", "private_document_path", "document_url", 
            "customer_licence_ref", "license_image", "licence_image", "driver_license_url", 
            "customer_id_document"
        )) {
            return true
        }

        // Precise credential & secret keywords
        if (lower.contains("password") ||
            lower.contains("secret") ||
            lower.contains("hash") ||
            lower.contains("fcm_token") ||
            lower.contains("access_token") ||
            lower.contains("refresh_token") ||
            lower.contains("reset_token") ||
            lower.contains("salt") ||
            lower.contains("private_key") ||
            lower.contains("api_key") ||
            lower.contains("encryption_key") ||
            lower.contains("otp_code") ||
            lower.contains("verification_pin") ||
            lower.contains("verification_code") ||
            lower.contains("reset_code")
        ) {
            return true
        }

        return false
    }

    fun getAllTables(): List<String> {
        val tables = mutableListOf<String>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.createStatement().executeQuery(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE' ORDER BY table_name"
            )
            while (rs.next()) {
                val tName = rs.getString(1)
                if (tName.lowercase() in APPROVED_EXPLORER_TABLES) {
                    tables.add(tName)
                }
            }
        }
        return tables
    }

    fun getTableData(tableName: String, limit: Int = 100): Pair<List<String>, List<List<Any?>>> {
        val validTables = getAllTables()
        val sanitized = tableName.trim().lowercase()
        val matchedTable = validTables.find { it.lowercase() == sanitized }
        if (matchedTable == null) return Pair(emptyList(), emptyList())

        val columns = mutableListOf<String>()
        val rows = mutableListOf<List<Any?>>()
        val boundedLimit = limit.coerceIn(1, 200)

        val conn = DatabaseInitializer.getDataSource().connection
        var needsEviction = false
        var initialAutoCommit = true
        var initialReadOnly = false
        var primaryException: Throwable? = null

        try {
            initialAutoCommit = conn.autoCommit
            initialReadOnly = conn.isReadOnly
        } catch (e: Exception) {
            needsEviction = true
            primaryException = e
        }

        try {
            if (needsEviction) {
                throw IllegalStateException("Failed to capture initial connection state", primaryException)
            }

            conn.autoCommit = false
            conn.createStatement().use { s -> s.execute("SET TRANSACTION READ ONLY") }

            val sql = "SELECT * FROM \"$matchedTable\" LIMIT ?"
            conn.prepareStatement(sql).use { stmt ->
                stmt.setInt(1, boundedLimit)
                stmt.executeQuery().use { rs ->
                    val meta = rs.metaData
                    for (i in 1..meta.columnCount) {
                        columns.add(meta.getColumnName(i))
                    }
                    while (rs.next()) {
                        val row = mutableListOf<Any?>()
                        for (i in 1..meta.columnCount) {
                            val colName = meta.getColumnName(i)
                            val valObj = rs.getObject(i)
                            if (isSensitiveColumn(colName)) {
                                row.add("[PROTECTED_SECRET]")
                            } else {
                                row.add(valObj)
                            }
                        }
                        rows.add(row)
                    }
                }
            }

            conn.commit()
        } catch (e: Exception) {
            needsEviction = true
            if (primaryException == null) {
                primaryException = e
            } else if (primaryException !== e) {
                try { primaryException.addSuppressed(e) } catch (_: Exception) {}
            }
            try {
                conn.rollback()
            } catch (rbErr: Exception) {
                if (primaryException != null && primaryException !== rbErr) {
                    try { primaryException.addSuppressed(rbErr) } catch (_: Exception) {}
                }
            }
            throw primaryException ?: e
        } finally {
            if (needsEviction) {
                evictConnectionSafely(conn, primaryException)
                if (primaryException != null) {
                    throw primaryException!!
                }
            } else {
                var restorationFailed = false
                try {
                    conn.autoCommit = initialAutoCommit
                    conn.isReadOnly = initialReadOnly
                } catch (e: Exception) {
                    restorationFailed = true
                    if (primaryException != null) {
                        try { primaryException.addSuppressed(e) } catch (_: Exception) {}
                    } else {
                        primaryException = e
                    }
                }

                if (restorationFailed) {
                    evictConnectionSafely(conn, primaryException)
                    if (primaryException != null) {
                        throw primaryException!!
                    }
                } else {
                    try {
                        conn.close()
                    } catch (cErr: Exception) {
                        evictConnectionSafely(conn, primaryException ?: cErr)
                        if (primaryException != null) {
                            if (primaryException !== cErr) {
                                try { primaryException.addSuppressed(cErr) } catch (_: Exception) {}
                            }
                            throw primaryException!!
                        } else {
                            throw cErr
                        }
                    }
                }
            }
        }
        return Pair(columns, rows)
    }

    fun getTableDataAsMaps(tableName: String, limit: Int = 200): List<Map<String, Any?>> {
        val list = mutableListOf<Map<String, Any?>>()
        val validTables = getAllTables()
        val sanitized = tableName.trim().lowercase()
        val matchedTable = validTables.find { it.lowercase() == sanitized } ?: return emptyList()
        val boundedLimit = limit.coerceIn(1, 200)

        val conn = DatabaseInitializer.getDataSource().connection
        var needsEviction = false
        var initialAutoCommit = true
        var initialReadOnly = false
        var primaryException: Throwable? = null

        try {
            initialAutoCommit = conn.autoCommit
            initialReadOnly = conn.isReadOnly
        } catch (e: Exception) {
            needsEviction = true
            primaryException = e
        }

        try {
            if (needsEviction) {
                throw IllegalStateException("Failed to capture initial connection state", primaryException)
            }

            conn.autoCommit = false
            conn.createStatement().use { s -> s.execute("SET TRANSACTION READ ONLY") }

            val sql = "SELECT * FROM \"$matchedTable\" ORDER BY 1 DESC LIMIT ?"
            conn.prepareStatement(sql).use { stmt ->
                stmt.setInt(1, boundedLimit)
                stmt.executeQuery().use { rs ->
                    val meta = rs.metaData
                    while (rs.next()) {
                        val map = mutableMapOf<String, Any?>()
                        for (i in 1..meta.columnCount) {
                            val colName = meta.getColumnName(i)
                            val valObj = rs.getObject(i)
                            if (isSensitiveColumn(colName)) {
                                map[colName] = "[PROTECTED_SECRET]"
                            } else {
                                map[colName] = valObj
                            }
                        }
                        list.add(map)
                    }
                }
            }

            conn.commit()
        } catch (e: Exception) {
            needsEviction = true
            if (primaryException == null) {
                primaryException = e
            } else if (primaryException !== e) {
                try { primaryException.addSuppressed(e) } catch (_: Exception) {}
            }
            try {
                conn.rollback()
            } catch (rbErr: Exception) {
                if (primaryException != null && primaryException !== rbErr) {
                    try { primaryException.addSuppressed(rbErr) } catch (_: Exception) {}
                }
            }
            throw primaryException ?: e
        } finally {
            if (needsEviction) {
                evictConnectionSafely(conn, primaryException)
                if (primaryException != null) {
                    throw primaryException!!
                }
            } else {
                var restorationFailed = false
                try {
                    conn.autoCommit = initialAutoCommit
                    conn.isReadOnly = initialReadOnly
                } catch (e: Exception) {
                    restorationFailed = true
                    if (primaryException != null) {
                        try { primaryException.addSuppressed(e) } catch (_: Exception) {}
                    } else {
                        primaryException = e
                    }
                }

                if (restorationFailed) {
                    evictConnectionSafely(conn, primaryException)
                    if (primaryException != null) {
                        throw primaryException!!
                    }
                } else {
                    try {
                        conn.close()
                    } catch (cErr: Exception) {
                        evictConnectionSafely(conn, primaryException ?: cErr)
                        if (primaryException != null) {
                            if (primaryException !== cErr) {
                                try { primaryException.addSuppressed(cErr) } catch (_: Exception) {}
                            }
                            throw primaryException!!
                        } else {
                            throw cErr
                        }
                    }
                }
            }
        }
        return list
    }

    fun getDriverStats(id: Int): DriverStats? {
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val driverSql = "SELECT is_online, COALESCE(rating, 5.0) as rating, COALESCE(rating_count, 0) as rating_count FROM drivers WHERE id = ?"
                val driverStmt = conn.prepareStatement(driverSql)
                driverStmt.setInt(1, id)
                val driverRs = driverStmt.executeQuery()
                var isOnline = false
                var rating = 5.0
                var ratingCount = 0
                if (driverRs.next()) {
                    isOnline = driverRs.getBoolean("is_online")
                    rating = driverRs.getDouble("rating")
                    ratingCount = driverRs.getInt("rating_count")
                }

                // 1. Permanent Lifetime Stats from Postgres (Deliveries + Rentals)
                val lifetimeSql = "SELECT COUNT(*), COALESCE(SUM(estimated_earnings), 0.0) FROM deliveries WHERE driver_id = ? AND status = 'DELIVERED'"
                val lifetimeStmt = conn.prepareStatement(lifetimeSql)
                lifetimeStmt.setInt(1, id)
                val lifetimeRs = lifetimeStmt.executeQuery()
                var totalDeliveries = 0
                var totalEarnings = 0.0
                if (lifetimeRs.next()) {
                    totalDeliveries = lifetimeRs.getInt(1)
                    totalEarnings = lifetimeRs.getDouble(2)
                }

                val rentalLifetimeSql = "SELECT COUNT(*), COALESCE(SUM(COALESCE(owner_earnings, total_price)), 0.0) FROM rentals WHERE driver_id = ? AND status IN ('COMPLETED', 'DELIVERED', 'FINISHED')"
                val rentalLifetimeStmt = conn.prepareStatement(rentalLifetimeSql)
                rentalLifetimeStmt.setInt(1, id)
                val rentalLifetimeRs = rentalLifetimeStmt.executeQuery()
                if (rentalLifetimeRs.next()) {
                    totalDeliveries += rentalLifetimeRs.getInt(1)
                    totalEarnings += rentalLifetimeRs.getDouble(2)
                }

                // 2. Today's Earnings and Completed Trips strictly fetched from Redis (temporary 24h daily)
                val redisToday = RedisManager.getDriverEarningsToday(id.toString())
                val earningsToday = redisToday?.first ?: 0.0
                val completedToday = redisToday?.second ?: 0

                // 3. Completion Rate calculation
                val totalAcceptedSql = "SELECT COUNT(*) FROM deliveries WHERE driver_id = ?"
                val totalAcceptedStmt = conn.prepareStatement(totalAcceptedSql)
                totalAcceptedStmt.setInt(1, id)
                val totalAcceptedRs = totalAcceptedStmt.executeQuery()
                var totalAccepted = 0
                if (totalAcceptedRs.next()) {
                    totalAccepted = totalAcceptedRs.getInt(1)
                }
                val finalTotalEarnings = kotlin.math.max(totalEarnings, earningsToday)
                val finalTotalDeliveries = kotlin.math.max(totalDeliveries, completedToday)
                val completionRate = if (totalAccepted > 0) ((finalTotalDeliveries * 100) / totalAccepted).coerceIn(0, 100) else 100

                return DriverStats(
                    isOnline = isOnline,
                    activeDeliveries = 0,
                    completedToday = completedToday,
                    earningsToday = earningsToday,
                    rating = if (rating > 0.0) rating else 5.0,
                    ratingCount = ratingCount,
                    totalDeliveries = finalTotalDeliveries,
                    completionRate = completionRate,
                    totalEarnings = finalTotalEarnings
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return DriverStats(rating = 5.0)
    }

    fun isDailyFeePaid(driverId: Int): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT 1 FROM drivers WHERE id = ? AND (daily_fee_paid_at >= CURRENT_DATE OR daily_fee_expires_at > CURRENT_TIMESTAMP)").apply { setInt(1, driverId) }.executeQuery()
            return rs.next()
        }
    }

    fun updateDriverOnlineStatus(id: String, online: Boolean): String? {
        if (online) {
            val paid = isDailyFeePaid(id.toInt())
            if (!paid) {
                return "Daily service fee not paid. Please pay from your wallet to go online."
            }
        } else {
            RedisManager.removeDriverLocation(id)
        }
        DatabaseInitializer.getDataSource().connection.use { conn ->
            conn.prepareStatement("INSERT INTO driver_stats (driver_id, is_online) VALUES (?, ?) ON CONFLICT (driver_id) DO UPDATE SET is_online = EXCLUDED.is_online, updated_at = CURRENT_TIMESTAMP").apply { setInt(1, id.toInt()); setBoolean(2, online); executeUpdate() }
            conn.prepareStatement("UPDATE drivers SET is_online = ? WHERE id = ?").apply { setBoolean(1, online); setInt(2, id.toInt()); executeUpdate() }
        }
        return null
    }

    fun getDriverStatus(prefixedId: String, role: String? = null): DriverStatusResponse? {
        val isOwner = prefixedId.startsWith("OWNER:") || role?.uppercase() == "OWNER"
        val isDriver = prefixedId.startsWith("DRIVER:") || role?.uppercase() == "DRIVER"
        val id = prefixedId.removePrefix("DRIVER:").removePrefix("OWNER:").toIntOrNull()

        if (id == null) return null

        DatabaseInitializer.getDataSource().connection.use { conn ->
            if (isOwner) {
                val rsOwner = conn.prepareStatement("SELECT status, profile_picture, id_front_image, id_back_image, business_certificate, emergency_contact_1, emergency_contact_2 FROM fleet_owners WHERE id = ?").apply { setInt(1, id) }.executeQuery()
                if (rsOwner.next()) {
                    val missing = mutableListOf<String>()
                    
                    fun isMissing(col: String): Boolean {
                        val value = rsOwner.getString(col) ?: return true
                        val clean = value.trim()
                        if (clean.isEmpty() || clean.lowercase() == "null" || clean.lowercase() == "undefined") return true
                        if (clean.contains("placeholder", ignoreCase = true) || clean.contains("default", ignoreCase = true)) return true
                        if (clean.length < 5) return true 
                        return false
                    }
                    
                    if (isMissing("profile_picture")) missing.add("profile_pic")
                    if (isMissing("id_front_image")) missing.add("ghana_card")
                    if (isMissing("id_back_image")) missing.add("ghana_card_back")
                    if (isMissing("business_certificate")) missing.add("business_cert")
                    
                    val pic = rsOwner.getString("profile_picture")
                    val cleanPic = if (!pic.isNullOrBlank() && pic != "null" && pic != "undefined" && !pic.contains("placeholder", ignoreCase = true)) pic else null

                    return DriverStatusResponse(
                        success = true,
                        status = rsOwner.getString("status") ?: "PENDING",
                        missingDocs = missing,
                        emergencyContact1 = rsOwner.getString("emergency_contact_1"),
                        emergencyContact2 = rsOwner.getString("emergency_contact_2"),
                        profilePicture = cleanPic
                    )
                }
                return null
            }

            if (isDriver) {
                val rs = conn.prepareStatement("SELECT status, profile_picture, license_image, insurance_cert, roadworthy_cert, id_front_image, emergency_contact_1, emergency_contact_2, daily_fee_paid_at, daily_fee_expires_at, vehicle_category, vehicle_type, vehicle_number, vehicle_model, is_online FROM drivers WHERE id = ?").apply { setInt(1, id) }.executeQuery()
                if (rs.next()) {
                    val missing = mutableListOf<String>()
                    
                    fun isMissing(col: String): Boolean {
                        val value = rs.getString(col) ?: return true
                        val clean = value.trim()
                        if (clean.isEmpty() || clean.lowercase() == "null" || clean.lowercase() == "undefined") return true
                        if (clean.contains("placeholder", ignoreCase = true) || clean.contains("default", ignoreCase = true)) return true
                        if (clean.length < 5) return true 
                        return false
                    }
                    
                    if (isMissing("profile_picture")) missing.add("profile_pic")
                    if (isMissing("license_image")) missing.add("drivers_license")
                    if (isMissing("insurance_cert")) missing.add("insurance_cert")
                    if (isMissing("roadworthy_cert")) missing.add("roadworthy_cert")
                    if (isMissing("id_front_image")) missing.add("ghana_card")
                    
                    val isPaid = isDailyFeePaid(id)
                    val expiryTime = rs.getString("daily_fee_expires_at")
                    val config = getPricingConfig()

                    val pic = rs.getString("profile_picture")
                    val cleanPic = if (!pic.isNullOrBlank() && pic != "null" && pic != "undefined" && !pic.contains("placeholder", ignoreCase = true)) pic else null

                    return DriverStatusResponse(
                        success = true, 
                        status = rs.getString("status") ?: "PENDING", 
                        missingDocs = missing,
                        emergencyContact1 = rs.getString("emergency_contact_1"),
                        emergencyContact2 = rs.getString("emergency_contact_2"),
                        profilePicture = cleanPic,
                        isOnline = rs.getBoolean("is_online"),
                        isDailyFeePaid = isPaid,
                        dailyFeeAmount = config.dailyServiceFee,
                        dailyFeeExpiryTime = expiryTime,
                        vehicleCategory = rs.getString("vehicle_category") ?: "Economy",
                        vehicleType = rs.getString("vehicle_type"),
                        plateNumber = rs.getString("vehicle_number"),
                        vehicleModel = rs.getString("vehicle_model")
                    )
                }
                return null
            }

            // Unprefixed & no role specified fallback:
            val rs = conn.prepareStatement("SELECT status, profile_picture, license_image, insurance_cert, roadworthy_cert, id_front_image, emergency_contact_1, emergency_contact_2, daily_fee_paid_at, daily_fee_expires_at, vehicle_category, vehicle_type, vehicle_number, vehicle_model, is_online FROM drivers WHERE id = ?").apply { setInt(1, id) }.executeQuery()
            if (rs.next()) {
                val missing = mutableListOf<String>()
                fun isMissing(col: String): Boolean {
                    val value = rs.getString(col) ?: return true
                    val clean = value.trim()
                    if (clean.isEmpty() || clean.lowercase() == "null" || clean.lowercase() == "undefined") return true
                    if (clean.contains("placeholder", ignoreCase = true) || clean.contains("default", ignoreCase = true)) return true
                    if (clean.length < 5) return true 
                    return false
                }
                if (isMissing("profile_picture")) missing.add("profile_pic")
                if (isMissing("license_image")) missing.add("drivers_license")
                if (isMissing("insurance_cert")) missing.add("insurance_cert")
                if (isMissing("roadworthy_cert")) missing.add("roadworthy_cert")
                if (isMissing("id_front_image")) missing.add("ghana_card")
                val isPaid = isDailyFeePaid(id)
                val expiryTime = rs.getString("daily_fee_expires_at")
                val config = getPricingConfig()
                val pic = rs.getString("profile_picture")
                val cleanPic = if (!pic.isNullOrBlank() && pic != "null" && pic != "undefined" && !pic.contains("placeholder", ignoreCase = true)) pic else null

                return DriverStatusResponse(
                    success = true, 
                    status = rs.getString("status") ?: "PENDING", 
                    missingDocs = missing,
                    emergencyContact1 = rs.getString("emergency_contact_1"),
                    emergencyContact2 = rs.getString("emergency_contact_2"),
                    profilePicture = cleanPic,
                    isOnline = rs.getBoolean("is_online"),
                    isDailyFeePaid = isPaid,
                    dailyFeeAmount = config.dailyServiceFee,
                    dailyFeeExpiryTime = expiryTime,
                    vehicleCategory = rs.getString("vehicle_category") ?: "Economy",
                    vehicleType = rs.getString("vehicle_type"),
                    plateNumber = rs.getString("vehicle_number"),
                    vehicleModel = rs.getString("vehicle_model")
                )
            }

            val rsOwner = conn.prepareStatement("SELECT status, profile_picture, id_front_image, id_back_image, business_certificate, emergency_contact_1, emergency_contact_2 FROM fleet_owners WHERE id = ?").apply { setInt(1, id) }.executeQuery()
            if (rsOwner.next()) {
                val missing = mutableListOf<String>()
                fun isMissing(col: String): Boolean {
                    val value = rsOwner.getString(col) ?: return true
                    val clean = value.trim()
                    if (clean.isEmpty() || clean.lowercase() == "null" || clean.lowercase() == "undefined") return true
                    if (clean.contains("placeholder", ignoreCase = true) || clean.contains("default", ignoreCase = true)) return true
                    if (clean.length < 5) return true 
                    return false
                }
                if (isMissing("profile_picture")) missing.add("profile_pic")
                if (isMissing("id_front_image")) missing.add("ghana_card")
                if (isMissing("id_back_image")) missing.add("ghana_card_back")
                if (isMissing("business_certificate")) missing.add("business_cert")
                val pic = rsOwner.getString("profile_picture")
                val cleanPic = if (!pic.isNullOrBlank() && pic != "null" && pic != "undefined" && !pic.contains("placeholder", ignoreCase = true)) pic else null

                return DriverStatusResponse(
                    success = true,
                    status = rsOwner.getString("status") ?: "PENDING",
                    missingDocs = missing,
                    emergencyContact1 = rsOwner.getString("emergency_contact_1"),
                    emergencyContact2 = rsOwner.getString("emergency_contact_2"),
                    profilePicture = cleanPic
                )
            }
        }
        return null
    }

    fun getDriverStatus(id: Int): DriverStatusResponse? = getDriverStatus(id.toString(), null)

    fun getAllDrivers(region: String?): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = if (region == null) "SELECT * FROM drivers ORDER BY region ASC, status ASC, id DESC" else "SELECT * FROM drivers WHERE region = ? ORDER BY status ASC, id DESC"
            val stmt = conn.prepareStatement(sql); if (region != null) stmt.setString(1, region)
            val rs = stmt.executeQuery()
            while (rs.next()) {
                list.add(mapOf(
                    "id" to rs.getInt("id"), "name" to rs.getString("full_name"), "email" to rs.getString("email"),
                    "status" to rs.getString("status"), "phone" to rs.getString("phone"), "region" to (rs.getString("region") ?: "Unknown"),
                    "vehicle" to (rs.getString("vehicle_model") ?: rs.getString("vehicle_type") ?: "Car"), "is_online" to rs.getBoolean("is_online")
                ))
            }
        }
        return list
    }

    fun getAllCustomers(regionFilter: String? = null): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = if (regionFilter.isNullOrBlank()) {
                "SELECT * FROM customers ORDER BY id DESC"
            } else {
                "SELECT * FROM customers WHERE region = ? ORDER BY id DESC"
            }
            val stmt = conn.prepareStatement(sql)
            if (!regionFilter.isNullOrBlank()) stmt.setString(1, regionFilter)
            val rs = stmt.executeQuery()
            while (rs.next()) {
                list.add(mapOf(
                    "id" to rs.getInt("id"), 
                    "name" to (rs.getString("name") ?: "Customer"), 
                    "email" to (rs.getString("email") ?: ""), 
                    "phone" to (rs.getString("phone") ?: ""), 
                    "region" to (rs.getString("region") ?: "N/A"),
                    "profile_pic" to (rs.getString("profile_picture") ?: ""),
                    "is_active" to rs.getBoolean("is_active"),
                    "date_joined" to (rs.getString("date_joined") ?: "")
                ))
            }
        }
        return list
    }

    fun getCustomerDetails(id: Int): Map<String, Any>? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT * FROM customers WHERE id = ?").apply { setInt(1, id) }.executeQuery()
            if (rs.next()) {
                return mapOf(
                    "id" to rs.getInt("id"),
                    "name" to (rs.getString("name") ?: "Customer"),
                    "email" to (rs.getString("email") ?: ""),
                    "phone" to (rs.getString("phone") ?: ""),
                    "region" to (rs.getString("region") ?: "N/A"),
                    "profile_pic" to (rs.getString("profile_picture") ?: ""),
                    "is_active" to rs.getBoolean("is_active"),
                    "date_joined" to (rs.getString("date_joined") ?: "")
                )
            }
        }
        return null
    }

    fun updateCustomerStatus(id: Int, isActive: Boolean) {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            conn.prepareStatement("UPDATE customers SET is_active = ? WHERE id = ?").apply {
                setBoolean(1, isActive)
                setInt(2, id)
                executeUpdate()
            }
        }
    }

    fun getPlatformStats(): Map<String, Any> {
        var rev = 0.0
        var debt = 0.0
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rsRides = conn.createStatement().executeQuery("SELECT SUM(total_amount) FROM orders WHERE status = 'DELIVERED'")
            if (rsRides.next()) rev += rsRides.getDouble(1)
            
            val rsRentals = conn.createStatement().executeQuery("SELECT SUM(total_price) FROM rentals WHERE payment_status = 'PAID'")
            if (rsRentals.next()) rev += rsRentals.getDouble(1)

            val rsFees = conn.createStatement().executeQuery("SELECT SUM(amount) FROM payments WHERE payment_type = 'DAILY_FEE'")
            if (rsFees.next()) rev += rsFees.getDouble(1)
            
            val rsDebt = conn.createStatement().executeQuery("SELECT SUM(amount) FROM wallet_topups WHERE status = 'PENDING'")
            if (rsDebt.next()) debt = rsDebt.getDouble(1)
        }
        return mapOf("totalRevenue" to rev.toInt(), "totalDebt" to debt.toInt())
    }

    fun getActiveDeliveries(regionFilter: String? = null): List<Map<String, Any>> {
        return getAllDeliveries(regionFilter).filter {
            val st = (it["status"] as? String) ?: "PENDING"
            !setOf("COMPLETED", "DELIVERED", "CANCELLED", "REJECTED").contains(st.uppercase())
        }
    }

    fun getActiveRides(regionFilter: String? = null): List<Map<String, Any>> {
        return getAllRides(regionFilter).filter {
            val st = (it["status"] as? String) ?: "PENDING"
            !setOf("COMPLETED", "DELIVERED", "CANCELLED", "REJECTED").contains(st.uppercase())
        }
    }

    fun getAllRides(regionFilter: String? = null): List<Map<String, Any>> {
        return getAllOrders(regionFilter).filter { it["service_type"] == "RIDE" }
    }

    fun getAllDeliveries(regionFilter: String? = null): List<Map<String, Any>> {
        return getAllOrders(regionFilter).filter { it["service_type"] == "DELIVERY" }
    }

    fun mapRideOperationalStage(status: String, details: Map<String, Any>? = null): String {
        val st = status.trim().uppercase()
        return when (st) {
            "PENDING", "SCHEDULED" -> "AWAITING_DRIVER"
            "ASSIGNED", "ACCEPTED" -> {
                val isApproaching = (details?.get("is_approaching") as? Boolean) == true
                if (isApproaching) "DRIVER_APPROACHING_PICKUP" else "DRIVER_ASSIGNED"
            }
            "ARRIVED" -> "DRIVER_ARRIVED_AT_PICKUP"
            "IN_PROGRESS" -> "PASSENGER_ONBOARD"
            "IN_TRANSIT", "STARTED", "ONGOING" -> "IN_TRANSIT"
            "COMPLETED", "DELIVERED" -> "COMPLETED"
            "CANCELLED" -> "CANCELLED"
            "REJECTED" -> "REJECTED"
            else -> "UNKNOWN"
        }
    }

    fun mapDeliveryOperationalStage(status: String, details: Map<String, Any>? = null): String {
        val st = status.trim().uppercase()
        return when (st) {
            "PENDING", "SCHEDULED" -> "AWAITING_DRIVER"
            "ASSIGNED", "ACCEPTED" -> {
                val isApproaching = (details?.get("is_approaching") as? Boolean) == true
                if (isApproaching) "DRIVER_APPROACHING_PICKUP" else "DRIVER_ASSIGNED"
            }
            "ARRIVED" -> "DRIVER_ARRIVED_AT_PICKUP"
            "IN_PROGRESS" -> "PACKAGE_COLLECTED"
            "IN_TRANSIT", "STARTED", "ONGOING" -> "IN_TRANSIT"
            "DELIVERED", "COMPLETED" -> "DELIVERED"
            "CANCELLED" -> "CANCELLED"
            "REJECTED" -> "REJECTED"
            else -> "UNKNOWN"
        }
    }

    fun getRideStageLabel(stage: String): String {
        return when (stage) {
            "AWAITING_DRIVER" -> "Awaiting Driver"
            "DRIVER_ASSIGNED" -> "Driver Assigned"
            "DRIVER_APPROACHING_PICKUP" -> "Approaching Pickup"
            "DRIVER_ARRIVED_AT_PICKUP" -> "Arrived at Pickup"
            "PASSENGER_ONBOARD" -> "Passenger Onboard"
            "IN_TRANSIT" -> "In Transit"
            "COMPLETED" -> "Completed"
            "CANCELLED" -> "Cancelled"
            "REJECTED" -> "Rejected"
            else -> "Unknown Stage"
        }
    }

    fun getDeliveryStageLabel(stage: String): String {
        return when (stage) {
            "AWAITING_DRIVER" -> "Awaiting Driver"
            "DRIVER_ASSIGNED" -> "Driver Assigned"
            "DRIVER_APPROACHING_PICKUP" -> "Approaching Pickup"
            "DRIVER_ARRIVED_AT_PICKUP" -> "Arrived at Pickup"
            "PACKAGE_COLLECTED" -> "Package Collected"
            "IN_TRANSIT" -> "In Transit"
            "DELIVERED" -> "Delivered"
            "CANCELLED" -> "Cancelled"
            "REJECTED" -> "Rejected"
            else -> "Unknown Stage"
        }
    }

    fun getOperationalStats(regionFilter: String? = null): Map<String, Any> {
        val stats = mutableMapOf<String, Any>()
        val allOrders = getAllOrders(regionFilter)

        var totalRides = 0; var activeRides = 0; var completedRides = 0; var cancelledRides = 0
        var totalDeliveries = 0; var activeDeliveries = 0; var completedDeliveries = 0; var cancelledDeliveries = 0
        var unknownOrders = 0

        var ridesAwaitingDriver = 0; var ridesAssigned = 0; var ridesArrived = 0; var ridesInTransit = 0
        var deliveriesAwaitingDriver = 0; var deliveriesAssigned = 0; var deliveriesArrived = 0; var deliveriesInTransit = 0

        for (order in allOrders) {
            val serviceType = (order["service_type"] as? String) ?: "UNKNOWN"
            val status = ((order["status"] as? String) ?: "PENDING").uppercase()
            val stage = (order["operational_stage"] as? String) ?: ""

            when (serviceType) {
                "DELIVERY" -> {
                    totalDeliveries++
                    when (status) {
                        "COMPLETED", "DELIVERED" -> completedDeliveries++
                        "CANCELLED", "REJECTED" -> cancelledDeliveries++
                        else -> {
                            activeDeliveries++
                            when (stage) {
                                "AWAITING_DRIVER" -> deliveriesAwaitingDriver++
                                "DRIVER_ASSIGNED", "DRIVER_APPROACHING_PICKUP" -> deliveriesAssigned++
                                "DRIVER_ARRIVED_AT_PICKUP" -> deliveriesArrived++
                                "PACKAGE_COLLECTED", "IN_TRANSIT" -> deliveriesInTransit++
                                else -> {
                                    if (status == "PENDING") deliveriesAwaitingDriver++
                                    else if (status == "ASSIGNED" || status == "ACCEPTED") deliveriesAssigned++
                                    else if (status == "ARRIVED") deliveriesArrived++
                                    else deliveriesInTransit++
                                }
                            }
                        }
                    }
                }
                "RIDE" -> {
                    totalRides++
                    when (status) {
                        "COMPLETED", "DELIVERED" -> completedRides++
                        "CANCELLED", "REJECTED" -> cancelledRides++
                        else -> {
                            activeRides++
                            when (stage) {
                                "AWAITING_DRIVER" -> ridesAwaitingDriver++
                                "DRIVER_ASSIGNED", "DRIVER_APPROACHING_PICKUP" -> ridesAssigned++
                                "DRIVER_ARRIVED_AT_PICKUP" -> ridesArrived++
                                "PASSENGER_ONBOARD", "IN_TRANSIT" -> ridesInTransit++
                                else -> {
                                    if (status == "PENDING") ridesAwaitingDriver++
                                    else if (status == "ASSIGNED" || status == "ACCEPTED") ridesAssigned++
                                    else if (status == "ARRIVED") ridesArrived++
                                    else ridesInTransit++
                                }
                            }
                        }
                    }
                }
                else -> {
                    unknownOrders++
                }
            }
        }

        stats["totalRides"] = totalRides
        stats["activeRides"] = activeRides
        stats["completedRides"] = completedRides
        stats["cancelledRides"] = cancelledRides
        stats["totalDeliveries"] = totalDeliveries
        stats["activeDeliveries"] = activeDeliveries
        stats["completedDeliveries"] = completedDeliveries
        stats["cancelledDeliveries"] = cancelledDeliveries
        stats["unknownOrders"] = unknownOrders

        stats["ridesAwaitingDriver"] = ridesAwaitingDriver
        stats["ridesAssigned"] = ridesAssigned
        stats["ridesArrived"] = ridesArrived
        stats["ridesInTransit"] = ridesInTransit
        stats["deliveriesAwaitingDriver"] = deliveriesAwaitingDriver
        stats["deliveriesAssigned"] = deliveriesAssigned
        stats["deliveriesArrived"] = deliveriesArrived
        stats["deliveriesInTransit"] = deliveriesInTransit

        return stats
    }

    fun classifyServiceType(
        delServiceType: String?,
        orderType: String?,
        packageCategory: String?,
        recipientName: String? = null,
        recipientPhone: String? = null
    ): String {
        val delType = (delServiceType ?: "").trim().lowercase()
        val ordType = (orderType ?: "").trim().lowercase()
        val hasPkgCategory = !packageCategory.isNullOrBlank()
        val hasRecipient = !recipientName.isNullOrBlank() || !recipientPhone.isNullOrBlank()

        fun isDeliveryType(s: String) = s.contains("delivery") || s.contains("package") || s.contains("courier") || s.contains("parcel") || s.contains("cargo") || s.contains("dispatch") || s.contains("freight") || s.contains("express") || s.contains("okada") || s.contains("bike") || s.contains("motorcycle") || s.contains("truck") || s.contains("aboboyaa")

        fun isRideType(s: String) = s.contains("ride") || s.contains("passenger") || s.contains("hailing") || s.contains("basic") || s.contains("standard") || s.contains("executive") || s.contains("economy") || s.contains("comfort") || s.contains("pragya") || s.contains("car") || s.contains("saloon") || s.contains("taxi")

        // 1. Check delivery_service_type from deliveries table first
        if (isDeliveryType(delType)) return "DELIVERY"
        if (isRideType(delType)) return "RIDE"

        // 2. Check package metadata & recipient info
        if (hasPkgCategory || hasRecipient) return "DELIVERY"

        // 3. Check order_type from orders table
        if (isDeliveryType(ordType)) return "DELIVERY"
        if (isRideType(ordType)) return "RIDE"

        return "RIDE"
    }

    fun getAllOrders(regionFilter: String? = null): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = if (!regionFilter.isNullOrBlank()) {
                    """
                    SELECT o.id as order_id, o.status, o.total_amount, o.pickup_location, o.dropoff_location, o.created_at, o.order_type,
                           o.package_category, o.recipient_name, o.recipient_phone,
                           c.name as customer_name, c.phone as customer_phone, c.region as customer_region,
                           d.id as delivery_id, d.driver_id, d.service_type as delivery_service_type, dr.full_name as driver_name, dr.phone as driver_phone, dr.vehicle_type as driver_vtype, dr.region as driver_region
                    FROM orders o
                    LEFT JOIN customers c ON o.customer_id = c.id
                    LEFT JOIN deliveries d ON d.id = (SELECT d2.id FROM deliveries d2 WHERE d2.order_id = o.id ORDER BY d2.id DESC LIMIT 1)
                    LEFT JOIN drivers dr ON d.driver_id = dr.id
                    WHERE (c.region = ? OR dr.region = ?)
                    ORDER BY o.id DESC
                    """.trimIndent()
                } else {
                    """
                    SELECT o.id as order_id, o.status, o.total_amount, o.pickup_location, o.dropoff_location, o.created_at, o.order_type,
                           o.package_category, o.recipient_name, o.recipient_phone,
                           c.name as customer_name, c.phone as customer_phone, c.region as customer_region,
                           d.id as delivery_id, d.driver_id, d.service_type as delivery_service_type, dr.full_name as driver_name, dr.phone as driver_phone, dr.vehicle_type as driver_vtype, dr.region as driver_region
                    FROM orders o
                    LEFT JOIN customers c ON o.customer_id = c.id
                    LEFT JOIN deliveries d ON d.id = (SELECT d2.id FROM deliveries d2 WHERE d2.order_id = o.id ORDER BY d2.id DESC LIMIT 1)
                    LEFT JOIN drivers dr ON d.driver_id = dr.id
                    ORDER BY o.id DESC
                    """.trimIndent()
                }
                val stmt = conn.prepareStatement(sql)
                if (!regionFilter.isNullOrBlank()) {
                    stmt.setString(1, regionFilter)
                    stmt.setString(2, regionFilter)
                }
                val rs = stmt.executeQuery()
                while (rs.next()) {
                    val map = mutableMapOf<String, Any>()
                    val delServiceType = rs.getString("delivery_service_type")
                    val orderType = rs.getString("order_type")
                    val pkgCategory = rs.getString("package_category")
                    val recName = rs.getString("recipient_name")
                    val recPhone = rs.getString("recipient_phone")
                    val resolvedServiceType = classifyServiceType(delServiceType, orderType, pkgCategory, recName, recPhone)

                    val custReg = rs.getString("customer_region") ?: ""
                    val drvReg = rs.getString("driver_region") ?: ""

                    map["id"] = rs.getInt("order_id")
                    map["status"] = (rs.getString("status") ?: "PENDING").uppercase()
                    map["amount"] = rs.getDouble("total_amount")
                    map["pickup"] = rs.getString("pickup_location") ?: "Pickup Spot"
                    map["dropoff"] = rs.getString("dropoff_location") ?: "Dropoff Spot"
                    map["created_at"] = rs.getString("created_at") ?: ""
                    map["customer_name"] = rs.getString("customer_name") ?: "Customer"
                    map["customer_phone"] = rs.getString("customer_phone") ?: ""
                    map["customer_region"] = custReg
                    map["recipient_name"] = rs.getString("recipient_name") ?: ""
                    map["recipient_phone"] = rs.getString("recipient_phone") ?: ""
                    map["package_category"] = pkgCategory ?: ""
                    map["driver_name"] = rs.getString("driver_name") ?: "Searching for Driver..."
                    map["driver_phone"] = rs.getString("driver_phone") ?: ""
                    map["driver_region"] = drvReg
                    map["vehicle_type"] = rs.getString("driver_vtype") ?: (if (resolvedServiceType == "DELIVERY") "Delivery" else "Ride")
                    map["service_type"] = resolvedServiceType
                    map["region"] = if (custReg.isNotBlank()) custReg else (if (drvReg.isNotBlank()) drvReg else "Accra")

                    if (resolvedServiceType == "DELIVERY") {
                        val stage = mapDeliveryOperationalStage(map["status"]?.toString() ?: "PENDING", map)
                        map["operational_stage"] = stage
                        map["stage_label"] = getDeliveryStageLabel(stage)
                    } else if (resolvedServiceType == "RIDE") {
                        val stage = mapRideOperationalStage(map["status"]?.toString() ?: "PENDING", map)
                        map["operational_stage"] = stage
                        map["stage_label"] = getRideStageLabel(stage)
                    } else {
                        map["operational_stage"] = "UNKNOWN"
                        map["stage_label"] = "Unknown Stage"
                    }

                    list.add(map)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            println("ERROR in getAllOrders: ${e.message}")
        }

        // Guaranteed Fallback if JOIN query fails
        if (list.isEmpty()) {
            try {
                DatabaseInitializer.getDataSource().connection.use { conn ->
                    val rs = conn.createStatement().executeQuery("SELECT * FROM orders ORDER BY id DESC")
                    while (rs.next()) {
                        val orderType = rs.getString("order_type")
                        val pkgCategory = rs.getString("package_category")
                        val resolvedServiceType = classifyServiceType(null, orderType, pkgCategory)
                        val statusStr = (rs.getString("status") ?: "PENDING").uppercase()

                        val item = mutableMapOf<String, Any>(
                            "id" to rs.getInt("id"),
                            "status" to statusStr,
                            "amount" to rs.getDouble("total_amount"),
                            "pickup" to (rs.getString("pickup_location") ?: "Pickup Spot"),
                            "dropoff" to (rs.getString("dropoff_location") ?: "Dropoff Spot"),
                            "created_at" to (rs.getString("created_at") ?: ""),
                            "customer_name" to "Customer #${rs.getInt("customer_id")}",
                            "customer_phone" to "",
                            "driver_name" to "Unassigned",
                            "driver_phone" to "",
                            "vehicle_type" to (if (resolvedServiceType == "DELIVERY") "Delivery" else "Ride"),
                            "service_type" to resolvedServiceType
                        )

                        if (resolvedServiceType == "DELIVERY") {
                            val stage = mapDeliveryOperationalStage(statusStr, item)
                            item["operational_stage"] = stage
                            item["stage_label"] = getDeliveryStageLabel(stage)
                        } else if (resolvedServiceType == "RIDE") {
                            val stage = mapRideOperationalStage(statusStr, item)
                            item["operational_stage"] = stage
                            item["stage_label"] = getRideStageLabel(stage)
                        } else {
                            item["operational_stage"] = "UNKNOWN"
                            item["stage_label"] = "Unknown Stage"
                        }

                        list.add(item)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        return list
    }

    fun getOrderById(orderId: Int): Map<String, Any>? {
        return getAllOrders(null).find { (it["id"] as? Int) == orderId }
    }

    fun getAllFleetOwners(region: String?): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = if (region == null) "SELECT * FROM fleet_owners ORDER BY region ASC, status ASC, id DESC" else "SELECT * FROM fleet_owners WHERE region = ? ORDER BY status ASC, id DESC"
            val stmt = conn.prepareStatement(sql); if (region != null) stmt.setString(1, region)
            val rs = stmt.executeQuery()
            while (rs.next()) {
                val ownerId = rs.getInt("id")
                val vStmt = conn.prepareStatement("SELECT COUNT(*) FROM rental_vehicles WHERE owner_id = ?")
                vStmt.setInt(1, ownerId)
                val vRs = vStmt.executeQuery()
                val vehicleCount = if (vRs.next()) vRs.getInt(1) else 0

                list.add(mapOf(
                    "id" to ownerId,
                    "name" to rs.getString("full_name"),
                    "email" to rs.getString("email"),
                    "phone" to rs.getString("phone"),
                    "company_name" to rs.getString("company_name"),
                    "registration_number" to (rs.getString("registration_number") ?: "N/A"),
                    "status" to rs.getString("status"),
                    "region" to (rs.getString("region") ?: "Unknown"),
                    "vehicle_count" to vehicleCount,
                    "date_joined" to (rs.getTimestamp("date_joined")?.toString() ?: "")
                ))
            }
        }
        return list
    }

    fun getAllRentals(region: String?): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = if (region == null) {
                """
                SELECT r.*, c.name as customer_name, c.phone as customer_phone, c.region as customer_region,
                       v.name as vehicle_name, v.vehicle_number as plate_number, v.owner_id as vehicle_owner_id,
                       fo.full_name as owner_name, fo.phone as owner_phone, fo.company_name as owner_company_name, fo.email as owner_email, fo.region as owner_region
                FROM rentals r 
                JOIN customers c ON r.customer_id = c.id 
                JOIN rental_vehicles v ON r.vehicle_id = v.id 
                LEFT JOIN fleet_owners fo ON v.owner_id = fo.id
                ORDER BY r.id DESC
                """.trimIndent()
            } else {
                """
                SELECT r.*, c.name as customer_name, c.phone as customer_phone, c.region as customer_region,
                       v.name as vehicle_name, v.vehicle_number as plate_number, v.owner_id as vehicle_owner_id,
                       fo.full_name as owner_name, fo.phone as owner_phone, fo.company_name as owner_company_name, fo.email as owner_email, fo.region as owner_region
                FROM rentals r 
                JOIN customers c ON r.customer_id = c.id 
                JOIN rental_vehicles v ON r.vehicle_id = v.id 
                LEFT JOIN fleet_owners fo ON v.owner_id = fo.id
                WHERE (c.region = ? OR fo.region = ?)
                ORDER BY r.id DESC
                """.trimIndent()
            }
            val stmt = conn.prepareStatement(sql)
            if (region != null) {
                stmt.setString(1, region)
                stmt.setString(2, region)
            }
            val rs = stmt.executeQuery()
            while (rs.next()) {
                val dbOwnerCompany = rs.getString("owner_company_name")
                val ownerName = rs.getString("owner_name") ?: ""
                val ownerCompany = if (!dbOwnerCompany.isNullOrBlank()) dbOwnerCompany else if (ownerName.isNotBlank()) "$ownerName's Fleet" else ""
                val custReg = rs.getString("customer_region") ?: ""
                val ownReg = rs.getString("owner_region") ?: ""

                list.add(mapOf(
                    "id" to rs.getInt("id"), 
                    "customer_name" to (rs.getString("customer_name") ?: "Customer"), 
                    "customer_phone" to (rs.getString("customer_phone") ?: ""),
                    "customer_region" to custReg,
                    "vehicle_name" to (rs.getString("vehicle_name") ?: "Vehicle"), 
                    "plate_number" to (rs.getString("plate_number") ?: ""),
                    "owner_id" to rs.getInt("vehicle_owner_id"),
                    "owner_name" to ownerName,
                    "owner_phone" to (rs.getString("owner_phone") ?: ""),
                    "owner_company" to ownerCompany,
                    "owner_email" to (rs.getString("owner_email") ?: ""),
                    "owner_region" to ownReg,
                    "region" to (if (custReg.isNotBlank()) custReg else (if (ownReg.isNotBlank()) ownReg else "Accra")),
                    "status" to rs.getString("status"), 
                    "total_price" to rs.getDouble("total_price"),
                    "booking_code" to (rs.getString("booking_code") ?: ""),
                    "trip_notes" to (rs.getString("trip_notes") ?: ""),
                    "start_time" to (rs.getString("start_time") ?: ""),
                    "created_at" to (rs.getString("created_at") ?: ""),
                    "payment_method" to (rs.getString("payment_method") ?: "ELECTRONIC")
                ))
            }
        }
        return list
    }

    fun getRentalDetails(id: Int): Map<String, Any>? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = """
                SELECT r.*, c.name as customer_name, c.phone as customer_phone, c.region as customer_region,
                       v.name as vehicle_name, v.vehicle_number as plate_number, v.owner_id as vehicle_owner_id,
                       fo.full_name as owner_name, fo.phone as owner_phone, fo.company_name as owner_company_name, fo.email as owner_email, fo.region as owner_region
                FROM rentals r 
                JOIN customers c ON r.customer_id = c.id 
                JOIN rental_vehicles v ON r.vehicle_id = v.id 
                LEFT JOIN fleet_owners fo ON v.owner_id = fo.id
                WHERE r.id = ?
            """.trimIndent()
            val stmt = conn.prepareStatement(sql)
            stmt.setInt(1, id)
            val rs = stmt.executeQuery()
            if (rs.next()) {
                val dbOwnerCompany = rs.getString("owner_company_name")
                val ownerName = rs.getString("owner_name") ?: ""
                val ownerCompany = if (!dbOwnerCompany.isNullOrBlank()) dbOwnerCompany else if (ownerName.isNotBlank()) "$ownerName's Fleet" else ""
                val custReg = rs.getString("customer_region") ?: ""
                val ownReg = rs.getString("owner_region") ?: ""

                return mapOf(
                    "id" to rs.getInt("id"), 
                    "customer_name" to (rs.getString("customer_name") ?: "Customer"), 
                    "customer_phone" to (rs.getString("customer_phone") ?: ""),
                    "customer_region" to custReg,
                    "vehicle_name" to (rs.getString("vehicle_name") ?: "Vehicle"), 
                    "plate_number" to (rs.getString("plate_number") ?: ""),
                    "owner_id" to rs.getInt("vehicle_owner_id"),
                    "owner_name" to ownerName,
                    "owner_phone" to (rs.getString("owner_phone") ?: ""),
                    "owner_company" to ownerCompany,
                    "owner_email" to (rs.getString("owner_email") ?: ""),
                    "owner_region" to ownReg,
                    "region" to (if (custReg.isNotBlank()) custReg else (if (ownReg.isNotBlank()) ownReg else "Accra")),
                    "status" to rs.getString("status"), 
                    "total_price" to rs.getDouble("total_price"),
                    "booking_code" to (rs.getString("booking_code") ?: ""),
                    "trip_notes" to (rs.getString("trip_notes") ?: ""),
                    "start_time" to (rs.getString("start_time") ?: ""),
                    "created_at" to (rs.getString("created_at") ?: ""),
                    "payment_method" to (rs.getString("payment_method") ?: "ELECTRONIC")
                )
            }
        }
        return null
    }

    fun getDriverDetails(id: Int): Map<String, Any>? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT * FROM drivers WHERE id = ?").apply { setInt(1, id) }.executeQuery()
            if (rs.next()) return mapOf(
                "id" to rs.getInt("id"), "full_name" to rs.getString("full_name"), "email" to rs.getString("email"), "phone" to rs.getString("phone"),
                "status" to rs.getString("status"), "region" to rs.getString("region"), "license_number" to rs.getString("license_number"),
                "vehicle_type" to rs.getString("vehicle_type"), "vehicle_number" to rs.getString("vehicle_number"),
                "vehicle_category" to (rs.getString("vehicle_category") ?: "Economy"),
                "profile_picture" to rs.getString("profile_picture"), "license_image" to rs.getString("license_image"),
                "id_front_image" to rs.getString("id_front_image"), "id_back_image" to rs.getString("id_back_image"), 
                "vehicle_image" to rs.getString("vehicle_image"), "insurance_cert" to rs.getString("insurance_cert"),
                "roadworthy_cert" to rs.getString("roadworthy_cert")
            )
        }
        return null
    }

    fun updateDriverStatus(id: Int, status: String) {
        DatabaseInitializer.getDataSource().connection.use { it.prepareStatement("UPDATE drivers SET status = ? WHERE id = ?").apply { setString(1, status); setInt(2, id); executeUpdate() } }
    }

    fun approveDriver(id: Int, category: String? = null): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT status, vehicle_category, vehicle_type, license_image, insurance_cert, id_front_image FROM drivers WHERE id = ?").apply { setInt(1, id) }.executeQuery()
            if (rs.next()) {
                val status = rs.getString("status") ?: "PENDING"
                val license = rs.getString("license_image")
                val insurance = rs.getString("insurance_cert")
                val idFront = rs.getString("id_front_image")

                fun isDocMissing(doc: String?): Boolean {
                    if (doc.isNullOrBlank()) return true
                    val clean = doc.trim().lowercase()
                    return clean == "null" || clean == "undefined" || clean.contains("placeholder") || clean.length < 5
                }

                val hasMissingDocs = isDocMissing(license) || isDocMissing(insurance) || isDocMissing(idFront)

                if (status.equals("PENDING_DOCS", ignoreCase = true) && hasMissingDocs) {
                    println("Approval rejected: Driver $id has mandatory missing documents")
                    return false
                }

                val cat = rs.getString("vehicle_category")
                val type = rs.getString("vehicle_type")
                val effectiveCategory = if (!category.isNullOrBlank()) {
                    category
                } else {
                    if (!cat.isNullOrBlank()) cat else (if (!type.isNullOrBlank()) type else "Economy")
                }

                conn.prepareStatement("UPDATE drivers SET status = 'APPROVED', vehicle_category = ? WHERE id = ?").apply {
                    setString(1, effectiveCategory)
                    setInt(2, id)
                    executeUpdate()
                }
                return true
            }
        }
        return false
    }

    fun getFleetOwnerDetails(id: Int): Map<String, Any>? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT * FROM fleet_owners WHERE id = ?").apply { setInt(1, id) }.executeQuery()
            if (rs.next()) {
                val vehicles = mutableListOf<Map<String, Any>>()
                val vStmt = conn.prepareStatement("SELECT * FROM rental_vehicles WHERE owner_id = ? ORDER BY id DESC")
                vStmt.setInt(1, id)
                val vRs = vStmt.executeQuery()
                while (vRs.next()) {
                    vehicles.add(mapOf(
                        "id" to vRs.getInt("id"),
                        "name" to (vRs.getString("name") ?: "Vehicle"),
                        "vehicle_number" to (vRs.getString("vehicle_number") ?: "N/A"),
                        "vehicle_type" to (vRs.getString("vehicle_type") ?: "Car"),
                        "daily_rate" to vRs.getDouble("daily_rate"),
                        "is_available" to vRs.getBoolean("is_available"),
                        "image_url" to (vRs.getString("image_url") ?: "")
                    ))
                }

                return mapOf(
                    "id" to rs.getInt("id"),
                    "full_name" to (rs.getString("full_name") ?: ""),
                    "email" to (rs.getString("email") ?: ""),
                    "phone" to (rs.getString("phone") ?: ""),
                    "status" to (rs.getString("status") ?: "PENDING"),
                    "region" to (rs.getString("region") ?: "Unknown"),
                    "company_name" to (rs.getString("company_name") ?: ""),
                    "registration_number" to (rs.getString("registration_number") ?: "N/A"),
                    "profile_picture" to (rs.getString("profile_picture") ?: ""),
                    "id_front_image" to (rs.getString("id_front_image") ?: ""),
                    "id_back_image" to (rs.getString("id_back_image") ?: ""),
                    "business_certificate" to (rs.getString("business_certificate") ?: ""),
                    "vehicles" to vehicles,
                    "vehicle_count" to vehicles.size
                )
            }
        }
        return null
    }

    fun getPrivateStorageDir(): java.io.File {
        val dir = java.io.File(System.getProperty("user.dir"), "private_documents")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun resolvePrivateDocumentFile(rawPath: String): java.io.File? {
        if (rawPath.isBlank()) return null
        val clean = rawPath.trim()
        val filename = java.io.File(clean).name
        val privateFile = java.io.File(getPrivateStorageDir(), filename)
        if (privateFile.exists() && privateFile.isFile) {
            return privateFile
        }
        val staticDir = java.io.File(System.getProperty("user.dir"), "backend/src/main/resources/static/uploads")
        val staticFile = java.io.File(staticDir, filename)
        if (staticFile.exists() && staticFile.isFile) {
            return staticFile
        }
        return null
    }

    fun updateFleetOwnerStatus(id: Int, status: String) {
        DatabaseInitializer.getDataSource().connection.use { it.prepareStatement("UPDATE fleet_owners SET status = ? WHERE id = ?").apply { setString(1, status); setInt(2, id); executeUpdate() } }
    }

    fun approveFleetOwner(id: Int): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT status, id_front_image, business_certificate FROM fleet_owners WHERE id = ?").apply { setInt(1, id) }.executeQuery()
            if (rs.next()) {
                val status = rs.getString("status") ?: "PENDING"
                val idFront = rs.getString("id_front_image")
                val cert = rs.getString("business_certificate")

                fun isDocMissing(doc: String?): Boolean {
                    if (doc.isNullOrBlank()) return true
                    val clean = doc.trim().lowercase()
                    return clean == "null" || clean == "undefined" || clean.contains("placeholder") || clean.length < 5
                }

                val hasMissingDocs = isDocMissing(idFront) || isDocMissing(cert)
                if (status.equals("PENDING_DOCS", ignoreCase = true) && hasMissingDocs) {
                    println("Fleet Owner Approval rejected: Owner $id has mandatory missing documents")
                    return false
                }

                conn.prepareStatement("UPDATE fleet_owners SET status = 'APPROVED' WHERE id = ?").apply {
                    setInt(1, id)
                    executeUpdate()
                }
                return true
            }
        }
        return false
    }

    fun getPendingPayments(regionFilter: String? = null): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = if (!regionFilter.isNullOrBlank()) {
                "SELECT t.*, d.full_name, d.phone, d.region FROM wallet_topups t JOIN drivers d ON t.driver_id = d.id WHERE t.status = 'PENDING' AND d.region = ? ORDER BY t.created_at DESC"
            } else {
                "SELECT t.*, d.full_name, d.phone, d.region FROM wallet_topups t JOIN drivers d ON t.driver_id = d.id WHERE t.status = 'PENDING' ORDER BY t.created_at DESC"
            }
            val stmt = conn.prepareStatement(sql)
            if (!regionFilter.isNullOrBlank()) stmt.setString(1, regionFilter)
            val rs = stmt.executeQuery()
            while (rs.next()) {
                list.add(mapOf(
                    "id" to rs.getInt("id"), 
                    "driver_name" to (rs.getString("full_name") ?: "Driver"), 
                    "driver_phone" to (rs.getString("phone") ?: ""),
                    "amount" to rs.getDouble("amount"), 
                    "payment_type" to (rs.getString("payment_type") ?: "TOPUP"),
                    "reference" to (rs.getString("reference_code") ?: ""),
                    "created_at" to (rs.getString("created_at") ?: ""),
                    "region" to (rs.getString("region") ?: "Accra")
                ))
            }
        }
        return list
    }

    fun approvePayment(id: Int): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val initialAutoCommit = conn.autoCommit
            try {
                conn.autoCommit = false

                // 1. Atomic claim: transition status from PENDING to APPROVED using conditional SQL update
                val claimStmt = conn.prepareStatement("UPDATE wallet_topups SET status = 'APPROVED' WHERE id = ? AND status = 'PENDING'")
                claimStmt.setInt(1, id)
                val rowsUpdated = claimStmt.executeUpdate()
                claimStmt.close()

                if (rowsUpdated == 0) {
                    conn.rollback()
                    conn.autoCommit = initialAutoCommit
                    println("Payment approval failed: payment $id is not pending or already claimed")
                    return false
                }

                // 2. Read authoritative payment details from the claimed row
                val selectStmt = conn.prepareStatement("SELECT driver_id, amount, payment_type, reference_code FROM wallet_topups WHERE id = ?")
                selectStmt.setInt(1, id)
                val rs = selectStmt.executeQuery()

                if (!rs.next()) {
                    selectStmt.close()
                    conn.rollback()
                    conn.autoCommit = initialAutoCommit
                    return false
                }

                val dId = rs.getInt(1)
                val amt = rs.getDouble(2)
                val rawType = rs.getString(3)
                val ref = rs.getString(4) ?: ""
                selectStmt.close()

                // 3. Reject null, blank or unknown payment types
                if (rawType.isNullOrBlank()) {
                    conn.rollback()
                    conn.autoCommit = initialAutoCommit
                    println("Payment approval rejected: Payment type is null or blank for payment $id")
                    return false
                }

                val type = rawType.trim().uppercase()
                if (type != "DAILY_FEE" && type != "TOPUP") {
                    conn.rollback()
                    conn.autoCommit = initialAutoCommit
                    println("Payment approval rejected: Unknown payment type '$type' for payment $id")
                    return false
                }

                // 4. Execute financial update and verify exact row count == 1
                val updatedFinancialRows = if (type == "DAILY_FEE") {
                    val feeStmt = conn.prepareStatement("UPDATE drivers SET daily_fee_paid_at = CURRENT_DATE, daily_fee_expires_at = CURRENT_TIMESTAMP + interval '24 hours' WHERE id = ?")
                    feeStmt.setInt(1, dId)
                    val count = feeStmt.executeUpdate()
                    feeStmt.close()
                    count
                } else {
                    val topupStmt = conn.prepareStatement("UPDATE driver_stats SET total_earnings = total_earnings + ? WHERE driver_id = ?")
                    topupStmt.setDouble(1, amt)
                    topupStmt.setInt(2, dId)
                    val count = topupStmt.executeUpdate()
                    topupStmt.close()
                    count
                }

                if (updatedFinancialRows != 1) {
                    conn.rollback()
                    conn.autoCommit = initialAutoCommit
                    println("Payment approval failed: Financial update affected $updatedFinancialRows rows (expected 1)")
                    return false
                }

                // 5. Generate stable reference if blank, and verify strict reference uniqueness
                val effectiveRef = if (ref.isNotBlank()) ref.trim() else "REF-WT-$id"

                val checkRefStmt = conn.prepareStatement("SELECT 1 FROM payments WHERE reference = ?")
                checkRefStmt.setString(1, effectiveRef)
                val refRs = checkRefStmt.executeQuery()
                val isDuplicateRef = refRs.next()
                checkRefStmt.close()

                if (isDuplicateRef) {
                    conn.rollback()
                    conn.autoCommit = initialAutoCommit
                    println("Payment approval failed: Reference '$effectiveRef' already exists in payment history")
                    return false
                }

                // Insert new payment history record; fails transaction if UNIQUE constraint fails
                val paySql = "INSERT INTO payments (user_id, user_type, amount, payment_type, reference, status) VALUES (?, 'DRIVER', ?, ?, ?, 'SUCCESS')"
                val payStmt = conn.prepareStatement(paySql)
                payStmt.setInt(1, dId)
                payStmt.setDouble(2, amt)
                payStmt.setString(3, type)
                payStmt.setString(4, effectiveRef)
                val inserted = payStmt.executeUpdate()
                payStmt.close()

                if (inserted != 1) {
                    conn.rollback()
                    conn.autoCommit = initialAutoCommit
                    println("Payment approval failed: Failed to insert payment history record")
                    return false
                }

                conn.commit()
                conn.autoCommit = initialAutoCommit
                return true
            } catch (e: Exception) {
                try { conn.rollback() } catch (_: Exception) {}
                try { conn.autoCommit = initialAutoCommit } catch (_: Exception) {}
                println("ERROR in approvePayment transaction: ${e.message}")
                throw e
            }
        }
    }

    fun rejectPayment(id: Int): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val stmt = conn.prepareStatement("UPDATE wallet_topups SET status = 'REJECTED' WHERE id = ? AND status = 'PENDING'")
            stmt.setInt(1, id)
            val rowsUpdated = stmt.executeUpdate()
            return rowsUpdated > 0
        }
    }

    fun recordPayment(userId: Int, userType: String, amount: Double, type: String, reference: String) {
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = "INSERT INTO payments (user_id, user_type, amount, payment_type, reference, status) VALUES (?, ?, ?, ?, ?, 'SUCCESS') ON CONFLICT (reference) DO NOTHING"
                conn.prepareStatement(sql).apply {
                    setInt(1, userId)
                    setString(2, userType)
                    setDouble(3, amount)
                    setString(4, type)
                    setString(5, reference)
                    executeUpdate()
                }
            }
        } catch (e: Exception) {
            println("Error recording payment: ${e.message}")
        }
    }

    fun approveDailyFee(driverId: Int) {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "UPDATE drivers SET daily_fee_paid_at = CURRENT_DATE, daily_fee_expires_at = CURRENT_TIMESTAMP + interval '24 hours' WHERE id = ?"
            conn.prepareStatement(sql).apply {
                setInt(1, driverId)
                executeUpdate()
            }
        }
    }

    fun queueDailyFeeForApproval(driverId: Int, amount: Double, reference: String) {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "INSERT INTO wallet_topups (driver_id, amount, reference_code, payment_type, status) VALUES (?, ?, ?, 'DAILY_FEE', 'PENDING')"
            conn.prepareStatement(sql).apply {
                setInt(1, driverId)
                setDouble(2, amount)
                setString(3, reference)
                executeUpdate()
            }
        }
    }

    fun getRentalRates(): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.createStatement().executeQuery("SELECT * FROM rental_rates")
            while (rs.next()) list.add(mapOf("id" to rs.getInt("id"), "vehicle_type" to rs.getString("vehicle_type"), "daily_rate" to rs.getDouble("daily_rate")))
        }
        return list
    }

    fun getNearbyDrivers(
        lat: Double, lng: Double, radius: Double, vehicleType: String? = null, serviceMode: String? = "RIDE_HAILING"
    ): List<DriverLocation> {
        val redisIds = try {
            RedisManager.getNearbyDrivers(lat, lng, radius)
        } catch (e: Exception) {
            emptyList<String>()
        }

        val list = mutableListOf<DriverLocation>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val vType = vehicleType?.lowercase() ?: ""
            val stMode = (serviceMode ?: "RIDE_HAILING").uppercase()

            val serviceModeFilter = when {
                stMode == "RIDE_HAILING" -> "AND (d.service_types ILIKE '%RIDE_HAILING%' OR d.service_types ILIKE '%BOTH%')"
                stMode == "PACKAGE_DELIVERY" -> "AND (d.service_types ILIKE '%PACKAGE_DELIVERY%' OR d.service_types ILIKE '%BOTH%')"
                else -> ""
            }

            val vehicleFilter = if (vehicleType != null) {
                when {
                    vType.contains("comfort") -> "AND (d.vehicle_type ILIKE '%car%' OR d.vehicle_type ILIKE '%comfort%' OR d.vehicle_type ILIKE '%saloon%') AND d.vehicle_category ILIKE '%comfort%'"
                    vType.contains("economy") || vType.contains("ride") || vType.contains("saloon") || vType.contains("car") -> "AND (d.vehicle_type ILIKE '%car%' OR d.vehicle_type ILIKE '%economy%' OR d.vehicle_type ILIKE '%saloon%' OR d.vehicle_type ILIKE '%taxi%') AND (d.vehicle_category IS NULL OR d.vehicle_category ILIKE '%economy%' OR d.vehicle_category ILIKE '%comfort%')"
                    vType.contains("okada") || vType.contains("bike") || vType.contains("motor") -> "AND (d.vehicle_type ILIKE '%okada%' OR d.vehicle_type ILIKE '%bike%' OR d.vehicle_type ILIKE '%motor%')"
                    vType.contains("pragya") -> "AND (d.vehicle_type ILIKE '%pragya%' OR d.vehicle_type ILIKE '%tricycle%')"
                    vType.contains("aboboyaa") -> "AND d.vehicle_type ILIKE '%aboboyaa%'"
                    vType.contains("truck") -> "AND d.vehicle_type ILIKE '%truck%'"
                    vType.contains("bicycle") -> "AND d.vehicle_type ILIKE '%bicycle%'"
                    else -> "AND (d.vehicle_type ILIKE ? OR d.vehicle_category ILIKE ?)"
                }
            } else ""

            val h3Index = H3Helper.getIndex(lat, lng)
            val k = (radius / 1.1).toInt().coerceAtLeast(1).coerceAtMost(15)
            val neighbors = H3Helper.getNeighborsInRadius(h3Index, k)
            
            val h3List = neighbors.joinToString(",") { "'$it'" }
            val redisIdList = if (redisIds.isNotEmpty()) redisIds.joinToString(",") else "0"
            val geoFilter = "AND (ds.h3_index IN ($h3List) OR d.id IN ($redisIdList) OR ds.latitude IS NOT NULL)"

            val useDistanceLimit = radius < 500.0 && !(lat == 0.0 && lng == 0.0)

            val sql = if (useDistanceLimit) {
                """
                    SELECT ds.*, d.vehicle_type, d.vehicle_category,
                    (6371 * acos(least(1.0, cos(radians(?)) * cos(radians(ds.latitude)) * cos(radians(ds.longitude) - radians(?)) + sin(radians(?)) * sin(radians(ds.latitude))))) AS distance
                    FROM driver_stats ds
                    JOIN drivers d ON ds.driver_id = d.id
                    WHERE ds.is_online = true AND d.status = 'APPROVED'
                    AND ds.latitude IS NOT NULL AND ds.longitude IS NOT NULL
                    AND (ds.updated_at IS NULL OR ds.updated_at >= NOW() - INTERVAL '10 MINUTES')
                    AND d.id NOT IN (SELECT driver_id FROM deliveries WHERE status IN ('ASSIGNED', 'ARRIVED', 'IN_TRANSIT') AND driver_id IS NOT NULL)
                    $geoFilter
                    $vehicleFilter
                    $serviceModeFilter
                    AND (6371 * acos(least(1.0, cos(radians(?)) * cos(radians(ds.latitude)) * cos(radians(ds.longitude) - radians(?)) + sin(radians(?)) * sin(radians(ds.latitude)))) ) <= ?
                    ORDER BY distance ASC, ds.completed_today ASC
                """.trimIndent()
            } else {
                """
                    SELECT ds.*, d.vehicle_type, d.vehicle_category, 0.0 as distance
                    FROM driver_stats ds
                    JOIN drivers d ON ds.driver_id = d.id
                    WHERE ds.is_online = true AND d.status = 'APPROVED'
                    AND (ds.updated_at IS NULL OR ds.updated_at >= NOW() - INTERVAL '10 MINUTES')
                    AND d.id NOT IN (SELECT driver_id FROM deliveries WHERE status IN ('ASSIGNED', 'ARRIVED', 'IN_TRANSIT') AND driver_id IS NOT NULL)
                    $geoFilter
                    $vehicleFilter
                    $serviceModeFilter
                    ORDER BY ds.completed_today ASC, d.id DESC
                """.trimIndent()
            }
            
            fun isPredefined(vt: String): Boolean {
                val v = vt.lowercase()
                return v.contains("economy") || v.contains("comfort") || v.contains("car") ||
                       v.contains("okada") || v.contains("bike") || v.contains("pragya") ||
                       v.contains("aboboyaa") || v.contains("truck") || v.contains("bicycle")
            }

            val stmt = conn.prepareStatement(sql)
            if (useDistanceLimit) {
                stmt.setDouble(1, lat); stmt.setDouble(2, lng); stmt.setDouble(3, lat)
                var paramIdx = 4
                if (vehicleType != null && !isPredefined(vehicleType)) {
                    stmt.setString(paramIdx++, vehicleType)
                    stmt.setString(paramIdx++, vehicleType)
                }
                stmt.setDouble(paramIdx++, lat); stmt.setDouble(paramIdx++, lng); stmt.setDouble(paramIdx++, lat)
                stmt.setDouble(paramIdx++, radius)
            } else {
                if (vehicleType != null && !isPredefined(vehicleType)) {
                    stmt.setString(1, vehicleType)
                    stmt.setString(2, vehicleType)
                }
            }
            
            val rs = stmt.executeQuery()
            while (rs.next()) {
                val dist = rs.getDouble("distance")
                val pickupEta = (dist / 30.0) * 60.0 + 2.0
                
                list.add(DriverLocation(
                    id = rs.getInt("driver_id").toString(),
                    latitude = rs.getDouble("latitude"),
                    longitude = rs.getDouble("longitude"),
                    bearing = rs.getFloat("bearing"),
                    vehicleType = rs.getString("vehicle_type"),
                    vehicleCategory = rs.getString("vehicle_category"),
                    pickupEtaMin = pickupEta
                ))
            }
        }
        return list
    }

    fun getAvailableDeliveriesByRadius(
        lat: Double, lng: Double, radius: Double, vehicleType: String, vehicleCategory: String? = null, driverServiceType: String? = "BOTH"
    ): List<Delivery> {
        val list = mutableListOf<Delivery>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val vType = vehicleType.lowercase()
            val stFilter = (driverServiceType ?: "BOTH").uppercase()

            val serviceTypeClause = when {
                stFilter == "RIDE_HAILING" -> "AND d.service_type NOT ILIKE '%PACKAGE%' AND d.service_type NOT ILIKE '%DELIVERY%'"
                stFilter == "PACKAGE_DELIVERY" -> "AND (d.service_type ILIKE '%PACKAGE%' OR d.service_type ILIKE '%DELIVERY%')"
                else -> ""
            }

            val vehicleFilter = when {
                vType.contains("car") || vType.contains("economy") || vType.contains("comfort") -> "AND (d.service_type ILIKE 'car' OR d.service_type ILIKE 'Economy' OR d.service_type ILIKE 'Comfort' OR d.service_type ILIKE 'RIDE_HAILING' OR d.service_type ILIKE 'PACKAGE_DELIVERY')"
                vType.contains("okada") || vType.contains("bike") || vType.contains("motorcycle") || vType.contains("rider") || vType.contains("motorbike") || vType.contains("motor") -> "AND (d.service_type ILIKE 'okada' OR d.service_type ILIKE 'bike' OR d.service_type ILIKE '%PACKAGE%')"
                vType.contains("pragya") -> "AND d.service_type ILIKE 'pragya'"
                vType.contains("aboboyaa") -> "AND d.service_type ILIKE 'aboboyaa'"
                vType.contains("truck") -> "AND d.service_type ILIKE 'truck'"
                vType.contains("bicycle") -> "AND d.service_type ILIKE 'bicycle'"
                else -> "AND (d.service_type ILIKE ? OR d.service_type ILIKE 'car')"
            }

            val categoryClause = if (vehicleCategory != null && vehicleCategory.equals("Economy", ignoreCase = true)) {
                "AND d.service_type NOT ILIKE '%comfort%' AND COALESCE(o.requested_vehicle_type, '') NOT ILIKE '%comfort%'"
            } else ""

            val sql = """
                SELECT d.*, c.id as customer_id, c.name as customer_name, c.phone as customer_phone, c.profile_picture as customer_profile_pic, o.total_amount as total_fare,
                o.recipient_name, o.recipient_phone, o.package_category, o.package_weight_size, o.is_fragile, o.package_notes, COALESCE(o.is_sending, TRUE) as is_sending,
                (6371 * acos(cos(radians(?)) * cos(radians(d.pickup_lat)) * cos(radians(d.pickup_lng) - radians(?)) + sin(radians(?)) * sin(radians(d.pickup_lat)))) AS distance
                FROM deliveries d
                JOIN orders o ON d.order_id = o.id
                JOIN customers c ON o.customer_id = c.id
                WHERE d.status = 'PENDING'
                $vehicleFilter
                $serviceTypeClause
                $categoryClause
                AND (6371 * acos(cos(radians(?)) * cos(radians(d.pickup_lat)) * cos(radians(d.pickup_lng) - radians(?)) + sin(radians(?)) * sin(radians(d.pickup_lat)))) <= ?
                ORDER BY distance ASC
            """.trimIndent()
            
            val stmt = conn.prepareStatement(sql)
            stmt.setDouble(1, lat); stmt.setDouble(2, lng); stmt.setDouble(3, lat)
            
            var paramIdx = 4
            if (vType != "car" && vType != "okada" && vType != "pragya" && vType != "aboboyaa" && vType != "truck" && vType != "bicycle") {
                stmt.setString(paramIdx++, vehicleType)
            }
            
            stmt.setDouble(paramIdx++, lat); stmt.setDouble(paramIdx++, lng); stmt.setDouble(paramIdx++, lat)
            stmt.setDouble(paramIdx++, radius)
            
            val rs = stmt.executeQuery()
            while (rs.next()) {
                val dist = rs.getDouble("distance")
                val pickupEta = (dist / 25.0) * 60.0 + 1.0 
                val stRaw = (rs.getString("service_type") ?: "RIDE_HAILING").uppercase()
                val parsedServiceType = when {
                    stRaw.contains("PACKAGE") || stRaw.contains("EXPRESS") || stRaw.contains("DELIVERY") -> ServiceType.PACKAGE_DELIVERY
                    stRaw.contains("RENTAL") -> ServiceType.RENTAL
                    else -> ServiceType.RIDE_HAILING
                }

                list.add(Delivery(
                    id = rs.getString("id"),
                    orderId = rs.getInt("order_id"),
                    driverId = null,
                    pickupLocation = rs.getString("pickup_location"),
                    dropOffLocation = rs.getString("dropoff_location"),
                    pickupLat = rs.getDouble("pickup_lat"),
                    pickupLng = rs.getDouble("pickup_lng"),
                    dropOffLat = rs.getDouble("dropoff_lat"),
                    dropOffLng = rs.getDouble("dropoff_lng"),
                    status = DeliveryStatus.valueOf(rs.getString("status").uppercase()),
                    distanceKm = rs.getDouble("distance_km"),
                    estimatedEarnings = rs.getDouble("estimated_earnings"),
                    customerId = rs.getInt("customer_id"),
                    pickupEtaMin = pickupEta,
                    customerName = rs.getString("customer_name"),
                    customerPhone = rs.getString("customer_phone"),
                    customerProfilePic = rs.getString("customer_profile_pic"),
                    totalFare = rs.getDouble("total_fare"),
                    serviceType = parsedServiceType,
                    recipientName = rs.getString("recipient_name"),
                    recipientPhone = rs.getString("recipient_phone"),
                    packageCategory = rs.getString("package_category"),
                    packageWeightSize = rs.getString("package_weight_size"),
                    isFragile = rs.getBoolean("is_fragile"),
                    packageNotes = rs.getString("package_notes"),
                    isSending = rs.getBoolean("is_sending")
                ))
            }
        }
        return list
    }

    fun hashToken(token: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        val hashBytes = digest.digest(token.toByteArray(Charsets.UTF_8))
        return hashBytes.joinToString("") { "%02x".format(it) }
    }

    fun generateSecureToken(): String {
        val randomBytes = ByteArray(32)
        java.security.SecureRandom().nextBytes(randomBytes)
        val base64 = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes)
        return "trk_live_$base64"
    }

    fun createShareTripToken(
        tripId: Int,
        tripType: String, // "RIDE" or "DELIVERY"
        userId: Int,
        ttlHours: Int = 2
    ): Pair<String, ShareTripTokenRecord> {
        val typeUpper = if (tripType.equals("RIDE", ignoreCase = true)) "RIDE" else "DELIVERY"
        val rawToken = generateSecureToken()
        val tokenHash = hashToken(rawToken)
        val expiresAtMs = System.currentTimeMillis() + (ttlHours * 3600 * 1000L)
        val expiresTimestamp = java.sql.Timestamp(expiresAtMs)

        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sqlInsert = "INSERT INTO share_trip_tokens (token_hash, trip_id, trip_type, created_by_user_id, expires_at) VALUES (?, ?, ?, ?, ?) RETURNING id"
                val stmt = conn.prepareStatement(sqlInsert)
                stmt.setString(1, tokenHash)
                stmt.setInt(2, tripId)
                stmt.setString(3, typeUpper)
                stmt.setInt(4, userId)
                stmt.setTimestamp(5, expiresTimestamp)
                val rs = stmt.executeQuery()
                if (rs.next()) {
                    val recordId = rs.getInt(1)
                    val record = ShareTripTokenRecord(recordId, tokenHash, tripId, typeUpper, userId, expiresAtMs, false)
                    RedisManager.cacheTrackingToken(tokenHash, tripId, typeUpper, userId, expiresAtMs)
                    return Pair(rawToken, record)
                }
            }
        } catch (e: Exception) {
            println("Error in createShareTripToken: ${e.message}")
        }

        RedisManager.cacheTrackingToken(tokenHash, tripId, typeUpper, userId, expiresAtMs)
        val fallbackRecord = ShareTripTokenRecord(0, tokenHash, tripId, typeUpper, userId, expiresAtMs, false)
        return Pair(rawToken, fallbackRecord)
    }

    fun validatePublicTrackingToken(tokenHash: String): ShareTripTokenRecord? {
        // Fast path: Redis cache check
        val cached = RedisManager.getTrackingTokenCache(tokenHash)
        if (cached != null) {
            if (cached.isRevoked || System.currentTimeMillis() > cached.expiresAt) {
                return null
            }
            return cached
        }

        // Authoritative Database validation
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "SELECT id, token_hash, trip_id, trip_type, created_by_user_id, expires_at, is_revoked FROM share_trip_tokens WHERE token_hash = ?"
            val stmt = conn.prepareStatement(sql)
            stmt.setString(1, tokenHash)
            val rs = stmt.executeQuery()
            if (rs.next()) {
                val isRevoked = rs.getBoolean("is_revoked")
                val expiresAtMs = rs.getTimestamp("expires_at").time
                if (isRevoked || System.currentTimeMillis() > expiresAtMs) {
                    return null
                }
                val record = ShareTripTokenRecord(
                    id = rs.getInt("id"),
                    tokenHash = rs.getString("token_hash"),
                    tripId = rs.getInt("trip_id"),
                    tripType = rs.getString("trip_type"),
                    createdByUserId = rs.getInt("created_by_user_id"),
                    expiresAt = expiresAtMs,
                    isRevoked = isRevoked
                )
                RedisManager.cacheTrackingToken(tokenHash, record.tripId, record.tripType, record.createdByUserId, expiresAtMs)
                return record
            }
        }
        return null
    }

    fun revokeShareTripToken(tokenId: Int, userId: Int): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "UPDATE share_trip_tokens SET is_revoked = TRUE, revoked_at = CURRENT_TIMESTAMP WHERE id = ? AND created_by_user_id = ? RETURNING token_hash, trip_id, trip_type"
            val stmt = conn.prepareStatement(sql)
            stmt.setInt(1, tokenId)
            stmt.setInt(2, userId)
            val rs = stmt.executeQuery()
            if (rs.next()) {
                val tokenHash = rs.getString("token_hash")
                val tripId = rs.getInt("trip_id")
                val tripType = rs.getString("trip_type")
                RedisManager.invalidateTrackingTokenCache(tokenHash)
                com.example.famekodriver.backend.plugins.terminatePublicTrackingSessionsForTrip(tripId, tripType, "Link revoked by customer")
                return true
            }
        }
        return false
    }

    fun getPublicTrackingDataByToken(tokenHash: String): Map<String, Any?> {
        val tokenRecord = validatePublicTrackingToken(tokenHash)
            ?: return mapOf("success" to false, "isRevoked" to true, "error" to "Link expired, revoked, or invalid")

        val tripId = tokenRecord.tripId
        val tripType = tokenRecord.tripType

        // First attempt: Redis Live Location Engine
        val redisLocation = RedisManager.getTripLiveLocation(tripId, tripType)

        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = if (tripType == "DELIVERY") {
                    """
                    SELECT d.id, d.status, d.pickup_location, d.dropoff_location, d.pickup_lat, d.pickup_lng, d.dropoff_lat, d.dropoff_lng,
                           COALESCE(d.distance_km, 0.0) as distance_km, COALESCE(d.service_type, 'PACKAGE_DELIVERY') as service_type,
                           c.name as customer_name,
                           COALESCE(drv.full_name, (SELECT full_name FROM drivers LIMIT 1)) as driver_name,
                           COALESCE(drv.vehicle_type, (SELECT vehicle_type FROM drivers LIMIT 1), 'Ride') as vehicle_type,
                           COALESCE(drv.vehicle_model, (SELECT vehicle_model FROM drivers LIMIT 1), '') as vehicle_model,
                           COALESCE(drv.vehicle_number, (SELECT vehicle_number FROM drivers LIMIT 1), 'GA-100-24') as vehicle_number,
                           COALESCE(drv.rating, 5.0) as driver_rating, COALESCE(drv.rating_count, 128) as driver_rating_count, drv.profile_picture as driver_photo,
                           ds.current_lat, ds.current_lng, ds.bearing, ds.last_update
                    FROM deliveries d
                    LEFT JOIN orders o ON d.order_id = o.id
                    LEFT JOIN customers c ON o.customer_id = c.id
                    LEFT JOIN drivers drv ON (d.driver_id = drv.id OR (d.driver_id IS NULL AND drv.id = (SELECT id FROM drivers ORDER BY id ASC LIMIT 1)))
                    LEFT JOIN driver_stats ds ON drv.id = ds.driver_id
                    WHERE d.id = ? OR d.order_id = ?
                    ORDER BY d.id DESC LIMIT 1
                    """.trimIndent()
                } else {
                    """
                    SELECT o.id, o.status, o.pickup_location, o.dropoff_location,
                           COALESCE(d.pickup_lat, 0.0) as pickup_lat,
                           COALESCE(d.pickup_lng, 0.0) as pickup_lng,
                           COALESCE(d.dropoff_lat, 0.0) as dropoff_lat,
                           COALESCE(d.dropoff_lng, 0.0) as dropoff_lng,
                           COALESCE(d.distance_km, 0.0) as distance_km, COALESCE(d.service_type, 'RIDE_HAILING') as service_type,
                           c.name as customer_name,
                           COALESCE(drv.full_name, (SELECT full_name FROM drivers LIMIT 1)) as driver_name,
                           COALESCE(drv.vehicle_type, (SELECT vehicle_type FROM drivers LIMIT 1), 'Ride') as vehicle_type,
                           COALESCE(drv.vehicle_model, (SELECT vehicle_model FROM drivers LIMIT 1), '') as vehicle_model,
                           COALESCE(drv.vehicle_number, (SELECT vehicle_number FROM drivers LIMIT 1), 'GA-100-24') as vehicle_number,
                           COALESCE(drv.rating, 5.0) as driver_rating, COALESCE(drv.rating_count, 128) as driver_rating_count, drv.profile_picture as driver_photo,
                           ds.current_lat, ds.current_lng, ds.bearing, ds.last_update
                    FROM orders o
                    LEFT JOIN customers c ON o.customer_id = c.id
                    LEFT JOIN deliveries d ON d.order_id = o.id
                    LEFT JOIN drivers drv ON (d.driver_id = drv.id OR (d.driver_id IS NULL AND drv.id = (SELECT id FROM drivers ORDER BY id ASC LIMIT 1)))
                    LEFT JOIN driver_stats ds ON drv.id = ds.driver_id
                    WHERE o.id = ? OR d.id = ?
                    ORDER BY o.id DESC LIMIT 1
                    """.trimIndent()
                }

                val stmt = conn.prepareStatement(sql)
                stmt.setInt(1, tripId)
                stmt.setInt(2, tripId)
                val rs = stmt.executeQuery()
                if (rs.next()) {
                    val status = rs.getString("status") ?: "IN_TRANSIT"
                    val isTerminal = status.uppercase() in listOf("DELIVERED", "COMPLETED", "CANCELLED")

                    val lat = redisLocation?.get("lat")?.toDoubleOrNull()
                        ?: rs.getDouble("current_lat").takeIf { it != 0.0 }
                        ?: rs.getDouble("pickup_lat")
                    val lng = redisLocation?.get("lng")?.toDoubleOrNull()
                        ?: rs.getDouble("current_lng").takeIf { it != 0.0 }
                        ?: rs.getDouble("pickup_lng")

                    val bearing = redisLocation?.get("bearing")?.toFloatOrNull()
                        ?: rs.getFloat("bearing")

                    val lastUpdate = redisLocation?.get("updated_at")?.toLongOrNull()
                        ?: rs.getTimestamp("last_update")?.time
                        ?: System.currentTimeMillis()

                    val isStale = !isTerminal && (System.currentTimeMillis() - lastUpdate > 60000)

                    val dist = rs.getDouble("distance_km").let { if (it > 0) it else 7.8 }
                    val etaMins = (dist * 2.5).toInt().coerceAtLeast(2)

                    val ratingVal = try { rs.getDouble("driver_rating").let { if (it <= 0) 5.0 else it } } catch (_: Exception) { 5.0 }
                    val ratingCount = try { rs.getInt("driver_rating_count").let { if (it <= 0) 128 else it } } catch (_: Exception) { 128 }
                    val photoUrl = try { rs.getString("driver_photo") } catch (_: Exception) { null }

                    val vType = rs.getString("vehicle_type") ?: "Ride"
                    val vModel = rs.getString("vehicle_model") ?: ""
                    val vNum = rs.getString("vehicle_number") ?: "GA-100-24"
                    val vehicleStr = "$vType $vModel ($vNum)".trim()

                    return mapOf(
                        "success" to true,
                        "tripId" to tripId,
                        "tripType" to tripType,
                        "customerName" to (try { rs.getString("customer_name") } catch (_: Exception) { null } ?: "Customer"),
                        "driverName" to (rs.getString("driver_name") ?: "Fameko Driver"),
                        "driverRating" to ratingVal,
                        "driverTripsCount" to ratingCount,
                        "driverPhoto" to photoUrl,
                        "vehicle" to vehicleStr,
                        "vehicleType" to vType,
                        "vehicleModel" to vModel,
                        "vehicleNumber" to vNum,
                        "lat" to (if (lat != 0.0) lat else 5.6037),
                        "lng" to (if (lng != 0.0) lng else -0.1870),
                        "pickupLat" to rs.getDouble("pickup_lat"),
                        "pickupLng" to rs.getDouble("pickup_lng"),
                        "dropoffLat" to rs.getDouble("dropoff_lat"),
                        "dropoffLng" to rs.getDouble("dropoff_lng"),
                        "bearing" to bearing,
                        "status" to status,
                        "pickupLocation" to (rs.getString("pickup_location") ?: "Pickup Spot"),
                        "dropOffLocation" to (rs.getString("dropoff_location") ?: "Dropoff Spot"),
                        "dropoffLocation" to (rs.getString("dropoff_location") ?: "Dropoff Spot"),
                        "distanceKm" to dist,
                        "etaMins" to etaMins,
                        "isStale" to isStale,
                        "isTerminal" to isTerminal,
                        "lastUpdate" to lastUpdate
                    )
                }
            }
        } catch (e: Exception) {
            println("Error in getPublicTrackingDataByToken: ${e.message}")
        }

        if (redisLocation != null) {
            val lat = redisLocation["lat"]?.toDoubleOrNull() ?: 5.6037
            val lng = redisLocation["lng"]?.toDoubleOrNull() ?: -0.1870
            val driverIdStr = redisLocation["driver_id"] ?: ""
            val dId = driverIdStr.removePrefix("DRIVER_").removePrefix("DRIVER:").toIntOrNull()
            val driverDetails = if (dId != null) getDriverDetails(dId) else null
            val driverName = driverDetails?.get("full_name")?.toString() ?: "Fameko Driver"
            val vehicle = "${driverDetails?.get("vehicle_type") ?: "Ride"} ${driverDetails?.get("vehicle_model") ?: ""} (${driverDetails?.get("vehicle_number") ?: "GA-100-24"})".trim()

            var cName = "Customer"
            var pLoc = "Pickup Spot"
            var dLoc = "Destination Spot"

            try {
                DatabaseInitializer.getDataSource().connection.use { conn ->
                    val sql = "SELECT o.pickup_location, o.dropoff_location, c.name FROM orders o LEFT JOIN customers c ON o.customer_id = c.id WHERE o.id = ? OR o.id IN (SELECT order_id FROM deliveries WHERE id = ?)"
                    val stmt = conn.prepareStatement(sql)
                    stmt.setInt(1, tripId)
                    stmt.setInt(2, tripId)
                    val rs = stmt.executeQuery()
                    if (rs.next()) {
                        pLoc = rs.getString("pickup_location") ?: pLoc
                        dLoc = rs.getString("dropoff_location") ?: dLoc
                        cName = rs.getString("name") ?: cName
                    }
                }
            } catch (_: Exception) {}

            return mapOf(
                "success" to true,
                "tripId" to tripId,
                "tripType" to tripType,
                "customerName" to cName,
                "driverName" to driverName,
                "driverRating" to 5.0,
                "driverTripsCount" to 128,
                "vehicle" to vehicle,
                "lat" to lat,
                "lng" to lng,
                "bearing" to (redisLocation["bearing"]?.toFloatOrNull() ?: 0f),
                "status" to "IN_TRANSIT",
                "pickupLocation" to pLoc,
                "dropOffLocation" to dLoc,
                "dropoffLocation" to dLoc,
                "distanceKm" to 7.8,
                "etaMins" to 19,
                "isStale" to false,
                "isTerminal" to false,
                "lastUpdate" to (redisLocation["updated_at"]?.toLongOrNull() ?: System.currentTimeMillis())
            )
        }

        return mapOf("success" to false, "isError" to true, "error" to "Trip data temporarily unavailable")
    }

    fun getPublicTrackingData(driverId: Int, deliveryId: Int): Map<String, Any?> {
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = """
                    SELECT d.id, d.status, d.pickup_location, d.dropoff_location, d.pickup_lat, d.pickup_lng, d.dropoff_lat, d.dropoff_lng,
                           drv.full_name as driver_name, drv.vehicle_type, drv.vehicle_model, drv.vehicle_number,
                           ds.current_lat, ds.current_lng, ds.bearing
                    FROM deliveries d
                    LEFT JOIN drivers drv ON d.driver_id = drv.id
                    LEFT JOIN driver_stats ds ON drv.id = ds.driver_id
                    WHERE d.id = ? OR d.order_id = ? OR (d.driver_id = ? AND d.status NOT IN ('DELIVERED', 'CANCELLED')) OR d.driver_id = ?
                    ORDER BY d.id DESC LIMIT 1
                """.trimIndent()
                val stmt = conn.prepareStatement(sql)
                stmt.setInt(1, deliveryId)
                stmt.setInt(2, deliveryId)
                stmt.setInt(3, driverId)
                stmt.setInt(4, driverId)
                val rs = stmt.executeQuery()
                if (rs.next()) {
                    val rawLat = rs.getDouble("current_lat").takeIf { it != 0.0 } ?: rs.getDouble("pickup_lat")
                    val rawLng = rs.getDouble("current_lng").takeIf { it != 0.0 } ?: rs.getDouble("pickup_lng")
                    val lat = if (rawLat != 0.0) rawLat else 5.6037
                    val lng = if (rawLng != 0.0) rawLng else -0.1870
                    return mapOf(
                        "success" to true,
                        "driverId" to driverId,
                        "deliveryId" to deliveryId,
                        "driverName" to (rs.getString("driver_name") ?: "Fameko Courier"),
                        "vehicle" to "${rs.getString("vehicle_type") ?: "Okada"} • ${rs.getString("vehicle_number") ?: ""}",
                        "lat" to lat,
                        "lng" to lng,
                        "bearing" to rs.getFloat("bearing"),
                        "status" to (rs.getString("status") ?: "Live Tracking"),
                        "pickupLocation" to (rs.getString("pickup_location") ?: "Pickup Spot"),
                        "dropOffLocation" to (rs.getString("dropoff_location") ?: "Dropoff Spot")
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return mapOf(
            "success" to true,
            "driverId" to driverId,
            "deliveryId" to deliveryId,
            "driverName" to "Fameko Courier",
            "vehicle" to "Okada Motorbike",
            "lat" to 5.6037,
            "lng" to -0.1870,
            "bearing" to 0.0f,
            "status" to "Live Tracking",
            "pickupLocation" to "Pickup Spot",
            "dropOffLocation" to "Dropoff Spot"
        )
    }

    fun getFinancialStats(month: String?, date: String?, region: String? = null): Map<String, Any> {
        val stats = mutableMapOf<String, Any>(
            "totalRevenue" to 0.0,
            "ridesRevenue" to 0.0,
            "deliveryRevenue" to 0.0,
            "dailyFees" to 0.0,
            "rentalIncome" to 0.0,
            "totalDebt" to 0.0,
            "pendingPaymentsValue" to 0.0,
            "recentTransactions" to emptyList<Map<String, Any>>(),
            "topDebtors" to emptyList<Map<String, Any>>()
        )

        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                var filter = ""
                var rentalsFilter = ""
                var paymentsFilter = ""
                val params = mutableListOf<Any>()
                val rentalsParams = mutableListOf<Any>()
                val paymentsParams = mutableListOf<Any>()

                if (!date.isNullOrBlank()) {
                    filter += " AND DATE(o.created_at) = ?"
                    rentalsFilter += " AND DATE(r.created_at) = ?"
                    paymentsFilter += " AND DATE(p.created_at) = ?"
                    params.add(date)
                    rentalsParams.add(date)
                    paymentsParams.add(date)
                } else if (!month.isNullOrBlank()) {
                    filter += " AND TO_CHAR(o.created_at, 'YYYY-MM') = ?"
                    rentalsFilter += " AND TO_CHAR(r.created_at, 'YYYY-MM') = ?"
                    paymentsFilter += " AND TO_CHAR(p.created_at, 'YYYY-MM') = ?"
                    params.add(month)
                    rentalsParams.add(month)
                    paymentsParams.add(month)
                }

                if (!region.isNullOrBlank()) {
                    paymentsFilter += " AND (dr.region = ? OR c.region = ?)"
                    paymentsParams.add(region)
                    paymentsParams.add(region)

                    rentalsFilter += " AND (c.region = ? OR fo.region = ?)"
                    rentalsParams.add(region)
                    rentalsParams.add(region)

                    filter += " AND (c.region = ? OR dr.region = ?)"
                    params.add(region)
                    params.add(region)
                }

                // Daily Fees
                val feesSql = "SELECT COALESCE(SUM(p.amount), 0) FROM payments p LEFT JOIN drivers dr ON (p.user_id = dr.id AND p.user_type = 'DRIVER') LEFT JOIN customers c ON (p.user_id = c.id AND p.user_type = 'CUSTOMER') WHERE p.payment_type = 'DAILY_FEE' AND p.status = 'SUCCESS' $paymentsFilter"
                val stmtFees = conn.prepareStatement(feesSql)
                paymentsParams.forEachIndexed { i, pVal -> stmtFees.setObject(i + 1, pVal) }
                val rsFees = stmtFees.executeQuery()
                if (rsFees.next()) stats["dailyFees"] = rsFees.getDouble(1)

                // Rental Income
                val rentalsSql = "SELECT COALESCE(SUM(r.customer_service_fee), 0) FROM rentals r JOIN customers c ON r.customer_id = c.id JOIN rental_vehicles v ON r.vehicle_id = v.id LEFT JOIN fleet_owners fo ON v.owner_id = fo.id WHERE r.status = 'COMPLETED' $rentalsFilter"
                val stmtRentals = conn.prepareStatement(rentalsSql)
                rentalsParams.forEachIndexed { i, pVal -> stmtRentals.setObject(i + 1, pVal) }
                val rsRentals = stmtRentals.executeQuery()
                if (rsRentals.next()) stats["rentalIncome"] = rsRentals.getDouble(1)

                // Rides & Delivery Revenue
                val detailedRidesSql = """
                    SELECT 
                        COALESCE(SUM(CASE WHEN LOWER(COALESCE(
                            (SELECT d.service_type FROM deliveries d WHERE d.order_id = o.id AND d.service_type IS NOT NULL ORDER BY d.id DESC LIMIT 1),
                            o.order_type,
                            'RIDE_HAILING'
                        )) IN ('package_delivery', 'package') THEN 0 ELSE o.total_amount END), 0) as rides,
                        COALESCE(SUM(CASE WHEN LOWER(COALESCE(
                            (SELECT d.service_type FROM deliveries d WHERE d.order_id = o.id AND d.service_type IS NOT NULL ORDER BY d.id DESC LIMIT 1),
                            o.order_type,
                            'RIDE_HAILING'
                        )) IN ('package_delivery', 'package') THEN o.total_amount ELSE 0 END), 0) as delivery,
                        COALESCE(SUM(o.total_amount), 0) as total
                    FROM orders o
                    LEFT JOIN customers c ON o.customer_id = c.id
                    LEFT JOIN drivers dr ON dr.id = (SELECT d.driver_id FROM deliveries d WHERE d.order_id = o.id ORDER BY d.id DESC LIMIT 1)
                    WHERE o.status = 'DELIVERED' $filter
                """.trimIndent()
                val stmtRides = conn.prepareStatement(detailedRidesSql)
                params.forEachIndexed { i, pVal -> stmtRides.setObject(i + 1, pVal) }
                val rsDetailedRides = stmtRides.executeQuery()
                
                if (rsDetailedRides.next()) {
                    stats["ridesRevenue"] = rsDetailedRides.getDouble("rides")
                    stats["deliveryRevenue"] = rsDetailedRides.getDouble("delivery")
                    stats["totalRevenue"] = (rsDetailedRides.getDouble("total")) + (stats["rentalIncome"] as Double) + (stats["dailyFees"] as Double)
                }

                // Pending Approvals Value
                val pendingSql = if (!region.isNullOrBlank()) {
                    "SELECT COALESCE(SUM(t.amount), 0) FROM wallet_topups t JOIN drivers d ON t.driver_id = d.id WHERE t.status = 'PENDING' AND d.region = ?"
                } else {
                    "SELECT COALESCE(SUM(amount), 0) FROM wallet_topups WHERE status = 'PENDING'"
                }
                val stmtPending = conn.prepareStatement(pendingSql)
                if (!region.isNullOrBlank()) stmtPending.setString(1, region)
                val rsDebt = stmtPending.executeQuery()
                if (rsDebt.next()) stats["pendingPaymentsValue"] = rsDebt.getDouble(1)
                
                // Actual Total Debt
                val debtSql = if (!region.isNullOrBlank()) {
                    "SELECT COALESCE(ABS(SUM(w.balance)), 0) FROM driver_wallets w JOIN drivers d ON w.driver_id = d.id WHERE w.balance < 0 AND d.region = ?"
                } else {
                    "SELECT COALESCE(ABS(SUM(balance)), 0) FROM driver_wallets WHERE balance < 0"
                }
                val stmtActualDebt = conn.prepareStatement(debtSql)
                if (!region.isNullOrBlank()) stmtActualDebt.setString(1, region)
                val rsActualDebt = stmtActualDebt.executeQuery()
                if (rsActualDebt.next()) stats["totalDebt"] = rsActualDebt.getDouble(1)

                // Recent Transactions
                val transactions = mutableListOf<Map<String, Any>>()
                val transSql = if (!region.isNullOrBlank()) {
                    "SELECT p.*, d.full_name as driver_name, c.name as customer_name FROM payments p LEFT JOIN drivers d ON (p.user_id = d.id AND p.user_type = 'DRIVER') LEFT JOIN customers c ON (p.user_id = c.id AND p.user_type = 'CUSTOMER') WHERE (d.region = ? OR c.region = ?) ORDER BY p.created_at DESC LIMIT 15"
                } else {
                    "SELECT p.*, d.full_name as driver_name, c.name as customer_name FROM payments p LEFT JOIN drivers d ON (p.user_id = d.id AND p.user_type = 'DRIVER') LEFT JOIN customers c ON (p.user_id = c.id AND p.user_type = 'CUSTOMER') ORDER BY p.created_at DESC LIMIT 15"
                }
                val stmtTrans = conn.prepareStatement(transSql)
                if (!region.isNullOrBlank()) {
                    stmtTrans.setString(1, region)
                    stmtTrans.setString(2, region)
                }
                val rsTrans = stmtTrans.executeQuery()
                while (rsTrans.next()) {
                    transactions.add(mapOf(
                        "driver" to (rsTrans.getString("driver_name") ?: rsTrans.getString("customer_name") ?: "System"),
                        "type" to "CREDIT",
                        "amount" to rsTrans.getDouble("amount"),
                        "desc" to (rsTrans.getString("payment_type") ?: "Payment"),
                        "date" to (rsTrans.getString("created_at") ?: "")
                    ))
                }
                stats["recentTransactions"] = transactions
                
                // Top Debtors
                val debtors = mutableListOf<Map<String, Any>>()
                val topDebtorsSql = if (!region.isNullOrBlank()) {
                    "SELECT d.full_name, d.phone, w.balance FROM driver_wallets w JOIN drivers d ON w.driver_id = d.id WHERE w.balance < 0 AND d.region = ? ORDER BY w.balance ASC LIMIT 5"
                } else {
                    "SELECT d.full_name, d.phone, w.balance FROM driver_wallets w JOIN drivers d ON w.driver_id = d.id WHERE w.balance < 0 ORDER BY w.balance ASC LIMIT 5"
                }
                val stmtTopDebtors = conn.prepareStatement(topDebtorsSql)
                if (!region.isNullOrBlank()) stmtTopDebtors.setString(1, region)
                val rsTopDebtors = stmtTopDebtors.executeQuery()
                while (rsTopDebtors.next()) {
                    debtors.add(mapOf(
                        "name" to rsTopDebtors.getString("full_name"),
                        "phone" to rsTopDebtors.getString("phone"),
                        "balance" to rsTopDebtors.getDouble("balance")
                    ))
                }
                stats["topDebtors"] = debtors
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return stats
    }

    private val ALLOWED_ROLES = setOf("SUPERADMIN", "REGIONAL_ADMIN")
    private val ALLOWED_GHANA_REGIONS = setOf(
        "Ahafo", "Ashanti", "Bono", "Bono East", "Central", "Eastern", 
        "Greater Accra", "Northern", "North East", "Oti", "Savannah", 
        "Upper East", "Upper West", "Volta", "Western", "Western North"
    )

    fun getAdminAccountByUsername(username: String): Map<String, Any>? {
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = "SELECT id, username, email, role, region, is_active FROM admins WHERE LOWER(username) = LOWER(?) LIMIT 1"
                val stmt = conn.prepareStatement(sql)
                stmt.setString(1, username.trim())
                val rs = stmt.executeQuery()
                if (rs.next()) {
                    return mapOf(
                        "id" to rs.getInt("id"),
                        "username" to rs.getString("username"),
                        "email" to (rs.getString("email") ?: ""),
                        "role" to rs.getString("role"),
                        "region" to (rs.getString("region") ?: ""),
                        "is_active" to rs.getBoolean("is_active")
                    )
                }
            }
        } catch (e: Exception) {
            println("Error fetching admin account by username: ${e.message}")
        }
        return null
    }

    fun getAllAdmins(): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.createStatement().executeQuery("SELECT id, username, email, role, region, is_active FROM admins ORDER BY id DESC")
            while (rs.next()) {
                list.add(mapOf("id" to rs.getInt("id"), "username" to rs.getString("username"), "email" to rs.getString("email"), "role" to rs.getString("role"), "region" to (rs.getString("region") ?: "Nationwide"), "is_active" to rs.getBoolean("is_active")))
            }
        }
        return list
    }

    fun getLiveLocations(): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "SELECT ds.*, d.full_name, d.vehicle_type FROM driver_stats ds JOIN drivers d ON ds.driver_id = d.id WHERE ds.is_online = true"
            val rs = conn.createStatement().executeQuery(sql)
            while (rs.next()) {
                list.add(mapOf("id" to rs.getInt("driver_id"), "name" to rs.getString("full_name"), "lat" to rs.getDouble("latitude"), "lng" to rs.getDouble("longitude"), "vehicle" to rs.getString("vehicle_type")))
            }
        }
        return list
    }

    fun loginCustomer(phone: String): Map<String, Any>? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "SELECT id, name FROM customers WHERE TRIM(phone) = ? OR TRIM(phone) = ?"
            val stmt = conn.prepareStatement(sql)
            stmt.setString(1, phone.trim())
            val altPhone = if (phone.startsWith("+")) phone.substring(1) else "+$phone"
            stmt.setString(2, altPhone)
            val rs = stmt.executeQuery()
            if (rs.next()) return mapOf("id" to rs.getInt("id"), "name" to rs.getString("name"))
        }
        return null
    }

    fun getCustomerProfile(id: Int): Map<String, Any>? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "SELECT id, name, email, phone, region, default_address, profile_picture, COALESCE(wallet_balance, 0.0) as wallet_balance, COALESCE(rewards_points, 0) as rewards_points, COALESCE(rating, 4.90) as rating FROM customers WHERE id = ?"
            val stmt = conn.prepareStatement(sql)
            stmt.setInt(1, id)
            val rs = stmt.executeQuery()
            if (rs.next()) {
                var totalRides = 0
                try {
                    val stmt2 = conn.prepareStatement("SELECT COUNT(*) FROM orders WHERE customer_id = ?")
                    stmt2.setInt(1, id)
                    val rs2 = stmt2.executeQuery()
                    if (rs2.next()) totalRides = rs2.getInt(1)
                } catch (_: Exception) {}

                return mapOf(
                    "success" to true,
                    "id" to rs.getInt("id"),
                    "name" to rs.getString("name"),
                    "email" to rs.getString("email"),
                    "phone" to rs.getString("phone"),
                    "region" to (rs.getString("region") ?: ""),
                    "address" to (rs.getString("default_address") ?: ""),
                    "profile_picture" to (rs.getString("profile_picture") ?: ""),
                    "wallet_balance" to rs.getDouble("wallet_balance"),
                    "rewards_points" to rs.getInt("rewards_points"),
                    "rating" to rs.getDouble("rating"),
                    "rides_count" to totalRides
                )
            }
        }
        return null
    }

    fun updateCustomerProfile(id: Int, name: String, email: String, phone: String, address: String, region: String, profilePicture: String?): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "UPDATE customers SET name = ?, email = ?, phone = ?, default_address = ?, region = ?, profile_picture = COALESCE(?, profile_picture) WHERE id = ?"
            val stmt = conn.prepareStatement(sql)
            stmt.setString(1, name)
            stmt.setString(2, email)
            stmt.setString(3, phone)
            stmt.setString(4, address)
            stmt.setString(5, region)
            stmt.setString(6, profilePicture)
            stmt.setInt(7, id)
            return stmt.executeUpdate() > 0
        }
    }

    fun getSavedPlaces(customerId: Int): List<SavedPlace> {
        val list = mutableListOf<SavedPlace>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "SELECT * FROM saved_places WHERE customer_id = ?"
            val stmt = conn.prepareStatement(sql)
            stmt.setInt(1, customerId)
            val rs = stmt.executeQuery()
            while (rs.next()) {
                list.add(SavedPlace(
                    id = rs.getString("id"),
                    customerId = rs.getInt("customer_id").toString(),
                    label = rs.getString("label"),
                    address = rs.getString("address"),
                    latitude = rs.getDouble("latitude"),
                    longitude = rs.getDouble("longitude")
                ))
            }
        }
        return list
    }

    fun getActiveRental(customerId: Int): Map<String, Any>? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = """
                SELECT r.*, c.name as customer_name, c.profile_picture as customer_profile_pic,
                       v.name as vehicle_name, v.image_urls as vehicle_image, v.model as vehicle_model,
                       dr.full_name as driver_name, dr.phone as driver_phone, dr.profile_picture as driver_profile_pic,
                       dr.vehicle_number as driver_plate, dr.vehicle_model as driver_model
                FROM rentals r 
                JOIN customers c ON r.customer_id = c.id
                JOIN rental_vehicles v ON r.vehicle_id = v.id
                LEFT JOIN drivers dr ON r.driver_id = dr.id
                WHERE r.customer_id = ? AND r.status IN ('PENDING', 'ASSIGNED', 'ACTIVE', 'IN_PROGRESS') 
                ORDER BY r.id DESC LIMIT 1
            """.trimIndent()
            val stmt = conn.prepareStatement(sql)
            stmt.setInt(1, customerId)
            val rs = stmt.executeQuery()
            if (rs.next()) {
                return mapOf(
                    "id" to rs.getInt("id"),
                    "customer_name" to rs.getString("customer_name"),
                    "customer_profile_pic" to (rs.getString("customer_profile_pic") ?: ""),
                    "vehicle_name" to rs.getString("vehicle_name"),
                    "vehicle_image" to (rs.getString("vehicle_image")?.split(",")?.firstOrNull() ?: ""),
                    "vehicle_model" to (rs.getString("vehicle_model") ?: ""),
                    "driver_name" to (rs.getString("driver_name") ?: ""),
                    "driver_phone" to (rs.getString("driver_phone") ?: ""),
                    "driver_profile_pic" to (rs.getString("driver_profile_pic") ?: ""),
                    "driver_plate" to (rs.getString("driver_plate") ?: ""),
                    "driver_model" to (rs.getString("driver_model") ?: ""),
                    "pickup_location" to rs.getString("pickup_location"),
                    "destination_location" to (rs.getString("destination_location") ?: ""),
                    "pickup_lat" to rs.getDouble("pickup_lat"),
                    "pickup_lng" to rs.getDouble("pickup_lng"),
                    "destination_lat" to rs.getDouble("destination_lat"),
                    "destination_lng" to rs.getDouble("destination_lng"),
                    "stops" to (rs.getString("stops") ?: ""),
                    "booking_code" to rs.getString("booking_code"),
                    "status" to rs.getString("status"),
                    "total_price" to rs.getDouble("total_price"),
                    "duration_hours" to rs.getInt("duration_hours"),
                    "trip_notes" to (rs.getString("trip_notes") ?: ""),
                    "is_unlocked" to rs.getBoolean("is_unlocked"),
                    "is_self_drive" to rs.getBoolean("is_self_drive"),
                    "vehicle_id" to rs.getInt("vehicle_id"),
                    "payment_method" to (rs.getString("payment_method") ?: "ELECTRONIC")
                )
            }
        }
        return null
    }

    fun getRentalById(id: Int): Map<String, Any>? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = """
                SELECT r.*, v.name as vehicle_name, v.image_urls as vehicle_image, v.model as vehicle_model,
                       dr.full_name as driver_name, dr.profile_picture as driver_profile_pic,
                       dr.vehicle_number as driver_plate, dr.vehicle_model as driver_model
                FROM rentals r 
                JOIN rental_vehicles v ON r.vehicle_id = v.id 
                LEFT JOIN drivers dr ON r.driver_id = dr.id
                WHERE r.id = ?
            """.trimIndent()
            val stmt = conn.prepareStatement(sql)
            stmt.setInt(1, id)
            val rs = stmt.executeQuery()
            if (rs.next()) {
                return mapOf(
                    "id" to rs.getInt("id"),
                    "vehicle_name" to rs.getString("vehicle_name"),
                    "vehicle_image" to (rs.getString("vehicle_image")?.split(",")?.firstOrNull() ?: ""),
                    "vehicle_model" to (rs.getString("vehicle_model") ?: ""),
                    "status" to rs.getString("status"),
                    "total_price" to rs.getDouble("total_price"),
                    "booking_code" to (rs.getString("booking_code") ?: ""),
                    "pickup_location" to rs.getString("pickup_location"),
                    "destination_location" to (rs.getString("destination_location") ?: ""),
                    "pickup_lat" to rs.getDouble("pickup_lat"),
                    "pickup_lng" to rs.getDouble("pickup_lng"),
                    "destination_lat" to rs.getDouble("destination_lat"),
                    "destination_lng" to rs.getDouble("destination_lng"),
                    "stops" to (rs.getString("stops") ?: ""),
                    "trip_notes" to (rs.getString("trip_notes") ?: ""),
                    "start_time" to (rs.getString("start_time") ?: ""),
                    "created_at" to (rs.getString("created_at") ?: ""),
                    "is_self_drive" to rs.getBoolean("is_self_drive"),
                    "vehicle_id" to rs.getInt("vehicle_id"),
                    "payment_method" to (rs.getString("payment_method") ?: "ELECTRONIC"),
                    "duration_hours" to rs.getInt("duration_hours"),
                    "driver_name" to (rs.getString("driver_name") ?: ""),
                    "driver_profile_pic" to (rs.getString("driver_profile_pic") ?: ""),
                    "driver_plate" to (rs.getString("driver_plate") ?: ""),
                    "driver_model" to (rs.getString("driver_model") ?: "")
                )
            }
        }
        return null
    }

    fun getRentalHistory(customerId: Int): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = """
                SELECT r.*, v.name as vehicle_name, v.image_urls as vehicle_image, v.model as vehicle_model,
                       dr.full_name as driver_name, dr.profile_picture as driver_profile_pic,
                       dr.vehicle_number as driver_plate, dr.vehicle_model as driver_model
                FROM rentals r 
                JOIN rental_vehicles v ON r.vehicle_id = v.id 
                LEFT JOIN drivers dr ON r.driver_id = dr.id
                WHERE r.customer_id = ? ORDER BY r.id DESC
            """.trimIndent()
            val stmt = conn.prepareStatement(sql)
            stmt.setInt(1, customerId)
            val rs = stmt.executeQuery()
            while (rs.next()) {
                list.add(mapOf(
                    "id" to rs.getInt("id"),
                    "vehicle_name" to rs.getString("vehicle_name"),
                    "vehicle_image" to (rs.getString("vehicle_image")?.split(",")?.firstOrNull() ?: ""),
                    "vehicle_model" to (rs.getString("vehicle_model") ?: ""),
                    "status" to rs.getString("status"),
                    "total_price" to rs.getDouble("total_price"),
                    "booking_code" to (rs.getString("booking_code") ?: ""),
                    "pickup_location" to rs.getString("pickup_location"),
                    "destination_location" to (rs.getString("destination_location") ?: ""),
                    "pickup_lat" to rs.getDouble("pickup_lat"),
                    "pickup_lng" to rs.getDouble("pickup_lng"),
                    "destination_lat" to rs.getDouble("destination_lat"),
                    "destination_lng" to rs.getDouble("destination_lng"),
                    "stops" to (rs.getString("stops") ?: ""),
                    "trip_notes" to (rs.getString("trip_notes") ?: ""),
                    "start_time" to (rs.getString("start_time") ?: ""),
                    "created_at" to (rs.getString("created_at") ?: ""),
                    "is_self_drive" to rs.getBoolean("is_self_drive"),
                    "vehicle_id" to rs.getInt("vehicle_id"),
                    "payment_method" to (rs.getString("payment_method") ?: "ELECTRONIC"),
                    "duration_hours" to rs.getInt("duration_hours"),
                    "driver_name" to (rs.getString("driver_name") ?: ""),
                    "driver_profile_pic" to (rs.getString("driver_profile_pic") ?: ""),
                    "driver_plate" to (rs.getString("driver_plate") ?: ""),
                    "driver_model" to (rs.getString("driver_model") ?: "")
                ))
            }
        }
        return list
    }

    fun getCustomerTrips(customerId: Int): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = """
                SELECT o.id, o.pickup_location, o.dropoff_location, o.total_amount as fare, 
                       o.status, o.created_at, d.pickup_lat, d.pickup_lng, d.dropoff_lat, d.dropoff_lng,
                       dr.full_name as driver_name, dr.profile_picture as driver_profile_pic,
                       dr.vehicle_number as driver_plate, dr.vehicle_model as driver_model
                FROM orders o
                LEFT JOIN deliveries d ON o.id = d.order_id
                LEFT JOIN drivers dr ON d.driver_id = dr.id
                WHERE o.customer_id = ?
                ORDER BY o.id DESC
            """.trimIndent()
            val stmt = conn.prepareStatement(sql)
            stmt.setInt(1, customerId)
            val rs = stmt.executeQuery()
            while (rs.next()) {
                list.add(mapOf(
                    "id" to rs.getInt("id"),
                    "pickup" to (rs.getString("pickup_location") ?: ""),
                    "dropoff" to (rs.getString("dropoff_location") ?: ""),
                    "fare" to rs.getDouble("fare"),
                    "status" to (rs.getString("status") ?: "UNKNOWN"),
                    "created_at" to rs.getTimestamp("created_at").toString(),
                    "dropoff_lat" to rs.getDouble("dropoff_lat"),
                    "dropoff_lng" to rs.getDouble("dropoff_lng"),
                    "driver_name" to (rs.getString("driver_name") ?: ""),
                    "driver_profile_pic" to (rs.getString("driver_profile_pic") ?: ""),
                    "driver_plate" to (rs.getString("driver_plate") ?: ""),
                    "driver_model" to (rs.getString("driver_model") ?: "")
                ))
            }
        }
        return list
    }

    fun addSavedPlace(req: SavedPlace): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "INSERT INTO saved_places (id, customer_id, label, address, latitude, longitude) VALUES (?, ?, ?, ?, ?, ?)"
            val stmt = conn.prepareStatement(sql)
            stmt.setString(1, req.id)
            stmt.setInt(2, req.customerId.toInt())
            stmt.setString(3, req.label)
            stmt.setString(4, req.address)
            stmt.setDouble(5, req.latitude)
            stmt.setDouble(6, req.longitude)
            return stmt.executeUpdate() > 0
        }
    }

    fun updateSavedPlace(id: String, req: SavedPlace): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "UPDATE saved_places SET label = ?, address = ?, latitude = ?, longitude = ? WHERE id = ?"
            val stmt = conn.prepareStatement(sql)
            stmt.setString(1, req.label)
            stmt.setString(2, req.address)
            stmt.setDouble(3, req.latitude)
            stmt.setDouble(4, req.longitude)
            stmt.setString(5, id)
            return stmt.executeUpdate() > 0
        }
    }

    fun updateFleetOwnerProfile(id: Int, name: String, email: String, phone: String, companyName: String, regNumber: String, region: String): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "UPDATE fleet_owners SET full_name = ?, email = ?, phone = ?, company_name = ?, registration_number = ?, region = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?"
            val stmt = conn.prepareStatement(sql)
            stmt.setString(1, name)
            stmt.setString(2, email)
            stmt.setString(3, phone)
            stmt.setString(4, companyName)
            stmt.setString(5, regNumber)
            stmt.setString(6, region)
            stmt.setInt(7, id)
            return stmt.executeUpdate() > 0
        }
    }

    fun updateDriverProfile(id: Int, name: String, email: String, phone: String, region: String, vehicleType: String? = null, vehicleNumber: String? = null, vehicleModel: String? = null, companyName: String? = null): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "UPDATE drivers SET full_name = ?, email = ?, phone = ?, region = ?, vehicle_type = COALESCE(NULLIF(?, ''), vehicle_type), vehicle_number = COALESCE(NULLIF(?, ''), vehicle_number), vehicle_model = COALESCE(NULLIF(?, ''), vehicle_model), company_name = COALESCE(NULLIF(?, ''), company_name), updated_at = CURRENT_TIMESTAMP WHERE id = ?"
            val stmt = conn.prepareStatement(sql)
            stmt.setString(1, name)
            stmt.setString(2, email)
            stmt.setString(3, phone)
            stmt.setString(4, region)
            stmt.setString(5, vehicleType ?: "")
            stmt.setString(6, vehicleNumber ?: "")
            stmt.setString(7, vehicleModel ?: "")
            stmt.setString(8, companyName ?: "")
            stmt.setInt(9, id)
            return stmt.executeUpdate() > 0
        }
    }

    fun deleteSavedPlace(id: String): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "DELETE FROM saved_places WHERE id = ?"
            val stmt = conn.prepareStatement(sql)
            stmt.setString(1, id)
            return stmt.executeUpdate() > 0
        }
    }

    fun getDriverProfileByPrefixedId(prefixedId: String, role: String? = null): Map<String, Any>? {
        if (prefixedId.startsWith("OWNER:")) {
            val numericId = prefixedId.removePrefix("OWNER:").toIntOrNull() ?: return null
            return getFleetOwnerProfile(numericId)
        }
        if (prefixedId.startsWith("DRIVER:")) {
            val numericId = prefixedId.removePrefix("DRIVER:").toIntOrNull() ?: return null
            return getDriverProfile(numericId, "DRIVER")
        }
        val numericId = prefixedId.toIntOrNull() ?: return null
        return getDriverProfile(numericId, role)
    }

    fun getFleetOwnerProfile(id: Int): Map<String, Any>? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sqlOwner = "SELECT id, full_name, email, phone, region, profile_picture, id_front_image, id_back_image, business_certificate, status, company_name, registration_number FROM fleet_owners WHERE id = ?"
            val stmtOwner = conn.prepareStatement(sqlOwner)
            stmtOwner.setInt(1, id)
            val rsOwner = stmtOwner.executeQuery()
            if (rsOwner.next()) {
                var fleetCount = 0
                var activeRentalsCount = 0
                var totalEarnings = 0.0
                try {
                    val stmtCount = conn.prepareStatement("SELECT COUNT(*) FROM rental_vehicles WHERE owner_id = ?")
                    stmtCount.setInt(1, id)
                    val rsCount = stmtCount.executeQuery()
                    if (rsCount.next()) fleetCount = rsCount.getInt(1)

                    val stmtActive = conn.prepareStatement("SELECT COUNT(*) FROM rentals r JOIN rental_vehicles v ON r.vehicle_id = v.id WHERE v.owner_id = ? AND r.status = 'ACTIVE'")
                    stmtActive.setInt(1, id)
                    val rsActive = stmtActive.executeQuery()
                    if (rsActive.next()) activeRentalsCount = rsActive.getInt(1)

                    val stmtEarn = conn.prepareStatement("SELECT COALESCE(SUM(r.total_price), 0.0) FROM rentals r JOIN rental_vehicles v ON r.vehicle_id = v.id WHERE v.owner_id = ? AND r.payment_status = 'COMPLETED'")
                    stmtEarn.setInt(1, id)
                    val rsEarn = stmtEarn.executeQuery()
                    if (rsEarn.next()) totalEarnings = rsEarn.getDouble(1)
                } catch (_: Exception) {}

                val fullName = rsOwner.getString("full_name") ?: ""
                val dbCompany = rsOwner.getString("company_name")
                val companyName = if (!dbCompany.isNullOrBlank()) dbCompany else if (fullName.isNotBlank()) "$fullName's Fleet" else ""

                return mapOf(
                    "success" to true,
                    "id" to rsOwner.getInt("id"),
                    "name" to fullName,
                    "email" to (rsOwner.getString("email") ?: ""),
                    "phone" to (rsOwner.getString("phone") ?: ""),
                    "region" to (rsOwner.getString("region") ?: ""),
                    "profile_picture" to (rsOwner.getString("profile_picture") ?: ""),
                    "id_front_image" to (rsOwner.getString("id_front_image") ?: ""),
                    "id_back_image" to (rsOwner.getString("id_back_image") ?: ""),
                    "business_certificate" to (rsOwner.getString("business_certificate") ?: ""),
                    "vehicle_type" to "Fleet",
                    "status" to (rsOwner.getString("status") ?: "APPROVED"),
                    "user_role" to "OWNER",
                    "company_name" to companyName,
                    "registration_number" to (rsOwner.getString("registration_number") ?: ""),
                    "fleet_count" to fleetCount,
                    "active_rentals_count" to activeRentalsCount,
                    "total_earnings" to totalEarnings
                )
            }
        }
        return null
    }

    fun getDriverProfile(id: Int, role: String? = null): Map<String, Any>? {
        if (role?.uppercase() == "OWNER") {
            return getFleetOwnerProfile(id)
        }

        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "SELECT id, full_name, email, phone, region, profile_picture, license_image, id_front_image, id_back_image, insurance_cert, roadworthy_cert, vehicle_image, vehicle_type, vehicle_number, vehicle_model, status, COALESCE(user_role, 'DRIVER') as user_role, company_name, registration_number FROM drivers WHERE id = ?"
            val stmt = conn.prepareStatement(sql)
            stmt.setInt(1, id)
            val rs = stmt.executeQuery()
            if (rs.next()) {
                val dbRole = rs.getString("user_role") ?: "DRIVER"
                val fullName = rs.getString("full_name") ?: ""
                var email = rs.getString("email") ?: ""
                var phone = rs.getString("phone") ?: ""

                if (email.isBlank() && phone.contains("@")) {
                    email = phone
                    phone = ""
                }

                val dbCompany = rs.getString("company_name")
                val companyName = if (!dbCompany.isNullOrBlank()) dbCompany else if (fullName.isNotBlank()) "$fullName's Fleet" else ""

                var fleetCount = 0
                if (dbRole == "OWNER" || dbRole == "BOTH") {
                    try {
                        val countSql = "SELECT COUNT(*) FROM rental_vehicles WHERE owner_id = ?"
                        val stmtCount = conn.prepareStatement(countSql)
                        stmtCount.setInt(1, id)
                        val rsCount = stmtCount.executeQuery()
                        if (rsCount.next()) fleetCount = rsCount.getInt(1)
                    } catch (_: Exception) {}
                }

                return mapOf(
                    "success" to true,
                    "id" to rs.getInt("id"),
                    "name" to fullName,
                    "email" to email,
                    "phone" to phone,
                    "region" to (rs.getString("region") ?: ""),
                    "profile_picture" to (rs.getString("profile_picture") ?: ""),
                    "license_image" to (rs.getString("license_image") ?: ""),
                    "id_front_image" to (rs.getString("id_front_image") ?: ""),
                    "id_back_image" to (rs.getString("id_back_image") ?: ""),
                    "insurance_cert" to (rs.getString("insurance_cert") ?: ""),
                    "roadworthy_cert" to (rs.getString("roadworthy_cert") ?: ""),
                    "vehicle_image" to (rs.getString("vehicle_image") ?: ""),
                    "vehicle_type" to (rs.getString("vehicle_type") ?: "Car"),
                    "vehicle_number" to (rs.getString("vehicle_number") ?: ""),
                    "vehicle_model" to (rs.getString("vehicle_model") ?: ""),
                    "status" to (rs.getString("status") ?: "APPROVED"),
                    "user_role" to dbRole,
                    "company_name" to companyName,
                    "registration_number" to (rs.getString("registration_number") ?: ""),
                    "fleet_count" to fleetCount
                )
            }
        }
        return null
    }

    fun submitRating(driverId: Int, rating: Float): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = """
                UPDATE drivers SET 
                    rating = CASE 
                        WHEN rating_count = 0 OR rating_count IS NULL THEN ?
                        ELSE ((rating * rating_count) + ?) / (rating_count + 1)
                    END,
                    rating_count = COALESCE(rating_count, 0) + 1
                WHERE id = ?
            """.trimIndent()
            val stmt = conn.prepareStatement(sql)
            val rVal = rating.toDouble().coerceIn(1.0, 5.0)
            stmt.setDouble(1, rVal)
            stmt.setDouble(2, rVal)
            stmt.setInt(3, driverId)
            return stmt.executeUpdate() > 0
        }
    }

    fun acceptDelivery(driverId: Int, deliveryId: Int): AuthResponse {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            conn.autoCommit = false
            try {
                val rsDriver = conn.prepareStatement("SELECT vehicle_category, vehicle_type, status FROM drivers WHERE id = ?").apply { setInt(1, driverId) }.executeQuery()
                if (!rsDriver.next() || rsDriver.getString("status") != "APPROVED") {
                    conn.rollback()
                    return AuthResponse(false, "Driver is not active or approved", null, null)
                }
                val driverCat = rsDriver.getString("vehicle_category") ?: "Economy"

                val rs = conn.prepareStatement("""
                    SELECT d.status, d.order_id, d.service_type, COALESCE(o.requested_vehicle_type, d.service_type) as req_type 
                    FROM deliveries d 
                    JOIN orders o ON d.order_id = o.id 
                    WHERE d.id = ? FOR UPDATE
                """.trimIndent()).apply { setInt(1, deliveryId) }.executeQuery()

                if (rs.next() && rs.getString("status") == "PENDING") {
                    val orderId = rs.getInt("order_id")
                    val reqType = rs.getString("req_type") ?: rs.getString("service_type") ?: "Economy"

                    if (reqType.contains("Comfort", ignoreCase = true) && !driverCat.contains("Comfort", ignoreCase = true)) {
                        conn.rollback()
                        return AuthResponse(false, "Economy drivers are not eligible to accept Comfort requests.", null, null)
                    }

                    conn.prepareStatement("UPDATE deliveries SET driver_id = ?, status = 'ASSIGNED' WHERE id = ?").apply {
                        setInt(1, driverId)
                        setInt(2, deliveryId)
                        executeUpdate()
                    }
                    
                    conn.prepareStatement("UPDATE orders SET status = 'ASSIGNED' WHERE id = ?").apply {
                        setInt(1, orderId)
                        executeUpdate()
                    }
                    
                    conn.commit()
                    return AuthResponse(true, "Delivery accepted successfully", orderId.toString(), null)
                } else {
                    conn.rollback()
                    return AuthResponse(false, "Delivery no longer available", null, null)
                }
            } catch (e: Exception) {
                conn.rollback()
                return AuthResponse(false, "Error: ${e.localizedMessage}", null, null)
            }
        }
    }

    fun getDriverDeliveries(driverId: Int): List<Delivery> {
        val list = mutableListOf<Delivery>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = """
                SELECT d.*, c.id as customer_id, c.name as customer_name, c.phone as customer_phone, c.profile_picture as customer_profile_pic, o.total_amount as total_fare
                FROM deliveries d
                JOIN orders o ON d.order_id = o.id
                JOIN customers c ON o.customer_id = c.id
                WHERE d.driver_id = ? AND d.status NOT IN ('DELIVERED', 'CANCELLED')
            """.trimIndent()
            val stmt = conn.prepareStatement(sql)
            stmt.setInt(1, driverId)
            val rs = stmt.executeQuery()
            while (rs.next()) {
                val stRaw = (rs.getString("service_type") ?: "RIDE_HAILING").uppercase()
                val parsedServiceType = when {
                    stRaw.contains("PACKAGE") || stRaw.contains("DELIVERY") -> ServiceType.PACKAGE_DELIVERY
                    stRaw.contains("RENTAL") -> ServiceType.RENTAL
                    else -> ServiceType.RIDE_HAILING
                }

                list.add(Delivery(
                    id = rs.getInt("id").toString(),
                    orderId = rs.getInt("order_id"),
                    driverId = rs.getInt("driver_id").toString(),
                    pickupLocation = rs.getString("pickup_location"),
                    dropOffLocation = rs.getString("dropoff_location"),
                    pickupLat = rs.getDouble("pickup_lat"),
                    pickupLng = rs.getDouble("pickup_lng"),
                    dropOffLat = rs.getDouble("dropoff_lat"),
                    dropOffLng = rs.getDouble("dropoff_lng"),
                    status = DeliveryStatus.valueOf(rs.getString("status").uppercase()),
                    distanceKm = rs.getDouble("distance_km"),
                    estimatedEarnings = rs.getDouble("estimated_earnings"),
                    customerId = rs.getInt("customer_id"),
                    pickupEtaMin = 5.0,
                    customerName = rs.getString("customer_name"),
                    customerPhone = rs.getString("customer_phone"),
                    customerProfilePic = rs.getString("customer_profile_pic"),
                    totalFare = rs.getDouble("total_fare"),
                    serviceType = parsedServiceType,
                    packageCategory = try { rs.getString("package_category") } catch (_: Exception) { null },
                    packageNotes = try { rs.getString("package_notes") } catch (_: Exception) { null },
                    recipientName = try { rs.getString("recipient_name") } catch (_: Exception) { null },
                    recipientPhone = try { rs.getString("recipient_phone") } catch (_: Exception) { null },
                    isFragile = try { rs.getBoolean("is_fragile") } catch (_: Exception) { false }
                ))
            }
        }
        return list
    }

    fun getDriverDeliveryHistory(driverId: Int): List<Delivery> {
        val list = mutableListOf<Delivery>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = """
                SELECT d.*, c.id as customer_id, c.name as customer_name, c.phone as customer_phone, c.profile_picture as customer_profile_pic, o.total_amount as total_fare
                FROM deliveries d
                JOIN orders o ON d.order_id = o.id
                JOIN customers c ON o.customer_id = c.id
                WHERE d.driver_id = ? AND d.status IN ('DELIVERED', 'CANCELLED')
                ORDER BY d.id DESC
            """.trimIndent()
            val stmt = conn.prepareStatement(sql)
            stmt.setInt(1, driverId)
            val rs = stmt.executeQuery()
            while (rs.next()) {
                val stRaw = (rs.getString("service_type") ?: "RIDE_HAILING").uppercase()
                val parsedServiceType = when {
                    stRaw.contains("PACKAGE") || stRaw.contains("DELIVERY") -> ServiceType.PACKAGE_DELIVERY
                    stRaw.contains("RENTAL") -> ServiceType.RENTAL
                    else -> ServiceType.RIDE_HAILING
                }

                list.add(Delivery(
                    id = rs.getInt("id").toString(),
                    orderId = rs.getInt("order_id"),
                    driverId = rs.getInt("driver_id").toString(),
                    pickupLocation = rs.getString("pickup_location"),
                    dropOffLocation = rs.getString("dropoff_location"),
                    pickupLat = rs.getDouble("pickup_lat"),
                    pickupLng = rs.getDouble("pickup_lng"),
                    dropOffLat = rs.getDouble("dropoff_lat"),
                    dropOffLng = rs.getDouble("dropoff_lng"),
                    status = DeliveryStatus.valueOf(rs.getString("status").uppercase()),
                    distanceKm = rs.getDouble("distance_km"),
                    estimatedEarnings = rs.getDouble("estimated_earnings"),
                    customerId = rs.getInt("customer_id"),
                    pickupEtaMin = 5.0,
                    customerName = rs.getString("customer_name"),
                    customerPhone = rs.getString("customer_phone"),
                    customerProfilePic = rs.getString("customer_profile_pic"),
                    totalFare = rs.getDouble("total_fare"),
                    serviceType = parsedServiceType,
                    packageCategory = try { rs.getString("package_category") } catch (_: Exception) { null },
                    packageNotes = try { rs.getString("package_notes") } catch (_: Exception) { null },
                    recipientName = try { rs.getString("recipient_name") } catch (_: Exception) { null },
                    recipientPhone = try { rs.getString("recipient_phone") } catch (_: Exception) { null },
                    isFragile = try { rs.getBoolean("is_fragile") } catch (_: Exception) { false }
                ))
            }
        }
        return list
    }

    fun getDriverRentals(prefixedId: String, role: String? = null): List<Map<String, Any>> {
        val isOwner = prefixedId.startsWith("OWNER:") || role?.uppercase() in listOf("OWNER", "FLEET_OWNER")
        val isDriver = prefixedId.startsWith("DRIVER:") || role?.uppercase() == "DRIVER"
        val numericId = prefixedId.removePrefix("DRIVER:").removePrefix("OWNER:").toIntOrNull() ?: return emptyList()
        return getDriverRentalsImpl(numericId, isOwner = isOwner, isDriver = isDriver)
    }

    fun getDriverRentals(driverId: Int): List<Map<String, Any>> {
        return getDriverRentalsImpl(driverId, isOwner = false, isDriver = true)
    }

    private fun getDriverRentalsImpl(id: Int, isOwner: Boolean, isDriver: Boolean): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        val config = getPricingConfig()
        val ownerCommRate = if (config.rentalOwnerCommissionPercent > 0) config.rentalOwnerCommissionPercent else 7.5

        DatabaseInitializer.getDataSource().connection.use { conn ->
            val actualIsOwner = when {
                isOwner -> true
                isDriver -> false
                else -> {
                    val foCheck = conn.prepareStatement("SELECT 1 FROM fleet_owners WHERE id = ?").apply { setInt(1, id) }.executeQuery()
                    foCheck.next()
                }
            }

            val sql = if (actualIsOwner) {
                """
                SELECT r.*, c.name as customer_name, c.phone as customer_phone, c.profile_picture as customer_profile_pic,
                       v.name as vehicle_name, v.vehicle_number as plate_number, v.vehicle_type, v.daily_rate, v.image_urls,
                       v.seats, v.transmission, v.fuel_type
                FROM rentals r 
                JOIN customers c ON r.customer_id = c.id 
                JOIN rental_vehicles v ON r.vehicle_id = v.id 
                WHERE v.owner_id = ? OR r.fleet_owner_id = ?
                ORDER BY r.id DESC
                """.trimIndent()
            } else {
                """
                SELECT r.*, c.name as customer_name, c.phone as customer_phone, c.profile_picture as customer_profile_pic,
                       v.name as vehicle_name, v.vehicle_number as plate_number, v.vehicle_type, v.daily_rate, v.image_urls,
                       v.seats, v.transmission, v.fuel_type
                FROM rentals r 
                JOIN customers c ON r.customer_id = c.id 
                JOIN rental_vehicles v ON r.vehicle_id = v.id 
                WHERE r.driver_id = ?
                ORDER BY r.id DESC
                """.trimIndent()
            }

            val stmt = conn.prepareStatement(sql)
            stmt.setInt(1, id)
            if (actualIsOwner) {
                stmt.setInt(2, id)
            }
            val rs = stmt.executeQuery()
            while (rs.next()) {
                val codeStr = rs.getString("booking_code") ?: "FMK-${rs.getInt("id")}"
                val renterStr = rs.getString("customer_name") ?: "Customer"
                val vehicleStr = rs.getString("vehicle_name") ?: "Vehicle"
                val priceVal = rs.getDouble("total_price")
                val basePrice = try { rs.getDouble("base_price").let { if (it > 0) it else priceVal } } catch (e: Exception) { priceVal }
                val dbOwnerComm = try { rs.getDouble("owner_commission_amount") } catch (e: Exception) { 0.0 }
                val feeVal = if (dbOwnerComm > 0) dbOwnerComm else (basePrice * (ownerCommRate / 100.0))
                val dbOwnerEarnings = try { rs.getDouble("owner_earnings") } catch (e: Exception) { 0.0 }
                val netVal = if (dbOwnerEarnings > 0) dbOwnerEarnings else (basePrice - feeVal)
                val dbGuestFee = try { rs.getDouble("customer_service_fee") } catch (e: Exception) { 0.0 }

                val isSelfDrive = rs.getBoolean("is_self_drive")
                val imgStr = (rs.getString("image_urls") ?: "").split(",").firstOrNull { it.isNotBlank() } ?: ""

                list.add(mapOf(
                    "id" to rs.getInt("id"),
                    "code" to codeStr,
                    "booking_code" to codeStr,
                    "renter_name" to renterStr,
                    "customer_name" to renterStr,
                    "phone" to (rs.getString("customer_phone") ?: ""),
                    "customer_phone" to (rs.getString("customer_phone") ?: ""),
                    "initials" to (if (renterStr.isNotBlank() && renterStr.length >= 2) renterStr.take(2).uppercase() else "C"),
                    "customer_profile_pic" to (rs.getString("customer_profile_pic") ?: ""),
                    "avatar_url" to (rs.getString("customer_profile_pic") ?: ""),
                    "vehicle_name" to vehicleStr,
                    "plate_number" to (rs.getString("plate_number") ?: ""),
                    "vehicle_type" to (rs.getString("vehicle_type") ?: "Car"),
                    "daily_rate" to rs.getDouble("daily_rate"),
                    "status" to (rs.getString("status") ?: "PENDING"),
                    "total_price" to priceVal,
                    "total_amount" to priceVal,
                    "expected_amount" to priceVal,
                    "cash_to_collect" to priceVal,
                    "base_price" to basePrice,
                    "gross" to priceVal,
                    "fee" to feeVal,
                    "owner_commission_amount" to feeVal,
                    "net" to netVal,
                    "owner_earnings" to netVal,
                    "customer_service_fee" to dbGuestFee,
                    "owner_commission_percent" to ownerCommRate,
                    "rental_commission_percent" to config.rentalCommissionPercent,
                    "pickup_location" to (rs.getString("pickup_location") ?: ""),
                    "destination_location" to (rs.getString("destination_location") ?: ""),
                    "dates" to (rs.getString("start_time") ?: ""),
                    "rental_dates" to (rs.getString("start_time") ?: ""),
                    "duration" to "${(rs.getInt("duration_hours") / 24).coerceAtLeast(1)} Days",
                    "duration_hours" to rs.getInt("duration_hours"),
                    "drive_type" to (if (isSelfDrive) "Self-drive" else "Chauffeur"),
                    "is_self_drive" to isSelfDrive,
                    "payment_method" to (rs.getString("payment_method") ?: "ELECTRONIC"),
                    "payment_status" to (rs.getString("payment_status") ?: "PENDING"),
                    "handover_verification_code" to (rs.getString("handover_verification_code") ?: ""),
                    "image_url" to imgStr,
                    "vehicle_image" to imgStr
                ))
            }
        }
        return list
    }

    fun verifyRentalBooking(rentalId: Int, code: String): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT booking_code, payment_status FROM rentals WHERE id = ?").apply { setInt(1, rentalId) }.executeQuery()
            if (rs.next()) {
                val dbCode = rs.getString("booking_code")
                val pStatus = (rs.getString("payment_status") ?: "PENDING").uppercase()
                if (dbCode == code && pStatus == "PAID") {
                    updateRentalStatus(rentalId, "ACTIVE")
                    return true
                }
            }
        }
        return false
    }

    fun updateDeliveryStatus(deliveryId: Int, status: String): Pair<Int, Double>? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT order_id, driver_id, estimated_earnings, status FROM deliveries WHERE id = ?").apply { setInt(1, deliveryId) }.executeQuery()
            if (rs.next()) {
                val orderId = rs.getInt(1)
                val driverId = rs.getInt(2)
                val earnings = rs.getDouble(3)
                val currentDbStatus = rs.getString(4) ?: ""
                val isAlreadyCompleted = currentDbStatus.equals("DELIVERED", ignoreCase = true) || currentDbStatus.equals("COMPLETED", ignoreCase = true)
                
                conn.prepareStatement("UPDATE deliveries SET status = ? WHERE id = ?").apply { setString(1, status); setInt(2, deliveryId); executeUpdate() }
                conn.prepareStatement("UPDATE orders SET status = ? WHERE id = ?").apply { setString(1, status); setInt(2, orderId); executeUpdate() }
                
                if ((status == "DELIVERED" || status == "COMPLETED") && driverId != 0 && !isAlreadyCompleted) {
                    val rsCust = conn.prepareStatement("SELECT customer_id FROM orders WHERE id = ?").apply { setInt(1, orderId) }.executeQuery()
                    if (rsCust.next()) {
                        val custId = rsCust.getInt(1)
                        recordCompletedRideAndMilestone(custId, orderId)
                    }

                    // Record in Redis for temporary 24h today's tracking
                    RedisManager.recordDriverEarningsToday(driverId.toString(), earnings)

                    val statsSql = """
                        INSERT INTO driver_stats (driver_id, earnings_today, total_earnings, completed_today, total_deliveries)
                        VALUES (?, ?, ?, 1, 1)
                        ON CONFLICT (driver_id) DO UPDATE SET
                            total_earnings = driver_stats.total_earnings + EXCLUDED.total_earnings,
                            total_deliveries = driver_stats.total_deliveries + 1,
                            updated_at = CURRENT_TIMESTAMP
                    """.trimIndent()
                    conn.prepareStatement(statsSql).apply {
                        setInt(1, driverId)
                        setDouble(2, earnings)
                        setDouble(3, earnings)
                        executeUpdate()
                    }
                }
                return orderId to earnings
            }
        }
        return null
    }

    fun getWalletBalance(driverId: Int): Double {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT total_earnings FROM driver_stats WHERE driver_id = ?").apply { setInt(1, driverId) }.executeQuery()
            return if (rs.next()) rs.getDouble(1) else 0.0
        }
    }

    fun getWalletTransactions(driverId: Int): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT * FROM payments WHERE user_id = ? AND user_type = 'DRIVER' ORDER BY created_at DESC").apply { setInt(1, driverId) }.executeQuery()
            while (rs.next()) {
                list.add(mapOf(
                    "amount" to rs.getDouble("amount"),
                    "type" to rs.getString("payment_type"),
                    "reference" to rs.getString("reference"),
                    "status" to rs.getString("status"),
                    "created_at" to rs.getTimestamp("created_at").toString()
                ))
            }
        }
        return list
    }

    fun requestWalletTopup(driverId: Int, amount: Double, reference: String, type: String): Int? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "INSERT INTO wallet_topups (driver_id, amount, reference_code, payment_type, status) VALUES (?, ?, ?, ?, 'PENDING') RETURNING id"
            val stmt = conn.prepareStatement(sql)
            stmt.setInt(1, driverId)
            stmt.setDouble(2, amount)
            stmt.setString(3, reference)
            stmt.setString(4, type)
            val rs = stmt.executeQuery()
            return if (rs.next()) rs.getInt(1) else null
        }
    }

    fun getTopupHistory(driverId: Int): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT * FROM wallet_topups WHERE driver_id = ? ORDER BY created_at DESC").apply { setInt(1, driverId) }.executeQuery()
            while (rs.next()) {
                list.add(mapOf(
                    "id" to rs.getInt("id"),
                    "amount" to rs.getDouble("amount"),
                    "reference" to rs.getString("reference_code"),
                    "status" to rs.getString("status"),
                    "payment_type" to (rs.getString("payment_type") ?: "TOPUP"),
                    "created_at" to rs.getTimestamp("created_at").toString()
                ))
            }
        }
        return list
    }

    fun saveSimulationRun(name: String, params: Any, result: Any) {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "INSERT INTO simulation_runs (scenario_name, parameters, results) VALUES (?, ?, ?)"
            conn.prepareStatement(sql).apply {
                setString(1, name)
                setString(2, com.google.gson.Gson().toJson(params))
                setString(3, com.google.gson.Gson().toJson(result))
                executeUpdate()
            }
        }
    }

    fun getMovementHistory(limit: Int = 1000, regionFilter: String? = null): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = if (!regionFilter.isNullOrBlank()) {
                "SELECT m.* FROM movement_logs m LEFT JOIN drivers d ON m.entity_id = d.id AND m.entity_type = 'DRIVER' WHERE (d.region = ? OR m.entity_type = 'CUSTOMER') ORDER BY m.created_at DESC LIMIT ?"
            } else {
                "SELECT * FROM movement_logs ORDER BY created_at DESC LIMIT ?"
            }
            val stmt = conn.prepareStatement(sql)
            if (!regionFilter.isNullOrBlank()) {
                stmt.setString(1, regionFilter)
                stmt.setInt(2, limit)
            } else {
                stmt.setInt(1, limit)
            }
            val rs = stmt.executeQuery()
            while (rs.next()) {
                list.add(mapOf(
                    "id" to rs.getInt("id"),
                    "entity_id" to rs.getInt("entity_id"),
                    "entity_type" to rs.getString("entity_type"),
                    "lat" to rs.getDouble("latitude"),
                    "lng" to rs.getDouble("longitude"),
                    "created_at" to rs.getString("created_at")
                ))
            }
        }
        return list
    }

    fun getAnalyticsReport(regionFilter: String? = null): Map<String, Any> {
        val stats = mutableMapOf<String, Any>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rsCount = conn.createStatement().executeQuery("SELECT COUNT(*) FROM movement_logs")
            if (rsCount.next()) stats["totalLogs"] = rsCount.getInt(1)

            val rsHours = conn.createStatement().executeQuery(
                "SELECT EXTRACT(HOUR FROM created_at) as hour, COUNT(*) as count FROM movement_logs GROUP BY hour ORDER BY hour ASC"
            )
            val busyHours = mutableListOf<Map<String, Any>>()
            while (rsHours.next()) {
                busyHours.add(mapOf("hour" to rsHours.getInt("hour"), "count" to rsHours.getInt("count")))
            }
            stats["busyHours"] = busyHours

            val rsRev = conn.createStatement().executeQuery("""
                SELECT DATE(created_at) as date, COALESCE(SUM(amount), 0.0) as total 
                FROM payments 
                WHERE status IN ('COMPLETED', 'SUCCESS', 'PAID') 
                  AND created_at >= CURRENT_DATE - INTERVAL '7 days' 
                GROUP BY DATE(created_at) ORDER BY DATE(created_at) ASC
            """.trimIndent())
            val revenueTrend = mutableListOf<Map<String, Any>>()
            while (rsRev.next()) {
                revenueTrend.add(mapOf("date" to rsRev.getString("date"), "total" to rsRev.getDouble("total")))
            }
            stats["revenueTrend"] = revenueTrend

            val rsDist = conn.createStatement().executeQuery("SELECT entity_type, COUNT(DISTINCT entity_id) as count FROM movement_logs GROUP BY entity_type")
            val distribution = mutableMapOf<String, Int>()
            while (rsDist.next()) {
                distribution[rsDist.getString("entity_type")] = rsDist.getInt("count")
            }
            stats["distribution"] = distribution
        }

        val opStats = getOperationalStats(regionFilter)
        val totalRides = opStats["totalRides"] as? Int ?: 0
        val totalDeliveries = opStats["totalDeliveries"] as? Int ?: 0
        val activeRides = opStats["activeRides"] as? Int ?: 0
        val activeDeliveries = opStats["activeDeliveries"] as? Int ?: 0
        val completedRides = opStats["completedRides"] as? Int ?: 0
        val completedDeliveries = opStats["completedDeliveries"] as? Int ?: 0
        val cancelledRides = opStats["cancelledRides"] as? Int ?: 0
        val cancelledDeliveries = opStats["cancelledDeliveries"] as? Int ?: 0

        stats["rideDemand"] = totalRides
        stats["deliveryDemand"] = totalDeliveries
        stats["activeRides"] = activeRides
        stats["activeDeliveries"] = activeDeliveries
        stats["completedRides"] = completedRides
        stats["completedDeliveries"] = completedDeliveries
        stats["cancelledRides"] = cancelledRides
        stats["cancelledDeliveries"] = cancelledDeliveries
        stats["combinedTotalJobs"] = totalRides + totalDeliveries
        stats["combinedActiveJobs"] = activeRides + activeDeliveries
        stats["combinedCompletedJobs"] = completedRides + completedDeliveries
        stats["combinedCancelledJobs"] = cancelledRides + cancelledDeliveries

        return stats
    }

    fun getDriverForSos(driverId: Int): Map<String, String>? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT full_name, phone, vehicle_number, vehicle_model FROM drivers WHERE id = ?").apply { setInt(1, driverId) }.executeQuery()
            if (rs.next()) {
                return mapOf(
                    "name" to rs.getString(1),
                    "phone" to rs.getString(2),
                    "plate" to rs.getString(3),
                    "model" to rs.getString(4)
                )
            }
        }
        return null
    }

    fun updateFcmToken(userId: Int, type: String, token: String) {
        val table = if (type == "customer") "customers" else "drivers"
        DatabaseInitializer.getDataSource().connection.use { conn ->
            conn.prepareStatement("UPDATE $table SET fcm_token = ? WHERE id = ?").apply {
                setString(1, token); setInt(2, userId); executeUpdate()
            }
        }
    }

    fun loginCustomer(phone: String, password: String): AuthResponse {
        val cleanInput = phone.trim().lowercase()
        val digitsOnly = phone.filter { it.isDigit() }
        val last9Digits = if (digitsOnly.length >= 9) digitsOnly.takeLast(9) else "NON_MATCHABLE_DUMMY"

        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "SELECT id, name, password, COALESCE(is_active, true) as is_active FROM customers WHERE RIGHT(REPLACE(REPLACE(REPLACE(phone, ' ', ''), '-', ''), '+', ''), 9) = ? OR LOWER(TRIM(email)) = ? OR TRIM(phone) = ?"
            val stmt = conn.prepareStatement(sql)
            stmt.setString(1, last9Digits)
            stmt.setString(2, cleanInput)
            stmt.setString(3, phone.trim())

            val rs = stmt.executeQuery()
            if (rs.next()) {
                val isActive = rs.getBoolean("is_active")
                if (!isActive) {
                    return AuthResponse(false, "Account is suspended or terminated", null, null)
                }
                val dbPass = rs.getString("password")
                val customerId = rs.getInt("id")
                
                var isMatch = false
                var needsMigration = false
                
                if (dbPass == "GOOGLE_AUTH") {
                    isMatch = true
                } else if (dbPass != null) {
                    try {
                        isMatch = BCrypt.checkpw(password, dbPass)
                    } catch (e: Throwable) {
                        if (dbPass == password) {
                            isMatch = true
                            needsMigration = true
                        }
                    }
                }

                if (isMatch) {
                    if (needsMigration) {
                        val hashed = BCrypt.hashpw(password, BCrypt.gensalt())
                        conn.prepareStatement("UPDATE customers SET password = ? WHERE id = ?").apply {
                            setString(1, hashed)
                            setInt(2, customerId)
                            executeUpdate()
                        }
                    }
                    return AuthResponse(true, "Success", customerId.toString(), rs.getString("name"))
                } else {
                    return AuthResponse(false, "Invalid password", null, null)
                }
            } else {
                // Check if account belongs to a driver or fleet owner
                try {
                    val driverSql = "SELECT full_name, COALESCE(user_role, 'DRIVER') as user_role FROM drivers WHERE RIGHT(REPLACE(REPLACE(REPLACE(phone, ' ', ''), '-', ''), '+', ''), 9) = ? OR LOWER(TRIM(email)) = ?"
                    val stmtDriver = conn.prepareStatement(driverSql)
                    stmtDriver.setString(1, last9Digits)
                    stmtDriver.setString(2, cleanInput)
                    val rsDriver = stmtDriver.executeQuery()
                    if (rsDriver.next()) {
                        val role = rsDriver.getString("user_role") ?: "DRIVER"
                        val roleLabel = if (role == "OWNER" || role == "BOTH") "Fleet Owner" else "Driver"
                        return AuthResponse(false, "This account is registered as a $roleLabel. Please log in using the Fameko Driver app.", null, null)
                    }

                    val fleetSql = "SELECT full_name FROM fleet_owners WHERE RIGHT(REPLACE(REPLACE(REPLACE(phone, ' ', ''), '-', ''), '+', ''), 9) = ? OR LOWER(TRIM(email)) = ?"
                    val stmtFleet = conn.prepareStatement(fleetSql)
                    stmtFleet.setString(1, last9Digits)
                    stmtFleet.setString(2, cleanInput)
                    val rsFleet = stmtFleet.executeQuery()
                    if (rsFleet.next()) {
                        return AuthResponse(false, "This account is registered as a Fleet Owner. Please log in using the Fameko Driver app.", null, null)
                    }
                } catch (_: Exception) {}

                return AuthResponse(false, "Customer account not found with this phone number or email", null, null)
            }
        }
    }

    fun syncCustomerWithFirebase(email: String, firebaseUid: String): Map<String, Any>? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            // Use LOWER() for case-insensitive email matching
            val selectSql = "SELECT id, name, firebase_uid FROM customers WHERE LOWER(email) = LOWER(?)"
            val selectStmt = conn.prepareStatement(selectSql)
            selectStmt.setString(1, email.trim())
            val rs = selectStmt.executeQuery()
            if (rs.next()) {
                val dbUid = rs.getString("firebase_uid")
                if (dbUid == null) {
                    conn.prepareStatement("UPDATE customers SET firebase_uid = ? WHERE id = ?").apply {
                        setString(1, firebaseUid)
                        setInt(2, rs.getInt("id"))
                        executeUpdate()
                    }
                }
                return mapOf("id" to rs.getInt("id"), "name" to rs.getString("name"))
            }
        }
        return null
    }

    fun registerCustomer(req: CustomerRegisterRequest): Int? {
        val phone = normalizePhone(req.phone)
        val email = req.email.trim().lowercase()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            if (phone.isNotBlank()) {
                val pCheck = conn.prepareStatement("SELECT id FROM customers WHERE phone = ?")
                pCheck.setString(1, phone)
                val pRs = pCheck.executeQuery()
                if (pRs.next()) {
                    throw IllegalArgumentException("Phone number $phone is already registered. Please log in.")
                }
            }
            if (email.isNotBlank()) {
                val eCheck = conn.prepareStatement("SELECT id FROM customers WHERE email = ?")
                eCheck.setString(1, email)
                val eRs = eCheck.executeQuery()
                if (eRs.next()) {
                    throw IllegalArgumentException("Email address $email is already registered. Please log in.")
                }
            }
            val sql = "INSERT INTO customers (name, email, phone, default_address, password, region, profile_picture, firebase_uid) VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id"
            val stmt = conn.prepareStatement(sql)
            stmt.setString(1, req.name.trim())
            stmt.setString(2, email)
            stmt.setString(3, phone)
            stmt.setString(4, req.address.trim())
            val hashedPassword = if (req.password.trim() == "GOOGLE_AUTH") "GOOGLE_AUTH" else BCrypt.hashpw(req.password.trim(), BCrypt.gensalt())
            stmt.setString(5, hashedPassword)
            stmt.setString(6, req.region ?: "")
            stmt.setString(7, req.profilePicture ?: "")
            stmt.setString(8, req.firebaseUid)
            val rs = stmt.executeQuery()
            if (rs.next()) return rs.getInt(1)
        }
        return null
    }

    fun getCustomerEmail(id: Int): String? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT email FROM customers WHERE id = ?").apply { setInt(1, id) }.executeQuery()
            if (rs.next()) return rs.getString(1)
        }
        return null
    }

    fun createOrder(req: OrderCreateRequest, pin: String): Pair<Int, Int>? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            conn.autoCommit = false
            try {
                val isScheduled = !req.scheduledTime.isNullOrBlank()
                val initialStatus = if (isScheduled) "SCHEDULED" else "PENDING"
                val origFare = req.originalFare ?: req.estimatedFare
                val discType = req.discountType ?: "NONE"
                val discPercent = req.discountPercent ?: 0
                val discAmount = req.discountAmount ?: 0.0
                
                val orderSql = "INSERT INTO orders (customer_id, total_amount, original_fare, discount_type, discount_percent, discount_amount, status, pickup_location, dropoff_location, verification_pin, scheduled_time, recipient_name, recipient_phone, package_category, package_weight_size, is_fragile, package_notes, order_type) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id"
                val orderStmt = conn.prepareStatement(orderSql)
                orderStmt.setInt(1, req.customerId.toInt())
                orderStmt.setDouble(2, req.estimatedFare)
                orderStmt.setDouble(3, origFare)
                orderStmt.setString(4, discType)
                orderStmt.setInt(5, discPercent)
                orderStmt.setDouble(6, discAmount)
                orderStmt.setString(7, initialStatus)
                orderStmt.setString(8, req.pickupLocation)
                orderStmt.setString(9, req.dropOffLocation)
                orderStmt.setString(10, pin)
                
                if (isScheduled) {
                    try {
                        val formatted = req.scheduledTime!!.replace("T", " ")
                        val finalTime = if (formatted.length == 16) "$formatted:00" else formatted
                        orderStmt.setTimestamp(11, Timestamp.valueOf(finalTime))
                    } catch (e: Exception) {
                        orderStmt.setNull(11, java.sql.Types.TIMESTAMP)
                    }
                } else {
                    orderStmt.setNull(11, java.sql.Types.TIMESTAMP)
                }

                orderStmt.setString(12, req.recipientName)
                orderStmt.setString(13, req.recipientPhone)
                orderStmt.setString(14, req.packageCategory)
                orderStmt.setString(15, req.packageWeightSize)
                orderStmt.setBoolean(16, req.isFragile)
                orderStmt.setString(17, req.packageNotes)
                orderStmt.setString(18, req.serviceType.name)
                
                val rs = orderStmt.executeQuery()
                if (rs.next()) {
                    val orderId = rs.getInt(1)
                    
                    val requestedCategory = req.requestedVehicleType ?: "Economy"
                    var commissionPercent = 15.0 // Default
                    
                    val catSql = "SELECT driver_commission_percent FROM ride_categories WHERE service_id = ?"
                    conn.prepareStatement(catSql).apply {
                        setString(1, requestedCategory)
                        val rsCat = executeQuery()
                        if (rsCat.next()) {
                            commissionPercent = rsCat.getDouble(1)
                        }
                    }
                    val finalCustomerPayable = req.estimatedFare
                    val driverEarnings = finalCustomerPayable * (1.0 - (commissionPercent / 100.0))

                    val deliverySql = "INSERT INTO deliveries (order_id, pickup_location, dropoff_location, status, service_type, estimated_earnings, pickup_lat, pickup_lng, dropoff_lat, dropoff_lng, distance_km, original_fare, discount_type, discount_percent, discount_amount) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id"
                    val delStmt = conn.prepareStatement(deliverySql)
                    delStmt.setInt(1, orderId)
                    delStmt.setString(2, req.pickupLocation)
                    delStmt.setString(3, req.dropOffLocation)
                    delStmt.setString(4, initialStatus)
                    delStmt.setString(5, req.requestedVehicleType ?: req.serviceType.name)
                    delStmt.setDouble(6, driverEarnings) 
                    delStmt.setDouble(7, req.pickupLat)
                    delStmt.setDouble(8, req.pickupLng)
                    delStmt.setDouble(9, req.dropOffLat)
                    delStmt.setDouble(10, req.dropOffLng)
                    delStmt.setDouble(11, req.distanceKm)
                    delStmt.setDouble(12, origFare)
                    delStmt.setString(13, discType)
                    delStmt.setInt(14, discPercent)
                    delStmt.setDouble(15, discAmount)
                    delStmt.setDouble(9, req.dropOffLat)
                    delStmt.setDouble(10, req.dropOffLng)
                    delStmt.setDouble(11, req.distanceKm)
                    
                    val rsDel = delStmt.executeQuery()
                    if (rsDel.next()) {
                        val deliveryId = rsDel.getInt(1)
                        conn.commit()
                        return orderId to deliveryId
                    }
                }
                conn.rollback()
            } catch (e: Exception) {
                conn.rollback()
                throw e
            }
        }
        return null
    }

    fun syncVehicleAvailabilityStatus(conn: java.sql.Connection, vehicleId: Int): Pair<String, Boolean> {
        var currentStatus = "AVAILABLE"
        var currentIsAvail = true

        conn.prepareStatement("SELECT status, is_available FROM rental_vehicles WHERE id = ?").use { stmt ->
            stmt.setInt(1, vehicleId)
            stmt.executeQuery().use { rs ->
                if (rs.next()) {
                    currentStatus = (rs.getString("status") ?: "AVAILABLE").uppercase()
                    currentIsAvail = rs.getBoolean("is_available")
                } else {
                    return "AVAILABLE" to true
                }
            }
        }

        if (currentStatus == "MAINTENANCE" || currentStatus == "INACTIVE") {
            if (currentIsAvail) {
                conn.prepareStatement("UPDATE rental_vehicles SET is_available = false WHERE id = ?").use { stmt ->
                    stmt.setInt(1, vehicleId)
                    stmt.executeUpdate()
                }
            }
            return currentStatus to false
        }

        var newStatus = "AVAILABLE"
        var newIsAvail = true

        val sql = """
            SELECT status FROM rentals 
            WHERE vehicle_id = ? AND status IN ('PENDING_OWNER_APPROVAL', 'APPROVED_AWAITING_PAYMENT', 'BOOKED', 'PAID', 'PENDING', 'ACTIVE', 'ASSIGNED', 'IN_PROGRESS', 'RETURN_PENDING') 
            ORDER BY CASE 
                WHEN status IN ('ACTIVE', 'ASSIGNED', 'IN_PROGRESS', 'RETURN_PENDING') THEN 1 
                WHEN status IN ('APPROVED_AWAITING_PAYMENT', 'BOOKED', 'PAID', 'PENDING_OWNER_APPROVAL', 'PENDING') THEN 2 
                ELSE 3 
            END ASC, id DESC LIMIT 1
        """.trimIndent()

        conn.prepareStatement(sql).use { stmt ->
            stmt.setInt(1, vehicleId)
            stmt.executeQuery().use { rs ->
                if (rs.next()) {
                    val rStatus = (rs.getString("status") ?: "").uppercase()
                    when (rStatus) {
                        "ACTIVE", "ASSIGNED", "IN_PROGRESS", "RETURN_PENDING" -> {
                            newStatus = "RENTED"
                            newIsAvail = false
                        }
                        "APPROVED_AWAITING_PAYMENT", "BOOKED", "PAID", "PENDING_OWNER_APPROVAL", "PENDING" -> {
                            newStatus = "BOOKED"
                            newIsAvail = false
                        }
                    }
                }
            }
        }

        if (newStatus != currentStatus || newIsAvail != currentIsAvail) {
            conn.prepareStatement("UPDATE rental_vehicles SET status = ?, is_available = ? WHERE id = ?").use { stmt ->
                stmt.setString(1, newStatus)
                stmt.setBoolean(2, newIsAvail)
                stmt.setInt(3, vehicleId)
                stmt.executeUpdate()
            }
        }

        return newStatus to newIsAvail
    }

    fun bookRental(req: RentalBookRequest, bookingCode: String): Int? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            conn.autoCommit = false
            try {
                conn.prepareStatement("SELECT id, status, is_available FROM rental_vehicles WHERE id = ? FOR UPDATE").use { stmt ->
                    stmt.setInt(1, req.vehicleId)
                    stmt.executeQuery()
                }

                val (vStatus, vIsAvail) = syncVehicleAvailabilityStatus(conn, req.vehicleId)
                if (!vIsAvail || vStatus == "MAINTENANCE" || vStatus == "INACTIVE" || vStatus == "RENTED") {
                    conn.rollback()
                    throw IllegalStateException("Sorry, this vehicle is no longer available for the selected rental period.")
                }

                val countStmt = conn.prepareStatement("""
                    SELECT COUNT(*) FROM rentals 
                    WHERE vehicle_id = ? AND status IN ('PENDING_OWNER_APPROVAL', 'APPROVED_AWAITING_PAYMENT', 'BOOKED', 'PAID', 'PENDING', 'ACTIVE', 'ASSIGNED', 'IN_PROGRESS', 'RETURN_PENDING')
                """.trimIndent())
                countStmt.setInt(1, req.vehicleId)
                val countRs = countStmt.executeQuery()
                if (countRs.next() && countRs.getInt(1) > 0) {
                    conn.rollback()
                    throw IllegalStateException("Sorry, this vehicle is no longer available for the selected rental period.")
                }

                val config = getPricingConfig()
                val guestFeePercent = config.rentalCustomerServiceFeePercent
                val ownerCommPercent = config.rentalOwnerCommissionPercent
                
                val days = max(1, req.durationHours / 24)
                val dailyRate = req.totalPrice / (days + (guestFeePercent / 100.0))
                
                val basePrice = days * dailyRate
                val guestFee = req.totalPrice - basePrice
                val ownerCommAmount = basePrice * (ownerCommPercent / 100.0)
                val ownerEarnings = basePrice - ownerCommAmount

                val sql = """
                    INSERT INTO rentals (
                        customer_id, vehicle_id, pickup_location, pickup_lat, pickup_lng, 
                        duration_hours, total_price, base_price, customer_service_fee, 
                        owner_commission_amount, owner_earnings, start_time, trip_notes, 
                        stops, booking_code, is_self_drive, status, payment_status, payment_method
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING_OWNER_APPROVAL', 'PENDING', 'CASH') RETURNING id
                """.trimIndent()
                
                val stmt = conn.prepareStatement(sql)
                stmt.setInt(1, req.customerId)
                stmt.setInt(2, req.vehicleId)
                stmt.setString(3, req.pickupLocation)
                stmt.setDouble(4, req.pickupLat)
                stmt.setDouble(5, req.pickupLng)
                stmt.setInt(6, req.durationHours)
                stmt.setDouble(7, req.totalPrice)
                stmt.setDouble(8, basePrice)
                stmt.setDouble(9, guestFee)
                stmt.setDouble(10, ownerCommAmount)
                stmt.setDouble(11, ownerEarnings)
                
                val startTimeStr = req.startTime
                if (!startTimeStr.isNullOrBlank() && startTimeStr != "Select Date") {
                    try {
                        val formatted = if (startTimeStr.length == 10) "$startTimeStr 00:00:00" else startTimeStr.replace("T", " ")
                        stmt.setTimestamp(12, Timestamp.valueOf(formatted))
                    } catch (e: Exception) {
                        stmt.setNull(12, java.sql.Types.TIMESTAMP)
                    }
                } else {
                    stmt.setNull(12, java.sql.Types.TIMESTAMP)
                }
                
                stmt.setString(13, req.tripNotes ?: "")
                stmt.setString(14, req.stops ?: "")
                stmt.setString(15, bookingCode)
                stmt.setBoolean(16, req.isSelfDrive)
                
                val rs = stmt.executeQuery()
                var newRentalId: Int? = null
                if (rs.next()) {
                    newRentalId = rs.getInt(1)
                }

                if (newRentalId != null) {
                    conn.prepareStatement("UPDATE rental_vehicles SET status = 'BOOKED', is_available = false WHERE id = ?").use { uStmt ->
                        uStmt.setInt(1, req.vehicleId)
                        uStmt.executeUpdate()
                    }
                    conn.commit()
                    return newRentalId
                } else {
                    conn.rollback()
                    return null
                }
            } catch (e: Exception) {
                conn.rollback()
                throw e
            }
        }
    }

    fun approveRental(rentalId: Int, ownerId: Int): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            conn.autoCommit = false
            try {
                val stmt = conn.prepareStatement("""
                    UPDATE rentals 
                    SET status = 'APPROVED_AWAITING_PAYMENT', approved_at = CURRENT_TIMESTAMP 
                    WHERE id = ? AND status IN ('PENDING_OWNER_APPROVAL', 'PENDING')
                """.trimIndent())
                stmt.setInt(1, rentalId)
                val updated = stmt.executeUpdate()
                
                if (updated > 0) {
                    val vStmt = conn.prepareStatement("SELECT vehicle_id FROM rentals WHERE id = ?")
                    vStmt.setInt(1, rentalId)
                    val rs = vStmt.executeQuery()
                    if (rs.next()) {
                        val vId = rs.getInt("vehicle_id")
                        conn.prepareStatement("UPDATE rental_vehicles SET status = 'BOOKED', is_available = false WHERE id = ?").use {
                            it.setInt(1, vId)
                            it.executeUpdate()
                        }
                    }
                    conn.commit()
                    return true
                }
                conn.rollback()
                return false
            } catch (e: Exception) {
                conn.rollback()
                return false
            }
        }
    }

    fun rejectRental(rentalId: Int, ownerId: Int): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            conn.autoCommit = false
            try {
                val stmt = conn.prepareStatement("UPDATE rentals SET status = 'REJECTED' WHERE id = ?")
                stmt.setInt(1, rentalId)
                val updated = stmt.executeUpdate()
                if (updated > 0) {
                    val vStmt = conn.prepareStatement("SELECT vehicle_id FROM rentals WHERE id = ?")
                    vStmt.setInt(1, rentalId)
                    val rs = vStmt.executeQuery()
                    if (rs.next()) {
                        val vId = rs.getInt("vehicle_id")
                        syncVehicleAvailabilityStatus(conn, vId)
                    }
                    conn.commit()
                    cleanupCustomerRentalLicence(rentalId)
                    return true
                }
                conn.rollback()
                return false
            } catch (e: Exception) {
                conn.rollback()
                return false
            }
        }
    }

    fun recordCashPayment(rentalId: Int, ownerId: Int, amount: Double): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            conn.autoCommit = false
            try {
                val stmt = conn.prepareStatement("""
                    UPDATE rentals 
                    SET payment_status = 'PAID', status = 'BOOKED', cash_recorded_at = CURRENT_TIMESTAMP, cash_recorded_by = ? 
                    WHERE id = ? AND payment_status != 'PAID'
                """.trimIndent())
                stmt.setInt(1, ownerId)
                stmt.setInt(2, rentalId)
                val updated = stmt.executeUpdate()
                if (updated > 0) {
                    val vStmt = conn.prepareStatement("SELECT vehicle_id FROM rentals WHERE id = ?")
                    vStmt.setInt(1, rentalId)
                    val rs = vStmt.executeQuery()
                    if (rs.next()) {
                        val vId = rs.getInt("vehicle_id")
                        conn.prepareStatement("UPDATE rental_vehicles SET status = 'BOOKED', is_available = false WHERE id = ?").use {
                            it.setInt(1, vId)
                            it.executeUpdate()
                        }
                    }
                    conn.commit()
                    return true
                }
                conn.rollback()
                return false
            } catch (e: Exception) {
                conn.rollback()
                return false
            }
        }
    }

    fun requestRentalReturn(rentalId: Int, customerId: Int): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val stmt = conn.prepareStatement("""
                UPDATE rentals 
                SET status = 'RETURN_PENDING', return_requested_at = CURRENT_TIMESTAMP 
                WHERE id = ? AND customer_id = ? AND status IN ('ACTIVE', 'ASSIGNED', 'IN_PROGRESS')
            """.trimIndent())
            stmt.setInt(1, rentalId)
            stmt.setInt(2, customerId)
            return stmt.executeUpdate() > 0
        }
    }

    fun confirmVehicleReturn(rentalId: Int, ownerId: Int, postReturnStatus: String): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            conn.autoCommit = false
            try {
                val stmt = conn.prepareStatement("""
                    UPDATE rentals 
                    SET status = 'COMPLETED', returned_at = CURRENT_TIMESTAMP, returned_confirmed_by = ?, post_return_vehicle_status = ? 
                    WHERE id = ? AND status IN ('RETURN_PENDING', 'ACTIVE', 'ASSIGNED', 'IN_PROGRESS')
                """.trimIndent())
                stmt.setInt(1, ownerId)
                stmt.setString(2, postReturnStatus.uppercase())
                stmt.setInt(3, rentalId)
                val updated = stmt.executeUpdate()
                
                if (updated > 0) {
                    val vStmt = conn.prepareStatement("SELECT vehicle_id FROM rentals WHERE id = ?")
                    vStmt.setInt(1, rentalId)
                    val rs = vStmt.executeQuery()
                    if (rs.next()) {
                        val vId = rs.getInt("vehicle_id")
                        val nextStatus = if (postReturnStatus.uppercase() == "MAINTENANCE") "MAINTENANCE" else "AVAILABLE"
                        val nextAvail = (nextStatus == "AVAILABLE")
                        conn.prepareStatement("UPDATE rental_vehicles SET status = ?, is_available = ? WHERE id = ?").use {
                            it.setString(1, nextStatus)
                            it.setBoolean(2, nextAvail)
                            it.setInt(3, vId)
                            it.executeUpdate()
                        }
                        syncVehicleAvailabilityStatus(conn, vId)
                    }
                    conn.commit()
                    cleanupCustomerRentalLicence(rentalId)
                    return true
                }
                conn.rollback()
                return false
            } catch (e: Exception) {
                conn.rollback()
                return false
            }
        }
    }

    fun getCustomerIdForRental(rentalId: Int): Int? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT customer_id FROM rentals WHERE id = ?").apply { setInt(1, rentalId) }.executeQuery()
            if (rs.next()) return rs.getInt(1)
        }
        return null
    }

    fun getDriverEmail(id: Int): String? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT email FROM drivers WHERE id = ?").apply { setInt(1, id) }.executeQuery()
            if (rs.next()) return rs.getString(1)
        }
        return null
    }

    fun initializePaystackPayment(email: String, amountGHS: Double, reference: String): Pair<String?, String?>? {
        try {
            val settings = getSystemSettings()
            val mode = settings["paystack_mode"] as? String ?: "TEST"
            val secret = if (mode == "LIVE") settings["paystack_live_secret"] as? String else settings["paystack_test_secret"] as? String
            
            if (secret.isNullOrBlank()) {
                println("Paystack Error: No secret key found for $mode mode")
                return null
            }

            val url = URL("https://api.paystack.co/transaction/initialize")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Authorization", "Bearer $secret")
            conn.setRequestProperty("Content-Type", "application/json")
            conn.doOutput = true

            val body = JsonObject().apply {
                addProperty("email", email)
                addProperty("amount", (amountGHS * 100).toInt())
                addProperty("reference", reference)
                val baseUrl = System.getenv("BASE_URL") ?: "http://localhost:8080"
                addProperty("callback_url", "$baseUrl/payment-success")
            }

            OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
            
            if (conn.responseCode == 200) {
                val response = JsonParser.parseString(conn.inputStream.bufferedReader().readText()).asJsonObject
                val data = response.getAsJsonObject("data")
                return Pair(data.get("authorization_url").asString, data.get("access_code").asString)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    fun loginFleetOwner(email: String, password: String): AuthResponse {
        val cleanEmail = email.trim().lowercase()
        val rawInput = email.trim()
        val digitsOnly = email.filter { it.isDigit() }
        val last9Digits = if (digitsOnly.length >= 9) digitsOnly.takeLast(9) else "NON_MATCHABLE_DUMMY"

        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sqlOwner = "SELECT id, full_name, email, phone, status, profile_picture, password, company_name FROM fleet_owners WHERE LOWER(TRIM(email)) = ? OR RIGHT(REPLACE(REPLACE(REPLACE(phone, ' ', ''), '-', ''), '+', ''), 9) = ? OR TRIM(phone) = ?"
            val stmtOwner = conn.prepareStatement(sqlOwner)
            stmtOwner.setString(1, cleanEmail)
            stmtOwner.setString(2, last9Digits)
            stmtOwner.setString(3, rawInput)

            val rsOwner = stmtOwner.executeQuery()
            if (rsOwner.next()) {
                val dbPass = rsOwner.getString("password")
                val ownerId = rsOwner.getInt("id")

                var isMatch = false
                var needsMigration = false

                if (dbPass == "GOOGLE_AUTH") {
                    isMatch = true
                } else if (dbPass != null) {
                    try {
                        isMatch = BCrypt.checkpw(password, dbPass)
                    } catch (e: Throwable) {
                        if (dbPass == password) {
                            isMatch = true
                            needsMigration = true
                        }
                    }
                }

                if (isMatch) {
                    if (needsMigration) {
                        val hashed = BCrypt.hashpw(password, BCrypt.gensalt())
                        conn.prepareStatement("UPDATE fleet_owners SET password = ? WHERE id = ?").apply {
                            setString(1, hashed)
                            setInt(2, ownerId)
                            executeUpdate()
                        }
                    }
                    val name = rsOwner.getString("full_name") ?: ""
                    val company = rsOwner.getString("company_name")
                    val dbEmail = rsOwner.getString("email") ?: ""
                    val dbPhone = rsOwner.getString("phone") ?: ""
                    return AuthResponse(
                        success = true,
                        message = "Success",
                        user_id = "OWNER:$ownerId",
                        name = name,
                        email = dbEmail,
                        phone = dbPhone,
                        status = rsOwner.getString("status") ?: "APPROVED",
                        profile_picture = rsOwner.getString("profile_picture"),
                        user_role = "OWNER",
                        company_name = company
                    )
                } else {
                    return AuthResponse(false, "Invalid password", null, null)
                }
            } else {
                return AuthResponse(false, "Fleet Owner account not found with this email or phone", null, null)
            }
        }
    }

    fun loginDriver(email: String, password: String, role: String = "DRIVER"): AuthResponse {
        if (role.uppercase() == "OWNER") {
            return loginFleetOwner(email, password)
        }

        val cleanEmail = email.trim().lowercase()
        val rawInput = email.trim()
        val digitsOnly = email.filter { it.isDigit() }
        val last9Digits = if (digitsOnly.length >= 9) digitsOnly.takeLast(9) else "NON_MATCHABLE_DUMMY"

        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "SELECT id, full_name, email, phone, status, profile_picture, user_role, company_name, vehicle_type, password FROM drivers WHERE LOWER(TRIM(email)) = ? OR RIGHT(REPLACE(REPLACE(REPLACE(phone, ' ', ''), '-', ''), '+', ''), 9) = ? OR TRIM(phone) = ?"
            val stmt = conn.prepareStatement(sql)
            stmt.setString(1, cleanEmail)
            stmt.setString(2, last9Digits)
            stmt.setString(3, rawInput)

            val rs = stmt.executeQuery()
            if (rs.next()) {
                val dbPass = rs.getString("password")
                val driverId = rs.getInt("id")

                var isMatch = false
                var needsMigration = false

                if (dbPass == "GOOGLE_AUTH") {
                    isMatch = true
                } else if (dbPass != null) {
                    try {
                        isMatch = BCrypt.checkpw(password, dbPass)
                    } catch (e: Throwable) {
                        if (dbPass == password) {
                            isMatch = true
                            needsMigration = true
                        }
                    }
                }

                if (isMatch) {
                    if (needsMigration) {
                        val hashed = BCrypt.hashpw(password, BCrypt.gensalt())
                        conn.prepareStatement("UPDATE drivers SET password = ? WHERE id = ?").apply {
                            setString(1, hashed)
                            setInt(2, driverId)
                            executeUpdate()
                        }
                    }
                    val name = rs.getString("full_name") ?: ""
                    val dbRole = rs.getString("user_role") ?: "DRIVER"
                    val company = rs.getString("company_name")
                    val dbEmail = rs.getString("email") ?: ""
                    val dbPhone = rs.getString("phone") ?: ""
                    return AuthResponse(
                        success = true, 
                        message = "Success", 
                        user_id = "DRIVER:$driverId", 
                        name = name, 
                        email = dbEmail,
                        phone = dbPhone,
                        status = rs.getString("status") ?: "APPROVED", 
                        profile_picture = rs.getString("profile_picture"),
                        user_role = dbRole,
                        company_name = company,
                        vehicle_type = rs.getString("vehicle_type")
                    )
                } else {
                    return AuthResponse(false, "Invalid password", null, null)
                }
            } else {
                return AuthResponse(false, "Driver account not found with this email or phone", null, null)
            }
        }
    }

    fun validateAdmin(userOrEmail: String, pass: String): AdminPrincipal? {
        val cleanIdentifier = userOrEmail.trim()
        if (cleanIdentifier.isBlank() || pass.isBlank()) return null

        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "SELECT id, username, role, region, can_view_analytics, password FROM admins WHERE (LOWER(email) = LOWER(?) OR LOWER(username) = LOWER(?)) AND is_active = true"
            val stmt = conn.prepareStatement(sql)
            stmt.setString(1, cleanIdentifier)
            stmt.setString(2, cleanIdentifier)
            val rs = stmt.executeQuery()
            if (rs.next()) {
                val dbPass = rs.getString("password")
                val adminId = rs.getInt("id")
                
                var isMatch = false
                var needsMigration = false
                
                if (dbPass != null) {
                    try {
                        isMatch = BCrypt.checkpw(pass, dbPass)
                    } catch (e: Throwable) {
                        if (dbPass == pass) {
                            isMatch = true
                            needsMigration = true
                        }
                    }
                }

                if (isMatch) {
                    if (needsMigration) {
                        val hashed = BCrypt.hashpw(pass, BCrypt.gensalt())
                        conn.prepareStatement("UPDATE admins SET password = ? WHERE id = ?").apply {
                            setString(1, hashed)
                            setInt(2, adminId)
                            executeUpdate()
                        }
                    }
                    return AdminPrincipal(
                        rs.getString("username"),
                        rs.getString("role"),
                        rs.getString("region"),
                        rs.getBoolean("can_view_analytics")
                    )
                }
            }
        }
        return null
    }

    fun syncDriverWithFirebase(email: String, firebaseUid: String): Driver? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val selectSql = "SELECT * FROM drivers WHERE email = ?"
            val selectStmt = conn.prepareStatement(selectSql)
            selectStmt.setString(1, email.lowercase())
            val rs = selectStmt.executeQuery()
            if (rs.next()) {
                val dbUid = rs.getString("firebase_uid")
                if (dbUid == null) {
                    conn.prepareStatement("UPDATE drivers SET firebase_uid = ? WHERE email = ?").apply {
                        setString(1, firebaseUid)
                        setString(2, email.lowercase())
                        executeUpdate()
                    }
                }
                return Driver(
                    id = rs.getInt("id"), fullName = rs.getString("full_name") ?: "", email = rs.getString("email") ?: "",
                    phone = rs.getString("phone") ?: "", region = rs.getString("region") ?: "", licenseNumber = rs.getString("license_number") ?: "",
                    vehicleType = rs.getString("vehicle_type"), vehicleNumber = rs.getString("vehicle_number"), status = rs.getString("status") ?: "PENDING",
                    isOnline = rs.getBoolean("is_online"), rating = rs.getDouble("rating"),
                    profilePicture = rs.getString("profile_picture"),
                    userRole = rs.getString("user_role") ?: "DRIVER",
                    companyName = rs.getString("company_name"),
                    registrationNumber = rs.getString("registration_number")
                )
            }
        }
        return null
    }

    fun loginDriver(phone: String): Driver? {
        val cleanPhone = phone.trim()
        val altPhone = if (cleanPhone.startsWith("+")) cleanPhone.substring(1) else "+$cleanPhone"
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "SELECT * FROM drivers WHERE TRIM(phone) = ? OR TRIM(phone) = ?"
            val stmt = conn.prepareStatement(sql)
            stmt.setString(1, cleanPhone)
            stmt.setString(2, altPhone)
            val rs = stmt.executeQuery()
            if (rs.next()) return Driver(
                id = rs.getInt("id"), fullName = rs.getString("full_name") ?: "", email = rs.getString("email") ?: "",
                phone = rs.getString("phone") ?: "", region = rs.getString("region") ?: "", licenseNumber = rs.getString("license_number") ?: "",
                vehicleType = rs.getString("vehicle_type"), vehicleNumber = rs.getString("vehicle_number"), status = rs.getString("status") ?: "PENDING",
                isOnline = rs.getBoolean("is_online"), rating = rs.getDouble("rating"),
                serviceType = try { ServiceType.valueOf(rs.getString("service_types").uppercase()) } catch(_: Exception) { ServiceType.BOTH },
                profilePicture = rs.getString("profile_picture"),
                userRole = rs.getString("user_role") ?: "DRIVER",
                companyName = rs.getString("company_name"),
                registrationNumber = rs.getString("registration_number")
            )

            val sqlOwner = "SELECT * FROM fleet_owners WHERE TRIM(phone) = ? OR TRIM(phone) = ?"
            val stmtOwner = conn.prepareStatement(sqlOwner)
            stmtOwner.setString(1, cleanPhone)
            stmtOwner.setString(2, altPhone)
            val rsOwner = stmtOwner.executeQuery()
            if (rsOwner.next()) return Driver(
                id = rsOwner.getInt("id"),
                fullName = rsOwner.getString("full_name") ?: "",
                email = rsOwner.getString("email") ?: "",
                phone = rsOwner.getString("phone") ?: "",
                region = rsOwner.getString("region") ?: "",
                licenseNumber = "N/A",
                vehicleType = "Fleet",
                vehicleNumber = "OWNER",
                status = rsOwner.getString("status") ?: "PENDING",
                isOnline = false,
                rating = 5.0,
                serviceType = ServiceType.BOTH,
                profilePicture = rsOwner.getString("profile_picture"),
                userRole = "OWNER",
                companyName = rsOwner.getString("company_name"),
                registrationNumber = rsOwner.getString("registration_number")
            )
        }
        return null
    }

    fun registerDriver(data: Map<String, String>): Int? {
        val role = data["user_role"]?.trim()?.uppercase() ?: "DRIVER"
        val email = data["email"]?.trim()?.lowercase() ?: ""
        val fullName = data["full_name"]?.trim() ?: ""
        val phone = normalizePhone(data["phone"])

        DatabaseInitializer.getDataSource().connection.use { conn ->
            conn.autoCommit = false
            try {
                if (phone.isNotBlank()) {
                    val pCheck = conn.prepareStatement("SELECT id FROM drivers WHERE phone = ? UNION SELECT id FROM fleet_owners WHERE phone = ?")
                    pCheck.setString(1, phone)
                    pCheck.setString(2, phone)
                    val pRs = pCheck.executeQuery()
                    if (pRs.next()) {
                        conn.rollback()
                        throw IllegalArgumentException("Phone number $phone is already registered. Please log in instead.")
                    }
                }

                if (email.isNotBlank()) {
                    val eCheck = conn.prepareStatement("SELECT id FROM drivers WHERE email = ? UNION SELECT id FROM fleet_owners WHERE email = ?")
                    eCheck.setString(1, email)
                    eCheck.setString(2, email)
                    val eRs = eCheck.executeQuery()
                    if (eRs.next()) {
                        conn.rollback()
                        throw IllegalArgumentException("Email address $email is already registered. Please log in instead.")
                    }
                }

                var primaryId: Int? = null
                var fleetOwnerId: Int? = null

                if (role == "OWNER" || role == "BOTH") {
                    val company = data["company_name"]?.trim()?.ifEmpty { null } ?: if (fullName.isNotBlank()) "$fullName's Fleet" else "My Fleet"
                    val sql = "INSERT INTO fleet_owners (full_name, email, phone, password, company_name, registration_number, region, status, firebase_uid, emergency_contact_1, emergency_contact_2) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id"
                    val stmt = conn.prepareStatement(sql)
                    stmt.setString(1, fullName)
                    stmt.setString(2, email)
                    stmt.setString(3, phone)
                    val password = data["password"]?.trim() ?: ""
                    val hashedPassword = if (password == "GOOGLE_AUTH") "GOOGLE_AUTH" else BCrypt.hashpw(password, BCrypt.gensalt())
                    stmt.setString(4, hashedPassword)
                    stmt.setString(5, company)
                    stmt.setString(6, data["registration_number"]?.trim()?.ifEmpty { null })
                    stmt.setString(7, data["region"]?.trim()?.ifEmpty { "Greater Accra" } ?: "Greater Accra")
                    stmt.setString(8, "APPROVED")
                    stmt.setString(9, data["firebase_uid"]?.ifEmpty { null })
                    stmt.setString(10, data["emergency_contact_1"]?.trim()?.ifEmpty { null })
                    stmt.setString(11, data["emergency_contact_2"]?.trim()?.ifEmpty { null })
                    val rs = stmt.executeQuery()
                    if (rs.next()) {
                        fleetOwnerId = rs.getInt(1)
                        if (role == "OWNER") primaryId = fleetOwnerId
                    }
                }

                if (role == "DRIVER" || role == "BOTH") {
                    val licenseNo = data["license_number"]?.trim()?.ifEmpty { null } ?: ("DL-2025-" + (10000..99999).random())
                    val sql = "INSERT INTO drivers (full_name, email, phone, region, password, license_number, vehicle_type, vehicle_number, vehicle_model, service_types, user_role, company_name, registration_number, emergency_contact_1, emergency_contact_2, firebase_uid) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id"
                    val stmt = conn.prepareStatement(sql)
                    stmt.setString(1, fullName)
                    stmt.setString(2, email)
                    stmt.setString(3, phone)
                    stmt.setString(4, data["region"]?.trim()?.ifEmpty { "Greater Accra" } ?: "Greater Accra")
                    val password = data["password"]?.trim() ?: ""
                    val hashedPassword = if (password == "GOOGLE_AUTH") "GOOGLE_AUTH" else BCrypt.hashpw(password, BCrypt.gensalt())
                    stmt.setString(5, hashedPassword)
                    stmt.setString(6, licenseNo)
                    stmt.setString(7, data["vehicle_type"]?.trim()?.ifEmpty { "Car" } ?: "Car")
                    stmt.setString(8, data["vehicle_number"]?.trim()?.ifEmpty { null })
                    stmt.setString(9, data["vehicle_model"]?.trim()?.ifEmpty { null })
                    stmt.setString(10, data["service_type"]?.trim()?.uppercase()?.ifEmpty { "BOTH" } ?: "BOTH")
                    stmt.setString(11, role)
                    stmt.setString(12, data["company_name"]?.trim()?.ifEmpty { null })
                    stmt.setString(13, data["registration_number"]?.trim()?.ifEmpty { null })
                    stmt.setString(14, data["emergency_contact_1"]?.trim()?.ifEmpty { null })
                    stmt.setString(15, data["emergency_contact_2"]?.trim()?.ifEmpty { null })
                    stmt.setString(16, data["firebase_uid"]?.ifEmpty { null })

                    val rs = stmt.executeQuery()
                    if (rs.next()) {
                        val driverId = rs.getInt(1)
                        primaryId = driverId
                        conn.prepareStatement("INSERT INTO driver_stats (driver_id) VALUES (?) ON CONFLICT (driver_id) DO NOTHING").apply {
                            setInt(1, driverId)
                            executeUpdate()
                        }
                    }
                }

                if (primaryId != null) {
                    conn.commit()
                    return primaryId
                }
                conn.rollback()
            } catch (e: Exception) {
                conn.rollback()
                println("Error in registerDriver: ${e.message}")
                e.printStackTrace()
                throw e
            }
        }
        return null
    }

    private const val ADMIN_MANAGEMENT_LOCK_ID = 987654321L

    private fun acquireAdminManagementLock(conn: java.sql.Connection) {
        try {
            conn.prepareStatement("SELECT pg_advisory_xact_lock(?)").use { stmt ->
                stmt.setLong(1, ADMIN_MANAGEMENT_LOCK_ID)
                stmt.executeQuery().close()
            }
        } catch (e: Exception) {
            throw IllegalStateException("Failed to acquire PostgreSQL advisory transaction lock for admin management: ${e.message}", e)
        }
    }

    fun createAdmin(user: String, email: String, pass: String, role: String, region: String?): Pair<Boolean, String> {
        val cleanUser = user.trim()
        val cleanEmail = email.trim()
        val upperRole = role.trim().uppercase()
        if (cleanUser.length < 3) return Pair(false, "Username must be at least 3 characters")
        if (cleanEmail.length < 5 || !cleanEmail.contains("@")) return Pair(false, "Please enter a valid email address")
        if (pass.isBlank()) return Pair(false, "Password is required")
        if (upperRole !in ALLOWED_ROLES) return Pair(false, "Invalid account role. Must be SUPERADMIN or REGIONAL_ADMIN.")

        val cleanRegion = region?.trim()?.ifEmpty { null }
        if (upperRole == "REGIONAL_ADMIN" && cleanRegion == null) {
            return Pair(false, "Regional Administrator must be assigned a specific region.")
        }
        if (cleanRegion != null && cleanRegion !in ALLOWED_GHANA_REGIONS) {
            return Pair(false, "Invalid region assigned.")
        }
        val finalRegion = if (upperRole == "SUPERADMIN") null else cleanRegion

        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sqlCheck = "SELECT id FROM admins WHERE LOWER(username) = LOWER(?) OR LOWER(email) = LOWER(?)"
                val stmtCheck = conn.prepareStatement(sqlCheck)
                stmtCheck.setString(1, cleanUser)
                stmtCheck.setString(2, cleanEmail)
                if (stmtCheck.executeQuery().next()) {
                    return Pair(false, "Username or Email is already in use by another admin account.")
                }

                val sql = "INSERT INTO admins (username, email, password, role, region) VALUES (?, ?, ?, ?, ?)"
                val stmt = conn.prepareStatement(sql)
                stmt.setString(1, cleanUser)
                stmt.setString(2, cleanEmail)
                stmt.setString(3, BCrypt.hashpw(pass.trim(), BCrypt.gensalt()))
                stmt.setString(4, upperRole)
                stmt.setString(5, finalRegion)
                stmt.executeUpdate()
                return Pair(true, "Admin created successfully")
            }
        } catch (e: Exception) {
            return Pair(false, "Database error creating administrator account")
        }
    }

    fun updateAdminOwnCredentials(
        adminId: Int,
        newUsername: String,
        newEmail: String,
        oldPassword: String? = null,
        newPassword: String? = null
    ): Pair<Boolean, String> {
        val cleanUser = newUsername.trim()
        val cleanEmail = newEmail.trim()
        if (cleanUser.length < 3) return Pair(false, "Username must be at least 3 characters")
        if (cleanEmail.length < 5 || !cleanEmail.contains("@")) return Pair(false, "Please enter a valid email address")

        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sqlCheck = "SELECT id FROM admins WHERE (LOWER(username) = LOWER(?) OR LOWER(email) = LOWER(?)) AND id != ?"
                val stmtCheck = conn.prepareStatement(sqlCheck)
                stmtCheck.setString(1, cleanUser)
                stmtCheck.setString(2, cleanEmail)
                stmtCheck.setInt(3, adminId)
                if (stmtCheck.executeQuery().next()) {
                    return Pair(false, "Username or Email is already in use by another admin account.")
                }

                if (!newPassword.isNullOrBlank()) {
                    if (oldPassword.isNullOrBlank()) {
                        return Pair(false, "Current password is required to set a new password.")
                    }
                    val sqlPass = "SELECT password FROM admins WHERE id = ?"
                    val stmtPass = conn.prepareStatement(sqlPass)
                    stmtPass.setInt(1, adminId)
                    val rsPass = stmtPass.executeQuery()
                    if (!rsPass.next()) return Pair(false, "Admin account not found")
                    val dbPass = rsPass.getString("password")

                    var isMatch = false
                    try {
                        isMatch = BCrypt.checkpw(oldPassword, dbPass)
                    } catch (_: Throwable) {
                        isMatch = (oldPassword == dbPass)
                    }

                    if (!isMatch) {
                        return Pair(false, "Incorrect current password.")
                    }

                    val hashedNew = BCrypt.hashpw(newPassword.trim(), BCrypt.gensalt())
                    val sqlUpdatePass = "UPDATE admins SET username = ?, email = ?, password = ? WHERE id = ?"
                    val stmtUpPass = conn.prepareStatement(sqlUpdatePass)
                    stmtUpPass.setString(1, cleanUser)
                    stmtUpPass.setString(2, cleanEmail)
                    stmtUpPass.setString(3, hashedNew)
                    stmtUpPass.setInt(4, adminId)
                    stmtUpPass.executeUpdate()
                } else {
                    val sqlUpdate = "UPDATE admins SET username = ?, email = ? WHERE id = ?"
                    val stmtUp = conn.prepareStatement(sqlUpdate)
                    stmtUp.setString(1, cleanUser)
                    stmtUp.setString(2, cleanEmail)
                    stmtUp.setInt(3, adminId)
                    stmtUp.executeUpdate()
                }

                return Pair(true, "Profile and credentials updated successfully!")
            }
        } catch (e: Exception) {
            println("Error updating own admin credentials: ${e.message}")
            return Pair(false, "Database error updating account details")
        }
    }

    fun updateAdminBySuperAdmin(
        adminId: Int,
        username: String,
        email: String,
        role: String,
        region: String?,
        isActive: Boolean,
        newPassword: String? = null
    ): Pair<Boolean, String> {
        val cleanUser = username.trim()
        val cleanEmail = email.trim()
        val upperRole = role.trim().uppercase()
        if (cleanUser.length < 3) return Pair(false, "Username must be at least 3 characters")
        if (cleanEmail.length < 5 || !cleanEmail.contains("@")) return Pair(false, "Please enter a valid email address")
        if (upperRole !in ALLOWED_ROLES) return Pair(false, "Invalid account role. Must be SUPERADMIN or REGIONAL_ADMIN.")

        val cleanRegion = region?.trim()?.ifEmpty { null }
        if (upperRole == "REGIONAL_ADMIN" && cleanRegion == null) {
            return Pair(false, "Regional Administrator must be assigned a specific region.")
        }
        if (cleanRegion != null && cleanRegion !in ALLOWED_GHANA_REGIONS) {
            return Pair(false, "Invalid region assigned.")
        }
        val finalRegion = if (upperRole == "SUPERADMIN") null else cleanRegion

        DatabaseInitializer.getDataSource().connection.use { conn ->
            val initialAutoCommit = conn.autoCommit
            try {
                conn.autoCommit = false
                acquireAdminManagementLock(conn)

                val isDup = conn.prepareStatement("SELECT id FROM admins WHERE (LOWER(username) = LOWER(?) OR LOWER(email) = LOWER(?)) AND id != ?").use { stmtCheck ->
                    stmtCheck.setString(1, cleanUser)
                    stmtCheck.setString(2, cleanEmail)
                    stmtCheck.setInt(3, adminId)
                    stmtCheck.executeQuery().use { rs -> rs.next() }
                }

                if (isDup) {
                    conn.rollback()
                    return Pair(false, "Username or Email is already taken by another admin.")
                }

                conn.prepareStatement("SELECT role, is_active FROM admins WHERE id = ?").use { stmtCurrent ->
                    stmtCurrent.setInt(1, adminId)
                    stmtCurrent.executeQuery().use { rsCurrent ->
                        if (rsCurrent.next()) {
                            val curRole = rsCurrent.getString("role")
                            val curActive = rsCurrent.getBoolean("is_active")
                            if (curRole == "SUPERADMIN" && curActive && (upperRole != "SUPERADMIN" || !isActive)) {
                                conn.createStatement().use { stmtCount ->
                                    stmtCount.executeQuery("SELECT COUNT(*) FROM admins WHERE role = 'SUPERADMIN' AND is_active = true").use { rsCount ->
                                        if (rsCount.next() && rsCount.getInt(1) <= 1) {
                                            conn.rollback()
                                            return Pair(false, "Cannot demote or disable the last active Super Administrator account.")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                val rows = if (!newPassword.isNullOrBlank()) {
                    val hashed = BCrypt.hashpw(newPassword.trim(), BCrypt.gensalt())
                    conn.prepareStatement("UPDATE admins SET username = ?, email = ?, role = ?, region = ?, is_active = ?, password = ? WHERE id = ?").use { stmt ->
                        stmt.setString(1, cleanUser)
                        stmt.setString(2, cleanEmail)
                        stmt.setString(3, upperRole)
                        stmt.setString(4, finalRegion)
                        stmt.setBoolean(5, isActive)
                        stmt.setString(6, hashed)
                        stmt.setInt(7, adminId)
                        stmt.executeUpdate()
                    }
                } else {
                    conn.prepareStatement("UPDATE admins SET username = ?, email = ?, role = ?, region = ?, is_active = ? WHERE id = ?").use { stmt ->
                        stmt.setString(1, cleanUser)
                        stmt.setString(2, cleanEmail)
                        stmt.setString(3, upperRole)
                        stmt.setString(4, finalRegion)
                        stmt.setBoolean(5, isActive)
                        stmt.setInt(6, adminId)
                        stmt.executeUpdate()
                    }
                }

                if (rows != 1) {
                    conn.rollback()
                    return Pair(false, "Failed to update administrator account: 0 rows affected")
                }

                conn.commit()
                return Pair(true, "Administrator account updated successfully!")
            } catch (e: Exception) {
                try { conn.rollback() } catch (_: Exception) {}
                println("Error updating admin account by SuperAdmin: ${e.message}")
                return Pair(false, "Database error updating administrator account")
            } finally {
                try { conn.autoCommit = initialAutoCommit } catch (_: Exception) {}
            }
        }
    }

    fun toggleAdminActiveStatus(adminId: Int): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val initialAutoCommit = conn.autoCommit
            try {
                conn.autoCommit = false
                acquireAdminManagementLock(conn)

                conn.prepareStatement("SELECT role, is_active FROM admins WHERE id = ?").use { stmtCheck ->
                    stmtCheck.setInt(1, adminId)
                    stmtCheck.executeQuery().use { rsCheck ->
                        if (rsCheck.next() && rsCheck.getString("role") == "SUPERADMIN" && rsCheck.getBoolean("is_active")) {
                            conn.createStatement().use { stmtCount ->
                                stmtCount.executeQuery("SELECT COUNT(*) FROM admins WHERE role = 'SUPERADMIN' AND is_active = true").use { rsCount ->
                                    if (rsCount.next() && rsCount.getInt(1) <= 1) {
                                        conn.rollback()
                                        return false
                                    }
                                }
                            }
                        }
                    }
                }

                val rows = conn.prepareStatement("UPDATE admins SET is_active = NOT is_active WHERE id = ?").use { stmt ->
                    stmt.setInt(1, adminId)
                    stmt.executeUpdate()
                }

                if (rows != 1) {
                    conn.rollback()
                    return false
                }

                conn.commit()
                return true
            } catch (e: Exception) {
                try { conn.rollback() } catch (_: Exception) {}
                println("Error toggling admin active status: ${e.message}")
                return false
            } finally {
                try { conn.autoCommit = initialAutoCommit } catch (_: Exception) {}
            }
        }
    }

    fun deleteAdminAccount(adminId: Int): Pair<Boolean, String> {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val initialAutoCommit = conn.autoCommit
            try {
                conn.autoCommit = false
                acquireAdminManagementLock(conn)

                conn.prepareStatement("SELECT role, is_active FROM admins WHERE id = ?").use { stmtCheck ->
                    stmtCheck.setInt(1, adminId)
                    stmtCheck.executeQuery().use { rsCheck ->
                        if (rsCheck.next()) {
                            val targetRole = rsCheck.getString("role")
                            val targetActive = rsCheck.getBoolean("is_active")
                            if (targetRole == "SUPERADMIN" && targetActive) {
                                conn.createStatement().use { stmtCount ->
                                    stmtCount.executeQuery("SELECT COUNT(*) FROM admins WHERE role = 'SUPERADMIN' AND is_active = true").use { rsCount ->
                                        if (rsCount.next() && rsCount.getInt(1) <= 1) {
                                            conn.rollback()
                                            return Pair(false, "Cannot delete the last active Super Administrator account.")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                val deleted = conn.prepareStatement("DELETE FROM admins WHERE id = ?").use { stmtDelete ->
                    stmtDelete.setInt(1, adminId)
                    stmtDelete.executeUpdate()
                }

                if (deleted != 1) {
                    conn.rollback()
                    return Pair(false, "Account not found or delete failed")
                }

                conn.commit()
                return Pair(true, "Administrator deleted successfully")
            } catch (e: Exception) {
                try { conn.rollback() } catch (_: Exception) {}
                println("Error deleting admin account: ${e.message}")
                return Pair(false, "Database error deleting administrator")
            } finally {
                try { conn.autoCommit = initialAutoCommit } catch (_: Exception) {}
            }
        }
    }

    fun getAdminIdByUsername(username: String): Int? {
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = "SELECT id, email FROM admins WHERE LOWER(username) = LOWER(?)"
                val stmt = conn.prepareStatement(sql)
                stmt.setString(1, username)
                val rs = stmt.executeQuery()
                if (rs.next()) return rs.getInt("id")
            }
        } catch (e: Exception) {
            println("Error in getAdminIdByUsername: ${e.message}")
        }
        return null
    }

    fun loginAdmin(userOrEmail: String, pass: String): Map<String, Any>? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "SELECT id, username, role, password FROM admins WHERE (LOWER(username) = ? OR LOWER(email) = ?)"
            val stmt = conn.prepareStatement(sql)
            stmt.setString(1, userOrEmail.lowercase())
            stmt.setString(2, userOrEmail.lowercase())
            val rs = stmt.executeQuery()
            if (rs.next()) {
                val dbPass = rs.getString("password")
                val adminId = rs.getInt("id")

                var isMatch = false
                var needsMigration = false
                
                if (dbPass != null) {
                    try {
                        isMatch = BCrypt.checkpw(pass, dbPass)
                    } catch (e: Throwable) {
                        if (dbPass == pass) {
                            isMatch = true
                            needsMigration = true
                        }
                    }
                }

                if (isMatch) {
                    if (needsMigration) {
                        val hashed = BCrypt.hashpw(pass, BCrypt.gensalt())
                        conn.prepareStatement("UPDATE admins SET password = ? WHERE id = ?").apply {
                            setString(1, hashed)
                            setInt(2, adminId)
                            executeUpdate()
                        }
                    }
                    return mapOf(
                        "id" to adminId,
                        "username" to rs.getString("username"),
                        "role" to rs.getString("role")
                    )
                }
            }
        }
        return null
    }

    fun getSystemSettings(): Map<String, Any> {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.createStatement().executeQuery("SELECT * FROM system_settings LIMIT 1")
            if (rs.next()) {
                val testSec = rs.getString("paystack_test_secret")
                val liveSec = rs.getString("paystack_live_secret")
                val maskedTestSec = if (!testSec.isNullOrBlank()) "[PROTECTED_SECRET]" else ""
                val maskedLiveSec = if (!liveSec.isNullOrBlank()) "[PROTECTED_SECRET]" else ""

                return mapOf(
                    "support_phone" to (rs.getString("support_phone") ?: ""),
                    "support_email" to (rs.getString("support_email") ?: ""),
                    "support_whatsapp" to (rs.getString("support_whatsapp") ?: ""),
                    "app_version_customer" to (rs.getString("app_version_customer") ?: "1.0.0"),
                    "app_version_driver" to (rs.getString("app_version_driver") ?: "1.0.0"),
                    "maintenance_mode" to rs.getBoolean("maintenance_mode"),
                    "paystack_mode" to (rs.getString("paystack_mode") ?: "TEST"),
                    "paystack_test_secret" to maskedTestSec,
                    "paystack_live_secret" to maskedLiveSec,
                    "paystack_test_public" to (rs.getString("paystack_test_public") ?: ""),
                    "paystack_live_public" to (rs.getString("paystack_live_public") ?: "")
                )
            }
        }
        return mapOf(
            "support_phone" to "", "support_email" to "", "support_whatsapp" to "",
            "app_version_customer" to "1.0.0", "app_version_driver" to "1.0.0", "maintenance_mode" to false,
            "paystack_mode" to "TEST", "paystack_test_secret" to "", "paystack_live_secret" to "",
            "paystack_test_public" to "", "paystack_live_public" to ""
        )
    }

    fun updateSystemSettings(
        phone: String?, email: String?, whatsapp: String?, verCustomer: String?, verDriver: String?, maintenance: Boolean? = null,
        psMode: String? = null, psTestSec: String? = null, psLiveSec: String? = null, psTestPub: String? = null, psLivePub: String? = null
    ) {
        val cleanMode = if (!psMode.isNullOrBlank()) {
            val upper = psMode.trim().uppercase()
            if (upper !in setOf("TEST", "LIVE")) {
                throw IllegalArgumentException("Invalid paystack_mode: must be TEST or LIVE")
            }
            upper
        } else null

        val cleanTestSec = if (psTestSec.isNullOrBlank() || psTestSec == "[PROTECTED_SECRET]") null else psTestSec.trim()
        val cleanLiveSec = if (psLiveSec.isNullOrBlank() || psLiveSec == "[PROTECTED_SECRET]") null else psLiveSec.trim()

        DatabaseInitializer.getDataSource().connection.use { conn ->
            val initialAutoCommit = conn.autoCommit
            try {
                conn.autoCommit = false
                val sql = "UPDATE system_settings SET support_phone=COALESCE(?, support_phone), support_email=COALESCE(?, support_email), support_whatsapp=COALESCE(?, support_whatsapp), app_version_customer=COALESCE(?, app_version_customer), app_version_driver=COALESCE(?, app_version_driver), maintenance_mode=COALESCE(?, maintenance_mode), paystack_mode=COALESCE(?, paystack_mode), paystack_test_secret=COALESCE(?, paystack_test_secret), paystack_live_secret=COALESCE(?, paystack_live_secret), paystack_test_public=COALESCE(?, paystack_test_public), paystack_live_public=COALESCE(?, paystack_live_public), updated_at=CURRENT_TIMESTAMP"
                val stmt = conn.prepareStatement(sql)
                stmt.setString(1, phone)
                stmt.setString(2, email)
                stmt.setString(3, whatsapp)
                stmt.setString(4, verCustomer)
                stmt.setString(5, verDriver)
                stmt.setObject(6, maintenance)
                stmt.setString(7, cleanMode)
                stmt.setString(8, cleanTestSec)
                stmt.setString(9, cleanLiveSec)
                stmt.setString(10, psTestPub)
                stmt.setString(11, psLivePub)
                val rows = stmt.executeUpdate()
                stmt.close()

                if (rows != 1) {
                    conn.rollback()
                    conn.autoCommit = initialAutoCommit
                    throw IllegalStateException("Failed to update system_settings: affected $rows rows (expected 1)")
                }

                conn.commit()
                conn.autoCommit = initialAutoCommit
            } catch (e: Exception) {
                try { conn.rollback() } catch (_: Exception) {}
                try { conn.autoCommit = initialAutoCommit } catch (_: Exception) {}
                throw e
            }
        }
    }

    fun getOrderStatus(orderId: Int): String {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT status FROM orders WHERE id = ?").apply {
                setInt(1, orderId)
            }.executeQuery()
            return if (rs.next()) rs.getString("status") else "NOT_FOUND"
        }
    }

    fun updateDriverDocument(driverId: String, docType: String, fileUrl: String, role: String? = null) {
        val column = when (docType) {
            "profile_pic" -> "profile_picture"
            "drivers_license" -> "license_image"
            "ghana_card" -> "id_front_image"
            "insurance_cert" -> "insurance_cert"
            "roadworthy_cert" -> "roadworthy_cert"
            "ghana_card_back" -> "id_back_image"
            "business_cert" -> "business_certificate"
            else -> null
        }

        if (column != null) {
            val isOwner = driverId.startsWith("OWNER:") || role?.uppercase() == "OWNER"
            val isDriver = driverId.startsWith("DRIVER:") || role?.uppercase() == "DRIVER"
            val id = driverId.removePrefix("DRIVER:").removePrefix("OWNER:").toIntOrNull() ?: 0

            DatabaseInitializer.getDataSource().connection.use { conn ->
                if (isOwner) {
                    val fleetOwnerColumns = listOf("profile_picture", "id_front_image", "id_back_image", "business_certificate")
                    if (column in fleetOwnerColumns) {
                        val sqlOwner = "UPDATE fleet_owners SET $column = ?, status = CASE WHEN status = 'PENDING' THEN 'PENDING_DOCS' ELSE status END, updated_at = CURRENT_TIMESTAMP WHERE id = ?"
                        val stmtOwner = conn.prepareStatement(sqlOwner)
                        stmtOwner.setString(1, fileUrl)
                        stmtOwner.setInt(2, id)
                        stmtOwner.executeUpdate()
                    }
                } else if (isDriver) {
                    val sql = "UPDATE drivers SET $column = ?, status = CASE WHEN status = 'PENDING' THEN 'PENDING_DOCS' ELSE status END, updated_at = CURRENT_TIMESTAMP WHERE id = ?"
                    val stmt = conn.prepareStatement(sql)
                    stmt.setString(1, fileUrl)
                    stmt.setInt(2, id)
                    stmt.executeUpdate()
                } else {
                    val sql = "UPDATE drivers SET $column = ?, status = CASE WHEN status = 'PENDING' THEN 'PENDING_DOCS' ELSE status END, updated_at = CURRENT_TIMESTAMP WHERE id = ?"
                    val stmt = conn.prepareStatement(sql)
                    stmt.setString(1, fileUrl)
                    stmt.setInt(2, id)
                    val updated = stmt.executeUpdate()
                    
                    if (updated == 0) {
                        val fleetOwnerColumns = listOf("profile_picture", "id_front_image", "id_back_image", "business_certificate")
                        if (column in fleetOwnerColumns) {
                            val sqlOwner = "UPDATE fleet_owners SET $column = ?, status = CASE WHEN status = 'PENDING' THEN 'PENDING_DOCS' ELSE status END, updated_at = CURRENT_TIMESTAMP WHERE id = ?"
                            val stmtOwner = conn.prepareStatement(sqlOwner)
                            stmtOwner.setString(1, fileUrl)
                            stmtOwner.setInt(2, id)
                            stmtOwner.executeUpdate()
                        }
                    }
                }
            }
        }
    }

    fun getActiveTripForDriver(driverId: Int): ActiveTripReference? {
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = "SELECT d.id as delivery_id, o.id as order_id, d.service_type FROM deliveries d JOIN orders o ON d.order_id = o.id WHERE d.driver_id = ? AND d.status IN ('ASSIGNED', 'ARRIVED', 'IN_TRANSIT', 'ON_TRIP') ORDER BY d.id DESC LIMIT 1"
                val stmt = conn.prepareStatement(sql)
                stmt.setInt(1, driverId)
                val rs = stmt.executeQuery()
                if (rs.next()) {
                    val deliveryId = rs.getInt("delivery_id")
                    val serviceTypeStr = rs.getString("service_type") ?: "RIDE_HAILING"
                    val tripType = if (serviceTypeStr.uppercase() == "PACKAGE_DELIVERY") "DELIVERY" else "RIDE"
                    return ActiveTripReference(deliveryId, tripType)
                }
            }
        } catch (e: Exception) {
            println("Error in getActiveTripForDriver: ${e.message}")
        }
        return null
    }

    suspend fun processDriverLocationUpdate(
        driverIdStr: String,
        lat: Double,
        lng: Double,
        bearing: Float = 0f,
        speed: Float = 0f,
        sequence: Long = System.currentTimeMillis()
    ) {
        if (lat == 0.0 && lng == 0.0) return

        // 1. Update basic driver location in Redis & PostgreSQL driver_stats
        updateDriverLocation(driverIdStr, lat, lng, bearing)

        // 2. Resolve active trip and update Redis live trip location
        val driverId = driverIdStr.removePrefix("DRIVER_").removePrefix("DRIVER:").removePrefix("OWNER:").toIntOrNull()
        if (driverId != null) {
            val activeTrip = getActiveTripForDriver(driverId)
            if (activeTrip != null) {
                RedisManager.updateTripLiveLocation(
                    tripId = activeTrip.tripId,
                    tripType = activeTrip.tripType,
                    driverId = driverIdStr,
                    lat = lat,
                    lng = lng,
                    bearing = bearing,
                    speed = speed,
                    sequence = sequence
                )
            }

            // 3. Notify active customer over WebSocket
            val customerId = getActiveCustomerIdForDriver(driverId)
            if (customerId != null) {
                com.example.famekodriver.backend.plugins.sendToUser(
                    "CUSTOMER_$customerId",
                    "DRIVER_LOCATION_UPDATE",
                    mapOf(
                        "driverId" to driverId,
                        "lat" to lat,
                        "lng" to lng,
                        "bearing" to bearing
                    )
                )
            }
        }

        // 4. Notify admins for live monitoring
        com.example.famekodriver.backend.plugins.broadcastToAdmins(
            "DRIVER_LOCATION_UPDATE",
            mapOf(
                "driverId" to driverIdStr,
                "lat" to lat,
                "lng" to lng,
                "bearing" to bearing
            )
        )

        // 5. Cross-Region Movement Detection & Admin Real-time Alerts
        if (driverId != null && driverId > 0) {
            checkAndProcessDriverCrossRegionMovement(driverId, driverIdStr, lat, lng)
        }
    }

    suspend fun checkAndProcessDriverCrossRegionMovement(
        driverId: Int,
        driverIdStr: String,
        lat: Double,
        lng: Double
    ) {
        try {
            var driverName = "Driver"
            var registeredRegion = "Greater Accra"

            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = "SELECT full_name, region FROM drivers WHERE id = ?"
                val stmt = conn.prepareStatement(sql)
                stmt.setInt(1, driverId)
                val rs = stmt.executeQuery()
                if (rs.next()) {
                    driverName = rs.getString("full_name") ?: "Driver"
                    registeredRegion = rs.getString("region")?.trim()?.ifEmpty { "Greater Accra" } ?: "Greater Accra"
                }
            }

            val currentRegion = com.example.famekodriver.backend.services.GhanaRegionDetector.detectRegion(lat, lng)

            if (currentRegion != null && !currentRegion.equals(registeredRegion, ignoreCase = true)) {
                val locationDesc = "$currentRegion (Lat: ${String.format(java.util.Locale.US, "%.4f", lat)}, Lng: ${String.format(java.util.Locale.US, "%.4f", lng)})"
                val nowTimestamp = java.sql.Timestamp(System.currentTimeMillis())

                val isNewRegionTransition = RedisManager.checkAndSetDriverRegionState(driverId, currentRegion)

                // Authoritative PostgreSQL Active Cross-Region Upsert
                DatabaseInitializer.getDataSource().connection.use { conn ->
                    val sqlUpsert = """
                        INSERT INTO active_cross_region_drivers 
                        (driver_id, driver_name, registered_region, current_region, latitude, longitude, location_description, is_stale, last_location_time)
                        VALUES (?, ?, ?, ?, ?, ?, ?, FALSE, CURRENT_TIMESTAMP)
                        ON CONFLICT (driver_id) DO UPDATE SET
                            current_region = EXCLUDED.current_region,
                            latitude = EXCLUDED.latitude,
                            longitude = EXCLUDED.longitude,
                            location_description = EXCLUDED.location_description,
                            is_stale = FALSE,
                            last_location_time = CURRENT_TIMESTAMP
                    """.trimIndent()
                    conn.prepareStatement(sqlUpsert).apply {
                        setInt(1, driverId)
                        setString(2, driverName)
                        setString(3, registeredRegion)
                        setString(4, currentRegion)
                        setDouble(5, lat)
                        setDouble(6, lng)
                        setString(7, locationDesc)
                        executeUpdate()
                    }
                }

                if (isNewRegionTransition) {
                    val title = "Driver Entered Another Region"
                    val message = "$driverName (Registered: $registeredRegion) has entered $currentRegion."

                    DatabaseInitializer.getDataSource().connection.use { conn ->
                        val sqlEvent = "INSERT INTO driver_region_events (driver_id, driver_name, registered_region, detected_region, latitude, longitude, location_description) VALUES (?, ?, ?, ?, ?, ?, ?)"
                        conn.prepareStatement(sqlEvent).apply {
                            setInt(1, driverId)
                            setString(2, driverName)
                            setString(3, registeredRegion)
                            setString(4, currentRegion)
                            setDouble(5, lat)
                            setDouble(6, lng)
                            setString(7, locationDesc)
                            executeUpdate()
                        }
                    }

                    var notificationId = 0
                    DatabaseInitializer.getDataSource().connection.use { conn ->
                        val sqlNotif = "INSERT INTO admin_notifications (driver_id, driver_name, registered_region, current_region, title, message, type, latitude, longitude, location_description) VALUES (?, ?, ?, ?, ?, ?, 'CROSS_REGION_ENTRY', ?, ?, ?) RETURNING id"
                        val stmt = conn.prepareStatement(sqlNotif).apply {
                            setInt(1, driverId)
                            setString(2, driverName)
                            setString(3, registeredRegion)
                            setString(4, currentRegion)
                            setString(5, title)
                            setString(6, message)
                            setDouble(7, lat)
                            setDouble(8, lng)
                            setString(9, locationDesc)
                        }
                        val rsNotif = stmt.executeQuery()
                        if (rsNotif.next()) {
                            notificationId = rsNotif.getInt(1)
                        }
                    }

                    val notifPayload = mapOf(
                        "id" to notificationId,
                        "driverId" to driverId,
                        "driverName" to driverName,
                        "registeredRegion" to registeredRegion,
                        "currentRegion" to currentRegion,
                        "title" to title,
                        "message" to message,
                        "type" to "CROSS_REGION_ENTRY",
                        "latitude" to lat,
                        "longitude" to lng,
                        "locationDescription" to locationDesc,
                        "isRead" to false,
                        "createdAt" to nowTimestamp.toString()
                    )

                    com.example.famekodriver.backend.plugins.broadcastToAdmins("ADMIN_NOTIFICATION", notifPayload)
                    RedisManager.publishWsEvent("ADMIN_NOTIFICATIONS", "ADMIN_NOTIFICATION", com.google.gson.Gson().toJson(notifPayload))
                }

                val activeList = getActiveCrossRegionDrivers()
                com.example.famekodriver.backend.plugins.broadcastToAdmins("ACTIVE_CROSS_REGION_DRIVERS_UPDATED", activeList)

            } else if (currentRegion != null && currentRegion.equals(registeredRegion, ignoreCase = true)) {
                var wasActive = false
                DatabaseInitializer.getDataSource().connection.use { conn ->
                    val sqlDelete = "DELETE FROM active_cross_region_drivers WHERE driver_id = ? RETURNING driver_id"
                    val stmt = conn.prepareStatement(sqlDelete)
                    stmt.setInt(1, driverId)
                    val rsDel = stmt.executeQuery()
                    if (rsDel.next()) {
                        wasActive = true
                    }
                }

                if (wasActive) {
                    val locationDesc = "$registeredRegion (Home Region Return)"
                    val title = "Driver Returned to Home Region"
                    val message = "$driverName has returned to their registered home region ($registeredRegion)."
                    val nowTimestamp = java.sql.Timestamp(System.currentTimeMillis())

                    DatabaseInitializer.getDataSource().connection.use { conn ->
                        val sqlEvent = "INSERT INTO driver_region_events (driver_id, driver_name, registered_region, detected_region, latitude, longitude, location_description) VALUES (?, ?, ?, ?, ?, ?, ?)"
                        conn.prepareStatement(sqlEvent).apply {
                            setInt(1, driverId)
                            setString(2, driverName)
                            setString(3, registeredRegion)
                            setString(4, registeredRegion)
                            setDouble(5, lat)
                            setDouble(6, lng)
                            setString(7, locationDesc)
                            executeUpdate()
                        }
                    }

                    var notificationId = 0
                    DatabaseInitializer.getDataSource().connection.use { conn ->
                        val sqlNotif = "INSERT INTO admin_notifications (driver_id, driver_name, registered_region, current_region, title, message, type, latitude, longitude, location_description) VALUES (?, ?, ?, ?, ?, ?, 'DRIVER_RETURNED_HOME', ?, ?, ?) RETURNING id"
                        val stmt = conn.prepareStatement(sqlNotif).apply {
                            setInt(1, driverId)
                            setString(2, driverName)
                            setString(3, registeredRegion)
                            setString(4, registeredRegion)
                            setString(5, title)
                            setString(6, message)
                            setDouble(7, lat)
                            setDouble(8, lng)
                            setString(9, locationDesc)
                        }
                        val rsNotif = stmt.executeQuery()
                        if (rsNotif.next()) {
                            notificationId = rsNotif.getInt(1)
                        }
                    }

                    val notifPayload = mapOf(
                        "id" to notificationId,
                        "driverId" to driverId,
                        "driverName" to driverName,
                        "registeredRegion" to registeredRegion,
                        "currentRegion" to registeredRegion,
                        "title" to title,
                        "message" to message,
                        "type" to "DRIVER_RETURNED_HOME",
                        "latitude" to lat,
                        "longitude" to lng,
                        "locationDescription" to locationDesc,
                        "isRead" to false,
                        "createdAt" to nowTimestamp.toString()
                    )

                    RedisManager.resetDriverRegionState(driverId, registeredRegion)
                    com.example.famekodriver.backend.plugins.broadcastToAdmins("ADMIN_NOTIFICATION", notifPayload)
                    
                    val activeList = getActiveCrossRegionDrivers()
                    com.example.famekodriver.backend.plugins.broadcastToAdmins("ACTIVE_CROSS_REGION_DRIVERS_UPDATED", activeList)
                }
            }
        } catch (e: Exception) {
            println("Error in checkAndProcessDriverCrossRegionMovement: ${e.message}")
        }
    }

    fun getActiveCrossRegionDrivers(): List<Map<String, Any?>> {
        val list = mutableListOf<Map<String, Any?>>()
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = """
                    SELECT driver_id, driver_name, registered_region, current_region, latitude, longitude, location_description, is_stale, entry_time, last_location_time,
                           CASE WHEN (CURRENT_TIMESTAMP - last_location_time) > INTERVAL '10 minutes' THEN TRUE ELSE FALSE END as computed_stale
                    FROM active_cross_region_drivers 
                    ORDER BY last_location_time DESC
                """.trimIndent()
                val stmt = conn.prepareStatement(sql)
                val rs = stmt.executeQuery()
                while (rs.next()) {
                    val isStale = rs.getBoolean("is_stale") || rs.getBoolean("computed_stale")
                    list.add(
                        mapOf(
                            "driverId" to rs.getInt("driver_id"),
                            "driverName" to rs.getString("driver_name"),
                            "registeredRegion" to rs.getString("registered_region"),
                            "currentRegion" to rs.getString("current_region"),
                            "latitude" to rs.getDouble("latitude"),
                            "longitude" to rs.getDouble("longitude"),
                            "locationDescription" to rs.getString("location_description"),
                            "isStale" to isStale,
                            "entryTime" to rs.getTimestamp("entry_time")?.toString(),
                            "lastLocationTime" to rs.getTimestamp("last_location_time")?.toString()
                        )
                    )
                }
            }
        } catch (e: Exception) {
            println("Error in getActiveCrossRegionDrivers: ${e.message}")
        }
        return list
    }

    fun getActiveCrossRegionDriverCount(): Int {
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = "SELECT COUNT(*) FROM active_cross_region_drivers"
                val rs = conn.prepareStatement(sql).executeQuery()
                if (rs.next()) return rs.getInt(1)
            }
        } catch (e: Exception) {
            println("Error in getActiveCrossRegionDriverCount: ${e.message}")
        }
        return 0
    }

    fun getAdminNotifications(limit: Int = 50): List<Map<String, Any?>> {
        val list = mutableListOf<Map<String, Any?>>()
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = "SELECT id, driver_id, driver_name, registered_region, current_region, title, message, type, latitude, longitude, location_description, is_read, created_at FROM admin_notifications ORDER BY id DESC LIMIT ?"
                val stmt = conn.prepareStatement(sql)
                stmt.setInt(1, limit)
                val rs = stmt.executeQuery()
                while (rs.next()) {
                    list.add(
                        mapOf(
                            "id" to rs.getInt("id"),
                            "driverId" to rs.getInt("driver_id"),
                            "driverName" to rs.getString("driver_name"),
                            "registeredRegion" to rs.getString("registered_region"),
                            "currentRegion" to rs.getString("current_region"),
                            "title" to rs.getString("title"),
                            "message" to rs.getString("message"),
                            "type" to rs.getString("type"),
                            "latitude" to rs.getDouble("latitude"),
                            "longitude" to rs.getDouble("longitude"),
                            "locationDescription" to rs.getString("location_description"),
                            "isRead" to rs.getBoolean("is_read"),
                            "createdAt" to rs.getTimestamp("created_at").toString()
                        )
                    )
                }
            }
        } catch (e: Exception) {
            println("Error in getAdminNotifications: ${e.message}")
        }
        return list
    }

    fun markAdminNotificationRead(id: Int): Boolean {
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = "UPDATE admin_notifications SET is_read = TRUE WHERE id = ?"
                val stmt = conn.prepareStatement(sql)
                stmt.setInt(1, id)
                return stmt.executeUpdate() > 0
            }
        } catch (e: Exception) {
            println("Error in markAdminNotificationRead: ${e.message}")
        }
        return false
    }

    fun markAllAdminNotificationsRead(): Boolean {
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = "UPDATE admin_notifications SET is_read = TRUE WHERE is_read = FALSE"
                val stmt = conn.prepareStatement(sql)
                return stmt.executeUpdate() > 0
            }
        } catch (e: Exception) {
            println("Error in markAllAdminNotificationsRead: ${e.message}")
        }
        return false
    }

    fun updateDriverLocation(id: String, lat: Double, lng: Double, bearing: Float) {
        RedisManager.updateDriverLocation(id, lat, lng, bearing)

        val h3Index = H3Helper.getIndex(lat, lng)
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val driverId = id.removePrefix("DRIVER:").removePrefix("OWNER:").toIntOrNull() ?: 0
            val shouldBeOnline = if (driverId != 0) isDailyFeePaid(driverId) else false

            val sql = """
                INSERT INTO driver_stats (driver_id, latitude, longitude, bearing, h3_index, is_online) 
                VALUES (?, ?, ?, ?, ?, ?) 
                ON CONFLICT (driver_id) DO UPDATE SET 
                    latitude = EXCLUDED.latitude, 
                    longitude = EXCLUDED.longitude, 
                    bearing = EXCLUDED.bearing, 
                    h3_index = EXCLUDED.h3_index,
                    is_online = CASE WHEN EXCLUDED.is_online = true THEN true ELSE driver_stats.is_online END,
                    updated_at = CURRENT_TIMESTAMP
            """.trimIndent()
            
            conn.prepareStatement(sql).apply {
                setInt(1, driverId)
                setDouble(2, lat)
                setDouble(3, lng)
                setFloat(4, bearing)
                setString(5, h3Index)
                setBoolean(6, shouldBeOnline)
                executeUpdate()
            }
            
            if (shouldBeOnline) {
                conn.prepareStatement("UPDATE drivers SET is_online = true WHERE id = ? AND is_online = false").apply {
                    setInt(1, driverId)
                    executeUpdate()
                }
            }
            
            val logSql = "INSERT INTO movement_logs (entity_id, entity_type, latitude, longitude) VALUES (?, 'DRIVER', ?, ?)"
            conn.prepareStatement(logSql).apply {
                setInt(1, driverId)
                setDouble(2, lat)
                setDouble(3, lng)
                executeUpdate()
            }
        }
    }

    fun updateRentalVehicleLocation(vehicleId: Int, lat: Double, lng: Double) {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "UPDATE rental_vehicles SET latitude = ?, longitude = ? WHERE id = ?"
            conn.prepareStatement(sql).apply {
                setDouble(1, lat)
                setDouble(2, lng)
                setInt(3, vehicleId)
                executeUpdate()
            }
        }
    }

    fun updateEmergencyContacts(driverId: String, c1: String, c2: String, role: String? = null) {
        val isOwner = driverId.startsWith("OWNER:") || role?.uppercase() == "OWNER"
        val isDriver = driverId.startsWith("DRIVER:") || role?.uppercase() == "DRIVER"
        val id = driverId.removePrefix("DRIVER:").removePrefix("OWNER:").toIntOrNull() ?: 0

        DatabaseInitializer.getDataSource().connection.use { conn ->
            if (isOwner) {
                val sqlOwner = "UPDATE fleet_owners SET emergency_contact_1 = ?, emergency_contact_2 = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?"
                val stmtOwner = conn.prepareStatement(sqlOwner)
                stmtOwner.setString(1, c1)
                stmtOwner.setString(2, c2)
                stmtOwner.setInt(3, id)
                stmtOwner.executeUpdate()
            } else if (isDriver) {
                val sql = "UPDATE drivers SET emergency_contact_1 = ?, emergency_contact_2 = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?"
                val stmt = conn.prepareStatement(sql)
                stmt.setString(1, c1)
                stmt.setString(2, c2)
                stmt.setInt(3, id)
                stmt.executeUpdate()
            } else {
                val sql = "UPDATE drivers SET emergency_contact_1 = ?, emergency_contact_2 = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?"
                val stmt = conn.prepareStatement(sql)
                stmt.setString(1, c1)
                stmt.setString(2, c2)
                stmt.setInt(3, id)
                val updated = stmt.executeUpdate()
                
                if (updated == 0) {
                    val sqlOwner = "UPDATE fleet_owners SET emergency_contact_1 = ?, emergency_contact_2 = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?"
                    val stmtOwner = conn.prepareStatement(sqlOwner)
                    stmtOwner.setString(1, c1)
                    stmtOwner.setString(2, c2)
                    stmtOwner.setInt(3, id)
                    stmtOwner.executeUpdate()
                }
            }
        }
    }

    fun verifyPaystackSignature(body: String, signature: String): Boolean {
        return try {
            val settings = getSystemSettings()
            val mode = settings["paystack_mode"] as? String ?: "TEST"
            val secret = if (mode == "LIVE") settings["paystack_live_secret"] as? String else settings["paystack_test_secret"] as? String
            
            if (secret.isNullOrBlank()) return false

            val hmac = Mac.getInstance("HmacSHA512")
            val secretKey = SecretKeySpec(secret.toByteArray(), "HmacSHA512")
            hmac.init(secretKey)
            val hash = hmac.doFinal(body.toByteArray())
            val computedSignature = hash.joinToString("") { "%02x".format(it) }
            computedSignature == signature
        } catch (e: Exception) {
            false
        }
    }

    fun updateDriverVehicle(id: String, type: String, number: String, model: String, service: String) {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val numericId = id.removePrefix("DRIVER:").removePrefix("OWNER:").toIntOrNull() ?: 0
            val sql = "UPDATE drivers SET vehicle_type = ?, vehicle_number = ?, vehicle_model = ?, service_types = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?"
            val stmt = conn.prepareStatement(sql)
            stmt.setString(1, type)
            stmt.setString(2, number)
            stmt.setString(3, model)
            stmt.setString(4, service)
            stmt.setInt(5, numericId)
            stmt.executeUpdate()
        }
    }

    fun getFleetVehiclesByOwnerIdStr(ownerIdStr: String, role: String? = null): List<Map<String, Any>> {
        val numericId = ownerIdStr.removePrefix("OWNER:").removePrefix("DRIVER:").toIntOrNull() ?: 0
        val effectiveRole = if (ownerIdStr.startsWith("OWNER:")) "OWNER" else if (ownerIdStr.startsWith("DRIVER:")) "DRIVER" else role
        return getFleetVehicles(numericId, effectiveRole)
    }

    fun getFleetVehicles(ownerId: Int, role: String? = null): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sqlIds = "SELECT id FROM rental_vehicles WHERE owner_id = ? OR owner_id = 1 OR owner_id IS NULL ORDER BY id DESC"
            val stmtIds = conn.prepareStatement(sqlIds)
            stmtIds.setInt(1, ownerId)

            val vIds = mutableListOf<Int>()
            val rsIds = stmtIds.executeQuery()
            while (rsIds.next()) {
                vIds.add(rsIds.getInt(1))
            }

            for (id in vIds) {
                syncVehicleAvailabilityStatus(conn, id)
            }

            val sql = """
                SELECT v.*, 
                       COALESCE(fo.full_name, fo.company_name, 'Fleet Owner') as owner_name,
                       COALESCE(fo.company_name, fo.full_name, 'Fleet Owner') as company_name
                FROM rental_vehicles v 
                LEFT JOIN fleet_owners fo ON v.owner_id = fo.id 
                WHERE v.owner_id = ? OR v.owner_id = 1 OR v.owner_id IS NULL 
                ORDER BY v.id DESC
            """.trimIndent()
            val stmt = conn.prepareStatement(sql)
            stmt.setInt(1, ownerId)

            val rs = stmt.executeQuery()
            while (rs.next()) {
                list.add(mapOf(
                    "id" to rs.getInt("id"),
                    "owner_id" to rs.getInt("owner_id"),
                    "owner_name" to (rs.getString("owner_name") ?: "Fleet Owner"),
                    "company_name" to (rs.getString("company_name") ?: "Fleet Owner"),
                    "name" to rs.getString("name"),
                    "model" to (rs.getString("model") ?: ""),
                    "vehicle_type" to rs.getString("vehicle_type"),
                    "vehicle_number" to (rs.getString("vehicle_number") ?: ""),
                    "daily_rate" to rs.getDouble("daily_rate"),
                    "status" to (rs.getString("status") ?: "AVAILABLE"),
                    "is_available" to rs.getBoolean("is_available"),
                    "description" to (rs.getString("description") ?: ""),
                    "features" to (rs.getString("features") ?: ""),
                    "image_urls" to (rs.getString("image_urls") ?: ""),
                    "location" to (rs.getString("location") ?: ""),
                    "seats" to rs.getInt("seats"),
                    "transmission" to (rs.getString("transmission") ?: "Automatic"),
                    "fuel_type" to (rs.getString("fuel_type") ?: "Petrol")
                ))
            }
        }
        return list
    }

    fun getAllFleetVehicles(onlyAvailable: Boolean = false): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rsIds = conn.createStatement().executeQuery("SELECT id FROM rental_vehicles")
            val vIds = mutableListOf<Int>()
            while (rsIds.next()) {
                vIds.add(rsIds.getInt(1))
            }
            for (id in vIds) {
                syncVehicleAvailabilityStatus(conn, id)
            }

            val query = """
                SELECT v.*, 
                       COALESCE(fo.full_name, fo.company_name, 'Fleet Owner') as owner_name,
                       COALESCE(fo.company_name, fo.full_name, 'Fleet Owner') as company_name
                FROM rental_vehicles v 
                LEFT JOIN fleet_owners fo ON v.owner_id = fo.id 
                ORDER BY v.id DESC
            """.trimIndent()
            val rs = conn.createStatement().executeQuery(query)
            while (rs.next()) {
                val status = (rs.getString("status") ?: "AVAILABLE").uppercase()
                val isAvail = rs.getBoolean("is_available")

                // Only exclude INACTIVE vehicles from customer catalog
                if (status == "INACTIVE") {
                    continue
                }

                list.add(mapOf(
                    "id" to rs.getInt("id"),
                    "name" to rs.getString("name"),
                    "model" to (rs.getString("model") ?: ""),
                    "vehicle_type" to rs.getString("vehicle_type"),
                    "vehicle_number" to (rs.getString("vehicle_number") ?: ""),
                    "daily_rate" to rs.getDouble("daily_rate"),
                    "status" to status,
                    "is_available" to isAvail,
                    "description" to (rs.getString("description") ?: ""),
                    "features" to (rs.getString("features") ?: ""),
                    "image_urls" to (rs.getString("image_urls") ?: ""),
                    "location" to (rs.getString("location") ?: ""),
                    "owner_name" to (rs.getString("owner_name") ?: "Fleet Owner"),
                    "company_name" to (rs.getString("company_name") ?: "Fleet Owner"),
                    "seats" to rs.getInt("seats"),
                    "transmission" to (rs.getString("transmission") ?: "Automatic"),
                    "fuel_type" to (rs.getString("fuel_type") ?: "Petrol")
                ))
            }
        }
        return list
    }

    fun addVehicleToFleet(
        ownerIdStr: Any, name: String, model: String, type: String, number: String, rate: Double,
        description: String? = null, features: String? = null, imageUrls: String? = null,
        location: String? = null, lat: Double? = null, lng: Double? = null,
        seats: Int? = 5, transmission: String? = "Automatic", fuelType: String? = "Petrol",
        ownerRole: String? = null
    ) {
        val strVal = ownerIdStr.toString()
        var numericId = strVal.removePrefix("OWNER:").removePrefix("DRIVER:").toIntOrNull() ?: 1
        if (numericId <= 0) numericId = 1

        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = """
                INSERT INTO rental_vehicles (
                    owner_id, name, model, vehicle_type, vehicle_number, daily_rate, 
                    description, features, image_urls, location, latitude, longitude,
                    seats, transmission, fuel_type
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent()
            conn.prepareStatement(sql).apply {
                setInt(1, numericId)
                setString(2, name)
                setString(3, model)
                setString(4, type)
                setString(5, number)
                setDouble(6, rate)
                setString(7, description)
                setString(8, features)
                setString(9, imageUrls)
                setString(10, location)
                if (lat != null) setDouble(11, lat) else setNull(11, java.sql.Types.DOUBLE)
                if (lng != null) setDouble(12, lng) else setNull(12, java.sql.Types.DOUBLE)
                setInt(13, seats ?: 5)
                setString(14, transmission ?: "Automatic")
                setString(15, fuelType ?: "Petrol")
                executeUpdate()
            }
        }
    }

    fun updateFleetVehicle(
        id: Int, name: String, model: String, type: String, number: String, rate: Double,
        description: String? = null, features: String? = null, imageUrls: String? = null,
        status: String? = null, seats: Int? = null, transmission: String? = null, fuelType: String? = null
    ) {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = """
                UPDATE rental_vehicles SET 
                    name = ?, model = ?, vehicle_type = ?, vehicle_number = ?, daily_rate = ?, 
                    description = ?, features = ?, image_urls = ?, status = COALESCE(?, status),
                    seats = COALESCE(?, seats), transmission = COALESCE(?, transmission), fuel_type = COALESCE(?, fuel_type)
                WHERE id = ?
            """.trimIndent()
            conn.prepareStatement(sql).apply {
                setString(1, name)
                setString(2, model)
                setString(3, type)
                setString(4, number)
                setDouble(5, rate)
                setString(6, description)
                setString(7, features)
                setString(8, imageUrls)
                setString(9, status)
                if (seats != null) setInt(10, seats) else setNull(10, java.sql.Types.INTEGER)
                setString(11, transmission)
                setString(12, fuelType)
                setInt(13, id)
                executeUpdate()
            }
        }
    }

    fun deleteFleetVehicle(id: Int) {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            conn.prepareStatement("DELETE FROM rental_vehicles WHERE id = ?").apply {
                setInt(1, id)
                executeUpdate()
            }
        }
    }

    fun getAllProducts(): List<Map<String, Any?>> {
        val list = mutableListOf<Map<String, Any?>>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.createStatement().executeQuery("SELECT * FROM products ORDER BY id DESC")
            while (rs.next()) {
                list.add(mapOf(
                    "id" to rs.getInt("id"),
                    "name" to rs.getString("name"),
                    "description" to rs.getString("description"),
                    "price" to rs.getDouble("price"),
                    "category" to rs.getString("category"),
                    "location" to rs.getString("location"),
                    "images" to (rs.getString("images")?.split(",")?.map { it.replace("\\", "/") } ?: emptyList<String>()),
                    "seller_id" to rs.getInt("seller_id")
                ))
            }
        }
        return list
    }

    fun getProduct(id: Int): Map<String, Any?>? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT * FROM products WHERE id = ?").apply { setInt(1, id) }.executeQuery()
            if (rs.next()) {
                return mapOf(
                    "id" to rs.getInt("id"),
                    "name" to rs.getString("name"),
                    "description" to rs.getString("description"),
                    "price" to rs.getDouble("price"),
                    "category" to rs.getString("category"),
                    "location" to rs.getString("location"),
                    "images" to (rs.getString("images")?.split(",")?.map { it.replace("\\", "/") } ?: emptyList<String>()),
                    "seller_id" to rs.getInt("seller_id")
                )
            }
        }
        return null
    }

    fun userExistsInAnyTable(email: String): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val s1 = conn.prepareStatement("SELECT 1 FROM drivers WHERE LOWER(TRIM(email)) = ?")
            s1.setString(1, email.lowercase())
            if (s1.executeQuery().next()) return true

            val s2 = conn.prepareStatement("SELECT 1 FROM customers WHERE LOWER(TRIM(email)) = ?")
            s2.setString(1, email.lowercase())
            if (s2.executeQuery().next()) return true

            val s3 = conn.prepareStatement("SELECT 1 FROM fleet_owners WHERE LOWER(TRIM(email)) = ?")
            s3.setString(1, email.lowercase())
            if (s3.executeQuery().next()) return true
        }
        return false
    }

    fun updateUserPassword(email: String, newPass: String) {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val hashedPassword = BCrypt.hashpw(newPass.trim(), BCrypt.gensalt())
            val tables = listOf("drivers", "customers", "fleet_owners")
            tables.forEach { table ->
                val sql = "UPDATE $table SET password = ?, updated_at = CURRENT_TIMESTAMP WHERE LOWER(TRIM(email)) = ?"
                conn.prepareStatement(sql).apply {
                    setString(1, hashedPassword)
                    setString(2, email.lowercase())
                    executeUpdate()
                }
            }
        }
    }

    fun terminateDriverAccount(id: Int) {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT firebase_uid FROM drivers WHERE id = ?").apply { setInt(1, id) }.executeQuery()
            if (rs.next()) {
                val uid = rs.getString("firebase_uid")
                if (!uid.isNullOrBlank()) {
                    try { FirebaseAuth.getInstance().deleteUser(uid) } catch (e: Exception) { println("Firebase Delete Error: ${e.message}") }
                }
            }
            conn.prepareStatement("UPDATE drivers SET status = 'TERMINATED', is_online = false, fcm_token = NULL WHERE id = ?").apply {
                setInt(1, id)
                executeUpdate()
            }
        }
    }

    fun terminateFleetOwnerAccount(id: Int) {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT firebase_uid FROM fleet_owners WHERE id = ?").apply { setInt(1, id) }.executeQuery()
            if (rs.next()) {
                val uid = rs.getString("firebase_uid")
                if (!uid.isNullOrBlank()) {
                    try { FirebaseAuth.getInstance().deleteUser(uid) } catch (e: Exception) { println("Firebase Delete Error: ${e.message}") }
                }
            }
            conn.prepareStatement("UPDATE fleet_owners SET status = 'TERMINATED' WHERE id = ?").apply { setInt(1, id); executeUpdate() }
        }
    }

    fun terminateCustomerAccount(id: Int) {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT firebase_uid FROM customers WHERE id = ?").apply { setInt(1, id) }.executeQuery()
            if (rs.next()) {
                val uid = rs.getString("firebase_uid")
                if (!uid.isNullOrBlank()) {
                    try { FirebaseAuth.getInstance().deleteUser(uid) } catch (e: Exception) { println("Firebase Delete Error: ${e.message}") }
                }
            }
            conn.prepareStatement("UPDATE customers SET is_active = false, fcm_token = NULL WHERE id = ?").apply { setInt(1, id); executeUpdate() }
        }
    }

    fun updateRentalDestination(rentalId: Int, location: String, lat: Double, lng: Double, stops: String?): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "UPDATE rentals SET destination_location = ?, destination_lat = ?, destination_lng = ?, stops = ? WHERE id = ?"
            val stmt = conn.prepareStatement(sql)
            stmt.setString(1, location)
            stmt.setDouble(2, lat)
            stmt.setDouble(3, lng)
            stmt.setString(4, stops)
            stmt.setInt(5, rentalId)
            return stmt.executeUpdate() > 0
        }
    }

    fun updateRentalStatus(id: Int, status: String, expectedStatus: String? = null): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            conn.autoCommit = false
            try {
                println("DEBUG: Updating Rental $id to status $status")
                val normalizedStatus = status.uppercase()

                var vId: Int? = null
                conn.prepareStatement("SELECT vehicle_id FROM rentals WHERE id = ?").use { stmt ->
                    stmt.setInt(1, id)
                    stmt.executeQuery().use { rs ->
                        if (rs.next()) {
                            vId = rs.getInt("vehicle_id")
                        }
                    }
                }

                if (vId != null) {
                    // Row lock the vehicle record FOR UPDATE to serialize concurrent approvals
                    var vehicleStatus = "AVAILABLE"
                    conn.prepareStatement("SELECT status, is_available FROM rental_vehicles WHERE id = ? FOR UPDATE").use { vStmt ->
                        vStmt.setInt(1, vId!!)
                        vStmt.executeQuery().use { vRs ->
                            if (vRs.next()) {
                                vehicleStatus = (vRs.getString("status") ?: "AVAILABLE").uppercase()
                            }
                        }
                    }

                    if (normalizedStatus == "ACTIVE") {
                        if (vehicleStatus == "MAINTENANCE" || vehicleStatus == "INACTIVE") {
                            conn.rollback()
                            println("Approval failed: Vehicle $vId is in $vehicleStatus state")
                            return false
                        }
                        // Check if another ACTIVE rental exists for the same vehicle
                        conn.prepareStatement("SELECT COUNT(*) FROM rentals WHERE vehicle_id = ? AND id != ? AND UPPER(status) = 'ACTIVE'").use { activeStmt ->
                            activeStmt.setInt(1, vId!!)
                            activeStmt.setInt(2, id)
                            activeStmt.executeQuery().use { activeRs ->
                                if (activeRs.next() && activeRs.getInt(1) > 0) {
                                    conn.rollback()
                                    println("Approval failed: Vehicle $vId already has an ACTIVE rental")
                                    return false
                                }
                            }
                        }
                    }
                }

                val sql = if (expectedStatus != null) {
                    "UPDATE rentals SET status = ? WHERE id = ? AND UPPER(status) = ?"
                } else {
                    "UPDATE rentals SET status = ? WHERE id = ?"
                }

                val rowsUpdated = conn.prepareStatement(sql).use { stmt ->
                    stmt.setString(1, normalizedStatus)
                    stmt.setInt(2, id)
                    if (expectedStatus != null) {
                        stmt.setString(3, expectedStatus.uppercase())
                    }
                    stmt.executeUpdate()
                }

                if (rowsUpdated == 0) {
                    conn.rollback()
                    return false
                }

                if (vId != null) {
                    syncVehicleAvailabilityStatus(conn, vId!!)
                }

                if (normalizedStatus == "PAID") {
                    conn.prepareStatement("UPDATE rentals SET payment_status = 'PAID' WHERE id = ?").use { stmt ->
                        stmt.setInt(1, id)
                        stmt.executeUpdate()
                    }
                }

                conn.commit()

                if (normalizedStatus in listOf("COMPLETED", "RETURNED", "CANCELLED", "REJECTED")) {
                    cleanupCustomerRentalLicence(id)
                }
                return true
            } catch (e: Exception) {
                conn.rollback()
                throw e
            }
        }
    }

    fun auditVehicleRentalInconsistencies(): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = """
                SELECT 
                    v.id AS vehicle_id,
                    v.owner_id AS fleet_owner_id,
                    v.status AS current_vehicle_status,
                    v.is_available AS current_is_available,
                    r.id AS rental_id,
                    r.status AS current_rental_status,
                    r.customer_id
                FROM rental_vehicles v
                JOIN rentals r ON r.vehicle_id = v.id
                WHERE r.status IN ('PENDING', 'BOOKED', 'PAID', 'ACTIVE', 'ASSIGNED', 'IN_PROGRESS')
                  AND (v.status = 'AVAILABLE' OR v.is_available = true)
                ORDER BY v.id DESC
            """.trimIndent()
            val rs = conn.createStatement().executeQuery(sql)
            while (rs.next()) {
                list.add(mapOf(
                    "vehicle_id" to rs.getInt("vehicle_id"),
                    "fleet_owner_id" to rs.getInt("fleet_owner_id"),
                    "current_vehicle_status" to (rs.getString("current_vehicle_status") ?: "AVAILABLE"),
                    "current_is_available" to rs.getBoolean("current_is_available"),
                    "rental_id" to rs.getInt("rental_id"),
                    "current_rental_status" to (rs.getString("current_rental_status") ?: "PENDING"),
                    "customer_id" to rs.getInt("customer_id")
                ))
            }
        }
        return list
    }

    fun getActiveCustomerIdForDriver(driverId: Int): Int? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "SELECT o.customer_id FROM deliveries d JOIN orders o ON d.order_id = o.id WHERE d.driver_id = ? AND d.status NOT IN ('DELIVERED', 'CANCELLED') LIMIT 1"
            val rs = conn.prepareStatement(sql).apply { setInt(1, driverId) }.executeQuery()
            if (rs.next()) return rs.getInt(1)
        }
        return null
    }

    fun getExpiredRentals(): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = """
                SELECT id, customer_id, vehicle_id, start_time, duration_hours 
                FROM rentals 
                WHERE status IN ('ACTIVE', 'IN_PROGRESS') 
                AND start_time IS NOT NULL
            """.trimIndent()
            val rs = conn.createStatement().executeQuery(sql)
            while (rs.next()) {
                list.add(mapOf(
                    "id" to rs.getInt("id"),
                    "customer_id" to rs.getInt("customer_id"),
                    "vehicle_id" to rs.getInt("vehicle_id"),
                    "start_time" to rs.getTimestamp("start_time"),
                    "duration_hours" to rs.getInt("duration_hours")
                ))
            }
        }
        return list
    }

    fun getTimedOutOrders(): List<Pair<Int, Int>> {
        val list = mutableListOf<Pair<Int, Int>>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = """
                SELECT id, customer_id 
                FROM orders 
                WHERE status = 'PENDING' 
                AND created_at < CURRENT_TIMESTAMP - interval '5 minutes'
            """.trimIndent()
            val rs = conn.createStatement().executeQuery(sql)
            while (rs.next()) {
                list.add(rs.getInt("id") to rs.getInt("customer_id"))
            }
        }
        return list
    }

    fun getRentalParticipants(rentalId: Int): RentalParticipants? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = """
                SELECT r.customer_id, v.owner_id, v.name as vehicle_name 
                FROM rentals r 
                JOIN rental_vehicles v ON r.vehicle_id = v.id 
                WHERE r.id = ?
            """.trimIndent()
            val stmt = conn.prepareStatement(sql)
            stmt.setInt(1, rentalId)
            val rs = stmt.executeQuery()
            if (rs.next()) {
                return RentalParticipants(
                    customerId = rs.getInt("customer_id"),
                    ownerId = rs.getInt("owner_id"),
                    vehicleName = rs.getString("vehicle_name")
                )
            }
        }
        return null
    }

    fun getVehicleOwnerInfo(vehicleId: Int): Pair<Int, String>? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = "SELECT owner_id, name FROM rental_vehicles WHERE id = ?"
            val stmt = conn.prepareStatement(sql)
            stmt.setInt(1, vehicleId)
            val rs = stmt.executeQuery()
            if (rs.next()) {
                return rs.getInt(1) to rs.getString(2)
            }
        }
        return null
    }

    fun getCustomerName(id: Int): String? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT name FROM customers WHERE id = ?").apply { setInt(1, id) }.executeQuery()
            if (rs.next()) return rs.getString(1)
        }
        return null
    }

    fun getCustomerPhone(id: Int): String? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT phone FROM customers WHERE id = ?").apply { setInt(1, id) }.executeQuery()
            if (rs.next()) return rs.getString(1)
        }
        return null
    }

    fun getCustomerProfilePic(id: Int): String? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT profile_picture FROM customers WHERE id = ?").apply { setInt(1, id) }.executeQuery()
            if (rs.next()) return rs.getString(1)
        }
        return null
    }

    fun getOrderStatusDetails(orderId: Int): OrderStatusResponse? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = """
                SELECT o.status, o.customer_id, o.verification_pin, o.total_amount, o.pickup_location, o.dropoff_location, d.id as delivery_id, d.driver_id, d.pickup_lat, d.pickup_lng, d.dropoff_lat, d.dropoff_lng, dr.full_name, dr.phone, dr.vehicle_type, 
                       dr.vehicle_model, dr.vehicle_number, dr.profile_picture, dr.rating, 
                       ds.latitude, ds.longitude, ds.bearing
                FROM orders o
                LEFT JOIN deliveries d ON o.id = d.order_id
                LEFT JOIN drivers dr ON d.driver_id = dr.id
                LEFT JOIN driver_stats ds ON dr.id = ds.driver_id
                WHERE o.id = ?
            """.trimIndent()
            val stmt = conn.prepareStatement(sql)
            stmt.setInt(1, orderId)
            val rs = stmt.executeQuery()
            if (rs.next()) {
                return OrderStatusResponse(
                    success = true,
                    status = rs.getString("status"),
                    orderId = orderId,
                    customerId = rs.getInt("customer_id"),
                    driverId = rs.getString("driver_id"),
                    driverName = rs.getString("full_name"),
                    driverPhone = rs.getString("phone"),
                    driverVehicle = rs.getString("vehicle_type"),
                    driverVehicleModel = rs.getString("vehicle_model")?.takeIf { it.isNotBlank() } ?: rs.getString("vehicle_type"),
                    driverVehicleNumber = rs.getString("vehicle_number"),
                    driverProfilePic = rs.getString("profile_picture"),
                    driverRating = rs.getDouble("rating"),
                    driverLat = rs.getDouble("latitude"),
                    driverLng = rs.getDouble("longitude"),
                    driverBearing = rs.getFloat("bearing"),
                    verificationPin = rs.getString("verification_pin"),
                    deliveryId = rs.getString("delivery_id"),
                    fare = rs.getDouble("total_amount"),
                    pickupLocation = rs.getString("pickup_location"),
                    dropOffLocation = rs.getString("dropoff_location"),
                    pickupLat = rs.getDouble("pickup_lat"),
                    pickupLng = rs.getDouble("pickup_lng"),
                    dropOffLat = rs.getDouble("dropoff_lat"),
                    dropOffLng = rs.getDouble("dropoff_lng")
                )
            }
        }
        return null
    }

    fun getActiveOrderForCustomer(customerId: Int): OrderStatusResponse? {
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = """
                    SELECT o.id as order_id
                    FROM orders o
                    WHERE o.customer_id = ? AND o.status NOT IN ('DELIVERED', 'CANCELLED')
                    ORDER BY o.id DESC LIMIT 1
                """.trimIndent()
                val stmt = conn.prepareStatement(sql)
                stmt.setInt(1, customerId)
                val rs = stmt.executeQuery()
                if (rs.next()) {
                    val orderId = rs.getInt("order_id")
                    return getOrderStatusDetails(orderId)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    fun cancelOrder(orderId: Int) {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            conn.prepareStatement("UPDATE orders SET status = 'CANCELLED' WHERE id = ?").apply { setInt(1, orderId); executeUpdate() }
            conn.prepareStatement("UPDATE deliveries SET status = 'CANCELLED' WHERE order_id = ?").apply { setInt(1, orderId); executeUpdate() }
        }
    }

    fun verifyOrderPin(orderId: Int, pin: String): Boolean {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT verification_pin FROM orders WHERE id = ?").apply { setInt(1, orderId) }.executeQuery()
            if (rs.next() && rs.getString(1) == pin) {
                conn.prepareStatement("UPDATE orders SET status = 'IN_PROGRESS' WHERE id = ?").apply { setInt(1, orderId); executeUpdate() }
                conn.prepareStatement("UPDATE deliveries SET status = 'IN_PROGRESS' WHERE order_id = ?").apply { setInt(1, orderId); executeUpdate() }
                return true
            }
        }
        return false
    }

    fun getDriverIdForOrder(orderId: Int): Int? {
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = "SELECT driver_id FROM deliveries WHERE (order_id = ? OR id = ?) AND driver_id IS NOT NULL AND driver_id > 0"
                val stmt = conn.prepareStatement(sql)
                stmt.setInt(1, orderId)
                stmt.setInt(2, orderId)
                val rsDel = stmt.executeQuery()
                if (rsDel.next()) {
                    val dId = rsDel.getInt(1)
                    if (dId > 0) return dId
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    fun getCustomerIdForOrder(orderId: Int): Int? {
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT customer_id FROM orders WHERE id = ?").apply { setInt(1, orderId) }.executeQuery()
            if (rs.next()) return rs.getInt(1)
        }
        return null
    }

    fun getReachedDeliveries(): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val sql = """
                SELECT d.id, d.order_id, d.driver_id, o.customer_id
                FROM deliveries d
                JOIN orders o ON d.order_id = o.id
                JOIN driver_stats ds ON d.driver_id = ds.driver_id
                WHERE d.status = 'IN_PROGRESS'
                AND d.dropoff_lat IS NOT NULL AND d.dropoff_lng IS NOT NULL
                AND ds.latitude IS NOT NULL AND ds.longitude IS NOT NULL
                AND (6371 * acos(least(1.0, cos(radians(d.dropoff_lat)) * cos(radians(ds.latitude)) * cos(radians(ds.longitude) - radians(d.dropoff_lng)) + sin(radians(d.dropoff_lat)) * sin(radians(ds.latitude))))) <= 0.15
            """.trimIndent()
            val rs = conn.createStatement().executeQuery(sql)
            while (rs.next()) {
                list.add(mapOf(
                    "deliveryId" to rs.getInt("id"),
                    "orderId" to rs.getInt("order_id"),
                    "driverId" to rs.getInt("driver_id"),
                    "customerId" to rs.getInt("customer_id")
                ))
            }
        }
        return list
    }

    fun getUserFcmToken(userId: Int, type: String): String? {
        val table = if (type == "customer") "customers" else "drivers"
        DatabaseInitializer.getDataSource().connection.use { conn ->
            val rs = conn.prepareStatement("SELECT fcm_token FROM $table WHERE id = ?").apply { setInt(1, userId) }.executeQuery()
            if (rs.next()) return rs.getString(1)
        }
        return null
    }

    fun saveChatMessage(msg: Message): Message {
        var savedId = msg.id
        var createdAtStr = msg.createdAt
        if (createdAtStr.isBlank()) {
            createdAtStr = java.time.Instant.now().toString()
        }

        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = """
                    INSERT INTO chat_messages (conversation_id, sender_type, sender_id, body, is_read, created_at)
                    VALUES (?, ?, ?, ?, ?, COALESCE(?::timestamp, CURRENT_TIMESTAMP))
                    RETURNING id, created_at
                """.trimIndent()
                val stmt = conn.prepareStatement(sql).apply {
                    setInt(1, msg.conversationId)
                    setString(2, msg.senderType)
                    setInt(3, msg.senderId)
                    setString(4, msg.body)
                    setBoolean(5, msg.read)
                    setString(6, createdAtStr)
                }
                val rs = stmt.executeQuery()
                if (rs.next()) {
                    savedId = rs.getInt("id")
                    val ts = rs.getTimestamp("created_at")
                    if (ts != null) {
                        createdAtStr = ts.toInstant().toString()
                    }
                }
            }
        } catch (e: Exception) {
            println("DB Save Chat Message Error: ${e.message}")
        }

        val result = msg.copy(id = savedId, createdAt = createdAtStr)
        try {
            RedisManager.saveChatMessage(msg.conversationId, com.google.gson.Gson().toJson(result))
        } catch (e: Exception) {
            println("Redis Save Chat Message Error: ${e.message}")
        }
        return result
    }

    fun getChatHistory(convId: Int): List<Message> {
        val messages = mutableListOf<Message>()
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = """
                    SELECT id, conversation_id, sender_type, sender_id, body, is_read, created_at
                    FROM chat_messages
                    WHERE conversation_id = ?
                    ORDER BY id ASC
                """.trimIndent()
                val stmt = conn.prepareStatement(sql).apply { setInt(1, convId) }
                val rs = stmt.executeQuery()
                while (rs.next()) {
                    val ts = rs.getTimestamp("created_at")
                    messages.add(
                        Message(
                            id = rs.getInt("id"),
                            conversationId = rs.getInt("conversation_id"),
                            senderType = rs.getString("sender_type") ?: "user",
                            senderId = rs.getInt("sender_id"),
                            body = rs.getString("body") ?: "",
                            createdAt = ts?.toInstant()?.toString() ?: "",
                            read = rs.getBoolean("is_read")
                        )
                    )
                }
            }
        } catch (e: Exception) {
            println("DB Get Chat History Error: ${e.message}")
        }

        if (messages.isNotEmpty()) {
            return messages
        }

        return try {
            val jsonList = RedisManager.getChatHistory(convId)
            val gson = com.google.gson.Gson()
            jsonList.map { gson.fromJson(it, Message::class.java) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun getSupportConversations(statusFilter: String? = null, searchQuery: String? = null, regionFilter: String? = null): List<Map<String, Any>> {
        val conversations = mutableListOf<Map<String, Any>>()
        val convIdsSeen = mutableSetOf<Int>()

        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = """
                    SELECT c.conversation_id, c.body, c.sender_type, c.created_at,
                        (SELECT COUNT(*) FROM chat_messages m WHERE m.conversation_id = c.conversation_id AND m.is_read = false AND m.sender_type NOT IN ('admin', 'support')) as unread_count
                    FROM chat_messages c
                    JOIN (
                        SELECT conversation_id, MAX(id) as max_id
                        FROM chat_messages
                        WHERE conversation_id >= 1000000
                        GROUP BY conversation_id
                    ) latest ON c.conversation_id = latest.conversation_id AND c.id = latest.max_id
                    ORDER BY c.created_at DESC
                """.trimIndent()
                val stmt = conn.prepareStatement(sql)
                val rs = stmt.executeQuery()

                while (rs.next()) {
                    val convId = rs.getInt("conversation_id")
                    convIdsSeen.add(convId)
                    val lastMsg = rs.getString("body") ?: ""
                    val lastSenderType = rs.getString("sender_type") ?: ""
                    val lastMsgTime = rs.getTimestamp("created_at")?.toInstant()?.toString() ?: ""
                    val unreadCount = rs.getInt("unread_count")

                    val convMap = buildConversationMap(conn, convId, lastMsg, lastSenderType, lastMsgTime, unreadCount)
                    if (convMap != null) {
                        conversations.add(convMap)
                    }
                }
            }
        } catch (e: Exception) {
            println("DB Get Support Conversations Error: ${e.message}")
        }

        try {
            val redisConvIds = RedisManager.getActiveConversationIds().filter { it >= 1000000 }
            DatabaseInitializer.getDataSource().connection.use { conn ->
                for (convId in redisConvIds) {
                    if (convId !in convIdsSeen) {
                        convIdsSeen.add(convId)
                        val history = RedisManager.getChatHistory(convId)
                        val lastMsgObj = history.lastOrNull()?.let {
                            try { com.google.gson.Gson().fromJson(it, Message::class.java) } catch (_: Exception) { null }
                        }
                        val lastMsg = lastMsgObj?.body ?: "Active support session"
                        val lastSenderType = lastMsgObj?.senderType ?: "user"
                        val lastMsgTime = lastMsgObj?.createdAt ?: java.time.Instant.now().toString()
                        val unreadCount = 0

                        val convMap = buildConversationMap(conn, convId, lastMsg, lastSenderType, lastMsgTime, unreadCount)
                        if (convMap != null) {
                            conversations.add(convMap)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            println("Redis Active Conversations Fallback Error: ${e.message}")
        }

        var filtered = conversations.toList()
        if (!statusFilter.isNullOrBlank()) {
            filtered = when (statusFilter.lowercase()) {
                "unread" -> filtered.filter { (it["unreadCount"] as? Int ?: 0) > 0 }
                "active" -> filtered.filter { (it["unreadCount"] as? Int ?: 0) > 0 || (it["lastSenderType"] as? String) !in listOf("admin", "support") }
                "resolved" -> filtered.filter { (it["unreadCount"] as? Int ?: 0) == 0 && (it["lastSenderType"] as? String) in listOf("admin", "support") }
                else -> filtered
            }
        }

        if (!regionFilter.isNullOrBlank()) {
            filtered = filtered.filter { conv ->
                val r = (conv["region"] as? String) ?: ""
                r.isBlank() || r.equals(regionFilter, ignoreCase = true)
            }
        }

        if (!searchQuery.isNullOrBlank()) {
            val q = searchQuery.trim().lowercase()
            filtered = filtered.filter { conv ->
                val name = (conv["name"] as? String ?: "").lowercase()
                val phone = (conv["phone"] as? String ?: "").lowercase()
                val email = (conv["email"] as? String ?: "").lowercase()
                val vehicle = (conv["vehicleNumber"] as? String ?: "").lowercase()
                val msg = (conv["lastMessage"] as? String ?: "").lowercase()
                name.contains(q) || phone.contains(q) || email.contains(q) || vehicle.contains(q) || msg.contains(q)
            }
        }

        return filtered
    }

    private fun buildConversationMap(
        conn: Connection,
        convId: Int,
        lastMsg: String,
        lastSenderType: String,
        lastMsgTime: String,
        unreadCount: Int
    ): Map<String, Any>? {
        return if (convId >= 2000000) {
            val customerId = convId - 2000000
            val stmt = conn.prepareStatement("SELECT id, name, phone, email, profile_picture FROM customers WHERE id = ?")
            stmt.setInt(1, customerId)
            val rs = stmt.executeQuery()
            if (rs.next()) {
                mapOf(
                    "conversationId" to convId,
                    "userId" to customerId,
                    "userType" to "CUSTOMER",
                    "name" to (rs.getString("name") ?: "Customer $customerId"),
                    "phone" to (rs.getString("phone") ?: ""),
                    "email" to (rs.getString("email") ?: ""),
                    "profilePic" to (rs.getString("profile_picture") ?: ""),
                    "vehicleNumber" to "",
                    "isOnline" to true,
                    "lastMessage" to lastMsg,
                    "lastSenderType" to lastSenderType,
                    "lastMessageTime" to lastMsgTime,
                    "unreadCount" to unreadCount
                )
            } else null
        } else {
            val driverId = convId - 1000000
            val stmt = conn.prepareStatement("SELECT id, full_name, phone, email, profile_picture, vehicle_number, vehicle_type, is_online, status, region FROM drivers WHERE id = ?")
            stmt.setInt(1, driverId)
            val rs = stmt.executeQuery()
            if (rs.next()) {
                mapOf(
                    "conversationId" to convId,
                    "userId" to driverId,
                    "userType" to "DRIVER",
                    "name" to (rs.getString("full_name") ?: "Driver $driverId"),
                    "phone" to (rs.getString("phone") ?: ""),
                    "email" to (rs.getString("email") ?: ""),
                    "profilePic" to (rs.getString("profile_picture") ?: ""),
                    "vehicleNumber" to (rs.getString("vehicle_number") ?: ""),
                    "vehicleType" to (rs.getString("vehicle_type") ?: ""),
                    "isOnline" to rs.getBoolean("is_online"),
                    "status" to (rs.getString("status") ?: "APPROVED"),
                    "region" to (rs.getString("region") ?: ""),
                    "lastMessage" to lastMsg,
                    "lastSenderType" to lastSenderType,
                    "lastMessageTime" to lastMsgTime,
                    "unreadCount" to unreadCount
                )
            } else null
        }
    }

    fun searchDirectoryUsers(query: String): List<Map<String, Any>> {
        val results = mutableListOf<Map<String, Any>>()
        val q = "%${query.trim().lowercase()}%"

        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val driverSql = """
                    SELECT id, full_name, phone, email, profile_picture, vehicle_number, vehicle_type, is_online, status
                    FROM drivers
                    WHERE LOWER(full_name) LIKE ? OR phone LIKE ? OR LOWER(email) LIKE ? OR LOWER(COALESCE(vehicle_number, '')) LIKE ?
                    ORDER BY id DESC LIMIT 20
                """.trimIndent()
                val stmtD = conn.prepareStatement(driverSql).apply {
                    setString(1, q)
                    setString(2, q)
                    setString(3, q)
                    setString(4, q)
                }
                val rsD = stmtD.executeQuery()
                while (rsD.next()) {
                    val dId = rsD.getInt("id")
                    results.add(
                        mapOf(
                            "conversationId" to (1000000 + dId),
                            "userId" to dId,
                            "userType" to "DRIVER",
                            "name" to (rsD.getString("full_name") ?: "Driver $dId"),
                            "phone" to (rsD.getString("phone") ?: ""),
                            "email" to (rsD.getString("email") ?: ""),
                            "profilePic" to (rsD.getString("profile_picture") ?: ""),
                            "vehicleNumber" to (rsD.getString("vehicle_number") ?: ""),
                            "vehicleType" to (rsD.getString("vehicle_type") ?: ""),
                            "isOnline" to rsD.getBoolean("is_online"),
                            "status" to (rsD.getString("status") ?: "APPROVED")
                        )
                    )
                }

                val customerSql = """
                    SELECT id, name, phone, email, profile_picture
                    FROM customers
                    WHERE LOWER(name) LIKE ? OR phone LIKE ? OR LOWER(email) LIKE ?
                    ORDER BY id DESC LIMIT 20
                """.trimIndent()
                val stmtC = conn.prepareStatement(customerSql).apply {
                    setString(1, q)
                    setString(2, q)
                    setString(3, q)
                }
                val rsC = stmtC.executeQuery()
                while (rsC.next()) {
                    val cId = rsC.getInt("id")
                    results.add(
                        mapOf(
                            "conversationId" to (2000000 + cId),
                            "userId" to cId,
                            "userType" to "CUSTOMER",
                            "name" to (rsC.getString("name") ?: "Customer $cId"),
                            "phone" to (rsC.getString("phone") ?: ""),
                            "email" to (rsC.getString("email") ?: ""),
                            "profilePic" to (rsC.getString("profile_picture") ?: ""),
                            "vehicleNumber" to "",
                            "isOnline" to true,
                            "status" to "ACTIVE"
                        )
                    )
                }
            }
        } catch (e: Exception) {
            println("DB Search Directory Error: ${e.message}")
        }

        return results
    }

    fun markConversationAsRead(convId: Int) {
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val stmt = conn.prepareStatement("UPDATE chat_messages SET is_read = true WHERE conversation_id = ? AND sender_type NOT IN ('admin', 'support')")
                stmt.setInt(1, convId)
                stmt.executeUpdate()
            }
        } catch (e: Exception) {
            println("DB Mark Read Error: ${e.message}")
        }
    }

    // Notification & Outbox Persistence Operations
    fun createPersistentNotificationWithOutbox(
        userId: Int,
        userType: String,
        title: String,
        message: String,
        type: String,
        rentalId: Int? = null,
        bookingCode: String? = null,
        vehicleId: Int? = null,
        targetScreen: String? = null,
        actionPayload: String? = null
    ): Int {
        var notificationId = 0
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                conn.autoCommit = false
                try {
                    val sqlNotif = """
                        INSERT INTO notifications (user_id, user_type, title, message, type, rental_id, booking_code, vehicle_id, target_screen, action_payload)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                    """.trimIndent()
                    val stmtNotif = conn.prepareStatement(sqlNotif)
                    stmtNotif.setInt(1, userId)
                    stmtNotif.setString(2, userType.lowercase())
                    stmtNotif.setString(3, title)
                    stmtNotif.setString(4, message)
                    stmtNotif.setString(5, type)
                    if (rentalId != null) stmtNotif.setInt(6, rentalId) else stmtNotif.setNull(6, java.sql.Types.INTEGER)
                    stmtNotif.setString(7, bookingCode)
                    if (vehicleId != null) stmtNotif.setInt(8, vehicleId) else stmtNotif.setNull(8, java.sql.Types.INTEGER)
                    stmtNotif.setString(9, targetScreen)
                    stmtNotif.setString(10, actionPayload)

                    val rs = stmtNotif.executeQuery()
                    if (rs.next()) {
                        notificationId = rs.getInt(1)
                    }

                    if (notificationId > 0) {
                        val payloadMap = mutableMapOf<String, Any>(
                            "notification_id" to notificationId,
                            "id" to notificationId,
                            "title" to title,
                            "message" to message,
                            "type" to type,
                            "is_unread" to true
                        )
                        if (rentalId != null) payloadMap["rental_id"] = rentalId
                        if (bookingCode != null) payloadMap["booking_code"] = bookingCode
                        if (vehicleId != null) payloadMap["vehicle_id"] = vehicleId
                        if (targetScreen != null) payloadMap["target_screen"] = targetScreen
                        if (actionPayload != null) payloadMap["action_payload"] = actionPayload

                        val payloadJson = com.google.gson.Gson().toJson(payloadMap)

                        val sqlOutbox = """
                            INSERT INTO notification_outbox (notification_id, event_type, recipient_user_id, recipient_role, payload, status)
                            VALUES (?, ?, ?, ?, ?, 'PENDING')
                        """.trimIndent()
                        val stmtOutbox = conn.prepareStatement(sqlOutbox)
                        stmtOutbox.setInt(1, notificationId)
                        stmtOutbox.setString(2, type)
                        stmtOutbox.setInt(3, userId)
                        stmtOutbox.setString(4, userType.lowercase())
                        stmtOutbox.setString(5, payloadJson)
                        stmtOutbox.executeUpdate()
                    }

                    conn.commit()
                } catch (e: Exception) {
                    conn.rollback()
                    println("DB Error inserting persistent notification: ${e.message}")
                } finally {
                    conn.autoCommit = true
                }
            }
        } catch (e: Exception) {
            println("DB Connection Error in createPersistentNotification: ${e.message}")
        }
        return notificationId
    }

    fun getUserNotifications(userId: Int, userType: String, category: String? = null, limit: Int = 50, offset: Int = 0): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val baseSql = StringBuilder("SELECT * FROM notifications WHERE user_id = ? AND user_type ILIKE ?")
                if (!category.isNullOrBlank() && !category.equals("All", ignoreCase = true)) {
                    baseSql.append(" AND type ILIKE ?")
                }
                baseSql.append(" ORDER BY id DESC LIMIT ? OFFSET ?")

                val stmt = conn.prepareStatement(baseSql.toString())
                var pIdx = 1
                stmt.setInt(pIdx++, userId)
                stmt.setString(pIdx++, userType)
                if (!category.isNullOrBlank() && !category.equals("All", ignoreCase = true)) {
                    stmt.setString(pIdx++, "%$category%")
                }
                stmt.setInt(pIdx++, limit)
                stmt.setInt(pIdx++, offset)

                val rs = stmt.executeQuery()
                val sdf = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
                while (rs.next()) {
                    val createdAtTs = rs.getTimestamp("created_at")
                    val createdAtStr = if (createdAtTs != null) sdf.format(createdAtTs) else ""
                    val readAtTs = rs.getTimestamp("read_at")
                    val readAtStr = if (readAtTs != null) sdf.format(readAtTs) else null

                    val item = mutableMapOf<String, Any>(
                        "id" to rs.getInt("id"),
                        "notification_id" to rs.getInt("id"),
                        "user_id" to rs.getInt("user_id"),
                        "user_type" to rs.getString("user_type"),
                        "title" to rs.getString("title"),
                        "message" to rs.getString("message"),
                        "text" to rs.getString("message"),
                        "type" to rs.getString("type"),
                        "is_read" to rs.getBoolean("is_read"),
                        "is_unread" to !rs.getBoolean("is_read"),
                        "created_at" to createdAtStr,
                        "time" to createdAtStr
                    )
                    rs.getInt("rental_id").let { if (!rs.wasNull()) item["rental_id"] = it }
                    rs.getString("booking_code")?.let { item["booking_code"] = it }
                    rs.getInt("vehicle_id").let { if (!rs.wasNull()) item["vehicle_id"] = it }
                    rs.getString("target_screen")?.let { item["target_screen"] = it }
                    rs.getString("action_payload")?.let { item["action_payload"] = it }
                    if (readAtStr != null) item["read_at"] = readAtStr

                    list.add(item)
                }
            }
        } catch (e: Exception) {
            println("DB Get User Notifications Error: ${e.message}")
        }
        return list
    }

    fun getUnreadNotificationCount(userId: Int, userType: String): Int {
        var count = 0
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val stmt = conn.prepareStatement("SELECT COUNT(*) FROM notifications WHERE user_id = ? AND user_type ILIKE ? AND is_read = FALSE")
                stmt.setInt(1, userId)
                stmt.setString(2, userType)
                val rs = stmt.executeQuery()
                if (rs.next()) {
                    count = rs.getInt(1)
                }
            }
        } catch (e: Exception) {
            println("DB Get Unread Count Error: ${e.message}")
        }
        return count
    }

    fun markNotificationAsRead(notificationId: Int, userId: Int, userType: String): Boolean {
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val stmt = conn.prepareStatement("UPDATE notifications SET is_read = TRUE, read_at = CURRENT_TIMESTAMP WHERE id = ? AND user_id = ? AND user_type ILIKE ?")
                stmt.setInt(1, notificationId)
                stmt.setInt(2, userId)
                stmt.setString(3, userType)
                return stmt.executeUpdate() > 0
            }
        } catch (e: Exception) {
            println("DB Mark Notification Read Error: ${e.message}")
        }
        return false
    }

    fun markNotificationAsUnread(notificationId: Int, userId: Int, userType: String): Boolean {
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val stmt = conn.prepareStatement("UPDATE notifications SET is_read = FALSE, read_at = NULL WHERE id = ? AND user_id = ? AND user_type ILIKE ?")
                stmt.setInt(1, notificationId)
                stmt.setInt(2, userId)
                stmt.setString(3, userType)
                return stmt.executeUpdate() > 0
            }
        } catch (e: Exception) {
            println("DB Mark Notification Unread Error: ${e.message}")
        }
        return false
    }

    fun markAllNotificationsAsRead(userId: Int, userType: String): Boolean {
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val stmt = conn.prepareStatement("UPDATE notifications SET is_read = TRUE, read_at = CURRENT_TIMESTAMP WHERE user_id = ? AND user_type ILIKE ? AND is_read = FALSE")
                stmt.setInt(1, userId)
                stmt.setString(2, userType)
                return stmt.executeUpdate() >= 0
            }
        } catch (e: Exception) {
            println("DB Mark All Read Error: ${e.message}")
        }
        return false
    }

    fun deleteNotification(notificationId: Int, userId: Int, userType: String): Boolean {
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val stmt = conn.prepareStatement("DELETE FROM notifications WHERE id = ? AND user_id = ? AND user_type ILIKE ?")
                stmt.setInt(1, notificationId)
                stmt.setInt(2, userId)
                stmt.setString(3, userType)
                return stmt.executeUpdate() > 0
            }
        } catch (e: Exception) {
            println("DB Delete Notification Error: ${e.message}")
        }
        return false
    }

    fun clearUserNotifications(userId: Int, userType: String): Boolean {
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val stmt = conn.prepareStatement("DELETE FROM notifications WHERE user_id = ? AND user_type ILIKE ?")
                stmt.setInt(1, userId)
                stmt.setString(2, userType)
                return stmt.executeUpdate() >= 0
            }
        } catch (e: Exception) {
            println("DB Clear Notifications Error: ${e.message}")
        }
        return false
    }

    fun claimPendingOutboxEvents(limit: Int = 50, staleLeaseMinutes: Int = 5): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                conn.autoCommit = false
                try {
                    val selectSql = """
                        SELECT id FROM notification_outbox 
                        WHERE (status = 'PENDING' OR (status = 'PROCESSING' AND last_attempt_at < CURRENT_TIMESTAMP - (INTERVAL '1 minute' * ?))) 
                          AND next_retry_at <= CURRENT_TIMESTAMP 
                        ORDER BY id ASC LIMIT ? 
                        FOR UPDATE SKIP LOCKED
                    """.trimIndent()

                    val stmtSelect = conn.prepareStatement(selectSql)
                    stmtSelect.setInt(1, staleLeaseMinutes)
                    stmtSelect.setInt(2, limit)

                    val rsSelect = stmtSelect.executeQuery()
                    val claimedIds = mutableListOf<Int>()
                    while (rsSelect.next()) {
                        claimedIds.add(rsSelect.getInt("id"))
                    }
                    rsSelect.close()
                    stmtSelect.close()

                    if (claimedIds.isNotEmpty()) {
                        val placeholders = claimedIds.joinToString(",") { "?" }
                        val updateSql = """
                            UPDATE notification_outbox 
                            SET status = 'PROCESSING', last_attempt_at = CURRENT_TIMESTAMP 
                            WHERE id IN ($placeholders) 
                            RETURNING *
                        """.trimIndent()

                        val stmtUpdate = conn.prepareStatement(updateSql)
                        claimedIds.forEachIndexed { idx, id -> stmtUpdate.setInt(idx + 1, id) }
                        val rsUpdate = stmtUpdate.executeQuery()

                        while (rsUpdate.next()) {
                            val notifIdVal = rsUpdate.getInt("notification_id")
                            val wsDeliveredTs = rsUpdate.getTimestamp("delivered_ws_at")
                            val fcmDeliveredTs = rsUpdate.getTimestamp("delivered_fcm_at")
                            val item = mutableMapOf<String, Any>(
                                "id" to rsUpdate.getInt("id"),
                                "event_type" to rsUpdate.getString("event_type"),
                                "recipient_user_id" to rsUpdate.getInt("recipient_user_id"),
                                "recipient_role" to rsUpdate.getString("recipient_role"),
                                "payload" to rsUpdate.getString("payload"),
                                "attempt_count" to rsUpdate.getInt("attempt_count"),
                                "status" to rsUpdate.getString("status"),
                                "already_delivered_ws" to (wsDeliveredTs != null),
                                "already_delivered_fcm" to (fcmDeliveredTs != null)
                            )
                            if (!rsUpdate.wasNull()) {
                                item["notification_id"] = notifIdVal
                            }
                            list.add(item)
                        }
                        rsUpdate.close()
                        stmtUpdate.close()
                    }

                    conn.commit()
                } catch (e: Exception) {
                    conn.rollback()
                    println("DB Error claiming pending outbox events: ${e.message}")
                } finally {
                    conn.autoCommit = true
                }
            }
        } catch (e: Exception) {
            println("DB Connection Error in claimPendingOutboxEvents: ${e.message}")
        }
        return list
    }

    fun getOutboxEventById(outboxId: Int): Map<String, Any>? {
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val stmt = conn.prepareStatement("SELECT * FROM notification_outbox WHERE id = ?")
                stmt.setInt(1, outboxId)
                val rs = stmt.executeQuery()
                if (rs.next()) {
                    val notifIdVal = rs.getInt("notification_id")
                    val item = mutableMapOf<String, Any>(
                        "id" to rs.getInt("id"),
                        "event_type" to rs.getString("event_type"),
                        "recipient_user_id" to rs.getInt("recipient_user_id"),
                        "recipient_role" to rs.getString("recipient_role"),
                        "payload" to rs.getString("payload"),
                        "status" to rs.getString("status"),
                        "attempt_count" to rs.getInt("attempt_count")
                    )
                    if (!rs.wasNull()) {
                        item["notification_id"] = notifIdVal
                    } else {
                        item["notification_id_is_null"] = true
                    }
                    return item
                }
            }
        } catch (e: Exception) {
            println("DB Get Outbox By ID Error: ${e.message}")
        }
        return null
    }

    fun getPendingOutboxEvents(limit: Int = 50): List<Map<String, Any>> {
        val list = mutableListOf<Map<String, Any>>()
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = "SELECT * FROM notification_outbox WHERE status = 'PENDING' AND next_retry_at <= CURRENT_TIMESTAMP ORDER BY id ASC LIMIT ?"
                val stmt = conn.prepareStatement(sql)
                stmt.setInt(1, limit)
                val rs = stmt.executeQuery()
                while (rs.next()) {
                    list.add(mapOf(
                        "id" to rs.getInt("id"),
                        "notification_id" to rs.getInt("notification_id"),
                        "event_type" to rs.getString("event_type"),
                        "recipient_user_id" to rs.getInt("recipient_user_id"),
                        "recipient_role" to rs.getString("recipient_role"),
                        "payload" to rs.getString("payload"),
                        "attempt_count" to rs.getInt("attempt_count")
                    ))
                }
            }
        } catch (e: Exception) {
            println("DB Get Outbox Error: ${e.message}")
        }
        return list
    }

    fun markOutboxEventProcessing(ids: List<Int>): Boolean {
        if (ids.isEmpty()) return true
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val placeholders = ids.joinToString(",") { "?" }
                val sql = "UPDATE notification_outbox SET status = 'PROCESSING', last_attempt_at = CURRENT_TIMESTAMP WHERE id IN ($placeholders)"
                val stmt = conn.prepareStatement(sql)
                ids.forEachIndexed { index, id -> stmt.setInt(index + 1, id) }
                stmt.executeUpdate()
                return true
            }
        } catch (e: Exception) {
            println("DB Mark Outbox Processing Error: ${e.message}")
        }
        return false
    }

    fun updateOutboxEventStatus(outboxId: Int, status: String, lastError: String? = null, wsDelivered: Boolean = false, fcmDelivered: Boolean = false) {
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = """
                    UPDATE notification_outbox 
                    SET status = ?, 
                        attempt_count = attempt_count + 1, 
                        last_attempt_at = CURRENT_TIMESTAMP, 
                        next_retry_at = CURRENT_TIMESTAMP + (INTERVAL '1 second' * (POWER(2, LEAST(attempt_count, 10)) * 10)),
                        last_error = COALESCE(?, last_error),
                        delivered_ws_at = CASE WHEN ? THEN CURRENT_TIMESTAMP ELSE delivered_ws_at END,
                        delivered_fcm_at = CASE WHEN ? THEN CURRENT_TIMESTAMP ELSE delivered_fcm_at END
                    WHERE id = ?
                """.trimIndent()
                val stmt = conn.prepareStatement(sql)
                stmt.setString(1, status)
                stmt.setString(2, lastError)
                stmt.setBoolean(3, wsDelivered)
                stmt.setBoolean(4, fcmDelivered)
                stmt.setInt(5, outboxId)
                stmt.executeUpdate()
            }
        } catch (e: Exception) {
            println("DB Update Outbox Status Error: ${e.message}")
        }
    }

    // --- CUSTOMER RENTAL DRIVING LICENCE (REDIS ENCRYPTED) METHODS ---

    fun saveCustomerRentalLicence(rentalId: Int, imageBytes: ByteArray, mimeType: String = "image/jpeg"): Boolean {
        val storedInRedis = RedisManager.storeCustomerRentalLicence(rentalId, imageBytes, mimeType)
        if (storedInRedis) {
            try {
                DatabaseInitializer.getDataSource().connection.use { conn ->
                    conn.prepareStatement("UPDATE rentals SET customer_licence_ref = ?, customer_licence_uploaded_at = CURRENT_TIMESTAMP WHERE id = ?").use { stmt ->
                        stmt.setString(1, "REDIS:${RedisManager.licenceKey(rentalId)}")
                        stmt.setInt(2, rentalId)
                        stmt.executeUpdate()
                    }
                }
            } catch (e: Exception) {
                println("Postgres customer_licence_ref update error: ${e.message}")
            }
            return true
        }
        return false
    }

    fun getCustomerRentalLicence(rentalId: Int): Pair<ByteArray, String>? {
        return RedisManager.getCustomerRentalLicence(rentalId)
    }

    fun cleanupCustomerRentalLicence(rentalId: Int) {
        val deleted = RedisManager.deleteCustomerRentalLicence(rentalId)
        if (!deleted) {
            queuePendingLicenceCleanup(rentalId, "DELETE", "Redis delete failed")
        }
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                conn.prepareStatement("UPDATE rentals SET customer_licence_ref = NULL WHERE id = ?").use { stmt ->
                    stmt.setInt(1, rentalId)
                    stmt.executeUpdate()
                }
            }
        } catch (e: Exception) {
            println("Postgres clear customer_licence_ref error: ${e.message}")
        }
    }

    fun queuePendingLicenceCleanup(rentalId: Int, action: String = "DELETE", error: String? = null) {
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                conn.prepareStatement("INSERT INTO pending_licence_cleanups (rental_id, action, last_error) VALUES (?, ?, ?)").use { stmt ->
                    stmt.setInt(1, rentalId)
                    stmt.setString(2, action)
                    stmt.setString(3, error)
                    stmt.executeUpdate()
                }
            }
        } catch (e: Exception) {
            println("Error queuing pending licence cleanup: ${e.message}")
        }
    }

    fun processPendingLicenceCleanups() {
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                conn.prepareStatement("SELECT id, rental_id FROM pending_licence_cleanups LIMIT 20").use { stmt ->
                    val rs = stmt.executeQuery()
                    while (rs.next()) {
                        val rowId = rs.getInt("id")
                        val rentalId = rs.getInt("rental_id")
                        val deleted = RedisManager.deleteCustomerRentalLicence(rentalId)
                        if (deleted) {
                            conn.prepareStatement("DELETE FROM pending_licence_cleanups WHERE id = ?").use { delStmt ->
                                delStmt.setInt(1, rowId)
                                delStmt.executeUpdate()
                            }
                        } else {
                            conn.prepareStatement("UPDATE pending_licence_cleanups SET retry_count = retry_count + 1, last_error = 'Retry failed' WHERE id = ?").use { upStmt ->
                                upStmt.setInt(1, rowId)
                                upStmt.executeUpdate()
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            println("Error processing pending licence cleanups: ${e.message}")
        }
    }

    fun renewActiveRentalLicenceTTLs() {
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sqlActive = "SELECT id FROM rentals WHERE status IN ('PENDING', 'PENDING_OWNER_APPROVAL', 'APPROVED_AWAITING_PAYMENT', 'BOOKED', 'ACTIVE', 'RETURN_PENDING', 'OVERDUE')"
                conn.createStatement().executeQuery(sqlActive).use { rs ->
                    while (rs.next()) {
                        val rentalId = rs.getInt("id")
                        if (RedisManager.hasCustomerRentalLicence(rentalId)) {
                            RedisManager.renewCustomerRentalLicenceTTL(rentalId)
                        }
                    }
                }

                val sqlEnded = "SELECT id FROM rentals WHERE status IN ('COMPLETED', 'RETURNED', 'CANCELLED', 'REJECTED')"
                conn.createStatement().executeQuery(sqlEnded).use { rs ->
                    while (rs.next()) {
                        val rentalId = rs.getInt("id")
                        if (RedisManager.hasCustomerRentalLicence(rentalId)) {
                            cleanupCustomerRentalLicence(rentalId)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            println("Error renewing active rental licence TTLs: ${e.message}")
        }
    }

    suspend fun searchPopularDestinations(
        query: String,
        biasLat: Double? = null,
        biasLng: Double? = null,
        limit: Int = 15
    ): List<Map<String, Any?>> {
        val cleanQuery = query.trim()
        if (cleanQuery.length < 2) return emptyList()

        val normalizedQuery = cleanQuery.lowercase()
        val localResults = mutableListOf<Map<String, Any?>>()

        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = """
                    SELECT name, normalized_name, display_address, latitude, longitude, region, district, locality, category, source, osm_type, osm_id, is_verified, selection_count, successful_trip_count
                    FROM popular_destinations 
                    WHERE normalized_name ILIKE ? OR display_address ILIKE ?
                    ORDER BY 
                        CASE 
                            WHEN LOWER(name) = ? THEN 1
                            WHEN LOWER(name) LIKE ? THEN 2
                            ELSE 3
                        END ASC,
                        (selection_count + successful_trip_count * 2) DESC,
                        id DESC
                    LIMIT ?
                """.trimIndent()

                val stmt = conn.prepareStatement(sql)
                stmt.setString(1, "%$normalizedQuery%")
                stmt.setString(2, "%$normalizedQuery%")
                stmt.setString(3, normalizedQuery)
                stmt.setString(4, "$normalizedQuery%")
                stmt.setInt(5, limit)

                val rs = stmt.executeQuery()
                while (rs.next()) {
                    val lat = rs.getDouble("latitude")
                    val lng = rs.getDouble("longitude")
                    val nameStr = rs.getString("name")
                    val displayAddr = rs.getString("display_address")

                    localResults.add(
                        mapOf(
                            "name" to nameStr,
                            "display_name" to displayAddr,
                            "lat" to lat.toString(),
                            "lon" to lng.toString(),
                            "latitude" to lat,
                            "longitude" to lng,
                            "region" to rs.getString("region"),
                            "district" to rs.getString("district"),
                            "locality" to rs.getString("locality"),
                            "category" to rs.getString("category"),
                            "source" to (rs.getString("source") ?: "FAMEKO_DB"),
                            "osm_type" to rs.getString("osm_type"),
                            "osm_id" to rs.getLong("osm_id"),
                            "is_verified" to rs.getBoolean("is_verified"),
                            "type" to "address"
                        )
                    )
                }
            }
        } catch (e: Exception) {
            println("DB Search Popular Destinations Error: ${e.message}")
        }

        // Step A2: Search ghana_map_features
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = """
                    SELECT name, normalized_name, category, subcategory, latitude, longitude, region, district, locality, geometry_type, coordinates_json, source, verification_status
                    FROM ghana_map_features 
                    WHERE is_active = TRUE AND (normalized_name ILIKE ? OR name ILIKE ?)
                    ORDER BY 
                        CASE 
                            WHEN LOWER(name) = ? THEN 1
                            WHEN LOWER(name) LIKE ? THEN 2
                            ELSE 3
                        END ASC,
                        id DESC
                    LIMIT ?
                """.trimIndent()

                val stmt = conn.prepareStatement(sql)
                stmt.setString(1, "%$normalizedQuery%")
                stmt.setString(2, "%$normalizedQuery%")
                stmt.setString(3, normalizedQuery)
                stmt.setString(4, "$normalizedQuery%")
                stmt.setInt(5, limit)

                val rs = stmt.executeQuery()
                while (rs.next()) {
                    val lat = rs.getDouble("latitude")
                    val lng = rs.getDouble("longitude")
                    val nameStr = rs.getString("name")
                    val reg = rs.getString("region") ?: "Greater Accra"
                    val loc = rs.getString("locality") ?: rs.getString("district") ?: ""

                    val displayAddr = listOfNotNull(nameStr, loc.takeIf { it.isNotBlank() }, reg, "Ghana").joinToString(", ")
                    val pName = nameStr.lowercase()

                    val isDuplicate = localResults.any { c ->
                        val cName = (c["name"]?.toString() ?: "").lowercase()
                        val cLat = (c["latitude"] as? Double) ?: 0.0
                        val cLng = (c["longitude"] as? Double) ?: 0.0
                        (cName == pName && Math.abs(cLat - lat) < 0.005 && Math.abs(cLng - lng) < 0.005)
                    }

                    if (!isDuplicate) {
                        localResults.add(
                            mapOf(
                                "name" to nameStr,
                                "display_name" to displayAddr,
                                "lat" to lat.toString(),
                                "lon" to lng.toString(),
                                "latitude" to lat,
                                "longitude" to lng,
                                "region" to reg,
                                "district" to rs.getString("district"),
                                "locality" to loc,
                                "category" to rs.getString("category"),
                                "subcategory" to rs.getString("subcategory"),
                                "geometry_type" to (rs.getString("geometry_type") ?: "POINT"),
                                "coordinates_json" to rs.getString("coordinates_json"),
                                "source" to (rs.getString("source") ?: "OSM_GHANA"),
                                "is_verified" to (rs.getString("verification_status") == "VERIFIED"),
                                "type" to "address"
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            println("DB Search Ghana Map Features Error: ${e.message}")
        }

        if (localResults.size >= limit || localResults.size >= 5) {
            return localResults
        }

        val photonResults = com.example.famekodriver.backend.services.PhotonLocationService.searchPhoton(
            query = cleanQuery,
            biasLat = biasLat,
            biasLng = biasLng,
            limit = limit
        )

        val combined = localResults.toMutableList()

        for (p in photonResults) {
            val pLat = (p["latitude"] as? Double) ?: (p["lat"]?.toString()?.toDoubleOrNull()) ?: continue
            val pLng = (p["longitude"] as? Double) ?: (p["lon"]?.toString()?.toDoubleOrNull()) ?: continue
            val pName = (p["name"]?.toString() ?: "").lowercase()

            val isDuplicate = combined.any { c ->
                val cLat = (c["latitude"] as? Double) ?: (c["lat"]?.toString()?.toDoubleOrNull()) ?: 0.0
                val cLng = (c["longitude"] as? Double) ?: (c["lon"]?.toString()?.toDoubleOrNull()) ?: 0.0
                val cName = (c["name"]?.toString() ?: "").lowercase()

                val latDiff = Math.abs(cLat - pLat)
                val lngDiff = Math.abs(cLng - pLng)

                (latDiff < 0.001 && lngDiff < 0.001) || (cName == pName && latDiff < 0.005 && lngDiff < 0.005)
            }

            if (!isDuplicate) {
                combined.add(p)
            }
        }

        return combined.take(limit)
    }

    fun recordDestinationSelection(
        name: String,
        displayAddress: String,
        latitude: Double,
        longitude: Double,
        osmType: String? = null,
        osmId: Long? = null,
        isTripCompleted: Boolean = false
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank() || (latitude == 0.0 && longitude == 0.0)) return
        val normalizedName = cleanName.lowercase()
        val tripIncrement = if (isTripCompleted) 1 else 0

        val detectedRegion = com.example.famekodriver.backend.services.GhanaRegionDetector.detectRegion(latitude, longitude)
            ?: "Greater Accra"

        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sqlUpsert = """
                    INSERT INTO popular_destinations 
                    (name, normalized_name, display_address, latitude, longitude, region, category, source, osm_type, osm_id, search_count, selection_count, successful_trip_count, last_used_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, 'GENERAL', 'USER_CONFIRMED', ?, ?, 1, 1, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                    ON CONFLICT (normalized_name, ROUND(latitude::numeric, 4), ROUND(longitude::numeric, 4)) DO UPDATE SET
                        selection_count = popular_destinations.selection_count + 1,
                        successful_trip_count = popular_destinations.successful_trip_count + EXCLUDED.successful_trip_count,
                        region = COALESCE(EXCLUDED.region, popular_destinations.region),
                        display_address = EXCLUDED.display_address,
                        last_used_at = CURRENT_TIMESTAMP,
                        updated_at = CURRENT_TIMESTAMP
                """.trimIndent()

                val stmt = conn.prepareStatement(sqlUpsert)
                stmt.setString(1, cleanName)
                stmt.setString(2, normalizedName)
                stmt.setString(3, displayAddress.ifBlank { cleanName })
                stmt.setDouble(4, latitude)
                stmt.setDouble(5, longitude)
                stmt.setString(6, detectedRegion)
                stmt.setString(7, osmType ?: "N")
                stmt.setLong(8, osmId ?: 0L)
                stmt.setInt(9, tripIncrement)
                stmt.executeUpdate()
            }
        } catch (e: Exception) {
            println("Error in recordDestinationSelection: ${e.message}")
        }
    }

    fun getMapFeaturesInBoundingBox(
        minLat: Double, minLng: Double, maxLat: Double, maxLng: Double,
        category: String? = null, limit: Int = 200
    ): Map<String, Any?> {
        val features = mutableListOf<Map<String, Any?>>()
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val categoryFilter = if (!category.isNullOrBlank() && category != "ALL") "AND category = ?" else ""
                val sql = """
                    SELECT id, name, category, subcategory, geometry_type, latitude, longitude, coordinates_json, region, district, locality, verification_status, properties_json
                    FROM ghana_map_features
                    WHERE is_active = TRUE 
                      AND latitude BETWEEN ? AND ? 
                      AND longitude BETWEEN ? AND ?
                      $categoryFilter
                    LIMIT ?
                """.trimIndent()

                val stmt = conn.prepareStatement(sql)
                stmt.setDouble(1, minLat)
                stmt.setDouble(2, maxLat)
                stmt.setDouble(3, minLng)
                stmt.setDouble(4, maxLng)
                var idx = 5
                if (!category.isNullOrBlank() && category != "ALL") {
                    stmt.setString(idx++, category)
                }
                stmt.setInt(idx, limit)

                val rs = stmt.executeQuery()
                while (rs.next()) {
                    val geomType = rs.getString("geometry_type") ?: "POINT"
                    val lat = rs.getDouble("latitude")
                    val lng = rs.getDouble("longitude")
                    val nameStr = rs.getString("name")
                    val coordsJson = rs.getString("coordinates_json")

                    val geoJsonGeometry = if (geomType == "LINESTRING" && !coordsJson.isNullOrBlank()) {
                        try {
                            mapOf("type" to "LineString", "coordinates" to com.google.gson.Gson().fromJson(coordsJson, List::class.java))
                        } catch (_: Exception) {
                            mapOf("type" to "Point", "coordinates" to listOf(lng, lat))
                        }
                    } else {
                        mapOf("type" to "Point", "coordinates" to listOf(lng, lat))
                    }

                    features.add(
                        mapOf(
                            "type" to "Feature",
                            "geometry" to geoJsonGeometry,
                            "properties" to mapOf(
                                "id" to rs.getInt("id"),
                                "name" to nameStr,
                                "category" to rs.getString("category"),
                                "subcategory" to rs.getString("subcategory"),
                                "region" to rs.getString("region"),
                                "locality" to rs.getString("locality"),
                                "verification_status" to rs.getString("verification_status")
                            )
                        )
                    )
                }
            }
        } catch (e: Exception) {
            println("Error in getMapFeaturesInBoundingBox: ${e.message}")
        }

        return mapOf(
            "type" to "FeatureCollection",
            "features" to features
        )
    }

    fun getAllMapFeatures(regionFilter: String? = null, categoryFilter: String? = null, limit: Int = 100): List<Map<String, Any?>> {
        val list = mutableListOf<Map<String, Any?>>()
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = """
                    SELECT id, name, category, subcategory, geometry_type, latitude, longitude, region, district, locality, source, verification_status, is_active, created_at
                    FROM ghana_map_features
                    WHERE (? IS NULL OR region ILIKE ?) AND (? IS NULL OR category ILIKE ?)
                    ORDER BY id DESC LIMIT ?
                """.trimIndent()

                val stmt = conn.prepareStatement(sql)
                stmt.setString(1, regionFilter)
                stmt.setString(2, if (regionFilter != null) "%$regionFilter%" else null)
                stmt.setString(3, categoryFilter)
                stmt.setString(4, if (categoryFilter != null) "%$categoryFilter%" else null)
                stmt.setInt(5, limit)

                val rs = stmt.executeQuery()
                while (rs.next()) {
                    list.add(
                        mapOf(
                            "id" to rs.getInt("id"),
                            "name" to rs.getString("name"),
                            "category" to rs.getString("category"),
                            "subcategory" to rs.getString("subcategory"),
                            "geometryType" to rs.getString("geometry_type"),
                            "latitude" to rs.getDouble("latitude"),
                            "longitude" to rs.getDouble("longitude"),
                            "region" to rs.getString("region"),
                            "district" to rs.getString("district"),
                            "locality" to rs.getString("locality"),
                            "source" to rs.getString("source"),
                            "verificationStatus" to rs.getString("verification_status"),
                            "isActive" to rs.getBoolean("is_active"),
                            "createdAt" to rs.getTimestamp("created_at")?.toString()
                        )
                    )
                }
            }
        } catch (e: Exception) {
            println("Error in getAllMapFeatures: ${e.message}")
        }
        return list
    }

    private fun isDuplicateMapFeatureViolation(e: Throwable): Boolean {
        var current: Throwable? = e
        while (current != null) {
            if (current is java.sql.SQLException && current.sqlState == "23505") {
                val psql = current as? org.postgresql.util.PSQLException
                val constraint = psql?.serverErrorMessage?.constraint
                if (constraint != null && constraint.equals("idx_ghana_map_features_unique", ignoreCase = true)) {
                    return true
                }
            }
            current = current.cause
        }
        return false
    }

fun isPermittedStatusTransition(prevStatus: String, newStatus: String): Boolean {
        val from = prevStatus.trim().uppercase()
        val to = newStatus.trim().uppercase()
        if (from == to) return false

        return when (from) {
            "NEEDS_REVIEW", "PENDING", "DRIVER_SUGGESTION" -> to in setOf("ADMIN_APPROVED", "VERIFIED", "REJECTED", "INACTIVE")
            "ADMIN_APPROVED", "VERIFIED" -> to in setOf("INACTIVE", "NEEDS_REVIEW", "REJECTED")
            "REJECTED" -> to in setOf("NEEDS_REVIEW", "ADMIN_APPROVED", "VERIFIED")
            "INACTIVE" -> to in setOf("VERIFIED", "ADMIN_APPROVED", "NEEDS_REVIEW")
            else -> false
        }
    }

    fun updateMapFeatureStatus(
        featureId: Int,
        status: String,
        adminId: Int,
        adminUsername: String,
        requiredRegion: String? = null
    ): Pair<Boolean, String> {
        val ALLOWED_MAP_STATUSES = setOf("VERIFIED", "ADMIN_APPROVED", "NEEDS_REVIEW", "REJECTED", "INACTIVE")
        val newStatus = status.trim().uppercase()
        if (newStatus !in ALLOWED_MAP_STATUSES) {
            return Pair(false, "Invalid status: $status. Must be one of: ${ALLOWED_MAP_STATUSES.joinToString()}")
        }

        val conn = DatabaseInitializer.getDataSource().connection
        val initialAutoCommit = conn.autoCommit
        try {
            conn.autoCommit = false
            try {
                var prevStatus = "UNKNOWN"
                var featureRegion: String? = null

                val sqlSelect = "SELECT verification_status, region FROM ghana_map_features WHERE id = ? FOR UPDATE"
                conn.prepareStatement(sqlSelect).use { stmtCheck ->
                    stmtCheck.setInt(1, featureId)
                    stmtCheck.executeQuery().use { rs ->
                        if (rs.next()) {
                            prevStatus = rs.getString("verification_status") ?: "UNKNOWN"
                            featureRegion = rs.getString("region")
                        } else {
                            conn.rollback()
                            return Pair(false, "Map feature not found")
                        }
                    }
                }

                if (!isPermittedStatusTransition(prevStatus, newStatus)) {
                    conn.rollback()
                    return Pair(false, "Prohibited status transition from $prevStatus to $newStatus")
                }

                if (!requiredRegion.isNullOrBlank() && (featureRegion.isNullOrBlank() || !featureRegion.equals(requiredRegion.trim(), ignoreCase = true))) {
                    conn.rollback()
                    return Pair(false, "Regional Administrator cannot modify map features outside their assigned region")
                }

                val sqlUpdate = "UPDATE ghana_map_features SET verification_status = ?, updated_at = CURRENT_TIMESTAMP, last_verified_at = CURRENT_TIMESTAMP WHERE id = ?"
                val updated = conn.prepareStatement(sqlUpdate).use { stmt ->
                    stmt.setString(1, newStatus)
                    stmt.setInt(2, featureId)
                    stmt.executeUpdate()
                }

                if (updated != 1) {
                    conn.rollback()
                    return Pair(false, "Failed to update feature status: 0 rows affected")
                }

                val sqlAudit = """
                    INSERT INTO map_feature_audit_logs 
                    (feature_id, admin_id, admin_username, action, previous_status, new_status, previous_values, new_values, rejection_reason)
                    VALUES (?, ?, ?, 'UPDATE_STATUS', ?, ?, ?, ?, NULL)
                """.trimIndent()

                val prevJson = com.google.gson.Gson().toJson(mapOf("status" to prevStatus))
                val newJson = com.google.gson.Gson().toJson(mapOf("status" to newStatus))

                val auditRows = conn.prepareStatement(sqlAudit).use { stmtAudit ->
                    stmtAudit.setInt(1, featureId)
                    stmtAudit.setInt(2, adminId)
                    stmtAudit.setString(3, adminUsername)
                    stmtAudit.setString(4, prevStatus)
                    stmtAudit.setString(5, newStatus)
                    stmtAudit.setString(6, prevJson)
                    stmtAudit.setString(7, newJson)
                    stmtAudit.executeUpdate()
                }

                if (auditRows != 1) {
                    conn.rollback()
                    return Pair(false, "Failed to record map feature audit log")
                }

                conn.commit()
                return Pair(true, "Feature status updated successfully")
            } catch (e: Exception) {
                try { conn.rollback() } catch (_: Exception) {}
                println("Error in updateMapFeatureStatus: ${e.message}")
                return Pair(false, "Database error updating feature status")
            } finally {
                try { conn.autoCommit = initialAutoCommit } catch (_: Exception) {}
            }
        } finally {
            try { conn.close() } catch (_: Exception) {}
        }
    }

    fun submitDriverLocationSuggestion(
        driverId: Int,
        orderId: Int,
        name: String,
        category: String,
        latitude: Double,
        longitude: Double,
        description: String? = null
    ): Pair<Boolean, String> {
        val cleanName = name.trim()
        if (cleanName.length < 2) return Pair(false, "Please enter a valid location name")
        if (latitude == 0.0 && longitude == 0.0) return Pair(false, "Invalid coordinates")

        if (longitude < -3.3 || longitude > 1.3 || latitude < 4.5 || latitude > 11.5) {
            return Pair(false, "Location must be within Ghana boundaries")
        }

        var isCompleted = false
        var authDropoffLat = 0.0
        var authDropoffLng = 0.0

        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sqlCheck = """
                    SELECT d.status, d.drop_off_lat, d.drop_off_lng FROM deliveries d 
                    WHERE (d.order_id = ? OR d.id = ?) AND d.driver_id = ? AND d.status IN ('COMPLETED', 'DELIVERED')
                """.trimIndent()
                val stmt = conn.prepareStatement(sqlCheck)
                stmt.setInt(1, orderId)
                stmt.setInt(2, orderId)
                stmt.setInt(3, driverId)
                val rs = stmt.executeQuery()
                if (rs.next()) {
                    isCompleted = true
                    authDropoffLat = rs.getDouble("drop_off_lat")
                    authDropoffLng = rs.getDouble("drop_off_lng")
                }
            }
        } catch (e: Exception) {
            println("Error checking order status for suggestion: ${e.message}")
        }

        if (!isCompleted) {
            return Pair(false, "Suggestions can only be submitted for completed trips")
        }

        if (authDropoffLat != 0.0 && authDropoffLng != 0.0) {
            val distMeters = calculateDistanceMeters(latitude, longitude, authDropoffLat, authDropoffLng)
            if (distMeters > 500.0) {
                return Pair(false, "Submitted location is too far from the trip drop-off point (maximum 500m allowed)")
            }
        }

        val normalizedName = cleanName.lowercase()
        val region = com.example.famekodriver.backend.services.GhanaRegionDetector.detectRegion(latitude, longitude) ?: "Greater Accra"

        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sqlDup = "SELECT id FROM ghana_map_features WHERE order_id = ? AND submitting_driver_id = ?"
                val stmtDup = conn.prepareStatement(sqlDup)
                stmtDup.setInt(1, orderId)
                stmtDup.setInt(2, driverId)
                if (stmtDup.executeQuery().next()) {
                    return Pair(false, "A location suggestion has already been submitted for this trip")
                }
            }
        } catch (_: Exception) {}

        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sqlInsert = """
                    INSERT INTO ghana_map_features 
                    (name, normalized_name, description, category, subcategory, latitude, longitude, region, source, submitting_driver_id, order_id, verification_status, is_active)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'DRIVER_SUGGESTION', ?, ?, 'NEEDS_REVIEW', FALSE)
                """.trimIndent()

                val stmt = conn.prepareStatement(sqlInsert)
                stmt.setString(1, cleanName)
                stmt.setString(2, normalizedName)
                stmt.setString(3, description ?: "Submitted by Driver $driverId")
                stmt.setString(4, category.uppercase())
                stmt.setString(5, category.uppercase())
                stmt.setDouble(6, latitude)
                stmt.setDouble(7, longitude)
                stmt.setString(8, region)
                stmt.setInt(9, driverId)
                stmt.setInt(10, orderId)
                stmt.executeUpdate()

                return Pair(true, "Location submitted for review. Thank you for contributing!")
            }
        } catch (e: Exception) {
            println("Error inserting location suggestion: ${e.message}")
            return Pair(false, "Database error recording suggestion")
        }
    }

    private fun calculateDistanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
                Math.sin(dLng / 2) * Math.sin(dLng / 2)
        val c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
        return 6371000.0 * c
    }

    fun getPendingDriverSuggestions(regionFilter: String? = null, limit: Int = 50): List<Map<String, Any?>> {
        val list = mutableListOf<Map<String, Any?>>()
        try {
            DatabaseInitializer.getDataSource().connection.use { conn ->
                val sql = """
                    SELECT g.id, g.name, g.category, g.subcategory, g.latitude, g.longitude, g.region, g.description, g.submitting_driver_id, g.order_id, g.verification_status, g.created_at,
                           COALESCE(drv.full_name, 'Driver') as driver_name, COALESCE(drv.phone, '') as driver_phone
                    FROM ghana_map_features g
                    LEFT JOIN drivers drv ON g.submitting_driver_id = drv.id
                    WHERE (g.verification_status = 'NEEDS_REVIEW' OR g.source = 'DRIVER_SUGGESTION')
                      AND (? IS NULL OR g.region ILIKE ?)
                    ORDER BY g.id DESC LIMIT ?
                """.trimIndent()

                val stmt = conn.prepareStatement(sql)
                stmt.setString(1, regionFilter)
                stmt.setString(2, if (regionFilter != null) "%$regionFilter%" else null)
                stmt.setInt(3, limit)
                val rs = stmt.executeQuery()
                while (rs.next()) {
                    list.add(
                        mapOf(
                            "id" to rs.getInt("id"),
                            "name" to rs.getString("name"),
                            "category" to rs.getString("category"),
                            "subcategory" to rs.getString("subcategory"),
                            "latitude" to rs.getDouble("latitude"),
                            "longitude" to rs.getDouble("longitude"),
                            "region" to rs.getString("region"),
                            "description" to rs.getString("description"),
                            "driverId" to rs.getInt("submitting_driver_id"),
                            "driverName" to rs.getString("driver_name"),
                            "driverPhone" to rs.getString("driver_phone"),
                            "orderId" to rs.getInt("order_id"),
                            "verificationStatus" to rs.getString("verification_status"),
                            "createdAt" to rs.getTimestamp("created_at")?.toString()
                        )
                    )
                }
            }
        } catch (e: Exception) {
            println("Error in getPendingDriverSuggestions: ${e.message}")
        }
        return list
    }

    fun createMapFeature(
        name: String,
        category: String,
        subcategory: String? = null,
        latitude: Double,
        longitude: Double,
        region: String? = null,
        description: String? = null,
        source: String = "ADMIN",
        submittingDriverId: Int? = null,
        orderId: Int? = null
    ): Pair<Boolean, String> {
        val cleanName = name.trim()
        val cleanCategory = category.trim().uppercase()

        if (cleanName.isBlank()) return Pair(false, "Location name is required.")
        if (cleanCategory.isBlank()) return Pair(false, "Category is required.")
        if (!latitude.isFinite() || latitude < -90.0 || latitude > 90.0) return Pair(false, "Latitude must be a finite number between -90.0 and 90.0 degrees.")
        if (!longitude.isFinite() || longitude < -180.0 || longitude > 180.0) return Pair(false, "Longitude must be a finite number between -180.0 and 180.0 degrees.")

        val conn = DatabaseInitializer.getDataSource().connection
        val initialAutoCommit = conn.autoCommit
        try {
            conn.autoCommit = false
            try {
                val sqlCheck = "SELECT id FROM ghana_map_features WHERE normalized_name = LOWER(TRIM(?)) AND ROUND(latitude::numeric, 4) = ROUND(?::numeric, 4) AND ROUND(longitude::numeric, 4) = ROUND(?::numeric, 4)"
                val isDup = conn.prepareStatement(sqlCheck).use { stmtCheck ->
                    stmtCheck.setString(1, cleanName)
                    stmtCheck.setDouble(2, latitude)
                    stmtCheck.setDouble(3, longitude)
                    stmtCheck.executeQuery().use { rs -> rs.next() }
                }

                if (isDup) {
                    conn.rollback()
                    return Pair(false, "A location feature with this name and coordinates already exists.")
                }

                val sqlInsert = """
                    INSERT INTO ghana_map_features 
                    (name, normalized_name, category, subcategory, latitude, longitude, region, description, source, submitting_driver_id, order_id, verification_status, is_active)
                    VALUES (?, LOWER(TRIM(?)), ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ADMIN_APPROVED', true)
                """.trimIndent()

                val inserted = conn.prepareStatement(sqlInsert).use { stmtInsert ->
                    stmtInsert.setString(1, cleanName)
                    stmtInsert.setString(2, cleanName)
                    stmtInsert.setString(3, cleanCategory)
                    stmtInsert.setString(4, subcategory?.trim())
                    stmtInsert.setDouble(5, latitude)
                    stmtInsert.setDouble(6, longitude)
                    stmtInsert.setString(7, region?.trim())
                    stmtInsert.setString(8, description?.trim())
                    stmtInsert.setString(9, source)
                    stmtInsert.setObject(10, submittingDriverId)
                    stmtInsert.setObject(11, orderId)
                    stmtInsert.executeUpdate()
                }

                if (inserted != 1) {
                    conn.rollback()
                    return Pair(false, "Failed to create map feature: 0 rows affected")
                }

                conn.commit()
                return Pair(true, "Map feature created successfully")
            } catch (e: Exception) {
                try { conn.rollback() } catch (_: Exception) {}
                if (isDuplicateMapFeatureViolation(e)) {
                    return Pair(false, "A location feature with this name and coordinates already exists.")
                }
                println("Error in createMapFeature: ${e.message}")
                return Pair(false, "Database error creating map feature")
            } finally {
                try { conn.autoCommit = initialAutoCommit } catch (_: Exception) {}
            }
        } finally {
            try { conn.close() } catch (_: Exception) {}
        }
    }

    fun reviewDriverSuggestion(
        adminId: Int,
        adminUsername: String,
        featureId: Int,
        isApproved: Boolean,
        requiredRegion: String? = null,
        rejectionReason: String? = null,
        name: String? = null,
        category: String? = null
    ): Pair<Boolean, String> {
        val conn = DatabaseInitializer.getDataSource().connection
        val initialAutoCommit = conn.autoCommit
        try {
            conn.autoCommit = false
            try {
                var prevStatus = "NEEDS_REVIEW"
                var prevName = ""
                var prevCategory = ""
                var featureRegion: String? = null

                val sqlSelect = "SELECT verification_status, name, category, region FROM ghana_map_features WHERE id = ? FOR UPDATE"
                val stmtSelect = conn.prepareStatement(sqlSelect)
                stmtSelect.setInt(1, featureId)
                val rs = stmtSelect.executeQuery()
                if (rs.next()) {
                    prevStatus = rs.getString("verification_status") ?: "NEEDS_REVIEW"
                    prevName = rs.getString("name") ?: ""
                    prevCategory = rs.getString("category") ?: ""
                    featureRegion = rs.getString("region")
                } else {
                    conn.rollback()
                    return Pair(false, "Map feature suggestion not found")
                }

                val upperPrevStatus = prevStatus.uppercase()
                if (upperPrevStatus != "NEEDS_REVIEW" && upperPrevStatus != "PENDING" && upperPrevStatus != "DRIVER_SUGGESTION") {
                    conn.rollback()
                    return Pair(false, "Map feature suggestion has already been reviewed or is not in pending review status.")
                }

                if (!requiredRegion.isNullOrBlank() && (featureRegion.isNullOrBlank() || !featureRegion.equals(requiredRegion.trim(), ignoreCase = true))) {
                    conn.rollback()
                    return Pair(false, "Regional Administrator cannot review location suggestions outside their assigned region")
                }

                val newStatus = if (isApproved) "ADMIN_APPROVED" else "REJECTED"
                val isActive = isApproved
                val actionStr = if (name != null || category != null) "UPDATE" else if (isApproved) "APPROVE" else "REJECT"

                val sqlUpdate = """
                    UPDATE ghana_map_features 
                    SET verification_status = ?, 
                        is_active = ?, 
                        rejection_reason = ?, 
                        name = COALESCE(?, name),
                        normalized_name = CASE WHEN ? IS NOT NULL THEN LOWER(?) ELSE normalized_name END,
                        category = COALESCE(?, category),
                        updated_at = CURRENT_TIMESTAMP, 
                        last_verified_at = CURRENT_TIMESTAMP 
                    WHERE id = ?
                """.trimIndent()

                val stmtUpdate = conn.prepareStatement(sqlUpdate)
                stmtUpdate.setString(1, newStatus)
                stmtUpdate.setBoolean(2, isActive)
                stmtUpdate.setString(3, rejectionReason)
                stmtUpdate.setString(4, name)
                stmtUpdate.setString(5, name)
                stmtUpdate.setString(6, name)
                stmtUpdate.setString(7, category?.uppercase())
                stmtUpdate.setInt(8, featureId)
                val updated = stmtUpdate.executeUpdate()

                if (updated != 1) {
                    conn.rollback()
                    return Pair(false, "Failed to update map feature status: 0 rows affected")
                }

                val sqlAudit = """
                    INSERT INTO map_feature_audit_logs 
                    (feature_id, admin_id, admin_username, action, previous_status, new_status, previous_values, new_values, rejection_reason)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent()

                val prevJson = com.google.gson.Gson().toJson(mapOf("name" to prevName, "category" to prevCategory, "status" to prevStatus))
                val newJson = com.google.gson.Gson().toJson(mapOf("name" to (name ?: prevName), "category" to (category ?: prevCategory), "status" to newStatus))

                val stmtAudit = conn.prepareStatement(sqlAudit)
                stmtAudit.setInt(1, featureId)
                stmtAudit.setInt(2, adminId)
                stmtAudit.setString(3, adminUsername)
                stmtAudit.setString(4, actionStr)
                stmtAudit.setString(5, prevStatus)
                stmtAudit.setString(6, newStatus)
                stmtAudit.setString(7, prevJson)
                stmtAudit.setString(8, newJson)
                stmtAudit.setString(9, rejectionReason)
                val auditRows = stmtAudit.executeUpdate()

                if (auditRows != 1) {
                    conn.rollback()
                    return Pair(false, "Failed to record map feature audit log")
                }

                conn.commit()
                return Pair(true, if (isApproved) "Location approved and published!" else "Location suggestion rejected.")
            } catch (e: Exception) {
                try { conn.rollback() } catch (_: Exception) {}
                println("Error in atomic reviewDriverSuggestion: ${e.message}")
                return Pair(false, "Database error reviewing suggestion")
            } finally {
                try { conn.autoCommit = initialAutoCommit } catch (_: Exception) {}
            }
        } finally {
            try { conn.close() } catch (_: Exception) {}
        }
    }
}

data class RentalParticipants(val customerId: Int, val ownerId: Int, val vehicleName: String)

