package com.mrtakt.meiglink

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout

// QR Wi-Fi: tamu cukup memindai untuk tersambung

private class QrView(context: Context, private val grid: Array<BooleanArray>) : View(context) {
    private val paint = Paint()

    init {
        contentDescription = "Kode QR Wi-Fi"
    }

    override fun onDraw(canvas: Canvas) {
        val cells = grid.size + 8 // termasuk tepi putih 4 kotak
        val cell = minOf(width, height) / cells
        val left = (width - cell * cells) / 2
        val top = (height - cell * cells) / 2
        fun square(x: Int, y: Int, side: Int) = canvas.drawRect(
            (left + x * cell).toFloat(), (top + y * cell).toFloat(),
            (left + (x + side) * cell).toFloat(), (top + (y + side) * cell).toFloat(), paint
        )
        paint.color = Color.WHITE
        square(0, 0, cells)
        paint.color = Color.BLACK
        for (y in grid.indices) for (x in grid.indices) if (grid[y][x]) square(x + 4, y + 4, 1)
    }
}

/** Router mengirim sebagian tanda baca sebagai entitas HTML. */
private fun plain(value: String) = value.replace("&#39;", "'").replace("&quot;", "\"")
    .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")

fun MainActivity.wifiQrPage() {
    val fields = listOf("wifi_state_", "wifi_ssid_", "wifi_security_", "xmg_wifi_psk_", "wifi_broadcast_ssid_")
    val keys = (0..1).flatMap { i -> fields.map { it + i } }
    read(*keys.toTypedArray()) { d ->
        var shown = 0
        for (i in listOf(1, 0)) {
            if (d.optString("wifi_state_$i") != "ap_enable") continue
            val ssid = plain(d.optString("wifi_ssid_$i"))
            val password = plain(d.optString("wifi_psk_$i"))
            val open = d.optString("wifi_security_$i") == "open"
            if (ssid.isEmpty() || (!open && password.isEmpty())) continue
            val hidden = d.optString("wifi_broadcast_ssid_$i") == "hidden"
            val grid = Qr.encode(Qr.wifi(ssid, password, open, hidden)) ?: continue
            shown++
            val c = card(content)
            heading(c, Glyph.WIFI, if (i == 0) "5 GHz" else "2.4 GHz")
            val size = LinearLayout.LayoutParams(dp(240), dp(240))
            size.gravity = Gravity.CENTER_HORIZONTAL
            c.addView(QrView(this, grid), size)
            label(c, ssid, 17f, bold = true).gravity = Gravity.CENTER
        }
        if (shown == 0) label(content, "Tidak ada Wi-Fi aktif yang bisa dibuatkan QR.", 14f, Palette.muted)
        else label(content, "Siapa pun yang memindai QR ini bisa masuk ke Wi-Fi Anda.", 12f, Palette.muted)
    }
}
