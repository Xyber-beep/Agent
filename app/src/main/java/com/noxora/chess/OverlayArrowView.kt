package com.noxora.chess

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Full-screen transparent overlay canvas drawing up to 3 Stockfish move arrows
 * (Blue, Gold, Rose) with rounded L-shaped knight bends and non-overlapping win-% pills.
 */
class OverlayArrowView(
    context: Context,
    private val stateProvider: () -> State,
    private val onOriginCheck: ((locX: Int, locY: Int) -> Unit)? = null
) : View(context) {

    data class State(
        val calib: Boolean,
        val best: Array<String>?,
        val shownPct: IntArray,
        val bx: Int,
        val by: Int,
        val bs: Int,
        val flip: Boolean
    )

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val locBuf = IntArray(2)

    override fun onDraw(c: Canvas) {
        val st = stateProvider()
        val ms = st.best
        if (st.calib || ms == null || ms.isEmpty() || st.bs <= 0) return

        val colors = intArrayOf(OverlayUiKit.accentColor, 0xFFFFD60A.toInt(), 0xFF06B6D4.toInt())

        getLocationOnScreen(locBuf)
        val bxS = (st.bx - locBuf[0]).toFloat()
        val byS = (st.by - locBuf[1]).toFloat()
        if (locBuf[0] != st.bx || locBuf[1] != st.by) {
            onOriginCheck?.invoke(locBuf[0], locBuf[1])
        }
        val bsF = st.bs.toFloat()
        val sq = bsF / 8f
        val pc = st.shownPct

        val usedBadges = mutableListOf<FloatArray>()

        for (n in ms.size - 1 downTo 0) {
            val mv = ms[n]
            if (mv.length < 4) continue
            val color = colors[min(n, colors.size - 1)]

            val ff = mv[0] - 'a'
            val fr = mv[1] - '1'
            val tf = mv[2] - 'a'
            val tr = mv[3] - '1'
            val df = abs(tf - ff)
            val dr = abs(tr - fr)
            val isKnight = (df == 2 && dr == 1) || (df == 1 && dr == 2)

            val a = sqCenter(ff, fr, bxS, byS, sq, st.flip)
            val b = sqCenter(tf, tr, bxS, byS, sq, st.flip)
            val head = sq * (0.31f - n * 0.025f)
            val sw = sq * arrowWidth(n)

            val ex: Float
            val ey: Float
            val badgeX: Float
            val badgeY: Float
            val ang: Double
            val shaft = Path()

            if (isKnight) {
                val elbowX = if (df == 2) b[0] else a[0]
                val elbowY = if (df == 2) a[1] else b[1]
                ang = atan2((b[1] - elbowY).toDouble(), (b[0] - elbowX).toDouble())
                ex = b[0] - cos(ang).toFloat() * head * 0.78f
                ey = b[1] - sin(ang).toFloat() * head * 0.78f

                val cornerR = sq * 0.28f
                val d1 = hypot((elbowX - a[0]).toDouble(), (elbowY - a[1]).toDouble())
                val d2 = hypot((ex - elbowX).toDouble(), (ey - elbowY).toDouble())
                val r1 = min(cornerR.toDouble(), d1 * 0.45).toFloat()
                val r2 = min(cornerR.toDouble(), d2 * 0.45).toFloat()
                val u1x = ((elbowX - a[0]) / max(1.0, d1)).toFloat()
                val u1y = ((elbowY - a[1]) / max(1.0, d1)).toFloat()
                val u2x = ((ex - elbowX) / max(1.0, d2)).toFloat()
                val u2y = ((ey - elbowY) / max(1.0, d2)).toFloat()

                shaft.moveTo(a[0], a[1])
                shaft.lineTo(elbowX - u1x * r1, elbowY - u1y * r1)
                shaft.quadTo(elbowX, elbowY, elbowX + u2x * r2, elbowY + u2y * r2)
                shaft.lineTo(ex, ey)

                badgeX = (a[0] + elbowX) * 0.55f + (elbowX - a[0]) * 0.05f
                badgeY = (a[1] + elbowY) * 0.55f + (elbowY - a[1]) * 0.05f
            } else {
                ang = atan2((b[1] - a[1]).toDouble(), (b[0] - a[0]).toDouble())
                ex = b[0] - cos(ang).toFloat() * head * 0.78f
                ey = b[1] - sin(ang).toFloat() * head * 0.78f

                shaft.moveTo(a[0], a[1])
                shaft.lineTo(ex, ey)

                val dist = hypot((ex - a[0]).toDouble(), (ey - a[1]).toDouble()).toFloat()
                val ratio = if (dist < sq * 1.1f) 0.42f else 0.52f
                badgeX = a[0] + (ex - a[0]) * ratio
                badgeY = a[1] + (ey - a[1]) * ratio
            }

            // Dark translucent outline
            p.style = Paint.Style.STROKE
            p.strokeCap = Paint.Cap.ROUND
            p.strokeJoin = Paint.Join.ROUND
            p.strokeWidth = sw + 4f
            p.color = 0x66000000
            c.drawPath(shaft, p)

            // Colored arrow shaft
            p.strokeWidth = sw
            p.color = color
            c.drawPath(shaft, p)

            // Arrowhead
            val tri = Path().apply {
                moveTo(b[0], b[1])
                lineTo(
                    b[0] - head * cos(ang - 0.58).toFloat(),
                    b[1] - head * sin(ang - 0.58).toFloat()
                )
                lineTo(
                    b[0] - head * cos(ang + 0.58).toFloat(),
                    b[1] - head * sin(ang + 0.58).toFloat()
                )
                close()
            }
            p.style = Paint.Style.STROKE
            p.strokeWidth = 3f
            p.color = 0x55000000
            c.drawPath(tri, p)
            p.style = Paint.Style.FILL
            p.color = color
            c.drawPath(tri, p)

            // Percentage pill badge clamped inside board bounds
            val v = if (n < pc.size && pc[n] >= 0) pc[n] else -1
            val label = if (v >= 0) "$v%" else "#${n + 1}"
            val rw = sq * 0.25f
            val rh = sq * 0.135f
            val px = max(bxS + rw + 2f, min(bxS + bsF - rw - 2f, badgeX))
            var py = max(byS + rh + 2f, min(byS + bsF - rh - 2f, badgeY))

            for (prevB in usedBadges) {
                if (abs(px - prevB[0]) < rw * 1.9f && abs(py - prevB[1]) < rh * 1.9f) {
                    val shift = rh * 2.15f
                    py = if (py - shift >= byS + rh + 2f) py - shift else min(byS + bsF - rh - 2f, py + shift)
                }
            }
            usedBadges.add(floatArrayOf(px, py))

            val pill = RectF(px - rw, py - rh, px + rw, py + rh)
            bg.style = Paint.Style.FILL
            bg.color = 0xEB0B101E.toInt()
            c.drawRoundRect(pill, rh, rh, bg)

            bg.style = Paint.Style.STROKE
            bg.strokeWidth = max(2f, sq * 0.024f)
            bg.color = color
            c.drawRoundRect(pill, rh, rh, bg)

            tp.color = 0xFFFFFFFF.toInt()
            tp.textAlign = Paint.Align.CENTER
            tp.typeface = OverlayUiKit.f2 ?: Typeface.DEFAULT_BOLD
            tp.textSize = sq * 0.155f
            val fm = tp.fontMetrics
            val ty = py - (fm.ascent + fm.descent) * 0.5f
            c.drawText(label, px, ty, tp)
        }
    }

    private fun sqCenter(f: Int, r: Int, bxS: Float, byS: Float, sq: Float, flip: Boolean): FloatArray {
        val c = if (flip) 7 - f else f
        val y = if (flip) r else 7 - r
        return floatArrayOf(bxS + (c + 0.5f) * sq, byS + (y + 0.5f) * sq)
    }

    companion object {
        fun arrowWidth(n: Int): Float = when (n) {
            0 -> 0.105f
            1 -> 0.082f
            else -> 0.064f
        }
    }
}
