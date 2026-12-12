package com.example.famekodriver.customer

import android.content.Context
import android.util.Log
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.famekodriver.core.data.SessionManager
import com.example.famekodriver.core.data.repository.*
import com.example.famekodriver.core.domain.model.*
import com.example.famekodriver.core.utils.LocationUtils
import com.example.famekodriver.core.utils.RegionUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.maplibre.android.geometry.LatLng
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class CustomerMapViewModel(
    private val repository: DriverRepository,
    private val orderRepository: OrderRepository,
    private val rentalRepository: RentalRepository,
    private val userRepository: UserRepository,
    private val sessionManager: SessionManager,
    private val savedPlaceRepository: SavedPlaceRepository,
) : ViewModel() {

    sealed class SavedPlacesUiState {
        object Loading : SavedPlacesUiState()
        data class Success(val places: List<SavedPlace>) : SavedPlacesUiState()
        data class Error(val message: String) : SavedPlacesUiState()
    }

    data class DynamicDestinationItem(
        val id: String,
        val title: String,
        val location: LocationSuggestion,
        val subtitle: String,
        val iconType: String,
        val etaMin: Int?,
        val estimatedFare: Double?
    )

    var dynamicDestinations by mutableStateOf<List<DynamicDestinationItem>>(emptyList())
        private set

    // --- Screen State ---
    private val _screenStack = mutableStateListOf<CustomerScreen>(CustomerScreen.Landing)
    val currentScreen: CustomerScreen get() = _screenStack.lastOrNull() ?: CustomerScreen.Landing

    fun navigateTo(screen: CustomerScreen) {
        if (currentScreen != screen) {
            // Avoid pushing duplicate base screens to maintain clean history
            if (screen == CustomerScreen.Landing || screen == CustomerScreen.MainMap) {
                _screenStack.clear()
            }
            _screenStack.add(screen)
        }
    }

    fun navigateBack(): Boolean {
        if (showCancelConfirmation) {
            showCancelConfirmation = false
            return true
        }
        if (showPackageDetailsSheet) {
            showPackageDetailsSheet = false
            return true
        }
        if (showRatingDialog) {
            showRatingDialog = false
            return true
        }
        if (showTripSummary) {
            showTripSummary = false
            return true
        }

        // Special logic for MainMap search mode
        if (currentScreen is CustomerScreen.MainMap) {
            if (isFullscreenMap) {
                isFullscreenMap = false
                polylinePoints = emptyList()
                return true
            }
            if (isSearchMode) {
                isSearchMode = false
                return true
            }
            if (polylinePoints.isNotEmpty()) {
                resetSearch()
                return true
            }
        }

        if (_screenStack.size > 1) {
            _screenStack.removeAt(_screenStack.size - 1)
            return true
        }
        return false
    }

    // --- Map & Location State ---
    var drivers by mutableStateOf<List<DriverLocation>>(emptyList())
        private set
    
    var pickupLocation by mutableStateOf("")
    var dropOffLocation by mutableStateOf("")
    var pickupLat by mutableStateOf<Double?>(null)
    var pickupLng by mutableStateOf<Double?>(null)
    var dropOffLat by mutableStateOf<Double?>(null)
    var dropOffLng by mutableStateOf<Double?>(null)
    var currentLatLng by mutableStateOf<LatLng?>(null)
    var stops by mutableStateOf<List<String>>(emptyList())
    var stopPoints by mutableStateOf<Map<Int, LatLng>>(emptyMap())

    // --- Rental Specific State ---
    var activeRental by mutableStateOf<Map<String, Any>?>(null)
    var rentalRates by mutableStateOf<List<Map<String, Any>>>(emptyList())
    var rentalPickupLocation by mutableStateOf("")
    var rentalPickupLat by mutableStateOf<Double?>(null)
    var rentalPickupLng by mutableStateOf<Double?>(null)

    // --- Ride & Pricing State ---
    var polylinePoints by mutableStateOf<List<LatLng>>(emptyList())
    var instructions by mutableStateOf<List<RouteInstruction>>(emptyList())
    var currentInstruction by mutableStateOf<RouteInstruction?>(null)
    var isLoading by mutableStateOf(false)
    var estimatedFare by mutableStateOf<Double?>(null)
    var rideEstimates by mutableStateOf<List<RideEstimateResponse>>(emptyList())
    var distanceKm by mutableDoubleStateOf(0.0)
    var durationMin by mutableDoubleStateOf(0.0)
    var pickupEtaMin by mutableStateOf<Double?>(null)
    var isOrderPlacing by mutableStateOf(false)
    var selectedVehicleType by mutableStateOf("Economy")
    var discountRate by mutableIntStateOf(0)
    var milestoneProgress by mutableStateOf<com.example.famekodriver.core.domain.model.MilestoneProgressResponse?>(null)
        private set
    var pricingConfig by mutableStateOf<PricingConfig?>(null)
    var scheduledRideTime by mutableStateOf<String?>(null)
        private set

    val isDemandPricingActive: Boolean
        get() {
            val estimates = rideEstimates
            val config = pricingConfig
            val peakMult = config?.peakMultiplier ?: 1.0
            
            if (estimates.isEmpty() || peakMult <= 1.0) {
                return false
            }

            val selected = estimates.find { it.serviceId.equals(selectedVehicleType, ignoreCase = true) }
                ?: estimates.firstOrNull()

            return selected?.let { 
                it.isDemandSurgeApplied && it.fare > (it.baseFareWithoutSurge + 0.01)
            } ?: false
        }

    // --- Order & Call State ---
    var currentOrderId by mutableStateOf<Int?>(sessionManager.getActiveOrderId().let { if (it > 0) it else null })
    var orderStatusData by mutableStateOf<OrderStatusResponse?>(null)
    var incomingCall by mutableStateOf<FamekoEvent.IncomingCall?>(null)
    var ongoingCall by mutableStateOf<FamekoEvent.IncomingCall?>(null)
    
    var activeServiceMode by mutableStateOf(ServiceType.RIDE_HAILING)
    var isServiceModeSelected by mutableStateOf(true)
    var isSearchMode by mutableStateOf(false)
    var isFullscreenMap by mutableStateOf(false)
    var customerProfile by mutableStateOf<Map<String, Any>?>(null)

    // --- Map Location Picker State ---
    enum class MapPickerTarget {
        PICKUP,
        DROPOFF,
        STOP
    }

    var isMapPickerActive by mutableStateOf(false)
    var mapPickerTarget by mutableStateOf(MapPickerTarget.PICKUP)
    var mapPickerAddress by mutableStateOf("")
    var mapPickerLat by mutableStateOf<Double?>(null)
    var mapPickerLng by mutableStateOf<Double?>(null)
    var isReverseGeocodingMapPicker by mutableStateOf(false)
    private var mapPickerReverseGeocodeJob: Job? = null

    // --- Package Delivery State & Step Machine ---
    enum class DeliveryBookingStep {
        DELIVERY_SERVICE_SELECTED,
        DELIVERY_INTENT_SELECTED,
        ROUTE_SELECTION,
        VEHICLE_AND_PRICING_SELECTION,
        RECIPIENT_CONTACT_AND_PACKAGE_OPTIONS,
        DELIVERY_REVIEW,
        ORDER_SUBMISSION_AND_DRIVER_MATCHING
    }

    var deliveryStep by mutableStateOf(DeliveryBookingStep.DELIVERY_SERVICE_SELECTED)
    var isSendingPackage by mutableStateOf(true)
    var packageStage by mutableIntStateOf(1)
    var packageCategory by mutableStateOf("Send Motorbike")
    var packageWeightSize by mutableStateOf("≤ 5kg")
    var isFragile by mutableStateOf(false)
    var recipientName by mutableStateOf("")
    var recipientPhone by mutableStateOf("")
    var packageNotes by mutableStateOf("")
    var notifyRecipientSmsWhatsapp by mutableStateOf(true)
    var isOtpRequired by mutableStateOf(true)
    var ghanaPostGpsMatch by mutableStateOf("")
    var selectedPaymentMethod by mutableStateOf("Cash")
    var showPackageDetailsSheet by mutableStateOf(false)

    fun selectDeliveryIntent(isSending: Boolean) {
        isSendingPackage = isSending
        deliveryStep = DeliveryBookingStep.ROUTE_SELECTION
        showPackageDetailsSheet = false
        isSearchMode = true
        navigateTo(CustomerScreen.RouteSelection)
    }

    fun advanceToRecipientContacts() {
        if (selectedVehicleType.isNotBlank()) {
            deliveryStep = DeliveryBookingStep.RECIPIENT_CONTACT_AND_PACKAGE_OPTIONS
            packageStage = 4
            showPackageDetailsSheet = true
        }
    }

    fun advanceToDeliveryReview() {
        if (recipientName.trim().isNotBlank() && recipientPhone.trim().isNotBlank()) {
            deliveryStep = DeliveryBookingStep.DELIVERY_REVIEW
            packageStage = 5
            showPackageDetailsSheet = true
        }
    }

    fun submitDeliveryOrder() {
        deliveryStep = DeliveryBookingStep.ORDER_SUBMISSION_AND_DRIVER_MATCHING
        showPackageDetailsSheet = false
        confirmOrder()
    }
    
    val savedPlaces: StateFlow<List<SavedPlace>> = savedPlaceRepository.savedPlaces
    private val _savedPlacesUiState = MutableStateFlow<SavedPlacesUiState>(SavedPlacesUiState.Loading)
    val savedPlacesUiState: StateFlow<SavedPlacesUiState> = _savedPlacesUiState.asStateFlow()

    var recentPlaces by mutableStateOf<List<LocationSuggestion>>(emptyList())
    var selectedTab by mutableIntStateOf(0) // 0 for Recent, 1 for Saved

    // --- Rating State ---
    var showRatingDialog by mutableStateOf(false)
    var showTripSummary by mutableStateOf(false)
    var finalFare by mutableDoubleStateOf(0.0)
    var ratingDriverId by mutableStateOf<String?>(null)
    var ratingDriverName by mutableStateOf<String?>(null)
    var ratingDriverPic by mutableStateOf<String?>(null)
    var ratingOrderId by mutableStateOf<Int?>(null)

    // --- Suggestions ---
    var pickupSuggestions by mutableStateOf<List<LocationSuggestion>>(emptyList())
    var dropOffSuggestions by mutableStateOf<List<LocationSuggestion>>(emptyList())
    var stopSuggestions by mutableStateOf<List<LocationSuggestion>>(emptyList())
    
    var focusedStopIndex by mutableIntStateOf(-1)
    
    var currentRegion by mutableStateOf<String?>(null)
    var showRegionalError by mutableStateOf<String?>(null)
    
    var notifications by mutableStateOf<List<FamekoEvent.NotificationReceived>>(emptyList())
    var lastTriggeredNotificationId by mutableIntStateOf(-1)
    var isTimedOut by mutableStateOf(false)
    var retryAttempt by mutableIntStateOf(0)
    var maxRetryAttempts by mutableIntStateOf(3)
    var searchRadiusKm by mutableDoubleStateOf(3.0)
    var searchMessage by mutableStateOf("Connecting you to the nearest available Fameko")
    var showCancelConfirmation by mutableStateOf(false)
    
    var isTermsAccepted by mutableStateOf(true)

    private var pollingJob: Job? = null
    private var rentalPollingJob: Job? = null
    private var pickupSearchJob: Job? = null
    private var dropOffSearchJob: Job? = null
    private var routeJob: Job? = null
    private var lastRouteCalcLatLng: LatLng? = null
    private var pricingEstimatesJob: Job? = null
    private var lastEstimatesLat: Double? = null
    private var lastEstimatesLng: Double? = null
    private var lastEstimatesDropLat: Double? = null
    private var lastEstimatesDropLng: Double? = null
    private var lastEstimatesDist: Double? = null
    private var lastEstimatesDur: Double? = null
    private var lastEstimatesCustomerId: String? = null

    init {
        loadInitialData()
        loadCustomerProfile()
        fetchNotifications()
        startWebSocket()
        startPricingPolling()
        startActiveRentalPolling()
    }

    private fun loadCustomerProfile() {
        viewModelScope.launch {
            val customerId = sessionManager.getCustomerId() ?: return@launch
            userRepository.getCustomerProfile(customerId).onSuccess { profile ->
                if (profile["success"] == true) {
                    customerProfile = profile
                }
            }
        }
    }

    fun updateProfile(name: String, email: String, phone: String, address: String, region: String, profilePic: java.io.File? = null, onResult: (Boolean, String?) -> Unit) {
        val customerId = sessionManager.getCustomerId() ?: return
        viewModelScope.launch {
            userRepository.updateCustomerProfile(customerId, name, email, phone, address, region, profilePic)
                .onSuccess {
                    if (it.success) {
                        loadCustomerProfile()
                        onResult(true, it.message)
                    } else {
                        onResult(false, it.message)
                    }
                }
                .onFailure {
                    onResult(false, it.message ?: "Network error")
                }
        }
    }

    private fun startPricingPolling() {
        viewModelScope.launch {
            while (true) {
                if (estimatedFare != null && currentOrderId == null) {
                    orderRepository.getPricingConfig().onSuccess { newConfig ->
                        if (newConfig != pricingConfig) {
                            pricingConfig = newConfig
                            updateEstimatedFare(forceRefresh = true)
                        }
                    }
                }
                delay(10.seconds)
            }
        }
    }

    fun fetchSavedPlaces() {
        viewModelScope.launch {
            val customerId = sessionManager.getCustomerId() ?: run {
                _savedPlacesUiState.value = SavedPlacesUiState.Success(savedPlaces.value)
                return@launch
            }
            _savedPlacesUiState.value = SavedPlacesUiState.Loading
            savedPlaceRepository.fetchSavedPlaces(customerId)
                .onSuccess {
                    _savedPlacesUiState.value = SavedPlacesUiState.Success(savedPlaces.value)
                }
                .onFailure { _savedPlacesUiState.value = SavedPlacesUiState.Error(it.message ?: "Unknown error") }
        }
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            val customerId = sessionManager.getCustomerId() ?: "1"
            val customerIdInt = customerId.removePrefix("DRIVER:").removePrefix("OWNER:").toIntOrNull() ?: 1
            
            // Listen to local changes
            viewModelScope.launch {
                savedPlaceRepository.savedPlaces.collect { places ->
                    _savedPlacesUiState.value = SavedPlacesUiState.Success(places)
                }
            }

            fetchSavedPlaces()
            
            // Check terms acceptance
            val acceptedVersion = sessionManager.getAcceptedTermsVersion()
            if (acceptedVersion != TermsConstants.CURRENT_TERMS_VERSION) {
                isTermsAccepted = false
            }

            orderRepository.getPricingConfig().onSuccess { 
                pricingConfig = it 
                refreshDynamicDestinations()
            }
            orderRepository.getDiscountRate(customerId).onSuccess { discountRate = it }
            orderRepository.getMilestoneProgress(customerId).onSuccess { milestoneProgress = it }
            rentalRepository.getRentalRates().onSuccess { rentalRates = it }

            // Restore active rental from backend
            rentalRepository.getActiveRental(customerIdInt).onSuccess { 
                updateActiveRentalState(it)
                if (it != null) {
                    navigateTo(CustomerScreen.MainMap)
                }
            }
            
            orderRepository.getCustomerTrips(customerId).onSuccess { trips ->
                recentPlaces = trips.mapNotNull { trip ->
                    val dropOffLabel = trip["dropoff"]?.toString()
                    val lat = trip["dropoff_lat"]?.toString()
                    val lon = trip["dropoff_lng"]?.toString()
                    if (dropOffLabel != null && lat != null && lon != null) {
                        LocationSuggestion(displayName = dropOffLabel, latitude = lat, longitude = lon, type = "recent")
                    } else null
                }.distinctBy { it.displayName }.take(5)
                refreshDynamicDestinations()
            }

            checkActiveOrder()
            refreshDynamicDestinations()
        }
    }

    fun refreshDynamicDestinations() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.Default) {
            val startLat = currentLatLng?.latitude ?: pickupLat ?: 5.6037
            val startLng = currentLatLng?.longitude ?: pickupLng ?: -0.1870

            val defaultAccraSpots = listOf(
                LocationSuggestion("Kotoka Int. Airport (ACC), Accra", "5.6037", "-0.1870", "Kotoka Int. Airport (ACC)", "recent"),
                LocationSuggestion("Accra Mall, Spintex Rd, Accra", "5.6225", "-0.1772", "Accra Mall", "recent"),
                LocationSuggestion("Achimota Retail Centre, Accra", "5.6220", "-0.2240", "Achimota Retail Centre", "recent"),
                LocationSuggestion("Korle Bu Teaching Hospital, Accra", "5.5380", "-0.2260", "Korle Bu Hospital", "recent"),
                LocationSuggestion("Circle Kwame Nkrumah Interchange, Accra", "5.5580", "-0.2070", "Circle Interchange", "recent"),
                LocationSuggestion("Lapaz Station, Accra", "5.6088", "-0.2325", "Lapaz Station", "recent"),
                LocationSuggestion("Osu Oxford Street, Accra", "5.5560", "-0.1830", "Osu Oxford Street", "recent"),
                LocationSuggestion("Kaneshie Market, Accra", "5.5601", "-0.2335", "Kaneshie Market", "recent"),
                LocationSuggestion("Spintex Road, Accra", "5.6300", "-0.1300", "Spintex Road", "recent"),
                LocationSuggestion("East Legon, Accra", "5.6358", "-0.1601", "East Legon", "recent")
            )

            val savedSuggestions = savedPlaces.value.mapNotNull { place ->
                val lat = place.latitude ?: return@mapNotNull null
                val lng = place.longitude ?: return@mapNotNull null
                LocationSuggestion(
                    displayName = place.address,
                    latitude = lat.toString(),
                    longitude = lng.toString(),
                    name = place.label,
                    type = "saved"
                )
            }

            val allCandidates = (savedSuggestions + recentPlaces + defaultAccraSpots)
                .distinctBy { it.displayName }

            val config = pricingConfig
            val baseFare = config?.baseFare ?: 5.0
            val perKmRate = config?.perKmRate ?: 2.0
            val perMinRate = config?.perMinuteRate ?: 0.5
            val minFare = config?.minFare ?: 10.0
            val peakMult = config?.peakMultiplier ?: 1.0

            val items = allCandidates.mapNotNull { loc ->
                val dLat = loc.latitude.toDoubleOrNull() ?: return@mapNotNull null
                val dLng = loc.longitude.toDoubleOrNull() ?: return@mapNotNull null
                if (dLat == 0.0 || dLng == 0.0) return@mapNotNull null

                val distKm = LocationUtils.calculateDistance(startLat, startLng, dLat, dLng) / 1000.0
                val eta = (distKm * 2.2).coerceAtLeast(3.0).toInt()
                val rawFare = (baseFare + (distKm * perKmRate) + (eta * perMinRate)) * peakMult
                val calculatedFare = rawFare.coerceAtLeast(minFare)

                val title = loc.name ?: loc.displayName.split(",").firstOrNull() ?: loc.displayName
                val isAirport = title.contains("Airport", true) || loc.displayName.contains("Airport", true)
                val isMall = title.contains("Mall", true) || title.contains("Centre", true)
                val isHospital = title.contains("Hospital", true) || title.contains("Clinic", true)
                val isTransport = title.contains("Station", true) || title.contains("Interchange", true) || title.contains("Market", true)
                val isSavedHome = loc.name?.equals("Home", true) == true
                val isSavedWork = loc.name?.equals("Work", true) == true

                val iconType = when {
                    isAirport -> "AIRPORT"
                    isMall -> "MALL"
                    isHospital -> "HOSPITAL"
                    isTransport -> "TRANSPORT"
                    isSavedHome -> "SAVED_HOME"
                    isSavedWork -> "SAVED_WORK"
                    else -> "LOCATION"
                }

                val subtitle = when {
                    isAirport -> "Fast pickup • ~$eta mins away • ✈️ Includes Toll"
                    isSavedHome -> "Saved Home • ~$eta mins away"
                    isSavedWork -> "Saved Work • ~$eta mins away"
                    else -> "Fast pickup • ~$eta mins away"
                }

                DynamicDestinationItem(
                    id = loc.displayName,
                    title = title,
                    location = loc,
                    subtitle = subtitle,
                    iconType = iconType,
                    etaMin = eta,
                    estimatedFare = calculatedFare
                )
            }.sortedBy { it.etaMin ?: 999 }.take(8)

            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                dynamicDestinations = items
            }
        }
    }

    fun checkActiveOrder() {
        val customerId = sessionManager.getCustomerId() ?: return
        viewModelScope.launch {
            orderRepository.getActiveOrder(customerId).onSuccess { response ->
                if (response?.success == true && response.status != "DELIVERED" && response.status != "CANCELLED") {
                    val orderId = response.orderId
                    if (orderId != null) {
                        currentOrderId = orderId
                        orderStatusData = response
                        sessionManager.setActiveOrderId(orderId)
                        
                        // Restore locations for map reconstruction
                        response.pickupLocation?.let { pickupLocation = it }
                        response.pickupLat?.let { pickupLat = it }
                        response.pickupLng?.let { pickupLng = it }
                        response.dropOffLocation?.let { dropOffLocation = it }
                        response.dropOffLat?.let { dropOffLat = it }
                        response.dropOffLng?.let { dropOffLng = it }
                        
                        if (pickupLat != null && dropOffLat != null) {
                            calculateRoute()
                        }

                        navigateTo(CustomerScreen.MainMap)
                        startStatusPolling(orderId)
                    }
                } else if (currentOrderId != null && (response?.status == "DELIVERED" || response?.status == "CANCELLED")) {
                    clearActiveOrder()
                }
            }
        }
    }

    private fun startStatusPolling(orderId: Int) {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (true) {
                delay(5.seconds) // Poll every 5 seconds as fallback
                orderRepository.getOrderStatus(orderId).onSuccess { response ->
                    orderStatusData = response
                    if (response.status == "DELIVERED") {
                        ratingDriverId = response.driverId
                        ratingDriverName = response.driverName ?: "Your Driver"
                        ratingDriverPic = response.driverProfilePic
                        ratingOrderId = orderId
                        finalFare = response.fare ?: 0.0
                        showTripSummary = true
                        clearActiveOrder()
                        resetSearch()
                    } else if (response.status == "CANCELLED") {
                        clearActiveOrder()
                    }
                }
            }
        }
    }

    private fun startWebSocket() {
        val customerId = sessionManager.getCustomerId() ?: "1"
        repository.startWebSocket("CUSTOMER_$customerId")
        viewModelScope.launch {
            repository.events.collect { event ->
                handleEvent(event)
            }
        }
    }

    private fun handleEvent(event: FamekoEvent) {
        when (event) {
            is FamekoEvent.IncomingCall -> incomingCall = event
            is FamekoEvent.CallAccepted -> {
                val currentPending = ongoingCall
                ongoingCall = if (currentPending != null && currentPending.callId == "pending") {
                    currentPending.copy(callId = event.callId)
                } else {
                    FamekoEvent.IncomingCall(event.callId, "Driver")
                }
                incomingCall = null
            }
            is FamekoEvent.CallEnded, is FamekoEvent.CallRejected -> {
                incomingCall = null
                ongoingCall = null
            }
            is FamekoEvent.OrderAccepted -> {
                viewModelScope.launch {
                    orderRepository.getOrderStatus(event.orderId).onSuccess { response ->
                        orderStatusData = response
                        currentOrderId = event.orderId
                        sessionManager.setActiveOrderId(event.orderId)
                        startStatusPolling(event.orderId)
                    }
                }
            }
            is FamekoEvent.DeliveryStatusChanged, is FamekoEvent.OrderStatusUpdate -> {
                val eventFare = when (event) {
                    is FamekoEvent.DeliveryStatusChanged -> event.fare
                    is FamekoEvent.OrderStatusUpdate -> event.fare
                    else -> null
                }
                val id = currentOrderId ?: (event as? FamekoEvent.OrderStatusUpdate)?.orderId
                if (id != null) {
                    viewModelScope.launch {
                        orderRepository.getOrderStatus(id).onSuccess { response ->
                            orderStatusData = response
                            if (response.status == "DELIVERED") {
                                ratingDriverId = response.driverId
                                ratingDriverName = response.driverName ?: "Your Driver"
                                ratingDriverPic = response.driverProfilePic
                                ratingOrderId = id
                                finalFare = eventFare ?: response.fare ?: 0.0
                                showTripSummary = true
                                clearActiveOrder()
                                resetSearch()
                            } else if (response.status == "CANCELLED") {
                                if (!isTimedOut) {
                                    clearActiveOrder()
                                } else {
                                    // If timed out, we stop polling but keep isTimedOut true to show the screen
                                    pollingJob?.cancel()
                                    currentOrderId = null
                                    sessionManager.clearActiveOrderId()
                                }
                            } else {
                                startStatusPolling(id)
                            }
                        }
                    }
                }
            }
            is FamekoEvent.DriverLocationUpdate -> {
                val status = orderStatusData
                if (status != null && status.status != "DELIVERED" && status.status != "CANCELLED") {
                    orderStatusData = status.copy(
                        driverId = event.driverId,
                        driverLat = event.lat,
                        driverLng = event.lng,
                        driverBearing = event.bearing
                    )
                    calculateRouteForActiveTrip(event.lat, event.lng, status.status)
                }
            }
            is FamekoEvent.NotificationReceived -> {
                notifications = (listOf(event) + notifications).take(50)
                if (event.type == "ORDER_TIMEOUT") {
                    isTimedOut = true
                    retryAttempt = 0
                }
            }
            is FamekoEvent.PricingUpdated -> {
                val currentVer = pricingConfig?.version ?: 0
                if (event.version > currentVer) {
                    Log.d("PricingSync", "Real-time pricing event received: v${event.version} (current v$currentVer)")
                    if (event.config != null) {
                        pricingConfig = event.config
                        updateEstimatedFare(forceRefresh = true)
                    } else {
                        viewModelScope.launch {
                            orderRepository.getPricingConfig().onSuccess { newConfig ->
                                if (newConfig.version > (pricingConfig?.version ?: 0)) {
                                    pricingConfig = newConfig
                                    updateEstimatedFare(forceRefresh = true)
                                }
                            }
                        }
                    }
                } else {
                    Log.d("PricingSync", "Ignoring duplicate or outdated pricing version v${event.version} <= v$currentVer")
                }
            }
            is FamekoEvent.NearbyDriversUpdate -> {
                if (currentOrderId == null || orderStatusData?.status == "PENDING") {
                    drivers = event.drivers.distinctBy { it.id }
                }
            }
            // Using a generic handle for extra data from backend
            else -> {
                if (event is FamekoEvent.Unknown) {
                    val type = event.type
                    if (type == "ORDER_RETRY") {
                        retryAttempt = (event.data["attempt"] as? Double)?.toInt() ?: 0
                        maxRetryAttempts = (event.data["maxAttempts"] as? Double)?.toInt() ?: 3
                        searchRadiusKm = (event.data["radius"] as? Double) ?: searchRadiusKm
                        searchMessage = event.data["message"]?.toString() ?: searchMessage
                    } else if (type == "RENTAL_STATUS_UPDATED") {
                        refreshActiveRental()
                    }
                }
            }
        }
    }

    fun clearActiveOrder() {
        pollingJob?.cancel()
        currentOrderId = null
        sessionManager.clearActiveOrderId()
        orderStatusData = null
        scheduledRideTime = null
        isTimedOut = false
        isOrderPlacing = false
        isSearchMode = false
        
        val status = orderStatusData?.status
        if (status == "CANCELLED" || status == "DELIVERED") {
            orderStatusData = null
            currentOrderId = null
            sessionManager.clearActiveOrderId()
        }

        packageCategory = "Document"
        packageWeightSize = "Small"
        isFragile = false
        recipientName = ""
        recipientPhone = ""
        packageNotes = ""
        showPackageDetailsSheet = false
    }

    fun resetSearch() {
        pickupLocation = ""
        pickupLat = null
        pickupLng = null
        dropOffLocation = ""
        dropOffLat = null
        dropOffLng = null
        polylinePoints = emptyList()
        estimatedFare = null
        rideEstimates = emptyList()
        isSearchMode = false
        rentalPickupLocation = ""
        rentalPickupLat = null
        rentalPickupLng = null
        isOrderPlacing = false
        lastEstimatesLat = null
        lastEstimatesLng = null
        lastEstimatesDropLat = null
        lastEstimatesDropLng = null
        lastEstimatesDist = null
        lastEstimatesDur = null
        lastEstimatesCustomerId = null
        pricingEstimatesJob?.cancel()
        
        val status = orderStatusData?.status
        if (status == "CANCELLED" || status == "DELIVERED") {
            orderStatusData = null
            currentOrderId = null
            sessionManager.clearActiveOrderId()
        }

        packageCategory = "Document"
        packageWeightSize = "Small"
        isFragile = false
        recipientName = ""
        recipientPhone = ""
        packageNotes = ""
        showPackageDetailsSheet = false
    }

    fun clearDestination() {
        dropOffLocation = ""
        dropOffLat = null
        dropOffLng = null
        stops = emptyList()
        stopPoints = emptyMap()
        polylinePoints = emptyList()
        estimatedFare = null
        isFullscreenMap = false
        
        val rental = activeRental
        if (rental != null) {
            val id = (rental["id"] as? Number)?.toInt() ?: 0
            viewModelScope.launch {
                rentalRepository.updateRentalDestination(id, "", 0.0, 0.0, null).onSuccess {
                    refreshActiveRental()
                }
            }
        }
    }

    fun openMapPicker(target: MapPickerTarget = MapPickerTarget.PICKUP) {
        mapPickerTarget = target
        val initialLat = when (target) {
            MapPickerTarget.PICKUP -> pickupLat ?: currentLatLng?.latitude
            MapPickerTarget.DROPOFF -> dropOffLat ?: currentLatLng?.latitude
            MapPickerTarget.STOP -> stopPoints[focusedStopIndex]?.latitude ?: currentLatLng?.latitude
        }
        val initialLng = when (target) {
            MapPickerTarget.PICKUP -> pickupLng ?: currentLatLng?.longitude
            MapPickerTarget.DROPOFF -> dropOffLng ?: currentLatLng?.longitude
            MapPickerTarget.STOP -> stopPoints[focusedStopIndex]?.longitude ?: currentLatLng?.longitude
        }

        mapPickerLat = initialLat
        mapPickerLng = initialLng
        isMapPickerActive = true
        isSearchMode = false
        navigateTo(CustomerScreen.MainMap)

        initialLat?.let { lat ->
            initialLng?.let { lng ->
                onMapPickerCameraMoved(lat, lng)
            }
        }
    }

    fun closeMapPicker() {
        isMapPickerActive = false
        if (pickupLat == null || dropOffLat == null) {
            navigateTo(CustomerScreen.RouteSelection)
        } else {
            navigateTo(CustomerScreen.MainMap)
        }
    }

    fun onMapPickerCameraMoved(lat: Double, lng: Double) {
        mapPickerLat = lat
        mapPickerLng = lng
        isReverseGeocodingMapPicker = true
        mapPickerReverseGeocodeJob?.cancel()
        mapPickerReverseGeocodeJob = viewModelScope.launch {
            delay(350)
            repository.reverseGeocode(lat, lng)
                .onSuccess { suggestion ->
                    val resolved = suggestion.displayName.ifBlank {
                        suggestion.name ?: "Selected location – %.4f, %.4f".format(Locale.US, lat, lng)
                    }
                    mapPickerAddress = resolved
                    isReverseGeocodingMapPicker = false
                }
                .onFailure {
                    mapPickerAddress = "Selected location – %.4f, %.4f".format(Locale.US, lat, lng)
                    isReverseGeocodingMapPicker = false
                }
        }
    }

    fun confirmMapPickerLocation() {
        val lat = mapPickerLat ?: return
        val lng = mapPickerLng ?: return
        val address = mapPickerAddress.ifBlank {
            "Selected location – %.4f, %.4f".format(Locale.US, lat, lng)
        }

        when (mapPickerTarget) {
            MapPickerTarget.PICKUP -> {
                if (activeServiceMode == ServiceType.RENTAL) {
                    rentalPickupLocation = address
                    rentalPickupLat = lat
                    rentalPickupLng = lng
                }
                pickupLocation = address
                pickupLat = lat
                pickupLng = lng

                if (dropOffLat == null && dropOffLocation.isEmpty()) {
                    openMapPicker(MapPickerTarget.DROPOFF)
                    return
                }
            }
            MapPickerTarget.DROPOFF -> {
                dropOffLocation = address
                dropOffLat = lat
                dropOffLng = lng

                if (pickupLat == null && pickupLocation.isEmpty()) {
                    openMapPicker(MapPickerTarget.PICKUP)
                    return
                }
            }
            MapPickerTarget.STOP -> {
                if (focusedStopIndex >= 0 && focusedStopIndex < stops.size) {
                    val newStops = stops.toMutableList()
                    newStops[focusedStopIndex] = address
                    stops = newStops
                    stopPoints = stopPoints.toMutableMap().apply {
                        put(focusedStopIndex, LatLng(lat, lng))
                    }
                }
            }
        }

        isMapPickerActive = false
        isSearchMode = false

        if (pickupLat != null && dropOffLat != null) {
            calculateRoute()
            navigateTo(CustomerScreen.MainMap)
        } else {
            navigateTo(CustomerScreen.RouteSelection)
        }
    }

    fun setServiceMode(mode: ServiceType) {
        activeServiceMode = mode
        isServiceModeSelected = true
        sessionManager.setFirstLogin(false)
        
        // Reset route and pricing when switching modes
        polylinePoints = emptyList()
        estimatedFare = null
        rideEstimates = emptyList()
        
        if (mode == ServiceType.PACKAGE_DELIVERY) {
            deliveryStep = DeliveryBookingStep.DELIVERY_INTENT_SELECTED
            selectedVehicleType = "Okada"
            packageCategory = "Send Motorbike"
            packageStage = 1
            showPackageDetailsSheet = true
            isSearchMode = false
            navigateTo(CustomerScreen.MainMap)
        } else if (mode == ServiceType.RIDE_HAILING) {
            selectedVehicleType = "Economy"
            showPackageDetailsSheet = false
        }
        
        if (mode != ServiceType.RENTAL && mode != ServiceType.PACKAGE_DELIVERY) {
            isSearchMode = true
            navigateTo(CustomerScreen.MainMap)
        }
    }

    fun updatePickupLocation(query: String) {
        if (activeServiceMode == ServiceType.RENTAL) {
            if (query == rentalPickupLocation) return
            rentalPickupLocation = query
            pickupLocation = query
            rentalPickupLat = null
            rentalPickupLng = null
            pickupLat = null
            pickupLng = null
        } else {
            if (query == pickupLocation) return
            pickupLocation = query
            pickupLat = null
            pickupLng = null
        }
        estimatedFare = null
        polylinePoints = emptyList()
        fetchPickupSuggestions(query)
    }

    private fun fetchPickupSuggestions(query: String) {
        pickupSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            pickupSuggestions = recentPlaces
            return
        }
        pickupSearchJob = viewModelScope.launch {
            repository.getGeocodeSuggestions(trimmed, biasLat = pickupLat, biasLng = pickupLng).onSuccess { 
                pickupSuggestions = it 
            }.onFailure {
                pickupSuggestions = emptyList()
            }
        }
    }

    fun updateDropOffLocation(query: String) {
        dropOffLocation = query
        dropOffLat = null
        dropOffLng = null
        estimatedFare = null
        polylinePoints = emptyList()
        fetchDropOffSuggestions(query)
    }

    fun updateStopLocation(index: Int, query: String) {
        val newStops = stops.toMutableList()
        if (newStops[index] == query) return
        newStops[index] = query
        stops = newStops
        
        if (stopPoints.containsKey(index)) {
            stopPoints = stopPoints.toMutableMap().apply { remove(index) }
        }
        
        focusedStopIndex = index
        fetchStopSuggestions(query)
    }

    fun addStop() {
        if (stops.size < 5) {
            stops = stops + ""
        }
    }

    fun removeStop(index: Int) {
        val newStops = stops.toMutableList()
        newStops.removeAt(index)
        stops = newStops
        
        val newPoints = mutableMapOf<Int, LatLng>()
        stopPoints.forEach { (idx, latLng) ->
            when {
                idx < index -> newPoints[idx] = latLng
                idx > index -> newPoints[idx - 1] = latLng
            }
        }
        stopPoints = newPoints
        
        if (pickupLat != null && dropOffLat != null) {
            isSearchMode = false
            navigateTo(CustomerScreen.MainMap)
            calculateRoute()
        }
    }

    private fun fetchStopSuggestions(query: String) {
        if (query.length > 2) {
            viewModelScope.launch {
                delay(500.milliseconds)
                repository.getGeocodeSuggestions(query, biasLat = pickupLat, biasLng = pickupLng).onSuccess { 
                    stopSuggestions = it 
                }.onFailure {
                    stopSuggestions = emptyList()
                }
            }
        } else {
            stopSuggestions = emptyList()
        }
    }

    private fun fetchDropOffSuggestions(query: String) {
        dropOffSearchJob?.cancel()
        val trimmed = query.trim()
        
        val defaultAccraSpots = listOf(
            LocationSuggestion("East Legon, Accra", "5.6358", "-0.1601", "East Legon", "recent"),
            LocationSuggestion("Kotoka Int. Airport (ACC), Accra", "5.6037", "-0.1870", "Kotoka Airport", "recent"),
            LocationSuggestion("Accra Mall, Spintex Rd, Accra", "5.6225", "-0.1772", "Accra Mall", "recent"),
            LocationSuggestion("Airport City, Accra", "5.6030", "-0.1840", "Airport City", "recent"),
            LocationSuggestion("Spintex Road, Accra", "5.6300", "-0.1300", "Spintex", "recent"),
            LocationSuggestion("Kaneshie Market, Accra", "5.5601", "-0.2335", "Kaneshie", "recent"),
            LocationSuggestion("Dansoman Roundabout, Accra", "5.5458", "-0.2601", "Dansoman", "recent"),
            LocationSuggestion("Lapaz Station, Accra", "5.6088", "-0.2325", "Lapaz", "recent"),
            LocationSuggestion("Osu Oxford Street, Accra", "5.5560", "-0.1830", "Osu", "recent"),
            LocationSuggestion("Circle Kwame Nkrumah Interchange, Accra", "5.5580", "-0.2070", "Circle", "recent"),
            LocationSuggestion("Madina Zongo Junction, Accra", "5.6680", "-0.1680", "Madina", "recent"),
            LocationSuggestion("Achimota Retail Centre, Accra", "5.6220", "-0.2240", "Achimota", "recent"),
            LocationSuggestion("Cantonments, Accra", "5.5780", "-0.1760", "Cantonments", "recent"),
            LocationSuggestion("Labone, Accra", "5.5620", "-0.1700", "Labone", "recent"),
            LocationSuggestion("Ridge, Accra", "5.5570", "-0.1980", "Ridge", "recent"),
            LocationSuggestion("Dome Pillar 2, Accra", "5.6420", "-0.2290", "Dome", "recent"),
            LocationSuggestion("Tema Station, Accra Central", "5.5480", "-0.2010", "Tema Station", "recent"),
            LocationSuggestion("Korle Bu Teaching Hospital, Accra", "5.5380", "-0.2260", "Korle Bu", "recent")
        )

        val baseList = (recentPlaces + defaultAccraSpots).distinctBy { it.displayName }

        if (trimmed.isEmpty()) {
            dropOffSuggestions = baseList
            return
        }

        // Instant local matching
        val matchingLocal = baseList.filter { spot ->
            spot.displayName.contains(trimmed, ignoreCase = true) || (spot.name?.contains(trimmed, ignoreCase = true) == true)
        }
        dropOffSuggestions = matchingLocal.ifEmpty { baseList }

        dropOffSearchJob = viewModelScope.launch {
            repository.getGeocodeSuggestions(trimmed, biasLat = pickupLat, biasLng = pickupLng).onSuccess { list ->
                if (list.isNotEmpty()) {
                    dropOffSuggestions = (list + matchingLocal).distinctBy { it.displayName }
                }
            }
        }
    }

    fun applyShortcut(label: String, onGetCurrentLocation: (() -> Unit)? = null) {
        val place = savedPlaces.value.find { it.label.equals(label, ignoreCase = true) }
        if (place != null) {
            selectSavedPlace(place)
            onGetCurrentLocation?.invoke()
        } else {
            isSearchMode = true
            navigateTo(CustomerScreen.MainMap)
        }
    }

    fun selectSavedPlace(place: SavedPlace) {
        if (place.latitude == 0.0 || place.longitude == 0.0) return
        
        dropOffLocation = place.address
        dropOffLat = place.latitude
        dropOffLng = place.longitude
        isSearchMode = false
        
        if (pickupLat != null) {
            isSearchMode = false
            navigateTo(CustomerScreen.MainMap)
            calculateRoute()
        }
    }

    fun selectSuggestion(suggestion: LocationSuggestion, isPickup: Boolean) {
        if (isPickup) pickupSearchJob?.cancel() else dropOffSearchJob?.cancel()

        val lat = suggestion.latitude.toDoubleOrNull() ?: 99.0
        val lng = suggestion.longitude.toDoubleOrNull() ?: 99.0
        
        Log.d("GeocodeDiag", "Selected suggestion: ${suggestion.displayName}, Lat: ${suggestion.latitude} ($lat), Lng: ${suggestion.longitude} ($lng)")

        if (lat == 0.0 || lng == 0.0 || lat == 99.0 || lng == 99.0) {
            addLocalNotification("Location Error", "Selected location has invalid coordinates.", "error")
            return
        }

        val selectedText = suggestion.name ?: suggestion.displayName.split(",").firstOrNull() ?: suggestion.displayName

        if (isPickup) {
            currentRegion = RegionUtils.extractRegion(suggestion.displayName)
            if (activeServiceMode == ServiceType.RENTAL) {
                rentalPickupLocation = selectedText
                rentalPickupLat = lat
                rentalPickupLng = lng
            }
            pickupLocation = selectedText
            pickupLat = lat
            pickupLng = lng
            pickupSuggestions = emptyList()
        } else {
            dropOffLocation = selectedText
            dropOffLat = lat
            dropOffLng = lng
            dropOffSuggestions = emptyList()
            
            if (activeRental != null) {
                updateRentalDestinationInternal()
            }
        }
        
        if (pickupLat != null && dropOffLat != null) {
            isSearchMode = false
            navigateTo(CustomerScreen.MainMap)
            calculateRoute()
        } else {
            isSearchMode = true
            navigateTo(CustomerScreen.RouteSelection)
        }
    }

    fun selectStopSuggestion(index: Int, suggestion: LocationSuggestion) {
        val lat = suggestion.latitude.toDoubleOrNull() ?: 0.0
        val lng = suggestion.longitude.toDoubleOrNull() ?: 0.0
        
        if (lat == 0.0 || lng == 0.0) return

        stopPoints = stopPoints.toMutableMap().apply { put(index, LatLng(lat, lng)) }

        val selectedText = suggestion.name ?: suggestion.displayName.split(",").firstOrNull() ?: suggestion.displayName
        val newStops = stops.toMutableList()
        newStops[index] = selectedText
        stops = newStops
        stopSuggestions = emptyList()
        focusedStopIndex = -1
        
        calculateRoute()
    }

    fun calculateRoute() {
        val isUnlocked = activeRental?.let { it["is_unlocked"] == true || it["is_unlocked"] == "true" } ?: false
        
        val pLat = if (activeServiceMode == ServiceType.RENTAL) {
            if (isUnlocked) pickupLat ?: rentalPickupLat else rentalPickupLat ?: pickupLat
        } else {
            pickupLat
        }
        
        val pLng = if (activeServiceMode == ServiceType.RENTAL) {
            if (isUnlocked) pickupLng ?: rentalPickupLng else rentalPickupLng ?: rentalPickupLng
        } else {
            pickupLng
        }

        val dLat = dropOffLat
        val dLng = dropOffLng

        ghanaPostGpsMatch = generateGhanaPostGps(dLat ?: pLat, dLng ?: pLng)

        if (pLat == null || pLng == null || dLat == null || dLng == null || pLat == 0.0 || dLat == 0.0) {
            isLoading = false
            return
        }

        isSearchMode = false
        Log.d("RouteDiag", "Calculating route from ($pLat, $pLng) to ($dLat, $dLng)")
        performRouteCalculation(pLat, pLng, dLat, dLng)
    }

    private fun calculateRouteForActiveTrip(driverLat: Double, driverLng: Double, status: String) {
        val destLat = if (status == "ASSIGNED" || status == "ARRIVED") pickupLat else dropOffLat
        val destLng = if (status == "ASSIGNED" || status == "ARRIVED") pickupLng else dropOffLng

        if (destLat == null || destLng == null) return

        // Threshold to avoid spamming
        lastRouteCalcLatLng?.let { last ->
            val dist = LocationUtils.calculateDistance(driverLat, driverLng, last.latitude, last.longitude)
            if (dist < 50.0 && polylinePoints.isNotEmpty()) return
        }

        performRouteCalculation(driverLat, driverLng, destLat, destLng, isUpdate = true)
    }

    private fun performRouteCalculation(pLat: Double, pLng: Double, dLat: Double, dLng: Double, isUpdate: Boolean = false) {
        if (!isUpdate && rideEstimates.isEmpty()) {
            isLoading = true
        }
        
        val waypoints = stops.indices.mapNotNull { idx -> 
            stopPoints[idx]?.let { RouteLocation(it.latitude, it.longitude) }
        }

        routeJob?.cancel()
        routeJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.Default) {
            val request = RouteRequest(
                start = RouteLocation(pLat, pLng), 
                end = RouteLocation(dLat, dLng), 
                stops = waypoints,
                vehicleType = "car"
            )
            
            orderRepository.calculateRoute(request)
                .onSuccess { response ->
                    val coords = response.routeCoords.ifEmpty {
                        listOf(listOf(pLng, pLat), listOf(dLng, dLat))
                    }
                    val points = coords.filter { it.size >= 2 }.map { LatLng(it[1], it[0]) }

                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        isSearchMode = false
                        polylinePoints = points
                        instructions = response.instructions
                        currentInstruction = instructions.firstOrNull()

                        if (!isUpdate) {
                            distanceKm = if (response.distanceM > 0) response.distanceM / 1000.0 
                                         else LocationUtils.calculateDistance(pLat, pLng, dLat, dLng) / 1000.0
                            durationMin = if (response.etaMin > 0) response.etaMin 
                                          else (distanceKm * 2.0)
                            
                            if (activeServiceMode != ServiceType.RENTAL) {
                                updateEstimatedFare()
                            } else {
                                isLoading = false
                            }

                            if (activeServiceMode == ServiceType.PACKAGE_DELIVERY) {
                                deliveryStep = DeliveryBookingStep.VEHICLE_AND_PRICING_SELECTION
                                showPackageDetailsSheet = false
                            }
                        } else {
                            isLoading = false
                        }
                        lastRouteCalcLatLng = LatLng(pLat, pLng)
                    }
                }
                .onFailure { err ->
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        isLoading = false
                        if (!isUpdate && pLat != 0.0 && dLat != 0.0) {
                            isSearchMode = false
                            polylinePoints = listOf(LatLng(pLat, pLng), LatLng(dLat, dLng))
                            distanceKm = LocationUtils.calculateDistance(pLat, pLng, dLat, dLng) / 1000.0
                            durationMin = distanceKm * 2.0
                            updateEstimatedFare()
                        }
                    }
                }
        }
    }

    private fun updateEstimatedFare(forceRefresh: Boolean = false) {
        val pLat = pickupLat
        val pLng = pickupLng
        val dLat = dropOffLat
        val dLng = dropOffLng
        
        if (pLat == null || pLng == null || dLat == null) {
            isLoading = false
            return
        }

        val customerId = sessionManager.getCustomerId()

        if (!forceRefresh && rideEstimates.isNotEmpty() &&
            pLat == lastEstimatesLat && pLng == lastEstimatesLng &&
            dLat == lastEstimatesDropLat && dLng == lastEstimatesDropLng &&
            distanceKm == lastEstimatesDist && durationMin == lastEstimatesDur &&
            customerId == lastEstimatesCustomerId
        ) {
            return
        }

        lastEstimatesLat = pLat
        lastEstimatesLng = pLng
        lastEstimatesDropLat = dLat
        lastEstimatesDropLng = dLng
        lastEstimatesDist = distanceKm
        lastEstimatesDur = durationMin
        lastEstimatesCustomerId = customerId

        pricingEstimatesJob?.cancel()
        pricingEstimatesJob = viewModelScope.launch {
            val regionToPass = currentRegion?.ifEmpty { null } ?: "Greater Accra"
            if (rideEstimates.isEmpty()) {
                isLoading = true
            }

            orderRepository.getRideEstimates(pLat, pLng, distanceKm, durationMin, regionToPass, customerId)
                .onSuccess { list ->
                    Log.d("PricingDiag", "Ride estimates received: ${list.size} options found.")
                    if (list.isNotEmpty()) {
                        rideEstimates = list
                        val currentSelected = list.find { it.serviceId == selectedVehicleType }
                        if (currentSelected != null) {
                            estimatedFare = currentSelected.fare
                            pickupEtaMin = currentSelected.pickupEtaMin.toDouble()
                        } else {
                            val firstAvailable = list.firstOrNull()
                            if (firstAvailable != null) {
                                selectedVehicleType = firstAvailable.serviceId
                                estimatedFare = firstAvailable.fare
                                pickupEtaMin = firstAvailable.pickupEtaMin.toDouble()
                            }
                        }
                    }
                    isLoading = false
                }
                .onFailure {
                    Log.e("PricingDiag", "Failed to fetch ride estimates", it)
                    isLoading = false
                }
        }
    }

    fun generateGhanaPostGps(lat: Double?, lng: Double?): String {
        if (lat == null || lng == null || lat == 0.0 || lng == 0.0) return ""
        val regionPrefix = when {
            lat in 5.5..5.8 && lng in -0.3..0.0 -> "GA"
            lat in 6.5..7.0 && lng in -1.8..-1.3 -> "AK"
            lat in 4.8..5.2 && lng in -2.0..-1.5 -> "WS"
            lat in 5.0..5.5 && lng in -1.5..-1.0 -> "CC"
            else -> "GA"
        }
        val district = (Math.abs((lat * 1000).toInt() % 899) + 100)
        val number = (Math.abs((lng * 10000).toInt() % 8999) + 1000)
        return "$regionPrefix-$district-$number"
    }

    fun confirmOrder() {
        val pLat = pickupLat ?: 0.0
        val pLng = pickupLng ?: 0.0
        
        val calculatedFare = pricingConfig?.let {
            val raw = it.baseFare + (distanceKm * it.perKmRate) + (durationMin * it.perMinuteRate)
            raw.coerceAtLeast(it.minFare)
        } ?: 0.0

        val eFare = if ((estimatedFare ?: 0.0) > 0.0) estimatedFare!! else calculatedFare
        
        isOrderPlacing = true
        viewModelScope.launch {
            val customerId = sessionManager.getCustomerId() ?: run {
                Log.e("ConfirmOrder", "No customer ID found in session")
                isOrderPlacing = false
                return@launch
            }
            
            val selectedEst = rideEstimates.find { it.serviceId == selectedVehicleType }
            val finalFare = selectedEst?.fare ?: eFare
            val origFare = selectedEst?.originalFare ?: eFare
            val discType = selectedEst?.discountType ?: "NONE"
            val discPercent = selectedEst?.discountPercent ?: 0
            val discAmount = selectedEst?.discountAmount ?: 0.0

            val serviceType = if (activeServiceMode == ServiceType.PACKAGE_DELIVERY) 
                ServiceType.PACKAGE_DELIVERY else ServiceType.RIDE_HAILING
            
            Log.d("ConfirmOrder", "Creating order: type=$serviceType, fare=$finalFare, origFare=$origFare, discType=$discType")
            
            orderRepository.createOrder(
                OrderCreateRequest(
                    customerId = customerId,
                    pickupLocation = pickupLocation,
                    dropOffLocation = dropOffLocation,
                    pickupLat = pLat,
                    pickupLng = pLng,
                    dropOffLat = dropOffLat ?: 0.0,
                    dropOffLng = dropOffLng ?: 0.0,
                    distanceKm = distanceKm,
                    estimatedFare = finalFare,
                    durationMin = durationMin,
                    serviceType = serviceType,
                    requestedVehicleType = selectedVehicleType,
                    scheduledTime = scheduledRideTime,
                    packageCategory = if (serviceType == ServiceType.PACKAGE_DELIVERY) packageCategory else null,
                    packageWeightSize = if (serviceType == ServiceType.PACKAGE_DELIVERY) packageWeightSize else null,
                    isFragile = if (serviceType == ServiceType.PACKAGE_DELIVERY) isFragile else false,
                    recipientName = if (serviceType == ServiceType.PACKAGE_DELIVERY) recipientName else null,
                    recipientPhone = if (serviceType == ServiceType.PACKAGE_DELIVERY) recipientPhone else null,
                    packageNotes = if (serviceType == ServiceType.PACKAGE_DELIVERY) packageNotes else null,
                    originalFare = origFare,
                    discountType = discType,
                    discountPercent = discPercent,
                    discountAmount = discAmount
                )
            ).onSuccess { newId ->
                Log.d("ConfirmOrder", "Order created successfully: id=$newId")
                orderStatusData = OrderStatusResponse(success = true, status = "PENDING")
                currentOrderId = newId
                sessionManager.setActiveOrderId(newId)
                scheduledRideTime = null
                isTimedOut = false
                isOrderPlacing = false
                showPackageDetailsSheet = false
            }.onFailure {
                Log.e("ConfirmOrder", "Order creation failed", it)
                isOrderPlacing = false
            }
        }
    }

    fun cancelOrder(reason: String? = null) {
        viewModelScope.launch {
            val orderIdToCancel = currentOrderId
            if (orderIdToCancel != null) {
                orderRepository.cancelOrder(orderIdToCancel, reason)
            }
            clearActiveOrder()
            isSearchMode = false
            navigateTo(CustomerScreen.MainMap)
        }
    }

    fun shareTrip(context: android.content.Context) {
        val order = orderStatusData ?: return
        
        // Clean up numeric IDs (e.g., 8.0 -> 8) to avoid 404s on the tracking URL
        val driverId = order.driverId?.toDoubleOrNull()?.toInt()?.toString() ?: order.driverId ?: return
        val rawTripId = order.deliveryId ?: order.orderId?.toString() ?: driverId
        val deliveryId = rawTripId.toDoubleOrNull()?.toInt()?.toString() ?: rawTripId
        val userId = sessionManager.getCustomerId()?.toIntOrNull() ?: order.customerId ?: 1
        val tripType = if (activeServiceMode == com.example.famekodriver.core.domain.model.ServiceType.PACKAGE_DELIVERY) "DELIVERY" else "RIDE"

        val pickup = if (pickupLocation.isNotBlank()) pickupLocation else (order.pickupLocation ?: "Pickup Spot")
        val destination = if (dropOffLocation.isNotBlank()) dropOffLocation else (order.dropOffLocation ?: "Destination Spot")
        val driverName = order.driverName ?: "Fameko Driver"

        viewModelScope.launch {
            orderRepository.getShareableTripLink(driverId, deliveryId, userId, tripType).onSuccess { response ->
                val shareUrl = response.shareUrl
                if (shareUrl.isNotBlank() && shareUrl.startsWith("http")) {
                    val shareText = "I'm on a Fameko trip.\n\nFrom: $pickup\nTo: $destination\nDriver: $driverName\n\nFollow my live trip:\n$shareUrl"
                    val sendIntent: android.content.Intent = android.content.Intent().apply {
                        action = android.content.Intent.ACTION_SEND
                        putExtra(android.content.Intent.EXTRA_TEXT, shareText)
                        type = "text/plain"
                    }
                    val shareIntent = android.content.Intent.createChooser(sendIntent, null)
                    context.startActivity(shareIntent)
                } else {
                    android.widget.Toast.makeText(context, "Could not prepare live tracking link. Please try again.", android.widget.Toast.LENGTH_LONG).show()
                }
            }.onFailure {
                android.widget.Toast.makeText(context, "Could not prepare live tracking link. Please check network connection.", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    fun revokeShareTrip(context: android.content.Context, tokenId: Int) {
        val userId = sessionManager.getCustomerId()?.toIntOrNull() ?: 1
        viewModelScope.launch {
            orderRepository.revokeShareTripToken(tokenId, userId).onSuccess { success ->
                if (success) {
                    android.widget.Toast.makeText(context, "Tracking link revoked successfully", android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    android.widget.Toast.makeText(context, "Failed to revoke link", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun initiateCall(context: Context) {
        val data = orderStatusData ?: return
        val phone = data.driverPhone
        val label = data.driverName ?: "Driver"
        com.example.famekodriver.core.utils.PhoneNumberUtils.openDialer(context, phone, label)
    }

    fun updateScheduledRideTime(time: String?) {
        scheduledRideTime = time
    }

    fun submitRating(rating: Float, comment: String) {
        val dId = ratingDriverId ?: return
        val oId = ratingOrderId ?: return
        viewModelScope.launch {
            orderRepository.submitRating(dId, oId, rating, comment).onSuccess {
                showRatingDialog = false
            }.onFailure {
                // Show error?
            }
        }
    }

    fun updateNearbyDrivers(lat: Double, lng: Double) {
        if (lat == 0.0 && lng == 0.0) return

        viewModelScope.launch {
            orderRepository.getNearbyDrivers(lat, lng).onSuccess { list ->
                drivers = list.distinctBy { it.id }
                pickupEtaMin = list.minOfOrNull { it.pickupEtaMin ?: 99.0 }
            }
        }
    }

    fun useCurrentLocation(location: android.location.Location, forPickup: Boolean, stopIndex: Int = -1) {
        if (location.latitude == 0.0 || location.longitude == 0.0) return

        isLoading = true
        viewModelScope.launch {
            repository.reverseGeocode(location.latitude, location.longitude).onSuccess { suggestion ->
                val displayName = suggestion.displayName
                if (forPickup || activeServiceMode == ServiceType.RENTAL) {
                    currentRegion = RegionUtils.extractRegion(displayName)
                }
                
                if (stopIndex != -1) {
                    val newStops = stops.toMutableList()
                    if (stopIndex < newStops.size) {
                        newStops[stopIndex] = suggestion.name ?: displayName
                        stops = newStops
                        stopPoints = stopPoints.toMutableMap().apply { put(stopIndex, LatLng(location.latitude, location.longitude)) }
                    }
                } else {
                    if (activeServiceMode == ServiceType.RENTAL && forPickup) {
                        rentalPickupLocation = displayName
                        rentalPickupLat = location.latitude
                        rentalPickupLng = location.longitude
                    }
                    
                    if (forPickup) {
                        pickupLocation = displayName
                        pickupLat = location.latitude
                        pickupLng = location.longitude
                    } else {
                        dropOffLocation = displayName
                        dropOffLat = location.latitude
                        dropOffLng = location.longitude
                    }
                }
                
                if (pickupLat != null && dropOffLat != null) {
                    isSearchMode = false
                    navigateTo(CustomerScreen.MainMap)
                    calculateRoute()
                }
                isLoading = false
            }.onFailure {
                val name = "My Location"
                if (stopIndex != -1) {
                    val newStops = stops.toMutableList()
                    if (stopIndex < newStops.size) {
                        newStops[stopIndex] = name
                        stops = newStops
                        stopPoints = stopPoints.toMutableMap().apply { put(stopIndex, LatLng(location.latitude, location.longitude)) }
                    }
                } else {
                    if (activeServiceMode == ServiceType.RENTAL && forPickup) {
                        rentalPickupLocation = name
                        rentalPickupLat = location.latitude
                        rentalPickupLng = location.longitude
                    }

                    if (forPickup) {
                        pickupLocation = name
                        pickupLat = location.latitude
                        pickupLng = location.longitude
                    } else {
                        dropOffLocation = name
                        dropOffLat = location.latitude
                        dropOffLng = location.longitude
                    }
                }
                
                if (pickupLat != null && dropOffLat != null) {
                    isSearchMode = false
                    navigateTo(CustomerScreen.MainMap)
                    calculateRoute()
                }
                isLoading = false
            }
        }
    }
    
    fun fetchNotifications() {
        val customerIdStr = sessionManager.getCustomerId() ?: return
        val customerId = customerIdStr.toIntOrNull() ?: return
        viewModelScope.launch {
            com.example.famekodriver.core.data.repository.RentalRepository().getUserNotifications(customerId, "customer").onSuccess { list ->
                val notifEvents = list.map { map ->
                    FamekoEvent.NotificationReceived(
                        id = (map["id"] as? Number)?.toInt() ?: System.currentTimeMillis().toInt(),
                        title = map["title"]?.toString() ?: "Fameko",
                        message = map["message"]?.toString() ?: map["text"]?.toString() ?: "",
                        type = map["type"]?.toString() ?: "GENERAL",
                        createdAt = map["created_at"]?.toString() ?: map["time"]?.toString() ?: ""
                    )
                }
                if (notifEvents.isNotEmpty()) {
                    notifications = notifEvents
                }
            }
        }
    }

    fun addLocalNotification(title: String, message: String, type: String) {
        val newNotif = FamekoEvent.NotificationReceived(
            id = (System.currentTimeMillis() % 1000000).toInt(),
            title = title,
            message = message,
            type = type,
            createdAt = SimpleDateFormat("HH:mm", Locale.getDefault()).format(java.util.Date())
        )
        notifications = (listOf(newNotif) + notifications).take(50)
    }

    fun deleteNotification(id: Int) {
        val customerIdStr = sessionManager.getCustomerId()
        val customerId = customerIdStr?.toIntOrNull()
        if (customerId != null) {
            viewModelScope.launch {
                com.example.famekodriver.core.data.repository.RentalRepository().deleteNotification(id, customerId, "customer")
            }
        }
        notifications = notifications.filter { it.id != id }
    }

    fun updateSavedPlace(id: String, label: String, suggestion: LocationSuggestion) {
        viewModelScope.launch {
            val cId = sessionManager.getCustomerId() ?: return@launch
            val lat = suggestion.latitude.toDoubleOrNull() ?: 0.0
            val lng = suggestion.longitude.toDoubleOrNull() ?: 0.0
            savedPlaceRepository.updateSavedPlace(SavedPlace(id = id, customerId = cId, label = label, address = suggestion.displayName, latitude = lat, longitude = lng))
        }
    }

    fun deleteSavedPlace(id: String) {
        viewModelScope.launch {
            savedPlaceRepository.deleteSavedPlace(id)
        }
    }

    fun savePlace(suggestion: LocationSuggestion, customLabel: String? = null) {
        viewModelScope.launch {
            val cId = sessionManager.getCustomerId() ?: return@launch
            val currentList = savedPlaces.value
            val label = customLabel ?: if (currentList.none { it.label == "Home" }) "Home" else if (currentList.none { it.label == "Work" }) "Work" else "Favorite"
            
            savedPlaceRepository.savePlace(SavedPlace(
                id = UUID.randomUUID().toString(),
                customerId = cId, 
                label = label, 
                address = suggestion.displayName, 
                latitude = suggestion.latitude.toDoubleOrNull() ?: 0.0, 
                longitude = suggestion.longitude.toDoubleOrNull() ?: 0.0
            ))
            dropOffSuggestions = emptyList()
        }
    }

    fun setVehicleType(type: String) {
        selectedVehicleType = type
        rideEstimates.find { it.serviceId == type }?.let {
            estimatedFare = it.fare
            pickupEtaMin = it.pickupEtaMin.toDouble()
        }
    }

    fun acceptTerms() {
        sessionManager.setAcceptedTermsVersion(TermsConstants.CURRENT_TERMS_VERSION)
        isTermsAccepted = true
    }

    // --- New Rental Scratch Logic ---

    fun refreshActiveRental() {
        viewModelScope.launch {
            val customerId = sessionManager.getCustomerId() ?: return@launch
            rentalRepository.getActiveRental(customerId.toIntOrNull() ?: 1).onSuccess { 
                updateActiveRentalState(it)
            }
        }
    }

    fun updateActiveRentalState(rental: Map<String, Any>?) {
        if (rental != null) {
            activeRental = rental
            activeServiceMode = ServiceType.RENTAL
            
            if (!isSearchMode) {
                rentalPickupLocation = rental["pickup_location"]?.toString() ?: ""
                rentalPickupLat = rental["pickup_lat"]?.toString()?.toDoubleOrNull()
                rentalPickupLng = rental["pickup_lng"]?.toString()?.toDoubleOrNull()
                
                dropOffLocation = rental["destination_location"]?.toString() ?: ""
                dropOffLat = rental["destination_lat"]?.toString()?.toDoubleOrNull()
                dropOffLng = rental["destination_lng"]?.toString()?.toDoubleOrNull()
                
                val stopsStr = rental["stops"]?.toString() ?: ""
                stops = if (stopsStr.isNotEmpty()) stopsStr.split("|") else emptyList()

                if (dropOffLat != null && dropOffLat != 0.0) {
                    calculateRoute()
                }
            }
        } else {
            activeRental = null
        }
    }

    private fun startActiveRentalPolling() {
        rentalPollingJob?.cancel()
        rentalPollingJob = viewModelScope.launch {
            val customerId = sessionManager.getCustomerId() ?: return@launch
            while (true) {
                rentalRepository.getActiveRental(customerId.toInt()).onSuccess { 
                    updateActiveRentalState(it)
                }
                delay(15.seconds)
            }
        }
    }

    fun startNavigationForRental(rental: Map<String, Any>) {
        val isUnlocked = rental["is_unlocked"] == true || rental["is_unlocked"] == "true"
        val dLat = rental["destination_lat"]?.toString()?.toDoubleOrNull()
        val dLng = rental["destination_lng"]?.toString()?.toDoubleOrNull()
        val pLat = rental["pickup_lat"]?.toString()?.toDoubleOrNull()
        val pLng = rental["pickup_lng"]?.toString()?.toDoubleOrNull()

        val targetLat = if (isUnlocked) dLat else pLat
        val targetLng = if (isUnlocked) dLng else pLng
        val targetLabel = if (isUnlocked) (rental["destination_location"]?.toString() ?: "Destination") else (rental["pickup_location"]?.toString() ?: "Pickup")

        if (targetLat != null && targetLng != null) {
            dropOffLat = targetLat
            dropOffLng = targetLng
            dropOffLocation = targetLabel
            
            pickupLat = null // Force current location fetch
            pickupLng = null
            
            isFullscreenMap = true
            navigateTo(CustomerScreen.MainMap)
            isLoading = true
        } else {
            navigateTo(CustomerScreen.MainMap)
            isSearchMode = true
        }
    }

    private fun updateRentalDestinationInternal() {
        val rental = activeRental ?: return
        val id = (rental["id"] as? Number)?.toInt() ?: 0
        val dLat = dropOffLat ?: return
        val dLng = dropOffLng ?: return
        val stopsStr = if (stops.isNotEmpty()) stops.filter { it.isNotBlank() }.joinToString("|") else null
        viewModelScope.launch {
            rentalRepository.updateRentalDestination(id, dropOffLocation, dLat, dLng, stopsStr).onSuccess {
                isSearchMode = false
                refreshActiveRental()
            }
        }
    }

    /**
     * Checks if the user is off-route and triggers recalculation if needed.
     */
    fun checkOffRoute(currentLat: Double, currentLng: Double) {
        if (polylinePoints.size < 2 || isLoading) return
        
        var minDistance = Double.MAX_VALUE
        for (i in 0 until polylinePoints.size - 1) {
            val p1 = polylinePoints[i]
            val p2 = polylinePoints[i + 1]
            val dist = LocationUtils.distanceToSegment(
                currentLat, currentLng,
                p1.latitude, p1.longitude,
                p2.latitude, p2.longitude
            )
            if (dist < minDistance) minDistance = dist
        }
        
        // If deviating more than 50 meters, recalculate
        if (minDistance > 50.0) {
            Log.w("NavDiag", "Off-route detected: ${minDistance.toInt()}m from path. Recalculating...")
            calculateRoute()
        }
    }

    /**
     * Checks if the user has arrived at the destination.
     * Returns true if arrived.
     */
    fun checkArrival(currentLat: Double, currentLng: Double): Boolean {
        val dLat = dropOffLat ?: return false
        val dLng = dropOffLng ?: return false
        
        val distToDest = LocationUtils.calculateDistance(currentLat, currentLng, dLat, dLng)
        
        if (distToDest < 30.0) { // Within 30 meters
            Log.d("NavDiag", "Arrival detected! Distance: ${distToDest.toInt()}m")
            isFullscreenMap = false
            // Reset routing state
            polylinePoints = emptyList()
            instructions = emptyList()
            currentInstruction = null
            
            if (currentOrderId != null) {
                // If it was a real order, final fare should be set
                showTripSummary = true
            }
            return true
        }
        return false
    }
}
