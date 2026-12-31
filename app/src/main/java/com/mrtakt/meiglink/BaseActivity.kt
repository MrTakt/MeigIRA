package com.mrtakt.meiglink

import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.Drawable
import android.app.Activity
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ImageSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.Executors

const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT

const val APP_NAME = "MeigLink"
const val CREATOR = "Yuki"
const val REPO = "MrTakt/MeigIRA"
const val GITHUB_URL = "https://github.com/$REPO"
const val ONLY_FOR = "Hanya untuk router MeiG SRT838CX milik Internet Rakyat."

/** Komponen tampilan dan cara bicara dengan router yang dipakai semua halaman. */
abstract class BaseActivity : Activity() {
    companion object {
        var router: RouterClient? = null // tetap masuk saat tema diganti
        val cache = HashMap<String, Any>() // data terakhir tiap halaman
    }

    private val io = Executors.newSingleThreadExecutor()
    val handler = Handler(Looper.getMainLooper())
    lateinit var content: LinearLayout
    var screenId = 0 // mencegah hasil lama tampil di halaman baru
    private var saving = false

    val prefs by lazy { getPreferences(Context.MODE_PRIVATE) }

    override fun onDestroy() {
        dialog?.dismiss()
        handler.removeCallbacksAndMessages(null)
        io.shutdown()
        super.onDestroy()
    }

    private var working = 0

    /** Dipanggil saat ada atau tidak ada proses memuat yang terlihat. */
    open fun busy(active: Boolean) {}

    /** Dipanggil sesuai berhasil tidaknya menghubungi router. */
    open fun online(connected: Boolean) {}

    /** Gagal karena jaringan (bukan penolakan dari router). */
    fun isNetworkError(e: Throwable) =
        e is SocketException || e is SocketTimeoutException || e is UnknownHostException

    /** Jalankan permintaan di thread latar. Hasil diabaikan bila halaman sudah berganti. */
    fun <T> request(
        job: (RouterClient) -> T, client: RouterClient? = router,
        failed: (String) -> Unit = { toast(it) }, finished: () -> Unit = {}, silent: Boolean = false,
        done: (T) -> Unit
    ) {
        val target = client ?: return
        val started = screenId
        if (!silent && ++working == 1) busy(true)
        io.execute {
            val result = runCatching { job(target) }
            runOnUiThread {
                if (!silent && --working == 0) busy(false)
                finished()
                if (!isFinishing && target === router) {
                    val error = result.exceptionOrNull()
                    if (error == null) online(true) else if (isNetworkError(error)) online(false)
                }
                if (started == screenId && !isFinishing) {
                    result.mapCatching { done(it) }.onFailure {
                        failed(if (isNetworkError(it)) "Tidak dapat menghubungi router" else it.message ?: "Terjadi kesalahan")
                    }
                }
            }
        }
    }

    /** Animasi ikon berputar. */
    fun spinner(parent: LinearLayout, size: Int = 36, color: Int = Palette.accent): ProgressBar {
        val bar = ProgressBar(this)
        bar.indeterminateTintList = ColorStateList.valueOf(color)
        val lp = LinearLayout.LayoutParams(dp(size), dp(size))
        lp.gravity = Gravity.CENTER_HORIZONTAL
        lp.setMargins(0, dp(8), 0, dp(8))
        parent.addView(bar, lp)
        return bar
    }

    /**
     * Memuat data halaman. Dengan key, data terakhir langsung ditampilkan lalu diperbarui.
     * Tanpa key (halaman berisi formulir) selalu memuat baru agar isian tidak tertimpa.
     */
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> load(job: (RouterClient) -> T, key: String? = null, show: (T) -> Unit) {
        val old = key?.let { cache[it] } as T?
        if (old != null) {
            content.removeAllViews()
            show(old)
            animateIn(content)
        }
        request(job, failed = { message ->
            if (old == null) {
                content.removeAllViews()
                val c = card(content)
                label(c, message, 14f, Palette.bad)
                button(c, "Coba lagi", Palette.accent, Glyph.RESTART) {
                    content.removeAllViews()
                    spinner(content)
                    load(job, key, show)
                }
            }
        }) {
            if (key != null) cache[key] = it
            content.removeAllViews()
            show(it)
            if (old == null) animateIn(content)
        }
    }

    fun read(vararg keys: String, cacheKey: String? = null, show: (JSONObject) -> Unit) =
        load({ it.get(*keys) }, cacheKey, show)

    /** Konfirmasi, kirim perintah satu kali, lalu jalankan after. */
    fun save(question: String, job: (RouterClient) -> Unit, after: () -> Unit = {}) {
        confirm(question) {
            if (saving) {
                toast("Masih menyimpan...")
            } else {
                saving = true
                request(job, finished = { saving = false }) {
                    cache.clear() // data lama sudah tidak berlaku
                    toast("Berhasil")
                    after()
                }
            }
        }
    }

    // ---------- Komponen ----------

    fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius * Palette.corner
        if (Palette.neo) setStroke(dp(2), Palette.border)
    }

    /** Bidang kartu dan tombol; pada Neo-Brutalism diberi bayangan padat ke kanan bawah. */
    fun surface(radius: Int = dp(24), from: Int = Palette.card, to: Int = Palette.cardEnd): Drawable {
        val face = glass(radius, from, to)
        // AMOLED: bidang berwarna diganti hitam dengan garis tepi warna aksen
        if (Palette.style == "amoled" && from == Palette.fill) {
            return glass(radius, Palette.card, Palette.card).apply { setStroke(dp(1) + dp(1) / 2, Palette.accent) }
        }
        if (!Palette.neo) return face
        val shade = GradientDrawable()
        shade.setColor(Palette.shadow)
        shade.cornerRadius = radius * Palette.corner
        val depth = dp(4)
        return LayerDrawable(arrayOf<Drawable>(shade, face)).apply {
            setLayerInset(0, depth, depth, 0, 0)
            setLayerInset(1, 0, 0, depth, depth)
        }
    }

    fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    /** Lapisan kaca: gradasi tembus pandang dengan garis tepi terang. */
    fun glass(radius: Int = dp(24), from: Int = Palette.card, to: Int = Palette.cardEnd) =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(from, to)).apply {
            cornerRadius = radius * Palette.corner
            setStroke(if (Palette.neo) dp(2) + dp(1) / 2 else dp(1), Palette.border)
        }

    fun accentGlass(radius: Int = dp(24)) = surface(radius, Palette.fill, Palette.fillEnd)

    fun card(parent: LinearLayout, color: Int = Palette.card): LinearLayout {
        val c = column()
        c.background = if (color == Palette.accent) accentGlass() else surface()
        c.setPadding(dp(18), dp(16), dp(18), dp(16))
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.setMargins(0, 0, 0, dp(12))
        parent.addView(c, lp)
        return c
    }

    fun label(
        parent: LinearLayout, value: String, size: Float, color: Int = Palette.text, bold: Boolean = false
    ): TextView {
        val t = TextView(this)
        t.text = value
        t.textSize = size
        t.setTextColor(color)
        if (bold) t.typeface = if (Palette.neo && size >= 20f) Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC)
        else Typeface.DEFAULT_BOLD
        t.setPadding(0, dp(3), 0, dp(3))
        parent.addView(t)
        return t
    }

    fun icon(parent: LinearLayout, glyph: Glyph, color: Int = Palette.accent, size: Int = 20) {
        val lp = LinearLayout.LayoutParams(dp(size), dp(size))
        lp.setMargins(0, 0, dp(12), 0)
        parent.addView(IconView(this, glyph, color), lp)
    }

    /** Ikon di dalam kotak kecil berwarna lembut. */
    fun chip(parent: LinearLayout, glyph: Glyph, color: Int = Palette.accent) {
        val box = column()
        box.gravity = Gravity.CENTER
        box.background = when (Palette.style) {
            "amoled" -> null
            "you" -> rounded((color and 0x00FFFFFF) or 0x26000000, dp(40))
            "neo" -> rounded(color, dp(11))
            else -> rounded((color and 0x00FFFFFF) or 0x26000000, dp(11))
        }
        box.addView(IconView(this, glyph, if (Palette.neo) Color.WHITE else color), LinearLayout.LayoutParams(dp(18), dp(18)))
        val lp = LinearLayout.LayoutParams(dp(34), dp(34))
        lp.setMargins(0, 0, dp(10), 0)
        parent.addView(box, lp)
    }

    fun heading(parent: LinearLayout, glyph: Glyph, value: String) {
        val h = LinearLayout(this)
        h.gravity = Gravity.CENTER_VERTICAL
        h.setPadding(0, 0, 0, dp(8))
        chip(h, glyph)
        val title = label(h, value, 16f, bold = true)
        if (Palette.style == "amoled") {
            title.textSize = 13f
            title.isAllCaps = true
            title.letterSpacing = 0.14f
        }
        if (Palette.style == "you") title.textSize = 18f
        parent.addView(h)
    }

    /** Baris "ikon, nama, nilai"; mengembalikan teks nilai agar bisa diperbarui. */
    fun row(parent: LinearLayout, glyph: Glyph, name: String, value: String): TextView {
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
        right.setTextIsSelectable(true)
        r.addView(right)
        parent.addView(r)
        return right
    }

    fun input(
        parent: LinearLayout, name: String, value: String, secret: Boolean = false, number: Boolean = false
    ): EditText {
        label(parent, name, 13f, Palette.muted)
        val e = EditText(this)
        e.setSingleLine(true)
        e.inputType = when {
            number && secret -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            number -> InputType.TYPE_CLASS_NUMBER
            secret -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            else -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        e.setText(value)
        e.setTextColor(Palette.text)
        e.background = rounded(Palette.bg, dp(12))
        e.setPadding(dp(14), dp(12), dp(14), dp(12))
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.setMargins(0, dp(2), 0, dp(10))
        if (!secret) {
            parent.addView(e, lp)
            return e
        }
        val line = LinearLayout(this)
        line.gravity = Gravity.CENTER_VERTICAL
        line.addView(e, LinearLayout.LayoutParams(0, WRAP, 1f))
        var shown = false
        lateinit var eye: LinearLayout
        eye = iconButton(Glyph.EYE, "Tampilkan password", Palette.muted, Palette.bg) {
            shown = !shown
            e.inputType = if (number) {
                InputType.TYPE_CLASS_NUMBER or
                    if (shown) InputType.TYPE_NUMBER_VARIATION_NORMAL else InputType.TYPE_NUMBER_VARIATION_PASSWORD
            } else {
                InputType.TYPE_CLASS_TEXT or
                    if (shown) InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD else InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            e.setSelection(e.text.length)
            eye.removeAllViews()
            eye.addView(IconView(this, if (shown) Glyph.EYE_OFF else Glyph.EYE, Palette.accent),
                LinearLayout.LayoutParams(dp(22), dp(22)))
            eye.contentDescription = if (shown) "Sembunyikan password" else "Tampilkan password"
        }
        val eyeSize = LinearLayout.LayoutParams(dp(44), dp(44))
        eyeSize.setMargins(dp(8), 0, 0, 0)
        line.addView(eye, eyeSize)
        parent.addView(line, lp)
        return e
    }

    /** Pilihan (nilai router ke nama). Mengembalikan fungsi pembaca nilai terpilih. */
    fun choice(parent: LinearLayout, name: String, options: List<Pair<String, String>>, current: String): () -> String {
        label(parent, name, 13f, Palette.muted)
        val all = if (options.any { it.first == current }) options
        else listOf(current to current.ifEmpty { "-" }) + options
        val spinner = Spinner(this)
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, all.map { it.second })
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinner.adapter = adapter
        spinner.setSelection(all.indexOfFirst { it.first == current })
        parent.addView(spinner, LinearLayout.LayoutParams(MATCH, dp(48)))
        return { all[spinner.selectedItemPosition].first }
    }

    fun toggle(parent: LinearLayout, name: String, on: Boolean): Switch {
        val s = Switch(this)
        s.text = name
        s.setTextColor(Palette.text)
        s.isChecked = on
        s.setPadding(0, dp(8), 0, dp(8))
        parent.addView(s, LinearLayout.LayoutParams(MATCH, WRAP))
        return s
    }

    fun button(
        parent: LinearLayout, name: String, color: Int, glyph: Glyph? = null, click: () -> Unit
    ): Button {
        val filled = color == Palette.accent
        val textColor = if (filled) Color.WHITE else color
        val b = Button(this)
        b.isAllCaps = false
        b.setTextColor(textColor)
        b.text = if (glyph == null) name else withIcon(name, glyph, textColor)
        b.background = when {
            filled -> accentGlass(dp(16))
            Palette.neo -> surface(dp(16), Palette.card, Palette.card)
            else -> rounded(Palette.bg, dp(16))
        }
        b.stateListAnimator = null
        // Neo-Brutalism: bayangan 4dp di kanan bawah, jadi isi digeser agar tetap di tengah bidang
        if (Palette.neo) b.setPadding(dp(8), 0, dp(12), dp(4))
        pressable(b) { click() }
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

    fun openLink(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            toast("Tidak ada browser. Buka $url")
        }
    }

    fun openRepo() = openLink(GITHUB_URL)

    // ---------- Animasi ----------

    var quiet = false // true saat halaman digeser, agar tidak muncul dua kali

    /** Isi muncul bergantian dari bawah. */
    fun animateIn(group: ViewGroup) {
        if (quiet) return
        for (i in 0 until group.childCount) {
            val v = group.getChildAt(i)
            v.alpha = 0f
            v.translationY = dp(24).toFloat()
            v.animate().alpha(1f).translationY(0f).setDuration(280)
                .setStartDelay(minOf(i, 8) * 45L).setInterpolator(DecelerateInterpolator()).start()
        }
    }

    /** Efek mengecil saat ditekan; klik tetap diproses seperti biasa. */
    fun pressable(view: View, click: () -> Unit) {
        view.setOnClickListener { click() }
        view.setOnTouchListener { v, event ->
            val down = event.actionMasked == MotionEvent.ACTION_DOWN
            if (down || event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                val scale = if (down) 0.95f else 1f
                v.animate().scaleX(scale).scaleY(scale).setStartDelay(0).setDuration(110).start()
            }
            false
        }
    }

    /** Tombol berupa ikon bulat. */
    fun iconButton(glyph: Glyph, description: String, color: Int, background: Int, click: () -> Unit): LinearLayout {
        val box = column()
        box.gravity = Gravity.CENTER
        box.background = rounded(background, dp(22))
        box.addView(IconView(this, glyph, color), LinearLayout.LayoutParams(dp(22), dp(22)))
        box.contentDescription = description
        pressable(box) { click() }
        return box
    }

    fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private var dialog: Dialog? = null

    val dialogOpen: Boolean get() = dialog?.isShowing == true

    /** Popup konfirmasi; ikon, judul, dan warna mengikuti jenis tindakannya. */
    fun confirm(message: String, yes: () -> Unit) {
        fun starts(word: String) = message.startsWith(word)
        when {
            starts("Restart") -> popup(Glyph.RESTART, Palette.bad, "Restart router", message, "Restart", yes = yes)
            starts("Buka blokir") -> popup(Glyph.CHECK, Palette.accent, "Buka blokir", message, "Buka blokir", yes = yes)
            starts("Blokir") -> popup(Glyph.BLOCK, Palette.bad, "Blokir perangkat", message, "Blokir", yes = yes)
            starts("Hapus") -> popup(Glyph.BLOCK, Palette.bad, "Hapus", message, "Hapus", yes = yes)
            starts("Simpan") -> popup(Glyph.CHECK, Palette.accent, "Simpan perubahan", message, "Simpan", yes = yes)
            else -> popup(Glyph.INFO, Palette.accent, "Konfirmasi", message, "Lanjutkan", yes = yes)
        }
    }

    /** Kartu popup. Tanpa yesLabel hanya ada tombol Tutup. */
    fun popup(
        glyph: Glyph, color: Int, title: String, message: String,
        yesLabel: String? = null, autoClose: Int = 0, yes: () -> Unit = {}
    ) {
        dialog?.dismiss()
        val d = Dialog(this)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val box = column()
        box.background = glass(dp(28), Palette.solid, Palette.solid)
        box.setPadding(dp(22), dp(24), dp(22), dp(16))

        val circle = column()
        circle.gravity = Gravity.CENTER
        circle.background = rounded((color and 0x00FFFFFF) or 0x22000000, dp(32))
        circle.addView(IconView(this, glyph, color), LinearLayout.LayoutParams(dp(32), dp(32)))
        val circleSize = LinearLayout.LayoutParams(dp(64), dp(64))
        circleSize.gravity = Gravity.CENTER_HORIZONTAL
        circleSize.setMargins(0, 0, 0, dp(12))
        box.addView(circle, circleSize)

        label(box, title, 19f, bold = true).gravity = Gravity.CENTER
        val text = label(box, message, 14f, Palette.muted)
        // daftar berpoin lebih mudah dibaca rata kiri
        text.gravity = if (message.contains("\n\u2022")) Gravity.START else Gravity.CENTER
        text.setPadding(0, dp(6), 0, dp(16))

        val buttons = LinearLayout(this)
        fun half(name: String, background: Int, textColor: Int, click: () -> Unit) {
            val cell = column()
            cell.setPadding(dp(4), 0, dp(4), 0)
            val b = button(cell, name, textColor) {
                d.dismiss()
                click()
            }
            b.background = rounded(background, dp(16))
            b.setPadding(dp(8), 0, dp(8), 0) // tombol popup tanpa bayangan
            b.setTextColor(if (background == Palette.bg) textColor else Color.WHITE)
            buttons.addView(cell, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        half(if (yesLabel == null) "Tutup" else "Batal", Palette.bg, Palette.text) {}
        if (yesLabel != null) half(yesLabel, color, color, yes)
        box.addView(buttons)
        if (autoClose > 0) {
            val countdown = label(box, "", 11f, Palette.muted)
            countdown.gravity = Gravity.CENTER
            var left = autoClose
            val step = object : Runnable {
                override fun run() {
                    if (!d.isShowing) return
                    if (left == 0) {
                        d.dismiss()
                        return
                    }
                    countdown.text = "Tertutup otomatis dalam $left detik"
                    left--
                    countdown.postDelayed(this, 1000)
                }
            }
            countdown.post(step)
        }

        val scroll = ScrollView(this)
        scroll.addView(box)
        d.setContentView(scroll)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        // di Android 12 ke atas, latar di belakang popup dibuat buram
        if (Build.VERSION.SDK_INT >= 31) {
            d.window?.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            d.window?.attributes = d.window?.attributes?.apply { blurBehindRadius = dp(18) }
        }
        d.show()
        d.window?.setLayout((resources.displayMetrics.widthPixels * 0.86f).toInt(), WRAP)
        dialog = d

        // muncul membesar dengan sedikit pantulan
        box.scaleX = 0.8f
        box.scaleY = 0.8f
        box.alpha = 0f
        box.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(0).setDuration(260)
            .setInterpolator(OvershootInterpolator()).start()
    }

    fun size(bytes: Double): String {
        val units = listOf("B", "KB", "MB", "GB", "TB")
        var value = bytes
        var i = 0
        while (value >= 1024 && i < units.lastIndex) {
            value /= 1024
            i++
        }
        return String.format(Locale.US, "%.1f %s", value, units[i])
    }

    fun duration(seconds: Long): String {
        if (seconds < 0) return "--"
        val days = seconds / 86400
        val clock = String.format(Locale.US, "%02d:%02d:%02d", seconds % 86400 / 3600, seconds % 3600 / 60, seconds % 60)
        return if (days > 0) "$days hari $clock" else clock
    }
}
