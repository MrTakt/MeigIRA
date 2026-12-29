package com.mrtakt.meiglink

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.Window
import android.widget.LinearLayout
import java.util.Locale

// Nama panggilan perangkat (disimpan di HP)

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
