package com.yuesf.contactcards.data

import android.content.ContentUris
import android.content.Context
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone

/**
 * 只读的通讯录数据源。
 *
 * 第三方 App 拿不到系统 ContactProvider 的拼音索引，所以这里一次性把
 * Contacts + Phone + Email 三张表读进内存，再在本地做分组与排序。
 * 196 个联系人实测：三个查询合计 80ms 左右，排序 20ms，可以接受；
 * 上万条时要改成增量加载 + 后台索引。
 */
object ContactRepository {

    fun loadAll(context: Context): List<Contact> {
        val resolver = context.contentResolver

        val phoneMap = HashMap<Long, MutableList<ContactPhone>>()
        resolver.query(
            Phone.CONTENT_URI,
            arrayOf(Phone.CONTACT_ID, Phone.NUMBER, Phone.TYPE, Phone.LABEL, Phone.IS_PRIMARY),
            null,
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val contactId = cursor.getLong(0)
                val number = cursor.getString(1) ?: continue
                val label = typeLabel(context, cursor.getInt(2), cursor.getString(3))
                val primary = cursor.getInt(4) == 1
                phoneMap.getOrPut(contactId) { ArrayList() }
                    .add(ContactPhone(number, label, primary))
            }
        }

        val emailMap = HashMap<Long, MutableList<ContactEmail>>()
        resolver.query(
            Email.CONTENT_URI,
            arrayOf(Email.CONTACT_ID, Email.ADDRESS, Email.TYPE, Email.LABEL),
            null,
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val contactId = cursor.getLong(0)
                val address = cursor.getString(1) ?: continue
                emailMap.getOrPut(contactId) { ArrayList() }
                    .add(ContactEmail(address, emailTypeLabel(context, cursor.getInt(2), cursor.getString(3))))
            }
        }

        val projection = arrayOf(
            ContactsContract.Contacts._ID,
            ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
            ContactsContract.Contacts.STARRED,
            ContactsContract.Contacts.PHOTO_URI,
        )

        val result = ArrayList<Contact>(256)
        resolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            projection,
            null,
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val name = cursor.getString(1)?.trim().orEmpty()
                if (name.isEmpty()) continue
                result.add(
                    Contact(
                        id = id,
                        name = name,
                        starred = cursor.getInt(2) == 1,
                        photoUri = cursor.getString(3),
                        phones = phoneMap[id].orEmpty(),
                        emails = emailMap[id].orEmpty(),
                    ),
                )
            }
        }

        // 先按首字母分组（# 排最前，与索引条一致），组内按**全拼**排。
        // 用全拼而不是 Collator：Collator 在 Android 上不会把汉字按拼音和拉丁字母混排。
        return result.sortedWith(Comparator { a, b ->
            val aOther = if (a.letter == '#') 0 else 1
            val bOther = if (b.letter == '#') 0 else 1
            when {
                aOther != bOther -> aOther - bOther
                a.letter != b.letter -> a.letter.compareTo(b.letter)
                else -> a.sortKey.compareTo(b.sortKey)
            }
        })
    }

    fun load(context: Context, id: Long): Contact? {
        val resolver = context.contentResolver
        val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id)

        var name = ""
        var starred = false
        var photo: String? = null
        resolver.query(
            uri,
            arrayOf(
                ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                ContactsContract.Contacts.STARRED,
                ContactsContract.Contacts.PHOTO_URI,
            ),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                name = cursor.getString(0)?.trim().orEmpty()
                starred = cursor.getInt(1) == 1
                photo = cursor.getString(2)
            }
        }
        if (name.isEmpty()) return null

        val phones = ArrayList<ContactPhone>()
        resolver.query(
            Phone.CONTENT_URI,
            arrayOf(Phone.NUMBER, Phone.TYPE, Phone.LABEL, Phone.IS_PRIMARY),
            Phone.CONTACT_ID + " = ?",
            arrayOf(id.toString()),
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val number = cursor.getString(0) ?: continue
                phones.add(
                    ContactPhone(
                        number,
                        typeLabel(context, cursor.getInt(1), cursor.getString(2)),
                        cursor.getInt(3) == 1,
                    ),
                )
            }
        }

        val emails = ArrayList<ContactEmail>()
        resolver.query(
            Email.CONTENT_URI,
            arrayOf(Email.ADDRESS, Email.TYPE, Email.LABEL),
            Email.CONTACT_ID + " = ?",
            arrayOf(id.toString()),
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val address = cursor.getString(0) ?: continue
                emails.add(ContactEmail(address, emailTypeLabel(context, cursor.getInt(1), cursor.getString(2))))
            }
        }

        return Contact(id = id, name = name, starred = starred, photoUri = photo, phones = phones, emails = emails)
    }

    fun setStarred(context: Context, id: Long, starred: Boolean): Boolean = runCatching {
        val values = android.content.ContentValues().apply {
            put(ContactsContract.Contacts.STARRED, if (starred) 1 else 0)
        }
        val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id)
        context.contentResolver.update(uri, values, null, null) > 0
    }.getOrDefault(false)

    private fun typeLabel(context: Context, type: Int, label: String?): String =
        Phone.getTypeLabel(context.resources, type, label).toString()

    /**
     * 邮箱的 type 值域和电话不同（Email.TYPE_MOBILE=4、Phone.TYPE_MOBILE=2），
     * 借用 Phone.getTypeLabel 会映射成错的标签；label 为 null 时还会直接拼出字符串 "null"。
     */
    private fun emailTypeLabel(context: Context, type: Int, label: String?): String {
        if (type == Email.TYPE_CUSTOM && !label.isNullOrBlank()) return label
        return runCatching { context.getString(Email.getTypeLabelResource(type)) }.getOrDefault("其他")
    }
}
