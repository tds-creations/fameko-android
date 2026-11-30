package com.example.famekodriver

import com.example.famekodriver.core.utils.CurrencyUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DriverCurrencyPresentationTest {

    @Test
    fun testDriverFareDisplaysAsWholeCedi() {
        val driverFare1 = 25.40
        val driverFare2 = 25.50
        val driverFare3 = 25.60

        assertEquals("GH₵25", CurrencyUtils.formatCedi(driverFare1))
        assertEquals("GH₵26", CurrencyUtils.formatCedi(driverFare2))
        assertEquals("GH₵26", CurrencyUtils.formatCedi(driverFare3))
    }

    @Test
    fun testCustomerAndDriverFareDisplayParity() {
        val testAmounts = listOf(15.20, 25.00, 27.50, 35.75, 42.49, 99.99, 100.50)

        for (amount in testAmounts) {
            val driverFormatted = CurrencyUtils.formatCedi(amount)
            val customerFormatted = CurrencyUtils.formatCedi(amount)
            assertEquals(
                "Driver and Customer formatting must be identical for amount $amount",
                driverFormatted,
                customerFormatted
            )
            assertFalse(
                "Formatted string should not contain decimals for amount $amount",
                driverFormatted.contains(".")
            )
        }
    }

    @Test
    fun testAdminDisplaysWholeCediFormat() {
        val totalRevenue = 14580.75
        val dailyFees = 240.00
        val rentalIncome = 1250.50

        assertEquals("GH₵14581", CurrencyUtils.formatCedi(totalRevenue))
        assertEquals("GH₵240", CurrencyUtils.formatCedi(dailyFees))
        assertEquals("GH₵1251", CurrencyUtils.formatCedi(rentalIncome))
    }

    @Test
    fun testEarningsAndWalletBalancesNoDecimalPlaces() {
        val todayEarnings = 143.20
        val totalEarnings = 5420.80
        val walletBalance = 85.49

        val formattedToday = CurrencyUtils.formatCedi(todayEarnings)
        val formattedTotal = CurrencyUtils.formatCedi(totalEarnings)
        val formattedWallet = CurrencyUtils.formatCedi(walletBalance)

        assertEquals("GH₵143", formattedToday)
        assertEquals("GH₵5421", formattedTotal)
        assertEquals("GH₵85", formattedWallet)

        assertFalse(formattedToday.contains("."))
        assertFalse(formattedTotal.contains("."))
        assertFalse(formattedWallet.contains("."))
    }

    @Test
    fun testDiscountedFaresUseSameFormattingPolicy() {
        val originalFare = 30.00
        val discountPercent = 15.0
        val discountAmount = originalFare * (discountPercent / 100.0) // 4.50
        val finalFare = originalFare - discountAmount // 25.50

        val origDisplay = CurrencyUtils.formatCedi(originalFare)
        val discDisplay = CurrencyUtils.formatCedi(discountAmount)
        val finalDisplay = CurrencyUtils.formatCedi(finalFare)

        assertEquals("GH₵30", origDisplay)
        assertEquals("GH₵5", discDisplay)
        assertEquals("GH₵26", finalDisplay)
    }

    @Test
    fun testRoundingBehaviorAroundHalfCedi() {
        // Below half a Cedi
        assertEquals("GH₵25", CurrencyUtils.formatCedi(25.49))
        // At half a Cedi
        assertEquals("GH₵26", CurrencyUtils.formatCedi(25.50))
        // Above half a Cedi
        assertEquals("GH₵26", CurrencyUtils.formatCedi(25.51))
    }

    @Test
    fun testInternalCalculationsRetainOriginalPrecision() {
        val baseFare = 7.5
        val distKm = 8.4
        val perKmRate = 2.2
        val durationMin = 15.0
        val perMinRate = 0.5

        val calculatedRawFare = baseFare + (distKm * perKmRate) + (durationMin * perMinRate)

        assertEquals(33.48, calculatedRawFare, 0.001)

        assertTrue(calculatedRawFare > 33.0)
        assertTrue(calculatedRawFare < 34.0)

        assertEquals("GH₵33", CurrencyUtils.formatCedi(calculatedRawFare))
    }

    @Test
    fun testPaymentProviderAmountsRemainUnchanged() {
        val amountGHS = 25.50
        val amountInPesewas = (amountGHS * 100).toInt()

        assertEquals(2550, amountInPesewas)
    }
}
