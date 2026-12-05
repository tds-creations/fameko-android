package com.example.famekodriver.backend

import com.example.famekodriver.core.domain.model.RentalBookRequest
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

class RentalAvailabilitySyncTest {

    data class TestVehicle(
        val id: Int,
        val ownerId: Int,
        val name: String,
        var status: String = "AVAILABLE", // AVAILABLE, RESERVED, RENTED, MAINTENANCE, INACTIVE
        var isAvailable: Boolean = true
    )

    data class TestRental(
        val id: Int,
        val customerId: Int,
        val vehicleId: Int,
        var status: String = "PENDING" // PENDING, BOOKED, PAID, ACTIVE, COMPLETED, CANCELLED, REJECTED
    )

    /**
     * Simulated Backend Engine mirroring DatabaseRepository sync & locking rules.
     */
    class MockBackendRentalEngine {
        val vehicles = ConcurrentHashMap<Int, TestVehicle>()
        val rentals = ConcurrentHashMap<Int, TestRental>()
        private var vehicleCounter = 100
        private var rentalCounter = 1000

        fun addVehicle(ownerId: Int, name: String, status: String = "AVAILABLE"): TestVehicle {
            val id = ++vehicleCounter
            val isAvail = (status == "AVAILABLE")
            val v = TestVehicle(id, ownerId, name, status, isAvail)
            vehicles[id] = v
            return v
        }

        fun syncVehicleStatus(vehicleId: Int): TestVehicle? {
            val v = vehicles[vehicleId] ?: return null
            synchronized(v) {
                if (v.status == "MAINTENANCE" || v.status == "INACTIVE") {
                    v.isAvailable = false
                    return v
                }

                // Check active/booked rentals
                val activeOrBooked = rentals.values.filter { 
                    it.vehicleId == vehicleId && it.status in listOf("PENDING", "BOOKED", "PAID", "ACTIVE", "ASSIGNED", "IN_PROGRESS")
                }.sortedBy { 
                    when (it.status) {
                        "ACTIVE", "ASSIGNED", "IN_PROGRESS" -> 1
                        "BOOKED", "PAID" -> 2
                        else -> 3
                    }
                }

                if (activeOrBooked.isNotEmpty()) {
                    val highestPriorityStatus = activeOrBooked.first().status
                    if (highestPriorityStatus in listOf("ACTIVE", "ASSIGNED", "IN_PROGRESS")) {
                        v.status = "RENTED"
                        v.isAvailable = false
                    } else {
                        v.status = "RESERVED"
                        v.isAvailable = false
                    }
                } else {
                    v.status = "AVAILABLE"
                    v.isAvailable = true
                }
            }
            return v
        }

        fun getFleetVehicles(ownerId: Int): List<TestVehicle> {
            vehicles.keys.forEach { syncVehicleStatus(it) }
            return vehicles.values.filter { it.ownerId == ownerId || it.ownerId == 1 }
        }

        fun getCustomerCatalog(onlyAvailable: Boolean = true): List<TestVehicle> {
            vehicles.keys.forEach { syncVehicleStatus(it) }
            return vehicles.values.filter { 
                if (onlyAvailable) (it.isAvailable && it.status == "AVAILABLE") else true
            }
        }

        fun bookRental(customerId: Int, vehicleId: Int): TestRental {
            val v = vehicles[vehicleId] ?: throw IllegalStateException("Vehicle not found")
            synchronized(v) {
                syncVehicleStatus(vehicleId)
                if (!v.isAvailable || v.status != "AVAILABLE") {
                    throw IllegalStateException("Sorry, this vehicle is no longer available for the selected rental period.")
                }

                val hasOverlapping = rentals.values.any {
                    it.vehicleId == vehicleId && it.status in listOf("PENDING", "BOOKED", "PAID", "ACTIVE", "ASSIGNED", "IN_PROGRESS")
                }
                if (hasOverlapping) {
                    throw IllegalStateException("Sorry, this vehicle is no longer available for the selected rental period.")
                }

                val rId = ++rentalCounter
                val rental = TestRental(rId, customerId, vehicleId, "BOOKED")
                rentals[rId] = rental
                v.status = "RESERVED"
                v.isAvailable = false
                return rental
            }
        }

        fun updateRentalStatus(rentalId: Int, newStatus: String) {
            val r = rentals[rentalId] ?: return
            synchronized(r) {
                r.status = newStatus
                syncVehicleStatus(r.vehicleId)
            }
        }
    }

    @Test
    fun test01_AvailableVehicleAppearsAvailableToFleetOwnerAndCustomers() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Toyota Camry")

        val ownerVehicles = engine.getFleetVehicles(10)
        assertEquals(1, ownerVehicles.size)
        assertEquals("AVAILABLE", ownerVehicles[0].status)
        assertTrue(ownerVehicles[0].isAvailable)

        val customerCatalog = engine.getCustomerCatalog(onlyAvailable = true)
        assertEquals(1, customerCatalog.size)
        assertEquals(v.id, customerCatalog[0].id)
    }

    @Test
    fun test02_RentalSuccessfullyStarted_FleetOwnerSeesRented() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Toyota Camry")

        val rental = engine.bookRental(customerId = 50, vehicleId = v.id)
        engine.updateRentalStatus(rental.id, "ACTIVE")

        val ownerVehicles = engine.getFleetVehicles(10)
        assertEquals("RENTED", ownerVehicles[0].status)
        assertFalse(ownerVehicles[0].isAvailable)
    }

    @Test
    fun test03_CustomerSearchNoLongerReturnsRentedVehicleAsAvailable() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Toyota Camry")

        val rental = engine.bookRental(customerId = 50, vehicleId = v.id)
        engine.updateRentalStatus(rental.id, "ACTIVE")

        val catalog = engine.getCustomerCatalog(onlyAvailable = true)
        assertTrue("Rented vehicle must be excluded from customer available catalog", catalog.none { it.id == v.id })
    }

    @Test
    fun test04_CustomerAttemptsToRentSameVehicleDuringActiveRental_BackendRejects() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Toyota Camry")

        val rental = engine.bookRental(customerId = 50, vehicleId = v.id)
        engine.updateRentalStatus(rental.id, "ACTIVE")

        try {
            engine.bookRental(customerId = 51, vehicleId = v.id)
            fail("Backend must reject booking attempt on active rented vehicle")
        } catch (e: IllegalStateException) {
            assertEquals("Sorry, this vehicle is no longer available for the selected rental period.", e.message)
        }
    }

    @Test
    fun test05_TwoCustomersAttemptOverlappingRentalsSimultaneously_OnlyOneSucceeds() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Hyundai Elantra")

        val latch = CountDownLatch(1)
        val doneLatch = CountDownLatch(2)
        val executor = Executors.newFixedThreadPool(2)

        var successCount = 0
        var failureCount = 0

        repeat(2) { idx ->
            executor.submit {
                try {
                    latch.await()
                    engine.bookRental(customerId = 100 + idx, vehicleId = v.id)
                    synchronized(this) { successCount++ }
                } catch (_: Exception) {
                    synchronized(this) { failureCount++ }
                } finally {
                    doneLatch.countDown()
                }
            }
        }

        latch.countDown()
        doneLatch.await()
        executor.shutdown()

        assertEquals(1, successCount)
        assertEquals(1, failureCount)
    }

    @Test
    fun test06_RentalCancelledBeforeStart_AvailabilityRestored() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Honda Accord")

        val rental = engine.bookRental(customerId = 50, vehicleId = v.id)
        assertEquals("RESERVED", engine.getFleetVehicles(10)[0].status)

        engine.updateRentalStatus(rental.id, "CANCELLED")

        val ownerVehicles = engine.getFleetVehicles(10)
        assertEquals("AVAILABLE", ownerVehicles[0].status)
        assertTrue(ownerVehicles[0].isAvailable)

        val catalog = engine.getCustomerCatalog(onlyAvailable = true)
        assertEquals(1, catalog.size)
    }

    @Test
    fun test07_RentalCompletedAndVehicleReturned_AvailabilityRestored() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Nissan Altima")

        val rental = engine.bookRental(customerId = 50, vehicleId = v.id)
        engine.updateRentalStatus(rental.id, "ACTIVE")
        assertEquals("RENTED", engine.getFleetVehicles(10)[0].status)

        engine.updateRentalStatus(rental.id, "COMPLETED")

        val ownerVehicles = engine.getFleetVehicles(10)
        assertEquals("AVAILABLE", ownerVehicles[0].status)
        assertTrue(ownerVehicles[0].isAvailable)
    }

    @Test
    fun test08_VehicleUnderMaintenanceCannotAppearAsAvailable() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Kia Sportage", status = "MAINTENANCE")

        val ownerVehicles = engine.getFleetVehicles(10)
        assertEquals("MAINTENANCE", ownerVehicles[0].status)
        assertFalse(ownerVehicles[0].isAvailable)

        val catalog = engine.getCustomerCatalog(onlyAvailable = true)
        assertTrue(catalog.none { it.id == v.id })

        try {
            engine.bookRental(customerId = 50, vehicleId = v.id)
            fail("Booking maintenance vehicle must fail")
        } catch (e: IllegalStateException) {
            assertEquals("Sorry, this vehicle is no longer available for the selected rental period.", e.message)
        }
    }

    @Test
    fun test09_FleetOwnerLogsOutAndIn_CorrectServerSideStatusRemainsVisible() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Toyota RAV4")

        val rental = engine.bookRental(customerId = 50, vehicleId = v.id)
        engine.updateRentalStatus(rental.id, "ACTIVE")

        // Simulate logout & re-fetch
        val freshOwnerVehicles = engine.getFleetVehicles(10)
        assertEquals("RENTED", freshOwnerVehicles[0].status)
    }

    @Test
    fun test10_CustomerClearsDataAndLogsIn_CorrectAvailabilityDisplayed() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Toyota Prado")

        val rental = engine.bookRental(customerId = 50, vehicleId = v.id)
        engine.updateRentalStatus(rental.id, "ACTIVE")

        // Simulate customer clear storage & catalog refresh
        val catalog = engine.getCustomerCatalog(onlyAvailable = true)
        assertTrue(catalog.none { it.id == v.id })
    }

    @Test
    fun test11_ConflictingRentalWindow_BackendBlocksOverlappingBookings() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Ford Explorer")

        engine.bookRental(customerId = 50, vehicleId = v.id)

        try {
            engine.bookRental(customerId = 51, vehicleId = v.id)
            fail("Overlapping booking should be blocked")
        } catch (e: IllegalStateException) {
            assertEquals("Sorry, this vehicle is no longer available for the selected rental period.", e.message)
        }
    }

    @Test
    fun test12_AdminPortalVehicleAvailabilityConsistency() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Mercedes Benz C300")

        engine.bookRental(customerId = 50, vehicleId = v.id)

        val allVehiclesAdmin = engine.getCustomerCatalog(onlyAvailable = false)
        val adminViewVehicle = allVehiclesAdmin.find { it.id == v.id }

        assertNotNull(adminViewVehicle)
        assertEquals("RESERVED", adminViewVehicle?.status)
        assertFalse(adminViewVehicle!!.isAvailable)
    }
}
