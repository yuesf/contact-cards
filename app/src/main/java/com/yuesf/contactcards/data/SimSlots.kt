package com.yuesf.contactcards.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat

/**
 * 双卡槽位识别。
 *
 * 通话记录的 `phone_account_id`（[android.provider.CallLog.Calls.PHONE_ACCOUNT_ID]）是
 * [android.telecom.PhoneAccountHandle] 的 id：普通 SIM 卡就是 subscriptionId 的字符串形式，
 * 中国电信的卡偶尔会给 ICCID。所以两种键都建进映射里，命中哪个算哪个。
 *
 * 拿 `activeSubscriptionInfoList` 需要 READ_PHONE_STATE；没授权就返回空表，
 * 列表按「单卡」渲染（不标卡），不会崩。
 */
object SimSlots {

    /** 槽位待定：拿不到卡信息，或这条记录本来就不带卡字段。 */
    const val UNKNOWN = -1

    /** 是否双卡激活 —— 只有双卡时列表才需要标「卡1/卡2」，单卡标了是噪音。 */
    fun isDualSim(context: Context): Boolean = active(context).size > 1

    /** phone_account_id -> 槽位下标（0 起，对应 SIM 1 / SIM 2）。 */
    fun accountSlots(context: Context): Map<String, Int> {
        val map = HashMap<String, Int>()
        for (info in active(context)) {
            map[info.subscriptionId.toString()] = info.simSlotIndex
            info.iccId?.takeIf { it.isNotBlank() }?.let { icc -> map[icc] = info.simSlotIndex }
        }
        return map
    }

    /** 槽位下标转界面文案，与原版一致用「卡1 / 卡2」。 */
    fun label(slotIndex: Int): String = "卡${slotIndex + 1}"

    private fun active(context: Context): List<SubscriptionInfo> {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return emptyList()
        return try {
            val manager = context.getSystemService(SubscriptionManager::class.java)
                ?: return emptyList()
            manager.activeSubscriptionInfoList.orEmpty().filter { it.simSlotIndex >= 0 }
        } catch (_: SecurityException) {
            emptyList()
        }
    }
}
