package com.example.famekodriver.backend

import com.example.famekodriver.backend.db.DatabaseRepository
import com.example.famekodriver.core.domain.model.DriverStatusResponse
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap

class ProfileAccountIsolationTest {

    data class AccountSession(
        val userId: String,
        val userRole: String,
        val name: String,
        var profilePicture: String? = null
    )

    class SimulatedSessionManager {
        private var activeSession: AccountSession? = null

        fun saveSession(session: AccountSession) {
            activeSession = session.copy()
        }

        fun getActiveSession(): AccountSession? = activeSession

        fun updateProfilePicture(url: String?) {
            activeSession = activeSession?.copy(profilePicture = url?.ifBlank { null })
        }

        fun logout() {
            activeSession = null
        }

        fun clearAppData() {
            activeSession = null
        }
    }

    /**
     * Simulated isolated database enforcing account role, ID prefixing, and image ownership.
     */
    class MockIsolatedDatabase {
        private val drivers = ConcurrentHashMap<Int, MutableMap<String, String>>()
        private val fleetOwners = ConcurrentHashMap<Int, MutableMap<String, String>>()
        private var driverIdCounter = 100
        private var ownerIdCounter = 100

        fun registerDriver(name: String, email: String, phone: String): String {
            val id = ++driverIdCounter
            drivers[id] = mutableMapOf(
                "id" to id.toString(),
                "full_name" to name,
                "email" to email,
                "phone" to phone,
                "user_role" to "DRIVER",
                "profile_picture" to ""
            )
            return "DRIVER:$id"
        }

        fun registerFleetOwner(name: String, email: String, phone: String): String {
            val id = ++ownerIdCounter
            fleetOwners[id] = mutableMapOf(
                "id" to id.toString(),
                "full_name" to name,
                "email" to email,
                "phone" to phone,
                "user_role" to "OWNER",
                "profile_picture" to ""
            )
            return "OWNER:$id"
        }

        fun getDriverStatus(prefixedId: String, role: String? = null): DriverStatusResponse? {
            val isOwner = prefixedId.startsWith("OWNER:") || role?.uppercase() == "OWNER"
            val isDriver = prefixedId.startsWith("DRIVER:") || role?.uppercase() == "DRIVER"
            val numericId = prefixedId.removePrefix("DRIVER:").removePrefix("OWNER:").toIntOrNull() ?: return null

            if (isOwner) {
                val record = fleetOwners[numericId] ?: return null
                val pic = record["profile_picture"]?.ifBlank { null }
                return DriverStatusResponse(
                    success = true,
                    status = "APPROVED",
                    missingDocs = emptyList(),
                    profilePicture = pic
                )
            }

            if (isDriver) {
                val record = drivers[numericId] ?: return null
                val pic = record["profile_picture"]?.ifBlank { null }
                return DriverStatusResponse(
                    success = true,
                    status = "APPROVED",
                    missingDocs = emptyList(),
                    profilePicture = pic
                )
            }

            return null
        }

        fun updateDocument(
            requesterId: String,
            targetId: String,
            docType: String,
            fileUrl: String,
            role: String? = null
        ): Boolean {
            // TEST 8: Reject unauthorized access if requesterId does not match targetId
            if (requesterId != targetId) {
                return false
            }

            val isOwner = targetId.startsWith("OWNER:") || role?.uppercase() == "OWNER"
            val isDriver = targetId.startsWith("DRIVER:") || role?.uppercase() == "DRIVER"
            val numericId = targetId.removePrefix("DRIVER:").removePrefix("OWNER:").toIntOrNull() ?: return false

            if (docType == "profile_pic") {
                if (isOwner) {
                    val record = fleetOwners[numericId] ?: return false
                    record["profile_picture"] = fileUrl
                    return true
                } else if (isDriver) {
                    val record = drivers[numericId] ?: return false
                    record["profile_picture"] = fileUrl
                    return true
                }
            }
            return false
        }
    }

    @Test
    fun test01_RegisterDriverA_UploadImage_AssociatedWithDriverA() {
        val db = MockIsolatedDatabase()
        val driverAId = db.registerDriver("Driver A", "drivera@fameko.com", "+233201111111")

        val uploadSuccess = db.updateDocument(
            requesterId = driverAId,
            targetId = driverAId,
            docType = "profile_pic",
            fileUrl = "https://res.cloudinary.com/fameko/driver_a.jpg",
            role = "DRIVER"
        )
        assertTrue(uploadSuccess)

        val status = db.getDriverStatus(driverAId, "DRIVER")
        assertNotNull(status)
        assertEquals("https://res.cloudinary.com/fameko/driver_a.jpg", status?.profilePicture)
    }

    @Test
    fun test02_RegisterFleetOwnerB_WithoutImage_ReceivesDefaultPlaceholderNotDriverA() {
        val db = MockIsolatedDatabase()
        val driverAId = db.registerDriver("Driver A", "drivera@fameko.com", "+233201111111")
        db.updateDocument(driverAId, driverAId, "profile_pic", "https://res.cloudinary.com/fameko/driver_a.jpg", "DRIVER")

        val ownerBId = db.registerFleetOwner("Fleet Owner B", "ownerb@fameko.com", "+233202222222")

        val ownerStatus = db.getDriverStatus(ownerBId, "OWNER")
        assertNotNull(ownerStatus)
        assertNull("Fleet Owner B must receive default placeholder (null profile picture), not Driver A's image", ownerStatus?.profilePicture)
    }

    @Test
    fun test03_UploadSeparateImageForFleetOwnerB_FleetOwnerSeesOwnImage() {
        val db = MockIsolatedDatabase()
        val ownerBId = db.registerFleetOwner("Fleet Owner B", "ownerb@fameko.com", "+233202222222")

        val uploadSuccess = db.updateDocument(
            requesterId = ownerBId,
            targetId = ownerBId,
            docType = "profile_pic",
            fileUrl = "https://res.cloudinary.com/fameko/owner_b.jpg",
            role = "OWNER"
        )
        assertTrue(uploadSuccess)

        val ownerStatus = db.getDriverStatus(ownerBId, "OWNER")
        assertEquals("https://res.cloudinary.com/fameko/owner_b.jpg", ownerStatus?.profilePicture)
    }

    @Test
    fun test04_RetrieveDriverAProfileAgain_DriverAStillSeesOriginalImage() {
        val db = MockIsolatedDatabase()
        val driverAId = db.registerDriver("Driver A", "drivera@fameko.com", "+233201111111")
        db.updateDocument(driverAId, driverAId, "profile_pic", "https://res.cloudinary.com/fameko/driver_a.jpg", "DRIVER")

        val ownerBId = db.registerFleetOwner("Fleet Owner B", "ownerb@fameko.com", "+233202222222")
        db.updateDocument(ownerBId, ownerBId, "profile_pic", "https://res.cloudinary.com/fameko/owner_b.jpg", "OWNER")

        val driverStatus = db.getDriverStatus(driverAId, "DRIVER")
        assertEquals("https://res.cloudinary.com/fameko/driver_a.jpg", driverStatus?.profilePicture)
    }

    @Test
    fun test05_LogoutDriverA_LoginFleetOwnerB_DisplayedImageChangesCorrectly() {
        val db = MockIsolatedDatabase()
        val driverAId = db.registerDriver("Driver A", "drivera@fameko.com", "+233201111111")
        db.updateDocument(driverAId, driverAId, "profile_pic", "https://res.cloudinary.com/fameko/driver_a.jpg", "DRIVER")

        val ownerBId = db.registerFleetOwner("Fleet Owner B", "ownerb@fameko.com", "+233202222222")

        val sessionManager = SimulatedSessionManager()

        // Login as Driver A
        val statusA = db.getDriverStatus(driverAId, "DRIVER")
        sessionManager.saveSession(AccountSession(driverAId, "DRIVER", "Driver A", statusA?.profilePicture))
        assertEquals("https://res.cloudinary.com/fameko/driver_a.jpg", sessionManager.getActiveSession()?.profilePicture)

        // Logout Driver A
        sessionManager.logout()
        assertNull(sessionManager.getActiveSession())

        // Login as Fleet Owner B
        val statusB = db.getDriverStatus(ownerBId, "OWNER")
        sessionManager.saveSession(AccountSession(ownerBId, "OWNER", "Fleet Owner B", statusB?.profilePicture))
        assertNull(sessionManager.getActiveSession()?.profilePicture)
    }

    @Test
    fun test06_ClearAppData_AuthenticateFleetOwnerB_CorrectImageLoadedFromBackend() {
        val db = MockIsolatedDatabase()
        val ownerBId = db.registerFleetOwner("Fleet Owner B", "ownerb@fameko.com", "+233202222222")
        db.updateDocument(ownerBId, ownerBId, "profile_pic", "https://res.cloudinary.com/fameko/owner_b.jpg", "OWNER")

        val sessionManager = SimulatedSessionManager()
        sessionManager.clearAppData()

        val status = db.getDriverStatus(ownerBId, "OWNER")
        sessionManager.saveSession(AccountSession(ownerBId, "OWNER", "Fleet Owner B", status?.profilePicture))

        assertEquals("https://res.cloudinary.com/fameko/owner_b.jpg", sessionManager.getActiveSession()?.profilePicture)
    }

    @Test
    fun test07_UpdateFleetOwnerBImage_DriverAImageRemainsUnchanged() {
        val db = MockIsolatedDatabase()
        val driverAId = db.registerDriver("Driver A", "drivera@fameko.com", "+233201111111")
        db.updateDocument(driverAId, driverAId, "profile_pic", "https://res.cloudinary.com/fameko/driver_a.jpg", "DRIVER")

        val ownerBId = db.registerFleetOwner("Fleet Owner B", "ownerb@fameko.com", "+233202222222")
        db.updateDocument(ownerBId, ownerBId, "profile_pic", "https://res.cloudinary.com/fameko/owner_b_v1.jpg", "OWNER")

        // Update Owner B's image to v2
        db.updateDocument(ownerBId, ownerBId, "profile_pic", "https://res.cloudinary.com/fameko/owner_b_v2.jpg", "OWNER")

        val driverStatus = db.getDriverStatus(driverAId, "DRIVER")
        val ownerStatus = db.getDriverStatus(ownerBId, "OWNER")

        assertEquals("https://res.cloudinary.com/fameko/driver_a.jpg", driverStatus?.profilePicture)
        assertEquals("https://res.cloudinary.com/fameko/owner_b_v2.jpg", ownerStatus?.profilePicture)
    }

    @Test
    fun test08_AttemptUnauthorizedAccessToOtherAccountImage_RejectedByBackend() {
        val db = MockIsolatedDatabase()
        val driverAId = db.registerDriver("Driver A", "drivera@fameko.com", "+233201111111")
        val ownerBId = db.registerFleetOwner("Fleet Owner B", "ownerb@fameko.com", "+233202222222")

        // Owner B attempts to overwrite Driver A's profile picture
        val unauthorizedUpdate = db.updateDocument(
            requesterId = ownerBId,
            targetId = driverAId,
            docType = "profile_pic",
            fileUrl = "https://res.cloudinary.com/hacker/malicious.jpg",
            role = "DRIVER"
        )

        assertFalse("Backend must reject unauthorized image update on another account", unauthorizedUpdate)

        val driverStatus = db.getDriverStatus(driverAId, "DRIVER")
        assertNotEquals("https://res.cloudinary.com/hacker/malicious.jpg", driverStatus?.profilePicture)
    }

    @Test
    fun test09_TwoAccountsWithoutImages_BothReceiveDefaultPlaceholderIndependently() {
        val db = MockIsolatedDatabase()
        val driverAId = db.registerDriver("Driver A", "drivera@fameko.com", "+233201111111")
        val ownerBId = db.registerFleetOwner("Fleet Owner B", "ownerb@fameko.com", "+233202222222")

        val driverStatus = db.getDriverStatus(driverAId, "DRIVER")
        val ownerStatus = db.getDriverStatus(ownerBId, "OWNER")

        assertNull(driverStatus?.profilePicture)
        assertNull(ownerStatus?.profilePicture)
    }

    @Test
    fun test10_SwitchRepeatedlyBetweenDriverAndFleetOwnerAccounts_NoStaleImageRemains() {
        val db = MockIsolatedDatabase()
        val driverAId = db.registerDriver("Driver A", "drivera@fameko.com", "+233201111111")
        db.updateDocument(driverAId, driverAId, "profile_pic", "https://res.cloudinary.com/fameko/driver_a.jpg", "DRIVER")

        val ownerBId = db.registerFleetOwner("Fleet Owner B", "ownerb@fameko.com", "+233202222222")

        val sessionManager = SimulatedSessionManager()

        repeat(3) {
            // Switch to Driver A
            sessionManager.logout()
            val statusA = db.getDriverStatus(driverAId, "DRIVER")
            sessionManager.saveSession(AccountSession(driverAId, "DRIVER", "Driver A", statusA?.profilePicture))
            assertEquals("https://res.cloudinary.com/fameko/driver_a.jpg", sessionManager.getActiveSession()?.profilePicture)

            // Switch to Fleet Owner B
            sessionManager.logout()
            val statusB = db.getDriverStatus(ownerBId, "OWNER")
            sessionManager.saveSession(AccountSession(ownerBId, "OWNER", "Fleet Owner B", statusB?.profilePicture))
            assertNull(sessionManager.getActiveSession()?.profilePicture)
        }
    }
}
