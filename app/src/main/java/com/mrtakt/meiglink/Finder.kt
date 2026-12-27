package com.mrtakt.meiglink

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.media.AudioManager
import android.media.ToneGenerator
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout

// Pencari posisi router: sinyal langsung, grafik, dan bunyi yang makin cepat saat sinyal makin baik

private const val HISTORY = 60

private class LineView(context: Context, private val values: List<Float>) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        contentDescription = "Grafik kekuatan sinyal"
    }

    override fun onDraw(canvas: Canvas) {
        val step = width.toFloat() / HISTORY
        paint.strokeWidth = step * 0.7f
        values.forEachIndexed { i, q ->
            paint.color = qualityColor(q)
            val x = (HISTORY - values.size + i + 0.5f) * step
            canvas.drawLine(x, height.toFloat(), x, height - maxOf(0.03f, q) * height, paint)
        }
    }
}

fun MainActivity.finderPage() {
    content.removeAllViews()
    val screen = screenId
    val history = ArrayList<Float>()
    var quality = -1f
    var best = -999.0
    var sound = false
    var busy = false

    val gauge = card(content)
    val ring = RingView(this, 0f, Palette.accent, "--", "RSRP dBm")
    val size = LinearLayout.LayoutParams(dp(210), dp(210))
    size.gravity = Gravity.CENTER_HORIZONTAL
    gauge.addView(ring, size)
    val advice = label(gauge, "Membaca sinyal...", 15f, Palette.muted, true)
    advice.gravity = Gravity.CENTER

    val chart = card(content)
    val line = LineView(this, history)
    chart.addView(line, LinearLayout.LayoutParams(MATCH, dp(110)))
    val sinrText = row(chart, Glyph.SIGNAL, "SINR", "--")
    val bestText = row(chart, Glyph.UP, "Terbaik (RSRP)", "--")

    val options = card(content)
    val speaker = toggle(options, "Bunyi penunjuk", false)
    speaker.setOnCheckedChangeListener { _, on -> sound = on }
    label(content, "Pindahkan router perlahan, tunggu beberapa detik di tiap tempat, lalu pilih yang batangnya " +
        "paling tinggi. HP harus tetap tersambung ke Wi-Fi router.", 12f, Palette.muted)

    val poll = object : Runnable {
        override fun run() {
            if (screen != screenId || isFinishing) return
            if (visible && !busy) {
                busy = true
                request({ it.get("mnet_sysmode", "mnet_rsrp", "mnet_rsrq", "mnet_snr", "mnet_sinr") },
                    failed = {}, finished = { busy = false }, silent = true) { d ->
                    val values = signalValues(d)
                    val rsrp = values[0].text.replace(',', '.').toDoubleOrNull()
                    quality = if (rsrp == null) -1f
                    else if (values[3].text == "--") values[0].quality
                    else (values[0].quality + values[3].quality) / 2
                    history.add(maxOf(0f, quality))
                    if (history.size > HISTORY) history.removeAt(0)
                    line.invalidate()
                    ring.update(maxOf(0f, quality), qualityColor(quality), values[0].text, "RSRP dBm")
                    sinrText.text = "${values[3].text} dB"
                    if (rsrp != null && rsrp > best) best = rsrp
                    if (best > -999.0) bestText.text = String.format("%.1f dBm", best)
                    advice.text = when {
                        quality < 0 -> "Sinyal tidak terbaca"
                        quality >= 0.6f -> "Posisi bagus"
                        quality >= 0.35f -> "Cukup, coba geser"
                        else -> "Lemah, pindahkan router"
                    }
                }
            }
            handler.postDelayed(this, 1500)
        }
    }

    var tone: ToneGenerator? = null
    val beep = object : Runnable {
        override fun run() {
            if (screen != screenId || isFinishing) {
                tone?.release()
                tone = null
                return
            }
            if (sound && visible && quality >= 0) {
                if (tone == null) tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 70) }.getOrNull()
                tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 80)
            }
            // makin baik sinyalnya, makin rapat bunyinya
            handler.postDelayed(this, (1600 - maxOf(0f, quality) * 1400).toLong())
        }
    }
    poll.run()
    beep.run()
}
