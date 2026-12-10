package com.example.famekodriver

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.famekodriver.core.data.SessionManager
import com.example.famekodriver.core.data.repository.RentalRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FleetNotificationsScreen(
    onOpenDrawer: () -> Unit = {},
    onBack: () -> Unit = {},
    onNavigateToScreen: (targetScreen: String, rentalId: Int?) -> Unit = { _, _ -> },
    onRefreshUnreadCount: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sessionManager = remember { SessionManager(context) }
    val repository = remember { RentalRepository() }

    val ownerIdStr = sessionManager.getDriverId() ?: "1"
    val ownerIdInt = ownerIdStr.toIntOrNull() ?: 1
    val userRole = sessionManager.getUserRole().lowercase()

    var selectedFilter by remember { mutableStateOf("All") }
    var isLoading by remember { mutableStateOf(true) }
    var isError by remember { mutableStateOf(false) }
    var notificationsList by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }

    fun deduplicateNotifications(list: List<Map<String, Any>>): List<Map<String, Any>> {
        val mapById = LinkedHashMap<Int, Map<String, Any>>()
        list.forEach { item ->
            val id = (item["id"] as? Number)?.toInt() ?: (item["notification_id"] as? Number)?.toInt() ?: 0
            if (id > 0) {
                mapById[id] = item
            }
        }
        return mapById.values.toList().sortedByDescending { (it["id"] as? Number)?.toInt() ?: 0 }
    }

    fun loadNotifications() {
        isLoading = true
        isError = false
        scope.launch {
            repository.getUserNotifications(ownerIdInt, userRole).onSuccess { list ->
                notificationsList = deduplicateNotifications(list)
                isLoading = false
                onRefreshUnreadCount()
            }.onFailure {
                notificationsList = emptyList()
                isLoading = false
                isError = false
            }
        }
    }

    LaunchedEffect(ownerIdInt, userRole) {
        // Reset cached state when account/role changes
        notificationsList = emptyList()
        loadNotifications()
    }

    val filteredNotifications = remember(notificationsList, selectedFilter) {
        if (selectedFilter == "All" || selectedFilter.startsWith("All")) {
            notificationsList
        } else {
            notificationsList.filter { item ->
                val type = item["type"]?.toString() ?: ""
                when (selectedFilter) {
                    "Requests" -> type.contains("Request", true) || type.contains("PENDING", true)
                    "Handover & Active" -> type.contains("Active", true) || type.contains("APPROVED", true) || type.contains("BOOKED", true)
                    "Returns & Completed" -> type.contains("Return", true) || type.contains("COMPLETED", true) || type.contains("ENDED", true)
                    else -> true
                }
            }
        }
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text("Clear All Notifications", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to delete all notifications? This action cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirmDialog = false
                    scope.launch {
                        repository.clearUserNotifications(ownerIdInt, userRole).onSuccess {
                            notificationsList = emptyList()
                            onRefreshUnreadCount()
                            Toast.makeText(context, "Inbox cleared", Toast.LENGTH_SHORT).show()
                        }
                    }
                }) {
                    Text("Clear All", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header Bar
            Surface(
                color = Color.White,
                modifier = Modifier.fillMaxWidth(),
                shadowElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onOpenDrawer) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = "Menu",
                                tint = Color(0xFF1D4ED8),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Rental Notifications",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = Color(0xFF0F172A)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            scope.launch {
                                repository.markAllNotificationsAsRead(ownerIdInt, userRole)
                                loadNotifications()
                                onRefreshUnreadCount()
                                Toast.makeText(context, "All marked as read", Toast.LENGTH_SHORT).show()
                            }
                        }) {
                            Text("Mark all read", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF1D4ED8))
                        }

                        if (notificationsList.isNotEmpty()) {
                            IconButton(onClick = { showClearConfirmDialog = true }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Clear all", tint = Color(0xFFEF4444), modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color(0xFF1D4ED8))
                }
            } else if (isError) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Failed to load notifications", fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                        Button(
                            onClick = { loadNotifications() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8))
                        ) {
                            Text("Retry", color = Color.White)
                        }
                    }
                }
            } else {
                // Scrollable Content
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Filter Chips Row
                    item {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val filters = listOf("All (${notificationsList.size})", "Requests", "Handover & Active", "Returns & Completed")
                            items(filters) { filterLabel ->
                                val isSelected = (selectedFilter == "All" && filterLabel.startsWith("All")) || selectedFilter == filterLabel

                                Surface(
                                    onClick = { selectedFilter = if (filterLabel.startsWith("All")) "All" else filterLabel },
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (isSelected) Color(0xFF1D4ED8) else Color.White,
                                    border = if (isSelected) null else BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                    shadowElevation = if (isSelected) 2.dp else 0.dp
                                ) {
                                    Text(
                                        text = filterLabel,
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White else Color(0xFF334155)
                                    )
                                }
                            }
                        }
                    }

                    if (filteredNotifications.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp).fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.NotificationsNone, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(36.dp))
                                    Text("No notifications yet", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                    Text("Rental booking requests and status alerts will appear here.", fontSize = 12.sp, color = Color(0xFF64748B))
                                }
                            }
                        }
                    } else {
                        // Notifications List
                        items(filteredNotifications, key = { (it["id"] as? Number)?.toInt() ?: (it["notification_id"] as? Number)?.toInt() ?: System.identityHashCode(it) }) { item ->
                            val notifId = (item["id"] as? Number)?.toInt() ?: 0
                            val title = item["title"]?.toString() ?: ""
                            val text = item["message"]?.toString() ?: item["text"]?.toString() ?: ""
                            val type = item["type"]?.toString() ?: ""
                            val time = item["time"]?.toString() ?: item["created_at"]?.toString() ?: ""
                            val isUnread = (item["is_unread"] as? Boolean) ?: (item["is_read"] == false)
                            val rentalId = (item["rental_id"] as? Number)?.toInt()
                            val targetScreen = item["target_screen"]?.toString() ?: "REQUESTS"

                            val visuals = when {
                                type.contains("Request", true) || type.contains("PENDING", true) -> NotificationVisuals(Icons.Default.NotificationsActive, Color(0xFFFFEDD5), Color(0xFFFFEDD5), Color(0xFFC2410C))
                                type.contains("Approved", true) || type.contains("Confirmed", true) || type.contains("BOOKED", true) -> NotificationVisuals(Icons.Default.CheckCircle, Color(0xFFEFF6FF), Color(0xFFEFF6FF), Color(0xFF1D4ED8))
                                type.contains("Declined", true) || type.contains("REJECTED", true) -> NotificationVisuals(Icons.Default.Cancel, Color(0xFFFEE2E2), Color(0xFFFEE2E2), Color(0xFFB91C1C))
                                type.contains("Handover", true) -> NotificationVisuals(Icons.Default.Schedule, Color(0xFFEFF6FF), Color(0xFFEFF6FF), Color(0xFF1D4ED8))
                                type.contains("Active", true) -> NotificationVisuals(Icons.Default.VpnKey, Color(0xFFEFF6FF), Color(0xFFEFF6FF), Color(0xFF1D4ED8))
                                type.contains("Return", true) -> NotificationVisuals(Icons.AutoMirrored.Filled.AssignmentReturn, Color(0xFFFFEDD5), Color(0xFFFFEDD5), Color(0xFFC2410C))
                                type.contains("Completed", true) -> NotificationVisuals(Icons.Default.CheckCircle, Color(0xFFEFF6FF), Color(0xFFEFF6FF), Color(0xFF1D4ED8))
                                else -> NotificationVisuals(Icons.Default.EventBusy, Color(0xFFFEE2E2), Color(0xFFFEE2E2), Color(0xFFB91C1C))
                            }

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (notifId > 0 && isUnread) {
                                            scope.launch {
                                                repository.markNotificationAsRead(notifId, ownerIdInt, userRole)
                                                loadNotifications()
                                                onRefreshUnreadCount()
                                            }
                                        }
                                        onNavigateToScreen(targetScreen, rentalId)
                                    },
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Surface(shape = RoundedCornerShape(12.dp), color = visuals.iconBg, modifier = Modifier.size(42.dp)) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(visuals.icon, null, tint = visuals.badgeColor, modifier = Modifier.size(20.dp))
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(color = visuals.badgeBg, shape = RoundedCornerShape(6.dp)) {
                                                Text("• $type", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = visuals.badgeColor, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                            }

                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(time, fontSize = 11.sp, color = Color(0xFF64748B))
                                                if (isUnread) {
                                                    Box(modifier = Modifier.size(8.dp).background(Color(0xFF1D4ED8), CircleShape))
                                                }
                                            }
                                        }

                                        Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                        Text(text, fontSize = 12.sp, color = Color(0xFF475569), lineHeight = 16.sp)
                                    }

                                    IconButton(
                                        onClick = {
                                            if (notifId > 0) {
                                                scope.launch {
                                                    repository.deleteNotification(notifId, ownerIdInt, userRole)
                                                    loadNotifications()
                                                    onRefreshUnreadCount()
                                                }
                                            }
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Delete", tint = Color(0xFF94A3B8), modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

data class NotificationVisuals(
    val icon: ImageVector,
    val iconBg: Color,
    val badgeBg: Color,
    val badgeColor: Color
)
