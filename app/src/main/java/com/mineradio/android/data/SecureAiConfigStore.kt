package com.mineradio.android.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class RuntimeAiConfig(
    val apiKey: String = "",
    val model: String = DEFAULT_DEEPSEEK_MODEL,
) {
    val configured: Boolean get() = apiKey.isNotBlank()
}

const val DEFAULT_DEEPSEEK_MODEL = "deepseek-chat"

/** Keeps the user-provided AI credential out of the APK and encrypts it with Android Keystore. */
class SecureAiConfigStore(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): RuntimeAiConfig {
        val encrypted = preferences.getString(KEY_API_KEY, null).orEmpty()
        val apiKey = if (encrypted.isBlank()) "" else decrypt(encrypted).orEmpty()
        val model = preferences.getString(KEY_MODEL, DEFAULT_DEEPSEEK_MODEL)
            .orEmpty().trim().ifBlank { DEFAULT_DEEPSEEK_MODEL }
        return RuntimeAiConfig(apiKey = apiKey, model = model)
    }

    fun save(apiKey: String, model: String) {
        val key = apiKey.trim()
        require(key.isNotBlank()) { "DeepSeek 密钥不能为空" }
        val encrypted = encrypt(key) ?: error("系统安全存储不可用")
        preferences.edit()
            .putString(KEY_API_KEY, encrypted)
            .putString(KEY_MODEL, model.trim().ifBlank { DEFAULT_DEEPSEEK_MODEL })
            .apply()
    }

    fun clear() {
        preferences.edit().remove(KEY_API_KEY).remove(KEY_MODEL).apply()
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
        private const val PREFS = "secure_ai_config"
        private const val KEY_API_KEY = "api_key_ciphertext"
        private const val KEY_MODEL = "model"
        private const val KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "mineradio.deepseek.api-key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
    }
}
