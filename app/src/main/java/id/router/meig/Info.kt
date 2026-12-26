package id.router.meig

import android.widget.LinearLayout
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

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

fun MainActivity.devicesPage() {
    load({
        val hosts = it.read("router_get_hosts_info").getJSONObject("data").getJSONArray("rt_hosts_list")
        val signal = runCatching {
            it.read("wifi_get_client_rssi").getJSONObject("data").getJSONArray("wifi_rssi_list")
        }.getOrNull()
        hosts to signal
    }) { (list, signal) ->
        val rssi = HashMap<String, Int>()
        if (signal != null) for (i in 0 until signal.length()) {
            val s = signal.getJSONObject(i)
            rssi[s.optString("mac_addr").uppercase(Locale.US)] = s.optInt("rssi")
        }
        label(content, "${list.length()} perangkat terhubung", 14f, Palette.muted)
        for (i in 0 until list.length()) {
            val h = list.getJSONObject(i)
            val mac = h.optString("rt_hosts_mac")
            val name = h.optString("rt_hosts_hostname")
            val blocked = h.optString("rt_hosts_block_status") == "block"
            val c = card(content)
            heading(c, Glyph.DEVICE, name.ifEmpty { "Tanpa nama" })
            row(c, Glyph.INFO, "IP", h.optString("rt_hosts_ip"))
            row(c, Glyph.LOCK, "MAC", mac)
            val ssid = h.optString("rt_hosts_ssid")
            if (ssid.isNotEmpty()) row(c, Glyph.WIFI, "Jaringan", ssid)
            rssi[mac.uppercase(Locale.US)]?.let { row(c, Glyph.SIGNAL, "Sinyal", "$it dBm") }
            if (h.has("rt_hosts_uptime")) row(c, Glyph.CLOCK, "Terhubung", duration(h.optLong("rt_hosts_uptime")))
            val action = if (blocked) "Buka blokir" else "Blokir"
            button(c, action, if (blocked) Palette.accent else Palette.bad, if (blocked) Glyph.CHECK else Glyph.BLOCK) {
                val value = "$mac,${name.replace(",", " ")},${if (blocked) "allow" else "deny"}"
                save("$action $name? Jangan memblokir HP ini sendiri.", {
                    it.write("router_set_hosts_block_sta_params", JSONObject().put("rt_obj_value_info", value))
                }) { open(Page.DEVICES) }
            }
        }
        button(content, "Segarkan", Palette.text, Glyph.RESTART) { open(Page.DEVICES) }
    }
}

fun MainActivity.statsPage() {
    val keys = listOf("ntp_current_time", "statistics_data_used") + (0..30).map { "statistics_days_ago_$it" }
    read(*keys.toTypedArray()) { renderStats(it) }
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

fun MainActivity.signalPage() {
    read(
        "mnet_sysmode", "mnet_rsrp", "mnet_rssi", "mnet_rsrq", "mnet_snr", "mnet_sinr", "mnet_wnw_pci",
        "mnet_wnw_band", "mnet_wnw_cellid", "mnet_wnw_psband", "mnet_endc_rsrp", "mnet_endc_rsrq", "mnet_endc_snr"
    ) { d ->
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
        button(content, "Segarkan", Palette.accent, Glyph.RESTART) { open(Page.SIGNAL) }
        // Carrier aggregation (gabungan band), rumus lebar pita sama dengan web
        request({ it.read("mnet_get_ca_list").getJSONObject("data").getJSONArray("mnet_ca_list") }, failed = {}) { list ->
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
    read("rt_internet_mode", "rt_wwan_conn_info", "rt_eth_conn_info", "rt_ethernet_state_0") { d ->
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
    heading(theme, Glyph.SETTINGS, "Tampilan")
    val night = toggle(theme, "Mode gelap", prefs.getBoolean("dark", false))
    night.setOnCheckedChangeListener { _, checked ->
        prefs.edit().putBoolean("dark", checked).apply()
        recreate()
    }
    label(theme, "Warna utama", 13f, Palette.muted)
    val chosen = prefs.getInt("accent", 0)
    Palette.accentNames.forEachIndexed { i, name ->
        val selected = i == chosen
        button(theme, name, if (selected) Palette.accent else Palette.text, if (selected) Glyph.CHECK else null) {
            prefs.edit().putInt("accent", i).apply()
            recreate()
        }
    }
    val c = card(content)
    heading(c, Glyph.RESTART, "Router")
    button(c, "Restart router", Palette.bad, Glyph.RESTART) {
        save("Restart router sekarang? Pengaturan tidak dihapus.", { it.write("reboot") })
    }
    button(c, "Keluar", Palette.text, Glyph.LOGOUT) { logout() }
    val about = card(content)
    heading(about, Glyph.INFO, "Tentang $APP_NAME")
    creator(about)
}
