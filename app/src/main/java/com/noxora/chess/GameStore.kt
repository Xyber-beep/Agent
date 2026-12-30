package com.noxora.chess

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class GameRecord(
    val id: Long,
    val title: String,
    val time: String,
    val side: String,
    val base: String,
    val baseW: Boolean,
    val moves: String,
    val count: Int
)

/**
 * Local JSON cache for recorded games (capped at 50 most recent games),
 * matching the original GameStore schema in cacheDir/games.json.
 */
object GameStore {
    @Volatile
    private var activeId: Long = 0L

    private fun file(c: Context): File = File(c.cacheDir, "games.json")

    @Synchronized
    fun newSession() {
        activeId = 0L
    }

    @Synchronized
    fun saveActive(c: Context, base: String?, baseW: Boolean, flip: Boolean, hist: List<String>?) {
        if (hist.isNullOrEmpty()) return
        try {
            val all = loadAll(c).toMutableList()
            val now = System.currentTimeMillis()
            if (activeId == 0L) activeId = now

            val movesStr = hist.joinToString(" ")
            val sideStr = if (flip) "Hitam" else "Putih"
            val normBase = if (base.isNullOrEmpty()) "startpos" else base

            val idx = all.indexOfFirst { it.id == activeId }
            if (idx >= 0) {
                val existing = all[idx]
                all[idx] = existing.copy(
                    side = sideStr,
                    base = normBase,
                    baseW = baseW,
                    moves = movesStr,
                    count = hist.size
                )
            } else {
                val nextNum = all.size + 1
                val timeStr = SimpleDateFormat("dd MMM • HH:mm", Locale.forLanguageTag("id-ID"))
                    .format(Date(now))
                all.add(
                    0,
                    GameRecord(
                        id = activeId,
                        title = "Pertandingan #$nextNum",
                        time = timeStr,
                        side = sideStr,
                        base = normBase,
                        baseW = baseW,
                        moves = movesStr,
                        count = hist.size
                    )
                )
            }

            while (all.size > 50) all.removeAt(all.size - 1)
            writeAll(c, all)
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun loadAll(c: Context): List<GameRecord> {
        val out = mutableListOf<GameRecord>()
        val f = file(c)
        if (!f.exists() || f.length() == 0L) return out
        try {
            val text = f.readText(Charsets.UTF_8)
            val arr = JSONArray(text)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(
                    GameRecord(
                        id = o.optLong("id"),
                        title = o.optString("title", "Pertandingan"),
                        time = o.optString("time", "-"),
                        side = o.optString("side", "Putih"),
                        base = o.optString("base", "startpos"),
                        baseW = o.optBoolean("baseW", true),
                        moves = o.optString("moves", ""),
                        count = o.optInt("count", 0)
                    )
                )
            }
        } catch (_: Exception) {
        }
        return out
    }

    private fun writeAll(c: Context, all: List<GameRecord>) {
        try {
            val arr = JSONArray()
            for (r in all) {
                arr.put(
                    JSONObject().apply {
                        put("id", r.id)
                        put("title", r.title)
                        put("time", r.time)
                        put("side", r.side)
                        put("base", r.base)
                        put("baseW", r.baseW)
                        put("moves", r.moves)
                        put("count", r.count)
                    }
                )
            }
            file(c).writeText(arr.toString(), Charsets.UTF_8)
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun delete(c: Context, id: Long) {
        val all = loadAll(c).filterNot { it.id == id }
        if (activeId == id) activeId = 0L
        writeAll(c, all)
    }

    @Synchronized
    fun clearAll(c: Context) {
        activeId = 0L
        val f = file(c)
        if (f.exists()) f.delete()
    }

    fun cacheSize(c: Context): Long {
        val f = file(c)
        return if (f.exists()) f.length() else 0L
    }
}
