package com.yuesf.contactcards.ui

import android.content.Context
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.yuesf.contactcards.R
import com.yuesf.contactcards.data.Contact
import com.yuesf.contactcards.databinding.ItemMatchBinding
import com.yuesf.contactcards.util.PhoneNumbers

/**
 * 键盘输入时的「号码匹配」结果行。
 *
 * 原版（FNE-AN00 实测）这里是**通讯录 + 通话记录**两路喂进来的：
 * - 通讯录命中：第一行姓名（黑 17sp），第二行号码（命中段染蓝）；
 * - 通话记录里、通讯录没有的号码：第一行号码（黑 17sp，命中段染蓝），
 *   第二行归属地或标记（灰，如「江苏苏州」「骚扰电话|已被您标记」「未知」）。
 */
class MatchAdapter(
    private val onOpenContact: (Contact) -> Unit,
    private val onOpenNumber: (Row) -> Unit,
) : RecyclerView.Adapter<MatchAdapter.Holder>() {

    data class Row(
        /** 通讯录项非空；纯号码（只出现在通话记录里）为 null。 */
        val contact: Contact?,
        /** 主行：通讯录项是姓名，纯号码项是格式化后的号码。 */
        val primary: String,
        /** 原始号码，拨号用。 */
        val number: String,
        /** 副行：通讯录项是号码，纯号码项是归属地 / 标记。 */
        val secondary: String,
    ) {
        /** 副行是不是号码（是号码就要高亮命中段，是归属地就不高亮）。 */
        val secondaryIsNumber: Boolean get() = contact != null
    }

    private val items = ArrayList<Row>()
    private var keyword: String = ""

    fun submit(rows: List<Row>, typed: String) {
        items.clear()
        items.addAll(rows)
        keyword = typed
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemMatchBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(items[position])
    }

    inner class Holder(private val binding: ItemMatchBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(row: Row) {
            val context = binding.root.context
            if (row.secondaryIsNumber) {
                binding.tvName.text = row.primary
                binding.tvNumber.text = highlight(context, PhoneNumbers.format(row.number), keyword)
            } else {
                binding.tvName.text = highlight(context, row.primary, keyword)
                binding.tvNumber.text = row.secondary
            }

            val open = {
                row.contact?.let(onOpenContact) ?: onOpenNumber(row)
                Unit
            }
            binding.root.setOnClickListener { open() }
            binding.ivInfo.setOnClickListener { open() }
        }
    }

    /** 把命中的数字段染成主题蓝，跟原版一样。 */
    private fun highlight(context: Context, formatted: String, typed: String): CharSequence {
        if (typed.isEmpty()) return formatted
        val digits = PhoneNumbers.digits(formatted)
        val start = digits.indexOf(typed)
        if (start < 0) return formatted

        val accent = ContextCompat.getColor(context, R.color.accent)
        val builder = SpannableStringBuilder(formatted)
        var digitIndex = 0
        for (i in formatted.indices) {
            if (formatted[i].isDigit()) {
                if (digitIndex in start until (start + typed.length)) {
                    builder.setSpan(
                        ForegroundColorSpan(accent),
                        i,
                        i + 1,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE,
                    )
                }
                digitIndex++
            }
        }
        return builder
    }
}
