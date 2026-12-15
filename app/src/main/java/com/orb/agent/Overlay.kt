package com.orb.agent

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.LinearInterpolator
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.sin

private val LIGHT = Color.rgb(0xDB, 0xD8, 0xE3)
private val MID = Color.rgb(0x5C, 0x54, 0x70)
private val BG0 = Color.rgb(0x2A, 0x24, 0x38)

/** The floating ball. state: 0 idle, 1 listening, 2 working */
class BallView(ctx: Context) : View(ctx) {
    var state: Int = 0
        set(v) {
            field = v
            invalidate()
        }
    var level: Float = 0f
    var onTap: (() -> Unit)? = null
    var onDrag: ((Float, Float) -> Unit)? = null

    private val density = ctx.resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var t = 0f
    private val anim = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 5000
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            t = it.animatedValue as Float
            invalidate()
        }
    }
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var moved = false
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        anim.start()
    }

    override fun onDetachedFromWindow() {
        anim.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val cx = w / 2f
        val cy = height / 2f
        val r = w / 2f - 3f * density
        val speed = if (state == 2) 3f else 1f

        p.shader = null
        p.style = Paint.Style.FILL
        p.color = Color.argb(228, 0x2A, 0x24, 0x38)
        c.drawCircle(cx, cy, r, p)

        if (state == 1) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2f * density
            p.color = Color.argb((90 + 140 * level).toInt().coerceIn(0, 255), 0xDB, 0xD8, 0xE3)
            c.drawCircle(cx, cy, r - 1f * density, p)
        }

        p.style = Paint.Style.STROKE
        p.strokeWidth = 2.5f * density
        p.strokeCap = Paint.Cap.ROUND
        val r1 = r * 0.82f
        val rect1 = RectF(cx - r1, cy - r1, cx + r1, cy + r1)
        p.color = Color.argb(235, 0xDB, 0xD8, 0xE3)
        for (i in 0 until 3) c.drawArc(rect1, t * speed + i * 120f, 60f, false, p)
        val r2 = r * 0.6f
        val rect2 = RectF(cx - r2, cy - r2, cx + r2, cy + r2)
        p.color = Color.argb(210, 0x8A, 0x80, 0xA6)
        for (i in 0 until 2) c.drawArc(rect2, -t * 1.6f * speed + i * 180f, 70f, false, p)

        val pulse = when (state) {
            1 -> 1f + level * 0.7f
            2 -> 1f + 0.15f * sin(Math.toRadians(t * 6.0)).toFloat()
            else -> 1f + 0.05f * sin(Math.toRadians(t * 2.0)).toFloat()
        }
        val cr = r * 0.3f * pulse
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(cx, cy, cr, LIGHT, MID, Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, cr, p)
        p.shader = null
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX
                downY = e.rawY
                lastX = e.rawX
                lastY = e.rawY
                moved = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!moved && (abs(e.rawX - downX) > slop || abs(e.rawY - downY) > slop)) moved = true
                if (moved) {
                    onDrag?.invoke(e.rawX - lastX, e.rawY - lastY)
                    lastX = e.rawX
                    lastY = e.rawY
                }
            }
            MotionEvent.ACTION_UP -> {
                if (!moved) onTap?.invoke()
            }
        }
        return true
    }
}

/** Full-screen light blue scan sweep. Not touchable. */
class ScanView(ctx: Context) : View(ctx) {
    private val density = ctx.resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var prog = 0f
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1000
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            prog = it.animatedValue as Float
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        anim.start()
    }

    override fun onDetachedFromWindow() {
        anim.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        c.drawColor(Color.argb(38, 10, 60, 110))

        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1f
        p.color = Color.argb(30, 127, 214, 255)
        val step = 40f * density
        var x = 0f
        while (x <= w) {
            c.drawLine(x, 0f, x, h, p)
            x += step
        }
        var yy = 0f
        while (yy <= h) {
            c.drawLine(0f, yy, w, yy, p)
            yy += step
        }

        val band = 150f * density
        val y = -band + (h + band) * prog
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(
            0f, y - band, 0f, y,
            Color.argb(0, 127, 214, 255), Color.argb(150, 127, 214, 255),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, y - band, w, y, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3f * density
        p.color = Color.argb(235, 190, 236, 255)
        c.drawLine(0f, y, w, y, p)

        // corner brackets
        val s = 30f * density
        val m = 14f * density
        p.strokeWidth = 3f * density
        p.strokeCap = Paint.Cap.ROUND
        p.color = Color.argb(220, 127, 214, 255)
        c.drawLine(m, m, m + s, m, p); c.drawLine(m, m, m, m + s, p)
        c.drawLine(w - m, m, w - m - s, m, p); c.drawLine(w - m, m, w - m, m + s, p)
        c.drawLine(m, h - m, m + s, h - m, p); c.drawLine(m, h - m, m, h - m - s, p)
        c.drawLine(w - m, h - m, w - m - s, h - m, p); c.drawLine(w - m, h - m, w - m, h - m - s, p)
    }
}

/** Status / approval panel shown at the bottom. */
class PanelView(ctx: Context) : LinearLayout(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val tv = TextView(ctx)
    private val row = LinearLayout(ctx)
    private val yes = Button(ctx)
    private val no = Button(ctx)
    private val stop = Button(ctx)

    var onYes: (() -> Unit)? = null
    var onNo: (() -> Unit)? = null
    var onStop: (() -> Unit)? = null

    private fun styleButton(b: Button, label: String, filled: Boolean) {
        b.text = label
        b.isAllCaps = false
        b.textSize = 15f
        b.setTextColor(if (filled) BG0 else LIGHT)
        val bg = GradientDrawable()
        bg.cornerRadius = 24f * d
        if (filled) {
            bg.setColor(LIGHT)
        } else {
            bg.setColor(Color.argb(255, 0x35, 0x2F, 0x44))
            bg.setStroke((1 * d).toInt().coerceAtLeast(1), MID)
        }
        b.background = bg
        b.setPadding((12 * d).toInt(), (8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
        val lp = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        lp.setMargins((4 * d).toInt(), 0, (4 * d).toInt(), 0)
        b.layoutParams = lp
    }

    init {
        orientation = VERTICAL
        setPadding((18 * d).toInt(), (14 * d).toInt(), (18 * d).toInt(), (14 * d).toInt())
        val bg = GradientDrawable()
        bg.setColor(Color.argb(240, 0x2A, 0x24, 0x38))
        bg.cornerRadius = 24f * d
        bg.setStroke((1 * d).toInt().coerceAtLeast(1), MID)
        background = bg

        tv.setTextColor(LIGHT)
        tv.textSize = 15f
        tv.gravity = Gravity.START
        addView(tv)

        row.orientation = HORIZONTAL
        val rlp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        rlp.topMargin = (10 * d).toInt()
        row.layoutParams = rlp
        styleButton(yes, "Haan", true)
        styleButton(no, "Nahi", false)
        styleButton(stop, "Stop", false)
        yes.setOnClickListener { onYes?.invoke() }
        no.setOnClickListener { onNo?.invoke() }
        stop.setOnClickListener { onStop?.invoke() }
        row.addView(yes)
        row.addView(no)
        row.addView(stop)
        addView(row)
        setAsk(false)
    }

    fun setText(s: String) {
        tv.text = s
    }

    fun setAsk(ask: Boolean) {
        yes.visibility = if (ask) View.VISIBLE else View.GONE
        no.visibility = if (ask) View.VISIBLE else View.GONE
    }
}
