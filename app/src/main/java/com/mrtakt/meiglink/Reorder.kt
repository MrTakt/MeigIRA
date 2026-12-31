package com.mrtakt.meiglink

import android.annotation.SuppressLint
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView

// Kartu Beranda bisa dipindah: tahan sebuah kartu, geser, lalu lepaskan. Urutannya disimpan di HP.

private const val ORDER = "home_order"

private fun LinearLayout.cards(): List<View> = (0 until childCount).map { getChildAt(it) }.filter { it.tag is String }

/** Susun kartu sesuai urutan tersimpan; kartu yang belum tercatat ditaruh di akhir. */
private fun MainActivity.arrange(box: LinearLayout, order: List<String>) {
    val sorted = box.cards().sortedBy { order.indexOf(it.tag as String).let { i -> if (i < 0) order.size else i } }
    sorted.forEach { box.removeView(it) }
    sorted.forEachIndexed { i, v -> box.addView(v, i) }
}

fun MainActivity.reorderable(box: LinearLayout) {
    val original = box.cards().map { it.tag as String }
    arrange(box, prefs.getString(ORDER, "").orEmpty().split(","))
    box.cards().forEach { drag(box, it) }
    label(box, "Tahan lalu geser kartu untuk mengatur urutan.", 12f, Palette.muted).gravity = Gravity.CENTER
    val reset = label(box, "Kembalikan urutan awal", 13f, Palette.accent, true)
    reset.gravity = Gravity.CENTER
    reset.setPadding(0, dp(8), 0, dp(12))
    pressable(reset) {
        prefs.edit().remove(ORDER).apply()
        arrange(box, original)
    }
}

@SuppressLint("ClickableViewAccessibility")
private fun MainActivity.drag(box: LinearLayout, card: View) {
    var dragging = false
    var lastY = 0f
    var startY = 0f
    var startScroll = 0
    var from = 0
    var to = 0

    fun scroller() = box.parent?.parent as? ScrollView

    /** Geser kartu lain untuk memberi tempat bagi kartu yang sedang dipegang. */
    fun makeRoom(cards: List<View>) {
        val center = card.top + card.translationY + card.height / 2f
        to = cards.count { it !== card && it.top + it.height / 2f < center }
        val margin = (card.layoutParams as LinearLayout.LayoutParams).bottomMargin
        val room = (card.height + margin).toFloat()
        cards.forEachIndexed { i, other ->
            if (other === card) return@forEachIndexed
            val move = when {
                i in (from + 1)..to -> -room
                i in to until from -> room
                else -> 0f
            }
            other.animate().translationY(move).setDuration(150).setStartDelay(0).start()
        }
    }

    card.setOnLongClickListener {
        dragging = true
        startY = lastY
        startScroll = scroller()?.scrollY ?: 0
        from = box.cards().indexOf(card)
        to = from
        card.parent.requestDisallowInterceptTouchEvent(true)
        card.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        card.animate().scaleX(1.03f).scaleY(1.03f).alpha(0.92f).setDuration(120).start()
        card.translationZ = dp(8).toFloat()
        true
    }

    card.setOnTouchListener { v, event ->
        lastY = event.rawY
        val action = event.actionMasked
        val ended = action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
        if (!dragging) {
            if (action == MotionEvent.ACTION_DOWN || ended) {
                val scale = if (ended) 1f else 0.97f
                v.animate().scaleX(scale).scaleY(scale).setStartDelay(0).setDuration(110).start()
            }
            false
        } else {
            if (action == MotionEvent.ACTION_MOVE) {
                val scroll = scroller()
                if (scroll != null) {
                    val screen = resources.displayMetrics.heightPixels
                    if (event.rawY > screen - dp(150)) scroll.scrollBy(0, dp(10))
                    else if (event.rawY < dp(120)) scroll.scrollBy(0, -dp(10))
                }
                card.translationY = event.rawY - startY + (scroll?.scrollY ?: 0) - startScroll
                makeRoom(box.cards())
            } else if (ended) {
                dragging = false
                v.isPressed = false
                // susunan diubah sesudah sentuhan selesai diproses
                box.post {
                    val cards = box.cards().toMutableList()
                    cards.remove(card)
                    cards.add(to.coerceIn(0, cards.size), card)
                    cards.forEach {
                        it.animate().cancel()
                        it.translationY = 0f
                        it.translationZ = 0f
                        it.scaleX = 1f
                        it.scaleY = 1f
                        it.alpha = 1f
                    }
                    val order = cards.map { it.tag as String }
                    prefs.edit().putString(ORDER, order.joinToString(",")).apply()
                    arrange(box, order)
                }
            }
            true
        }
    }
}
