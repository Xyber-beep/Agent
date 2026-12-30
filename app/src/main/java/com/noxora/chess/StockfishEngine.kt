package com.noxora.chess

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.Writer
import java.util.ArrayDeque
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
    private val lastLines = ArrayDeque<String>(8)

    var runningEngine: Int = -1
        private set

    private fun recordLine(line: String) {
        if (lastLines.size >= 8) lastLines.removeFirst()
        lastLines.addLast(line)
    }

    private fun lastDiagnostic(): String {
        val err = lastLines.lastOrNull { it.contains("ERROR", ignoreCase = true) || it.contains("fail", ignoreCase = true) }
        val msg = err ?: lastLines.lastOrNull() ?: "engine berhenti"
        return msg.removePrefix("info string ").trim().take(80)
    }

    fun start(engineIdx: Int, base: String) {
        stop()
        runningEngine = engineIdx
        lastLines.clear()
        if (engineIdx == 2 && !hasNnue(context)) {
            throw IOException("NNUE belum diunggah")
        }
        val libDir = context.applicationInfo.nativeLibraryDir
        val bin = File(libDir, ChessUtils.ENGINE_BINS[engineIdx])
        if (!bin.exists()) {
            throw IOException("Binary ${bin.name} tidak ada")
        }
        val net = ChessUtils.ENGINE_NETS[engineIdx]
        val netPath = if (net != null) {
            val nf = File(libDir, net)
            if (!nf.exists()) {
                throw IOException("NNUE ${nf.name} tidak ada")
            }
            nf.absolutePath
        } else {
            nnueFile(context).absolutePath
        }

        val p = ProcessBuilder(bin.absolutePath)
            .directory(context.filesDir)
            .redirectErrorStream(true)
            .start()
        process = p
        val r = BufferedReader(InputStreamReader(p.inputStream))
        val w = OutputStreamWriter(p.outputStream)
        reader = r
        writer = w

        send("uci")
        var line: String?
        while (true) {
            line = r.readLine()
            if (line == null) break
            recordLine(line)
            if (line == "uciok") break
        }
        if (line == null) {
            val diag = lastDiagnostic()
            Log.e(TAG, "UCI init failed for ${bin.name}: $diag")
            throw IOException(diag)
        }

        send("setoption name Threads value ${autoThreads()}")
        send("setoption name Hash value ${autoHashMb(context)}")
        if (net != null) {
            send("setoption name EvalFileSmall value $netPath")
        } else {
            send("setoption name EvalFile value $netPath")
        }
        send("setoption name UCI_ShowWDL value true")
        send("setoption name MultiPV value 12")
        send("isready")
        while (true) {
            line = r.readLine()
            if (line == null) break
            recordLine(line)
            if (line == "readyok") break
        }
        if (line == null) {
            val diag = lastDiagnostic()
            Log.e(TAG, "Engine not ready for ${bin.name}: $diag")
            throw IOException(diag)
        }
        Log.i(TAG, "Started ${ChessUtils.ENGINE_NAMES[engineIdx]} (${bin.name}) with net=$netPath")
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

    private fun positionCmd(base: String, historyMoves: String): String =
        if (historyMoves.isBlank()) "position $base" else "position $base moves $historyMoves"

    @Throws(IOException::class)
    fun legalMoves(base: String, history: List<String>): List<String> {
        val r = reader ?: throw IOException("engine tidak aktif")
        send(positionCmd(base, history.joinToString(" ")))
        send("go perft 1")
        val moves = mutableListOf<String>()
        val moveRegex = Regex("^[a-h][1-8][a-h][1-8][qrbn]?: \\d+$")
        var line: String?
        while (true) {
            line = r.readLine()
            if (line == null) break
            recordLine(line)
            if (line.startsWith("Nodes")) break
            if (moveRegex.matches(line)) {
                moves.add(line.substringBefore(':'))
            }
        }
        if (line == null) {
            val diag = lastDiagnostic()
            Log.e(TAG, "legalMoves EOF: $diag")
            throw IOException(diag)
        }
        return moves
    }

    @Throws(IOException::class)
    fun think(base: String, historyMoves: String, ms: Int): ThinkResult {
        val r = reader ?: throw IOException("engine tidak aktif")
        val n = 12
        val winPcts = IntArray(n) { -1 }
        val pvs = arrayOfNulls<String>(n)

        send("setoption name MultiPV value $n")
        send(positionCmd(base, historyMoves))
        send("go movetime $ms")

        var line: String?
        var cur = 0f
        while (true) {
            line = r.readLine()
            if (line == null) break
            recordLine(line)
            if (line.startsWith("bestmove")) break
            val t = line.trim().split(Regex("\\s+"))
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
        if (line == null) {
            val diag = lastDiagnostic()
            Log.e(TAG, "think EOF: $diag")
            throw IOException(diag)
        }
        if (line.contains("(none)")) return ThinkResult(emptyArray(), IntArray(0))
        if (pvs[0] == null) {
            val sp = line.trim().split(Regex("\\s+"))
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
            writer?.write("quit\n")
            writer?.flush()
        } catch (_: Exception) {
        }
        try { writer?.close() } catch (_: Exception) {}
        try { reader?.close() } catch (_: Exception) {}
        try {
            process?.destroyForcibly()
        } catch (_: Exception) {
        }
        process = null
        reader = null
        writer = null
    }

    companion object {
        private const val TAG = "ChessBlossom"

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
