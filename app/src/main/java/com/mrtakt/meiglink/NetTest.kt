package com.mrtakt.meiglink

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.max

// Halaman Speedtest dan Ping, serta komponen tampilan yang dipakai keduanya

fun MainActivity.speedtestPage() {
    content.removeAllViews()
    stopSpeedtest()
    speedTab(content)
}

fun MainActivity.pingPage() {
    content.removeAllViews()
    stopPing()
    pingTab(content)
}

/** Tombol pilihan berbentuk kapsul; lebarnya dibagi rata dalam satu baris. */
fun MainActivity.pill(parent: LinearLayout, name: String, active: Boolean, click: () -> Unit) {
    val t = TextView(this)
    t.text = name
    t.textSize = 14f
    t.gravity = Gravity.CENTER
    t.setTextColor(if (active) Color.WHITE else Palette.muted)
    t.background = rounded(if (active) Palette.accent else Palette.bg, dp(14))
    pressable(t) { click() }
    val lp = LinearLayout.LayoutParams(0, dp(40), 1f)
    lp.setMargins(dp(3), dp(3), dp(3), dp(3))
    parent.addView(t, lp)
}

fun MainActivity.tileRow(parent: LinearLayout): LinearLayout {
    val line = LinearLayout(this)
    val lp = LinearLayout.LayoutParams(MATCH, WRAP)
    lp.setMargins(0, 0, 0, dp(8))
    parent.addView(line, lp)
    return line
}

/** Kotak angka kecil; mengembalikan teks angkanya agar bisa diperbarui. */
fun MainActivity.tile(parent: LinearLayout, glyph: Glyph, name: String): TextView {
    val box = column()
    box.gravity = Gravity.CENTER_HORIZONTAL
    box.background = surface(dp(18))
    box.setPadding(dp(6), dp(12), dp(6), dp(10))
    box.addView(IconView(this, glyph, Palette.accent), LinearLayout.LayoutParams(dp(18), dp(18)))
    val value = label(box, "--", 18f, bold = true)
    value.gravity = Gravity.CENTER
    value.setSingleLine(true)
    label(box, name, 11f, Palette.muted).gravity = Gravity.CENTER
    val lp = LinearLayout.LayoutParams(0, WRAP, 1f)
    lp.setMargins(dp(3), 0, dp(3), 0)
    parent.addView(box, lp)
    return value
}

/** Grafik batang waktu balasan ping, satu batang per balasan. */
class PingBars(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val values = ArrayList<Double>()

    fun add(value: Double) {
        values.add(value)
        contentDescription = "Grafik ${values.size} balasan ping"
        invalidate()
    }

    fun clear() {
        values.clear()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        paint.color = Palette.track
        canvas.drawRect(0f, h - 2f, width.toFloat(), h, paint)
        if (values.isEmpty()) return
        val highest = max(1.0, values.maxOrNull() ?: 1.0)
        val slot = width / max(values.size, 10).toFloat()
        values.forEachIndexed { i, v ->
            paint.color = if (v < 150) Palette.accent else Palette.warn
            val top = h - max((v / highest * h).toFloat(), 4f)
            canvas.drawRoundRect(RectF(i * slot + slot * 0.18f, top, (i + 1) * slot - slot * 0.18f, h), slot * 0.2f, slot * 0.2f, paint)
        }
    }
}
