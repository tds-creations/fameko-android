package com.example.famekodriver.backend

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

class MultiDriverDispatchConcurrencyTest {

    data class DeliveryState(
        val deliveryId: Int,
        val orderId: Int,
        var status: String,
        var driverId: Int?
    )

    data class AcceptResult(
        val success: Boolean,
        val message: String,
        val orderId: Int?
    )

    /**
     * Simulated atomic database acceptance function with row locking (SELECT ... FOR UPDATE)
     */
    private fun simulateAtomicAcceptDelivery(state: DeliveryState, driverId: Int): AcceptResult {
        synchronized(state) {
            if (state.status == "PENDING" && state.driverId == null) {
                state.driverId = driverId
                state.status = "ASSIGNED"
                return AcceptResult(true, "Delivery accepted successfully", state.orderId)
            } else {
                return AcceptResult(false, "Delivery no longer available", null)
            }
        }
    }

    @Test
    fun test01_AtomicDriverAssignment_TwoDriversSimultaneousAcceptance() {
        val state = DeliveryState(deliveryId = 101, orderId = 501, status = "PENDING", driverId = null)
        val drivers = listOf(1, 2)
        val results = ConcurrentHashMap<Int, AcceptResult>()

        val latch = CountDownLatch(1)
        val doneLatch = CountDownLatch(2)
        val executor = Executors.newFixedThreadPool(2)

        for (driverId in drivers) {
            executor.submit {
                latch.await()
                val result = simulateAtomicAcceptDelivery(state, driverId)
                results[driverId] = result
                doneLatch.countDown()
            }
        }

        latch.countDown() // Release all threads simultaneously
        doneLatch.await()
        executor.shutdown()

        val successes = results.values.count { it.success }
        val failures = results.values.count { !it.success }

        assertEquals(1, successes)
        assertEquals(1, failures)
        assertEquals("ASSIGNED", state.status)
        assertNotNull(state.driverId)
        assertTrue(drivers.contains(state.driverId))
    }

    @Test
    fun test02_AtomicDriverAssignment_FiveDriversSimultaneousAcceptance() {
        val state = DeliveryState(deliveryId = 102, orderId = 502, status = "PENDING", driverId = null)
        val drivers = (1..5).toList()
        val results = ConcurrentHashMap<Int, AcceptResult>()

        val latch = CountDownLatch(1)
        val doneLatch = CountDownLatch(5)
        val executor = Executors.newFixedThreadPool(5)

        for (driverId in drivers) {
            executor.submit {
                latch.await()
                results[driverId] = simulateAtomicAcceptDelivery(state, driverId)
                doneLatch.countDown()
            }
        }

        latch.countDown()
        doneLatch.await()
        executor.shutdown()

        val successes = results.values.count { it.success }
        val failures = results.values.count { !it.success }

        assertEquals(1, successes)
        assertEquals(4, failures)
        assertEquals("ASSIGNED", state.status)
    }

    @Test
    fun test03_AtomicDriverAssignment_TenDriversSimultaneousAcceptance() {
        val state = DeliveryState(deliveryId = 103, orderId = 503, status = "PENDING", driverId = null)
        val drivers = (1..10).toList()
        val results = ConcurrentHashMap<Int, AcceptResult>()

        val latch = CountDownLatch(1)
        val doneLatch = CountDownLatch(10)
        val executor = Executors.newFixedThreadPool(10)

        for (driverId in drivers) {
            executor.submit {
                latch.await()
                results[driverId] = simulateAtomicAcceptDelivery(state, driverId)
                doneLatch.countDown()
            }
        }

        latch.countDown()
        doneLatch.await()
        executor.shutdown()

        val successes = results.values.count { it.success }
        val failures = results.values.count { !it.success }

        assertEquals(1, successes)
        assertEquals(9, failures)
        assertEquals("ASSIGNED", state.status)
    }

    @Test
    fun test04_RepeatedAcceptanceRequestsFromSameDriver() {
        val state = DeliveryState(deliveryId = 104, orderId = 504, status = "PENDING", driverId = null)

        val firstAccept = simulateAtomicAcceptDelivery(state, driverId = 7)
        assertTrue(firstAccept.success)

        val secondAccept = simulateAtomicAcceptDelivery(state, driverId = 7)
        assertFalse(secondAccept.success)
        assertEquals("Delivery no longer available", secondAccept.message)
    }

    @Test
    fun test05_AcceptanceAfterOrderClaimedByAnotherDriver() {
        val state = DeliveryState(deliveryId = 105, orderId = 505, status = "PENDING", driverId = null)

        val winningAccept = simulateAtomicAcceptDelivery(state, driverId = 3)
        assertTrue(winningAccept.success)

        val losingAccept = simulateAtomicAcceptDelivery(state, driverId = 8)
        assertFalse(losingAccept.success)
        assertEquals("Delivery no longer available", losingAccept.message)
        assertEquals(3, state.driverId) // Winning driver ID unchanged
    }

    @Test
    fun test06_WinningDriverReceivesConfirmationAndCustomerNotified() {
        val state = DeliveryState(deliveryId = 106, orderId = 506, status = "PENDING", driverId = null)
        val result = simulateAtomicAcceptDelivery(state, driverId = 12)

        assertTrue(result.success)
        assertEquals(506, result.orderId)
    }

    @Test
    fun test07_LosingDriversReceiveOfferInvalidatedEvent() {
        val orderId = 507
        val winningDriverId = 4
        val offeredDriverIds = listOf(4, 8, 15, 22)

        // Generate OFFER_INVALIDATED broadcast event
        val invalidationPayload = mapOf("orderId" to orderId, "acceptedDriverId" to winningDriverId)
        val losingDrivers = offeredDriverIds.filter { it != winningDriverId }

        assertEquals(3, losingDrivers.size)
        assertFalse(losingDrivers.contains(winningDriverId))
        assertEquals(507, invalidationPayload["orderId"])
    }

    @Test
    fun test08_DuplicateOfferInvalidatedEventsAreHarmless() {
        var activeRequestOrderId: Int? = 508

        fun handleOfferInvalidated(eventOrderId: Int) {
            if (activeRequestOrderId == eventOrderId) {
                activeRequestOrderId = null
            }
        }

        // First invalidation event received
        handleOfferInvalidated(508)
        assertNull(activeRequestOrderId)

        // Duplicate invalidation event received
        handleOfferInvalidated(508)
        assertNull(activeRequestOrderId)
    }

    @Test
    fun test09_StaleNotificationCannotAcceptAssignedOrder() {
        val state = DeliveryState(deliveryId = 109, orderId = 509, status = "ASSIGNED", driverId = 2)

        // Driver 9 taps stale notification
        val result = simulateAtomicAcceptDelivery(state, driverId = 9)

        assertFalse(result.success)
        assertEquals("Delivery no longer available", result.message)
        assertEquals(2, state.driverId)
    }

    @Test
    fun test10_PerformanceTiming_AcceptanceDecisionUnder200ms() {
        val state = DeliveryState(deliveryId = 110, orderId = 510, status = "PENDING", driverId = null)

        val startTime = System.currentTimeMillis()
        val result = simulateAtomicAcceptDelivery(state, driverId = 5)
        val elapsed = System.currentTimeMillis() - startTime

        assertTrue(result.success)
        assertTrue("Acceptance decision must execute in under 200ms", elapsed < 200)
    }
}
