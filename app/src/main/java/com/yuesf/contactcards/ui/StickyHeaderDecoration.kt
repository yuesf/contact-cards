package com.yuesf.contactcards.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.yuesf.contactcards.R

/**
 * 悬浮分组头：滚动时当前字母固定在列表顶部，遇到下一个分组时被顶上去。
 */
class StickyHeaderDecoration(
    private val adapter: ContactAdapter,
) : RecyclerView.ItemDecoration() {

    private val bgPaint = Paint().apply { color = Color.WHITE }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT
    }

    private var headerHeight = 0f
    private var paddingStart = 0f
    private var initialized = false

    override fun onDrawOver(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        val manager = parent.layoutManager as? LinearLayoutManager ?: return
        if (!initialized) {
            val density = parent.resources.displayMetrics.density
            headerHeight = 30f * density
            paddingStart = 20f * density
            textPaint.textSize = 13f * parent.resources.displayMetrics.scaledDensity
            textPaint.color = ContextCompat.getColor(parent.context, R.color.text_secondary)
            initialized = true
        }

        val first = manager.findFirstVisibleItemPosition()
        if (first == RecyclerView.NO_POSITION) return
        val letter = adapter.letterAt(first) ?: return

        var top = 0f
        val nextHeader = adapter.nextHeaderAfter(first)
        if (nextHeader != -1) {
            val nextView = manager.findViewByPosition(nextHeader)
            if (nextView != null && nextView.top < headerHeight) {
                top = nextView.top - headerHeight
            }
        }

        canvas.drawRect(0f, top, parent.width.toFloat(), top + headerHeight, bgPaint)
        val centerOffset = (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(letter.toString(), paddingStart, top + headerHeight / 2f - centerOffset, textPaint)
    }
}
