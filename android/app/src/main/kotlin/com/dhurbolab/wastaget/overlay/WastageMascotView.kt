package com.dhurbolab.wastaget.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator

/**
 * WastageMascotView -> Ultra-Clean Transparent Floating HUD
 *
 * Requirements:
 * 1. Fully transparent background (no mascots, no bulky boxes/capsules)
 * 2. Top: Running Timer in bold text
 * 3. Bottom: Play icon + Reel/Short counter in bold text
 * 4. Solid black border outline around all text and icons for 100% legibility on any background
 * 5. Dynamic micro-bounce animation when reel count increments
 */
class WastageMascotView(context: Context) : View(context) {

    private val density = resources.displayMetrics.density
    private val dp = { v: Float -> v * density }

    // Live state variables
    var timeText: String = "00:00:00"
        set(value) {
            field = value
            invalidate()
        }

    var videoCount: Int = 0
        set(value) {
            if (value > field) {
                triggerCountJump()
            }
            field = value
            requestLayout()
            invalidate()
        }

    var isFeedActive: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    // Animation progress
    private var jumpProgress = 0f
    private var pulseAlpha = 1.0f

    // Text & Icon Paints
    private val textStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#FF000000") // Solid black outline
        strokeWidth = dp(3.2f)
    }

    private val textFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    private val playStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#FF000000")
        strokeWidth = dp(2.4f)
    }

    private val playFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#38BDF8") // Vibrant Neon Cyan
    }

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#10B981") // Live Emerald dot
    }

    private val dotStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.8f)
        color = Color.BLACK
    }

    // Animators
    private var jumpAnimator: ValueAnimator? = null
    private var pulseAnimator: ValueAnimator? = null

    init {
        // Live status pulsing dot animation
        pulseAnimator = ValueAnimator.ofFloat(1.0f, 0.35f, 1.0f).apply {
            duration = 1100
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                pulseAlpha = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun triggerCountJump() {
        jumpAnimator?.cancel()
        jumpAnimator = ValueAnimator.ofFloat(0f, 1f, 0f).apply {
            duration = 380
            interpolator = OvershootInterpolator(2.5f)
            addUpdateListener {
                jumpProgress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val timerSize = dp(13.5f)
        textFillPaint.textSize = timerSize
        textFillPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        val displayTime = if (timeText.length > 8) timeText.substring(0, 8) else timeText
        val timerTextW = textFillPaint.measureText(displayTime)
        val dotW = if (isFeedActive) dp(12f) else 0f
        val timerTotalW = timerTextW + dotW

        val counterSize = dp(18.5f)
        textFillPaint.textSize = counterSize
        textFillPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val countW = textFillPaint.measureText("$videoCount")
        val iconTotalW = dp(5.0f) * 1.5f + dp(4.5f)
        val counterTotalW = iconTotalW + countW

        val contentW = timerTotalW.coerceAtLeast(counterTotalW) + dp(16f)
        val contentH = dp(42f)

        setMeasuredDimension(
            resolveSize(contentW.toInt(), widthMeasureSpec),
            resolveSize(contentH.toInt(), heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val w = width.toFloat()

        // -------------------------------------------------------------
        // 1. TOP ROW: Running Timer (Bold Monospace with Black Outline)
        // -------------------------------------------------------------
        val timerSize = dp(13.5f)
        val timerY = dp(15f)

        val displayTime = if (timeText.length > 8) timeText.substring(0, 8) else timeText

        textStrokePaint.textSize = timerSize
        textStrokePaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textStrokePaint.strokeWidth = dp(3.2f)
        textStrokePaint.color = Color.BLACK

        textFillPaint.textSize = timerSize
        textFillPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textFillPaint.color = Color.WHITE

        val timerTextW = textFillPaint.measureText(displayTime)
        val dotSpace = if (isFeedActive) dp(10f) else 0f

        // Center point of the text (balanced with dot space on right)
        val timerCenterX = (w - dotSpace) / 2f
        val timerStartX = timerCenterX - timerTextW / 2f

        // Draw timer outline & fill
        canvas.drawText(displayTime, timerStartX, timerY, textStrokePaint)
        canvas.drawText(displayTime, timerStartX, timerY, textFillPaint)

        // Pulsing live indicator dot
        if (isFeedActive) {
            val dotX = timerStartX + timerTextW + dp(5f)
            val dotY = timerY - dp(4.5f)
            canvas.drawCircle(dotX, dotY, dp(2.8f), dotStrokePaint)
            dotPaint.alpha = (pulseAlpha * 255).toInt().coerceIn(0, 255)
            canvas.drawCircle(dotX, dotY, dp(2.8f), dotPaint)
        }

        // -------------------------------------------------------------
        // 2. BOTTOM ROW: Reel Counter with Play Icon (Large Bold Centered Underneath)
        // -------------------------------------------------------------
        val counterY = dp(35f)
        val s = dp(5.0f)
        val iconW = s * 1.5f
        val iconGap = dp(4.5f)
        val counterSize = dp(18.5f)

        textStrokePaint.textSize = counterSize
        textStrokePaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textStrokePaint.strokeWidth = dp(3.6f)
        textStrokePaint.color = Color.BLACK

        textFillPaint.textSize = counterSize
        textFillPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textFillPaint.color = Color.parseColor("#38BDF8") // Vibrant Cyan/Sky Blue

        val countText = "$videoCount"
        val countTextW = textFillPaint.measureText(countText)
        val counterTotalW = iconW + iconGap + countTextW

        // The counter block is centered directly along the timer's center line
        val counterStartX = timerCenterX - counterTotalW / 2f

        canvas.save()
        if (jumpProgress > 0f) {
            val scale = 1.0f + 0.18f * jumpProgress
            canvas.scale(scale, scale, timerCenterX, counterY)
        }

        // Draw Play Triangle Icon
        val iconX = counterStartX
        val iconY = counterY - dp(6.0f)
        val playPath = Path().apply {
            moveTo(iconX, iconY - s)
            lineTo(iconX + iconW, iconY)
            lineTo(iconX, iconY + s)
            close()
        }
        playStrokePaint.strokeWidth = dp(2.6f)
        canvas.drawPath(playPath, playStrokePaint)
        canvas.drawPath(playPath, playFillPaint)

        // Counter Number in Large Bold Text (Centered under timer)
        val countStartX = iconX + iconW + iconGap
        canvas.drawText(countText, countStartX, counterY, textStrokePaint)
        canvas.drawText(countText, countStartX, counterY, textFillPaint)

        canvas.restore()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        jumpAnimator?.cancel()
        pulseAnimator?.cancel()
    }
}
