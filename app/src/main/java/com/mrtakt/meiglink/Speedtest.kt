package com.mrtakt.meiglink

import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.log10

// Speedtest: mengukur kecepatan internet HP lewat router, memakai server publik Cloudflare

private const val SERVER = "https://speed.cloudflare.com"
private const val TEST_MILLIS = 8000L

private var running: AtomicBoolean? = null

private fun connect(path: String): HttpURLConnection {
    val c = URL(SERVER + path).openConnection() as HttpURLConnection
    c.connectTimeout = 6000
    c.readTimeout = 10000
    c.setRequestProperty("User-Agent", APP_NAME)
    return c
}

private fun ping(): Long {
    val times = (0 until 5).map {
        val start = System.nanoTime()
        val c = connect("/__down?bytes=0")
        if (c.responseCode != 200) throw IOException("Server speedtest tidak menjawab")
        c.inputStream.use { it.readBytes() }
        (System.nanoTime() - start) / 1_000_000
    }
    return times.sorted()[1]
}

private fun downloadLoop(bytes: AtomicLong, alive: () -> Boolean) {
    val buffer = ByteArray(32768)
    while (alive()) {
        val c = connect("/__down?bytes=10000000")
        try {
            c.inputStream.use { input ->
                while (alive()) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    bytes.addAndGet(n.toLong())
                }
            }
        } finally {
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
    val threads = (0 until workers).map { Thread { runCatching { work(bytes, alive) } }.apply { start() } }
    fun speed() = bytes.get() * 8 / 1000.0 / maxOf(1L, System.currentTimeMillis() - start)
    while (alive() && threads.any { it.isAlive }) {
        Thread.sleep(250)
        progress(speed())
    }
    val result = speed()
    threads.forEach { it.join(1500) }
    if (bytes.get() == 0L && !cancel.get()) throw IOException("Tidak ada sambungan internet")
    return result to bytes.get()
}

private fun mbps(value: Double) = String.format(Locale.US, "%.1f", value)

fun MainActivity.speedtestPage() {
    content.removeAllViews()
    running?.set(true)

    val gauge = card(content)
    val ring = RingView(this, 0f, Palette.accent, "0.0", "Mbps")
    val size = LinearLayout.LayoutParams(dp(230), dp(230))
    size.gravity = Gravity.CENTER_HORIZONTAL
    gauge.addView(ring, size)
    val status = label(gauge, "Siap diuji", 14f, Palette.muted)
    status.gravity = Gravity.CENTER

    val results = card(content)
    val latency: TextView = row(results, Glyph.CLOCK, "Ping", "--")
    val down = row(results, Glyph.DOWN, "Unduh", "--")
    val up = row(results, Glyph.UP, "Unggah", "--")
    val used = row(results, Glyph.DATA, "Data terpakai", "--")

    lateinit var history: LinearLayout
    var start: Button? = null
    start = button(content, "Mulai speedtest", Palette.accent, Glyph.CHART) {
        val cancel = AtomicBoolean(false)
        running?.set(true)
        running = cancel
        start?.isEnabled = false
        latency.text = "--"
        down.text = "--"
        up.text = "--"
        used.text = "--"
        val screen = screenId
        // perbarui layar; berhenti sendiri bila pindah halaman
        fun ui(change: () -> Unit) = runOnUiThread {
            if (screen != screenId || isFinishing) cancel.set(true) else change()
        }
        fun show(value: Double, text: String) = ui {
            val part = (log10(1 + value) / log10(301.0)).toFloat()
            ring.update(part, Palette.accent, mbps(value), "Mbps")
            status.text = text
        }
        Thread {
            val result = runCatching {
                ui { status.text = "Mengukur ping..." }
                val ms = ping()
                ui { latency.text = "$ms ms" }
                val received = measure(3, 200_000_000, cancel, ::downloadLoop) { show(it, "Menguji unduh...") }
                ui { down.text = "${mbps(received.first)} Mbps" }
                val sent = measure(2, 60_000_000, cancel, ::uploadLoop) { show(it, "Menguji unggah...") }
                ui {
                    up.text = "${mbps(sent.first)} Mbps"
                    used.text = size((received.second + sent.second).toDouble())
                    if (!cancel.get()) {
                        addSpeedResult(ms, received.first, sent.first)
                        speedHistory(history)
                    }
                }
            }
            ui {
                start?.isEnabled = true
                status.text = if (result.isSuccess) "Selesai"
                else "Gagal. Pastikan internet aktif lalu coba lagi."
            }
        }.start()
    }
    label(content, "Menguji lewat server Cloudflare dan memakai kuota data.", 12f, Palette.muted)
    history = column()
    content.addView(history)
    speedHistory(history)
}
