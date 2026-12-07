package com.yuesf.contactcards.util

import net.sourceforge.pinyin4j.PinyinHelper
import net.sourceforge.pinyin4j.format.HanyuPinyinCaseType
import net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat
import net.sourceforge.pinyin4j.format.HanyuPinyinToneType
import net.sourceforge.pinyin4j.format.HanyuPinyinVCharType
import java.util.concurrent.ConcurrentHashMap

/**
 * 中文拼音（首字母、全拼、T9）。
 *
 * 两条走过的弯路记在这里，别再踩：
 * 1. **不要用 ICU 的 `Han-Latin` 转写**——实测 196 个姓名批量转写要 11.9 秒，首屏全空白。
 * 2. **不要指望 `Collator` 做中英混排**——Android 上无论 `java.text` 还是 `android.icu`、
 *    无论 `zh-u-co-pinyin` 还是 `PRIMARY` 强度，汉字都整块排在拉丁字母之后，
 *    结果就是「安爸 安装 Amandi」，而原版是按拼音混排的（阿里 → Amandi → 安爸）。
 *
 * 最终用 pinyin4j 取全拼做排序键：它是查表实现，196 个姓名首次全拼约 100ms 内跑完。
 */
object Pinyin {

    private val format = HanyuPinyinOutputFormat().apply {
        caseType = HanyuPinyinCaseType.LOWERCASE
        toneType = HanyuPinyinToneType.WITHOUT_TONE
        vCharType = HanyuPinyinVCharType.WITH_V
    }

    /** 单字拼音缓存，避免同一个字反复查表。 */
    private val cache = ConcurrentHashMap<Char, String>()

    private fun syllableOf(ch: Char): String {
        if (ch.code < 128) return ch.lowercaseChar().toString()
        cache[ch]?.let { return it }
        val value = runCatching {
            PinyinHelper.toHanyuPinyinStringArray(ch, format)?.firstOrNull()
        }.getOrNull().orEmpty()
        cache[ch] = value
        return value
    }

    /** 全拼，作为排序键；顺带用于「anba 找安爸」这种全拼搜索。 */
    fun fullOf(name: String): String = buildString {
        for (ch in name.trim()) {
            if (ch.isWhitespace()) continue
            append(syllableOf(ch))
        }
    }

    /** 首字母。西文取首字母大写，汉字取拼音首字母，其余归到 #。 */
    fun letterOf(name: String): Char {
        val first = name.trim().firstOrNull() ?: return '#'
        if (first.code < 128) {
            return if (first.isLetter()) first.uppercaseChar() else '#'
        }
        return syllableOf(first).firstOrNull()?.uppercaseChar() ?: '#'
    }

    /**
     * 姓名的 T9 码：**取全拼再逐字母映射**，不是逐字首字母。
     *
     * 这是按原版实测改的（FNE-AN00）：
     * - 输入 `22` 命中「蔡森林」（caisenlin → 224736…）、「豹」（bao → 226），但不命中「安爸」；
     * - 输入 `26` 命中「张智博」（zhang → 94264，含 AN）、「安装净水器」（an → 26），同样没有安爸。
     * 按首字母拼（安爸 → ab → 22）就解释不了这个结果。
     */
    fun t9Of(name: String): String = buildString {
        for (ch in fullOf(name)) {
            when (ch) {
                in 'a'..'c' -> append('2')
                in 'd'..'f' -> append('3')
                in 'g'..'i' -> append('4')
                in 'j'..'l' -> append('5')
                in 'm'..'o' -> append('6')
                in 'p'..'s' -> append('7')
                in 't'..'v' -> append('8')
                in 'w'..'z' -> append('9')
                else -> Unit
            }
        }
    }
}
