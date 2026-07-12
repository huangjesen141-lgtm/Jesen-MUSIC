package com.mineradio.android.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import okhttp3.Cookie
import okhttp3.Headers
import okhttp3.HttpUrl
import org.json.JSONObject
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * NetEase login session (MUSIC_U / __csrf / …).
 *
 * Cookies are encrypted at rest with Android Keystore AES-GCM.
 * Plaintext SharedPreferences entries from older builds are migrated once then wiped.
 */
internal class NeteaseSession(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    val deviceId: String
        get() = preferences.getString(KEY_DEVICE_ID, null)
            ?: UUID.randomUUID().toString().replace("-", "").also {
                preferences.edit().putString(KEY_DEVICE_ID, it).apply()
            }

    fun cookies(): Map<String, String> {
        // Encrypted blob (current)
        val cipherText = preferences.getString(KEY_COOKIES_CIPHER, null)
        if (!cipherText.isNullOrBlank()) {
            val plain = decrypt(cipherText) ?: return emptyMap()
            return runCatching { jsonToCookies(plain) }.getOrDefault(emptyMap())
        }
        // Legacy plaintext migration
        val legacy = preferences.getStringSet(KEY_COOKIES_LEGACY, null)
        if (!legacy.isNullOrEmpty()) {
            val map = legacy.mapNotNull { encoded ->
                val split = encoded.indexOf('=')
                if (split <= 0) null else encoded.substring(0, split) to encoded.substring(split + 1)
            }.toMap()
            if (map.isNotEmpty()) persistCookies(map)
            return map
        }
        return emptyMap()
    }

    fun saveResponseCookies(url: HttpUrl, headers: Headers) {
        val updates = Cookie.parseAll(url, headers).associate { it.name to it.value }
        if (updates.isEmpty()) return
        val merged = cookies().toMutableMap().apply { putAll(updates) }
        persistCookies(merged)
    }

    fun clear() {
        preferences.edit()
            .remove(KEY_COOKIES_CIPHER)
            .remove(KEY_COOKIES_LEGACY)
            .apply()
    }

    private fun persistCookies(map: Map<String, String>) {
        val json = cookiesToJson(map)
        val encrypted = encrypt(json)
        val editor = preferences.edit()
            .remove(KEY_COOKIES_LEGACY)
        if (encrypted != null) {
            editor.putString(KEY_COOKIES_CIPHER, encrypted)
        } else {
            // Keystore unavailable (rare): refuse to leave session in plaintext.
            editor.remove(KEY_COOKIES_CIPHER)
        }
        editor.apply()
    }

    private fun cookiesToJson(map: Map<String, String>): String {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }

    private fun jsonToCookies(json: String): Map<String, String> {
        val obj = JSONObject(json)
        return buildMap {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                put(k, obj.optString(k))
            }
        }
    }

    private fun encrypt(value: String): String? = runCatching {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val ciphertext = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val payload = ByteArray(cipher.iv.size + ciphertext.size)
        cipher.iv.copyInto(payload)
        ciphertext.copyInto(payload, cipher.iv.size)
        Base64.encodeToString(payload, Base64.NO_WRAP)
    }.getOrNull()

    private fun decrypt(value: String): String? = runCatching {
        val payload = Base64.decode(value, Base64.NO_WRAP)
        require(payload.size > IV_BYTES)
        val iv = payload.copyOfRange(0, IV_BYTES)
        val ciphertext = payload.copyOfRange(IV_BYTES, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, iv))
        cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
    }.getOrNull()

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).run {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
            generateKey()
        }
    }

    companion object {
        private const val PREFS = "netease_session"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_COOKIES_LEGACY = "cookies"
        private const val KEY_COOKIES_CIPHER = "cookies_cipher"
        private const val KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "mineradio.netease.session"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
    }
}
