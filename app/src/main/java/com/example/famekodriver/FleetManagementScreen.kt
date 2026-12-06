package com.example.famekodriver

import androidx.compose.runtime.*
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun FleetManagementScreen(
    viewModel: FleetManagementViewModel = viewModel(),
    onNavigateToMenu: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onNavigateToAddVehicle: () -> Unit = {},
    onEditVehicle: (Map<String, Any>) -> Unit = {}
) {
    var activeTab by remember { mutableStateOf("DASHBOARD") }
    var selectedVehicle by remember { mutableStateOf<Map<String, Any>?>(null) }
    var selectedRequest by remember { mutableStateOf<Map<String, Any>?>(null) }
    var selectedBooking by remember { mutableStateOf<Map<String, Any>?>(null) }
    var selectedActiveRental by remember { mutableStateOf<Map<String, Any>?>(null) }
    var selectedExpectedReturn by remember { mutableStateOf<Map<String, Any>?>(null) }

    when (activeTab) {
        "INVENTORY" -> {
            RentalInventoryScreen(
                onBack = { activeTab = "DASHBOARD" },
                onNavigateToAddVehicle = { activeTab = "ADD" },
                onNavigateToDashboard = { activeTab = "DASHBOARD" },
                onNavigateToRequests = { activeTab = "REQUESTS" },
                onNavigateToActiveRentals = { activeTab = "ACTIVE_RENTALS" },
                onNavigateToEarnings = { activeTab = "EARNINGS" },
                onVehicleDetails = { v ->
                    selectedVehicle = v
                    activeTab = "DETAILS"
                },
                onEditVehicle = { v ->
                    selectedVehicle = v
                    activeTab = "EDIT"
                }
            )
        }
        "DETAILS" -> {
            FleetVehicleDetailsScreen(
                vehicle = selectedVehicle ?: emptyMap(),
                onBack = { activeTab = "INVENTORY" },
                onEditVehicle = { v ->
                    selectedVehicle = v
                    activeTab = "EDIT"
                }
            )
        }
        "EDIT" -> {
            EditVehicleAvailabilityScreen(
                vehicle = selectedVehicle ?: emptyMap(),
                onBack = { activeTab = "DETAILS" },
                onSaveChanges = { activeTab = "INVENTORY" }
            )
        }
        "ADD" -> {
            AddRentalVehicleScreen(
                vehicle = null,
                onBack = { activeTab = "DASHBOARD" },
                onComplete = { activeTab = "INVENTORY" }
            )
        }
        "REQUESTS" -> {
            RentalRequestsScreen(
                onBack = { activeTab = "DASHBOARD" },
                onReviewRequest = { req ->
                    selectedRequest = req
                    activeTab = "REVIEW_REQUEST"
                },
                onNavigateToDashboard = { activeTab = "DASHBOARD" },
                onNavigateToInventory = { activeTab = "INVENTORY" },
                onNavigateToActiveRentals = { activeTab = "ACTIVE_RENTALS" },
                onNavigateToEarnings = { activeTab = "EARNINGS" }
            )
        }
        "REVIEW_REQUEST" -> {
            ReviewRentalRequestScreen(
                request = selectedRequest ?: emptyMap(),
                onBack = { activeTab = "REQUESTS" },
                onApprove = { activeTab = "CONFIRM_APPROVAL" },
                onReject = { activeTab = "REQUESTS" }
            )
        }
        "CONFIRM_APPROVAL" -> {
            ConfirmApprovalScreen(
                request = selectedRequest ?: emptyMap(),
                onBack = { activeTab = "REVIEW_REQUEST" },
                onConfirmApproval = { activeTab = "CONFIRMED_BOOKINGS" }
            )
        }
        "CONFIRMED_BOOKINGS" -> {
            ConfirmedBookingsScreen(
                onBack = { activeTab = "DASHBOARD" },
                onPrepareHandover = { booking ->
                    selectedBooking = booking
                    activeTab = "HANDOVER_PREP"
                },
                onNavigateToDashboard = { activeTab = "DASHBOARD" },
                onNavigateToInventory = { activeTab = "INVENTORY" },
                onNavigateToActiveRentals = { activeTab = "ACTIVE_RENTALS" },
                onNavigateToEarnings = { activeTab = "EARNINGS" }
            )
        }
        "HANDOVER_PREP" -> {
            FleetHandoverPrepScreen(
                booking = selectedBooking ?: emptyMap(),
                onBack = { activeTab = "CONFIRMED_BOOKINGS" },
                onProceedToCashPayment = { activeTab = "CASH_PAYMENT" }
            )
        }
        "CASH_PAYMENT" -> {
            FleetCashPaymentScreen(
                booking = selectedBooking ?: emptyMap(),
                onBack = { activeTab = "HANDOVER_PREP" },
                onConfirmCashReceived = { activeTab = "HANDOVER_VERIFICATION" }
            )
        }
        "HANDOVER_VERIFICATION" -> {
            FleetHandoverVerificationScreen(
                booking = selectedBooking ?: emptyMap(),
                onBack = { activeTab = "CASH_PAYMENT" },
                onVerifySuccess = { activeTab = "HANDOVER_SUCCESS" }
            )
        }
        "HANDOVER_SUCCESS" -> {
            FleetHandoverSuccessScreen(
                booking = selectedBooking ?: emptyMap(),
                onViewActiveRental = { activeTab = "ACTIVE_RENTAL_DETAILS" },
                onBackToDashboard = { activeTab = "DASHBOARD" }
            )
        }
        "ACTIVE_RENTALS" -> {
            FleetActiveRentalsScreen(
                onBack = { activeTab = "DASHBOARD" },
                onActiveRentalDetails = { item ->
                    selectedActiveRental = item
                    activeTab = "ACTIVE_RENTAL_DETAILS"
                },
                onNavigateToDashboard = { activeTab = "DASHBOARD" },
                onNavigateToInventory = { activeTab = "INVENTORY" },
                onNavigateToRequests = { activeTab = "REQUESTS" },
                onNavigateToEarnings = { activeTab = "EARNINGS" }
            )
        }
        "ACTIVE_RENTAL_DETAILS" -> {
            FleetActiveRentalDetailsScreen(
                rental = selectedActiveRental ?: emptyMap(),
                onBack = { activeTab = "ACTIVE_RENTALS" },
                onStartReturnInspection = { activeTab = "RETURN_INSPECTION" }
            )
        }
        "EXPECTED_RETURNS" -> {
            FleetExpectedReturnsScreen(
                onBack = { activeTab = "DASHBOARD" },
                onInspectReturn = { item ->
                    selectedExpectedReturn = item
                    activeTab = "RETURN_INSPECTION"
                },
                onNavigateToDashboard = { activeTab = "DASHBOARD" },
                onNavigateToInventory = { activeTab = "INVENTORY" },
                onNavigateToRequests = { activeTab = "REQUESTS" },
                onNavigateToActiveRentals = { activeTab = "ACTIVE_RENTALS" },
                onNavigateToEarnings = { activeTab = "EARNINGS" }
            )
        }
        "RETURN_INSPECTION" -> {
            FleetReturnInspectionScreen(
                rental = selectedExpectedReturn ?: emptyMap(),
                onBack = { activeTab = "EXPECTED_RETURNS" },
                onReviewAndConfirmReturn = { activeTab = "CONFIRM_RETURN" }
            )
        }
        "CONFIRM_RETURN" -> {
            FleetConfirmReturnScreen(
                rental = selectedExpectedReturn ?: emptyMap(),
                onBack = { activeTab = "RETURN_INSPECTION" },
                onConfirmCompleteReturn = { activeTab = "RETURN_SUCCESS" }
            )
        }
        "RETURN_SUCCESS" -> {
            FleetReturnSuccessScreen(
                rental = selectedExpectedReturn ?: emptyMap(),
                onPlaceInMaintenance = { activeTab = "INVENTORY" },
                onBackToDashboard = { activeTab = "DASHBOARD" }
            )
        }
        "RENTAL_HISTORY" -> {
            FleetRentalHistoryScreen(
                onBack = { activeTab = "DASHBOARD" },
                onViewReceipt = { activeTab = "DASHBOARD" },
                onViewDetails = { activeTab = "DASHBOARD" },
                onNavigateToDashboard = { activeTab = "DASHBOARD" },
                onNavigateToInventory = { activeTab = "INVENTORY" },
                onNavigateToActiveRentals = { activeTab = "ACTIVE_RENTALS" },
                onNavigateToEarnings = { activeTab = "EARNINGS" }
            )
        }
        "EARNINGS" -> {
            FleetEarningsScreen(
                onBack = { activeTab = "DASHBOARD" },
                onNavigateToDashboard = { activeTab = "DASHBOARD" },
                onNavigateToInventory = { activeTab = "INVENTORY" },
                onNavigateToRequests = { activeTab = "REQUESTS" },
                onNavigateToActiveRentals = { activeTab = "ACTIVE_RENTALS" }
            )
        }
        "NOTIFICATIONS" -> {
            FleetNotificationsScreen(
                onBack = { activeTab = "DASHBOARD" }
            )
        }
        "UI_STATES" -> {
            FleetUIStatesScreen(
                onBack = { activeTab = "DASHBOARD" },
                onAddVehicle = { activeTab = "ADD" }
            )
        }
        else -> {
            RentalDashboardScreen(
                onNavigateToAddVehicle = { activeTab = "ADD" },
                onNavigateToInventory = { activeTab = "INVENTORY" },
                onNavigateToRequests = { activeTab = "REQUESTS" },
                onNavigateToActiveRentals = { activeTab = "ACTIVE_RENTALS" },
                onNavigateToEarnings = { activeTab = "EARNINGS" },
                onVehicleDetails = { v ->
                    selectedVehicle = v
                    activeTab = "DETAILS"
                },
                onReviewRequest = { req ->
                    selectedRequest = req
                    activeTab = "REVIEW_REQUEST"
                }
            )
        }
    }
}
