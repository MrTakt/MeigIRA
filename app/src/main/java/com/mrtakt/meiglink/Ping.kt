package com.mrtakt.meiglink

import android.graphics.Typeface
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

// Ping: menguji sambungan dari HP ini ke alamat apa saja

private var pingProcess: Process? = null
private var pingRun = 0
private var lastTarget = "8.8.8.8"
private var lastCount = "4"

/** "https://contoh.com:443/a" atau "192.168.1.1" menjadi nama host saja; null bila tidak sah. */
fun pingHost(value: String): String? {
    var host = value.trim()
    if (host.contains("://")) host = host.substringAfter("://")
    host = host.substringBefore('/').substringBefore('?').substringBefore('#').substringAfterLast('@')
    if (host.startsWith("[")) host = host.substringAfter('[').substringBefore(']')
    else if (host.count { it == ':' } == 1) host = host.substringBefore(':')
    // awalan "-" ditolak agar tidak terbaca sebagai opsi perintah ping
    val valid = host.isNotEmpty() && !host.startsWith("-") &&
        host.all { it.isLetterOrDigit() || it == '.' || it == '-' || it == '_' || it == ':' || it == '%' }
    return if (valid) host else null
}

/** Status dan waktu jawab halaman web, untuk server yang tidak membalas ping. */
private fun httpCheck(address: String): String = try {
    val start = System.nanoTime()
    val c = URL(address).openConnection() as HttpURLConnection
    try {
        c.connectTimeout = 6000
        c.readTimeout = 6000
        c.setRequestProperty("User-Agent", APP_NAME)
        val code = c.responseCode
        "HTTP $code \u00B7 ${(System.nanoTime() - start) / 1_000_000} ms"
    } finally {
        c.disconnect()
    }
} catch (e: Exception) {
    "Tidak bisa dibuka"
}

private fun ms(value: Double) = String.format(Locale.US, if (value < 100) "%.1f" else "%.0f", value)

/** Isi halaman Ping: tujuan cepat, grafik tiap balasan, dan kesimpulan yang mudah dibaca. */
fun MainActivity.pingTab(body: LinearLayout) {
    val form = card(body)
    val target = input(form, "URL atau alamat IP", lastTarget)
    target.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
    val shortcuts = LinearLayout(this)
    for ((name, address) in listOf("Google" to "8.8.8.8", "Cloudflare" to "1.1.1.1", "Router" to "192.168.1.1")) {
        pill(shortcuts, name, false) { target.setText(address) }
    }
    form.addView(shortcuts)
    label(form, "Jumlah ping", 13f, Palette.muted)
    val counts = LinearLayout(this)
    form.addView(counts)
    fun drawCounts() {
        counts.removeAllViews()
        for (n in listOf("4", "10", "20")) pill(counts, "$n kali", n == lastCount) {
            lastCount = n
            drawCounts()
        }
    }
    drawCounts()

    var busy = false
    lateinit var action: Button
    var onClick: () -> Unit = {}
    action = button(body, "Mulai ping", Palette.accent, Glyph.PING) { onClick() }

    val chart = card(body)
    val verdict = label(chart, "Belum diuji", 18f, bold = true)
    val note = label(chart, "Tiap batang adalah satu balasan.", 12f, Palette.muted)
    val bars = PingBars(this)
    chart.addView(bars, LinearLayout.LayoutParams(MATCH, dp(96)))

    val tiles = tileRow(body)
    val average = tile(tiles, Glyph.CLOCK, "Rata-rata (ms)")
    val loss = tile(tiles, Glyph.INFO, "Paket hilang")
    val range = tile(tiles, Glyph.CHART, "Min / maks")

    val detail = card(body)
    val web = row(detail, Glyph.CODE, "Halaman web", "--")
    var output: TextView? = null
    var toggle: Button? = null
    toggle = button(detail, "Lihat log", Palette.text, Glyph.EYE) {
        val log = output ?: return@button
        val show = log.visibility != View.VISIBLE
        log.visibility = if (show) View.VISIBLE else View.GONE
        toggle?.text = if (show) "Sembunyikan log" else "Lihat log"
    }
    val log = label(detail, "Belum ada log.", 12f, Palette.muted)
    log.typeface = Typeface.MONOSPACE
    log.visibility = View.GONE
    output = log

    fun finish() {
        busy = false
        action.text = "Mulai ping"
    }

    onClick = click@{
        if (busy) {
            stopPing()
            finish()
            verdict.text = "Dihentikan"
            verdict.setTextColor(Palette.text)
            return@click
        }
        val address = target.text.toString().trim()
        val host = pingHost(address)
        if (host == null) {
            toast("Isi URL atau alamat IP yang benar")
            return@click
        }
        lastTarget = address
        busy = true
        action.text = "Hentikan"
        val run = ++pingRun
        val screen = screenId
        val times = lastCount
        pingProcess?.destroy()
        bars.clear()
        verdict.text = "Menguji..."
        verdict.setTextColor(Palette.text)
        note.text = host
        average.text = "--"
        loss.text = "--"
        range.text = "--"
        web.text = "--"
        log.text = "PING $host\n"
        // hasil lama diabaikan; proses berhenti bila halaman ditinggalkan
        fun ui(change: () -> Unit) = runOnUiThread {
            if (screen != screenId || run != pingRun || isFinishing) return@runOnUiThread
            change()
        }
        Thread {
            var answered = false
            var failed = false
            var mean: Double? = null
            var lost: Double? = null
            try {
                val command = if (host.contains(':')) "/system/bin/ping6" else "/system/bin/ping"
                val process = ProcessBuilder(command, "-c", times, "-W", "3", host)
                    .redirectErrorStream(true).start()
                pingProcess = process
                val reader = process.inputStream.bufferedReader()
                while (screen == screenId && run == pingRun) {
                    val line = reader.readLine() ?: break
                    val time = Regex("time=([0-9.]+)").find(line)?.groupValues?.get(1)?.toDoubleOrNull()
                    val gone = Regex("([0-9.]+)% packet loss").find(line)?.groupValues?.get(1)
                    val rtt = Regex("= ([0-9.]+)/([0-9.]+)/([0-9.]+)").find(line)?.groupValues
                    if (time != null) answered = true
                    if (gone != null) lost = gone.toDoubleOrNull()
                    if (rtt != null) mean = rtt[2].toDoubleOrNull()
                    ui {
                        log.append(line + "\n")
                        if (time != null) bars.add(time)
                        if (gone != null) loss.text = "$gone%"
                        if (rtt != null) {
                            average.text = ms(rtt[2].toDouble())
                            range.text = "${ms(rtt[1].toDouble())} / ${ms(rtt[3].toDouble())}"
                        }
                    }
                }
                process.destroy()
            } catch (e: Exception) {
                failed = true
            }
            if (screen == screenId && run == pingRun && address.startsWith("http", true)) {
                ui { web.text = "Memeriksa..." }
                val result = httpCheck(address)
                ui { web.text = result }
            }
            ui {
                finish()
                val average = mean
                val (text, color) = when {
                    failed -> "Ping tidak bisa dijalankan di HP ini" to Palette.bad
                    !answered || average == null -> "Tidak ada balasan" to Palette.bad
                    (lost ?: 0.0) > 5 -> "Sambungan tidak stabil" to Palette.warn
                    average < 60 -> "Sambungan sangat baik" to Palette.good
                    average < 150 -> "Sambungan cukup baik" to Palette.good
                    else -> "Sambungan lambat" to Palette.warn
                }
                verdict.text = text
                verdict.setTextColor(color)
                if (!answered) note.text = "Alamat salah, internet putus, atau server menolak ping."
            }
        }.start()
    }
}

fun stopPing() {
    pingRun++
    pingProcess?.destroy()
}
