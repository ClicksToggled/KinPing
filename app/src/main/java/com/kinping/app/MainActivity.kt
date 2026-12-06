package com.kinping.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private data class Quick(val label: String, val text: String)

    private val quick = listOf(
        Quick("☕ Tea", "☕ Tea's ready!"),
        Quick("🍽️ Dinner", "🍽️ Dinner's ready!"),
        Quick("📣 Come here", "📣 Come here, please!"),
    )

    private lateinit var store: Store
    private lateinit var meLine: TextView
    private lateinit var setupBox: LinearLayout
    private lateinit var list: LinearLayout

    private val onChange: () -> Unit = { render() }
    private val ticker = object : Runnable {
        override fun run() { render(); Hub.main.postDelayed(this, 5000) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        Hub.load(this)
        IntercomService.start(this)
        window.statusBarColor = Ui.BG
        window.navigationBarColor = Ui.BG
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        buildUi()

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        if (!store.hasName()) renameDialog(firstTime = true)
    }

    override fun onResume() {
        super.onResume()
        Hub.listen(onChange)
        Hub.main.post(ticker)
        IntercomService.start(this, IntercomService.ACTION_HELLO)
    }

    override fun onPause() {
        super.onPause()
        Hub.unlisten(onChange)
        Hub.main.removeCallbacks(ticker)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        render()
    }

    // ---------- Layout ----------

    private fun buildUi() {
        val pad = Ui.dp(this, 20)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        content.addView(Ui.text(this, "🔔 KinPing", 30f, Ui.INK, bold = true).apply {
            // Hidden switch: long-press the title to show or hide pretend devices.
            setOnLongClickListener {
                store.demo = !store.demo
                toast(if (store.demo) "Demo devices on" else "Demo devices off")
                render(); true
            }
        })
        meLine = Ui.text(this, "", 16f, Ui.MUTED).apply {
            setPadding(0, Ui.dp(this@MainActivity, 4), 0, Ui.dp(this@MainActivity, 16))
            setOnClickListener { renameDialog(firstTime = false) }
        }
        content.addView(meLine)

        setupBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(setupBox)

        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(list)

        val test = Ui.text(this, "Test the alarm on this device", 15f, Ui.ORANGE_DARK).apply {
            gravity = Gravity.CENTER
            val p = Ui.dp(this@MainActivity, 16)
            setPadding(p, p, p, p)
            setOnClickListener {
                Alarm.start(this@MainActivity, Call("Test", "", "🔔 This is how a call sounds", "test"))
                startActivity(Intent(this@MainActivity, RingActivity::class.java))
            }
        }
        content.addView(test)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Ui.BG)
            isFillViewport = true
            addView(content)
        }
        val root = FrameLayout(this).apply { setBackgroundColor(Ui.BG); addView(scroll) }
        Ui.applyInsets(root)
        setContentView(root)
        render()
    }

    private fun render() {
        meLine.text = "This device is “${store.myName}”  ·  ✏️ Rename"
        renderSetup()

        list.removeAllViews()
        val all = Hub.peers.values + (if (store.demo) Demo.peers() else emptyList())
        val peers = all.sortedWith(compareBy<Peer>({ !it.online }, { it.name.lowercase() }))

        if (peers.isEmpty()) {
            list.addView(card(Ui.CARD).apply {
                addView(Ui.text(this@MainActivity, "Looking for other devices…", 20f, Ui.INK, bold = true))
                addView(Ui.text(
                    this@MainActivity,
                    "Install KinPing on the other phones and tablets, open it once, and make sure they are on the same Wi-Fi as this one. They will show up here by themselves.",
                    15f, Ui.MUTED
                ).apply { setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0) })
            })
            return
        }

        if (peers.size > 1) {
            list.addView(card(Ui.SOFT).apply {
                addView(Ui.text(this@MainActivity, "📢 Everyone", 22f, Ui.INK, bold = true))
                addView(Ui.text(this@MainActivity, "Rings all ${peers.size} devices at once", 14f, Ui.MUTED))
                addButtons(this, "Everyone", peers)
            })
        }

        for (p in peers) {
            list.addView(card(Ui.CARD).apply {
                addView(Ui.text(this@MainActivity, p.name, 22f, Ui.INK, bold = true))
                val status = if (p.online) "● Online" else "Last seen ${ago(p.lastSeen)} · will still try"
                addView(Ui.text(this@MainActivity, status, 14f, if (p.online) Ui.GREEN else Ui.MUTED))
                addButtons(this, p.name, listOf(p))
                setOnLongClickListener { forgetDialog(p); true }
            })
        }
    }

    private fun renderSetup() {
        setupBox.removeAllViews()
        val nm = getSystemService(NotificationManager::class.java)
        val pm = getSystemService(PowerManager::class.java)

        val notifOff = (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) ||
            nm?.areNotificationsEnabled() == false
        if (notifOff) banner("Notifications are off. Tap to turn them on so calls can pop up.") {
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        }

        if (Build.VERSION.SDK_INT >= 34 && nm?.canUseFullScreenIntent() == false) {
            banner("Tap to allow full-screen alerts, so calls show up even when the screen is locked.") {
                tryStart(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")))
            }
        }

        if (pm?.isIgnoringBatteryOptimizations(packageName) == false) {
            banner("Battery saving can stop KinPing from hearing calls. Tap and choose “Allow”.") {
                @Suppress("BatteryLife")
                tryStart(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            }
        }
    }

    private fun banner(msg: String, onTap: () -> Unit) {
        val t = Ui.text(this, "⚠️  $msg", 15f, Ui.WARN_INK).apply {
            val p = Ui.dp(this@MainActivity, 14)
            setPadding(p, p, p, p)
            background = Ui.rounded(Ui.WARN_BG, Ui.dp(this@MainActivity, 14).toFloat())
            setOnClickListener { onTap() }
        }
        setupBox.addView(t, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = Ui.dp(this@MainActivity, 10)
        })
    }

    private fun card(bg: Int) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val p = Ui.dp(this@MainActivity, 18)
        setPadding(p, p, p, p)
        background = Ui.rounded(bg, Ui.dp(this@MainActivity, 22).toFloat(), Ui.dp(this@MainActivity, 1), 0x14000000)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = Ui.dp(this@MainActivity, 14)
        }
    }

    private fun addButtons(card: LinearLayout, who: String, targets: List<Peer>) {
        val buttons = quick.map { q -> Ui.button(this, q.label, Ui.ORANGE, Ui.WHITE) { ring(targets, q.text) } } +
            Ui.button(this, "✏️ Message", 0xFFFFE0CC.toInt(), Ui.ORANGE_DARK) { messageDialog(who, targets) }

        buttons.chunked(2).forEachIndexed { i, pair ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEachIndexed { j, b ->
                row.addView(b, LinearLayout.LayoutParams(0, Ui.dp(this, 64), 1f).apply {
                    if (j == 0) marginEnd = Ui.dp(this@MainActivity, 6) else marginStart = Ui.dp(this@MainActivity, 6)
                })
            }
            card.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Ui.dp(this@MainActivity, if (i == 0) 14 else 12)
            })
        }
    }

    // ---------- Actions ----------

    private fun ring(targets: List<Peer>, text: String) {
        val msg = Net.ringMessage(store, text)
        var pending = targets.size
        val failed = mutableListOf<String>()
        toast("Ringing ${targets.joinToString { it.name }}…")
        for (p in targets) {
            val onResult: (Boolean) -> Unit = { ok ->
                if (!ok) failed += p.name
                pending--
                if (pending == 0) {
                    if (failed.isEmpty()) toast("✅ It's ringing!")
                    else toast("Couldn't reach ${failed.joinToString()}. Is it switched on and on this Wi-Fi?")
                }
            }
            if (Demo.isDemo(p)) Demo.ring(this, p, onResult) else Net.send(p.ip, msg, onResult)
        }
    }

    private fun messageDialog(who: String, targets: List<Peer>) {
        val input = EditText(this).apply {
            hint = "Type a message…"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_SEND
        }
        val dlg = AlertDialog.Builder(this)
            .setTitle("Message to $who")
            .setView(padded(input))
            .setPositiveButton("Ring") { _, _ ->
                val t = input.text.toString().trim()
                if (t.isNotEmpty()) ring(targets, t)
            }
            .setNegativeButton("Cancel", null)
            .create()
        dlg.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        dlg.show()
        input.requestFocus()
    }

    private fun renameDialog(firstTime: Boolean) {
        val input = EditText(this).apply {
            setText(if (store.hasName()) store.myName else "")
            hint = "e.g. Mom's phone, Living room tablet"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setSelection(text.length)
        }
        val dlg = AlertDialog.Builder(this)
            .setTitle(if (firstTime) "What should this device be called?" else "Rename this device")
            .setMessage("This is the name everyone else will see.")
            .setView(padded(input))
            .setPositiveButton("Save") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    store.myName = name
                    IntercomService.start(this, IntercomService.ACTION_HELLO)
                    render()
                }
            }
            .setNegativeButton(if (firstTime) "Later" else "Cancel", null)
            .create()
        dlg.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        dlg.show()
        input.requestFocus()
    }

    private fun forgetDialog(p: Peer) {
        AlertDialog.Builder(this)
            .setTitle("Remove “${p.name}”?")
            .setMessage("It will come back by itself if it is still on this Wi-Fi.")
            .setPositiveButton("Remove") { _, _ -> Hub.forget(this, p.id) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---------- Helpers ----------

    private fun padded(v: View) = FrameLayout(this).apply {
        val p = Ui.dp(this@MainActivity, 22)
        setPadding(p, Ui.dp(this@MainActivity, 8), p, 0)
        addView(v)
    }

    private fun tryStart(i: Intent) {
        try { startActivity(i) } catch (_: Exception) {
            try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) } catch (_: Exception) { }
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun ago(t: Long): String {
        if (t <= 0) return "a while ago"
        val m = (System.currentTimeMillis() - t) / 60_000
        return when {
            m < 1 -> "just now"
            m < 60 -> "$m min ago"
            m < 60 * 24 -> "${m / 60} h ago"
            else -> "${m / (60 * 24)} days ago"
        }
    }
}
