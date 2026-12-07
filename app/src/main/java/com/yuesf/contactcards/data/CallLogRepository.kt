package com.yuesf.contactcards.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import androidx.core.content.ContextCompat
import com.yuesf.contactcards.util.PhoneNumbers

data class CallLogEntry(
    val id: Long,
    val number: String,
    val name: String?,
    val type: Int,
    val date: Long,
    val location: String?,
    val contactId: Long?,
) {
    val isMissed: Boolean
        get() = type == CallLog.Calls.MISSED_TYPE || type == CallLog.Calls.REJECTED_TYPE

    val isIncoming: Boolean
        get() = type == CallLog.Calls.INCOMING_TYPE

    val isOutgoing: Boolean
        get() = type == CallLog.Calls.OUTGOING_TYPE
}

/**
 * 通话记录只读。
 *
 * 注意两件事：
 * 1. 荣耀这套 provider 不认 `cached_name`、`contact_id` 这些标准列（会抛
 *    Invalid column），只能用 number / name / type / date / geocoded_location；
 * 2. 从本地通讯录反查联系人，靠号码后 7 位对齐，而不是 provider 给的 id。
 */
object CallLogRepository {

    private const val LIMIT = 300

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) ==
            PackageManager.PERMISSION_GRANTED

    fun load(context: Context, contacts: List<Contact>): List<CallLogEntry> {
        if (!hasPermission(context)) return emptyList()

        val index = HashMap<String, Contact>()
        for (contact in contacts) {
            for (phone in contact.phones) {
                val key = PhoneNumbers.matchKey(phone.number)
                if (key.isNotEmpty()) index.putIfAbsent(key, contact)
            }
        }

        val result = ArrayList<CallLogEntry>(LIMIT)
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.GEOCODED_LOCATION,
        )
        context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            projection,
            null,
            null,
            CallLog.Calls.DEFAULT_SORT_ORDER,
        )?.use { cursor ->
            while (cursor.moveToNext() && result.size < LIMIT) {
                val number = cursor.getString(1) ?: continue
                if (number.isBlank()) continue
                val cachedName = cursor.getString(2)?.takeIf { it.isNotBlank() }
                val matched = index[PhoneNumbers.matchKey(number)]
                result.add(
                    CallLogEntry(
                        id = cursor.getLong(0),
                        number = number,
                        name = cachedName ?: matched?.name,
                        type = cursor.getInt(3),
                        date = cursor.getLong(4),
                        location = cursor.getString(5)?.takeIf { it.isNotBlank() },
                        contactId = matched?.id,
                    ),
                )
            }
        }
        return result
    }
}
