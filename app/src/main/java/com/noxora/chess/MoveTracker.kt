package com.noxora.chess

import java.io.IOException
import kotlin.math.abs
import kotlin.math.min

/**
 * Matches recognized square tokens from OCR/Accessibility text against legal chess moves
 * via beam search and verifies candidate positions against the observed board grid.
 */
object MoveTracker {

    interface Gen {
        @Throws(IOException::class)
        fun legal(h: List<String>): List<String>
        fun board(h: List<String>): CharArray
    }

    private class State(val h: List<String>, val i: Int) {
        var miss = 0
    }

    fun squares(t: List<String>): List<String> {
        val out = mutableListOf<String>()
        for (s in t) {
            if (s.length == 4) {
                out.add(s.substring(0, 2))
                out.add(s.substring(2))
            } else {
                out.add(s)
            }
        }
        return out
    }

    private fun use(m: String, t: List<String>, i: Int, b: CharArray): Int {
        val x = t[i]
        val from = m.substring(0, 2)
        val to = m.substring(2, 4)
        if (x == "O-O") {
            val idx = (m[1] - '1') * 8 + (m[0] - 'a')
            return if (b[idx].uppercaseChar() == 'K' && abs(m[2] - m[0]) == 2) 1 else 0
        }
        if (i + 1 < t.size && x == from && t[i + 1] == to) return 2
        return if (x == to) 1 else 0
    }

    @Throws(IOException::class)
    fun solve(g: Gen, hist: List<String>, t: List<String>, seen: IntArray): List<String>? {
        if (t.isEmpty()) return null
        var win: List<String>? = null
        var top = -100000
        for (skip in 0..min(2, t.size - 1)) {
            var k = hist.size
            while (k >= 0 && k >= hist.size - t.size) {
                var i = skip
                var p = k
                val pre = hist.subList(0, k).toMutableList()
                var b = g.board(pre)
                while (p < hist.size && i < t.size) {
                    val u = use(hist[p], t, i, b)
                    if (u == 0) break
                    i += u
                    pre.add(hist[p++])
                    b = g.board(pre)
                }
                if (p < hist.size) {
                    k--
                    continue
                }
                val overlap = i - skip
                var beam = mutableListOf(State(pre, i))
                val done = mutableListOf<State>()
                for (depth in 0 until 12) {
                    if (beam.isEmpty()) break
                    var next = mutableListOf<State>()
                    for (x in beam) {
                        if (x.i >= t.size) {
                            done.add(x)
                            continue
                        }
                        val cur = g.board(x.h)
                        for (m in g.legal(x.h)) {
                            val u = use(m, t, x.i, cur)
                            if (u > 0) {
                                val n = x.h.toMutableList()
                                n.add(m)
                                next.add(State(n, x.i + u))
                            }
                        }
                    }
                    if (next.size > 48) {
                        for (x in next) {
                            val c = g.board(x.h)
                            x.miss = min(
                                ChessUtils.miss(c, seen, false),
                                ChessUtils.miss(c, seen, true)
                            )
                        }
                        next.sortBy { it.miss }
                        next = next.subList(0, 48).toMutableList()
                    }
                    beam = next
                }
                done.addAll(beam)
                for (x in done) {
                    if (x.i < t.size) continue
                    val cur = g.board(x.h)
                    val miss = min(
                        ChessUtils.miss(cur, seen, false),
                        ChessUtils.miss(cur, seen, true)
                    )
                    if (miss > 2) continue
                    val sc = overlap * 3 - skip * 5 - miss * 20 - (x.h.size - hist.size)
                    if (sc > top) {
                        top = sc
                        win = x.h
                    }
                }
                k--
            }
        }
        return win
    }

    /** Infers board orientation from the last move squares: 0 white bottom, 1 black bottom, -1 uncertain. */
    fun orient(t: List<String>, seen: IntArray): Int {
        if (t.size < 2) return -1
        val a = t[t.size - 2]
        val b = t[t.size - 1]
        if (a.length != 2 || b.length != 2) return -1
        val w = at(seen, a, false) == 0 && at(seen, b, false) > 0
        val k = at(seen, a, true) == 0 && at(seen, b, true) > 0
        return when {
            w == k -> -1
            w -> 0
            else -> 1
        }
    }

    /** Returns color (1 white, 2 black, 0 empty, -1 unknown) at square notation sq. */
    fun at(seen: IntArray, sq: String, fl: Boolean): Int {
        val f = sq[0] - 'a'
        val r = sq[1] - '1'
        return seen[(if (fl) r else 7 - r) * 8 + if (fl) 7 - f else f]
    }
}
