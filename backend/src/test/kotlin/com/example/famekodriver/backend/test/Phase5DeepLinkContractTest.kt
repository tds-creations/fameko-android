package com.example.famekodriver.backend.test

import com.example.famekodriver.core.domain.model.NotificationNavigationContract
import org.junit.Assert.*
import org.junit.Test

class Phase5DeepLinkContractTest {

    @Test
    fun testContractFromMapParsing() {
        val map = mapOf(
            "notification_id" to "101",
            "event_type" to "PENDING_OWNER_APPROVAL",
            "target_screen" to "REVIEW_RENTAL_REQUEST",
            "rental_id" to "42",
            "booking_code" to "FMK-84920",
            "vehicle_id" to "12",
            "recipient_user_id" to "5",
            "recipient_role" to "fleet",
            "schema_version" to "1"
        )

        val contract = NotificationNavigationContract.fromMap(map)

        assertEquals(101, contract.notificationId)
        assertEquals("PENDING_OWNER_APPROVAL", contract.eventType)
        assertEquals("REVIEW_RENTAL_REQUEST", contract.targetScreen)
        assertEquals(42, contract.rentalId)
        assertEquals("FMK-84920", contract.bookingCode)
        assertEquals(12, contract.vehicleId)
        assertEquals(5, contract.recipientUserId)
        assertEquals("fleet", contract.recipientRole)
        assertEquals(1, contract.schemaVersion)
        assertTrue(contract.isValid())
    }

    @Test
    fun testFleetOwnerScreenRouteResolution() {
        val c1 = NotificationNavigationContract(eventType = "PENDING_OWNER_APPROVAL", recipientRole = "fleet", targetScreen = "REVIEW_RENTAL_REQUEST", rentalId = 42)
        assertEquals("REVIEW_REQUEST", c1.resolveFleetOwnerScreenRoute())

        val c2 = NotificationNavigationContract(eventType = "ACTIVE", recipientRole = "fleet", targetScreen = "FLEET_ACTIVE_RENTAL", rentalId = 42)
        assertEquals("ACTIVE_RENTALS", c2.resolveFleetOwnerScreenRoute())

        val c3 = NotificationNavigationContract(eventType = "RETURN_PENDING", recipientRole = "fleet", targetScreen = "FLEET_RETURN_INSPECTION", rentalId = 42)
        assertEquals("RETURN_INSPECTION", c3.resolveFleetOwnerScreenRoute())

        val c4 = NotificationNavigationContract(eventType = "COMPLETED", recipientRole = "fleet", targetScreen = "FLEET_VEHICLE_DETAILS", rentalId = 42)
        assertEquals("DETAILS", c4.resolveFleetOwnerScreenRoute())

        val c5 = NotificationNavigationContract(eventType = "APPROVED_AWAITING_PAYMENT", recipientRole = "fleet", targetScreen = null, rentalId = 42)
        assertEquals("DETAILS", c5.resolveFleetOwnerScreenRoute())
    }

    @Test
    fun testCustomerScreenRouteResolution() {
        val c1 = NotificationNavigationContract(eventType = "ACTIVE", recipientRole = "customer", targetScreen = "CUSTOMER_ACTIVE_RENTAL", rentalId = 42)
        assertEquals("ACTIVE_RENTAL", c1.resolveCustomerScreenRoute())

        val c2 = NotificationNavigationContract(eventType = "BOOKED", recipientRole = "customer", targetScreen = "CUSTOMER_RENTAL_DETAILS", rentalId = 42)
        assertEquals("RENTAL_DETAILS", c2.resolveCustomerScreenRoute())

        val c3 = NotificationNavigationContract(eventType = "SYSTEM", recipientRole = "customer", targetScreen = "CUSTOMER_RENTAL_CATALOGUE")
        assertEquals("RENTALS", c3.resolveCustomerScreenRoute())
    }

    @Test
    fun testInvalidPayloadRejection() {
        val invalidSchemaContract = NotificationNavigationContract(targetScreen = "RENTALS", schemaVersion = 99)
        assertFalse("Future schema version must be rejected as invalid", invalidSchemaContract.isValid())

        val negativeRentalIdContract = NotificationNavigationContract(targetScreen = "RENTALS", rentalId = -5)
        assertFalse("Negative rental ID must be rejected as invalid", negativeRentalIdContract.isValid())

        val emptyTargetContract = NotificationNavigationContract(targetScreen = "", rentalId = null)
        assertFalse("Empty target screen and null rental ID must be rejected", emptyTargetContract.isValid())
    }

    @Test
    fun testAllowlistAndRoleValidation() {
        val invalidEventType = NotificationNavigationContract(targetScreen = "RENTALS", eventType = "MALICIOUS_EVENT", rentalId = 1)
        assertFalse("Unrecognized event type must be rejected", invalidEventType.isValid())

        val invalidTargetScreen = NotificationNavigationContract(targetScreen = "SECRET_ADMIN_CONSOLE", rentalId = 1)
        assertFalse("Unrecognized target screen must be rejected", invalidTargetScreen.isValid())

        val invalidRole = NotificationNavigationContract(targetScreen = "RENTALS", recipientRole = "hacker", rentalId = 1)
        assertFalse("Unrecognized recipient role must be rejected", invalidRole.isValid())
    }

    @Test
    fun testStrictEventRoleDestinationCombinationValidation() {
        // 1. Valid Fleet Owner combination: PENDING_OWNER_APPROVAL + fleet + REVIEW_RENTAL_REQUEST
        val validFleetCombo = NotificationNavigationContract(
            eventType = "PENDING_OWNER_APPROVAL",
            recipientRole = "fleet",
            targetScreen = "REVIEW_RENTAL_REQUEST",
            rentalId = 10
        )
        assertTrue(validFleetCombo.isValid())

        // 2. Invalid combination: Customer attempting to open Fleet Return Inspection screen
        val invalidCustomerCombo = NotificationNavigationContract(
            eventType = "RETURN_PENDING",
            recipientRole = "customer",
            targetScreen = "FLEET_RETURN_INSPECTION",
            rentalId = 10
        )
        assertFalse("Customer cannot be directed to Fleet Return Inspection screen", invalidCustomerCombo.isValid())

        // 3. Invalid combination: Fleet Owner opening Customer Rental Catalogue for PENDING_OWNER_APPROVAL
        val invalidFleetCombo = NotificationNavigationContract(
            eventType = "PENDING_OWNER_APPROVAL",
            recipientRole = "fleet",
            targetScreen = "CUSTOMER_RENTAL_CATALOGUE",
            rentalId = 10
        )
        assertFalse("Fleet Owner cannot be directed to Customer Rental Catalogue screen for pending approval", invalidFleetCombo.isValid())
    }

    @Test
    fun testContractToDataMapFormatting() {
        val contract = NotificationNavigationContract(
            notificationId = 202,
            eventType = "RENTAL_STATUS_UPDATED",
            targetScreen = "FLEET_ACTIVE_RENTAL",
            rentalId = 50,
            bookingCode = "FMK-99000",
            vehicleId = 15,
            recipientUserId = 8,
            recipientRole = "fleet"
        )

        val dataMap = contract.toDataMap()

        assertEquals("202", dataMap["notification_id"])
        assertEquals("RENTAL_STATUS_UPDATED", dataMap["event_type"])
        assertEquals("FLEET_ACTIVE_RENTAL", dataMap["target_screen"])
        assertEquals("50", dataMap["rental_id"])
        assertEquals("FMK-99000", dataMap["booking_code"])
        assertEquals("15", dataMap["vehicle_id"])
        assertEquals("8", dataMap["recipient_user_id"])
        assertEquals("fleet", dataMap["recipient_role"])
        assertEquals("1", dataMap["schema_version"])
    }
}
