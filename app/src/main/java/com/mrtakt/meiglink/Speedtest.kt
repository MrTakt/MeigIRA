package com.mrtakt.meiglink

import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.log10

// Speedtest: mengukur kecepatan internet HP lewat router, memakai server publik Cloudflare

private const val SERVER = "https://speed.cloudflare.com"

/** Server uji unduh; file null berarti Cloudflare. Unggah selalu lewat Cloudflare. */
private class TestServer(val key: String, val name: String, vararg val files: String)

private val SERVERS = listOf(
    TestServer("cloudflare", "Cloudflare"),
    TestServer("linode", "Linode SG",
        "https://speedtest.singapore.linode.com/100MB-singapore.bin",
        "http://speedtest.singapore.linode.com/100MB-singapore.bin"),
    TestServer("hetzner_sg", "Hetzner SG", "https://sin-speed.hetzner.com/100MB.bin"),
    TestServer("hetzner_de", "Hetzner DE", "https://fsn1-speed.hetzner.com/100MB.bin")
)
private const val TEST_MILLIS = 8000L

private var running: AtomicBoolean? = null

private fun connect(path: String): HttpURLConnection {
    val address = if (path.startsWith("http")) path else SERVER + path
    val c = URL(address).openConnection() as HttpURLConnection
    c.connectTimeout = 6000
    c.readTimeout = 10000
    c.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) $APP_NAME")
    c.setRequestProperty("Accept-Encoding", "identity")
    return c
}

/** Buka alamat unduhan dan ikuti pengalihan, termasuk dari http ke https. */
private fun openDownload(address: String, probe: Boolean = false): HttpURLConnection {
    var target = address
    repeat(5) {
        val c = connect(target)
        c.instanceFollowRedirects = false
        if (probe) c.setRequestProperty("Range", "bytes=0-0") // cukup satu byte untuk mengukur ping
        val code = c.responseCode
        if (code == 200 || code == 206) return c
        val next = c.getHeaderField("Location")
        c.disconnect()
        if (code !in 300..399 || next == null) throw IOException("Server menjawab kode $code")
        target = URL(URL(target), next).toString()
    }
    throw IOException("Terlalu banyak pengalihan")
}

/** Alamat pertama yang menjawab; null berarti Cloudflare. */
private fun pick(server: TestServer): String? {
    if (server.files.isEmpty()) return null
    var last: Throwable? = null
    for (file in server.files) {
        val tried = runCatching { openDownload(file, probe = true).disconnect() }
        if (tried.isSuccess) return file
        last = tried.exceptionOrNull()
    }
    throw IOException("${server.name}: ${last?.message ?: last?.javaClass?.simpleName}")
}

private fun ping(file: String?): Long {
    val times = (0 until 5).map {
        val start = System.nanoTime()
        if (file == null) {
            val c = connect("/__down?bytes=0")
            if (c.responseCode != 200) throw IOException("Server menjawab kode ${c.responseCode}")
            c.inputStream.use { it.readBytes() }
        } else openDownload(file, probe = true).disconnect()
        (System.nanoTime() - start) / 1_000_000
    }
    return times.sorted()[1]
}

private fun downloadLoop(file: String?, bytes: AtomicLong, alive: () -> Boolean) {
    val buffer = ByteArray(32768)
    while (alive()) {
        val c = if (file == null) connect("/__down?bytes=10000000") else openDownload(file)
        try {
            val input = c.inputStream
            while (alive()) {
                val n = input.read(buffer)
                if (n < 0) {
                    input.close()
                    break
                }
                bytes.addAndGet(n.toLong())
            }
        } finally {
            // diputus langsung agar sisa file besar tidak ikut diunduh
            c.disconnect()
        }
    }
}

private fun uploadLoop(bytes: AtomicLong, alive: () -> Boolean) {
    val chunk = ByteArray(32768)
    val total = chunk.size * 8
    while (alive()) {
        val c = connect("/__up")
        try {
            c.doOutput = true
            c.requestMethod = "POST"
            c.setFixedLengthStreamingMode(total)
            c.outputStream.use { out ->
                for (i in 0 until 8) {
                    if (!alive()) return
                    out.write(chunk)
                    out.flush()
                    bytes.addAndGet(chunk.size.toLong())
                }
            }
            c.responseCode
        } finally {
            c.disconnect()
        }
    }
}

/** Jalankan beberapa sambungan sekaligus selama beberapa detik; hasil dalam Mbps. */
private fun measure(
    workers: Int, limit: Long, cancel: AtomicBoolean,
    work: (AtomicLong, () -> Boolean) -> Unit, progress: (Double) -> Unit
): Pair<Double, Long> {
    val bytes = AtomicLong()
    val start = System.currentTimeMillis()
    val alive = {
        !cancel.get() && System.currentTimeMillis() - start < TEST_MILLIS && bytes.get() < limit
    }
    var failure: Throwable? = null
    val threads = (0 until workers).map {
        Thread { runCatching { work(bytes, alive) }.onFailure { failure = it } }.apply { start() }
    }
    fun speed() = bytes.get() * 8 / 1000.0 / maxOf(1L, System.currentTimeMillis() - start)
    while (alive() && threads.any { it.isAlive }) {
        Thread.sleep(250)
        progress(speed())
    }
    val result = speed()
    threads.forEach { it.join(1500) }
    if (bytes.get() == 0L && !cancel.get()) throw IOException(failure?.message ?: "Tidak ada sambungan internet")
    return result to bytes.get()
}

private fun mbps(value: Double) = String.format(Locale.US, "%.1f", value)

/** Isi halaman Speedtest: lingkaran besar, tiga angka hasil, satu tombol mulai/henti. */
fun MainActivity.speedTab(body: LinearLayout) {
    var active: AtomicBoolean? = null
    var server = SERVERS.firstOrNull { it.key == prefs.getString("speed_server", null) } ?: SERVERS[0]
    val picker = card(body)
    label(picker, "Server uji", 13f, Palette.muted)
    val choices = column()
    picker.addView(choices)
    fun drawServers() {
        choices.removeAllViews()
        for (pair in SERVERS.chunked(2)) {
            val line = LinearLayout(this)
            for (item in pair) pill(line, item.name, item.key == server.key) {
                if (active == null) {
                    server = item
                    prefs.edit().putString("speed_server", item.key).apply()
                    drawServers()
                }
            }
            choices.addView(line)
        }
    }
    drawServers()

    val gauge = card(body)
    val ring = RingView(this, 0f, Palette.accent, "0.0", "Mbps")
    val side = LinearLayout.LayoutParams(dp(220), dp(220))
    side.gravity = Gravity.CENTER_HORIZONTAL
    gauge.addView(ring, side)
    val status = label(gauge, "Siap diuji", 14f, Palette.muted)
    status.gravity = Gravity.CENTER

    val tiles = tileRow(body)
    val latency = tile(tiles, Glyph.CLOCK, "Ping (ms)")
    val down = tile(tiles, Glyph.DOWN, "Unduh (Mbps)")
    val up = tile(tiles, Glyph.UP, "Unggah (Mbps)")

    lateinit var history: LinearLayout
    lateinit var action: Button
    action = button(body, "Mulai speedtest", Palette.accent, Glyph.CHART) {
        val current = active
        if (current != null) {
            current.set(true)
            action.isEnabled = false
            status.text = "Menghentikan..."
        } else {
            val cancel = AtomicBoolean(false)
            running?.set(true)
            running = cancel
            active = cancel
            action.text = "Hentikan"
            latency.text = "--"
            down.text = "--"
            up.text = "--"
            val screen = screenId
            // perbarui layar; berhenti sendiri bila pindah halaman
            fun ui(change: () -> Unit) = runOnUiThread {
                if (screen != screenId || isFinishing) cancel.set(true) else change()
            }
            fun show(value: Double, text: String) = ui {
                if (cancel.get()) return@ui
                val part = (log10(1 + value) / log10(301.0)).toFloat()
                ring.update(part, Palette.accent, mbps(value), "Mbps")
                status.text = text
            }
            Thread {
                var summary = "Selesai"
                val result = runCatching {
                    ui { status.text = "Mengukur ping..." }
                    val target = server
                    val file = pick(target)
                    val ms = ping(file)
                    ui { latency.text = "$ms" }
                    val received = measure(3, 200_000_000, cancel, { bytes, alive -> downloadLoop(file, bytes, alive) }) { show(it, "Menguji unduh...") }
                    if (cancel.get()) return@runCatching
                    ui { down.text = mbps(received.first) }
                    val sent = measure(2, 60_000_000, cancel, ::uploadLoop) { show(it, "Menguji unggah...") }
                    if (cancel.get()) return@runCatching
                    summary = "Selesai \u00B7 data terpakai ${size((received.second + sent.second).toDouble())}"
                    ui {
                        up.text = mbps(sent.first)
                        addSpeedResult(ms, received.first, sent.first)
                        speedHistory(history)
                    }
                }
                ui {
                    active = null
                    action.text = "Mulai lagi"
                    action.isEnabled = true
                    status.text = when {
                        cancel.get() -> "Dihentikan"
                        result.isSuccess -> summary
                        else -> "Gagal. ${result.exceptionOrNull()?.message ?: "Periksa koneksi internet."}"
                    }
                }
            }.start()
        }
    }
    label(body, "Unggah selalu diuji lewat Cloudflare. Speedtest memakai kuota data.", 12f, Palette.muted)
    history = column()
    body.addView(history)
    speedHistory(history)
}

fun stopSpeedtest() {
    running?.set(true)
}
