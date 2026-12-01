package com.dhurbolab.wastaget.overlay

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.dhurbolab.wastaget.ai.OpenRouterAiService
import kotlin.random.Random

/**
 * InterventionStickerView
 *
 * Clean, modern, dynamic floating sticker overlay that delivers a heartfelt motivational
 * reality check in either English or Bengali based on the user's selected sticker language.
 */
class InterventionStickerView(
    context: Context,
    private val onDismiss: () -> Unit
) : FrameLayout(context) {

    enum class StageLevel {
        GENTLE,
        WARNING,
        CRITICAL
    }

    private val density = context.resources.displayMetrics.density
    private val dp = { v: Float -> (v * density).toInt() }

    private val containerCard: LinearLayout
    private var isDismissing = false

    init {
        // Dimmed backdrop that dismisses on outer tap
        setBackgroundColor(Color.parseColor("#66020617"))
        setOnClickListener {
            dismissWithAnimation()
        }

        containerCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20f), dp(18f), dp(20f), dp(18f))
            isClickable = true
        }

        val cardParams = LayoutParams(
            dp(330f),
            LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.CENTER
        }
        addView(containerCard, cardParams)
    }

    fun bindData(
        level: StageLevel,
        reelsCount: Int,
        totalSocialMediaMs: Long,
        customMessage: String? = null
    ) {
        containerCard.removeAllViews()
        isDismissing = false

        val isBn = OpenRouterAiService.getInstance(context).stickerLanguage == "bn"

        val totalSecs = (totalSocialMediaMs / 1000).coerceAtLeast(0)
        val hours = (totalSecs / 3600).toInt()
        val mins = ((totalSecs % 3600) / 60).toInt()

        val timeFormattedEn = if (hours > 0) "${hours}h ${mins}m" else "${mins}m"
        val timeFormattedBn = if (hours > 0) {
            "${toBn(hours)}ঘ ${toBn(mins)}মি"
        } else {
            "${toBn(mins)}মি"
        }

        val accentColor: Int
        val secondaryAccent: Int
        val stickerRes: Int

        when (level) {
            StageLevel.GENTLE -> {
                accentColor = Color.parseColor("#F59E0B")
                secondaryAccent = Color.parseColor("#38BDF8")
                stickerRes = com.dhurbolab.wastaget.R.drawable.sticker_gentle
            }
            StageLevel.WARNING -> {
                accentColor = Color.parseColor("#FB923C")
                secondaryAccent = Color.parseColor("#A855F7")
                stickerRes = com.dhurbolab.wastaget.R.drawable.sticker_warning
            }
            StageLevel.CRITICAL -> {
                accentColor = Color.parseColor("#F43F5E")
                secondaryAccent = Color.parseColor("#EC4899")
                stickerRes = com.dhurbolab.wastaget.R.drawable.sticker_critical
            }
        }

        val pillBadgeText = if (isBn) {
            when (level) {
                StageLevel.GENTLE -> "⏳ একটু থামুন"
                StageLevel.WARNING -> "⚠️ সময়ের মূল্য দিন"
                StageLevel.CRITICAL -> "🚨 জীবন থেকে সময় কমছে"
            }
        } else {
            when (level) {
                StageLevel.GENTLE -> "⏳ VALUE YOUR TIME"
                StageLevel.WARNING -> "⚠️ TIME SLIPPING"
                StageLevel.CRITICAL -> "🚨 RECLAIM YOUR DAY"
            }
        }

        val heroSubtitle = if (isBn) {
            "আজকের ব্যয় হওয়া সময়"
        } else {
            "LOST FROM TODAY'S LIFE"
        }

        val heroTitle = if (isBn) {
            when {
                hours > 0 -> "${toBn(hours)}ঘ ${toBn(mins)}মি নষ্ট"
                mins > 0 -> "${toBn(mins)} মিনিট নষ্ট"
                else -> "${toBn(reelsCount)}টি রিলস দেখা হয়েছে"
            }
        } else {
            when {
                hours > 0 -> "${hours}H ${mins}M LOST"
                mins > 0 -> "${mins} MINS LOST"
                else -> "$reelsCount REELS IN"
            }
        }

        // Sleek obsidian glass frame with crisp luminous accent border
        containerCard.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#F70D1426"), Color.parseColor("#FA070B14"))
        ).apply {
            cornerRadius = dp(28f).toFloat()
            setStroke(dp(1.8f), accentColor)
        }

        // -------------------------------------------------------------
        // 1. TOP BAR: Minimal Pill Tag + Clean Circular Close Button
        // -------------------------------------------------------------
        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val tagPill = TextView(context).apply {
            text = pillBadgeText
            setTextColor(Color.WHITE)
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.04f
            setPadding(dp(12f), dp(5f), dp(12f), dp(5f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(20f).toFloat()
                setColor(accentColor)
            }
        }
        topBar.addView(tagPill)
        topBar.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))

        val btnClose = TextView(context).apply {
            text = "✕"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            val size = dp(30f)
            layoutParams = LinearLayout.LayoutParams(size, size)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#22334155"))
            }
            setOnClickListener {
                dismissWithAnimation()
            }
        }
        topBar.addView(btnClose)
        containerCard.addView(topBar)

        // -------------------------------------------------------------
        // 2. HERO SECTION: Glowing Mascot Sticker + Bold Dynamic Time
        // -------------------------------------------------------------
        val heroRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(14f), 0, dp(12f))
        }

        val mascotFrame = FrameLayout(context).apply {
            val frameSize = dp(82f)
            layoutParams = LinearLayout.LayoutParams(frameSize, frameSize).apply {
                rightMargin = dp(14f)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(20f).toFloat()
                setColor(Color.parseColor("#1E293B"))
                setStroke(dp(1.2f), Color.argb(110, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)))
            }
        }

        val ivSticker = ImageView(context).apply {
            setImageResource(stickerRes)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(19f).toFloat())
                }
            }
        }
        mascotFrame.addView(ivSticker)

        // Smooth floating animation
        ObjectAnimator.ofFloat(mascotFrame, "translationY", 0f, -6f, 0f).apply {
            duration = 2200
            repeatCount = ObjectAnimator.INFINITE
            repeatMode = ObjectAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
        heroRow.addView(mascotFrame)

        val typoCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }

        typoCol.addView(TextView(context).apply {
            text = heroSubtitle
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.06f
        })

        typoCol.addView(TextView(context).apply {
            text = heroTitle
            setTextColor(Color.WHITE)
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(2f), 0, 0)
        })

        heroRow.addView(typoCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        containerCard.addView(heroRow)

        // -------------------------------------------------------------
        // 3. UNIFIED GLASS STATS BAR (Time • Reels • % of Waking Day)
        // -------------------------------------------------------------
        val totalMinutesSpent = totalSocialMediaMs / 60000.0
        val percentWasted = ((totalMinutesSpent / 960.0) * 100.0).coerceIn(0.1, 100.0)
        val formattedPercentEn = String.format(java.util.Locale.US, "%.1f", percentWasted)
        val formattedPercentBn = toBnString(formattedPercentEn)

        val statsPanel = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16f).toFloat()
                setColor(Color.parseColor("#1A1E293B"))
                setStroke(dp(1f), Color.parseColor("#2A3B52"))
            }
        }

        statsPanel.addView(
            createMetricCell(
                value = if (isBn) timeFormattedBn else timeFormattedEn,
                label = if (isBn) "মোট সময়" else "Time Lost",
                color = accentColor
            ),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        statsPanel.addView(createVerticalDivider())
        statsPanel.addView(
            createMetricCell(
                value = if (isBn) toBn(reelsCount) else "$reelsCount",
                label = if (isBn) "ভিডিও/রিলস" else "Reels",
                color = secondaryAccent
            ),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        statsPanel.addView(createVerticalDivider())
        statsPanel.addView(
            createMetricCell(
                value = if (isBn) "$formattedPercentBn%" else "$formattedPercentEn%",
                label = if (isBn) "দিনের অপচয়" else "Day Burned",
                color = Color.parseColor("#F8FAFC")
            ),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        containerCard.addView(statsPanel)

        // -------------------------------------------------------------
        // 4. MOTIVATIONAL QUOTE BLOCK (With Subtle Left Accent Bar)
        // -------------------------------------------------------------
        val quoteText = customMessage?.takeIf { it.isNotBlank() }
            ?: buildFallbackQuote(isBn, level, reelsCount, timeFormattedEn, timeFormattedBn)

        val quoteCard = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12f), dp(12f), dp(14f), dp(12f))
            val qParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12f)
                bottomMargin = dp(14f)
            }
            layoutParams = qParams
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16f).toFloat()
                setColor(Color.parseColor("#180F172A"))
                setStroke(dp(1f), Color.parseColor("#243247"))
            }
        }

        val leftBar = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(3.5f), dp(42f)).apply {
                rightMargin = dp(12f)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(4f).toFloat()
                setColor(accentColor)
            }
        }
        quoteCard.addView(leftBar)

        quoteCard.addView(TextView(context).apply {
            text = quoteText
            setTextColor(Color.parseColor("#F1F5F9"))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setLineSpacing(dp(3f).toFloat(), 1.1f)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        containerCard.addView(quoteCard)

        // -------------------------------------------------------------
        // 5. ACTION BUTTONS: [ Dismiss ] & [ ⚡ Reclaim Time ]
        // -------------------------------------------------------------
        val actionRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val btnDismiss = TextView(context).apply {
            text = if (isBn) "বন্ধ করুন" else "Dismiss"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(12f), dp(11f), dp(12f), dp(11f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18f).toFloat()
                setColor(Color.parseColor("#18334155"))
                setStroke(dp(1f), Color.parseColor("#334155"))
            }
            setOnClickListener {
                dismissWithAnimation()
            }
        }
        actionRow.addView(btnDismiss, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        actionRow.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(dp(10f), 1) })

        val btnEscape = TextView(context).apply {
            text = if (isBn) "⚡ এখনই থামুন" else "⚡ Reclaim Time"
            setTextColor(Color.WHITE)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(14f), dp(11f), dp(14f), dp(11f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18f).toFloat()
                setColor(accentColor)
            }
            setOnClickListener {
                val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(homeIntent)
                dismissWithAnimation()
            }
        }
        actionRow.addView(btnEscape, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.45f))

        containerCard.addView(actionRow)

        animateEntrance()
    }

    private fun createMetricCell(value: String, label: String, color: Int): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER

            addView(TextView(context).apply {
                text = value
                setTextColor(color)
                textSize = 14.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })

            addView(TextView(context).apply {
                text = label
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
        }
    }

    private fun createVerticalDivider(): View {
        return View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(1f), dp(26f))
            setBackgroundColor(Color.parseColor("#2A3B52"))
        }
    }

    private fun buildFallbackQuote(
        isBn: Boolean,
        level: StageLevel,
        reelsCount: Int,
        timeEn: String,
        timeBn: String
    ): String {
        val list = if (isBn) {
            val rBn = toBn(reelsCount)
            when (level) {
                StageLevel.GENTLE -> listOf(
                    "আপনার জীবন থেকে ইতিমধ্যেই $timeBn হারিয়ে গেছে—এখনই থামুন, বাকি সময়টা নিজের স্বপ্নের জন্য রাখুন।",
                    "$rBn টি রিলস দেখতে গিয়ে $timeBn চলে গেল; সময় একবার চলে গেলে আর ফিরে আসে না।"
                )
                StageLevel.WARNING -> listOf(
                    "আজকে $timeBn এবং $rBn টি ভিডিওর পেছনে জীবনের মূল্যবান সময় নষ্ট হয়েছে—এখনই নিজেকে সামলান!",
                    "সময় কারো জন্য থেমে থাকে না; $timeBn চলে গেছে, আজকের বাকি দিনটা অন্তত নিজের কাজে লাগান।"
                )
                StageLevel.CRITICAL -> listOf(
                    "জীবন থেকে $timeBn এবং $rBn টি রিলস চিরতরে হারিয়ে গেল—সময়ের মূল্য না বুঝলে দিনশেষে আফসোসই বাকি থাকবে!",
                    "হাতের ফোনটা রাখুন! চলে যাওয়া $timeBn আর ফিরবে না, কিন্তু এখন থামলে বাকি দিনটা এখনো আপনার হাতে আছে।"
                )
            }
        } else {
            when (level) {
                StageLevel.GENTLE -> listOf(
                    "You just traded $timeEn of your one irreplaceable life for $reelsCount clips—reclaim your focus now.",
                    "$timeEn has slipped away forever; value your time today before scrolling steals the rest."
                )
                StageLevel.WARNING -> listOf(
                    "$timeEn and $reelsCount videos are gone from your life today—value your time and step away now.",
                    "Life doesn't pause while you scroll; you've lost $timeEn—invest the rest of today in yourself."
                )
                StageLevel.CRITICAL -> listOf(
                    "Be honest with yourself: $timeEn and $reelsCount reels just slipped out of your life forever—reclaim your day!",
                    "Your time is worth far more than $reelsCount clips; $timeEn is gone, protect what remains of today!"
                )
            }
        }
        return list[Random.nextInt(list.size)]
    }

    private fun toBn(num: Int): String = toBnString(num.toString())

    private fun toBnString(input: String): String {
        val bnDigits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')
        return input.map { ch -> if (ch in '0'..'9') bnDigits[ch - '0'] else ch }.joinToString("")
    }

    private fun animateEntrance() {
        containerCard.scaleX = 0.72f
        containerCard.scaleY = 0.72f
        containerCard.alpha = 0f

        val scaleX = ObjectAnimator.ofFloat(containerCard, "scaleX", 0.72f, 1.0f)
        val scaleY = ObjectAnimator.ofFloat(containerCard, "scaleY", 0.72f, 1.0f)
        val alpha = ObjectAnimator.ofFloat(containerCard, "alpha", 0f, 1.0f)

        AnimatorSet().apply {
            playTogether(scaleX, scaleY, alpha)
            duration = 280
            interpolator = OvershootInterpolator(1.5f)
            start()
        }
    }

    fun dismissWithAnimation() {
        if (isDismissing) return
        isDismissing = true

        val scaleX = ObjectAnimator.ofFloat(containerCard, "scaleX", 1.0f, 0.72f)
        val scaleY = ObjectAnimator.ofFloat(containerCard, "scaleY", 1.0f, 0.72f)
        val alpha = ObjectAnimator.ofFloat(containerCard, "alpha", 1.0f, 0f)

        AnimatorSet().apply {
            playTogether(scaleX, scaleY, alpha)
            duration = 180
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    onDismiss()
                }
            })
            start()
        }
    }
}
