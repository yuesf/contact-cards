package com.yuesf.contactcards.ui

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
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

            // 号码前的圆形头像，和系统原版一致：没联系人是灰底白剪影，
            // 有联系人是彩色底 + 名字首字（颜色按名字散列，保证同一个人每次颜色相同）。
            val name = entry.name
            if (name.isNullOrBlank()) {
                binding.ivAvatar.visibility = View.VISIBLE
                binding.tvAvatarInitial.visibility = View.GONE
            } else {
                binding.ivAvatar.visibility = View.GONE
                binding.tvAvatarInitial.visibility = View.VISIBLE
                binding.tvAvatarInitial.text = name.trim().take(1)
                binding.tvAvatarInitial.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(avatarColor(name))
                }
            }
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
            val hasType = entry.isIncoming || entry.isOutgoing
            binding.subtitleRow.visibility =
                if (subtitle.isEmpty() && !showSim && !hasType) View.GONE else View.VISIBLE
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

    /** 联系人头像底色：按名字散列到一组固定色，同一个人稳定显示同一个颜色。 */
    private fun avatarColor(name: String): Int {
        val palette = intArrayOf(
            Color.parseColor("#E8A33D"), // 黄
            Color.parseColor("#D95C4E"), // 红
            Color.parseColor("#DE7A3F"), // 橙
            Color.parseColor("#5B8FD9"), // 蓝
            Color.parseColor("#6C9C63"), // 绿
            Color.parseColor("#9B6BC4"), // 紫
        )
        return palette[(name.hashCode() and Int.MAX_VALUE) % palette.size]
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
