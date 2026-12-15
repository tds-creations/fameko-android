package com.example.famekodriver.backend.services

import redis.clients.jedis.JedisPool
import redis.clients.jedis.JedisPoolConfig
import redis.clients.jedis.params.SetParams
import com.example.famekodriver.core.domain.model.SOSAlert

object RedisManager {
    private val pool: JedisPool by lazy {
        val redisUrl = System.getenv("REDIS_URL") ?: System.getenv("REDIS_PUBLIC_URL")
        val host = System.getenv("REDISHOST") ?: System.getenv("REDIS_HOST") ?: "localhost"
        val port = (System.getenv("REDISPORT") ?: System.getenv("REDIS_PORT"))?.toInt() ?: 6379
        val password = System.getenv("REDISPASSWORD") ?: System.getenv("REDIS_PASSWORD")
        
        val config = JedisPoolConfig().apply {
            maxTotal = 16
            maxIdle = 8
            minIdle = 1
            testOnBorrow = false
            testWhileIdle = false
            blockWhenExhausted = false
        }

        println("Initializing Redis connection... (Url present: ${redisUrl != null})")

        try {
            if (!redisUrl.isNullOrBlank()) {
                val cleanUrl = if (redisUrl.startsWith("redis://")) redisUrl else "redis://$redisUrl"
                JedisPool(config, java.net.URI(cleanUrl), 2000)
            } else if (!password.isNullOrBlank()) {
                JedisPool(config, host, port, 2000, password)
            } else {
                JedisPool(config, host, port, 2000)
            }
        } catch (e: Throwable) {
            println("CRITICAL: Failed to initialize Redis Pool: ${e.message}")
            JedisPool(config, "localhost", 6379)
        }
    }

    /**
     * Set a value with an optional TTL (Time To Live)
     */
    fun set(key: String, value: String, ttlSeconds: Long? = null) {
        try {
            pool.resource.use { jedis ->
                if (ttlSeconds != null) {
                    jedis.setex(key, ttlSeconds, value)
                } else {
                    jedis.set(key, value)
                }
            }
        } catch (e: Throwable) {
            println("Redis Set Error: ${e.message}")
        }
    }

    /**
     * Get a value by key
     */
    fun get(key: String): String? {
        return try {
            pool.resource.use { jedis ->
                jedis.get(key)
            }
        } catch (e: Throwable) {
            println("Redis Get Error: ${e.message}")
            null
        }
    }

    /**
     * Delete a key
     */
    fun delete(key: String) {
        try {
            pool.resource.use { jedis ->
                jedis.del(key)
            }
        } catch (e: Throwable) {
            println("Redis Delete Error: ${e.message}")
        }
    }

    // --- TEMPORARY DATABASE FEATURES ---

    /**
     * Store active driver location for real-time tracking
     */
    fun updateDriverLocation(driverId: String, lat: Double, lng: Double, bearing: Float = 0f) {
        try {
            pool.resource.use { jedis ->
                jedis.geoadd("active_drivers_geo", lng, lat, driverId)
                val data = mapOf(
                    "lat" to lat.toString(),
                    "lng" to lng.toString(),
                    "bearing" to bearing.toString(),
                    "last_update" to System.currentTimeMillis().toString()
                )
                jedis.hmset("driver_stats:$driverId", data)
                jedis.expire("driver_stats:$driverId", 300)
            }
        } catch (e: Throwable) {
            println("Redis Location Update Error: ${e.message}")
        }
    }

    // --- REDIS LIVE TRIP LOCATION ENGINE ---

    fun updateTripLiveLocation(
        tripId: Int,
        tripType: String, // "RIDE" or "DELIVERY"
        driverId: String,
        lat: Double,
        lng: Double,
        bearing: Float = 0f,
        speed: Float = 0f,
        sequence: Long = System.currentTimeMillis()
    ): Boolean {
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return false
        val typeLower = tripType.lowercase()
        val key = "fameko:live_trip:$typeLower:$tripId"
        val now = System.currentTimeMillis()

        return try {
            pool.resource.use { jedis ->
                val luaScript = """
                    local key = KEYS[1]
                    local newSeq = tonumber(ARGV[1])
                    local currentSeq = tonumber(redis.call('HGET', key, 'sequence') or '0')
                    if newSeq >= currentSeq then
                        redis.call('HMSET', key, 'trip_id', ARGV[2], 'trip_type', ARGV[3], 'driver_id', ARGV[4], 'lat', ARGV[5], 'lng', ARGV[6], 'bearing', ARGV[7], 'speed', ARGV[8], 'sequence', ARGV[1], 'updated_at', ARGV[9])
                        redis.call('EXPIRE', key, 7200)
                        return 1
                    else
                        return 0
                    end
                """.trimIndent()
                val result = jedis.eval(
                    luaScript,
                    listOf(key),
                    listOf(
                        sequence.toString(),
                        tripId.toString(),
                        typeLower,
                        driverId,
                        lat.toString(),
                        lng.toString(),
                        bearing.toString(),
                        speed.toString(),
                        now.toString()
                    )
                )
                val updated = (result as? Long) == 1L
                if (updated) {
                    val eventPayload = mapOf(
                        "event" to "TRIP_LOCATION_UPDATED",
                        "tripId" to tripId,
                        "tripType" to typeLower,
                        "driverId" to driverId,
                        "sequence" to sequence,
                        "latitude" to lat,
                        "longitude" to lng,
                        "bearing" to bearing,
                        "speed" to speed,
                        "updatedAt" to now
                    )
                    publishWsEvent("TRIP_LOCATION_UPDATED:$typeLower:$tripId", "TRIP_LOCATION_UPDATED", com.google.gson.Gson().toJson(eventPayload))
                }
                updated
            }
        } catch (e: Throwable) {
            println("Redis Live Trip Location Update Error: ${e.message}")
            false
        }
    }

    fun getTripLiveLocation(tripId: Int, tripType: String): Map<String, String>? {
        val typeLower = tripType.lowercase()
        val key = "fameko:live_trip:$typeLower:$tripId"
        return try {
            pool.resource.use { jedis ->
                val data = jedis.hgetAll(key)
                if (data.isNullOrEmpty()) null else data
            }
        } catch (e: Throwable) {
            println("Redis Get Live Trip Location Error: ${e.message}")
            null
        }
    }

    fun expireTripLiveLocation(tripId: Int, tripType: String) {
        val typeLower = tripType.lowercase()
        val key = "fameko:live_trip:$typeLower:$tripId"
        try {
            pool.resource.use { jedis ->
                jedis.del(key)
            }
        } catch (e: Throwable) {
            println("Redis Expire Live Trip Location Error: ${e.message}")
        }
    }

    // --- TRACKING TOKEN CACHING ---

    fun cacheTrackingToken(tokenHash: String, tripId: Int, tripType: String, userId: Int, expiresAtMs: Long) {
        val key = "fameko:tracking_token:$tokenHash"
        val ttlSeconds = ((expiresAtMs - System.currentTimeMillis()) / 1000).coerceAtLeast(60).toInt()
        try {
            pool.resource.use { jedis ->
                val data = mapOf(
                    "trip_id" to tripId.toString(),
                    "trip_type" to tripType,
                    "user_id" to userId.toString(),
                    "expires_at" to expiresAtMs.toString(),
                    "is_revoked" to "false"
                )
                jedis.hmset(key, data)
                jedis.expire(key, ttlSeconds.toLong())
            }
        } catch (e: Throwable) {
            println("Redis Cache Tracking Token Error: ${e.message}")
        }
    }

    fun getTrackingTokenCache(tokenHash: String): com.example.famekodriver.core.domain.model.ShareTripTokenRecord? {
        val key = "fameko:tracking_token:$tokenHash"
        return try {
            pool.resource.use { jedis ->
                val data = jedis.hgetAll(key)
                if (data.isNullOrEmpty()) return null
                val isRevoked = data["is_revoked"] == "true"
                val expiresAt = data["expires_at"]?.toLongOrNull() ?: 0L
                val tripId = data["trip_id"]?.toIntOrNull() ?: 0
                val tripType = data["trip_type"] ?: "DELIVERY"
                val userId = data["user_id"]?.toIntOrNull() ?: 0
                com.example.famekodriver.core.domain.model.ShareTripTokenRecord(
                    id = 0,
                    tokenHash = tokenHash,
                    tripId = tripId,
                    tripType = tripType,
                    createdByUserId = userId,
                    expiresAt = expiresAt,
                    isRevoked = isRevoked
                )
            }
        } catch (e: Throwable) {
            println("Redis Get Tracking Token Cache Error: ${e.message}")
            null
        }
    }

    fun invalidateTrackingTokenCache(tokenHash: String) {
        val key = "fameko:tracking_token:$tokenHash"
        try {
            pool.resource.use { jedis ->
                jedis.del(key)
            }
        } catch (e: Throwable) {
            println("Redis Invalidate Tracking Token Cache Error: ${e.message}")
        }
    }

    fun checkAndSetDriverRegionState(driverId: Int, currentRegion: String): Boolean {
        val key = "fameko:driver_last_region:$driverId"
        return try {
            pool.resource.use { jedis ->
                val lastRegion = jedis.get(key)
                if (lastRegion != null && lastRegion.equals(currentRegion, ignoreCase = true)) {
                    false
                } else {
                    jedis.setex(key, 86400, currentRegion)
                    true
                }
            }
        } catch (e: Throwable) {
            println("Redis Driver Region State Error: ${e.message}")
            true
        }
    }

    fun resetDriverRegionState(driverId: Int, homeRegion: String) {
        val key = "fameko:driver_last_region:$driverId"
        try {
            pool.resource.use { jedis ->
                jedis.setex(key, 86400, homeRegion)
            }
        } catch (e: Throwable) {
            println("Redis Reset Driver Region State Error: ${e.message}")
        }
    }

    fun getPhotonCache(query: String, biasLat: Double? = null, biasLng: Double? = null, limit: Int = 15): List<Map<String, Any?>>? {
        val latStr = biasLat?.let { String.format(java.util.Locale.US, "%.2f", it) } ?: "none"
        val lngStr = biasLng?.let { String.format(java.util.Locale.US, "%.2f", it) } ?: "none"
        val key = "fameko:photon_cache:${query.trim().lowercase()}_${latStr}_${lngStr}_$limit"
        return try {
            pool.resource.use { jedis ->
                val json = jedis.get(key)
                if (json.isNullOrBlank()) return null
                val type = object : com.google.gson.reflect.TypeToken<List<Map<String, Any?>>>() {}.type
                com.google.gson.Gson().fromJson(json, type)
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun setPhotonCache(query: String, results: List<Map<String, Any?>>, biasLat: Double? = null, biasLng: Double? = null, limit: Int = 15, ttlSeconds: Int = 3600) {
        if (results.isEmpty()) return
        val latStr = biasLat?.let { String.format(java.util.Locale.US, "%.2f", it) } ?: "none"
        val lngStr = biasLng?.let { String.format(java.util.Locale.US, "%.2f", it) } ?: "none"
        val key = "fameko:photon_cache:${query.trim().lowercase()}_${latStr}_${lngStr}_$limit"
        try {
            pool.resource.use { jedis ->
                jedis.setex(key, ttlSeconds.toLong(), com.google.gson.Gson().toJson(results))
            }
        } catch (_: Throwable) {}
    }

    /**
     * Get nearby driver IDs using Redis Geospatial search
     */
    fun getNearbyDrivers(lat: Double, lng: Double, radiusKm: Double): List<String> {
        return try {
            pool.resource.use { jedis ->
                val results = jedis.georadius("active_drivers_geo", lng, lat, radiusKm, redis.clients.jedis.args.GeoUnit.KM)
                results.map { it.memberByString }
            }
        } catch (e: Throwable) {
            println("Redis GeoRadius Error: ${e.message}")
            emptyList()
        }
    }

    /**
     * Remove a driver from the active tracking set
     */
    fun removeDriverLocation(driverId: String) {
        try {
            pool.resource.use { jedis ->
                jedis.zrem("active_drivers_geo", driverId)
                jedis.del("driver_stats:$driverId")
            }
        } catch (e: Throwable) {
            println("Redis Driver Removal Error: ${e.message}")
        }
    }

    /**
     * Cache order data during dispatch to avoid repeated DB hits
     */
    fun cacheOrderData(orderId: Int, json: String) {
        set("dispatch_cache:$orderId", json, 300)
    }

    fun tryLockDriver(driverId: String, ttlSeconds: Long = 15): Boolean {
        return try {
            pool.resource.use { jedis ->
                val key = "driver_lock:$driverId"
                val params = SetParams().nx().ex(ttlSeconds)
                val result = jedis.set(key, "LOCKED", params)
                result == "OK"
            }
        } catch (e: Throwable) {
            println("Redis Error: ${e.message}")
            true 
        }
    }

    fun unlockDriver(driverId: String) {
        try {
            pool.resource.use { jedis ->
                jedis.del("driver_lock:$driverId")
            }
        } catch (e: Throwable) {
            println("Redis Error: ${e.message}")
        }
    }

    // --- SOS MANAGEMENT ---

    private val SOS_KEY = "active_sos_alerts"

    fun addSOS(alert: SOSAlert) {
        try {
            pool.resource.use { jedis ->
                val json = com.google.gson.Gson().toJson(alert)
                jedis.hset(SOS_KEY, alert.id.toString(), json)
                jedis.expire(SOS_KEY, 86400)
            }
        } catch (e: Throwable) {
            println("Redis SOS Add Error: ${e.message}")
        }
    }

    fun getAllSOS(): List<SOSAlert> {
        return try {
            pool.resource.use { jedis ->
                jedis.hgetAll(SOS_KEY).values.map { 
                    com.google.gson.Gson().fromJson(it, SOSAlert::class.java)
                }
            }
        } catch (e: Throwable) {
            emptyList<SOSAlert>()
        }
    }

    fun resolveSOS(id: Int) {
        try {
            pool.resource.use { jedis ->
                jedis.hdel(SOS_KEY, id.toString())
            }
        } catch (e: Throwable) {
            println("Redis SOS Resolve Error: ${e.message}")
        }
    }

    fun getActiveSOSCount(): Int {
        return try {
            pool.resource.use { jedis ->
                jedis.hlen(SOS_KEY).toInt()
            }
        } catch (e: Throwable) {
            0
        }
    }

    fun storeLoginOtp(phone: String, otp: String) {
        set("login_otp:$phone", otp, 300)
    }

    fun verifyLoginOtp(phone: String, otp: String): Boolean {
        val key = "login_otp:$phone"
        val stored = get(key)
        if (stored != null && stored == otp) {
            delete(key)
            return true
        }
        return false
    }

    fun storeResetOtp(email: String, otp: String) {
        set("reset_otp:$email", otp, 600)
    }

    fun verifyResetOtp(email: String, otp: String): Boolean {
        val stored = get("reset_otp:$email")
        return stored != null && stored == otp
    }

    // --- CHAT STORAGE ---

    fun saveChatMessage(convId: Int, messageJson: String) {
        try {
            pool.resource.use { jedis ->
                val key = "chat:$convId"
                jedis.rpush(key, messageJson)
                jedis.expire(key, 43200) 
            }
        } catch (e: Throwable) {
            println("Redis Chat Save Error: ${e.message}")
        }
    }

    fun getChatHistory(convId: Int): List<String> {
        return try {
            pool.resource.use { it.lrange("chat:$convId", 0, -1) }
        } catch (e: Throwable) {
            println("Redis Chat Fetch Error: ${e.message}")
            emptyList()
        }
    }

    fun getActiveConversationIds(): List<Int> {
        return try {
            pool.resource.use { jedis ->
                val keys = jedis.keys("chat:*")
                keys.map { it.removePrefix("chat:").toInt() }
            }
        } catch (e: Throwable) {
            println("Redis Keys Error: ${e.message}")
            emptyList()
        }
    }

    fun setChatRetention(convId: Int) {
        try {
            pool.resource.use { it.expire("chat:$convId", 86400) }
        } catch (e: Throwable) {
            println("Redis Chat TTL Error: ${e.message}")
        }
    }

    fun recordDriverEarningsToday(driverId: String, earnings: Double) {
        try {
            val todayDate = java.time.LocalDate.now().toString()
            val earningsKey = "driver_today_earnings:$driverId:$todayDate"
            val tripsKey = "driver_today_trips:$driverId:$todayDate"
            pool.resource.use { jedis ->
                jedis.incrByFloat(earningsKey, earnings)
                jedis.expire(earningsKey, 172800)
                jedis.incr(tripsKey)
                jedis.expire(tripsKey, 172800)
            }
        } catch (e: Throwable) {
            println("Redis Record Driver Earnings Error: ${e.message}")
        }
    }

    fun getDriverEarningsToday(driverId: String): Pair<Double, Int>? {
        return try {
            val todayDate = java.time.LocalDate.now().toString()
            val earningsKey = "driver_today_earnings:$driverId:$todayDate"
            val tripsKey = "driver_today_trips:$driverId:$todayDate"
            pool.resource.use { jedis ->
                val earningsStr = jedis.get(earningsKey)
                val tripsStr = jedis.get(tripsKey)
                if (earningsStr != null || tripsStr != null) {
                    val earnings = earningsStr?.toDoubleOrNull() ?: 0.0
                    val trips = tripsStr?.toIntOrNull() ?: 0
                    Pair(earnings, trips)
                } else null
            }
        } catch (e: Throwable) {
            println("Redis Get Driver Earnings Error: ${e.message}")
            null
        }
    }

    // --- HORIZONTAL SCALING: DISTRIBUTED LOCKS ---

    /**
     * Try acquiring a distributed lock across cluster instances using Redis SET key value NX EX ttl
     */
    fun tryDistributedLock(lockKey: String, ttlSeconds: Long = 10): Boolean {
        return try {
            pool.resource.use { jedis ->
                val params = SetParams().nx().ex(ttlSeconds)
                val result = jedis.set("dist_lock:$lockKey", "LOCKED_${System.currentTimeMillis()}", params)
                result == "OK"
            }
        } catch (e: Throwable) {
            println("Redis Distributed Lock Error: ${e.message}")
            false
        }
    }

    /**
     * Release a distributed lock
     */
    fun releaseDistributedLock(lockKey: String) {
        try {
            pool.resource.use { jedis ->
                jedis.del("dist_lock:$lockKey")
            }
        } catch (e: Throwable) {
            println("Redis Distributed Unlock Error: ${e.message}")
        }
    }

    // --- HORIZONTAL SCALING: REDIS PUB/SUB WEBSOCKET BUS ---

    private const val WS_PUB_SUB_CHANNEL = "fameko_ws_events"

    /**
     * Publish a WebSocket message payload to all backend instances via Redis Pub/Sub
     */
    fun publishWsEvent(userId: String, type: String, payloadJson: String) {
        try {
            pool.resource.use { jedis ->
                val envelope = com.google.gson.Gson().toJson(
                    mapOf("userId" to userId, "type" to type, "payloadJson" to payloadJson)
                )
                jedis.publish(WS_PUB_SUB_CHANNEL, envelope)
            }
        } catch (e: Throwable) {
            println("Redis WS Publish Error: ${e.message}")
        }
    }

    /**
     * Subscribe to Redis Pub/Sub WebSocket channel on node startup
     */
    fun startWsSubscriber(onMessageReceived: (userId: String, type: String, payloadJson: String) -> Unit) {
        Thread {
            while (true) {
                try {
                    pool.resource.use { jedis ->
                        jedis.subscribe(object : redis.clients.jedis.JedisPubSub() {
                            override fun onMessage(channel: String?, message: String?) {
                                if (channel == WS_PUB_SUB_CHANNEL && !message.isNullOrBlank()) {
                                    try {
                                        val map = com.google.gson.Gson().fromJson(message, Map::class.java)
                                        val userId = map["userId"]?.toString() ?: ""
                                        val type = map["type"]?.toString() ?: ""
                                        val payloadJson = map["payloadJson"]?.toString() ?: ""
                                        if (userId.isNotBlank()) {
                                            onMessageReceived(userId, type, payloadJson)
                                        }
                                    } catch (e: Exception) {
                                        println("Redis PubSub Parse Error: ${e.message}")
                                    }
                                }
                            }
                        }, WS_PUB_SUB_CHANNEL)
                    }
                } catch (e: Throwable) {
                    println("Redis WS Subscriber Error: ${e.message}. Reconnecting in 3s...")
                    try { Thread.sleep(3000) } catch (_: Exception) {}
                }
            }
        }.apply {
            name = "RedisWsSubscriberThread"
            isDaemon = true
            start()
        }
    }

    // --- HORIZONTAL SCALING: WEBRTC CALL SESSION STORE ---

    fun setCallParticipants(callId: String, initiatorId: String, recipientId: String) {
        try {
            pool.resource.use { jedis ->
                jedis.hset("call:$callId", "initiator", initiatorId)
                jedis.hset("call:$callId", "recipient", recipientId)
                jedis.expire("call:$callId", 300)
            }
        } catch (e: Throwable) {
            println("Redis Call Set Error: ${e.message}")
        }
    }

    fun getCallParticipants(callId: String): Pair<String, String>? {
        return try {
            pool.resource.use { jedis ->
                val initiator = jedis.hget("call:$callId", "initiator")
                val recipient = jedis.hget("call:$callId", "recipient")
                if (initiator != null && recipient != null) Pair(initiator, recipient) else null
            }
        } catch (e: Throwable) {
            null
        }
    }

    fun removeCall(callId: String) {
        try {
            pool.resource.use { jedis ->
                jedis.del("call:$callId")
            }
        } catch (e: Throwable) {
            println("Redis Call Del Error: ${e.message}")
        }
    }

    // --- CUSTOMER RENTAL DRIVING LICENCE STORAGE (TEMPORARY ENCRYPTED REDIS) ---

    val DEFAULT_LICENCE_TTL_SECONDS: Long =
        (System.getenv("CUSTOMER_LICENCE_REDIS_TTL_SECONDS")?.toLongOrNull() ?: 691200L) // 8 days default

    fun licenceKey(rentalId: Int): String = "customer_rental_licence:$rentalId"

    /**
     * Check if Redis server connection is active
     */
    fun isRedisConnected(): Boolean {
        return try {
            pool.resource.use { jedis ->
                jedis.ping() == "PONG"
            }
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Store encrypted customer rental licence in Redis
     */
    fun storeCustomerRentalLicence(
        rentalId: Int,
        imageBytes: ByteArray,
        mimeType: String = "image/jpeg",
        ttlSeconds: Long = DEFAULT_LICENCE_TTL_SECONDS
    ): Boolean {
        return try {
            val encryptedBytes = LicenceEncryptionService.encrypt(imageBytes)
            val base64Encrypted = java.util.Base64.getEncoder().encodeToString(encryptedBytes)
            val payloadMap = mapOf(
                "mimeType" to mimeType,
                "data" to base64Encrypted,
                "uploadedAt" to System.currentTimeMillis().toString()
            )
            val jsonPayload = com.google.gson.Gson().toJson(payloadMap)
            pool.resource.use { jedis ->
                val res = jedis.setex(licenceKey(rentalId), ttlSeconds, jsonPayload)
                res == "OK"
            }
        } catch (e: Throwable) {
            println("Redis Customer Licence Store Error: ${e.message}")
            false
        }
    }

    /**
     * Retrieve decrypted customer rental licence from Redis
     */
    fun getCustomerRentalLicence(rentalId: Int): Pair<ByteArray, String>? {
        return try {
            val jsonPayload = get(licenceKey(rentalId)) ?: return null
            val map = com.google.gson.Gson().fromJson(jsonPayload, Map::class.java)
            val mimeType = map["mimeType"]?.toString() ?: "image/jpeg"
            val base64Data = map["data"]?.toString() ?: return null
            val encryptedBytes = java.util.Base64.getDecoder().decode(base64Data)
            val decryptedBytes = LicenceEncryptionService.decrypt(encryptedBytes)
            Pair(decryptedBytes, mimeType)
        } catch (e: Throwable) {
            println("Redis Customer Licence Get/Decrypt Error: ${e.message}")
            null
        }
    }

    /**
     * Check if customer rental licence exists in Redis
     */
    fun hasCustomerRentalLicence(rentalId: Int): Boolean {
        return try {
            pool.resource.use { jedis ->
                jedis.exists(licenceKey(rentalId))
            }
        } catch (e: Throwable) {
            println("Redis Customer Licence Exists Error: ${e.message}")
            false
        }
    }

    /**
     * Renew/extend Redis TTL for customer rental licence
     */
    fun renewCustomerRentalLicenceTTL(rentalId: Int, extraTtlSeconds: Long = DEFAULT_LICENCE_TTL_SECONDS): Boolean {
        return try {
            pool.resource.use { jedis ->
                val result = jedis.expire(licenceKey(rentalId), extraTtlSeconds)
                result > 0
            }
        } catch (e: Throwable) {
            println("Redis Customer Licence TTL Renewal Error: ${e.message}")
            false
        }
    }

    /**
     * Delete customer rental licence immediately from Redis
     */
    fun deleteCustomerRentalLicence(rentalId: Int): Boolean {
        return try {
            pool.resource.use { jedis ->
                jedis.del(licenceKey(rentalId))
                true
            }
        } catch (e: Throwable) {
            println("Redis Customer Licence Delete Error: ${e.message}")
            false
        }
    }
}
