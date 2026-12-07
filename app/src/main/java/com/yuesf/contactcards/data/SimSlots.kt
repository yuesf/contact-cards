package com.yuesf.contactcards.data

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.telecom.PhoneAccountHandle
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat

/**
 * 双卡槽位识别与选卡拨号。
 *
 * 卡信息的来源是 [SubscriptionManager.activeSubscriptionInfoList]，需要 READ_PHONE_STATE；
 * 没授权就返回空表，界面按「单卡」渲染（不标卡、一个拨号键），不会崩。
 *
 * 通话记录里「哪张卡」的字段见 [slotForSubscriptionId] 的注释 —— 荣耀和 AOSP 语义不同。
 */
object SimSlots {

    /** 槽位待定：拿不到卡信息，或这条记录本来就不带卡字段。 */
    const val UNKNOWN = -1

    /** AOSP 电话进程注册的 ConnectionService，用来构造 PhoneAccountHandle。 */
    private const val PHONE_PACKAGE = "com.android.phone"
    private const val TELEPHONY_CONNECTION_SERVICE =
        "com.android.services.telephony.TelephonyConnectionService"

    /** `TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE` 的值，常量本身是 @SystemApi 取不到。 */
    const val EXTRA_PHONE_ACCOUNT_HANDLE = "android.telecom.extra.PHONE_ACCOUNT_HANDLE"

    /** 是否双卡激活 —— 只有双卡时列表才需要标「卡1/卡2」，单卡标了是噪音。 */
    fun isDualSim(context: Context): Boolean = active(context).size > 1

    /**
     * `CallLog` 里 `subscription_id` 的值转槽位。
     *
     * 这个字段语义不统一：AOSP 存 subscriptionId（通常 1、2），要经 [SubscriptionInfo] 换成
     * `simSlotIndex`；荣耀 MagicOS 直接存**槽位下标**（0、1）。所以先按 subId 查，
     * 查不到再按槽位兜底 —— 调用方（[CallLogRepository.resolveSimSlots]）会先看值域决定用哪种解释。
     */
    fun slotForSubscriptionId(context: Context, subId: Int): Int {
        if (subId < 0) return UNKNOWN
        val list = active(context)
        list.firstOrNull { it.subscriptionId == subId }?.let { return it.simSlotIndex }
        if (list.any { it.simSlotIndex == subId }) return subId
        return UNKNOWN
    }

    /** 槽位下标转界面文案，与原版一致用「卡1 / 卡2」。 */
    fun label(slotIndex: Int): String = "卡${slotIndex + 1}"

    /**
     * 现在能打电话的卡，按槽位升序：`(槽位, 运营商名)`。
     * 双卡时键盘要拆成两个拨号键，一个键一张卡。
     */
    fun carriers(context: Context): List<Pair<Int, String>> =
        active(context)
            .sortedBy { it.simSlotIndex }
            .map { it.simSlotIndex to (it.carrierName?.toString()?.takeIf(String::isNotBlank) ?: label(it.simSlotIndex)) }

    /**
     * 槽位 -> 拨号用的 PhoneAccountHandle。
     *
     * `TelecomManager.getCallCapablePhoneAccounts()` 是 @SystemApi，普通应用拿不到列表，
     * 只能按 AOSP 的固定组件名自己构造（实测本机注册的正是这个）：
     * `com.android.phone/com.android.services.telephony.TelephonyConnectionService`，id = subscriptionId。
     */
    fun handleFor(context: Context, slotIndex: Int): PhoneAccountHandle? {
        val info = active(context).firstOrNull { it.simSlotIndex == slotIndex } ?: return null
        return PhoneAccountHandle(
            ComponentName(PHONE_PACKAGE, TELEPHONY_CONNECTION_SERVICE),
            info.subscriptionId.toString(),
        )
    }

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
