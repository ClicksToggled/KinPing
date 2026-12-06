package com.kinping.app

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.graphics.Outline
import android.os.Build
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Full-screen "someone is calling you" screen, shown over the lock screen. */
class RingActivity : Activity() {

    private lateinit var modeText: TextView
    private lateinit var face: FrameLayout
    private lateinit var initial: TextView
    private lateinit var from: TextView
    private lateinit var msgIcon: ImageView
    private lateinit var msgText: TextView
    private var buzz: ObjectAnimator? = null
    private val onChange: () -> Unit = { if (Alarm.current == null) finish() else render() }
    private fun dp(v: Number) = Ui.dp(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Ui.edgeToEdge(this)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(18), dp(22), dp(24))
        }

        // App icon, how it is ringing, and a blinking dot
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher_art)
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, dp(6).toFloat())
            }
        }, LinearLayout.LayoutParams(dp(22), dp(22)))
        modeText = Ui.text(this, "", 14f, Ui.INK_2, Ui.MEDIUM).apply { setPadding(dp(8), 0, dp(8), 0) }
        top.addView(modeText)
        val dot = View(this).apply { background = Ui.oval(intArrayOf(Ui.RED, Ui.RED)) }
        top.addView(dot, LinearLayout.LayoutParams(dp(8), dp(8)))
        ObjectAnimator.ofFloat(dot, View.ALPHA, 1f, .2f).apply {
            duration = 500; repeatMode = ValueAnimator.REVERSE; repeatCount = ValueAnimator.INFINITE; start()
        }
        col.addView(top)

        // Caller with pulsing rings
        val caller = FrameLayout(this)
        caller.addView(Ui.ripples(this, 190, intArrayOf(0x8C6ADBF7.toInt(), 0x2625B2E6)))
        face = FrameLayout(this).apply {
            background = Ui.oval(intArrayOf(0xFF3FA9D6.toInt(), 0xFF1C6F9B.toInt()), dp(4))
            elevation = dp(8).toFloat()
            outlineProvider = ViewOutlineProvider.BACKGROUND
        }
        initial = Ui.text(this, "", 40f, Ui.WHITE, Ui.BOLD).apply { gravity = Gravity.CENTER }
        face.addView(initial, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        caller.addView(face, FrameLayout.LayoutParams(dp(108), dp(108), Gravity.CENTER))
        col.addView(caller, LinearLayout.LayoutParams(dp(190), dp(190)).apply { topMargin = dp(28); bottomMargin = dp(16) })

        from = Ui.text(this, "", 15f, Ui.INK_2, Ui.MEDIUM).apply { gravity = Gravity.CENTER }
        col.addView(from)

        // The message
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            background = Ui.glass(context, 28, Ui.GLASS_STRONG)
            setPadding(dp(18), dp(22), dp(18), dp(24))
        }
        val iconTile = FrameLayout(this).apply {
            background = Ui.solid(Ui.WHITE, dp(20).toFloat()); elevation = dp(4).toFloat()
            outlineProvider = ViewOutlineProvider.BACKGROUND
        }
        msgIcon = Ui.icon(this, R.drawable.ic_bell, Ui.CYAN_INK, 30)
        iconTile.addView(msgIcon, FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER))
        card.addView(iconTile, LinearLayout.LayoutParams(dp(64), dp(64)).apply { bottomMargin = dp(14) })
        ObjectAnimator.ofFloat(iconTile, View.ROTATION, 0f, 0f, -10f, 10f, -5f, 0f).apply {
            duration = 1400; repeatCount = ValueAnimator.INFINITE; start()
        }
        msgText = Ui.text(this, "", 32f, Ui.INK, Ui.BOLD).apply { gravity = Gravity.CENTER; letterSpacing = -.02f; setLineSpacing(0f, 1.05f) }
        card.addView(msgText)
        col.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16) })

        col.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        col.addView(Ui.pill(this, "On my way", R.drawable.ic_check, Ui.PillStyle.CYAN, 17f) {
            ActionReceiver.answer(this, true, Alarm.current?.fromIp); finish()
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(60)).apply { topMargin = dp(20) })
        col.addView(Ui.pill(this, "Stop ringing", R.drawable.ic_stop, Ui.PillStyle.GHOST, 17f) {
            ActionReceiver.answer(this, false, null); finish()
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(58)).apply { topMargin = dp(12) })

        Ui.applyInsets(col)
        setContentView(skyScreen(this, col))
    }

    private fun render() {
        val c = Alarm.current ?: return
        val mode = Store(this).ringMode
        modeText.text = mode.ringing
        initial.text = c.fromName.trim().take(1).uppercase()
        from.text = SpannableStringBuilder(c.fromName).apply {
            setSpan(StyleSpan(android.graphics.Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(ForegroundColorSpan(Ui.INK), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            append(" is calling you")
        }
        msgIcon.setImageResource(c.kind.icon)
        msgText.text = c.text
        if (mode != RingMode.SILENT && buzz == null) {
            buzz = ObjectAnimator.ofFloat(face, View.TRANSLATION_X, 0f, dp(2).toFloat(), 0f, -dp(2).toFloat(), 0f).apply {
                duration = 240; repeatCount = ValueAnimator.INFINITE; start()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Hub.listen(onChange)
        if (Alarm.current == null) finish() else render()
    }

    override fun onPause() {
        super.onPause()
        Hub.unlisten(onChange)
    }

    override fun onDestroy() {
        buzz?.cancel()
        super.onDestroy()
    }
}
