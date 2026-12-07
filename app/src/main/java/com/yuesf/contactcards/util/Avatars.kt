package com.yuesf.contactcards.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.yuesf.contactcards.R
import java.util.concurrent.Executors

/**
 * 字母头像：没有照片时用姓名首字 + 名字哈希取色，和系统联系人保持一致的行为——
 * 同一个人每次进列表颜色都不变。
 */
object Avatars {

    private val palette = intArrayOf(
        R.color.avatar_1, R.color.avatar_2, R.color.avatar_3, R.color.avatar_4,
        R.color.avatar_5, R.color.avatar_6, R.color.avatar_7, R.color.avatar_8,
    )

    private val pool = Executors.newFixedThreadPool(3)
    private val main = Handler(Looper.getMainLooper())
    private val cache = LruCache<String, Bitmap>(80)

    fun colorFor(context: Context, seed: String): Int {
        val index = ((seed.hashCode() % palette.size) + palette.size) % palette.size
        return ContextCompat.getColor(context, palette[index])
    }

    fun bindText(tv: TextView, context: Context, name: String, textSizeSp: Float) {
        val color = colorFor(context, name)
        tv.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }
        tv.text = initialOf(name)
        tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, textSizeSp)
        tv.visibility = TextView.VISIBLE
    }

    /**
     * 取头像里的那个字。原版取的是**姓名最后一个汉字**：
     * 安爸→爸、阿里陈子豪→豪、58安居客中介→介。纯西文才取首字母。
     */
    fun initialOf(name: String): String {
        val text = name.trim()
        if (text.isEmpty()) return "#"
        val lastHan = text.lastOrNull { it.code in 0x4E00..0x9FFF }
        if (lastHan != null) return lastHan.toString()
        return text.first().uppercase().toString()
    }

    fun bindPhoto(iv: ImageView, context: Context, photoUri: String?) {
        if (photoUri.isNullOrEmpty()) {
            iv.visibility = ImageView.GONE
            return
        }
        iv.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0xFFFFFFFF.toInt())
        }
        iv.clipToOutline = true
        iv.tag = photoUri

        cache.get(photoUri)?.let {
            iv.setImageBitmap(it)
            iv.visibility = ImageView.VISIBLE
            return
        }

        pool.execute {
            val bitmap = runCatching {
                context.contentResolver.openInputStream(Uri.parse(photoUri))?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }.getOrNull()
            if (bitmap == null) return@execute
            cache.put(photoUri, bitmap)
            main.post {
                if (iv.tag == photoUri) {
                    iv.setImageBitmap(bitmap)
                    iv.visibility = ImageView.VISIBLE
                }
            }
        }
    }
}
