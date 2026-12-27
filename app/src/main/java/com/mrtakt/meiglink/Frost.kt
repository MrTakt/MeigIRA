package com.mrtakt.meiglink

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

private const val SHRINK = 10f

/**
 * Kaca buram: menggambar isi di belakangnya dalam ukuran kecil, dihaluskan, lalu diperbesar.
 * Berjalan di semua versi Android (7.0 ke atas).
 */
class Frost(context: Context, private val source: View, private val tint: Int, private val radius: Float) :
    View(context) {
    private val backdrop = Backdrop()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shape = Path()
    private var small: Bitmap? = null

    override fun onDraw(canvas: Canvas) {
        if (width == 0 || height == 0 || source.width == 0) return
        val w = maxOf(1, (width / SHRINK).toInt())
        val h = maxOf(1, (height / SHRINK).toInt())
        val bitmap = small?.takeIf { it.width == w && it.height == h }
            ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { small = it }

        val mine = IntArray(2)
        val theirs = IntArray(2)
        val screen = IntArray(2)
        getLocationInWindow(mine)
        source.getLocationInWindow(theirs)
        rootView.getLocationInWindow(screen)

        val off = Canvas(bitmap)
        off.scale(w.toFloat() / width, h.toFloat() / height)
        off.save()
        off.translate((screen[0] - mine[0]).toFloat(), (screen[1] - mine[1]).toFloat())
        backdrop.setBounds(0, 0, rootView.width, rootView.height)
        backdrop.draw(off)
        off.restore()
        off.translate(
            (theirs[0] - mine[0] - source.scrollX).toFloat(), (theirs[1] - mine[1] - source.scrollY).toFloat()
        )
        source.draw(off)
        smooth(bitmap)

        val area = RectF(0f, 0f, width.toFloat(), height.toFloat())
        shape.reset()
        shape.addRoundRect(area, radius, radius, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(shape)
        canvas.drawBitmap(bitmap, null, area, paint)
        fill.color = tint
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
        canvas.restore()
    }

    /** Rata-rata dengan tetangga, mendatar lalu tegak. */
    private fun smooth(bitmap: Bitmap) {
        val w = bitmap.width
        val h = bitmap.height
        var from = IntArray(w * h)
        var to = IntArray(w * h)
        bitmap.getPixels(from, 0, w, 0, 0, w, h)
        for (vertical in listOf(false, true)) {
            for (y in 0 until h) for (x in 0 until w) {
                var a = 0
                var r = 0
                var g = 0
                var b = 0
                for (d in -2..2) {
                    val px = if (vertical) x else (x + d).coerceIn(0, w - 1)
                    val py = if (vertical) (y + d).coerceIn(0, h - 1) else y
                    val c = from[py * w + px]
                    a += c ushr 24
                    r += (c ushr 16) and 0xFF
                    g += (c ushr 8) and 0xFF
                    b += c and 0xFF
                }
                to[y * w + x] = ((a / 5) shl 24) or ((r / 5) shl 16) or ((g / 5) shl 8) or (b / 5)
            }
            val swap = from
            from = to
            to = swap
        }
        bitmap.setPixels(from, 0, w, 0, 0, w, h)
    }
}
