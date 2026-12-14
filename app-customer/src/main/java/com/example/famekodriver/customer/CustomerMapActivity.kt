// Fameko Customer Map Activity - Modularized and Cleaned
package com.example.famekodriver.customer

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.scale
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.famekodriver.core.data.SessionManager
import com.example.famekodriver.core.data.repository.*
import com.example.famekodriver.core.ui.LocationDisclosureDialog
import com.example.famekodriver.core.domain.model.*
import com.example.famekodriver.core.network.NetworkClient
import com.example.famekodriver.core.utils.ImageLinks
import com.example.famekodriver.core.utils.LocationUtils
import com.example.famekodriver.core.utils.MapCacheManager
import com.example.famekodriver.core.utils.NotificationHelper
import com.example.famekodriver.customer.ui.components.*
import com.example.famekodriver.customer.ui.modes.*
import com.example.famekodriver.customer.ui.screens.*
import com.example.famekodriver.customer.ui.theme.*
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.seconds

class CustomerMapViewModelFactory(
    private val repository: DriverRepository,
    private val orderRepository: OrderRepository,
    private val rentalRepository: RentalRepository,
    private val userRepository: UserRepository,
    private val sessionManager: SessionManager,
    private val savedPlaceRepository: SavedPlaceRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(CustomerMapViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return CustomerMapViewModel(repository, orderRepository, rentalRepository, userRepository, sessionManager, savedPlaceRepository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

enum class CustomerSheetState {
    LANDING,
    IDLE,
    PICKING_ADDRESS,
    SELECTING_SERVICE,
    SEARCHING_FOR_DRIVER,
    ON_TRIP,
    ACTIVE_RENTAL,
    RIDE_SCHEDULED,
    TIMED_OUT,
    ENTERING_PACKAGE_DETAILS
}

sealed class CustomerScreen {
    object Landing : CustomerScreen()
    object MainMap : CustomerScreen()
    object Account : CustomerScreen()
    data class Chat(val orderId: Int, val driverName: String, val orderStatus: com.example.famekodriver.core.domain.model.OrderStatusResponse? = null) : CustomerScreen()
    object Trips : CustomerScreen()
    object RideHistory : CustomerScreen()
    object Rentals : CustomerScreen()
    object FleetBrowse : CustomerScreen()
    data class VehicleDetails(val vehicle: Map<String, Any>) : CustomerScreen()
    data class RentalBooking(val vehicle: Map<String, Any>) : CustomerScreen()
    data class RentalDetails(val rental: Map<String, Any>) : CustomerScreen()
    object Promotions : CustomerScreen()
    object Support : CustomerScreen()
    object Notifications : CustomerScreen()
    object NotificationSettings : CustomerScreen()
    data class PaystackCheckout(val url: String) : CustomerScreen()
    object RouteSelection : CustomerScreen()
    object Profile : CustomerScreen()
    object Payment : CustomerScreen()
    object Safety : CustomerScreen()
    object ManagePlaces : CustomerScreen()
    object SavedPlacesSpeedDial : CustomerScreen()
    data class SaveLocationSearch(val label: String, val placeId: String? = null) : CustomerScreen()
    object FamilyProfile : CustomerScreen()
    object WorkProfile : CustomerScreen()
    object TermsAndConditions : CustomerScreen()
    object PrivacyPolicy : CustomerScreen()
    object PackageDispatchSetup : CustomerScreen()
    data class PublicLiveTracking(val orderId: Int? = null, val trackingUrl: String? = null) : CustomerScreen()
}

class CustomerMapActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val sessionManager = SessionManager(this)
        if (!sessionManager.isLoggedIn()) {
            val intent = Intent(this, CustomerLoginActivity::class.java)
            startActivity(intent)
            finish()
            return
        }

        updateFcmToken(sessionManager)
        setContent {
            FamekoTheme {
                CustomerMapScreen()
            }
        }
    }

    private fun updateFcmToken(sessionManager: SessionManager) {
        val customerId = sessionManager.getCustomerId() ?: return
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (task.isSuccessful) {
                val token = task.result
                val repository = DriverRepository.getInstance()
                lifecycleScope.launch {
                    repository.updateFcmToken(customerId, token, "customer")
                }
            }
        }
    }
}


@Composable
fun FamekoTheme(content: @Composable () -> Unit) {
    val colorScheme = lightColorScheme(
        primary = FamekoBlue,
        onPrimary = Color.White,
        secondary = FamekoGold,
        onSecondary = Color.White,
        surface = Color.White,
        onSurface = BoltDark,
        background = Color.White,
        onBackground = BoltDark,
        error = BoltOrange
    )
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            @Suppress("DEPRECATION")
            window.statusBarColor = colorScheme.primary.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(
            headlineMedium = TextStyle(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 24.sp,
                letterSpacing = (-0.5).sp
            ),
            titleLarge = TextStyle(
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                letterSpacing = 0.sp
            ),
            bodyLarge = TextStyle(
                fontWeight = FontWeight.Medium,
                fontSize = 16.sp,
                letterSpacing = 0.5.sp
            )
        ),
        content = content
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerMapScreen() {
    val context = LocalContext.current
    val repository = remember { DriverRepository.getInstance() }
    val orderRepository = remember { OrderRepository() }
    val rentalRepository = remember { RentalRepository() }
    val userRepository = remember { UserRepository() }
    val sessionManager = remember { SessionManager(context) }
    val savedPlaceRepository = remember { SavedPlaceRepository(context) }
    
    val mapViewModel: CustomerMapViewModel = viewModel(
        modelClass = CustomerMapViewModel::class.java,
        factory = CustomerMapViewModelFactory(repository, orderRepository, rentalRepository, userRepository, sessionManager, savedPlaceRepository)
    )

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickContact()
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            try {
                val contentResolver = context.contentResolver
                val cursor = contentResolver.query(
                    uri,
                    arrayOf(
                        android.provider.ContactsContract.Contacts._ID,
                        android.provider.ContactsContract.Contacts.DISPLAY_NAME,
                        android.provider.ContactsContract.Contacts.HAS_PHONE_NUMBER
                    ),
                    null, null, null
                )
                cursor?.use { c ->
                    if (c.moveToFirst()) {
                        val idIndex = c.getColumnIndex(android.provider.ContactsContract.Contacts._ID)
                        val nameIndex = c.getColumnIndex(android.provider.ContactsContract.Contacts.DISPLAY_NAME)
                        val hasPhoneIndex = c.getColumnIndex(android.provider.ContactsContract.Contacts.HAS_PHONE_NUMBER)

                        val contactId = if (idIndex >= 0) c.getString(idIndex) else ""
                        val name = if (nameIndex >= 0) c.getString(nameIndex) ?: "" else ""
                        val hasPhone = if (hasPhoneIndex >= 0) c.getInt(hasPhoneIndex) > 0 else false

                        var phoneNumber = ""
                        if (hasPhone && contactId.isNotEmpty()) {
                            val pCursor = contentResolver.query(
                                android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                                arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER),
                                "${android.provider.ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                                arrayOf(contactId),
                                null
                            )
                            pCursor?.use { pc ->
                                if (pc.moveToFirst()) {
                                    val pIndex = pc.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER)
                                    if (pIndex >= 0) {
                                        phoneNumber = pc.getString(pIndex) ?: ""
                                    }
                                }
                            }
                        }
                        if (name.isNotEmpty()) mapViewModel.recipientName = name
                        if (phoneNumber.isNotEmpty()) mapViewModel.recipientPhone = phoneNumber.replace(" ", "").replace("-", "")
                        Toast.makeText(context, "Selected contact: $name", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("ContactPicker", "Failed to resolve contact", e)
                Toast.makeText(context, "Could not load contact details", Toast.LENGTH_SHORT).show()
            }
        }
    }

    if (!mapViewModel.isTermsAccepted) {
        TermsAndConditionsScreen(
            onBack = { (context as? Activity)?.finish() },
            onAccept = { mapViewModel.acceptTerms() }
        )
        return
    }

    var showDatePicker by remember { mutableStateOf(false) }

    val mapView = remember { MapView(context) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    
    DisposableEffect(lifecycle, mapView) {
        mapView.onCreate(null)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> {
                    mapView.onResume()
                    mapViewModel.checkActiveOrder()
                }
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        
        when (lifecycle.currentState) {
            Lifecycle.State.STARTED -> mapView.onStart()
            Lifecycle.State.RESUMED -> {
                mapView.onStart()
                mapView.onResume()
            }
            else -> {}
        }

        onDispose {
            lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(mapViewModel.notifications) {
        val lastNotif = mapViewModel.notifications.firstOrNull()
        if (lastNotif != null && lastNotif.id != mapViewModel.lastTriggeredNotificationId) {
            mapViewModel.lastTriggeredNotificationId = lastNotif.id
            val intent = Intent(context, CustomerMapActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            NotificationHelper.showNotification(
                context,
                lastNotif.title,
                lastNotif.message,
                intent
            )
        }
    }

    val scope = rememberCoroutineScope()
    var lastBackPressTime by remember { mutableLongStateOf(0L) }

    // Physical Back Button Logic
    BackHandler(enabled = true) {
        if (!mapViewModel.navigateBack()) {
            val currentTime = System.currentTimeMillis()
            if (currentTime - lastBackPressTime < 2000) {
                (context as? Activity)?.finish()
            } else {
                lastBackPressTime = currentTime
                Toast.makeText(context, "Press back again to exit", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(
        bottomBar = {
            val showBottomBar = (mapViewModel.currentScreen == CustomerScreen.Landing ||
                    mapViewModel.currentScreen == CustomerScreen.MainMap ||
                    mapViewModel.currentScreen == CustomerScreen.Account ||
                    mapViewModel.currentScreen == CustomerScreen.Rentals ||
                    mapViewModel.currentScreen == CustomerScreen.FleetBrowse)
                    && mapViewModel.polylinePoints.isEmpty() && (mapViewModel.currentOrderId == null || mapViewModel.orderStatusData == null)
            
            if (showBottomBar) {
                Surface(
                    color = FamekoBlue,
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(FamekoBlue)
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 1. Explore (Home)
                        BottomNavItem(
                            icon = Icons.Default.Explore,
                            label = "Explore",
                            selected = mapViewModel.currentScreen == CustomerScreen.Landing,
                            onClick = { mapViewModel.navigateTo(CustomerScreen.Landing) }
                        )

                        // 2. Rides (Featured Emerald Pill when selected)
                        val isRidesSelected = mapViewModel.currentScreen == CustomerScreen.MainMap
                        if (isRidesSelected) {
                            Surface(
                                onClick = { mapViewModel.navigateTo(CustomerScreen.MainMap) },
                                shape = RoundedCornerShape(50.dp),
                                color = Color(0xFF059669),
                                shadowElevation = 2.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Default.DirectionsCar, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    Text("Rides", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }
                            }
                        } else {
                            BottomNavItem(
                                icon = Icons.Default.DirectionsCar,
                                label = "Rides",
                                selected = false,
                                onClick = { mapViewModel.navigateTo(CustomerScreen.MainMap) }
                            )
                        }

                        // 3. Rentals (Featured Light Blue Pill when selected)
                        val isRentalsSelected = mapViewModel.currentScreen == CustomerScreen.Rentals || mapViewModel.currentScreen == CustomerScreen.FleetBrowse
                        if (isRentalsSelected) {
                            Surface(
                                onClick = { mapViewModel.navigateTo(CustomerScreen.Rentals) },
                                shape = RoundedCornerShape(50.dp),
                                color = Color(0xFFEFF6FF),
                                shadowElevation = 2.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Default.Assignment, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(15.dp))
                                    Text("Rentals", color = Color(0xFF1D4ED8), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }
                            }
                        } else {
                            BottomNavItem(
                                icon = Icons.Default.Assignment,
                                label = "Rentals",
                                selected = false,
                                onClick = { mapViewModel.navigateTo(CustomerScreen.Rentals) }
                            )
                        }

                        // 4. Account
                        BottomNavItem(
                            icon = Icons.Default.Person,
                            label = "Account",
                            selected = mapViewModel.currentScreen == CustomerScreen.Account,
                            onClick = { mapViewModel.navigateTo(CustomerScreen.Account) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize()) {
            // Map layer (Always present to avoid recreation and state loss)
            MainMapContent(
                viewModel = mapViewModel,
                mapView = mapView,
                isActive = true, // Always track location for seamless transitions
                onNavigateToChat = { orderId, name -> mapViewModel.navigateTo(CustomerScreen.Chat(orderId, name, mapViewModel.orderStatusData)) },
                onScheduleClick = { showDatePicker = true }
            )

            when (val screen = mapViewModel.currentScreen) {
                CustomerScreen.Landing, is CustomerScreen.MainMap -> {
                    // Handled by BottomSheet in MainMapContent
                }
                CustomerScreen.Account -> {
                    Box(modifier = Modifier.fillMaxSize().padding(padding).background(Color(0xFFF8FAFC))) {
                        CustomerAccountScreen(
                            sessionManager = sessionManager,
                            onNavigate = { mapViewModel.navigateTo(it) },
                            onLogout = {
                                sessionManager.logout()
                                val intent = Intent(context, CustomerLoginActivity::class.java)
                                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                                context.startActivity(intent)
                                (context as? Activity)?.finish()
                            }
                        )
                    }
                }
                is CustomerScreen.Chat -> {
                    CustomerChatScreen(
                        orderId = screen.orderId,
                        driverName = screen.driverName,
                        orderStatus = screen.orderStatus,
                        onBack = { mapViewModel.navigateTo(CustomerScreen.MainMap) }
                    )
                }
                CustomerScreen.Trips -> {
                    CustomerHistoryScreen(
                        title = "Active Trips",
                        emptyMessage = "No trips yet",
                        onBack = { mapViewModel.navigateTo(CustomerScreen.MainMap) }
                    )
                }
                CustomerScreen.Rentals -> {
                    Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                        RentalsScreen(
                            onBack = { if (!mapViewModel.navigateBack()) mapViewModel.navigateTo(CustomerScreen.Landing) },
                            onSearchVehicles = { loc, pDate, rDate, cat ->
                                mapViewModel.navigateTo(CustomerScreen.FleetBrowse)
                            },
                            onSelectCategory = { cat ->
                                mapViewModel.navigateTo(CustomerScreen.FleetBrowse)
                            },
                            onVehicleDetails = { vehicle ->
                                mapViewModel.navigateTo(CustomerScreen.VehicleDetails(vehicle))
                            },
                            onNavigateToDetails = { rental ->
                                mapViewModel.navigateTo(CustomerScreen.RentalDetails(rental))
                            }
                        )
                    }
                }
                is CustomerScreen.RentalDetails -> {
                    RentalDetailsScreen(
                        rental = screen.rental,
                        onBack = { if (!mapViewModel.navigateBack()) mapViewModel.navigateTo(CustomerScreen.Rentals) },
                        onNavigateToMainMap = { mapViewModel.navigateTo(CustomerScreen.MainMap) },
                        onStartNavigation = { rental -> mapViewModel.startNavigationForRental(rental) }
                    )
                }
                CustomerScreen.FleetBrowse -> {
                    Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                        FleetSelectionScreen(
                            onBack = { if (!mapViewModel.navigateBack()) mapViewModel.navigateTo(CustomerScreen.Rentals) },
                            onVehicleDetails = { vehicle ->
                                mapViewModel.navigateTo(CustomerScreen.VehicleDetails(vehicle))
                            }
                        )
                    }
                }
                is CustomerScreen.VehicleDetails -> {
                    VehicleDetailsScreen(
                        vehicle = screen.vehicle,
                        onBack = { if (!mapViewModel.navigateBack()) mapViewModel.navigateTo(CustomerScreen.FleetBrowse) },
                        onBookNow = { vehicle ->
                            mapViewModel.navigateTo(CustomerScreen.RentalBooking(vehicle))
                        }
                    )
                }
                is CustomerScreen.RentalBooking -> {
                    RentalBookingScreen(
                        vehicle = screen.vehicle,
                        onBack = { if (!mapViewModel.navigateBack()) mapViewModel.navigateTo(CustomerScreen.VehicleDetails(screen.vehicle)) },
                        onConfirm = { days, vId, _, totalPrice, scheduledDate, tripNotes, stopsStr, isSelfDrive, pMethod ->
                            scope.launch {
                                val cId = sessionManager.getCustomerId()?.toIntOrNull() ?: 1
                                val repo = RentalRepository()
                                repo.bookRental(
                                    customerId = cId,
                                    vehicleId = vId,
                                    pickupLocation = mapViewModel.pickupLocation.ifEmpty { "Current Location" },
                                    pickupLat = mapViewModel.pickupLat ?: 0.0,
                                    pickupLng = mapViewModel.pickupLng ?: 0.0,
                                    durationHours = days * 24,
                                    totalPrice = totalPrice,
                                    startTime = scheduledDate,
                                    tripNotes = tripNotes,
                                    stops = stopsStr,
                                    isSelfDrive = isSelfDrive,
                                    paymentMethod = pMethod
                                ).onSuccess { response ->
                                    if (pMethod == "ELECTRONIC" && response.checkoutUrl != null) {
                                        mapViewModel.navigateTo(CustomerScreen.PaystackCheckout(response.checkoutUrl!!))
                                    } else {
                                        Toast.makeText(context, "Rental booked successfully!", Toast.LENGTH_SHORT).show()
                                        mapViewModel.refreshActiveRental()
                                        mapViewModel.navigateTo(CustomerScreen.MainMap)
                                    }
                                }.onFailure {
                                    Toast.makeText(context, "Booking failed: ${it.message}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                }
                CustomerScreen.RideHistory -> {
                    CustomerHistoryScreen(
                        title = "Ride History",
                        emptyMessage = "No ride history yet",
                        onBack = { if (!mapViewModel.navigateBack()) mapViewModel.navigateTo(CustomerScreen.Account) }
                    )
                }
                CustomerScreen.Promotions -> {
                    PromotionsScreen(onBack = { if (!mapViewModel.navigateBack()) mapViewModel.navigateTo(CustomerScreen.Account) })
                }
                CustomerScreen.Support -> {
                    SupportScreen(onBack = { if (!mapViewModel.navigateBack()) mapViewModel.navigateTo(CustomerScreen.Account) })
                }
                CustomerScreen.Notifications -> {
                    NotificationsScreen(
                        notifications = mapViewModel.notifications,
                        onDelete = { id: Int -> mapViewModel.deleteNotification(id) },
                        onBack = { if (!mapViewModel.navigateBack()) mapViewModel.navigateTo(CustomerScreen.Account) }
                    )
                }
                CustomerScreen.NotificationSettings -> {
                    CustomerNotificationSettingsScreen(onBack = { if (!mapViewModel.navigateBack()) mapViewModel.navigateTo(CustomerScreen.Account) })
                }
                is CustomerScreen.PaystackCheckout -> {
                    PaystackWebViewScreen(
                        url = screen.url,
                        onBack = { mapViewModel.navigateTo(CustomerScreen.MainMap) },
                        onSuccess = {
                            Toast.makeText(context, "Payment processing... please wait for confirmation.", Toast.LENGTH_SHORT).show()
                            mapViewModel.navigateTo(CustomerScreen.MainMap)
                        }
                    )
                }
                CustomerScreen.RouteSelection -> {
                    RouteSelectionScreen(
                        viewModel = mapViewModel,
                        onBack = { 
                            mapViewModel.resetSearch()
                            mapViewModel.navigateTo(CustomerScreen.Landing)
                        },
                        onMapClick = {
                            mapViewModel.navigateTo(CustomerScreen.MainMap)
                        }
                    )
                }
                CustomerScreen.Profile -> {
                    CustomerProfileScreen(
                        viewModel = mapViewModel,
                        profile = mapViewModel.customerProfile,
                        onBack = { mapViewModel.navigateTo(CustomerScreen.Account) }
                    )
                }
                CustomerScreen.Payment -> {
                    CustomerPaymentScreen(onBack = { mapViewModel.navigateTo(CustomerScreen.Account) })
                }
                CustomerScreen.Safety -> {
                    CustomerSafetyScreen(onBack = { mapViewModel.navigateTo(CustomerScreen.Account) })

                }
                CustomerScreen.ManagePlaces, CustomerScreen.SavedPlacesSpeedDial -> {
                    CustomerManagePlacesScreen(
                        viewModel = mapViewModel,
                        onBack = { mapViewModel.navigateTo(CustomerScreen.Landing) },
                        onAddPlace = { label -> mapViewModel.navigateTo(CustomerScreen.SaveLocationSearch(label)) },
                        onEditPlace = { id, label -> mapViewModel.navigateTo(CustomerScreen.SaveLocationSearch(label, id.toString())) },
                        onSelectPlace = { mapViewModel.navigateTo(CustomerScreen.MainMap) }
                    )
                }
                is CustomerScreen.SaveLocationSearch -> {
                    SaveLocationSearchScreen(
                        label = screen.label,
                        placeId = screen.placeId,
                        viewModel = mapViewModel,
                        onBack = { mapViewModel.navigateTo(CustomerScreen.ManagePlaces) }
                    )
                }
                CustomerScreen.FamilyProfile -> {
                    CustomerFamilyProfileScreen(onBack = { mapViewModel.navigateTo(CustomerScreen.Account) })
                }
                CustomerScreen.WorkProfile -> {
                    CustomerWorkProfileScreen(onBack = { mapViewModel.navigateTo(CustomerScreen.Account) })
                }
                CustomerScreen.TermsAndConditions -> {
                    TermsAndConditionsScreen(onBack = { mapViewModel.navigateTo(CustomerScreen.Account) })
                }
                CustomerScreen.PrivacyPolicy -> {
                    PrivacyPolicyScreen(onBack = { mapViewModel.navigateTo(CustomerScreen.Account) })
                }
                CustomerScreen.PackageDispatchSetup -> {
                    LaunchedEffect(Unit) {
                        mapViewModel.setServiceMode(ServiceType.PACKAGE_DELIVERY)
                        mapViewModel.packageStage = 1
                        mapViewModel.showPackageDetailsSheet = true
                        mapViewModel.navigateTo(CustomerScreen.MainMap)
                    }
                }
                is CustomerScreen.PublicLiveTracking -> {
                    val status = mapViewModel.orderStatusData
                    val userName = mapViewModel.customerProfile?.get("name")?.toString()
                        ?: SessionManager(context).getDriverName() ?: "Customer"
                    
                    val pin = status?.verificationPin?.takeIf { it.isNotBlank() }?.chunked(1)?.joinToString(" ") ?: "----"
                    
                    val (calcKm, calcMins) = remember(status?.driverLat, status?.driverLng, status?.dropOffLat, status?.dropOffLng, mapViewModel.distanceKm, mapViewModel.durationMin) {
                        val dLat = status?.driverLat
                        val dLng = status?.driverLng
                        val dropLat = status?.dropOffLat ?: mapViewModel.dropOffLat
                        val dropLng = status?.dropOffLng ?: mapViewModel.dropOffLng
                        if (status != null && dLat != null && dLng != null && dropLat != null && dropLng != null) {
                            val km = LocationUtils.calculateDistance(dLat, dLng, dropLat, dropLng) / 1000.0
                            val mins = (km * 2.5).toInt().coerceAtLeast(1)
                            Pair(km, mins)
                        } else if (status != null && mapViewModel.durationMin > 0) {
                            Pair(mapViewModel.distanceKm, mapViewModel.durationMin.toInt())
                        } else {
                            Pair(0.0, 0)
                        }
                    }

                    val etaTimeStr = remember(calcMins) {
                        if (calcMins > 0) {
                            val cal = java.util.Calendar.getInstance()
                            cal.add(java.util.Calendar.MINUTE, calcMins)
                            java.text.SimpleDateFormat("~ HH:mm 'GMT'", java.util.Locale.getDefault()).format(cal.time)
                        } else {
                            "No active trip"
                        }
                    }

                    val vehicleStr = remember(status?.driverVehicle, status?.driverVehicleModel, status?.driverVehicleNumber) {
                        val parts = listOfNotNull(
                            status?.driverVehicleModel ?: status?.driverVehicle,
                            status?.driverVehicleNumber
                        ).filter { it.isNotBlank() }
                        if (parts.isNotEmpty()) parts.joinToString(" • ") else "Assigning vehicle..."
                    }

                    CustomerPublicLiveTrackingScreen(
                        sharedBy = userName,
                        pickupLocation = status?.pickupLocation ?: mapViewModel.pickupLocation,
                        dropOffLocation = status?.dropOffLocation ?: mapViewModel.dropOffLocation,
                        etaMins = calcMins,
                        etaTimeStr = etaTimeStr,
                        remainingKm = calcKm,
                        courierName = status?.driverName ?: "Assigning Courier...",
                        courierRating = status?.driverRating ?: 5.0,
                        courierPhone = status?.driverPhone ?: "",
                        courierVehicle = vehicleStr,
                        courierPhotoUrl = status?.driverProfilePic,
                        serviceClass = if (mapViewModel.activeServiceMode == ServiceType.PACKAGE_DELIVERY) "Express Package Delivery" else "Standard Ride",
                        completedDeliveries = status?.orderId ?: 0,
                        otpCode = pin,
                        onBack = {
                            if (!mapViewModel.navigateBack()) mapViewModel.navigateTo(CustomerScreen.MainMap)
                        },
                        onGetApp = {
                            Toast.makeText(context, "Fameko App is active and live!", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }

            if (showDatePicker) {
                UpgradedScheduleRideDialog(
                    onDismissRequest = { showDatePicker = false },
                    onConfirmSchedule = { scheduledTime ->
                        mapViewModel.updateScheduledRideTime(scheduledTime)
                        mapViewModel.setServiceMode(ServiceType.RIDE_HAILING)
                        mapViewModel.navigateTo(CustomerScreen.MainMap)
                        mapViewModel.isSearchMode = true
                        showDatePicker = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("DEPRECATION")
@Composable
fun MainMapContent(
    viewModel: CustomerMapViewModel,
    mapView: MapView,
    isActive: Boolean,
    onNavigateToChat: (Int, String) -> Unit,
    onScheduleClick: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val voiceNavManager = remember { com.example.famekodriver.core.utils.VoiceNavigationManager(context) }

    DisposableEffect(voiceNavManager) { onDispose { voiceNavManager.shutdown() } }

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickContact()
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            try {
                val contentResolver = context.contentResolver
                val cursor = contentResolver.query(
                    uri,
                    arrayOf(
                        android.provider.ContactsContract.Contacts._ID,
                        android.provider.ContactsContract.Contacts.DISPLAY_NAME,
                        android.provider.ContactsContract.Contacts.HAS_PHONE_NUMBER
                    ),
                    null, null, null
                )
                cursor?.use { c ->
                    if (c.moveToFirst()) {
                        val idIndex = c.getColumnIndex(android.provider.ContactsContract.Contacts._ID)
                        val nameIndex = c.getColumnIndex(android.provider.ContactsContract.Contacts.DISPLAY_NAME)
                        val hasPhoneIndex = c.getColumnIndex(android.provider.ContactsContract.Contacts.HAS_PHONE_NUMBER)

                        val contactId = if (idIndex >= 0) c.getString(idIndex) else ""
                        val name = if (nameIndex >= 0) c.getString(nameIndex) ?: "" else ""
                        val hasPhone = if (hasPhoneIndex >= 0) c.getInt(hasPhoneIndex) > 0 else false

                        var phoneNumber = ""
                        if (hasPhone && contactId.isNotEmpty()) {
                            val pCursor = contentResolver.query(
                                android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                                arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER),
                                "${android.provider.ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                                arrayOf(contactId),
                                null
                            )
                            pCursor?.use { pc ->
                                if (pc.moveToFirst()) {
                                    val pIndex = pc.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER)
                                    if (pIndex >= 0) {
                                        phoneNumber = pc.getString(pIndex) ?: ""
                                    }
                                }
                            }
                        }
                        if (name.isNotEmpty()) viewModel.recipientName = name
                        if (phoneNumber.isNotEmpty()) viewModel.recipientPhone = phoneNumber.replace(" ", "").replace("-", "")
                        Toast.makeText(context, "Selected contact: $name", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("ContactPicker", "Failed to resolve contact", e)
                Toast.makeText(context, "Could not load contact details", Toast.LENGTH_SHORT).show()
            }
        }
    }

    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var radarScreenOffset by remember { mutableStateOf<Offset?>(null) }

    var hasLocationPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasLocationPermission = it }

    var showLocationDisclosure by remember { mutableStateOf(!hasLocationPermission) }

    if (showLocationDisclosure) {
        LocationDisclosureDialog(
            onConfirm = {
                showLocationDisclosure = false
                launcher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            },
            onDismiss = {
                showLocationDisclosure = false
            }
        )
    }

    var motorbikeBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var carBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var truckBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(Unit) {
        val loader = context.imageLoader
        
        val localMotorDrawable = ContextCompat.getDrawable(context, R.drawable.ic_okada)
        val motorResult = localMotorDrawable?.toBitmap() ?: run {
            val motorRequest = ImageRequest.Builder(context).data(ImageLinks.IC_OKADA).build()
            (loader.execute(motorRequest) as? SuccessResult)?.drawable?.toBitmap()
        }
        if (motorResult != null) motorbikeBitmap = motorResult.scale(48, 48, false)

        val carRequest = ImageRequest.Builder(context).data(ImageLinks.IC_CAR_SALOON).build()
        val carResult = (loader.execute(carRequest) as? SuccessResult)?.drawable?.toBitmap()
        if (carResult != null) carBitmap = carResult.scale(52, 52, false)

        val truckRequest = ImageRequest.Builder(context).data(ImageLinks.IC_TRUCK).build()
        val truckResult = (loader.execute(truckRequest) as? SuccessResult)?.drawable?.toBitmap()
        if (truckResult != null) truckBitmap = truckResult.scale(56, 56, false)
    }

    LaunchedEffect(Unit) {
        // Permission request is now handled by the disclosure dialog
    }

    val fusedLocationClient = remember { LocationServices.getFusedLocationProviderClient(context) }
    var hasCentredOnLocation by remember { mutableStateOf(false) }

    LaunchedEffect(hasLocationPermission, isActive, mapLibreMap) {
        if (!isActive || mapLibreMap == null) return@LaunchedEffect

        if (hasLocationPermission) {
            val locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000).setMinUpdateIntervalMillis(500).build()
            val locationCallback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    val location = result.lastLocation ?: return
                    if (location.latitude == 0.0 || location.longitude == 0.0) return

                    val lastPos = viewModel.currentLatLng
                    val distanceMoved = if (lastPos != null) LocationUtils.calculateDistance(location.latitude, location.longitude, lastPos.latitude, lastPos.longitude) else 10.0
                    
                    val newLatLng = LatLng(location.latitude, location.longitude)
                    viewModel.currentLatLng = newLatLng

                    val targetLat = viewModel.pickupLat ?: location.latitude
                    val targetLng = viewModel.pickupLng ?: location.longitude
                    viewModel.updateNearbyDrivers(targetLat, targetLng)
                    viewModel.checkOffRoute(location.latitude, location.longitude)

                    if (viewModel.pickupLat == null && viewModel.pickupLocation.isEmpty()) {
                        viewModel.pickupLat = location.latitude
                        viewModel.pickupLng = location.longitude
                    }

                    if (!hasCentredOnLocation && mapLibreMap != null) {
                        mapLibreMap?.animateCamera(CameraUpdateFactory.newLatLngZoom(newLatLng, 15.0))
                        hasCentredOnLocation = true
                        MapCacheManager.prefetchArea(context, newLatLng, "CurrentCity")
                    }
                    
                    if (viewModel.isFullscreenMap) {
                        if (viewModel.checkArrival(location.latitude, location.longitude)) voiceNavManager.announceArrival()

                        if (viewModel.polylinePoints.isNotEmpty()) {
                            voiceNavManager.updateProgress(
                                currentLat = location.latitude,
                                currentLng = location.longitude,
                                route = viewModel.polylinePoints.map { p -> p.latitude to p.longitude },
                                etaMin = viewModel.durationMin,
                                distanceKm = viewModel.distanceKm
                            )
                        }

                        mapLibreMap?.let { map ->
                            if (distanceMoved > 2.0 || lastPos == null) {
                                val speedKmh = location.speed.toDouble() * 3.6
                                val targetZoom = when {
                                    speedKmh > 80.0 -> 15.0
                                    speedKmh > 50.0 -> 16.0
                                    speedKmh > 20.0 -> 17.0
                                    else -> 18.0
                                }

                                val cameraPosition = org.maplibre.android.camera.CameraPosition.Builder()
                                    .target(newLatLng)
                                    .zoom(targetZoom)
                                    .bearing(location.bearing.toDouble()) 
                                    .tilt(50.0) 
                                    .build()
                                
                                @Suppress("DEPRECATION")
                                map.setPadding(0, 0, 0, (context.resources.displayMetrics.heightPixels * 0.3).toInt())
                                map.animateCamera(CameraUpdateFactory.newCameraPosition(cameraPosition), 1000)
                            }
                        }
                    }
                }
            }

            try {
                fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, Looper.getMainLooper())
                awaitCancellation()
            } finally {
                fusedLocationClient.removeLocationUpdates(locationCallback)
                mapLibreMap?.setPadding(0, 0, 0, 0)
            }
        }
    }

    val sheetScaffoldState = rememberBottomSheetScaffoldState(
        bottomSheetState = rememberStandardBottomSheetState(initialValue = SheetValue.PartiallyExpanded, skipHiddenState = true)
    )

    val activePolylineRef = remember { object { var value: org.maplibre.android.annotations.Polyline? = null } }
    val activeRouteMarkers = remember { mutableListOf<org.maplibre.android.annotations.Marker>() }

    val pickupIcon = remember(context) { createMarkerIcon(context, BoltGreen) }
    val dropoffIcon = remember(context) { createMarkerIcon(context, BoltOrange) }

    val currentSheetState = remember(viewModel.orderStatusData?.status, viewModel.estimatedFare, viewModel.currentOrderId, viewModel.isSearchMode, viewModel.pickupLocation, viewModel.dropOffLocation, viewModel.activeServiceMode, viewModel.pickupLat, viewModel.activeRental, viewModel.rentalPickupLat, viewModel.currentScreen, viewModel.isTimedOut, viewModel.polylinePoints, viewModel.showPackageDetailsSheet) {
        val status = viewModel.orderStatusData?.status
        val isTerminalStatus = status == "CANCELLED" || status == "DELIVERED"
        val hasConfirmedOrder = viewModel.currentOrderId != null && viewModel.orderStatusData != null && !isTerminalStatus

        val state = when {
            viewModel.isTimedOut -> CustomerSheetState.TIMED_OUT
            status == "PENDING" -> CustomerSheetState.SEARCHING_FOR_DRIVER
            status == "SCHEDULED" -> CustomerSheetState.RIDE_SCHEDULED
            hasConfirmedOrder -> CustomerSheetState.ON_TRIP
            viewModel.activeRental != null -> CustomerSheetState.ACTIVE_RENTAL
            
            // Priority 1: Package Details Modal (Stage 1 Intent, Stage 4 Contacts, Stage 5 Review)
            viewModel.showPackageDetailsSheet -> CustomerSheetState.ENTERING_PACKAGE_DETAILS

            // Priority 2: Pricing Card (When route is present and NOT showing package details modal)
            (viewModel.activeServiceMode == ServiceType.RIDE_HAILING || viewModel.activeServiceMode == ServiceType.PACKAGE_DELIVERY) && 
                viewModel.polylinePoints.isNotEmpty() -> CustomerSheetState.SELECTING_SERVICE
            
            // Priority 3: Address Picking State
            viewModel.isSearchMode -> CustomerSheetState.PICKING_ADDRESS
            
            viewModel.currentScreen == CustomerScreen.Landing -> CustomerSheetState.LANDING
            
            // Fallback Picking State
            viewModel.pickupLocation.isNotEmpty() || viewModel.dropOffLocation.isNotEmpty() -> CustomerSheetState.PICKING_ADDRESS
            
            else -> CustomerSheetState.IDLE
        }
        state
    }

    LaunchedEffect(currentSheetState) {
        when (currentSheetState) {
            CustomerSheetState.LANDING,
            CustomerSheetState.SELECTING_SERVICE,
            CustomerSheetState.SEARCHING_FOR_DRIVER,
            CustomerSheetState.ON_TRIP,
            CustomerSheetState.TIMED_OUT,
            CustomerSheetState.ENTERING_PACKAGE_DETAILS -> {
                if (sheetScaffoldState.bottomSheetState.currentValue != SheetValue.Expanded) {
                    sheetScaffoldState.bottomSheetState.expand()
                }
            }
            else -> {
                if (sheetScaffoldState.bottomSheetState.currentValue != SheetValue.PartiallyExpanded) {
                    sheetScaffoldState.bottomSheetState.partialExpand()
                }
            }
        }
    }

    val isBaseMapScreen = viewModel.currentScreen == CustomerScreen.Landing || viewModel.currentScreen == CustomerScreen.MainMap

    LaunchedEffect(mapLibreMap, hasLocationPermission, viewModel.isFullscreenMap) {
        val map = mapLibreMap ?: return@LaunchedEffect
        if (hasLocationPermission) {
            map.getStyle { style ->
                val locationComponent = map.locationComponent
                if (!locationComponent.isLocationComponentActivated) {
                    locationComponent.activateLocationComponent(LocationComponentActivationOptions.builder(context, style).build())
                }
                locationComponent.isLocationComponentEnabled = true
                if (viewModel.isFullscreenMap) { locationComponent.cameraMode = CameraMode.NONE; locationComponent.renderMode = RenderMode.GPS }
                else { locationComponent.cameraMode = CameraMode.NONE; locationComponent.renderMode = RenderMode.NORMAL }
            }
        } else {
            try {
                val locationComponent = map.locationComponent
                if (locationComponent.isLocationComponentActivated) {
                    locationComponent.isLocationComponentEnabled = false
                }
            } catch (_: Exception) {
                // Ignore if not initialized
            }
        }
    }

    LaunchedEffect(viewModel.isFullscreenMap) {
        if (viewModel.isFullscreenMap && viewModel.dropOffLocation.isNotEmpty()) voiceNavManager.announceTripStart(viewModel.dropOffLocation)
        voiceNavManager.setEnabled(viewModel.isFullscreenMap)
    }

    // Update markers and drivers using SymbolLayer (GPU Accelerated)
    LaunchedEffect(mapLibreMap, viewModel.drivers, viewModel.orderStatusData, motorbikeBitmap, carBitmap, truckBitmap) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val currentStatus = viewModel.orderStatusData
        val rawDrivers = if (currentStatus?.status == "ASSIGNED" || currentStatus?.status == "IN_TRANSIT" || currentStatus?.status == "ARRIVED") {
            val dLat = currentStatus.driverLat; val dLng = currentStatus.driverLng
            if (dLat != null && dLng != null) { listOf(DriverLocation(id = currentStatus.driverId ?: "0", latitude = dLat, longitude = dLng, bearing = currentStatus.driverBearing ?: 0f, vehicleType = currentStatus.driverVehicle)) } else emptyList()
        } else { viewModel.drivers }

        // De-duplicate by ID
        val driversToShow = rawDrivers.distinctBy { it.id }

        map.getStyle { style ->
            // Add/update Okada icon from R.drawable.ic_okada
            motorbikeBitmap?.let { style.addImage("icon-okada", it) }
            // Add/update Car icon
            carBitmap?.let { style.addImage("icon-car", it) }
            // Add/update Cargo Truck icon
            truckBitmap?.let { style.addImage("icon-truck", it) }
            // Fallback for older code referencing "driver-icon"
            (truckBitmap ?: carBitmap ?: motorbikeBitmap)?.let { style.addImage("driver-icon", it) }

            val source = style.getSourceAs<org.maplibre.android.style.sources.GeoJsonSource>("drivers-source")
            if (source != null) {
                val isPackageDelivery = viewModel.activeServiceMode == ServiceType.PACKAGE_DELIVERY
                val features = driversToShow.map { driver ->
                    val feature = org.maplibre.geojson.Feature.fromGeometry(
                        org.maplibre.geojson.Point.fromLngLat(driver.longitude, driver.latitude)
                    )
                    feature.addNumberProperty("bearing", driver.bearing)
                    
                    val vType = driver.vehicleType?.lowercase() ?: ""
                    val iconId = when {
                        vType.contains("truck") || vType.contains("cargo") || vType.contains("hauling") -> "icon-truck"
                        vType.contains("okada") || vType.contains("bike") || vType.contains("motor") || vType.contains("courier") -> "icon-okada"
                        isPackageDelivery -> "icon-okada"
                        else -> "icon-car"
                    }
                    feature.addStringProperty("icon-id", iconId)
                    feature
                }
                source.setGeoJson(org.maplibre.geojson.FeatureCollection.fromFeatures(features))
            }
        }
    }

    // Update route and route markers
    LaunchedEffect(mapLibreMap, viewModel.polylinePoints) {
        val map = mapLibreMap ?: return@LaunchedEffect
        @Suppress("DEPRECATION")
        activePolylineRef.value?.let { map.removePolyline(it) }
        activePolylineRef.value = null
        @Suppress("DEPRECATION")
        activeRouteMarkers.forEach { marker -> map.removeMarker(marker) }
        activeRouteMarkers.clear()

        if (viewModel.polylinePoints.isNotEmpty()) {
            @Suppress("DEPRECATION")
            val polyline = map.addPolyline(org.maplibre.android.annotations.PolylineOptions().addAll(viewModel.polylinePoints).color(FamekoBlue.toArgb()).width(8f))
            activePolylineRef.value = polyline
            @Suppress("DEPRECATION")
            val pickupMarker = map.addMarker(org.maplibre.android.annotations.MarkerOptions().position(viewModel.polylinePoints.first()).icon(pickupIcon).title("PICKUP"))
            @Suppress("DEPRECATION")
            val dropoffMarker = map.addMarker(org.maplibre.android.annotations.MarkerOptions().position(viewModel.polylinePoints.last()).icon(dropoffIcon).title("DROPOFF"))
            activeRouteMarkers.add(pickupMarker); activeRouteMarkers.add(dropoffMarker)
            try { val bounds = org.maplibre.android.geometry.LatLngBounds.Builder().include(viewModel.polylinePoints.first()).include(viewModel.polylinePoints.last()).build(); map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 150)) } catch (_: Exception) { map.animateCamera(CameraUpdateFactory.newLatLngZoom(viewModel.polylinePoints.first(), 14.0)) }
        }
    }

    val validCustomerGps: LatLng? = remember(viewModel.currentLatLng, mapLibreMap) {
        val mapLoc = try {
            val comp = mapLibreMap?.locationComponent
            if (comp != null && comp.isLocationComponentActivated && comp.isLocationComponentEnabled) {
                comp.lastKnownLocation
            } else null
        } catch (_: Exception) {
            null
        }
        if (mapLoc != null && mapLoc.latitude != 0.0 && mapLoc.longitude != 0.0 &&
            mapLoc.latitude >= -90.0 && mapLoc.latitude <= 90.0 &&
            mapLoc.longitude >= -180.0 && mapLoc.longitude <= 180.0
        ) {
            LatLng(mapLoc.latitude, mapLoc.longitude)
        } else {
            val current = viewModel.currentLatLng
            if (current != null && current.latitude != 0.0 && current.longitude != 0.0 &&
                current.latitude >= -90.0 && current.latitude <= 90.0 &&
                current.longitude >= -180.0 && current.longitude <= 180.0
            ) {
                current
            } else null
        }
    }

    LaunchedEffect(validCustomerGps, mapLibreMap, currentSheetState) {
        if (currentSheetState == CustomerSheetState.SEARCHING_FOR_DRIVER) {
            val map = mapLibreMap
            val gps = validCustomerGps
            if (map != null && gps != null) {
                try {
                    val pointF = map.projection.toScreenLocation(gps)
                    radarScreenOffset = Offset(pointF.x, pointF.y)
                } catch (_: Exception) {
                    radarScreenOffset = null
                }
            } else {
                radarScreenOffset = null
            }
        } else {
            radarScreenOffset = null
        }
    }

    DisposableEffect(mapLibreMap, currentSheetState, validCustomerGps) {
        val map = mapLibreMap
        val gps = validCustomerGps
        if (map != null && gps != null && currentSheetState == CustomerSheetState.SEARCHING_FOR_DRIVER) {
            val updateOffset = {
                try {
                    val pointF = map.projection.toScreenLocation(gps)
                    radarScreenOffset = Offset(pointF.x, pointF.y)
                } catch (_: Exception) {
                    radarScreenOffset = null
                }
            }
            val cameraMoveListener = MapLibreMap.OnCameraMoveListener { updateOffset() }
            val cameraIdleListener = MapLibreMap.OnCameraIdleListener { updateOffset() }
            map.addOnCameraMoveListener(cameraMoveListener)
            map.addOnCameraIdleListener(cameraIdleListener)
            updateOffset()
            onDispose {
                map.removeOnCameraMoveListener(cameraMoveListener)
                map.removeOnCameraIdleListener(cameraIdleListener)
            }
        } else {
            onDispose { }
        }
    }

    var isMapPickerCameraMoving by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel.isMapPickerActive) {
        if (viewModel.isMapPickerActive) {
            val map = mapLibreMap ?: return@LaunchedEffect
            val targetLat = viewModel.mapPickerLat ?: validCustomerGps?.latitude
            val targetLng = viewModel.mapPickerLng ?: validCustomerGps?.longitude
            if (targetLat != null && targetLng != null && targetLat != 0.0 && targetLng != 0.0) {
                map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(targetLat, targetLng), 16.0), 800)
                viewModel.onMapPickerCameraMoved(targetLat, targetLng)
            }
        }
    }

    DisposableEffect(mapLibreMap, viewModel.isMapPickerActive) {
        val map = mapLibreMap
        if (map != null && viewModel.isMapPickerActive) {
            val startListener = MapLibreMap.OnCameraMoveStartedListener { isMapPickerCameraMoving = true }
            val moveListener = MapLibreMap.OnCameraMoveListener { isMapPickerCameraMoving = true }
            val idleListener = MapLibreMap.OnCameraIdleListener {
                isMapPickerCameraMoving = false
                val target = map.cameraPosition?.target
                if (target != null) {
                    viewModel.onMapPickerCameraMoved(target.latitude, target.longitude)
                }
            }
            map.addOnCameraMoveStartedListener(startListener)
            map.addOnCameraMoveListener(moveListener)
            map.addOnCameraIdleListener(idleListener)
            onDispose {
                map.removeOnCameraMoveStartedListener(startListener)
                map.removeOnCameraMoveListener(moveListener)
                map.removeOnCameraIdleListener(idleListener)
            }
        } else {
            onDispose { }
        }
    }

    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val screenHeight = configuration.screenHeightDp.dp

    val showBottomBar = (viewModel.currentScreen == CustomerScreen.Landing || viewModel.currentScreen == CustomerScreen.MainMap || viewModel.currentScreen == CustomerScreen.Account)
            && !viewModel.isMapPickerActive
            && viewModel.polylinePoints.isEmpty() && (viewModel.currentOrderId == null || viewModel.orderStatusData == null)

    BottomSheetScaffold(
        scaffoldState = sheetScaffoldState,
            sheetPeekHeight = if (viewModel.isMapPickerActive) 0.dp
                             else if (viewModel.isFullscreenMap) { if (viewModel.activeRental != null) 110.dp else 0.dp }
                             else if (!isBaseMapScreen) 0.dp
                             else if (currentSheetState == CustomerSheetState.LANDING) (screenHeight * 0.75f).coerceAtLeast(540.dp)
                             else if (currentSheetState == CustomerSheetState.IDLE || 
                                     (currentSheetState == CustomerSheetState.PICKING_ADDRESS && (viewModel.pickupLat == null || viewModel.dropOffLat == null))) (if (showBottomBar) 230.dp else 120.dp)
                             else if (currentSheetState == CustomerSheetState.SELECTING_SERVICE) (if (showBottomBar) 260.dp else 220.dp)
                             else if (currentSheetState == CustomerSheetState.SEARCHING_FOR_DRIVER || 
                                     currentSheetState == CustomerSheetState.RIDE_SCHEDULED || 
                                     currentSheetState == CustomerSheetState.TIMED_OUT) (if (showBottomBar) 240.dp else 220.dp)
                             else if (currentSheetState == CustomerSheetState.ON_TRIP || 
                                     viewModel.currentOrderId != null || 
                                     viewModel.activeRental != null) (if (showBottomBar) 360.dp else 340.dp)
                             else if (currentSheetState == CustomerSheetState.PICKING_ADDRESS && 
                                     viewModel.pickupLat != null && viewModel.dropOffLat != null) (if (showBottomBar) 190.dp else 180.dp)
                             else 0.dp,
            sheetContainerColor = Color.White,
            sheetShadowElevation = 32.dp,
            sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            sheetDragHandle = { Box(Modifier.padding(vertical = 12.dp).width(40.dp).height(4.dp).background(Color.LightGray.copy(alpha = 0.5f), CircleShape)) },
            sheetContent = {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).navigationBarsPadding().imePadding().pointerInput(Unit) { detectTapGestures(onTap = { focusManager.clearFocus() }) }
                ) {
                    when (currentSheetState) {
                        CustomerSheetState.LANDING -> {
                            CustomerLandingScreen(
                                activeRental = viewModel.activeRental,
                                onViewRental = { viewModel.navigateTo(CustomerScreen.RentalDetails(it)) },
                                onServiceSelected = { 
                                    viewModel.setServiceMode(it)
                                    if (it == ServiceType.RENTAL) viewModel.navigateTo(CustomerScreen.FleetBrowse) 
                                    else viewModel.navigateTo(CustomerScreen.MainMap) 
                                },
                                onScheduleClick = onScheduleClick,
                                recentPlaces = viewModel.recentPlaces,
                                dynamicDestinations = viewModel.dynamicDestinations,
                                rideEstimates = viewModel.rideEstimates,
                                onSearchClick = { viewModel.navigateTo(CustomerScreen.RouteSelection) },
                                onSavedClick = { viewModel.navigateTo(CustomerScreen.SavedPlacesSpeedDial) },
                                onPlaceClick = { 
                                    viewModel.setServiceMode(ServiceType.RIDE_HAILING)
                                    viewModel.selectSuggestion(it, isPickup = false)
                                    viewModel.navigateTo(CustomerScreen.MainMap) 
                                }
                            )
                        }
                        CustomerSheetState.IDLE, CustomerSheetState.PICKING_ADDRESS -> {
                            if (currentSheetState == CustomerSheetState.PICKING_ADDRESS && viewModel.pickupLat != null && viewModel.dropOffLat != null && viewModel.isLoading) {
                                Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        CircularProgressIndicator(color = FamekoBlue)
                                        Spacer(Modifier.height(12.dp))
                                        Text("Preparing your ride...", color = Color.Gray, fontSize = 14.sp)
                                    }
                                }
                            } else {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                                        QuickShortcutItem("Home", Icons.Default.Home, BoltGreen) { if (viewModel.savedPlaces.value.any { it.label.equals("Home", true) }) { viewModel.applyShortcut("Home") { if (hasLocationPermission) { @SuppressLint("MissingPermission") fusedLocationClient.lastLocation.addOnSuccessListener { loc -> loc?.let { viewModel.useCurrentLocation(it, forPickup = true, stopIndex = -1) } } } } } else { Toast.makeText(context, "Please set your Home address in Manage Places", Toast.LENGTH_SHORT).show(); viewModel.navigateTo(CustomerScreen.ManagePlaces) } }
                                        QuickShortcutItem("Work", Icons.Default.Work, FamekoBlue) { if (viewModel.savedPlaces.value.any { it.label.equals("Work", true) }) { viewModel.applyShortcut("Work") { if (hasLocationPermission) { @SuppressLint("MissingPermission") fusedLocationClient.lastLocation.addOnSuccessListener { loc -> loc?.let { viewModel.useCurrentLocation(it, forPickup = true, stopIndex = -1) } } } } } else { Toast.makeText(context, "Please set your Home address in Manage Places", Toast.LENGTH_SHORT).show(); viewModel.navigateTo(CustomerScreen.ManagePlaces) } }
                                        QuickShortcutItem("Recent", Icons.Default.History, Color.Gray) { viewModel.navigateTo(CustomerScreen.RouteSelection); viewModel.selectedTab = 0; viewModel.updateDropOffLocation("") }
                                        QuickShortcutItem("Saved", Icons.Default.Star, BoltYellow) { viewModel.navigateTo(CustomerScreen.SavedPlacesSpeedDial) }
                                    }
                                    Spacer(Modifier.height(12.dp))
                                }
                            }
                        }
                        CustomerSheetState.SELECTING_SERVICE -> { RideHailingSheetContent(state = currentSheetState, viewModel = viewModel, onNavigateToChat = onNavigateToChat, onScheduleClick = onScheduleClick, onShareTrip = { viewModel.shareTrip(context) }, onCloseScheduled = { viewModel.resetSearch(); viewModel.navigateTo(CustomerScreen.Landing) }, onRetryTimeout = { viewModel.clearActiveOrder(); viewModel.isSearchMode = false; viewModel.navigateTo(CustomerScreen.MainMap) }, onCloseTimeout = { viewModel.clearActiveOrder(); viewModel.isSearchMode = false; viewModel.navigateTo(CustomerScreen.MainMap) }) }
                        CustomerSheetState.SEARCHING_FOR_DRIVER -> { RideHailingSheetContent(state = currentSheetState, viewModel = viewModel, onNavigateToChat = onNavigateToChat, onScheduleClick = onScheduleClick, onShareTrip = { viewModel.shareTrip(context) }, onCloseScheduled = { viewModel.resetSearch(); viewModel.navigateTo(CustomerScreen.Landing) }, onRetryTimeout = { viewModel.clearActiveOrder(); viewModel.isSearchMode = false; viewModel.navigateTo(CustomerScreen.MainMap) }, onCloseTimeout = { viewModel.clearActiveOrder(); viewModel.isSearchMode = false; viewModel.navigateTo(CustomerScreen.MainMap) }) }
                        CustomerSheetState.ON_TRIP -> { RideHailingSheetContent(state = currentSheetState, viewModel = viewModel, onNavigateToChat = onNavigateToChat, onScheduleClick = onScheduleClick, onShareTrip = { viewModel.shareTrip(context) }, onCloseScheduled = { viewModel.resetSearch(); viewModel.navigateTo(CustomerScreen.Landing) }, onRetryTimeout = { viewModel.clearActiveOrder(); viewModel.isSearchMode = false; viewModel.navigateTo(CustomerScreen.MainMap) }, onCloseTimeout = { viewModel.clearActiveOrder(); viewModel.isSearchMode = false; viewModel.navigateTo(CustomerScreen.MainMap) }) }
                        CustomerSheetState.ACTIVE_RENTAL -> { RentalSheetContent(state = currentSheetState, viewModel = viewModel, onDetailsClick = { viewModel.navigateTo(CustomerScreen.RentalDetails(it)) }, onStartNavigation = { val lat = viewModel.dropOffLat; val lng = viewModel.dropOffLng; val address = viewModel.dropOffLocation; if (lat != null && lng != null && lat != 0.0) { if (hasLocationPermission) { fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).addOnSuccessListener { location -> location?.let { if (it.latitude != 0.0 && it.longitude != 0.0) { viewModel.pickupLat = it.latitude; viewModel.pickupLng = it.longitude; viewModel.dropOffLat = lat; viewModel.dropOffLng = lng; viewModel.dropOffLocation = address; viewModel.isFullscreenMap = true; viewModel.calculateRoute() } } } } else { viewModel.isFullscreenMap = true; viewModel.calculateRoute() } } else { viewModel.navigateTo(CustomerScreen.RouteSelection) } }) }
                        CustomerSheetState.RIDE_SCHEDULED -> { RideHailingSheetContent(state = currentSheetState, viewModel = viewModel, onNavigateToChat = onNavigateToChat, onScheduleClick = onScheduleClick, onShareTrip = { viewModel.shareTrip(context) }, onCloseScheduled = { viewModel.resetSearch(); viewModel.navigateTo(CustomerScreen.Landing) }, onRetryTimeout = { viewModel.clearActiveOrder(); viewModel.isSearchMode = false; viewModel.navigateTo(CustomerScreen.MainMap) }, onCloseTimeout = { viewModel.clearActiveOrder(); viewModel.isSearchMode = false; viewModel.navigateTo(CustomerScreen.MainMap) }) }
                        CustomerSheetState.TIMED_OUT -> { RideHailingSheetContent(state = currentSheetState, viewModel = viewModel, onNavigateToChat = onNavigateToChat, onScheduleClick = onScheduleClick, onShareTrip = { viewModel.shareTrip(context) }, onCloseScheduled = { viewModel.resetSearch(); viewModel.navigateTo(CustomerScreen.Landing) }, onRetryTimeout = { viewModel.clearActiveOrder(); viewModel.isSearchMode = false; viewModel.navigateTo(CustomerScreen.MainMap) }, onCloseTimeout = { viewModel.clearActiveOrder(); viewModel.isSearchMode = false; viewModel.navigateTo(CustomerScreen.MainMap) }) }
                        CustomerSheetState.ENTERING_PACKAGE_DETAILS -> {
                            PackageDetailsSheet(
                                stage = viewModel.packageStage,
                                onNextStage = {
                                    if (viewModel.packageStage == 1) {
                                        viewModel.selectDeliveryIntent(viewModel.isSendingPackage)
                                    } else if (viewModel.packageStage == 4) {
                                        viewModel.advanceToDeliveryReview()
                                    }
                                },
                                onPrevStage = {
                                    if (viewModel.packageStage == 5) {
                                        viewModel.packageStage = 4
                                        viewModel.deliveryStep = CustomerMapViewModel.DeliveryBookingStep.RECIPIENT_CONTACT_AND_PACKAGE_OPTIONS
                                    } else {
                                        viewModel.showPackageDetailsSheet = false
                                        viewModel.deliveryStep = CustomerMapViewModel.DeliveryBookingStep.VEHICLE_AND_PRICING_SELECTION
                                    }
                                },
                                isSending = viewModel.isSendingPackage,
                                onIsSendingChange = { viewModel.isSendingPackage = it },
                                pickupNamePhone = "${viewModel.customerProfile?.get("name") ?: SessionManager(context).getDriverName() ?: "Customer"} • ${viewModel.customerProfile?.get("phone") ?: SessionManager(context).getDriverPhone() ?: ""}",
                                pickupAddress = viewModel.pickupLocation,
                                onPickupAddressChange = { viewModel.pickupLocation = it },
                                onChangePickup = { viewModel.navigateTo(CustomerScreen.RouteSelection) },
                                recipientName = viewModel.recipientName,
                                onRecipientNameChange = { viewModel.recipientName = it },
                                recipientPhone = viewModel.recipientPhone,
                                onRecipientPhoneChange = { viewModel.recipientPhone = it },
                                onChooseFromContacts = { contactPickerLauncher.launch(null) },
                                dropOffAddress = viewModel.dropOffLocation,
                                onDropOffAddressChange = { viewModel.dropOffLocation = it },
                                onChangeDropOff = { viewModel.navigateTo(CustomerScreen.RouteSelection) },
                                ghanaPostGps = viewModel.ghanaPostGpsMatch,
                                notifyRecipientSmsWhatsapp = viewModel.notifyRecipientSmsWhatsapp,
                                onNotifyRecipientChange = { viewModel.notifyRecipientSmsWhatsapp = it },
                                category = viewModel.packageCategory,
                                weightSize = viewModel.packageWeightSize,
                                onCategoryChange = {
                                    viewModel.packageCategory = it
                                    viewModel.selectedVehicleType = when {
                                        it.contains("Motorbike", true) -> "Okada"
                                        it.contains("Car", true) -> "Saloon"
                                        it.contains("Aboboyaa", true) -> "Aboboyaa"
                                        else -> "Okada"
                                    }
                                },
                                onWeightSizeChange = { viewModel.packageWeightSize = it },
                                isOtpRequired = viewModel.isOtpRequired,
                                onOtpRequiredChange = { viewModel.isOtpRequired = it },
                                isFragile = viewModel.isFragile,
                                onFragileChange = { viewModel.isFragile = it },
                                notes = viewModel.packageNotes,
                                onNotesChange = { viewModel.packageNotes = it },
                                estimatedFare = viewModel.estimatedFare ?: 0.0,
                                estimatedTime = if (viewModel.durationMin > 0) "${viewModel.durationMin.toInt()} mins" else "",
                                estimatedDistance = if (viewModel.distanceKm > 0) "${String.format(java.util.Locale.US, "%.1f", viewModel.distanceKm)} km" else "",
                                discountRate = viewModel.discountRate,
                                rideEstimates = viewModel.rideEstimates,
                                selectedPaymentMethod = viewModel.selectedPaymentMethod,
                                onPaymentMethodChange = { viewModel.selectedPaymentMethod = it },
                                onConfirm = {
                                    viewModel.submitDeliveryOrder()
                                    viewModel.navigateTo(CustomerScreen.MainMap)
                                },
                                onBack = {
                                    viewModel.showPackageDetailsSheet = false
                                },
                                onProfileClick = { viewModel.navigateTo(CustomerScreen.Account) },
                                isPlacing = viewModel.isOrderPlacing
                            )
                        }
                    }
                }
            }
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                AndroidView(
                    factory = { mapView },
                    modifier = Modifier.fillMaxSize(),
                    update = { mv: MapView ->
                        mv.getMapAsync { map: MapLibreMap ->
                            if (mapLibreMap == null) {
                                mapLibreMap = map
                                val styleUrl = com.example.famekodriver.core.utils.MapStyleManager.getActiveStyleUrl(context, SessionManager(context))
                                map.setStyle(styleUrl) { style ->
                                    if (hasLocationPermission) {
                                        val locationComponent = map.locationComponent
                                        if (!locationComponent.isLocationComponentActivated) {
                                            locationComponent.activateLocationComponent(LocationComponentActivationOptions.builder(context, style).build())
                                        }
                                        locationComponent.isLocationComponentEnabled = true
                                        locationComponent.renderMode = RenderMode.NORMAL
                                    }

                                    // GPU Optimization: Symbol Layers & Native Clustering for nearby drivers
                                    val geoJsonSource = org.maplibre.android.style.sources.GeoJsonSource(
                                        "drivers-source",
                                        org.maplibre.geojson.FeatureCollection.fromFeatures(emptyList()),
                                        org.maplibre.android.style.sources.GeoJsonOptions()
                                            .withCluster(true)
                                            .withClusterMaxZoom(14)
                                            .withClusterRadius(45)
                                    )
                                    style.addSource(geoJsonSource)

                                    val clusterLayer = org.maplibre.android.style.layers.CircleLayer("cluster-layer", "drivers-source").apply {
                                        setFilter(org.maplibre.android.style.expressions.Expression.has("point_count"))
                                        withProperties(
                                            org.maplibre.android.style.layers.PropertyFactory.circleColor(
                                                org.maplibre.android.style.expressions.Expression.color(0xFF0047AB.toInt())
                                            ),
                                            org.maplibre.android.style.layers.PropertyFactory.circleRadius(18f),
                                            org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth(2f),
                                            org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor(
                                                org.maplibre.android.style.expressions.Expression.color(0xFFFFFFFF.toInt())
                                            )
                                        )
                                    }
                                    style.addLayer(clusterLayer)

                                    val countTextLayer = org.maplibre.android.style.layers.SymbolLayer("cluster-count-layer", "drivers-source").apply {
                                        setFilter(org.maplibre.android.style.expressions.Expression.has("point_count"))
                                        withProperties(
                                            org.maplibre.android.style.layers.PropertyFactory.textField(
                                                org.maplibre.android.style.expressions.Expression.toString(
                                                    org.maplibre.android.style.expressions.Expression.get("point_count")
                                                )
                                            ),
                                            org.maplibre.android.style.layers.PropertyFactory.textSize(12f),
                                            org.maplibre.android.style.layers.PropertyFactory.textColor(
                                                org.maplibre.android.style.expressions.Expression.color(0xFFFFFFFF.toInt())
                                            ),
                                            org.maplibre.android.style.layers.PropertyFactory.textIgnorePlacement(true),
                                            org.maplibre.android.style.layers.PropertyFactory.textAllowOverlap(true)
                                        )
                                    }
                                    style.addLayer(countTextLayer)

                                    val unclusteredSymbolLayer = org.maplibre.android.style.layers.SymbolLayer("drivers-layer", "drivers-source").apply {
                                        setFilter(org.maplibre.android.style.expressions.Expression.not(org.maplibre.android.style.expressions.Expression.has("point_count")))
                                        withProperties(
                                            org.maplibre.android.style.layers.PropertyFactory.iconImage(
                                                org.maplibre.android.style.expressions.Expression.coalesce(
                                                    org.maplibre.android.style.expressions.Expression.get("icon-id"),
                                                    org.maplibre.android.style.expressions.Expression.literal("icon-car")
                                                )
                                            ),
                                            org.maplibre.android.style.layers.PropertyFactory.iconRotate(
                                                org.maplibre.android.style.expressions.Expression.get("bearing")
                                            ),
                                            org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap(true),
                                            org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement(true)
                                        )
                                    }
                                    style.addLayer(unclusteredSymbolLayer)
                                }
                                map.addOnMapClickListener { focusManager.clearFocus(); false }
                            }
                        }
                    }
                )

                if (viewModel.isFullscreenMap) {
                    NavigationOverlay(instruction = viewModel.currentInstruction, currentLatLng = viewModel.currentLatLng, distanceKm = viewModel.distanceKm, durationMin = viewModel.durationMin, onExit = { viewModel.isFullscreenMap = false; viewModel.polylinePoints = emptyList() })
                }

                val status = viewModel.orderStatusData?.status
                val isTerminalStatus = status == "CANCELLED" || status == "DELIVERED"
                val hasActiveOrder = viewModel.currentOrderId != null && viewModel.orderStatusData != null && !isTerminalStatus

                if (!hasActiveOrder && !viewModel.isFullscreenMap) {
                    Column(modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp, start = 16.dp, end = 16.dp)) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .clickable { 
                                    viewModel.navigateTo(CustomerScreen.RouteSelection) 
                                },
                            shape = RoundedCornerShape(20.dp),
                            color = Color.White,
                            shadowElevation = 8.dp,
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                IconButton(onClick = { viewModel.navigateTo(CustomerScreen.Account) }) {
                                    Icon(Icons.Default.Menu, null, tint = Color.DarkGray, modifier = Modifier.size(22.dp))
                                }
                                
                                Spacer(modifier = Modifier.width(4.dp))
                                
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(Color(0xFF10B981), CircleShape)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                
                                val startLabel = if (viewModel.activeServiceMode == ServiceType.RENTAL) viewModel.rentalPickupLocation.ifEmpty { viewModel.pickupLocation } else viewModel.pickupLocation
                                Text(
                                    text = if (viewModel.dropOffLocation.isNotEmpty() && startLabel.isNotEmpty()) {
                                        "${startLabel.split(",").first()} → ${viewModel.dropOffLocation.split(",").first()}"
                                    } else {
                                        "Where to?"
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Color(0xFF0F172A),
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Surface(
                                    onClick = onScheduleClick,
                                    shape = RoundedCornerShape(20.dp),
                                    color = Color(0xFFF1F5F9),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp)
                                    ) {
                                        Icon(Icons.Default.Schedule, null, tint = Color.DarkGray, modifier = Modifier.size(13.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Now", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))
                                        Icon(Icons.Default.KeyboardArrowDown, null, tint = Color.Gray, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                if (!viewModel.isFullscreenMap && !viewModel.isMapPickerActive && (currentSheetState == CustomerSheetState.IDLE || currentSheetState == CustomerSheetState.LANDING || currentSheetState == CustomerSheetState.SELECTING_SERVICE || currentSheetState == CustomerSheetState.PICKING_ADDRESS)) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(bottom = if (showBottomBar) 250.dp else 140.dp, end = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FloatingActionButton(
                            onClick = { 
                                hasLocationPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                if (hasLocationPermission) { 
                                    fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).addOnSuccessListener { loc -> 
                                        loc?.let { mapLibreMap?.animateCamera(CameraUpdateFactory.newCameraPosition(org.maplibre.android.camera.CameraPosition.Builder().target(LatLng(it.latitude, it.longitude)).zoom(15.0).build()), 1000) } 
                                    } 
                                } 
                            }, 
                            containerColor = Color.White, 
                            contentColor = Color(0xFF0F172A), 
                            shape = CircleShape, 
                            modifier = Modifier.size(48.dp),
                            elevation = FloatingActionButtonDefaults.elevation(4.dp)
                        ) { 
                            Icon(Icons.Default.MyLocation, null, modifier = Modifier.size(20.dp)) 
                        }

                        FloatingActionButton(
                            onClick = { viewModel.navigateTo(CustomerScreen.Safety) }, 
                            containerColor = Color.White, 
                            contentColor = Color(0xFF059669), 
                            shape = CircleShape, 
                            modifier = Modifier.size(48.dp),
                            elevation = FloatingActionButtonDefaults.elevation(4.dp)
                        ) { 
                            Icon(Icons.Default.VerifiedUser, null, modifier = Modifier.size(20.dp)) 
                        }
                    }
                }
                
                if (viewModel.isMapPickerActive) {
                    com.example.famekodriver.customer.ui.components.MapPickerOverlay(
                        viewModel = viewModel,
                        isCameraMoving = isMapPickerCameraMoving,
                        onRecenter = {
                            val gps = validCustomerGps
                            if (gps != null && mapLibreMap != null) {
                                mapLibreMap?.animateCamera(CameraUpdateFactory.newLatLngZoom(gps, 16.0), 800)
                                viewModel.onMapPickerCameraMoved(gps.latitude, gps.longitude)
                            }
                        },
                        onBack = {
                            viewModel.closeMapPicker()
                        }
                    )
                }

                if (currentSheetState == CustomerSheetState.SEARCHING_FOR_DRIVER) { RadarPulseAnimation(centerOffset = radarScreenOffset) }

                if (viewModel.showRatingDialog) { RatingDialog(driverName = viewModel.ratingDriverName ?: "Your Driver", driverProfilePic = viewModel.ratingDriverPic, onRate = { rating, comment -> viewModel.submitRating(rating, comment) }, onDismiss = { viewModel.showRatingDialog = false }) }
                if (viewModel.showTripSummary) { TripSummaryDialog(fare = viewModel.finalFare, onRate = { viewModel.showTripSummary = false; viewModel.showRatingDialog = true }, onDismiss = { viewModel.showTripSummary = false }) }

                if (viewModel.showCancelConfirmation) {
                    var selectedReason by remember { mutableStateOf("") }; val reasons = listOf("Driver is too far away", "Wait time is too long", "Changed my mind", "Order placed by mistake", "Incorrect pickup location", "Driver asked me to cancel", "Other")
                    AlertDialog(onDismissRequest = { viewModel.showCancelConfirmation = false }, title = { Text("Cancel Ride?", fontWeight = FontWeight.Bold) }, text = { Column { Text("Please tell us why you're cancelling:"); Spacer(Modifier.height(12.dp)); reasons.forEach { reason -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { selectedReason = reason }.padding(vertical = 4.dp)) { RadioButton(selected = selectedReason == reason, onClick = { selectedReason = reason }, colors = RadioButtonDefaults.colors(selectedColor = BoltGreen)); Text(text = reason, modifier = Modifier.padding(start = 8.dp)) } } } }, confirmButton = { Button(onClick = { viewModel.showCancelConfirmation = false; viewModel.cancelOrder(selectedReason.ifEmpty { "Not specified" }) }, enabled = selectedReason.isNotEmpty(), colors = ButtonDefaults.buttonColors(containerColor = Color.Red)) { Text("Confirm Cancellation") } }, dismissButton = { TextButton(onClick = { viewModel.showCancelConfirmation = false }) { Text("No, Keep Ride") } }, shape = RoundedCornerShape(24.dp), containerColor = Color.White)
                }

                viewModel.showRegionalError?.let { error -> AlertDialog(onDismissRequest = { viewModel.showRegionalError = null }, title = { Text("Service Unavailable") }, text = { Text(error) }, confirmButton = { Button(onClick = { viewModel.showRegionalError = null }) { Text("OK") } }, shape = RoundedCornerShape(24.dp)) }
            }
        }
    }

@Composable
fun BottomNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.65f)
        )
    }
}