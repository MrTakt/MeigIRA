package com.mrtakt.meiglink

import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ProgressBar
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// Riwayat speedtest, disimpan di HP (maksimal 100 hasil)

private const val KEY = "speed_history"

private fun MainActivity.entries(): List<JSONObject> {
    val saved = runCatching { JSONArray(prefs.getString(KEY, "[]")) }.getOrElse { JSONArray() }
    return (0 until saved.length()).map { saved.getJSONObject(it) }
}

fun MainActivity.addSpeedResult(ping: Long, down: Double, up: Double) {
    val item = JSONObject().put("t", System.currentTimeMillis()).put("ping", ping).put("down", down).put("up", up)
    val all = JSONArray()
    for (entry in (entries() + item).takeLast(100)) all.put(entry)
    prefs.edit().putString(KEY, all.toString()).apply()
}

/** Kartu riwayat: hasil terakhir dan rata-rata unduh per jam. */
fun MainActivity.speedHistory(box: LinearLayout) {
    box.removeAllViews()
    val all = entries()
    if (all.isEmpty()) return

    fun hourOf(time: Long) = Calendar.getInstance().apply { timeInMillis = time }.get(Calendar.HOUR_OF_DAY)
    val hours = all.groupBy { hourOf(it.optLong("t")) }
        .map { (hour, list) -> Triple(hour, list.sumOf { it.optDouble("down") } / list.size, list.size) }
        .sortedBy { it.first }
    val top = maxOf(1.0, hours.maxOf { it.second })

    val perHour = card(box)
    heading(perHour, Glyph.CLOCK, "Rata-rata unduh per jam")
    for ((hour, average, count) in hours) {
        val line = LinearLayout(this)
        line.gravity = Gravity.CENTER_VERTICAL
        label(line, String.format(Locale.US, "%02d.00", hour), 12f, Palette.muted)
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        bar.max = 100
        bar.progress = (average * 100 / top).toInt()
        val lp = LinearLayout.LayoutParams(0, dp(10), 1f)
        lp.setMargins(dp(10), 0, dp(10), 0)
        line.addView(bar, lp)
        label(line, String.format(Locale.US, "%.1f Mbps (%dx)", average, count), 12f)
        perHour.addView(line)
    }

    val recent = card(box)
    heading(recent, Glyph.CHART, "10 hasil terakhir")
    val time = SimpleDateFormat("dd/MM HH:mm", Locale.US)
    for (entry in all.takeLast(10).reversed()) {
        row(recent, Glyph.CLOCK, time.format(Date(entry.optLong("t"))), String.format(
            Locale.US, "\u2193 %.1f  \u2191 %.1f  %d ms",
            entry.optDouble("down"), entry.optDouble("up"), entry.optLong("ping")))
    }
    button(recent, "Hapus riwayat", Palette.bad, Glyph.BLOCK) {
        popup(Glyph.BLOCK, Palette.bad, "Hapus riwayat", "Semua riwayat speedtest di HP ini dihapus.", "Hapus") {
            prefs.edit().putString(KEY, "[]").apply()
            speedHistory(box)
        }
    }
}
