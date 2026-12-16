package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import org.thymeleaf.TemplateEngine
import org.thymeleaf.context.Context
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver

class AdminManageTemplateTest {

    private val templateEngine: TemplateEngine by lazy {
        TemplateEngine().apply {
            setTemplateResolver(ClassLoaderTemplateResolver().apply {
                prefix = "templates/"
                suffix = ".html"
                characterEncoding = "utf-8"
                isCacheable = false
            })
        }
    }

    // Test 1: Render admin_manage without query parameters (Null Safety Test)
    @Test
    fun testRenderAdminManageWithoutQueryParameters() {
        val context = Context().apply {
            setVariable("admins", emptyList<Map<String, Any>>())
            setVariable("activePage", "admins")
            setVariable("admin", mapOf("username" to "superadmin", "role" to "SUPERADMIN", "region" to "Greater Accra"))
            setVariable("accountSuccess", false)
            setVariable("accountError", "")
        }

        val renderedHtml = templateEngine.process("admin_manage", context)
        assertNotNull(renderedHtml)
        assertTrue("Template should render header", renderedHtml.contains("Regional Admin Management"))
        assertFalse("Success banner should NOT be rendered when false", renderedHtml.contains("Your account profile and login credentials have been updated successfully!"))
    }

    // Test 2: Render admin_manage with accountSuccess = true
    @Test
    fun testRenderAdminManageWithAccountSuccess() {
        val context = Context().apply {
            setVariable("admins", emptyList<Map<String, Any>>())
            setVariable("activePage", "admins")
            setVariable("admin", mapOf("username" to "superadmin", "role" to "SUPERADMIN"))
            setVariable("accountSuccess", true)
            setVariable("accountError", "")
        }

        val renderedHtml = templateEngine.process("admin_manage", context)
        assertNotNull(renderedHtml)
        assertTrue("Success banner MUST be rendered when accountSuccess is true", renderedHtml.contains("Your account profile and login credentials have been updated successfully!"))
    }

    // Test 3: Render admin_manage with accountError = "Invalid Password"
    @Test
    fun testRenderAdminManageWithAccountError() {
        val errorMessage = "Incorrect current password provided."
        val context = Context().apply {
            setVariable("admins", emptyList<Map<String, Any>>())
            setVariable("activePage", "admins")
            setVariable("admin", mapOf("username" to "superadmin", "role" to "SUPERADMIN"))
            setVariable("accountSuccess", false)
            setVariable("accountError", errorMessage)
        }

        val renderedHtml = templateEngine.process("admin_manage", context)
        assertNotNull(renderedHtml)
        assertTrue("Error banner MUST display error message", renderedHtml.contains(errorMessage))
    }
}
