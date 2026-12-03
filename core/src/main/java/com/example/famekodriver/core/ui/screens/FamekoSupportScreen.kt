package com.example.famekodriver.core.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Headset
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
import java.util.TimeZone

/**
 * Modern, clean, brand-new Fameko Support Chat Presentation.
 * Designed with a fresh layout hierarchy, proper inset keyboard handling,
 * and Material 3 components.
 */
@Composable
fun FamekoSupportScreen(
    userType: String = "driver",
    initialTopic: String = "",
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val repository = remember { DriverRepository.getInstance() }
    val sessionManager = remember { SessionManager(context) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val userId = if (userType.equals("customer", ignoreCase = true)) {
        sessionManager.getCustomerId()?.toIntOrNull() ?: sessionManager.getDriverId()?.toIntOrNull() ?: 1
    } else {
        sessionManager.getDriverId()?.toIntOrNull() ?: 1
    }
    
    val supportConvId = if (userType.equals("customer", ignoreCase = true)) {
        2000000 + userId
    } else {
        1000000 + userId
    }

    var messages by remember { mutableStateOf<List<Message>>(emptyList()) }
    var newMessageText by rememberSaveable { mutableStateOf(initialTopic) }
    var isLoading by remember { mutableStateOf(true) }
    var isSending by remember { mutableStateOf(false) }

    val suggestionTopics = remember {
        listOf("Trip Issue", "Payment & Fare", "Account & Documents", "Safety")
    }

    fun sendMessage(textToSend: String) {
        val text = textToSend.trim()
        if (text.isBlank() || isSending) return
        isSending = true
        scope.launch {
            repository.sendSupportMessage(userId, text, userType = userType).onSuccess { sentMsg ->
                if (messages.none { it.id == sentMsg.id && it.id > 0 }) {
                    messages = messages + sentMsg
                }
                isSending = false
            }.onFailure {
                isSending = false
                Toast.makeText(context, "Failed to send message", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(Unit) {
        repository.getSupportChatHistory(userId, userType = userType).onSuccess {
            messages = it.ifEmpty {
                listOf(
                    Message(
                        id = -1,
                        conversationId = supportConvId,
                        senderType = "support",
                        senderId = 0,
                        body = "Hi! Welcome to Fameko Support. How can we help you today?",
                        createdAt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                            timeZone = TimeZone.getTimeZone("UTC")
                        }.format(Date()),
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
                    createdAt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }.format(Date()),
                    read = true
                )
            )
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        repository.events.collect { event ->
            if (event is FamekoEvent.NewMessage && event.message.conversationId == supportConvId) {
                if (messages.none { it.id == event.message.id && it.id > 0 }) {
                    messages = messages + event.message
                }
            }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
    ) {
        FamekoSupportHeader(
            onBack = onBack,
            onHelpClick = { Toast.makeText(context, "Fameko Help Center", Toast.LENGTH_SHORT).show() },
            onMoreClick = { Toast.makeText(context, "Options", Toast.LENGTH_SHORT).show() }
        )

        SupportConversationList(
            messages = messages,
            currentUserType = userType,
            isLoading = isLoading,
            listState = listState,
            modifier = Modifier.weight(1f)
        )

        Surface(
            color = Color.White,
            shadowElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                SupportQuickReplies(
                    topics = suggestionTopics,
                    onTopicClick = { topic -> sendMessage(topic) },
                    isSending = isSending
                )

                SupportMessageComposer(
                    text = newMessageText,
                    onTextChange = { newMessageText = it },
                    onSend = { text ->
                        newMessageText = ""
                        sendMessage(text)
                    },
                    onAttachmentClick = { Toast.makeText(context, "Attachment options", Toast.LENGTH_SHORT).show() },
                    onMicClick = { Toast.makeText(context, "Voice message", Toast.LENGTH_SHORT).show() },
                    isSending = isSending
                )
            }
        }
    }
}

@Composable
fun FamekoSupportHeader(
    onBack: () -> Unit,
    onHelpClick: () -> Unit = {},
    onMoreClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.White,
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color(0xFF0F172A)
                )
            }
            Box {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFFECFDF5),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Headset,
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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Fameko Support",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF10B981))
                    )
                    Text(
                        text = "Online",
                        fontSize = 12.sp,
                        color = Color(0xFF10B981),
                        fontWeight = FontWeight.Medium
                    )
                    Text("·", fontSize = 12.sp, color = Color(0xFF64748B))
                    Text(
                        text = "Help Center",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B),
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            IconButton(onClick = onHelpClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                    contentDescription = "Help",
                    tint = Color(0xFF64748B),
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(onClick = onMoreClick) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "More",
                    tint = Color(0xFF64748B),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
fun SupportConversationList(
    messages: List<Message>,
    currentUserType: String,
    isLoading: Boolean,
    listState: LazyListState,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFFF8FAFC))
    ) {
        if (isLoading && messages.isEmpty()) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = Color(0xFF059669)
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
            ) {
                var lastDate = ""
                items(messages, key = { it.id }) { msg ->
                    val isMe = when (currentUserType.lowercase()) {
                        "customer" -> msg.senderType.equals("customer", ignoreCase = true) || msg.senderType.equals("user", ignoreCase = true)
                        "driver" -> msg.senderType.equals("driver", ignoreCase = true) || msg.senderType.equals("user", ignoreCase = true)
                        else -> false
                    }

                    val (dateStr, timeStr) = try {
                        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                            timeZone = TimeZone.getTimeZone("UTC")
                        }
                        val date = format.parse(msg.createdAt)
                        if (date != null) {
                            val d = SimpleDateFormat("d MMM", Locale.US).format(date).uppercase()
                            val t = SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
                            d to t
                        } else "" to ""
                    } catch (_: Exception) { "" to "" }

                    if (dateStr != lastDate && dateStr.isNotEmpty()) {
                        lastDate = dateStr
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                color = Color(0xFFE2E8F0),
                                shape = CircleShape
                            ) {
                                Text(
                                    text = dateStr,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF475569)
                                )
                            }
                        }
                    }

                    if (isMe) {
                        OutgoingCustomerMessage(message = msg, time = timeStr)
                    } else {
                        IncomingSupportMessage(message = msg, time = timeStr)
                    }
                }
            }
        }
    }
}

@Composable
fun IncomingSupportMessage(
    message: Message,
    time: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = CircleShape,
            color = Color(0xFFECFDF5),
            modifier = Modifier
                .size(32.dp)
                .padding(top = 2.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Headset,
                    contentDescription = null,
                    tint = Color(0xFF059669),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Surface(
            color = Color.White,
            contentColor = Color(0xFF0F172A),
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 18.dp),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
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

@Composable
fun OutgoingCustomerMessage(
    message: Message,
    time: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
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
                        color = Color.White.copy(alpha = 0.85f)
                    )
                    Icon(
                        imageVector = Icons.Default.DoneAll,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SupportQuickReplies(
    topics: List<String>,
    onTopicClick: (String) -> Unit,
    isSending: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        topics.forEach { topic ->
            Surface(
                onClick = { if (!isSending) onTopicClick(topic) },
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
}

@Composable
fun SupportMessageComposer(
    text: String,
    onTextChange: (String) -> Unit,
    onSend: (String) -> Unit,
    onAttachmentClick: () -> Unit = {},
    onMicClick: () -> Unit = {},
    isSending: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 10.dp)
            .fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            onClick = onAttachmentClick,
            shape = CircleShape,
            color = Color(0xFFF1F5F9),
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add attachment",
                    tint = Color(0xFF475569),
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        TextField(
            value = text,
            onValueChange = onTextChange,
            modifier = Modifier.weight(1f),
            placeholder = { Text("How can we help?", fontSize = 14.sp, color = Color(0xFF94A3B8)) },
            shape = CircleShape,
            trailingIcon = {
                IconButton(onClick = onMicClick) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Voice input",
                        tint = Color(0xFF94A3B8),
                        modifier = Modifier.size(20.dp)
                    )
                }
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

        Surface(
            onClick = {
                if (text.isNotBlank() && !isSending) {
                    onSend(text)
                }
            },
            shape = CircleShape,
            color = Color(0xFF059669),
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send message",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
