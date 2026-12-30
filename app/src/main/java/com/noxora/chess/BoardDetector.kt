package com.noxora.chess

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Automatic 8x8 chessboard detector, square occupancy/color classifier,
 * 24x24 piece silhouette matcher, and FEN/check validator.
 */
object BoardDetector {

    interface Px {
        fun get(x: Float, y: Float): Int
        fun hid(x: Float, y: Float): Boolean
    }

    /** Returns {x, y, boardSize} or null if no 8x8 board is detected. */
    fun find(p: IntArray, w: Int, h: Int): IntArray? {
        val step = max(3, w / 180)
        val qs = max(1, w / 600)
        var best = 0
        var bx = 0
        var by = 0
        var bq = 0
        val tmp = IntArray(256)

        var q = w / 8
        while (q >= w / 11) {
            val s = q * 8
            var x = 0
            while (x <= w - s) {
                var y = 0
                while (y <= h - s) {
                    if (quick(p, w, x, y, q)) {
                        val v = score(p, w, x, y, q, 0.08f, tmp)
                        if (v > best) {
                            best = v
                            bx = x
                            by = y
                            bq = q
                        }
                    }
                    y += step
                }
                x += step
            }
            q -= qs
        }
        if (best < 400) return null

        // Refine per pixel and average all top-scoring candidates
        var top = 0
        var n = 0
        var sx = 0L
        var sy = 0L
        var sq = 0L
        for (rq in (bq - 5)..(bq + 5)) {
            for (rx in (bx - 2 * step - 6)..(bx + 2 * step + 6)) {
                for (ry in (by - 2 * step - 6)..(by + 2 * step + 6)) {
                    if (rq < 8 || rx < 0 || ry < 0 || rx + rq * 8 > w || ry + rq * 8 > h) continue
                    val v = edges(p, w, rx, ry, rq)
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
        if (n == 0) return null
        val finalQ = (sq / n.toDouble()).roundToInt()
        return intArrayOf(
            (sx / n.toDouble()).roundToInt(),
            (sy / n.toDouble()).roundToInt(),
            finalQ * 8
        )
    }

    /** Counts sample points whose color jumps sharply across grid lines. */
    fun edges(p: IntArray, w: Int, x: Int, y: Int, q: Int): Int {
        val m = max(2, q / 12)
        var n = 0
        for (i in 1 until 8) {
            for (j in 0 until 8) {
                for (k in 0 until 2) {
                    val o = j * q + if (k == 0) m else q - 1 - m
                    var vx = x + i * q
                    var vy = y + o
                    if (diff(p[vy * w + vx - 2], p[vy * w + vx + 1]) > 40) n++
                    vx = x + o
                    vy = y + i * q
                    if (diff(p[(vy - 2) * w + vx], p[(vy + 1) * w + vx]) > 40) n++
                }
            }
        }
        return n
    }

    private fun quick(p: IntArray, w: Int, x: Int, y: Int, q: Int): Boolean {
        val m = max(1, q / 12)
        var ok = 0
        for (i in 0 until 7) {
            val a = p[(y + i * q + m) * w + x + i * q + m]
            val b = p[(y + i * q + m) * w + x + (i + 1) * q + m]
            val c = p[(y + (i + 1) * q + m) * w + x + (i + 1) * q + m]
            if (diff(a, b) > 40 && diff(a, c) < 40) ok++
        }
        return ok >= 5
    }

    private fun score(p: IntArray, w: Int, x: Int, y: Int, q: Int, mf: Float, t: IntArray): Int {
        val m = max(1, (q * mf).toInt())
        val e = q - 1 - m
        var v = 0
        for (r in 0 until 8) {
            for (c in 0 until 8) {
                val vx = x + c * q
                val vy = y + r * q
                val n = (r * 8 + c) * 4
                t[n] = p[(vy + m) * w + vx + m]
                t[n + 1] = p[(vy + m) * w + vx + e]
                t[n + 2] = p[(vy + e) * w + vx + m]
                t[n + 3] = p[(vy + e) * w + vx + e]
                if (diff(t[n], t[n + 1]) < 30) v++
                if (diff(t[n + 2], t[n + 3]) < 30) v++
                if (diff(t[n], t[n + 2]) < 30) v++
                if (diff(t[n + 1], t[n + 3]) < 30) v++
            }
        }
        for (r in 0 until 8) {
            for (c in 0 until 8) {
                val n = (r * 8 + c) * 4
                if (c < 7) {
                    if (diff(t[n + 1], t[n + 4]) > 30) v++
                    if (diff(t[n + 3], t[n + 6]) > 30) v++
                }
                if (r < 7) {
                    if (diff(t[n + 2], t[n + 32]) > 30) v++
                    if (diff(t[n + 3], t[n + 33]) > 30) v++
                }
            }
        }
        return v
    }

    /** Square occupancy: -1 unknown/hidden, 0 empty, 1 white, 2 black. */
    fun cell(p: Px, x: Float, y: Float, s: Float, bg: Int): Int {
        var n = 0
        var ok = 0
        for (u in 0 until 10) {
            for (v in 0 until 10) {
                val vx = x + s * (0.22f + u * 0.0617f)
                val vy = y + s * (0.22f + v * 0.0617f)
                if (p.hid(vx, vy)) continue
                ok++
                if (diff(p.get(vx, vy), bg) >= 45) n++
            }
        }
        if (ok < 20) return -1
        if (n < 24 * ok / 256) return 0

        var white = 0
        var dark = 0
        var all = 0
        val d = max(1, (s / 41f).roundToInt())
        for (u in 0 until 20) {
            for (v in 0 until 20) {
                val vx = x + s * (0.2f + u * 0.0316f)
                val vy = y + s * (0.2f + v * 0.0316f)
                if (p.hid(vx, vy)) continue
                all++
                val c = p.get(vx, vy)
                if (light(c)) white++
                if (dim(c) && diff(c, bg) >= 45 &&
                    dim(p.get(vx - d, vy)) && dim(p.get(vx + d, vy)) &&
                    dim(p.get(vx, vy - d)) && dim(p.get(vx, vy + d))
                ) {
                    dark++
                }
            }
        }
        if (white < all * 0.03f && dark < all * 0.03f && !solid(p, x, y, s)) return 0
        return if (white - 3 * dark > -0.085f * all) 1 else 2
    }

    private fun solid(p: Px, x: Float, y: Float, s: Float): Boolean {
        var k = 0
        var all = 0
        for (u in 0 until 20) {
            for (v in 0 until 20) {
                val vx = x + s * (0.2f + u * 0.0316f)
                val vy = y + s * (0.2f + v * 0.0316f)
                if (p.hid(vx, vy)) continue
                all++
                val c = p.get(vx, vy)
                if (light(c) || dim(c)) k++
            }
        }
        return k >= all * 0.05f
    }

    private fun light(c: Int): Boolean {
        val r = (c shr 16) and 255
        val g = (c shr 8) and 255
        val b = c and 255
        val mn = min(r, min(g, b))
        val mx = max(r, max(g, b))
        return mn > 215 && mx - mn < 30
    }

    private fun dim(c: Int): Boolean =
        max((c shr 16) and 255, max((c shr 8) and 255, c and 255)) < 95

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
                val lum = ((c shr 16) and 255) + ((c shr 8) and 255) + (c and 255)
                a[v * 24 + u] = when {
                    diff(c, bg) < 45 -> 0
                    lum > 360 -> 1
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
        return if (k < 0 || best > 0.22f || next - best < 0.015f) '?' else all[k]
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
        if (whiteKings != 1 || blackKings != 1 || check(b, !white)) return null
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

    private fun check(b: CharArray, w: Boolean): Boolean {
        val target = if (w) 'K' else 'k'
        var s = 0
        while (s < 64 && b[s] != target) s++
        if (s == 64) return false
        val f = s % 8
        val r = s / 8
        val dirs = arrayOf(
            intArrayOf(1, 0), intArrayOf(1, 1), intArrayOf(0, 1), intArrayOf(-1, 1),
            intArrayOf(-1, 0), intArrayOf(-1, -1), intArrayOf(0, -1), intArrayOf(1, -1)
        )
        val knights = arrayOf(
            intArrayOf(1, 2), intArrayOf(2, 1), intArrayOf(2, -1), intArrayOf(1, -2),
            intArrayOf(-1, -2), intArrayOf(-2, -1), intArrayOf(-2, 1), intArrayOf(-1, 2)
        )
        for (i in 0 until 8) {
            if (at(b, f + knights[i][0], r + knights[i][1]) == if (w) 'n' else 'N') return true
            for (d in 1 until 8) {
                val c = at(b, f + dirs[i][0] * d, r + dirs[i][1] * d)
                if (c.code == 0) break
                if (c == '0') continue
                if (c.isUpperCase() != w) {
                    val u = c.uppercaseChar()
                    if (u == 'Q' || u == (if (i % 2 == 1) 'B' else 'R') ||
                        (d == 1 && u == 'K') ||
                        (d == 1 && u == 'P' && i % 2 == 1 && dirs[i][1] == if (w) 1 else -1)
                    ) {
                        return true
                    }
                }
                break
            }
        }
        return false
    }

    private fun at(b: CharArray, f: Int, r: Int): Char =
        if (f !in 0..7 || r !in 0..7) 0.toChar() else b[r * 8 + f]
}
