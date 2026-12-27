package com.mrtakt.meiglink

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Komunikasi dengan web admin router. Panggil dari satu thread latar saja. */
class RouterClient(val host: String, private val user: String, private val password: String) {
    private val base = "http://$host"
    private var token: String? = null
    private var cookie: String? = null
    private var lastCode = 0

    /** Username dan password dikirim sebagai HMAC-MD5 dengan kunci tetap. */
    private fun hash(text: String): String {
        val mac = Mac.getInstance("HmacMD5")
        mac.init(SecretKeySpec("0123456789".toByteArray(), "HmacMD5"))
        return mac.doFinal(text.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    /** Setiap balasan membawa token CSRF baru yang dipakai untuk permintaan berikutnya. */
    private fun http(method: String, path: String, body: String = ""): String {
        val c = URL(base + path).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 5000
            c.readTimeout = 30000
            c.instanceFollowRedirects = false
            c.requestMethod = method
            c.setRequestProperty("X-Requested-With", "XMLHttpRequest")
            // sambungan baru tiap permintaan, supaya token sekali pakai tidak terkirim ulang
            c.setRequestProperty("Connection", "close")
            c.setRequestProperty("Referer", "$base/common/login.html")
            c.setRequestProperty("Origin", base)
            token?.let { c.setRequestProperty("X-Csrf-Token", it) }
            cookie?.let { c.setRequestProperty("Cookie", it) }
            token = null
            if (method == "POST") {
                val data = body.toByteArray()
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.setFixedLengthStreamingMode(data.size)
                c.outputStream.use { it.write(data) }
            }
            val code = c.responseCode
            lastCode = code
            token = c.getHeaderField("X-Csrf-Token")
            for ((key, values) in c.headerFields) {
                if (key != null && key.equals("Set-Cookie", ignoreCase = true)) {
                    values.forEach { cookie = it.substringBefore(';') }
                }
            }
            val stream = if (code < 400) c.inputStream else c.errorStream
            return stream?.bufferedReader()?.use { it.readText() } ?: ""
        } finally {
            c.disconnect()
        }
    }

    /** Mengembalikan null bila balasan bukan JSON (token atau sesi bermasalah). */
    private fun exchange(path: String, body: String): JSONObject? {
        if (token == null) http("GET", "/goform/x_csrf_token")
        val text = http("POST", path, body)
        return try {
            JSONObject(text)
        } catch (e: JSONException) {
            token = null // ambil token baru pada permintaan berikutnya
            null
        }
    }

    private fun unreadable() = IOException("Router belum menjawab dengan benar (kode $lastCode). Coba lagi.")

    private fun loggedIn(): Boolean {
        val res = exchange("/goform/get_login_info", "") ?: exchange("/goform/get_login_info", "")
        return res?.optInt("loginStatus") == 1
    }

    @Synchronized
    fun login() {
        token = null
        cookie = null
        http("POST", "/goform/sync")
        val body = JSONObject().put("username", hash(user)).put("password", hash(password))
        val res = exchange("/goform/login", body.toString()) ?: throw unreadable()
        if (res.optInt("retcode", -1) != 0 || !loggedIn()) {
            throw IOException("Login ditolak. Periksa username dan password.")
        }
    }

    /** Membaca data: bila gagal, coba token baru, lalu login ulang. */
    @Synchronized
    fun read(action: String, body: String = ""): JSONObject {
        val path = "/action/$action"
        var res = exchange(path, body)
        if (res?.optInt("retcode", -1) != 0) res = exchange(path, body)
        if (res?.optInt("retcode", -1) != 0) {
            if (!loggedIn()) login()
            res = exchange(path, body)
        }
        if (res == null) throw unreadable()
        if (res.optInt("retcode", -1) != 0) throw IOException("Router menolak permintaan (${res.optInt("retcode", -1)})")
        return res
    }

    /** Mengubah data: pastikan sesi aktif, lalu kirim tepat satu kali. */
    @Synchronized
    fun write(action: String, body: JSONObject? = null) {
        if (!loggedIn()) login()
        val res = exchange("/action/$action", body?.toString() ?: "")
            ?: throw IOException("Perintah terkirim, tetapi jawaban router tidak jelas. Periksa hasilnya.")
        if (res.optInt("retcode", -1) != 0) throw IOException("Router menolak perintah (${res.optInt("retcode", -1)})")
    }

    /** Aturan Kontrol akses: "nomor,mac,nama,block|unblock", 32 tempat. */
    @Synchronized
    fun rules(): List<List<String>> {
        val keys = (0..31).map { "rt_fw_host_block_list_$it" }
        val data = get(*keys.toTypedArray())
        return keys.map { data.optString(it).split(",") }
    }

    private fun change(type: String, value: String) = write(
        "router_set_hosts_block_sta_params",
        JSONObject().put("rt_obj_opt_type", type).put("rt_obj_value_info", value)
    )

    /** Blokir menambah atau mengubah aturan; buka blokir menghapus aturannya, lalu hasilnya diperiksa. */
    @Synchronized
    fun setBlocked(mac: String, name: String, block: Boolean) {
        fun matches(rule: List<String>) = rule.size >= 4 && rule[1].equals(mac, ignoreCase = true)
        val current = rules()
        val found = current.firstOrNull { matches(it) }
        if (block) {
            if (found != null) {
                change("modify", "${found[0]},${found[1]},${found[2]},block")
            } else {
                val last = current.indexOfLast { it.size >= 4 }
                val slot = if (last < 31) last + 1 else current.indexOfFirst { it.size < 4 }
                if (slot < 0) throw IOException("Daftar Kontrol akses penuh (32)")
                val safe = name.ifBlank { "Perangkat" }.take(32).replace("&", "&amp;").replace(",", "&#39;")
                change("add", "$slot,$mac,$safe,block")
            }
        } else {
            // nomor aturan bisa bergeser setelah dihapus, jadi dibaca ulang tiap kali
            var rule = current.firstOrNull { matches(it) && it[3] == "block" }
            var tries = 0
            while (rule != null && tries++ < 4) {
                change("del", rule[0])
                rule = rules().firstOrNull { matches(it) && it[3] == "block" }
            }
        }
        val blocked = rules().any { matches(it) && it[3] == "block" }
        if (blocked != block) throw IOException("Router belum menerapkan perubahan. Cek menu Kontrol akses.")
    }

    @Synchronized
    fun get(vararg keys: String): JSONObject {
        val body = JSONObject().put("keys", JSONArray(keys.toList()))
        return read("get_mgdb_params", body.toString()).getJSONObject("data")
    }
}
