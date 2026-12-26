package id.router.meig

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import kotlin.math.max
import kotlin.math.min

/** Warna tema aplikasi. */
object Palette {
    var bg = 0
    var card = 0
    var text = 0
    var muted = 0
    var track = 0
    var accent = 0
    val good = 0xFF12B886.toInt()
    val warn = 0xFFF59F00.toInt()
    val bad = 0xFFE5484D.toInt()

    val accentNames = listOf("Biru", "Hijau", "Ungu", "Oranye")
    private val accents = listOf(0xFF3D5AFE, 0xFF0CA678, 0xFF7950F2, 0xFFE8590C).map { it.toInt() }

    fun apply(dark: Boolean, accentIndex: Int) {
        bg = (if (dark) 0xFF0F1115 else 0xFFF5F6F8).toInt()
        card = (if (dark) 0xFF1A1D23 else 0xFFFFFFFF).toInt()
        text = (if (dark) 0xFFECEEF2 else 0xFF16181D).toInt()
        muted = 0xFF8A909C.toInt()
        track = (if (dark) 0xFF2A2E37 else 0xFFE9EBF0).toInt()
        accent = accents.getOrElse(accentIndex) { accents[0] }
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

    fun update(progress: Float, color: Int, value: String, label: String = this.label) {
        this.progress = progress
        this.color = color
        this.value = value
        this.label = label
        contentDescription = "$label $value"
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val size = min(width, height).toFloat()
        val stroke = size * 0.085f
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

        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.color = Palette.text
        paint.textSize = size * 0.2f
        canvas.drawText(value, cx, cy + size * 0.06f, paint)
        paint.typeface = Typeface.DEFAULT
        paint.color = Palette.muted
        paint.textSize = size * 0.11f
        canvas.drawText(label, cx, cy + size * 0.24f, paint)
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
    BACK, GRID, LOCK, INFO, SIM, SHIELD, PLUS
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
                Glyph.PLUS -> {
                    line(12f, 5f, 12f, 19f)
                    line(5f, 12f, 19f, 12f)
                }
            }
        }
    }
}
