package com.noxora.chess

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.nio.ByteBuffer
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Foreground MediaProjection service managing the Material 3 floating bubble,
 * compact menu, calibration grid, and touch-passthrough Stockfish arrow overlay.
 *
 * Touch passthrough fix (Android 12–16):
 * - Arrow overlay window uses alpha <= 0.78f (strictly below Android's 0.8f
 *   maximumObscuringOpacityForTouch threshold that otherwise blocks untrusted touches),
 *   combined with FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL.
 * - Arrow overlay bounds track the board rect directly and hide (View.GONE) when empty.
 */
class OverlayService : Service() {

    companion object {
        private const val ARROW_TOUCH_SAFE_ALPHA = 0.78f

        @Volatile var engine: Int = 1 // default SF 18 Lite
        @Volatile var mode: Int = 2   // default Cepat (500ms)
        @Volatile var on: Boolean = false
        @Volatile var screen: Boolean = false
        @Volatile var nnueChanged: Boolean = false
        @Volatile var stateVersion: Int = 0
        @Volatile var themeChanged: Boolean = false
    }

    private var sw = 0
    private var sh = 0
    @Volatile private var bx = 0
    @Volatile private var by = 0
    @Volatile private var bs = 0
    @Volatile private var flip = false
    @Volatile private var calib = false
    @Volatile private var autoPlay = false
    @Volatile private var textMode = false
    @Volatile private var side = 0
    @Volatile private var best: Array<String>? = null
    @Volatile private var shown = IntArray(0)

    private var statusText = "Menunggu papan"
    private var menuOpen = false
    private var latestBitmap: Bitmap? = null
    private val captureBitmaps = arrayOfNulls<Bitmap>(3)
    private var captureIdx = 0
    private var captureBuf: ByteBuffer? = null
    private var captureRow: ByteArray? = null
    @Volatile private var cachedBubbleRect: IntArray? = null
    @Volatile private var cachedMenuRect: IntArray? = null

    private lateinit var wm: WindowManager
    private var mp: MediaProjection? = null
    private var vd: VirtualDisplay? = null
    private var ir: ImageReader? = null
    private lateinit var stockfish: StockfishEngine
    private lateinit var analyzer: OverlayAnalyzer

    private var arrowView: OverlayArrowView? = null
    private var arrowLp: WindowManager.LayoutParams? = null
    private var winOffX = 0
    private var winOffY = 0
    private var lastTargetX = Int.MIN_VALUE
    private var lastTargetY = Int.MIN_VALUE
    private var lastTargetS = -1
    private var originFixTries = 0
    private var frameView: View? = null
    private var bubble: FrameLayout? = null
    private var bubbleRing: View? = null
    private var bubbleDot: View? = null
    private var bubbleLogoBmp: Bitmap? = null
    private var menu: LinearLayout? = null
    private var statusTv: TextView? = null
    private var speedLabelTv: TextView? = null
    private var ctrlLabelTv: TextView? = null
    private var dividerTop: View? = null
    private var dividerMid: View? = null
    private var engSwitchBtn: TextView? = null
    private var autoBtn: TextView? = null
    private var sideBtn: TextView? = null
    private var readBtn: TextView? = null
    private var sndBtn: TextView? = null
    private val speedBtns = arrayOfNulls<TextView>(6)
    private var calibRow: LinearLayout? = null
    private var bubblePos: WindowManager.LayoutParams? = null
    private var menuPos: WindowManager.LayoutParams? = null

    private val ui = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || mp != null) return START_NOT_STICKY
        OverlayUiKit.init(this)

        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel("nx", getString(R.string.overlay_notif_channel), NotificationManager.IMPORTANCE_LOW)
        )
        val notif = Notification.Builder(this, "nx")
            .setSmallIcon(R.drawable.ic)
            .setContentTitle(getString(R.string.overlay_notif_title))
            .build()
        startForeground(1, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)

        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val densityDpi: Int
        if (Build.VERSION.SDK_INT >= 30) {
            val bounds = wm.currentWindowMetrics.bounds
            sw = bounds.width()
            sh = bounds.height()
            densityDpi = resources.configuration.densityDpi
        } else {
            val d = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(d)
            sw = d.widthPixels
            sh = d.heightPixels
            densityDpi = d.densityDpi
        }
        bs = min(sw, sh)
        bx = 0
        by = (sh - bs) / 2

        val dataIntent = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra("data", Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra("data")
        }
        if (dataIntent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mp = mpm.getMediaProjection(intent.getIntExtra("code", 0), dataIntent)
        if (mp == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        mp?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                screen = false
                autoPlay = false
                stateVersion++
                showArrows(null, null)
                updateBubbleDot()
                say("Rekam layar mati")
            }
        }, ui)

        ir = ImageReader.newInstance(max(64, sw), max(64, sh), PixelFormat.RGBA_8888, 2)
        vd = mp?.createVirtualDisplay(
            "nx", max(64, sw), max(64, sh), densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            ir?.surface, null, null
        )

        val sp = getSharedPreferences("game", 0)
        bs = sp.getInt("bs", bs).coerceIn(120, max(120, sw))
        bx = sp.getInt("bx", bx)
        by = sp.getInt("by", by)
        mode = sp.getInt("mode", mode).coerceIn(0, ChessUtils.SPEED_TIME_MS.lastIndex)
        engine = sp.getInt("engine", 1).coerceIn(0, ChessUtils.ENGINE_NAMES.lastIndex)
        side = sp.getInt("side", 0)
        textMode = sp.getBoolean("text", false)

        stockfish = StockfishEngine(this)
        analyzer = OverlayAnalyzer(
            this,
            stockfish,
            object : OverlayAnalyzer.Callbacks {
                override fun say(text: String) = this@OverlayService.say(text)
                override fun show(moves: Array<String>?, pct: IntArray?) = showArrows(moves, pct)
                override fun updateBubbleDot() = this@OverlayService.updateBubbleDot()
                override fun invalidateArrows() {
                    ui.post { syncArrowWindow() }
                }
                override fun isBubbleOrMenuVisible(): List<View> = listOfNotNull(bubble, menu)
                override fun getOverlayRects(): Pair<IntArray?, IntArray?> = cachedBubbleRect to cachedMenuRect
                override fun isScreenActive(): Boolean = screen
                override fun isCalibrating(): Boolean = calib
                override fun isAutoPlay(): Boolean = autoPlay
                override fun isTextMode(): Boolean = textMode
                override fun getSideMode(): Int = side
                override fun getBoardBounds(): IntArray = intArrayOf(bx, by, bs)
                override fun setBoardBounds(bx: Int, by: Int, bs: Int) {
                    this@OverlayService.bx = bx
                    this@OverlayService.by = by
                    this@OverlayService.bs = bs
                }
                override fun getScreenSize(): IntArray = intArrayOf(sw, sh)
                override fun getBestMoves(): Array<String>? = best
                override fun isFlip(): Boolean = flip
                override fun setFlip(flip: Boolean) { this@OverlayService.flip = flip }
                override fun consumeFlags() = OverlayAnalyzer.Flags(false, false, false, false, false, false)
                override fun playMove(move: String, key: String, flip: Boolean) = play(move, key)
                override fun onStateChanged() = keep()
            }
        )

        analyzer.force = true
        analyzer.locked = false
        screen = true
        on = true
        stateVersion++
        buildViews()

        Thread {
            var failCount = 0
            while (analyzer.running) {
                try {
                    analyzer.runLoop {
                        failCount = 0
                        if (themeChanged) {
                            themeChanged = false
                            ui.post { applyThemeToOverlay() }
                        }
                        try {
                            val img = ir?.acquireLatestImage()
                            if (img != null) {
                                try {
                                    copyFrame(img)?.let { latestBitmap = it }
                                } finally {
                                    try { img.close() } catch (_: Throwable) {}
                                }
                            }
                        } catch (t: Throwable) {
                            Log.w("ChessBlossom", "Frame capture skipped: ${t.javaClass.simpleName}")
                        }
                        latestBitmap?.takeIf { !it.isRecycled }
                    }
                } catch (t: Throwable) {
                    if (!analyzer.running) break
                    failCount++
                    Log.e("ChessBlossom", "Overlay loop error (#$failCount)", t)
                    val detail = (t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName).take(38)
                    say(if (failCount <= 2) "Memulihkan: $detail" else "Gagal: $detail")
                    val waitMs = min(4000L, 1000L + failCount * 500L)
                    try { Thread.sleep(waitMs) } catch (_: InterruptedException) { break }
                }
            }
        }.start()

        return START_NOT_STICKY
    }

    private fun copyFrame(img: android.media.Image): Bitmap? {
        val plane = img.planes.firstOrNull() ?: return null
        val src = plane.buffer ?: return null
        val w = img.width
        val h = img.height
        if (w <= 0 || h <= 0) return null
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride

        val slot = captureIdx
        captureIdx = (slot + 1) % captureBitmaps.size
        var bmp = captureBitmaps[slot]
        if (bmp == null || bmp.isRecycled || bmp.width != w || bmp.height != h) {
            bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            captureBitmaps[slot] = bmp
        }

        src.rewind()
        val rowBytes = w * 4
        val totalBytes = rowBytes * h

        if (pixelStride == 4 && rowStride == rowBytes && src.remaining() >= totalBytes) {
            bmp.copyPixelsFromBuffer(src)
            return bmp
        }

        var dst = captureBuf
        if (dst == null || dst.capacity() < totalBytes) {
            dst = ByteBuffer.allocateDirect(totalBytes)
            captureBuf = dst
        }
        dst.clear()

        if (pixelStride == 4) {
            var row = captureRow
            if (row == null || row.size < rowBytes) {
                row = ByteArray(rowBytes)
                captureRow = row
            }
            val srcLimit = src.limit()
            for (y in 0 until h) {
                val offset = y * rowStride
                val toRead = if (offset < srcLimit) min(rowBytes, srcLimit - offset) else 0
                if (toRead > 0) {
                    src.position(offset)
                    src.get(row, 0, toRead)
                }
                if (toRead < rowBytes) {
                    java.util.Arrays.fill(row, toRead, rowBytes, 0.toByte())
                }
                dst.put(row, 0, rowBytes)
            }
            dst.flip()
            bmp.copyPixelsFromBuffer(dst)
            return bmp
        }

        // Generic non-4-byte pixel stride fallback
        var row = captureRow
        if (row == null || row.size < rowStride) {
            row = ByteArray(max(rowStride, rowBytes))
            captureRow = row
        }
        val srcLimit = src.limit()
        for (y in 0 until h) {
            val offset = y * rowStride
            val avail = if (offset < srcLimit) min(rowStride, srcLimit - offset) else 0
            if (avail > 0) {
                src.position(offset)
                src.get(row, 0, avail)
            }
            for (x in 0 until w) {
                val pxOff = x * pixelStride
                if (pxOff + 3 < avail) {
                    dst.put(row[pxOff])
                    dst.put(row[pxOff + 1])
                    dst.put(row[pxOff + 2])
                    dst.put(row[pxOff + 3])
                } else {
                    dst.putInt(0)
                }
            }
        }
        dst.flip()
        bmp.copyPixelsFromBuffer(dst)
        return bmp
    }

    private fun overlayParams(w: Int, h: Int, extraFlags: Int): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            w, h,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or extraFlags,
            PixelFormat.TRANSLUCENT
        ).apply {
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            gravity = Gravity.TOP or Gravity.START
        }

    private fun syncArrowWindow() {
        val av = arrowView ?: return
        val lp = arrowLp ?: return
        val showNow = !calib && !best.isNullOrEmpty() && bs > 0
        if (!showNow) {
            if (av.visibility != View.GONE) av.visibility = View.GONE
            return
        }
        if (lastTargetX != bx || lastTargetY != by || lastTargetS != bs) {
            lastTargetX = bx
            lastTargetY = by
            lastTargetS = bs
            originFixTries = 0
        }
        val wantX = bx - winOffX
        val wantY = by - winOffY
        val changed = lp.x != wantX || lp.y != wantY || lp.width != bs || lp.height != bs
        if (changed) {
            lp.x = wantX
            lp.y = wantY
            lp.width = bs
            lp.height = bs
            lp.alpha = ARROW_TOUCH_SAFE_ALPHA
            if (av.isAttachedToWindow) {
                try {
                    wm.updateViewLayout(av, lp)
                } catch (_: Exception) {
                }
            }
        }
        if (av.visibility != View.VISIBLE) av.visibility = View.VISIBLE
        av.invalidate()
        av.post { verifyArrowOrigin() }
    }

    private fun verifyArrowOrigin(reportedX: Int? = null, reportedY: Int? = null) {
        val av = arrowView ?: return
        val lp = arrowLp ?: return
        if (!av.isAttachedToWindow || av.visibility != View.VISIBLE || bs <= 0) return
        if (originFixTries >= 3) return
        val loc = IntArray(2)
        if (reportedX != null && reportedY != null) {
            loc[0] = reportedX
            loc[1] = reportedY
        } else {
            av.getLocationOnScreen(loc)
        }
        val dx = loc[0] - bx
        val dy = loc[1] - by
        if (dx == 0 && dy == 0) return
        if (kotlin.math.abs(dx) > 260 || kotlin.math.abs(dy) > 260) return
        originFixTries++
        winOffX = (winOffX + dx).coerceIn(-260, 260)
        winOffY = (winOffY + dy).coerceIn(-260, 260)
        lp.x = bx - winOffX
        lp.y = by - winOffY
        lp.width = bs
        lp.height = bs
        lp.alpha = ARROW_TOUCH_SAFE_ALPHA
        try {
            wm.updateViewLayout(av, lp)
        } catch (_: Exception) {
        }
        av.invalidate()
    }

    private fun updateBubbleDot() {
        ui.post {
            val dotColor = when {
                !screen -> OverlayUiKit.NO
                engine == 2 && !StockfishEngine.hasNnue(this) -> OverlayUiKit.WARN
                else -> OverlayUiKit.OK
            }
            bubbleRing?.background = OverlayUiKit.m3BubbleRing(this, menuOpen)
            bubbleDot?.background = OverlayUiKit.m3StatusDot(this, dotColor)
        }
    }

    private fun applyThemeToOverlay() {
        OverlayUiKit.init(this)
        menu?.background = OverlayUiKit.m3Panel(this, 22)
        statusTv?.setTextColor(OverlayUiKit.textColor())
        speedLabelTv?.setTextColor(OverlayUiKit.mutedColor())
        ctrlLabelTv?.setTextColor(OverlayUiKit.mutedColor())
        dividerTop?.setBackgroundColor(OverlayUiKit.m3DividerColor())
        dividerMid?.setBackgroundColor(OverlayUiKit.m3DividerColor())
        engSwitchBtn?.background = OverlayUiKit.m3Chip(this, 12)
        engSwitchBtn?.setTextColor(OverlayUiKit.textColor())
        sideBtn?.background = OverlayUiKit.m3Chip(this, 12)
        sideBtn?.setTextColor(OverlayUiKit.textColor())
        readBtn?.background = OverlayUiKit.m3Chip(this, 12)
        readBtn?.setTextColor(OverlayUiKit.textColor())
        sndBtn?.background = OverlayUiKit.m3Chip(this, 12)
        sndBtn?.setTextColor(OverlayUiKit.textColor())
        paintSpeeds()
        paintToggle(autoBtn, autoPlay)
        updateBubbleDot()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildViews() {
        // 1. Touch-passthrough Arrow Canvas Overlay (bounds match board + alpha 0.78f < 0.8f Android limit!)
        arrowView = OverlayArrowView(
            this,
            stateProvider = { OverlayArrowView.State(calib, best, shown, bx, by, bs, flip) },
            onOriginCheck = { lx, ly -> ui.post { verifyArrowOrigin(lx, ly) } }
        ).apply {
            visibility = View.GONE
        }
        arrowLp = overlayParams(
            bs, bs,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        ).apply {
            x = bx - winOffX
            y = by - winOffY
            alpha = ARROW_TOUCH_SAFE_ALPHA
        }
        wm.addView(arrowView, arrowLp)

        // 2. Manual Calibration Grid Frame (only attached during calibration)
        frameView = object : View(this) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeWidth = 3f
            }
            override fun onDraw(c: Canvas) {
                p.color = OverlayUiKit.accentColor
                for (i in 0..8) {
                    val v = i * (bs - 3) / 8f + 1.5f
                    c.drawLine(v, 0f, v, bs.toFloat(), p)
                    c.drawLine(0f, v, bs.toFloat(), v, p)
                }
            }
        }

        // 3. Circular Material 3 Floating Bubble with Chess blossom logo
        val size = OverlayUiKit.dp(this, 56)
        val pad = OverlayUiKit.dp(this, 2)
        val logoSize = size - pad * 2
        val dotSize = OverlayUiKit.dp(this, 13)
        bubbleLogoBmp = OverlayUiKit.circularLogoBitmap(this, R.drawable.chess_blossom_logo, logoSize)
        val logoView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = getString(R.string.app_name)
            bubbleLogoBmp?.let { setImageBitmap(it) } ?: setImageResource(R.drawable.chess_blossom_logo)
        }
        val ringView = View(this)
        val dotView = View(this)
        bubbleRing = ringView
        bubbleDot = dotView
        bubble = FrameLayout(this).apply {
            elevation = OverlayUiKit.dpf(this@OverlayService, 6f)
            addView(
                logoView,
                FrameLayout.LayoutParams(logoSize, logoSize, Gravity.CENTER)
            )
            addView(
                ringView,
                FrameLayout.LayoutParams(size, size, Gravity.CENTER)
            )
            addView(
                dotView,
                FrameLayout.LayoutParams(dotSize, dotSize, Gravity.TOP or Gravity.END).apply {
                    topMargin = OverlayUiKit.dp(this@OverlayService, 1)
                    rightMargin = OverlayUiKit.dp(this@OverlayService, 1)
                }
            )
        }
        bubblePos = overlayParams(size, size, 0).apply {
            x = sw - size - OverlayUiKit.dp(this@OverlayService, 14)
            y = max(OverlayUiKit.dp(this@OverlayService, 140), sh - OverlayUiKit.dp(this@OverlayService, 190))
        }
        updateBubbleDot()

        bubble?.setOnTouchListener(object : View.OnTouchListener {
            var sx = 0f; var sy = 0f; var downX = 0f; var downY = 0f
            var px = 0; var py = 0; var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                val bp = bubblePos ?: return true
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = e.rawX; sx = downX
                        downY = e.rawY; sy = downY
                        px = bp.x; py = bp.y
                        moved = false
                        v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(80).start()
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (hypot((e.rawX - downX).toDouble(), (e.rawY - downY).toDouble()) > OverlayUiKit.dp(this@OverlayService, 8)) {
                            moved = true
                        }
                        bp.x = (px + (e.rawX - sx).toInt()).coerceIn(0, sw - v.width)
                        bp.y = (py + (e.rawY - sy).toInt()).coerceIn(0, sh - v.height)
                        try {
                            wm.updateViewLayout(v, bp)
                        } catch (_: Exception) {
                        }
                        if (menuOpen) positionMenu()
                        updateOverlayRectCache()
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(180).start()
                        updateOverlayRectCache()
                        if (!moved && e.action == MotionEvent.ACTION_UP) {
                            OverlayUiKit.sound()
                            toggleMenu()
                        }
                    }
                }
                return true
            }
        })
        wm.addView(bubble, bubblePos)
        bubble?.post { updateOverlayRectCache() }

        // 4. Compact HUD Menu
        val m = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = OverlayUiKit.m3Panel(this@OverlayService, 22)
            elevation = OverlayUiKit.dpf(this@OverlayService, 10f)
            val pad = OverlayUiKit.dp(this@OverlayService, 14)
            setPadding(pad, pad, pad, pad)
        }
        menu = m

        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val miniLogoSize = OverlayUiKit.dp(this, 24)
        val miniLogo = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = getString(R.string.app_name)
            bubbleLogoBmp?.let { setImageBitmap(it) } ?: setImageResource(R.drawable.chess_blossom_logo)
        }
        head.addView(miniLogo, LinearLayout.LayoutParams(miniLogoSize, miniLogoSize).apply {
            rightMargin = OverlayUiKit.dp(this@OverlayService, 8)
        })

        statusTv = OverlayUiKit.text(this, statusText, 12f, OverlayUiKit.textColor()).apply {
            typeface = OverlayUiKit.f2
            maxLines = 1
        }
        head.addView(statusTv, LinearLayout.LayoutParams(0, -2, 1f))

        engSwitchBtn = chip(ChessUtils.ENGINE_NAMES[engine]) {
            engine = (engine + 1) % ChessUtils.ENGINE_NAMES.size
            engSwitchBtn?.text = ChessUtils.ENGINE_NAMES[engine]
            getSharedPreferences("game", 0).edit().putInt("engine", engine).apply()
            stateVersion++
            updateBubbleDot()
            say("Ganti ke ${ChessUtils.ENGINE_NAMES[engine]}…")
        }.apply {
            textSize = 10f
            setPadding(
                OverlayUiKit.dp(this@OverlayService, 8),
                OverlayUiKit.dp(this@OverlayService, 6),
                OverlayUiKit.dp(this@OverlayService, 8),
                OverlayUiKit.dp(this@OverlayService, 6)
            )
        }
        head.addView(engSwitchBtn, LinearLayout.LayoutParams(-2, -2).apply {
            rightMargin = OverlayUiKit.dp(this@OverlayService, 6)
        })

        val closeBtn = chip("✕") { stopSelf() }.apply {
            setTextColor(OverlayUiKit.NO)
            setPadding(
                OverlayUiKit.dp(this@OverlayService, 10),
                OverlayUiKit.dp(this@OverlayService, 6),
                OverlayUiKit.dp(this@OverlayService, 10),
                OverlayUiKit.dp(this@OverlayService, 6)
            )
        }
        head.addView(closeBtn)
        m.addView(head)

        dividerTop = View(this).apply {
            setBackgroundColor(OverlayUiKit.m3DividerColor())
        }
        m.addView(dividerTop, LinearLayout.LayoutParams(-1, max(1, OverlayUiKit.dp(this, 1))).apply {
            topMargin = OverlayUiKit.dp(this@OverlayService, 10)
            bottomMargin = OverlayUiKit.dp(this@OverlayService, 10)
        })

        speedLabelTv = OverlayUiKit.label(this, getString(R.string.section_speed))
        m.addView(speedLabelTv, LinearLayout.LayoutParams(-2, -2))

        val spRow1 = LinearLayout(this)
        val spRow2 = LinearLayout(this)
        for (i in 0 until 6) {
            val btn = chip(ChessUtils.SPEED_MODES[i]) {
                mode = i
                getSharedPreferences("game", 0).edit().putInt("mode", i).apply()
                stateVersion++
                paintSpeeds()
            }.apply {
                textSize = 11f
                setPadding(
                    OverlayUiKit.dp(this@OverlayService, 8),
                    OverlayUiKit.dp(this@OverlayService, 7),
                    OverlayUiKit.dp(this@OverlayService, 8),
                    OverlayUiKit.dp(this@OverlayService, 7)
                )
            }
            speedBtns[i] = btn
            val lp = LinearLayout.LayoutParams(0, -2, 1f).apply {
                if (i % 3 > 0) leftMargin = OverlayUiKit.dp(this@OverlayService, 6)
            }
            (if (i < 3) spRow1 else spRow2).addView(btn, lp)
        }
        m.addView(spRow1, LinearLayout.LayoutParams(-1, -2).apply { topMargin = OverlayUiKit.dp(this@OverlayService, 6) })
        m.addView(spRow2, LinearLayout.LayoutParams(-1, -2).apply { topMargin = OverlayUiKit.dp(this@OverlayService, 6) })
        paintSpeeds()

        dividerMid = View(this).apply {
            setBackgroundColor(OverlayUiKit.m3DividerColor())
        }
        m.addView(dividerMid, LinearLayout.LayoutParams(-1, max(1, OverlayUiKit.dp(this, 1))).apply {
            topMargin = OverlayUiKit.dp(this@OverlayService, 10)
            bottomMargin = OverlayUiKit.dp(this@OverlayService, 10)
        })

        ctrlLabelTv = OverlayUiKit.label(this, "KONTROL")
        m.addView(ctrlLabelTv, LinearLayout.LayoutParams(-2, -2))

        val row1 = LinearLayout(this)
        val scanBtn = chip("Scan") {
            if (calib) {
                toggleCalib()
                analyzer.manual = true
                analyzer.fit = true
                syncArrowWindow()
            } else {
                analyzer.manual = false
                analyzer.force = true
                analyzer.locked = false
                analyzer.rescan = true
                say("Scan ulang…")
            }
        }.apply {
            setOnLongClickListener {
                if (!calib) toggleCalib()
                true
            }
        }
        val resetBtn = chip("Ulangi") {
            analyzer.reset = true
            say("Game direset")
        }
        autoBtn = chip("Auto") {
            if (!autoPlay && AutoAccessibilityService.instance == null) {
                say("Aktifkan Aksesibilitas dulu")
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return@chip
            }
            autoPlay = !autoPlay && screen
            analyzer.tapKey = ""
            paintToggle(autoBtn, autoPlay)
        }
        paintToggle(autoBtn, autoPlay)
        addEqual(row1, scanBtn, resetBtn, autoBtn!!)
        m.addView(row1, LinearLayout.LayoutParams(-1, -2).apply { topMargin = OverlayUiKit.dp(this@OverlayService, 10) })

        val row2 = LinearLayout(this)
        sideBtn = chip(ChessUtils.SIDE_LABELS[side]) {
            side = (side + 1) % 3
            sideBtn?.text = ChessUtils.SIDE_LABELS[side]
            getSharedPreferences("game", 0).edit().putInt("side", side).apply()
            analyzer.rescan = true
        }
        readBtn = chip(if (textMode) "Baca: Teks" else "Baca: Layar") {
            if (!textMode && AutoAccessibilityService.instance == null) {
                say("Aktifkan Aksesibilitas dulu")
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return@chip
            }
            textMode = !textMode
            readBtn?.text = if (textMode) "Baca: Teks" else "Baca: Layar"
            getSharedPreferences("game", 0).edit().putBoolean("text", textMode).apply()
            analyzer.rescan = true
        }
        sndBtn = chip(OverlayUiKit.soundLabel()) {
            OverlayUiKit.toggleMute(this)
            sndBtn?.text = OverlayUiKit.soundLabel()
            OverlayUiKit.sound()
        }
        addEqual(row2, sideBtn!!, readBtn!!, sndBtn!!)
        m.addView(row2, LinearLayout.LayoutParams(-1, -2).apply { topMargin = OverlayUiKit.dp(this@OverlayService, 6) })

        calibRow = LinearLayout(this).apply { visibility = View.GONE }
        val minus = chip("− Ukuran") { resize(-8) }
        val plus = chip("+ Ukuran") { resize(8) }
        val done = chip("Selesai") {
            if (calib) {
                toggleCalib()
                analyzer.manual = true
                analyzer.fit = true
                syncArrowWindow()
            }
        }.apply {
            background = OverlayUiKit.m3Accent(this@OverlayService, 12)
            setTextColor(Color.WHITE)
        }
        addEqual(calibRow!!, minus, plus, done)
        m.addView(calibRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = OverlayUiKit.dp(this@OverlayService, 6) })

        menuPos = overlayParams(OverlayUiKit.dp(this, 286), -2, 0)
        m.visibility = View.GONE
        wm.addView(m, menuPos)
    }

    private fun addEqual(row: LinearLayout, a: View, b: View, c: View) {
        row.addView(a, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(b, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = OverlayUiKit.dp(this@OverlayService, 6) })
        row.addView(c, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = OverlayUiKit.dp(this@OverlayService, 6) })
    }

    private fun chip(label: String, action: () -> Unit): TextView =
        OverlayUiKit.btn(this, label) { action() }.apply {
            textSize = 11f
            val p = OverlayUiKit.dp(this@OverlayService, 8)
            setPadding(p, p, p, p)
            maxLines = 1
        }

    private fun paintSpeeds() {
        for (i in 0 until 6) {
            val active = i == mode
            speedBtns[i]?.background = if (active) OverlayUiKit.m3Accent(this, 10) else OverlayUiKit.m3Chip(this, 10)
            speedBtns[i]?.setTextColor(if (active) Color.WHITE else OverlayUiKit.mutedColor())
        }
    }

    private fun paintToggle(tv: TextView?, active: Boolean) {
        tv?.background = if (active) OverlayUiKit.m3Accent(this, 12) else OverlayUiKit.m3Chip(this, 12)
        tv?.setTextColor(if (active) Color.WHITE else OverlayUiKit.textColor())
    }

    private fun updateOverlayRectCache() {
        val loc = IntArray(2)
        cachedBubbleRect = bubble?.let { v ->
            if (v.isAttachedToWindow && v.visibility == View.VISIBLE && v.width > 0 && v.height > 0) {
                try {
                    v.getLocationOnScreen(loc)
                    intArrayOf(loc[0], loc[1], loc[0] + v.width, loc[1] + v.height)
                } catch (_: Exception) { null }
            } else null
        }
        cachedMenuRect = if (menuOpen) {
            menu?.let { v ->
                if (v.isAttachedToWindow && v.visibility == View.VISIBLE && v.width > 0 && v.height > 0) {
                    try {
                        v.getLocationOnScreen(loc)
                        intArrayOf(loc[0], loc[1], loc[0] + v.width, loc[1] + v.height)
                    } catch (_: Exception) { null }
                } else null
            }
        } else null
    }

    private fun toggleMenu() {
        menuOpen = !menuOpen
        updateBubbleDot()
        val m = menu ?: return
        if (menuOpen) {
            positionMenu()
            m.visibility = View.VISIBLE
            m.alpha = 0f
            m.scaleX = 0.92f
            m.scaleY = 0.92f
            m.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180)
                .withEndAction { updateOverlayRectCache() }.start()
        } else {
            cachedMenuRect = null
            m.animate().alpha(0f).scaleX(0.92f).scaleY(0.92f).setDuration(140)
                .withEndAction {
                    m.visibility = View.GONE
                    updateOverlayRectCache()
                }.start()
        }
    }

    private fun positionMenu() {
        val bp = bubblePos ?: return
        val mp = menuPos ?: return
        val mw = OverlayUiKit.dp(this, 286)
        val mh = OverlayUiKit.dp(this, if (calib) 280 else 242)
        val margin = OverlayUiKit.dp(this, 10)
        mp.x = bp.x.coerceIn(margin, max(margin, sw - mw - margin))
        var y = bp.y + OverlayUiKit.dp(this, 62)
        if (y + mh > sh - margin) y = max(margin, bp.y - mh - OverlayUiKit.dp(this, 8))
        mp.y = y
        try {
            wm.updateViewLayout(menu, mp)
        } catch (_: Exception) {
        }
        menu?.post { updateOverlayRectCache() }
    }

    private fun resize(delta: Int) {
        if (!calib) return
        bs = (bs + delta).coerceIn(120, sw)
        val f = frameView ?: return
        val p = f.layoutParams as WindowManager.LayoutParams
        p.width = bs
        p.height = bs
        try {
            wm.updateViewLayout(f, p)
        } catch (_: Exception) {
        }
        f.invalidate()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun toggleCalib() {
        val f = frameView ?: return
        if (!calib) {
            calib = true
            showArrows(null, null)
            val p = overlayParams(bs, bs, 0).apply { x = bx; y = by }
            f.setOnTouchListener(object : View.OnTouchListener {
                var tx = 0f; var ty = 0f; var sx = 0; var sy = 0
                override fun onTouch(v: View, e: MotionEvent): Boolean {
                    when (e.action) {
                        MotionEvent.ACTION_DOWN -> { tx = e.rawX; ty = e.rawY; sx = p.x; sy = p.y }
                        MotionEvent.ACTION_MOVE -> {
                            p.x = sx + (e.rawX - tx).toInt()
                            p.y = sy + (e.rawY - ty).toInt()
                            wm.updateViewLayout(v, p)
                        }
                    }
                    return true
                }
            })
            wm.addView(f, p)
            calibRow?.visibility = View.VISIBLE
            say("Geser grid ke papan")
            if (menuOpen) positionMenu()
        } else {
            val o = IntArray(2)
            f.getLocationOnScreen(o)
            bx = o[0]
            by = o[1]
            wm.removeView(f)
            calib = false
            calibRow?.visibility = View.GONE
            keep()
            syncArrowWindow()
            say("Grid tersimpan")
            if (menuOpen) positionMenu()
        }
    }

    private fun say(s: String) {
        statusText = s
        ui.post { statusTv?.text = s }
    }

    private fun showArrows(m: Array<String>?, pc: IntArray?) {
        val sameM = if (m == null && best == null) true else if (m != null && best != null) m.contentEquals(best) else false
        val sameP = if (pc == null) shown.isEmpty() else pc.contentEquals(shown)
        if (sameM && sameP) return
        val prevTop = best?.firstOrNull()
        val nextTop = m?.firstOrNull()
        best = m
        shown = pc ?: IntArray(0)
        if (nextTop != null && nextTop != prevTop) OverlayUiKit.sound()
        ui.post { syncArrowWindow() }
    }

    private fun keep() {
        getSharedPreferences("game", 0).edit()
            .putInt("mode", mode)
            .putInt("bs", bs)
            .putInt("bx", bx)
            .putInt("by", by)
            .apply()
    }

    private fun covered(a: FloatArray): Boolean {
        val o = IntArray(2)
        bubble?.let { b ->
            b.getLocationOnScreen(o)
            if (a[0] in o[0].toFloat()..(o[0] + b.width).toFloat() &&
                a[1] in o[1].toFloat()..(o[1] + b.height).toFloat()
            ) return true
        }
        if (menuOpen && menu?.visibility == View.VISIBLE) {
            menu?.let { m ->
                m.getLocationOnScreen(o)
                if (a[0] in o[0].toFloat()..(o[0] + m.width).toFloat() &&
                    a[1] in o[1].toFloat()..(o[1] + m.height).toFloat()
                ) return true
            }
        }
        return false
    }

    private fun play(m: String, key: String) {
        val s = AutoAccessibilityService.instance ?: return
        if (!screen || m.length > 4) return
        if (key != analyzer.tapKey) {
            analyzer.tapKey = key
            analyzer.tries = 0
            analyzer.tapAt = 0L
        }
        if (SystemClock.uptimeMillis() - analyzer.tapAt < 1100 || analyzer.tries >= 2) return
        val sq = bs / 8f
        val a = ptScreen(m, 0, sq)
        val b = ptScreen(m, 2, sq)
        if (covered(a) || covered(b)) {
            say("Geser lingkaran dari papan")
            return
        }
        analyzer.tries++
        analyzer.tapAt = SystemClock.uptimeMillis()
        showArrows(null, null)
        s.tap(a[0], a[1], b[0], b[1])
    }

    private fun ptScreen(m: String, i: Int, sq: Float): FloatArray {
        val f = m[i] - 'a'
        val r = m[i + 1] - '1'
        val c = if (flip) 7 - f else f
        val y = if (flip) r else 7 - r
        return floatArrayOf(bx + (c + 0.5f) * sq, by + (y + 0.5f) * sq)
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!::wm.isInitialized) return
        val newW: Int
        val newH: Int
        val densityDpi: Int
        if (Build.VERSION.SDK_INT >= 30) {
            val bounds = wm.currentWindowMetrics.bounds
            newW = bounds.width()
            newH = bounds.height()
            densityDpi = newConfig.densityDpi.takeIf { it > 0 } ?: resources.configuration.densityDpi
        } else {
            val d = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(d)
            newW = d.widthPixels
            newH = d.heightPixels
            densityDpi = d.densityDpi
        }
        val sizeChanged = newW != sw || newH != sh
        sw = newW
        sh = newH
        if (sizeChanged && newW >= 64 && newH >= 64) {
            try {
                val oldIr = ir
                val newIr = ImageReader.newInstance(newW, newH, PixelFormat.RGBA_8888, 2)
                vd?.resize(newW, newH, densityDpi)
                vd?.surface = newIr.surface
                ir = newIr
                latestBitmap = null
                oldIr?.close()
            } catch (t: Throwable) {
                Log.w("ChessBlossom", "Display resize failed: ${t.javaClass.simpleName}")
            }
        }
        winOffX = 0
        winOffY = 0
        originFixTries = 0
        if (::analyzer.isInitialized) {
            analyzer.force = true
            analyzer.locked = false
        }
        ui.post {
            syncArrowWindow()
            updateOverlayRectCache()
        }
    }

    override fun onDestroy() {
        if (::analyzer.isInitialized) analyzer.running = false
        on = false
        screen = false
        stateVersion++
        if (::stockfish.isInitialized) stockfish.stop()
        try { vd?.release() } catch (_: Exception) {}
        try { mp?.stop() } catch (_: Exception) {}
        try { ir?.close() } catch (_: Exception) {}
        for (v in listOfNotNull(arrowView, bubble, menu, frameView)) {
            if (v.isAttachedToWindow) {
                try { wm.removeView(v) } catch (_: Exception) {}
            }
        }
        latestBitmap = null
        for (i in captureBitmaps.indices) {
            try { captureBitmaps[i]?.recycle() } catch (_: Exception) {}
            captureBitmaps[i] = null
        }
        bubbleLogoBmp?.recycle()
        bubbleLogoBmp = null
        super.onDestroy()
    }
}
