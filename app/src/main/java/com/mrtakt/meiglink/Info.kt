package com.mrtakt.meiglink

import android.widget.ImageView
import android.graphics.Color
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.Space
import org.json.JSONArray
import org.json.JSONObject
import java.net.DatagramSocket
import java.net.InetAddress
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

private data class Device(
    val mac: String, val name: String, val ip: String, val ssid: String,
    val rssi: Int?, val uptime: Long?, val blocked: Boolean,
    val wired: Boolean = false, val self: Boolean = false, val away: Boolean = false
)

private class Devices(val list: List<Device>)

private class Seen(val device: Device, val at: Long)

/** Alamat IP HP ini pada jaringan router (tanpa mengirim data apa pun). */
private fun ownAddress(host: String): String? = runCatching {
    DatagramSocket().use {
        it.connect(InetAddress.getByName(host.substringBefore(':')), 80)
        it.localAddress.hostAddress
    }
}.getOrNull()

/** Gabungan daftar perangkat router, data sinyal Wi-Fi, dan aturan blokir. */
private fun readDevices(client: RouterClient): Devices {
    fun hostList() = client.read("router_get_hosts_info").getJSONObject("data").getJSONArray("rt_hosts_list")
    var hosts = hostList()
    if (hosts.length() == 0) hosts = hostList() // router kadang sempat mengirim daftar kosong

    val rssi = HashMap<String, Int>()
    val radio = HashSet<String>() // yang jelas tersambung lewat Wi-Fi
    runCatching {
        val list = client.read("wifi_get_client_rssi").getJSONObject("data").getJSONArray("wifi_rssi_list")
        for (i in 0 until list.length()) {
            val item = list.getJSONObject(i)
            val key = item.optString("mac_addr").uppercase(Locale.US)
            rssi[key] = item.optInt("rssi")
            if (item.optString("wifi_band").isNotEmpty()) radio.add(key)
        }
    }
    // status blokir diambil dari aturan Kontrol akses; status di daftar perangkat bisa tertinggal
    val rules = runCatching { client.rules().filter { it.size >= 4 && it[3] == "block" } }.getOrNull()
    val blocked = rules?.associateBy { it[1].uppercase(Locale.US) }
    val own = ownAddress(client.host)

    val list = (0 until hosts.length()).map { i ->
        val h = hosts.getJSONObject(i)
        val mac = h.optString("rt_hosts_mac")
        val key = mac.uppercase(Locale.US)
        val wired = h.optString("rt_hosts_type") == "eth"
        val ip = h.optString("rt_hosts_ip")
        Device(
            mac, h.optString("rt_hosts_hostname"), ip, h.optString("rt_hosts_ssid"),
            if (wired) null else rssi[key], if (h.has("rt_hosts_uptime")) h.optLong("rt_hosts_uptime") else null,
            blocked?.containsKey(key) ?: (h.optString("rt_hosts_block_status") == "block"),
            wired, ip.isNotEmpty() && ip == own
        )
    }.toMutableList()

    val listed = list.map { it.mac.uppercase(Locale.US) }.toMutableSet()
    // tersambung ke Wi-Fi tetapi belum muncul di daftar router
    for (key in radio) if (listed.add(key)) {
        list.add(Device(key, "", "", "", rssi[key], null, blocked?.containsKey(key) == true))
    }
    // terblokir dan tidak tersambung: tetap ditampilkan agar bisa dibuka
    for (rule in blocked.orEmpty().values) if (listed.add(rule[1].uppercase(Locale.US))) {
        val name = rule[2].replace("&#39;", ",").replace("&amp;", "&")
        list.add(Device(rule[1], name, "", "", null, null, true, away = true))
    }
    return Devices(list)
}

/** Perangkat yang hilang sesaat tetap ditampilkan 45 detik agar daftar tidak berkedip. */
@Suppress("UNCHECKED_CAST")
private fun keepRecent(result: Devices): List<Device> {
    val seen = BaseActivity.cache.getOrPut("seen") { HashMap<String, Seen>() } as HashMap<String, Seen>
    val now = SystemClock.elapsedRealtime()
    for (d in result.list) seen[d.mac.uppercase(Locale.US)] = Seen(d, now)
    val present = result.list.map { it.mac.uppercase(Locale.US) }.toSet()
    seen.entries.removeAll { now - it.value.at > 45000 }
    val gone = seen.filterKeys { it !in present }.values
        .filter { !it.device.blocked }.map { it.device.copy(away = true, rssi = null) }
    // HP ini selalu paling atas
    return (result.list + gone).sortedWith(compareBy<Device>({ !it.self }, { it.away }, { it.name.lowercase(Locale.US) }))
}

private fun MainActivity.renderDevices(result: Devices) {
    val list = keepRecent(result)
    val online = list.count { !it.away }
    label(content, "$online perangkat tersambung. Tekan kartu untuk detail dan ganti nama.", 13f, Palette.muted)
    var line = LinearLayout(this)
    list.forEachIndexed { i, device ->
        if (i % 2 == 0) {
            line = LinearLayout(this)
            content.addView(line, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        deviceTile(line, device)
    }
    if (list.size % 2 == 1) line.addView(Space(this), LinearLayout.LayoutParams(0, MATCH, 1f))
    if (list.none { it.self }) label(content, "HP ini belum dikenali di daftar.", 12f, Palette.muted)
}

fun MainActivity.devicesPage() {
    load(key = "devices", job = ::readDevices) { renderDevices(it) }
}

/** Penyegaran berkala tanpa animasi; kegagalan diabaikan. */
fun MainActivity.refreshDevices() {
    request(::readDevices, failed = {}, silent = true) {
        BaseActivity.cache["devices"] = it
        content.removeAllViews()
        renderDevices(it)
    }
}

private fun MainActivity.deviceTile(parent: LinearLayout, d: Device) {
    val name = nickname(d.mac).ifEmpty { d.name.ifEmpty { "Tanpa nama" } }
    val state = if (d.blocked) Palette.bad else Palette.accent

    val box = column()
    box.background = surface(dp(22))
    box.setPadding(dp(14), dp(14), dp(12), dp(12))

    val top = LinearLayout(this)
    top.gravity = Gravity.CENTER_VERTICAL
    chip(top, Glyph.DEVICE, state)
    top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
    val color = if (d.blocked) Palette.accent else Palette.bad
    val action = if (d.blocked) "Buka blokir" else "Blokir"
    // HP yang sedang dipakai tidak bisa diblokir agar tidak terkunci sendiri
    if (!d.self) {
        val block = iconButton(if (d.blocked) Glyph.CHECK else Glyph.BLOCK, "$action $name", color, soft(color)) {
            save("$action $name?", { it.setBlocked(d.mac, d.name, !d.blocked) }) {
                BaseActivity.cache.remove("seen")
                open(Page.DEVICES)
            }
        }
        top.addView(block, LinearLayout.LayoutParams(dp(40), dp(40)))
    } else {
        label(top, "Perangkat ini", 11f, Palette.accent, true)
    }
    // tinggi tetap agar kartu dengan dan tanpa tombol blokir sejajar
    box.addView(top, LinearLayout.LayoutParams(MATCH, dp(40)))

    val title = label(box, name, 14f, bold = true)
    title.setSingleLine(true)
    title.ellipsize = TextUtils.TruncateAt.END
    label(box, d.ip.ifEmpty { d.mac }, 12f, Palette.muted)
    val info = when {
        d.blocked -> "Diblokir"
        d.away -> "Baru saja terputus"
        d.wired -> "Kabel LAN"
        else -> d.rssi?.let { "Wi-Fi $it dBm" } ?: "Tersambung"
    }
    label(box, info, 12f, if (d.away) Palette.muted else state, true)

    if (d.self) box.background = surface(dp(22), soft(Palette.accent), Palette.cardEnd)

    pressable(box) {
        val lines = mutableListOf("MAC: ${d.mac}")
        if (d.ip.isNotEmpty()) lines.add(0, "IP: ${d.ip}")
        if (d.ssid.isNotEmpty()) lines.add("Jaringan: ${d.ssid}")
        d.rssi?.let { lines.add("Sinyal: $it dBm") }
        d.uptime?.let { lines.add("Terhubung: ${duration(it)}") }
        if (d.name.isNotEmpty() && d.name != name) lines.add(0, "Nama asli: ${d.name}")
        popup(Glyph.DEVICE, state, name, lines.joinToString("\n"), "Ganti nama") {
            renameDevice(d.mac, nickname(d.mac)) { open(Page.DEVICES) }
        }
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
    val about = card(content)
    val logo = LinearLayout.LayoutParams(dp(72), dp(72))
    logo.gravity = Gravity.CENTER_HORIZONTAL
    about.addView(LogoView(this), logo)
    label(about, APP_NAME, 22f, bold = true).gravity = Gravity.CENTER
    label(about, "Aplikasi pemantauan dan pengelolaan router", 13f, Palette.muted).gravity = Gravity.CENTER
    label(about, "Versi $installedVersion", 12f, Palette.muted).gravity = Gravity.CENTER
    button(about, "Periksa Pembaruan", Palette.accent, Glyph.DOWN) { checkUpdate(manual = true) }

    val device = card(content)
    heading(device, Glyph.TOWER, "Perangkat yang Didukung")
    routerPhoto(device, 160)
    label(device, "MeiG SRT838CX merupakan perangkat CPE 5G dari layanan Internet Rakyat yang " +
        "meneruskan jaringan seluler ke Wi-Fi dan jaringan kabel.", 14f)
    row(device, Glyph.WIFI, "Alamat admin", "192.168.1.1")
    label(device, ONLY_FOR, 12f, Palette.muted)

    changelogCard()

    val maker = card(content)
    heading(maker, Glyph.CODE, "Pengembang")
    label(maker, "Dikembangkan oleh $CREATOR dengan bantuan Claude.", 14f)
    label(maker, "Temukan kendala atau memiliki usulan fitur? Sampaikan melalui GitHub Issues.", 13f, Palette.muted)
    button(maker, "Laporkan Bug atau Usulkan Fitur", Palette.accent, Glyph.INFO) {
        openLink("$GITHUB_URL/issues/new/choose")
    }
    button(maker, "Repositori GitHub", Palette.text, Glyph.CODE) { openRepo() }
    socialRow(maker)
}

// Isi dengan tautan profil. Yang dikosongkan tidak ditampilkan.
private const val FACEBOOK_URL = "https://www.facebook.com/yukisubagja"
private const val INSTAGRAM_URL = "https://www.instagram.com/yuki21_"
private const val GITHUB_PROFILE_URL = "https://github.com/MrTakt"

private fun MainActivity.socialRow(parent: LinearLayout) {
    val links = listOf(
        Triple("Facebook", R.drawable.ic_facebook, FACEBOOK_URL),
        Triple("Instagram", R.drawable.ic_instagram, INSTAGRAM_URL),
        Triple("GitHub", R.drawable.ic_github, GITHUB_PROFILE_URL)
    ).filter { it.third.isNotEmpty() }
    if (links.isEmpty()) return
    val line = LinearLayout(this)
    line.gravity = Gravity.CENTER_HORIZONTAL // CENTER membuat ikon turun dan terpotong
    for ((name, icon, url) in links) {
        val view = ImageView(this)
        view.setImageResource(icon)
        view.setColorFilter(Palette.text) // ikut tema dan mode gelap/terang
        view.setPadding(dp(12), dp(12), dp(12), dp(12))
        view.background = rounded(Palette.bg, dp(24))
        view.contentDescription = name
        view.setOnClickListener { openLink(url) }
        val size = LinearLayout.LayoutParams(dp(48), dp(48))
        size.setMargins(dp(8), dp(12), dp(8), 0)
        line.addView(view, size)
    }
    parent.addView(line, LinearLayout.LayoutParams(MATCH, WRAP))
}
