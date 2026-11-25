package com.konstantin.clientvault.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import java.security.SecureRandom
import java.time.Instant
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object CryptoManager {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "ClientVaultHardwareKey_v1"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val KDF_ITERATIONS = 210_000
    private const val SALT_BYTES = 16
    private const val KEY_BITS = 256

    private fun getOrCreateHardwareKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) {
            return existing.secretKey
        }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_BITS)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    /**
     * Шифрует локальные данные аппаратным ключом Android Keystore (Knox / TEE).
     * Формат пакета: [1 байт длина IV][IV][Ciphertext + GCM Tag]
     */
    fun encryptLocal(plainBytes: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateHardwareKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainBytes)

        val output = ByteArray(1 + iv.size + cipherBytes.size)
        output[0] = iv.size.toByte()
        System.arraycopy(iv, 0, output, 1, iv.size)
        System.arraycopy(cipherBytes, 0, output, 1 + iv.size, cipherBytes.size)
        return output
    }

    fun decryptLocal(encryptedPayload: ByteArray): ByteArray {
        require(encryptedPayload.size > 13) { "Corrupted local vault file" }
        val ivLength = encryptedPayload[0].toInt() and 0xFF
        require(ivLength in 12..16 && encryptedPayload.size > 1 + ivLength) { "Invalid IV length" }

        val iv = encryptedPayload.copyOfRange(1, 1 + ivLength)
        val cipherBytes = encryptedPayload.copyOfRange(1 + ivLength, encryptedPayload.size)

        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateHardwareKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(cipherBytes)
    }

    /**
     * Шифрует переносимый файл бэкапа мастер-паролем (AES-256-GCM + PBKDF2-HMAC-SHA256).
     * Можно безопасно хранить в Google Drive / OneDrive / Telegram и восстанавливать на новом телефоне.
     */
    fun encryptBackup(plainJson: String, password: String): String {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)

        val passChars = password.toCharArray()
        var keyBytes: ByteArray? = null
        try {
            val spec = PBEKeySpec(passChars, salt, KDF_ITERATIONS, KEY_BITS)
            val skf = SecretKeyFactory.getInstance(KDF_ALGORITHM)
            keyBytes = skf.generateSecret(spec).encoded
            spec.clearPassword()

            val secretKey = SecretKeySpec(keyBytes, "AES")
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))

            return JSONObject().apply {
                put("app", "ClientVault")
                put("formatVersion", 1)
                put("createdAt", Instant.now().toString())
                put("kdf", KDF_ALGORITHM)
                put("iterations", KDF_ITERATIONS)
                put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
                put("ciphertext", Base64.encodeToString(cipherBytes, Base64.NO_WRAP))
            }.toString(2)
        } finally {
            passChars.fill('\u0000')
            keyBytes?.fill(0)
        }
    }

    fun decryptBackup(envelopeJson: String, password: String): String {
        val envelope = JSONObject(envelopeJson)
        require(envelope.optString("app") == "ClientVault") { "Not a valid ClientVault backup file" }

        val iterations = envelope.optInt("iterations", KDF_ITERATIONS)
        val salt = Base64.decode(envelope.getString("salt"), Base64.NO_WRAP)
        val iv = Base64.decode(envelope.getString("iv"), Base64.NO_WRAP)
        val cipherBytes = Base64.decode(envelope.getString("ciphertext"), Base64.NO_WRAP)

        val passChars = password.toCharArray()
        var keyBytes: ByteArray? = null
        try {
            val spec = PBEKeySpec(passChars, salt, iterations, KEY_BITS)
            val skf = SecretKeyFactory.getInstance(KDF_ALGORITHM)
            keyBytes = skf.generateSecret(spec).encoded
            spec.clearPassword()

            val secretKey = SecretKeySpec(keyBytes, "AES")
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainBytes = cipher.doFinal(cipherBytes)
            return String(plainBytes, Charsets.UTF_8)
        } finally {
            passChars.fill('\u0000')
            keyBytes?.fill(0)
        }
    }
}
