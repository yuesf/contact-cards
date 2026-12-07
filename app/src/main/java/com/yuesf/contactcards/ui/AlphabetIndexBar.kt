package com.yuesf.contactcards.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.yuesf.contactcards.R

/**
 * 右侧字母索引条：整列 # + A..Z，当前分组高亮成蓝色。
 * 触摸/拖动时把命中的字母抛给外部做 scrollToPosition。
 */
class AlphabetIndexBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var onLetterSelected: ((Char) -> Unit)? = null

    private val letters: List<Char> = listOf('#') + ('A'..'Z').toList()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT
    }
    private var activeLetter: Char? = null
    private var lastIndex = -1

    private val rowHeight = dp(24f)

    init {
        paint.textSize = dp(14.5f)
        isClickable = true
    }

    fun setActive(letter: Char?) {
        if (activeLetter == letter) return
        activeLetter = letter
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = (paddingLeft + paddingRight + dp(16f)).toInt()
        val height = (paddingTop + paddingBottom + rowHeight * letters.size).toInt()
        setMeasuredDimension(resolveSize(width, widthMeasureSpec), resolveSize(height, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        val top = paddingTop.toFloat()
        val usable = height - paddingTop - paddingBottom
        val itemHeight = usable.toFloat() / letters.size
        val centerOffset = (paint.descent() + paint.ascent()) / 2f
        letters.forEachIndexed { index, letter ->
            paint.color = if (letter == activeLetter) {
                ContextCompat.getColor(context, R.color.accent)
            } else {
                ContextCompat.getColor(context, R.color.text_tertiary)
            }
            canvas.drawText(
                letter.toString(),
                width / 2f,
                top + index * itemHeight + itemHeight / 2f - centerOffset,
                paint,
            )
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val itemHeight = (height - paddingTop - paddingBottom).toFloat() / letters.size
                val index = ((event.y - paddingTop) / itemHeight).toInt().coerceIn(0, letters.size - 1)
                if (index != lastIndex) {
                    lastIndex = index
                    onLetterSelected?.invoke(letters[index])
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                lastIndex = -1
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
