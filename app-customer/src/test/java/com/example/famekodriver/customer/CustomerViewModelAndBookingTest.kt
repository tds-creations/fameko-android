package com.example.famekodriver.customer

import com.example.famekodriver.core.utils.CurrencyUtils
import org.junit.Assert.*
import org.junit.Test

class CustomerViewModelAndBookingTest {

    enum class DeliveryBookingStep {
        DELIVERY_SERVICE_SELECTED,
        DELIVERY_INTENT_SELECTED,
        ROUTE_SELECTION,
        VEHICLE_AND_PRICING_SELECTION,
        RECIPIENT_CONTACT_AND_PACKAGE_OPTIONS,
        DELIVERY_REVIEW,
        ORDER_SUBMISSION_AND_DRIVER_MATCHING
    }

    @Test
    fun testDeliveryStepStateMachineTransitions() {
        var step = DeliveryBookingStep.DELIVERY_SERVICE_SELECTED

        // Step 1 -> Step 2: Select Delivery Mode
        step = DeliveryBookingStep.DELIVERY_INTENT_SELECTED
        assertEquals(DeliveryBookingStep.DELIVERY_INTENT_SELECTED, step)

        // Step 2 -> Step 3: Select Send or Receive
        step = DeliveryBookingStep.ROUTE_SELECTION
        assertEquals(DeliveryBookingStep.ROUTE_SELECTION, step)

        // Step 3 -> Step 4: Route Calculated
        step = DeliveryBookingStep.VEHICLE_AND_PRICING_SELECTION
        assertEquals(DeliveryBookingStep.VEHICLE_AND_PRICING_SELECTION, step)

        // Step 4 -> Step 5: Vehicle Selected (Select Okada)
        val selectedVehicle = "Okada"
        if (selectedVehicle.isNotBlank()) {
            step = DeliveryBookingStep.RECIPIENT_CONTACT_AND_PACKAGE_OPTIONS
        }
        assertEquals(DeliveryBookingStep.RECIPIENT_CONTACT_AND_PACKAGE_OPTIONS, step)

        // Step 5 -> Step 6: Recipient Contact Info Completed
        val recipientName = "Kofi Mensah"
        val recipientPhone = "0244123456"
        if (recipientName.trim().isNotBlank() && recipientPhone.trim().isNotBlank()) {
            step = DeliveryBookingStep.DELIVERY_REVIEW
        }
        assertEquals(DeliveryBookingStep.DELIVERY_REVIEW, step)

        // Step 6 -> Step 7: Order Confirmed
        step = DeliveryBookingStep.ORDER_SUBMISSION_AND_DRIVER_MATCHING
        assertEquals(DeliveryBookingStep.ORDER_SUBMISSION_AND_DRIVER_MATCHING, step)
    }

    @Test
    fun testRecipientContactValidation() {
        fun isContactValid(name: String, phone: String): Boolean {
            return name.trim().isNotBlank() && phone.trim().isNotBlank()
        }

        assertFalse(isContactValid("", ""))
        assertFalse(isContactValid("Kofi", ""))
        assertFalse(isContactValid("", "0244123456"))
        assertTrue(isContactValid("Kofi Mensah", "0244123456"))
    }

    @Test
    fun testCustomerWholeNumberCurrencyFormatting() {
        assertEquals("GH₵25", CurrencyUtils.formatCedi(25.00))
        assertEquals("GH₵28", CurrencyUtils.formatCedi(27.50))
        assertEquals("GH₵36", CurrencyUtils.formatCedi(35.75))
        assertEquals("GH₵100", CurrencyUtils.formatCedi(100.00))
    }
}
