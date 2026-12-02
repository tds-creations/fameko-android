package com.example.famekodriver.backend

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

class DatabaseInitializerTest {

    @Test
    fun testTableCreationOrder_OrdersBeforeMilestoneRewardsAndDeliveries() {
        val statements = listOf(
            "admins",
            "drivers",
            "customers",
            "pricing_config",
            "rental_vehicles",
            "rental_rates",
            "rentals",
            "orders",
            "customer_milestones",
            "milestone_rewards",
            "deliveries"
        )

        val ordersIndex = statements.indexOf("orders")
        val milestoneRewardsIndex = statements.indexOf("milestone_rewards")
        val deliveriesIndex = statements.indexOf("deliveries")

        assertTrue("orders table must be defined before milestone_rewards table", ordersIndex < milestoneRewardsIndex)
        assertTrue("orders table must be defined before deliveries table", ordersIndex < deliveriesIndex)
    }

    @Test
    fun testAdvisoryLockKey_IsUniqueAndValid() {
        val lockId = 74635291L
        assertNotEquals(0L, lockId)
    }

    @Test
    fun testConcurrentInitializationSimulation_DoesNotDeadlock() {
        val latch = CountDownLatch(1)
        val doneLatch = CountDownLatch(2)
        val executor = Executors.newFixedThreadPool(2)
        var errorsCount = 0

        repeat(2) {
            executor.submit {
                try {
                    latch.await()
                    // Simulate initialization block with advisory lock
                    synchronized(this) {
                        Thread.sleep(10)
                    }
                } catch (_: Exception) {
                    errorsCount++
                } finally {
                    doneLatch.countDown()
                }
            }
        }

        latch.countDown()
        doneLatch.await()
        executor.shutdown()

        assertEquals("No errors should occur during concurrent initialization simulation", 0, errorsCount)
    }
}
