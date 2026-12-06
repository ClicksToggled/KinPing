package com.kinping.app

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

/** Full-screen "someone is calling you" screen, shown over the lock screen. */
class RingActivity : Activity() {

    private lateinit var title: TextView
    private lateinit var message: TextView
    private val onChange: () -> Unit = { if (Alarm.current == null) finish() else render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = Ui.ORANGE
        window.navigationBarColor = Ui.ORANGE

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Ui.ORANGE)
            val p = Ui.dp(this@RingActivity, 32)
            setPadding(p, p, p, p)
        }
        val bell = Ui.text(this, "🔔", 72f, Ui.WHITE).apply { gravity = Gravity.CENTER }
        title = Ui.text(this, "", 22f, 0xFFFFE8D9.toInt()).apply { gravity = Gravity.CENTER }
        message = Ui.text(this, "", 38f, Ui.WHITE, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@RingActivity, 16), 0, Ui.dp(this@RingActivity, 48))
        }
        root.addView(bell)
        root.addView(title)
        root.addView(message)

        val coming = Ui.button(this, "On my way! 👍", Ui.WHITE, Ui.ORANGE_DARK, 22f) {
            ActionReceiver.answer(this, true, Alarm.current?.fromIp); finish()
        }
        val stop = Ui.button(this, "Stop ringing", 0x33FFFFFF, Ui.WHITE, 18f) {
            ActionReceiver.answer(this, false, null); finish()
        }
        root.addView(coming, Ui.fullWidth(this, 72))
        root.addView(stop, Ui.fullWidth(this, 56).apply { topMargin = Ui.dp(this@RingActivity, 14) })

        Ui.applyInsets(root)
        setContentView(root)
    }

    private fun render() {
        val c = Alarm.current ?: return
        title.text = "${c.fromName} is calling"
        message.text = c.text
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
}
