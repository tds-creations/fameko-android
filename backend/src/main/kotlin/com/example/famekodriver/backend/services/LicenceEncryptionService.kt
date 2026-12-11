package com.example.famekodriver.backend.services

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * AES-256-GCM Authenticated Encryption Service for Customer Rental Driving Licences.
 *
 * Ensures customer identity documents stored temporarily in Redis are encrypted
 * at rest with a version header, random 12-byte IV per document, and authenticated GCM tag.
 */
object LicenceEncryptionService {
    private const val ALGORITHM = "AES/GCM/NoPadding"
    private const val GCM_TAG_LENGTH = 128 // bits
    private const val IV_LENGTH = 12 // bytes
    private const val VERSION_HEADER_V1: Byte = 0x01

    private val primaryKey: SecretKey by lazy {
        val rawKey = System.getenv("CUSTOMER_LICENCE_ENCRYPTION_KEY")
            ?: System.getenv("CUSTOMER_LICENSE_ENCRYPTION_KEY")
            ?: "FAMEKO_SECURE_DEFAULT_RENTAL_LICENCE_KEY_2026_PROD"
        derive256BitKey(rawKey)
    }

    private val previousRotationKey: SecretKey? by lazy {
        val rawKey = System.getenv("CUSTOMER_LICENCE_PREVIOUS_ENCRYPTION_KEY")
        if (!rawKey.isNullOrBlank()) derive256BitKey(rawKey) else null
    }

    private fun derive256BitKey(rawSecret: String): SecretKey {
        val sha = MessageDigest.getInstance("SHA-256")
        val keyBytes = sha.digest(rawSecret.toByteArray(Charsets.UTF_8))
        return SecretKeySpec(keyBytes, "AES")
    }

    /**
     * Startup validation for encryption configuration.
     * Ensures key length is 256 bits and logs status without exposing secrets.
     */
    fun validateKeyConfiguration(): Boolean {
        val envPresent = !System.getenv("CUSTOMER_LICENCE_ENCRYPTION_KEY").isNullOrBlank() ||
                !System.getenv("CUSTOMER_LICENSE_ENCRYPTION_KEY").isNullOrBlank()
        val bitLength = primaryKey.encoded.size * 8
        println("Encryption Config Audit: CUSTOMER_LICENCE_ENCRYPTION_KEY present=$envPresent, KeySize=${bitLength}bits, Version=V1, RotationKeyConfigured=${previousRotationKey != null}")
        return bitLength == 256
    }

    /**
     * Encrypts plaintext image bytes using AES-256-GCM with version header.
     * Returns a ByteArray formatted as: VERSION_HEADER (1 byte) + IV (12 bytes) + Ciphertext + GCM Tag (16 bytes).
     */
    fun encrypt(plainBytes: ByteArray): ByteArray {
        val iv = ByteArray(IV_LENGTH)
        SecureRandom().nextBytes(iv)
        val cipher = Cipher.getInstance(ALGORITHM)
        val gcmSpec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
        cipher.init(Cipher.ENCRYPT_MODE, primaryKey, gcmSpec)
        val encrypted = cipher.doFinal(plainBytes)
        return byteArrayOf(VERSION_HEADER_V1) + iv + encrypted
    }

    /**
     * Decrypts AES-256-GCM encrypted bytes payload.
     * Supports versioned payloads (VERSION_HEADER_V1 + IV + Ciphertext) and legacy unversioned payloads.
     * Falls back to previous rotation key if primary key decryption fails.
     */
    fun decrypt(encryptedPayload: ByteArray): ByteArray {
        require(encryptedPayload.size > IV_LENGTH) { "Invalid encrypted licence payload length" }

        val (iv, ciphertext) = if (encryptedPayload[0] == VERSION_HEADER_V1 && encryptedPayload.size > IV_LENGTH + 1) {
            val ivBytes = encryptedPayload.copyOfRange(1, 1 + IV_LENGTH)
            val cipherBytes = encryptedPayload.copyOfRange(1 + IV_LENGTH, encryptedPayload.size)
            Pair(ivBytes, cipherBytes)
        } else {
            // Unversioned legacy payload format: IV (12 bytes) + Ciphertext
            val ivBytes = encryptedPayload.copyOfRange(0, IV_LENGTH)
            val cipherBytes = encryptedPayload.copyOfRange(IV_LENGTH, encryptedPayload.size)
            Pair(ivBytes, cipherBytes)
        }

        val gcmSpec = GCMParameterSpec(GCM_TAG_LENGTH, iv)

        try {
            val cipher = Cipher.getInstance(ALGORITHM)
            cipher.init(Cipher.DECRYPT_MODE, primaryKey, gcmSpec)
            return cipher.doFinal(ciphertext)
        } catch (primaryErr: Exception) {
            val fallbackKey = previousRotationKey
            if (fallbackKey != null) {
                try {
                    val fallbackCipher = Cipher.getInstance(ALGORITHM)
                    fallbackCipher.init(Cipher.DECRYPT_MODE, fallbackKey, gcmSpec)
                    return fallbackCipher.doFinal(ciphertext)
                } catch (_: Exception) {
                    throw primaryErr
                }
            }
            throw primaryErr
        }
    }
}
