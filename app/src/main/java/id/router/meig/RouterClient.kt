package id.router.meig

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Komunikasi dengan web admin router. Panggil dari satu thread latar saja. */
class RouterClient(host: String, private val user: String, private val password: String) {
    private val base = "http://$host"
    private var token: String? = null
    private var cookie: String? = null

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
            c.connectTimeout = 8000
            c.readTimeout = 30000
            c.instanceFollowRedirects = false
            c.requestMethod = method
            c.setRequestProperty("X-Requested-With", "XMLHttpRequest")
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

    private fun post(path: String, body: String = ""): JSONObject {
        if (token == null) http("GET", "/goform/x_csrf_token")
        val text = http("POST", path, body)
        return try {
            JSONObject(text)
        } catch (e: JSONException) {
            throw IOException("Balasan router tidak dikenali (sesi mungkin habis)")
        }
    }

    private fun loggedIn(): Boolean = try {
        post("/goform/get_login_info").optInt("loginStatus") == 1
    } catch (e: IOException) {
        false
    }

    fun login() {
        token = null
        cookie = null
        http("POST", "/goform/sync")
        val body = JSONObject().put("username", hash(user)).put("password", hash(password))
        val res = post("/goform/login", body.toString())
        if (res.optInt("retcode", -1) != 0 || !loggedIn()) {
            throw IOException("Login ditolak. Periksa username/password. Balasan: $res")
        }
    }

    private fun send(name: String, body: String): JSONObject {
        val res = post("/action/$name", body)
        if (res.optInt("retcode", -1) != 0) throw IOException("Router menolak perintah: $res")
        return res
    }

    /** Membaca data: langsung kirim, login ulang dan coba sekali lagi hanya bila gagal. */
    private fun read(name: String, body: String = ""): JSONObject = try {
        send(name, body)
    } catch (e: IOException) {
        if (loggedIn()) throw e
        login()
        send(name, body)
    }

    /** Mengubah data: pastikan sesi aktif dulu, dan tidak pernah dikirim dua kali. */
    private fun write(name: String, body: String = "") {
        if (!loggedIn()) login()
        send(name, body)
    }

    fun get(vararg keys: String): JSONObject {
        val body = JSONObject().put("keys", JSONArray(keys.toList()))
        return read("get_mgdb_params", body.toString()).getJSONObject("data")
    }

    fun hosts(): JSONArray =
        read("router_get_hosts_info").getJSONObject("data").getJSONArray("rt_hosts_list")

    fun setBlocked(mac: String, name: String, block: Boolean) {
        val value = "$mac,${name.replace(",", " ")},${if (block) "deny" else "allow"}"
        write("router_set_hosts_block_sta_params", JSONObject().put("rt_obj_value_info", value).toString())
    }

    fun saveWifi(settings: JSONObject) {
        write("wifi_set_basic_params", settings.toString())
    }

    fun setMobileData(on: Boolean) {
        val body = JSONObject().put("dialup_dataswitch", if (on) "on" else "off")
        write("dialup_set_dataswitch", body.toString())
    }

    fun setRoaming(on: Boolean) {
        val body = JSONObject().put("dialup_roamswitch", if (on) "on" else "off")
        write("dialup_set_roamswitch", body.toString())
    }

    /** Hanya memulai ulang router; pengaturan tidak dihapus. */
    fun reboot() {
        write("reboot")
    }
}
