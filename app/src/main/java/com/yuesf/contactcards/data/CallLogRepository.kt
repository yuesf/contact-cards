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
    /** 这通电话走的卡槽下标（0 起）；[SimSlots.UNKNOWN] 表示拿不到。 */
    val simSlot: Int = SimSlots.UNKNOWN,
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

    /** 卡槽归属。
     *
     * 公开 SDK 里 `CallLog.Calls.SUBSCRIPTION_ID` 是隐藏字段，只能写字面量；
     * 荣耀那套 provider **只认这一列**，`phone_account_id` 会报 Invalid column（实测）。
     */
    private const val COL_SUBSCRIPTION_ID = "subscription_id"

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
        // 与 result 一一对应的原始 subscription_id，读完统一决定怎么翻卡槽。
        val rawSubIds = ArrayList<Int>()
        val withFeatures = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        // 只有双卡才需要算卡槽，单卡白算一遍没收益。
        val dualSim = SimSlots.isDualSim(context)
        val projection = buildList {
            add(CallLog.Calls._ID)
            add(CallLog.Calls.NUMBER)
            add(CallLog.Calls.CACHED_NAME)
            add(CallLog.Calls.TYPE)
            add(CallLog.Calls.DATE)
            add(CallLog.Calls.GEOCODED_LOCATION)
            add(COL_SUBSCRIPTION_ID)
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
            // 用不抛异常的 getColumnIndex：荣耀那套 provider 对陌生列直接报 Invalid column。
            val iSub = cursor.getColumnIndex(COL_SUBSCRIPTION_ID)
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
                val subId = if (iSub >= 0 && !cursor.isNull(iSub)) cursor.getInt(iSub) else -1
                rawSubIds.add(subId)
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
        if (dualSim) resolveSimSlots(context, result, rawSubIds)
        return result
    }

    /**
     * 把 `subscription_id` 翻成卡槽。
     *
     * 这个字段的语义两头不一样：AOSP 存 subscriptionId（通常 1、2），
     * 荣耀存的是**槽位本身**（0、1）。只看单条记录分不出来，所以看整个值域：
     * 最大值落在 `0 until 卡数` 里就当槽位用，否则按 subId 去订阅表里查。
     *
     * 这条规则是被实测逼出来的：先前一律按 subId 解析，荣耀上 `subscription_id=1`
     * 会被认成「subId 为 1 的卡」（正好是卡槽 0 的联通），结果整屏全标成卡1。
     */
    private fun resolveSimSlots(
        context: Context,
        entries: MutableList<CallLogEntry>,
        rawSubIds: List<Int>,
    ) {
        if (entries.isEmpty()) return
        val cardCount = SimSlots.carriers(context).size
        if (cardCount <= 1) return
        val maxRaw = rawSubIds.filter { it >= 0 }.maxOrNull() ?: return
        val asSlot = maxRaw < cardCount
        for (i in entries.indices) {
            val raw = rawSubIds[i]
            val slot = if (asSlot) raw else SimSlots.slotForSubscriptionId(context, raw)
            if (slot != SimSlots.UNKNOWN) entries[i] = entries[i].copy(simSlot = slot)
        }
    }
}
