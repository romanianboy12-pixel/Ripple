package com.elian.ripple

import android.accessibilityservice.AccessibilityService
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.*
import android.graphics.*
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.*
import android.view.accessibility.AccessibilityEvent
import kotlin.math.hypot

class RippleService : AccessibilityService() {
    private lateinit var wm: WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var last = 0L

    // cat asteapta pana face screenshot (ms)
    private val delayMs = 400L

    private val rec = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val now = System.currentTimeMillis()
            if (now - last < 3000) return
            last = now
            handler.postDelayed({ show() }, delayMs)
        }
    }

    override fun onServiceConnected() {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val f = IntentFilter("com.elian.ripple.SHOW")
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(rec, f, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(rec, f)
        }
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        unregisterReceiver(rec)
        super.onDestroy()
    }

    private fun show() {
        if (Build.VERSION.SDK_INT < 33) return
        takeScreenshot(
            Display.DEFAULT_DISPLAY,
            mainExecutor,
            object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                    val hb = result.hardwareBuffer
                    val bmp = Bitmap.wrapHardwareBuffer(hb, result.colorSpace)
                    hb.close()
                    if (bmp != null) showOverlay(bmp)
                }

                override fun onFailure(errorCode: Int) {}
            }
        )
    }

    private fun showOverlay(bmp: Bitmap) {
        val v = RippleView(this, bmp)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        wm.addView(v, lp)
        v.start {
            wm.removeView(v)
            bmp.recycle()
        }
    }
}

class RippleView(c: Context, private val bmp: Bitmap) : View(c) {
    private val agsl = """
        uniform shader image;
        uniform float2 center;
        uniform float time;
        uniform float maxR;
        uniform float scale;

        half4 main(float2 p) {
            float2 d = p - center;
            float dist = length(d);
            float w = 85.0;
            float x = dist - time * maxR;
            float env = exp(-(x * x) / (w * w));
            float amp = 105.0 * (1.0 - time);
            float wave = (x / w) * env * amp;
            float2 dir = d / max(dist, 1.0);
            half4 c = image.eval((p + dir * wave) * scale);
            float shine = (x / w) * env * (1.0 - time) * 0.14;
            c.rgb += half3(shine);
            return c;
        }
    """.trimIndent()

    private val shader = RuntimeShader(agsl)
    private val paint = Paint()
    private var t = 0f

    init {
        shader.setInputShader(
            "image",
            BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        )
        paint.shader = shader
    }

    fun start(done: () -> Unit) {
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2600
            addUpdateListener { t = it.animatedValue as Float; invalidate() }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: Animator) { done() }
            })
            start()
        }
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val eased = 1f - Math.pow((1f - t).toDouble(), 1.6).toFloat()
        shader.setFloatUniform("center", w, h * 0.38f)
        shader.setFloatUniform("time", eased)
        shader.setFloatUniform("maxR", hypot(w, h) * 1.1f)
        shader.setFloatUniform("scale", bmp.width / w)
        c.drawRect(0f, 0f, w, h, paint)
    }
}
