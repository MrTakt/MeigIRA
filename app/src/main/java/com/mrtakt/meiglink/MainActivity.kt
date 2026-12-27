package com.mrtakt.meiglink

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.Button
import android.widget.CheckBox
import android.widget.ProgressBar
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
        private var offline = false
    }

    private var visible = false
    private var homeBusy = false
    private var home: HomeViews? = null
    var statDays = 7
    private var banner: View? = null
    private var spinning: ObjectAnimator? = null
    private var refreshIcon: View? = null
    private var pinging = false

    // memeriksa sambungan di halaman yang tidak menyegarkan sendiri
    private val heartbeat = object : Runnable {
        override fun run() {
            if (router != null && page != Page.HOME && !pinging) {
                pinging = true
                request({ it.get("device_uptime") }, failed = {}, finished = { pinging = false }, silent = true) {}
            }
            handler.postDelayed(this, 4000)
        }
    }

    override fun busy(active: Boolean) {
        spinning?.cancel()
        spinning = null
        val icon = refreshIcon ?: return
        icon.rotation = 0f
        if (active) {
            spinning = ObjectAnimator.ofFloat(icon, "rotation", 0f, 360f).apply {
                duration = 800
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                start()
            }
        }
    }

    override fun online(connected: Boolean) {
        if (connected != offline) return
        offline = !connected
        showBanner()
        // setelah tersambung kembali, segarkan halaman baca saja (formulir tidak diusik)
        if (connected && page in listOf(Page.DEVICES, Page.SIGNAL, Page.CONNECTION, Page.STATS, Page.DEVICE_INFO)) {
            open(page)
        }
    }

    private fun showBanner() {
        val view = banner ?: return
        view.visibility = if (offline) View.VISIBLE else View.GONE
        if (offline) {
            view.translationY = dp(40).toFloat()
            view.alpha = 0f
            view.animate().translationY(0f).alpha(1f).setStartDelay(0).setDuration(250).start()
        }
    }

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

    private class SignalCell(val value: TextView, val bar: ProgressBar)

    private class HomeViews(
        val operator: TextView, val status: TextView, val note: TextView, val usage: RingView,
        val today: TextView, val month: TextView, val limit: TextView, val down: TextView, val up: TextView,
        val connected: TextView, val uptime: TextView, val signal: List<SignalCell>, val devices: TextView,
        val ip: TextView, val loading: View, val cpu: RingView, val ram: RingView
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        val dark = prefs.getBoolean("dark", false)
        setTheme(
            if (dark) android.R.style.Theme_DeviceDefault_NoActionBar
            else android.R.style.Theme_DeviceDefault_Light_NoActionBar
        )
        Palette.apply(dark)
        super.onCreate(savedInstanceState)
        window.statusBarColor = Palette.bg
        window.navigationBarColor = Palette.card
        var flags = 0
        if (!dark) {
            flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            if (Build.VERSION.SDK_INT >= 26) flags = flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        window.decorView.systemUiVisibility = flags
        if (router == null) showLogin(savedInstanceState == null) else open(page)
    }

    override fun onResume() {
        super.onResume()
        visible = true
        handler.removeCallbacks(heartbeat)
        handler.post(heartbeat)
        if (router != null && page == Page.HOME) startHome()
    }

    override fun onPause() {
        visible = false
        handler.removeCallbacks(heartbeat)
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

    private fun showLogin(auto: Boolean) {
        screenId++
        home = null
        handler.removeCallbacksAndMessages(null)
        banner = null
        refreshIcon = null
        offline = false
        cache.clear()
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Palette.bg)
        scroll.isFillViewport = true
        val l = column()
        l.gravity = Gravity.CENTER_VERTICAL
        l.setPadding(dp(28), dp(24), dp(28), dp(24))
        val logo = LinearLayout.LayoutParams(dp(88), dp(88))
        logo.gravity = Gravity.CENTER_HORIZONTAL
        l.addView(LogoView(this), logo)
        label(l, APP_NAME, 30f, bold = true).gravity = Gravity.CENTER
        val subtitle = label(l, "Kelola router MeiG Anda", 14f, Palette.muted)
        subtitle.gravity = Gravity.CENTER
        subtitle.setPadding(0, 0, 0, dp(20))
        val c = card(l)
        val saved = SecretStore.load(prefs)
        val host = input(c, "Alamat router", prefs.getString("host", null) ?: "192.168.1.1")
        val user = input(c, "Username", prefs.getString("user", null) ?: "admin")
        val pass = input(c, "Password", saved.orEmpty(), secret = true)
        val remember = CheckBox(this)
        remember.text = "Ingat password"
        remember.setTextColor(Palette.text)
        remember.isChecked = saved != null || !prefs.getBoolean("forget", false)
        c.addView(remember)
        var busy = false
        lateinit var enter: Button
        fun signIn() {
            if (busy) return
            busy = true
            enter.text = "Menghubungkan..."
            val h = host.text.toString().trim()
            val u = user.text.toString().trim()
            val secret = pass.text.toString()
            val keep = remember.isChecked
            val client = RouterClient(h, u, secret)
            prefs.edit().putString("host", h).putString("user", u).putBoolean("forget", !keep).apply()
            if (!keep) SecretStore.clear(prefs)
            request({ it.login() }, client, finished = {
                busy = false
                enter.text = "Masuk"
            }) {
                if (keep && !SecretStore.save(prefs, secret)) toast("Password tidak bisa disimpan di HP ini")
                router = client
                offline = false
                handler.removeCallbacks(heartbeat)
                handler.post(heartbeat)
                open(Page.HOME)
            }
        }
        enter = button(c, "Masuk", Palette.accent) { signIn() }
        scroll.addView(l)
        setContentView(scroll)
        animateIn(l)
        if (auto && saved != null) signIn()
    }

    fun logout() {
        router = null
        page = Page.HOME
        showLogin(false)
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
            val back = iconButton(Glyph.BACK, "Kembali", Palette.text, Palette.card) { open(Page.MENU) }
            val lp = LinearLayout.LayoutParams(dp(44), dp(44))
            lp.setMargins(0, 0, dp(12), 0)
            header.addView(back, lp)
        }
        val title = label(header, if (target == Page.HOME) APP_NAME else target.title, 22f, bold = true)
        title.layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
        refreshIcon = null
        if (target != Page.MENU && target != Page.SETTINGS) {
            lateinit var refreshButton: LinearLayout
            refreshButton = iconButton(Glyph.RESTART, "Segarkan", Palette.accent, Palette.card) {
                if (page == Page.HOME) {
                    busy(true)
                    handler.postDelayed({ busy(false) }, 1200)
                    refreshHome()
                } else open(page)
            }
            header.addView(refreshButton, LinearLayout.LayoutParams(dp(44), dp(44)))
            refreshIcon = refreshButton.getChildAt(0)
        }
        body.addView(header)
        content = column()
        spinner(content)
        body.addView(content)
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        val notice = LinearLayout(this)
        notice.gravity = Gravity.CENTER
        notice.setBackgroundColor(Palette.card)
        notice.setPadding(dp(12), dp(8), dp(12), dp(8))
        val wheel = ProgressBar(this)
        wheel.indeterminateTintList = ColorStateList.valueOf(Palette.warn)
        notice.addView(wheel, LinearLayout.LayoutParams(dp(18), dp(18)))
        label(notice, "   Menghubungkan ulang...", 13f, Palette.warn, true)
        banner = notice
        root.addView(notice, LinearLayout.LayoutParams(MATCH, WRAP))
        showBanner()
        root.addView(navigation(if (target.inMenu) Page.MENU else target))
        setContentView(root)
        target.show.invoke(this)
        // halaman yang memuat data dianimasikan setelah datanya tiba
        animateIn(content)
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
            pressable(box) { open(item) }
            if (active) {
                pill.scaleX = 0.5f
                pill.animate().scaleX(1f).setDuration(250).start()
            }
            nav.addView(box, LinearLayout.LayoutParams(0, dp(64), 1f))
        }
        return nav
    }

    /** Menu ringkas: tiga kelompok, empat ikon per baris. */
    fun menuPage() {
        content.removeAllViews()
        val groups = listOf(
            "Seluler" to listOf(Page.STATS, Page.LIMIT, Page.SIGNAL, Page.CONNECTION, Page.MOBILE, Page.APN, Page.PIN),
            "Wi-Fi" to listOf(Page.WIFI, Page.WIFI_ADVANCED, Page.WPS, Page.MAC_FILTER),
            "Jaringan" to listOf(Page.ACCESS, Page.ETHERNET, Page.DHCP, Page.UPNP, Page.VPN, Page.SNTP, Page.DEVICE_INFO)
        )
        for ((name, items) in groups) {
            val c = card(content)
            c.setPadding(dp(8), dp(12), dp(8), dp(6))
            label(c, name, 13f, Palette.muted, true).setPadding(dp(8), 0, 0, dp(6))
            for (line in items.chunked(4)) {
                val r = LinearLayout(this)
                for (item in line) {
                    val box = column()
                    box.gravity = Gravity.CENTER_HORIZONTAL
                    box.setPadding(dp(2), dp(6), dp(2), dp(6))
                    val circle = column()
                    circle.gravity = Gravity.CENTER
                    circle.background = rounded(soft(Palette.accent), dp(16))
                    circle.addView(IconView(this, item.glyph, Palette.accent), LinearLayout.LayoutParams(dp(24), dp(24)))
                    box.addView(circle, LinearLayout.LayoutParams(dp(48), dp(48)))
                    val text = label(box, item.title, 11f)
                    text.gravity = Gravity.CENTER
                    text.maxLines = 2
                    pressable(box) { open(item) }
                    r.addView(box, LinearLayout.LayoutParams(0, WRAP, 1f))
                }
                repeat(4 - line.size) { r.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f)) }
                c.addView(r)
            }
        }
    }

    // ---------- Beranda ----------

    /** Baris berisi beberapa kolom sama lebar. */
    private fun columns(parent: LinearLayout, names: List<String>, size: Float = 15f): List<TextView> {
        val r = LinearLayout(this)
        val values = names.map { name ->
            val box = column()
            box.gravity = Gravity.CENTER_HORIZONTAL
            label(box, name, 12f, Palette.muted).gravity = Gravity.CENTER
            val value = label(box, "--", size, bold = true)
            value.gravity = Gravity.CENTER
            r.addView(box, LinearLayout.LayoutParams(0, WRAP, 1f))
            value
        }
        parent.addView(r, LinearLayout.LayoutParams(MATCH, WRAP))
        return values
    }

    fun homePage() {
        content.removeAllViews()

        val top = card(content, Palette.accent)
        val operator = label(top, "Menghubungkan...", 22f, Color.WHITE, true)
        val status = label(top, "", 13f, Color.WHITE)
        val devices = label(top, "", 13f, Color.WHITE)
        val loading = spinner(top, 28, Color.WHITE)
        pressable(top) { open(Page.DEVICES) }
        val note = label(content, "", 12f, Palette.warn)

        val signalCard = card(content)
        heading(signalCard, Glyph.SIGNAL, "Sinyal")
        val cells = listOf("RSRP (dBm)", "RSRQ (dB)", "SNR (dB)", "SINR (dB)")
        val signal = mutableListOf<SignalCell>()
        for (pair in cells.chunked(2)) {
            val r = LinearLayout(this)
            for (name in pair) {
                val box = column()
                box.background = rounded(Palette.bg, dp(14))
                box.setPadding(dp(12), dp(8), dp(12), dp(8))
                label(box, name, 12f, Palette.muted)
                val value = label(box, "--", 20f, bold = true)
                val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
                bar.max = 100
                box.addView(bar, LinearLayout.LayoutParams(MATCH, dp(8)))
                signal.add(SignalCell(value, bar))
                val lp = LinearLayout.LayoutParams(0, WRAP, 1f)
                lp.setMargins(dp(4), dp(4), dp(4), dp(4))
                r.addView(box, lp)
            }
            signalCard.addView(r)
        }
        pressable(signalCard) { open(Page.SIGNAL) }

        val system = card(content)
        heading(system, Glyph.DEVICE, "Sistem router")
        val rings = LinearLayout(this)
        val cpu = RingView(this, 0f, Palette.accent, "--", "CPU")
        val ram = RingView(this, 0f, Palette.accent, "--", "RAM")
        rings.addView(cpu, LinearLayout.LayoutParams(0, dp(128), 1f))
        rings.addView(ram, LinearLayout.LayoutParams(0, dp(128), 1f))
        system.addView(rings, LinearLayout.LayoutParams(MATCH, WRAP))
        pressable(system) { open(Page.DEVICE_INFO) }

        val data = card(content)
        heading(data, Glyph.DATA, "Pemakaian data")
        val usage = RingView(this, 0f, Palette.accent, "--", "Hari ini")
        val ring = LinearLayout.LayoutParams(dp(170), dp(170))
        ring.gravity = Gravity.CENTER_HORIZONTAL
        ring.setMargins(0, dp(8), 0, dp(4))
        data.addView(usage, ring)
        val (today, month, limit) = columns(data, listOf("Hari ini", "Bulan ini", "Batas"))
        pressable(data) { open(Page.STATS) }

        val speed = card(content)
        val (down, up) = columns(speed, listOf("\u2193 Unduh", "\u2191 Unggah"), 18f)

        val time = card(content)
        val connected = row(time, Glyph.TOWER, "Terhubung jaringan", "--")
        val uptime = row(time, Glyph.CLOCK, "Router aktif", "--")
        val ip = row(time, Glyph.INFO, "IP WAN", "--")

        home = HomeViews(operator, status, note, usage, today, month, limit, down, up, connected, uptime, signal, devices, ip, loading, cpu, ram)
        uptimeBase = -1
        connectedBase = -1
        // tampilkan data terakhir sambil menunggu yang baru
        (cache["home"] as? HomeData)?.let { showHomeData(it) }
        startHome()
    }

    private fun startHome() {
        handler.removeCallbacks(tick)
        handler.post(tick)
        refreshHome()
    }

    private class HomeData(val main: JSONObject, val time: JSONObject, val devices: Int, val state: JSONObject?) {
        val at = SystemClock.elapsedRealtime()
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
                // waktu diminta tersendiri, persis seperti halaman utama web admin
                val time = client.get("device_uptime", "rt_wwan_conn_info", "rt_eth_conn_info")
                val keys = mutableListOf(
                    "mnet_operator_name", "mnet_sysmode", "mnet_rsrp", "mnet_rsrq", "mnet_snr", "mnet_sinr",
                    "dialup_dial_status", "rt_internet_mode", "ntp_current_time",
                    "statistics_rx_bytes_rate", "statistics_tx_bytes_rate", "statistics_mgmt_switch",
                    "statistics_limit_source", "statistics_limit_unit_source"
                )
                for (i in 0..30) keys.add("statistics_days_ago_$i")
                val data = client.get(*keys.toTypedArray())
                val hosts = client.read("router_get_hosts_info").getJSONObject("data").getJSONArray("rt_hosts_list")
                val state = runCatching { client.read("get_device_state") }.getOrNull()
                HomeData(data, time, hosts.length(), state)
            },
            failed = {
                home?.loading?.visibility = View.GONE
                home?.note?.text = it
            },
            silent = cache.containsKey("home"),
            finished = {
                homeBusy = false
                if (started == screenId && visible) handler.postDelayed(refresh, 3000)
            }
        ) {
            cache["home"] = it
            showHomeData(it)
        }
    }

    private fun showHomeData(result: HomeData) {
        val v = home ?: return
        val d = result.main
        v.note.text = ""
        v.loading.visibility = View.GONE
        val mode = d.optString("mnet_sysmode")
        v.operator.text = d.optString("mnet_operator_name").ifEmpty { "Tanpa operator" }
        val online = d.optString("dialup_dial_status") == "connected"
        val network = if (mode == "nr5g") "5G" else mode.uppercase(Locale.US)
        v.status.text = "${if (online) "\u25CF Terhubung" else "\u25CB Tidak terhubung"} \u00B7 $network"
        v.devices.text = "${result.devices} perangkat tersambung"

        signalValues(d).forEachIndexed { i, s ->
            val cell = v.signal[i]
            cell.value.text = s.text
            cell.bar.progressTintList = ColorStateList.valueOf(qualityColor(s.quality))
            ObjectAnimator.ofInt(cell.bar, "progress", (s.quality * 100).toInt()).setDuration(600).start()
        }

        showSystem(v, result.state)
        showTimes(v, result.time, d.optString("rt_internet_mode"), result.at)

        v.down.text = size(d.optDouble("statistics_rx_bytes_rate", 0.0)) + "/s"
        v.up.text = size(d.optDouble("statistics_tx_bytes_rate", 0.0)) + "/s"

        val days = DoubleArray(31) { d.optDouble("statistics_days_ago_$it", 0.0) }
        val month = days.take(routerDate(d).get(Calendar.DAY_OF_MONTH)).sum()
        v.today.text = size(days[0])
        v.month.text = size(month)
        val limit = limitBytes(d)
        if (d.optString("statistics_mgmt_switch") == "on" && limit > 0) {
            val used = (month / limit).toFloat()
            val color = if (used >= 0.9f) Palette.bad else if (used >= 0.7f) Palette.warn else Palette.accent
            v.limit.text = size(limit)
            v.usage.update(used, color, size(month), "terpakai ${(used * 100).toInt()}%")
        } else {
            val highest = days.take(7).maxOrNull() ?: 0.0
            val part = if (highest > 0) (days[0] / highest).toFloat() else 0f
            v.limit.text = "Tanpa batas"
            v.usage.update(part, Palette.accent, size(days[0]), "hari ini")
        }
    }

    private fun showSystem(v: HomeViews, state: JSONObject?) {
        if (state == null) return
        fun level(part: Float) = if (part >= 0.9f) Palette.bad else if (part >= 0.75f) Palette.warn else Palette.accent
        val cpu = state.optDouble("cpuusage", -1.0)
        if (cpu >= 0) {
            val part = (cpu / 100).toFloat()
            v.cpu.update(part, level(part), "${cpu.toInt()}%", "CPU")
        }
        val total = state.optDouble("totalram", 0.0)
        val used = state.optDouble("usageram", 0.0)
        if (total > 0) {
            val part = (used / total).toFloat()
            val mb = 1048576
            v.ram.update(part, level(part), "${(part * 100).toInt()}%", "RAM ${(used / mb).toInt()}/${(total / mb).toInt()} MB")
        }
    }

    /** Lama terhubung = waktu aktif router dikurangi saat koneksi dibuat. */
    private fun showTimes(v: HomeViews, d: JSONObject, internetMode: String, at: Long) {
        uptimeBase = d.optString("device_uptime").trim().toDoubleOrNull()?.toLong() ?: -1
        val mobile = d.optString("rt_wwan_conn_info").split(",")
        val cable = d.optString("rt_eth_conn_info").split(",")
        val order = if (internetMode == "mobile_data") listOf(mobile, cable) else listOf(cable, mobile)
        val wan = order.firstOrNull { it[0].trim() == "connected" }
        val since = wan?.getOrNull(1)?.trim()?.toLongOrNull()
        connectedBase = if (since != null && uptimeBase >= since) uptimeBase - since else -1
        syncedAt = at
        v.ip.text = wan?.getOrNull(3).orEmpty().ifEmpty { "--" }
        val passed = (SystemClock.elapsedRealtime() - at) / 1000
        v.uptime.text = duration(if (uptimeBase < 0) -1 else uptimeBase + passed)
        v.connected.text = duration(if (connectedBase < 0) -1 else connectedBase + passed)
        if (uptimeBase < 0) v.note.text = "Router tidak mengirim data waktu aktif"
    }
}
