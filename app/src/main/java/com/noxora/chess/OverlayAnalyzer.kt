package com.noxora.chess

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.SystemClock
import android.util.Log
import android.view.View
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.regex.Pattern
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Handles board scanning, piece silhouette learning/reading, OCR notation parsing,
 * move tracking/catch-up search, and Stockfish evaluation loop for OverlayService.
 */
class OverlayAnalyzer(
    private val context: Context,
    private val engine: StockfishEngine,
    private val callbacks: Callbacks
) {
    interface Callbacks {
        fun say(text: String)
        fun show(moves: Array<String>?, pct: IntArray?)
        fun updateBubbleDot()
        fun invalidateArrows()
        fun isBubbleOrMenuVisible(): List<View>
        fun getOverlayRects(): Pair<IntArray?, IntArray?>
        fun isScreenActive(): Boolean
        fun isCalibrating(): Boolean
        fun isAutoPlay(): Boolean
        fun isTextMode(): Boolean
        fun getSideMode(): Int
        fun getBoardBounds(): IntArray // [bx, by, bs]
        fun setBoardBounds(bx: Int, by: Int, bs: Int)
        fun getScreenSize(): IntArray // [sw, sh]
        fun getBestMoves(): Array<String>?
        fun isFlip(): Boolean
        fun setFlip(flip: Boolean)
        fun consumeFlags(): Flags
        fun playMove(move: String, key: String, flip: Boolean)
        fun onStateChanged()
    }

    data class Flags(
        val manual: Boolean,
        val force: Boolean,
        val locked: Boolean,
        val reset: Boolean,
        val rescan: Boolean,
        val resetTapKey: Boolean
    )

    private val sp: SharedPreferences = context.getSharedPreferences("game", 0)
    private var tpl = Array<ByteArray?>(12) { null }
    private var learnedAt = 0L
    private var glyphs: List<ChessOcr.Template>? = null
    private var budget = 0
    private var followBudget = 0
    private var searchDeadlineMs = 0L
    private var scanPxBuf = IntArray(0)
    private var boardPxBuf = IntArray(0)
    private val engineLock = Any()
    @Volatile private var engineReady = false
    @Volatile private var engineStarting = false
    @Volatile private var engineLastErr: String? = null

    @Volatile var running = true
    @Volatile var base = "startpos"
    @Volatile var baseW = true
    @Volatile var locked = false
    @Volatile var force = true
    @Volatile var reset = false
    @Volatile var rescan = false
    @Volatile var manual = false
    @Volatile var flip = false
    @Volatile var tapKey = ""
    @Volatile var tries = 0
    @Volatile var tapAt = 0L
    private var ocrAt = 0L
    private var lostAt = 0L
    private var textOk = false
    @Volatile var fit = false
    private var fitAt = 0L
    private var sessionLearned = false
    private var verifyMissCount = 0
    private var engineRetryAt = 0L
    private var bubbleRect = IntArray(4)
    private var menuRect = IntArray(4)
    private var hasBubbleRect = false
    private var hasMenuRect = false

    private val sanPattern: Pattern = Pattern.compile(
        "(?<![A-Za-z0-9])(?:([Oo0]-[Oo0](?:-[Oo0])?)|[KQRBN\u2654-\u265F]?\\s?([a-h][1-8])[-x× ]?([a-h][1-8])(?:=[QRBN])?[+#]?|[KQRBN\u2654-\u265F]?[a-h]?[x×]?([a-h][1-8])(?:=[QRBN])?[+#]?)(?![a-z0-9])"
    )

    fun saveGameState(h: List<String>, synced: Boolean) {
        sp.edit()
            .putString("hist", h.joinToString(" ").trim())
            .putBoolean("flip", flip)
            .putBoolean("synced", synced)
            .putString("base", base)
            .putBoolean("baseW", baseW)
            .apply()
        if (synced && h.isNotEmpty()) {
            GameStore.saveActive(context, base, baseW, flip, h)
        }
    }

    private fun ensurePxBuf(size: Int): IntArray {
        if (scanPxBuf.size < size) {
            scanPxBuf = IntArray(size)
        }
        return scanPxBuf
    }

    private fun ensureBoardBuf(size: Int): IntArray {
        if (boardPxBuf.size < size) {
            boardPxBuf = IntArray(size)
        }
        return boardPxBuf
    }

    private fun startEngineAsync(idx: Int, posBase: String) {
        if (engineStarting) return
        engineStarting = true
        engineReady = false
        engineLastErr = null
        OverlayService.nnueChanged = false
        Thread {
            try {
                synchronized(engineLock) {
                    engine.start(idx, posBase)
                }
                engineReady = true
                engineLastErr = null
                engineRetryAt = 0L
                Log.i("ChessBlossom", "Engine ready async: ${ChessUtils.ENGINE_NAMES[idx]}")
            } catch (t: Throwable) {
                Log.e("ChessBlossom", "Engine start failed", t)
                engineReady = false
                engineLastErr = (t.message ?: t.javaClass.simpleName).take(28)
                engineRetryAt = SystemClock.uptimeMillis() + 2000L
            } finally {
                engineStarting = false
                callbacks.updateBubbleDot()
            }
        }.start()
    }

    private fun makeBoardPx(m: Bitmap, bx: Int, by: Int, bs: Int): BoardDetector.Px {
        val mw = m.width
        val mh = m.height
        val s = bs / 8f
        if (bs <= 0 || mw <= 0 || mh <= 0) {
            return object : BoardDetector.Px {
                override fun get(x: Float, y: Float): Int = 0
                override fun hid(x: Float, y: Float): Boolean = true
            }
        }
        val rx0 = bx.coerceIn(0, mw - 1)
        val ry0 = by.coerceIn(0, mh - 1)
        val rx1 = (bx + bs).coerceIn(rx0 + 1, mw)
        val ry1 = (by + bs).coerceIn(ry0 + 1, mh)
        val rw = rx1 - rx0
        val rh = ry1 - ry0
        val buf = ensureBoardBuf(rw * rh)
        return try {
            m.getPixels(buf, 0, rw, rx0, ry0, rw, rh)
            object : BoardDetector.Px {
                override fun get(x: Float, y: Float): Int {
                    val ix = x.toInt().coerceIn(rx0, rx1 - 1) - rx0
                    val iy = y.toInt().coerceIn(ry0, ry1 - 1) - ry0
                    return buf[iy * rw + ix]
                }
                override fun hid(x: Float, y: Float): Boolean = hiddenScreen(x, y, bx, by, bs, s)
            }
        } catch (_: Throwable) {
            object : BoardDetector.Px {
                override fun get(x: Float, y: Float): Int = px(m, x, y)
                override fun hid(x: Float, y: Float): Boolean = hiddenScreen(x, y, bx, by, bs, s)
            }
        }
    }

    fun runLoop(bitmapProvider: () -> Bitmap?) {
        val startEngineIdx = OverlayService.engine
        callbacks.say("Memindai papan…")
        startEngineAsync(startEngineIdx, base)
        callbacks.updateBubbleDot()

        val hist = mutableListOf<String>()
        // Always start clean & re-verify board orientation on launch so stale moves
        // or a previous game's flip (White vs Black) never stall tracking.
        var synced = false
        flip = sp.getBoolean("flip", false)
        base = "startpos"
        baseW = true
        loadTpl()
        var board = ChessUtils.startBoard()

        var prev: IntArray? = null
        var failed: IntArray? = null
        var last: IntArray? = null
        var suspect: IntArray? = null
        var ghost: IntArray? = null
        var retryAt = 0L
        var since = 0L
        var wait = 0L
        var scanned = 0L
        var lastBm: Bitmap? = null
        var fresh = true
        lostAt = 0L
        verifyMissCount = 0

        val cache = HashMap<String, Array<String>>()
        val pctCache = HashMap<String, IntArray>()

        while (running) {
            try {
                Thread.sleep(25)
            } catch (_: InterruptedException) {
                break
            }

            val nowMs = SystemClock.uptimeMillis()
            if (!engineStarting && (!engineReady || OverlayService.nnueChanged || engine.runningEngine != OverlayService.engine)) {
                if (nowMs >= engineRetryAt) {
                    cache.clear()
                    pctCache.clear()
                    startEngineAsync(OverlayService.engine, base)
                    prev = null
                }
            }

            val incoming = try { bitmapProvider() } catch (_: Throwable) { null }
            if (incoming != null && !incoming.isRecycled && incoming !== lastBm) {
                lastBm = incoming
                fresh = true
            }
            val bm = lastBm
            if (bm == null || bm.isRecycled) {
                lastBm = null
                continue
            }
            if (callbacks.isCalibrating() || !callbacks.isScreenActive()) continue

            val textMode = callbacks.isTextMode()
            val side = callbacks.getSideMode()

            val (sw, sh) = callbacks.getScreenSize()
            if (sw < 64 || sh < 64) continue

            updateOverlayRects()

            if (!manual && !(textMode && safeDark(bm, sw, sh)) &&
                (force || ((!synced || (lostAt > 0 && nowMs - lostAt > 1400)) && nowMs - scanned > 650))
            ) {
                val (bx, by, bs) = callbacks.getBoardBounds()
                val w = min(sw, bm.width)
                val h = min(sh, bm.height)
                if (w < 64 || h < 64) continue
                val px = ensurePxBuf(w * h)
                val readOk = try {
                    bm.getPixels(px, 0, w, 0, 0, w, h)
                    true
                } catch (t: Throwable) {
                    Log.w("ChessBlossom", "getPixels skipped: ${t.javaClass.simpleName}")
                    false
                }
                if (!readOk) continue

                val sx = if (bm.width > 0 && bm.width != sw) sw.toFloat() / bm.width else 1f
                val sy = if (bm.height > 0 && bm.height != sh) sh.toFloat() / bm.height else 1f
                val bmBs = (if (sx != 1f) (bs / sx).toInt() else bs).coerceIn(64, min(w, h))
                val bmBx = (if (sx != 1f) (bx / sx).toInt() else bx).coerceIn(0, max(0, w - bmBs))
                val bmBy = (if (sy != 1f) (by / sy).toInt() else by).coerceIn(0, max(0, h - bmBs))
                val verified = try {
                    BoardDetector.verifyBoardSize(px, w, h, bmBx, bmBy, bmBs)
                } catch (_: Throwable) { false }
                if (verified) {
                    verifyMissCount = 0
                } else if (!force) {
                    verifyMissCount++
                }
                val keepLocked = !force && (verified || (locked && fit && verifyMissCount < 2))
                var f = if (keepLocked) {
                    intArrayOf(bx, by, bs)
                } else {
                    try {
                        BoardDetector.find(px, w, h)?.let { det ->
                            intArrayOf(
                                (det[0] * sx).toInt(),
                                (det[1] * sy).toInt(),
                                (det[2] * sx).toInt()
                            )
                        }
                    } catch (t: Throwable) {
                        Log.w("ChessBlossom", "BoardDetector.find error: ${t.javaClass.simpleName}")
                        null
                    }
                }
                scanned = nowMs
                if (f != null && locked && !force && !keepLocked) {
                    val c = safeScan(bm, f[0], f[1], f[2])
                    if (c != null && !same(board, c, flip) && !same(ChessUtils.startBoard(), c, false) &&
                        !same(ChessUtils.startBoard(), c, true)
                    ) {
                        if (verified) {
                            f = intArrayOf(bx, by, bs)
                        }
                    }
                }
                force = false
                if (f != null) {
                    verifyMissCount = 0
                    val (curX, curY, curS) = callbacks.getBoardBounds()
                    if (abs(f[0] - curX) > 6 || abs(f[1] - curY) > 6 || abs(f[2] - curS) > 8) {
                        callbacks.setBoardBounds(f[0], f[1], f[2])
                        callbacks.onStateChanged()
                        callbacks.show(null, null)
                        fit = true
                        fitAt = nowMs
                        callbacks.invalidateArrows()
                        prev = null
                        failed = null
                        if (!synced) callbacks.say("Papan ditemukan • membaca…")
                        continue
                    }
                    if (!fit) {
                        fit = true
                        fitAt = nowMs
                        callbacks.invalidateArrows()
                        if (!synced) callbacks.say("Papan ditemukan • membaca…")
                    }
                } else if (!synced || lostAt > 0) {
                    if (fit) {
                        fit = false
                        callbacks.invalidateArrows()
                    }
                    callbacks.say("Menunggu papan")
                }
            }

            if (reset) {
                reset = false
                hist.clear()
                GameStore.newSession()
                base = "startpos"
                baseW = true
                board = ChessUtils.startBoard()
                synced = false
                prev = null
                failed = null
                cache.clear()
                pctCache.clear()
                sessionLearned = false
                if (engineReady) {
                    synchronized(engineLock) {
                        try { engine.newGame() } catch (_: Throwable) {}
                    }
                }
                callbacks.show(null, null)
                saveGameState(hist, false)
            }

            if (rescan) {
                if (callbacks.getBestMoves() != null) {
                    callbacks.show(null, null)
                    wait = nowMs + 150
                    continue
                }
                if (nowMs < wait) continue
                rescan = false
                if (!manual && !fit) {
                    callbacks.say("Menunggu papan")
                    continue
                }
                cache.clear()
                pctCache.clear()
                failed = null
                ghost = null
                if (side > 0) flip = side == 2
                val nowGrid = safeScan(bm)
                if (nowGrid != null && safeReadPos(bm, nowGrid, null)) {
                    hist.clear()
                    board = safeRootBoard(base)
                    synced = true
                    saveGameState(hist, true)
                    callbacks.say("Posisi dibaca")
                } else {
                    synced = false
                    hist.clear()
                    base = "startpos"
                    baseW = true
                    board = ChessUtils.startBoard()
                }
                prev = null
                continue
            }

            if (nowMs < wait) {
                prev = null
                continue
            }

            if (!manual && !fit && !synced) {
                continue
            }

            if (fresh || last == null || prev == null) {
                val scannedNow = safeScan(bm) ?: continue
                last = scannedNow
                fresh = false
            }
            val g = last ?: continue
            val diffSq = gridDiffCount(g, prev)
            if (diffSq >= 2) {
                since = nowMs
                prev = g
                continue
            } else if (diffSq == 1) {
                prev = g
                if (nowMs - since < 600) continue
            }
            val still = nowMs - since
            if (still < 60) continue

            if (textMode) {
                val a = AutoAccessibilityService.instance
                if (a == null) {
                    textOk = false
                    callbacks.show(null, null)
                    callbacks.say("Aksesibilitas mati")
                    continue
                }
                if (nowMs - ocrAt > 500) {
                    ocrAt = nowMs
                    val gelap = safeDark(bm, sw, sh)
                    val blank = IntArray(64) { -1 }
                    var seenT = san(try { a.readText() } catch (_: Throwable) { null })
                    var h = textSolve(hist, seenT, g, gelap, blank)
                    if (h == null && !gelap) {
                        val o = safeOcr(bm, sw, sh)
                        h = textSolve(hist, o, g, false, blank)
                        if (h != null || seenT.isEmpty()) seenT = o
                    }
                    if (h == null && seenT.isEmpty() && !gelap &&
                        (same(ChessUtils.startBoard(), g, false) || same(ChessUtils.startBoard(), g, true))
                    ) {
                        h = emptyList()
                        base = "startpos"
                        baseW = true
                    }
                    if (h == null && !gelap && seenT.isNotEmpty() &&
                        !(synced && same(board, g, flip)) && safeFromScreen(bm, g, seenT)
                    ) {
                        h = emptyList()
                        hist.clear()
                        board = safeRootBoard(base)
                        synced = false
                    }
                    textOk = h != null
                    if (h != null && (h != hist || !synced)) {
                        callbacks.show(null, null)
                        hist.clear()
                        hist.addAll(h)
                        board = replay(hist)
                        synced = true
                        saveGameState(hist, true)
                    }
                }
                if (!textOk && safeDark(bm, sw, sh)) {
                    callbacks.show(null, null)
                    callbacks.say("Menunggu teks langkah")
                    continue
                }
                if (side > 0) flip = side == 2
                else if (!safeDark(bm, sw, sh)) {
                    val mT = ChessUtils.miss(board, g, true)
                    val mF = ChessUtils.miss(board, g, false)
                    if (mT < mF) flip = true else if (mF < mT) flip = false
                }
            }

            var match = (textMode && textOk) || (synced && same(board, g, flip))
            if (!match && synced && still >= 850 && sameSoft(board, g, flip)) {
                match = true
            }
            if (suspect != null) {
                if (match) ghost = suspect
                suspect = null
            }
            if (!match && callbacks.getBestMoves() != null && g.contentEquals(ghost)) match = true

            if (!synced) {
                base = "startpos"
                baseW = true
                val startB = ChessUtils.startBoard()
                val startMoves = ChessRules.legalMovesFrom("startpos", true, emptyList())
                val order = when (side) {
                    1 -> intArrayOf(0)
                    2 -> intArrayOf(1)
                    else -> {
                        // Prefer whichever orientation matches startpos better (prevents wrong flip!)
                        val mF = ChessUtils.miss(startB, g, false)
                        val mT = ChessUtils.miss(startB, g, true)
                        if (mT < mF) intArrayOf(1, 0) else intArrayOf(0, 1)
                    }
                }
                for (k in order) {
                    if (synced) break
                    val fl = k == 1
                    flip = fl
                    if (same(startB, g, fl) || (still >= 650 && sameSoft(startB, g, fl))) {
                        hist.clear()
                        cache.clear()
                        pctCache.clear()
                        board = startB
                        synced = true
                    } else {
                        for (m in startMoves) {
                            val nb = ChessUtils.applyMove(startB, m, true)
                            if (same(nb, g, fl)) {
                                hist.clear()
                                hist.add(m)
                                cache.clear()
                                pctCache.clear()
                                board = nb
                                synced = true
                                break
                            }
                        }
                    }
                }
                if (!synced && still >= 280 && !g.contentEquals(failed)) {
                    if (catchUp(hist, g)) {
                        cache.clear()
                        pctCache.clear()
                        synced = true
                        board = replay(hist)
                    } else {
                        failed = g
                    }
                }
                if (!synced && still >= 450 && safeReadPos(bm, g, null)) {
                    hist.clear()
                    cache.clear()
                    pctCache.clear()
                    board = safeRootBoard(base)
                    synced = true
                }
                if (!synced) {
                    callbacks.say(if (still < 600) "Membaca papan…" else "Mulai dari posisi awal")
                    continue
                }
                saveGameState(hist, true)
            } else if (!match) {
                if (callbacks.getBestMoves() != null) {
                    if (still < 140) continue
                    suspect = g
                    callbacks.show(null, null)
                    wait = nowMs + 80
                    continue
                }
                var found = false
                if (!g.contentEquals(failed)) {
                    found = follow(hist, board, g, 2)
                    if (!found && still >= 320) {
                        var k = 1
                        while (k <= 4 && k <= hist.size && !found) {
                            var n = ChessUtils.rootBoard(base)
                            for (m in hist.subList(0, hist.size - k)) n = ChessUtils.applyMove(n, m, true)
                            if (same(n, g, flip)) {
                                hist.subList(hist.size - k, hist.size).clear()
                                found = true
                            }
                            k++
                        }
                        if (!found) failed = g
                    }
                }
                if (!found && still >= 350) {
                    for (k in 0..1) {
                        if (found) break
                        if ((side == 0 || (k == 1) == (side == 2)) &&
                            (hist.isNotEmpty() || base != "startpos" || flip != (k == 1)) &&
                            same(ChessUtils.startBoard(), g, k == 1)
                        ) {
                            flip = k == 1
                            base = "startpos"
                            baseW = true
                            hist.clear()
                            sessionLearned = false
                            GameStore.newSession()
                            cache.clear()
                            pctCache.clear()
                            found = true
                        }
                    }
                }
                if (!found && still >= 500 && nowMs - retryAt > 1500) {
                    retryAt = nowMs
                    found = (try { resume(hist, board, g) || catchUp(hist, g) } catch (_: Throwable) { false })
                    if (found) {
                        cache.clear()
                        pctCache.clear()
                    }
                }
                if (!found && still >= 550 && safeReadPos(bm, g, board)) {
                    hist.clear()
                    cache.clear()
                    pctCache.clear()
                    found = true
                }
                if (!found) {
                    if (still < 450) continue
                    if (lostAt == 0L) {
                        lostAt = nowMs
                        callbacks.invalidateArrows()
                    }
                    callbacks.show(null, null)
                    callbacks.say("Papan tidak terlihat")
                    continue
                }
                board = replay(hist)
                ghost = null
                saveGameState(hist, true)
            }

            if (lostAt > 0L) {
                lostAt = 0L
                callbacks.invalidateArrows()
            }
            locked = true
            callbacks.setFlip(flip)
            if (hist.isEmpty() && base == "startpos" && callbacks.getBestMoves() == null &&
                !(textMode && safeDark(bm, sw, sh))
            ) {
                safeLearn(bm, board)
            }

            val mine = ((hist.size % 2 == 0) == baseW) != flip
            val who = if (flip) "Hitam" else "Putih"
            if (!mine) {
                callbacks.show(null, null)
                callbacks.say("$who • giliran lawan")
                continue
            }

            if (!engineReady) {
                val err = engineLastErr
                callbacks.say(
                    when {
                        engineStarting -> "Memuat ${ChessUtils.ENGINE_NAMES[OverlayService.engine]}…"
                        err != null -> "Engine: $err"
                        else -> "Menyiapkan engine…"
                    }
                )
                continue
            }

            val md = OverlayService.mode
            val histStr = hist.joinToString(" ")
            val key = "$histStr|$md"
            var r = cache[key]
            if (r == null) {
                callbacks.say("$who • berpikir…")
                callbacks.show(null, null)
                try {
                    val res = synchronized(engineLock) {
                        engine.think(base, histStr, ChessUtils.SPEED_TIME_MS[md])
                    }
                    cache[key] = res.moves
                    pctCache[key] = res.percents
                } catch (e: IOException) {
                    Log.e("ChessBlossom", "Engine think failed", e)
                    callbacks.say("Restart engine…")
                    startEngineAsync(OverlayService.engine, base)
                } catch (t: Throwable) {
                    Log.e("ChessBlossom", "Unexpected think error", t)
                    callbacks.say("Memulihkan engine…")
                    startEngineAsync(OverlayService.engine, base)
                }
                continue
            }
            if (r.isEmpty()) {
                callbacks.show(null, null)
                callbacks.say("Permainan selesai")
                continue
            }
            if (callbacks.isAutoPlay() && histStr == tapKey && nowMs - tapAt < 500) continue

            val pc = pctCache[key]
            callbacks.show(r, pc)
            val topPct = if (pc != null && pc.isNotEmpty() && pc[0] >= 0) " ${pc[0]}%" else ""
            callbacks.say("$who • ${r[0]}$topPct")

            if (callbacks.isAutoPlay()) {
                callbacks.playMove(r[0], histStr, flip)
            }
        }
    }

    private fun gridDiffCount(a: IntArray, b: IntArray?): Int {
        if (b == null || a.size != b.size) return 64
        var d = 0
        for (i in a.indices) {
            if (a[i] != b[i]) d++
        }
        return d
    }

    private fun safeRootBoard(b: String): CharArray =
        try { ChessUtils.rootBoard(b) } catch (_: Throwable) { ChessUtils.startBoard() }

    private fun replay(h: List<String>): CharArray {
        var b = safeRootBoard(base)
        for (m in h) {
            b = try { ChessUtils.applyMove(b, m, true) } catch (_: Throwable) { break }
        }
        return b
    }

    private fun same(b: CharArray, seen: IntArray, fl: Boolean): Boolean {
        var q = 0
        var cm = 0
        for (i in 0 until 64) {
            val f = i % 8
            val r = i / 8
            val v = seen[(if (fl) r else 7 - r) * 8 + if (fl) 7 - f else f]
            val w = when {
                b[i] == '0' -> 0
                b[i].isUpperCase() -> 1
                else -> 2
            }
            if (v < 0) {
                if (++q > 6) return false
                continue
            }
            if (v != w && (v == 0 || w == 0 || ++cm > 2)) return false
        }
        return true
    }

    private fun sameSoft(b: CharArray, seen: IntArray, fl: Boolean): Boolean {
        var miss = 0
        var hiddenCnt = 0
        for (i in 0 until 64) {
            val f = i % 8
            val r = i / 8
            val v = seen[(if (fl) r else 7 - r) * 8 + if (fl) 7 - f else f]
            if (v < 0) {
                if (++hiddenCnt > 8) return false
                continue
            }
            val w = when {
                b[i] == '0' -> 0
                b[i].isUpperCase() -> 1
                else -> 2
            }
            if (v != w && ++miss > 2) return false
        }
        return true
    }

    private fun updateOverlayRects() {
        val (b, m) = callbacks.getOverlayRects()
        if (b != null && b.size == 4) {
            bubbleRect[0] = b[0]
            bubbleRect[1] = b[1]
            bubbleRect[2] = b[2]
            bubbleRect[3] = b[3]
            hasBubbleRect = true
        } else {
            hasBubbleRect = false
        }
        if (m != null && m.size == 4) {
            menuRect[0] = m[0]
            menuRect[1] = m[1]
            menuRect[2] = m[2]
            menuRect[3] = m[3]
            hasMenuRect = true
        } else {
            hasMenuRect = false
        }
    }

    private fun safeScan(m: Bitmap): IntArray? =
        try { scan(m) } catch (t: Throwable) {
            Log.w("ChessBlossom", "scan skipped: ${t.javaClass.simpleName}")
            null
        }

    private fun safeScan(m: Bitmap, bx: Int, by: Int, bs: Int): IntArray? =
        try { scan(m, bx, by, bs) } catch (t: Throwable) {
            Log.w("ChessBlossom", "scan(bounds) skipped: ${t.javaClass.simpleName}")
            null
        }

    private fun safeReadPos(m: Bitmap, grid: IntArray, prev: CharArray?): Boolean =
        try { readPos(m, grid, prev) } catch (t: Throwable) {
            Log.w("ChessBlossom", "readPos skipped: ${t.javaClass.simpleName}")
            false
        }

    private fun safeLearn(m: Bitmap, b: CharArray) {
        try { learn(m, b) } catch (t: Throwable) {
            Log.w("ChessBlossom", "learn skipped: ${t.javaClass.simpleName}")
        }
    }

    private fun safeDark(m: Bitmap, sw: Int, sh: Int): Boolean =
        try { dark(m, sw, sh) } catch (_: Throwable) { false }

    private fun safeOcr(m: Bitmap, sw: Int, sh: Int): List<String> =
        try { ocr(m, sw, sh) } catch (t: Throwable) {
            Log.w("ChessBlossom", "ocr skipped: ${t.javaClass.simpleName}")
            emptyList()
        }

    private fun safeFromScreen(m: Bitmap, g: IntArray, t: List<String>): Boolean =
        try { fromScreen(m, g, t) } catch (_: Throwable) { false }

    private fun scan(m: Bitmap): IntArray {
        val (bx, by, bs) = callbacks.getBoardBounds()
        return scan(m, bx, by, bs)
    }

    private fun scan(m: Bitmap, bx: Int, by: Int, bs: Int): IntArray {
        if (bs < 64) return IntArray(64) { -1 }
        val s = bs / 8f
        val src = makeBoardPx(m, bx, by, bs)
        return IntArray(64) { i ->
            val x = bx + (i % 8) * s
            val y = by + (i / 8) * s
            BoardDetector.cell(src, x, y, s, BoardDetector.medianBg(src, x, y, s))
        }
    }

    private fun hiddenScreen(sx: Float, sy: Float, bx: Int, by: Int, bs: Int, s: Float): Boolean {
        if (hasBubbleRect && sx >= bubbleRect[0] - 4 && sx <= bubbleRect[2] + 4 &&
            sy >= bubbleRect[1] - 4 && sy <= bubbleRect[3] + 4
        ) return true
        if (hasMenuRect && sx >= menuRect[0] - 4 && sx <= menuRect[2] + 4 &&
            sy >= menuRect[1] - 4 && sy <= menuRect[3] + 4
        ) return true
        return hidden(sx - bx, sy - by, s, bs)
    }

    private fun hidden(x: Float, y: Float, s: Float, bs: Int): Boolean {
        val ms = callbacks.getBestMoves() ?: return false
        val sq = bs / 8f
        for (n in ms.indices) {
            val mv = ms[n]
            if (mv.length < 4) continue
            val a = ptLocal(mv, 0, sq, flip)
            val b = ptLocal(mv, 2, sq, flip)
            val df = abs(mv[2] - mv[0])
            val dr = abs(mv[3] - mv[1])
            val pad = s * (OverlayArrowView.arrowWidth(n) * 0.6f + 0.08f)
            if ((df == 2 && dr == 1) || (df == 1 && dr == 2)) {
                val ex = if (df == 2) b[0] else a[0]
                val ey = if (df == 2) a[1] else b[1]
                if (nearSeg(x, y, a[0], a[1], ex, ey, pad) ||
                    nearSeg(x, y, ex, ey, b[0], b[1], pad) ||
                    hypot((x - b[0]).toDouble(), (y - b[1]).toDouble()) < s * 0.48 ||
                    hypot((x - (a[0] + ex) * 0.55f).toDouble(), (y - (a[1] + ey) * 0.55f).toDouble()) < s * 0.34
                ) return true
            } else {
                val mx = (a[0] + b[0]) * 0.5f
                val my = (a[1] + b[1]) * 0.5f
                if (nearSeg(x, y, a[0], a[1], b[0], b[1], pad) ||
                    hypot((x - b[0]).toDouble(), (y - b[1]).toDouble()) < s * 0.48 ||
                    hypot((x - mx).toDouble(), (y - my).toDouble()) < s * 0.34
                ) return true
            }
        }
        return false
    }

    private fun ptLocal(m: String, i: Int, s: Float, fl: Boolean): FloatArray {
        val f = m[i] - 'a'
        val r = m[i + 1] - '1'
        val c = if (fl) 7 - f else f
        val y = if (fl) r else 7 - r
        return floatArrayOf((c + 0.5f) * s, (y + 0.5f) * s)
    }

    private fun nearSeg(x: Float, y: Float, x1: Float, y1: Float, x2: Float, y2: Float, pad: Float): Boolean {
        val dx = x2 - x1
        val dy = y2 - y1
        val denom = dx * dx + dy * dy
        val t = if (denom > 0f) max(0f, min(1f, ((x - x1) * dx + (y - y1) * dy) / denom)) else 0f
        return hypot((x - x1 - t * dx).toDouble(), (y - y1 - t * dy).toDouble()) < pad
    }

    private fun hasTpl(): Boolean = tpl.all { it != null }

    private fun shape(src: BoardDetector.Px, bx: Int, by: Int, bs: Int, cell: Int): ByteArray {
        val s = bs / 8f
        val x = bx + (cell % 8) * s
        val y = by + (cell / 8) * s
        return BoardDetector.shape(src, x, y, s, BoardDetector.medianBg(src, x, y, s))
    }

    private fun cellOf(i: Int): Int {
        val f = i % 8
        val r = i / 8
        return (if (flip) r else 7 - r) * 8 + if (flip) 7 - f else f
    }

    private fun learn(m: Bitmap, b: CharArray) {
        if (sessionLearned && hasTpl() && SystemClock.uptimeMillis() - learnedAt < 5000) return
        val (bx, by, bs) = callbacks.getBoardBounds()
        if (bs < 64) return
        val src = makeBoardPx(m, bx, by, bs)
        sessionLearned = true
        learnedAt = SystemClock.uptimeMillis()
        for (i in 0 until 64) {
            val k = "PNBRQKpnbrqk".indexOf(b[i])
            if (k >= 0) tpl[k] = shape(src, bx, by, bs, cellOf(i))
        }
        try {
            FileOutputStream(File(context.filesDir, "tpl.bin")).use { out ->
                for (t in tpl) out.write(t ?: ByteArray(576))
            }
        } catch (_: IOException) {
        }
    }

    private fun loadTpl() {
        try {
            DataInputStream(FileInputStream(File(context.filesDir, "tpl.bin"))).use { inp ->
                for (k in 0 until 12) {
                    val t = ByteArray(576)
                    inp.readFully(t)
                    tpl[k] = t
                }
            }
        } catch (_: IOException) {
        }
    }

    private fun readPos(m: Bitmap, grid: IntArray, prev: CharArray?): Boolean {
        if (!hasTpl()) return false
        val side = callbacks.getSideMode()
        var g = grid
        if (side > 0) flip = side == 2
        else if (!callbacks.isTextMode() && prev == null) {
            // Only auto-orient via average piece rows when starting fresh (never invert mid-game!)
            val gg = scan(m)
            flip = upside(gg, flip)
            g = gg
        }
        val (bx, by, bs) = callbacks.getBoardBounds()
        if (bs < 64) return false
        val src = makeBoardPx(m, bx, by, bs)
        val b = CharArray(64)
        for (i in 0 until 64) {
            val c = cellOf(i)
            val v = g[c]
            if (v < 0) return false
            if (v == 0) {
                b[i] = '0'
                continue
            }
            b[i] = BoardDetector.type(tpl, shape(src, bx, by, bs, c), v)
            if (b[i] == '?') return false
        }
        var white = !flip
        if (prev != null) {
            var w = 0
            var k = 0
            for (i in 0 until 64) {
                if (b[i] != '0' && b[i] != prev[i]) {
                    if (b[i].isUpperCase()) w++ else k++
                }
            }
            if (w > 0 && k == 0) white = false else if (k > 0 && w == 0) white = true
        }
        val f = BoardDetector.fen(b, white) ?: return false
        base = "fen $f"
        baseW = white
        return true
    }

    private fun px(m: Bitmap, x: Float, y: Float): Int = m.getPixel(
        max(0, min(m.width - 1, x.toInt())),
        max(0, min(m.height - 1, y.toInt()))
    )

    private fun upside(g: IntArray, old: Boolean): Boolean {
        var w = 0f
        var b = 0f
        var nw = 0
        var nb = 0
        for (i in 0 until 64) {
            if (g[i] == 1) { w += i / 8; nw++ }
            else if (g[i] == 2) { b += i / 8; nb++ }
        }
        if (nw == 0 || nb == 0) return old
        val d = w / nw - b / nb
        return when {
            d > 1.8f -> false
            d < -1.8f -> true
            else -> old
        }
    }

    private fun dark(m: Bitmap, sw: Int, sh: Int): Boolean {
        val w = min(sw, m.width)
        val h = min(sh, m.height)
        var n = 0
        var k = 0
        var y = h / 4
        while (y < h * 3 / 4) {
            var x = w / 16
            while (x < w) {
                val c = m.getPixel(x, y)
                k++
                if (((c shr 16) and 255) < 12 && ((c shr 8) and 255) < 12 && (c and 255) < 12) n++
                x += max(1, w / 8)
            }
            y += max(1, h / 24)
        }
        return k > 0 && n * 10 > k * 8
    }

    private fun glyphs(): List<ChessOcr.Template> {
        glyphs?.let { return it }
        val list = mutableListOf<ChessOcr.Template>()
        val faces = mutableListOf<Typeface>()
        for (n in arrayOf("sans-serif", "sans-serif-medium", "sans-serif-condensed", "serif")) {
            faces.add(Typeface.create(n, 0))
            faces.add(Typeface.create(n, 1))
        }
        for (n in arrayOf("Medium.ttf", "SemiBold.ttf")) {
            try { faces.add(Typeface.createFromAsset(context.assets, n)) } catch (_: Exception) {}
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 64f
            color = 0xFF000000.toInt()
        }
        val buf = IntArray(90 * 110)
        for (tf in faces) {
            paint.typeface = tf
            for (c in ChessOcr.SET) {
                val b = Bitmap.createBitmap(90, 110, Bitmap.Config.ARGB_8888)
                Canvas(b).drawText(c.toString(), 15f, 80f, paint)
                b.getPixels(buf, 0, 90, 0, 0, 90, 110)
                ChessOcr.template(c, buf, 90, 110)?.let { list.add(it) }
                b.recycle()
            }
        }
        glyphs = list
        return list
    }

    private fun ocr(m: Bitmap, sw: Int, sh: Int): List<String> {
        val w = min(sw, m.width)
        val h = min(sh, m.height)
        if (w < 64 || h < 64) return emptyList()
        val px = ensurePxBuf(w * h)
        m.getPixels(px, 0, w, 0, 0, w, h)
        val (bx, by, bs) = callbacks.getBoardBounds()
        val skip = mutableListOf(intArrayOf(bx, by, bx + bs, by + bs))
        val (bRect, mRect) = callbacks.getOverlayRects()
        if (bRect != null && bRect.size == 4) skip.add(bRect)
        if (mRect != null && mRect.size == 4) skip.add(mRect)
        return ChessOcr.read(px, w, h, skip, glyphs())
    }

    private fun san(s: String?): List<String> {
        val out = mutableListOf<String>()
        if (s.isNullOrEmpty()) return out
        val m = sanPattern.matcher(s)
        while (m.find()) {
            val castling = m.group(1)
            val from = m.group(2)
            val to = m.group(3)
            val dest = m.group(4)
            out.add(
                when {
                    castling != null -> "O-O"
                    from != null && to != null -> from + to
                    dest != null -> dest
                    else -> continue
                }
            )
        }
        return out
    }

    private fun textSolve(hist: List<String>, t: List<String>, g: IntArray, gelap: Boolean, blank: IntArray): List<String>? {
        if (t.isEmpty()) return null
        val r = if (gelap) null else solve(hist, t, g)
        return r ?: solve(hist, t, blank)
    }

    private fun solve(hist: List<String>, t: List<String>, g: IntArray): List<String>? {
        val gen = object : MoveTracker.Gen {
            override fun legal(h: List<String>): List<String> = ChessRules.legalMovesFrom(base, baseW, h)
            override fun board(h: List<String>): CharArray = replay(h)
        }
        val sq = MoveTracker.squares(t)
        var r = MoveTracker.solve(gen, hist, sq, g)
        if (r != null || (base == "startpos" && hist.isEmpty())) return r
        val keepBase = base
        val keepW = baseW
        base = "startpos"
        baseW = true
        r = MoveTracker.solve(gen, emptyList(), sq, g)
        if (r == null) {
            base = keepBase
            baseW = keepW
        }
        return r
    }

    private fun fromScreen(m: Bitmap, g: IntArray, t: List<String>): Boolean {
        if (t.isEmpty()) return false
        val q = MoveTracker.squares(t)
        val side = callbacks.getSideMode()
        var o = if (side > 0) side - 1 else MoveTracker.orient(q, g)
        if (o < 0) o = if (upside(g, flip)) 1 else 0
        val old = flip
        flip = o == 1
        if (!readPos(m, g, null)) {
            flip = old
            return false
        }
        val last = q.last()
        if (last != "O-O") {
            val c = MoveTracker.at(g, last, flip)
            if (c > 0) {
                val white = c == 2
                val f = BoardDetector.fen(ChessUtils.rootBoard(base), white)
                if (f != null) {
                    base = "fen $f"
                    baseW = white
                }
            }
        }
        return true
    }

    private fun catchUp(h: MutableList<String>, g: IntArray): Boolean {
        val ob = base
        val ow = baseW
        val side = callbacks.getSideMode()
        base = "startpos"
        baseW = true
        val startPos = ChessRules.fromBase("startpos", true)
        searchDeadlineMs = SystemClock.uptimeMillis() + 220L
        for (d in 2..6) {
            if (SystemClock.uptimeMillis() >= searchDeadlineMs) break
            for (k in 0..1) {
                if (SystemClock.uptimeMillis() >= searchDeadlineMs) break
                val fl = k == 1
                if ((side > 0 && fl != (side == 2)) || ChessUtils.miss(startPos.board, g, fl) > 2 * d + 1) continue
                val l = mutableListOf<String>()
                budget = if (d >= 6) 2400 else 1800
                if (seek(l, startPos, g, d, fl)) {
                    h.clear()
                    h.addAll(l)
                    flip = fl
                    return true
                }
            }
        }
        base = ob
        baseW = ow
        return false
    }

    private fun seek(h: MutableList<String>, pos: ChessRules.Position, g: IntArray, left: Int, fl: Boolean): Boolean {
        if (left == 0) return same(pos.board, g, fl)
        if (--budget < 0 || SystemClock.uptimeMillis() >= searchDeadlineMs) return false
        for (m in pos.legalMoves()) {
            if (SystemClock.uptimeMillis() >= searchDeadlineMs) return false
            val next = pos.apply(m)
            if (ChessUtils.miss(next.board, g, fl) > 2 * (left - 1) + 1) continue
            h.add(m)
            if (seek(h, next, g, left - 1, fl)) return true
            h.removeAt(h.size - 1)
        }
        return false
    }

    private fun resume(h: MutableList<String>, b: CharArray, g: IntArray): Boolean {
        var pos = ChessRules.fromBase(base, baseW)
        for (m in h) pos = pos.apply(m)
        searchDeadlineMs = SystemClock.uptimeMillis() + 220L
        for (d in 3..4) {
            if (SystemClock.uptimeMillis() >= searchDeadlineMs) break
            if (ChessUtils.miss(b, g, flip) > 2 * d + 1) continue
            val l = h.toMutableList()
            budget = 1800
            if (seek(l, pos, g, d, flip)) {
                h.clear()
                h.addAll(l)
                return true
            }
        }
        return false
    }

    private fun follow(h: MutableList<String>, b: CharArray, g: IntArray, depth: Int): Boolean {
        var pos = ChessRules.fromBase(base, baseW)
        for (m in h) pos = pos.apply(m)
        followBudget = 600
        searchDeadlineMs = SystemClock.uptimeMillis() + 140L
        return try {
            followPos(h, pos, g, depth)
        } catch (_: Throwable) {
            false
        }
    }

    private fun followPos(h: MutableList<String>, pos: ChessRules.Position, g: IntArray, depth: Int): Boolean {
        if (--followBudget < 0 || SystemClock.uptimeMillis() >= searchDeadlineMs) return false
        val l = pos.legalMoves()
        for (m in l) {
            val next = pos.apply(m)
            if (same(next.board, g, flip)) {
                h.add(m)
                return true
            }
        }
        if (depth > 1) {
            for (m in l) {
                if (followBudget < 0 || SystemClock.uptimeMillis() >= searchDeadlineMs) return false
                val next = pos.apply(m)
                h.add(m)
                if (followPos(h, next, g, depth - 1)) return true
                h.removeAt(h.size - 1)
            }
        }
        return false
    }
}
