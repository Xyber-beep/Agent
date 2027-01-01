package com.noxora.chess

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * High-speed automatic 8x8 chessboard detector, adaptive square occupancy/color
 * classifier, 24x24 piece silhouette matcher, and FEN/check validator.
 *
 * Uses a fast 1D edge-projection periodic comb detector with exact edge-center
 * snapping and checkerboard parity verification (typically < 10 ms on mobile),
 * plus a compact downscaled 2D fallback for heavily framed or unusual layouts.
 */
object BoardDetector {

    interface Px {
        fun get(x: Float, y: Float): Int
        fun hid(x: Float, y: Float): Boolean
    }

    // Reused scratch buffers to keep per-frame detection allocation-free.
    private var rowEnergy = IntArray(0)
    private var colProf = IntArray(0)
    private var peaksBuf = IntArray(256)
    private var dsBuf = IntArray(0)
    private val eR = IntArray(32)
    private val eG = IntArray(32)
    private val eB = IntArray(32)
    private val oR = IntArray(32)
    private val oG = IntArray(32)
    private val oB = IntArray(32)
    private val sqCol = IntArray(64)
    private val medR = IntArray(6)
    private val medG = IntArray(6)
    private val medB = IntArray(6)
    private val gradSort = LongArray(25)

    /** Returns {x, y, boardSize} or null if no 8x8 board is detected. */
    fun find(p: IntArray, w: Int, h: Int): IntArray? {
        if (w < 64 || h < 64 || p.size < w * h) return null

        // Pass 1: ultra-fast 1D edge-projection periodic comb detector
        findByProjection(p, w, h, diffThr = 16)?.let { return it }

        // Pass 2: lower threshold for ultra-low-contrast / dark / night-light boards
        findByProjection(p, w, h, diffThr = 9)?.let { return it }

        // Pass 3: downscaled 2D checkerboard fallback for small/unusual boards
        return findByDownscaledGrid(p, w, h)
    }

    /**
     * Verifies that (x, y, size) still sits tightly on a true 8x8 checkerboard
     * using fractional square spacing (avoids integer-q truncation drift).
     */
    fun verifyBoardSize(p: IntArray, w: Int, h: Int, x: Int, y: Int, size: Int): Boolean {
        if (w < 64 || h < 64 || size < 64 || p.size < w * h) return false
        if (x < 0 || y < 0 || x + size > w || y + size > h) return false
        val q = size / 8f
        val edgeCount = edgesFloat(p, w, h, x, y, q, 22)
        val edgeOk = edgeCount >= 86 || edgesFloat(p, w, h, x, y, q, 13) >= 100
        if (!edgeOk) return false
        val pScore = parityScoreFloat(p, w, h, x, y, size, minContrast = 14)
        return pScore >= 320
    }

    /** Backwards-compatible overload using integer square size [q]. */
    fun verifyBoard(p: IntArray, w: Int, h: Int, x: Int, y: Int, q: Int): Boolean =
        verifyBoardSize(p, w, h, x, y, q * 8)

    private fun ensureRow(n: Int): IntArray {
        if (rowEnergy.size < n) rowEnergy = IntArray(n)
        else java.util.Arrays.fill(rowEnergy, 0, n, 0)
        return rowEnergy
    }

    private fun ensureCol(n: Int): IntArray {
        if (colProf.size < n) colProf = IntArray(n)
        else java.util.Arrays.fill(colProf, 0, n, 0)
        return colProf
    }

    private fun ensureDs(n: Int): IntArray {
        if (dsBuf.size < n) dsBuf = IntArray(n)
        return dsBuf
    }

    /**
     * Computes horizontal edge energy per row, detects periodic 7-line combs
     * (and optional full-width hypothesis), projects vertical borders strictly
     * inside the winning Y-band, verifies 8x8 checkerboard parity, checks ±1
     * square shifts, and snaps all 4 outer edges to exact 1-pixel centers.
     */
    private fun findByProjection(p: IntArray, w: Int, h: Int, diffThr: Int): IntArray? {
        val minDim = min(w, h)
        val minS = max(64, (minDim * 0.36f).toInt())
        val maxS = minDim
        val xStride = max(2, minDim / 270)
        val rowE = ensureRow(h)

        // Build row edge profile with slight noise rejection using ±2 vertical step
        var maxRe = 0
        for (y in 2 until h - 2 step 2) {
            val r1 = (y - 2) * w
            val r2 = (y + 2) * w
            var acc = 0
            var x = 0
            while (x < w) {
                val d = diff(p[r1 + x], p[r2 + x])
                if (d > diffThr) acc += min(d, 90)
                x += xStride
            }
            rowE[y] = acc
            if (y + 1 < h) rowE[y + 1] = acc
            if (acc > maxRe) maxRe = acc
        }
        if (maxRe <= 0) return null

        // Subtract baseline noise floor (median-like percentile from non-zero rows)
        // so wood/marble grain boards still reveal sharp periodic grid peaks.
        val sampleCount = min(64, max(1, h / 8))
        val floorSamples = IntArray(sampleCount)
        val floorStep = max(1, h / sampleCount)
        var fn = 0
        var fy = 0
        while (fy < h && fn < sampleCount) {
            floorSamples[fn++] = rowE[fy]
            fy += floorStep
        }
        sortPrefix(floorSamples, fn)
        val baseline = if (fn > 0) floorSamples[fn / 2] else 0
        var peakMax = 0
        for (y in 0 until h) {
            val v = rowE[y] - baseline
            rowE[y] = if (v > 0) v else 0
            if (rowE[y] > peakMax) peakMax = rowE[y]
        }
        if (peakMax <= 0) return null

        val thrRe = max(1, (peakMax * 0.14f).toInt())
        val minPeakGap = max(8, minS / 12)
        var nPeaks = 0
        var y = 4
        while (y < h - 4) {
            val v = rowE[y]
            if (v >= thrRe && v >= rowE[y - 2] && v >= rowE[y + 2] &&
                v >= rowE[y - 1] && v >= rowE[y + 1]
            ) {
                if (nPeaks == 0 || y - peaksBuf[nPeaks - 1] > minPeakGap) {
                    if (nPeaks < peaksBuf.size) peaksBuf[nPeaks++] = y
                } else if (v > rowE[peaksBuf[nPeaks - 1]]) {
                    peaksBuf[nPeaks - 1] = y
                }
            }
            y++
        }

        // Collect up to 24 best (y0, size) candidates from peak pairs
        val maxCands = 24
        val candHits = IntArray(maxCands)
        val candScore = LongArray(maxCands)
        val candY0 = IntArray(maxCands)
        val candS = IntArray(maxCands)
        var nCands = 0

        fun addCand(hits: Int, score: Long, y0: Int, size: Int) {
            val sz = size.coerceIn(minS, maxS)
            val cy0 = y0.coerceIn(0, h - sz)
            for (i in 0 until nCands) {
                if (abs(candY0[i] - cy0) < 10 && abs(candS[i] - sz) < 10) {
                    if (hits > candHits[i] || (hits == candHits[i] && score > candScore[i])) {
                        candHits[i] = hits
                        candScore[i] = score
                        candY0[i] = cy0
                        candS[i] = sz
                    }
                    return
                }
            }
            if (nCands < maxCands) {
                candHits[nCands] = hits
                candScore[nCands] = score
                candY0[nCands] = cy0
                candS[nCands] = sz
                nCands++
            } else {
                var worst = 0
                for (i in 1 until maxCands) {
                    if (candHits[i] < candHits[worst] ||
                        (candHits[i] == candHits[worst] && candScore[i] < candScore[worst])
                    ) worst = i
                }
                if (hits > candHits[worst] || (hits == candHits[worst] && score > candScore[worst])) {
                    candHits[worst] = hits
                    candScore[worst] = score
                    candY0[worst] = cy0
                    candS[worst] = sz
                }
            }
        }

        for (i in 0 until nPeaks) {
            val pi = peaksBuf[i]
            val jMax = min(nPeaks, i + 4)
            for (j in i + 1 until jMax) {
                val qEst = (peaksBuf[j] - pi).toFloat()
                val sEst = qEst * 8f
                if (sEst < minS - 8 || sEst > maxS + 16) continue
                // Vote assuming pi is outer/internal line 0..2
                for (startLine in 0..2) {
                    val y0 = (pi - startLine * qEst).roundToInt()
                    if (y0 < -10 || y0 + sEst > h + 10) continue
                    var hits = 0
                    var eSum = 0L
                    for (k in 0..8) {
                        val yy = (y0 + k * qEst).roundToInt()
                        if (yy in 0 until h) {
                            val lo = max(0, yy - 4)
                            val hi = min(h - 1, yy + 4)
                            var bestLoc = 0
                            for (ry in lo..hi) {
                                if (rowE[ry] > bestLoc) bestLoc = rowE[ry]
                            }
                            if (bestLoc >= thrRe) {
                                hits++
                                eSum += bestLoc
                            }
                        }
                    }
                    if (hits >= 5) {
                        addCand(hits, eSum, y0, sEst.roundToInt())
                    }
                }
            }
        }

        var bestRes: IntArray? = null
        var bestTotal = 0

        for (ci in 0 until nCands) {
            val y0 = candY0[ci]
            val size = candS[ci]
            val qEst = size / 8f
            val colP = ensureCol(w)
            val yStep = max(2, size / 88)
            var maxCp = 0
            for (x in 2 until w - 2) {
                var acc = 0
                var ry = y0 + 4
                val yEnd = y0 + size - 4
                while (ry < yEnd) {
                    val d = diff(p[ry * w + x - 2], p[ry * w + x + 2])
                    if (d > diffThr) acc += min(d, 90)
                    ry += yStep
                }
                colP[x] = acc
                if (acc > maxCp) maxCp = acc
            }
            if (maxCp <= 0) continue

            // Subtract horizontal baseline noise floor too (wood/grain boards)
            val cfCount = min(64, max(1, w / 8))
            val cfSamples = IntArray(cfCount)
            val cfStep = max(1, w / cfCount)
            var cfn = 0
            var cfx = 0
            while (cfx < w && cfn < cfCount) {
                cfSamples[cfn++] = colP[cfx]
                cfx += cfStep
            }
            sortPrefix(cfSamples, cfn)
            val cBase = if (cfn > 0) cfSamples[cfn / 2] else 0
            for (x in 0 until w) {
                val v = colP[x] - cBase
                colP[x] = if (v > 0) v else 0
            }

            // Comb search for x0 scoring all 7 internal vertical borders + light outer bonus
            var bestX = 0
            var bestXSc = -1L
            val xMax = max(0, w - size)
            val xStep = if (xMax > 120) 2 else 1
            var x = 0
            while (x <= xMax) {
                var sc = 0L
                for (k in 1..7) {
                    val xx = (x + k * qEst).roundToInt()
                    if (xx in 2 until w - 2) sc += colP[xx]
                }
                val xL = x.coerceIn(2, w - 3)
                val xR = (x + size).coerceIn(2, w - 3)
                sc += (colP[xL] + colP[xR]) / 4
                if (sc > bestXSc) {
                    bestXSc = sc
                    bestX = x
                }
                x += xStep
            }

            val refined = snapAndVerify(p, w, h, bestX, y0, size, diffThr)
            if (refined != null) {
                val sc = refined[3]
                if (sc > bestTotal) {
                    bestTotal = sc
                    bestRes = intArrayOf(refined[0], refined[1], refined[2])
                }
            }
        }
        return bestRes
    }

    /**
     * Compact downscaled 2D checkerboard fallback for smaller embedded boards
     * or screens where full-width UI bars interfere with 1D peak selection.
     */
    private fun findByDownscaledGrid(p: IntArray, w: Int, h: Int): IntArray? {
        val minDim = min(w, h)
        val ds = max(2, minDim / 180)
        val dw = w / ds
        val dh = h / ds
        if (dw < 40 || dh < 40) return null
        val dp = ensureDs(dw * dh)
        for (y in 0 until dh) {
            val srcRow = y * ds * w
            val dstRow = y * dw
            for (x in 0 until dw) {
                dp[dstRow + x] = p[srcRow + x * ds]
            }
        }

        val dMin = min(dw, dh)
        val minQ = max(5, dMin / 16)
        val maxQ = dMin / 8
        for (thr in intArrayOf(28, 14)) {
            var bestSc = 0
            var bestX = 0
            var bestY = 0
            var bestS = 0
            for (q in maxQ downTo minQ) {
                val s = q * 8
                val m = max(1, q / 6)
                val sameThr = max(thr + 18, 48)
                var x = 0
                while (x <= dw - s) {
                    var y = 0
                    while (y <= dh - s) {
                        var ok = 0
                        for (i in 0 until 6) {
                            val x1 = x + i * q + m
                            val y1 = y + i * q + m
                            val x2 = x1 + q
                            val y2 = y1 + q
                            if (x2 >= dw || y2 >= dh) { ok = 0; break }
                            val a = dp[y1 * dw + x1]
                            val b = dp[y1 * dw + x2]
                            val c = dp[y2 * dw + x2]
                            if (diff(a, b) > thr && diff(a, c) < sameThr) ok++
                        }
                        if (ok >= 3) {
                            val sc = parityScoreFloat(dp, dw, dh, x, y, s, thr)
                            if (sc > bestSc) {
                                bestSc = sc
                                bestX = x
                                bestY = y
                                bestS = s
                            }
                        }
                        y += 2
                    }
                    x += 2
                }
            }
            if (bestS > 0) {
                val rx = (bestX * ds).coerceIn(0, w - 64)
                val ry = (bestY * ds).coerceIn(0, h - 64)
                val rs = (bestS * ds).coerceIn(64, min(w - rx, h - ry))
                snapAndVerify(p, w, h, rx, ry, rs, thr)?.let {
                    return intArrayOf(it[0], it[1], it[2])
                }
            }
        }
        return null
    }

    /**
     * Snaps outer board edges to exact 1-pixel peaks using weighted gradient
     * centering, corrects ±1 square shifts if the checkerboard continues
     * outside, and returns {x, y, size, parityScore} or null.
     */
    private fun snapAndVerify(
        p: IntArray,
        w: Int,
        h: Int,
        xInit: Int,
        yInit: Int,
        sInit: Int,
        minContrast: Int
    ): IntArray? {
        var bx = xInit.coerceIn(0, max(0, w - 64))
        var by = yInit.coerceIn(0, max(0, h - 64))
        var bs = sInit.coerceIn(64, min(w, h))
        if (bx + bs > w) bx = max(0, w - bs)
        if (by + bs > h) by = max(0, h - bs)

        val pMinC = max(10, minContrast)
        // Shift correction ±1..±2 squares BEFORE snapping outer edges so a candidate
        // starting on a UI bar above/below the board moves onto the real checkerboard.
        val q = (bs / 8f).roundToInt()
        var bestSc = parityScoreFloat(p, w, h, bx, by, bs, pMinC)
        var sbx = bx
        var sby = by

        for (mult in intArrayOf(-2, -1, 1, 2)) {
            val ny = by + mult * q
            if (ny in 0..(h - bs)) {
                val sc = parityScoreFloat(p, w, h, bx, ny, bs, pMinC)
                if (sc > bestSc + 40) {
                    bestSc = sc
                    sby = ny
                }
            }
        }
        by = sby
        for (mult in intArrayOf(-2, -1, 1, 2)) {
            val nx = bx + mult * q
            if (nx in 0..(w - bs)) {
                val sc = parityScoreFloat(p, w, h, nx, by, bs, pMinC)
                if (sc > bestSc + 40) {
                    bestSc = sc
                    sbx = nx
                }
            }
        }
        bx = sbx

        // Final exact-pixel snap on outer edges, preserving flush full-width/full-height edges.
        val fyt = if (by <= 2 && bs >= h - 4) 0 else snapEdgeY(p, w, h, by, bx, bx + bs)
        val fyb = if (by + bs >= h - 2 && bs >= h - 4) h else snapEdgeY(p, w, h, by + bs, bx, bx + bs)
        val fxl = if (bx <= 2 && bs >= w - 4) 0 else snapEdgeX(p, w, h, bx, fyt, fyb)
        val fxr = if (bx + bs >= w - 2 && bs >= w - 4) w else snapEdgeX(p, w, h, bx + bs, fyt, fyb)
        val fw = fxr - fxl
        val fh = fyb - fyt
        if (fw >= 64 && fh >= 64 && abs(fw - fh) <= 20 && abs(fw - bs) <= 28) {
            bx = fxl
            by = fyt
            bs = ((fw + fh) / 2f).roundToInt().coerceIn(64, min(w, h))
            bx = bx.coerceIn(0, max(0, w - bs))
            by = by.coerceIn(0, max(0, h - bs))
            bestSc = parityScoreFloat(p, w, h, bx, by, bs, pMinC)
        }

        if (bestSc < 380) return null
        val edgeCount = edgesFloat(p, w, h, bx, by, bs / 8f, max(10, minContrast))
        if (edgeCount < 80) return null
        return intArrayOf(bx, by, bs, bestSc)
    }

    /**
     * Exact 1-pixel horizontal border finder using tight ±1px gradient peak
     * with median baseline rejection so flat/flush edges are left untouched.
     */
    private fun snapEdgeY(p: IntArray, w: Int, h: Int, targetY: Int, xL: Int, xR: Int): Int {
        val clamped = targetY.coerceIn(0, h)
        val span = max(8, xR - xL)
        val lo = max(1, clamped - 10)
        val hi = min(h - 1, clamped + 10)
        var n = 0
        var bestY = clamped
        var bestGrad = -1L
        var bestDist = Int.MAX_VALUE
        for (cy in lo..hi) {
            var grad = 0L
            for (c in 0 until 8) {
                val xa = (xL + (c + 0.16f) * span / 8f).toInt().coerceIn(0, w - 1)
                val xb = (xL + (c + 0.84f) * span / 8f).toInt().coerceIn(0, w - 1)
                grad += min(diff(p[(cy - 1) * w + xa], p[cy * w + xa]), 140)
                grad += min(diff(p[(cy - 1) * w + xb], p[cy * w + xb]), 140)
            }
            if (n < gradSort.size) {
                gradSort[n] = grad
                n++
            }
            val dist = abs(cy - clamped)
            if (grad > bestGrad || (grad == bestGrad && dist < bestDist)) {
                bestGrad = grad
                bestDist = dist
                bestY = cy
            }
        }
        if (n == 0) return clamped
        val med = medianLong(gradSort, n)
        return if (bestGrad < max(80L, (med * 1.35).toLong())) clamped else bestY
    }

    /**
     * Exact 1-pixel vertical border finder using tight ±1px gradient peak
     * with median baseline rejection so flat/flush edges are left untouched.
     */
    private fun snapEdgeX(p: IntArray, w: Int, h: Int, targetX: Int, yT: Int, yB: Int): Int {
        val clamped = targetX.coerceIn(0, w)
        val span = max(8, yB - yT)
        val lo = max(1, clamped - 10)
        val hi = min(w - 1, clamped + 10)
        var n = 0
        var bestX = clamped
        var bestGrad = -1L
        var bestDist = Int.MAX_VALUE
        for (cx in lo..hi) {
            var grad = 0L
            for (r in 0 until 8) {
                val ya = (yT + (r + 0.16f) * span / 8f).toInt().coerceIn(0, h - 1)
                val yb = (yT + (r + 0.84f) * span / 8f).toInt().coerceIn(0, h - 1)
                grad += min(diff(p[ya * w + cx - 1], p[ya * w + cx]), 140)
                grad += min(diff(p[yb * w + cx - 1], p[yb * w + cx]), 140)
            }
            if (n < gradSort.size) {
                gradSort[n] = grad
                n++
            }
            val dist = abs(cx - clamped)
            if (grad > bestGrad || (grad == bestGrad && dist < bestDist)) {
                bestGrad = grad
                bestDist = dist
                bestX = cx
            }
        }
        if (n == 0) return clamped
        val med = medianLong(gradSort, n)
        return if (bestGrad < max(80L, (med * 1.35).toLong())) clamped else bestX
    }

    private fun medianLong(arr: LongArray, n: Int): Long {
        for (i in 1 until n) {
            val v = arr[i]
            var j = i - 1
            while (j >= 0 && arr[j] > v) {
                arr[j + 1] = arr[j]
                j--
            }
            arr[j + 1] = v
        }
        return arr[n / 2]
    }

    /**
     * Zero-allocation alternating 8x8 checkerboard parity score using corner
     * medians and fractional square size, with strong penalty if the pattern
     * continues outside the proposed box.
     */
    private fun parityScoreFloat(
        p: IntArray,
        w: Int,
        h: Int,
        x: Int,
        y: Int,
        size: Int,
        minContrast: Int
    ): Int {
        val q = size / 8f
        if (q < 5f || x < 0 || y < 0 || x + size > w || y + size > h) return -1000
        val m = max(1f, q * 0.11f)
        val e = q - 1f - m
        var en = 0
        var on = 0

        for (r in 0 until 8) {
            val vy = y + r * q
            val y1 = (vy + m).toInt().coerceIn(0, h - 1)
            val y2 = (vy + e).toInt().coerceIn(0, h - 1)
            val row1 = y1 * w
            val row2 = y2 * w
            for (c in 0 until 8) {
                val vx = x + c * q
                val x1 = (vx + m).toInt().coerceIn(0, w - 1)
                val x2 = (vx + e).toInt().coerceIn(0, w - 1)
                val med = median4Fast(p[row1 + x1], p[row1 + x2], p[row2 + x1], p[row2 + x2])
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

        val matchTol = max(28, min(78, contrast / 2 + 12))
        var matched = 0
        for (r in 0 until 8) {
            for (c in 0 until 8) {
                val target = if ((r + c) and 1 == 0) evenMed else oddMed
                if (diff(sqCol[r * 8 + c], target) <= matchTol) matched++
            }
        }
        if (matched < 42) return -300

        // Penalize candidates shifted by ±1 row/column where the grid continues outside
        var outsidePenalty = 0
        val outTol = max(26, min(64, contrast / 2 + 10))
        val topOutY = (y - q * 0.5f).toInt()
        if (topOutY in 0 until h) {
            var cont = 0
            for (c in 0 until 8) {
                val sx = (x + (c + 0.14f) * q).toInt()
                if (sx in 0 until w) {
                    val expected = if ((c - 1) and 1 == 0) evenMed else oddMed
                    if (diff(p[topOutY * w + sx], expected) <= outTol) cont++
                }
            }
            if (cont >= 5) outsidePenalty += cont * 80
        }
        val botOutY = (y + size + q * 0.5f).toInt()
        if (botOutY in 0 until h) {
            var cont = 0
            for (c in 0 until 8) {
                val sx = (x + (c + 0.14f) * q).toInt()
                if (sx in 0 until w) {
                    val expected = if ((c + 8) and 1 == 0) evenMed else oddMed
                    if (diff(p[botOutY * w + sx], expected) <= outTol) cont++
                }
            }
            if (cont >= 5) outsidePenalty += cont * 80
        }
        val leftOutX = (x - q * 0.5f).toInt()
        if (leftOutX in 0 until w) {
            var cont = 0
            for (r in 0 until 8) {
                val sy = (y + (r + 0.14f) * q).toInt()
                if (sy in 0 until h) {
                    val expected = if ((r - 1) and 1 == 0) evenMed else oddMed
                    if (diff(p[sy * w + leftOutX], expected) <= outTol) cont++
                }
            }
            if (cont >= 5) outsidePenalty += cont * 80
        }
        val rightOutX = (x + size + q * 0.5f).toInt()
        if (rightOutX in 0 until w) {
            var cont = 0
            for (r in 0 until 8) {
                val sy = (y + (r + 0.14f) * q).toInt()
                if (sy in 0 until h) {
                    val expected = if ((r + 8) and 1 == 0) evenMed else oddMed
                    if (diff(p[sy * w + rightOutX], expected) <= outTol) cont++
                }
            }
            if (cont >= 5) outsidePenalty += cont * 80
        }

        return matched * 16 + min(200, contrast) - outsidePenalty
    }

    /** Counts sample points whose color jumps sharply across fractional grid lines. */
    private fun edgesFloat(p: IntArray, w: Int, h: Int, x: Int, y: Int, q: Float, thr: Int): Int {
        if (w <= 0 || h <= 0 || q < 5f) return 0
        val m = max(2f, q / 10f)
        var n = 0
        for (i in 1 until 8) {
            for (j in 0 until 8) {
                for (k in 0 until 2) {
                    val o = j * q + if (k == 0) m else q - 1f - m
                    var vx = (x + i * q).roundToInt()
                    var vy = (y + o).roundToInt()
                    if (vx - 2 >= 0 && vx + 1 < w && vy in 0 until h) {
                        if (diff(p[vy * w + vx - 2], p[vy * w + vx + 1]) > thr) n++
                    }
                    vx = (x + o).roundToInt()
                    vy = (y + i * q).roundToInt()
                    if (vx in 0 until w && vy - 2 >= 0 && vy + 1 < h) {
                        if (diff(p[(vy - 2) * w + vx], p[(vy + 1) * w + vx]) > thr) n++
                    }
                }
            }
        }
        return n
    }

    /** Public integer-q edge counter kept for compatibility. */
    fun edges(p: IntArray, w: Int, x: Int, y: Int, q: Int, thr: Int = 32): Int {
        if (w <= 0 || q < 8) return 0
        return edgesFloat(p, w, p.size / w, x, y, q.toFloat(), thr)
    }

    private fun median4Fast(a: Int, b: Int, c: Int, d: Int): Int {
        val r = median4Chan((a shr 16) and 255, (b shr 16) and 255, (c shr 16) and 255, (d shr 16) and 255)
        val g = median4Chan((a shr 8) and 255, (b shr 8) and 255, (c shr 8) and 255, (d shr 8) and 255)
        val bl = median4Chan(a and 255, b and 255, c and 255, d and 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
    }

    private fun median4Chan(a0: Int, b0: Int, c0: Int, d0: Int): Int {
        var a = a0; var b = b0; var c = c0; var d = d0
        if (a > b) { val t = a; a = b; b = t }
        if (c > d) { val t = c; c = d; d = t }
        if (a > c) { val t = a; a = c; c = t }
        if (b > d) { val t = b; b = d; d = t }
        return (b + c) shr 1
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
        var n = 0
        for (off in BG_OFFSETS) {
            val vx = x + s * off[0]
            val vy = y + s * off[1]
            if (p.hid(vx, vy)) continue
            val c = p.get(vx, vy)
            medR[n] = (c shr 16) and 255
            medG[n] = (c shr 8) and 255
            medB[n] = c and 255
            n++
        }
        if (n == 0) return p.get(x + s * 0.07f, y + s * 0.50f)
        sortPrefix(medR, n)
        sortPrefix(medG, n)
        sortPrefix(medB, n)
        val mid = n / 2
        val r = if (n % 2 == 1) medR[mid] else (medR[mid - 1] + medR[mid]) / 2
        val g = if (n % 2 == 1) medG[mid] else (medG[mid - 1] + medG[mid]) / 2
        val b = if (n % 2 == 1) medB[mid] else (medB[mid - 1] + medB[mid]) / 2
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
                    !p.hid(vx - d, vy) && !p.hid(vx + d, vy) &&
                    !p.hid(vx, vy - d) && !p.hid(vx, vy + d) &&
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
