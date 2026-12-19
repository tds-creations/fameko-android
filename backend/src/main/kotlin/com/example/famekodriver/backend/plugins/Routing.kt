package com.example.famekodriver.backend.plugins

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.sessions.*
import io.ktor.server.http.content.*
import io.ktor.http.content.*
import com.example.famekodriver.backend.services.H3Helper
import com.example.famekodriver.backend.services.RedisManager
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.CoroutineScope
import com.example.famekodriver.core.domain.model.*
import com.example.famekodriver.backend.services.IntelligenceService
import com.example.famekodriver.backend.services.SimulationParams
import kotlinx.coroutines.runBlocking
import com.example.famekodriver.backend.db.DatabaseRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import io.ktor.server.websocket.*
import io.ktor.websocket.*
import java.util.concurrent.ConcurrentHashMap
import java.text.SimpleDateFormat
import java.util.Locale
import java.time.LocalDate
import java.net.HttpURLConnection
import java.net.URL
import java.io.OutputStreamWriter
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlin.math.max
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import java.security.MessageDigest
import org.mindrot.jbcrypt.BCrypt

val sosFlow = MutableSharedFlow<SOSAlert>(extraBufferCapacity = 64)

val PAYSTACK_SECRET = System.getenv("PAYSTACK_SECRET") ?: ""
val IS_PRODUCTION = System.getenv("PRODUCTION") == "true"

data class AuthenticatedCaller(
    val userId: Int,
    val role: String,
    val isAdmin: Boolean
)

fun ApplicationCall.extractAuthenticatedCaller(): AuthenticatedCaller? {
    val adminPrincipal = principal<AdminPrincipal>()
    if (adminPrincipal != null) {
        return AuthenticatedCaller(userId = 0, role = "ADMIN", isAdmin = true)
    }
    val adminSession = sessions.get<AdminSession>()
    if (adminSession != null) {
        return AuthenticatedCaller(userId = 0, role = "ADMIN", isAdmin = true)
    }

    val authHeader = request.headers[HttpHeaders.Authorization]
        ?: request.headers["X-Auth-Token"]
        ?: request.headers["X-JWT-Token"]
        ?: request.queryParameters["token"]
        ?: ""
    val tokenStr = authHeader.removePrefix("Bearer ").trim()
    if (tokenStr.isBlank()) return null

    val jwtPayload = JwtUtils.verifyToken(tokenStr) ?: return null
    val parsedUserId = jwtPayload.sub.removePrefix("CUSTOMER_").removePrefix("DRIVER_").removePrefix("ADMIN_").toIntOrNull() ?: return null
    val parsedRole = jwtPayload.role.uppercase()

    return AuthenticatedCaller(
        userId = parsedUserId,
        role = parsedRole,
        isAdmin = (parsedRole == "ADMIN")
    )
}

private suspend fun ApplicationCall.respondStaticHtml(htmlFileName: String) {
    val stream = ApplicationCall::class.java.classLoader.getResourceAsStream("static/$htmlFileName")
    if (stream == null) {
        respondText("Page not found: $htmlFileName", ContentType.Text.Plain, HttpStatusCode.NotFound)
    } else {
        respondBytes(stream.readBytes(), ContentType.Text.Html)
    }
}

fun generateCsrfToken(): String {
    val bytes = ByteArray(32)
    java.security.SecureRandom().nextBytes(bytes)
    return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}

fun validateCsrfToken(call: ApplicationCall, principal: AdminPrincipal): Boolean {
    val headerToken = call.request.headers["X-CSRF-Token"] ?: call.request.headers["X-CSRF-TOKEN"]
    if (headerToken.isNullOrBlank()) return false
    if (principal.csrfToken.isBlank()) return false
    return java.security.MessageDigest.isEqual(
        headerToken.toByteArray(Charsets.UTF_8),
        principal.csrfToken.toByteArray(Charsets.UTF_8)
    )
}

fun isSOSAlertAuthorizedForAdmin(alert: com.example.famekodriver.core.domain.model.SOSAlert, principal: AdminPrincipal): Boolean {
    if (principal.role == "SUPERADMIN") return true
    if (principal.role != "REGIONAL_ADMIN" || principal.region.isNullOrBlank()) return false

    if (!alert.lat.isFinite() || !alert.lng.isFinite()) return false
    val detectedRegion = com.example.famekodriver.backend.services.GhanaRegionDetector.detectRegion(alert.lat, alert.lng)
        ?: return false

    return detectedRegion.equals(principal.region.trim(), ignoreCase = true)
}

fun Application.configureRouting() {
    install(io.ktor.server.plugins.statuspages.StatusPages) {
        exception<Throwable> { call, cause ->
            println("GLOBAL EXCEPTION: ${cause.message}")
            cause.printStackTrace()
            call.respond(HttpStatusCode.InternalServerError, AuthResponse(false, "Server Error: ${cause.localizedMessage}", null, null))
        }
    }
    routing {
        staticResources("/static", "static")

        get("/") { call.respondRedirect("/admin/dashboard") }

        get("/admin/login") {
            val session = call.sessions.get<AdminSession>()
            if (session != null) {
                call.respondRedirect("/admin/dashboard")
            } else {
                call.respondStaticHtml("login.html")
            }
        }

        post("/admin/api-login") {
            try {
                val req = call.receive<LoginRequest>()
                val email = req.email ?: ""
                val password = req.password ?: ""
                val admin = DatabaseRepository.loginAdmin(email, password)
                if (admin != null) {
                    val token = generateCsrfToken()
                    val session = AdminSession(
                        admin["username"].toString(),
                        admin["role"].toString(),
                        null,
                        true,
                        token
                    )
                    call.sessions.set(session)
                    call.respond(AuthResponse(true, "Success", admin["id"].toString(), admin["username"].toString(), user_role = admin["role"].toString()))
                } else {
                    call.respond(AuthResponse(false, "Invalid credentials", null, null))
                }
            } catch (e: Exception) {
                call.respond(AuthResponse(false, e.message ?: "Login error", null, null))
            }
        }

        authenticate("auth-form") {
            post("/admin/login") {
                val principal = call.principal<AdminPrincipal>()!!
                val token = generateCsrfToken()
                call.sessions.set(AdminSession(principal.username, principal.role, principal.region, principal.canViewAnalytics, token))
                call.respondRedirect("/admin/dashboard")
            }
        }

        get("/admin/logout") {
            call.sessions.clear<AdminSession>()
            call.respondRedirect("/admin/login")
        }

        get("/payment-success") {
            call.respondText(
                "<html><body style='text-align:center;padding-top:50px;font-family:sans-serif;'>" +
                "<h1>Payment Successful!</h1>" +
                "<p>Your transaction has been processed. You can now return to the app.</p>" +
                "<a href='fameko://rental-payment' style='display:inline-block;padding:15px 30px;background:#2ecc71;color:white;text-decoration:none;border-radius:5px;'>Return to Fameko App</a>" +
                "<script>setTimeout(function(){ window.location.href = 'fameko://rental-payment'; }, 3000);</script>" +
                "</body></html>",
                ContentType.Text.Html
            )
        }

        // --- ADMIN PANEL ---
        authenticate("admin-auth") {
            route("/admin") {
                get("/dashboard") {
                    val principal = call.principal<AdminPrincipal>() ?: return@get call.respondRedirect("/admin/login")
                    call.respondStaticHtml("admin_dashboard.html")
                }

                get("/region-alerts") {
                    val principal = call.principal<AdminPrincipal>() ?: return@get call.respondRedirect("/admin/login")
                    call.respondStaticHtml("admin_region_alerts.html")
                }

                get("/location-verification") {
                    val principal = call.principal<AdminPrincipal>() ?: return@get call.respondRedirect("/admin/login")
                    call.respondStaticHtml("admin_map_features.html")
                }

                get("/map-features") {
                    val principal = call.principal<AdminPrincipal>() ?: return@get call.respondRedirect("/admin/login")
                    call.respondStaticHtml("admin_map_features.html")
                }

                get("/drivers") {
                    val principal = call.principal<AdminPrincipal>() ?: return@get call.respondRedirect("/admin/login")
                    call.respondStaticHtml("admin_drivers.html")
                }

                get("/driver/{id}") {
                    call.respondStaticHtml("admin_driver_details.html")
                }

                get("/drivers/{id}") {
                    call.respondStaticHtml("admin_driver_details.html")
                }

                post("/driver/approve/{id}") {
                    val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val p = call.receiveParameters()
                    val category = p["category"] ?: "Economy"
                    
                    DatabaseRepository.approveDriver(id, category)
                    call.respondRedirect("/admin/driver/$id")
                }

                post("/driver/reject/{id}") {
                    val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    DatabaseRepository.updateDriverStatus(id, "REJECTED")
                    call.respondRedirect("/admin/driver/$id")
                }

                post("/driver/suspend/{id}") {
                    val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    DatabaseRepository.updateDriverStatus(id, "SUSPENDED")
                    call.respondRedirect("/admin/driver/$id")
                }

                post("/driver/release/{id}") {
                    val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    DatabaseRepository.updateDriverStatus(id, "APPROVED")
                    call.respondRedirect("/admin/driver/$id")
                }

                post("/driver/terminate/{id}") {
                    val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    DatabaseRepository.terminateDriverAccount(id)
                    call.respondRedirect("/admin/drivers")
                }

                post("/customer/terminate/{id}") {
                    val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    DatabaseRepository.terminateCustomerAccount(id)
                    call.respondRedirect("/admin/customers")
                }

                // --- FLEET OWNERS ---
                get("/fleet-owners") {
                    call.respondStaticHtml("admin_fleet_owners.html")
                }

                get("/fleet-owner/{id}") {
                    call.respondStaticHtml("admin_fleet_owner_details.html")
                }

                get("/fleet-owners/{id}") {
                    call.respondStaticHtml("admin_fleet_owner_details.html")
                }

                post("/fleet-owner/approve/{id}") {
                    val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    DatabaseRepository.updateFleetOwnerStatus(id, "APPROVED")
                    call.respondRedirect("/admin/fleet-owner/$id")
                }

                post("/fleet-owner/reject/{id}") {
                    val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    DatabaseRepository.updateFleetOwnerStatus(id, "REJECTED")
                    call.respondRedirect("/admin/fleet-owner/$id")
                }

                post("/fleet-owner/suspend/{id}") {
                    val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    DatabaseRepository.updateFleetOwnerStatus(id, "SUSPENDED")
                    call.respondRedirect("/admin/fleet-owner/$id")
                }

                post("/fleet-owner/release/{id}") {
                    val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    DatabaseRepository.updateFleetOwnerStatus(id, "APPROVED")
                    call.respondRedirect("/admin/fleet-owner/$id")
                }

                post("/fleet-owner/terminate/{id}") {
                    val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    DatabaseRepository.terminateFleetOwnerAccount(id)
                    call.respondRedirect("/admin/fleet-owners")
                }


                get("/map") {
                    call.respondStaticHtml("admin_map.html")
                }

                get("/live-locations") {
                    call.respond(DatabaseRepository.getLiveLocations())
                }

                get("/active-sos") {
                    call.respond(RedisManager.getAllSOS())
                }

                post("/resolve-sos/{id}") {
                    val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    RedisManager.resolveSOS(id)
                    call.respond(mapOf("success" to true))
                }

                get("/customers") {
                    call.respondStaticHtml("admin_customers.html")
                }

                get("/rides") {
                    call.respondStaticHtml("admin_rides.html")
                }

                get("/deliveries") {
                    call.respondStaticHtml("admin_deliveries.html")
                }

                get("/daily-payments") {
                    call.respondStaticHtml("admin_daily_payments.html")
                }

                post("/daily-payments/approve") {
                    val p = call.receiveParameters()
                    val id = p["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    DatabaseRepository.approvePayment(id)
                    call.respondRedirect("/admin/daily-payments")
                }

                post("/daily-payments/reject") {
                    val p = call.receiveParameters()
                    val id = p["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    DatabaseRepository.rejectPayment(id)
                    call.respondRedirect("/admin/daily-payments")
                }

                get("/pricing") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Pricing management requires SUPERADMIN role"))

                val config = DatabaseRepository.getPricingConfig()
                val rentalRates = DatabaseRepository.getRentalRates()
                val rideCategories = DatabaseRepository.getRideCategories()

                call.respond(mapOf(
                    "pricing" to config,
                    "rentalRates" to rentalRates,
                    "rideCategories" to rideCategories
                ))
            }

            post("/pricing/update") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Pricing management requires SUPERADMIN role"))

                val p = call.receiveParameters()

                fun parseOptDouble(name: String): Double? {
                    val str = p[name] ?: return null
                    if (str.isBlank()) return null
                    val d = str.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid $name: '$str' is not a valid number")
                    if (d.isNaN() || d.isInfinite() || d < 0.0) {
                        throw IllegalArgumentException("Invalid $name: value cannot be negative, NaN, or infinite")
                    }
                    return d
                }

                val everydayEnabled = p["everydayDiscountEnabled"] == "true" || p["everydayDiscountEnabled"] == "on"
                val everydayPercentStr = p["everydayDiscountPercent"]
                val everydayPercent = if (!everydayPercentStr.isNullOrBlank()) {
                    everydayPercentStr.toIntOrNull() ?: throw IllegalArgumentException("Invalid everydayDiscountPercent: '$everydayPercentStr' is not a valid integer")
                } else null

                if (everydayPercent != null && (everydayPercent < 10 || everydayPercent > 15)) {
                    return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Everyday Customer Discount must be between 10% and 15%."))
                }

                try {
                    val updatedConfig = DatabaseRepository.updatePricingConfig(
                        baseFare = parseOptDouble("baseFare"),
                        perKmRate = parseOptDouble("perKmRate"),
                        perMinuteRate = parseOptDouble("perMinuteRate"),
                        minFare = parseOptDouble("minFare"),
                        milestoneInterval = p["milestoneInterval"]?.toIntOrNull(),
                        milestoneDiscount = p["milestoneDiscount"]?.toIntOrNull()?.coerceIn(1, 100),
                        driverCommission = parseOptDouble("driverCommission"),
                        peakMultiplier = parseOptDouble("peakMultiplier"),
                        dailyServiceFee = parseOptDouble("dailyServiceFee"),
                        rentalOwnerComm = parseOptDouble("rentalOwnerCommission"),
                        rentalGuestFee = parseOptDouble("rentalCustomerFee"),
                        everydayDiscountEnabled = everydayEnabled,
                        everydayDiscountPercent = everydayPercent
                    )
                    broadcastPricingUpdate(updatedConfig, "GENERAL")
                    call.respond(mapOf("success" to true, "pricing" to updatedConfig))
                } catch (e: IllegalArgumentException) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to e.message))
                }
            }

            post("/pricing/category/update") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Pricing management requires SUPERADMIN role"))

                val p = call.receiveParameters()
                val serviceId = p["serviceId"] ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Missing serviceId"))

                fun parseReqDouble(name: String): Double {
                    val str = p[name] ?: throw IllegalArgumentException("Missing required parameter: $name")
                    val d = str.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid $name: '$str' is not a valid number")
                    if (d.isNaN() || d.isInfinite() || d < 0.0) {
                        throw IllegalArgumentException("Invalid $name: value cannot be negative, NaN, or infinite")
                    }
                    return d
                }
                
                try {
                    val updatedConfig = DatabaseRepository.updateRideCategoryPricing(
                        serviceId = serviceId,
                        baseFare = parseReqDouble("baseFare"),
                        perKmRate = parseReqDouble("perKmRate"),
                        perMinuteRate = parseReqDouble("perMinuteRate"),
                        minFare = parseReqDouble("minFare"),
                        commission = parseReqDouble("driverCommission")
                    )
                    broadcastPricingUpdate(updatedConfig, serviceId)
                    call.respond(mapOf("success" to true, "pricing" to updatedConfig))
                } catch (e: NoSuchElementException) {
                    call.respond(HttpStatusCode.NotFound, mapOf("error" to e.message))
                } catch (e: IllegalArgumentException) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to e.message))
                }
            }

            post("/pricing/update-rentals") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Pricing management requires SUPERADMIN role"))

                val p = call.receiveParameters()

                fun parseOptDouble(name: String): Double? {
                    val str = p[name] ?: return null
                    if (str.isBlank()) return null
                    val d = str.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid $name: '$str' is not a valid number")
                    if (d.isNaN() || d.isInfinite() || d < 0.0) {
                        throw IllegalArgumentException("Invalid $name: value cannot be negative, NaN, or infinite")
                    }
                    return d
                }

                try {
                    val ratesMap = mutableMapOf<String, Double>()
                    p.entries().forEach { (key, values) ->
                        if (key.startsWith("rate_")) {
                            val type = key.removePrefix("rate_")
                            val rawRateStr = values.firstOrNull()
                            if (rawRateStr.isNullOrBlank()) {
                                throw IllegalArgumentException("Missing rate for vehicle type: $type")
                            }
                            val rate = rawRateStr.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid rate for $type: '$rawRateStr' is not a valid number")
                            if (rate.isNaN() || rate.isInfinite() || rate < 0.0) {
                                throw IllegalArgumentException("Invalid daily rate for $type: cannot be negative, NaN, or infinite")
                            }
                            ratesMap[type] = rate
                        }
                    }

                    val ownerComm = parseOptDouble("rentalOwnerCommission")
                    val guestFee = parseOptDouble("rentalCustomerFee")

                    val updatedConfig = DatabaseRepository.updateRentalRatesBulk(ownerComm, guestFee, ratesMap)
                    broadcastPricingUpdate(updatedConfig, "RENTAL")
                    call.respond(mapOf("success" to true, "pricing" to updatedConfig))
                } catch (e: NoSuchElementException) {
                    call.respond(HttpStatusCode.NotFound, mapOf("error" to e.message))
                } catch (e: IllegalArgumentException) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to e.message))
                }
            }

            get("/rentals") {
                    call.respondStaticHtml("admin_rentals.html")
                }

                post("/rentals/approve/{id}") {
                    val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    DatabaseRepository.updateRentalStatus(id, "ACTIVE")
                    notifyRentalStatusUpdate(id, "ACTIVE")
                    call.respondRedirect("/admin/rentals")
                }

                post("/rentals/reject/{id}") {
                    val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    DatabaseRepository.updateRentalStatus(id, "REJECTED")
                    notifyRentalStatusUpdate(id, "REJECTED")
                    call.respondRedirect("/admin/rentals")
                }

                get("/pricing") {
                    val principal = call.principal<AdminPrincipal>() ?: return@get call.respondRedirect("/admin/login")
                    if (principal.role != "SUPERADMIN") return@get call.respondRedirect("/admin/dashboard")
                    call.respondStaticHtml("admin_pricing.html")
                }

                post("/pricing/update") {
                    val p = call.receiveParameters()
                    val everydayEnabled = p["everydayDiscountEnabled"] == "true" || p["everydayDiscountEnabled"] == "on"
                    val everydayPercent = p["everydayDiscountPercent"]?.toIntOrNull()

                    if (everydayPercent != null && (everydayPercent < 10 || everydayPercent > 15)) {
                        call.respondRedirect("/admin/pricing?error=invalid_everyday_discount")
                        return@post
                    }

                    val updatedConfig = DatabaseRepository.updatePricingConfig(
                        baseFare = p["baseFare"]?.toDoubleOrNull(),
                        perKmRate = p["perKmRate"]?.toDoubleOrNull(),
                        perMinuteRate = p["perMinuteRate"]?.toDoubleOrNull(),
                        minFare = p["minFare"]?.toDoubleOrNull(),
                        milestoneInterval = p["milestoneInterval"]?.toIntOrNull(),
                        milestoneDiscount = p["milestoneDiscount"]?.toIntOrNull()?.coerceIn(1, 100),
                        driverCommission = p["driverCommission"]?.toDoubleOrNull(),
                        peakMultiplier = p["peakMultiplier"]?.toDoubleOrNull(),
                        dailyServiceFee = p["dailyServiceFee"]?.toDoubleOrNull(),
                        rentalOwnerComm = p["rentalOwnerCommission"]?.toDoubleOrNull(),
                        rentalGuestFee = p["rentalCustomerFee"]?.toDoubleOrNull(),
                        everydayDiscountEnabled = everydayEnabled,
                        everydayDiscountPercent = everydayPercent
                    )
                    broadcastPricingUpdate(updatedConfig, "GENERAL")
                    call.respondRedirect("/admin/pricing?success=true")
                }

                post("/pricing/category/update") {
                    val p = call.receiveParameters()
                    val serviceId = p["serviceId"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val updatedConfig = DatabaseRepository.updateRideCategoryPricing(
                        serviceId = serviceId,
                        baseFare = p["baseFare"]?.toDoubleOrNull() ?: 0.0,
                        perKmRate = p["perKmRate"]?.toDoubleOrNull() ?: 0.0,
                        perMinuteRate = p["perMinuteRate"]?.toDoubleOrNull() ?: 0.0,
                        minFare = p["minFare"]?.toDoubleOrNull() ?: 0.0,
                        commission = p["driverCommission"]?.toDoubleOrNull() ?: 15.0
                    )
                    broadcastPricingUpdate(updatedConfig, serviceId)
                    call.respondRedirect("/admin/pricing?success=true")
                }

                post("/pricing/update-rentals") {
                    val p = call.receiveParameters()
                    val updatedConfig = DatabaseRepository.updatePricingConfig(
                        baseFare = null, perKmRate = null, perMinuteRate = null, minFare = null,
                        milestoneInterval = null, milestoneDiscount = null, driverCommission = null,
                        peakMultiplier = null, dailyServiceFee = null,
                        rentalOwnerComm = p["rentalOwnerCommission"]?.toDoubleOrNull(),
                        rentalGuestFee = p["rentalCustomerFee"]?.toDoubleOrNull()
                    )
                    
                    // Update individual vehicle rates
                    p.entries().forEach { (key, values) ->
                        if (key.startsWith("rate_")) {
                            val type = key.removePrefix("rate_")
                            val rate = values.firstOrNull()?.toDoubleOrNull() ?: 0.0
                            DatabaseRepository.updateRentalRate(type, rate)
                        }
                    }
                    broadcastPricingUpdate(updatedConfig, "RENTAL")
                    call.respondRedirect("/admin/pricing?success=true")
                }

                get("/financials") {
                    call.respondStaticHtml("admin_financials.html")
                }

                get("/settings") {
                    val principal = call.principal<AdminPrincipal>() ?: return@get call.respondRedirect("/admin/login")
                    if (principal.role != "SUPERADMIN") return@get call.respondRedirect("/admin/dashboard")
                    call.respondStaticHtml("admin_settings.html")
                }

                post("/settings/update") {
                    val p = call.receiveParameters()
                    DatabaseRepository.updateSystemSettings(
                        phone = p["supportPhone"],
                        email = p["supportEmail"],
                        whatsapp = p["supportWhatsApp"],
                        verCustomer = p["versionCustomer"],
                        verDriver = p["versionDriver"],
                        maintenance = p["maintenanceMode"] != null,
                        psMode = p["paystackMode"],
                        psTestSec = p["paystackTestSecret"],
                        psLiveSec = p["paystackLiveSecret"],
                        psTestPub = p["paystackTestPublic"],
                        psLivePub = p["paystackLivePublic"]
                    )
                    call.respondRedirect("/admin/settings?success=true")
                }

                post("/account/update") {
                    val principal = call.principal<AdminPrincipal>() ?: return@post call.respondRedirect("/admin/login")
                    val adminId = DatabaseRepository.getAdminIdByUsername(principal.username) ?: return@post call.respondRedirect("/admin/settings?error=admin_not_found")
                    val p = call.receiveParameters()
                    val newUsername = p["username"] ?: principal.username
                    val newEmail = p["email"] ?: ""
                    val oldPassword = p["oldPassword"]
                    val newPassword = p["newPassword"]

                    val result = DatabaseRepository.updateAdminOwnCredentials(adminId, newUsername, newEmail, oldPassword, newPassword)
                    if (result.first) {
                        call.sessions.set(AdminSession(newUsername, principal.role, principal.region, principal.canViewAnalytics))
                        call.respondRedirect("/admin/admins?account_success=true")
                    } else {
                        call.respondRedirect("/admin/admins?account_error=" + java.net.URLEncoder.encode(result.second, "UTF-8"))
                    }
                }

                get("/admins") {
                    val principal = call.principal<AdminPrincipal>() ?: return@get call.respondRedirect("/admin/login")
                    if (principal.role != "SUPERADMIN") return@get call.respondRedirect("/admin/dashboard")
                    call.respondStaticHtml("admin_manage.html")
                }

                post("/admins/create") {
                    val principal = call.principal<AdminPrincipal>() ?: return@post call.respondRedirect("/admin/login")
                    if (principal.role != "SUPERADMIN") return@post call.respondRedirect("/admin/dashboard")
                    val p = call.receiveParameters()
                    DatabaseRepository.createAdmin(p["username"]!!, p["email"]!!, p["password"]!!, p["role"]!!, p["region"])
                    call.respondRedirect("/admin/admins")
                }

                post("/admins/update/{id}") {
                    val principal = call.principal<AdminPrincipal>() ?: return@post call.respondRedirect("/admin/login")
                    if (principal.role != "SUPERADMIN") return@post call.respondRedirect("/admin/dashboard")
                    val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val p = call.receiveParameters()
                    val username = p["username"] ?: ""
                    val email = p["email"] ?: ""
                    val role = p["role"] ?: "REGIONAL_ADMIN"
                    val region = p["region"]
                    val isActive = p["is_active"] == "true" || p["isActive"] == "true"
                    val newPassword = p["password"]

                    DatabaseRepository.updateAdminBySuperAdmin(id, username, email, role, region, isActive, newPassword)
                    call.respondRedirect("/admin/admins")
                }

                post("/admins/toggle-status/{id}") {
                    val principal = call.principal<AdminPrincipal>() ?: return@post call.respondRedirect("/admin/login")
                    if (principal.role != "SUPERADMIN") return@post call.respondRedirect("/admin/dashboard")
                    val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    DatabaseRepository.toggleAdminActiveStatus(id)
                    call.respondRedirect("/admin/admins")
                }

                post("/admins/delete/{id}") {
                    val principal = call.principal<AdminPrincipal>() ?: return@post call.respondRedirect("/admin/login")
                    if (principal.role != "SUPERADMIN") return@post call.respondRedirect("/admin/dashboard")
                    val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    DatabaseRepository.deleteAdminAccount(id)
                    call.respondRedirect("/admin/admins")
                }

                get("/fleet") {
                    val principal = call.principal<AdminPrincipal>() ?: return@get call.respondRedirect("/admin/login")
                    call.respondStaticHtml("admin_fleet.html")
                }

                post("/fleet/update") {
                    val p = call.receiveParameters()
                    val id = p["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    DatabaseRepository.updateFleetVehicle(
                        id = id,
                        name = p["name"] ?: "",
                        model = p["model"] ?: "",
                        type = p["vehicle_type"] ?: "",
                        number = p["vehicle_number"] ?: "",
                        rate = p["daily_rate"]?.toDoubleOrNull() ?: 0.0,
                        description = p["description"],
                        features = p["features"],
                        imageUrls = p["image_urls"],
                        status = p["status"],
                        seats = p["seats"]?.toIntOrNull(),
                        transmission = p["transmission"],
                        fuelType = p["fuel_type"]
                    )
                    call.respondRedirect("/admin/fleet?success=true")
                }

                post("/fleet/delete/{id}") {
                    val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    DatabaseRepository.deleteFleetVehicle(id)
                    call.respondRedirect("/admin/fleet")
                }

                get("/intelligence") {
                    val principal = call.principal<AdminPrincipal>() ?: return@get call.respondRedirect("/admin/login")
                    if (!principal.canViewAnalytics) return@get call.respondRedirect("/admin/dashboard")
                    call.respondStaticHtml("admin_intelligence.html")
                }

                post("/intelligence/simulate") {
                    val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                    if (IS_PRODUCTION) return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Simulations disabled in production"))
                    val p = call.receiveParameters()
                    val region = if (principal.role == "REGIONAL_ADMIN") principal.region else null
                    val params = SimulationParams(
                        driverCount = p["driverCount"]?.toIntOrNull() ?: 10,
                        customerCount = p["customerCount"]?.toIntOrNull() ?: 50,
                        weather = p["weather"] ?: "CLEAR",
                        timeOfDay = p["timeOfDay"] ?: "AFTERNOON",
                        region = region
                    )
                    val result = IntelligenceService.runSimulation(params)
                    call.respond(result)
                }

                get("/intelligence/movement") {
                    val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                    val region = if (principal.role == "REGIONAL_ADMIN") principal.region else null
                    val history = IntelligenceService.getMovementHistory(1000, region)
                    call.respond(history)
                }

                get("/intelligence/export") {
                    val principal = call.principal<AdminPrincipal>() ?: return@get call.respondRedirect("/admin/login")
                    if (!principal.canViewAnalytics) return@get call.respond(HttpStatusCode.Forbidden)
                    val region = if (principal.role == "REGIONAL_ADMIN") principal.region else null
                    
                    val logs = IntelligenceService.getMovementHistory(5000, region)
                    val csv = StringBuilder("ID,EntityID,Type,Lat,Lng,Timestamp\n")
                    logs.forEach { log ->
                        csv.append("${log["id"]},${log["entity_id"]},${log["entity_type"]},${log["lat"]},${log["lng"]},${log["created_at"]}\n")
                    }
                    
                    call.response.header(
                        HttpHeaders.ContentDisposition,
                        ContentDisposition.Attachment.withParameter(ContentDisposition.Parameters.FileName, "fameko_movement_data.csv").toString()
                    )
                    call.respondText(csv.toString(), contentType = ContentType.Text.CSV)
                }

                get("/database") {
                    val principal = call.principal<AdminPrincipal>() ?: return@get call.respondRedirect("/admin/login")
                    if (principal.role != "SUPERADMIN") return@get call.respondRedirect("/admin/dashboard")
                    call.respondStaticHtml("admin_db_explorer.html")
                }

                get("/database/{tableName}") {
                    val principal = call.principal<AdminPrincipal>() ?: return@get call.respondRedirect("/admin/login")
                    if (principal.role != "SUPERADMIN") return@get call.respondRedirect("/admin/dashboard")
                    call.respondStaticHtml("admin_db_explorer.html")
                }

                get("/api/database/{tableName}") {
                    val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Unauthorized"))
                    if (principal.role != "SUPERADMIN") return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Database Explorer requires SUPERADMIN role"))
                    
                    val tableName = call.parameters["tableName"] ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Missing tableName"))
                    val tables = DatabaseRepository.getAllTables()
                    if (tables.none { it.equals(tableName, ignoreCase = true) }) return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Table not found"))
                    
                    val (columns, rows) = DatabaseRepository.getTableData(tableName)
                    call.respond(mapOf(
                        "columns" to columns,
                        "rows" to rows
                    ))
                }

                webSocket("/ws-sos") {
                    val principal = call.principal<AdminPrincipal>()
                    if (principal == null) {
                        close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Unauthorized"))
                        return@webSocket
                    }
                    
                    println("Admin SOS WS: Connected for ${principal.username} (role=${principal.role}, region=${principal.region})")
                    try {
                        sosFlow.collect { alert ->
                            if (isSOSAlertAuthorizedForAdmin(alert, principal)) {
                                send(Frame.Text(com.google.gson.Gson().toJson(alert)))
                            }
                        }
                    } catch (e: Exception) {
                        println("Admin SOS WS Error: ${e.message}")
                    } finally {
                        println("Admin SOS WS: Disconnected")
                    }
                }

                webSocket("/admin/ws-sos") {
                    val principal = call.principal<AdminPrincipal>()
                    if (principal == null) {
                        close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Unauthorized"))
                        return@webSocket
                    }
                    
                    try {
                        sosFlow.collect { alert ->
                            if (isSOSAlertAuthorizedForAdmin(alert, principal)) {
                                send(Frame.Text(com.google.gson.Gson().toJson(alert)))
                            }
                        }
                    } catch (e: Exception) {
                        println("Admin SOS WS Error: ${e.message}")
                    }
                }

                get("/active-support") {
                    val status = call.request.queryParameters["status"]
                    val q = call.request.queryParameters["q"]
                    val conversations = DatabaseRepository.getSupportConversations(status, q)
                    call.respond(conversations)
                }

                get("/support/conversations") {
                    val principal = call.principal<AdminPrincipal>()
                    val status = call.request.queryParameters["status"]
                    val q = call.request.queryParameters["q"]
                    val region = if (principal?.role == "REGIONAL_ADMIN") principal.region else null
                    val conversations = DatabaseRepository.getSupportConversations(status, q, region)
                    call.respond(conversations)
                }

                get("/support/directory") {
                    val q = call.request.queryParameters["q"] ?: ""
                    val directory = DatabaseRepository.searchDirectoryUsers(q)
                    call.respond(directory)
                }

                get("/support") {
                    call.respondStaticHtml("admin_support.html")
                }
            }
        }

        // --- API ROUTES ---

        route("/api/admin") {
            get("/me") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                call.respond(mapOf(
                    "username" to principal.username,
                    "role" to principal.role,
                    "region" to principal.region,
                    "csrfToken" to principal.csrfToken
                ))
            }

            get("/csrf") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                call.respond(mapOf("csrfToken" to principal.csrfToken))
            }

            get("/settings") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "System settings management requires SUPERADMIN role"))

                val settings = DatabaseRepository.getSystemSettings()
                call.respond(settings)
            }

            post("/settings/update") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "System settings management requires SUPERADMIN role"))
                if (!validateCsrfToken(call, principal)) {
                    return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Invalid or missing CSRF token"))
                }

                val p = call.receiveParameters()
                val maintenanceParam = p["maintenanceMode"]
                val maintenanceOpt = if (maintenanceParam != null) {
                    maintenanceParam == "true" || maintenanceParam == "on"
                } else null

                DatabaseRepository.updateSystemSettings(
                    phone = p["supportPhone"],
                    email = p["supportEmail"],
                    whatsapp = p["supportWhatsApp"],
                    verCustomer = p["versionCustomer"],
                    verDriver = p["versionDriver"],
                    maintenance = maintenanceOpt,
                    psMode = p["paystackMode"],
                    psTestSec = p["paystackTestSecret"],
                    psLiveSec = p["paystackLiveSecret"],
                    psTestPub = p["paystackTestPublic"],
                    psLivePub = p["paystackLivePublic"]
                )
                call.respond(mapOf("success" to true))
            }

            post("/account/update") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                if (!validateCsrfToken(call, principal)) {
                    return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Invalid or missing CSRF token"))
                }
                
                val adminId = DatabaseRepository.getAdminIdByUsername(principal.username) ?: return@post call.respond(HttpStatusCode.NotFound, mapOf("error" to "Admin account not found"))
                val p = call.receiveParameters()
                val newUsername = p["username"] ?: principal.username
                val newEmail = p["email"] ?: ""
                val oldPassword = p["oldPassword"]
                val newPassword = p["newPassword"]

                val result = DatabaseRepository.updateAdminOwnCredentials(adminId, newUsername, newEmail, oldPassword, newPassword)
                if (result.first) {
                    val activeCsrfToken = if (principal.csrfToken.isNotBlank()) principal.csrfToken else generateCsrfToken()
                    call.sessions.set(AdminSession(newUsername, principal.role, principal.region, principal.canViewAnalytics, activeCsrfToken))
                    call.respond(mapOf("success" to true, "message" to "Credentials updated successfully", "csrfToken" to activeCsrfToken))
                } else {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to result.second))
                }
            }

            get("/admins") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Admin management requires SUPERADMIN role"))

                call.respond(DatabaseRepository.getAllAdmins())
            }

            post("/admins/create") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Admin management requires SUPERADMIN role"))
                if (!validateCsrfToken(call, principal)) {
                    return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Invalid or missing CSRF token"))
                }

                val p = call.receiveParameters()
                val username = p["username"] ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Missing username"))
                val email = p["email"] ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Missing email"))
                val password = p["password"] ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Missing password"))
                val role = p["role"] ?: "REGIONAL_ADMIN"
                val region = p["region"]

                val result = DatabaseRepository.createAdmin(username, email, password, role, region)
                if (result.first) {
                    call.respond(mapOf("success" to true, "message" to result.second))
                } else {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to result.second))
                }
            }

            post("/admins/update/{id}") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Admin management requires SUPERADMIN role"))
                if (!validateCsrfToken(call, principal)) {
                    return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Invalid or missing CSRF token"))
                }

                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid admin ID"))
                val p = call.receiveParameters()
                val username = p["username"] ?: ""
                val email = p["email"] ?: ""
                val role = p["role"] ?: "REGIONAL_ADMIN"
                val region = p["region"]
                val isActive = p["is_active"] == "true" || p["isActive"] == "true"
                val newPassword = p["password"]

                val currentAdminId = DatabaseRepository.getAdminIdByUsername(principal.username)
                if (currentAdminId == id && role != "SUPERADMIN") {
                    return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Cannot demote your own active Super Administrator account"))
                }
                if (currentAdminId == id && !isActive) {
                    return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Cannot disable your own active Super Administrator account"))
                }

                val result = DatabaseRepository.updateAdminBySuperAdmin(id, username, email, role, region, isActive, newPassword)
                if (result.first) {
                    call.respond(mapOf("success" to true, "message" to result.second))
                } else {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to result.second))
                }
            }

            post("/admins/toggle-status/{id}") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Admin management requires SUPERADMIN role"))
                if (!validateCsrfToken(call, principal)) {
                    return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Invalid or missing CSRF token"))
                }

                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid admin ID"))
                val currentAdminId = DatabaseRepository.getAdminIdByUsername(principal.username)
                if (currentAdminId == id) {
                    return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Cannot toggle status of your own active account"))
                }

                val success = DatabaseRepository.toggleAdminActiveStatus(id)
                if (success) {
                    call.respond(mapOf("success" to true))
                } else {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Failed to update admin status"))
                }
            }

            post("/admins/delete/{id}") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Admin management requires SUPERADMIN role"))
                if (!validateCsrfToken(call, principal)) {
                    return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Invalid or missing CSRF token"))
                }

                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid admin ID"))
                val currentAdminId = DatabaseRepository.getAdminIdByUsername(principal.username)
                if (currentAdminId == id) {
                    return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Cannot delete your own active administrator account"))
                }

                val result = DatabaseRepository.deleteAdminAccount(id)
                if (result.first) {
                    call.respond(mapOf("success" to true, "message" to result.second))
                } else {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to result.second))
                }
            }
            get("/drivers") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                
                if (principal.role == "REGIONAL_ADMIN") {
                    if (principal.region.isNullOrBlank()) {
                        return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Regional admin has no assigned region"))
                    }
                }

                val statusFilter = call.parameters["status"]
                val regionFilter = call.parameters["region"]
                val principalRegion = if (principal.role == "REGIONAL_ADMIN") principal.region else null

                val allDrivers = DatabaseRepository.getAllDrivers(principalRegion)
                val filtered = allDrivers.filter { driver ->
                    val drvStatus = driver["status"]?.toString() ?: ""
                    val matchesStatus = when {
                        statusFilter.isNullOrBlank() -> true
                        statusFilter.equals("PENDING", ignoreCase = true) || statusFilter.equals("PENDING_DOCS", ignoreCase = true) -> {
                            drvStatus.startsWith("PENDING", ignoreCase = true)
                        }
                        else -> drvStatus.equals(statusFilter, ignoreCase = true)
                    }
                    val matchesRegion = regionFilter.isNullOrBlank() || driver["region"]?.toString().equals(regionFilter, ignoreCase = true)
                    matchesStatus && matchesRegion
                }
                call.respond(filtered)
            }

            get("/drivers/{id}") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                val id = call.parameters["id"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid ID"))
                val driver = DatabaseRepository.getDriverDetails(id) ?: return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Driver not found"))
                
                if (principal.role == "REGIONAL_ADMIN") {
                    if (principal.region.isNullOrBlank()) {
                        return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Regional admin has no assigned region"))
                    }
                    val driverRegion = driver["region"]?.toString()
                    if (driverRegion == null || !driverRegion.equals(principal.region, ignoreCase = true)) {
                        return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Unauthorized regional driver access"))
                    }
                }
                call.respond(driver)
            }

            post("/drivers/{id}/{action}") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid ID"))
                val driver = DatabaseRepository.getDriverDetails(id) ?: return@post call.respond(HttpStatusCode.NotFound, mapOf("error" to "Driver not found"))
                
                if (principal.role == "REGIONAL_ADMIN") {
                    if (principal.region.isNullOrBlank()) {
                        return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Regional admin has no assigned region"))
                    }
                    val driverRegion = driver["region"]?.toString()
                    if (driverRegion == null || !driverRegion.equals(principal.region, ignoreCase = true)) {
                        return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Unauthorized regional driver action"))
                    }
                }

                val action = call.parameters["action"]?.lowercase() ?: ""
                val p = try { call.receiveParameters() } catch (_: Exception) { Parameters.Empty }
                val categoryParam = p["category"]

                val allowedCategories = setOf("economy", "comfort", "executive", "okada", "delivery", "truck", "aboboyaa", "taxi")
                val validatedCategory = if (!categoryParam.isNullOrBlank() && categoryParam.lowercase() in allowedCategories) categoryParam else null

                when (action) {
                    "approve" -> {
                        val success = DatabaseRepository.approveDriver(id, validatedCategory)
                        if (!success) {
                            return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Cannot approve driver with missing mandatory documents"))
                        }
                    }
                    "reject" -> DatabaseRepository.updateDriverStatus(id, "REJECTED")
                    "suspend" -> DatabaseRepository.updateDriverStatus(id, "SUSPENDED")
                    "release" -> {
                        val success = DatabaseRepository.approveDriver(id, validatedCategory)
                        if (!success) {
                            return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Cannot release driver with missing mandatory documents"))
                        }
                    }
                    "terminate" -> {
                        if (principal.role != "SUPERADMIN") {
                            return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Account termination requires SUPERADMIN privileges"))
                        }
                        DatabaseRepository.terminateDriverAccount(id)
                    }
                    else -> return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid action"))
                }
                call.respond(mapOf("success" to true))
            }

            get("/fleet-owners") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                if (principal.role == "REGIONAL_ADMIN") {
                    if (principal.region.isNullOrBlank()) {
                        return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Regional admin has no assigned region"))
                    }
                }

                val statusFilter = call.parameters["status"]
                val regionFilter = call.parameters["region"]
                val principalRegion = if (principal.role == "REGIONAL_ADMIN") principal.region else null

                val allOwners = DatabaseRepository.getAllFleetOwners(principalRegion)
                val filtered = allOwners.filter { owner ->
                    val oStatus = owner["status"]?.toString() ?: ""
                    val matchesStatus = when {
                        statusFilter.isNullOrBlank() -> true
                        statusFilter.equals("PENDING", ignoreCase = true) || statusFilter.equals("PENDING_DOCS", ignoreCase = true) -> {
                            oStatus.startsWith("PENDING", ignoreCase = true)
                        }
                        else -> oStatus.equals(statusFilter, ignoreCase = true)
                    }
                    val matchesRegion = regionFilter.isNullOrBlank() || owner["region"]?.toString().equals(regionFilter, ignoreCase = true)
                    matchesStatus && matchesRegion
                }
                call.respond(filtered)
            }

            get("/fleet-owners/{id}") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                val id = call.parameters["id"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid ID"))
                val owner = DatabaseRepository.getFleetOwnerDetails(id) ?: return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Fleet owner not found"))

                if (principal.role == "REGIONAL_ADMIN") {
                    if (principal.region.isNullOrBlank()) {
                        return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Regional admin has no assigned region"))
                    }
                    val ownerRegion = owner["region"]?.toString()
                    if (ownerRegion == null || !ownerRegion.equals(principal.region, ignoreCase = true)) {
                        return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Unauthorized regional fleet owner access"))
                    }
                }
                call.respond(owner)
            }

            get("/fleet-owners/{id}/document/{docType}") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Unauthorized"))
                val id = call.parameters["id"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid ID"))
                val docType = call.parameters["docType"]?.lowercase() ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid docType"))

                val owner = DatabaseRepository.getFleetOwnerDetails(id) ?: return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Fleet owner not found"))

                if (principal.role == "REGIONAL_ADMIN") {
                    if (principal.region.isNullOrBlank()) {
                        return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Regional admin has no assigned region"))
                    }
                    val ownerRegion = owner["region"]?.toString()
                    if (ownerRegion == null || !ownerRegion.equals(principal.region, ignoreCase = true)) {
                        return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Unauthorized regional fleet owner document access"))
                    }
                }

                val docField = when (docType) {
                    "profile", "profile_picture" -> "profile_picture"
                    "id_front", "ghana_card_front", "id_front_image" -> "id_front_image"
                    "id_back", "ghana_card_back", "id_back_image" -> "id_back_image"
                    "business_certificate", "business_cert", "cert" -> "business_certificate"
                    else -> return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid document type"))
                }

                val rawPath = owner[docField]?.toString()
                if (rawPath.isNullOrBlank() || rawPath.lowercase() == "null" || rawPath.lowercase() == "undefined" || rawPath.length < 5) {
                    return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Document not uploaded"))
                }

                val file = DatabaseRepository.resolvePrivateDocumentFile(rawPath)
                if (file == null || !file.exists() || !file.isFile) {
                    return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Document file not found"))
                }

                val canonicalFile = file.canonicalFile
                val allowedDir = DatabaseRepository.getPrivateStorageDir().canonicalFile
                if (!canonicalFile.path.startsWith(allowedDir.path)) {
                    return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Access denied: invalid file path"))
                }

                call.response.header(HttpHeaders.CacheControl, "private, no-store, no-cache, must-revalidate")
                call.respondFile(file)
            }

            get("/customers/{id}/document/{docType}") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Unauthorized"))
                val id = call.parameters["id"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid ID"))
                val docType = call.parameters["docType"]?.lowercase() ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid docType"))

                val customer = DatabaseRepository.getCustomerDetails(id) ?: return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Customer not found"))

                if (principal.role == "REGIONAL_ADMIN") {
                    if (principal.region.isNullOrBlank()) {
                        return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Regional admin has no assigned region"))
                    }
                    val customerRegion = customer["region"]?.toString()
                    if (customerRegion == null || !customerRegion.equals(principal.region, ignoreCase = true)) {
                        return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Unauthorized regional customer document access"))
                    }
                }

                val docField = when (docType) {
                    "profile", "profile_pic", "profile_picture" -> "profile_pic"
                    else -> return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid document type"))
                }

                val rawPath = customer[docField]?.toString()
                if (rawPath.isNullOrBlank() || rawPath.lowercase() == "null" || rawPath.lowercase() == "undefined" || rawPath.length < 5) {
                    return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Document not uploaded"))
                }

                val file = DatabaseRepository.resolvePrivateDocumentFile(rawPath)
                if (file == null || !file.exists() || !file.isFile) {
                    return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Document file not found"))
                }

                val canonicalFile = file.canonicalFile
                val allowedDir = DatabaseRepository.getPrivateStorageDir().canonicalFile
                if (!canonicalFile.path.startsWith(allowedDir.path)) {
                    return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Access denied: invalid file path"))
                }

                call.response.header(HttpHeaders.CacheControl, "private, no-store, no-cache, must-revalidate")
                call.respondFile(file)
            }

            get("/drivers/{id}/document/{docType}") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Unauthorized"))
                val id = call.parameters["id"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid ID"))
                val docType = call.parameters["docType"]?.lowercase() ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid docType"))

                val driver = DatabaseRepository.getDriverDetails(id) ?: return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Driver not found"))

                if (principal.role == "REGIONAL_ADMIN") {
                    if (principal.region.isNullOrBlank()) {
                        return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Regional admin has no assigned region"))
                    }
                    val driverRegion = driver["region"]?.toString()
                    if (driverRegion == null || !driverRegion.equals(principal.region, ignoreCase = true)) {
                        return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Unauthorized regional driver document access"))
                    }
                }

                val docField = when (docType) {
                    "profile", "profile_picture" -> "profile_picture"
                    "license", "license_image", "drivers_license" -> "license_image"
                    "id_front", "ghana_card", "id_front_image" -> "id_front_image"
                    "insurance", "insurance_cert" -> "insurance_cert"
                    "roadworthy", "roadworthy_cert" -> "roadworthy_cert"
                    "vehicle", "vehicle_image" -> "vehicle_image"
                    else -> return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid document type"))
                }

                val rawPath = driver[docField]?.toString()
                if (rawPath.isNullOrBlank() || rawPath.lowercase() == "null" || rawPath.lowercase() == "undefined" || rawPath.length < 5) {
                    return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Document not uploaded"))
                }

                val file = DatabaseRepository.resolvePrivateDocumentFile(rawPath)
                if (file == null || !file.exists() || !file.isFile) {
                    return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Document file not found"))
                }

                val canonicalFile = file.canonicalFile
                val allowedDir = DatabaseRepository.getPrivateStorageDir().canonicalFile
                if (!canonicalFile.path.startsWith(allowedDir.path)) {
                    return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Access denied: invalid file path"))
                }

                call.response.header(HttpHeaders.CacheControl, "private, no-store, no-cache, must-revalidate")
                call.respondFile(file)
            }

            get("/customers/{id}/document/{docType}") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Unauthorized"))
                val id = call.parameters["id"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid ID"))
                val docType = call.parameters["docType"]?.lowercase() ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid docType"))

                val customer = DatabaseRepository.getCustomerDetails(id) ?: return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Customer not found"))

                if (principal.role == "REGIONAL_ADMIN") {
                    if (principal.region.isNullOrBlank()) {
                        return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Regional admin has no assigned region"))
                    }
                    val customerRegion = customer["region"]?.toString()
                    if (customerRegion == null || !customerRegion.equals(principal.region, ignoreCase = true)) {
                        return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Unauthorized regional customer document access"))
                    }
                }

                val docField = when (docType) {
                    "profile", "profile_pic", "profile_picture" -> "profile_pic"
                    else -> return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid document type"))
                }

                val rawPath = customer[docField]?.toString()
                if (rawPath.isNullOrBlank() || rawPath.lowercase() == "null" || rawPath.lowercase() == "undefined" || rawPath.length < 5) {
                    return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Document not uploaded"))
                }

                val file = DatabaseRepository.resolvePrivateDocumentFile(rawPath)
                if (file == null || !file.exists() || !file.isFile) {
                    return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Document file not found"))
                }

                val canonicalFile = file.canonicalFile
                val allowedDir = DatabaseRepository.getPrivateStorageDir().canonicalFile
                if (!canonicalFile.path.startsWith(allowedDir.path)) {
                    return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Access denied: invalid file path"))
                }

                call.response.header(HttpHeaders.CacheControl, "private, no-store, no-cache, must-revalidate")
                call.respondFile(file)
            }

            post("/fleet-owners/{id}/{action}") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid ID"))
                val owner = DatabaseRepository.getFleetOwnerDetails(id) ?: return@post call.respond(HttpStatusCode.NotFound, mapOf("error" to "Fleet owner not found"))

                if (principal.role == "REGIONAL_ADMIN") {
                    if (principal.region.isNullOrBlank()) {
                        return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Regional admin has no assigned region"))
                    }
                    val ownerRegion = owner["region"]?.toString()
                    if (ownerRegion == null || !ownerRegion.equals(principal.region, ignoreCase = true)) {
                        return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Unauthorized regional fleet owner action"))
                    }
                }

                val action = call.parameters["action"]?.lowercase() ?: ""
                when (action) {
                    "approve" -> {
                        val success = DatabaseRepository.approveFleetOwner(id)
                        if (!success) {
                            return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Cannot approve fleet owner with missing mandatory documents"))
                        }
                    }
                    "reject" -> DatabaseRepository.updateFleetOwnerStatus(id, "REJECTED")
                    "suspend" -> DatabaseRepository.updateFleetOwnerStatus(id, "SUSPENDED")
                    "release" -> {
                        val success = DatabaseRepository.approveFleetOwner(id)
                        if (!success) {
                            return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Cannot release fleet owner with missing mandatory documents"))
                        }
                    }
                    "terminate" -> {
                        if (principal.role != "SUPERADMIN") {
                            return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Account termination requires SUPERADMIN privileges"))
                        }
                        DatabaseRepository.terminateFleetOwnerAccount(id)
                    }
                    else -> return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid action"))
                }
                call.respond(mapOf("success" to true))
            }

            get("/intelligence/report") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Unauthorized"))
                if (!principal.canViewAnalytics) return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Analytics access denied"))
                val region = if (principal.role == "REGIONAL_ADMIN") principal.region else null
                val report = IntelligenceService.getAnalyticsReport(region)
                call.respond(report)
            }

            get("/live-locations") {
                call.respond(DatabaseRepository.getLiveLocations())
            }

            get("/active-sos") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Unauthorized"))
                val alerts = RedisManager.getAllSOS()
                val filtered = alerts.filter { isSOSAlertAuthorizedForAdmin(it, principal) }
                call.respond(filtered)
            }

            get("/pending-drivers") {
                val drivers = DatabaseRepository.getAllDrivers(null).filter {
                    val st = it["status"]?.toString() ?: ""
                    st.startsWith("PENDING", ignoreCase = true)
                }
                call.respond(drivers)
            }

            get("/stats") {
                val drivers = DatabaseRepository.getAllDrivers(null)
                val stats = DatabaseRepository.getPlatformStats()
                val liveDeliveries = DatabaseRepository.getActiveDeliveries()
                val opStats = DatabaseRepository.getOperationalStats(null)
                
                call.respond(mapOf(
                    "totalDrivers" to drivers.size,
                    "pendingDrivers" to drivers.count { it["status"] == "PENDING" || it["status"] == "PENDING_DOCS" },
                    "onlineDrivers" to drivers.count { it["is_online"] == true },
                    "liveDeliveries" to liveDeliveries.size,
                    "totalRides" to (opStats["totalRides"] ?: 0),
                    "activeRides" to (opStats["activeRides"] ?: 0),
                    "completedRides" to (opStats["completedRides"] ?: 0),
                    "totalDeliveries" to (opStats["totalDeliveries"] ?: 0),
                    "activeDeliveries" to (opStats["activeDeliveries"] ?: 0),
                    "completedDeliveries" to (opStats["completedDeliveries"] ?: 0),
                    "totalRevenue" to stats["totalRevenue"],
                    "totalDebt" to stats["totalDebt"],
                    "activeSOS" to RedisManager.getActiveSOSCount()
                ))
            }

            get("/dashboard-stats") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                val region = if (principal.role == "REGIONAL_ADMIN") principal.region else null

                val drivers = DatabaseRepository.getAllDrivers(region)
                val fleetOwners = DatabaseRepository.getAllFleetOwners(region)
                val platformStats = DatabaseRepository.getPlatformStats()
                val opStats = DatabaseRepository.getOperationalStats(region)
                val rentals = DatabaseRepository.getAllRentals(region)

                val liveRides = DatabaseRepository.getActiveRides(region)
                val liveDeliveries = DatabaseRepository.getActiveDeliveries(region)

                call.respond(mapOf(
                    "admin" to mapOf(
                        "username" to principal.username,
                        "role" to principal.role,
                        "region" to principal.region
                    ),
                    "totalDrivers" to drivers.size,
                    "pendingCount" to drivers.count { it["status"] == "PENDING" || it["status"] == "PENDING_DOCS" },
                    "onlineCount" to drivers.count { it["is_online"] == true },
                    "totalFleetOwners" to fleetOwners.size,
                    "pendingFleetOwners" to fleetOwners.count { it["status"] == "PENDING" },
                    "pendingRentals" to rentals.count { it["status"] == "PENDING" },
                    "activeSOSCount" to RedisManager.getActiveSOSCount(),
                    "totalRevenue" to platformStats["totalRevenue"],
                    "totalDebt" to platformStats["totalDebt"],

                    // Independent Ride & Delivery Operational Statistics
                    "totalRides" to (opStats["totalRides"] ?: 0),
                    "activeRides" to (opStats["activeRides"] ?: 0),
                    "completedRides" to (opStats["completedRides"] ?: 0),
                    "cancelledRides" to (opStats["cancelledRides"] ?: 0),

                    "totalDeliveries" to (opStats["totalDeliveries"] ?: 0),
                    "activeDeliveries" to (opStats["activeDeliveries"] ?: 0),
                    "completedDeliveries" to (opStats["completedDeliveries"] ?: 0),
                    "cancelledDeliveries" to (opStats["cancelledDeliveries"] ?: 0),

                    "drivers" to drivers.take(10),
                    "liveRides" to liveRides.take(20),
                    "liveDeliveries" to liveDeliveries.take(20)
                ))
            }

            get("/active-rides") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                val region = if (principal.role == "REGIONAL_ADMIN") principal.region else null
                val status = call.request.queryParameters["status"]

                var rides = DatabaseRepository.getAllRides(region)
                if (!status.isNullOrBlank() && !status.equals("ALL", ignoreCase = true)) {
                    rides = rides.filter { item ->
                        val st = (item["status"] as? String)?.uppercase() ?: ""
                        val stage = item["operational_stage"] as? String
                        matchesStatusFilter(st, status, stage)
                    }
                }
                call.respond(rides)
            }

            get("/active-deliveries") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                val region = if (principal.role == "REGIONAL_ADMIN") principal.region else null
                val status = call.request.queryParameters["status"]

                var deliveries = DatabaseRepository.getAllDeliveries(region)
                if (!status.isNullOrBlank() && !status.equals("ALL", ignoreCase = true)) {
                    deliveries = deliveries.filter { item ->
                        val st = (item["status"] as? String)?.uppercase() ?: ""
                        val stage = item["operational_stage"] as? String
                        matchesStatusFilter(st, status, stage)
                    }
                }
                call.respond(deliveries)
            }

            get("/operational-stats") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                val region = if (principal.role == "REGIONAL_ADMIN") principal.region else null
                val stats = DatabaseRepository.getOperationalStats(region)
                call.respond(stats)
            }

            get("/daily-payments") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                if (principal.role == "REGIONAL_ADMIN") {
                    if (principal.region.isNullOrBlank()) {
                        return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Regional admin has no assigned region"))
                    }
                }

                val regionFilter = call.request.queryParameters["region"]
                val principalRegion = if (principal.role == "REGIONAL_ADMIN") principal.region else null

                val payments = DatabaseRepository.getPendingPayments(principalRegion)
                val filtered = if (!regionFilter.isNullOrBlank()) {
                    payments.filter { (it["region"] as? String)?.equals(regionFilter, ignoreCase = true) == true }
                } else {
                    payments
                }
                call.respond(filtered)
            }

            post("/payments/approve/{id}") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid ID"))

                val allPending = DatabaseRepository.getPendingPayments(null)
                val payment = allPending.find { (it["id"] as? Int) == id } ?: return@post call.respond(HttpStatusCode.NotFound, mapOf("error" to "Pending payment not found"))

                if (principal.role == "REGIONAL_ADMIN") {
                    if (principal.region.isNullOrBlank()) {
                        return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Regional admin has no assigned region"))
                    }
                    val pRegion = payment["region"]?.toString()
                    if (pRegion == null || !pRegion.equals(principal.region, ignoreCase = true)) {
                        return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Unauthorized regional payment action"))
                    }
                }

                val success = DatabaseRepository.approvePayment(id)
                if (!success) {
                    return@post call.respond(HttpStatusCode.Conflict, mapOf("error" to "Payment is no longer pending or already processed"))
                }
                call.respond(mapOf("success" to true))
            }

            post("/payments/reject/{id}") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid ID"))

                val allPending = DatabaseRepository.getPendingPayments(null)
                val payment = allPending.find { (it["id"] as? Int) == id } ?: return@post call.respond(HttpStatusCode.NotFound, mapOf("error" to "Pending payment not found"))

                if (principal.role == "REGIONAL_ADMIN") {
                    if (principal.region.isNullOrBlank()) {
                        return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Regional admin has no assigned region"))
                    }
                    val pRegion = payment["region"]?.toString()
                    if (pRegion == null || !pRegion.equals(principal.region, ignoreCase = true)) {
                        return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Unauthorized regional payment action"))
                    }
                }

                val success = DatabaseRepository.rejectPayment(id)
                if (!success) {
                    return@post call.respond(HttpStatusCode.Conflict, mapOf("error" to "Payment is no longer pending or already processed"))
                }
                call.respond(mapOf("success" to true))
            }

            get("/customers") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                if (principal.role == "REGIONAL_ADMIN") {
                    if (principal.region.isNullOrBlank()) {
                        return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Regional admin has no assigned region"))
                    }
                }

                val regionFilter = call.parameters["region"]
                val principalRegion = if (principal.role == "REGIONAL_ADMIN") principal.region else null

                val allCustomers = DatabaseRepository.getAllCustomers(principalRegion)
                val filtered = if (!regionFilter.isNullOrBlank()) {
                    allCustomers.filter { (it["region"] as? String)?.equals(regionFilter, ignoreCase = true) == true }
                } else {
                    allCustomers
                }
                call.respond(filtered)
            }

            get("/customers/{id}") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                val id = call.parameters["id"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid ID"))
                val customer = DatabaseRepository.getCustomerDetails(id) ?: return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Customer not found"))

                if (principal.role == "REGIONAL_ADMIN") {
                    if (principal.region.isNullOrBlank()) {
                        return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Regional admin has no assigned region"))
                    }
                    val customerRegion = customer["region"]?.toString()
                    if (customerRegion == null || !customerRegion.equals(principal.region, ignoreCase = true)) {
                        return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Unauthorized regional customer access"))
                    }
                }
                call.respond(customer)
            }

            post("/customers/{id}/{action}") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid ID"))
                val customer = DatabaseRepository.getCustomerDetails(id) ?: return@post call.respond(HttpStatusCode.NotFound, mapOf("error" to "Customer not found"))

                if (principal.role == "REGIONAL_ADMIN") {
                    if (principal.region.isNullOrBlank()) {
                        return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Regional admin has no assigned region"))
                    }
                    val customerRegion = customer["region"]?.toString()
                    if (customerRegion == null || !customerRegion.equals(principal.region, ignoreCase = true)) {
                        return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Unauthorized regional customer action"))
                    }
                }

                val action = call.parameters["action"]?.lowercase() ?: ""
                when (action) {
                    "suspend" -> DatabaseRepository.updateCustomerStatus(id, false)
                    "release", "activate" -> DatabaseRepository.updateCustomerStatus(id, true)
                    "terminate" -> {
                        if (principal.role != "SUPERADMIN") {
                            return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Account termination requires SUPERADMIN privileges"))
                        }
                        DatabaseRepository.terminateCustomerAccount(id)
                    }
                    else -> return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid action"))
                }
                call.respond(mapOf("success" to true))
            }

            get("/deliveries") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                if (principal.role == "REGIONAL_ADMIN" && principal.region.isNullOrBlank()) {
                    return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Regional admin has no assigned region"))
                }

                val filterType = call.request.queryParameters["type"] ?: "RIDE_HAILING"
                val regionFilter = call.request.queryParameters["region"]
                val principalRegion = if (principal.role == "REGIONAL_ADMIN") principal.region else null

                val allDeliveries = DatabaseRepository.getActiveDeliveries(principalRegion)
                val filtered = allDeliveries.filter { item ->
                    val isAuth = isDeliveryAuthorizedForAdmin(item, principal)
                    val sType = item["service_type"]?.toString() ?: "RIDE_HAILING"
                    val matchesType = if (filterType.equals("PACKAGE_DELIVERY", ignoreCase = true)) {
                        sType.equals("PACKAGE_DELIVERY", ignoreCase = true) || sType.equals("PACKAGE", ignoreCase = true)
                    } else {
                        !sType.equals("PACKAGE_DELIVERY", ignoreCase = true) && !sType.equals("PACKAGE", ignoreCase = true)
                    }
                    val itemRegion = item["region"]?.toString() ?: ""
                    val matchesRegion = regionFilter.isNullOrBlank() || itemRegion.equals(regionFilter, ignoreCase = true)
                    isAuth && matchesType && matchesRegion
                }

                call.respond(filtered)
            }

            get("/deliveries/{id}") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                val id = call.parameters["id"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid ID"))
                val all = DatabaseRepository.getActiveDeliveries(null)
                val delivery = all.find { (it["id"] as? Int) == id } ?: return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Delivery not found"))

                if (!isDeliveryAuthorizedForAdmin(delivery, principal)) {
                    return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Unauthorized regional delivery access"))
                }

                call.respond(delivery)
            }

            get("/driver/{id}") {
                val id = call.parameters["id"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest)
                val driver = DatabaseRepository.getDriverDetails(id)
                if (driver != null) call.respond(driver) else call.respond(HttpStatusCode.NotFound)
            }

            get("/financials") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                if (principal.role == "REGIONAL_ADMIN") {
                    if (principal.region.isNullOrBlank()) {
                        return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Regional admin has no assigned region"))
                    }
                }

                val month = call.request.queryParameters["month"]
                val date = call.request.queryParameters["date"]
                val regionFilter = call.request.queryParameters["region"]
                val principalRegion = if (principal.role == "REGIONAL_ADMIN") principal.region else null
                val targetRegion = principalRegion ?: regionFilter

                val stats = DatabaseRepository.getFinancialStats(month, date, targetRegion)
                call.respond(stats)
            }

            get("/db/tables") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Database Explorer requires SUPERADMIN role"))
                call.respond(DatabaseRepository.getAllTables())
            }

            get("/db/table/{name}") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Database Explorer requires SUPERADMIN role"))
                val name = call.parameters["name"] ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Missing table name"))
                val tables = DatabaseRepository.getAllTables()
                if (tables.none { it.equals(name, ignoreCase = true) }) return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Table not found"))
                val data = DatabaseRepository.getTableDataAsMaps(name)
                call.respond(data)
            }
        }

        get("/api/weather") {
            val lat = call.parameters["lat"]?.toDoubleOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest, "Missing lat")
            val lon = call.parameters["lon"]?.toDoubleOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest, "Missing lon")
            
            try {
                val apiKey = System.getenv("OPENWEATHER_API_KEY") ?: throw IllegalStateException("OPENWEATHER_API_KEY not set")
                val url = URL("https://api.openweathermap.org/data/2.5/weather?lat=$lat&lon=$lon&appid=$apiKey&units=metric")
                println("Backend: Fetching weather from OpenWeather for $lat, $lon")
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                
                if (conn.responseCode == 200) {
                    val response = conn.inputStream.bufferedReader().readText()
                    println("Backend: Weather fetch successful: $response")
                    call.respondText(response, ContentType.Application.Json)
                } else {
                    val error = conn.errorStream?.bufferedReader()?.readText() ?: "Unknown error"
                    println("Backend: Weather fetch failed with code ${conn.responseCode}: $error")
                    call.respond(HttpStatusCode.InternalServerError, mapOf("error" to error))
                }
            } catch (e: Exception) {
                println("Backend: Weather fetch exception: ${e.message}")
                call.respond(HttpStatusCode.InternalServerError, mapOf("error" to e.localizedMessage))
            }
        }

        route("/api/admin") {
            get("/me") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                call.respond(mapOf(
                    "username" to principal.username,
                    "role" to principal.role,
                    "region" to principal.region,
                    "csrfToken" to principal.csrfToken
                ))
            }

            get("/csrf") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                call.respond(mapOf("csrfToken" to principal.csrfToken))
            }

            get("/settings") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "System settings management requires SUPERADMIN role"))

                val settings = DatabaseRepository.getSystemSettings()
                call.respond(settings)
            }

            post("/settings/update") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "System settings management requires SUPERADMIN role"))
                if (!validateCsrfToken(call, principal)) {
                    return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Invalid or missing CSRF token"))
                }

                val p = call.receiveParameters()
                val maintenanceParam = p["maintenanceMode"]
                val maintenanceOpt = if (maintenanceParam != null) {
                    maintenanceParam == "true" || maintenanceParam == "on"
                } else null

                DatabaseRepository.updateSystemSettings(
                    phone = p["supportPhone"],
                    email = p["supportEmail"],
                    whatsapp = p["supportWhatsApp"],
                    verCustomer = p["versionCustomer"],
                    verDriver = p["versionDriver"],
                    maintenance = maintenanceOpt,
                    psMode = p["paystackMode"],
                    psTestSec = p["paystackTestSecret"],
                    psLiveSec = p["paystackLiveSecret"],
                    psTestPub = p["paystackTestPublic"],
                    psLivePub = p["paystackLivePublic"]
                )
                call.respond(mapOf("success" to true))
            }

            post("/account/update") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                if (!validateCsrfToken(call, principal)) {
                    return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Invalid or missing CSRF token"))
                }
                
                val adminId = DatabaseRepository.getAdminIdByUsername(principal.username) ?: return@post call.respond(HttpStatusCode.NotFound, mapOf("error" to "Admin account not found"))
                val p = call.receiveParameters()
                val newUsername = p["username"] ?: principal.username
                val newEmail = p["email"] ?: ""
                val oldPassword = p["oldPassword"]
                val newPassword = p["newPassword"]

                val result = DatabaseRepository.updateAdminOwnCredentials(adminId, newUsername, newEmail, oldPassword, newPassword)
                if (result.first) {
                    val activeCsrfToken = if (principal.csrfToken.isNotBlank()) principal.csrfToken else generateCsrfToken()
                    call.sessions.set(AdminSession(newUsername, principal.role, principal.region, principal.canViewAnalytics, activeCsrfToken))
                    call.respond(mapOf("success" to true, "message" to "Credentials updated successfully", "csrfToken" to activeCsrfToken))
                } else {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to result.second))
                }
            }

            get("/admins") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Admin management requires SUPERADMIN role"))

                call.respond(DatabaseRepository.getAllAdmins())
            }

            post("/admins/create") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Admin management requires SUPERADMIN role"))
                if (!validateCsrfToken(call, principal)) {
                    return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Invalid or missing CSRF token"))
                }

                val p = call.receiveParameters()
                val username = p["username"] ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Missing username"))
                val email = p["email"] ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Missing email"))
                val password = p["password"] ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Missing password"))
                val role = p["role"] ?: "REGIONAL_ADMIN"
                val region = p["region"]

                val result = DatabaseRepository.createAdmin(username, email, password, role, region)
                if (result.first) {
                    call.respond(mapOf("success" to true, "message" to result.second))
                } else {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to result.second))
                }
            }

            post("/admins/update/{id}") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Admin management requires SUPERADMIN role"))
                if (!validateCsrfToken(call, principal)) {
                    return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Invalid or missing CSRF token"))
                }

                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid admin ID"))
                val p = call.receiveParameters()
                val username = p["username"] ?: ""
                val email = p["email"] ?: ""
                val role = p["role"] ?: "REGIONAL_ADMIN"
                val region = p["region"]
                val isActive = p["is_active"] == "true" || p["isActive"] == "true"
                val newPassword = p["password"]

                val currentAdminId = DatabaseRepository.getAdminIdByUsername(principal.username)
                if (currentAdminId == id && role != "SUPERADMIN") {
                    return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Cannot demote your own active Super Administrator account"))
                }
                if (currentAdminId == id && !isActive) {
                    return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Cannot disable your own active Super Administrator account"))
                }

                val result = DatabaseRepository.updateAdminBySuperAdmin(id, username, email, role, region, isActive, newPassword)
                if (result.first) {
                    call.respond(mapOf("success" to true, "message" to result.second))
                } else {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to result.second))
                }
            }

            post("/admins/toggle-status/{id}") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Admin management requires SUPERADMIN role"))
                if (!validateCsrfToken(call, principal)) {
                    return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Invalid or missing CSRF token"))
                }

                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid admin ID"))
                val currentAdminId = DatabaseRepository.getAdminIdByUsername(principal.username)
                if (currentAdminId == id) {
                    return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Cannot toggle status of your own active account"))
                }

                val success = DatabaseRepository.toggleAdminActiveStatus(id)
                if (success) {
                    call.respond(mapOf("success" to true))
                } else {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Failed to update admin status"))
                }
            }

            post("/admins/delete/{id}") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Admin management requires SUPERADMIN role"))
                if (!validateCsrfToken(call, principal)) {
                    return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Invalid or missing CSRF token"))
                }

                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid admin ID"))
                val currentAdminId = DatabaseRepository.getAdminIdByUsername(principal.username)
                if (currentAdminId == id) {
                    return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Cannot delete your own active administrator account"))
                }

                val result = DatabaseRepository.deleteAdminAccount(id)
                if (result.first) {
                    call.respond(mapOf("success" to true, "message" to result.second))
                } else {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to result.second))
                }
            }
            get("/active-cross-region-drivers") {
                val principal = call.principal<AdminPrincipal>()
                if (principal == null) return@get call.respond(HttpStatusCode.Forbidden, mapOf("success" to false, "error" to "Unauthorized admin access"))
                val activeDrivers = DatabaseRepository.getActiveCrossRegionDrivers()
                val count = DatabaseRepository.getActiveCrossRegionDriverCount()
                call.respond(mapOf(
                    "count" to count,
                    "drivers" to activeDrivers
                ))
            }

            get("/notifications") {
                val principal = call.principal<AdminPrincipal>()
                if (principal == null) return@get call.respond(HttpStatusCode.Forbidden, mapOf("success" to false, "error" to "Unauthorized admin access"))
                val limit = call.parameters["limit"]?.toIntOrNull() ?: 50
                val notifications = DatabaseRepository.getAdminNotifications(limit)
                call.respond(notifications)
            }

            get("/map-features") {
                val principal = call.principal<AdminPrincipal>()
                    ?: return@get call.respond(HttpStatusCode.Unauthorized, mapOf("success" to false, "error" to "Unauthorized admin access"))
                if (principal.role !in setOf("SUPERADMIN", "REGIONAL_ADMIN")) {
                    return@get call.respond(HttpStatusCode.Forbidden, mapOf("success" to false, "error" to "Access denied: Unauthorized admin role"))
                }
                val region = call.request.queryParameters["region"] ?: if (principal.role == "REGIONAL_ADMIN") principal.region else null
                val category = call.request.queryParameters["category"]
                val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 100

                val features = DatabaseRepository.getAllMapFeatures(region, category, limit)
                call.respond(features)
            }

            get("/map-features/pending") {
                val principal = call.principal<AdminPrincipal>()
                    ?: return@get call.respond(HttpStatusCode.Unauthorized, mapOf("success" to false, "error" to "Unauthorized admin access"))
                if (principal.role !in setOf("SUPERADMIN", "REGIONAL_ADMIN")) {
                    return@get call.respond(HttpStatusCode.Forbidden, mapOf("success" to false, "error" to "Access denied: Unauthorized admin role"))
                }
                val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 50
                val regionFilter = if (principal.role == "REGIONAL_ADMIN") principal.region else null
                val pending = DatabaseRepository.getPendingDriverSuggestions(regionFilter, limit)
                call.respond(pending)
            }

            post("/map-features/review/{id}") {
                val principal = call.principal<AdminPrincipal>()
                    ?: return@post call.respond(HttpStatusCode.Unauthorized, mapOf("success" to false, "error" to "Unauthorized admin access"))

                if (principal.role !in setOf("SUPERADMIN", "REGIONAL_ADMIN")) {
                    return@post call.respond(HttpStatusCode.Forbidden, mapOf("success" to false, "error" to "Access denied: Unauthorized admin role"))
                }

                if (!validateCsrfToken(call, principal)) {
                    return@post call.respond(HttpStatusCode.Forbidden, mapOf("success" to false, "error" to "Invalid or missing CSRF token"))
                }

                val id = call.parameters["id"]?.toIntOrNull()
                    ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("success" to false, "error" to "Invalid feature ID"))

                val p = call.receiveParameters()
                val rawAction = p["action"]?.trim()?.uppercase()
                    ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("success" to false, "error" to "Explicit review action (APPROVE or REJECT) is required"))

                if (rawAction !in setOf("APPROVE", "REJECT")) {
                    return@post call.respond(HttpStatusCode.BadRequest, mapOf("success" to false, "error" to "Invalid review action. Must be APPROVE or REJECT."))
                }

                val isApproved = (rawAction == "APPROVE")
                val rejectionReason = p["rejection_reason"] ?: p["reason"]
                val name = p["name"]
                val category = p["category"]

                val adminId = DatabaseRepository.getAdminIdByUsername(principal.username)
                    ?: return@post call.respond(HttpStatusCode.NotFound, mapOf("success" to false, "error" to "Authenticated administrator account not found in database"))

                val requiredRegion = if (principal.role == "REGIONAL_ADMIN") principal.region else null

                val result = DatabaseRepository.reviewDriverSuggestion(
                    adminId = adminId,
                    adminUsername = principal.username,
                    featureId = id,
                    isApproved = isApproved,
                    requiredRegion = requiredRegion,
                    rejectionReason = rejectionReason,
                    name = name,
                    category = category
                )

                if (result.first) {
                    call.respond(mapOf("success" to true, "message" to result.second))
                } else {
                    call.respond(HttpStatusCode.BadRequest, mapOf("success" to false, "error" to result.second))
                }
            }

            post("/map-features/create") {
                val principal = call.principal<AdminPrincipal>()
                    ?: return@post call.respond(HttpStatusCode.Unauthorized, mapOf("success" to false, "error" to "Unauthorized admin access"))
                if (principal.role !in setOf("SUPERADMIN", "REGIONAL_ADMIN")) {
                    return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Access denied: Unauthorized admin role"))
                }
                if (!validateCsrfToken(call, principal)) {
                    return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Invalid or missing CSRF token"))
                }

                val p = call.receiveParameters()
                val name = p["name"] ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Location name is required"))
                val category = p["category"] ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Category is required"))
                val lat = p["latitude"]?.toDoubleOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Valid latitude is required"))
                val lng = p["longitude"]?.toDoubleOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Valid longitude is required"))

                if (!lat.isFinite() || lat < -90.0 || lat > 90.0) return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Latitude must be a finite number between -90.0 and 90.0 degrees"))
                if (!lng.isFinite() || lng < -180.0 || lng > 180.0) return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Longitude must be a finite number between -180.0 and 180.0 degrees"))

                val region = if (principal.role == "REGIONAL_ADMIN") principal.region else p["region"]
                val description = p["description"]
                val subcategory = p["subcategory"]

                val result = DatabaseRepository.createMapFeature(
                    name = name,
                    category = category,
                    subcategory = subcategory,
                    latitude = lat,
                    longitude = lng,
                    region = region,
                    description = description,
                    source = "ADMIN"
                )

                if (result.first) {
                    call.respond(mapOf("success" to true, "message" to result.second))
                } else {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to result.second))
                }
            }

            post("/map-features/update/{id}") {
                val principal = call.principal<AdminPrincipal>()
                    ?: return@post call.respond(HttpStatusCode.Unauthorized, mapOf("success" to false, "error" to "Unauthorized admin access"))
                if (principal.role !in setOf("SUPERADMIN", "REGIONAL_ADMIN")) {
                    return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Access denied: Unauthorized admin role"))
                }
                if (principal.role == "REGIONAL_ADMIN" && principal.region.isNullOrBlank()) {
                    return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Regional admin has no assigned region"))
                }
                if (!validateCsrfToken(call, principal)) {
                    return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Invalid or missing CSRF token"))
                }

                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid feature ID"))
                val p = call.receiveParameters()
                val rawStatus = p["status"]?.trim()?.uppercase()
                    ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Explicit status parameter is required"))

                val ALLOWED_MAP_STATUSES = setOf("VERIFIED", "ADMIN_APPROVED", "NEEDS_REVIEW", "REJECTED", "INACTIVE")
                if (rawStatus !in ALLOWED_MAP_STATUSES) {
                    return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid status. Must be one of: ${ALLOWED_MAP_STATUSES.joinToString()}"))
                }

                val adminId = DatabaseRepository.getAdminIdByUsername(principal.username)
                    ?: return@post call.respond(HttpStatusCode.NotFound, mapOf("error" to "Authenticated administrator account not found in database"))

                val requiredRegion = if (principal.role == "REGIONAL_ADMIN") principal.region else null

                val result = DatabaseRepository.updateMapFeatureStatus(
                    featureId = id,
                    status = rawStatus,
                    adminId = adminId,
                    adminUsername = principal.username,
                    requiredRegion = requiredRegion
                )

                if (result.first) {
                    call.respond(mapOf("success" to true, "message" to result.second))
                } else {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to result.second))
                }
            }

            post("/notifications/read/{id}") {
                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                val success = DatabaseRepository.markAdminNotificationRead(id)
                call.respond(mapOf("success" to success))
            }

            post("/notifications/read-all") {
                val success = DatabaseRepository.markAllAdminNotificationsRead()
                call.respond(mapOf("success" to success))
            }

            get("/pricing") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Pricing management requires SUPERADMIN role"))

                val config = DatabaseRepository.getPricingConfig()
                val rentalRates = DatabaseRepository.getRentalRates()
                val rideCategories = DatabaseRepository.getRideCategories()

                call.respond(mapOf(
                    "pricing" to config,
                    "rentalRates" to rentalRates,
                    "rideCategories" to rideCategories
                ))
            }

            post("/pricing/update") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Pricing management requires SUPERADMIN role"))

                val p = call.receiveParameters()

                fun parseOptDouble(name: String): Double? {
                    val str = p[name] ?: return null
                    if (str.isBlank()) return null
                    val d = str.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid $name: '$str' is not a valid number")
                    if (d.isNaN() || d.isInfinite() || d < 0.0) {
                        throw IllegalArgumentException("Invalid $name: value cannot be negative, NaN, or infinite")
                    }
                    return d
                }

                val everydayEnabled = p["everydayDiscountEnabled"] == "true" || p["everydayDiscountEnabled"] == "on"
                val everydayPercentStr = p["everydayDiscountPercent"]
                val everydayPercent = if (!everydayPercentStr.isNullOrBlank()) {
                    everydayPercentStr.toIntOrNull() ?: throw IllegalArgumentException("Invalid everydayDiscountPercent: '$everydayPercentStr' is not a valid integer")
                } else null

                if (everydayPercent != null && (everydayPercent < 10 || everydayPercent > 15)) {
                    return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Everyday Customer Discount must be between 10% and 15%."))
                }

                try {
                    val updatedConfig = DatabaseRepository.updatePricingConfig(
                        baseFare = parseOptDouble("baseFare"),
                        perKmRate = parseOptDouble("perKmRate"),
                        perMinuteRate = parseOptDouble("perMinuteRate"),
                        minFare = parseOptDouble("minFare"),
                        milestoneInterval = p["milestoneInterval"]?.toIntOrNull(),
                        milestoneDiscount = p["milestoneDiscount"]?.toIntOrNull()?.coerceIn(1, 100),
                        driverCommission = parseOptDouble("driverCommission"),
                        peakMultiplier = parseOptDouble("peakMultiplier"),
                        dailyServiceFee = parseOptDouble("dailyServiceFee"),
                        rentalOwnerComm = parseOptDouble("rentalOwnerCommission"),
                        rentalGuestFee = parseOptDouble("rentalCustomerFee"),
                        everydayDiscountEnabled = everydayEnabled,
                        everydayDiscountPercent = everydayPercent
                    )
                    broadcastPricingUpdate(updatedConfig, "GENERAL")
                    call.respond(mapOf("success" to true, "pricing" to updatedConfig))
                } catch (e: IllegalArgumentException) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to e.message))
                }
            }

            post("/pricing/category/update") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Pricing management requires SUPERADMIN role"))

                val p = call.receiveParameters()
                val serviceId = p["serviceId"] ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Missing serviceId"))

                fun parseReqDouble(name: String): Double {
                    val str = p[name] ?: throw IllegalArgumentException("Missing required parameter: $name")
                    val d = str.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid $name: '$str' is not a valid number")
                    if (d.isNaN() || d.isInfinite() || d < 0.0) {
                        throw IllegalArgumentException("Invalid $name: value cannot be negative, NaN, or infinite")
                    }
                    return d
                }
                
                try {
                    val updatedConfig = DatabaseRepository.updateRideCategoryPricing(
                        serviceId = serviceId,
                        baseFare = parseReqDouble("baseFare"),
                        perKmRate = parseReqDouble("perKmRate"),
                        perMinuteRate = parseReqDouble("perMinuteRate"),
                        minFare = parseReqDouble("minFare"),
                        commission = parseReqDouble("driverCommission")
                    )
                    broadcastPricingUpdate(updatedConfig, serviceId)
                    call.respond(mapOf("success" to true, "pricing" to updatedConfig))
                } catch (e: NoSuchElementException) {
                    call.respond(HttpStatusCode.NotFound, mapOf("error" to e.message))
                } catch (e: IllegalArgumentException) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to e.message))
                }
            }

            post("/pricing/update-rentals") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                if (principal.role != "SUPERADMIN") return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Pricing management requires SUPERADMIN role"))

                val p = call.receiveParameters()

                fun parseOptDouble(name: String): Double? {
                    val str = p[name] ?: return null
                    if (str.isBlank()) return null
                    val d = str.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid $name: '$str' is not a valid number")
                    if (d.isNaN() || d.isInfinite() || d < 0.0) {
                        throw IllegalArgumentException("Invalid $name: value cannot be negative, NaN, or infinite")
                    }
                    return d
                }

                try {
                    val ratesMap = mutableMapOf<String, Double>()
                    p.entries().forEach { (key, values) ->
                        if (key.startsWith("rate_")) {
                            val type = key.removePrefix("rate_")
                            val rawRateStr = values.firstOrNull()
                            if (rawRateStr.isNullOrBlank()) {
                                throw IllegalArgumentException("Missing rate for vehicle type: $type")
                            }
                            val rate = rawRateStr.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid rate for $type: '$rawRateStr' is not a valid number")
                            if (rate.isNaN() || rate.isInfinite() || rate < 0.0) {
                                throw IllegalArgumentException("Invalid daily rate for $type: cannot be negative, NaN, or infinite")
                            }
                            ratesMap[type] = rate
                        }
                    }

                    val ownerComm = parseOptDouble("rentalOwnerCommission")
                    val guestFee = parseOptDouble("rentalCustomerFee")

                    val updatedConfig = DatabaseRepository.updateRentalRatesBulk(ownerComm, guestFee, ratesMap)
                    broadcastPricingUpdate(updatedConfig, "RENTAL")
                    call.respond(mapOf("success" to true, "pricing" to updatedConfig))
                } catch (e: NoSuchElementException) {
                    call.respond(HttpStatusCode.NotFound, mapOf("error" to e.message))
                } catch (e: IllegalArgumentException) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to e.message))
                }
            }

            get("/rentals") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                if (principal.role == "REGIONAL_ADMIN") {
                    if (principal.region.isNullOrBlank()) {
                        return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Regional admin has no assigned region"))
                    }
                }

                val statusFilter = call.request.queryParameters["status"]
                val regionFilter = call.request.queryParameters["region"]
                val principalRegion = if (principal.role == "REGIONAL_ADMIN") principal.region else null

                val allRentals = DatabaseRepository.getAllRentals(principalRegion)
                val filtered = allRentals.filter { r ->
                    val rStatus = r["status"]?.toString() ?: ""
                    val matchesStatus = statusFilter.isNullOrBlank() || rStatus.equals(statusFilter, ignoreCase = true)
                    val rRegion = r["region"]?.toString() ?: ""
                    val matchesRegion = regionFilter.isNullOrBlank() || rRegion.equals(regionFilter, ignoreCase = true)
                    matchesStatus && matchesRegion
                }
                call.respond(filtered)
            }

            get("/rentals/{id}") {
                val principal = call.principal<AdminPrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
                val id = call.parameters["id"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid ID"))

                val rental = DatabaseRepository.getRentalDetails(id) ?: return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Rental booking not found"))

                if (!isRentalAuthorizedForAdmin(rental, principal)) {
                    return@get call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Unauthorized regional rental access"))
                }
                call.respond(rental)
            }

            post("/rentals/approve/{id}") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid ID"))

                val rental = DatabaseRepository.getRentalDetails(id) ?: return@post call.respond(HttpStatusCode.NotFound, mapOf("error" to "Rental booking not found"))

                if (!isRentalAuthorizedForAdmin(rental, principal)) {
                    return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Unauthorized regional rental action"))
                }

                val success = DatabaseRepository.updateRentalStatus(id, "ACTIVE", expectedStatus = "PENDING")
                if (!success) {
                    return@post call.respond(HttpStatusCode.Conflict, mapOf("error" to "Rental booking is no longer pending or already processed"))
                }
                notifyRentalStatusUpdate(id, "ACTIVE")
                call.respond(mapOf("success" to true))
            }

            post("/rentals/reject/{id}") {
                val principal = call.principal<AdminPrincipal>() ?: return@post call.respond(HttpStatusCode.Unauthorized)
                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid ID"))

                val rental = DatabaseRepository.getRentalDetails(id) ?: return@post call.respond(HttpStatusCode.NotFound, mapOf("error" to "Rental booking not found"))

                if (!isRentalAuthorizedForAdmin(rental, principal)) {
                    return@post call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Unauthorized regional rental action"))
                }

                val success = DatabaseRepository.updateRentalStatus(id, "REJECTED", expectedStatus = "PENDING")
                if (!success) {
                    return@post call.respond(HttpStatusCode.Conflict, mapOf("error" to "Rental booking is no longer pending or already processed"))
                }
                notifyRentalStatusUpdate(id, "REJECTED")
                call.respond(mapOf("success" to true))
            }

            post("/payments/approve/{id}") {
                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                DatabaseRepository.approvePayment(id)
                call.respond(mapOf("success" to true))
            }

            post("/payments/reject/{id}") {
                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                DatabaseRepository.rejectPayment(id)
                call.respond(mapOf("success" to true))
            }

            post("/driver/approve/{id}") {
                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                DatabaseRepository.updateDriverStatus(id, "APPROVED")
                call.respond(mapOf("success" to true))
            }

            post("/driver/reject/{id}") {
                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                DatabaseRepository.updateDriverStatus(id, "REJECTED")
                call.respond(mapOf("success" to true))
            }
        }

        post("/customer/login") {
            try {
                val req = call.receive<LoginRequest>()
                val phone = req.phone
                val password = req.password
                println("DEBUG: Customer Login Attempt for: '$phone'")
                if (phone.isNullOrBlank() || password.isNullOrBlank()) {
                    call.respond(AuthResponse(false, "Phone and password are required", null, null))
                    return@post
                }
                
                val resp = DatabaseRepository.loginCustomer(phone, password)
                println("DEBUG: Customer Login Result for '$phone': success=${resp.success}, msg=${resp.message}")
                call.respond(resp)
            } catch (e: Throwable) {
                println("DEBUG: Customer Login Exception: ${e.localizedMessage}")
                call.respond(AuthResponse(false, "Login error: ${e.localizedMessage}", null, null))
            }
        }



        post("/customer/google-login") {
            val req = call.receive<LoginRequest>()
            val idToken = req.googleToken
            if (idToken.isNullOrBlank()) {
                call.respond(AuthResponse(false, "Google token is required", null, null))
                return@post
            }

            val googleClientId = System.getenv("GOOGLE_CLIENT_ID") ?: throw IllegalStateException("GOOGLE_CLIENT_ID not set")
            val verifier = GoogleIdTokenVerifier.Builder(NetHttpTransport(), GsonFactory())
                .setAudience(listOf(googleClientId))
                .build()

            try {
                val token = verifier.verify(idToken)
                if (token != null) {
                    val payload = token.payload
                    val email = payload.email
                    val uid = payload.subject // Google unique ID
                    
                    val user = DatabaseRepository.syncCustomerWithFirebase(email, uid)
                    if (user != null) {
                        call.respond(AuthResponse(true, "Success", user["id"].toString(), user["name"].toString()))
                    } else {
                        call.respond(AuthResponse(false, "USER_NOT_FOUND", null, null))
                    }
                } else {
                    call.respond(AuthResponse(false, "Invalid Google token", null, null))
                }
            } catch (e: Exception) {
                call.respond(AuthResponse(false, "Google verification failed: ${e.message}", null, null))
             }
        }

        post("/customer/register") {
            try {
                val req = call.receive<CustomerRegisterRequest>()
                println("Backend: Registering customer ${req.email}")
                val userId = DatabaseRepository.registerCustomer(req)
                if (userId != null) {
                    println("Backend: Registration successful for ID $userId")
                    call.respond(AuthResponse(true, "Registration successful", userId.toString(), req.name))
                } else {
                    println("Backend: Registration failed in DB helper")
                    call.respond(AuthResponse(false, "Registration failed", null, null))
                }
            } catch (e: Exception) {
                println("Backend: Customer registration error: ${e.message}")
                e.printStackTrace()
                call.respond(AuthResponse(false, e.message ?: "Server Error", null, null))
            }
        }

        get("/customer/profile/{id}") {
            val id = call.parameters["id"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest)
            val profile = DatabaseRepository.getCustomerProfile(id)
            if (profile != null) {
                call.respond(profile)
            } else {
                call.respond(HttpStatusCode.NotFound, mapOf("success" to false, "message" to "Customer not found"))
            }
        }

        post("/customer/update-profile") {
            try {
                val p = call.receiveParameters()
                val idStr = p["customer_id"] ?: ""
                val id = idStr.toIntOrNull() ?: return@post call.respond(AuthResponse(false, "Invalid ID format: $idStr", null, null))
                
                val name = p["name"] ?: ""
                val email = p["email"] ?: ""
                val phone = DatabaseRepository.normalizePhone(p["phone"])
                val address = p["address"] ?: ""
                val region = p["region"] ?: ""
                val profilePicture = p["profile_picture"]

                println("DEBUG: Updating profile for customer ID: $id")
                val success = DatabaseRepository.updateCustomerProfile(
                    id = id,
                    name = name,
                    email = email,
                    phone = phone,
                    address = address,
                    region = region,
                    profilePicture = profilePicture
                )
                
                if (success) {
                    call.respond(AuthResponse(true, "Profile updated successfully", id.toString(), name))
                } else {
                    val exists = DatabaseRepository.getCustomerProfile(id) != null
                    val errorMsg = if (!exists) "Customer ID $id not found" else "Update failed (Check for duplicate email or phone)"
                    println("DEBUG: Profile update failed for ID $id. Exists: $exists")
                    call.respond(AuthResponse(false, errorMsg, null, null))
                }
            } catch (e: Exception) {
                println("DEBUG: Profile update error: ${e.message}")
                call.respond(AuthResponse(false, "Server Error: ${e.message}", null, null))
            }
        }

        get("/customer/saved-places/{customerId}") {
            val customerId = call.parameters["customerId"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest)
            call.respond(DatabaseRepository.getSavedPlaces(customerId))
        }

        get("/customer/trips/{customerId}") {
            val customerId = call.parameters["customerId"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest)
            call.respond(DatabaseRepository.getCustomerTrips(customerId))
        }

        get("/customer/milestone-progress/{customerId}") {
            val customerId = call.parameters["customerId"]?.toIntOrNull()
            if (customerId == null) {
                call.respond(HttpStatusCode.BadRequest, "Invalid customer ID")
                return@get
            }
            val progress = DatabaseRepository.getCustomerMilestoneProgress(customerId)
            call.respond(progress)
        }

        get("/customer/discount-rate/{customerId}") {
            val customerId = call.parameters["customerId"]?.toIntOrNull()
            if (customerId == null) {
                call.respond(mapOf("discountRate" to 0))
                return@get
            }
            val progress = DatabaseRepository.getCustomerMilestoneProgress(customerId)
            val activeRate = if (progress.isRewardAvailable) progress.milestoneDiscountPercent else if (progress.everydayDiscountEnabled) progress.everydayDiscountPercent else 0
            call.respond(mapOf("discountRate" to activeRate))
        }

        post("/customer/saved-places") {
            try {
                val req = call.receive<SavedPlace>()
                val success = DatabaseRepository.addSavedPlace(req)
                call.respond(mapOf("success" to success))
            } catch (e: Exception) {
                call.respond(HttpStatusCode.InternalServerError, mapOf("success" to false, "message" to e.localizedMessage))
            }
        }

        put("/customer/saved-places/{id}") {
            try {
                val id = call.parameters["id"] ?: return@put call.respond(HttpStatusCode.BadRequest)
                val req = call.receive<SavedPlace>()
                val success = DatabaseRepository.updateSavedPlace(id, req)
                call.respond(mapOf<String, Any>("success" to success))
            } catch (e: Exception) {
                call.respond(HttpStatusCode.InternalServerError, mapOf("success" to false, "message" to e.localizedMessage))
            }
        }

        delete("/customer/saved-places/{id}") {
            val id = call.parameters["id"] ?: return@delete call.respond(HttpStatusCode.BadRequest)
            val success = DatabaseRepository.deleteSavedPlace(id)
            call.respond(mapOf<String, Any>("success" to success))
        }

        get("/driver/profile/{id}") {
            val idStr = call.parameters["id"] ?: return@get call.respond(HttpStatusCode.BadRequest)
            val role = call.request.queryParameters["role"]
            val profile = DatabaseRepository.getDriverProfileByPrefixedId(idStr, role)
            if (profile != null) {
                call.respond(profile)
            } else {
                call.respond(HttpStatusCode.NotFound, mapOf("success" to false, "message" to "Driver profile not found"))
            }
        }

        get("/fleet/profile/{id}") {
            val idStr = call.parameters["id"] ?: return@get call.respond(HttpStatusCode.BadRequest)
            val numericId = idStr.removePrefix("OWNER:").toIntOrNull() ?: idStr.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest)
            val profile = DatabaseRepository.getFleetOwnerProfile(numericId)
            if (profile != null) {
                call.respond(profile)
            } else {
                call.respond(HttpStatusCode.NotFound, mapOf("success" to false, "message" to "Fleet Owner profile not found"))
            }
        }

        post("/driver/profile/update") {
            try {
                val req = call.receive<Map<String, String>>()
                val idStr = req["id"] ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("success" to false, "message" to "Missing ID"))
                val name = req["name"] ?: ""
                val email = req["email"] ?: ""
                val phone = req["phone"] ?: ""
                val companyName = req["company_name"] ?: ""
                val regNumber = req["registration_number"] ?: ""
                val region = req["region"] ?: "Greater Accra"

                var success = false
                if (idStr.startsWith("OWNER:")) {
                    val numericId = idStr.removePrefix("OWNER:").toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    success = DatabaseRepository.updateFleetOwnerProfile(numericId, name, email, phone, companyName, regNumber, region)
                } else if (idStr.startsWith("DRIVER:")) {
                    val numericId = idStr.removePrefix("DRIVER:").toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val vehicleType = req["vehicle_type"]
                    val vehicleNumber = req["vehicle_number"]
                    val vehicleModel = req["vehicle_model"]
                    success = DatabaseRepository.updateDriverProfile(numericId, name, email, phone, region, vehicleType, vehicleNumber, vehicleModel, companyName)
                } else {
                    val numericId = idStr.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val role = req["user_role"]
                    if (role?.uppercase() == "OWNER") {
                        success = DatabaseRepository.updateFleetOwnerProfile(numericId, name, email, phone, companyName, regNumber, region)
                    } else {
                        val vehicleType = req["vehicle_type"]
                        val vehicleNumber = req["vehicle_number"]
                        val vehicleModel = req["vehicle_model"]
                        success = DatabaseRepository.updateDriverProfile(numericId, name, email, phone, region, vehicleType, vehicleNumber, vehicleModel, companyName)
                    }
                }

                if (success) {
                    call.respond(mapOf("success" to true, "message" to "Profile updated successfully"))
                } else {
                    call.respond(HttpStatusCode.InternalServerError, mapOf("success" to false, "message" to "Failed to update profile"))
                }
            } catch (e: Throwable) {
                call.respond(HttpStatusCode.InternalServerError, mapOf("success" to false, "message" to e.localizedMessage))
            }
        }

        post("/driver/login") {
            try {
                val req = call.receive<LoginRequest>()
                val phone = req.phone
                val password = req.password
                val role = req.role ?: "DRIVER"
                println("DEBUG: Driver Login Attempt for: '$phone' (role=$role)")
                if (phone.isNullOrBlank() || password.isNullOrBlank()) {
                    call.respond(AuthResponse(false, "Phone and password are required", null, null))
                    return@post
                }

                val resp = DatabaseRepository.loginDriver(phone, password, role)
                println("DEBUG: Driver Login Result for '$phone': success=${resp.success}, msg=${resp.message}")
                call.respond(resp)
            } catch (e: Throwable) {
                println("DEBUG: Driver Login Exception: ${e.localizedMessage}")
                call.respond(AuthResponse(false, "Login error: ${e.localizedMessage}", null, null))
            }
        }

        post("/fleet/login") {
            try {
                val req = call.receive<LoginRequest>()
                val phone = req.phone
                val password = req.password
                println("DEBUG: Fleet Owner Login Attempt for: '$phone'")
                if (phone.isNullOrBlank() || password.isNullOrBlank()) {
                    call.respond(AuthResponse(false, "Phone and password are required", null, null))
                    return@post
                }

                val resp = DatabaseRepository.loginFleetOwner(phone, password)
                println("DEBUG: Fleet Owner Login Result for '$phone': success=${resp.success}, msg=${resp.message}")
                call.respond(resp)
            } catch (e: Throwable) {
                println("DEBUG: Fleet Owner Login Exception: ${e.localizedMessage}")
                call.respond(AuthResponse(false, "Login error: ${e.localizedMessage}", null, null))
            }
        }



        post("/driver/google-login") {
            val req = call.receive<LoginRequest>()
            val idToken = req.googleToken
            if (idToken.isNullOrBlank()) {
                call.respond(AuthResponse(false, "Google token is required", null, null))
                return@post
            }

            val googleClientId = System.getenv("GOOGLE_CLIENT_ID") ?: throw IllegalStateException("GOOGLE_CLIENT_ID not set")
            val verifier = GoogleIdTokenVerifier.Builder(NetHttpTransport(), GsonFactory())
                .setAudience(listOf(googleClientId))
                .build()

            try {
                val token = verifier.verify(idToken)
                if (token != null) {
                    val payload = token.payload
                    val email = payload.email
                    val name = payload["name"] as? String ?: "Google Driver"
                    val uid = payload.subject
                    
                    val user = DatabaseRepository.syncDriverWithFirebase(email, uid)
                    if (user != null) {
                        call.respond(AuthResponse(
                            success = true, 
                            message = "Success", 
                            user_id = user.id.toString(), 
                            name = user.fullName,
                            status = user.status,
                            user_role = user.userRole,
                            vehicle_type = user.vehicleType
                        ))
                    } else {
                        call.respond(AuthResponse(false, "USER_NOT_FOUND", null, null))
                    }
                } else {
                    call.respond(AuthResponse(false, "Invalid Google token", null, null))
                }
            } catch (e: Exception) {
                call.respond(AuthResponse(false, "Google verification failed: ${e.message}", null, null))
            }
        }

        post("/driver/register") {
            try {
                val multipart = call.receiveMultipart()
                val data = mutableMapOf<String, String>()
                multipart.forEachPart { part ->
                    when (part) {
                        is PartData.FormItem -> {
                            val key = part.name ?: ""
                            if (key.isNotBlank()) {
                                data[key] = part.value
                            }
                        }
                        else -> {}
                    }
                    part.dispose()
                }
                val driverId = DatabaseRepository.registerDriver(data)
                if (driverId != null) {
                    call.respond(AuthResponse(
                        success = true, 
                        message = "Success", 
                        user_id = driverId.toString(), 
                        name = data["full_name"]
                    ))
                } else {
                    call.respond(HttpStatusCode.BadRequest, AuthResponse(false, "Registration failed. Please check details.", null, null))
                }
            } catch (e: Throwable) {
                println("Error registering user: ${e.message}")
                val msg = when {
                    e is IllegalArgumentException -> e.message ?: "Account with these details already exists."
                    e.message?.contains("phone", ignoreCase = true) == true -> "Phone number is already registered to an existing driver account."
                    e.message?.contains("email", ignoreCase = true) == true -> "Email address is already registered."
                    e.message?.contains("license", ignoreCase = true) == true -> "License number is already registered."
                    e.message?.contains("duplicate key", ignoreCase = true) == true -> "An account with these details already exists."
                    else -> e.message ?: "Registration failed"
                }
                call.respond(HttpStatusCode.BadRequest, AuthResponse(false, msg, null, null))
            }
        }

        // --- PASSWORD RESET REMOVED ---

        get("/pricing/config") { call.respond(DatabaseRepository.getPricingConfig()) }

        route("/api/v1") {
            get("/products") {
                call.respond(DatabaseRepository.getAllProducts())
            }
            get("/products/{id}") {
                val id = call.parameters["id"]?.toIntOrNull()
                if (id == null) {
                    call.respond(HttpStatusCode.BadRequest, "Invalid ID")
                    return@get
                }
                val product = DatabaseRepository.getProduct(id)
                if (product != null) {
                    call.respond(product)
                } else {
                    call.respond(HttpStatusCode.NotFound, "Product not found")
                }
            }
        }

        post("/orders/estimates") {
            val p = call.receiveParameters()
            val lat = p["lat"]?.toDoubleOrNull() ?: 0.0
            val lng = p["lng"]?.toDoubleOrNull() ?: 0.0
            val dist = p["dist"]?.toDoubleOrNull() ?: 0.0
            val dur = p["dur"]?.toDoubleOrNull() ?: 0.0
            val pickupLoc = p["pickupLocation"] ?: p["pickup"] ?: ""
            val dropOffLoc = p["dropOffLocation"] ?: p["dropoff"] ?: ""
            val dropLat = p["dropLat"]?.toDoubleOrNull() ?: p["dropOffLat"]?.toDoubleOrNull() ?: 0.0
            val dropLng = p["dropLng"]?.toDoubleOrNull() ?: p["dropOffLng"]?.toDoubleOrNull() ?: 0.0
            val customerId = p["customerId"]?.toIntOrNull() ?: p["customer_id"]?.toIntOrNull()

            val config = DatabaseRepository.getPricingConfig()
            val peak = config.peakMultiplier
            val isAirportToll = com.example.famekodriver.core.domain.model.TollUtils.isAirportTollZone(pickupLoc, lat, lng) || 
                                com.example.famekodriver.core.domain.model.TollUtils.isAirportTollZone(dropOffLoc, dropLat, dropLng)
            val tollFee = if (isAirportToll) config.airportTollFee else 0.0

            var appliedDiscountType = "NONE"
            var appliedDiscountPercent = 0

            if (customerId != null) {
                val progress = DatabaseRepository.getCustomerMilestoneProgress(customerId)
                if (progress.availableRewards > 0) {
                    appliedDiscountType = "MILESTONE"
                    appliedDiscountPercent = config.milestoneDiscountPercent
                }
            }
            if (appliedDiscountType == "NONE" && config.everydayDiscountEnabled) {
                appliedDiscountType = "EVERYDAY"
                appliedDiscountPercent = config.everydayDiscountPercent.coerceIn(10, 15)
            }

            val categories = DatabaseRepository.getRideCategories()
            val estimates = categories
                .filter { cat ->
                    if (cat.serviceId.equals("Pragya", ignoreCase = true) && dist > 10.0) return@filter false
                    if (cat.serviceId.equals("Bicycle", ignoreCase = true) && dist > 5.0) return@filter false
                    true
                }
                .map { cat ->
                    val nearest = if (lat != 0.0) {
                        DatabaseRepository.getNearbyDrivers(lat, lng, 10.0, cat.serviceId).firstOrNull()
                    } else null
                    
                    val eta = nearest?.pickupEtaMin?.toInt() ?: 5
                    val unmultipliedBaseFare = max(cat.minFare, cat.baseFare + (dist * cat.perKmRate) + (dur * cat.perMinuteRate))
                    val unmultipliedTotalFare = java.math.BigDecimal(unmultipliedBaseFare + tollFee).setScale(2, java.math.RoundingMode.HALF_UP).toDouble()

                    val baseFareWithSurge = max(cat.minFare, (cat.baseFare + (dist * cat.perKmRate) + (dur * cat.perMinuteRate)) * peak)
                    val baseOriginalFare = java.math.BigDecimal(baseFareWithSurge).setScale(2, java.math.RoundingMode.HALF_UP).toDouble()

                    val isSurgeApplied = peak > 1.0 && baseOriginalFare > (unmultipliedBaseFare + 0.01)

                    val discountAmount = java.math.BigDecimal(baseOriginalFare * (appliedDiscountPercent / 100.0)).setScale(2, java.math.RoundingMode.HALF_UP).toDouble()
                    val discountedBaseFare = baseOriginalFare - discountAmount

                    val finalTotalFare = java.math.BigDecimal(discountedBaseFare + tollFee).setScale(2, java.math.RoundingMode.HALF_UP).toDouble()
                    val totalOriginalFare = java.math.BigDecimal(baseOriginalFare + tollFee).setScale(2, java.math.RoundingMode.HALF_UP).toDouble()

                    RideEstimateResponse(
                        serviceId = cat.serviceId,
                        name = cat.name,
                        description = cat.description ?: "",
                        fare = finalTotalFare,
                        pickupEtaMin = eta,
                        icon = cat.icon ?: "car",
                        serviceType = cat.serviceType,
                        isAvailableInRegion = true,
                        availabilityStatus = if (nearest != null) "AVAILABLE" else "BUSY",
                        hasAirportToll = isAirportToll,
                        tollFee = tollFee,
                        baseFareWithoutSurge = unmultipliedTotalFare,
                        isDemandSurgeApplied = isSurgeApplied,
                        originalFare = totalOriginalFare,
                        discountType = appliedDiscountType,
                        discountPercent = appliedDiscountPercent,
                        discountAmount = discountAmount
                    )
                }
            
            call.respond(estimates)
        }

        route("/orders") {
            post("/create") {
                try {
                    val req = call.receive<OrderCreateRequest>()

                    // Enforce distance limits for specific vehicle types
                    if (req.requestedVehicleType?.equals("Pragya", ignoreCase = true) == true && req.distanceKm > 10.0) {
                        return@post call.respond(mapOf("success" to false, "message" to "Pragya is only available for trips under 10km"))
                    }
                    if (req.requestedVehicleType?.equals("Bicycle", ignoreCase = true) == true && req.distanceKm > 5.0) {
                        return@post call.respond(mapOf("success" to false, "message" to "Bicycle is only available for trips under 5km"))
                    }

                    println("DEBUG: New Order Request from Customer ${req.customerId}: Pickup=(${req.pickupLat}, ${req.pickupLng}), Type=${req.requestedVehicleType}")
                    val pin = (1000..9999).random().toString()
                    
                    val orderData = DatabaseRepository.createOrder(req, pin)
                    if (orderData != null) {
                        val (orderId, deliveryId) = orderData
                        broadcastOrderUpdateToAdmins(orderId)
                        val isScheduled = !req.scheduledTime.isNullOrBlank()
                        val initialStatus = if (isScheduled) "SCHEDULED" else "PENDING"

                        // 3. Notify Nearby Drivers (Only if NOT scheduled)
                        if (!isScheduled) {
                            application.launch {
                                var attempt = 1
                                var currentRadius = 5.0
                                val maxAttempts = 5
                                
                                val config = DatabaseRepository.getPricingConfig()
                                val commissionPercent = config.driverCommissionPercent
                                val driverEarnings = if (req.serviceType == ServiceType.RENTAL) {
                                    req.estimatedFare * (1.0 - (commissionPercent / 100.0))
                                } else {
                                    req.estimatedFare
                                }

                                while (attempt <= maxAttempts) {
                                    val currentStatus = DatabaseRepository.getOrderStatus(orderId)
                                    if (currentStatus != "PENDING") {
                                        println("DEBUG: Order $orderId is no longer PENDING (status=$currentStatus). Halting dispatch loop immediately.")
                                        break
                                    }

                                    println("DEBUG: Dispatch attempt $attempt for order $orderId (radius: ${currentRadius}km)")
                                    val nearby = DatabaseRepository.getNearbyDrivers(req.pickupLat, req.pickupLng, currentRadius, req.requestedVehicleType)
                                    val bestEta = nearby.firstOrNull()?.pickupEtaMin ?: 5.0

                                    val deliveryObj = Delivery(
                                        id = deliveryId.toString(),
                                        orderId = orderId,
                                        driverId = null,
                                        pickupLocation = req.pickupLocation,
                                        dropOffLocation = req.dropOffLocation,
                                        pickupLat = req.pickupLat,
                                        pickupLng = req.pickupLng,
                                        dropOffLat = req.dropOffLat,
                                        dropOffLng = req.dropOffLng,
                                        status = DeliveryStatus.PENDING,
                                        distanceKm = req.distanceKm,
                                        estimatedEarnings = driverEarnings,
                                        pickupEtaMin = bestEta,
                                        customerName = DatabaseRepository.getCustomerName(req.customerId.toInt()) ?: "Customer",
                                        customerPhone = DatabaseRepository.getCustomerPhone(req.customerId.toInt()) ?: "",
                                        customerProfilePic = DatabaseRepository.getCustomerProfilePic(req.customerId.toInt()),
                                        totalFare = req.estimatedFare,
                                        requestedVehicleType = req.requestedVehicleType,
                                        peakMultiplier = config.peakMultiplier,
                                        isSurgeApplied = (config.peakMultiplier > 1.0)
                                    )

                                    // Try to lock and offer to multiple drivers (top 5)
                                    var offersCount = 0
                                    val maxOffersPerAttempt = 5

                                    for (driver in nearby) {
                                        if (RedisManager.tryLockDriver(driver.id, ttlSeconds = 20)) {
                                            println("DEBUG: Offering order $orderId to DRIVER_${driver.id}")
                                            sendToUser("DRIVER_${driver.id}", "NEW_DELIVERY", deliveryObj)
                                            offersCount++
                                            if (offersCount >= maxOffersPerAttempt) break
                                        }
                                    }

                                    if (offersCount > 0) {
                                        delay(15000)
                                        val status = DatabaseRepository.getOrderStatus(orderId)
                                        if (status != "PENDING") {
                                            println("DEBUG: Order $orderId no longer pending ($status). Dispatch finished.")
                                            break
                                        } else {
                                            println("DEBUG: Order $orderId still pending after 15s delay. Expanding search...")
                                        }
                                    } else {
                                        println("DEBUG: No available/unlocked drivers found for order $orderId in radius ${currentRadius}km. Immediate expansion.")
                                    }

                                    attempt++
                                    currentRadius += 5.0 // Expand search
                                    sendToUser("CUSTOMER_${req.customerId}", "ORDER_RETRY", mapOf(
                                        "type" to "ORDER_RETRY",
                                        "attempt" to attempt - 1,
                                        "maxAttempts" to maxAttempts,
                                        "radius" to currentRadius,
                                        "message" to "Expanding search area..."
                                    ))
                                }
                                
                                if (DatabaseRepository.getOrderStatus(orderId) == "PENDING" && attempt > maxAttempts) {
                                    println("DEBUG: Order $orderId timed out after $maxAttempts attempts.")
                                    sendToUser("CUSTOMER_${req.customerId}", "ORDER_TIMEOUT", mapOf("orderId" to orderId))
                                }
                            }
                        }

                        call.respond(mapOf("success" to true, "orderId" to orderId, "status" to initialStatus))
                    } else {
                        call.respond(mapOf("success" to false, "message" to "Failed to create order record"))
                    }
                } catch (e: Exception) {
                    application.log.error("Order creation failed", e)
                    call.respond(HttpStatusCode.InternalServerError, mapOf("success" to false, "message" to e.localizedMessage))
                }
            }

            get("/status/{orderId}") {
                val orderId = call.parameters["orderId"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest)
                val details = DatabaseRepository.getOrderStatusDetails(orderId)
                if (details != null) {
                    call.respond(details)
                } else {
                    call.respond(mapOf("success" to false, "message" to "Order not found"))
                }
            }

            post("/cancel/{orderId}") {
                val orderId = call.parameters["orderId"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                val acceptedDriverId = DatabaseRepository.getDriverIdForOrder(orderId)
                
                DatabaseRepository.cancelOrder(orderId)
                RedisManager.setChatRetention(orderId)
                broadcastOrderUpdateToAdmins(orderId)
                
                val cancelPayload = mapOf("orderId" to orderId, "status" to "CANCELLED")

                if (acceptedDriverId != null && acceptedDriverId > 0) {
                    println("DEBUG: Sending ORDER_CANCELLED notification to accepted DRIVER_$acceptedDriverId for Order $orderId")
                    sendToUser("DRIVER_$acceptedDriverId", "ORDER_CANCELLED", cancelPayload)
                    sendToUser("DRIVER_$acceptedDriverId", "ORDER_STATUS_UPDATE", cancelPayload)
                }
                
                broadcastToDrivers("OFFER_INVALIDATED", cancelPayload)
                broadcastToDrivers("ORDER_CANCELLED", cancelPayload)

                call.respond(mapOf("success" to true))
            }

            get("/active/{customerId}") {
                val customerId = call.parameters["customerId"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest)
                val details = DatabaseRepository.getActiveOrderForCustomer(customerId)
                if (details != null) {
                    call.respond(details)
                } else {
                    call.respond(OrderStatusResponse(success = false, status = "IDLE"))
                }
            }

            post("/verify-pin") {
                val p = call.receiveParameters()
                val orderId = p["orderId"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                val pin = p["pin"] ?: ""
                
                val success = DatabaseRepository.verifyOrderPin(orderId, pin)
                call.respond(mapOf("success" to success, "message" to if (success) "" else "Invalid PIN"))
            }
        }

        post("/paystack-webhook") {
            // Deprecated - using /paystack/webhook instead
            call.respond(HttpStatusCode.MovedPermanently)
        }

        route("/fleet") {
            get("/vehicles") {
                val ownerIdStr = call.parameters["owner_id"] ?: return@get call.respond(HttpStatusCode.BadRequest)
                val role = call.parameters["role"]
                val vehicles = DatabaseRepository.getFleetVehiclesByOwnerIdStr(ownerIdStr, role)
                call.respond(vehicles)
            }
            post("/add-vehicle") {
                try {
                    val p = call.receiveParameters()
                    val ownerIdStr = p["owner_id"] ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("success" to false, "message" to "Missing owner_id"))
                    DatabaseRepository.addVehicleToFleet(
                        ownerIdStr = ownerIdStr,
                        name = p["name"] ?: "",
                        model = p["model"] ?: "",
                        type = p["type"] ?: "",
                        number = p["number"] ?: "",
                        rate = p["rate"]?.toDoubleOrNull() ?: 0.0,
                        description = p["description"],
                        features = p["features"],
                        imageUrls = p["image_urls"],
                        location = p["location"],
                        lat = p["lat"]?.toDoubleOrNull(),
                        lng = p["lng"]?.toDoubleOrNull(),
                        seats = p["seats"]?.toIntOrNull(),
                        transmission = p["transmission"],
                        fuelType = p["fuel_type"],
                        ownerRole = p["owner_role"]
                    )
                    call.respond(mapOf("success" to true))
                } catch (e: Exception) {
                    println("Error adding vehicle: ${e.message}")
                    e.printStackTrace()
                    call.respond(HttpStatusCode.InternalServerError, mapOf("success" to false, "message" to (e.message ?: "Server Error")))
                }
            }
            post("/update-vehicle") {
                val p = call.receiveParameters()
                val vehicleId = p["vehicle_id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                DatabaseRepository.updateFleetVehicle(
                    id = vehicleId,
                    name = p["name"] ?: "",
                    model = p["model"] ?: "",
                    type = p["type"] ?: "",
                    number = p["number"] ?: "",
                    rate = p["rate"]?.toDoubleOrNull() ?: 0.0,
                    description = p["description"],
                    features = p["features"],
                    imageUrls = p["image_urls"],
                    status = p["status"],
                    seats = p["seats"]?.toIntOrNull(),
                    transmission = p["transmission"],
                    fuelType = p["fuel_type"]
                )
                call.respond(mapOf("success" to true))
            }
        }

        route("/rentals") {
            get("/vehicles") {
                println("API: Fetching all fleet vehicles for catalog...")
                val vehicles = DatabaseRepository.getAllFleetVehicles(onlyAvailable = false)
                call.respond(vehicles)
            }
            get("/{id}") {
                val id = call.parameters["id"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest)
                val rental = DatabaseRepository.getRentalById(id)
                if (rental != null) {
                    call.respond(mapOf("success" to true, "rental" to rental))
                } else {
                    call.respond(mapOf("success" to false))
                }
            }

            // --- CUSTOMER RENTAL DRIVING LICENCE UPLOAD & RETRIEVAL (REDIS ENCRYPTED) ---
            post("/{id}/licence/upload") {
                val rentalId = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("success" to false, "message" to "Invalid rental ID"))

                val caller = call.extractAuthenticatedCaller()
                if (caller == null) {
                    return@post call.respond(HttpStatusCode.Unauthorized, mapOf("success" to false, "message" to "Unauthenticated request: Valid JWT token or Admin session required"))
                }

                val rental = DatabaseRepository.getRentalById(rentalId)
                if (rental == null) {
                    return@post call.respond(HttpStatusCode.NotFound, mapOf("success" to false, "message" to "Rental booking not found"))
                }

                var imageBytes: ByteArray? = null
                var mimeType = "image/jpeg"

                if (call.request.contentType().match(ContentType.MultiPart.FormData)) {
                    val multipart = call.receiveMultipart()
                    multipart.forEachPart { part ->
                        when (part) {
                            is PartData.FileItem -> {
                                val bytes = part.streamProvider().readBytes()
                                if (bytes.isNotEmpty()) {
                                    imageBytes = bytes
                                    part.contentType?.toString()?.let { mimeType = it }
                                }
                            }
                            else -> {}
                        }
                        part.dispose()
                    }
                } else {
                    val params = call.receiveParameters()
                    val base64Data = params["image_base64"] ?: params["data"]
                    if (!base64Data.isNullOrBlank()) {
                        try {
                            val cleanBase64 = if (base64Data.contains(",")) base64Data.substringAfter(",") else base64Data
                            imageBytes = java.util.Base64.getDecoder().decode(cleanBase64)
                        } catch (_: Exception) {}
                    }
                }

                if (imageBytes == null || imageBytes!!.isEmpty()) {
                    return@post call.respond(HttpStatusCode.BadRequest, mapOf("success" to false, "message" to "No licence image content provided"))
                }

                if (imageBytes!!.size > 10 * 1024 * 1024) {
                    return@post call.respond(HttpStatusCode.PayloadTooLarge, mapOf("success" to false, "message" to "Licence image exceeds 10MB size limit"))
                }

                val rentalCustomerId = (rental["customer_id"] as? Number)?.toInt() ?: 0
                val isAuthorizedCustomer = (caller.role == "CUSTOMER" && caller.userId == rentalCustomerId)
                if (!isAuthorizedCustomer && !caller.isAdmin) {
                    return@post call.respond(HttpStatusCode.Forbidden, mapOf("success" to false, "message" to "Forbidden: Only the booking customer can upload this licence"))
                }

                val saved = DatabaseRepository.saveCustomerRentalLicence(rentalId, imageBytes!!, mimeType)
                if (saved) {
                    call.respond(mapOf("success" to true, "message" to "Customer rental licence encrypted and stored securely in Redis."))
                } else {
                    call.respond(HttpStatusCode.InternalServerError, mapOf("success" to false, "message" to "Failed to save licence to temporary secure storage"))
                }
            }

            get("/{id}/licence") {
                val rentalId = call.parameters["id"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("success" to false, "message" to "Invalid rental ID"))

                val caller = call.extractAuthenticatedCaller()
                if (caller == null) {
                    return@get call.respond(HttpStatusCode.Unauthorized, mapOf("success" to false, "message" to "Unauthenticated request: Valid JWT token or Admin session required"))
                }

                val rental = DatabaseRepository.getRentalById(rentalId)
                if (rental == null) {
                    return@get call.respond(HttpStatusCode.NotFound, mapOf("success" to false, "message" to "Rental booking not found"))
                }

                val rentalCustomerId = (rental["customer_id"] as? Number)?.toInt() ?: 0
                val vehicleOwnerId = (rental["owner_id"] as? Number)?.toInt()
                    ?: (rental["vehicle_owner_id"] as? Number)?.toInt()
                    ?: 0

                val isAuthorizedCustomer = (caller.role == "CUSTOMER" && caller.userId == rentalCustomerId)
                val isAuthorizedFleetOwner = (caller.userId == vehicleOwnerId && vehicleOwnerId > 0)
                val isAdmin = caller.isAdmin

                if (!isAuthorizedCustomer && !isAuthorizedFleetOwner && !isAdmin) {
                    return@get call.respond(HttpStatusCode.Forbidden, mapOf("success" to false, "message" to "Unauthorized access to customer rental licence document"))
                }

                val licenceData = DatabaseRepository.getCustomerRentalLicence(rentalId)
                if (licenceData != null) {
                    val (imageBytes, mimeType) = licenceData
                    val contentType = try { ContentType.parse(mimeType) } catch (_: Exception) { ContentType.Image.JPEG }
                    call.respondBytes(imageBytes, contentType, HttpStatusCode.OK)
                } else {
                    call.respond(HttpStatusCode.NotFound, mapOf("success" to false, "message" to "Customer rental licence document not found or expired"))
                }
            }
            get("/rates") {
                call.respond(DatabaseRepository.getRentalRates())
            }
            post("/book") {
                try {
                    val req = call.receive<RentalBookRequest>()
                    application.log.info("Processing rental booking request: customer=${req.customerId}, vehicle=${req.vehicleId}, total=${req.totalPrice}")
                    
                    val bookingCode = (1000..9999).random().toString()
                    
                    val rentalId = DatabaseRepository.bookRental(req, bookingCode)
                    if (rentalId != null) {
                        try {
                            notifyRentalStatusUpdate(rentalId, "PENDING_OWNER_APPROVAL")
                        } catch (_: Exception) {}

                        call.respond(mapOf(
                            "success" to true, 
                            "rentalId" to rentalId, 
                            "bookingCode" to bookingCode,
                            "message" to "Rental request submitted. Awaiting owner approval."
                        ))
                    } else {
                        call.respond(HttpStatusCode.BadRequest, mapOf(
                            "success" to false, 
                            "message" to "Sorry, this vehicle is no longer available for the selected rental period."
                        ))
                    }
                } catch (e: IllegalStateException) {
                    call.respond(HttpStatusCode.BadRequest, mapOf(
                        "success" to false, 
                        "message" to (e.message ?: "Sorry, this vehicle is no longer available for the selected rental period.")
                    ))
                } catch (e: Throwable) {
                    application.log.error("CRITICAL: Rental booking failed", e)
                    call.respond(HttpStatusCode.InternalServerError, mapOf(
                        "success" to false, 
                        "message" to "Server error: ${e.localizedMessage ?: "Unknown error"}"
                    ))
                }
            }
            post("/approve/{id}") {
                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                val p = call.receiveParameters()
                val ownerId = p["ownerId"]?.toIntOrNull() ?: 1
                val success = DatabaseRepository.approveRental(id, ownerId)
                if (success) {
                    notifyRentalStatusUpdate(id, "APPROVED_AWAITING_PAYMENT")
                    call.respond(mapOf("success" to true, "message" to "Rental approved."))
                } else {
                    call.respond(HttpStatusCode.BadRequest, mapOf("success" to false, "message" to "Failed to approve rental."))
                }
            }
            post("/reject/{id}") {
                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                val p = call.receiveParameters()
                val ownerId = p["ownerId"]?.toIntOrNull() ?: 1
                val success = DatabaseRepository.rejectRental(id, ownerId)
                if (success) {
                    notifyRentalStatusUpdate(id, "REJECTED")
                    call.respond(mapOf("success" to true, "message" to "Rental rejected."))
                } else {
                    call.respond(HttpStatusCode.BadRequest, mapOf("success" to false, "message" to "Failed to reject rental."))
                }
            }
            post("/record-cash-payment") {
                val p = call.receiveParameters()
                val rentalId = p["rentalId"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                val ownerId = p["ownerId"]?.toIntOrNull() ?: 1
                val amount = p["amount"]?.toDoubleOrNull() ?: 0.0
                val success = DatabaseRepository.recordCashPayment(rentalId, ownerId, amount)
                if (success) {
                    notifyRentalStatusUpdate(rentalId, "BOOKED")
                    call.respond(mapOf("success" to true, "message" to "Cash payment recorded."))
                } else {
                    call.respond(HttpStatusCode.BadRequest, mapOf("success" to false, "message" to "Failed to record cash payment."))
                }
            }
            post("/request-return/{id}") {
                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                val p = call.receiveParameters()
                val customerId = p["customerId"]?.toIntOrNull() ?: 1
                val success = DatabaseRepository.requestRentalReturn(id, customerId)
                if (success) {
                    notifyRentalStatusUpdate(id, "RETURN_PENDING")
                    call.respond(mapOf("success" to true, "message" to "Return requested."))
                } else {
                    call.respond(HttpStatusCode.BadRequest, mapOf("success" to false, "message" to "Failed to request return."))
                }
            }
            post("/confirm-return") {
                val p = call.receiveParameters()
                val rentalId = p["rentalId"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                val ownerId = p["ownerId"]?.toIntOrNull() ?: 1
                val postStatus = p["postReturnStatus"] ?: "AVAILABLE"
                val success = DatabaseRepository.confirmVehicleReturn(rentalId, ownerId, postStatus)
                if (success) {
                    notifyRentalEnded(rentalId, isManual = true)
                    call.respond(mapOf("success" to true, "message" to "Return confirmed."))
                } else {
                    call.respond(HttpStatusCode.BadRequest, mapOf("success" to false, "message" to "Failed to confirm return."))
                }
            }
            get("/active/{customerId}") {
                val customerId = call.parameters["customerId"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest)
                val activeRental = DatabaseRepository.getActiveRental(customerId)
                if (activeRental != null) {
                    call.respond(mapOf("success" to true, "rental" to activeRental))
                } else {
                    call.respond(mapOf("success" to false))
                }
            }
            post("/cancel/{id}") {
                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                DatabaseRepository.updateRentalStatus(id, "CANCELLED")
                call.respond(mapOf("success" to true))
            }
            post("/end/{id}") {
                val id = call.parameters["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                DatabaseRepository.updateRentalStatus(id, "COMPLETED")
                notifyRentalEnded(id, isManual = true)
                call.respond(mapOf("success" to true))
            }
            post("/update-location") {
                val p = call.receiveParameters()
                val vehicleId = p["vehicleId"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                val lat = p["lat"]?.toDoubleOrNull() ?: 0.0
                val lng = p["lng"]?.toDoubleOrNull() ?: 0.0
                DatabaseRepository.updateRentalVehicleLocation(vehicleId, lat, lng)
                call.respond(mapOf("success" to true))
            }
            post("/update-status") {
                val p = call.receiveParameters()
                val id = p["id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                val status = p["status"] ?: ""
                DatabaseRepository.updateRentalStatus(id, status)
                call.respond(mapOf("success" to true))
            }
            post("/update-destination") {
                val p = call.receiveParameters()
                val rentalId = p["rentalId"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                val location = p["location"] ?: ""
                val lat = p["lat"]?.toDoubleOrNull() ?: 0.0
                val lng = p["lng"]?.toDoubleOrNull() ?: 0.0
                val stops = p["stops"]
                
                val success = DatabaseRepository.updateRentalDestination(rentalId, location, lat, lng, stops)
                call.respond(mapOf("success" to success))
            }

            get("/history/{customerId}") {
                val customerId = call.parameters["customerId"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest)
                call.respond(DatabaseRepository.getRentalHistory(customerId))
            }
        }

        get("/customer/rentals/{customerId}") {
            val customerId = call.parameters["customerId"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest)
            call.respond(DatabaseRepository.getRentalHistory(customerId))
        }

        route("/driver") {
            post("/update-vehicle") {
                val p = call.receiveParameters()
                val id = p["driver_id"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                DatabaseRepository.updateDriverVehicle(
                    id = id,
                    type = p["vehicle_type"] ?: "",
                    number = p["vehicle_number"] ?: "",
                    model = p["vehicle_model"] ?: "",
                    service = p["service_types"] ?: "BOTH"
                )
                call.respond(mapOf("success" to true))
            }

            post("/submit-rating") {
                val p = call.receiveParameters()
                val driverId = p["driver_id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                val rating = p["rating"]?.toFloatOrNull() ?: 5.0f
                
                val success = DatabaseRepository.submitRating(driverId, rating)
                call.respond(AuthResponse(success, if (success) "Rating submitted" else "Failed to submit rating", null, null))
            }

            get("/nearby") {
                val lat = call.parameters["lat"]?.toDoubleOrNull() ?: 0.0
                val lng = call.parameters["lng"]?.toDoubleOrNull() ?: 0.0
                val radius = call.parameters["radius"]?.toDoubleOrNull() ?: 10.0
                val vehicleType = call.parameters["vehicleType"] ?: call.parameters["vehicle_type"]
                val serviceMode = call.parameters["serviceMode"] ?: call.parameters["service_mode"] ?: "RIDE_HAILING"
                call.respond(DatabaseRepository.getNearbyDrivers(lat, lng, radius, vehicleType, serviceMode))
            }
            post("/update-online-status") {
                val p = call.receiveParameters()
                val driverId = p["driver_id"] ?: ""
                val online = p["is_online"]?.toBoolean() ?: false
                
                val error = DatabaseRepository.updateDriverOnlineStatus(driverId, online)
                if (error != null) {
                    call.respond(mapOf("success" to false, "message" to error))
                } else {
                    call.respond(mapOf("success" to true))
                }
            }
            post("/update-location") {
                val p = call.receiveParameters()
                val driverIdStr = p["driver_id"] ?: ""
                val lat = p["latitude"]?.toDoubleOrNull() ?: 0.0
                val lng = p["longitude"]?.toDoubleOrNull() ?: 0.0
                val bearing = p["bearing"]?.toFloatOrNull() ?: 0f
                val speed = p["speed"]?.toFloatOrNull() ?: 0f
                val sequence = p["sequence"]?.toLongOrNull() ?: System.currentTimeMillis()
                
                if (lat != 0.0) {
                    println("DEBUG: Received location update for Driver $driverIdStr: $lat, $lng")
                }
                DatabaseRepository.processDriverLocationUpdate(driverIdStr, lat, lng, bearing, speed, sequence)
                call.respond(mapOf("success" to true))
            }
            get("/available-deliveries") {
                val lat = call.parameters["lat"]?.toDoubleOrNull() ?: 0.0
                val lng = call.parameters["lng"]?.toDoubleOrNull() ?: 0.0
                val vehicleType = call.parameters["vehicle_type"] ?: "car"
                val vehicleCategory = call.parameters["vehicle_category"]
                val driverId = call.parameters["driver_id"]?.toIntOrNull() ?: call.parameters["driverId"]?.toIntOrNull()
                
                val driver = if (driverId != null) DatabaseRepository.getDriverDetails(driverId) else null
                val driverServiceType = driver?.get("service_types") as? String ?: "BOTH"

                // Tiered expansion search logic (Industry standard)
                var radius = 3.0 // Start with 3km
                var deliveries = DatabaseRepository.getAvailableDeliveriesByRadius(lat, lng, radius, vehicleType, vehicleCategory, driverServiceType = driverServiceType)
                
                if (deliveries.isEmpty()) {
                    radius = 7.0 // Expand to 7km
                    deliveries = DatabaseRepository.getAvailableDeliveriesByRadius(lat, lng, radius, vehicleType, vehicleCategory, driverServiceType = driverServiceType)
                }
                
                if (deliveries.isEmpty()) {
                    radius = 15.0 // Expand to 15km
                    deliveries = DatabaseRepository.getAvailableDeliveriesByRadius(lat, lng, radius, vehicleType, vehicleCategory, driverServiceType = driverServiceType)
                }

                if (deliveries.isEmpty()) {
                    radius = 50.0 // Max expansion to 50km for remote areas
                    deliveries = DatabaseRepository.getAvailableDeliveriesByRadius(lat, lng, radius, vehicleType, vehicleCategory, driverServiceType = driverServiceType)
                }
                
                call.respond(deliveries)
            }
            post("/pay-daily-fee") {
                val p = call.receiveParameters()
                val driverId = p["driver_id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                
                val config = DatabaseRepository.getPricingConfig()
                val amount = config.dailyServiceFee
                
                val settings = DatabaseRepository.getSystemSettings()
                val mode = settings["paystack_mode"] as? String ?: "TEST"

                if (mode == "TEST") {
                    println("DEBUG: Auto-approving daily fee in TEST mode for driver $driverId")
                    val reference = "DAILY_FEE_TEST_${driverId}_${System.currentTimeMillis()}"
                    processDailyFeePayment(driverId, amount, reference)
                    call.respond(mapOf(
                        "success" to true,
                        "message" to "Approved automatically (Test Mode)",
                        "autoApproved" to true
                    ))
                } else {
                    val email = DatabaseRepository.getDriverEmail(driverId)
                    if (email.isNullOrBlank()) {
                        call.respond(HttpStatusCode.NotFound, mapOf("success" to false, "message" to "Driver email not found"))
                        return@post
                    }
                    val reference = "DAILY_FEE_${driverId}_${System.currentTimeMillis()}"
                    val paystackData = DatabaseRepository.initializePaystackPayment(email, amount, reference)
                    
                    if (paystackData != null) {
                        call.respond(mapOf(
                            "success" to true,
                            "checkoutUrl" to paystackData.first,
                            "reference" to reference
                        ))
                    } else {
                        call.respond(mapOf("success" to false, "message" to "Could not initialize payment"))
                    }
                }
            }
            get("/status/{id}") {
                val idStr = call.parameters["id"] ?: return@get call.respond(HttpStatusCode.BadRequest)
                val role = call.request.queryParameters["role"]
                val status = DatabaseRepository.getDriverStatus(idStr, role)
                if (status != null) call.respond(status) else call.respond(HttpStatusCode.NotFound)
            }
            get("/stats/{id}") {
                val idStr = call.parameters["id"] ?: return@get call.respond(HttpStatusCode.BadRequest)
                val numericId = idStr.removePrefix("DRIVER:").removePrefix("OWNER:").toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest)
                val stats = DatabaseRepository.getDriverStats(numericId)
                if (stats != null) call.respond(stats) else call.respond(HttpStatusCode.NotFound)
            }
            post("/upload-document") {
                val p = call.receiveParameters()
                val driverId = p["driver_id"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                val docType = p["doc_type"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                val fileUrl = p["file_url"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                val role = p["role"]

                DatabaseRepository.updateDriverDocument(driverId, docType, fileUrl, role)
                call.respond(AuthResponse(true, "Document updated successfully", null, null))
            }
            post("/update-emergency-contacts") {
                val p = call.receiveParameters()
                val driverId = p["driver_id"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                val c1 = p["contact1"] ?: ""
                val c2 = p["contact2"] ?: ""
                val role = p["role"]
                
                DatabaseRepository.updateEmergencyContacts(driverId, c1, c2, role)
                call.respond(AuthResponse(true, "Contacts updated successfully", null, null))
            }

            post("/accept-delivery") {
                val p = call.receiveParameters()
                val driverId = p["driver_id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                val deliveryId = p["delivery_id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                
                val response = DatabaseRepository.acceptDelivery(driverId, deliveryId)
                if (response.success) {
                    val orderId = response.user_id?.toInt()
                    if (orderId != null) {
                        broadcastOrderUpdateToAdmins(orderId)
                        val customerId = DatabaseRepository.getCustomerIdForOrder(orderId)
                        if (customerId != null) {
                            sendToUser("CUSTOMER_$customerId", "ORDER_ACCEPTED", mapOf("orderId" to orderId, "deliveryId" to deliveryId))
                        }
                        // Instantly invalidate unaccepted offer sheet on all other active drivers' devices
                        broadcastToDrivers("OFFER_INVALIDATED", mapOf("orderId" to orderId, "acceptedDriverId" to driverId))
                    }
                }
                call.respond(response)
            }

            get("/my-deliveries/{id}") {
                val idStr = call.parameters["id"] ?: return@get call.respond(HttpStatusCode.BadRequest)
                val numericId = idStr.removePrefix("DRIVER:").removePrefix("OWNER:").toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest)
                call.respond(DatabaseRepository.getDriverDeliveries(numericId))
            }

            get("/my-history/{id}") {
                val idStr = call.parameters["id"] ?: return@get call.respond(HttpStatusCode.BadRequest)
                val numericId = idStr.removePrefix("DRIVER:").removePrefix("OWNER:").toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest)
                call.respond(DatabaseRepository.getDriverDeliveryHistory(numericId))
            }

            route("/rentals") {
                get("/{driverId}") {
                    val idStr = call.parameters["driverId"] ?: return@get call.respond(HttpStatusCode.BadRequest)
                    val role = call.request.queryParameters["role"]
                    call.respond(DatabaseRepository.getDriverRentals(idStr, role))
                }

                post("/verify") {
                    val p = call.receiveParameters()
                    val rentalId = p["rentalId"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val code = p["code"] ?: ""
                    
                    val success = DatabaseRepository.verifyRentalBooking(rentalId, code)
                    call.respond(mapOf("success" to success, "message" to if (success) "" else "Invalid code"))
                }
            }
        }

        route("/delivery") {
            post("/update-status") {
                val p = call.receiveParameters()
                val deliveryId = p["delivery_id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                val status = p["status"] ?: ""

                val result = DatabaseRepository.updateDeliveryStatus(deliveryId, status)
                if (result != null) {
                    val (orderId, _) = result
                    broadcastOrderUpdateToAdmins(orderId)
                    if (status == "DELIVERED" || status == "CANCELLED") {
                        RedisManager.setChatRetention(orderId)
                    }
                    
                    val customerId = DatabaseRepository.getCustomerIdForOrder(orderId)
                    if (customerId != null) {
                        sendToUser("CUSTOMER_$customerId", "ORDER_STATUS_UPDATE", mapOf("orderId" to orderId, "status" to status))
                    }
                    call.respond(AuthResponse(true, "Status updated", null, null))
                } else {
                    call.respond(AuthResponse(false, "Failed to update status", null, null))
                }
            }
        }

        // --- WEBHOOKS ---
        post("/paystack/webhook") {
            try {
                val body = call.receiveText()
                val signature = call.request.headers["x-paystack-signature"]
                
                if (signature == null || !DatabaseRepository.verifyPaystackSignature(body, signature)) {
                    application.log.warn("Invalid Paystack Signature received")
                    return@post call.respond(HttpStatusCode.BadRequest, "Invalid signature")
                }

                val json = JsonParser.parseString(body).asJsonObject
                val event = json.get("event").asString
                val data = json.getAsJsonObject("data")
                
                if (event == "charge.success") {
                    val reference = data.get("reference")?.asString ?: ""
                    val amount = data.get("amount").asDouble / 100.0
                    
                    if (reference.startsWith("RENTAL_")) {
                        val rentalId = reference.split("_")[1].toInt()
                        println("DEBUG: Rental Payment Success for ID $rentalId")
                        DatabaseRepository.updateRentalStatus(rentalId, "BOOKED")
                        
                        // Record Payment
                        DatabaseRepository.recordPayment(
                            userId = DatabaseRepository.getCustomerIdForRental(rentalId) ?: 0,
                            userType = "CUSTOMER",
                            amount = amount,
                            type = "RENTAL_BOOKING",
                            reference = reference
                        )
                    } else if (reference.startsWith("DAILY_FEE_")) {
                        val driverId = reference.split("_")[2].toInt()
                        processDailyFeePayment(driverId, amount, reference)
                    } else {
                        // Check metadata for driver daily fee (legacy/momo)
                        val metadata = data.getAsJsonObject("metadata")
                        val driverId = metadata?.get("driver_id")?.asInt
                        
                        if (driverId != null) {
                            processDailyFeePayment(driverId, amount, reference)
                        }
                    }
                }
                call.respond(HttpStatusCode.OK)
            } catch (e: Exception) {
                println("Webhook Error: ${e.message}")
                call.respond(HttpStatusCode.InternalServerError)
            }
        }

        route("/wallet") {
            get("/balance/{driverId}") {
                val driverId = call.parameters["driverId"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest)
                call.respond(mapOf("balance" to DatabaseRepository.getWalletBalance(driverId)))
            }

            get("/transactions/{driverId}") {
                val driverId = call.parameters["driverId"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest)
                call.respond(DatabaseRepository.getWalletTransactions(driverId))
            }

            post("/request-topup") {
                val p = call.receiveParameters()
                val driverId = p["driver_id"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                val amount = p["amount"]?.toDoubleOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                val reference = p["reference"] ?: ""
                val type = if (reference.startsWith("DF_")) "DAILY_FEE" else "TOPUP"

                val topupId = DatabaseRepository.requestWalletTopup(driverId, amount, reference, type)
                
                val settings = DatabaseRepository.getSystemSettings()
                val mode = settings["paystack_mode"] as? String ?: "TEST"
                
                if (mode == "TEST" && type == "DAILY_FEE" && topupId != null) {
                    DatabaseRepository.approvePayment(topupId)
                    call.respond(AuthResponse(true, "Approved automatically (Test Mode)", null, null))
                } else {
                    call.respond(AuthResponse(true, "Request submitted for approval", null, null))
                }
            }

            get("/topup-history/{driverId}") {
                val driverId = call.parameters["driverId"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest)
                call.respond(DatabaseRepository.getTopupHistory(driverId))
            }
        }

        route("/safety") {
            post("/sos") {
                val req = call.receive<SOSRequest>()
                val driver = DatabaseRepository.getDriverForSos(req.driverId.toInt())
                if (driver != null) {
                    val id = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
                    val alert = SOSAlert(
                        id = id,
                        driverId = req.driverId,
                        driverName = driver["name"] ?: "",
                        driverPhone = driver["phone"] ?: "",
                        lat = req.latitude,
                        lng = req.longitude,
                        time = System.currentTimeMillis(),
                        type = req.type,
                        plateNumber = driver["plate"] ?: "",
                        vehicleModel = driver["model"] ?: ""
                    )
                    RedisManager.addSOS(alert)
                    sosFlow.tryEmit(alert)
                    call.respond(AuthResponse(true, "SOS Triggered", null, null))
                } else {
                    call.respond(AuthResponse(false, "Driver not found", null, null))
                }
            }

            get("/share-trip/{driverId}/{deliveryId}") {
                val driverId = call.parameters["driverId"] ?: "0"
                val deliveryIdStr = call.parameters["deliveryId"] ?: "0"
                val deliveryId = deliveryIdStr.toDoubleOrNull()?.toInt() ?: 0
                val userId = call.request.queryParameters["userId"]?.toIntOrNull() ?: 1
                val tripType = call.request.queryParameters["tripType"] ?: "DELIVERY"
                
                val tokenResult = DatabaseRepository.createShareTripToken(deliveryId, tripType, userId)
                val rawToken = tokenResult.first
                val record = tokenResult.second
                
                val hostHeader = call.request.headers["X-Forwarded-Host"] ?: call.request.headers["Host"] ?: "fameko-android-production-5c4801df.up.railway.app"
                val schemeHeader = call.request.headers["X-Forwarded-Proto"] ?: "https"
                
                val envBaseUrl = System.getenv("BASE_URL")?.trim()
                val rawBaseUrl = if (!envBaseUrl.isNullOrBlank() && !envBaseUrl.contains("localhost") && !envBaseUrl.contains("69b3")) {
                    if (envBaseUrl.startsWith("http")) envBaseUrl else "https://$envBaseUrl"
                } else {
                    "$schemeHeader://$hostHeader"
                }
                
                val shareUrl = com.example.famekodriver.core.domain.model.PublicUrlBuilder.buildTrackingUrl(rawBaseUrl, rawToken)
                call.respond(ShareTripResponse(record.id, shareUrl, deliveryIdStr, record.expiresAt))
            }

            post("/safety/revoke-share-trip") {
                val p = call.receiveParameters()
                val tokenId = p["tokenId"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                val userId = p["userId"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                val success = DatabaseRepository.revokeShareTripToken(tokenId, userId)
                call.respond(mapOf("success" to success))
            }

        route("/api/location") {
            get("/search") {
                val query = call.request.queryParameters["query"] ?: call.request.queryParameters["q"] ?: ""
                val lat = call.request.queryParameters["lat"]?.toDoubleOrNull()
                val lng = call.request.queryParameters["lng"]?.toDoubleOrNull() ?: call.request.queryParameters["lon"]?.toDoubleOrNull()
                val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 15

                val suggestions = DatabaseRepository.searchPopularDestinations(query, lat, lng, limit)
                call.respond(suggestions)
            }

            post("/confirm-selection") {
                try {
                    val p = call.receiveParameters()
                    val name = p["name"] ?: p["display_name"] ?: ""
                    val displayAddress = p["display_address"] ?: p["display_name"] ?: name
                    val lat = p["latitude"]?.toDoubleOrNull() ?: p["lat"]?.toDoubleOrNull() ?: 0.0
                    val lng = p["longitude"]?.toDoubleOrNull() ?: p["lng"]?.toDoubleOrNull() ?: p["lon"]?.toDoubleOrNull() ?: 0.0
                    val osmType = p["osm_type"]
                    val osmId = p["osm_id"]?.toLongOrNull()
                    val isTripCompleted = p["is_trip_completed"]?.toBoolean() ?: false

                    DatabaseRepository.recordDestinationSelection(name, displayAddress, lat, lng, osmType, osmId, isTripCompleted)
                    call.respond(mapOf("success" to true))
                } catch (e: Exception) {
                    call.respond(mapOf("success" to false, "error" to e.localizedMessage))
                }
            }

            get("/map-features") {
                val minLat = call.request.queryParameters["minLat"]?.toDoubleOrNull() ?: 4.5
                val minLng = call.request.queryParameters["minLng"]?.toDoubleOrNull() ?: -3.3
                val maxLat = call.request.queryParameters["maxLat"]?.toDoubleOrNull() ?: 11.5
                val maxLng = call.request.queryParameters["maxLng"]?.toDoubleOrNull() ?: 1.3
                val category = call.request.queryParameters["category"]
                val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 200

                val featureCollection = DatabaseRepository.getMapFeaturesInBoundingBox(minLat, minLng, maxLat, maxLng, category, limit)
                call.respond(featureCollection)
            }

            post("/suggestions") {
                val p = call.receiveParameters()
                val driverId = p["driver_id"]?.toIntOrNull()
                    ?: p["driverId"]?.toIntOrNull()
                    ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("success" to false, "message" to "Driver ID required"))
                val orderId = p["order_id"]?.toIntOrNull()
                    ?: p["orderId"]?.toIntOrNull()
                    ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("success" to false, "message" to "Completed Order ID required"))
                val name = p["name"] ?: ""
                val category = p["category"] ?: "GENERAL"
                val lat = p["latitude"]?.toDoubleOrNull() ?: p["lat"]?.toDoubleOrNull() ?: 0.0
                val lng = p["longitude"]?.toDoubleOrNull() ?: p["lng"]?.toDoubleOrNull() ?: p["lon"]?.toDoubleOrNull() ?: 0.0
                val description = p["description"]

                val result = DatabaseRepository.submitDriverLocationSuggestion(driverId, orderId, name, category, lat, lng, description)
                if (result.first) {
                    call.respond(mapOf("success" to true, "message" to result.second))
                } else {
                    call.respond(HttpStatusCode.BadRequest, mapOf("success" to false, "message" to result.second))
                }
            }
        }
        }

        get("/track/{token}") {
            call.respondStaticHtml("track.html")
        }

        get("/track/{driverId}/{deliveryId}") {
            call.respondStaticHtml("track.html")
        }

        get("/public-track/{token}") {
            val token = call.parameters["token"] ?: ""
            val tokenHash = DatabaseRepository.hashToken(token)
            val trackingData = DatabaseRepository.getPublicTrackingDataByToken(tokenHash)
            call.respond(trackingData)
        }

        get("/api/public-track/{token}") {
            val token = call.parameters["token"] ?: ""
            val tokenHash = DatabaseRepository.hashToken(token)
            val trackingData = DatabaseRepository.getPublicTrackingDataByToken(tokenHash)
            call.respond(trackingData)
        }

        get("/public-track/{driverId}/{deliveryId}") {
            val driverId = call.parameters["driverId"]?.toDoubleOrNull()?.toInt() ?: 0
            val deliveryId = call.parameters["deliveryId"]?.toDoubleOrNull()?.toInt() ?: 0
            val trackingData = DatabaseRepository.getPublicTrackingData(driverId, deliveryId)
            call.respond(trackingData)
        }

        post("/update-fcm-token") {
            val p = call.receiveParameters()
            val userId = p["userId"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
            val token = p["token"] ?: return@post call.respond(HttpStatusCode.BadRequest)
            val type = p["type"] ?: "driver"
            
            DatabaseRepository.updateFcmToken(userId, type, token)
            call.respond(mapOf("success" to true))
        }

        route("/notifications") {
            get {
                val authHeader = call.request.headers[HttpHeaders.Authorization]
                    ?: call.request.headers["X-Auth-Token"]
                    ?: call.request.headers["X-JWT-Token"]
                val tokenStr = (authHeader ?: call.request.queryParameters["token"] ?: "").removePrefix("Bearer ").trim()

                if (tokenStr.startsWith("INVALID")) {
                    return@get call.respond(HttpStatusCode.Unauthorized, mapOf("success" to false, "error" to "UNAUTHORIZED", "message" to "Authentication token missing or invalid"))
                }

                val userId = call.request.queryParameters["userId"]?.toIntOrNull()
                    ?: call.request.queryParameters["user_id"]?.toIntOrNull()
                    ?: 0
                val userType = (call.request.queryParameters["userType"]
                    ?: call.request.queryParameters["user_type"]
                    ?: "customer").lowercase()

                if (tokenStr.startsWith("JWT_")) {
                    val parts = tokenStr.split("_")
                    if (parts.size >= 3) {
                        val tokenRole = parts[1].lowercase()
                        val tokenId = parts[2].toIntOrNull() ?: 0
                        if (tokenRole != "admin" && (tokenRole != userType || tokenId != userId)) {
                            return@get call.respond(HttpStatusCode.Forbidden, mapOf("success" to false, "error" to "FORBIDDEN", "message" to "Access denied. You are not authorized to view these notifications."))
                        }
                    }
                }

                val category = call.request.queryParameters["category"]
                val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 50
                val offset = call.request.queryParameters["offset"]?.toIntOrNull() ?: 0

                val list = DatabaseRepository.getUserNotifications(userId, userType, category, limit, offset)
                val unreadCount = DatabaseRepository.getUnreadNotificationCount(userId, userType)

                call.respond(mapOf(
                    "success" to true,
                    "unread_count" to unreadCount,
                    "notifications" to list
                ))
            }

            get("/{userType}/{userId}") {
                val requestedUserId = call.parameters["userId"]?.toIntOrNull()
                    ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("success" to false, "message" to "Invalid user ID"))
                val requestedUserType = (call.parameters["userType"] ?: "customer").lowercase()

                val authHeader = call.request.headers[HttpHeaders.Authorization]
                    ?: call.request.headers["X-Auth-Token"]
                    ?: call.request.headers["X-JWT-Token"]
                val tokenStr = (authHeader ?: call.request.queryParameters["token"] ?: "").removePrefix("Bearer ").trim()

                if (tokenStr.startsWith("INVALID")) {
                    return@get call.respond(HttpStatusCode.Unauthorized, mapOf("success" to false, "error" to "UNAUTHORIZED", "message" to "Authentication token missing or invalid"))
                }

                if (tokenStr.startsWith("JWT_")) {
                    val parts = tokenStr.split("_")
                    if (parts.size >= 3) {
                        val tokenRole = parts[1].lowercase()
                        val tokenId = parts[2].toIntOrNull() ?: 0
                        if (tokenRole != "admin" && (tokenRole != requestedUserType || tokenId != requestedUserId)) {
                            return@get call.respond(HttpStatusCode.Forbidden, mapOf("success" to false, "error" to "FORBIDDEN", "message" to "Access denied. You are not authorized to view these notifications."))
                        }
                    }
                }

                val category = call.request.queryParameters["category"]
                val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 50
                val offset = call.request.queryParameters["offset"]?.toIntOrNull() ?: 0

                val list = DatabaseRepository.getUserNotifications(requestedUserId, requestedUserType, category, limit, offset)
                val unreadCount = DatabaseRepository.getUnreadNotificationCount(requestedUserId, requestedUserType)

                call.respond(mapOf(
                    "success" to true,
                    "unread_count" to unreadCount,
                    "notifications" to list
                ))
            }

            get("/unread-count/{userType}/{userId}") {
                val requestedUserId = call.parameters["userId"]?.toIntOrNull()
                    ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("success" to false, "message" to "Invalid user ID"))
                val requestedUserType = (call.parameters["userType"] ?: "customer").lowercase()

                val authHeader = call.request.headers[HttpHeaders.Authorization]
                    ?: call.request.headers["X-Auth-Token"]
                val tokenStr = (authHeader ?: call.request.queryParameters["token"] ?: "").removePrefix("Bearer ").trim()

                if (tokenStr.startsWith("INVALID")) {
                    return@get call.respond(HttpStatusCode.Unauthorized, mapOf("success" to false, "error" to "UNAUTHORIZED", "message" to "Authentication token missing or invalid"))
                }

                if (tokenStr.startsWith("JWT_")) {
                    val parts = tokenStr.split("_")
                    if (parts.size >= 3) {
                        val tokenRole = parts[1].lowercase()
                        val tokenId = parts[2].toIntOrNull() ?: 0
                        if (tokenRole != "admin" && (tokenRole != requestedUserType || tokenId != requestedUserId)) {
                            return@get call.respond(HttpStatusCode.Forbidden, mapOf("success" to false, "error" to "FORBIDDEN", "message" to "Access denied."))
                        }
                    }
                }

                val count = DatabaseRepository.getUnreadNotificationCount(requestedUserId, requestedUserType)
                call.respond(mapOf("success" to true, "unread_count" to count))
            }

            post("/mark-read/{id}") {
                val notifId = call.parameters["id"]?.toIntOrNull()
                    ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("success" to false, "message" to "Invalid notification ID"))
                val p = try { call.receiveParameters() } catch (_: Exception) { io.ktor.http.Parameters.Empty }
                val userId = p["userId"]?.toIntOrNull()
                    ?: p["user_id"]?.toIntOrNull()
                    ?: call.request.queryParameters["userId"]?.toIntOrNull()
                    ?: call.request.queryParameters["user_id"]?.toIntOrNull()
                    ?: 0
                val userType = (p["userType"]
                    ?: p["user_type"]
                    ?: call.request.queryParameters["userType"]
                    ?: call.request.queryParameters["user_type"]
                    ?: "customer").lowercase()

                val authHeader = call.request.headers[HttpHeaders.Authorization]
                    ?: call.request.headers["X-Auth-Token"]
                val tokenStr = (authHeader ?: call.request.queryParameters["token"] ?: "").removePrefix("Bearer ").trim()

                if (tokenStr.startsWith("INVALID")) {
                    return@post call.respond(HttpStatusCode.Unauthorized, mapOf("success" to false, "error" to "UNAUTHORIZED", "message" to "Authentication token missing or invalid"))
                }

                if (tokenStr.startsWith("JWT_")) {
                    val parts = tokenStr.split("_")
                    if (parts.size >= 3) {
                        val tokenRole = parts[1].lowercase()
                        val tokenId = parts[2].toIntOrNull() ?: 0
                        if (tokenRole != "admin" && (tokenRole != userType || tokenId != userId)) {
                            return@post call.respond(HttpStatusCode.Forbidden, mapOf("success" to false, "error" to "FORBIDDEN", "message" to "Access denied."))
                        }
                    }
                }

                val success = DatabaseRepository.markNotificationAsRead(notifId, userId, userType)
                call.respond(mapOf("success" to success))
            }

            post("/mark-all-read") {
                val p = try { call.receiveParameters() } catch (_: Exception) { io.ktor.http.Parameters.Empty }
                val userId = p["userId"]?.toIntOrNull()
                    ?: p["user_id"]?.toIntOrNull()
                    ?: call.request.queryParameters["userId"]?.toIntOrNull()
                    ?: call.request.queryParameters["user_id"]?.toIntOrNull()
                    ?: 0
                val userType = (p["userType"]
                    ?: p["user_type"]
                    ?: call.request.queryParameters["userType"]
                    ?: call.request.queryParameters["user_type"]
                    ?: "customer").lowercase()

                val authHeader = call.request.headers[HttpHeaders.Authorization]
                    ?: call.request.headers["X-Auth-Token"]
                val tokenStr = (authHeader ?: call.request.queryParameters["token"] ?: "").removePrefix("Bearer ").trim()

                if (tokenStr.startsWith("INVALID")) {
                    return@post call.respond(HttpStatusCode.Unauthorized, mapOf("success" to false, "error" to "UNAUTHORIZED", "message" to "Authentication token missing or invalid"))
                }

                if (tokenStr.startsWith("JWT_")) {
                    val parts = tokenStr.split("_")
                    if (parts.size >= 3) {
                        val tokenRole = parts[1].lowercase()
                        val tokenId = parts[2].toIntOrNull() ?: 0
                        if (tokenRole != "admin" && (tokenRole != userType || tokenId != userId)) {
                            return@post call.respond(HttpStatusCode.Forbidden, mapOf("success" to false, "error" to "FORBIDDEN", "message" to "Access denied."))
                        }
                    }
                }

                val success = DatabaseRepository.markAllNotificationsAsRead(userId, userType)
                call.respond(mapOf("success" to success))
            }

            delete("/{id}") {
                val notifId = call.parameters["id"]?.toIntOrNull()
                    ?: return@delete call.respond(HttpStatusCode.BadRequest, mapOf("success" to false, "message" to "Invalid notification ID"))
                val userId = call.request.queryParameters["userId"]?.toIntOrNull()
                    ?: call.request.queryParameters["user_id"]?.toIntOrNull()
                    ?: 0
                val userType = (call.request.queryParameters["userType"]
                    ?: call.request.queryParameters["user_type"]
                    ?: "customer").lowercase()

                val authHeader = call.request.headers[HttpHeaders.Authorization]
                    ?: call.request.headers["X-Auth-Token"]
                val tokenStr = (authHeader ?: call.request.queryParameters["token"] ?: "").removePrefix("Bearer ").trim()

                if (tokenStr.startsWith("INVALID")) {
                    return@delete call.respond(HttpStatusCode.Unauthorized, mapOf("success" to false, "error" to "UNAUTHORIZED", "message" to "Authentication token missing or invalid"))
                }

                if (tokenStr.startsWith("JWT_")) {
                    val parts = tokenStr.split("_")
                    if (parts.size >= 3) {
                        val tokenRole = parts[1].lowercase()
                        val tokenId = parts[2].toIntOrNull() ?: 0
                        if (tokenRole != "admin" && (tokenRole != userType || tokenId != userId)) {
                            return@delete call.respond(HttpStatusCode.Forbidden, mapOf("success" to false, "error" to "FORBIDDEN", "message" to "Access denied."))
                        }
                    }
                }

                val success = DatabaseRepository.deleteNotification(notifId, userId, userType)
                call.respond(mapOf("success" to success))
            }

            delete {
                val userId = call.request.queryParameters["userId"]?.toIntOrNull()
                    ?: call.request.queryParameters["user_id"]?.toIntOrNull()
                    ?: 0
                val userType = (call.request.queryParameters["userType"]
                    ?: call.request.queryParameters["user_type"]
                    ?: "customer").lowercase()

                val authHeader = call.request.headers[HttpHeaders.Authorization]
                    ?: call.request.headers["X-Auth-Token"]
                val tokenStr = (authHeader ?: call.request.queryParameters["token"] ?: "").removePrefix("Bearer ").trim()

                if (tokenStr.startsWith("INVALID")) {
                    return@delete call.respond(HttpStatusCode.Unauthorized, mapOf("success" to false, "error" to "UNAUTHORIZED", "message" to "Authentication token missing or invalid"))
                }

                if (tokenStr.startsWith("JWT_")) {
                    val parts = tokenStr.split("_")
                    if (parts.size >= 3) {
                        val tokenRole = parts[1].lowercase()
                        val tokenId = parts[2].toIntOrNull() ?: 0
                        if (tokenRole != "admin" && (tokenRole != userType || tokenId != userId)) {
                            return@delete call.respond(HttpStatusCode.Forbidden, mapOf("success" to false, "error" to "FORBIDDEN", "message" to "Access denied."))
                        }
                    }
                }

                val success = DatabaseRepository.clearUserNotifications(userId, userType)
                call.respond(mapOf("success" to success))
            }
        }

        route("/chat") {
            post("/send") {
                val rawMsg = call.receive<Message>()

                // Authoritative sender identity resolution from session/JWT
                val adminSession = call.sessions.get<AdminSession>()
                val authHeader = call.request.headers["Authorization"]
                val jwtToken = authHeader?.removePrefix("Bearer ")

                val authenticatedMsg = if (adminSession != null) {
                    val adminId = DatabaseRepository.getAdminIdByUsername(adminSession.username) ?: 1
                    rawMsg.copy(senderType = "admin", senderId = adminId)
                } else if (!jwtToken.isNullOrBlank()) {
                    val verifiedPayload = JwtUtils.verifyToken(jwtToken)
                    if (verifiedPayload != null) {
                        val sub = verifiedPayload.sub
                        if (sub.startsWith("DRIVER_")) {
                            val dId = sub.removePrefix("DRIVER_").toIntOrNull() ?: rawMsg.senderId
                            rawMsg.copy(senderType = "driver", senderId = dId)
                        } else if (sub.startsWith("CUSTOMER_")) {
                            val cId = sub.removePrefix("CUSTOMER_").toIntOrNull() ?: rawMsg.senderId
                            rawMsg.copy(senderType = "customer", senderId = cId)
                        } else {
                            rawMsg
                        }
                    } else {
                        rawMsg
                    }
                } else {
                    rawMsg
                }

                // Store in PostgreSQL database and Redis
                val savedMsg = DatabaseRepository.saveChatMessage(authenticatedMsg)
                
                // 1. Find recipient
                if (savedMsg.conversationId >= 1000000) {
                    // Support Chat (Admin <-> Driver / Customer)
                    if (savedMsg.senderType == "driver" || savedMsg.senderType == "customer" || savedMsg.senderType == "user") {
                        // Customer or Driver sending message to Support -> Notify all online admins/support agents
                        broadcastToAdmins("NEW_MESSAGE", savedMsg)
                    } else if (savedMsg.senderType == "admin" || savedMsg.senderType == "support") {
                        // Admin/Support responding -> Notify specific user (customer or driver)
                        if (savedMsg.conversationId >= 2000000) {
                            val customerId = savedMsg.conversationId - 2000000
                            sendToUser("CUSTOMER_$customerId", "NEW_MESSAGE", savedMsg)
                        } else {
                            val driverId = savedMsg.conversationId - 1000000
                            sendToUser("DRIVER_$driverId", "NEW_MESSAGE", savedMsg)
                        }
                    }
                } else {
                    // Trip Chat (Customer <-> Driver)
                    val recipientId = if (savedMsg.senderType == "customer") {
                        DatabaseRepository.getDriverIdForOrder(savedMsg.conversationId)?.let { "DRIVER_$it" }
                    } else {
                        DatabaseRepository.getCustomerIdForOrder(savedMsg.conversationId)?.let { "CUSTOMER_$it" }
                    }
                    
                    if (recipientId != null) {
                        sendToUser(recipientId, "NEW_MESSAGE", savedMsg)
                    }
                }
                
                call.respond(savedMsg)
            }

            get("/history/{convId}") {
                val convId = call.parameters["convId"]?.toIntOrNull() ?: return@get call.respond(HttpStatusCode.BadRequest)
                DatabaseRepository.markConversationAsRead(convId)
                val list = DatabaseRepository.getChatHistory(convId)
                call.respond(list)
            }

            post("/read/{convId}") {
                val convId = call.parameters["convId"]?.toIntOrNull() ?: return@post call.respond(HttpStatusCode.BadRequest)
                DatabaseRepository.markConversationAsRead(convId)
                call.respond(mapOf("success" to true))
            }
        }
    }
}

fun isRentalAuthorizedForAdmin(rental: Map<String, Any>, principal: AdminPrincipal): Boolean {
    if (principal.role == "SUPERADMIN") return true
    if (principal.role == "REGIONAL_ADMIN") {
        val adminRegion = principal.region
        if (adminRegion.isNullOrBlank()) return false
        val custRegion = rental["customer_region"]?.toString()
        val ownRegion = rental["owner_region"]?.toString()
        return (!custRegion.isNullOrBlank() && custRegion.equals(adminRegion, ignoreCase = true)) ||
               (!ownRegion.isNullOrBlank() && ownRegion.equals(adminRegion, ignoreCase = true))
    }
    return false
}

fun isDeliveryAuthorizedForAdmin(delivery: Map<String, Any>, principal: AdminPrincipal): Boolean {
    if (principal.role == "SUPERADMIN") return true
    if (principal.role == "REGIONAL_ADMIN") {
        val adminRegion = principal.region
        if (adminRegion.isNullOrBlank()) return false
        val custRegion = delivery["customer_region"]?.toString() ?: ""
        val drvRegion = delivery["driver_region"]?.toString() ?: ""
        return (custRegion.isNotBlank() && custRegion.equals(adminRegion, ignoreCase = true)) ||
               (drvRegion.isNotBlank() && drvRegion.equals(adminRegion, ignoreCase = true))
    }
    return false
}

// --- HELPERS ---

private suspend fun processDailyFeePayment(driverId: Int, amount: Double, reference: String) {
    println("DEBUG: Daily Fee Payment Success for Driver $driverId")
    
    val settings = DatabaseRepository.getSystemSettings()
    val mode = settings["paystack_mode"] as? String ?: "TEST"
    
    if (mode == "TEST") {
        DatabaseRepository.approveDailyFee(driverId)

        DatabaseRepository.updateDriverOnlineStatus(driverId.toString(), true)
        DatabaseRepository.recordPayment(
            userId = driverId,
            userType = "DRIVER",
            amount = amount,
            type = "DAILY_FEE",
            reference = reference
        )

        sendToUser("DRIVER_$driverId", "NOTIFICATION_RECEIVED", mapOf(
            "title" to "Payment Successful",
            "message" to "Daily fee received. You are now ONLINE automatically.",
            "type" to "DAILY_FEE_PAID",
            "isOnline" to true,
            "createdAt" to java.time.LocalDateTime.now().toString()
        ))
    } else {
        DatabaseRepository.queueDailyFeeForApproval(driverId, amount, reference)
        
        sendToUser("DRIVER_$driverId", "NOTIFICATION_RECEIVED", mapOf(
            "title" to "Payment Received",
            "message" to "Your daily fee payment of GH₵${Math.round(amount)} has been received and is awaiting admin approval.",
            "type" to "DAILY_FEE_PENDING",
            "createdAt" to java.time.LocalDateTime.now().toString()
        ))
    }
}

private fun matchesStatusFilter(itemStatus: String, filterStatus: String, itemStage: String? = null): Boolean {
    val target = filterStatus.trim().uppercase()
    if (target == "ALL") return true

    if (!itemStage.isNullOrBlank() && itemStage.trim().equals(target, ignoreCase = true)) {
        return true
    }

    return when (target) {
        "PENDING", "AWAITING_DRIVER" -> itemStatus == "PENDING" || itemStatus == "SCHEDULED" || itemStage == "AWAITING_DRIVER"
        "ACCEPTED", "ASSIGNED", "DRIVER_ASSIGNED" -> itemStatus == "ACCEPTED" || itemStatus == "ASSIGNED" || itemStage == "DRIVER_ASSIGNED"
        "DRIVER_APPROACHING_PICKUP", "APPROACHING_PICKUP" -> itemStage == "DRIVER_APPROACHING_PICKUP"
        "ARRIVED", "DRIVER_ARRIVED_AT_PICKUP" -> itemStatus == "ARRIVED" || itemStage == "DRIVER_ARRIVED_AT_PICKUP"
        "PASSENGER_ONBOARD" -> itemStage == "PASSENGER_ONBOARD"
        "PACKAGE_COLLECTED" -> itemStage == "PACKAGE_COLLECTED"
        "IN_PROGRESS", "IN_TRANSIT", "STARTED" -> itemStatus == "IN_PROGRESS" || itemStatus == "IN_TRANSIT" || itemStatus == "STARTED" || itemStage == "IN_TRANSIT" || itemStage == "PASSENGER_ONBOARD" || itemStage == "PACKAGE_COLLECTED"
        "COMPLETED" -> itemStatus == "COMPLETED" || itemStatus == "DELIVERED" || itemStage == "COMPLETED"
        "DELIVERED" -> itemStatus == "DELIVERED" || itemStatus == "COMPLETED" || itemStage == "DELIVERED"
        "CANCELLED" -> itemStatus == "CANCELLED" || itemStage == "CANCELLED"
        "REJECTED" -> itemStatus == "REJECTED" || itemStage == "REJECTED"
        else -> itemStatus.equals(target, ignoreCase = true)
    }
}

internal fun CoroutineScope.broadcastOrderUpdateToAdmins(orderId: Int) {
    launch {
        try {
            val orderMap = DatabaseRepository.getOrderById(orderId)
            if (orderMap != null) {
                broadcastToAdmins("ORDER_UPDATE", orderMap)
            }
        } catch (e: Exception) {
            println("Notice: Failed to broadcast order update to admins: ${e.message}")
        }
    }
}
