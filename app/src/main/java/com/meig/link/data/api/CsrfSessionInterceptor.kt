package com.meig.link.data.api

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

/**
 * Menyimpan cookie `-webs-session-` secara otomatis selama sesi aktif.
 */
class InMemoryCookieJar : CookieJar {
    private val store = ConcurrentHashMap<String, MutableList<Cookie>>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val list = store.getOrPut(url.host) { mutableListOf() }
        synchronized(list) {
            cookies.forEach { incoming ->
                list.removeAll { it.name == incoming.name }
                list.add(incoming)
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val list = store[url.host] ?: return emptyList()
        synchronized(list) {
            return list.toList()
        }
    }

    fun clear() {
        store.clear()
    }
}

/**
 * Menyimpan state `X-Csrf-Token` yang selalu berotasi pada setiap response
 * serta header `X-MG-Private` (`<hexKey>x<hexTimestamp>`) dari `/goform/sync` dan `/goform/login`.
 */
class RouterSessionStore {
    val csrfToken = AtomicReference<String?>(null)
    val privateKeyHex = AtomicReference<String?>(null)
    val serverTimestampHex = AtomicReference<String?>(null)
    @Volatile var timestampStartSec: Long = 0L

    fun updatePrivateHeader(headerValue: String?) {
        if (headerValue.isNullOrBlank()) return
        val parts = headerValue.split("x")
        if (parts.size == 2) {
            privateKeyHex.set(parts[0])
            serverTimestampHex.set(parts[1])
            timestampStartSec = System.currentTimeMillis() / 1000L
        }
    }

    fun clear() {
        csrfToken.set(null)
        privateKeyHex.set(null)
        serverTimestampHex.set(null)
        timestampStartSec = 0L
    }
}

/**
 * OkHttp Interceptor yang menyisipkan `X-Csrf-Token` terbaru pada setiap request
 * dan memperbaruinya secara atomik dari header response.
 */
class CsrfSessionInterceptor(
    private val sessionStore: RouterSessionStore
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val builder = original.newBuilder()

        val token = sessionStore.csrfToken.get()
        if (!token.isNullOrBlank()) {
            builder.header("X-Csrf-Token", token)
        }

        val response = chain.proceed(builder.build())

        response.header("X-Csrf-Token")?.takeIf { it.isNotBlank() }?.let { newToken ->
            sessionStore.csrfToken.set(newToken)
        }
        response.header("X-MG-Private")?.let { mgPrivate ->
            sessionStore.updatePrivateHeader(mgPrivate)
        }

        return response
    }
}
