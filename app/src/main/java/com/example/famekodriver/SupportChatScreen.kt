package com.example.famekodriver

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.famekodriver.core.data.SessionManager
import com.example.famekodriver.core.data.repository.DriverRepository
import com.example.famekodriver.core.domain.model.FamekoEvent
import com.example.famekodriver.core.domain.model.Message
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupportChatScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val repository = remember { DriverRepository.getInstance() }
    val sessionManager = remember { SessionManager(context) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var messages by remember { mutableStateOf<List<Message>>(emptyList()) }
    var newMessageText by rememberSaveable { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    val driverId = sessionManager.getDriverId()?.toIntOrNull() ?: 0
    val supportConvId = 1000000 + driverId

    val suggestionTopics = listOf("Trip issue", "Payment & Fare", "Account & Docs", "Safety & SOS", "General Help")

    LaunchedEffect(Unit) {
        repository.getSupportChatHistory(driverId).onSuccess {
            messages = it
            isLoading = false
            if (it.isNotEmpty()) {
                delay(100)
                listState.scrollToItem(it.size - 1)
            }
        }.onFailure {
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
                                            repository.sendSupportMessage(driverId, topicText, userType = "driver").onSuccess { sentMsg ->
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
                                        repository.sendSupportMessage(driverId, text, userType = "driver").onSuccess { sentMsg ->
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
            } else if (messages.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFECFDF5),
                        modifier = Modifier.size(72.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Mic, null, modifier = Modifier.size(36.dp), tint = Color(0xFF059669))
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("Hi! Welcome to Fameko Support.", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                    Text("How can we help you today?", fontSize = 14.sp, color = Color(0xFF64748B), textAlign = TextAlign.Center)
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    var lastDate = ""
                    items(messages) { msg ->
                        val isMe = msg.senderType == "driver" || msg.senderType == "user"
                        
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
