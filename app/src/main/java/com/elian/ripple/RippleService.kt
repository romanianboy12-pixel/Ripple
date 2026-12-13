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
import kotlin.math.sin

class RippleService : AccessibilityService() {
    private lateinit var wm: WindowManager
    private var touched = false

    private val rec = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> touched = false
                Intent.ACTION_USER_PRESENT -> {
                    if (!touched) show()
                    touched = false
                }
            }
        }
    }

    override fun onServiceConnected() {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(rec, f)
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e?.eventType == AccessibilityEvent.TYPE_TOUCH_INTERACTION_START) {
            touched = true
        }
    }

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
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val rgb = 0x4FC3F7
    private var t = 0f

    fun start(done: () -> Unit) {
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1500
            addUpdateListener { t = it.animatedValue as Float; invalidate() }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: Animator) { done() }
            })
            start()
        }
    }

    override fun onDraw(c: Canvas) {
        val cx = width.toFloat()
        val cy = height * 0.38f
        val max = hypot(width.toFloat(), height.toFloat()) * 0.85f

        val gr = 260f * (1f - t) + 1f
        val ga = ((1f - t) * 120).toInt()
        glow.shader = RadialGradient(
            cx, cy, gr,
            intArrayOf((ga shl 24) or rgb, rgb),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, gr, glow)

        for (i in 0..3) {
            val tt = ((t - i * 0.12f) / 0.64f).coerceIn(0f, 1f)
            if (tt <= 0f) continue
            val eased = 1f - (1f - tt) * (1f - tt) * (1f - tt)
            val fade = 1f - tt
            val wobble = sin(tt * 25f + i) * 7f * fade
            val r = max * eased + wobble
            if (r < 2f) continue

            val fa = (fade * 70).toInt()
            fill.shader = RadialGradient(
                cx, cy, r,
                intArrayOf(rgb, rgb, (fa shl 24) or rgb),
                floatArrayOf(0f, 0.65f, 1f),
                Shader.TileMode.CLAMP
            )
            c.drawCircle(cx, cy, r, fill)

            ring.strokeWidth = 14f * fade + 2f
            ring.color = (((fade * 230).toInt()) shl 24) or 0xB3E5FC
            c.drawCircle(cx, cy, r, ring)
        }
    }
}
