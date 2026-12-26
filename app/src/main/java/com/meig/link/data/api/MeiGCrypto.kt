package com.meig.link.data.api

import android.util.Base64

/**
 * Port Kotlin dari `js/encryption.js` pada web UI MeiG 5G CPE.
 * Digunakan hanya apabila `<encrypt>1</encrypt>` aktif di `/config/global/config.xml`.
 * Pada tangkapan HAR saat ini `<encrypt>0</encrypt>`, sehingga request dikirim sebagai JSON biasa.
 */
object MeiGCrypto {
    private const val CHARSET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"

    fun encode(
        payload: String,
        secretHex: String,
        timestampHex: String,
        timestampStartSec: Long
    ): String {
        val nowSec = System.currentTimeMillis() / 1000L
        val baseTs = timestampHex.toLongOrNull(16) ?: 0L
        val adjustedTsHex = (baseTs + (nowSec - timestampStartSec)).toString(16)
        val message = "$adjustedTsHex:$payload"
        val base64Str = Base64.encodeToString(
            message.toByteArray(Charsets.UTF_8),
            Base64.NO_WRAP
        )

        val secretVal = secretHex.toLongOrNull(16) ?: 0L
        val firstChar = CHARSET[base64Str.length % CHARSET.length]

        val prefix = StringBuilder()
        for (i in 0 until 4) {
            val idx = (((secretVal shr (i * 8)) and 0xFF).toInt()) % CHARSET.length
            prefix.append(CHARSET[idx])
        }

        val chars = (prefix.toString() + base64Str).toCharArray()
        for (i in 0 until 4) {
            val num = (((secretVal shr (i * 8)) and 0xFF).toInt()) % chars.size
            val pos = i % chars.size
            val tmp = chars[num]
            chars[num] = chars[pos]
            chars[pos] = tmp
        }

        return firstChar + String(chars)
    }

    fun decode(encoded: String, secretHex: String): String {
        if (encoded.length <= 5) return encoded
        val secretVal = secretHex.toLongOrNull(16) ?: 0L
        val chars = encoded.substring(1).toCharArray()
        for (i in 3 downTo 0) {
            val num = (((secretVal shr (i * 8)) and 0xFF).toInt()) % chars.size
            val pos = i % chars.size
            val tmp = chars[num]
            chars[num] = chars[pos]
            chars[pos] = tmp
        }
        val b64 = String(chars).substring(4)
        return String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8)
    }
}
