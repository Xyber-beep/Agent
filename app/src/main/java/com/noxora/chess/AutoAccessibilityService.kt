package com.noxora.chess

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Accessibility service used to read on-screen move list text from other chess apps
 * and dispatch two-tap autoplay gestures. Stores or transmits no data.
 */
class AutoAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: AutoAccessibilityService? = null
            private set

        @Volatile
        var lastResult: String = ""
            private set
    }

    override fun onServiceConnected() {
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return false
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    fun readText(): String {
        val sb = StringBuilder()
        try {
            for (w in windows) {
                if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
                val root = w.root
                if (root != null && packageName != root.packageName?.toString()) {
                    collect(root, 0, IntArray(1), sb)
                }
            }
        } catch (_: Exception) {
        }
        return sb.toString()
    }

    private fun collect(n: AccessibilityNodeInfo?, depth: Int, seen: IntArray, out: StringBuilder) {
        if (n == null || depth > 60 || ++seen[0] > 2000) return
        if (n.isVisibleToUser && !n.isEditable) {
            val txt = n.text ?: n.contentDescription
            if (txt != null) out.append(txt).append('\n')
        }
        for (i in 0 until n.childCount) {
            collect(n.getChild(i), depth + 1, seen, out)
        }
    }

    fun tap(x1: Float, y1: Float, x2: Float, y2: Float) {
        val pathA = Path().apply { moveTo(x1, y1) }
        val pathB = Path().apply { moveTo(x2, y2) }
        lastResult = ""
        val sent = dispatchGesture(
            GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(pathA, 0, 28))
                .addStroke(GestureDescription.StrokeDescription(pathB, 85, 28))
                .build(),
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    lastResult = "ok"
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    lastResult = "batal"
                }
            },
            null
        )
        if (!sent) lastResult = "ditolak"
    }
}
