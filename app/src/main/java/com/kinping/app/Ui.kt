package com.kinping.app

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.TextView

/** Small helpers for building the screens in code. */
object Ui {
    const val ORANGE = 0xFFE8590C.toInt()
    const val ORANGE_DARK = 0xFFC2410C.toInt()
    const val WHITE = 0xFFFFFFFF.toInt()
    const val BG = 0xFFFFF8F3.toInt()
    const val CARD = 0xFFFFFFFF.toInt()
    const val INK = 0xFF1F1A17.toInt()
    const val MUTED = 0xFF7A6F68.toInt()
    const val GREEN = 0xFF2B8A3E.toInt()
    const val SOFT = 0xFFFFEDE3.toInt()
    const val WARN_BG = 0xFFFFF3BF.toInt()
    const val WARN_INK = 0xFF7A5300.toInt()

    fun dp(ctx: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    fun rounded(color: Int, radius: Float, stroke: Int = 0, strokeColor: Int = 0) = GradientDrawable().apply {
        setColor(color); cornerRadius = radius
        if (stroke > 0) setStroke(stroke, strokeColor)
    }

    fun text(ctx: Context, s: String, sp: Float, color: Int, bold: Boolean = false) = TextView(ctx).apply {
        text = s
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(color)
        if (bold) typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    fun button(ctx: Context, label: String, bg: Int, fg: Int, sp: Float = 17f, onClick: () -> Unit) = TextView(ctx).apply {
        text = label
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(fg)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val r = dp(ctx, 16).toFloat()
        background = RippleDrawable(ColorStateList.valueOf(0x33000000), rounded(bg, r), rounded(WHITE, r))
        isClickable = true
        isFocusable = true
        val p = dp(ctx, 10)
        setPadding(p, p, p, p)
        setOnClickListener { onClick() }
    }

    fun fullWidth(ctx: Context, heightDp: Int) =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, heightDp))

    /** Keeps content clear of the status and navigation bars (Android 15+ draws edge to edge). */
    fun applyInsets(root: View) {
        val l = root.paddingLeft; val t = root.paddingTop; val r = root.paddingRight; val b = root.paddingBottom
        root.setOnApplyWindowInsetsListener { v, insets ->
            @Suppress("DEPRECATION")
            val left = insets.systemWindowInsetLeft
            @Suppress("DEPRECATION")
            val top = insets.systemWindowInsetTop
            @Suppress("DEPRECATION")
            val right = insets.systemWindowInsetRight
            @Suppress("DEPRECATION")
            val bottom = insets.systemWindowInsetBottom
            v.setPadding(l + left, t + top, r + right, b + bottom)
            insets
        }
    }
}
