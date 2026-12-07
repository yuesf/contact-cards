package com.yuesf.contactcards.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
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
    /** 是否 VoLTE 高清通话（原版副标题前的「HD」小方块）。 */
    val hasHd: Boolean = false,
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

    /**
     * 读多少条。
     *
     * 原来是 300，结果键盘匹配漏号码：`021 5416 3298` 这类旧记录排在 5705 条里的第 3109 位，
     * 被截掉后输入 `154` 就搜不到，而原版是**拿全量通话记录**做匹配的。所以这里放开到全量，
     * 列表展示仍然只取最近 300 条（`MainActivity.CALL_LOG_DISPLAY_LIMIT`）。
     */
    private const val LIMIT = 10_000

    /** CallLog.Calls.FEATURES，API 30 起才有，老系统查了会抛异常。 */
    private const val COL_FEATURES = "features"

    /** CallLog.Calls.FEATURES_HD_CALL，值为 1 shl 6。 */
    private const val FEATURE_HD_CALL = 64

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

        val result = ArrayList<CallLogEntry>()
        val withFeatures = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        val projection = buildList {
            add(CallLog.Calls._ID)
            add(CallLog.Calls.NUMBER)
            add(CallLog.Calls.CACHED_NAME)
            add(CallLog.Calls.TYPE)
            add(CallLog.Calls.DATE)
            add(CallLog.Calls.GEOCODED_LOCATION)
            if (withFeatures) add(COL_FEATURES)
        }.toTypedArray()
        context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            projection,
            null,
            null,
            CallLog.Calls.DEFAULT_SORT_ORDER,
        )?.use { cursor ->
            val iId = cursor.getColumnIndexOrThrow(CallLog.Calls._ID)
            val iNumber = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
            val iName = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
            val iType = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
            val iDate = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
            val iLocation = cursor.getColumnIndexOrThrow(CallLog.Calls.GEOCODED_LOCATION)
            val iFeatures = if (withFeatures) cursor.getColumnIndex(COL_FEATURES) else -1
            while (cursor.moveToNext() && result.size < LIMIT) {
                val number = cursor.getString(iNumber) ?: continue
                if (number.isBlank()) continue
                val cachedName = cursor.getString(iName)?.takeIf { it.isNotBlank() }
                val matched = index[PhoneNumbers.matchKey(number)]
                val features = if (iFeatures >= 0 && !cursor.isNull(iFeatures)) {
                    cursor.getInt(iFeatures)
                } else {
                    0
                }
                result.add(
                    CallLogEntry(
                        id = cursor.getLong(iId),
                        number = number,
                        name = cachedName ?: matched?.name,
                        type = cursor.getInt(iType),
                        date = cursor.getLong(iDate),
                        location = cursor.getString(iLocation)?.takeIf { it.isNotBlank() },
                        contactId = matched?.id,
                        hasHd = features and FEATURE_HD_CALL != 0,
                    ),
                )
            }
        }
        return result
    }
}
