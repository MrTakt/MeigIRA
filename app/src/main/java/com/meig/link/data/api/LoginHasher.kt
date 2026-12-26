package com.meig.link.data.api

import java.security.MessageDigest

enum class HashMode(val label: String) {
    MD5("MD5 Hex (Standar)"),
    SHA256_FIRST32("SHA-256 (32 Hex)"),
    RAW("Kirim Apa Adanya")
}

/**
 * Helper hashing kredensial untuk `/goform/login`.
 * Catatan: `login.js` tidak ikut terekam dalam file HAR karena rekaman dimulai pada `/goform/sync`.
 * Body `/goform/login` berisi string hex 32 karakter untuk `username` dan `password`.
 */
object LoginHasher {
    fun hash(value: String, mode: HashMode, customHexOverride: String? = null): String {
        if (!customHexOverride.isNullOrBlank()) return customHexOverride.trim()
        return when (mode) {
            HashMode.MD5 -> digestHex("MD5", value)
            HashMode.SHA256_FIRST32 -> digestHex("SHA-256", value).take(32)
            HashMode.RAW -> value
        }
    }

    private fun digestHex(algorithm: String, input: String): String {
        val md = MessageDigest.getInstance(algorithm)
        val bytes = md.digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
