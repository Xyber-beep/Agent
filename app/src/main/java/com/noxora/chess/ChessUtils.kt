package com.noxora.chess

import kotlin.math.abs

object ChessUtils {
    val ENGINE_NAMES = arrayOf("SF 16 Lite", "SF 18 Lite", "SF 19")
    val ENGINE_BINS = arrayOf("libsf16.so", "libsf18.so", "libstockfish.so")
    val ENGINE_NETS = arrayOf<String?>("libnet16.so", "libnet18.so", null)

    val SPEED_MODES = arrayOf("Turbo", "Super", "Cepat", "Santai", "High", "Max")
    val SPEED_DESC = arrayOf(
        "30 ms • instan",
        "100 ms • sangat cepat",
        "500 ms • seimbang",
        "1,5 detik • dalam",
        "3 detik • kuat",
        "6 detik • maksimal"
    )
    val SPEED_TIME_MS = intArrayOf(30, 100, 500, 1500, 3000, 6000)

    val SIDE_LABELS = arrayOf("Sisi: Auto", "Sisi: Putih", "Sisi: Hitam")

    fun startBoard(): CharArray =
        ("RNBQKBNRPPPPPPPP" + "00000000000000000000000000000000" + "pppppppprnbqkbnr").toCharArray()

    fun rootBoard(base: String?): CharArray {
        if (base.isNullOrEmpty() || base == "startpos") return startBoard()
        val b = CharArray(64) { '0' }
        return try {
            val rows = base.substring(4).split(" ")[0].split("/")
            for (i in 0 until 8) {
                var f = 0
                for (c in rows[i]) {
                    if (c <= '8') f += c - '0'
                    else b[(7 - i) * 8 + f++] = c
                }
            }
            b
        } catch (_: Exception) {
            startBoard()
        }
    }

    fun applyMove(a: CharArray, m: String, handlePromotion: Boolean = true): CharArray {
        val b = a.clone()
        val f = (m[1] - '1') * 8 + (m[0] - 'a')
        val t = (m[3] - '1') * 8 + (m[2] - 'a')
        var p = b[f]
        if ((p == 'P' || p == 'p') && f % 8 != t % 8 && b[t] == '0') {
            b[f / 8 * 8 + t % 8] = '0'
        }
        if ((p == 'K' || p == 'k') && abs(t - f) == 2) {
            val rf = if (t > f) f + 3 else f - 4
            val rt = (f + t) / 2
            b[rt] = b[rf]
            b[rf] = '0'
        }
        if (handlePromotion && m.length > 4) {
            val pr = m[4]
            p = if (p.isUpperCase()) pr.uppercaseChar() else pr.lowercaseChar()
        }
        b[t] = p
        b[f] = '0'
        return b
    }

    fun miss(b: CharArray, seen: IntArray, fl: Boolean): Int {
        var n = 0
        for (i in 0 until 64) {
            val f = i % 8
            val r = i / 8
            val v = seen[(if (fl) r else 7 - r) * 8 + if (fl) 7 - f else f]
            val expected = when {
                b[i] == '0' -> 0
                b[i].isUpperCase() -> 1
                else -> 2
            }
            if (v >= 0 && v != expected) n++
        }
        return n
    }

    fun pieceGlyph(ch: Char): String = when (ch.uppercaseChar()) {
        'K' -> "\u265A"
        'Q' -> "\u265B"
        'R' -> "\u265C"
        'B' -> "\u265D"
        'N' -> "\u265E"
        'P' -> "\u265F"
        else -> ""
    }
}
