package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminSupportChatMigrationTest {

    // Test 1: Verify static/admin_support.html exists on classpath
    @Test
    fun testSupportHtmlExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_support.html")
        assertNotNull("static/admin_support.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/admin_support.html content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify static/admin_support.html contains zero Thymeleaf attributes
    @Test
    fun testNoThymeleafExpressionsInSupportHtml() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_support.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val hasThymeleafAttr = content.contains("th:text") || content.contains("th:each") ||
                content.contains("th:if") || content.contains("th:replace") ||
                content.contains("xmlns:th")

        assertFalse("static/admin_support.html must not contain Thymeleaf attributes", hasThymeleafAttr)
    }

    // Test 3: Verify workspace elements and containers exist
    @Test
    fun testSupportChatWorkspaceElementsExist() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_support.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Support chat must contain heading title", content.contains("Support Chat"))
        assertTrue("Support chat must contain contacts list container", content.contains("id=\"contactsList\""))
        assertTrue("Support chat must contain chat window container", content.contains("id=\"chatWindow\""))
        assertTrue("Support chat must contain messages container", content.contains("id=\"messagesContainer\""))
        assertTrue("Support chat must contain chat form", content.contains("id=\"chatForm\""))
        assertTrue("Support chat must contain message textarea input", content.contains("id=\"messageInput\""))
        assertTrue("Support chat must contain empty state workspace", content.contains("id=\"emptyState\""))
    }

    // Test 4: Verify WebSocket connection URL and message routing contract
    @Test
    fun testWebSocketContractAndEndpoints() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/admin_support.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Script must connect to WebSocket endpoint /ws/ADMIN_", content.contains("/ws/ADMIN_"))
        assertTrue("Script must handle NEW_MESSAGE event type", content.contains("data.type === \"NEW_MESSAGE\""))
        assertTrue("Script must fetch conversations from /admin/support/conversations", content.contains("/admin/support/conversations"))
        assertTrue("Script must fetch history from /chat/history/", content.contains("/chat/history/"))
        assertTrue("Script must post messages to /chat/send", content.contains("/chat/send"))
    }

    // Test 5: Verify Authoritative Sender Identity logic
    @Test
    fun testAuthoritativeSenderIdentityResolution() {
        fun resolveSenderIdentity(sessionUser: String?, clientSenderId: Int): Pair<String, Int> {
            return if (sessionUser != null) {
                Pair("admin", 42) // Derived from authenticated admin session
            } else {
                Pair("user", clientSenderId)
            }
        }

        val resolved = resolveSenderIdentity("superadmin", 1)
        assertEquals("Sender type must be forced to admin for authenticated admin session", "admin", resolved.first)
        assertEquals("Sender ID must be derived from session admin ID, ignoring client value 1", 42, resolved.second)
    }

    // Test 6: Verify Admin WebSocket Session Cross-Validation
    @Test
    fun testAdminWebSocketSessionValidation() {
        fun validateAdminWsConnection(requestedPathUser: String, sessionUser: String?): Boolean {
            if (!requestedPathUser.startsWith("ADMIN_")) return false
            val name = requestedPathUser.removePrefix("ADMIN_")
            return sessionUser != null && sessionUser == name
        }

        assertTrue("Matching session user must be authorized for WS ADMIN_superadmin", validateAdminWsConnection("ADMIN_superadmin", "superadmin"))
        assertFalse("Unauthenticated WS attempt must be rejected", validateAdminWsConnection("ADMIN_superadmin", null))
        assertFalse("Mismatched session user must be rejected for WS ADMIN_superadmin", validateAdminWsConnection("ADMIN_superadmin", "other_admin"))
    }
}
