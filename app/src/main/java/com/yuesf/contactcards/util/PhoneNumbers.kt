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

    /** 跳字匹配：typed 的每个数字按顺序出现在号码里即可（原版按这个规则出匹配列表）。 */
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

    /** 11 位按 3-4-4 分组（手机号与带区号固话同一个规则），400/800 十位按 3-3-4。 */
    fun format(raw: String): String {
        val d = digits(raw)
        return when {
            d.length == 11 -> "${d.substring(0, 3)} ${d.substring(3, 7)} ${d.substring(7)}"
            d.length == 10 && (d.startsWith("400") || d.startsWith("800")) ->
                "${d.substring(0, 3)} ${d.substring(3, 6)} ${d.substring(6)}"

            else -> raw
        }
    }
}
