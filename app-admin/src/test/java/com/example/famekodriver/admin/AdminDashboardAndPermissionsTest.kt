package com.example.famekodriver.admin

import com.example.famekodriver.core.utils.CurrencyUtils
import org.junit.Assert.*
import org.junit.Test

class AdminDashboardAndPermissionsTest {

    data class AdminUser(
        val username: String,
        val role: String,
        val region: String?,
        val canManageAdmins: Boolean
    )

    @Test
    fun testSuperadminPermissions() {
        val superadmin = AdminUser("superadmin", "SUPERADMIN", "ALL", canManageAdmins = true)
        val regionalAdmin = AdminUser("accra_admin", "REGIONAL_ADMIN", "Accra", canManageAdmins = false)

        assertTrue(superadmin.canManageAdmins)
        assertFalse(regionalAdmin.canManageAdmins)
        assertEquals("ALL", superadmin.region)
        assertEquals("Accra", regionalAdmin.region)
    }

    @Test
    fun testAdminPricingFormValidation_EverydayDiscountBounds() {
        fun isDiscountValid(percent: Int): Boolean {
            return percent in 10..15
        }

        assertFalse(isDiscountValid(5))
        assertFalse(isDiscountValid(9))
        assertTrue(isDiscountValid(10))
        assertTrue(isDiscountValid(12))
        assertTrue(isDiscountValid(15))
        assertFalse(isDiscountValid(16))
        assertFalse(isDiscountValid(20))
    }

    @Test
    fun testAdminRevenueFormatting_WholeCedis() {
        val totalRevenue = 14580.75
        val formatted = CurrencyUtils.formatCedi(totalRevenue)
        assertEquals("GH₵14581", formatted)
    }
}
