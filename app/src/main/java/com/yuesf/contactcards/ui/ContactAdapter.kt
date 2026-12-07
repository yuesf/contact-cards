package com.yuesf.contactcards.ui

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.yuesf.contactcards.R
import com.yuesf.contactcards.data.Contact
import com.yuesf.contactcards.databinding.ItemContactBinding
import com.yuesf.contactcards.databinding.ItemHeaderBinding
import com.yuesf.contactcards.databinding.ItemSpecialBinding
import com.yuesf.contactcards.util.Avatars

class ContactAdapter(
    private val onContactClick: (Contact) -> Unit,
    private val onSpecialClick: (Int) -> Unit,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    sealed interface Row {
        data class Special(val kind: Int) : Row
        data class Header(val letter: Char) : Row
        data class Entry(val contact: Contact) : Row
    }

    companion object {
        const val TYPE_SPECIAL = 0
        const val TYPE_HEADER = 1
        const val TYPE_ENTRY = 2
        const val SPECIAL_GROUP = 0
        const val SPECIAL_PROFILE = 1
    }

    private val rows = ArrayList<Row>()
    private var all: List<Contact> = emptyList()

    var showSpecialRows: Boolean = true

    fun submit(list: List<Contact>, keyword: String = "") {
        all = list
        val filtered = if (keyword.isBlank()) list else list.filter { it.matches(keyword) }
        rows.clear()
        if (showSpecialRows && keyword.isBlank()) {
            rows.add(Row.Special(SPECIAL_GROUP))
            rows.add(Row.Special(SPECIAL_PROFILE))
        }
        var currentLetter: Char? = null
        for (contact in filtered) {
            if (contact.letter != currentLetter) {
                currentLetter = contact.letter
                rows.add(Row.Header(contact.letter))
            }
            rows.add(Row.Entry(contact))
        }
        notifyDataSetChanged()
    }

    fun letterAt(position: Int): Char? {
        if (position !in rows.indices) return null
        for (index in position downTo 0) {
            when (val row = rows[index]) {
                is Row.Header -> return row.letter
                is Row.Entry -> return row.contact.letter
                is Row.Special -> return null
            }
        }
        return null
    }

    fun positionOfLetter(letter: Char): Int {
        val index = rows.indexOfFirst { it is Row.Header && it.letter == letter }
        return if (index < 0) 0 else index
    }

    fun nextHeaderAfter(position: Int): Int {
        for (index in (position + 1) until rows.size) {
            if (rows[index] is Row.Header) return index
        }
        return -1
    }

    fun contactCount(): Int = all.size

    override fun getItemCount(): Int = rows.size

    override fun getItemViewType(position: Int): Int = when (rows[position]) {
        is Row.Special -> TYPE_SPECIAL
        is Row.Header -> TYPE_HEADER
        is Row.Entry -> TYPE_ENTRY
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_SPECIAL -> SpecialHolder(ItemSpecialBinding.inflate(inflater, parent, false))
            TYPE_HEADER -> HeaderHolder(ItemHeaderBinding.inflate(inflater, parent, false))
            else -> EntryHolder(ItemContactBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (holder) {
            is SpecialHolder -> holder.bind(rows[position] as Row.Special)
            is HeaderHolder -> holder.bind((rows[position] as Row.Header).letter)
            is EntryHolder -> holder.bind((rows[position] as Row.Entry).contact)
        }
    }

    inner class SpecialHolder(private val binding: ItemSpecialBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(row: Row.Special) {
            val context = binding.root.context
            if (row.kind == SPECIAL_GROUP) {
                binding.tvLabel.text = context.getString(R.string.groups)
                binding.ivIcon.setImageResource(R.drawable.ic_group)
                binding.ivIcon.imageTintList = android.content.res.ColorStateList.valueOf(
                    androidx.core.content.ContextCompat.getColor(context, R.color.icon_dark),
                )
                binding.avatarBox.background = androidx.core.content.ContextCompat
                    .getDrawable(context, R.drawable.bg_circle_outline)
                binding.divider.visibility = android.view.View.VISIBLE
            } else {
                binding.tvLabel.text = context.getString(R.string.my_card)
                binding.ivIcon.setImageResource(R.drawable.ic_person)
                binding.ivIcon.imageTintList = android.content.res.ColorStateList.valueOf(
                    androidx.core.content.ContextCompat.getColor(context, R.color.bg_list),
                )
                binding.avatarBox.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(androidx.core.content.ContextCompat.getColor(context, R.color.my_card_blue))
                }
                binding.divider.visibility = android.view.View.GONE
            }
            binding.root.setOnClickListener { onSpecialClick(row.kind) }
        }
    }

    inner class HeaderHolder(private val binding: ItemHeaderBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(letter: Char) {
            binding.tvHeader.text = letter.toString()
        }
    }

    inner class EntryHolder(private val binding: ItemContactBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(contact: Contact) {
            val context = binding.root.context
            binding.tvName.text = contact.name
            Avatars.bindText(binding.tvAvatar, context, contact.name, 20f)
            Avatars.bindPhoto(binding.ivPhoto, context, contact.photoUri)
            binding.ivStar.visibility = if (contact.starred) android.view.View.VISIBLE else android.view.View.GONE
            binding.root.setOnClickListener { onContactClick(contact) }
        }
    }
}
