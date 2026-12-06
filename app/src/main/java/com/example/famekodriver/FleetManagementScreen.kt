package com.example.famekodriver

import androidx.activity.compose.BackHandler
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
    val tabStack = remember { mutableStateListOf<String>("DASHBOARD") }
    val currentTab = tabStack.lastOrNull() ?: "DASHBOARD"

    var selectedVehicle by remember { mutableStateOf<Map<String, Any>?>(null) }
    var selectedRequest by remember { mutableStateOf<Map<String, Any>?>(null) }
    var selectedBooking by remember { mutableStateOf<Map<String, Any>?>(null) }
    var selectedActiveRental by remember { mutableStateOf<Map<String, Any>?>(null) }
    var selectedExpectedReturn by remember { mutableStateOf<Map<String, Any>?>(null) }

    fun navigateTo(tab: String) {
        if (currentTab != tab) {
            if (tab == "DASHBOARD") {
                tabStack.clear()
                tabStack.add("DASHBOARD")
            } else {
                tabStack.add(tab)
            }
        }
    }

    fun popBackStack() {
        if (tabStack.size > 1) {
            tabStack.removeAt(tabStack.size - 1)
        }
    }

    BackHandler(enabled = tabStack.size > 1) {
        popBackStack()
    }

    when (currentTab) {
        "INVENTORY" -> {
            RentalInventoryScreen(
                onBack = { popBackStack() },
                onNavigateToAddVehicle = { navigateTo("ADD") },
                onNavigateToDashboard = { navigateTo("DASHBOARD") },
                onNavigateToRequests = { navigateTo("REQUESTS") },
                onNavigateToActiveRentals = { navigateTo("ACTIVE_RENTALS") },
                onNavigateToEarnings = { navigateTo("EARNINGS") },
                onVehicleDetails = { v ->
                    selectedVehicle = v
                    navigateTo("DETAILS")
                },
                onEditVehicle = { v ->
                    selectedVehicle = v
                    navigateTo("EDIT")
                }
            )
        }
        "DETAILS" -> {
            FleetVehicleDetailsScreen(
                vehicle = selectedVehicle ?: emptyMap(),
                onBack = { popBackStack() },
                onEditVehicle = { v ->
                    selectedVehicle = v
                    navigateTo("EDIT")
                }
            )
        }
        "EDIT" -> {
            EditVehicleAvailabilityScreen(
                vehicle = selectedVehicle ?: emptyMap(),
                onBack = { popBackStack() },
                onSaveChanges = { popBackStack() }
            )
        }
        "ADD" -> {
            AddRentalVehicleScreen(
                vehicle = null,
                onBack = { popBackStack() },
                onComplete = { popBackStack() }
            )
        }
        "REQUESTS" -> {
            RentalRequestsScreen(
                onBack = { popBackStack() },
                onReviewRequest = { req ->
                    selectedRequest = req
                    navigateTo("REVIEW_REQUEST")
                },
                onNavigateToDashboard = { navigateTo("DASHBOARD") },
                onNavigateToInventory = { navigateTo("INVENTORY") },
                onNavigateToActiveRentals = { navigateTo("ACTIVE_RENTALS") },
                onNavigateToEarnings = { navigateTo("EARNINGS") }
            )
        }
        "REVIEW_REQUEST" -> {
            ReviewRentalRequestScreen(
                request = selectedRequest ?: emptyMap(),
                onBack = { popBackStack() },
                onApprove = { navigateTo("CONFIRM_APPROVAL") },
                onReject = { popBackStack() }
            )
        }
        "CONFIRM_APPROVAL" -> {
            ConfirmApprovalScreen(
                request = selectedRequest ?: emptyMap(),
                onBack = { popBackStack() },
                onConfirmApproval = { navigateTo("CONFIRMED_BOOKINGS") }
            )
        }
        "CONFIRMED_BOOKINGS" -> {
            ConfirmedBookingsScreen(
                onBack = { popBackStack() },
                onPrepareHandover = { booking ->
                    selectedBooking = booking
                    navigateTo("HANDOVER_PREP")
                },
                onNavigateToDashboard = { navigateTo("DASHBOARD") },
                onNavigateToInventory = { navigateTo("INVENTORY") },
                onNavigateToActiveRentals = { navigateTo("ACTIVE_RENTALS") },
                onNavigateToEarnings = { navigateTo("EARNINGS") }
            )
        }
        "HANDOVER_PREP" -> {
            FleetHandoverPrepScreen(
                booking = selectedBooking ?: emptyMap(),
                onBack = { popBackStack() },
                onProceedToCashPayment = { navigateTo("CASH_PAYMENT") }
            )
        }
        "CASH_PAYMENT" -> {
            FleetCashPaymentScreen(
                booking = selectedBooking ?: emptyMap(),
                onBack = { popBackStack() },
                onConfirmCashReceived = { navigateTo("HANDOVER_VERIFICATION") }
            )
        }
        "HANDOVER_VERIFICATION" -> {
            FleetHandoverVerificationScreen(
                booking = selectedBooking ?: emptyMap(),
                onBack = { popBackStack() },
                onVerifySuccess = { navigateTo("HANDOVER_SUCCESS") }
            )
        }
        "HANDOVER_SUCCESS" -> {
            FleetHandoverSuccessScreen(
                booking = selectedBooking ?: emptyMap(),
                onViewActiveRental = { navigateTo("ACTIVE_RENTAL_DETAILS") },
                onBackToDashboard = { navigateTo("DASHBOARD") }
            )
        }
        "ACTIVE_RENTALS" -> {
            FleetActiveRentalsScreen(
                onBack = { popBackStack() },
                onActiveRentalDetails = { item ->
                    selectedActiveRental = item
                    navigateTo("ACTIVE_RENTAL_DETAILS")
                },
                onNavigateToDashboard = { navigateTo("DASHBOARD") },
                onNavigateToInventory = { navigateTo("INVENTORY") },
                onNavigateToRequests = { navigateTo("REQUESTS") },
                onNavigateToEarnings = { navigateTo("EARNINGS") }
            )
        }
        "ACTIVE_RENTAL_DETAILS" -> {
            FleetActiveRentalDetailsScreen(
                rental = selectedActiveRental ?: emptyMap(),
                onBack = { popBackStack() },
                onStartReturnInspection = { navigateTo("RETURN_INSPECTION") }
            )
        }
        "EXPECTED_RETURNS" -> {
            FleetExpectedReturnsScreen(
                onBack = { popBackStack() },
                onInspectReturn = { item ->
                    selectedExpectedReturn = item
                    navigateTo("RETURN_INSPECTION")
                },
                onNavigateToDashboard = { navigateTo("DASHBOARD") },
                onNavigateToInventory = { navigateTo("INVENTORY") },
                onNavigateToRequests = { navigateTo("REQUESTS") },
                onNavigateToActiveRentals = { navigateTo("ACTIVE_RENTALS") },
                onNavigateToEarnings = { navigateTo("EARNINGS") }
            )
        }
        "RETURN_INSPECTION" -> {
            FleetReturnInspectionScreen(
                rental = selectedExpectedReturn ?: emptyMap(),
                onBack = { popBackStack() },
                onReviewAndConfirmReturn = { navigateTo("CONFIRM_RETURN") }
            )
        }
        "CONFIRM_RETURN" -> {
            FleetConfirmReturnScreen(
                rental = selectedExpectedReturn ?: emptyMap(),
                onBack = { popBackStack() },
                onConfirmCompleteReturn = { navigateTo("RETURN_SUCCESS") }
            )
        }
        "RETURN_SUCCESS" -> {
            FleetReturnSuccessScreen(
                rental = selectedExpectedReturn ?: emptyMap(),
                onPlaceInMaintenance = { navigateTo("INVENTORY") },
                onBackToDashboard = { navigateTo("DASHBOARD") }
            )
        }
        "RENTAL_HISTORY" -> {
            FleetRentalHistoryScreen(
                onBack = { popBackStack() },
                onViewReceipt = { navigateTo("DASHBOARD") },
                onViewDetails = { navigateTo("DASHBOARD") },
                onNavigateToDashboard = { navigateTo("DASHBOARD") },
                onNavigateToInventory = { navigateTo("INVENTORY") },
                onNavigateToActiveRentals = { navigateTo("ACTIVE_RENTALS") },
                onNavigateToEarnings = { navigateTo("EARNINGS") }
            )
        }
        "EARNINGS" -> {
            FleetEarningsScreen(
                onBack = { popBackStack() },
                onNavigateToDashboard = { navigateTo("DASHBOARD") },
                onNavigateToInventory = { navigateTo("INVENTORY") },
                onNavigateToRequests = { navigateTo("REQUESTS") },
                onNavigateToActiveRentals = { navigateTo("ACTIVE_RENTALS") }
            )
        }
        "NOTIFICATIONS" -> {
            FleetNotificationsScreen(
                onBack = { popBackStack() }
            )
        }
        "UI_STATES" -> {
            FleetUIStatesScreen(
                onBack = { popBackStack() },
                onAddVehicle = { navigateTo("ADD") }
            )
        }
        else -> {
            RentalDashboardScreen(
                onNavigateToAddVehicle = { navigateTo("ADD") },
                onNavigateToInventory = { navigateTo("INVENTORY") },
                onNavigateToRequests = { navigateTo("REQUESTS") },
                onNavigateToActiveRentals = { navigateTo("ACTIVE_RENTALS") },
                onNavigateToEarnings = { navigateTo("EARNINGS") },
                onVehicleDetails = { v ->
                    selectedVehicle = v
                    navigateTo("DETAILS")
                },
                onReviewRequest = { req ->
                    selectedRequest = req
                    navigateTo("REVIEW_REQUEST")
                }
            )
        }
    }
}
