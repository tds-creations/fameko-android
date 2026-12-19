package com.example.famekodriver.backend.test

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream

class AdminLoginMigrationTest {

    // Test 1: Verify static/login.html exists and loads cleanly
    @Test
    fun testLoginHtmlExistsOnClasspath() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/login.html")
        assertNotNull("static/login.html must exist on classpath", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/login.html content must not be blank", content.isNotBlank())
    }

    // Test 2: Verify static/login.html contains zero Thymeleaf expressions
    @Test
    fun testNoThymeleafExpressionsInLoginHtml() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/login.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        val hasThymeleafAttr = content.contains("th:text") || content.contains("th:each") ||
                content.contains("th:if") || content.contains("th:replace") ||
                content.contains("th:action") || content.contains("xmlns:th")

        assertFalse("static/login.html must not contain Thymeleaf attributes or namespaces", hasThymeleafAttr)
    }

    // Test 3: Verify form fields and action match backend authentication requirement
    @Test
    fun testFormFieldsAndAction() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/login.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("Form action must target /admin/login", content.contains("action=\"/admin/login\""))
        assertTrue("Form method must be post", content.contains("method=\"post\""))
        assertTrue("Username input field must exist", content.contains("name=\"username\""))
        assertTrue("Password input field must exist", content.contains("name=\"password\""))
        assertTrue("Submit button must exist", content.contains("type=\"submit\""))
    }

    // Test 4: Verify static CSS asset exists
    @Test
    fun testAdminCssExists() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/css/admin.css")
        assertNotNull("static/css/admin.css must exist", stream)
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
        assertTrue("static/css/admin.css must define primary color variable", content.contains("--primary-color"))
    }

    // Test 5: Verify double-submission prevention and error banner handling in JS
    @Test
    fun testFrontendJavaScriptBehavior() {
        val stream: InputStream? = javaClass.classLoader.getResourceAsStream("static/login.html")
        val content = stream?.bufferedReader()?.use { it.readText() } ?: ""

        assertTrue("JS script must handle error query parameter", content.contains("urlParams.has('error')"))
        assertTrue("JS script must handle expired query parameter", content.contains("urlParams.has('expired')"))
        assertTrue("JS script must disable submit button on submission", content.contains("submitBtn.disabled = true"))
        assertFalse("Script must not store passwords in localStorage", content.contains("localStorage.setItem('password'"))
        assertFalse("Script must not store passwords in sessionStorage", content.contains("sessionStorage.setItem('password'"))
    }
}
