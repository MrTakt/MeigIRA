package com.mrtakt.meiglink

import android.graphics.Color
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Satu nilai sinyal: teks siap tampil dan mutu 0..1 untuk warna serta batang. */
class SignalValue(val text: String, val quality: Float)

fun soft(color: Int) = (color and 0x00FFFFFF) or 0x22000000

fun qualityColor(q: Float) = if (q >= 0.6f) Palette.good else if (q >= 0.35f) Palette.warn else Palette.bad

/** RSRP, RSRQ, SNR, SINR dengan rumus yang sama seperti halaman RF web admin. */
fun signalValues(d: JSONObject): List<SignalValue> {
    val nr = d.optString("mnet_sysmode") == "nr5g"
    fun value(key: String, scale: Double, offset: Double, low: Double, high: Double): SignalValue {
        val raw = d.optDouble(key, 0.0)
        if (raw == 0.0 || raw.isNaN()) return SignalValue("--", 0f)
        val v = raw * scale + offset
        return SignalValue(String.format(Locale.US, "%.1f", v), ((v - low) / (high - low)).toFloat().coerceIn(0f, 1f))
    }
    val sinr = d.optString("mnet_sinr")
    val number = sinr.toDoubleOrNull()
    return listOf(
        value("mnet_rsrp", 1.0, if (nr) -157.0 else -141.0, -120.0, -70.0),
        value("mnet_rsrq", 0.5, if (nr) -43.5 else -20.0, -20.0, -5.0),
        value("mnet_snr", if (nr) 0.5 else 0.2, if (nr) -23.5 else -20.2, -5.0, 25.0),
        SignalValue(sinr.ifEmpty { "--" }, if (number == null) 0f else ((number + 5) / 30).toFloat().coerceIn(0f, 1f))
    )
}

// Perangkat, statistik, sinyal, info koneksi, dan pengaturan aplikasi

/** Tanggal menurut router; bila tidak ada, tanggal HP. */
fun routerDate(d: JSONObject): Calendar {
    val now = Calendar.getInstance()
    runCatching {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(d.optString("ntp_current_time"))
    }.getOrNull()?.let { now.time = it }
    return now
}

fun limitBytes(d: JSONObject): Double {
    val value = d.optDouble("statistics_limit_source", 0.0)
    val factor = when (d.optString("statistics_limit_unit_source")) {
        "TB" -> 1099511627776.0
        "GB" -> 1073741824.0
        else -> 1048576.0
    }
    return if (value.isNaN()) 0.0 else value * factor
}

private class Devices(val hosts: JSONArray, val rssi: Map<String, Int>)

fun MainActivity.devicesPage() {
    load(key = "devices", job = { client ->
        val hosts = client.read("router_get_hosts_info").getJSONObject("data").getJSONArray("rt_hosts_list")
        val rssi = HashMap<String, Int>()
        runCatching {
            val list = client.read("wifi_get_client_rssi").getJSONObject("data").getJSONArray("wifi_rssi_list")
            for (i in 0 until list.length()) {
                val item = list.getJSONObject(i)
                rssi[item.optString("mac_addr").uppercase(Locale.US)] = item.optInt("rssi")
            }
        }
        Devices(hosts, rssi)
    }) { result ->
        label(content, "${result.hosts.length()} perangkat tersambung", 13f, Palette.muted)
        var line = LinearLayout(this)
        for (i in 0 until result.hosts.length()) {
            val h = result.hosts.getJSONObject(i)
            if (i % 2 == 0) {
                line = LinearLayout(this)
                content.addView(line, LinearLayout.LayoutParams(MATCH, WRAP))
            }
            deviceTile(line, h, result.rssi[h.optString("rt_hosts_mac").uppercase(Locale.US)])
        }
        if (result.hosts.length() % 2 == 1) line.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
    }
}

private fun MainActivity.deviceTile(parent: LinearLayout, h: JSONObject, rssi: Int?) {
    val mac = h.optString("rt_hosts_mac")
    val name = h.optString("rt_hosts_hostname").ifEmpty { "Tanpa nama" }
    val blocked = h.optString("rt_hosts_block_status") == "block"

    val box = column()
    box.background = rounded(Palette.card, dp(18))
    box.setPadding(dp(12), dp(12), dp(12), dp(10))

    val top = LinearLayout(this)
    top.gravity = Gravity.CENTER_VERTICAL
    top.addView(IconView(this, Glyph.DEVICE, if (blocked) Palette.bad else Palette.accent),
        LinearLayout.LayoutParams(dp(28), dp(28)))
    top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
    val color = if (blocked) Palette.accent else Palette.bad
    val action = if (blocked) "Buka blokir" else "Blokir"
    val block = iconButton(if (blocked) Glyph.CHECK else Glyph.BLOCK, "$action $name", color, soft(color)) {
        save("$action $name? Jangan memblokir HP ini sendiri.", {
            it.setBlocked(mac, h.optString("rt_hosts_hostname"), !blocked)
        }) { open(Page.DEVICES) }
    }
    top.addView(block, LinearLayout.LayoutParams(dp(40), dp(40)))
    box.addView(top)

    val title = label(box, name, 14f, bold = true)
    title.setSingleLine(true)
    title.ellipsize = TextUtils.TruncateAt.END
    label(box, h.optString("rt_hosts_ip"), 12f, Palette.muted)
    label(box, rssi?.let { "$it dBm" } ?: "Kabel / tanpa data", 12f, Palette.muted)

    pressable(box) {
        val lines = mutableListOf("IP: ${h.optString("rt_hosts_ip")}", "MAC: $mac")
        if (h.optString("rt_hosts_ssid").isNotEmpty()) lines.add("Jaringan: ${h.optString("rt_hosts_ssid")}")
        rssi?.let { lines.add("Sinyal: $it dBm") }
        if (h.has("rt_hosts_uptime")) lines.add("Terhubung: ${duration(h.optLong("rt_hosts_uptime"))}")
        popup(Glyph.DEVICE, if (blocked) Palette.bad else Palette.accent, name, lines.joinToString("\n"))
    }
    val lp = LinearLayout.LayoutParams(0, MATCH, 1f)
    lp.setMargins(dp(4), dp(4), dp(4), dp(4))
    parent.addView(box, lp)
}

fun MainActivity.statsPage() {
    val keys = listOf("ntp_current_time", "statistics_data_used") + (0..30).map { "statistics_days_ago_$it" }
    read(*keys.toTypedArray(), cacheKey = "stats") { renderStats(it) }
}

private fun MainActivity.renderStats(d: JSONObject) {
    content.removeAllViews()
    val days = DoubleArray(31) { d.optDouble("statistics_days_ago_$it", 0.0) }
    val now = routerDate(d)
    val shown = days.take(statDays)

    val summary = card(content)
    label(summary, "Hari ini", 13f, Palette.muted)
    label(summary, size(days[0]), 32f, bold = true)
    row(summary, Glyph.CALENDAR, "7 hari terakhir", size(days.take(7).sum()))
    row(summary, Glyph.CALENDAR, "Bulan ini", size(days.take(now.get(Calendar.DAY_OF_MONTH)).sum()))
    row(summary, Glyph.DATA, "Total tercatat", size(d.optDouble("statistics_data_used", 0.0)))

    val chart = card(content)
    heading(chart, Glyph.CHART, "$statDays hari terakhir")
    label(chart, "Rata-rata ${size(shown.sum() / statDays)} per hari", 13f, Palette.muted)
    chart.addView(BarsView(this, shown.reversed().toDoubleArray()), LinearLayout.LayoutParams(MATCH, dp(160)))
    button(chart, if (statDays == 7) "Tampilkan 31 hari" else "Tampilkan 7 hari", Palette.text) {
        statDays = if (statDays == 7) 31 else 7
        renderStats(d)
    }

    val list = card(content)
    val format = SimpleDateFormat("EEE, d MMM", Locale("id", "ID"))
    for (bytes in shown) {
        row(list, Glyph.CALENDAR, format.format(now.time), size(bytes))
        now.add(Calendar.DAY_OF_MONTH, -1)
    }
    button(content, "Atur batas data", Palette.accent, Glyph.DATA) { open(Page.LIMIT) }
}

private class Signal(val values: JSONObject, val carriers: JSONArray?)

fun MainActivity.signalPage() {
    load(key = "signal", job = { client ->
        val d = client.get(
            "mnet_sysmode", "mnet_rsrp", "mnet_rssi", "mnet_rsrq", "mnet_snr", "mnet_sinr", "mnet_wnw_pci",
            "mnet_wnw_band", "mnet_wnw_cellid", "mnet_wnw_psband", "mnet_endc_rsrp", "mnet_endc_rsrq", "mnet_endc_snr"
        )
        val ca = runCatching { client.read("mnet_get_ca_list").getJSONObject("data").getJSONArray("mnet_ca_list") }
        Signal(d, ca.getOrNull())
    }) { result ->
        val d = result.values
        val nr = d.optString("mnet_sysmode") == "nr5g"
        // rumus mengikuti halaman "RF parameters" web admin
        fun value(key: String, scale: Double, offset: Double, unit: String): String {
            val raw = d.optDouble(key, 0.0)
            return if (raw == 0.0 || raw.isNaN()) "--"
            else String.format(Locale.US, "%.1f %s", raw * scale + offset, unit)
        }
        val c = card(content)
        val raw = d.optDouble("mnet_rsrp", 0.0)
        val dbm = raw - if (nr) 157 else 141
        val part = if (raw > 0) ((dbm + 120) / 50).toFloat().coerceIn(0f, 1f) else 0f
        val color = if (part >= 0.6f) Palette.good else if (part >= 0.35f) Palette.warn else Palette.bad
        c.addView(
            RingView(this, part, color, value("mnet_rsrp", 1.0, if (nr) -157.0 else -141.0, "dBm"), "RSRP"),
            LinearLayout.LayoutParams(MATCH, dp(190))
        )
        row(c, Glyph.SIGNAL, "RSRQ", value("mnet_rsrq", 0.5, if (nr) -43.5 else -20.0, "dB"))
        row(c, Glyph.SIGNAL, "SNR", value("mnet_snr", if (nr) 0.5 else 0.2, if (nr) -23.5 else -20.2, "dB"))
        row(c, Glyph.SIGNAL, "SINR", d.optString("mnet_sinr").ifEmpty { "--" } + " dB")
        row(c, Glyph.SIGNAL, "RSSI", value("mnet_rssi", 1.0, -111.0, "dBm"))
        val cell = card(content)
        row(cell, Glyph.TOWER, "Jaringan", d.optString("mnet_sysmode").uppercase(Locale.US))
        row(cell, Glyph.TOWER, "Band", (if (nr) "N" else "B") + d.optString("mnet_wnw_band"))
        row(cell, Glyph.TOWER, "PCI", d.optString("mnet_wnw_pci").ifEmpty { "--" })
        row(cell, Glyph.TOWER, "Cell ID", d.optString("mnet_wnw_cellid").ifEmpty { "--" })
        if (d.optString("mnet_wnw_psband").isNotEmpty()) {
            row(cell, Glyph.TOWER, "Band ENDC", "N" + d.optString("mnet_wnw_psband"))
            row(cell, Glyph.SIGNAL, "RSRP ENDC", value("mnet_endc_rsrp", 1.0, -157.0, "dBm"))
            row(cell, Glyph.SIGNAL, "RSRQ ENDC", value("mnet_endc_rsrq", 0.5, -43.5, "dB"))
            row(cell, Glyph.SIGNAL, "SNR ENDC", value("mnet_endc_snr", 0.5, -23.5, "dB"))
        }
        // Carrier aggregation (gabungan band), rumus lebar pita sama dengan web
        val list = result.carriers
        if (list != null) {
            val ca = card(content)
            heading(ca, Glyph.TOWER, "Carrier aggregation")
            if (list.length() == 0) label(ca, "Tidak aktif saat ini", 13f, Palette.muted)
            for (i in 0 until list.length()) {
                val item = list.getJSONObject(i)
                val width = item.optDouble("mnet_ca_bandwidth", 0.0)
                val band = item.optString("mnet_ca_band")
                val text = if (item.optInt("mnet_ca_type") == 1) "${width.toInt()} MHz (n$band)"
                else "${if (width == 6.0) 1.4 else width / 5} MHz (B$band)"
                row(ca, Glyph.SIGNAL, "Pita ${i + 1}", text)
            }
        }
    }
}

fun MainActivity.connectionPage() {
    read("rt_internet_mode", "rt_wwan_conn_info", "rt_eth_conn_info", "rt_ethernet_state_0", cacheKey = "connection") { d ->
        val names = listOf("Status", null, "MAC", "IP", "Subnet mask", "Gateway", "DNS 1", "DNS 2",
            "IPv6", "DNS IPv6 1", "DNS IPv6 2")
        for ((title, key) in listOf("Seluler" to "rt_wwan_conn_info", "Ethernet" to "rt_eth_conn_info")) {
            val parts = d.optString(key).split(",")
            val c = card(content)
            heading(c, Glyph.INFO, title)
            names.forEachIndexed { i, name ->
                val value = parts.getOrNull(i).orEmpty()
                if (name != null && value.isNotEmpty()) row(c, Glyph.INFO, name, value)
            }
        }
        val port = d.optString("rt_ethernet_state_0").split(",").getOrNull(1).orEmpty()
        val c = card(content)
        row(c, Glyph.DATA, "Kabel LAN/WAN", when (port.lowercase(Locale.US)) {
            "enable" -> "Tersambung"
            "" -> "Tidak diketahui"
            else -> "Tidak tersambung"
        })
    }
}

fun MainActivity.settingsPage() {
    content.removeAllViews()
    val theme = card(content)
    val line = LinearLayout(this)
    line.gravity = Gravity.CENTER_VERTICAL
    val dark = prefs.getBoolean("dark", false)
    val title = label(line, if (dark) "Mode gelap" else "Mode terang", 16f, bold = true)
    title.layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
    for ((night, glyph) in listOf(false to Glyph.SUN, true to Glyph.MOON)) {
        val active = night == dark
        val b = iconButton(glyph, if (night) "Mode gelap" else "Mode terang",
            if (active) Color.WHITE else Palette.muted, if (active) Palette.accent else Palette.bg) {
            if (!active) {
                prefs.edit().putBoolean("dark", night).apply()
                recreate()
            }
        }
        val lp = LinearLayout.LayoutParams(dp(44), dp(44))
        lp.setMargins(dp(8), 0, 0, 0)
        line.addView(b, lp)
    }
    theme.addView(line)

    val c = card(content)
    button(c, "Restart router", Palette.bad, Glyph.RESTART) {
        save("Restart router sekarang? Pengaturan tidak dihapus.", { it.write("reboot") })
    }
    button(c, "Keluar", Palette.text, Glyph.LOGOUT) { logout() }

    val about = card(content)
    val logo = LinearLayout.LayoutParams(dp(64), dp(64))
    logo.gravity = Gravity.CENTER_HORIZONTAL
    logo.setMargins(0, dp(6), 0, dp(4))
    about.addView(LogoView(this), logo)
    label(about, APP_NAME, 20f, bold = true).gravity = Gravity.CENTER
    label(about, "Versi 6.3", 12f, Palette.muted).gravity = Gravity.CENTER
    label(about, "Dibuat oleh : $CREATOR\ndibantu oleh Claude", 14f).gravity = Gravity.CENTER
    button(about, "MrTakt/MeigIRA", Palette.text, Glyph.CODE) { openRepo() }
}
