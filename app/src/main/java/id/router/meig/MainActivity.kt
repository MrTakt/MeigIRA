package id.router.meig

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ImageSpan
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.Executors

private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT

class MainActivity : Activity() {
    companion object {
        private var router: RouterClient? = null // tetap masuk saat tema diganti
        private var tab = 0
    }

    private val io = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = Runnable { loadHome() }
    private lateinit var content: LinearLayout
    private var page = 0 // mencegah hasil lama tampil di halaman baru
    private var statDays = 7
    private var homeBusy = false
    private var visible = false

    private val prefs by lazy { getPreferences(Context.MODE_PRIVATE) }

    /** Jalankan permintaan router di thread latar, lalu tampilkan hasilnya. */
    private fun <T> request(
        job: (RouterClient) -> T, client: RouterClient? = router,
        finished: () -> Unit = {}, done: (T) -> Unit
    ) {
        val target = client ?: return
        val started = page
        io.execute {
            try {
                val result = job(target)
                runOnUiThread {
                    finished()
                    if (started == page && !isFinishing) {
                        try {
                            done(result)
                        } catch (e: Exception) {
                            toast(e.message)
                        }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    finished()
                    if (started == page && !isFinishing) toast(e.message)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val dark = prefs.getBoolean("dark", false)
        setTheme(
            if (dark) android.R.style.Theme_DeviceDefault_NoActionBar
            else android.R.style.Theme_DeviceDefault_Light_NoActionBar
        )
        Palette.apply(dark, prefs.getInt("accent", 0))
        super.onCreate(savedInstanceState)
        window.statusBarColor = Palette.bg
        window.navigationBarColor = Palette.card
        var flags = 0
        if (!dark) {
            flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            if (Build.VERSION.SDK_INT >= 26) flags = flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        window.decorView.systemUiVisibility = flags
        when {
            router == null -> showLogin()
            tab == 4 -> showSettings()
            else -> showHome()
        }
    }

    override fun onResume() {
        super.onResume()
        visible = true
        if (router != null && tab == 0) loadHome()
    }

    override fun onPause() {
        visible = false
        handler.removeCallbacks(refresh)
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacks(refresh)
        io.shutdown()
        super.onDestroy()
    }

    // ---------- Komponen ----------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun card(parent: LinearLayout): LinearLayout {
        val c = column()
        c.background = rounded(Palette.card, dp(20))
        c.setPadding(dp(18), dp(14), dp(18), dp(14))
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.setMargins(0, 0, 0, dp(12))
        parent.addView(c, lp)
        return c
    }

    private fun label(
        parent: LinearLayout, value: String, size: Float, color: Int = Palette.text, bold: Boolean = false
    ): TextView {
        val t = TextView(this)
        t.text = value
        t.textSize = size
        t.setTextColor(color)
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        t.setPadding(0, dp(3), 0, dp(3))
        parent.addView(t)
        return t
    }

    private fun icon(parent: LinearLayout, glyph: Glyph) {
        val lp = LinearLayout.LayoutParams(dp(20), dp(20))
        lp.setMargins(0, 0, dp(12), 0)
        parent.addView(IconView(this, glyph, Palette.accent), lp)
    }

    private fun heading(parent: LinearLayout, glyph: Glyph, value: String) {
        val h = LinearLayout(this)
        h.gravity = Gravity.CENTER_VERTICAL
        icon(h, glyph)
        label(h, value, 18f, bold = true)
        parent.addView(h)
    }

    private fun row(parent: LinearLayout, glyph: Glyph, name: String, value: String) {
        val r = LinearLayout(this)
        r.setPadding(0, dp(6), 0, dp(6))
        r.gravity = Gravity.CENTER_VERTICAL
        icon(r, glyph)
        val left = TextView(this)
        left.text = name
        left.setTextColor(Palette.muted)
        r.addView(left, LinearLayout.LayoutParams(0, WRAP, 1f))
        val right = TextView(this)
        right.text = value
        right.setTextColor(Palette.text)
        r.addView(right)
        parent.addView(r)
    }

    private fun input(parent: LinearLayout, name: String, value: String, secret: Boolean = false): EditText {
        label(parent, name, 13f, Palette.muted)
        val e = EditText(this)
        e.setSingleLine(true)
        e.inputType = InputType.TYPE_CLASS_TEXT or
            if (secret) InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        e.setText(value)
        e.setTextColor(Palette.text)
        e.background = rounded(Palette.bg, dp(12))
        e.setPadding(dp(14), dp(12), dp(14), dp(12))
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.setMargins(0, dp(2), 0, dp(10))
        parent.addView(e, lp)
        return e
    }

    private fun button(
        parent: LinearLayout, name: String, color: Int, glyph: Glyph? = null, click: () -> Unit
    ): Button {
        val filled = color == Palette.accent
        val textColor = if (filled) Color.WHITE else color
        val b = Button(this)
        b.isAllCaps = false
        b.setTextColor(textColor)
        b.text = if (glyph == null) name else withIcon(name, glyph, textColor)
        b.background = rounded(if (filled) color else Palette.bg, dp(14))
        b.stateListAnimator = null
        b.setOnClickListener { click() }
        val lp = LinearLayout.LayoutParams(MATCH, dp(48))
        lp.setMargins(0, dp(6), 0, dp(6))
        parent.addView(b, lp)
        return b
    }

    private fun withIcon(name: String, glyph: Glyph, color: Int): SpannableString {
        val drawable = BitmapDrawable(resources, IconView.bitmap(glyph, color, dp(18)))
        drawable.setBounds(0, 0, dp(18), dp(18))
        return SpannableString("    $name").apply {
            setSpan(ImageSpan(drawable), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun toast(message: String?) {
        Toast.makeText(this, message ?: "Terjadi kesalahan", Toast.LENGTH_LONG).show()
    }

    private fun confirm(message: String, yes: () -> Unit) {
        AlertDialog.Builder(this).setMessage(message)
            .setPositiveButton("Ya") { _, _ -> yes() }
            .setNegativeButton("Batal", null)
            .show()
    }

    // ---------- Halaman ----------

    private fun showLogin() {
        page++
        handler.removeCallbacks(refresh)
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Palette.bg)
        scroll.isFillViewport = true
        val l = column()
        l.gravity = Gravity.CENTER_VERTICAL
        l.setPadding(dp(24), dp(24), dp(24), dp(24))
        label(l, "Router MeiG", 28f, bold = true)
        label(l, "Masuk ke admin router", 15f, Palette.muted)
        val c = card(l)
        val host = input(c, "Alamat router", prefs.getString("host", null) ?: "192.168.1.1")
        val user = input(c, "Username", prefs.getString("user", null) ?: "admin")
        val pass = input(c, "Password", "", secret = true)
        button(c, "Masuk", Palette.accent) {
            val h = host.text.toString().trim()
            val u = user.text.toString().trim()
            val client = RouterClient(h, u, pass.text.toString())
            prefs.edit().putString("host", h).putString("user", u).apply()
            request({ it.login() }, client) {
                router = client
                showHome()
            }
        }
        scroll.addView(l)
        setContentView(scroll)
    }

    /** Kerangka halaman: judul, isi yang bisa digulir, dan navigasi bawah. */
    private fun frame(selected: Int, title: String) {
        page++
        tab = selected
        handler.removeCallbacks(refresh)
        val root = column()
        root.setBackgroundColor(Palette.bg)
        val scroll = ScrollView(this)
        val body = column()
        body.setPadding(dp(16), dp(18), dp(16), dp(8))
        label(body, title, 26f, bold = true).setPadding(dp(4), 0, 0, dp(14))
        content = column()
        label(content, "Memuat...", 14f, Palette.muted)
        body.addView(content)
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))

        val nav = LinearLayout(this)
        nav.setBackgroundColor(Palette.card)
        nav.elevation = dp(12).toFloat()
        val menu = listOf<Triple<String, Glyph, () -> Unit>>(
            Triple("Beranda", Glyph.HOME) { showHome() },
            Triple("Statistik", Glyph.CHART) { showStats() },
            Triple("Perangkat", Glyph.DEVICE) { showDevices() },
            Triple("Wi-Fi", Glyph.WIFI) { showWifi() },
            Triple("Atur", Glyph.SETTINGS) { showSettings() }
        )
        menu.forEachIndexed { i, (name, glyph, go) ->
            val active = i == selected
            val color = if (active) Palette.accent else Palette.muted
            val item = column()
            item.gravity = Gravity.CENTER
            val pill = column()
            pill.gravity = Gravity.CENTER
            if (active) pill.background = rounded((Palette.accent and 0x00FFFFFF) or 0x22000000, dp(14))
            pill.addView(IconView(this, glyph, color), LinearLayout.LayoutParams(dp(22), dp(22)))
            item.addView(pill, LinearLayout.LayoutParams(dp(52), dp(28)))
            label(item, name, 11f, color, active).gravity = Gravity.CENTER
            item.contentDescription = name
            item.setOnClickListener { go() }
            nav.addView(item, LinearLayout.LayoutParams(0, dp(64), 1f))
        }
        root.addView(nav)
        setContentView(root)
    }

    private fun size(bytes: Double): String {
        val units = listOf("B", "KB", "MB", "GB", "TB")
        var value = bytes
        var i = 0
        while (value >= 1024 && i < units.lastIndex) {
            value /= 1024
            i++
        }
        return String.format(Locale.US, "%.1f %s", value, units[i])
    }

    /** Rumus konversi nilai mentah mengikuti halaman "RF parameters" web admin. */
    private fun ring(
        parent: LinearLayout, raw: Double, scale: Double, offset: Double,
        min: Double, max: Double, unit: String, name: String, height: Int
    ) {
        val known = raw != 0.0 && !raw.isNaN()
        val v = raw * scale + offset
        val ratio = if (known) ((v - min) / (max - min)).toFloat().coerceIn(0f, 1f) else 0f
        val color = when {
            ratio >= 0.6f -> Palette.good
            ratio >= 0.35f -> Palette.warn
            else -> Palette.bad
        }
        val value = if (known) String.format(Locale.US, "%.0f %s", v, unit) else "--"
        val width = if (parent.orientation == LinearLayout.VERTICAL) MATCH else 0
        parent.addView(RingView(this, ratio, color, value, name), LinearLayout.LayoutParams(width, dp(height), 1f))
    }

    private fun showHome() {
        frame(0, "Beranda")
        loadHome()
    }

    private fun loadHome() {
        handler.removeCallbacks(refresh)
        if (homeBusy) {
            handler.postDelayed(refresh, 1000)
            return
        }
        homeBusy = true
        val started = page
        val finished = {
            homeBusy = false
            // diperbarui otomatis tiap 5 detik selama halaman Beranda terlihat
            if (started == page && visible) handler.postDelayed(refresh, 5000)
        }
        request({
            it.get(
                "mnet_operator_name", "mnet_sysmode", "dialup_dial_status",
                "mnet_rsrp", "mnet_rsrq", "mnet_snr", "mnet_wnw_band", "mnet_wnw_pci", "rt_wwan_conn_info",
                "statistics_rx_bytes_rate", "statistics_tx_bytes_rate", "statistics_data_used", "device_uptime"
            )
        }, finished = finished        ) { d ->
            val mode = d.optString("mnet_sysmode")
            val nr = mode == "nr5g"
            val connected = d.optString("dialup_dial_status") == "connected"
            val up = d.optLong("device_uptime")
            content.removeAllViews()

            val main = card(content)
            label(main, d.optString("mnet_operator_name"), 20f, bold = true)
            val status = if (connected) "\u25CF Terhubung" else "\u25CF Tidak terhubung"
            val network = if (nr) "5G" else mode.uppercase(Locale.US)
            label(main, "$status \u00B7 $network", 13f, if (connected) Palette.good else Palette.bad)
            ring(main, d.optDouble("mnet_rsrp", 0.0), 1.0, if (nr) -157.0 else -141.0,
                -120.0, -70.0, "dBm", "RSRP", 190)
            val small = LinearLayout(this)
            ring(small, d.optDouble("mnet_snr", 0.0), if (nr) 0.5 else 0.2, if (nr) -23.5 else -20.2,
                -5.0, 25.0, "dB", "SNR", 120)
            ring(small, d.optDouble("mnet_rsrq", 0.0), 0.5, if (nr) -43.5 else -20.0,
                -20.0, -5.0, "dB", "RSRQ", 120)
            main.addView(small)

            val speed = card(content)
            row(speed, Glyph.DOWN, "Unduh", size(d.optDouble("statistics_rx_bytes_rate", 0.0)) + "/s")
            row(speed, Glyph.UP, "Unggah", size(d.optDouble("statistics_tx_bytes_rate", 0.0)) + "/s")
            row(speed, Glyph.DATA, "Data terpakai", size(d.optDouble("statistics_data_used", 0.0)))

            val info = card(content)
            row(info, Glyph.TOWER, "Band", (if (nr) "N" else "B") + d.optString("mnet_wnw_band"))
            row(info, Glyph.SIGNAL, "PCI", d.optString("mnet_wnw_pci"))
            val ip = d.optString("rt_wwan_conn_info").split(",").getOrNull(3).orEmpty()
            row(info, Glyph.SIGNAL, "IP WAN", ip.ifEmpty { "--" })
            row(info, Glyph.CLOCK, "Aktif", "${up / 86400} hari ${up % 86400 / 3600} jam ${up % 3600 / 60} menit")
        }
    }

    private fun showStats() {
        frame(1, "Statistik")
        // statistics_days_ago_0 = hari ini, sama seperti halaman statistik web admin
        val keys = listOf("ntp_current_time", "statistics_data_used") +
            (0..30).map { "statistics_days_ago_$it" }
        request({ it.get(*keys.toTypedArray()) }) { renderStats(it) }
    }

    private fun renderStats(d: JSONObject) {
        content.removeAllViews()
        val days = DoubleArray(31) { d.optDouble("statistics_days_ago_$it", 0.0) }

        val now = Calendar.getInstance()
        // pakai tanggal router bila tersedia
        runCatching {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(d.optString("ntp_current_time"))
        }.getOrNull()?.let { now.time = it }

        val month = days.take(now.get(Calendar.DAY_OF_MONTH)).sum()
        val week = days.take(7).sum()
        val shown = days.take(statDays)

        val summary = card(content)
        label(summary, "Hari ini", 13f, Palette.muted)
        label(summary, size(days[0]), 32f, bold = true)
        row(summary, Glyph.CALENDAR, "7 hari terakhir", size(week))
        row(summary, Glyph.CALENDAR, "Bulan ini", size(month))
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
        button(content, "Segarkan", Palette.text) { showStats() }
    }

    private fun showDevices() {
        frame(2, "Perangkat")
        request({ it.hosts() }) { list ->
            content.removeAllViews()
            label(content, "${list.length()} perangkat", 14f, Palette.muted)
            for (i in 0 until list.length()) {
                val h = list.getJSONObject(i)
                val mac = h.optString("rt_hosts_mac")
                val name = h.optString("rt_hosts_hostname")
                val blocked = h.optString("rt_hosts_block_status") == "block"
                val c = card(content)
                heading(c, Glyph.DEVICE, name.ifEmpty { "Tanpa nama" })
                label(c, "${h.optString("rt_hosts_ip")}  \u00B7  $mac", 13f, Palette.muted)
                if (blocked) label(c, "Diblokir", 13f, Palette.bad, true)
                button(
                    c, if (blocked) "Buka blokir" else "Blokir",
                    if (blocked) Palette.accent else Palette.bad,
                    if (blocked) Glyph.CHECK else Glyph.BLOCK
                ) {
                    val action = if (blocked) "Buka blokir" else "Blokir"
                    confirm("$action $name? Jangan memblokir HP ini sendiri.") {
                        request({ it.setBlocked(mac, name, !blocked) }) { showDevices() }
                    }
                }
            }
            button(content, "Segarkan", Palette.text) { showDevices() }
        }
    }

    private fun showWifi() {
        frame(3, "Wi-Fi")
        val fields = listOf("wifi_state_", "wifi_ssid_", "wifi_security_", "xmg_wifi_psk_",
            "wifi_broadcast_ssid_", "wifi_max_client_")
        val keys = (0..1).flatMap { i -> fields.map { it + i } }
        request({ it.get(*keys.toTypedArray()) }) { d ->
            content.removeAllViews()
            wifiForm(d, 1, "2.4 GHz")
            wifiForm(d, 0, "5 GHz")
        }
    }

    private fun wifiForm(d: JSONObject, i: Int, title: String) {
        val c = card(content)
        heading(c, Glyph.WIFI, title)
        val on = Switch(this)
        on.text = "Aktif"
        on.setTextColor(Palette.text)
        on.isChecked = d.optString("wifi_state_$i") == "ap_enable"
        c.addView(on)
        val hidden = Switch(this)
        hidden.text = "Sembunyikan nama Wi-Fi"
        hidden.setTextColor(Palette.text)
        hidden.isChecked = d.optString("wifi_broadcast_ssid_$i") == "hidden"
        c.addView(hidden)
        val ssid = input(c, "Nama Wi-Fi", d.optString("wifi_ssid_$i"))
        val psk = input(c, "Password Wi-Fi", d.optString("wifi_psk_$i"), secret = true)
        button(c, "Simpan $title", Palette.accent, Glyph.CHECK) {
            val name = ssid.text.toString().trim()
            val key = psk.text.toString()
            val security = d.optString("wifi_security_$i")
            when {
                name.isEmpty() || name.length > 32 -> toast("Nama Wi-Fi harus 1-32 karakter")
                name == d.optString("wifi_ssid_${1 - i}") -> toast("Nama 2.4 dan 5 GHz harus berbeda")
                security != "open" && key.length !in 8..63 -> toast("Password harus 8-63 karakter")
                else -> confirm("Simpan? Sambungan Wi-Fi bisa terputus sebentar.") {
                    val settings = JSONObject()
                        .put("wifi_state_$i", if (on.isChecked) "ap_enable" else "ap_disable")
                        .put("wifi_ssid_$i", name)
                        .put("wifi_security_$i", security)
                        .put("wifi_psk_$i", key)
                        .put("wifi_broadcast_ssid_$i", if (hidden.isChecked) "hidden" else "visible")
                        .put("wifi_max_client_$i", d.optString("wifi_max_client_$i"))
                    request({ it.saveWifi(settings) }) {
                        toast("Tersimpan. Sambungkan ulang Wi-Fi bila terputus.")
                    }
                }
            }
        }
    }

    private fun showSettings() {
        frame(4, "Pengaturan")
        buildSettings()
        request({ it.get("dialup_dataswitch", "dialup_roamswitch") }) { d ->
            val dataOn = d.optString("dialup_dataswitch") == "on"
            val roamOn = d.optString("dialup_roamswitch") == "on"
            val holder = column()
            content.addView(holder, 0)
            val box = card(holder)
            row(box, Glyph.DATA, "Data seluler", if (dataOn) "Aktif" else "Mati")
            button(box, if (dataOn) "Matikan data seluler" else "Nyalakan data seluler", Palette.text) {
                confirm(if (dataOn) "Internet akan terputus. Lanjutkan?" else "Nyalakan data seluler?") {
                    request({ it.setMobileData(!dataOn) }) { showSettings() }
                }
            }
            row(box, Glyph.TOWER, "Roaming data", if (roamOn) "Aktif" else "Mati")
            button(box, if (roamOn) "Matikan roaming" else "Nyalakan roaming", Palette.text) {
                confirm(if (roamOn) "Matikan roaming data?" else "Roaming bisa dikenai biaya. Lanjutkan?") {
                    request({ it.setRoaming(!roamOn) }) { showSettings() }
                }
            }
        }
    }

    /** Bagian yang tetap tampil walau router tidak menjawab: tema, restart, keluar. */
    private fun buildSettings() {
        content.removeAllViews()
        val theme = card(content)
        heading(theme, Glyph.SETTINGS, "Tampilan")
        val night = Switch(this)
        night.text = "Mode gelap"
        night.setTextColor(Palette.text)
        night.isChecked = prefs.getBoolean("dark", false)
        night.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean("dark", checked).apply()
            recreate()
        }
        theme.addView(night)
        label(theme, "Warna utama", 13f, Palette.muted)
        val chosen = prefs.getInt("accent", 0)
        Palette.accentNames.forEachIndexed { i, name ->
            val selected = i == chosen
            button(theme, name, if (selected) Palette.accent else Palette.text, if (selected) Glyph.CHECK else null) {
                prefs.edit().putInt("accent", i).apply()
                recreate()
            }
        }

        val r = card(content)
        button(r, "Restart router", Palette.bad, Glyph.RESTART) {
            confirm("Restart router sekarang?") {
                request({ it.reboot() }) { toast("Router sedang restart, tunggu sekitar 1-2 menit") }
            }
        }
        button(r, "Keluar", Palette.text, Glyph.LOGOUT) {
            router = null
            tab = 0
            showLogin()
        }
    }
}
