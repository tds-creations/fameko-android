package com.example.famekodriver.core.domain.model

import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object JwtUtils {
    private val SECRET_KEY = System.getenv("JWT_SECRET") ?: System.getenv("SESSION_SECRET") ?: "Fameko_Production_HMAC256_Secret_Key_2026_Secure"
    private const val ISSUER = "FamekoBackend"
    private const val AUDIENCE = "FamekoClients"
    
    // Token Lifetime: 30 Days in seconds
    private const val EXPIRATION_SECONDS = 2592000L

    data class JwtPayload(
        val sub: String,   // User Identity e.g. "CUSTOMER_1", "DRIVER_2", "ADMIN_superadmin"
        val role: String,  // "CUSTOMER", "DRIVER", "FLEET_OWNER", "ADMIN"
        val exp: Long,     // Expiration timestamp in seconds
        val iss: String,
        val aud: String
    )

    fun generateToken(userId: String, role: String): String {
        val exp = System.currentTimeMillis() / 1000 + EXPIRATION_SECONDS
        val headerJson = """{"alg":"HS256","typ":"JWT"}"""
        val payloadJson = """{"sub":"$userId","role":"$role","exp":$exp,"iss":"$ISSUER","aud":"$AUDIENCE"}"""

        val base64Header = base64UrlEncode(headerJson.toByteArray(Charsets.UTF_8))
        val base64Payload = base64UrlEncode(payloadJson.toByteArray(Charsets.UTF_8))
        val signingInput = "$base64Header.$base64Payload"

        val signature = hmacSha256(signingInput, SECRET_KEY)
        val base64Signature = base64UrlEncode(signature)

        return "$signingInput.$base64Signature"
    }

    fun verifyToken(token: String?): JwtPayload? {
        if (token.isNullOrBlank()) return null
        val parts = token.trim().split(".")
        if (parts.size != 3) return null

        val base64Header = parts[0]
        val base64Payload = parts[1]
        val signatureProvided = parts[2]

        // 1. Validate Header Algorithm (Must be HS256)
        try {
            val headerJson = String(base64UrlDecode(base64Header), Charsets.UTF_8)
            val alg = extractJsonString(headerJson, "alg")
            if (!alg.equals("HS256", ignoreCase = false)) {
                // Reject "none" or unsupported algorithms
                return null
            }
        } catch (_: Exception) {
            return null
        }

        // 2. Cryptographic Signature Verification using Constant-Time Comparison
        val signingInput = "$base64Header.$base64Payload"
        val expectedSignature = base64UrlEncode(hmacSha256(signingInput, SECRET_KEY))

        if (!MessageDigest.isEqual(signatureProvided.toByteArray(Charsets.UTF_8), expectedSignature.toByteArray(Charsets.UTF_8))) {
            return null
        }

        // 3. Payload Parsing & Claim Validation
        return try {
            val payloadJson = String(base64UrlDecode(base64Payload), Charsets.UTF_8)
            val sub = extractJsonString(payloadJson, "sub") ?: return null
            val role = extractJsonString(payloadJson, "role") ?: "CUSTOMER"
            val exp = extractJsonLong(payloadJson, "exp") ?: 0L
            val iss = extractJsonString(payloadJson, "iss") ?: ""
            val aud = extractJsonString(payloadJson, "aud") ?: ""

            val now = System.currentTimeMillis() / 1000
            if (now > exp) {
                return null
            }

            if (iss != ISSUER || aud != AUDIENCE) {
                return null
            }

            JwtPayload(sub, role, exp, iss, aud)
        } catch (_: Exception) {
            null
        }
    }

    private fun extractJsonString(json: String, key: String): String? {
        val pattern = "\"$key\"\\s*:\\s*\"([^\"]+)\"".toRegex()
        val match = pattern.find(json)
        return match?.groupValues?.get(1)
    }

    private fun extractJsonLong(json: String, key: String): Long? {
        val pattern = "\"$key\"\\s*:\\s*(\\d+)".toRegex()
        val match = pattern.find(json)
        return match?.groupValues?.get(1)?.toLongOrNull()
    }

    private fun hmacSha256(data: String, key: String): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        val secretKey = SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256")
        mac.init(secretKey)
        return mac.doFinal(data.toByteArray(Charsets.UTF_8))
    }

    private const val BASE64_URL_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    private fun base64UrlEncode(bytes: ByteArray): String {
        val sb = StringBuilder()
        var i = 0
        while (i < bytes.size) {
            val b1 = bytes[i++].toInt() and 0xFF
            val b2 = if (i < bytes.size) bytes[i++].toInt() and 0xFF else -1
            val b3 = if (i < bytes.size) bytes[i++].toInt() and 0xFF else -1

            val c1 = b1 shr 2
            val c2 = ((b1 and 0x03) shl 4) or (if (b2 != -1) b2 shr 4 else 0)
            val c3 = if (b2 != -1) ((b2 and 0x0F) shl 2) or (if (b3 != -1) b3 shr 6 else 0) else -1
            val c4 = if (b3 != -1) b3 and 0x3F else -1

            sb.append(BASE64_URL_ALPHABET[c1])
            sb.append(BASE64_URL_ALPHABET[c2])
            if (c3 != -1) sb.append(BASE64_URL_ALPHABET[c3])
            if (c4 != -1) sb.append(BASE64_URL_ALPHABET[c4])
        }
        return sb.toString()
    }

    private fun base64UrlDecode(str: String): ByteArray {
        val clean = str.replace("=", "").replace("\n", "").replace("\r", "")
        val out = mutableListOf<Byte>()
        var i = 0
        while (i < clean.length) {
            val c1 = BASE64_URL_ALPHABET.indexOf(clean[i++])
            val c2 = if (i < clean.length) BASE64_URL_ALPHABET.indexOf(clean[i++]) else 0
            val c3 = if (i < clean.length) BASE64_URL_ALPHABET.indexOf(clean[i++]) else -1
            val c4 = if (i < clean.length) BASE64_URL_ALPHABET.indexOf(clean[i++]) else -1

            val b1 = (c1 shl 2) or (c2 shr 4)
            out.add(b1.toByte())

            if (c3 != -1) {
                val b2 = ((c2 and 0x0F) shl 4) or (c3 shr 2)
                out.add(b2.toByte())
            }
            if (c4 != -1) {
                val b3 = ((c3 and 0x03) shl 6) or c4
                out.add(b3.toByte())
            }
        }
        return out.toByteArray()
    }
}
