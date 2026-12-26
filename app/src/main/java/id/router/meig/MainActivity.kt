package id.router.meig

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

/** Kerangka aplikasi: login, navigasi, dan Beranda. */
class MainActivity : BaseActivity() {
    companion object {
        private var page = Page.HOME
    }

    private var visible = false
    private var homeBusy = false
    private var home: HomeViews? = null
    var statDays = 7

    private val refresh = Runnable { refreshHome() }

    // Waktu berjalan dihitung di HP setiap detik, disinkronkan dengan router tiap penyegaran
    private var uptimeBase = -1L
    private var connectedBase = -1L
    private var syncedAt = 0L
    private val tick = object : Runnable {
        override fun run() {
            val views = home ?: return
            val passed = (SystemClock.elapsedRealtime() - syncedAt) / 1000
            views.uptime.text = duration(if (uptimeBase < 0) -1 else uptimeBase + passed)
            views.connected.text = duration(if (connectedBase < 0) -1 else connectedBase + passed)
            handler.postDelayed(this, 1000)
        }
    }

    private class HomeViews(
        val operator: TextView, val status: TextView, val note: TextView, val usage: RingView,
        val today: TextView, val month: TextView, val down: TextView, val up: TextView,
        val connected: TextView, val uptime: TextView, val rsrp: TextView, val devices: TextView,
        val ip: TextView
    )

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
        if (router == null) showLogin() else open(page)
    }

    override fun onResume() {
        super.onResume()
        visible = true
        if (router != null && page == Page.HOME) startHome()
    }

    override fun onPause() {
        visible = false
        handler.removeCallbacks(refresh)
        handler.removeCallbacks(tick)
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        when {
            router == null || page == Page.HOME -> super.onBackPressed()
            page.inMenu -> open(Page.MENU)
            else -> open(Page.HOME)
        }
    }

    private fun showLogin() {
        screenId++
        home = null
        handler.removeCallbacksAndMessages(null)
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Palette.bg)
        scroll.isFillViewport = true
        val l = column()
        l.gravity = Gravity.CENTER_VERTICAL
        l.setPadding(dp(24), dp(24), dp(24), dp(24))
        label(l, APP_NAME, 28f, bold = true)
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
                open(Page.HOME)
            }
        }
        creator(l)
        scroll.addView(l)
        setContentView(scroll)
    }

    fun logout() {
        router = null
        page = Page.HOME
        showLogin()
    }

    /** Ganti halaman: judul, isi yang bisa digulir, dan navigasi bawah. */
    fun open(target: Page) {
        page = target
        screenId++
        home = null
        handler.removeCallbacks(refresh)
        handler.removeCallbacks(tick)
        val root = column()
        root.setBackgroundColor(Palette.bg)
        val scroll = ScrollView(this)
        val body = column()
        body.setPadding(dp(16), dp(16), dp(16), dp(8))
        val header = LinearLayout(this)
        header.gravity = Gravity.CENTER_VERTICAL
        header.setPadding(dp(4), 0, 0, dp(12))
        if (target.inMenu) {
            val back = column()
            back.setPadding(0, dp(12), dp(14), dp(12))
            back.addView(IconView(this, Glyph.BACK, Palette.text), LinearLayout.LayoutParams(dp(24), dp(24)))
            back.contentDescription = "Kembali"
            back.setOnClickListener { open(Page.MENU) }
            header.addView(back)
        }
        label(header, if (target == Page.HOME) APP_NAME else target.title, 24f, bold = true)
        body.addView(header)
        content = column()
        label(content, "Memuat...", 14f, Palette.muted)
        body.addView(content)
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        root.addView(navigation(if (target.inMenu) Page.MENU else target))
        setContentView(root)
        target.show.invoke(this)
    }

    private fun navigation(selected: Page): LinearLayout {
        val nav = LinearLayout(this)
        nav.setBackgroundColor(Palette.card)
        nav.elevation = dp(12).toFloat()
        for (item in listOf(Page.HOME, Page.DEVICES, Page.MENU, Page.SETTINGS)) {
            val active = item == selected
            val color = if (active) Palette.accent else Palette.muted
            val box = column()
            box.gravity = Gravity.CENTER
            val pill = column()
            pill.gravity = Gravity.CENTER
            if (active) pill.background = rounded((Palette.accent and 0x00FFFFFF) or 0x22000000, dp(14))
            pill.addView(IconView(this, item.glyph, color), LinearLayout.LayoutParams(dp(22), dp(22)))
            box.addView(pill, LinearLayout.LayoutParams(dp(56), dp(28)))
            label(box, item.title, 11f, color, active).gravity = Gravity.CENTER
            box.contentDescription = item.title
            box.setOnClickListener { open(item) }
            nav.addView(box, LinearLayout.LayoutParams(0, dp(64), 1f))
        }
        return nav
    }

    /** Kotak kecil yang bisa ditekan, dipakai di Beranda dan Menu. */
    private fun tile(parent: LinearLayout, target: Page, subtitle: String? = null): TextView? {
        val box = column()
        box.background = rounded(Palette.card, dp(20))
        box.setPadding(dp(14), dp(16), dp(14), dp(16))
        box.addView(IconView(this, target.glyph, Palette.accent), LinearLayout.LayoutParams(dp(28), dp(28)))
        label(box, target.title, 14f, bold = true)
        val info = subtitle?.let { label(box, it, 12f, Palette.muted) }
        box.setOnClickListener { open(target) }
        val lp = LinearLayout.LayoutParams(0, MATCH, 1f)
        lp.setMargins(dp(4), 0, dp(4), 0)
        parent.addView(box, lp)
        return info
    }

    private fun tileRow(): LinearLayout {
        val r = LinearLayout(this)
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.setMargins(-dp(4), 0, -dp(4), dp(8))
        content.addView(r, lp)
        return r
    }

    fun menuPage() {
        content.removeAllViews()
        Page.values().filter { it.inMenu }.chunked(2).forEach { pair ->
            val r = tileRow()
            pair.forEach { tile(r, it) }
            if (pair.size == 1) r.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        }
    }

    // ---------- Beranda ----------

    fun homePage() {
        content.removeAllViews()

        val top = card(content, Palette.accent)
        val operator = label(top, "Menghubungkan...", 22f, Color.WHITE, true)
        val status = label(top, "", 13f, Color.WHITE)
        val rsrp = label(top, "", 13f, Color.WHITE)
        top.setOnClickListener { open(Page.SIGNAL) }
        val note = label(content, "", 12f, Palette.warn)

        val data = card(content)
        heading(data, Glyph.DATA, "Pemakaian data")
        val usage = RingView(this, 0f, Palette.accent, "--", "Hari ini")
        data.addView(usage, LinearLayout.LayoutParams(MATCH, dp(190)))
        val today = row(data, Glyph.CALENDAR, "Hari ini", "--")
        val month = row(data, Glyph.CALENDAR, "Bulan ini", "--")
        button(data, "Lihat statistik", Palette.accent, Glyph.CHART) { open(Page.STATS) }

        val time = card(content)
        val connected = row(time, Glyph.TOWER, "Terhubung selama", "--")
        val uptime = row(time, Glyph.CLOCK, "Router aktif", "--")
        val down = row(time, Glyph.DOWN, "Unduh", "--")
        val up = row(time, Glyph.UP, "Unggah", "--")
        val ip = row(time, Glyph.INFO, "IP WAN", "--")

        val tiles = tileRow()
        val devices = tile(tiles, Page.DEVICES, "-- terhubung")!!
        tile(tiles, Page.WIFI, "Nama & password")
        tile(tiles, Page.MOBILE, "Data & roaming")

        home = HomeViews(operator, status, note, usage, today, month, down, up, connected, uptime, rsrp, devices, ip)
        uptimeBase = -1
        connectedBase = -1
        startHome()
    }

    private fun startHome() {
        handler.removeCallbacks(tick)
        handler.post(tick)
        refreshHome()
    }

    private fun refreshHome() {
        handler.removeCallbacks(refresh)
        if (home == null) return
        if (homeBusy) {
            handler.postDelayed(refresh, 1000)
            return
        }
        homeBusy = true
        val started = screenId
        request(
            { client ->
                val keys = mutableListOf(
                    "mnet_operator_name", "mnet_sysmode", "mnet_rsrp", "dialup_dial_status", "rt_internet_mode",
                    "device_uptime", "rt_wwan_conn_info", "rt_eth_conn_info", "ntp_current_time",
                    "statistics_rx_bytes_rate", "statistics_tx_bytes_rate", "statistics_mgmt_switch",
                    "statistics_limit_source", "statistics_limit_unit_source"
                )
                for (i in 0..30) keys.add("statistics_days_ago_$i")
                val data = client.get(*keys.toTypedArray())
                val hosts = client.read("router_get_hosts_info").getJSONObject("data").getJSONArray("rt_hosts_list")
                data to hosts.length()
            },
            failed = { home?.note?.text = "Menyambung ulang... $it" },
            finished = {
                homeBusy = false
                if (started == screenId && visible) handler.postDelayed(refresh, 3000)
            }
        ) { (d, count) -> showHomeData(d, count) }
    }

    private fun showHomeData(d: JSONObject, count: Int) {
        val v = home ?: return
        v.note.text = ""
        val mode = d.optString("mnet_sysmode")
        val nr = mode == "nr5g"
        v.operator.text = d.optString("mnet_operator_name").ifEmpty { "Tanpa operator" }
        val online = d.optString("dialup_dial_status") == "connected"
        val network = if (nr) "5G" else mode.uppercase(Locale.US)
        v.status.text = "${if (online) "\u25CF Terhubung" else "\u25CB Tidak terhubung"} \u00B7 $network"
        val raw = d.optDouble("mnet_rsrp", 0.0)
        v.rsrp.text = if (raw == 0.0 || raw.isNaN()) "Sinyal --"
        else String.format(Locale.US, "Sinyal %.0f dBm", raw - if (nr) 157 else 141)

        // Lama terhubung = waktu aktif router dikurangi saat koneksi dibuat
        uptimeBase = d.optLong("device_uptime", -1)
        val source = if (d.optString("rt_internet_mode") == "mobile_data") "rt_wwan_conn_info" else "rt_eth_conn_info"
        val wan = d.optString(source).split(",")
        val since = wan.getOrNull(1)?.toLongOrNull()
        connectedBase = if (wan[0] == "connected" && since != null) uptimeBase - since else -1
        syncedAt = SystemClock.elapsedRealtime()
        v.ip.text = wan.getOrNull(3).orEmpty().ifEmpty { "--" }

        v.down.text = size(d.optDouble("statistics_rx_bytes_rate", 0.0)) + "/s"
        v.up.text = size(d.optDouble("statistics_tx_bytes_rate", 0.0)) + "/s"
        v.devices.text = "$count terhubung"

        val days = DoubleArray(31) { d.optDouble("statistics_days_ago_$it", 0.0) }
        val month = days.take(routerDate(d).get(Calendar.DAY_OF_MONTH)).sum()
        v.today.text = size(days[0])
        v.month.text = size(month)
        val limit = limitBytes(d)
        if (d.optString("statistics_mgmt_switch") == "on" && limit > 0) {
            val used = (month / limit).toFloat()
            val color = if (used >= 0.9f) Palette.bad else if (used >= 0.7f) Palette.warn else Palette.accent
            v.usage.update(used, color, size(month), "dari ${size(limit)}")
        } else {
            val highest = days.take(7).maxOrNull() ?: 0.0
            val part = if (highest > 0) (days[0] / highest).toFloat() else 0f
            v.usage.update(part, Palette.accent, size(days[0]), "Hari ini")
        }
    }
}
