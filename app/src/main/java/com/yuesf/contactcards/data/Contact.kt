package com.yuesf.contactcards.data

import com.yuesf.contactcards.util.Pinyin

data class ContactPhone(
    val number: String,
    val label: String,
    val primary: Boolean,
)

data class ContactEmail(
    val address: String,
    val label: String,
)

data class Contact(
    val id: Long,
    val name: String,
    val starred: Boolean,
    val photoUri: String?,
    val phones: List<ContactPhone> = emptyList(),
    val emails: List<ContactEmail> = emptyList(),
) {
    val letter: Char by lazy { Pinyin.letterOf(name) }

    /** 全拼，用来排序（按拼音和英文名混排）和全拼搜索。 */
    val sortKey: String by lazy { Pinyin.fullOf(name) }

    val avatarText: String = com.yuesf.contactcards.util.Avatars.initialOf(name)
    val primaryNumber: String = phones.firstOrNull { it.primary }?.number
        ?: phones.firstOrNull()?.number
        ?: ""

    fun matches(keyword: String): Boolean {
        if (keyword.isBlank()) return true
        val k = keyword.trim()
        if (name.contains(k, ignoreCase = true)) return true
        if (k.length == 1 && letter.equals(k.first().uppercaseChar())) return true
        // 全拼搜索：anba → 安爸
        if (k.all { it.isLetter() } && sortKey.contains(k.lowercase())) return true
        return phones.any { it.number.replace(" ", "").contains(k.replace(" ", "")) }
    }
}
