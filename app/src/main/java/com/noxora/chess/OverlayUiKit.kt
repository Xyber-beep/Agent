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
        accentColor = AppThemeId.fromKey(themeKey).accentHex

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
        accentColor = accent
        darkMode = dark
    }

    fun surfaceColor(): Int = if (darkMode) 0xF01E1B1E.toInt() else 0xF2FFF8F9.toInt()
    fun chipColor(): Int = if (darkMode) 0xFF2D282C.toInt() else 0xFFEDE4E6.toInt()
    fun textColor(): Int = if (darkMode) 0xFFF5ECEE.toInt() else 0xFF22191B.toInt()
    fun mutedColor(): Int = if (darkMode) 0xFFC7B8BC.toInt() else 0xFF6B5B5E.toInt()
    fun outlineColor(): Int = if (darkMode) 0xFF473E42.toInt() else 0xFFD6C3C7.toInt()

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
        setColor(surfaceColor())
        setStroke(dp(c, 1), outlineColor())
    }

    fun m3Chip(c: Context, radiusDp: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dpf(c, radiusDp.toFloat())
        setColor(chipColor())
    }

    fun m3Accent(c: Context, radiusDp: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dpf(c, radiusDp.toFloat())
        setColor(accentColor)
    }

    fun m3Bubble(c: Context, active: Boolean, dotColor: Int): android.graphics.drawable.LayerDrawable {
        val base = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (active) accentColor else surfaceColor())
            setStroke(
                dp(c, if (active) 2 else 1),
                if (active) ColorUtils.blendARGB(accentColor, Color.WHITE, 0.35f) else accentColor
            )
        }
        val dotSize = dp(c, 12)
        val dot = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (dotColor != 0) dotColor else OK)
            setStroke(dp(c, 2), surfaceColor())
        }
        val ld = android.graphics.drawable.LayerDrawable(arrayOf(base, dot))
        ld.setLayerSize(1, dotSize, dotSize)
        ld.setLayerGravity(1, Gravity.TOP or Gravity.END)
        val inset = dp(c, 2)
        ld.setLayerInset(1, 0, inset, inset, 0)
        return ld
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
