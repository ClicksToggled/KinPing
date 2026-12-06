package com.kinping.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Home: this device, the quick "everyone" tiles and the list of devices. */
class MainActivity : Activity() {

    private lateinit var store: Store
    private lateinit var modeIcon: android.widget.ImageView
    private lateinit var modeText: TextView
    private lateinit var meName: TextView
    private lateinit var setupBox: LinearLayout
    private lateinit var grid: LinearLayout
    private lateinit var everyoneSub: TextView
    private lateinit var listTitle: LinearLayout
    private lateinit var countText: TextView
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
        Ui.edgeToEdge(this)
        setContentView(build())

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        if (!store.hasName()) settingsSheet(firstTime = true)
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

    private fun dp(v: Number) = Ui.dp(this, v)

    // ---------- Layout ----------

    private fun build(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(28))
        }

        // Top bar: this device and the menu button
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val me = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            setOnClickListener { settingsSheet(false) }
            setOnLongClickListener {
                store.demo = !store.demo
                toast(if (store.demo) "Demo devices on" else "Demo devices off"); render(); true
            }
        }
        me.addView(Ui.avatar(this, null, 50))
        val meText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        val modeRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        modeIcon = Ui.icon(this, R.drawable.ic_volume, Ui.INK_2, 15)
        modeText = Ui.text(this, "", 12.5f, Ui.INK_2, Ui.MEDIUM).apply { setPadding(dp(6), 0, 0, 0) }
        modeRow.addView(modeIcon); modeRow.addView(modeText)
        meName = Ui.text(this, "", 18f, Ui.INK, Ui.BOLD).apply { setPadding(0, dp(4), 0, 0); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        meText.addView(modeRow); meText.addView(meName)
        me.addView(meText)
        top.addView(me, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(Ui.roundButton(this, R.drawable.ic_menu, 50, "Device settings") { settingsSheet(false) })
        col.addView(top)

        // Heading with the bell bubble
        val hello = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(24), 0, dp(22)) }
        val heading = SpannableStringBuilder("Hi there, ring\nthe family").apply {
            setSpan(ForegroundColorSpan(Ui.MUTED), 10, 14, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        hello.addView(Ui.text(this, heading, 30f, Ui.INK, Ui.BOLD).apply { letterSpacing = -.02f; setLineSpacing(0f, 1.1f) },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        hello.addView(bubble())
        col.addView(hello)

        setupBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(setupBox)

        // Quick tiles for everyone
        grid = LinearLayout(this)
        val big = tile(R.drawable.ic_users, "Ring everyone").apply {
            val c = getChildAt(1) as LinearLayout
            c.addView(View(context), LinearLayout.LayoutParams(1, 0, 1f))
            c.addView(Ui.text(context, "Everyone", 17f, Ui.INK, Ui.BOLD))
            everyoneSub = Ui.text(context, "", 13.5f, Ui.INK_2).apply { setPadding(0, dp(6), 0, dp(14)); setLineSpacing(0f, 1.3f) }
            c.addView(everyoneSub)
            c.addView(Ui.pill(context, "Ring everyone", null, Ui.PillStyle.CYAN, 14f) { ringAll(CallKind.COME) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42)))
            setOnClickListener { openDevice(null) }
        }
        grid.addView(big, LinearLayout.LayoutParams(0, dp(284), 1.05f).apply { marginEnd = dp(14) })
        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        right.addView(smallTile(R.drawable.ic_cup, "Tea's ready") { ringAll(CallKind.TEA) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(135)))
        right.addView(View(this), LinearLayout.LayoutParams(1, dp(14)))
        right.addView(smallTile(R.drawable.ic_dinner, "Dinner's ready") { ringAll(CallKind.DINNER) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(135)))
        grid.addView(right, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        col.addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(26) })

        // Devices
        listTitle = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(2), 0, dp(2), dp(12)) }
        listTitle.addView(Ui.text(this, "Devices", 19f, Ui.INK, Ui.BOLD), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        countText = Ui.text(this, "", 13f, Ui.MUTED, Ui.MEDIUM)
        listTitle.addView(countText)
        col.addView(listTitle)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(list)

        col.addView(Ui.pill(this, "Test the alarm on this device", R.drawable.ic_bell, Ui.PillStyle.GHOST, 14.5f) {
            Alarm.start(this, Call("Test", "", CallKind.TEST.title, "test", CallKind.TEST))
            startActivity(Intent(this, RingActivity::class.java))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(14) })

        val scroll = ScrollView(this).apply { isFillViewport = true; clipToPadding = false; addView(col) }
        Ui.applyInsets(col, extraBottomDp = 12)
        render()
        return skyScreen(this, scroll)
    }

    private fun bubble() = FrameLayout(this).apply {
        val back = View(context).apply { background = Ui.oval(intArrayOf(0xFFD8F4FF.toInt(), 0xFF9FDDF5.toInt())) }
        addView(back, FrameLayout.LayoutParams(dp(40), dp(40), Gravity.BOTTOM or Gravity.END))
        val front = FrameLayout(context).apply {
            background = Ui.oval(intArrayOf(0xFF7FE0FA.toInt(), 0xFF1F9FD6.toInt()))
            elevation = dp(4).toFloat()
            addView(Ui.icon(context, R.drawable.ic_bell, Ui.WHITE, 22), FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
        }
        addView(front, FrameLayout.LayoutParams(dp(46), dp(46), Gravity.TOP or Gravity.START))
        layoutParams = LinearLayout.LayoutParams(dp(68), dp(60))
    }

    /** A glass tile with a star burst in its corner and a round icon at the top. */
    private fun tile(iconRes: Int, desc: String) = FrameLayout(this).apply {
        background = Ui.glass(context, 28)
        clipToRounded()
        addView(View(context).apply { background = StarBurst() },
            FrameLayout.LayoutParams(dp(92), dp(92), Gravity.TOP or Gravity.END).apply { topMargin = -dp(30); marginEnd = -dp(28) })
        val content = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(16)) }
        content.addView(Ui.roundButton(context, iconRes, 46, desc) { performClick() }.apply { isClickable = false; elevation = dp(2).toFloat() })
        addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        isClickable = true; isFocusable = true; contentDescription = desc
        Ui.pressable(this, .98f)
    }

    private fun smallTile(iconRes: Int, label: String, onClick: () -> Unit) = tile(iconRes, "$label for everyone").apply {
        val c = getChildAt(1) as LinearLayout
        c.addView(View(context), LinearLayout.LayoutParams(1, 0, 1f))
        val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(Ui.text(context, label, 14.5f, Ui.INK, Ui.BOLD).apply { maxLines = 1 }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Ui.icon(context, R.drawable.ic_arrow, Ui.INK, 20))
        c.addView(row)
        setOnClickListener { onClick() }
    }

    // ---------- Render ----------

    private fun render() {
        val mode = store.ringMode
        modeIcon.setImageResource(mode.icon)
        modeText.text = mode.label
        val modeColor = if (mode == RingMode.SILENT) Ui.MUTED else Ui.CYAN_INK
        modeText.setTextColor(modeColor); modeIcon.imageTintList = android.content.res.ColorStateList.valueOf(modeColor)
        meName.text = store.myName
        renderSetup()

        val peers = Hub.visible(store)
        grid.visibility = if (peers.isEmpty()) View.GONE else View.VISIBLE
        everyoneSub.text = "Rings all ${peers.size} devices in the house at once."
        countText.text = if (peers.isEmpty()) "" else "${peers.count { it.online }} of ${peers.size} online"

        list.removeAllViews()
        if (peers.isEmpty()) { list.addView(emptyCard()); return }
        for (p in peers) list.addView(row(p), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
    }

    private fun row(p: Peer) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        background = Ui.ripple(Ui.glass(context, 40, if (p.online) Ui.GLASS_STRONG else Ui.GLASS), dp(40).toFloat())
        setPadding(dp(12), dp(12), dp(14), dp(12))
        addView(Ui.avatar(context, p, 52))
        val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(8), 0) }
        texts.addView(Ui.text(context, p.name, 16f, Ui.INK, Ui.MEDIUM).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
        texts.addView(Ui.text(context, if (p.online) "Online" else "Last seen ${ago(p.lastSeen)}", 13.5f,
            if (p.online) Ui.GREEN_TEXT else Ui.INK_2, if (p.online) Ui.MEDIUM else Ui.REGULAR).apply { setPadding(0, dp(4), 0, 0) })
        addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(FrameLayout(context).apply {
            background = Ui.oval(intArrayOf(Ui.WHITE, Ui.WHITE)); elevation = dp(2).toFloat()
            addView(Ui.icon(context, R.drawable.ic_arrow, Ui.CYAN_INK, 17), FrameLayout.LayoutParams(dp(17), dp(17), Gravity.CENTER))
        }, LinearLayout.LayoutParams(dp(34), dp(34)))
        isClickable = true; isFocusable = true; contentDescription = "Open ${p.name}"
        setOnClickListener { openDevice(p) }
        setOnLongClickListener { if (!Demo.isDemo(p)) forgetDialog(p); true }
        Ui.pressable(this, .985f)
    }

    private fun emptyCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        background = Ui.glass(context, 28)
        setPadding(dp(22), dp(30), dp(22), dp(28))
        val radar = FrameLayout(context)
        radar.addView(Ui.ripples(context, 120, intArrayOf(0x996ADBF7.toInt(), 0x3325B2E6), periodMs = 3000))
        radar.addView(FrameLayout(context).apply {
            background = Ui.cyan(context, 40); elevation = dp(6).toFloat()
            addView(Ui.icon(context, R.drawable.ic_wifi, Ui.ON_CYAN, 26), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
        }, FrameLayout.LayoutParams(dp(58), dp(58), Gravity.CENTER))
        addView(radar, LinearLayout.LayoutParams(dp(120), dp(120)).apply { bottomMargin = dp(16) })
        addView(Ui.text(context, "Looking for your family's devices", 19f, Ui.INK, Ui.BOLD).apply { gravity = Gravity.CENTER })
        addView(Ui.text(context, "Install KinPing on the other phones and tablets, open it once, and join the same Wi-Fi. They show up here by themselves.",
            14f, Ui.INK_2).apply { gravity = Gravity.CENTER; setLineSpacing(0f, 1.35f); setPadding(0, dp(8), 0, 0) })
    }

    private fun renderSetup() {
        setupBox.removeAllViews()
        val nm = getSystemService(NotificationManager::class.java)
        val pm = getSystemService(PowerManager::class.java)
        val notifOff = (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) ||
            nm?.areNotificationsEnabled() == false
        if (notifOff) banner("Calls can't pop up yet", "Turn on notifications") {
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        }
        if (Build.VERSION.SDK_INT >= 34 && nm?.canUseFullScreenIntent() == false) banner("Locked screen stays dark", "Allow full-screen alerts") {
            tryStart(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")))
        }
        if (pm?.isIgnoringBatteryOptimizations(packageName) == false) banner("Battery saver may block calls", "Choose Allow on the next screen") {
            @Suppress("BatteryLife")
            tryStart(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        }
    }

    private fun banner(title: String, sub: String, onTap: () -> Unit) {
        val b = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.ripple(Ui.glass(context, 20, Ui.GLASS_STRONG), dp(20).toFloat())
            setPadding(dp(12), dp(12), dp(14), dp(12))
            addView(FrameLayout(context).apply {
                background = Ui.oval(intArrayOf(Ui.AMBER_BG, Ui.AMBER_BG))
                addView(Ui.icon(context, R.drawable.ic_alert, Ui.AMBER, 20), FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
            }, LinearLayout.LayoutParams(dp(38), dp(38)))
            val t = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(8), 0) }
            t.addView(Ui.text(context, title, 14.5f, Ui.INK, Ui.MEDIUM))
            t.addView(Ui.text(context, sub, 13f, Ui.INK_2).apply { setPadding(0, dp(3), 0, 0) })
            addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(Ui.icon(context, R.drawable.ic_arrow, Ui.CYAN_INK, 18))
            isClickable = true; setOnClickListener { onTap() }
            Ui.pressable(this, .98f)
        }
        setupBox.addView(b, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
    }

    // ---------- Actions ----------

    private fun openDevice(p: Peer?) {
        startActivity(Intent(this, DeviceActivity::class.java).putExtra(DeviceActivity.EXTRA_PEER, p?.id ?: DeviceActivity.EVERYONE))
    }

    private fun ringAll(kind: CallKind) {
        val peers = Hub.visible(store)
        if (peers.isEmpty()) return
        toast("Ringing everyone…")
        Net.ring(this, store, peers, kind, kind.title) { failed ->
            toast(if (failed.isEmpty()) "It's ringing" else "Couldn't reach ${failed.joinToString()}")
        }
    }

    /** Bottom sheet: this device's name and how it rings. */
    private fun settingsSheet(firstTime: Boolean) {
        val dlg = Dialog(this)
        var picked = store.ringMode
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(0xF7FFFFFF.toInt())
                val r = dp(32).toFloat(); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
            setPadding(dp(20), dp(12), dp(20), dp(16))
            clipChildren = false
        }
        sheet.addView(View(this).apply { background = Ui.solid(0xFFD3DEE6.toInt(), dp(3).toFloat()) },
            LinearLayout.LayoutParams(dp(40), dp(5)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(18) })
        sheet.addView(Ui.text(this, if (firstTime) "Name this device" else "This device", 22f, Ui.INK, Ui.BOLD))

        fun label(s: String) = Ui.text(this, s, 13f, Ui.INK_2, Ui.MEDIUM).apply { setPadding(dp(4), dp(18), 0, dp(8)) }
        sheet.addView(label("Name everyone sees"))
        val input = EditText(this).apply {
            setText(if (store.hasName()) store.myName else "")
            hint = "e.g. Mom's phone"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setTextColor(Ui.INK); setHintTextColor(Ui.MUTED); textSize = 16f
            background = GradientDrawable().apply { setColor(0xFFF4F9FC.toInt()); cornerRadius = dp(30).toFloat(); setStroke(dp(1), 0xFFDCE7EE.toInt()) }
            setPadding(dp(20), 0, dp(20), 0)
            setSingleLine()
        }
        sheet.addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)))

        sheet.addView(label("When someone rings this device"))
        val rows = mutableListOf<Pair<RingMode, LinearLayout>>()
        fun paint() = rows.forEach { (m, v) -> styleMode(v, m == picked) }
        for (m in RingMode.entries) {
            val r = modeRow(m) { picked = m; paint() }
            rows += m to r
            sheet.addView(r, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        }
        paint()

        val actions = LinearLayout(this).apply { setPadding(0, dp(12), 0, dp(10)); clipToPadding = false; clipChildren = false }
        actions.addView(Ui.pill(this, if (firstTime) "Later" else "Cancel", null, Ui.PillStyle.GHOST, 16f) { dlg.dismiss() },
            LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginEnd = dp(10) })
        actions.addView(Ui.pill(this, "Save", null, Ui.PillStyle.CYAN, 16f) {
            val name = input.text.toString().trim()
            if (name.isNotEmpty()) store.myName = name
            val changed = picked != store.ringMode
            store.ringMode = picked
            IntercomService.start(this, IntercomService.ACTION_HELLO)
            render(); dlg.dismiss()
            if (changed) toast("Calls here: ${picked.label}")
        }, LinearLayout.LayoutParams(0, dp(52), 1.4f))
        sheet.addView(actions)

        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        dlg.setContentView(sheet)
        dlg.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            setDimAmount(.28f)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            attributes = attributes.apply { windowAnimations = android.R.style.Animation_InputMethod }
        }
        Ui.applyInsets(sheet)
        dlg.show()
    }

    private fun modeRow(m: RingMode, onPick: () -> Unit) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(10), dp(14), dp(10))
        val ic = FrameLayout(context).apply {
            addView(Ui.icon(context, m.icon, Ui.INK_2, 20), FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
        }
        addView(ic, LinearLayout.LayoutParams(dp(44), dp(44)))
        val t = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(8), 0) }
        t.addView(Ui.text(context, m.label, 15.5f, Ui.INK, Ui.BOLD))
        t.addView(Ui.text(context, m.sub, 13f, Ui.INK_2).apply { setPadding(0, dp(3), 0, 0) })
        addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val tick = FrameLayout(context).apply {
            addView(Ui.icon(context, R.drawable.ic_check, Ui.WHITE, 15), FrameLayout.LayoutParams(dp(15), dp(15), Gravity.CENTER))
        }
        addView(tick, LinearLayout.LayoutParams(dp(26), dp(26)))
        isClickable = true; contentDescription = m.label
        setOnClickListener { onPick() }
        Ui.pressable(this, .98f)
    }

    private fun styleMode(v: LinearLayout, on: Boolean) {
        v.background = GradientDrawable().apply {
            cornerRadius = dp(22).toFloat()
            setColor(if (on) 0xFFEAF8FD.toInt() else 0xFFF6FAFC.toInt())
            setStroke(dp(1.5f), if (on) Ui.CYAN_2 else 0xFFE2ECF2.toInt())
        }
        val ic = v.getChildAt(0) as FrameLayout
        ic.background = if (on) Ui.cyan(this, 22) else Ui.oval(intArrayOf(Ui.WHITE, Ui.WHITE))
        ((ic.getChildAt(0)) as android.widget.ImageView).imageTintList = android.content.res.ColorStateList.valueOf(if (on) Ui.ON_CYAN else Ui.INK_2)
        val tick = v.getChildAt(2) as FrameLayout
        tick.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            if (on) setColor(Ui.CYAN_2) else { setColor(Color.TRANSPARENT); setStroke(dp(1.5f), 0xFFCBD9E2.toInt()) }
        }
        tick.getChildAt(0).visibility = if (on) View.VISIBLE else View.INVISIBLE
        v.setAccessibilityDelegate(null)
        v.isSelected = on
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

    private fun tryStart(i: Intent) {
        try { startActivity(i) } catch (_: Exception) {
            try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) } catch (_: Exception) { }
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    companion object {
        fun ago(t: Long): String {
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
}
