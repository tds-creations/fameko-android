package com.example.famekodriver.customer.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.famekodriver.core.domain.model.*
import com.example.famekodriver.core.utils.ImageLinks
import com.example.famekodriver.customer.CustomerMapViewModel
import com.example.famekodriver.customer.ui.theme.*
import java.util.Locale

@Composable
fun SearchBox(
    pickupLocation: String, 
    dropOffLocation: String, 
    stops: List<String> = emptyList(),
    onPickupChange: (String) -> Unit, 
    onDropOffChange: (String) -> Unit, 
    onStopChange: (Int, String) -> Unit = { _, _ -> },
    onAddStop: () -> Unit = {},
    onRemoveStop: (Int) -> Unit = {},
    onPickupFocus: (Boolean) -> Unit = {}, 
    onDropOffFocus: (Boolean) -> Unit = {}, 
    onStopFocus: (Int, Boolean) -> Unit = { _, _ -> },
    onSearch: () -> Unit = {}, 
    isLoading: Boolean = false, 
    pickupFocusRequester: FocusRequester = remember { FocusRequester() }, 
    dropOffFocusRequester: FocusRequester = remember { FocusRequester() },
    isRentalMode: Boolean = false
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = Color.White,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, BoltLightGray)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Pickup
            Row(verticalAlignment = Alignment.CenterVertically) { 
                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(BoltGreen))
                Spacer(modifier = Modifier.width(16.dp))
                BasicTextField(
                    value = pickupLocation, 
                    onValueChange = onPickupChange, 
                    modifier = Modifier.weight(1f).focusRequester(pickupFocusRequester).onFocusChanged { onPickupFocus(it.isFocused) }, 
                    textStyle = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium, color = BoltDark),
                    decorationBox = { innerTextField -> 
                        if (pickupLocation.isEmpty()) Text(if (isRentalMode) "Pickup for rental" else "Pickup location", color = Color.Gray, fontSize = 16.sp)
                        innerTextField() 
                    }
                )
                if (pickupLocation.isNotEmpty()) {
                    IconButton(onClick = { onPickupChange("") }, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, null, tint = Color.LightGray, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                }
            }
            
            // Stops
            stops.forEachIndexed { index, stop ->
                Row(modifier = Modifier.fillMaxWidth().height(32.dp)) {
                    Box(modifier = Modifier.width(10.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        Box(modifier = Modifier.width(2.dp).fillMaxHeight().background(Color.LightGray))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Color.Gray))
                    Spacer(modifier = Modifier.width(16.dp))
                    BasicTextField(
                        value = stop,
                        onValueChange = { onStopChange(index, it) },
                        modifier = Modifier.weight(1f).onFocusChanged { onStopFocus(index, it.isFocused) },
                        textStyle = TextStyle(fontSize = 16.sp, color = BoltDark),
                        decorationBox = { innerTextField -> 
                            if (stop.isEmpty()) Text("Stop ${index + 1}", color = Color.Gray, fontSize = 16.sp)
                            innerTextField() 
                        }
                    )
                    IconButton(onClick = { onRemoveStop(index) }) { Icon(Icons.Default.Close, null, modifier = Modifier.size(18.dp), tint = Color.Gray) }
                }
            }

            // Connection line
            Row(modifier = Modifier.fillMaxWidth().height(32.dp)) {
                Box(modifier = Modifier.width(10.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Box(modifier = Modifier.width(2.dp).fillMaxHeight().background(Color.LightGray))
                }
            }

            // Destination
            Row(verticalAlignment = Alignment.CenterVertically) { 
                Box(modifier = Modifier.size(10.dp).background(BoltOrange, RoundedCornerShape(2.dp)))
                Spacer(modifier = Modifier.width(16.dp))
                BasicTextField(
                    value = dropOffLocation, 
                    onValueChange = onDropOffChange, 
                    modifier = Modifier.weight(1f).focusRequester(dropOffFocusRequester).onFocusChanged { onDropOffFocus(it.isFocused) }, 
                    textStyle = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = BoltDark),
                    decorationBox = { innerTextField -> 
                        if (dropOffLocation.isEmpty()) Text("Where to?", color = Color.Gray, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        innerTextField() 
                    }
                )
                
                if (dropOffLocation.isNotEmpty()) {
                    IconButton(onClick = { onDropOffChange("") }, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, null, tint = Color.LightGray, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                }

                if (isRentalMode) {
                    IconButton(onClick = onAddStop) { Icon(Icons.Default.Add, null, modifier = Modifier.size(24.dp), tint = FamekoBlue) }
                }

                if (pickupLocation.isNotEmpty() && (dropOffLocation.isNotEmpty() || (isRentalMode && stops.isNotEmpty()))) {
                    IconButton(onClick = onSearch, modifier = Modifier.size(36.dp).background(FamekoBlue, CircleShape)) { 
                        if (isLoading) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White) 
                        else Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    } 
                } 
            }
        }
    }
}

@Composable
fun ServiceSelectionSheet(
    estimates: List<RideEstimateResponse>,
    activeServiceMode: ServiceType,
    discountRate: Int,
    isDemandPricingActive: Boolean = false,
    selectedType: String,
    onTypeSelected: (String, Double) -> Unit,
    onConfirm: () -> Unit,
    onScheduleClick: () -> Unit,
    isPlacing: Boolean,
    isLoading: Boolean = false,
    onUnavailableClick: (String) -> Unit = {},
    milestoneProgress: com.example.famekodriver.core.domain.model.MilestoneProgressResponse? = null
) {
    val filteredEstimates = remember(estimates, activeServiceMode) {
        estimates.filter { estimate ->
            when (activeServiceMode) {
                ServiceType.RIDE_HAILING -> estimate.serviceType.equals("RIDE_HAILING", ignoreCase = true)
                ServiceType.PACKAGE_DELIVERY -> estimate.serviceType.equals("PACKAGE_DELIVERY", ignoreCase = true)
                else -> true
            }
        }
    }
    
    LaunchedEffect(estimates.size, filteredEstimates.size) {
        if (estimates.isNotEmpty() && filteredEstimates.isEmpty()) {
            android.util.Log.w("PricingDiag", "All ${estimates.size} estimates filtered out! Mode: $activeServiceMode")
            estimates.forEach { 
                android.util.Log.d("PricingDiag", " - ${it.name}: type=${it.serviceType}")
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        val activeDiscountEstimate = remember(estimates) { estimates.firstOrNull { it.discountAmount > 0 } }
        val effectiveDiscountRate = remember(activeDiscountEstimate, discountRate) { activeDiscountEstimate?.discountPercent ?: discountRate }
        val isMilestone = remember(activeDiscountEstimate, milestoneProgress) { activeDiscountEstimate?.discountType == "MILESTONE" || (milestoneProgress?.isRewardAvailable == true) }

        if (effectiveDiscountRate > 0) {
            Surface(
                color = if (isMilestone) Color(0xFF10B981) else FamekoBlue,
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                modifier = Modifier.fillMaxWidth().offset(y = (-8).dp)
            ) {
                Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (isMilestone) "🎉 MILESTONE REWARD UNLOCKED ($effectiveDiscountRate% OFF)" else "$effectiveDiscountRate% Everyday Discount Applied",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = Color.White
                    )
                }
            }
        }

        if (milestoneProgress != null) {
            val total = if (milestoneProgress.milestoneInterval > 0) milestoneProgress.milestoneInterval else 10
            val remainder = milestoneProgress.completedRides % total
            val currentCompleted = if (milestoneProgress.isRewardAvailable && remainder == 0 && milestoneProgress.completedRides > 0) total else remainder
            val progressFloat = (currentCompleted.toFloat() / total.toFloat()).coerceIn(0f, 1f)

            Surface(
                color = Color(0xFFECFDF5),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (milestoneProgress.isRewardAvailable) "🎉 MILESTONE REWARD UNLOCKED!" else "Milestone Loyalty Progress",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = Color(0xFF065F46)
                        )
                        Text(
                            text = "$currentCompleted/$total rides",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = Color(0xFF047857)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { progressFloat },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = Color(0xFF10B981),
                        trackColor = Color(0xFFD1FAE5)
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (milestoneProgress.isRewardAvailable)
                                "Your ${milestoneProgress.milestoneDiscountPercent}% reward applies to your next ride!"
                            else
                                "${milestoneProgress.ridesRemaining} more ${if (milestoneProgress.ridesRemaining == 1) "ride" else "rides"} to unlock your ${milestoneProgress.milestoneDiscountPercent}% reward",
                            fontSize = 11.sp,
                            color = Color(0xFF047857),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${milestoneProgress.completedRides} total rides",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF047857).copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }
        
        val hasAirportToll = remember(estimates) { estimates.any { it.hasAirportToll } }

        if (hasAirportToll) {
            Surface(
                color = Color(0xFFEFF6FF),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color(0xFF3B82F6).copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("✈️", fontSize = 16.sp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Includes mandatory GH₵ 20 Airport Toll Fee",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = Color(0xFF1D4ED8)
                    )
                }
            }
        }

        if (isDemandPricingActive) {
            Surface(
                color = BoltOrange.copy(alpha = 0.1f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Filled.TrendingUp, null, tint = BoltOrange, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Demand is high. Prices are slightly higher.", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = BoltOrange)
                }
            }
        }
        
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.heightIn(max = 400.dp, min = if (filteredEstimates.isEmpty()) 100.dp else 0.dp)
        ) {
            if (filteredEstimates.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                        if (isLoading) {
                            CircularProgressIndicator(color = FamekoBlue)
                        } else {
                            Text("No services available in this region", color = Color.Gray, fontSize = 14.sp)
                        }
                    }
                }
            } else {
                items(filteredEstimates, key = { it.serviceId }) { estimate ->
                    ServiceItem(
                        estimate = estimate,
                        isSelected = selectedType == estimate.serviceId,
                        onSelect = { onTypeSelected(estimate.serviceId, estimate.fare) },
                        discountRate = discountRate,
                        onUnavailableClick = onUnavailableClick
                    )
                }
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Money, null, tint = BoltGreen, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(8.dp))
            Text("Cash", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = BoltDark)
            Icon(Icons.Default.KeyboardArrowDown, null, tint = Color.Gray, modifier = Modifier.size(16.dp))
        }

        Spacer(modifier = Modifier.height(12.dp))
        
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .navigationBarsPadding()
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onConfirm,
                modifier = Modifier.weight(1f).height(56.dp),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(containerColor = FamekoBlue),
                enabled = !isPlacing && filteredEstimates.isNotEmpty()
            ) {
                if (isPlacing) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                } else {
                    Text("Select $selectedType", fontWeight = FontWeight.Black, fontSize = 18.sp)
                }
            }

            FloatingActionButton(
                onClick = onScheduleClick,
                containerColor = FamekoBlue,
                contentColor = Color.White,
                shape = CircleShape,
                modifier = Modifier.size(56.dp)
            ) {
                Icon(Icons.Default.CalendarMonth, null, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
fun ServiceItem(
    estimate: RideEstimateResponse,
    isSelected: Boolean,
    onSelect: () -> Unit,
    discountRate: Int,
    onUnavailableClick: (String) -> Unit = {}
) {
    val isAvailable = estimate.isAvailableInRegion
    val status = estimate.availabilityStatus
    val backgroundColor = if (isSelected) Color.Transparent else Color.Transparent
    
    val hasDiscount = estimate.discountAmount > 0.0 || (discountRate > 0 && estimate.originalFare > estimate.fare)
    val displayFinalFare = com.example.famekodriver.core.utils.CurrencyUtils.formatCedi(estimate.fare)
    val displayOriginalFare = com.example.famekodriver.core.utils.CurrencyUtils.formatCedi(estimate.originalFare)
    val displaySavings = com.example.famekodriver.core.utils.CurrencyUtils.formatCedi(estimate.discountAmount)

    Surface(
        onClick = {
            if (isAvailable) {
                onSelect()
            } else {
                onUnavailableClick(estimate.name)
            }
        },
        shape = RoundedCornerShape(12.dp),
        color = backgroundColor,
        border = if (isSelected) BorderStroke(2.dp, FamekoBlue) else null,
        modifier = Modifier.fillMaxWidth(),
        enabled = true
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp).alpha(if (isAvailable && status != "BUSY") 1f else 0.8f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape),
                contentAlignment = Alignment.Center
            ) {
                val iconUrl = estimate.icon.lowercase().let { lowIcon ->
                    when {
                        lowIcon.contains("okada") || lowIcon.contains("motorcycle") || lowIcon.contains("rider") || lowIcon.contains("bike") || lowIcon.contains("motorbike") || lowIcon.contains("motor") -> ImageLinks.IC_OKADA
                        lowIcon.contains("pragya") -> ImageLinks.IC_PRAGYA
                        lowIcon.contains("aboboyaa") -> ImageLinks.IC_ABOBOYAA
                        lowIcon.contains("truck") -> ImageLinks.IC_TRUCK
                        lowIcon.contains("bicycle") -> ImageLinks.IC_BICYCLE
                        else -> ImageLinks.IC_CAR_SALOON
                    }
                }
                AsyncImage(
                    model = iconUrl,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp)
                )
            }
            
            Spacer(modifier = Modifier.width(16.dp))
            
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(estimate.name, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = BoltDark)
                    if (estimate.name == "Comfort") {
                         Icon(Icons.Default.KeyboardDoubleArrowUp, null, tint = Color.Gray, modifier = Modifier.size(16.dp).padding(start = 4.dp))
                    }
                    if (hasDiscount) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            color = if (estimate.discountType == "MILESTONE") Color(0xFF10B981) else Color(0xFF2563EB),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = if (estimate.discountType == "MILESTONE") "${estimate.discountPercent}% REWARD" else "${estimate.discountPercent}% OFF",
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${estimate.pickupEtaMin} min", fontSize = 13.sp, color = Color.Gray)
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Default.Person, null, modifier = Modifier.size(12.dp), tint = Color.Gray)
                    Text(" 4", fontSize = 13.sp, color = Color.Gray)
                }
                
                if (hasDiscount) {
                    Text(
                        "You save $displaySavings",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF059669)
                    )
                } else if (estimate.pickupEtaMin <= 5) {
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        color = FamekoBlue,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text("FASTER", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                }
            }
            
            Column(horizontalAlignment = Alignment.End) {
                Text(displayFinalFare, fontWeight = FontWeight.Black, fontSize = 20.sp, color = BoltDark)
                if (hasDiscount) {
                    Text(
                        text = displayOriginalFare,
                        style = TextStyle(
                            color = Color.Gray,
                            fontSize = 13.sp,
                            textDecoration = TextDecoration.LineThrough
                        )
                    )
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Fameko Ride Sheet Tokens & Modular Cards
// -----------------------------------------------------------------------------
object FamekoRideTokens {
    val BrandGreen = Color(0xFF006C4C)
    val SheetBackground = Color(0xFFF8FAFC)
    val CardSurface = Color(0xFFFFFFFF)
    val CardBorder = Color(0xFFE2E8F0)
    val PrimaryText = Color(0xFF0F172A)
    val SecondaryText = Color(0xFF64748B)
    val DragHandle = Color(0xFFCBD5E1)
    val MapPlaceholder = Color(0xFFE2E8F0)
    val GridLines = Color(0xFFCBD5E1)
    val AmberDot = Color(0xFFF59E0B)
    val MintFill = Color(0xFFE8F7F1)
    val ProgressTrack = Color(0xFFE2E8F0)

    val CardRadius = 14.dp
    val SheetTopRadius = 20.dp

    val ScreenHorizontalMargin = 14.dp
    val CardGap = 10.dp
    val CardPadding = 14.dp

    val LabelStyle = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal, color = SecondaryText)
    val HeadlineStyle = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, color = PrimaryText)
    val SectionTitleStyle = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PrimaryText)
    val BodyStyle = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal, color = PrimaryText)
    val BodyBoldStyle = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PrimaryText)
}

@Composable
fun FamekoCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = FamekoRideTokens.CardSurface,
        shape = RoundedCornerShape(FamekoRideTokens.CardRadius),
        border = BorderStroke(1.dp, FamekoRideTokens.CardBorder),
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(FamekoRideTokens.CardPadding)
        ) {
            content()
        }
    }
}

@Composable
fun FamekoBottomSheetLayout(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val scrollState = rememberScrollState()
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = FamekoRideTokens.SheetBackground,
        shape = RoundedCornerShape(
            topStart = FamekoRideTokens.SheetTopRadius,
            topEnd = FamekoRideTokens.SheetTopRadius
        ),
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Spacer(Modifier.height(7.dp))
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(4.dp)
                    .background(FamekoRideTokens.DragHandle, CircleShape)
                    .align(Alignment.CenterHorizontally)
            )
            Spacer(Modifier.height(9.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = FamekoRideTokens.ScreenHorizontalMargin),
                verticalArrangement = Arrangement.spacedBy(FamekoRideTokens.CardGap)
            ) {
                content()
            }
        }
    }
}

@Composable
fun FamekoAssignedDriverCard(
    etaLabel: String = "Pickup in",
    etaText: String = "10 min",
    plateNumber: String = "AD 6919-26",
    vehicleColor: String = "Gray",
    vehicleModel: String = "Toyota Vitz",
    driverFirstName: String = "Richard",
    driverPhotoUrl: String? = null,
    verificationPin: String? = null,
    hasUnreadMessage: Boolean = false,
    onChatClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    FamekoCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = etaLabel, style = FamekoRideTokens.LabelStyle)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = etaText, style = FamekoRideTokens.HeadlineStyle)
                    if (!verificationPin.isNullOrBlank()) {
                        Spacer(Modifier.width(10.dp))
                        Surface(
                            color = Color(0xFFEFF6FF),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, Color(0xFF93C5FD))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("PIN ", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                                Text(verificationPin, fontSize = 15.sp, fontWeight = FontWeight.Black, color = Color(0xFF1D4ED8), letterSpacing = 2.sp)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                val specs = listOfNotNull(
                    plateNumber.takeIf { it.isNotBlank() },
                    vehicleColor.takeIf { it.isNotBlank() },
                    vehicleModel.takeIf { it.isNotBlank() }
                ).joinToString("  ·  ")
                Text(
                    text = specs.ifBlank { "Fameko Vehicle" },
                    style = FamekoRideTokens.BodyBoldStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(text = driverFirstName, style = FamekoRideTokens.LabelStyle.copy(fontSize = 16.sp))
            }

            Spacer(Modifier.width(12.dp))

            Box(
                modifier = Modifier.size(76.dp),
                contentAlignment = Alignment.TopStart
            ) {
                Box(
                    modifier = Modifier
                        .size(70.dp)
                        .background(FamekoRideTokens.MapPlaceholder, CircleShape)
                        .clip(CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (!driverPhotoUrl.isNullOrEmpty()) {
                        AsyncImage(
                            model = driverPhotoUrl,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = FamekoRideTokens.SecondaryText,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(25.dp)
                        .background(FamekoRideTokens.BrandGreen, CircleShape)
                        .clickable(onClick = onChatClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Comment,
                        contentDescription = "Chat",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                    if (hasUnreadMessage) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 1.dp, y = (-1).dp)
                                .size(7.dp)
                                .background(FamekoRideTokens.AmberDot, CircleShape)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FamekoSearchingCard(
    searchMessage: String = "Connecting to nearest Fameko driver",
    modifier: Modifier = Modifier
) {
    FamekoCard(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(FamekoRideTokens.MintFill, CircleShape)
                    .border(2.dp, FamekoRideTokens.BrandGreen, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .background(FamekoRideTokens.BrandGreen, CircleShape)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = "Finding your driver...",
                    style = FamekoRideTokens.SectionTitleStyle
                )
                Text(
                    text = searchMessage,
                    style = FamekoRideTokens.LabelStyle
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        LinearProgressIndicator(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape),
            color = FamekoRideTokens.BrandGreen,
            trackColor = FamekoRideTokens.ProgressTrack
        )
    }
}

@Composable
fun FamekoRouteCard(
    pickupAddress: String = "Temple Street 2, Accra",
    destinationAddress: String = "Great Garden Hotel, Accra",
    onEditClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    FamekoCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Route",
                style = FamekoRideTokens.SectionTitleStyle
            )
            Text(
                text = "Edit",
                modifier = Modifier.clickable(onClick = onEditClick),
                style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = FamekoRideTokens.BrandGreen)
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(11.dp)
            ) {
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .background(Color.White, CircleShape)
                        .border(2.dp, FamekoRideTokens.BrandGreen, CircleShape)
                )
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(36.dp)
                        .background(FamekoRideTokens.BrandGreen)
                )
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .background(FamekoRideTokens.PrimaryText, CircleShape)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = pickupAddress,
                    style = FamekoRideTokens.BodyStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(20.dp))
                Text(
                    text = destinationAddress,
                    style = FamekoRideTokens.BodyStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun FamekoPaymentCard(
    paymentCategory: String = "Category: Basic",
    paymentMethodName: String = "Cash",
    fareText: String = "GH₵19",
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    FamekoCard(modifier = modifier) {
        Text(
            text = "Payment method",
            style = FamekoRideTokens.SectionTitleStyle
        )
        Text(
            text = paymentCategory,
            style = FamekoRideTokens.LabelStyle
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Payments,
                contentDescription = null,
                tint = FamekoRideTokens.BrandGreen,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = paymentMethodName,
                style = FamekoRideTokens.BodyBoldStyle
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = fareText,
                style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = FamekoRideTokens.PrimaryText)
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = FamekoRideTokens.SecondaryText,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun FamekoMoreCard(
    isDriverAssigned: Boolean = false,
    onShareRide: () -> Unit = {},
    onContact: () -> Unit = {},
    onCancelRide: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    FamekoCard(modifier = modifier) {
        Text(
            text = "More",
            style = FamekoRideTokens.SectionTitleStyle
        )
        Spacer(Modifier.height(4.dp))
        
        FamekoMoreRow(
            icon = Icons.Default.Share,
            label = "Share ride details",
            isDestructive = false,
            onClick = onShareRide
        )
        
        FamekoMoreRow(
            icon = Icons.Default.Phone,
            label = if (isDriverAssigned) "Contact driver" else "Contact support",
            isDestructive = false,
            onClick = onContact
        )
        
        FamekoMoreRow(
            icon = Icons.Default.Close,
            label = "Cancel ride",
            isDestructive = true,
            onClick = onCancelRide
        )
    }
}

@Composable
private fun FamekoMoreRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    val textColor = if (isDestructive) Color(0xFFDC2626) else FamekoRideTokens.PrimaryText
    val iconColor = if (isDestructive) Color(0xFFDC2626) else FamekoRideTokens.SecondaryText
    val chevronColor = if (isDestructive) Color(0xFFDC2626) else FamekoRideTokens.SecondaryText

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            style = FamekoRideTokens.BodyStyle.copy(color = textColor),
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = chevronColor,
            modifier = Modifier.size(20.dp)
        )
    }
}






private fun calculateDistanceKm(lat1: Double?, lng1: Double?, lat2: Double?, lng2: Double?): Double? {
    if (lat1 == null || lng1 == null || lat2 == null || lng2 == null) return null
    if (lat1 == 0.0 || lng1 == 0.0 || lat2 == 0.0 || lng2 == 0.0) return null
    val dLat = Math.toRadians(lat2 - lat1)
    val dLng = Math.toRadians(lng2 - lng1)
    val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
            Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
            Math.sin(dLng / 2) * Math.sin(dLng / 2)
    val c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
    return 6371.0 * c
}

@Composable
fun SearchingSheetContent(viewModel: CustomerMapViewModel, onCancel: () -> Unit) {
    val pickup = viewModel.pickupLocation.ifBlank { "Pickup Location" }
    val dropoff = viewModel.dropOffLocation.ifBlank { "Destination" }
    val eFare = viewModel.estimatedFare ?: viewModel.finalFare
    val fare = if (eFare > 0) "GH₵${eFare.toInt()}" else "GH₵19"

    FamekoBottomSheetLayout {
        FamekoSearchingCard(
            searchMessage = viewModel.searchMessage.ifBlank { "Connecting to nearest Fameko driver" }
        )
        FamekoRouteCard(
            pickupAddress = pickup,
            destinationAddress = dropoff,
            onEditClick = { viewModel.navigateTo(com.example.famekodriver.customer.CustomerScreen.RouteSelection) }
        )
        FamekoPaymentCard(
            paymentCategory = "Category: Basic",
            paymentMethodName = viewModel.selectedPaymentMethod.ifBlank { "Cash" },
            fareText = fare
        )
        FamekoMoreCard(
            isDriverAssigned = false,
            onShareRide = { },
            onContact = { viewModel.navigateTo(com.example.famekodriver.customer.CustomerScreen.Support) },
            onCancelRide = onCancel
        )
    }
}

@Composable
fun DriverInfoSheetContent(
    data: OrderStatusResponse, 
    orderId: Int, 
    serviceType: ServiceType,
    onNavigateToChat: (Int, String) -> Unit, 
    onCancel: () -> Unit, 
    onInitiateCall: () -> Unit,
    onShareTrip: () -> Unit
) {
    val driverName = data.driverName ?: "Your Driver"
    val driverFirstName = driverName.split(" ").firstOrNull() ?: "Driver"
    val plate = data.driverVehicleNumber ?: "AD 6919-26"
    val color = "Gray"
    val model = data.driverVehicleModel?.takeIf { it.isNotBlank() } ?: data.driverVehicle ?: "Toyota Vitz"
    val pickupAddr = data.pickupLocation?.takeIf { it.isNotBlank() } ?: "Pickup Location"
    val dropoffAddr = data.dropOffLocation?.takeIf { it.isNotBlank() } ?: "Destination"
    val currentFare = data.fare
    val fareStr = if (currentFare != null && currentFare > 0) "GH₵${currentFare.toInt()}" else "GH₵19"
    val pin = data.verificationPin

    val statusUpper = data.status?.uppercase() ?: "ASSIGNED"
    val (etaLabel, etaStr) = when (statusUpper) {
        "ARRIVED" -> Pair("Driver Status", "Arrived")
        "IN_TRANSIT", "ON_TRIP" -> {
            val dist = calculateDistanceKm(data.driverLat, data.driverLng, data.dropOffLat, data.dropOffLng)
            val mins = if (dist != null) (dist * 2.5).toInt().coerceAtLeast(1) else 12
            Pair("Arriving in", "$mins min")
        }
        else -> {
            val dist = calculateDistanceKm(data.driverLat, data.driverLng, data.pickupLat, data.pickupLng)
            val mins = if (dist != null) (dist * 2.5).toInt().coerceAtLeast(1) else 10
            Pair("Pickup in", "$mins min")
        }
    }

    FamekoBottomSheetLayout {
        FamekoAssignedDriverCard(
            etaLabel = etaLabel,
            etaText = etaStr,
            plateNumber = plate,
            vehicleColor = color,
            vehicleModel = model,
            driverFirstName = driverFirstName,
            driverPhotoUrl = data.driverProfilePic,
            verificationPin = pin,
            hasUnreadMessage = false,
            onChatClick = { onNavigateToChat(orderId, driverName) }
        )
        FamekoRouteCard(
            pickupAddress = pickupAddr,
            destinationAddress = dropoffAddr
        )
        FamekoPaymentCard(
            paymentCategory = "Category: Basic",
            paymentMethodName = "Cash",
            fareText = fareStr
        )
        FamekoMoreCard(
            isDriverAssigned = true,
            onShareRide = onShareTrip,
            onContact = onInitiateCall,
            onCancelRide = onCancel
        )
    }
}
