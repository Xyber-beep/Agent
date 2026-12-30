package com.noxora.chess

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Specialized template-based OCR for chess move notation:
 * matches coordinate pairs (a-h + 1-8) and castling (O-O), ignoring piece icons.
 */
object ChessOcr {
    const val SET = "abcdefgh12345678O"

    class Template(val c: Char, val v: FloatArray, val r: Float)

    private class Comp {
        var x0 = 0
        var y0 = 0
        var x1 = 0
        var y1 = 0
        var v = FloatArray(0)
        var r = 0f
        fun h(): Int = y1 - y0
        fun w(): Int = x1 - x0
    }

    private fun norm(a: FloatArray, w: Int, h: Int): FloatArray {
        val o = FloatArray(384)
        for (y in 0 until 24) {
            for (x in 0 until 16) {
                var s = 0f
                for (j in 0 until 4) {
                    for (i in 0 until 4) {
                        val vx = min(w - 1, ((x + (i + 0.5f) / 4f) * w / 16f).toInt())
                        val vy = min(h - 1, ((y + (j + 0.5f) / 4f) * h / 24f).toInt())
                        s += a[vy * w + vx]
                    }
                }
                o[y * 16 + x] = s / 16f
            }
        }
        return o
    }

    fun template(c: Char, px: IntArray, w: Int, h: Int): Template? {
        var x0 = w
        var y0 = h
        var x1 = 0
        var y1 = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                if ((px[y * w + x] ushr 24) > 100) {
                    x0 = min(x0, x)
                    y0 = min(y0, y)
                    x1 = max(x1, x + 1)
                    y1 = max(y1, y + 1)
                }
            }
        }
        if (x1 <= x0) return null
        val tw = x1 - x0
        val th = y1 - y0
        val a = FloatArray(tw * th)
        for (y in 0 until th) {
            for (x in 0 until tw) {
                a[y * tw + x] = (px[(y + y0) * w + x + x0] ushr 24) / 255f
            }
        }
        return Template(c, norm(a, tw, th), tw / th.toFloat())
    }

    private fun best(c: Comp, tp: List<Template>, ok: String): FloatArray {
        var b = 9f
        var ch = 0.toChar()
        for (t in tp) {
            if (ok.indexOf(t.c) < 0) continue
            var d = 0f
            for (i in 0 until 384) d += abs(c.v[i] - t.v[i])
            d = d / 384f + 0.24f * abs(c.r - t.r)
            if (d < b) {
                b = d
                ch = t.c
            }
        }
        return floatArrayOf(b, ch.code.toFloat())
    }

    fun read(p: IntArray, w: Int, h: Int, skip: List<IntArray>, tp: List<Template>): List<String> {
        val g = IntArray(w * h)
        for (i in g.indices) {
            val c = p[i]
            g[i] = (((c shr 16) and 255) * 3 + ((c shr 8) and 255) * 6 + (c and 255)) / 10
        }
        val tile = 32
        val gw = (w + tile - 1) / tile
        val gh = (h + tile - 1) / tile
        val bg = IntArray(gw * gh)
        val mx = IntArray(gw * gh)
        val hist = IntArray(64)

        for (ty in 0 until gh) {
            for (tx in 0 until gw) {
                hist.fill(0)
                var y = ty * tile
                while (y < min(h, ty * tile + tile)) {
                    var x = tx * tile
                    while (x < min(w, tx * tile + tile)) {
                        hist[g[y * w + x] / 4]++
                        x += 2
                    }
                    y += 2
                }
                var m = 0
                for (i in 1 until 64) if (hist[i] > hist[m]) m = i
                bg[ty * gw + tx] = m * 4 + 2
            }
        }

        for (y in 0 until h) {
            for (x in 0 until w) {
                val t = y / tile * gw + x / tile
                val d = abs(g[y * w + x] - bg[t])
                g[y * w + x] = d
                if (d > mx[t]) mx[t] = d
            }
        }

        for (r in skip) {
            for (y in max(0, r[1]) until min(h, r[3])) {
                for (x in max(0, r[0]) until min(w, r[2])) {
                    g[y * w + x] = 0
                }
            }
        }

        val n = FloatArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val tx = x / tile
                val ty = y / tile
                var m = 36
                for (j in max(0, ty - 1)..min(gh - 1, ty + 1)) {
                    for (i in max(0, tx - 2)..min(gw - 1, tx + 2)) {
                        m = max(m, mx[j * gw + i])
                    }
                }
                n[y * w + x] = g[y * w + x] / m.toFloat()
            }
        }

        val pos = mutableListOf<IntArray>()
        val txt = mutableListOf<String>()
        for (th in floatArrayOf(0.55f, 0.65f, 0.45f, 0.60f, 0.50f, 0.72f, 0.36f)) {
            pass(n, w, h, th, tp, pos, txt)
        }
        return order(pos, txt)
    }

    private fun add(pos: MutableList<IntArray>, txt: MutableList<String>, e: IntArray, s: String) {
        for (i in pos.indices) {
            val o = pos[i]
            if (abs(o[0] - e[0]) < e[3] * 0.65f &&
                e[1] < o[2] - e[3] * 0.2f &&
                o[1] < e[2] - e[3] * 0.2f
            ) {
                if (e[4] < o[4]) {
                    pos[i] = e
                    txt[i] = s
                }
                return
            }
        }
        pos.add(e)
        txt.add(s)
    }

    private fun pass(
        n: FloatArray,
        w: Int,
        h: Int,
        th: Float,
        tp: List<Template>,
        pos: MutableList<IntArray>,
        txt: MutableList<String>
    ) {
        val seen = BooleanArray(w * h)
        val st = IntArray(w * h)
        val cs = mutableListOf<Comp>()
        val maxH = max(60, w / 10)

        for (s in 0 until w * h) {
            if (seen[s] || n[s] <= th) continue
            var top = 0
            var cnt = 0
            st[top++] = s
            seen[s] = true
            val c = Comp().apply { x0 = w; y0 = h }
            while (cnt < top) {
                val i = st[cnt++]
                val x = i % w
                val y = i / w
                c.x0 = min(c.x0, x)
                c.x1 = max(c.x1, x + 1)
                c.y0 = min(c.y0, y)
                c.y1 = max(c.y1, y + 1)
                for (dy in -1..1) {
                    for (dx in -1..1) {
                        val vx = x + dx
                        val vy = y + dy
                        if (vx < 0 || vy < 0 || vx >= w || vy >= h) continue
                        val k = vy * w + vx
                        if (!seen[k] && n[k] > th) {
                            seen[k] = true
                            st[top++] = k
                        }
                    }
                }
            }
            if (c.h() < 7 || c.h() > maxH || c.w() > c.h() * 1.6f || c.w() < 2) continue
            val a = FloatArray(c.w() * c.h())
            var hi = th
            for (i in 0 until cnt) hi = max(hi, n[st[i]])
            for (i in 0 until cnt) {
                val x = st[i] % w - c.x0
                val y = st[i] / w - c.y0
                a[y * c.w() + x] = min(1f, n[st[i]] / (hi * 0.9f))
            }
            c.v = norm(a, c.w(), c.h())
            c.r = c.w() / c.h().toFloat()
            cs.add(c)
        }

        cs.sortBy { it.x0 }
        for (i in cs.indices) {
            val a = cs[i]
            val f = best(a, tp, "abcdefgh")
            val o = best(a, tp, "O")
            for (j in i + 1 until cs.size) {
                val b = cs[j]
                val gap = b.x0 - a.x1
                if (gap > a.h() * 1.4f) break
                if (min(a.y1, b.y1) - max(a.y0, b.y0) < 0.55f * min(a.h(), b.h()) ||
                    b.h() < a.h() * 0.55f || b.h() > a.h() * 1.55f
                ) continue

                if (gap <= a.h() * 0.52f && f[0] < 0.31f) {
                    val d = best(b, tp, "12345678")
                    if (d[0] < 0.31f) {
                        add(
                            pos, txt,
                            intArrayOf((a.y0 + a.y1) / 2, a.x0, b.x1, b.h(), ((f[0] + d[0]) * 1000).toInt()),
                            "${f[1].toInt().toChar()}${d[1].toInt().toChar()}"
                        )
                        break
                    }
                }
                if (gap > a.h() * 0.2f && o[0] < 0.24f && best(b, tp, "O")[0] < 0.24f &&
                    a.h() > 10 && dash(n, w, th, a, b)
                ) {
                    add(pos, txt, intArrayOf((a.y0 + a.y1) / 2, a.x0, b.x1, a.h(), 200), "O-O")
                    break
                }
            }
        }
    }

    private fun dash(n: FloatArray, w: Int, th: Float, a: Comp, b: Comp): Boolean {
        if (b.x0 - a.x1 < 3 || b.h() > a.h() * 1.25f || b.h() < a.h() * 0.75f) return false
        var mid = 0
        var edge = 0
        val all = b.x0 - a.x1
        for (x in a.x1 until b.x0) {
            var m = false
            for (y in (a.y0 + a.h() * 3 / 10) until (a.y0 + a.h() * 7 / 10)) {
                if (n[y * w + x] > th) m = true
            }
            if (m) mid++
            if (n[(a.y0 + 1) * w + x] > th || n[(a.y1 - 2) * w + x] > th) edge++
        }
        return mid > all * 0.3f && edge < all * 0.12f
    }

    private fun order(pos: List<IntArray>, txt: List<String>): List<String> {
        val ix = Array(txt.size) { it }
        ix.sortBy { pos[it][0] }
        var out = listOf<String>()
        var top = 0
        var sum = 0
        var lastY = -9999
        var blk = mutableListOf<String>()
        var i = 0
        while (i < ix.size) {
            var j = i + 1
            while (j < ix.size && pos[ix[j]][0] - pos[ix[j - 1]][0] < pos[ix[j]][3] * 0.65f) j++
            ix.sortWith(compareBy { pos[it][1] }, i, j)
            val line = mutableListOf<String>()
            var sc = 0
            var k = i
            while (k < j) {
                var s = txt[ix[k]]
                if (k + 1 < j && s.length == 2 && txt[ix[k + 1]].length == 2 &&
                    pos[ix[k + 1]][1] - pos[ix[k]][2] < pos[ix[k]][3] * 0.95f
                ) {
                    s += txt[ix[++k]]
                }
                line.add(s)
                sc += if (s == "O-O") 2 else s.length
                k++
            }
            if (sc > 0) {
                val y = pos[ix[i]][0]
                if (y - lastY > pos[ix[i]][3] * 3.5f) {
                    blk = mutableListOf()
                    sum = 0
                }
                blk.addAll(line)
                sum += sc
                lastY = y
                if (sum >= top) {
                    top = sum
                    out = blk
                }
            }
            i = j
        }
        return out
    }
}
