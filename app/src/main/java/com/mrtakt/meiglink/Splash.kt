package com.mrtakt.meiglink

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import kotlin.math.min

// Splash screen: huruf m tergambar, titiknya muncul dan memancarkan sinyal, lalu nama aplikasi naik.

private const val DURATION = 1900L

/** Tampilkan di atas seluruh layar; halaman di bawahnya tetap dimuat selama animasi. */
fun Activity.showSplash() {
    val root = window.decorView as ViewGroup
    val splash = SplashView(this) { view ->
        view.animate().alpha(0f).setDuration(280).withEndAction { root.removeView(view) }.start()
    }
    root.addView(splash, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
}

private class SplashView(context: Context, private val done: (View) -> Unit) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var time = 0f // 0..1
    private var animator: ValueAnimator? = null

    // bentuk sama dengan drawable/logo_mark.xml
    private val arches = listOf(30f to 54f, 54f to 78f).map { (left, right) ->
        Path().apply {
            moveTo(left, 72f)
            lineTo(left, 52f)
            arcTo(left, 40f, right, 64f, 180f, 180f, false)
            lineTo(right, 72f)
        }
    }

    init {
        isClickable = true // sentuhan tidak tembus ke halaman di bawahnya
        contentDescription = APP_NAME
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = DURATION
            interpolator = LinearInterpolator()
            addUpdateListener {
                time = it.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) = done(this@SplashView)
            })
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.removeAllListeners()
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    /** Kemajuan satu bagian animasi, 0..1, dengan perlambatan di akhir. */
    private fun part(from: Float, to: Float): Float {
        val x = ((time - from) / (to - from)).coerceIn(0f, 1f)
        return 1 - (1 - x) * (1 - x) * (1 - x)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.BLACK)
        val unit = min(width, height) / 130f
        canvas.save()
        canvas.translate(width / 2f - 54f * unit, height / 2f - 60f * unit)
        canvas.scale(unit, unit)

        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = Color.WHITE
        paint.strokeWidth = 9f
        arches.forEachIndexed { i, arch ->
            val progress = part(0.04f + i * 0.14f, 0.42f + i * 0.14f)
            if (progress > 0f) {
                val measure = PathMeasure(arch, false)
                val drawn = Path()
                measure.getSegment(0f, measure.length * progress, drawn, true)
                canvas.drawPath(drawn, paint)
            }
        }

        // gelombang sinyal dari titik
        paint.strokeWidth = 1.4f
        for (i in 0..1) {
            val wave = part(0.55f + i * 0.1f, 0.88f + i * 0.1f)
            if (wave > 0f && wave < 1f) {
                paint.alpha = ((1 - wave) * 160).toInt()
                canvas.drawCircle(54f, 31f, 5f + wave * 24f, paint)
            }
        }

        // titik muncul dengan sedikit pantulan
        paint.alpha = 255
        paint.style = Paint.Style.FILL
        val pop = ((time - 0.46f) / 0.18f).coerceIn(0f, 1f)
        val bounce = if (pop < 0.7f) pop / 0.7f * 1.3f else 1.3f - (pop - 0.7f) / 0.3f * 0.3f
        canvas.drawCircle(54f, 31f, 4.5f * bounce, paint)

        val name = part(0.6f, 0.85f)
        paint.alpha = (name * 255).toInt()
        paint.textSize = 12f
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(APP_NAME, 54f, 96f - name * 4f, paint)
        canvas.restore()
    }
}
