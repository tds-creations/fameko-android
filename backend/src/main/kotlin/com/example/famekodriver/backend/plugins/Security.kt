package com.example.famekodriver.backend.plugins

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.sessions.*
import io.ktor.server.response.*
import io.ktor.server.request.*
import kotlinx.serialization.Serializable
import com.example.famekodriver.backend.db.DatabaseRepository

@Serializable
data class AdminSession(val username: String, val role: String, val region: String?, val canViewAnalytics: Boolean = true, val csrfToken: String = "")
data class AdminPrincipal(val username: String, val role: String, val region: String?, val canViewAnalytics: Boolean = true, val csrfToken: String = "") : Principal

fun Application.configureSecurity() {
    val isProd = System.getenv("RAILWAY_ENVIRONMENT") != null || System.getenv("IS_PRODUCTION") == "true" || System.getenv("ENVIRONMENT") == "production"

    install(Sessions) {
        cookie<AdminSession>("ADMIN_SESSION") {
            cookie.path = "/"
            cookie.maxAgeInSeconds = 3600 * 24 // 24 hours
            cookie.httpOnly = true
            cookie.secure = isProd
            cookie.extensions["SameSite"] = "Lax"
        }
    }

    install(Authentication) {
        session<AdminSession>("admin-auth") {
            validate { session ->
                val currentAdmin = DatabaseRepository.getAdminAccountByUsername(session.username)
                if (currentAdmin != null && currentAdmin["is_active"] == true) {
                    AdminPrincipal(
                        currentAdmin["username"].toString(),
                        currentAdmin["role"].toString(),
                        currentAdmin["region"] as? String,
                        session.canViewAnalytics,
                        session.csrfToken
                    )
                } else null
            }
            challenge {
                val accept = call.request.header(HttpHeaders.Accept) ?: ""
                if (accept.contains("application/json") || call.request.contentType().match(ContentType.Application.Json)) {
                    call.respond(HttpStatusCode.Unauthorized, mapOf("success" to false, "message" to "Session expired"))
                } else {
                    call.respondRedirect("/admin/login")
                }
            }
        }

        form("auth-form") {
            userParamName = "username"
            passwordParamName = "password"
            validate { credentials ->
                DatabaseRepository.validateAdmin(credentials.name, credentials.password)
            }
            challenge {
                call.respondRedirect("/admin/login?error=invalid")
            }
        }
    }
}
