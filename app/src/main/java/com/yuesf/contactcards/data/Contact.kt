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
    val avatarText: String = name.trim().take(1).ifEmpty { "#" }
    val primaryNumber: String = phones.firstOrNull { it.primary }?.number
        ?: phones.firstOrNull()?.number
        ?: ""

    fun matches(keyword: String): Boolean {
        if (keyword.isBlank()) return true
        val k = keyword.trim()
        if (name.contains(k, ignoreCase = true)) return true
        if (k.length == 1 && letter.equals(k.first().uppercaseChar())) return true
        return phones.any { it.number.replace(" ", "").contains(k.replace(" ", "")) }
    }
}
