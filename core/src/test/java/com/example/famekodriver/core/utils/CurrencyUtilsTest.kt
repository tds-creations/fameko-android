package com.example.famekodriver.core.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class CurrencyUtilsTest {

    @Test
    fun testWholeCediFormatting_StandardValues() {
        assertEquals("GH₵25", CurrencyUtils.formatCedi(25.00))
        assertEquals("GH₵25", CurrencyUtils.formatCedi(25.49))
        assertEquals("GH₵26", CurrencyUtils.formatCedi(25.50))
        assertEquals("GH₵26", CurrencyUtils.formatCedi(25.75))
        assertEquals("GH₵36", CurrencyUtils.formatCedi(35.75))
        assertEquals("GH₵42", CurrencyUtils.formatCedi(42.49))
        assertEquals("GH₵100", CurrencyUtils.formatCedi(99.99))
        assertEquals("GH₵100", CurrencyUtils.formatCedi(100.00))
        assertEquals("GH₵101", CurrencyUtils.formatCedi(100.50))
    }

    @Test
    fun testWholeCediFormatting_WithSpace() {
        assertEquals("GH₵ 25", CurrencyUtils.formatCediWithSpace(25.00))
        assertEquals("GH₵ 25", CurrencyUtils.formatCediWithSpace(25.49))
        assertEquals("GH₵ 26", CurrencyUtils.formatCediWithSpace(25.50))
        assertEquals("GH₵ 26", CurrencyUtils.formatCediWithSpace(25.75))
        assertEquals("GH₵ 36", CurrencyUtils.formatCediWithSpace(35.75))
        assertEquals("GH₵ 42", CurrencyUtils.formatCediWithSpace(42.49))
        assertEquals("GH₵ 100", CurrencyUtils.formatCediWithSpace(99.99))
        assertEquals("GH₵ 100", CurrencyUtils.formatCediWithSpace(100.00))
        assertEquals("GH₵ 101", CurrencyUtils.formatCediWithSpace(100.50))
    }

    @Test
    fun testWholeCediFormatting_EdgeAndNullCases() {
        assertEquals("GH₵0", CurrencyUtils.formatCedi(null))
        assertEquals("GH₵0", CurrencyUtils.formatCedi(Double.NaN))
        assertEquals("GH₵0", CurrencyUtils.formatCedi(Double.POSITIVE_INFINITY))
        assertEquals("GH₵0", CurrencyUtils.formatCedi(0.0))
    }

    @Test
    fun testWholeCediFormatting_RoundingBoundaries() {
        // Below half a Cedi
        assertEquals("GH₵25", CurrencyUtils.formatCedi(25.49))
        // Exactly half a Cedi
        assertEquals("GH₵26", CurrencyUtils.formatCedi(25.50))
        // Above half a Cedi
        assertEquals("GH₵26", CurrencyUtils.formatCedi(25.51))
    }

    @Test
    fun testWholeCediFormatting_FlexibleTypes() {
        val strAmount: Any = "45.75"
        val intAmount: Any = 100
        val floatAmount: Any = 19.99f
        val bigDecimalAmount: Any = java.math.BigDecimal("88.40")

        assertEquals("GH₵46", CurrencyUtils.formatCedi(strAmount))
        assertEquals("GH₵100", CurrencyUtils.formatCedi(intAmount))
        assertEquals("GH₵20", CurrencyUtils.formatCedi(floatAmount))
        assertEquals("GH₵88", CurrencyUtils.formatCedi(bigDecimalAmount))
        assertEquals("GH₵0", CurrencyUtils.formatCedi("invalid"))
    }
}
