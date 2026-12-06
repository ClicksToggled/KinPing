package com.kinping.app

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.StateListAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.cos
import kotlin.math.sin

/** The "sky and glass" look: colours, type and small view builders shared by every screen. */
object Ui {
    const val SKY_1 = 0xFFCDE7F6.toInt()
    const val SKY_2 = 0xFFE4F2FA.toInt()
    const val SKY_3 = 0xFFF2F8F6.toInt()
    const val INK = 0xFF0F1E2C.toInt()
    const val INK_2 = 0xFF4A5B6A.toInt()
    const val MUTED = 0xFF8796A3.toInt()
    const val GLASS = 0x99FFFFFF.toInt()
    const val GLASS_STRONG = 0xC7FFFFFF.toInt()
    const val GLASS_LINE = 0xE6FFFFFF.toInt()
    const val CYAN_1 = 0xFF6ADBF7.toInt()
    const val CYAN_2 = 0xFF25B2E6.toInt()
    const val CYAN_INK = 0xFF0B6F95.toInt()
    const val ON_CYAN = 0xFF06384D.toInt()
    const val GREEN = 0xFF22C55E.toInt()
    const val GREEN_TEXT = 0xFF0E9F6E.toInt()
    const val RED = 0xFFF0393B.toInt()
    const val AMBER = 0xFFE59E0B.toInt()
    const val AMBER_BG = 0xFFFFF4D6.toInt()
    const val WHITE = Color.WHITE

    val BOLD: Typeface = Typeface.create("sans-serif", Typeface.BOLD)
    val MEDIUM: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val REGULAR: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)

    /** Avatar colours, picked by a device's id so each device keeps its colour. */
    private val AVATARS = listOf(
        intArrayOf(0xFF4FB7E3.toInt(), 0xFF1F7FB0.toInt()),
        intArrayOf(0xFF5CCB8A.toInt(), 0xFF23885A.toInt()),
        intArrayOf(0xFFF4A261.toInt(), 0xFFD9692B.toInt()),
        intArrayOf(0xFF6FA8F5.toInt(), 0xFF2F64C9.toInt()),
        intArrayOf(0xFFF27E8E.toInt(), 0xFFC94459.toInt()),
        intArrayOf(0xFF45C4B0.toInt(), 0xFF1B8C7C.toInt()),
    )
    private val OFFLINE = intArrayOf(0xFF9AA9B5.toInt(), 0xFF5E6E7B.toInt())
    private val ME = intArrayOf(0xFF3FA9D6.toInt(), 0xFF1C6F9B.toInt())

    fun dp(ctx: Context, v: Number): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    // ---------- Drawables ----------

    fun glass(ctx: Context, radiusDp: Int, fill: Int = GLASS) = GradientDrawable().apply {
        setColor(fill); cornerRadius = dp(ctx, radiusDp).toFloat(); setStroke(dp(ctx, 1), GLASS_LINE)
    }

    fun cyan(ctx: Context, radiusDp: Int) = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(CYAN_1, CYAN_2)).apply {
        cornerRadius = dp(ctx, radiusDp).toFloat()
    }

    fun oval(colors: IntArray, strokePx: Int = 0) = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
        shape = GradientDrawable.OVAL
        if (strokePx > 0) setStroke(strokePx, WHITE)
    }

    fun solid(color: Int, radiusPx: Float) = GradientDrawable().apply { setColor(color); cornerRadius = radiusPx }

    fun ripple(content: Drawable, radiusPx: Float) =
        RippleDrawable(ColorStateList.valueOf(0x220B6F95), content, solid(WHITE, radiusPx))

    // ---------- Views ----------

    fun text(ctx: Context, s: CharSequence, sp: Float, color: Int = INK, face: Typeface = REGULAR) = TextView(ctx).apply {
        text = s
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(color)
        typeface = face
        includeFontPadding = false
        setLineSpacing(0f, 1.15f)
    }

    fun icon(ctx: Context, res: Int, color: Int, sizeDp: Int) = ImageView(ctx).apply {
        setImageResource(res)
        imageTintList = ColorStateList.valueOf(color)
        layoutParams = LinearLayout.LayoutParams(dp(ctx, sizeDp), dp(ctx, sizeDp))
    }

    /** Buttons and cards shrink slightly while pressed. */
    fun pressable(v: View, scale: Float = .96f) {
        val down = AnimatorSet().apply {
            playTogether(ObjectAnimator.ofFloat(v, View.SCALE_X, scale), ObjectAnimator.ofFloat(v, View.SCALE_Y, scale)); duration = 90
        }
        val up = AnimatorSet().apply {
            playTogether(ObjectAnimator.ofFloat(v, View.SCALE_X, 1f), ObjectAnimator.ofFloat(v, View.SCALE_Y, 1f)); duration = 160
        }
        v.stateListAnimator = StateListAnimator().apply {
            addState(intArrayOf(android.R.attr.state_pressed), down)
            addState(intArrayOf(), up)
        }
    }

    /** A round white button with a line icon, like the menu, back and close buttons. */
    fun roundButton(ctx: Context, res: Int, sizeDp: Int, desc: String, onClick: () -> Unit) = FrameLayout(ctx).apply {
        val size = dp(ctx, sizeDp)
        layoutParams = LinearLayout.LayoutParams(size, size)
        background = ripple(oval(intArrayOf(0xEEFFFFFF.toInt(), 0xEEFFFFFF.toInt())).apply { setStroke(dp(ctx, 1), GLASS_LINE) }, size / 2f)
        elevation = dp(ctx, 3).toFloat()
        outlineProvider = ViewOutlineProvider.BACKGROUND
        if (Build.VERSION.SDK_INT >= 28) { outlineSpotShadowColor = 0xFF3E7096.toInt(); outlineAmbientShadowColor = 0xFF3E7096.toInt() }
        addView(icon(ctx, res, INK, 22), FrameLayout.LayoutParams(dp(ctx, 22), dp(ctx, 22), Gravity.CENTER))
        contentDescription = desc
        isClickable = true; isFocusable = true
        setOnClickListener { onClick() }
        pressable(this, .93f)
    }

    enum class PillStyle { CYAN, GHOST }

    /** A pill-shaped button: cyan for the main action, white glass for the rest. */
    fun pill(ctx: Context, label: String, iconRes: Int?, style: PillStyle, sp: Float = 15.5f, onClick: () -> Unit) = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        val r = dp(ctx, 30).toFloat()
        background = if (style == PillStyle.CYAN) ripple(cyan(ctx, 30), r) else ripple(glass(ctx, 30, 0xE6FFFFFF.toInt()), r)
        val fg = if (style == PillStyle.CYAN) ON_CYAN else INK
        if (style == PillStyle.CYAN) {
            elevation = dp(ctx, 6).toFloat()
            if (Build.VERSION.SDK_INT >= 28) { outlineSpotShadowColor = CYAN_2; outlineAmbientShadowColor = CYAN_2 }
        }
        outlineProvider = ViewOutlineProvider.BACKGROUND
        val padH = dp(ctx, 18)
        setPadding(padH, 0, padH, 0)
        if (iconRes != null) addView(icon(ctx, iconRes, fg, 18).apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(ctx, 8)
        })
        addView(text(ctx, label, sp, fg, MEDIUM).apply { maxLines = 1 })
        contentDescription = label
        isClickable = true; isFocusable = true
        setOnClickListener { onClick() }
        pressable(this)
    }

    /** A device's round avatar: its colour, a phone or tablet icon and, if online, a green dot. */
    fun avatar(ctx: Context, peer: Peer?, sizeDp: Int, showDot: Boolean = true) = FrameLayout(ctx).apply {
        val size = dp(ctx, sizeDp)
        layoutParams = LinearLayout.LayoutParams(size, size)
        clipChildren = false; clipToPadding = false // let the round shadow spill past the square frame
        val colors = when {
            peer == null -> ME
            !peer.online -> OFFLINE
            else -> AVATARS[(peer.id.hashCode() and 0x7FFFFFFF) % AVATARS.size]
        }
        val disc = View(ctx).apply {
            background = oval(colors, dp(ctx, 2))
            elevation = dp(ctx, 2).toFloat()
            outlineProvider = ViewOutlineProvider.BACKGROUND
        }
        val inset = dp(ctx, 3) // room for the soft shadow inside the frame, so no parent clips it square
        addView(disc, FrameLayout.LayoutParams(size - 2 * inset, size - 2 * inset, Gravity.CENTER))
        val iconRes = if (peer?.kind == "tablet") R.drawable.ic_tablet else R.drawable.ic_phone
        val iconSize = (sizeDp * .42f).toInt()
        addView(icon(ctx, iconRes, WHITE, iconSize).apply { elevation = dp(ctx, 3).toFloat(); outlineProvider = null },
            FrameLayout.LayoutParams(dp(ctx, iconSize), dp(ctx, iconSize), Gravity.CENTER))
        if (showDot && peer != null && peer.online) {
            val d = dp(ctx, (sizeDp * .28f).coerceAtLeast(12f))
            addView(View(ctx).apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(GREEN); setStroke(dp(ctx, 2.5f), WHITE) }
                elevation = dp(ctx, 4).toFloat()
            }, FrameLayout.LayoutParams(d, d, Gravity.BOTTOM or Gravity.END))
        }
        if (peer != null && !peer.online) alpha = .75f
    }

    /** Several avatars overlapping, for the "Everyone" card. */
    fun avatarStack(ctx: Context, peers: List<Peer>, sizeDp: Int) = LinearLayout(ctx).apply {
        peers.take(3).forEachIndexed { i, p ->
            addView(avatar(ctx, p, sizeDp, showDot = false).apply {
                (layoutParams as LinearLayout.LayoutParams).marginStart = if (i == 0) 0 else -dp(ctx, sizeDp / 3)
            })
        }
    }

    // ---------- Screens ----------

    /** Draws edge to edge with dark status bar icons on the sky. */
    fun edgeToEdge(a: Activity) {
        @Suppress("DEPRECATION")
        a.window.apply {
            statusBarColor = Color.TRANSPARENT
            navigationBarColor = Color.TRANSPARENT
            decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                (if (Build.VERSION.SDK_INT >= 27) View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0)
        }
    }

    /** Keeps [content] clear of the status and navigation bars. */
    fun applyInsets(content: View, extraBottomDp: Int = 0) {
        val l = content.paddingLeft; val t = content.paddingTop; val r = content.paddingRight; val b = content.paddingBottom
        content.setOnApplyWindowInsetsListener { v, insets ->
            @Suppress("DEPRECATION")
            v.setPadding(l + insets.systemWindowInsetLeft, t + insets.systemWindowInsetTop, r + insets.systemWindowInsetRight,
                b + insets.systemWindowInsetBottom + dp(v.context, extraBottomDp))
            insets
        }
    }

    /** Endless soft pulse rings behind a circle (calls, "looking for devices"). */
    fun ripples(ctx: Context, sizeDp: Int, colors: IntArray, count: Int = 3, periodMs: Long = 2400) = FrameLayout(ctx).apply {
        val size = dp(ctx, sizeDp)
        layoutParams = LinearLayout.LayoutParams(size, size)
        repeat(count) { i ->
            val ring = View(ctx).apply {
                background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, colors).apply { shape = GradientDrawable.OVAL }
                alpha = 0f
            }
            addView(ring, FrameLayout.LayoutParams(size, size))
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = periodMs; repeatCount = ValueAnimator.INFINITE; startDelay = periodMs * i / count
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    val f = it.animatedValue as Float
                    ring.scaleX = .55f + .65f * f; ring.scaleY = ring.scaleX; ring.alpha = .7f * (1 - f)
                }
                start()
            }
        }
    }
}

/** The background of every screen: pale sky, a few soft clouds and green hills along the bottom. */
class SkyView(ctx: Context) : View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hills = arrayOf(
        Triple("M0 100C60 72 120 88 190 78S320 52 390 82V230H0Z", intArrayOf(0xBFCFE6C2.toInt(), 0xBFA9D298.toInt()), 0),
        Triple("M0 145C70 115 140 136 210 120S330 104 390 130V230H0Z", intArrayOf(0xFFA6D189.toInt(), 0xFF74B35B.toInt()), 0),
        Triple("M0 188C80 162 160 182 240 168S350 160 390 176V230H0Z", intArrayOf(0xFF82BB64.toInt(), 0xFF4F9140.toInt()), 0),
    )

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        paint.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(Ui.SKY_1, Ui.SKY_2, Ui.SKY_3, 0xFFEAF4EA.toInt()),
            floatArrayOf(0f, .38f, .7f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)

        cloud(c, w * .18f, h * .09f, w * .46f, h * .085f, 0xD9FFFFFF.toInt())
        cloud(c, w * .8f, h * .14f, w * .56f, h * .095f, 0xB3FFFFFF.toInt())
        cloud(c, w * .6f, h * .3f, w * .41f, h * .07f, 0x73FFFFFF)

        // Hills: drawn in a 390 x 230 box stretched to the bottom of the screen.
        val boxH = Ui.dp(context, 240).toFloat()
        val top = h - boxH
        c.save()
        c.translate(0f, top)
        c.scale(w / 390f, boxH / 230f)
        for ((d, colors, _) in hills) {
            paint.shader = LinearGradient(0f, 60f, 0f, 230f, colors, null, Shader.TileMode.CLAMP)
            c.drawPath(PathParser.parse(d), paint)
        }
        c.restore()
        // Fade the top of the hills into the sky.
        paint.shader = LinearGradient(0f, top, 0f, top + Ui.dp(context, 90), Ui.SKY_3, 0x00F2F8F6, Shader.TileMode.CLAMP)
        c.drawRect(0f, top, w, top + Ui.dp(context, 90), paint)
        paint.shader = null
    }

    private fun cloud(c: Canvas, cx: Float, cy: Float, rx: Float, ry: Float, color: Int) {
        c.save()
        c.scale(1f, ry / rx, cx, cy)
        paint.shader = RadialGradient(cx, cy, rx, color, color and 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, rx, paint)
        c.restore()
    }
}

/** A tiny parser for the few SVG path commands the hills use (M, C, S, V, H, Z). */
object PathParser {
    private val cache = HashMap<String, Path>()

    fun parse(d: String): Path = cache.getOrPut(d) {
        val p = Path()
        val tokens = Regex("[MCSVHZ]|-?\\d*\\.?\\d+").findAll(d).map { it.value }.toList()
        var i = 0; var cmd = ' '
        var x = 0f; var y = 0f; var lastCx = 0f; var lastCy = 0f
        fun num() = tokens[i++].toFloat()
        while (i < tokens.size) {
            val t = tokens[i]
            if (t[0].isLetter()) { cmd = t[0]; i++; if (cmd == 'Z') { p.close(); continue } }
            when (cmd) {
                'M' -> { x = num(); y = num(); p.moveTo(x, y); cmd = 'L' }
                'L' -> { x = num(); y = num(); p.lineTo(x, y) }
                'C' -> {
                    val x1 = num(); val y1 = num(); val x2 = num(); val y2 = num(); x = num(); y = num()
                    p.cubicTo(x1, y1, x2, y2, x, y); lastCx = x2; lastCy = y2
                }
                'S' -> {
                    val x1 = 2 * x - lastCx; val y1 = 2 * y - lastCy
                    val x2 = num(); val y2 = num(); val nx = num(); val ny = num()
                    p.cubicTo(x1, y1, x2, y2, nx, ny); lastCx = x2; lastCy = y2; x = nx; y = ny
                }
                'V' -> { y = num(); p.lineTo(x, y) }
                'H' -> { x = num(); p.lineTo(x, y) }
                else -> i++
            }
        }
        p
    }
}

/** The soft blue star burst tucked into the corner of the Home tiles. */
class StarBurst : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(c: Canvas) {
        val b = bounds
        val cx = b.exactCenterX(); val cy = b.exactCenterY(); val r = b.width() / 2f
        paint.shader = LinearGradient(b.right.toFloat(), b.top.toFloat(), b.left.toFloat(), b.bottom.toFloat(),
            0xD96ECDF5.toInt(), 0x59AAE4FA, Shader.TileMode.CLAMP)
        val path = Path()
        for (k in 0 until 24) {
            val rr = if (k % 2 == 0) r else r * .68f
            val a = Math.PI * 2 * k / 24
            val px = cx + rr * cos(a).toFloat(); val py = cy + rr * sin(a).toFloat()
            if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        c.drawPath(path, paint)
    }
    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(cf: ColorFilter?) { paint.colorFilter = cf }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** A screen = the sky behind + a scrolling or fixed content column on top. */
fun skyScreen(ctx: Context, content: View): FrameLayout = FrameLayout(ctx).apply {
    addView(SkyView(ctx), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
}

/** Clips a view's children to its rounded background (for the tiles' star bursts). */
fun View.clipToRounded() {
    clipToOutline = true
    outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            val r = (view.background as? GradientDrawable)?.cornerRadius ?: 0f
            outline.setRoundRect(0, 0, view.width, view.height, r)
        }
    }
}
