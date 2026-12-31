package com.noxora.chess

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.SoundPool
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.noxora.chess.ui.theme.AppThemeId
import java.util.Locale

/**
 * Shared sound, font, formatting, and Material Design 3-inspired drawables
 * used by the WindowManager floating overlay service.
 */
object OverlayUiKit {
    const val OK = 0xFF34D399.toInt()
    const val WARN = 0xFFFBBF24.toInt()
    const val NO = 0xFFFB7185.toInt()

    @Volatile var accentColor: Int = AppThemeId.RUBY.accentHex
    @Volatile var darkMode: Boolean = true

    private var sp: SoundPool? = null
    private var tapId: Int = 0
    var f1: Typeface? = null
        private set
    var f2: Typeface? = null
        private set
    @Volatile
    var muted: Boolean = false
        private set

    fun init(c: Context) {
        val uiPrefs = c.getSharedPreferences("ui", 0)
        muted = uiPrefs.getBoolean("muted", false)
        darkMode = uiPrefs.getBoolean("dark_mode", true)
        val themeKey = uiPrefs.getString("theme_id", AppThemeId.RUBY.key)
        val customCol = uiPrefs.getInt("custom_color", AppThemeId.DEFAULT_CUSTOM_COLOR)
        accentColor = AppThemeId.fromKey(themeKey).effectiveAccent(customCol)

        if (sp != null) return
        sp = SoundPool.Builder()
            .setMaxStreams(3)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
        tapId = sp?.load(c.applicationContext, R.raw.tap, 1) ?: 0
        f1 = Typeface.createFromAsset(c.assets, "Medium.ttf")
        f2 = Typeface.createFromAsset(c.assets, "SemiBold.ttf")
    }

    fun applyTheme(accent: Int, dark: Boolean) {
        accentColor = accent or 0xFF000000.toInt()
        darkMode = dark
    }

    fun surfaceColor(): Int {
        val base = if (darkMode) 0xFF1A1719.toInt() else 0xFFFFFAFB.toInt()
        val tinted = ColorUtils.blendARGB(base, accentColor, if (darkMode) 0.08f else 0.05f)
        return ColorUtils.setAlphaComponent(tinted, if (darkMode) 0xF0 else 0xF4)
    }
    fun chipColor(): Int {
        val base = if (darkMode) 0xFF2B2629.toInt() else 0xFFECE4E6.toInt()
        return ColorUtils.blendARGB(base, accentColor, if (darkMode) 0.10f else 0.08f)
    }
    fun textColor(): Int = if (darkMode) 0xFFF5ECEE.toInt() else 0xFF22191B.toInt()
    fun mutedColor(): Int = if (darkMode) 0xFFC7B8BC.toInt() else 0xFF6B5B5E.toInt()
    fun outlineColor(): Int = ColorUtils.blendARGB(
        if (darkMode) 0xFF473E42.toInt() else 0xFFD6C3C7.toInt(),
        accentColor,
        if (darkMode) 0.25f else 0.22f
    )

    fun toggleMute(c: Context) {
        muted = !muted
        c.getSharedPreferences("ui", 0).edit().putBoolean("muted", muted).apply()
    }

    fun soundLabel(): String = if (muted) "Bisu" else "Suara"

    fun sound() {
        if (!muted) {
            sp?.play(tapId, 0.9f, 0.9f, 1, 0, 1f)
        }
    }

    fun dp(c: Context, v: Int): Int =
        (v * c.resources.displayMetrics.density).toInt()

    fun dpf(c: Context, v: Float): Float =
        v * c.resources.displayMetrics.density

    fun m3Panel(c: Context, radiusDp: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dpf(c, radiusDp.toFloat())
        val topCol = ColorUtils.blendARGB(surfaceColor(), accentColor, if (darkMode) 0.14f else 0.08f)
        val botCol = surfaceColor()
        colors = intArrayOf(
            ColorUtils.setAlphaComponent(topCol, if (darkMode) 0xF5 else 0xF8),
            ColorUtils.setAlphaComponent(botCol, if (darkMode) 0xF2 else 0xF6)
        )
        orientation = GradientDrawable.Orientation.TOP_BOTTOM
        setStroke(dp(c, 1), ColorUtils.setAlphaComponent(outlineColor(), 0xCC))
    }

    fun m3DividerColor(): Int = ColorUtils.setAlphaComponent(outlineColor(), if (darkMode) 0x66 else 0x88)

    fun m3Chip(c: Context, radiusDp: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dpf(c, radiusDp.toFloat())
        setColor(chipColor())
        setStroke(dp(c, 1), ColorUtils.setAlphaComponent(outlineColor(), if (darkMode) 0x55 else 0x66))
    }

    fun m3Accent(c: Context, radiusDp: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dpf(c, radiusDp.toFloat())
        val endCol = ColorUtils.blendARGB(accentColor, Color.BLACK, 0.18f)
        colors = intArrayOf(accentColor, endCol)
        orientation = GradientDrawable.Orientation.TL_BR
    }

    fun m3BubbleRing(c: Context, active: Boolean): android.graphics.drawable.GradientDrawable =
        android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(Color.TRANSPARENT)
            setStroke(
                dp(c, if (active) 3 else 2),
                if (active) ColorUtils.blendARGB(accentColor, Color.WHITE, 0.30f) else accentColor
            )
        }

    fun m3StatusDot(c: Context, dotColor: Int): android.graphics.drawable.GradientDrawable =
        android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(if (dotColor != 0) dotColor else OK)
            setStroke(dp(c, 2), surfaceColor())
        }

    fun circularLogoBitmap(c: Context, resId: Int, sizePx: Int): android.graphics.Bitmap? {
        if (sizePx <= 0) return null
        val src = android.graphics.BitmapFactory.decodeResource(c.resources, resId) ?: return null
        val minSide = kotlin.math.min(src.width, src.height)
        val xOff = (src.width - minSide) / 2
        val yOff = (src.height - minSide) / 2
        val square = if (xOff == 0 && yOff == 0) src else android.graphics.Bitmap.createBitmap(src, xOff, yOff, minSide, minSide)
        val scaled = if (square.width == sizePx && square.height == sizePx) square
        else android.graphics.Bitmap.createScaledBitmap(square, sizePx, sizePx, true)
        val out = android.graphics.Bitmap.createBitmap(sizePx, sizePx, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.BitmapShader(
                scaled,
                android.graphics.Shader.TileMode.CLAMP,
                android.graphics.Shader.TileMode.CLAMP
            )
        }
        val r = sizePx / 2f
        canvas.drawCircle(r, r, r, paint)
        if (scaled !== square && scaled !== src) scaled.recycle()
        if (square !== src) square.recycle()
        src.recycle()
        return out
    }

    fun press(v: View) {
        v.setOnTouchListener { w, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> w.animate().scaleX(0.94f).scaleY(0.94f).setDuration(80).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    w.animate().scaleX(1f).scaleY(1f).setDuration(180)
                        .setInterpolator(OvershootInterpolator(1.8f)).start()
            }
            false
        }
    }

    fun text(c: Context, s: String, sizeSp: Float, col: Int): TextView {
        init(c)
        return TextView(c).apply {
            text = s
            textSize = sizeSp
            setTextColor(col)
            typeface = f1
            includeFontPadding = false
        }
    }

    fun label(c: Context, s: String): TextView =
        text(c, s, 11f, mutedColor()).apply {
            typeface = f2
            letterSpacing = 0.12f
        }

    fun btn(c: Context, s: String, l: View.OnClickListener?): TextView {
        init(c)
        return text(c, s, 12f, textColor()).apply {
            typeface = f2
            gravity = Gravity.CENTER
            background = m3Chip(c, 14)
            val px = dp(c, 10)
            val py = dp(c, 10)
            setPadding(px, py, px, py)
            setOnClickListener { v ->
                sound()
                l?.onClick(v)
            }
            press(this)
        }
    }

    fun formatBytes(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
