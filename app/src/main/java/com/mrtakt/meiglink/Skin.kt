package com.mrtakt.meiglink

import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

// Ciri khas tiap tema:
//   Aurora        kaca tembus pandang, latar bergerak, navigasi melayang
//   AMOLED        hitam, garis tipis, sudut tajam, judul huruf besar renggang
//   Material You  permukaan rata, bentuk serba bulat, navigasi menempel di bawah
//   Neo-Brutalism garis tebal, bayangan padat, blok warna terang

private val NEO_TILES = intArrayOf(0xFFFFC043.toInt(), 0xFFFF7A9C.toInt(), 0xFF45D6D0.toInt(), 0xFFC6EF62.toInt())

private fun MainActivity.spaced(text: TextView, spacing: Float) {
    text.isAllCaps = true
    text.letterSpacing = spacing
}

/** Judul halaman di kiri atas. */
fun MainActivity.styleTitle(title: TextView) {
    when (Palette.style) {
        "amoled" -> {
            title.textSize = 18f
            title.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            spaced(title, 0.2f)
        }
        "you" -> {
            title.textSize = 30f
            title.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        "neo" -> {
            title.textSize = 26f
            spaced(title, 0f)
        }
    }
}

/** Judul kelompok, misalnya pada halaman Menu. */
fun MainActivity.sectionTitle(parent: LinearLayout, name: String) {
    val t = label(parent, name, 13f, Palette.muted, true)
    t.setPadding(dp(8), 0, 0, dp(6))
    when (Palette.style) {
        "amoled" -> {
            t.textSize = 11f
            t.setTextColor(Palette.accent)
            spaced(t, 0.18f)
        }
        "you" -> {
            t.textSize = 15f
            t.setTextColor(Palette.accent)
        }
        "neo" -> {
            // label berbentuk stiker
            t.setTextColor(0xFF171717.toInt())
            t.background = rounded(if (Palette.dark) Palette.soften(NEO_TILES[3]) else NEO_TILES[3], dp(10))
            t.setPadding(dp(10), dp(4), dp(10), dp(4))
            val lp = LinearLayout.LayoutParams(WRAP, WRAP)
            lp.setMargins(dp(6), 0, 0, dp(8))
            t.layoutParams = lp
        }
    }
}

/** Tombol ikon pada halaman Menu. */
fun MainActivity.menuIcon(parent: LinearLayout, glyph: Glyph, index: Int) {
    val tile = column()
    tile.gravity = Gravity.CENTER
    var width = 40
    var height = 40
    var color = Palette.accent
    when (Palette.style) {
        "amoled" -> tile.background = rounded(Color.TRANSPARENT, dp(60)).apply { setStroke(dp(1), Palette.accent) }
        "you" -> {
            width = 44
            height = 34
            color = Palette.text
            tile.background = rounded(Palette.bg, dp(14))
        }
        "neo" -> {
            color = 0xFF171717.toInt()
            // mode gelap: warna sedikit diredam agar tidak menyilaukan
            val block = NEO_TILES[index % 4].let { if (Palette.dark) Palette.soften(it) else it }
            tile.background = surface(dp(18), block, block)
            tile.setPadding(0, 0, dp(4), dp(4))
            width = 44
            height = 44
        }
        else -> tile.background = rounded(soft(Palette.accent), dp(14))
    }
    tile.addView(IconView(this, glyph, color), LinearLayout.LayoutParams(dp(22), dp(22)))
    parent.addView(tile, LinearLayout.LayoutParams(dp(width), dp(height)))
}
