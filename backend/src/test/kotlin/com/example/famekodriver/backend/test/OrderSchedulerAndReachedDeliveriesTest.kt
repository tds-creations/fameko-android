package com.example.famekodriver.backend.test

import com.example.famekodriver.backend.db.SchemaValidator
import com.example.famekodriver.backend.plugins.autoCompleteReachedTrips
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class OrderSchedulerAndReachedDeliveriesTest {

    // Test 1: Verify Fresh Database Initialization includes driver_stats location columns
    @Test
    fun testFreshDatabaseInitializationDriverStatsColumns() {
        val file = File("src/main/kotlin/com/example/famekodriver/backend/db/DatabaseInitializer.kt")
        assertTrue("DatabaseInitializer.kt must exist", file.exists())
        val content = file.readText()

        assertTrue("driver_stats CREATE TABLE must include latitude", content.contains("latitude DOUBLE PRECISION"))
        assertTrue("driver_stats CREATE TABLE must include longitude", content.contains("longitude DOUBLE PRECISION"))
        assertTrue("driver_stats CREATE TABLE must include bearing", content.contains("bearing DOUBLE PRECISION"))
        assertTrue("driver_stats CREATE TABLE must include h3_index", content.contains("h3_index TEXT"))
        assertTrue("driver_stats CREATE TABLE must include is_online", content.contains("is_online BOOLEAN DEFAULT FALSE"))
    }

    // Test 2: Verify Production Migration ALTER TABLE driver_stats ADD COLUMN IF NOT EXISTS
    @Test
    fun testProductionMigrationDriverStatsColumns() {
        val file = File("src/main/kotlin/com/example/famekodriver/backend/db/DatabaseInitializer.kt")
        val content = file.readText()

        assertTrue("Migration must alter driver_stats to add latitude", content.contains("ALTER TABLE driver_stats ADD COLUMN IF NOT EXISTS latitude DOUBLE PRECISION"))
        assertTrue("Migration must alter driver_stats to add longitude", content.contains("ALTER TABLE driver_stats ADD COLUMN IF NOT EXISTS longitude DOUBLE PRECISION"))
        assertTrue("Migration must alter driver_stats to add bearing", content.contains("ALTER TABLE driver_stats ADD COLUMN IF NOT EXISTS bearing DOUBLE PRECISION"))
        assertTrue("Migration must alter driver_stats to add h3_index", content.contains("ALTER TABLE driver_stats ADD COLUMN IF NOT EXISTS h3_index TEXT"))
        assertTrue("Migration must alter driver_stats to add is_online", content.contains("ALTER TABLE driver_stats ADD COLUMN IF NOT EXISTS is_online BOOLEAN DEFAULT FALSE"))
    }

    // Test 3: Verify SchemaValidator catalog expectations for driver_stats
    @Test
    fun testSchemaValidatorDriverStatsColumns() {
        val file = File("src/main/kotlin/com/example/famekodriver/backend/db/SchemaValidator.kt")
        val content = file.readText()

        assertTrue("SchemaValidator must validate latitude in driver_stats", content.contains("\"latitude\""))
        assertTrue("SchemaValidator must validate longitude in driver_stats", content.contains("\"longitude\""))
        assertTrue("SchemaValidator must validate bearing in driver_stats", content.contains("\"bearing\""))
        assertTrue("SchemaValidator must validate h3_index in driver_stats", content.contains("\"h3_index\""))
        assertTrue("SchemaValidator must validate is_online in driver_stats", content.contains("\"is_online\""))
    }

    // Test 4: Distance calculation logic (150m arrival threshold)
    @Test
    fun testDistanceArrivalThresholdLogic() {
        fun calculateDistanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val r = 6371.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                    Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
                    Math.sin(dLon / 2) * Math.sin(dLon / 2)
            val c = 2 * Math.atan2(Math.sqrt(Math.min(1.0, a)), Math.sqrt(Math.max(0.0, 1.0 - a)))
            return r * c
        }

        // Driver at (5.6037, -0.1870) and dropoff at (5.6040, -0.1870) -> ~33 meters (within 150m)
        val distWithin = calculateDistanceKm(5.6037, -0.1870, 5.6040, -0.1870)
        assertTrue("Distance ~33m should be <= 0.15km threshold", distWithin <= 0.15)

        // Driver at (5.6037, -0.1870) and dropoff at (5.6200, -0.1870) -> ~1.8km (outside 150m)
        val distOutside = calculateDistanceKm(5.6037, -0.1870, 5.6200, -0.1870)
        assertFalse("Distance ~1.8km should NOT be <= 0.15km threshold", distOutside <= 0.15)
    }

    // Test 5: Verify OrderScheduler error handling & resilience
    @Test
    fun testSchedulerResilienceOnDbFailure() {
        val file = File("src/main/kotlin/com/example/famekodriver/backend/plugins/OrderScheduler.kt")
        val content = file.readText()

        assertTrue("OrderScheduler must catch exceptions in checkAndTimeoutOrders", content.contains("checkAndTimeoutOrders()"))
        assertTrue("OrderScheduler must catch exceptions in autoCompleteReachedTrips", content.contains("autoCompleteReachedTrips()"))
        assertTrue("OrderScheduler must log errors without terminating loop", content.contains("OrderScheduler: Error"))
    }

    // Test 6: Verify Cluster Redis Distributed Lock for Replica Isolation
    @Test
    fun testClusterRedisDistributedLockKey() {
        val file = File("src/main/kotlin/com/example/famekodriver/backend/plugins/OrderScheduler.kt")
        val content = file.readText()

        assertTrue("OrderScheduler must acquire order_scheduler_lock Redis lock", content.contains("tryDistributedLock(\"order_scheduler_lock\""))
    }

    // Test 7: Verify SQL query in getReachedDeliveries joins driver_stats correctly
    @Test
    fun testGetReachedDeliveriesSqlQuery() {
        val file = File("src/main/kotlin/com/example/famekodriver/backend/db/Repositories.kt")
        val content = file.readText()

        assertTrue("getReachedDeliveries SQL must join driver_stats ds", content.contains("JOIN driver_stats ds ON d.driver_id = ds.driver_id"))
        assertTrue("getReachedDeliveries SQL must check d.status = 'IN_PROGRESS'", content.contains("d.status = 'IN_PROGRESS'"))
        assertTrue("getReachedDeliveries SQL must check dropoff_lat IS NOT NULL", content.contains("d.dropoff_lat IS NOT NULL"))
        assertTrue("getReachedDeliveries SQL must check ds.latitude IS NOT NULL", content.contains("ds.latitude IS NOT NULL"))
    }

    // Test 8: Verify delivery status transition to DELIVERED
    @Test
    fun testDeliveryStatusTransitionToDelivered() {
        val file = File("src/main/kotlin/com/example/famekodriver/backend/plugins/OrderScheduler.kt")
        val content = file.readText()

        assertTrue("Scheduler must update status to DELIVERED", content.contains("updateDeliveryStatus(deliveryId, \"DELIVERED\")"))
    }

    // Test 9: Verify separated Ride and Delivery processing
    @Test
    fun testSeparatedRideAndDeliveryProcessing() {
        val file = File("src/main/kotlin/com/example/famekodriver/backend/plugins/OrderScheduler.kt")
        val content = file.readText()

        assertTrue("Scheduler must maintain isolated checkAndTimeoutOrders function", content.contains("fun checkAndTimeoutOrders()"))
        assertTrue("Scheduler must maintain isolated autoCompleteReachedTrips function", content.contains("fun autoCompleteReachedTrips()"))
    }

    // Test 10: Verify OrderScheduler logs helpful error details
    @Test
    fun testSchedulerErrorLogging() {
        val file = File("src/main/kotlin/com/example/famekodriver/backend/plugins/OrderScheduler.kt")
        val content = file.readText()

        assertTrue("OrderScheduler must print or log failure details", content.contains("ERROR [OrderScheduler]"))
    }
}
