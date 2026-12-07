package com.yuesf.contactcards.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.yuesf.contactcards.R
import com.yuesf.contactcards.data.CallLogEntry
import com.yuesf.contactcards.data.SimSlots
import com.yuesf.contactcards.databinding.ItemCallLogBinding
import com.yuesf.contactcards.util.PhoneNumbers
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class CallLogAdapter(
    private val onCall: (CallLogEntry) -> Unit,
    private val onInfo: (CallLogEntry) -> Unit,
) : RecyclerView.Adapter<CallLogAdapter.Holder>() {

    private val items = ArrayList<CallLogEntry>()
    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dayFormat = SimpleDateFormat("M/d", Locale.getDefault())
    private val fullFormat = SimpleDateFormat("yyyy/M/d", Locale.getDefault())

    /** 双卡才在行内标「卡1/卡2」，单卡标了只是噪音。 */
    private var dualSim = false

    fun submit(list: List<CallLogEntry>, dualSim: Boolean = false) {
        this.dualSim = dualSim
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemCallLogBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(items[position], position == items.size - 1)
    }

    inner class Holder(private val binding: ItemCallLogBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(entry: CallLogEntry, isLast: Boolean) {
            val context = binding.root.context
            val title = entry.name ?: PhoneNumbers.format(entry.number)
            binding.tvTitle.text = title
            binding.tvTitle.setTextColor(
                ContextCompat.getColor(
                    context,
                    if (entry.isMissed) R.color.missed_red else R.color.text_primary,
                ),
            )

            // 有名字时第二行给号码，没有名字时给归属地——跟原版一致。
            val subtitle = if (entry.name != null) {
                PhoneNumbers.format(entry.number)
            } else {
                entry.location.orEmpty()
            }
            binding.tvSubtitle.text = subtitle
            // 双卡时标出这通电话走的哪张卡（原版同样只在双卡下显示）。
            val showSim = dualSim && entry.simSlot != SimSlots.UNKNOWN
            binding.tvSim.visibility = if (showSim) View.VISIBLE else View.GONE
            if (showSim) binding.tvSim.text = SimSlots.label(entry.simSlot)
            binding.subtitleRow.visibility =
                if (subtitle.isEmpty() && !showSim) View.GONE else View.VISIBLE
            // 原版在有 VoLTE 的通话记录前挂一个灰色「HD」小方块。
            binding.tvHd.visibility = if (entry.hasHd) View.VISIBLE else View.GONE

            when {
                entry.isIncoming -> {
                    binding.ivType.setImageResource(R.drawable.ic_call_in)
                    binding.ivType.visibility = View.VISIBLE
                }

                entry.isOutgoing -> {
                    binding.ivType.setImageResource(R.drawable.ic_call_out)
                    binding.ivType.visibility = View.VISIBLE
                }

                // 未接来电不画图标，只用红字区分（原版就是这样）。
                else -> binding.ivType.visibility = View.INVISIBLE
            }

            binding.tvDate.text = formatDate(entry.date)
            binding.divider.visibility = if (isLast) View.GONE else View.VISIBLE

            binding.root.setOnClickListener { onCall(entry) }
            binding.ivInfo.setOnClickListener { onInfo(entry) }
        }
    }

    private fun formatDate(timestamp: Long): String {
        if (timestamp <= 0) return ""
        val target = Calendar.getInstance().apply { timeInMillis = timestamp }
        val today = Calendar.getInstance()
        return when {
            target.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
                target.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) ->
                timeFormat.format(Date(timestamp))

            target.get(Calendar.YEAR) == today.get(Calendar.YEAR) -> dayFormat.format(Date(timestamp))
            else -> fullFormat.format(Date(timestamp))
        }
    }
}
