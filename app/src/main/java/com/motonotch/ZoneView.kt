package com.motonotch

import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs

/**
 * The invisible touch zone over the notch. Detects single / double / triple tap,
 * long press and left / right swipes.
 */
class ZoneView(
    ctx: Context,
    private val assigned: (Gesture) -> Boolean,
    private val fire: (Gesture) -> Unit
) : View(ctx) {

    companion object {
        const val TAP_DELAY_MS = 200L
        const val LONG_PRESS_MS = 500L
    }

    private val handler = Handler(Looper.getMainLooper())
    private val density = ctx.resources.displayMetrics.density
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var consumed = false
    private var taps = 0

    private val longRun = Runnable {
        consumed = true
        fire(Gesture.LONG)
    }
    private val flush = Runnable {
        val n = taps
        taps = 0
        if (n == 1) fire(Gesture.SINGLE) else if (n == 2) fire(Gesture.DOUBLE)
    }

    fun setOutline(on: Boolean) {
        setBackgroundColor(if (on) 0x66FF3B30 else Color.TRANSPARENT)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX
                downY = e.rawY
                consumed = false
                handler.postDelayed(longRun, LONG_PRESS_MS)
            }
            MotionEvent.ACTION_MOVE -> if (!consumed) {
                val dx = e.rawX - downX
                val dy = e.rawY - downY
                if (abs(dx) > 40 * density && abs(dx) > abs(dy)) {
                    handler.removeCallbacks(longRun)
                    consumed = true
                    fire(if (dx < 0) Gesture.SWIPE_LEFT else Gesture.SWIPE_RIGHT)
                } else if (abs(dx) > slop || abs(dy) > slop) {
                    handler.removeCallbacks(longRun)
                }
            }
            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longRun)
                val still = abs(e.rawX - downX) <= slop * 2 && abs(e.rawY - downY) <= slop * 2
                if (!consumed && still) registerTap()
            }
            MotionEvent.ACTION_CANCEL -> handler.removeCallbacks(longRun)
        }
        return true
    }

    private fun registerTap() {
        taps++
        handler.removeCallbacks(flush)
        val multi = assigned(Gesture.DOUBLE) || assigned(Gesture.TRIPLE)
        when {
            taps == 1 && !multi -> {
                taps = 0
                fire(Gesture.SINGLE)
            }
            taps == 2 && !assigned(Gesture.TRIPLE) -> {
                taps = 0
                fire(Gesture.DOUBLE)
            }
            taps >= 3 -> {
                taps = 0
                fire(Gesture.TRIPLE)
            }
            else -> handler.postDelayed(flush, TAP_DELAY_MS)
        }
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }
}
