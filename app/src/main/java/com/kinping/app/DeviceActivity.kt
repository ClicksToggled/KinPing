package com.kinping.app

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Ring one device (or everyone): quick calls or a message of your own. */
class DeviceActivity : Activity() {

    companion object {
        const val EXTRA_PEER = "peer"
        const val EVERYONE = "everyone"
    }

    private lateinit var store: Store
    private lateinit var targetId: String
    private lateinit var title: TextView
    private lateinit var infoLine: LinearLayout
    private lateinit var tabQuick: TextView
    private lateinit var tabCustom: TextView
    private lateinit var paneQuick: LinearLayout
    private lateinit var paneCustom: LinearLayout
    private lateinit var input: EditText
    private var fab: View? = null
    private val onChange: () -> Unit = { renderInfo() }

    private val everyone get() = targetId == EVERYONE
    private fun dp(v: Number) = Ui.dp(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        Hub.load(this)
        targetId = intent.getStringExtra(EXTRA_PEER) ?: EVERYONE
        Ui.edgeToEdge(this)
        setContentView(build())
        renderInfo()
    }

    override fun onResume() { super.onResume(); Hub.listen(onChange) }
    override fun onPause() { super.onPause(); Hub.unlisten(onChange) }

    private fun targets(): List<Peer> =
        if (everyone) Hub.visible(store) else listOfNotNull(Hub.find(store, targetId))

    // ---------- Layout ----------

    private fun build(): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(14), dp(20), dp(110)) }

        // Nav bar
        val nav = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        nav.addView(Ui.roundButton(this, R.drawable.ic_back, 50, "Back") { finish() })
        title = Ui.text(this, "", 20f, Ui.INK, Ui.BOLD).apply {
            gravity = Gravity.CENTER; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(dp(8), 0, dp(8), 0)
        }
        nav.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        nav.addView(Ui.roundButton(this, R.drawable.ic_x, 50, "Close") { finish() })
        col.addView(nav, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(20) })

        // Info card
        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = Ui.glass(context, 28); setPadding(dp(16), dp(16), dp(16), dp(16)) }
        infoLine = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        info.addView(infoLine)
        val btns = LinearLayout(this).apply { setPadding(0, dp(14), 0, 0) }
        btns.addView(Ui.pill(this, "Ring now", R.drawable.ic_sound, Ui.PillStyle.GHOST) { ring(CallKind.COME, CallKind.COME.title) },
            LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(10) })
        btns.addView(Ui.pill(this, "Write", R.drawable.ic_edit, Ui.PillStyle.GHOST) { showTab(false) }, LinearLayout.LayoutParams(0, dp(48), 1f))
        info.addView(btns)
        col.addView(info, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })

        // Tabs
        val tabs = LinearLayout(this).apply { background = Ui.glass(context, 30); setPadding(dp(5), dp(5), dp(5), dp(5)) }
        tabQuick = tab("Quick calls") { showTab(true) }
        tabCustom = tab("Your message") { showTab(false) }
        tabs.addView(tabQuick, LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(6) })
        tabs.addView(tabCustom, LinearLayout.LayoutParams(0, dp(40), 1f))
        col.addView(tabs, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(16) })

        // Quick calls
        paneQuick = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        paneQuick.addView(heading("What's it about?"))
        val pair = LinearLayout(this)
        pair.addView(callCard(CallKind.TEA, "Tea's ready", wide = false), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(12) })
        pair.addView(callCard(CallKind.DINNER, "Dinner's ready", wide = false), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        paneQuick.addView(pair)
        paneQuick.addView(callCard(CallKind.COME, "Come here, please", wide = true),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
        col.addView(paneQuick)

        // Your message
        paneCustom = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        paneCustom.addView(heading("Write your own"))
        val compose = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = Ui.glass(context, 28); setPadding(dp(14), dp(14), dp(14), dp(14)) }
        input = EditText(this).apply {
            hint = "Type a message…"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            gravity = Gravity.TOP or Gravity.START
            setTextColor(Ui.INK); setHintTextColor(Ui.MUTED); textSize = 16f
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xBFFFFFFF.toInt()); cornerRadius = dp(20).toFloat(); setStroke(dp(1), Ui.GLASS_LINE)
            }
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        compose.addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(104)))
        val chips = LinearLayout(this)
        for (c in listOf("Bring the washing in", "Phone call for you", "Time to leave", "Can you help me?")) {
            chips.addView(Ui.pill(this, c, null, Ui.PillStyle.GHOST, 13.5f) { input.setText(c); input.setSelection(c.length) }.apply {
                setPadding(dp(14), 0, dp(14), 0); elevation = 0f
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)).apply { marginEnd = dp(8) })
        }
        compose.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chips) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12); bottomMargin = dp(14) })
        compose.addView(Ui.pill(this, "Ring with message", R.drawable.ic_send, Ui.PillStyle.CYAN, 16f) { sendCustom() },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)))
        paneCustom.addView(compose)
        col.addView(paneCustom)

        val scroll = ScrollView(this).apply { isFillViewport = true; clipToPadding = false; addView(col) }
        Ui.applyInsets(col)

        // Floating message button
        val fab = FrameLayout(this).apply {
            this@DeviceActivity.fab = this
            background = Ui.ripple(Ui.oval(intArrayOf(Ui.CYAN_1, Ui.CYAN_2)), dp(30).toFloat())
            elevation = dp(8).toFloat()
            if (android.os.Build.VERSION.SDK_INT >= 28) { outlineSpotShadowColor = Ui.CYAN_2; outlineAmbientShadowColor = Ui.CYAN_2 }
            addView(Ui.icon(context, R.drawable.ic_chat, Ui.ON_CYAN, 24), FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
            contentDescription = "Write a message"; isClickable = true
            setOnClickListener { showTab(false) }
            Ui.pressable(this, .93f)
        }
        val root = skyScreen(this, scroll)
        val fabWrap = FrameLayout(this).apply { setPadding(0, 0, dp(22), dp(26)); addView(fab, FrameLayout.LayoutParams(dp(60), dp(60), Gravity.BOTTOM or Gravity.END)) }
        Ui.applyInsets(fabWrap)
        root.addView(fabWrap, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        fabWrap.isClickable = false
        showTab(true)
        return root
    }

    private fun heading(s: String) = Ui.text(this, s, 22f, Ui.INK, Ui.BOLD).apply { setPadding(dp(2), dp(4), 0, dp(12)) }

    private fun tab(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label; gravity = Gravity.CENTER; textSize = 14f; typeface = Ui.MEDIUM
        isClickable = true; setOnClickListener { onClick() }
    }

    private fun showTab(quick: Boolean) {
        for ((t, on) in listOf(tabQuick to quick, tabCustom to !quick)) {
            t.background = if (on) Ui.cyan(this, 30) else null
            t.setTextColor(if (on) Ui.ON_CYAN else Ui.INK_2)
            t.elevation = if (on) dp(4).toFloat() else 0f
            t.outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
        }
        paneQuick.visibility = if (quick) View.VISIBLE else View.GONE
        paneCustom.visibility = if (quick) View.GONE else View.VISIBLE
        fab?.visibility = if (quick) View.VISIBLE else View.GONE // it only opens this tab
        if (!quick) {
            input.requestFocus()
            input.post { getSystemService(InputMethodManager::class.java)?.showSoftInput(input, 0) }
        }
    }

    private fun callCard(kind: CallKind, label: String, wide: Boolean) = LinearLayout(this).apply {
        background = Ui.ripple(Ui.glass(context, 28), dp(28).toFloat())
        clipChildren = false // keep the tile's rounded shadow whole
        // The white tile sits inset in a slightly larger frame so its soft shadow is never clipped square.
        val tile = FrameLayout(context).apply {
            val inner = FrameLayout(context).apply {
                background = Ui.solid(Ui.WHITE, dp(17).toFloat()); elevation = dp(3).toFloat()
                outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
                addView(Ui.icon(context, kind.icon, Ui.CYAN_INK, 26), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
            }
            addView(inner, FrameLayout.LayoutParams(dp(50), dp(50), Gravity.CENTER))
        }
        val t = Ui.text(context, label, 16.5f, Ui.INK, Ui.BOLD)
        val s = Ui.text(context, kind.sub, 13f, Ui.INK_2).apply { setPadding(0, dp(4), 0, 0) }
        if (wide) {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            addView(tile, LinearLayout.LayoutParams(dp(58), dp(58)))
            val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, 0, 0); addView(t); addView(s) }
            addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        } else {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(12), dp(18), dp(12), dp(16))
            addView(tile, LinearLayout.LayoutParams(dp(58), dp(58)).apply { bottomMargin = dp(12) })
            t.gravity = Gravity.CENTER; s.gravity = Gravity.CENTER
            addView(t); addView(s)
        }
        isClickable = true; isFocusable = true; contentDescription = label
        setOnClickListener { ring(kind, kind.title) }
        Ui.pressable(this, .97f)
    }

    private fun renderInfo() {
        infoLine.removeAllViews()
        val ts = targets()
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        if (everyone) {
            title.text = "Everyone"
            infoLine.addView(Ui.avatarStack(this, ts, 40))
            texts.addView(Ui.text(this, "${ts.size} devices", 17f, Ui.INK, Ui.BOLD))
            texts.addView(Ui.text(this, "${ts.count { it.online }} online now", 13f, Ui.INK_2).apply { setPadding(0, dp(4), 0, 0) })
        } else {
            val p = ts.firstOrNull() ?: run { finish(); return }
            title.text = p.name
            infoLine.addView(Ui.avatar(this, p, 50))
            texts.addView(Ui.text(this, if (p.online) "Online now" else "Asleep or away", 17f, Ui.INK, Ui.BOLD))
            texts.addView(Ui.text(this, if (p.online) "On the home Wi-Fi" else "Last seen ${MainActivity.ago(p.lastSeen)} · will still try",
                13f, Ui.INK_2).apply { setPadding(0, dp(4), 0, 0) })
        }
        infoLine.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    }

    // ---------- Sending ----------

    private fun sendCustom() {
        val t = input.text.toString().trim()
        if (t.isEmpty()) { toast("Type a message first"); return }
        ring(CallKind.CUSTOM, t)
        input.setText("")
    }

    private fun ring(kind: CallKind, text: String) {
        val ts = targets()
        if (ts.isEmpty()) { toast("No devices to ring yet"); return }
        toast("Ringing ${if (everyone) "everyone" else ts.first().name}…")
        Net.ring(this, store, ts, kind, text) { failed ->
            toast(if (failed.isEmpty()) "It's ringing" else "Couldn't reach ${failed.joinToString()}. Is it on this Wi-Fi?")
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
