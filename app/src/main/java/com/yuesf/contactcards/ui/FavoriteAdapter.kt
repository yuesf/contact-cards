package com.yuesf.contactcards.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.yuesf.contactcards.data.Contact
import com.yuesf.contactcards.databinding.ItemFavoriteBinding
import com.yuesf.contactcards.util.Avatars
import com.yuesf.contactcards.util.PhoneNumbers

/**
 * 收藏页列表：头像 + 姓名 + 「手机 号码」+ 右侧信息入口。
 * 原版这一页是「常用联系人」的概念，第一条置顶、其余归在「常用」分组下；
 * 这里只做收藏（starred）的呈现，号码取主号码。
 */
class FavoriteAdapter(
    private val onOpen: (Contact) -> Unit,
) : RecyclerView.Adapter<FavoriteAdapter.Holder>() {

    private val items = ArrayList<Contact>()

    fun submit(list: List<Contact>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemFavoriteBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(items[position])
    }

    inner class Holder(private val binding: ItemFavoriteBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(contact: Contact) {
            val context = binding.root.context
            binding.tvName.text = contact.name
            Avatars.bindText(binding.tvAvatar, context, contact.name, 20f)
            Avatars.bindPhoto(binding.ivPhoto, context, contact.photoUri)

            val number = contact.primaryNumber
            if (number.isBlank()) {
                binding.tvNumber.visibility = android.view.View.GONE
            } else {
                binding.tvNumber.visibility = android.view.View.VISIBLE
                // 原版格式：「手机 188 2078 2740」，类型在前、号码在后
                val label = contact.phones.firstOrNull { it.number == number }?.label.orEmpty()
                binding.tvNumber.text = if (label.isBlank()) {
                    PhoneNumbers.format(number)
                } else {
                    "$label ${PhoneNumbers.format(number)}"
                }
            }

            binding.root.setOnClickListener { onOpen(contact) }
            binding.ivInfo.setOnClickListener { onOpen(contact) }
        }
    }
}
