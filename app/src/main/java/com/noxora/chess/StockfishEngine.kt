package com.noxora.chess

import android.app.ActivityManager
import android.content.Context
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.Writer
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * UCI process controller for the bundled native Stockfish binaries
 * (SF 16 Lite, SF 18 Lite, and SF 19 with custom uploaded NNUE).
 */
class StockfishEngine(private val context: Context) {

    data class ThinkResult(val moves: Array<String>, val percents: IntArray)

    private var process: Process? = null
    private var reader: BufferedReader? = null
    private var writer: Writer? = null

    var runningEngine: Int = -1
        private set

    fun start(engineIdx: Int, base: String) {
        stop()
        runningEngine = engineIdx
        if (engineIdx == 2 && !hasNnue(context)) {
            throw IOException("NNUE belum diunggah")
        }
        val libDir = context.applicationInfo.nativeLibraryDir
        val bin = File(libDir, ChessUtils.ENGINE_BINS[engineIdx])
        val p = ProcessBuilder(bin.absolutePath).redirectErrorStream(true).start()
        process = p
        val r = BufferedReader(InputStreamReader(p.inputStream))
        val w = OutputStreamWriter(p.outputStream)
        reader = r
        writer = w

        send("uci")
        var line: String?
        while (true) {
            line = r.readLine()
            if (line == null || line == "uciok") break
        }
        if (line == null) throw IOException("engine berhenti")

        send("setoption name Threads value ${autoThreads()}")
        send("setoption name Hash value ${autoHashMb(context)}")
        val net = ChessUtils.ENGINE_NETS[engineIdx]
        if (net != null) {
            send("setoption name EvalFileSmall value $libDir/$net")
        } else {
            send("setoption name EvalFile value ${nnueFile(context).absolutePath}")
        }
        send("setoption name UCI_ShowWDL value true")
        send("setoption name MultiPV value 12")
        send("isready")
        while (true) {
            line = r.readLine()
            if (line == null || line == "readyok") break
        }
        if (line == null) throw IOException("engine berhenti")
    }

    @Throws(IOException::class)
    fun send(cmd: String) {
        val w = writer ?: throw IOException("engine tidak aktif")
        w.write(cmd + "\n")
        w.flush()
    }

    @Throws(IOException::class)
    fun newGame() {
        try {
            send("ucinewgame")
        } catch (_: Exception) {
        }
    }

    @Throws(IOException::class)
    fun legalMoves(base: String, history: List<String>): List<String> {
        val r = reader ?: throw IOException("engine tidak aktif")
        send("position $base moves ${history.joinToString(" ")}")
        send("go perft 1")
        val moves = mutableListOf<String>()
        val moveRegex = Regex("^[a-h][1-8][a-h][1-8]q?: \\d+$")
        var line: String?
        while (true) {
            line = r.readLine()
            if (line == null || line.startsWith("Nodes")) break
            if (moveRegex.matches(line)) {
                moves.add(line.substringBefore(':'))
            }
        }
        if (line == null) throw IOException("engine berhenti")
        return moves
    }

    @Throws(IOException::class)
    fun think(base: String, historyMoves: String, ms: Int): ThinkResult {
        val r = reader ?: throw IOException("engine tidak aktif")
        val n = 12
        val winPcts = IntArray(n) { -1 }
        val pvs = arrayOfNulls<String>(n)

        send("setoption name MultiPV value $n")
        send("position $base moves $historyMoves")
        send("go movetime $ms")

        var line: String?
        var cur = 0f
        while (true) {
            line = r.readLine()
            if (line == null || line.startsWith("bestmove")) break
            val t = line.split(" ")
            var at = 1
            var curW = -1
            var i = 0
            while (i + 1 < t.size) {
                when (t[i]) {
                    "multipv" -> at = t[i + 1].toIntOrNull() ?: 1
                    "wdl" -> if (i + 3 < t.size) {
                        val ww = t[i + 1].toIntOrNull() ?: 0
                        val dd = t[i + 2].toIntOrNull() ?: 0
                        curW = max(0, min(100, ((ww + dd * 0.5f) / 10f).roundToInt()))
                    }
                    "cp" -> cur = (t[i + 1].toIntOrNull() ?: 0) / 100f
                    "mate" -> {
                        val k = t[i + 1].toIntOrNull() ?: 0
                        cur = if (k > 0) 100f - k else -100f - k
                        curW = if (k > 0) 100 else 0
                    }
                    "pv" -> {
                        if (at in 1..n) {
                            pvs[at - 1] = t[i + 1]
                            winPcts[at - 1] = if (curW >= 0) {
                                curW
                            } else {
                                val pWin = 100.0 / (1.0 + exp(-cur * 0.37))
                                max(1, min(99, pWin.roundToInt()))
                            }
                        }
                        break
                    }
                }
                i++
            }
        }
        if (line == null) throw IOException("engine berhenti")
        if (line.contains("(none)")) return ThinkResult(emptyArray(), IntArray(0))
        if (pvs[0] == null) {
            val sp = line.split(" ")
            if (sp.size > 1) {
                pvs[0] = sp[1]
                winPcts[0] = 50
            }
        }

        // Select up to 3 best moves from DIFFERENT starting squares (1 arrow per piece)
        val moves = mutableListOf<String>()
        val percents = mutableListOf<Int>()
        val usedFrom = mutableSetOf<String>()
        for (i in 0 until n) {
            if (moves.size >= 3) break
            val mv = pvs[i] ?: continue
            if (mv.length < 4) continue
            val fromSq = mv.substring(0, 2)
            if (!usedFrom.add(fromSq)) continue
            moves.add(mv)
            percents.add(winPcts[i])
        }
        // Fallback if fewer than 3 distinct movable pieces exist
        for (i in 0 until n) {
            if (moves.size >= 3) break
            val mv = pvs[i] ?: continue
            if (mv in moves) continue
            moves.add(mv)
            percents.add(winPcts[i])
        }
        return ThinkResult(moves.toTypedArray(), percents.toIntArray())
    }

    fun stop() {
        try {
            process?.destroy()
        } catch (_: Exception) {
        }
        process = null
        reader = null
        writer = null
    }

    companion object {
        fun nnueFile(c: Context): File = File(c.filesDir, "stockfish.nnue")

        fun hasNnue(c: Context): Boolean {
            val f = nnueFile(c)
            return f.exists() && f.length() > 1024L
        }

        fun autoThreads(): Int =
            max(1, min(4, Runtime.getRuntime().availableProcessors() - 2))

        fun autoHashMb(c: Context): Int = try {
            val am = c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            val mb = mi.totalMem / (1024L * 1024L)
            when {
                mb >= 7000L -> 128
                mb >= 4000L -> 64
                mb >= 2500L -> 32
                else -> 16
            }
        } catch (_: Exception) {
            32
        }
    }
}
