package com.example.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class CameraCredentials(
    val username: String,
    val password: String
)

/**
 * Encrypts and stores ONVIF/RTSP camera credentials locally using Android Keystore (AES/GCM/NoPadding).
 * No plaintext passwords are written to Room or SharedPreferences, and the backing preferences file
 * is excluded from Android Auto Backup and device transfer.
 */
class SecureCredentialStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun saveCredentials(cameraId: Long, username: String, password: String) {
        val key = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)

        val userEnc = encryptField(cipher, username)
        // Fresh cipher/IV per encrypted field to avoid IV reuse under AES-GCM
        val passCipher = Cipher.getInstance(TRANSFORMATION)
        passCipher.init(Cipher.ENCRYPT_MODE, key)
        val passEnc = encryptField(passCipher, password)

        prefs.edit()
            .putString(userKey(cameraId), userEnc)
            .putString(passKey(cameraId), passEnc)
            .apply()
    }

    fun getCredentials(cameraId: Long): CameraCredentials? {
        val userEnc = prefs.getString(userKey(cameraId), null) ?: return null
        val passEnc = prefs.getString(passKey(cameraId), null) ?: return null
        return try {
            val key = getOrCreateSecretKey()
            CameraCredentials(
                username = decryptField(key, userEnc),
                password = decryptField(key, passEnc)
            )
        } catch (_: Exception) {
            null
        }
    }

    fun hasCredentials(cameraId: Long): Boolean {
        return prefs.contains(userKey(cameraId)) && prefs.contains(passKey(cameraId))
    }

    fun deleteCredentials(cameraId: Long) {
        prefs.edit()
            .remove(userKey(cameraId))
            .remove(passKey(cameraId))
            .apply()
    }

    private fun encryptField(cipher: Cipher, plaintext: String): String {
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val dataB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        return "$ivB64:$dataB64"
    }

    private fun decryptField(key: SecretKey, payload: String): String {
        val parts = payload.split(":", limit = 2)
        require(parts.size == 2) { "Invalid encrypted payload" }
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plaintext = cipher.doFinal(ciphertext)
        return String(plaintext, StandardCharsets.UTF_8)
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun userKey(cameraId: Long) = "cam_${cameraId}_u"
    private fun passKey(cameraId: Long) = "cam_${cameraId}_p"

    companion object {
        const val PREFS_NAME = "eyeonyou_secure_creds"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "eyeonyou_camera_creds_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }
}
