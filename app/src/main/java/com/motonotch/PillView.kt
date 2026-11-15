package com.motonotch

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

class PillContent(val text: String, val buttons: List<Pair<String, () -> Unit>> = emptyList())

/** The black pill that expands around the notch. */
class PillView(ctx: Context) : LinearLayout(ctx) {
    private val density = ctx.resources.displayMetrics.density
    private val title = TextView(ctx)
    private val row = LinearLayout(ctx)
    private var labels: List<String> = emptyList()

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            setColor(Color.BLACK)
            cornerRadius = 22 * density
        }
        setPadding((16 * density).toInt(), (6 * density).toInt(), (16 * density).toInt(), (8 * density).toInt())

        title.setTextColor(Color.WHITE)
        title.textSize = 14f
        title.gravity = Gravity.CENTER
        title.maxLines = 1
        title.ellipsize = TextUtils.TruncateAt.END
        title.maxWidth = (240 * density).toInt()

        row.orientation = HORIZONTAL
        row.gravity = Gravity.CENTER

        addView(title)
        addView(row)
        visibility = View.GONE
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        pivotX = w / 2f
        pivotY = 0f
    }

    fun show(c: PillContent) {
        title.text = c.text
        val newLabels = c.buttons.map { it.first }
        if (newLabels != labels) {
            row.removeAllViews()
            for (label in newLabels) {
                val b = TextView(context)
                b.text = label
                b.setTextColor(Color.WHITE)
                b.textSize = 18f
                b.gravity = Gravity.CENTER
                b.minWidth = (44 * density).toInt()
                b.setPadding(0, (4 * density).toInt(), 0, (4 * density).toInt())
                row.addView(b)
            }
            labels = newLabels
        }
        for (i in c.buttons.indices) {
            row.getChildAt(i).setOnClickListener { c.buttons[i].second() }
        }
        row.visibility = if (c.buttons.isEmpty()) View.GONE else View.VISIBLE

        animate().cancel()
        if (visibility != View.VISIBLE || alpha < 1f) {
            if (visibility != View.VISIBLE) {
                alpha = 0f
                scaleX = 0.6f
                scaleY = 0.6f
                visibility = View.VISIBLE
            }
            animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180).start()
        }
    }

    fun hide() {
        if (visibility != View.VISIBLE) return
        animate().cancel()
        animate().alpha(0f).scaleX(0.6f).scaleY(0.6f).setDuration(140).withEndAction {
            if (alpha == 0f) {
                visibility = View.GONE
                labels = emptyList()
            }
        }.start()
    }
}
