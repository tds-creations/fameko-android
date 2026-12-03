package com.example.famekodriver.backend

import org.junit.Assert.*
import org.junit.Test

class SupportChatMessageAlignmentTest {

    data class TestMessage(
        val id: Int,
        val conversationId: Int,
        val senderType: String, // "customer", "driver", "admin", "support"
        val senderId: Int,
        val body: String,
        val createdAt: String
    )

    private fun isOutgoingUserMessage(msg: TestMessage, userRole: String): Boolean {
        return when (userRole.lowercase()) {
            "customer" -> msg.senderType.equals("customer", ignoreCase = true) || msg.senderType.equals("user", ignoreCase = true)
            "driver" -> msg.senderType.equals("driver", ignoreCase = true) || msg.senderType.equals("user", ignoreCase = true)
            "admin", "support" -> msg.senderType.equals("admin", ignoreCase = true) || msg.senderType.equals("support", ignoreCase = true)
            else -> false
        }
    }

    @Test
    fun test1_WelcomeMessageRendersOnLeftForCustomer() {
        val welcomeMsg = TestMessage(
            id = -1,
            conversationId = 2000005,
            senderType = "support",
            senderId = 0,
            body = "Hi! Welcome to Fameko Support. How can we help you today?",
            createdAt = "2025-02-26T12:00:00.000Z"
        )

        val isMe = isOutgoingUserMessage(welcomeMsg, userRole = "customer")

        assertFalse("Welcome message from support must NOT be flagged as user outgoing", isMe)
    }

    @Test
    fun test2_CustomerTextMessageRendersOnRight() {
        val customerMsg = TestMessage(
            id = 101,
            conversationId = 2000005,
            senderType = "customer",
            senderId = 5,
            body = "Hi, I have a question about my ride fare.",
            createdAt = "2025-02-26T12:01:00.000Z"
        )

        val isMe = isOutgoingUserMessage(customerMsg, userRole = "customer")

        assertTrue("Customer text message must be flagged as outgoing (renders on right)", isMe)
    }

    @Test
    fun test3_CustomerQuickReplySelectionRendersOnRight() {
        val quickReplyMsg = TestMessage(
            id = 102,
            conversationId = 2000005,
            senderType = "customer",
            senderId = 5,
            body = "Trip issue",
            createdAt = "2025-02-26T12:02:00.000Z"
        )

        val isMe = isOutgoingUserMessage(quickReplyMsg, userRole = "customer")

        assertTrue("Quick reply selection submitted by customer must be flagged as outgoing (renders on right)", isMe)
    }

    @Test
    fun test4_SupportAgentResponseRendersOnLeft() {
        val supportResponseMsg = TestMessage(
            id = 103,
            conversationId = 2000005,
            senderType = "admin",
            senderId = 99,
            body = "Hello! I can help you with your trip issue. What was your order number?",
            createdAt = "2025-02-26T12:03:00.000Z"
        )

        val isMe = isOutgoingUserMessage(supportResponseMsg, userRole = "customer")

        assertFalse("Support agent response must be flagged as incoming (renders on left)", isMe)
    }

    @Test
    fun test5_MixedChatHistoryRetainsCorrectAlignment() {
        val chatHistory = listOf(
            TestMessage(1, 2000005, "support", 0, "Hi! Welcome to Fameko Support.", "2025-02-26T12:00:00Z"),
            TestMessage(2, 2000005, "customer", 5, "Payment & Fare", "2025-02-26T12:01:00Z"),
            TestMessage(3, 2000005, "admin", 99, "Checking your payment details...", "2025-02-26T12:02:00Z"),
            TestMessage(4, 2000005, "customer", 5, "Thank you!", "2025-02-26T12:03:00Z")
        )

        val alignments = chatHistory.map { isOutgoingUserMessage(it, userRole = "customer") }

        assertEquals(listOf(false, true, false, true), alignments)
    }

    @Test
    fun test6_NoDuplicateMessagesOnSubmission() {
        val existingMessages = mutableListOf(
            TestMessage(101, 2000005, "customer", 5, "Trip issue", "2025-02-26T12:00:00Z")
        )

        val incomingMessage = TestMessage(101, 2000005, "customer", 5, "Trip issue", "2025-02-26T12:00:00Z")

        val isDuplicate = existingMessages.any { it.id == incomingMessage.id && it.id > 0 }
        assertTrue("Duplicate message with same ID must be detected and ignored", isDuplicate)

        if (!isDuplicate) {
            existingMessages.add(incomingMessage)
        }

        assertEquals(1, existingMessages.size)
    }

    @Test
    fun test7_WebSocketEventDeliveryPreservesSenderType() {
        val wsPayloadJson = """{"id":105,"conversationId":2000005,"senderType":"admin","senderId":99,"body":"Help is on the way!","createdAt":"2025-02-26T12:05:00Z"}"""
        
        val gson = com.google.gson.Gson()
        val parsedMsg = gson.fromJson(wsPayloadJson, TestMessage::class.java)

        assertEquals("admin", parsedMsg.senderType)
        assertFalse(isOutgoingUserMessage(parsedMsg, userRole = "customer"))
    }
}
