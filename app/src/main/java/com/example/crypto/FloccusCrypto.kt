package com.example.crypto

import android.util.Base64
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object FloccusCrypto {
    private const val ITERATIONS = 250000
    private const val KEY_LENGTH_BITS = 256
    private const val IV_LENGTH_BYTES = 16
    private const val TAG_LENGTH_BITS = 128

    fun isContentEncrypted(rawText: String?): Boolean {
        if (rawText.isNullOrBlank()) return false
        val trimmed = rawText.trim()
        if (trimmed.startsWith("<") || trimmed.startsWith("<!DOCTYPE", ignoreCase = true) ||
            trimmed.startsWith("<!--") || trimmed.startsWith("<?xml", ignoreCase = true)
        ) {
            return false
        }
        val clean = trimmed.replace("\\s+".toRegex(), "")
        return clean.matches("^[A-Za-z0-9+/=]+$".toRegex()) && clean.length >= 24
    }

    private fun deriveKey(passphrase: String, salt: String): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(
            passphrase.toCharArray(),
            salt.toByteArray(Charsets.UTF_8),
            ITERATIONS,
            KEY_LENGTH_BITS
        )
        val tmp = factory.generateSecret(spec)
        return SecretKeySpec(tmp.encoded, "AES")
    }


    private fun base64Encode(bytes: ByteArray): String {
        return try {
            java.util.Base64.getEncoder().encodeToString(bytes)
        } catch (t: Throwable) {
            android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        }
    }

    private fun base64Decode(str: String): ByteArray {
        return try {
            java.util.Base64.getDecoder().decode(str.trim())
        } catch (t: Throwable) {
            android.util.Base64.decode(str.trim(), android.util.Base64.DEFAULT)
        }
    }

    fun encryptAES(passphrase: String, plaintext: String, salt: String): String {
        val key = deriveKey(passphrase, salt)
        val iv = ByteArray(IV_LENGTH_BYTES)
        SecureRandom().nextBytes(iv)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val gcmSpec = GCMParameterSpec(TAG_LENGTH_BITS, iv)
        cipher.init(Cipher.ENCRYPT_MODE, key, gcmSpec)

        val cipherOutput = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + cipherOutput.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherOutput, 0, combined, iv.size, cipherOutput.size)

        return base64Encode(combined)
    }

    fun decryptAES(passphrase: String, base64Payload: String, salt: String): String {
        val key = deriveKey(passphrase, salt)
        val combined = base64Decode(base64Payload)
        if (combined.size < IV_LENGTH_BYTES + (TAG_LENGTH_BITS / 8)) {
            throw IllegalArgumentException("Carga útil inválida")
        }

        val iv = ByteArray(IV_LENGTH_BYTES)
        System.arraycopy(combined, 0, iv, 0, IV_LENGTH_BYTES)

        val cipherBytes = ByteArray(combined.size - IV_LENGTH_BYTES)
        System.arraycopy(combined, IV_LENGTH_BYTES, cipherBytes, 0, cipherBytes.size)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val gcmSpec = GCMParameterSpec(TAG_LENGTH_BITS, iv)
        cipher.init(Cipher.DECRYPT_MODE, key, gcmSpec)

        val decryptedBytes = cipher.doFinal(cipherBytes)
        return String(decryptedBytes, Charsets.UTF_8)
    }
}
