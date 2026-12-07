package com.yuesf.contactcards.util

import java.text.Collator
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * 中文取首字母。
 *
 * 注意：不要用 ICU 的 Han-Latin 转写来做这件事——实测 196 个姓名批量转写要 12 秒，
 * 首屏直接卡死。这里改用 Collator 的中文排序（zh 排序规则即拼音序）：
 * 预先给 23 个拼音首字母各放一个边界汉字，用比较结果判断字符落在哪个桶。
 * 每个字只算一次并缓存，196 人量级总耗时在 20ms 以内。
 */
object Pinyin {

    /** A..Z 中真实存在的拼音首字母，以及各自的边界字（该字母拼音序最小的常用字）。 */
    private val boundaries: List<Pair<Char, Char>> = listOf(
        'A' to '阿', 'B' to '八', 'C' to '擦', 'D' to '搭', 'E' to '蛾', 'F' to '发',
        'G' to '噶', 'H' to '哈', 'J' to '击', 'K' to '喀', 'L' to '拉', 'M' to '妈',
        'N' to '拿', 'O' to '哦', 'P' to '啪', 'Q' to '期', 'R' to '然', 'S' to '撒',
        'T' to '塌', 'W' to '挖', 'X' to '昔', 'Y' to '压', 'Z' to '匝',
    )

    private val collator: Collator by lazy { Collator.getInstance(Locale.CHINA) }
    private val cache = ConcurrentHashMap<Char, Char>()

    fun letterOf(name: String): Char {
        val first = name.trim().firstOrNull() ?: return '#'
        if (first.code < 128) {
            return if (first.isLetter()) first.uppercaseChar() else '#'
        }
        cache[first]?.let { return it }

        var result = '#'
        if (collator.compare(first.toString(), boundaries.first().second.toString()) >= 0) {
            for ((letter, boundary) in boundaries) {
                if (collator.compare(first.toString(), boundary.toString()) >= 0) {
                    result = letter
                } else {
                    break
                }
            }
        }
        cache[first] = result
        return result
    }

    /**
     * 姓名的 T9 码：逐字取首字母，再按九宫格映射成数字。
     * 「安爸」→ ab → 22，所以拨号盘上按 22 就能搜到。
     */
    fun t9Of(name: String): String = buildString {
        for (ch in name) {
            if (ch.isWhitespace()) continue
            when (val letter = letterOf(ch.toString())) {
                in 'A'..'C' -> append('2')
                in 'D'..'F' -> append('3')
                in 'G'..'I' -> append('4')
                in 'J'..'L' -> append('5')
                in 'M'..'O' -> append('6')
                in 'P'..'S' -> append('7')
                in 'T'..'V' -> append('8')
                in 'W'..'Z' -> append('9')
                else -> Unit
            }
        }
    }
}
