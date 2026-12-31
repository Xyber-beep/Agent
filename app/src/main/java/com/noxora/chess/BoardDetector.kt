package com.noxora.chess

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Automatic 8x8 chessboard detector, adaptive square occupancy/color classifier,
 * 24x24 piece silhouette matcher, and FEN/check validator.
 *
 * Tuned for online chess apps (Chess.com, Lichess, etc.) across light, wood,
 * dark, and blue-light-filtered themes.
 */
object BoardDetector {

    interface Px {
        fun get(x: Float, y: Float): Int
        fun hid(x: Float, y: Float): Boolean
    }

    /** Returns {x, y, boardSize} or null if no 8x8 board is detected. */
    fun find(p: IntArray, w: Int, h: Int): IntArray? {
        if (w < 64 || h < 64 || p.size < w * h) return null
        val first = findWithThreshold(p, w, h, quickThr = 34, scoreThr = 26, edgeThr = 28, minParity = 40)
        if (first != null) return first
        // Fallback pass for low-contrast / dark board themes (Slate, Dark, Blue, Walnut)
        return findWithThreshold(p, w, h, quickThr = 18, scoreThr = 16, edgeThr = 18, minParity = 26)
    }

    /**
     * Verifies that (x, y, q*8) still sits tightly on a true 8x8 checkerboard
     * and has not shifted by a full square up/down/left/right.
     */
    fun verifyBoard(p: IntArray, w: Int, h: Int, x: Int, y: Int, q: Int): Boolean {
        if (w < 64 || h < 64 || q < 10 || x < 0 || y < 0 || x + q * 8 > w || y + q * 8 > h) return false
        val edgeOk = edges(p, w, x, y, q, 28) >= 120 || edges(p, w, x, y, q, 18) >= 130
        if (!edgeOk) return false
        val pScore = parityScore(p, w, h, x, y, q, minContrast = 24)
        return pScore >= 400
    }

    private fun findWithThreshold(
        p: IntArray,
        w: Int,
        h: Int,
        quickThr: Int,
        scoreThr: Int,
        edgeThr: Int,
        minParity: Int
    ): IntArray? {
        val minDim = min(w, h)
        val step = max(3, minDim / 155)
        val qs = max(1, minDim / 480)
        val minQ = max(12, minDim / 14)
        var best = Int.MIN_VALUE
        var bx = 0
        var by = 0
        var bq = 0
        val tmp = IntArray(256)

        var q = minDim / 8
        while (q >= minQ) {
            val s = q * 8
            var x = 0
            while (x <= w - s) {
                var y = 0
                while (y <= h - s) {
                    if (quick(p, w, h, x, y, q, quickThr)) {
                        val v = score(p, w, h, x, y, q, 0.08f, scoreThr, tmp)
                        if (v >= 280) {
                            val par = parityScore(p, w, h, x, y, q, minParity)
                            val total = v + par
                            if (par > 0 && total > best) {
                                best = total
                                bx = x
                                by = y
                                bq = q
                            }
                        }
                    }
                    y += step
                }
                x += step
            }
            q -= qs
        }
        if (best <= 0) return null

        // Refine coarse integer position by checking parity + edges (including ±q shift checks!)
        var bestShiftScore = parityScore(p, w, h, bx, by, bq, minParity - 6)
        var sbx = bx
        var sby = by
        for (dy in intArrayOf(-bq, bq)) {
            val ny = by + dy
            if (ny >= 0 && ny + bq * 8 <= h) {
                val sc = parityScore(p, w, h, bx, ny, bq, minParity - 6)
                if (sc > bestShiftScore + 60) {
                    bestShiftScore = sc
                    sby = ny
                }
            }
        }
        for (dx in intArrayOf(-bq, bq)) {
            val nx = bx + dx
            if (nx >= 0 && nx + bq * 8 <= w) {
                val sc = parityScore(p, w, h, nx, sby, bq, minParity - 6)
                if (sc > bestShiftScore + 60) {
                    bestShiftScore = sc
                    sbx = nx
                }
            }
        }
        bx = sbx
        by = sby

        // Pixel-level refinement using internal grid transitions AND outer borders
        var top = 0
        var n = 0
        var sx = 0L
        var sy = 0L
        var sq = 0L
        val qLo = max(8, bq - 6)
        val qHi = bq + 6
        val pad = 2 * step + 6
        for (rq in qLo..qHi) {
            for (rx in (bx - pad)..(bx + pad)) {
                for (ry in (by - pad)..(by + pad)) {
                    if (rx < 0 || ry < 0 || rx + rq * 8 > w || ry + rq * 8 > h) continue
                    val v = edgesWithBorders(p, w, h, rx, ry, rq, edgeThr)
                    if (v > top) {
                        top = v
                        n = 0
                        sx = 0L
                        sy = 0L
                        sq = 0L
                    }
                    if (v == top) {
                        n++
                        sx += rx
                        sy += ry
                        sq += rq
                    }
                }
            }
        }
        if (n == 0 || top < 105) return null
        val rx = (sx / n.toDouble()).roundToInt()
        val ry = (sy / n.toDouble()).roundToInt()
        val rq = (sq / n.toDouble()).roundToInt()
        return refineBounds(p, w, h, rx, ry, rq * 8, edgeThr)
    }

    /**
     * Evaluates true 8x8 alternating checkerboard parity across all 64 squares using
     * corner medians (robust against pieces in square centers). Strongly penalizes
     * candidates shifted by ±1 row/column where the outside strip continues the grid.
     */
    private fun parityScore(
        p: IntArray,
        w: Int,
        h: Int,
        x: Int,
        y: Int,
        q: Int,
        minContrast: Int
    ): Int {
        if (q < 8 || x < 0 || y < 0 || x + q * 8 > w || y + q * 8 > h) return -1000
        val m = max(1, (q * 0.09f).roundToInt())
        val e = q - 1 - m

        val eR = IntArray(32); val eG = IntArray(32); val eB = IntArray(32)
        val oR = IntArray(32); val oG = IntArray(32); val oB = IntArray(32)
        val sqCol = IntArray(64)
        var en = 0
        var on = 0

        for (r in 0 until 8) {
            for (c in 0 until 8) {
                val vx = x + c * q
                val vy = y + r * q
                val c1 = p[(vy + m) * w + (vx + m)]
                val c2 = p[(vy + m) * w + (vx + e)]
                val c3 = p[(vy + e) * w + (vx + m)]
                val c4 = p[(vy + e) * w + (vx + e)]
                val med = median4(c1, c2, c3, c4)
                sqCol[r * 8 + c] = med
                val cr = (med shr 16) and 255
                val cg = (med shr 8) and 255
                val cb = med and 255
                if ((r + c) and 1 == 0) {
                    eR[en] = cr; eG[en] = cg; eB[en] = cb; en++
                } else {
                    oR[on] = cr; oG[on] = cg; oB[on] = cb; on++
                }
            }
        }
        val evenMed = rgbMedian(eR, eG, eB, en)
        val oddMed = rgbMedian(oR, oG, oB, on)
        val contrast = diff(evenMed, oddMed)
        if (contrast < minContrast) return -500

        val matchTol = max(32, min(72, contrast / 2 + 12))
        var matched = 0
        for (r in 0 until 8) {
            for (c in 0 until 8) {
                val target = if ((r + c) and 1 == 0) evenMed else oddMed
                if (diff(sqCol[r * 8 + c], target) <= matchTol) matched++
            }
        }
        if (matched < 46) return -300

        // Check outer rows & columns: if the checkerboard continues outside the box,
        // this candidate is shifted by ±1 row or ±1 column!
        var outsidePenalty = 0
        val sampleOutTol = max(28, min(60, contrast / 2 + 8))
        val topOutY = y - q / 2
        if (topOutY in 0 until h) {
            var cont = 0
            for (c in 0 until 8) {
                val sx = x + c * q + m
                if (sx in 0 until w) {
                    val expected = if ((c - 1) and 1 == 0) evenMed else oddMed
                    if (diff(p[topOutY * w + sx], expected) <= sampleOutTol) cont++
                }
            }
            if (cont >= 5) outsidePenalty += cont * 70
        }
        val botOutY = y + q * 8 + q / 2
        if (botOutY in 0 until h) {
            var cont = 0
            for (c in 0 until 8) {
                val sx = x + c * q + m
                if (sx in 0 until w) {
                    val expected = if ((c + 8) and 1 == 0) evenMed else oddMed
                    if (diff(p[botOutY * w + sx], expected) <= sampleOutTol) cont++
                }
            }
            if (cont >= 5) outsidePenalty += cont * 70
        }
        val leftOutX = x - q / 2
        if (leftOutX in 0 until w) {
            var cont = 0
            for (r in 0 until 8) {
                val sy = y + r * q + m
                if (sy in 0 until h) {
                    val expected = if ((r - 1) and 1 == 0) evenMed else oddMed
                    if (diff(p[sy * w + leftOutX], expected) <= sampleOutTol) cont++
                }
            }
            if (cont >= 5) outsidePenalty += cont * 70
        }
        val rightOutX = x + q * 8 + q / 2
        if (rightOutX in 0 until w) {
            var cont = 0
            for (r in 0 until 8) {
                val sy = y + r * q + m
                if (sy in 0 until h) {
                    val expected = if ((r + 8) and 1 == 0) evenMed else oddMed
                    if (diff(p[sy * w + rightOutX], expected) <= sampleOutTol) cont++
                }
            }
            if (cont >= 5) outsidePenalty += cont * 70
        }

        return matched * 14 + min(180, contrast) - outsidePenalty
    }

    /**
     * Scores internal 7x7 grid lines PLUS outer top/bottom/left/right board edges
     * so refinement snaps strictly to the real 8x8 frame.
     */
    private fun edgesWithBorders(p: IntArray, w: Int, h: Int, x: Int, y: Int, q: Int, thr: Int): Int {
        var n = edges(p, w, x, y, q, thr)
        val m = max(2, q / 12)
        val borderThr = max(16, thr - 6)
        // Top & bottom outer borders
        for (j in 0 until 8) {
            for (k in 0 until 2) {
                val vx = x + j * q + if (k == 0) m else q - 1 - m
                if (vx !in 0 until w) continue
                if (y - 2 >= 0 && y + 2 < h && diff(p[(y - 2) * w + vx], p[(y + 2) * w + vx]) > borderThr) n++
                val by = y + q * 8
                if (by - 2 >= 0 && by + 1 < h && diff(p[(by - 2) * w + vx], p[(by + 1) * w + vx]) > borderThr) n++
            }
        }
        return n
    }

    /**
     * Fine-tunes (bx, by, bs) by fitting the 7 internal horizontal and 7 internal vertical
     * checkerboard lines with ±6px search to eliminate integer-q cumulative drift.
     */
    private fun refineBounds(
        p: IntArray,
        w: Int,
        h: Int,
        x0: Int,
        y0: Int,
        s0: Int,
        thr: Int
    ): IntArray {
        val q0 = s0 / 8f
        val xLeft = snapLineVertical(p, w, h, x0, y0, s0, q0, thr)
        val xRight = snapLineVertical(p, w, h, x0 + s0, y0, s0, q0, thr)
        val yTop = snapLineHorizontal(p, w, h, y0, x0, s0, q0, thr)
        val yBot = snapLineHorizontal(p, w, h, y0 + s0, x0, s0, q0, thr)

        val estW = xRight - xLeft
        val estH = yBot - yTop
        val useW = estW in (s0 - 16)..(s0 + 16)
        val useH = estH in (s0 - 16)..(s0 + 16)

        val finalX = if (useW) xLeft else x0
        val finalY = if (useH) yTop else y0
        val finalS = when {
            useW && useH -> ((estW + estH) / 2f).roundToInt()
            useW -> estW
            useH -> estH
            else -> s0
        }.coerceAtLeast(64)

        val clampedX = finalX.coerceIn(0, max(0, w - finalS))
        val clampedY = finalY.coerceIn(0, max(0, h - finalS))
        return intArrayOf(clampedX, clampedY, min(finalS, min(w - clampedX, h - clampedY)))
    }

    private fun snapLineVertical(p: IntArray, w: Int, h: Int, targetX: Int, y0: Int, s0: Int, q: Float, thr: Int): Int {
        var bestX = targetX
        var bestGrad = 0L
        val m = max(2, (q / 10f).toInt())
        for (dx in -6..6) {
            val cx = targetX + dx
            if (cx - 2 < 0 || cx + 2 >= w) continue
            var grad = 0L
            for (r in 0 until 8) {
                val yA = (y0 + r * q + m).toInt().coerceIn(0, h - 1)
                val yB = (y0 + (r + 1) * q - m).toInt().coerceIn(0, h - 1)
                grad += diff(p[yA * w + cx - 2], p[yA * w + cx + 2])
                grad += diff(p[yB * w + cx - 2], p[yB * w + cx + 2])
            }
            if (grad > bestGrad + thr * 2L || (bestGrad == 0L && grad > 0L)) {
                bestGrad = grad
                bestX = cx
            }
        }
        return bestX
    }

    private fun snapLineHorizontal(p: IntArray, w: Int, h: Int, targetY: Int, x0: Int, s0: Int, q: Float, thr: Int): Int {
        var bestY = targetY
        var bestGrad = 0L
        val m = max(2, (q / 10f).toInt())
        for (dy in -6..6) {
            val cy = targetY + dy
            if (cy - 2 < 0 || cy + 2 >= h) continue
            var grad = 0L
            for (c in 0 until 8) {
                val xA = (x0 + c * q + m).toInt().coerceIn(0, w - 1)
                val xB = (x0 + (c + 1) * q - m).toInt().coerceIn(0, w - 1)
                grad += diff(p[(cy - 2) * w + xA], p[(cy + 2) * w + xA])
                grad += diff(p[(cy - 2) * w + xB], p[(cy + 2) * w + xB])
            }
            if (grad > bestGrad + thr * 2L || (bestGrad == 0L && grad > 0L)) {
                bestGrad = grad
                bestY = cy
            }
        }
        return bestY
    }

    private fun median4(a: Int, b: Int, c: Int, d: Int): Int {
        val rs = intArrayOf((a shr 16) and 255, (b shr 16) and 255, (c shr 16) and 255, (d shr 16) and 255)
        val gs = intArrayOf((a shr 8) and 255, (b shr 8) and 255, (c shr 8) and 255, (d shr 8) and 255)
        val bs = intArrayOf(a and 255, b and 255, c and 255, d and 255)
        sortPrefix(rs, 4); sortPrefix(gs, 4); sortPrefix(bs, 4)
        return (0xFF shl 24) or (((rs[1] + rs[2]) / 2) shl 16) or (((gs[1] + gs[2]) / 2) shl 8) or ((bs[1] + bs[2]) / 2)
    }

    private fun rgbMedian(rs: IntArray, gs: IntArray, bs: IntArray, n: Int): Int {
        if (n <= 0) return 0
        sortPrefix(rs, n); sortPrefix(gs, n); sortPrefix(bs, n)
        val mid = n / 2
        val r = if (n % 2 == 1) rs[mid] else (rs[mid - 1] + rs[mid]) / 2
        val g = if (n % 2 == 1) gs[mid] else (gs[mid - 1] + gs[mid]) / 2
        val b = if (n % 2 == 1) bs[mid] else (bs[mid - 1] + bs[mid]) / 2
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    /** Counts sample points whose color jumps sharply across grid lines. */
    fun edges(p: IntArray, w: Int, x: Int, y: Int, q: Int, thr: Int = 32): Int {
        if (w <= 0 || q < 8) return 0
        val h = p.size / w
        val m = max(2, q / 12)
        var n = 0
        for (i in 1 until 8) {
            for (j in 0 until 8) {
                for (k in 0 until 2) {
                    val o = j * q + if (k == 0) m else q - 1 - m
                    var vx = x + i * q
                    var vy = y + o
                    if (vx - 2 >= 0 && vx + 1 < w && vy in 0 until h) {
                        if (diff(p[vy * w + vx - 2], p[vy * w + vx + 1]) > thr) n++
                    }
                    vx = x + o
                    vy = y + i * q
                    if (vx in 0 until w && vy - 2 >= 0 && vy + 1 < h) {
                        if (diff(p[(vy - 2) * w + vx], p[(vy + 1) * w + vx]) > thr) n++
                    }
                }
            }
        }
        return n
    }

    private fun quick(p: IntArray, w: Int, h: Int, x: Int, y: Int, q: Int, thr: Int): Boolean {
        val m = max(1, q / 12)
        var ok = 0
        val sameThr = max(thr, 34)
        for (i in 0 until 7) {
            val y1 = y + i * q + m
            val y2 = y + (i + 1) * q + m
            val x1 = x + i * q + m
            val x2 = x + (i + 1) * q + m
            if (x2 >= w || y2 >= h || x1 < 0 || y1 < 0) return false
            val a = p[y1 * w + x1]
            val b = p[y1 * w + x2]
            val c = p[y2 * w + x2]
            if (diff(a, b) > thr && diff(a, c) < sameThr) ok++
        }
        return ok >= 4
    }

    private fun score(
        p: IntArray,
        w: Int,
        h: Int,
        x: Int,
        y: Int,
        q: Int,
        mf: Float,
        thr: Int,
        t: IntArray
    ): Int {
        val m = max(1, (q * mf).toInt())
        val e = q - 1 - m
        var v = 0
        for (r in 0 until 8) {
            for (c in 0 until 8) {
                val vx = x + c * q
                val vy = y + r * q
                if (vx + e >= w || vy + e >= h || vx + m < 0 || vy + m < 0) continue
                val n = (r * 8 + c) * 4
                t[n] = p[(vy + m) * w + vx + m]
                t[n + 1] = p[(vy + m) * w + vx + e]
                t[n + 2] = p[(vy + e) * w + vx + m]
                t[n + 3] = p[(vy + e) * w + vx + e]
                val flatThr = max(24, thr)
                if (diff(t[n], t[n + 1]) < flatThr) v++
                if (diff(t[n + 2], t[n + 3]) < flatThr) v++
                if (diff(t[n], t[n + 2]) < flatThr) v++
                if (diff(t[n + 1], t[n + 3]) < flatThr) v++
            }
        }
        for (r in 0 until 8) {
            for (c in 0 until 8) {
                val n = (r * 8 + c) * 4
                if (c < 7) {
                    if (diff(t[n + 1], t[n + 4]) > thr) v++
                    if (diff(t[n + 3], t[n + 6]) > thr) v++
                }
                if (r < 7) {
                    if (diff(t[n + 2], t[n + 32]) > thr) v++
                    if (diff(t[n + 3], t[n + 33]) > thr) v++
                }
            }
        }
        return v
    }

    private val BG_OFFSETS = arrayOf(
        floatArrayOf(0.07f, 0.50f),
        floatArrayOf(0.93f, 0.50f),
        floatArrayOf(0.50f, 0.07f),
        floatArrayOf(0.07f, 0.93f),
        floatArrayOf(0.93f, 0.93f),
        floatArrayOf(0.07f, 0.07f)
    )

    /**
     * Samples the median background RGB around a square's safe outer edge points,
     * skipping hidden pixels (arrows/bubble/menu) and minimizing noise from
     * coordinate labels, highlights, or wood grain.
     */
    fun medianBg(p: Px, x: Float, y: Float, s: Float): Int {
        val rs = IntArray(BG_OFFSETS.size)
        val gs = IntArray(BG_OFFSETS.size)
        val bs = IntArray(BG_OFFSETS.size)
        var n = 0
        for (off in BG_OFFSETS) {
            val vx = x + s * off[0]
            val vy = y + s * off[1]
            if (p.hid(vx, vy)) continue
            val c = p.get(vx, vy)
            rs[n] = (c shr 16) and 255
            gs[n] = (c shr 8) and 255
            bs[n] = c and 255
            n++
        }
        if (n == 0) return p.get(x + s * 0.07f, y + s * 0.50f)
        sortPrefix(rs, n)
        sortPrefix(gs, n)
        sortPrefix(bs, n)
        val mid = n / 2
        val r = if (n % 2 == 1) rs[mid] else (rs[mid - 1] + rs[mid]) / 2
        val g = if (n % 2 == 1) gs[mid] else (gs[mid - 1] + gs[mid]) / 2
        val b = if (n % 2 == 1) bs[mid] else (bs[mid - 1] + bs[mid]) / 2
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun sortPrefix(arr: IntArray, n: Int) {
        for (i in 1 until n) {
            val v = arr[i]
            var j = i - 1
            while (j >= 0 && arr[j] > v) {
                arr[j + 1] = arr[j]
                j--
            }
            arr[j + 1] = v
        }
    }

    /** Square occupancy: -1 unknown/hidden, 0 empty, 1 white, 2 black. */
    fun cell(p: Px, x: Float, y: Float, s: Float, bg: Int): Int {
        val bgThr = 36
        var n = 0
        var edgeN = 0
        var strongN = 0
        var ok = 0
        val cx = x + s * 0.5f
        val cy = y + s * 0.5f
        val dotRadSq = (s * 0.175f) * (s * 0.175f)

        for (u in 0 until 10) {
            for (v in 0 until 10) {
                val vx = x + s * (0.22f + u * 0.062f)
                val vy = y + s * (0.22f + v * 0.062f)
                if (p.hid(vx, vy)) continue
                ok++
                val df = diff(p.get(vx, vy), bg)
                if (df >= bgThr) {
                    n++
                    if (df >= 72) strongN++
                    val dx = vx - cx
                    val dy = vy - cy
                    if (dx * dx + dy * dy > dotRadSq) edgeN++
                }
            }
        }
        if (ok < 20) return -1
        if (n < max(6, (19 * ok) / 256)) return 0
        // Ignore centered low-contrast translucent legal-move dots on empty squares
        if (edgeN <= 1 && strongN < 4 && n <= (ok * 28) / 100) return 0

        val bgLum = lum(bg)
        var white = 0
        var dark = 0
        var strongFg = 0
        var all = 0
        val d = max(1, (s / 41f).roundToInt())

        for (u in 0 until 20) {
            for (v in 0 until 20) {
                val vx = x + s * (0.20f + u * 0.0316f)
                val vy = y + s * (0.20f + v * 0.0316f)
                if (p.hid(vx, vy)) continue
                all++
                val c = p.get(vx, vy)
                val df = diff(c, bg)
                if (df >= 60) strongFg++

                if (isWhitePiecePixel(c, bgLum)) {
                    white++
                }
                if (isDarkPiecePixel(c, bgLum) && df >= 26 &&
                    isDarkPiecePixel(p.get(vx - d, vy), bgLum) &&
                    isDarkPiecePixel(p.get(vx + d, vy), bgLum) &&
                    isDarkPiecePixel(p.get(vx, vy - d), bgLum) &&
                    isDarkPiecePixel(p.get(vx, vy + d), bgLum)
                ) {
                    dark++
                }
            }
        }
        if (all < 40) return -1
        if (white < all * 0.025f && dark < all * 0.02f && strongFg < all * 0.045f) return 0
        if (dark >= all * 0.03f && white < all * 0.045f) return 2
        if (white >= all * 0.06f && dark < all * 0.015f) return 1
        return if (white - 3 * dark > -0.075f * all) 1 else 2
    }

    /**
     * Recognizes white/ivory/cream/neo piece interiors, including screens with
     * blue-light/night-light warmth where RGB min drops below 215.
     */
    private fun isWhitePiecePixel(c: Int, bgLum: Int): Boolean {
        val r = (c shr 16) and 255
        val g = (c shr 8) and 255
        val b = c and 255
        val mn = min(r, min(g, b))
        val mx = max(r, max(g, b))
        val l = r + g + b
        val chroma = mx - mn
        if (mn > 205 && chroma < 45) return true
        if (l >= 515 && chroma < 85) return true
        return l >= 440 && l > bgLum + 95 && chroma < 95
    }

    /**
     * Recognizes dark/charcoal/brown/slate piece interiors (Lichess & Chess.com).
     * Combined with a 4-neighbor check in [cell] so thin outlines on white pieces
     * are not mistaken for black piece interiors.
     */
    private fun isDarkPiecePixel(c: Int, bgLum: Int): Boolean {
        val r = (c shr 16) and 255
        val g = (c shr 8) and 255
        val b = c and 255
        val mx = max(r, max(g, b))
        val l = r + g + b
        if (mx < 118) return true
        return l < 300 && l < bgLum - 120 && mx < 145
    }

    private fun lum(c: Int): Int =
        ((c shr 16) and 255) + ((c shr 8) and 255) + (c and 255)

    fun diff(a: Int, b: Int): Int =
        abs(((a shr 16) and 255) - ((b shr 16) and 255)) +
            abs(((a shr 8) and 255) - ((b shr 8) and 255)) +
            abs((a and 255) - (b and 255))

    /** Extracts a 24x24 silhouette: 0 bg, 1 light, 2 dark, 3 hidden. */
    fun shape(p: Px, x: Float, y: Float, s: Float, bg: Int): ByteArray {
        val a = ByteArray(576)
        for (v in 0 until 24) {
            for (u in 0 until 24) {
                val vx = x + s * (0.14f + u * 0.0313f)
                val vy = y + s * (0.14f + v * 0.0313f)
                if (p.hid(vx, vy)) {
                    a[v * 24 + u] = 3
                    continue
                }
                val c = p.get(vx, vy)
                val l = lum(c)
                a[v * 24 + u] = when {
                    diff(c, bg) < 38 -> 0
                    l > 345 -> 1
                    else -> 2
                }
            }
        }
        return a
    }

    private fun dist(a: ByteArray, b: ByteArray): Float {
        var n = 0
        var d = 0
        for (i in 0 until 576) {
            if (a[i].toInt() == 3 || b[i].toInt() == 3) continue
            if (a[i].toInt() == 0 && b[i].toInt() == 0) continue
            n++
            if ((a[i].toInt() == 0) != (b[i].toInt() == 0)) d += 2
            else if (a[i] != b[i]) d++
        }
        return if (n == 0) 1f else d / (2f * n)
    }

    /** Matches piece shape against learned templates (PNBRQKpnbrqk); '?' if uncertain. */
    fun type(tpl: Array<ByteArray?>, s: ByteArray, color: Int): Char {
        val all = "PNBRQKpnbrqk"
        val from = if (color == 1) 0 else 6
        var best = 9f
        var next = 9f
        var k = -1
        for (i in from until from + 6) {
            val t = tpl[i] ?: continue
            val d = dist(t, s)
            if (d < best) {
                next = best
                best = d
                k = i
            } else if (d < next) {
                next = d
            }
        }
        return if (k < 0 || best > 0.28f || next - best < 0.012f) '?' else all[k]
    }

    /** Converts 64-char board (rank*8+file) to FEN; null if illegal. */
    fun fen(b: CharArray, white: Boolean): String? {
        var whiteKings = 0
        var blackKings = 0
        val out = StringBuilder()
        for (r in 7 downTo 0) {
            var empty = 0
            for (f in 0 until 8) {
                val c = b[r * 8 + f]
                if (c == '0') {
                    empty++
                    continue
                }
                if (c == 'K') whiteKings++
                if (c == 'k') blackKings++
                if ((c == 'P' || c == 'p') && (r == 0 || r == 7)) return null
                if (empty > 0) {
                    out.append(empty)
                    empty = 0
                }
                out.append(c)
            }
            if (empty > 0) out.append(empty)
            if (r > 0) out.append('/')
        }
        if (whiteKings != 1 || blackKings != 1 || ChessRules.inCheck(b, !white)) return null
        val cr = buildString {
            if (b[4] == 'K') {
                if (b[7] == 'R') append('K')
                if (b[0] == 'R') append('Q')
            }
            if (b[60] == 'k') {
                if (b[63] == 'r') append('k')
                if (b[56] == 'r') append('q')
            }
        }
        return "$out${if (white) " w " else " b "}${cr.ifEmpty { "-" }} - 0 1"
    }
}
