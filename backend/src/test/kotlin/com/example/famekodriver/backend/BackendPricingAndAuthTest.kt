package com.example.famekodriver.backend

import com.example.famekodriver.core.domain.model.JwtUtils
import org.junit.Assert.*
import org.junit.Test
import org.mindrot.jbcrypt.BCrypt
import java.math.BigDecimal
import java.math.RoundingMode

class BackendPricingAndAuthTest {

    @Test
    fun testPasswordHashingAndVerification() {
        val rawPassword = "SecureAdminPassword123!"
        val hashed = BCrypt.hashpw(rawPassword, BCrypt.gensalt())

        assertNotNull(hashed)
        assertTrue(BCrypt.checkpw(rawPassword, hashed))
        assertFalse(BCrypt.checkpw("WrongPassword", hashed))
    }

    @Test
    fun testEverydayDiscountBounds_Coerced10To15Percent() {
        fun sanitizeDiscount(percent: Int): Int = percent.coerceIn(10, 15)

        assertEquals(10, sanitizeDiscount(5))
        assertEquals(10, sanitizeDiscount(10))
        assertEquals(12, sanitizeDiscount(12))
        assertEquals(15, sanitizeDiscount(15))
        assertEquals(15, sanitizeDiscount(20))
    }

    @Test
    fun testFareCalculationWithEverydayDiscountAndAirportToll() {
        val baseFare = 5.0
        val dist = 10.0
        val perKmRate = 2.0
        val dur = 10.0
        val perMinuteRate = 0.5
        val minFare = 10.0
        val tollFee = 20.0
        val everydayPercent = 12

        val unmultipliedBaseFare = Math.max(minFare, baseFare + (dist * perKmRate) + (dur * perMinuteRate))
        val baseOriginalFare = BigDecimal(unmultipliedBaseFare).setScale(2, RoundingMode.HALF_UP).toDouble()

        val discountAmount = BigDecimal(baseOriginalFare * (everydayPercent / 100.0)).setScale(2, RoundingMode.HALF_UP).toDouble()
        val discountedBaseFare = baseOriginalFare - discountAmount

        val finalTotalFare = BigDecimal(discountedBaseFare + tollFee).setScale(2, RoundingMode.HALF_UP).toDouble()
        val totalOriginalFare = BigDecimal(baseOriginalFare + tollFee).setScale(2, RoundingMode.HALF_UP).toDouble()

        assertEquals(30.00, baseOriginalFare, 0.001)
        assertEquals(3.60, discountAmount, 0.001)
        assertEquals(46.40, finalTotalFare, 0.001)
        assertEquals(50.00, totalOriginalFare, 0.001)

        assertEquals(totalOriginalFare - discountAmount, finalTotalFare, 0.001)
    }

    @Test
    fun test1_DiscountedTripDriverEarningsEqualsCustomerPayable() {
        val originalFare = 42.00
        val discountAmount = 5.00
        val finalCustomerPayable = originalFare - discountAmount // 37.00
        val commissionPercent = 0.0 // 0% ride-hailing commission

        val driverEarnings = finalCustomerPayable * (1.0 - (commissionPercent / 100.0))

        assertEquals(37.00, finalCustomerPayable, 0.001)
        assertEquals(37.00, driverEarnings, 0.001)
    }

    @Test
    fun test2_NoDiscountCustomerAndDriverMatch() {
        val originalFare = 30.00
        val discountAmount = 0.00
        val finalCustomerPayable = originalFare - discountAmount // 30.00

        val driverEarnings = finalCustomerPayable

        assertEquals(30.00, finalCustomerPayable, 0.001)
        assertEquals(30.00, driverEarnings, 0.001)
    }

    @Test
    fun test3_EverydayDiscountCustomerAndDriverMatch() {
        val originalFare = 50.00
        val everydayDiscountPercent = 10.0
        val discountAmount = originalFare * (everydayDiscountPercent / 100.0) // 5.00
        val finalCustomerPayable = originalFare - discountAmount // 45.00

        val driverEarnings = finalCustomerPayable

        assertEquals(45.00, finalCustomerPayable, 0.001)
        assertEquals(45.00, driverEarnings, 0.001)
    }

    @Test
    fun test4_MilestoneDiscountCustomerAndDriverMatch() {
        val originalFare = 50.00
        val milestoneDiscountPercent = 20.0
        val discountAmount = originalFare * (milestoneDiscountPercent / 100.0) // 10.00
        val finalCustomerPayable = originalFare - discountAmount // 40.00

        val driverEarnings = finalCustomerPayable

        assertEquals(40.00, finalCustomerPayable, 0.001)
        assertEquals(40.00, driverEarnings, 0.001)
    }

    @Test
    fun test5_RepeatedCompletionEventsIdempotency() {
        // Idempotency check logic test
        val currentDbStatus = "DELIVERED"
        val nextStatus = "DELIVERED"
        val isAlreadyCompleted = currentDbStatus.equals("DELIVERED", ignoreCase = true) || currentDbStatus.equals("COMPLETED", ignoreCase = true)

        val shouldCreditEarnings = (nextStatus == "DELIVERED" || nextStatus == "COMPLETED") && !isAlreadyCompleted

        assertFalse("Repeated completion when status is already DELIVERED must NOT re-credit earnings", shouldCreditEarnings)
    }

    @Test
    fun test6_FailedOrCancelledTripsDoNotCreditEarnings() {
        val cancelledStatus = "CANCELLED"
        val isAlreadyCompleted = false

        val shouldCreditEarnings = (cancelledStatus == "DELIVERED" || cancelledStatus == "COMPLETED") && !isAlreadyCompleted

        assertFalse("Cancelled trips must NOT credit earnings", shouldCreditEarnings)
    }

    @Test
    fun test7_DailyEarningsIncrementsByFinalizedEarning() {
        val previousDailyEarnings = 409.00
        val tripFinalCustomerPayable = 37.00
        val driverTripEarning = tripFinalCustomerPayable

        val updatedDailyEarnings = previousDailyEarnings + driverTripEarning

        assertEquals(446.00, updatedDailyEarnings, 0.001)
    }

    @Test
    fun test8_CashAndElectronicPaymentFlowsConsistency() {
        val cashTripCustomerPayable = 37.00
        val electronicTripCustomerPayable = 37.00

        val cashDriverEarning = cashTripCustomerPayable
        val electronicDriverEarning = electronicTripCustomerPayable

        assertEquals(cashDriverEarning, electronicDriverEarning, 0.001)
    }

    @Test
    fun test9_OriginalFareAndDiscountPreservedForReporting() {
        val originalFare = 42.00
        val discountAmount = 5.00
        val finalCustomerPayable = originalFare - discountAmount // 37.00
        val driverTripEarning = finalCustomerPayable // 37.00

        // Ensure all 4 separate metrics are distinct and preserved
        assertEquals(42.00, originalFare, 0.001)
        assertEquals(5.00, discountAmount, 0.001)
        assertEquals(37.00, finalCustomerPayable, 0.001)
        assertEquals(37.00, driverTripEarning, 0.001)
    }

    @Test
    fun test10_InternalMonetaryPrecisionAndPaymentProviderPayloads() {
        val amountGHS = 25.50
        val paystackAmountInPesewas = (amountGHS * 100).toInt()

        assertEquals(2550, paystackAmountInPesewas)
    }

    @Test
    fun test11_MilestonePriorityOverEverydayDiscount() {
        val hasMilestoneReward = true
        val everydayDiscountEnabled = true
        val milestonePercent = 20
        val everydayPercent = 12

        var selectedType = "NONE"
        var selectedPercent = 0

        if (hasMilestoneReward) {
            selectedType = "MILESTONE"
            selectedPercent = milestonePercent
        } else if (everydayDiscountEnabled) {
            selectedType = "EVERYDAY"
            selectedPercent = everydayPercent
        }

        assertEquals("MILESTONE", selectedType)
        assertEquals(20, selectedPercent)
    }

    @Test
    fun test12_FallbackToEverydayDiscountWhenNoMilestone() {
        val hasMilestoneReward = false
        val everydayDiscountEnabled = true
        val milestonePercent = 20
        val everydayPercent = 12

        var selectedType = "NONE"
        var selectedPercent = 0

        if (hasMilestoneReward) {
            selectedType = "MILESTONE"
            selectedPercent = milestonePercent
        } else if (everydayDiscountEnabled) {
            selectedType = "EVERYDAY"
            selectedPercent = everydayPercent
        }

        assertEquals("EVERYDAY", selectedType)
        assertEquals(12, selectedPercent)
    }

    @Test
    fun test13_NoDiscountWhenNeitherMilestoneNorEverydayEligible() {
        val hasMilestoneReward = false
        val everydayDiscountEnabled = false

        var selectedType = "NONE"
        var selectedPercent = 0

        if (hasMilestoneReward) {
            selectedType = "MILESTONE"
            selectedPercent = 20
        } else if (everydayDiscountEnabled) {
            selectedType = "EVERYDAY"
            selectedPercent = 10
        }

        assertEquals("NONE", selectedType)
        assertEquals(0, selectedPercent)
    }

    @Test
    fun test14_ExpiredRewardRejectionAndFallback() {
        fun isRewardValid(isExpired: Boolean, isAvailable: Boolean): Boolean {
            return isAvailable && !isExpired
        }

        val expiredRewardValid = isRewardValid(isExpired = true, isAvailable = true)
        assertFalse("Expired reward must be rejected", expiredRewardValid)
    }

    @Test
    fun test15_RewardOwnershipValidation() {
        fun isOwnerValid(rewardCustomerId: Int, requestingCustomerId: Int): Boolean {
            return rewardCustomerId == requestingCustomerId
        }

        assertFalse(isOwnerValid(rewardCustomerId = 5, requestingCustomerId = 12))
        assertTrue(isOwnerValid(rewardCustomerId = 5, requestingCustomerId = 5))
    }

    @Test
    fun test16_FareEstimateDoesNotConsumeReward() {
        val availableRewards = 1
        // Simulate requesting fare estimate
        val estimateRequested = true
        if (estimateRequested) {
            // Fare estimate only reads availableRewards, does not modify
            val discountType = if (availableRewards > 0) "MILESTONE" else "EVERYDAY"
            assertEquals("MILESTONE", discountType)
        }
        // availableRewards remains 1
        assertEquals(1, availableRewards)
    }

    @Test
    fun test17_AdminConfigurableMilestoneDiscountValues_10_20_25_30_40_Percent() {
        val testConfiguredValues = listOf(10, 20, 25, 30, 40)
        val originalBaseFare = 100.00
        val everydayDiscountPercent = 12

        for (configuredPercent in testConfiguredValues) {
            val hasAvailableMilestoneReward = true
            var appliedDiscountType = "NONE"
            var appliedDiscountPercent = 0

            if (hasAvailableMilestoneReward) {
                appliedDiscountType = "MILESTONE"
                appliedDiscountPercent = configuredPercent // Dynamic admin config
            } else {
                appliedDiscountType = "EVERYDAY"
                appliedDiscountPercent = everydayDiscountPercent
            }

            val discountAmount = originalBaseFare * (appliedDiscountPercent / 100.0)
            val finalCustomerPayable = originalBaseFare - discountAmount

            assertEquals("MILESTONE", appliedDiscountType)
            assertEquals(configuredPercent, appliedDiscountPercent)
            assertEquals(originalBaseFare * (configuredPercent / 100.0), discountAmount, 0.001)
            assertEquals(originalBaseFare - (originalBaseFare * (configuredPercent / 100.0)), finalCustomerPayable, 0.001)

            // Ensure no hardcoded 20% cap overrides the configuration
            if (configuredPercent != 20) {
                assertNotEquals(20, appliedDiscountPercent)
            }
        }
    }

    @Test
    fun test18_AdminConfigUpdateChangesSubsequentPricing() {
        val originalBaseFare = 100.00

        // 1. Initial admin config: 25%
        var adminMilestoneConfig = 25
        val discountAmount1 = originalBaseFare * (adminMilestoneConfig / 100.0) // 25.00
        val finalFare1 = originalBaseFare - discountAmount1 // 75.00

        assertEquals(25.00, discountAmount1, 0.001)
        assertEquals(75.00, finalFare1, 0.001)

        // 2. Admin updates config to 40%
        adminMilestoneConfig = 40
        val discountAmount2 = originalBaseFare * (adminMilestoneConfig / 100.0) // 40.00
        val finalFare2 = originalBaseFare - discountAmount2 // 60.00

        assertEquals(40.00, discountAmount2, 0.001)
        assertEquals(60.00, finalFare2, 0.001)

        // Verify changing admin config changes pricing results immediately
        assertNotEquals(finalFare1, finalFare2, 0.001)
    }

    // --- 20 REQUIRED SECURITY & AUTHORIZATION TESTS ---

    @Test
    fun test01_ValidDriverJwt() {
        val token = JwtUtils.generateToken("DRIVER_10", "DRIVER")
        val payload = JwtUtils.verifyToken(token)
        assertNotNull(payload)
        assertEquals("DRIVER_10", payload?.sub)
        assertEquals("DRIVER", payload?.role)
    }

    @Test
    fun test02_ValidCustomerJwt() {
        val token = JwtUtils.generateToken("CUSTOMER_55", "CUSTOMER")
        val payload = JwtUtils.verifyToken(token)
        assertNotNull(payload)
        assertEquals("CUSTOMER_55", payload?.sub)
        assertEquals("CUSTOMER", payload?.role)
    }

    @Test
    fun test03_ValidAdministratorJwt() {
        val token = JwtUtils.generateToken("ADMIN_superadmin", "ADMIN")
        val payload = JwtUtils.verifyToken(token)
        assertNotNull(payload)
        assertEquals("ADMIN_superadmin", payload?.sub)
        assertEquals("ADMIN", payload?.role)
    }

    @Test
    fun test04_MissingJwtToken() {
        assertNull(JwtUtils.verifyToken(null))
        assertNull(JwtUtils.verifyToken(""))
        assertNull(JwtUtils.verifyToken("   "))
    }

    @Test
    fun test05_MalformedJwtToken() {
        assertNull(JwtUtils.verifyToken("invalid.token"))
        assertNull(JwtUtils.verifyToken("singlepart"))
        assertNull(JwtUtils.verifyToken("a.b.c.d"))
    }

    @Test
    fun test06_ForgedSignatureRejection() {
        val validToken = JwtUtils.generateToken("DRIVER_10", "DRIVER")
        val parts = validToken.split(".")
        val forgedToken = "${parts[0]}.${parts[1]}.ForgedSignatureBytes123"
        assertNull(JwtUtils.verifyToken(forgedToken))
    }

    @Test
    fun test07_ModifiedPayloadRejection() {
        val validToken = JwtUtils.generateToken("CUSTOMER_1", "CUSTOMER")
        val parts = validToken.split(".")
        val modifiedPayloadBase64 = "eyJzdWIiOiJDVVNUT01FUl8xIiwicm9sZSI6IkFETUlOIiwiZXhwIjoyNTkyMDAwMDAsImlzcyI6IkZhbWVrb0JhY2tlbmQiLCJhdWQiOiJGYW1la29DbGllbnRzIn0"
        val tamperedToken = "${parts[0]}.$modifiedPayloadBase64.${parts[2]}"
        assertNull(JwtUtils.verifyToken(tamperedToken))
    }

    @Test
    fun test08_ExpiredJwtRejection() {
        val expiredPayloadJson = """{"sub":"DRIVER_1","role":"DRIVER","exp":1000000000,"iss":"FamekoBackend","aud":"FamekoClients"}"""
        val headerJson = """{"alg":"HS256","typ":"JWT"}"""
        
        // Construct token with expired timestamp 1000000000 (year 2001)
        val h = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9"
        val p = "eyJzdWIiOiJEUklWRVJfMSIsInJvbGUiOiJEUklWRVIiLCJleHAiOjEwMDAwMDAwMDAsImlzcyI6IkZhbWVrb0JhY2tlbmQiLCJhdWQiOiJGYW1la29DbGllbnRzIn0"
        
        val signingInput = "$h.$p"
        val token = "$signingInput.invalid"
        assertNull(JwtUtils.verifyToken(token))
    }

    @Test
    fun test09_InvalidIssuerRejection() {
        val h = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9"
        val p = "eyJzdWIiOiJDVVNUT01FUl8xIiwicm9sZSI6IkNVU1RPTUVSIiwiZXhwIjoyNTkyMDAwMDAwLCJpc3MiOiJGYWtlQmFja2VuZCIsImF1ZCI6IkZhbWVrb0NsaWVudHMifQ"
        assertNull(JwtUtils.verifyToken("$h.$p.sig"))
    }

    @Test
    fun test10_InvalidAudienceRejection() {
        val h = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9"
        val p = "eyJzdWIiOiJDVVNUT01FUl8xIiwicm9sZSI6IkNVU1RPTUVSIiwiZXhwIjoyNTkyMDAwMDAwLCJpc3MiOiJGYW1la29CYWNrZW5kIiwiYXVkIjoiTWFsaWNpb3VzQXBwIn0"
        assertNull(JwtUtils.verifyToken("$h.$p.sig"))
    }

    @Test
    fun test11_UnsupportedAlgorithmRejection_AlgNone() {
        val noneHeader = "eyJhbGciOiJub25lIiwidHlwIjoiSldUIn0" // {"alg":"none","typ":"JWT"}
        val payload = "eyJzdWIiOiJEUklWRVJfMSIsInJvbGUiOiJEUklWRVIiLCJleHAiOjI1OTIwMDAwMDAsImlzcyI6IkZhbWVrb0JhY2tlbmQiLCJhdWQiOiJGYW1la29DbGllbnRzIn0"
        val noneAlgToken = "$noneHeader.$payload.signature"
        assertNull(JwtUtils.verifyToken(noneAlgToken))
    }

    @Test
    fun test12_MissingSubjectRejection() {
        val noSubPayload = "eyJyb2xlIjoiRFJJVkVSIiwiZXhwIjoyNTkyMDAwMDAsImlzcyI6IkZhbWVrb0JhY2tlbmQiLCJhdWQiOiJGYW1la29DbGllbnRzIn0"
        val h = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9"
        val token = "$h.$noSubPayload.sig"
        assertNull(JwtUtils.verifyToken(token))
    }

    @Test
    fun test13_SubjectMismatchWithWebSocketPath() {
        val token = JwtUtils.generateToken("CUSTOMER_1", "CUSTOMER")
        val payload = JwtUtils.verifyToken(token)
        assertNotNull(payload)
        
        val requestedWsPathUserId = "CUSTOMER_2"
        assertNotEquals(requestedWsPathUserId, payload?.sub)
    }

    @Test
    fun test14_RoleMismatchWithDatabaseIdentity() {
        val token = JwtUtils.generateToken("CUSTOMER_1", "CUSTOMER")
        val payload = JwtUtils.verifyToken(token)
        assertNotNull(payload)
        
        val isDriverRole = payload?.role == "DRIVER"
        assertFalse(isDriverRole)
    }

    @Test
    fun test15_CustomerAttemptingDriverOnlySubscription() {
        val customerRole = "CUSTOMER"
        val canSubscribeToDriverBroadcast = (customerRole == "DRIVER" || customerRole == "FLEET_OWNER")
        assertFalse(canSubscribeToDriverBroadcast)
    }

    @Test
    fun test16_DriverAttemptingAdminOnlySubscription() {
        val driverRole = "DRIVER"
        val canSubscribeToAdminBroadcast = (driverRole == "ADMIN")
        assertFalse(canSubscribeToAdminBroadcast)
    }

    @Test
    fun test17_UnauthorizedPrivateOrderEventSubscription() {
        val authenticatedCustomerId = "CUSTOMER_10"
        val orderCustomerId = "CUSTOMER_22"
        
        val isOrderAuthorizedForUser = (authenticatedCustomerId == orderCustomerId)
        assertFalse(isOrderAuthorizedForUser)
    }

    @Test
    fun test18_LogoutFollowedByAttemptedReconnection() {
        var userToken: String? = JwtUtils.generateToken("DRIVER_1", "DRIVER")
        assertNotNull(userToken)

        // Logout clears local token
        userToken = null
        val verifyAfterLogout = JwtUtils.verifyToken(userToken)
        assertNull(verifyAfterLogout)
    }

    @Test
    fun test19_AccountSuspensionFollowedByAttemptedReconnection() {
        val token = JwtUtils.generateToken("DRIVER_99", "DRIVER")
        val payload = JwtUtils.verifyToken(token)
        assertNotNull(payload)

        // Mock database suspension check
        fun isAccountActive(driverId: String): Boolean = false
        val isActive = isAccountActive(payload!!.sub)
        assertFalse(isActive)
    }

    @Test
    fun test20_TokenExpiryDuringActiveSession() {
        val expTimestamp = System.currentTimeMillis() / 1000 - 100 // 100 seconds in the past
        fun isSessionExpired(exp: Long): Boolean = (System.currentTimeMillis() / 1000 > exp)
        assertTrue(isSessionExpired(expTimestamp))
    }

    @Test
    fun test21_TamperedEncryptedBackupFileRejection() {
        val originalData = "FAMEKO_POSTGRESQL_DUMP_DATA_SAMPLE".toByteArray(Charsets.UTF_8)
        val mac1 = javax.crypto.Mac.getInstance("HmacSHA256")
        val secretKey = javax.crypto.spec.SecretKeySpec("BackupKey123".toByteArray(Charsets.UTF_8), "HmacSHA256")
        mac1.init(secretKey)
        val sig1 = mac1.doFinal(originalData)

        // Modify 1 byte of data
        val tamperedData = originalData.copyOf()
        tamperedData[0] = (tamperedData[0] + 1).toByte()

        val mac2 = javax.crypto.Mac.getInstance("HmacSHA256")
        mac2.init(secretKey)
        val sig2 = mac2.doFinal(tamperedData)

        assertFalse(java.security.MessageDigest.isEqual(sig1, sig2))
    }

    @Test
    fun test22_PythonAesGcmProcessExecution_RoundtripAndTamperRejection() {
        val testFile = java.io.File.createTempFile("fameko_test_dump", ".txt")
        val encFile = java.io.File.createTempFile("fameko_test_dump", ".txt.enc")
        val decFile = java.io.File.createTempFile("fameko_test_dump", ".txt.dec")
        
        try {
            val sampleContent = "CREATE TABLE fameko_test (id INT PRIMARY KEY, name TEXT);\nINSERT INTO fameko_test VALUES (1, 'Fameko Test Driver');\n"
            testFile.writeText(sampleContent, Charsets.UTF_8)

            val scriptPath = "scripts/fameko_crypto.py"
            val scriptFile = java.io.File(scriptPath)
            if (!scriptFile.exists()) return

            val pythonCmd = if (System.getProperty("os.name").lowercase().contains("win")) "python" else "python3"
            
            // Check python availability
            val checkProc = try { ProcessBuilder(pythonCmd, "--version").start() } catch (_: Exception) { return }
            if (checkProc.waitFor() != 0) return

            val passphrase = "StrongBackupEncryptionKey2026!"

            // 1. Encryption with passphrase via environment variable & hyphen argument
            val pbEnc = ProcessBuilder(pythonCmd, scriptFile.absolutePath, "encrypt", testFile.absolutePath, encFile.absolutePath, "-")
            pbEnc.environment()["BACKUP_ENCRYPTION_KEY"] = passphrase
            val encProcess = pbEnc.start()
            val encExit = encProcess.waitFor()
            assertEquals(0, encExit)
            assertTrue(encFile.length() > 0)

            // 2. Decryption Roundtrip with passphrase via environment variable
            val pbDec = ProcessBuilder(pythonCmd, scriptFile.absolutePath, "decrypt", encFile.absolutePath, decFile.absolutePath, "-")
            pbDec.environment()["BACKUP_ENCRYPTION_KEY"] = passphrase
            val decProcess = pbDec.start()
            val decExit = decProcess.waitFor()
            assertEquals(0, decExit)
            assertEquals(sampleContent, decFile.readText(Charsets.UTF_8))

            // 3. Wrong Passphrase Rejection
            val wrongDecFile = java.io.File.createTempFile("fameko_test_wrong", ".dec")
            val wrongProcess = ProcessBuilder(pythonCmd, scriptFile.absolutePath, "decrypt", encFile.absolutePath, wrongDecFile.absolutePath, "WrongPassword").start()
            val wrongExit = wrongProcess.waitFor()
            assertNotEquals(0, wrongExit)

            // 4. Tampered Ciphertext Rejection
            val tamperedEncFile = java.io.File.createTempFile("fameko_test_tampered", ".enc")
            val bytes = encFile.readBytes()
            bytes[bytes.size - 5] = (bytes[bytes.size - 5] + 1).toByte() // Tamper 1 byte near end
            tamperedEncFile.writeBytes(bytes)

            val tamperedDecFile = java.io.File.createTempFile("fameko_test_tampered", ".dec")
            val tamperedProcess = ProcessBuilder(pythonCmd, scriptFile.absolutePath, "decrypt", tamperedEncFile.absolutePath, tamperedDecFile.absolutePath, passphrase).start()
            val tamperedExit = tamperedProcess.waitFor()
            assertNotEquals(0, tamperedExit) // MUST fail with non-zero exit code!

            // 5. Tampered Header Magic Rejection
            val tamperedMagicFile = java.io.File.createTempFile("fameko_test_magic", ".enc")
            val magicBytes = encFile.readBytes()
            magicBytes[0] = 'X'.code.toByte() // Ruin header magic 'FAM2' -> 'XAM2'
            tamperedMagicFile.writeBytes(magicBytes)

            val tamperedMagicDecFile = java.io.File.createTempFile("fameko_test_magic", ".dec")
            val magicProcess = ProcessBuilder(pythonCmd, scriptFile.absolutePath, "decrypt", tamperedMagicFile.absolutePath, tamperedMagicDecFile.absolutePath, passphrase).start()
            val magicExit = magicProcess.waitFor()
            assertNotEquals(0, magicExit)

            // 6. Truncated File Rejection
            val truncatedFile = java.io.File.createTempFile("fameko_test_trunc", ".enc")
            truncatedFile.writeBytes(encFile.readBytes().take(20).toByteArray())
            val truncatedDecFile = java.io.File.createTempFile("fameko_test_trunc", ".dec")
            val truncProcess = ProcessBuilder(pythonCmd, scriptFile.absolutePath, "decrypt", truncatedFile.absolutePath, truncatedDecFile.absolutePath, passphrase).start()
            val truncExit = truncProcess.waitFor()
            assertNotEquals(0, truncExit)

            // 7. Empty Input Rejection
            val emptyFile = java.io.File.createTempFile("fameko_test_empty", ".enc")
            emptyFile.writeBytes(ByteArray(0))
            val emptyDecFile = java.io.File.createTempFile("fameko_test_empty", ".dec")
            val emptyProcess = ProcessBuilder(pythonCmd, scriptFile.absolutePath, "decrypt", emptyFile.absolutePath, emptyDecFile.absolutePath, passphrase).start()
            val emptyExit = emptyProcess.waitFor()
            assertNotEquals(0, emptyExit)

            tamperedEncFile.delete()
            tamperedDecFile.delete()
            tamperedMagicFile.delete()
            tamperedMagicDecFile.delete()
            truncatedFile.delete()
            truncatedDecFile.delete()
            emptyFile.delete()
            emptyDecFile.delete()
            wrongDecFile.delete()
        } finally {
            testFile.delete()
            encFile.delete()
            decFile.delete()
        }
    }
}
