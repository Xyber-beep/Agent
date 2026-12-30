package com.noxora.chess

import kotlin.math.abs

/**
 * Instant pure-Kotlin legal move generator supporting castling, en passant,
 * promotions, and full check/pin legality checks so online board tracking
 * never stalls on Stockfish IPC `go perft 1`.
 */
object ChessRules {

    private const val WK = 1
    private const val WQ = 2
    private const val BK = 4
    private const val BQ = 8

    private val KNIGHT_D = arrayOf(
        intArrayOf(1, 2), intArrayOf(2, 1), intArrayOf(2, -1), intArrayOf(1, -2),
        intArrayOf(-1, -2), intArrayOf(-2, -1), intArrayOf(-2, 1), intArrayOf(-1, 2)
    )
    private val BISHOP_D = arrayOf(
        intArrayOf(1, 1), intArrayOf(-1, 1), intArrayOf(1, -1), intArrayOf(-1, -1)
    )
    private val ROOK_D = arrayOf(
        intArrayOf(1, 0), intArrayOf(-1, 0), intArrayOf(0, 1), intArrayOf(0, -1)
    )
    private val KING_D = arrayOf(
        intArrayOf(1, 0), intArrayOf(1, 1), intArrayOf(0, 1), intArrayOf(-1, 1),
        intArrayOf(-1, 0), intArrayOf(-1, -1), intArrayOf(0, -1), intArrayOf(1, -1)
    )
    private val PROMOS = charArrayOf('q', 'r', 'b', 'n')

    data class Position(
        val board: CharArray,
        val whiteToMove: Boolean,
        val castling: Int,
        val epSquare: Int // -1 or 0..63
    ) {
        fun apply(uci: String): Position {
            if (uci.length < 4) return this
            val f = sqIndex(uci[0], uci[1])
            val t = sqIndex(uci[2], uci[3])
            if (f !in 0..63 || t !in 0..63) return this
            val nb = board.clone()
            var p = nb[f]
            if (p == '0') return this

            val isWhite = p.isUpperCase()
            var nextCastling = castling
            var nextEp = -1

            // En passant capture
            if ((p == 'P' || p == 'p') && f % 8 != t % 8 && nb[t] == '0') {
                nb[(f / 8) * 8 + (t % 8)] = '0'
            }

            // Double pawn push sets en passant square
            if (p == 'P' && t - f == 16) nextEp = f + 8
            else if (p == 'p' && f - t == 16) nextEp = f - 8

            // Castling rook shift
            if ((p == 'K' || p == 'k') && abs(t - f) == 2) {
                val rf = if (t > f) f + 3 else f - 4
                val rt = (f + t) / 2
                if (rf in 0..63 && rt in 0..63) {
                    nb[rt] = nb[rf]
                    nb[rf] = '0'
                }
            }

            // Promotion
            if (uci.length > 4) {
                val pr = uci[4].lowercaseChar()
                if (pr in PROMOS) {
                    p = if (isWhite) pr.uppercaseChar() else pr
                }
            }

            nb[t] = p
            nb[f] = '0'

            // Update castling rights on king/rook move or rook capture
            if (f == 4 || t == 4) nextCastling = nextCastling and (WK or WQ).inv()
            if (f == 60 || t == 60) nextCastling = nextCastling and (BK or BQ).inv()
            if (f == 7 || t == 7) nextCastling = nextCastling and WK.inv()
            if (f == 0 || t == 0) nextCastling = nextCastling and WQ.inv()
            if (f == 63 || t == 63) nextCastling = nextCastling and BK.inv()
            if (f == 56 || t == 56) nextCastling = nextCastling and BQ.inv()

            return Position(nb, !whiteToMove, nextCastling, nextEp)
        }

        fun legalMoves(): List<String> {
            val out = ArrayList<String>(40)
            val w = whiteToMove
            for (sq in 0 until 64) {
                val p = board[sq]
                if (p == '0' || p.isUpperCase() != w) continue
                val f = sq % 8
                val r = sq / 8
                when (p.uppercaseChar()) {
                    'P' -> genPawn(sq, f, r, w, out)
                    'N' -> {
                        for (d in KNIGHT_D) {
                            val nf = f + d[0]
                            val nr = r + d[1]
                            if (nf !in 0..7 || nr !in 0..7) continue
                            val to = nr * 8 + nf
                            val dst = board[to]
                            if (dst == '0' || dst.isUpperCase() != w) {
                                tryAdd(sq, to, 0.toChar(), out)
                            }
                        }
                    }
                    'B' -> genSlide(sq, f, r, w, BISHOP_D, out)
                    'R' -> genSlide(sq, f, r, w, ROOK_D, out)
                    'Q' -> {
                        genSlide(sq, f, r, w, BISHOP_D, out)
                        genSlide(sq, f, r, w, ROOK_D, out)
                    }
                    'K' -> {
                        for (d in KING_D) {
                            val nf = f + d[0]
                            val nr = r + d[1]
                            if (nf !in 0..7 || nr !in 0..7) continue
                            val to = nr * 8 + nf
                            val dst = board[to]
                            if (dst == '0' || dst.isUpperCase() != w) {
                                tryAdd(sq, to, 0.toChar(), out)
                            }
                        }
                        genCastling(w, out)
                    }
                }
            }
            return out
        }

        private fun genPawn(sq: Int, f: Int, r: Int, w: Boolean, out: MutableList<String>) {
            val dir = if (w) 1 else -1
            val nr = r + dir
            if (nr !in 0..7) return
            val startRank = if (w) 1 else 6
            val promoRank = if (w) 7 else 0

            // Forward 1
            val one = nr * 8 + f
            if (board[one] == '0') {
                if (nr == promoRank) {
                    for (pr in PROMOS) tryAdd(sq, one, pr, out)
                } else {
                    tryAdd(sq, one, 0.toChar(), out)
                    // Forward 2
                    if (r == startRank) {
                        val two = (r + dir * 2) * 8 + f
                        if (board[two] == '0') tryAdd(sq, two, 0.toChar(), out)
                    }
                }
            }

            // Captures & en passant
            for (df in intArrayOf(-1, 1)) {
                val nf = f + df
                if (nf !in 0..7) continue
                val to = nr * 8 + nf
                val dst = board[to]
                val isCap = dst != '0' && dst.isUpperCase() != w
                val isEp = to == epSquare
                if (isCap || isEp) {
                    if (nr == promoRank) {
                        for (pr in PROMOS) tryAdd(sq, to, pr, out)
                    } else {
                        tryAdd(sq, to, 0.toChar(), out)
                    }
                }
            }
        }

        private fun genSlide(
            sq: Int,
            f: Int,
            r: Int,
            w: Boolean,
            dirs: Array<IntArray>,
            out: MutableList<String>
        ) {
            for (d in dirs) {
                var nf = f + d[0]
                var nr = r + d[1]
                while (nf in 0..7 && nr in 0..7) {
                    val to = nr * 8 + nf
                    val dst = board[to]
                    if (dst == '0') {
                        tryAdd(sq, to, 0.toChar(), out)
                    } else {
                        if (dst.isUpperCase() != w) tryAdd(sq, to, 0.toChar(), out)
                        break
                    }
                    nf += d[0]
                    nr += d[1]
                }
            }
        }

        private fun genCastling(w: Boolean, out: MutableList<String>) {
            val rankBase = if (w) 0 else 56
            val kingSq = rankBase + 4
            if (board[kingSq] != (if (w) 'K' else 'k')) return
            if (isAttacked(board, kingSq, !w)) return

            val ks = if (w) WK else BK
            if ((castling and ks) != 0 &&
                board[rankBase + 7] == (if (w) 'R' else 'r') &&
                board[rankBase + 5] == '0' &&
                board[rankBase + 6] == '0' &&
                !isAttacked(board, rankBase + 5, !w) &&
                !isAttacked(board, rankBase + 6, !w)
            ) {
                out.add(toUci(kingSq, rankBase + 6, 0.toChar()))
            }

            val qs = if (w) WQ else BQ
            if ((castling and qs) != 0 &&
                board[rankBase] == (if (w) 'R' else 'r') &&
                board[rankBase + 1] == '0' &&
                board[rankBase + 2] == '0' &&
                board[rankBase + 3] == '0' &&
                !isAttacked(board, rankBase + 3, !w) &&
                !isAttacked(board, rankBase + 2, !w)
            ) {
                out.add(toUci(kingSq, rankBase + 2, 0.toChar()))
            }
        }

        private fun tryAdd(from: Int, to: Int, promo: Char, out: MutableList<String>) {
            val p = board[from]
            val nb = board.clone()
            if ((p == 'P' || p == 'p') && from % 8 != to % 8 && nb[to] == '0') {
                nb[(from / 8) * 8 + (to % 8)] = '0'
            }
            nb[to] = if (promo.code != 0) {
                if (whiteToMove) promo.uppercaseChar() else promo
            } else {
                p
            }
            nb[from] = '0'
            if (!inCheck(nb, whiteToMove)) {
                out.add(toUci(from, to, promo))
            }
        }
    }

    fun fromBase(base: String?, baseW: Boolean): Position {
        if (base.isNullOrEmpty() || base == "startpos") {
            return Position(
                board = ChessUtils.startBoard(),
                whiteToMove = true,
                castling = WK or WQ or BK or BQ,
                epSquare = -1
            )
        }
        return try {
            val fenStr = if (base.startsWith("fen ")) base.substring(4) else base
            val parts = fenStr.trim().split(Regex("\\s+"))
            val b = CharArray(64) { '0' }
            val rows = parts[0].split("/")
            for (i in 0 until 8) {
                var f = 0
                for (c in rows[i]) {
                    if (c in '1'..'8') f += c - '0'
                    else if (f < 8) b[(7 - i) * 8 + f++] = c
                }
            }
            val w = if (parts.size > 1) parts[1] == "w" else baseW
            var cr = 0
            if (parts.size > 2) {
                val cs = parts[2]
                if ('K' in cs) cr = cr or WK
                if ('Q' in cs) cr = cr or WQ
                if ('k' in cs) cr = cr or BK
                if ('q' in cs) cr = cr or BQ
            }
            val ep = if (parts.size > 3 && parts[3].length == 2 && parts[3][0] in 'a'..'h' && parts[3][1] in '1'..'8') {
                sqIndex(parts[3][0], parts[3][1])
            } else -1
            Position(b, w, cr, ep)
        } catch (_: Exception) {
            Position(ChessUtils.startBoard(), baseW, 0, -1)
        }
    }

    fun legalMovesFrom(base: String, baseW: Boolean, history: List<String>): List<String> {
        var pos = fromBase(base, baseW)
        for (m in history) pos = pos.apply(m)
        return pos.legalMoves()
    }

    fun inCheck(b: CharArray, white: Boolean): Boolean {
        val target = if (white) 'K' else 'k'
        var kSq = -1
        for (i in 0 until 64) {
            if (b[i] == target) {
                kSq = i
                break
            }
        }
        return kSq >= 0 && isAttacked(b, kSq, !white)
    }

    fun isAttacked(b: CharArray, sq: Int, byWhite: Boolean): Boolean {
        val f = sq % 8
        val r = sq / 8

        // Pawns
        val pawnRank = if (byWhite) r - 1 else r + 1
        val enemyPawn = if (byWhite) 'P' else 'p'
        if (pawnRank in 0..7) {
            if (f > 0 && b[pawnRank * 8 + f - 1] == enemyPawn) return true
            if (f < 7 && b[pawnRank * 8 + f + 1] == enemyPawn) return true
        }

        // Knights
        val enemyKnight = if (byWhite) 'N' else 'n'
        for (d in KNIGHT_D) {
            val nf = f + d[0]
            val nr = r + d[1]
            if (nf in 0..7 && nr in 0..7 && b[nr * 8 + nf] == enemyKnight) return true
        }

        // King
        val enemyKing = if (byWhite) 'K' else 'k'
        for (d in KING_D) {
            val nf = f + d[0]
            val nr = r + d[1]
            if (nf in 0..7 && nr in 0..7 && b[nr * 8 + nf] == enemyKing) return true
        }

        // Sliding pieces (diagonal: B/Q, straight: R/Q)
        val enemyBishop = if (byWhite) 'B' else 'b'
        val enemyRook = if (byWhite) 'R' else 'r'
        val enemyQueen = if (byWhite) 'Q' else 'q'
        for (i in 0 until 8) {
            val d = KING_D[i]
            val isDiag = i % 2 == 1
            var nf = f + d[0]
            var nr = r + d[1]
            while (nf in 0..7 && nr in 0..7) {
                val c = b[nr * 8 + nf]
                if (c != '0') {
                    if (c == enemyQueen || c == (if (isDiag) enemyBishop else enemyRook)) return true
                    break
                }
                nf += d[0]
                nr += d[1]
            }
        }
        return false
    }

    private fun sqIndex(file: Char, rank: Char): Int = (rank - '1') * 8 + (file - 'a')

    private fun toUci(from: Int, to: Int, promo: Char): String {
        val f1 = ('a' + (from % 8))
        val r1 = ('1' + (from / 8))
        val f2 = ('a' + (to % 8))
        val r2 = ('1' + (to / 8))
        return if (promo.code != 0) "$f1$r1$f2$r2$promo" else "$f1$r1$f2$r2"
    }
}
