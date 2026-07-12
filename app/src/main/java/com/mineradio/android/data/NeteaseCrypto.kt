package com.mineradio.android.data

import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

internal object NeteaseCrypto {
    private const val IV = "0102030405060708"
    private const val PRESET_KEY = "0CoJUm6Qyw8W8jud"
    private const val EAPI_KEY = "e82ckenh8dichen8"
    private const val BASE62 = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    private const val PUBLIC_KEY =
        "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDgtQn2JZ34ZC28NWYpAUd98iZ37" +
            "BUrX/aKzmFbt7clFSs6sXqHauqKWqdtLkF2KexO40H1YTX8z2lSgBBOAxLsvaklV" +
            "8k4cBFK9snQXE9/DDaFt6Rr7iVZMldczhC0JNgTz+SHXT6CBHuX3e9SdB1Ua44on" +
            "caTWz7OBGLbCiK45wIDAQAB"

    fun eapi(path: String, json: String): Map<String, String> {
        val digest = md5("nobody${path}use${json}md5forencrypt")
        val payload = "$path-36cd479b6b5-$json-36cd479b6b5-$digest"
        return mapOf("params" to aesEcb(payload, EAPI_KEY).toHex())
    }

    fun weapi(json: String, random: SecureRandom = SecureRandom()): Map<String, String> {
        val secret = buildString(16) {
            repeat(16) { append(BASE62[random.nextInt(BASE62.length)]) }
        }
        val first = Base64.getEncoder().encodeToString(aesCbc(json, PRESET_KEY))
        val params = Base64.getEncoder().encodeToString(aesCbc(first, secret))
        return mapOf(
            "params" to params,
            "encSecKey" to rsaNoPadding(secret.reversed()).toHex(),
        )
    }

    private fun aesEcb(text: String, key: String): ByteArray {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key.toByteArray(), "AES"))
        return cipher.doFinal(text.toByteArray(Charsets.UTF_8))
    }

    private fun aesCbc(text: String, key: String): ByteArray {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(key.toByteArray(), "AES"),
            IvParameterSpec(IV.toByteArray()),
        )
        return cipher.doFinal(text.toByteArray(Charsets.UTF_8))
    }

    private fun rsaNoPadding(text: String): ByteArray {
        val keyBytes = Base64.getDecoder().decode(PUBLIC_KEY)
        val key = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(keyBytes))
        val cipher = Cipher.getInstance("RSA/ECB/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return cipher.doFinal(text.toByteArray(Charsets.UTF_8))
    }

    private fun md5(text: String): String =
        MessageDigest.getInstance("MD5").digest(text.toByteArray()).toHex(lowercase = true)

    private fun ByteArray.toHex(lowercase: Boolean = false): String {
        val chars = if (lowercase) "0123456789abcdef" else "0123456789ABCDEF"
        return buildString(size * 2) {
            this@toHex.forEach { byte ->
                val value = byte.toInt() and 0xFF
                append(chars[value ushr 4])
                append(chars[value and 0x0F])
            }
        }
    }
}
