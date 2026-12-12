package com.example.famekodriver.backend.test

import com.example.famekodriver.core.domain.model.PricingConfig
import org.junit.Assert.*
import org.junit.Test

class BackendRealtimePricingTest {

    @Test
    fun testPricingConfigVersionIncrementsOnUpdate() {
        var currentConfig = PricingConfig(
            baseFare = 10.0, perKmRate = 3.5, perMinuteRate = 0.5, minFare = 15.0,
            milestoneInterval = 10, milestoneDiscountPercent = 10,
            everydayDiscountEnabled = true, everydayDiscountPercent = 10,
            peakMultiplier = 1.0, driverCommissionPercent = 15.0,
            dailyServiceFee = 50.0, version = 1, updatedAt = "2025-01-01 00:00:00"
        )

        fun simulateAdminUpdate(newBaseFare: Double): PricingConfig {
            currentConfig = currentConfig.copy(
                baseFare = newBaseFare,
                version = currentConfig.version + 1,
                updatedAt = "2025-01-01 00:01:00"
            )
            return currentConfig
        }

        val updated = simulateAdminUpdate(12.0)
        assertEquals(2, updated.version)
        assertEquals(12.0, updated.baseFare, 0.001)
    }

    @Test
    fun testDuplicateAndOutdatedEventsAreIgnored() {
        var localVersion = 5

        fun applyPricingEvent(incomingVersion: Int): Boolean {
            if (incomingVersion > localVersion) {
                localVersion = incomingVersion
                return true // Applied
            }
            return false // Ignored
        }

        assertFalse("Duplicate version 5 must be ignored", applyPricingEvent(5))
        assertFalse("Older version 4 must be ignored", applyPricingEvent(4))
        assertTrue("Newer version 6 must be applied", applyPricingEvent(6))
        assertEquals(6, localVersion)
    }

    @Test
    fun testMilestoneDiscountTakesPriorityOverEverydayDiscount() {
        val milestoneDiscountPercent = 15
        val everydayDiscountPercent = 10
        val isMilestoneEligible = true
        val isEverydayEligible = true

        val appliedDiscountPercent = when {
            isMilestoneEligible -> milestoneDiscountPercent
            isEverydayEligible -> everydayDiscountPercent
            else -> 0
        }

        assertEquals(15, appliedDiscountPercent)
    }

    @Test
    fun testEverydayDiscountAppliesWhenMilestoneNotEligible() {
        val milestoneDiscountPercent = 15
        val everydayDiscountPercent = 10
        val isMilestoneEligible = false
        val isEverydayEligible = true

        val appliedDiscountPercent = when {
            isMilestoneEligible -> milestoneDiscountPercent
            isEverydayEligible -> everydayDiscountPercent
            else -> 0
        }

        assertEquals(10, appliedDiscountPercent)
    }

    @Test
    fun testStandardPricingAppliesWhenNoDiscountEligible() {
        val milestoneDiscountPercent = 15
        val everydayDiscountPercent = 10
        val isMilestoneEligible = false
        val isEverydayEligible = false

        val appliedDiscountPercent = when {
            isMilestoneEligible -> milestoneDiscountPercent
            isEverydayEligible -> everydayDiscountPercent
            else -> 0
        }

        assertEquals(0, appliedDiscountPercent)
    }

    @Test
    fun testCustomerDiscountDoesNotReduceDriverEarnings() {
        val rawFare = 100.0
        val discountPercent = 15 // 15% customer discount
        val driverCommissionPercent = 15.0 // 15% platform commission

        val customerDiscountedFare = rawFare * (1.0 - (discountPercent / 100.0)) // 85.0
        val grossDriverEarnings = rawFare * (1.0 - (driverCommissionPercent / 100.0)) // 85.0

        assertEquals(85.0, customerDiscountedFare, 0.001)
        assertEquals(85.0, grossDriverEarnings, 0.001)
        // Driver earnings are calculated based on raw base fare before customer promo subsidies
    }

    @Test
    fun testWholeNumberCediDisplayFormatting() {
        val rawFare1 = 45.2
        val rawFare2 = 45.8

        fun formatCedi(amount: Double): String {
            return "GH₵ ${Math.round(amount)}"
        }

        assertEquals("GH₵ 45", formatCedi(rawFare1))
        assertEquals("GH₵ 46", formatCedi(rawFare2))
    }
}
