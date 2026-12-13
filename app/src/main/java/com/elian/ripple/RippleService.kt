package com.elian.ripple

import android.accessibilityservice.AccessibilityService
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.*
import android.graphics.*
import android.view.*
import android.view.accessibility.AccessibilityEvent
import kotlin.math.hypot

class RippleService : AccessibilityService() {
    private lateinit var wm: WindowManager
    private val rec = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_USER_PRESENT) show()
        }
    }

    override fun onServiceConnected() {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        registerReceiver(rec, IntentFilter(Intent.ACTION_USER_PRESENT))
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        unregisterReceiver(rec)
        super.onDestroy()
    }

    private fun show() {
        val v = RippleView(this)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        wm.addView(v, lp)
        v.start { wm.removeView(v) }
    }
}

class RippleView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 10f
        color = 0xFF4FC3F7.toInt()
    }
    private var t = 0f

    fun start(done: () -> Unit) {
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1000
            addUpdateListener { t = it.animatedValue as Float; invalidate() }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: Animator) { done() }
            })
            start()
        }
    }

    override fun onDraw(c: Canvas) {
        val max = hypot(width.toFloat(), height.toFloat()) * 0.8f
        val cy = height * 0.38f
        for (i in 0..2) {
            val tt = (t - i * 0.15f).coerceIn(0f, 1f)
            if (tt <= 0f) continue
            p.alpha = ((1 - tt) * 255).toInt()
            c.drawCircle(width.toFloat(), cy, max * tt, p)
        }
    }
}
