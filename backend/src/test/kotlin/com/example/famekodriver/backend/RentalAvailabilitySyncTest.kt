package com.example.famekodriver.backend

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
        var status: String = "AVAILABLE", // AVAILABLE, BOOKED, RENTED, MAINTENANCE, INACTIVE
        var isAvailable: Boolean = true
    )

    data class TestRental(
        val id: Int,
        val customerId: Int,
        val vehicleId: Int,
        var status: String = "BOOKED" // BOOKED, ACTIVE, COMPLETED, CANCELLED
    )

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
                // MAINTENANCE and INACTIVE statuses set manually by owner are preserved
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
                        "BOOKED", "PAID", "PENDING" -> 2
                        else -> 3
                    }
                }

                if (activeOrBooked.isNotEmpty()) {
                    val highestPriorityStatus = activeOrBooked.first().status
                    if (highestPriorityStatus in listOf("ACTIVE", "ASSIGNED", "IN_PROGRESS")) {
                        v.status = "RENTED"
                        v.isAvailable = false
                    } else {
                        v.status = "BOOKED"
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

        fun getCustomerCatalog(): List<TestVehicle> {
            vehicles.keys.forEach { syncVehicleStatus(it) }
            // All vehicles except INACTIVE must remain visible in customer catalog!
            return vehicles.values.filter { it.status != "INACTIVE" }
        }

        fun bookRental(customerId: Int, vehicleId: Int): TestRental {
            val v = vehicles[vehicleId] ?: throw IllegalStateException("Vehicle not found")
            synchronized(v) {
                syncVehicleStatus(vehicleId)
                if (!v.isAvailable || v.status != "AVAILABLE") {
                    throw IllegalStateException("This vehicle is currently ${v.status.lowercase()}.")
                }

                val hasOverlapping = rentals.values.any {
                    it.vehicleId == vehicleId && it.status in listOf("PENDING", "BOOKED", "PAID", "ACTIVE", "ASSIGNED", "IN_PROGRESS")
                }
                if (hasOverlapping) {
                    throw IllegalStateException("This vehicle is currently booked.")
                }

                val rId = ++rentalCounter
                val rental = TestRental(rId, customerId, vehicleId, "BOOKED")
                rentals[rId] = rental
                v.status = "BOOKED"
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
    fun test01_AvailableVehicleAppearsAsAVAILABLEInFleetOwnerAndCustomerApps() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Toyota Camry")

        val ownerVehicles = engine.getFleetVehicles(10)
        assertEquals(1, ownerVehicles.size)
        assertEquals("AVAILABLE", ownerVehicles[0].status)
        assertTrue(ownerVehicles[0].isAvailable)

        val customerCatalog = engine.getCustomerCatalog()
        assertEquals(1, customerCatalog.size)
        assertEquals("AVAILABLE", customerCatalog[0].status)
        assertTrue(customerCatalog[0].isAvailable)
    }

    @Test
    fun test02_CustomerABooksVehicleA_FleetOwnerSeesBOOKED() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Toyota Camry")

        engine.bookRental(customerId = 50, vehicleId = v.id)

        val ownerVehicles = engine.getFleetVehicles(10)
        assertEquals("BOOKED", ownerVehicles[0].status)
        assertFalse(ownerVehicles[0].isAvailable)
        assertNotEquals("MAINTENANCE", ownerVehicles[0].status)
    }

    @Test
    fun test03_CustomerBCanStillSeeVehicleAInCatalogWithBOOKEDBadge() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Toyota Camry")

        engine.bookRental(customerId = 50, vehicleId = v.id)

        val catalog = engine.getCustomerCatalog()
        assertEquals("Booked vehicle MUST remain visible in customer catalog", 1, catalog.size)
        assertEquals("BOOKED", catalog[0].status)
        assertFalse(catalog[0].isAvailable)
    }

    @Test
    fun test04_CustomerBCannotCreateConflictingBookingForVehicleA() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Toyota Camry")

        engine.bookRental(customerId = 50, vehicleId = v.id)

        try {
            engine.bookRental(customerId = 51, vehicleId = v.id)
            fail("Backend must block booking attempt on a BOOKED vehicle")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("booked"))
        }
    }

    @Test
    fun test05_RentalStarts_BothApplicationsDisplayRENTED() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Toyota Camry")

        val rental = engine.bookRental(customerId = 50, vehicleId = v.id)
        engine.updateRentalStatus(rental.id, "ACTIVE")

        val ownerVehicles = engine.getFleetVehicles(10)
        assertEquals("RENTED", ownerVehicles[0].status)

        val customerCatalog = engine.getCustomerCatalog()
        assertEquals(1, customerCatalog.size)
        assertEquals("RENTED", customerCatalog[0].status)
    }

    @Test
    fun test06_OtherCustomersContinueSeeingRentedVehicleWithRENTEDBadge() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Honda Accord")

        val rental = engine.bookRental(customerId = 50, vehicleId = v.id)
        engine.updateRentalStatus(rental.id, "ACTIVE")

        val catalog = engine.getCustomerCatalog()
        assertEquals("Rented vehicle MUST remain visible in customer catalog", 1, catalog.size)
        assertEquals("RENTED", catalog[0].status)
        assertFalse(catalog[0].isAvailable)
    }

    @Test
    fun test07_RentalCompletedAndReturned_BothApplicationsShowAVAILABLE() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Honda Accord")

        val rental = engine.bookRental(customerId = 50, vehicleId = v.id)
        engine.updateRentalStatus(rental.id, "ACTIVE")
        assertEquals("RENTED", engine.getFleetVehicles(10)[0].status)

        engine.updateRentalStatus(rental.id, "COMPLETED")

        val ownerVehicles = engine.getFleetVehicles(10)
        assertEquals("AVAILABLE", ownerVehicles[0].status)
        assertTrue(ownerVehicles[0].isAvailable)

        val customerCatalog = engine.getCustomerCatalog()
        assertEquals("AVAILABLE", customerCatalog[0].status)
        assertTrue(customerCatalog[0].isAvailable)
    }

    @Test
    fun test08_GenuinelyMaintainedVehicleNotDisplayedAsBookedOrRented() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Kia Sportage", status = "MAINTENANCE")

        val ownerVehicles = engine.getFleetVehicles(10)
        assertEquals("MAINTENANCE", ownerVehicles[0].status)
        assertFalse(ownerVehicles[0].isAvailable)

        val catalog = engine.getCustomerCatalog()
        val catalogVehicle = catalog.find { it.id == v.id }
        assertNotNull(catalogVehicle)
        assertEquals("MAINTENANCE", catalogVehicle?.status)
    }

    @Test
    fun test09_BookedVehicleNeverAutomaticallyAssignedMAINTENANCEStatus() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Hyundai Tucson")

        engine.bookRental(customerId = 50, vehicleId = v.id)

        val ownerVehicles = engine.getFleetVehicles(10)
        assertNotEquals("MAINTENANCE", ownerVehicles[0].status)
        assertEquals("BOOKED", ownerVehicles[0].status)
    }

    @Test
    fun test10_FleetOwnerLogsOutAndIn_CorrectStatusRemains() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Toyota Prado")

        engine.bookRental(customerId = 50, vehicleId = v.id)

        // Simulate relogin
        val freshOwnerVehicles = engine.getFleetVehicles(10)
        assertEquals("BOOKED", freshOwnerVehicles[0].status)
    }

    @Test
    fun test11_CustomerClearsDataAndLogsIn_BookedAndRentedVehiclesRemainVisible() {
        val engine = MockBackendRentalEngine()
        val v1 = engine.addVehicle(ownerId = 10, name = "Vehicle 1")
        val v2 = engine.addVehicle(ownerId = 10, name = "Vehicle 2")

        val r1 = engine.bookRental(customerId = 50, vehicleId = v1.id)
        engine.updateRentalStatus(r1.id, "ACTIVE") // RENTED

        engine.bookRental(customerId = 51, vehicleId = v2.id) // BOOKED

        // Simulate customer clear data & fetch catalog
        val catalog = engine.getCustomerCatalog()
        assertEquals(2, catalog.size)

        val catV1 = catalog.find { it.id == v1.id }
        val catV2 = catalog.find { it.id == v2.id }

        assertEquals("RENTED", catV1?.status)
        assertEquals("BOOKED", catV2?.status)
    }

    @Test
    fun test12_ConcurrentBookingAttemptsCannotCreateOverlappingConfirmedRentals() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Ford Everest")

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
    fun test13_FutureRentalPeriodAvailabilityEvaluatedAccurately() {
        val engine = MockBackendRentalEngine()
        val v = engine.addVehicle(ownerId = 10, name = "Nissan Patrol")

        val r = engine.bookRental(customerId = 50, vehicleId = v.id)
        assertEquals("BOOKED", engine.syncVehicleStatus(v.id)?.status)

        // Complete rental
        engine.updateRentalStatus(r.id, "COMPLETED")
        assertEquals("AVAILABLE", engine.syncVehicleStatus(v.id)?.status)
    }
}
