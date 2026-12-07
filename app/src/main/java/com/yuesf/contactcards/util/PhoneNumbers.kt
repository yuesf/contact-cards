package com.yuesf.contactcards.util

/** 号码的归一化与展示格式。 */
object PhoneNumbers {

    /** 只留数字，用于比较和搜索。 */
    fun digits(raw: String): String = raw.filter { it.isDigit() }

    /**
     * 匹配键：取后 7 位。
     * 国内手机号 11 位、固话带区号 11~12 位，单双卡/国家码前缀都能对齐；
     * 短号（如 760）不足 7 位时原样返回。
     */
    fun matchKey(raw: String): String {
        val d = digits(raw)
        return if (d.length > 7) d.takeLast(7) else d
    }

    /**
     * 跳字匹配（保留但**不再用于键盘匹配**）。
     *
     * 原版实测只做连续包含：输入 `154` 时 `152 5564 3145` 不出现，而跳字匹配会命中它，
     * 结果列表会从 6 条涨到几十条。所以 `findMatches` 用 `digits().contains(typed)`。
     */
    fun looseMatch(raw: String, typed: String): Boolean {
        if (typed.isEmpty()) return false
        val d = digits(raw)
        var matched = 0
        for (ch in d) {
            if (ch == typed[matched]) {
                matched++
                if (matched == typed.length) return true
            }
        }
        return false
    }

    /**
     * 号码分组，照原版的规则：先认出「号首」长度，剩下的从右往左每 4 位切。
     *
     * 号首：010 / 02x 是 3 位区号，其余 0 开头 11 位是 4 位区号（0512、0597…），
     * 手机 1xx 取前 3 位，400/800 十位取前 3 位。
     *
     * 这样 02138346281 → 021 3834 6281，05973097756 → 0597 309 7756，
     * 4001011738 → 400 101 1738，全部与原版一致。
     */
    fun format(raw: String): String {
        val d = digits(raw)
        val head = when {
            d.length == 11 && d.startsWith("010") -> 3
            d.length == 11 && d.startsWith("02") -> 3
            d.length == 11 && d.startsWith("0") -> 4
            d.length == 11 -> 3
            d.length == 10 && (d.startsWith("400") || d.startsWith("800")) -> 3
            else -> return raw
        }
        val rest = d.substring(head)
        val tail = rest.takeLast(4)
        val mid = rest.dropLast(4)
        return if (mid.isEmpty()) "${d.substring(0, head)} $tail" else "${d.substring(0, head)} $mid $tail"
    }
}
