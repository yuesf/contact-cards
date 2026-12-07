package com.yuesf.contactcards.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.yuesf.contactcards.R

/**
 * 联系人列表的分隔线。
 *
 * 原版是「与姓名左对齐」的短横线：左起 80dp（24 头像左边距 + 40 头像 + 16 间距），
 * 颜色 #CCCCCC，线和电话页用同一个色值。分组头之前不画，避免两条线叠在一起。
 */
class ContactDividerDecoration(context: Context) : RecyclerView.ItemDecoration() {

    private val density = context.resources.displayMetrics.density
    private val startInset = 80f * density
    private val endInset = 16f * density

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.line)
        strokeWidth = 0.6f * density
    }

    override fun onDrawOver(c: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        val adapter = parent.adapter ?: return
        for (index in 0 until parent.childCount) {
            val child = parent.getChildAt(index)
            val holder = parent.getChildViewHolder(child)
            if (holder.itemViewType != ContactAdapter.TYPE_ENTRY) continue
            val position = parent.getChildAdapterPosition(child)
            if (position == RecyclerView.NO_POSITION) continue
            val nextType = if (position + 1 < adapter.itemCount) {
                adapter.getItemViewType(position + 1)
            } else {
                -1
            }
            // 下一条是分组头或已是最后一条时不画
            if (nextType == ContactAdapter.TYPE_HEADER || nextType == -1) continue
            val y = child.bottom.toFloat() - paint.strokeWidth / 2f
            c.drawLine(startInset + child.left, y, child.right - endInset, y, paint)
        }
    }
}
