package com.mrtakt.meiglink

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.Window
import android.widget.LinearLayout
import org.json.JSONObject
import java.util.Locale

// Nama panggilan perangkat dan pemberitahuan perangkat baru (disimpan di HP)

private const val KNOWN = "known_macs"
private const val NOTIFY = "notify_new"

fun BaseActivity.nickname(mac: String): String = prefs.getString("alias_" + mac.uppercase(Locale.US), "") ?: ""

fun BaseActivity.renameDevice(mac: String, current: String, saved: () -> Unit) {
    val d = Dialog(this)
    d.requestWindowFeature(Window.FEATURE_NO_TITLE)
    val box = column()
    box.background = glass(dp(28), Palette.solid, Palette.solid)
    box.setPadding(dp(22), dp(22), dp(22), dp(14))
    label(box, "Nama panggilan", 18f, bold = true).gravity = Gravity.CENTER
    val name = input(box, "Kosongkan untuk memakai nama asli", current)
    button(box, "Simpan", Palette.accent, Glyph.CHECK) {
        prefs.edit().putString("alias_" + mac.uppercase(Locale.US), name.text.toString().trim().take(30)).apply()
        d.dismiss()
        saved()
    }
    button(box, "Batal", Palette.text) { d.dismiss() }
    d.setContentView(box)
    d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
    d.show()
    d.window?.setLayout((resources.displayMetrics.widthPixels * 0.86f).toInt(), WRAP)
}

fun MainActivity.notifyToggle() {
    val c = card(content)
    val s = toggle(c, "Beri tahu perangkat baru", prefs.getBoolean(NOTIFY, true))
    s.setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean(NOTIFY, on).apply() }
}

/**
 * Bandingkan daftar perangkat router dengan yang pernah terlihat.
 * Pertama kali hanya dicatat. Popup ditunda bila ada popup lain.
 */
fun MainActivity.watchNewDevices(finished: () -> Unit) {
    if (!prefs.getBoolean(NOTIFY, true)) {
        finished()
        return
    }
    request({ client ->
        val list = client.read("router_get_hosts_info").getJSONObject("data").getJSONArray("rt_hosts_list")
        (0 until list.length()).map { list.getJSONObject(it) }
    }, failed = {}, finished = finished, silent = true) { hosts: List<JSONObject> ->
        fun mac(h: JSONObject) = h.optString("rt_hosts_mac").uppercase(Locale.US)
        val saved = prefs.getString(KNOWN, "") ?: ""
        val known = saved.split(",").filter { it.isNotEmpty() }
        val fresh = hosts.filter { mac(it).isNotEmpty() && mac(it) !in known }
        if (fresh.isEmpty() || (saved.isNotEmpty() && dialogOpen)) return@request
        prefs.edit().putString(KNOWN, (known + fresh.map { mac(it) }).takeLast(300).joinToString(",")).apply()
        if (saved.isEmpty()) return@request
        val names = fresh.joinToString("\n") {
            nickname(mac(it)).ifEmpty { it.optString("rt_hosts_hostname").ifEmpty { "Tanpa nama" } } + " \u00B7 " + mac(it)
        }
        popup(Glyph.DEVICE, Palette.warn, "Perangkat baru tersambung", names, "Lihat") { open(Page.DEVICES) }
    }
}
