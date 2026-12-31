package com.mrtakt.meiglink

import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Bitmap
import kotlin.math.abs
import android.view.animation.DecelerateInterpolator
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import android.content.Intent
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
import android.widget.ImageView
import android.widget.LinearLayout
import android.text.SpannableString
import android.text.TextUtils
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.widget.ScrollView
import android.view.animation.PathInterpolator
import android.widget.TextView
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

private val TABS = listOf(Page.HOME, Page.DEVICES, Page.MENU, Page.SETTINGS)

/** Kerangka aplikasi: login, navigasi, dan Beranda. */
class MainActivity : BaseActivity() {
    companion object {
        private var page = Page.HOME
        private var offline = false
            private set
    }

    var visible = false
        private set
    private var homeBusy = false
    private var home: HomeViews? = null
    var statDays = 7
    private var banner: View? = null
    private var spinning: ObjectAnimator? = null
    private var refreshIcon: View? = null
    private var pinging = false
    private var navIndex = -1 // posisi sorotan navigasi sebelumnya

    private val deviceRefresh = object : Runnable {
        override fun run() {
            if (router != null && page == Page.DEVICES) refreshDevices()
            handler.postDelayed(this, 8000)
        }
    }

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
        val operator: TextView, val status: TextView, val usage: RingView,
        val today: TextView, val month: TextView, val limit: TextView, val down: TextView, val up: TextView,
        val connected: TextView, val uptime: TextView, val signal: List<SignalCell>, val devices: TextView,
        val ip: TextView, val loading: View, val cpu: RingView, val ram: RingView, val verdict: TextView
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        val style = prefs.getString("style", "aurora") ?: "aurora"
        // bila tema HP berubah, Android membuat ulang layar sehingga warnanya ikut berganti
        val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val dark = style == "amoled" || when (themeMode()) {
            "dark" -> true
            "light" -> false
            else -> night
        }
        setTheme(
            if (dark) android.R.style.Theme_DeviceDefault_NoActionBar
            else android.R.style.Theme_DeviceDefault_Light_NoActionBar
        )
        val colorKey = prefs.getString("color", null) ?: if (style == "you") "wallpaper" else "green"
        Palette.apply(dark, style, colorKey, this)
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(Backdrop())
        window.statusBarColor = Color.TRANSPARENT // latar gradasi tembus sampai status bar
        // navigasi Material You menempel di bawah, jadi bilah sistem disamakan warnanya
        window.navigationBarColor = if (style == "you") Palette.card else Palette.bgBottom
        var flags = 0
        if (!dark) {
            flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            if (Build.VERSION.SDK_INT >= 26) flags = flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        window.decorView.systemUiVisibility = flags
        if (router == null) showLogin(savedInstanceState == null) else open(page)
        // hanya saat aplikasi baru dibuka, bukan saat ganti tema
        if (savedInstanceState == null) showSplash()
        checkUpdateOnStart()
        AutoRestart.schedule(this)
    }

    override fun onResume() {
        super.onResume()
        visible = true
        handler.removeCallbacks(heartbeat)
        handler.post(heartbeat)
        handler.removeCallbacks(deviceRefresh)
        handler.postDelayed(deviceRefresh, 8000)
        if (router != null && page == Page.HOME) startHome()
    }

    override fun onPause() {
        visible = false
        handler.removeCallbacks(heartbeat)
        handler.removeCallbacks(deviceRefresh)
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

    // Geser antar menu utama seperti layar beranda Android: halaman mengikuti jari.
    // Halaman lama dipotret, halaman tujuan dibuka di sebelahnya, lalu keduanya digeser bersama.
    private var pageScroll: ScrollView? = null
    private var touchX = 0f
    private var touchY = 0f
    private var oneFinger = true
    private var swiping = false
    private var settling = false
    private var side = 1 // 1 = ke menu kanan, -1 = ke menu kiri
    private var ghost: ImageView? = null // potret halaman asal; null bila sudah di ujung
    private var origin = Page.HOME
    private var originScroll = 0

    private val screenWidth get() = window.decorView.width.toFloat()

    private fun openQuietly(target: Page) {
        quiet = true
        open(target)
        quiet = false
    }

    private fun startSwipe(dx: Float) {
        side = if (dx < 0) 1 else -1
        origin = page
        ghost = null
        val scroll = pageScroll ?: return
        val next = TABS.indexOf(page) + side
        if (next !in TABS.indices || scroll.width == 0) return
        originScroll = scroll.scrollY
        val shot = Bitmap.createBitmap(scroll.width, scroll.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(shot)
        canvas.translate(0f, -originScroll.toFloat())
        scroll.draw(canvas)
        openQuietly(TABS[next])
        val image = ImageView(this)
        image.scaleType = ImageView.ScaleType.MATRIX
        image.setImageBitmap(shot)
        (pageScroll?.parent as? FrameLayout)?.addView(image, 1, FrameLayout.LayoutParams(MATCH, MATCH))
        ghost = image
        moveSwipe(dx)
    }

    private fun moveSwipe(dx: Float) {
        val image = ghost
        if (image == null) {
            // ujung daftar: hanya sedikit melar
            pageScroll?.translationX = dx * 0.25f
            return
        }
        val x = if (side > 0) dx.coerceIn(-screenWidth, 0f) else dx.coerceIn(0f, screenWidth)
        image.translationX = x
        pageScroll?.translationX = side * screenWidth + x
    }

    private fun endSwipe(dx: Float, millis: Long) {
        val current = pageScroll ?: return
        val image = ghost
        if (image == null) {
            current.animate().translationX(0f).setDuration(200).setStartDelay(0).start()
            return
        }
        // pindah bila digeser cukup jauh atau disentak cepat ke arah yang sama
        val travel = -side * dx
        val go = travel > screenWidth * 0.35f || (travel > dp(48) && travel / maxOf(1L, millis) > dp(1) * 0.4f)
        val time = 220L
        val ease = DecelerateInterpolator(1.6f)
        settling = true
        image.animate().translationX(if (go) -side * screenWidth else 0f)
            .setDuration(time).setStartDelay(0).setInterpolator(ease).start()
        current.animate().translationX(if (go) 0f else side * screenWidth)
            .setDuration(time).setStartDelay(0).setInterpolator(ease).start()
        handler.postDelayed({
            settling = false
            ghost = null
            if (pageScroll !== current) return@postDelayed
            if (go) (image.parent as? FrameLayout)?.removeView(image)
            else {
                openQuietly(origin)
                val y = originScroll
                pageScroll?.post { pageScroll?.scrollTo(0, y) }
            }
        }, time + 20)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (settling) return true
        val dx = event.x - touchX
        val dy = event.y - touchY
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchX = event.x
                touchY = event.y
                swiping = false
                oneFinger = true
            }
            MotionEvent.ACTION_POINTER_DOWN -> oneFinger = false
            MotionEvent.ACTION_MOVE -> if (swiping) {
                moveSwipe(dx)
                return true
            } else if (oneFinger && router != null && !page.inMenu && !offline &&
                // gerakan cepat saja, supaya tahan-geser kartu Beranda tidak terganggu
                event.eventTime - event.downTime < 350 && abs(dx) > dp(24) && abs(dx) > abs(dy) * 2
            ) {
                swiping = true
                val cancel = MotionEvent.obtain(event)
                cancel.action = MotionEvent.ACTION_CANCEL
                super.dispatchTouchEvent(cancel)
                cancel.recycle()
                startSwipe(dx)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (swiping) {
                swiping = false
                val up = event.actionMasked == MotionEvent.ACTION_UP
                endSwipe(if (up) dx else 0f, event.eventTime - event.downTime)
                return true
            }
        }
        return if (swiping) true else super.dispatchTouchEvent(event)
    }

    /** Foto router dalam bingkai terang, seperti foto produk. */
    fun routerPhoto(parent: LinearLayout, height: Int, caption: Boolean = true) {
        val frame = column()
        frame.gravity = Gravity.CENTER_HORIZONTAL
        frame.setPadding(dp(16), dp(4), dp(16), dp(4))
        val photo = ImageView(this)
        photo.setImageResource(R.drawable.router)
        photo.scaleType = ImageView.ScaleType.FIT_CENTER
        photo.contentDescription = "Router Internet Rakyat"
        frame.addView(photo, LinearLayout.LayoutParams(MATCH, dp(height)))
        if (caption) label(frame, "MeiG SRT838CX  \u00B7  5G", 12f, Palette.muted, true).gravity = Gravity.CENTER
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.setMargins(0, dp(4), 0, dp(12))
        parent.addView(frame, lp)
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
        scroll.isFillViewport = true
        val l = column()
        l.gravity = Gravity.CENTER_VERTICAL
        l.setPadding(dp(28), dp(24), dp(28), dp(24))
        // identitas aplikasi di tengah, lalu perangkat, lalu formulir
        val logo = LinearLayout.LayoutParams(dp(60), dp(60))
        logo.gravity = Gravity.CENTER_HORIZONTAL
        l.addView(LogoView(this), logo)
        label(l, APP_NAME, 28f, bold = true).gravity = Gravity.CENTER
        label(l, "Manajemen Router MeiG SRT838CX", 13f, Palette.muted).gravity = Gravity.CENTER
        routerPhoto(l, 140, caption = false)
        val c = card(l)
        c.setPadding(dp(20), dp(18), dp(20), dp(16))
        label(c, "Masuk ke Router", 18f, bold = true)
        label(c, "Gunakan akun administrator perangkat Anda.", 13f, Palette.muted).setPadding(0, 0, 0, dp(10))
        val saved = SecretStore.load(prefs)
        val host = input(c, "Alamat Router", prefs.getString("host", null) ?: "192.168.1.1")
        val user = input(c, "Nama Pengguna", prefs.getString("user", null) ?: "admin")
        val pass = input(c, "Kata Sandi", saved.orEmpty(), secret = true)
        val remember = CheckBox(this)
        remember.text = "Simpan kata sandi"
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
                if (keep && !SecretStore.save(prefs, secret)) toast("Kata sandi tidak dapat disimpan di perangkat ini.")
                router = client
                offline = false
                handler.removeCallbacks(heartbeat)
                handler.post(heartbeat)
                handler.removeCallbacks(deviceRefresh)
                handler.postDelayed(deviceRefresh, 8000)
                open(Page.HOME)
            }
        }
        enter = button(c, "Masuk", Palette.accent) { signIn() }
        label(c, "Tidak mengetahui nama pengguna dan kata sandi? Periksa label di bagian bawah router.", 12f, Palette.muted).gravity = Gravity.CENTER
        val only = label(l, ONLY_FOR, 12f, Palette.muted)
        only.gravity = Gravity.CENTER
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
        val root = FrameLayout(this)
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
        styleTitle(title)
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
        pageScroll = scroll
        // isi bergulir sampai ke bawah navigasi, sehingga terlihat buram di belakangnya
        scroll.clipToPadding = false
        root.addView(scroll, FrameLayout.LayoutParams(MATCH, MATCH))

        // tirai saat terputus; tidak dipakai di halaman yang tetap berguna tanpa router
        val cover = FrameLayout(this)
        val veil = Frost(this, scroll, if (Palette.dark) 0x66000000 else 0x33FFFFFF, 0f)
        cover.addView(veil, FrameLayout.LayoutParams(MATCH, MATCH))
        cover.isClickable = true
        val box = column()
        box.gravity = Gravity.CENTER_HORIZONTAL
        box.background = glass(dp(28), Palette.solid, Palette.solid)
        box.setPadding(dp(24), dp(22), dp(24), dp(14))
        val wheel = ProgressBar(this)
        wheel.indeterminateTintList = ColorStateList.valueOf(Palette.accent)
        box.addView(wheel, LinearLayout.LayoutParams(dp(40), dp(40)))
        label(box, "Menghubungkan ulang...", 17f, bold = true).gravity = Gravity.CENTER
        label(box, "Pastikan HP tersambung ke Wi-Fi router.", 13f, Palette.muted).gravity = Gravity.CENTER
        button(box, "Keluar", Palette.text, Glyph.LOGOUT) { logout() }
        val boxSize = FrameLayout.LayoutParams(dp(280), WRAP)
        boxSize.gravity = Gravity.CENTER
        boxSize.bottomMargin = dp(39)
        cover.addView(box, boxSize)
        banner = if (target in listOf(Page.PING, Page.SPEEDTEST, Page.SETTINGS, Page.AUTO_RESTART)) null else cover
        root.addView(cover, FrameLayout.LayoutParams(MATCH, MATCH))
        cover.visibility = View.GONE

        val bar = FrameLayout(this)
        // tinggi, jarak tepi, dan jarak bawah navigasi mengikuti tema
        val (height, side, below) = when (Palette.style) {
            "amoled" -> Triple(56, 0, 0)
            "you" -> Triple(80, 0, 0)
            "neo" -> Triple(68, 14, 12)
            else -> Triple(64, 12, 10)
        }
        // hanya Aurora yang memakai kaca buram
        val frost = if (Palette.style != "aurora") null
        else Frost(this, scroll, (Palette.solid and 0x00FFFFFF) or 0xCC000000.toInt(), dp(28).toFloat())
        if (frost != null) bar.addView(frost, FrameLayout.LayoutParams(MATCH, dp(height)))
        bar.addView(navigation(if (target.inMenu) Page.MENU else target, height), FrameLayout.LayoutParams(MATCH, dp(height)))
        val barSize = FrameLayout.LayoutParams(MATCH, dp(height))
        barSize.gravity = Gravity.BOTTOM
        barSize.setMargins(dp(side), 0, dp(side), dp(below))
        root.addView(bar, barSize)
        scroll.setPadding(0, 0, 0, dp(height + below + 4))
        // gambar ulang buramnya saat isi digulir atau berubah
        val redraw = {
            frost?.invalidate()
            if (cover.visibility == View.VISIBLE) veil.invalidate()
        }
        scroll.viewTreeObserver.addOnScrollChangedListener { redraw() }
        content.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> redraw() }
        bar.postDelayed({ redraw() }, 700)
        showBanner()
        setContentView(root)
        target.show.invoke(this)
        // halaman yang memuat data dianimasikan setelah datanya tiba
        animateIn(content)
    }

    /** Navigasi bawah: ikon diam, penanda meluncur ke menu yang dipilih. Bentuknya berbeda tiap tema. */
    private fun navigation(selected: Page, height: Int): FrameLayout {
        val items = TABS
        val index = items.indexOf(selected).coerceAtLeast(0)
        val from = if (navIndex < 0) index else navIndex
        navIndex = index
        val style = Palette.style

        val nav = FrameLayout(this)
        nav.background = when (style) {
            "amoled" -> rounded(Color.BLACK, 0)
            "you" -> rounded(Palette.card, 0)
            "neo" -> surface(dp(28), Palette.card, Palette.card)
            else -> glass(dp(28), 0x14FFFFFF, 0x08FFFFFF)
        }
        if (style == "amoled") {
            val line = View(this)
            line.setBackgroundColor(Palette.border)
            nav.addView(line, FrameLayout.LayoutParams(MATCH, dp(1)))
        }
        val edge = if (style == "amoled" || style == "you") 0 else dp(6)
        val depth = if (style == "neo") dp(4) else 0 // ruang bayangan padat
        nav.setPadding(edge, 0, edge + depth, depth)

        val highlight = View(this)
        val highlightSize = FrameLayout.LayoutParams(0, dp(52))
        highlightSize.gravity = Gravity.CENTER_VERTICAL
        var fixedWidth = 0 // 0 berarti selebar satu menu
        when (style) {
            "amoled" -> {
                highlight.setBackgroundColor(Palette.accent)
                fixedWidth = dp(28)
                highlightSize.height = dp(3)
                highlightSize.gravity = Gravity.TOP
            }
            "you" -> {
                highlight.background = rounded((Palette.accent and 0x00FFFFFF) or 0x40000000, dp(16))
                fixedWidth = dp(64)
                highlightSize.height = dp(32)
                highlightSize.gravity = Gravity.TOP
                highlightSize.topMargin = dp(12)
            }
            "neo" -> highlight.background = rounded(Palette.fill, dp(20))
            else -> highlight.background = glass(dp(22), (Palette.accent and 0x00FFFFFF) or 0x55000000,
                (Palette.accent and 0x00FFFFFF) or 0x1A000000).apply {
                setStroke(dp(1), (Palette.accent and 0x00FFFFFF) or 0x66000000)
            }
        }
        nav.addView(highlight, highlightSize)

        val row = LinearLayout(this)
        for (item in items) {
            val active = item == selected
            val color = when {
                style == "neo" -> if (active) Color.WHITE else Palette.text
                style == "you" -> if (active) Palette.text else Palette.muted
                else -> if (active) Palette.accent else Palette.muted
            }
            val box = column()
            box.gravity = Gravity.CENTER_HORIZONTAL
            if (style == "you") box.setPadding(0, dp(17), 0, 0) else box.gravity = Gravity.CENTER
            box.addView(IconView(this, item.glyph, color), LinearLayout.LayoutParams(dp(22), dp(22)))
            // AMOLED: nama hanya muncul pada menu yang dipilih
            if (style != "amoled" || active) {
                val text = label(box, item.title, if (style == "you") 12f else 11f, color, active)
                text.gravity = Gravity.CENTER
                if (style == "you") text.setPadding(0, dp(9), 0, 0)
                if (style == "neo") text.isAllCaps = true
                if (style == "amoled") {
                    text.isAllCaps = true
                    text.letterSpacing = 0.14f
                    text.textSize = 9f
                }
            }
            box.contentDescription = item.title
            // tanpa efek mengecil agar ikon benar-benar diam
            box.setOnClickListener { open(item) }
            row.addView(box, LinearLayout.LayoutParams(0, MATCH, 1f))
        }
        nav.addView(row, FrameLayout.LayoutParams(MATCH, MATCH))

        // lebar satu menu baru diketahui setelah tata letak selesai
        row.post {
            val cell = row.width / items.size
            val width = if (fixedWidth == 0) cell else fixedWidth
            fun at(i: Int) = (i * cell + (cell - width) / 2).toFloat()
            highlight.layoutParams = highlight.layoutParams.apply { this.width = width }
            highlight.translationX = at(from)
            highlight.animate().translationX(at(index)).setDuration(350)
                .setInterpolator(PathInterpolator(0.2f, 0f, 0f, 1f)).start()
        }
        return nav
    }

    /** Menu ringkas: tiga kelompok, empat ikon per baris. */
    fun menuPage() {
        content.removeAllViews()
        // tiap kelompok berjumlah genap agar dua kolomnya selalu penuh
        val groups = listOf(
            "Seluler dan Sinyal" to listOf(Page.SIGNAL, Page.CONNECTION, Page.STATS, Page.LIMIT, Page.MOBILE, Page.APN),
            "Wi-Fi dan Akses" to listOf(Page.WIFI, Page.WIFI_ADVANCED, Page.WIFI_QR, Page.WPS, Page.MAC_FILTER, Page.ACCESS),
            "Jaringan dan Sistem" to listOf(Page.ETHERNET, Page.DHCP, Page.UPNP, Page.VPN, Page.SNTP, Page.DEVICE_INFO),
            "Alat" to listOf(Page.SPEEDTEST, Page.PING, Page.FINDER, Page.AUTO_RESTART)
        )
        var number = 0
        for ((name, items) in groups) {
            val c = card(content)
            c.setPadding(dp(10), dp(12), dp(10), dp(8))
            sectionTitle(c, name)
            for (line in items.chunked(2)) {
                val r = LinearLayout(this)
                for (item in line) {
                    val box = LinearLayout(this)
                    box.gravity = Gravity.CENTER_VERTICAL
                    box.setPadding(dp(4), dp(6), dp(2), dp(6))
                    menuIcon(box, item.glyph, number++)
                    val text = label(box, item.title, 13f)
                    text.setPadding(dp(10), 0, 0, 0)
                    text.maxLines = 2
                    text.layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
                    pressable(box) { open(item) }
                    r.addView(box, LinearLayout.LayoutParams(0, dp(56), 1f))
                }
                c.addView(r)
            }
        }
        menuFooter()
    }

    /** Deretan titik warna; Material You juga bisa mengikuti wallpaper. */
    private fun colorPicker(parent: LinearLayout, you: Boolean) {
        val wallpaper = you && Build.VERSION.SDK_INT >= 31
        var chosen = prefs.getString("color", null) ?: if (you) "wallpaper" else "green"
        if (chosen == "wallpaper" && !wallpaper) chosen = "green"
        fun choose(key: String) {
            if (key == chosen) return
            prefs.edit().putString("color", key).apply()
            recreate()
        }
        val dots = LinearLayout(this)
        for ((key, name, color) in Palette.colors) {
            val cell = column()
            cell.gravity = Gravity.CENTER
            val dot = column()
            dot.gravity = Gravity.CENTER
            dot.background = rounded(color, dp(14))
            if (key == chosen) dot.addView(IconView(this, Glyph.CHECK, Color.WHITE), LinearLayout.LayoutParams(dp(16), dp(16)))
            cell.addView(dot, LinearLayout.LayoutParams(dp(28), dp(28)))
            cell.contentDescription = if (key == chosen) "$name, dipilih" else name
            pressable(cell) { choose(key) }
            dots.addView(cell, LinearLayout.LayoutParams(0, dp(44), 1f))
        }
        parent.addView(dots)
        if (wallpaper) {
            val line = LinearLayout(this)
            pill(line, "Ikuti warna wallpaper", chosen == "wallpaper") { choose("wallpaper") }
            parent.addView(line)
        }
    }

    /** "system", "light", atau "dark"; pilihan lama (gelap ya/tidak) tetap dihormati. */
    private fun themeMode(): String = prefs.getString("mode", null) ?: when {
        !prefs.contains("dark") -> "system"
        prefs.getBoolean("dark", false) -> "dark"
        else -> "light"
    }

    /** Judul kecil di atas satu kelompok pilihan. */
    private fun section(parent: LinearLayout, name: String) {
        label(parent, name, 12f, Palette.muted).setPadding(dp(3), dp(10), 0, dp(2))
    }

    /** Tampilan yang ringkas, lalu Restart dan Keluar berdampingan di bagian paling bawah Menu. */
    private fun menuFooter() {
        val theme = card(content)
        label(theme, "Tampilan", 13f, Palette.muted, true).setPadding(dp(3), 0, 0, 0)

        section(theme, "Mode")
        val modes = LinearLayout(this)
        val mode = if (prefs.getString("style", "") == "amoled") "dark" else themeMode()
        for ((key, name) in listOf("system" to "Sistem", "light" to "Terang", "dark" to "Gelap")) {
            pill(modes, name, key == mode) {
                if (key != mode) {
                    val edit = prefs.edit().putString("mode", key)
                    // AMOLED hanya ada versi gelap
                    if (key != "dark" && prefs.getString("style", "") == "amoled") edit.putString("style", "aurora")
                    edit.apply()
                    recreate()
                }
            }
        }
        theme.addView(modes)

        section(theme, "Tema")
        val current = prefs.getString("style", "aurora")
        val options = listOf("aurora" to "Aurora", "amoled" to "AMOLED", "you" to "Pelangi", "neo" to "Komet")
        for (pair in options.chunked(2)) {
            val styles = LinearLayout(this)
            for ((key, name) in pair) pill(styles, name, key == current) {
                if (key != current) {
                    val edit = prefs.edit().putString("style", key)
                    edit.apply()
                    recreate()
                }
            }
            theme.addView(styles)
        }
        // keterangan gaya agar nama tema tetap mudah dipahami
        val about = when (current) {
            "amoled" -> "AMOLED: hitam pekat, hemat baterai di layar AMOLED"
            "you" -> "Pelangi: gaya Material You, warnanya bisa mengikuti wallpaper"
            "neo" -> "Komet: gaya Neo-Brutalism yang berani"
            else -> "Aurora: kaca tembus pandang dengan latar bergerak"
        }
        label(theme, about, 12f, Palette.muted).setPadding(dp(3), dp(4), 0, 0)

        section(theme, "Warna aksen")
        colorPicker(theme, current == "you")

        val actions = LinearLayout(this)
        fun half(start: Int, end: Int) = LinearLayout.LayoutParams(0, dp(48), 1f).apply { setMargins(start, 0, end, dp(12)) }
        button(actions, "Restart", Palette.bad, Glyph.RESTART) {
            save("Restart router sekarang? Pengaturan tidak dihapus.", { it.write("reboot") })
        }.layoutParams = half(0, dp(6))
        button(actions, "Keluar", Palette.text, Glyph.LOGOUT) { logout() }.layoutParams = half(dp(6), 0)
        content.addView(actions)
    }

    // ---------- Beranda ----------

    /** Kolom "judul kecil, nilai besar"; mengembalikan teks nilai. */
    private fun stat(parent: LinearLayout, name: String, size: Float, color: Int, muted: Int): TextView {
        label(parent, name, 12f, muted).setPadding(0, dp(4), 0, 0)
        val value = label(parent, "--", size, color, true)
        value.setPadding(0, 0, 0, dp(4))
        return value
    }

    /** Satu angka kecepatan besar di kartu pemakaian data. */
    private fun speed(parent: LinearLayout, glyph: Glyph, name: String): TextView {
        val box = column()
        box.background = rounded(Palette.bg, dp(16))
        box.setPadding(dp(12), dp(10), dp(12), dp(10))
        val head = LinearLayout(this)
        head.gravity = Gravity.CENTER_VERTICAL
        icon(head, glyph, Palette.accent, 16)
        label(head, name, 12f, Palette.muted)
        box.addView(head)
        val value = label(box, "--", 22f, bold = true)
        value.setSingleLine(true)
        val lp = LinearLayout.LayoutParams(0, WRAP, 1f)
        lp.setMargins(dp(4), 0, dp(4), dp(10))
        parent.addView(box, lp)
        return value
    }

    fun homePage() {
        content.removeAllViews()
        val soft = 0xD9FFFFFF.toInt()

        // kartu utama: operator, jenis jaringan, dan kualitas sinyal
        val hero = card(content, Palette.accent)
        hero.tag = "status"
        val head = LinearLayout(this)
        head.gravity = Gravity.CENTER_VERTICAL
        val names = column()
        val status = label(names, "", 13f, soft, true)
        // nama provider di kiri, mutu sinyal sejajar di kanannya
        val title = LinearLayout(this)
        title.gravity = Gravity.CENTER_VERTICAL
        val operator = label(title, "Menghubungkan...", 26f, Color.WHITE, true)
        operator.setSingleLine(true)
        operator.ellipsize = TextUtils.TruncateAt.END
        operator.layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
        val verdict = label(title, "--", 13f, Color.WHITE, true)
        verdict.background = rounded(0x26FFFFFF, dp(14))
        verdict.setPadding(dp(12), dp(6), dp(12), dp(6))
        names.addView(title, LinearLayout.LayoutParams(MATCH, WRAP))
        head.addView(names, LinearLayout.LayoutParams(0, WRAP, 1f))
        val loading = ProgressBar(this)
        loading.indeterminateTintList = ColorStateList.valueOf(Color.WHITE)
        head.addView(loading, LinearLayout.LayoutParams(dp(24), dp(24)))
        hero.addView(head)
        val cells = listOf("RSRP (dBm)", "RSRQ (dB)", "SNR (dB)", "SINR (dB)")
        val signal = mutableListOf<SignalCell>()
        for (pair in cells.chunked(2)) {
            val r = LinearLayout(this)
            for (name in pair) {
                val box = column()
                box.background = rounded(0x26FFFFFF, dp(16))
                box.setPadding(dp(12), dp(8), dp(12), dp(8))
                label(box, name, 12f, soft)
                val value = label(box, "--", 20f, Color.WHITE, true)
                val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
                bar.max = 100
                box.addView(bar, LinearLayout.LayoutParams(MATCH, dp(8)))
                signal.add(SignalCell(value, bar))
                val lp = LinearLayout.LayoutParams(0, WRAP, 1f)
                lp.setMargins(dp(4), dp(4), dp(4), dp(4))
                r.addView(box, lp)
            }
            val edge = LinearLayout.LayoutParams(MATCH, WRAP)
            edge.setMargins(-dp(4), 0, -dp(4), 0)
            hero.addView(r, edge)
        }
        pressable(hero) { open(Page.SIGNAL) }

        // perangkat tersambung dan lama terhubung
        val summary = card(content)
        summary.tag = "summary"
        val line = LinearLayout(this)
        val left = column()
        val right = column()
        line.addView(left, LinearLayout.LayoutParams(0, WRAP, 1f))
        line.addView(right, LinearLayout.LayoutParams(0, WRAP, 1.6f))
        val devices = stat(left, "Perangkat", 30f, Palette.accent, Palette.muted)
        val connected = stat(right, "Terhubung jaringan", 22f, Palette.text, Palette.muted)
        summary.addView(line)
        pressable(summary) { open(Page.DEVICES) }

        // pemakaian data: lingkaran di kiri, angka di kanan
        val data = card(content)
        data.tag = "usage"
        heading(data, Glyph.DATA, "Pemakaian data")
        val speeds = LinearLayout(this)
        val down = speed(speeds, Glyph.DOWN, "Unduh")
        val up = speed(speeds, Glyph.UP, "Unggah")
        val edge = LinearLayout.LayoutParams(MATCH, WRAP)
        edge.setMargins(-dp(4), 0, -dp(4), 0)
        data.addView(speeds, edge)
        val body = LinearLayout(this)
        body.gravity = Gravity.CENTER_VERTICAL
        val usage = RingView(this, 0f, Palette.accent, "--", "Hari ini")
        body.addView(usage, LinearLayout.LayoutParams(dp(148), dp(148)))
        val numbers = column()
        numbers.setPadding(dp(18), 0, 0, 0)
        val today = stat(numbers, "Hari ini", 20f, Palette.accent, Palette.muted)
        val month = stat(numbers, "Bulan ini", 17f, Palette.text, Palette.muted)
        val limit = stat(numbers, "Batas", 17f, Palette.text, Palette.muted)
        body.addView(numbers, LinearLayout.LayoutParams(0, WRAP, 1f))
        data.addView(body)
        pressable(data) { open(Page.STATS) }

        val system = card(content)
        system.tag = "system"
        heading(system, Glyph.DEVICE, "Sistem router")
        val rings = LinearLayout(this)
        val cpu = RingView(this, 0f, Palette.accent, "--", "CPU")
        val ram = RingView(this, 0f, Palette.accent, "--", "RAM")
        rings.addView(cpu, LinearLayout.LayoutParams(0, dp(124), 1f))
        rings.addView(ram, LinearLayout.LayoutParams(0, dp(124), 1f))
        system.addView(rings, LinearLayout.LayoutParams(MATCH, WRAP))
        val uptime = row(system, Glyph.CLOCK, "Router aktif", "--")
        val ip = row(system, Glyph.INFO, "IP WAN", "--")
        // teks bisa-dipilih akan merebut sentuhan tahan-dan-geser
        uptime.setTextIsSelectable(false)
        ip.setTextIsSelectable(false)
        pressable(system) { open(Page.DEVICE_INFO) }

        reorderable(content)

        home = HomeViews(operator, status, usage, today, month, limit, down, up, connected, uptime, signal, devices, ip, loading, cpu, ram, verdict)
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
                home?.let { v ->
                    v.loading.visibility = View.GONE
                    if (!cache.containsKey("home")) v.operator.text = "Router tidak terjangkau"
                    v.status.text = if (offline) "\u25CB Menunggu sambungan" else it
                }
            },
            silent = cache.containsKey("home"),
            finished = {
                homeBusy = false
                if (started == screenId && visible) handler.postDelayed(refresh, 4000)
            }
        ) {
            cache["home"] = it
            showHomeData(it)
        }
    }

    private fun showHomeData(result: HomeData) {
        val v = home ?: return
        val d = result.main
        v.loading.visibility = View.GONE
        val mode = d.optString("mnet_sysmode")
        v.operator.text = d.optString("mnet_operator_name").ifEmpty { "Tanpa operator" }
        val online = d.optString("dialup_dial_status") == "connected"
        val network = if (mode == "nr5g") "5G" else mode.uppercase(Locale.US)
        v.status.text = "${if (online) "\u25CF Terhubung" else "\u25CB Tidak terhubung"} \u00B7 $network"
        v.devices.text = "${result.devices}"

        val values = signalValues(d)
        // kesimpulan dari RSRP (kuat sinyal) dan SNR (kebersihan sinyal)
        val quality = (values[0].quality + values[2].quality) / 2
        val summary = when {
            values[0].text == "--" -> "Tidak ada data"
            quality >= 0.6f -> "Sinyal bagus"
            quality >= 0.35f -> "Sinyal cukup"
            else -> "Sinyal lemah"
        }
        // titik berwarna menandai mutu; teksnya tetap putih agar terbaca di kartu utama
        val marked = SpannableString("\u25CF $summary")
        if (values[0].text != "--") {
            marked.setSpan(ForegroundColorSpan(qualityColor(quality)), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        v.verdict.text = marked
        values.forEachIndexed { i, s ->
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
        if (uptimeBase < 0) v.status.text = "Router tidak mengirim data waktu aktif"
    }
}
