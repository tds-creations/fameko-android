package com.example.famekodriver

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.width
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.famekodriver.core.data.SessionManager
import kotlinx.coroutines.launch

@Composable
fun FleetManagementScreen(
    viewModel: FleetManagementViewModel = viewModel(),
    onNavigateToMenu: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onNavigateToAddVehicle: () -> Unit = {},
    onEditVehicle: (Map<String, Any>) -> Unit = {}
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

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

    fun openDrawer() {
        scope.launch { drawerState.open() }
    }

    fun closeDrawer() {
        scope.launch { drawerState.close() }
    }

    // Intercept System Back: Close drawer if open, else pop screen stack!
    BackHandler(enabled = drawerState.isOpen) {
        closeDrawer()
    }

    BackHandler(enabled = !drawerState.isOpen && tabStack.size > 1) {
        popBackStack()
    }

    val repository = remember { com.example.famekodriver.core.data.repository.RentalRepository() }
    val driverRepository = remember { com.example.famekodriver.core.data.repository.DriverRepository.getInstance() }
    val ownerIdStr = sessionManager.getDriverId() ?: "1"
    val ownerIdInt = ownerIdStr.toIntOrNull() ?: 1
    val userRole = sessionManager.getUserRole().lowercase()

    var unreadCount by remember { mutableStateOf(0) }
    var profileName by remember { mutableStateOf(sessionManager.getDriverName() ?: "Fleet Owner") }
    var profileRole by remember { mutableStateOf(if (userRole == "fleet") "Fleet Owner" else "Verified Driver") }
    var profileImage by remember { mutableStateOf("") }

    LaunchedEffect(ownerIdInt, currentTab) {
        repository.getUnreadNotificationCount(ownerIdInt, userRole).onSuccess { count ->
            unreadCount = count
        }
        driverRepository.getDriverProfile(ownerIdStr, userRole).onSuccess { profileMap ->
            val name = profileMap["name"]?.toString() ?: profileMap["driverName"]?.toString()
            if (!name.isNullOrBlank()) profileName = name
            val pic = profileMap["profile_pic"]?.toString() ?: profileMap["profilePicUrl"]?.toString() ?: profileMap["imageUrl"]?.toString()
            if (!pic.isNullOrBlank()) profileImage = pic
            val roleName = profileMap["role"]?.toString() ?: profileMap["userType"]?.toString()
            if (!roleName.isNullOrBlank()) profileRole = roleName
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = Color.White,
                modifier = Modifier.width(320.dp)
            ) {
                FleetOwnerDrawerContent(
                    currentTab = currentTab,
                    unreadCount = unreadCount,
                    profileName = profileName,
                    profileRole = profileRole,
                    profileImage = profileImage,
                    onSelectTab = { tab ->
                        closeDrawer()
                        navigateTo(tab)
                    },
                    onNavigateToProfile = {
                        closeDrawer()
                        onNavigateToProfile()
                    },
                    onLogout = {
                        closeDrawer()
                        sessionManager.logout()
                        val intent = Intent(context, DriverLoginActivity::class.java)
                        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        context.startActivity(intent)
                        (context as? Activity)?.finish()
                    }
                )
            }
        }
    ) {
        when (currentTab) {
            "SETTINGS" -> {
                FleetOwnerSettingsScreen(
                    onBack = { popBackStack() },
                    onLogout = {
                        sessionManager.logout()
                        val intent = Intent(context, DriverLoginActivity::class.java)
                        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        context.startActivity(intent)
                        (context as? Activity)?.finish()
                    }
                )
            }
            "INVENTORY" -> {
                RentalInventoryScreen(
                    onOpenDrawer = { openDrawer() },
                    onBack = { popBackStack() },
                    onNavigateToAddVehicle = { navigateTo("ADD") },
                    onNavigateToDashboard = { navigateTo("DASHBOARD") },
                    onNavigateToRequests = { navigateTo("REQUESTS") },
                    onNavigateToActiveRentals = { navigateTo("ACTIVE_RENTALS") },
                    onNavigateToEarnings = { navigateTo("EARNINGS") },
                    onNavigateToNotifications = { navigateTo("NOTIFICATIONS") },
                    unreadCount = unreadCount,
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
                    onOpenDrawer = { openDrawer() },
                    onBack = { popBackStack() },
                    onReviewRequest = { req ->
                        selectedRequest = req
                        navigateTo("REVIEW_REQUEST")
                    },
                    onNavigateToDashboard = { navigateTo("DASHBOARD") },
                    onNavigateToInventory = { navigateTo("INVENTORY") },
                    onNavigateToActiveRentals = { navigateTo("ACTIVE_RENTALS") },
                    onNavigateToEarnings = { navigateTo("EARNINGS") },
                    onNavigateToNotifications = { navigateTo("NOTIFICATIONS") },
                    unreadCount = unreadCount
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
                    onOpenDrawer = { openDrawer() },
                    onBack = { popBackStack() },
                    onPrepareHandover = { booking ->
                        selectedBooking = booking
                        navigateTo("HANDOVER_PREP")
                    },
                    onNavigateToDashboard = { navigateTo("DASHBOARD") },
                    onNavigateToInventory = { navigateTo("INVENTORY") },
                    onNavigateToActiveRentals = { navigateTo("ACTIVE_RENTALS") },
                    onNavigateToEarnings = { navigateTo("EARNINGS") },
                    onNavigateToNotifications = { navigateTo("NOTIFICATIONS") },
                    unreadCount = unreadCount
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
                    onOpenDrawer = { openDrawer() },
                    onBack = { popBackStack() },
                    onActiveRentalDetails = { item ->
                        selectedActiveRental = item
                        navigateTo("ACTIVE_RENTAL_DETAILS")
                    },
                    onNavigateToDashboard = { navigateTo("DASHBOARD") },
                    onNavigateToInventory = { navigateTo("INVENTORY") },
                    onNavigateToRequests = { navigateTo("REQUESTS") },
                    onNavigateToEarnings = { navigateTo("EARNINGS") },
                    onNavigateToNotifications = { navigateTo("NOTIFICATIONS") },
                    unreadCount = unreadCount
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
                    onOpenDrawer = { openDrawer() },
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
                    onOpenDrawer = { openDrawer() },
                    onBack = { popBackStack() },
                    onViewReceipt = { navigateTo("DASHBOARD") },
                    onViewDetails = { navigateTo("DASHBOARD") },
                    onNavigateToDashboard = { navigateTo("DASHBOARD") },
                    onNavigateToInventory = { navigateTo("INVENTORY") },
                    onNavigateToActiveRentals = { navigateTo("ACTIVE_RENTALS") },
                    onNavigateToEarnings = { navigateTo("EARNINGS") },
                    onNavigateToNotifications = { navigateTo("NOTIFICATIONS") },
                    unreadCount = unreadCount
                )
            }
            "EARNINGS" -> {
                FleetEarningsScreen(
                    onOpenDrawer = { openDrawer() },
                    onBack = { popBackStack() },
                    onNavigateToDashboard = { navigateTo("DASHBOARD") },
                    onNavigateToInventory = { navigateTo("INVENTORY") },
                    onNavigateToRequests = { navigateTo("REQUESTS") },
                    onNavigateToActiveRentals = { navigateTo("ACTIVE_RENTALS") },
                    onNavigateToNotifications = { navigateTo("NOTIFICATIONS") },
                    unreadCount = unreadCount
                )
            }
            "NOTIFICATIONS" -> {
                FleetNotificationsScreen(
                    onOpenDrawer = { openDrawer() },
                    onBack = { popBackStack() },
                    onNavigateToScreen = { targetRoute, _ ->
                        navigateTo(targetRoute)
                    },
                    onRefreshUnreadCount = {
                        scope.launch {
                            repository.getUnreadNotificationCount(ownerIdInt, userRole).onSuccess { count ->
                                unreadCount = count
                            }
                        }
                    }
                )
            }
            "UI_STATES" -> {
                FleetUIStatesScreen(
                    onOpenDrawer = { openDrawer() },
                    onBack = { popBackStack() },
                    onAddVehicle = { navigateTo("ADD") },
                    onNavigateToNotifications = { navigateTo("NOTIFICATIONS") },
                    unreadCount = unreadCount
                )
            }
            else -> {
                RentalDashboardScreen(
                    onOpenDrawer = { openDrawer() },
                    onNavigateToAddVehicle = { navigateTo("ADD") },
                    onNavigateToInventory = { navigateTo("INVENTORY") },
                    onNavigateToRequests = { navigateTo("REQUESTS") },
                    onNavigateToActiveRentals = { navigateTo("ACTIVE_RENTALS") },
                    onNavigateToEarnings = { navigateTo("EARNINGS") },
                    onNavigateToNotifications = { navigateTo("NOTIFICATIONS") },
                    unreadCount = unreadCount,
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
}
