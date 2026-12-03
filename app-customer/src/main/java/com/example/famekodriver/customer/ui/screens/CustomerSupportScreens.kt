package com.example.famekodriver.customer.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.famekodriver.core.data.SessionManager
import com.example.famekodriver.core.data.repository.DriverRepository
import com.example.famekodriver.core.data.repository.UserRepository
import com.example.famekodriver.core.domain.model.FamekoEvent
import com.example.famekodriver.core.domain.model.Message
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupportScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repository = remember { UserRepository() }
    val sessionManager = remember { SessionManager(context) }
    var tickets by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var showLiveChat by remember { mutableStateOf(false) }
    var selectedTopic by remember { mutableStateOf("") }

    if (showLiveChat) {
        CustomerLiveSupportChatScreen(
            initialTopic = selectedTopic,
            onBack = { showLiveChat = false }
        )
        return
    }
    
    LaunchedEffect(Unit) {
        val customerId = sessionManager.getDriverId() ?: "1"
        repository.getSupportTickets(customerId).onSuccess { tickets = it }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Top Header Row
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onBack) {
                                Surface(shape = CircleShape, color = Color(0xFFF1F5F9), modifier = Modifier.size(40.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color(0xFF0F172A), modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Text("Help & Support", fontWeight = FontWeight.Black, fontSize = 20.sp, color = Color(0xFF0F172A))
                        }

                        IconButton(onClick = { Toast.makeText(context, "Support History", Toast.LENGTH_SHORT).show() }) {
                            Surface(shape = CircleShape, color = Color(0xFFF1F5F9), modifier = Modifier.size(40.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.History, contentDescription = "History", tint = Color(0xFF0F172A), modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }

                // Search Bar
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search help articles, topics or trips...", fontSize = 13.sp, color = Color.Gray) },
                        leadingIcon = { Icon(Icons.Default.Search, null, tint = Color.Gray, modifier = Modifier.size(20.dp)) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White,
                            focusedBorderColor = Color(0xFF2563EB),
                            unfocusedBorderColor = Color(0xFFE2E8F0)
                        )
                    )
                }

                // Quick Filter Chips Row
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = { Toast.makeText(context, "Reporting Lost Item...", Toast.LENGTH_SHORT).show() },
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xFFECFDF5),
                            border = BorderStroke(1.dp, Color(0xFFA7F3D0))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(modifier = Modifier.size(6.dp).background(Color(0xFF10B981), CircleShape))
                                Text("Lost Item", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF059669))
                            }
                        }

                        Surface(
                            onClick = { Toast.makeText(context, "Ride Cancellation Help", Toast.LENGTH_SHORT).show() },
                            shape = RoundedCornerShape(20.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Text("Cancel a Ride", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A), modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                        }

                        Surface(
                            onClick = { Toast.makeText(context, "Payment Receipts", Toast.LENGTH_SHORT).show() },
                            shape = RoundedCornerShape(20.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Text("Payment Receipts", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A), modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                        }
                    }
                }

                // Section 1: RECENT INQUIRIES
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("RECENT INQUIRIES", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.Gray, letterSpacing = 1.sp)
                            Text("View All (${tickets.size.takeIf { it > 0 } ?: 3})", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF059669))
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(2.dp),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.width(4.dp).height(50.dp).background(Color(0xFFD97706), RoundedCornerShape(2.dp)))
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("FMK-8291", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                                        Surface(
                                            color = Color(0xFFFEF3C7),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text("● In Review", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text("Overcharged fare on recent ride", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                    Spacer(Modifier.height(2.dp))
                                    Text("Trip from Accra Mall to Osu • Yesterday, 18:45", fontSize = 12.sp, color = Color.Gray)
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFFF1F5F9),
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, null, tint = Color.Gray, modifier = Modifier.size(12.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Section 2: How can we help?
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("How can we help?", fontWeight = FontWeight.Black, fontSize = 20.sp, color = Color(0xFF0F172A))
                        Text("Select a category to find answers or contact an agent", fontSize = 12.sp, color = Color.Gray)
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(2.dp),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column {
                            SupportCategoryRow(
                                icon = Icons.Default.DirectionsCar,
                                iconColor = Color(0xFF10B981),
                                title = "Trip Issues",
                                subtitle = "Report lost item, driver feedback, or fare dispute"
                            )
                            HorizontalDivider(color = Color(0xFFF1F5F9), thickness = 1.dp, modifier = Modifier.padding(horizontal = 16.dp))
                            SupportCategoryRow(
                                icon = Icons.Default.CreditCard,
                                iconColor = Color(0xFF10B981),
                                title = "Payment & Pricing",
                                subtitle = "Receipts, refunds, MoMo payments, and promo issues"
                            )
                            HorizontalDivider(color = Color(0xFFF1F5F9), thickness = 1.dp, modifier = Modifier.padding(horizontal = 16.dp))
                            SupportCategoryRow(
                                icon = Icons.Default.Person,
                                iconColor = Color(0xFF10B981),
                                title = "Account & Profile",
                                subtitle = "Update phone, email, security, and login details"
                            )
                            HorizontalDivider(color = Color(0xFFF1F5F9), thickness = 1.dp, modifier = Modifier.padding(horizontal = 16.dp))
                            SupportCategoryRow(
                                icon = Icons.Default.Shield,
                                iconColor = Color(0xFF10B981),
                                title = "Safety & Security",
                                subtitle = "Emergency assistance, ride insurance & trusted contacts"
                            )
                            HorizontalDivider(color = Color(0xFFF1F5F9), thickness = 1.dp, modifier = Modifier.padding(horizontal = 16.dp))
                            SupportCategoryRow(
                                icon = Icons.Default.HelpOutline,
                                iconColor = Color(0xFF10B981),
                                title = "General Questions",
                                subtitle = "How Fameko works, community guidelines and policies"
                            )
                        }
                    }
                }
            }

            // Bottom Sticky Chat Support Bar
            Surface(
                color = Color.White,
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(modifier = Modifier.size(6.dp).background(Color(0xFF10B981), CircleShape))
                        Text("Support team is online • Typically responds in < 2 mins", fontSize = 11.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { showLiveChat = true },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        elevation = ButtonDefaults.buttonElevation(2.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            Icon(Icons.AutoMirrored.Filled.Chat, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Chat with Support", fontWeight = FontWeight.Black, fontSize = 15.sp, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerLiveSupportChatScreen(
    initialTopic: String = "",
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val repository = remember { DriverRepository.getInstance() }
    val sessionManager = remember { SessionManager(context) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val customerId = sessionManager.getCustomerId()?.toIntOrNull() ?: sessionManager.getDriverId()?.toIntOrNull() ?: 1
    val supportConvId = 2000000 + customerId

    var messages by remember { mutableStateOf<List<Message>>(emptyList()) }
    var newMessageText by remember { mutableStateOf(initialTopic) }
    var isLoading by remember { mutableStateOf(true) }

    val suggestionTopics = listOf("Trip issue", "Payment & Fare", "Account & Docs", "Safety & SOS", "General Help")

    LaunchedEffect(Unit) {
        repository.getSupportChatHistory(customerId, userType = "customer").onSuccess {
            messages = it.ifEmpty {
                listOf(
                    Message(
                        id = -1,
                        conversationId = supportConvId,
                        senderType = "support",
                        senderId = 0,
                        body = "Hi! Welcome to Fameko Support. How can we help you today?",
                        createdAt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date()),
                        read = true
                    )
                )
            }
            isLoading = false
            if (messages.isNotEmpty()) {
                delay(100)
                listState.scrollToItem(messages.size - 1)
            }
        }.onFailure {
            messages = listOf(
                Message(
                    id = -1,
                    conversationId = supportConvId,
                    senderType = "support",
                    senderId = 0,
                    body = "Hi! Welcome to Fameko Support. How can we help you today?",
                    createdAt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date()),
                    read = true
                )
            )
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        repository.events.collect { event ->
            if (event is FamekoEvent.NewMessage && event.message.conversationId == supportConvId) {
                messages = messages + event.message
            }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Scaffold(
        containerColor = Color(0xFFF8FAFC),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color(0xFF0F172A))
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFECFDF5),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Mic,
                                        contentDescription = null,
                                        tint = Color(0xFF059669),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF10B981))
                                    .align(Alignment.BottomEnd)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Fameko Support", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Online", fontSize = 12.sp, color = Color(0xFF10B981), fontWeight = FontWeight.Medium)
                                Text("•", fontSize = 12.sp, color = Color(0xFF64748B))
                                Text("Help Center", fontSize = 12.sp, color = Color(0xFF64748B), fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { Toast.makeText(context, "Fameko Help Center", Toast.LENGTH_SHORT).show() }) {
                        Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = "Help", tint = Color(0xFF64748B), modifier = Modifier.size(22.dp))
                    }
                    IconButton(onClick = { Toast.makeText(context, "Options", Toast.LENGTH_SHORT).show() }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More", tint = Color(0xFF64748B), modifier = Modifier.size(22.dp))
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = Color.White,
                shadowElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                ) {
                    // Suggestion Chips Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        suggestionTopics.forEach { topic ->
                            Surface(
                                onClick = {
                                    val topicText = topic.trim()
                                    if (topicText.isNotBlank()) {
                                        scope.launch {
                                            repository.sendSupportMessage(customerId, topicText, userType = "customer").onSuccess { sentMsg ->
                                                if (messages.none { it.id == sentMsg.id && it.id > 0 }) {
                                                    messages = messages + sentMsg
                                                }
                                            }
                                        }
                                    }
                                },
                                shape = CircleShape,
                                color = Color.White,
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                shadowElevation = 0.5.dp
                            ) {
                                Text(
                                    text = topic,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFF0F172A)
                                )
                            }
                        }
                    }

                    // Input Control Row
                    Row(
                        modifier = Modifier
                            .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 12.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Plus Button
                        Surface(
                            onClick = { Toast.makeText(context, "Attachment options", Toast.LENGTH_SHORT).show() },
                            shape = CircleShape,
                            color = Color(0xFFF1F5F9),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Add, contentDescription = "Add", tint = Color(0xFF475569), modifier = Modifier.size(22.dp))
                            }
                        }

                        // Text Field Input
                        TextField(
                            value = newMessageText,
                            onValueChange = { newMessageText = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("How can we help?", fontSize = 14.sp, color = Color(0xFF94A3B8)) },
                            shape = CircleShape,
                            trailingIcon = {
                                Icon(Icons.Default.Mic, contentDescription = "Mic", tint = Color(0xFF94A3B8), modifier = Modifier.size(20.dp))
                            },
                            maxLines = 4,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color(0xFFF1F5F9),
                                unfocusedContainerColor = Color(0xFFF1F5F9),
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                cursorColor = Color(0xFF059669)
                            )
                        )

                        // Send Button
                        Surface(
                            onClick = {
                                if (newMessageText.isNotBlank()) {
                                    val text = newMessageText.trim()
                                    newMessageText = ""
                                    scope.launch {
                                        repository.sendSupportMessage(customerId, text, userType = "customer").onSuccess { sentMsg ->
                                            if (messages.none { it.id == sentMsg.id && it.id > 0 }) {
                                                messages = messages + sentMsg
                                            }
                                        }
                                    }
                                } else {
                                    Toast.makeText(context, "Please type a message", Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = CircleShape,
                            color = Color(0xFF059669),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize().background(Color(0xFFF8FAFC))) {
            if (isLoading && messages.isEmpty()) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center), color = Color(0xFF059669))
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    var lastDate = ""
                    items(messages) { msg ->
                        val isMe = msg.senderType == "customer" || msg.senderType == "user"
                        
                        // Parse timestamp
                        val (dateStr, timeStr) = try {
                            val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
                            val date = format.parse(msg.createdAt)
                            if (date != null) {
                                val d = SimpleDateFormat("MMMM dd, yyyy", Locale.getDefault()).format(date)
                                val t = SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
                                d to t
                            } else "" to ""
                        } catch (e: Exception) { "" to "" }

                        // Date Separator
                        if (dateStr != lastDate && dateStr.isNotEmpty()) {
                            lastDate = dateStr
                            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                Surface(
                                    color = Color(0xFFE2E8F0),
                                    shape = CircleShape
                                ) {
                                    Text(
                                        text = if (dateStr == SimpleDateFormat("MMMM dd, yyyy", Locale.getDefault()).format(Date())) "TODAY" else dateStr.uppercase(),
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF475569)
                                    )
                                }
                            }
                        }

                        SupportMessageBubbleItem(msg, isMe = isMe, time = timeStr)
                    }
                }
            }
        }
    }
}

@Composable
fun SupportMessageBubbleItem(message: Message, isMe: Boolean, time: String) {
    if (isMe) {
        // Outgoing User Message (Right Side - Green)
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.Bottom
        ) {
            Surface(
                color = Color(0xFF059669),
                contentColor = Color.White,
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp),
                modifier = Modifier.widthIn(max = 280.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(
                        text = message.body,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        color = Color.White
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = time.ifEmpty { "Just now" },
                            fontSize = 10.sp,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }
    } else {
        // Incoming Support Message (Left Side - White with Mic Avatar)
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xFFECFDF5),
                modifier = Modifier.size(32.dp).padding(top = 2.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Mic, null, tint = Color(0xFF059669), modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                color = Color.White,
                contentColor = Color(0xFF0F172A),
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 18.dp),
                border = BorderStroke(1.dp, Color(0xFFF1F5F9)),
                shadowElevation = 0.5.dp,
                modifier = Modifier.widthIn(max = 280.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(
                        text = message.body,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        color = Color(0xFF0F172A)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = time.ifEmpty { "Just now" },
                        fontSize = 10.sp,
                        color = Color(0xFF94A3B8)
                    )
                }
            }
        }
    }
}

@Composable
fun SupportCategoryRow(
    icon: ImageVector,
    iconColor: Color,
    title: String,
    subtitle: String
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { Toast.makeText(context, "Help category: $title", Toast.LENGTH_SHORT).show() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = iconColor.copy(alpha = 0.1f),
            modifier = Modifier.size(46.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = iconColor, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = Color.Gray, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, null, tint = Color.LightGray, modifier = Modifier.size(14.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NotificationsScreen(
    notifications: List<FamekoEvent.NotificationReceived>,
    onDelete: (Int) -> Unit,
    onBack: () -> Unit
) {
    var selectedFilter by remember { mutableStateOf("ALL") } // ALL, RIDES, PROMOS, SYSTEM
    var readIds by remember { mutableStateOf(setOf<Int>()) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }

    val filteredNotifications = remember(notifications, selectedFilter) {
        when (selectedFilter) {
            "RIDES" -> notifications.filter { it.type.contains("RIDE", true) || it.type.contains("TRIP", true) || it.type.contains("ORDER", true) }
            "PROMOS" -> notifications.filter { it.type.contains("PROMO", true) || it.type.contains("OFFER", true) }
            "SYSTEM" -> notifications.filter { it.type.contains("SYSTEM", true) || it.type.contains("ERROR", true) || it.type.contains("REGIONAL", true) }
            else -> notifications
        }
    }

    val unreadCount = remember(notifications, readIds) {
        notifications.count { it.id !in readIds }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Notifications", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Color(0xFF0F172A))
                        if (unreadCount > 0) {
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = Color(0xFF2563EB),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = "$unreadCount New",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Surface(shape = CircleShape, color = Color(0xFFF1F5F9), modifier = Modifier.size(38.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color(0xFF0F172A), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                },
                actions = {
                    if (notifications.isNotEmpty()) {
                        IconButton(onClick = {
                            readIds = readIds + notifications.map { it.id }
                        }) {
                            Icon(Icons.Default.DoneAll, contentDescription = "Mark all as read", tint = Color(0xFF2563EB))
                        }
                        IconButton(onClick = { showClearConfirmDialog = true }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Clear all", tint = Color(0xFFEF4444))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
            )
        },
        containerColor = Color(0xFFF8FAFC)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Category Filter Chips Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NotificationFilterChip("All", "ALL", selectedFilter) { selectedFilter = it }
                NotificationFilterChip("Rides & Orders", "RIDES", selectedFilter) { selectedFilter = it }
                NotificationFilterChip("Promos", "PROMOS", selectedFilter) { selectedFilter = it }
                NotificationFilterChip("System Alerts", "SYSTEM", selectedFilter) { selectedFilter = it }
            }

            if (filteredNotifications.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFEFF6FF),
                            modifier = Modifier.size(80.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsNone,
                                    contentDescription = null,
                                    modifier = Modifier.size(40.dp),
                                    tint = Color(0xFF2563EB)
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = if (selectedFilter == "ALL") "No notifications yet" else "No $selectedFilter notifications",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = Color(0xFF0F172A)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "We'll notify you when your trip status changes, exclusive promotions arrive, or important alerts occur.",
                            fontSize = 13.sp,
                            color = Color.Gray,
                            lineHeight = 18.sp,
                            modifier = Modifier.fillMaxWidth(0.85f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredNotifications, key = { it.id }) { notification ->
                        val isUnread = notification.id !in readIds
                        
                        // Icon & Styling based on type
                        val (icon, iconBg, iconColor) = when {
                            notification.type.contains("RIDE", true) || notification.type.contains("TRIP", true) -> 
                                Triple(Icons.Default.DirectionsCar, Color(0xFFEFF6FF), Color(0xFF2563EB))
                            notification.type.contains("PROMO", true) || notification.type.contains("OFFER", true) -> 
                                Triple(Icons.Default.LocalOffer, Color(0xFFFFFBEB), Color(0xFFD97706))
                            notification.type.contains("ERROR", true) || notification.type.contains("ALERT", true) || notification.type.contains("REGIONAL", true) -> 
                                Triple(Icons.Default.Warning, Color(0xFFFEF2F2), Color(0xFFDC2626))
                            notification.type.contains("SUCCESS", true) -> 
                                Triple(Icons.Default.CheckCircle, Color(0xFFECFDF5), Color(0xFF059669))
                            notification.type.contains("DELIVERY", true) || notification.type.contains("PACKAGE", true) -> 
                                Triple(Icons.Default.LocalShipping, Color(0xFFF3E8FF), Color(0xFF9333EA))
                            else -> 
                                Triple(Icons.Default.Notifications, Color(0xFFF1F5F9), Color(0xFF475569))
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isUnread) readIds = readIds + notification.id
                                },
                            colors = CardDefaults.cardColors(
                                containerColor = if (isUnread) Color.White else Color(0xFFF8FAFC)
                            ),
                            shape = RoundedCornerShape(20.dp),
                            elevation = CardDefaults.cardElevation(if (isUnread) 2.dp else 0.dp),
                            border = BorderStroke(1.dp, if (isUnread) Color(0xFFBFDBFE) else Color(0xFFE2E8F0))
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = iconBg,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(22.dp))
                                    }
                                }

                                Spacer(Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = notification.title,
                                                fontWeight = if (isUnread) FontWeight.ExtraBold else FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = Color(0xFF0F172A)
                                            )
                                            if (isUnread) {
                                                Spacer(Modifier.width(6.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(0xFF2563EB))
                                                )
                                            }
                                        }

                                        IconButton(
                                            onClick = { onDelete(notification.id) },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Delete", tint = Color.Gray, modifier = Modifier.size(16.dp))
                                        }
                                    }

                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = notification.message,
                                        color = Color(0xFF334155),
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = notification.createdAt,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.Gray
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text("Clear All Notifications?", fontWeight = FontWeight.Bold) },
            text = { Text("This will permanently remove all notifications from your list.") },
            confirmButton = {
                Button(
                    onClick = {
                        notifications.forEach { onDelete(it.id) }
                        showClearConfirmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text("Clear All", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text("Cancel", color = Color.Gray)
                }
            },
            shape = RoundedCornerShape(20.dp),
            containerColor = Color.White
        )
    }
}

@Composable
private fun NotificationFilterChip(
    label: String,
    value: String,
    selectedValue: String,
    onSelect: (String) -> Unit
) {
    val isSelected = value == selectedValue
    Surface(
        modifier = Modifier.clickable { onSelect(value) },
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) Color(0xFF2563EB) else Color.White,
        border = if (isSelected) null else BorderStroke(1.dp, Color(0xFFE2E8F0)),
        shadowElevation = if (isSelected) 2.dp else 0.dp
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (isSelected) Color.White else Color(0xFF475569),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}
