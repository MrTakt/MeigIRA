package com.mrtakt.meiglink

import kotlin.math.sin
import android.os.SystemClock
import android.graphics.Matrix
import android.graphics.BitmapShader
import android.content.res.Resources
import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.max
import kotlin.math.min

/** Warna tema kaca (glassmorphism). card dan bg tembus pandang di atas latar bergradasi. */
object Palette {
    var bgTop = 0
    var bgBottom = 0
    var card = 0      // lapisan kaca
    var cardEnd = 0
    var bg = 0        // bidang di dalam kaca: kolom isian, tombol biasa
    var border = 0    // garis tepi kaca
    var solid = 0     // popup, harus lebih pekat
    var text = 0
    var muted = 0
    var track = 0
    var accent = 0
    var dark = false
    var fill = 0      // isi tombol dan kartu utama (teks putih di atasnya)
    var fillEnd = 0
    var glows = intArrayOf()
    var moving = false // pendar latar bergerak (Aurora)
    var neo = false    // Neo-Brutalism: garis tepi tebal dan bayangan padat
    var shadow = 0
    var style = "aurora"
    var corner = 1f // pengali kelengkungan sudut
    val good = 0xFF12B886.toInt()
    val warn = 0xFFF59F00.toInt()
    val bad = 0xFFE5484D.toInt()
    val info = 0xFF4C6EF5.toInt()

    /** Pilihan warna: kunci, nama, warna dasar. */
    val colors = listOf(
        Triple("green", "Hijau", 0xFF0CA678.toInt()),
        Triple("blue", "Biru", 0xFF1C7ED6.toInt()),
        Triple("purple", "Ungu", 0xFF7048E8.toInt()),
        Triple("orange", "Oranye", 0xFFD9480F.toInt()),
        Triple("pink", "Merah muda", 0xFFD6336C.toInt())
    )

    /** Campur dua warna; part adalah porsi warna pertama. */
    private fun mix(color: Int, base: Int, part: Float): Int {
        fun channel(shift: Int) =
            (((color shr shift) and 0xFF) * part + ((base shr shift) and 0xFF) * (1 - part)).toInt()
        return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    /** Warna terang yang sedikit diredam untuk mode gelap. */
    fun soften(color: Int) = mix(color, 0xFF363949.toInt(), 0.82f)

    private fun alpha(color: Int, value: Int) = (color and 0x00FFFFFF) or (value shl 24)

    fun apply(dark: Boolean, style: String, colorKey: String, context: Context) {
        this.dark = dark
        fun pick(night: Long, day: Long) = (if (dark) night else day).toInt()
        val seed = colors.firstOrNull { it.first == colorKey }?.third ?: colors[0].third
        val black = 0xFF050708.toInt()
        val white = 0xFFFFFFFF.toInt()

        // dasar gaya kaca (Aurora), diwarnai sesuai pilihan
        bgTop = if (dark) mix(seed, black, 0.11f) else mix(seed, white, 0.14f)
        bgBottom = if (dark) mix(seed, black, 0.04f) else mix(seed, white, 0.06f)
        card = pick(0x24FFFFFF, 0xD9FFFFFF)
        cardEnd = pick(0x0DFFFFFF, 0x8CFFFFFF)
        bg = pick(0x17FFFFFF, 0x12143D30)
        border = pick(0x33FFFFFF, 0xE6FFFFFF)
        solid = if (dark) alpha(mix(seed, 0xFF161A1C.toInt(), 0.1f), 0xF5) else 0xF7FFFFFF.toInt()
        text = pick(0xFFEFF4F2, 0xFF10201B)
        muted = pick(0xFF9DABB3, 0xFF5B6B72)
        track = pick(0x26FFFFFF, 0x17143D30)
        accent = if (dark) mix(seed, white, 0.85f) else seed
        fill = alpha(seed, 0xF2)
        fillEnd = alpha(mix(seed, black, 0.7f), 0xD9)
        glows = IntArray(3) { seed and 0x00FFFFFF }

        this.style = style
        corner = when (style) {
            "amoled" -> 0.4f
            "you" -> 1.3f
            "neo" -> 0.55f
            else -> 1f
        }
        neo = style == "neo"
        moving = style == "aurora"
        if (neo) {
            bgTop = pick(0xFF262833, 0xFFF6F0DC)
            bgBottom = bgTop
            card = pick(0xFF363949, 0xFFFFFDF2)
            cardEnd = card
            bg = pick(0xFF464A5E, 0xFFF1EBD3)
            border = pick(0xFF0C0D12, 0xFF171717)
            solid = card
            text = pick(0xFFF4F1E6, 0xFF171717)
            muted = pick(0xFFC2C3CF, 0xFF5E5A4E)
            track = pick(0x55000000, 0x22171717)
            fill = seed
            fillEnd = seed
            shadow = border
            // warna aksen dicerahkan agar terbaca di kartu gelap
            if (dark) accent = mix(seed, white, 0.55f)
            glows = intArrayOf()
        }
        if (style == "amoled" && dark) {
            // hitam pekat tanpa pendar agar hemat baterai di layar AMOLED
            bgTop = 0xFF000000.toInt()
            bgBottom = bgTop
            // datar: kartu sehitam latar, hanya dibatasi garis tipis
            card = 0xFF000000.toInt()
            cardEnd = card
            bg = 0xFF141618.toInt()
            border = 0xFF2A2F32.toInt()
            solid = 0xFF151718.toInt()
            glows = intArrayOf()
        }
        if (style == "you") {
            // Material You: permukaan rata bernuansa warna pilihan, tanpa kaca
            bgTop = if (dark) mix(seed, 0xFF111213.toInt(), 0.06f) else mix(seed, white, 0.04f)
            bgBottom = bgTop
            card = if (dark) mix(seed, 0xFF1C1D1F.toInt(), 0.12f) else mix(seed, white, 0.11f)
            cardEnd = card
            bg = if (dark) mix(seed, 0xFF2A2C2E.toInt(), 0.2f) else mix(seed, white, 0.2f)
            border = 0
            solid = card
            fill = seed
            fillEnd = seed
            glows = intArrayOf()
            if (colorKey == "wallpaper" && Build.VERSION.SDK_INT >= 31) wallpaper(dark, context)
        }
    }

    /** Warna diambil dari wallpaper HP (Android 12 ke atas). */
    private fun wallpaper(dark: Boolean, context: Context) {
        fun color(night: Int, day: Int) = context.getColor(if (dark) night else day)
        bgTop = color(android.R.color.system_neutral1_900, android.R.color.system_neutral1_10)
        bgBottom = bgTop
        card = color(android.R.color.system_neutral1_800, android.R.color.system_accent1_50)
        cardEnd = card
        bg = color(android.R.color.system_neutral2_700, android.R.color.system_accent2_100)
        solid = card
        text = color(android.R.color.system_neutral1_50, android.R.color.system_neutral1_900)
        muted = color(android.R.color.system_neutral2_300, android.R.color.system_neutral2_600)
        accent = color(android.R.color.system_accent1_400, android.R.color.system_accent1_600)
        fill = context.getColor(android.R.color.system_accent1_600)
        fillEnd = fill
    }
}

/** Latar bergradasi dengan pendar warna, supaya lapisan kaca terlihat. */
class Backdrop : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dots = Paint()
    private var base: Shader? = null
    private var glows: List<Shader> = emptyList()
    private var drawnWidth = 0f
    private var drawnHeight = 0f
    private val matrix = Matrix()
    private val next = Runnable { invalidateSelf() }

    override fun draw(canvas: Canvas) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        // gradasi hanya dibuat ulang bila ukuran layar berubah
        if (w != drawnWidth || h != drawnHeight) {
            drawnWidth = w
            drawnHeight = h
            val alpha = if (Palette.dark) 0x66000000 else 0x70000000
            base = LinearGradient(0f, 0f, 0f, h, Palette.bgTop, Palette.bgBottom, Shader.TileMode.CLAMP)
            // tiap pendar dibuat di titik nol lalu digeser saat digambar
            glows = Palette.glows.mapIndexed { i, color ->
                RadialGradient(0f, 0f, w * RADIUS[i], color or alpha, color, Shader.TileMode.CLAMP)
            }
            if (Palette.neo) dots.shader = dotPattern()
        }
        paint.shader = base
        canvas.drawRect(0f, 0f, w, h, paint)
        // waktu dipakai bersama agar lapisan buram bergerak seirama dengan latar
        val t = if (Palette.moving) SystemClock.uptimeMillis() / 1000.0 else 0.0
        glows.forEachIndexed { i, shader ->
            val x = w * SPOT_X[i] + w * 0.3f * drift(t, i * 1.7, 0.31 + i * 0.07)
            val y = h * SPOT_Y[i] + h * 0.14f * drift(t, i * 2.9 + 1.0, 0.23 + i * 0.05)
            matrix.setTranslate(x, y)
            shader.setLocalMatrix(matrix)
            paint.shader = shader
            canvas.drawRect(0f, 0f, w, h, paint)
        }
        if (Palette.neo) canvas.drawRect(0f, 0f, w, h, dots)
        // sekitar 25 gambar per detik; berhenti sendiri saat layar tidak digambar
        if (Palette.moving && glows.isNotEmpty()) scheduleSelf(next, SystemClock.uptimeMillis() + 40)
    }

    /** Gabungan dua gelombang berbeda irama, sehingga geraknya terasa acak tetapi tetap halus. */
    private fun drift(t: Double, phase: Double, speed: Double): Float =
        if (!Palette.moving) 0f
        else ((sin(t * speed + phase) + 0.6 * sin(t * speed * 2.3 + phase * 3)) / 1.6).toFloat()

    private fun dotPattern(): Shader {
        val density = Resources.getSystem().displayMetrics.density
        val size = (18 * density).toInt()
        val tile = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val dot = Paint(Paint.ANTI_ALIAS_FLAG)
        dot.color = (Palette.border and 0x00FFFFFF) or 0x1F000000
        Canvas(tile).drawCircle(size / 2f, size / 2f, 1.5f * density, dot)
        return BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE

    private companion object {
        val SPOT_X = floatArrayOf(0.1f, 0.95f, 0.2f)
        val SPOT_Y = floatArrayOf(0.15f, 0.45f, 0.85f)
        val RADIUS = floatArrayOf(0.75f, 0.7f, 0.8f)
    }
}

/** Lingkaran statistik: progres 0..1 dengan nilai di tengah. */
class RingView(
    context: Context,
    private var progress: Float,
    private var color: Int,
    private var value: String,
    private var label: String
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()

    init {
        contentDescription = "$label $value"
    }

    private var animator: ValueAnimator? = null

    /** Perbarui isi; busur bergerak halus ke nilai baru. */
    fun update(progress: Float, color: Int, value: String, label: String = this.label) {
        this.color = color
        this.value = value
        this.label = label
        contentDescription = "$label $value"
        animateTo(progress)
    }

    private fun animateTo(target: Float) {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(progress, target).apply {
            duration = 700
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val target = progress
        progress = 0f
        animateTo(target)
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val size = min(width, height).toFloat()
        val stroke = size * 0.075f
        val cx = width / 2f
        val cy = height / 2f
        val r = (size - stroke) / 2f
        box.set(cx - r, cy - r, cx + r, cy + r)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = Palette.track
        canvas.drawArc(box, 135f, 270f, false, paint)
        paint.color = color
        if (progress > 0) canvas.drawArc(box, 135f, 270f * progress.coerceAtMost(1f), false, paint)

        // teks dikecilkan bila perlu agar selalu muat di dalam lingkaran
        fun text(t: String, textSize: Float, y: Float) {
            paint.textSize = textSize
            val room = size * 0.66f
            val wide = paint.measureText(t)
            if (wide > room) paint.textSize = textSize * room / wide
            canvas.drawText(t, cx, y, paint)
        }
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.color = Palette.text
        text(value, size * 0.17f, cy + size * 0.04f)
        paint.typeface = Typeface.DEFAULT
        paint.color = Palette.muted
        text(label, size * 0.085f, cy + size * 0.19f)
    }
}

/** Logo MeigLink hitam putih: mengikuti warna teks (hitam di mode terang, putih di mode gelap). */
class LogoView(context: Context) : View(context) {
    private val logo = context.getDrawable(R.drawable.logo_mark)!!.mutate().apply { setTint(Palette.text) }

    init {
        contentDescription = "Logo MeigLink"
    }

    override fun onDraw(canvas: Canvas) {
        val side = min(width, height).toFloat()
        val left = (width - side) / 2
        val top = (height - side) / 2
        logo.setBounds(left.toInt(), top.toInt(), (left + side).toInt(), (top + side).toInt())
        logo.draw(canvas)
    }
}

/** Grafik batang pemakaian harian, urut dari terlama ke hari ini. */
class BarsView(context: Context, private val values: DoubleArray) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        contentDescription = "Grafik pemakaian ${values.size} hari terakhir"
    }

    override fun onDraw(canvas: Canvas) {
        val highest = max(1.0, values.maxOrNull() ?: 1.0)
        val slot = width / values.size.toFloat()
        val h = height.toFloat()
        val radius = slot * 0.2f
        values.forEachIndexed { i, v ->
            val top = h - max((v / highest * h).toFloat(), 3f)
            paint.color = if (i == values.lastIndex) Palette.accent
            else (Palette.accent and 0x00FFFFFF) or 0x66000000
            canvas.drawRoundRect(
                RectF(i * slot + slot * 0.18f, top, (i + 1) * slot - slot * 0.18f, h), radius, radius, paint
            )
        }
    }
}

enum class Glyph {
    HOME, DEVICE, WIFI, SETTINGS, CHART, DOWN, UP, DATA, SIGNAL, TOWER, CLOCK, CALENDAR, RESTART, LOGOUT, BLOCK, CHECK,
    BACK, GRID, LOCK, INFO, SIM, SHIELD, PLUS,
    SUN, MOON, CODE, EYE, EYE_OFF, PING, TARGET, QR
}

/** Ikon garis yang dipakai di seluruh aplikasi, digambar pada bidang 24 x 24. */
class IconView(context: Context, private val glyph: Glyph, private val color: Int) : View(context) {
    override fun onDraw(canvas: Canvas) {
        val s = min(width, height) / 24f
        canvas.translate((width - 24 * s) / 2, (height - 24 * s) / 2)
        canvas.scale(s, s)
        draw(canvas, glyph, color)
    }

    companion object {
        fun bitmap(glyph: Glyph, color: Int, size: Int): Bitmap {
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.scale(size / 24f, size / 24f)
            draw(canvas, glyph, color)
            return bitmap
        }

        private fun draw(c: Canvas, glyph: Glyph, color: Int) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = color
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2f
            p.strokeCap = Paint.Cap.ROUND
            p.strokeJoin = Paint.Join.ROUND

            fun line(vararg xy: Float) {
                var i = 0
                while (i + 3 < xy.size) {
                    c.drawLine(xy[i], xy[i + 1], xy[i + 2], xy[i + 3], p)
                    i += 2
                }
            }
            fun arc(l: Float, t: Float, r: Float, b: Float, start: Float, sweep: Float) =
                c.drawArc(RectF(l, t, r, b), start, sweep, false, p)

            when (glyph) {
                Glyph.HOME -> {
                    line(3f, 11f, 12f, 3f, 21f, 11f)
                    line(5f, 10f, 5f, 21f, 19f, 21f, 19f, 10f)
                }
                Glyph.DEVICE -> {
                    c.drawRoundRect(RectF(3f, 4f, 21f, 17f), 2f, 2f, p)
                    line(8f, 21f, 16f, 21f)
                    line(12f, 17f, 12f, 21f)
                }
                Glyph.WIFI -> {
                    arc(0f, 5f, 24f, 29f, 225f, 90f)
                    arc(5f, 10f, 19f, 24f, 225f, 90f)
                    c.drawCircle(12f, 18f, 1f, p)
                }
                Glyph.SETTINGS -> for (i in 0..2) {
                    val y = 6f + i * 6
                    val x = if (i == 1) 15f else 9f
                    c.drawLine(3f, y, x - 3, y, p)
                    c.drawCircle(x, y, 2.5f, p)
                    c.drawLine(x + 3, y, 21f, y, p)
                }
                Glyph.CHART -> {
                    line(5f, 20f, 5f, 12f)
                    line(12f, 20f, 12f, 4f)
                    line(19f, 20f, 19f, 9f)
                }
                Glyph.DOWN -> {
                    line(12f, 4f, 12f, 20f)
                    line(6f, 14f, 12f, 20f, 18f, 14f)
                }
                Glyph.UP -> {
                    line(12f, 20f, 12f, 4f)
                    line(6f, 10f, 12f, 4f, 18f, 10f)
                }
                Glyph.DATA -> {
                    line(8f, 20f, 8f, 5f)
                    line(4f, 9f, 8f, 5f, 12f, 9f)
                    line(16f, 4f, 16f, 19f)
                    line(12f, 15f, 16f, 19f, 20f, 15f)
                }
                Glyph.SIGNAL -> for (i in 0..3) line(4 + i * 5.3f, 20f, 4 + i * 5.3f, 16f - i * 4)
                Glyph.TOWER -> {
                    line(7f, 21f, 12f, 9f, 17f, 21f)
                    line(9f, 16f, 15f, 16f)
                    arc(6f, 3f, 18f, 15f, 140f, 80f)
                    arc(6f, 3f, 18f, 15f, 320f, 80f)
                }
                Glyph.CLOCK -> {
                    c.drawCircle(12f, 12f, 9f, p)
                    line(12f, 7f, 12f, 12f, 16f, 14f)
                }
                Glyph.CALENDAR -> {
                    c.drawRoundRect(RectF(4f, 5f, 20f, 21f), 2f, 2f, p)
                    line(4f, 10f, 20f, 10f)
                    line(8f, 3f, 8f, 7f)
                    line(16f, 3f, 16f, 7f)
                }
                Glyph.RESTART -> {
                    arc(4f, 4f, 20f, 20f, 300f, 300f)
                    line(16f, 2f, 16f, 6f, 20f, 6f)
                }
                Glyph.LOGOUT -> {
                    line(10f, 4f, 4f, 4f, 4f, 20f, 10f, 20f)
                    line(9f, 12f, 20f, 12f)
                    line(16f, 8f, 20f, 12f, 16f, 16f)
                }
                Glyph.BLOCK -> {
                    c.drawCircle(12f, 12f, 9f, p)
                    line(6f, 6f, 18f, 18f)
                }
                Glyph.CHECK -> line(5f, 12f, 10f, 17f, 19f, 7f)
                Glyph.BACK -> line(15f, 5f, 8f, 12f, 15f, 19f)
                Glyph.GRID -> for (x in listOf(4f, 14f)) for (y in listOf(4f, 14f))
                    c.drawRoundRect(RectF(x, y, x + 6, y + 6), 1.5f, 1.5f, p)
                Glyph.LOCK -> {
                    c.drawRoundRect(RectF(5f, 11f, 19f, 21f), 2f, 2f, p)
                    line(8f, 11f, 8f, 8f)
                    line(16f, 11f, 16f, 8f)
                    arc(8f, 4f, 16f, 12f, 180f, 180f)
                }
                Glyph.INFO -> {
                    c.drawCircle(12f, 12f, 9f, p)
                    line(12f, 11f, 12f, 17f)
                    line(12f, 7f, 12f, 7.2f)
                }
                Glyph.SIM -> {
                    line(6f, 3f, 14f, 3f, 19f, 8f, 19f, 21f, 5f, 21f, 5f, 4f, 6f, 3f)
                    c.drawRoundRect(RectF(8f, 11f, 16f, 17f), 1f, 1f, p)
                }
                Glyph.SHIELD -> line(12f, 3f, 19f, 6f, 18f, 15f, 12f, 21f, 6f, 15f, 5f, 6f, 12f, 3f)
                Glyph.SUN -> {
                    c.drawCircle(12f, 12f, 4f, p)
                    line(12f, 2f, 12f, 4f)
                    line(12f, 20f, 12f, 22f)
                    line(2f, 12f, 4f, 12f)
                    line(20f, 12f, 22f, 12f)
                    line(5f, 5f, 6.5f, 6.5f)
                    line(17.5f, 17.5f, 19f, 19f)
                    line(19f, 5f, 17.5f, 6.5f)
                    line(5f, 19f, 6.5f, 17.5f)
                }
                Glyph.MOON -> {
                    arc(3f, 3f, 21f, 21f, 30f, 240f)
                    arc(9f, -3f, 27f, 15f, 90f, 120f)
                }
                Glyph.CODE -> {
                    line(8f, 7f, 3f, 12f, 8f, 17f)
                    line(16f, 7f, 21f, 12f, 16f, 17f)
                    line(14f, 5f, 10f, 19f)
                }
                Glyph.EYE, Glyph.EYE_OFF -> {
                    arc(2f, 6f, 22f, 26f, 217f, 106f)
                    arc(2f, -2f, 22f, 18f, 37f, 106f)
                    c.drawCircle(12f, 12f, 3f, p)
                    if (glyph == Glyph.EYE_OFF) line(4f, 4f, 20f, 20f)
                }
                Glyph.PING -> line(2f, 13f, 6f, 13f, 9f, 5f, 14f, 20f, 17f, 11f, 22f, 11f)
                Glyph.TARGET -> {
                    c.drawCircle(12f, 12f, 8f, p)
                    c.drawCircle(12f, 12f, 3f, p)
                    line(12f, 1f, 12f, 4f)
                    line(12f, 20f, 12f, 23f)
                    line(1f, 12f, 4f, 12f)
                    line(20f, 12f, 23f, 12f)
                }
                Glyph.QR -> {
                    for ((x, y) in listOf(3f to 3f, 15f to 3f, 3f to 15f))
                        c.drawRoundRect(RectF(x, y, x + 6, y + 6), 1f, 1f, p)
                    line(15f, 15f, 15f, 18f)
                    line(18f, 21f, 21f, 21f, 21f, 15f)
                }
                Glyph.PLUS -> {
                    line(12f, 5f, 12f, 19f)
                    line(5f, 12f, 19f, 12f)
                }
            }
        }
    }
}
