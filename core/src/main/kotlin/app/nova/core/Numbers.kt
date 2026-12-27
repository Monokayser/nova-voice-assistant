package app.nova.core

/** Turns spoken numbers into digits. Offline speech recognition returns words, not figures. */
object Numbers {
    private val units = listOf(
        "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
        "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen",
    ).withIndex().associate { (value, word) -> word to value.toLong() }

    private val tens = listOf("twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")
        .withIndex().associate { (index, word) -> word to (index + 2) * 10L }

    private val scales = mapOf(
        "thousand" to 1_000L, "lakh" to 100_000L, "million" to 1_000_000L,
        "crore" to 10_000_000L, "billion" to 1_000_000_000L,
    )

    private val hyphen = Regex("(?<=[A-Za-z])-(?=[A-Za-z])")
    private val spaces = Regex("\\s+")
    private val decimal = Regex("(\\d+) point (\\d+(?: \\d)*)")

    fun digitize(text: String): String {
        val tokens = text.replace(hyphen, " ").trim().split(spaces)
        val out = ArrayList<String>(tokens.size)
        var i = 0
        while (i < tokens.size) {
            val number = read(tokens, i)
            if (number == null) {
                out += tokens[i++]
            } else {
                out += number.first.toString()
                i = number.second
            }
        }
        return out.joinToString(" ").replace(decimal) { m ->
            m.groupValues[1] + "." + m.groupValues[2].replace(" ", "")
        }
    }

    /** Reads one number starting at [start]; returns its value and the index after it. */
    private fun read(tokens: List<String>, start: Int): Pair<Long, Int>? {
        fun word(i: Int) = tokens.getOrNull(i)?.lowercase()?.trimEnd(',')
        fun isScale(w: String?) = w == "hundred" || w in scales

        var i = start
        var total = 0L
        var current = 0L
        var smallUsed = false
        var seen = false

        if (word(i) in setOf("a", "an") && isScale(word(i + 1))) {
            current = 1
            seen = true
            smallUsed = true
            i++
        }
        while (true) {
            val w = word(i) ?: break
            when {
                w in tens -> {
                    if (smallUsed) break
                    current += tens.getValue(w)
                    i++
                    val next = units[word(i)]
                    if (next != null && next in 1..9) {
                        current += next
                        i++
                    }
                    smallUsed = true
                }
                w in units -> {
                    if (smallUsed) break
                    current += units.getValue(w)
                    smallUsed = true
                    i++
                }
                w == "hundred" && seen && current in 1..99 -> {
                    current *= 100
                    smallUsed = false
                    i++
                }
                w in scales && seen && current > 0 -> {
                    total += current * scales.getValue(w)
                    current = 0
                    smallUsed = false
                    i++
                }
                w == "and" && seen && !smallUsed && (word(i + 1) in units || word(i + 1) in tens) -> i++
                else -> break
            }
            seen = true
        }
        return if (seen) (total + current) to i else null
    }

    fun format(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return value.toString()
        val rounded = Math.round(value * 10_000) / 10_000.0
        return if (rounded == Math.floor(rounded) && Math.abs(rounded) < 1e15) {
            rounded.toLong().toString()
        } else {
            java.math.BigDecimal.valueOf(rounded).stripTrailingZeros().toPlainString()
        }
    }
}
