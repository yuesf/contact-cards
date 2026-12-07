package com.yuesf.contactcards.util

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.yuesf.contactcards.R
import com.yuesf.contactcards.data.SimSlots

/**
 * 统一拨号入口。
 *
 * 原来是 `ACTION_DIAL` 跳系统拨号页，用户还得再点一次拨号键；现在直接 `ACTION_CALL`。
 * 双卡时先问用哪张卡，再带上 `PHONE_ACCOUNT_HANDLE` 拨出去。
 */
object CallLauncher {

    fun call(context: Context, number: String) {
        val sims = SimSlots.carriers(context)
        if (sims.size <= 1) {
            place(context, number, sims.firstOrNull()?.first ?: SimSlots.UNKNOWN)
            return
        }
        val labels = sims.map { "${SimSlots.label(it.first)}　${it.second}" }.toTypedArray()
        AlertDialog.Builder(context)
            .setTitle(R.string.pick_sim)
            .setItems(labels) { _, which -> place(context, number, sims[which].first) }
            .show()
    }

    /** 已知用哪张卡（键盘双胶囊就是这种），不再询问。 */
    fun place(context: Context, number: String, slot: Int) {
        val target = number.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        if (target.isEmpty()) return
        val uri = Uri.parse("tel:$target")

        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            context.startActivity(Intent(Intent.ACTION_DIAL, uri))
            return
        }

        val intent = Intent(Intent.ACTION_CALL, uri)
        if (slot != SimSlots.UNKNOWN) {
            SimSlots.handleFor(context, slot)?.let {
                intent.putExtra(SimSlots.EXTRA_PHONE_ACCOUNT_HANDLE, it)
            }
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            // 系统不认这个 handle，或没有通话能力：退回拨号页，别让点击没反应。
            runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, uri)) }
        }
    }
}
