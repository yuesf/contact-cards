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

/** 键盘输入时的「号码匹配」结果行。 */
class MatchAdapter(
    private val onOpen: (Contact) -> Unit,
) : RecyclerView.Adapter<MatchAdapter.Holder>() {

    data class Row(val contact: Contact, val number: String)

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
            binding.tvName.text = row.contact.name
            binding.tvNumber.text = highlight(context, PhoneNumbers.format(row.number), keyword)
            binding.root.setOnClickListener { onOpen(row.contact) }
            binding.ivInfo.setOnClickListener { onOpen(row.contact) }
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
