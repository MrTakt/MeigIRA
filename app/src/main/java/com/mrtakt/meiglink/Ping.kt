package com.mrtakt.meiglink

import android.text.InputType
import android.widget.Button
import android.widget.TextView
import java.net.HttpURLConnection
import java.net.URL

// Ping: menguji sambungan dari HP ini ke alamat apa saja

private var pingProcess: Process? = null
private var pingRun = 0
private var lastTarget = "8.8.8.8"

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

fun MainActivity.pingPage() {
    content.removeAllViews()
    pingRun++
    pingProcess?.destroy()

    val form = card(content)
    val target = input(form, "URL atau alamat IP", lastTarget)
    target.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
    val count = choice(form, "Jumlah ping", listOf("4" to "4 kali", "10" to "10 kali", "20" to "20 kali"), "4")

    var start: Button? = null
    var stop: Button? = null
    var output: TextView? = null
    var summary: TextView? = null
    var loss: TextView? = null
    var web: TextView? = null

    start = button(form, "Mulai ping", Palette.accent, Glyph.PING) {
        val address = target.text.toString().trim()
        val host = pingHost(address)
        if (host == null) {
            toast("Isi URL atau alamat IP yang benar")
        } else {
            lastTarget = address
            val run = ++pingRun
            val screen = screenId
            val times = count()
            pingProcess?.destroy()
            start?.isEnabled = false
            stop?.isEnabled = true
            output?.text = "PING $host...\n"
            summary?.text = "--"
            loss?.text = "--"
            web?.text = "--"
            // hasil lama diabaikan; proses berhenti bila halaman ditinggalkan
            fun ui(change: () -> Unit) = runOnUiThread {
                if (screen != screenId || run != pingRun || isFinishing) return@runOnUiThread
                change()
            }
            Thread {
                var answered = false
                var failed = false
                try {
                    val command = if (host.contains(':')) "/system/bin/ping6" else "/system/bin/ping"
                    val process = ProcessBuilder(command, "-c", times, "-W", "3", host)
                        .redirectErrorStream(true).start()
                    pingProcess = process
                    val reader = process.inputStream.bufferedReader()
                    while (screen == screenId && run == pingRun) {
                        val line = reader.readLine() ?: break
                        val lost = Regex("([0-9.]+)% packet loss").find(line)?.groupValues?.get(1)
                        val rtt = Regex("= ([0-9.]+)/([0-9.]+)/([0-9.]+)").find(line)?.groupValues
                        if (line.contains("time=")) answered = true
                        ui {
                            output?.append(line + "\n")
                            if (lost != null) loss?.text = "$lost%"
                            if (rtt != null) summary?.text = "${rtt[1]} / ${rtt[2]} / ${rtt[3]} ms"
                        }
                    }
                    process.destroy()
                } catch (e: Exception) {
                    failed = true
                }
                if (screen == screenId && run == pingRun && address.startsWith("http", true)) {
                    ui { web?.text = "Memeriksa..." }
                    val result = httpCheck(address)
                    ui { web?.text = result }
                }
                ui {
                    start?.isEnabled = true
                    stop?.isEnabled = false
                    if (failed) output?.append("Perintah ping tidak bisa dijalankan di HP ini.\n")
                    else if (!answered) output?.append("Tidak ada balasan. Alamat salah, internet putus, atau server menolak ping.\n")
                }
            }.start()
        }
    }
    stop = button(form, "Hentikan", Palette.text, Glyph.BLOCK) {
        pingRun++
        pingProcess?.destroy()
        start?.isEnabled = true
        stop?.isEnabled = false
        output?.append("Dihentikan.\n")
    }
    stop?.isEnabled = false

    val result = card(content)
    summary = row(result, Glyph.CLOCK, "Min / rata / maks", "--")
    loss = row(result, Glyph.INFO, "Paket hilang", "--")
    web = row(result, Glyph.CODE, "Halaman web", "--")

    val log = card(content)
    output = label(log, "Hasil ping tampil di sini.", 12f, Palette.muted)
}
