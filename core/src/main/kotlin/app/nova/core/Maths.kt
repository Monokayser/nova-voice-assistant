package app.nova.core

import kotlin.math.pow
import kotlin.math.sqrt

/** Spoken arithmetic: "what is 15 percent of 240", "12 times 8 plus 4", "square root of 81". */
object Maths {
    private val ic = RegexOption.IGNORE_CASE
    private val lead = Regex("^(?:what(?:'s| is| are)|whats|how much is|calculate|compute|work out|solve|tell me)\\s+", ic)
    private val words = listOf(
        Regex("\\b(?:percent|per cent) of\\b", ic) to " %of ",
        Regex("%\\s*of\\b", ic) to " %of ",
        Regex("\\b(?:the )?square root of\\b", ic) to " sqrt ",
        Regex("\\bto the power(?: of)?\\b", ic) to " ^ ",
        Regex("\\bsquared\\b", ic) to " ^ 2 ",
        Regex("\\bcubed\\b", ic) to " ^ 3 ",
        Regex("\\bdivided by\\b|\\bover\\b|÷", ic) to " / ",
        Regex("\\bmultiplied by\\b|\\btimes\\b|×", ic) to " * ",
        Regex("(?<=\\d)\\s*x\\s*(?=\\d)", ic) to " * ",
        Regex("\\bplus\\b|\\badded to\\b", ic) to " + ",
        Regex("\\bminus\\b|\\bsubtract\\b", ic) to " - ",
    )
    private val allowed = Regex("^(?:\\s|\\d+(?:\\.\\d+)?|%of|sqrt|[-+*/^()])+$")
    private val token = Regex("\\d+(?:\\.\\d+)?|%of|sqrt|[-+*/^()]")

    /** Returns the result, or null when [raw] is not plain arithmetic. */
    fun evaluate(raw: String): Double? {
        var text = Numbers.digitize(raw.trim().trimEnd('?', '.', '=')).replace(lead, "")
        text = text.replace(Regex("(?<=\\d),(?=\\d{3})"), "")
        for ((from, to) in words) text = text.replace(from, to)
        if (!allowed.matches(text)) return null
        val tokens = token.findAll(text).map { it.value }.toList()
        if (tokens.none { it == "sqrt" || it == "%of" || it in "+-*/^" } || tokens.none { it[0].isDigit() }) return null
        return runCatching { Reader(tokens).read() }.getOrNull()
    }

    private class Reader(private val tokens: List<String>) {
        private var i = 0
        private fun peek() = tokens.getOrNull(i)

        fun read(): Double = sum().also { check(i == tokens.size) }

        private fun sum(): Double {
            var value = product()
            while (true) value = when (peek()) {
                "+" -> { i++; value + product() }
                "-" -> { i++; value - product() }
                else -> return value
            }
        }

        private fun product(): Double {
            var value = power()
            while (true) value = when (peek()) {
                "*" -> { i++; value * power() }
                "/" -> { i++; value / power() }
                "%of" -> { i++; value / 100 * power() }
                else -> return value
            }
        }

        private fun power(): Double {
            val base = atom()
            if (peek() != "^") return base
            i++
            return base.pow(power())
        }

        private fun atom(): Double = when (val t = tokens[i++]) {
            "-" -> -atom()
            "sqrt" -> sqrt(atom())
            "(" -> sum().also { check(tokens[i++] == ")") }
            else -> t.toDouble()
        }
    }
}

/** Unit conversion: "convert 5 miles to km", "how many pounds in 3 kilos", "30 celsius in fahrenheit". */
object Units {
    private enum class Kind { LENGTH, MASS, VOLUME, SPEED, TEMPERATURE, TIME, DATA }
    private data class Unit(val name: String, val kind: Kind, val factor: Double)

    private val table: Map<String, Unit> = buildMap {
        fun add(name: String, kind: Kind, factor: Double, vararg spoken: String) {
            val unit = Unit(name, kind, factor)
            put(name, unit)
            spoken.forEach { put(it, unit) }
        }
        add("millimetres", Kind.LENGTH, 0.001, "mm", "millimeter", "millimeters", "millimetre")
        add("centimetres", Kind.LENGTH, 0.01, "cm", "centimeter", "centimeters", "centimetre")
        add("metres", Kind.LENGTH, 1.0, "m", "meter", "meters", "metre")
        add("kilometres", Kind.LENGTH, 1000.0, "km", "kilometer", "kilometers", "kilometre")
        add("inches", Kind.LENGTH, 0.0254, "inch")
        add("feet", Kind.LENGTH, 0.3048, "foot", "ft")
        add("yards", Kind.LENGTH, 0.9144, "yard")
        add("miles", Kind.LENGTH, 1609.344, "mile")
        add("grams", Kind.MASS, 0.001, "g", "gram")
        add("kilograms", Kind.MASS, 1.0, "kg", "kilo", "kilos", "kilogram", "kgs")
        add("pounds", Kind.MASS, 0.45359237, "pound", "lb", "lbs")
        add("ounces", Kind.MASS, 0.028349523125, "ounce", "oz")
        add("tonnes", Kind.MASS, 1000.0, "ton", "tons", "tonne")
        add("millilitres", Kind.VOLUME, 0.001, "ml", "milliliter", "milliliters", "millilitre")
        add("litres", Kind.VOLUME, 1.0, "l", "liter", "liters", "litre")
        add("gallons", Kind.VOLUME, 3.785411784, "gallon")
        add("cups", Kind.VOLUME, 0.2365882365, "cup")
        add("kilometres per hour", Kind.SPEED, 1 / 3.6, "km/h", "kmh", "kph", "kilometers per hour")
        add("miles per hour", Kind.SPEED, 0.44704, "mph")
        add("seconds", Kind.TIME, 1.0, "second")
        add("minutes", Kind.TIME, 60.0, "minute")
        add("hours", Kind.TIME, 3600.0, "hour")
        add("days", Kind.TIME, 86_400.0, "day")
        add("weeks", Kind.TIME, 604_800.0, "week")
        add("megabytes", Kind.DATA, 1.0, "mb", "megabyte")
        add("gigabytes", Kind.DATA, 1024.0, "gb", "gigabyte")
        add("degrees Celsius", Kind.TEMPERATURE, 0.0, "celsius", "degrees celsius", "degree celsius", "centigrade", "c")
        add("degrees Fahrenheit", Kind.TEMPERATURE, 1.0, "fahrenheit", "degrees fahrenheit", "degree fahrenheit", "f")
    }.mapKeys { it.key.lowercase() }

    private val names = table.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
    private val ic = RegexOption.IGNORE_CASE
    private val forward = Regex(
        "^(?:convert|what(?:'s| is| are)|how much is|change|turn)?\\s*(-?\\d+(?:\\.\\d+)?|an?)\\s*($names)\\s+(?:to|in|into|as)\\s+($names)$", ic,
    )
    private val howMany = Regex("^how many ($names) (?:are |is )?(?:there )?in (?:(-?\\d+(?:\\.\\d+)?|an?)\\s*)?($names)$", ic)

    fun convert(raw: String): String? {
        val text = Numbers.digitize(raw.trim().trimEnd('?', '.')).replace("°", " degrees ").replace(Regex("\\s+"), " ")
        val (amountText, fromName, toName) = forward.find(text)?.destructured?.let { (a, f, t) -> Triple(a, f, t) }
            ?: howMany.find(text)?.destructured?.let { (t, a, f) -> Triple(a, f, t) }
            ?: return null
        val amount = amountText.toDoubleOrNull() ?: 1.0
        val from = table[fromName.lowercase()] ?: return null
        val to = table[toName.lowercase()] ?: return null
        if (from.kind != to.kind) return null
        val value = when {
            from.kind != Kind.TEMPERATURE -> amount * from.factor / to.factor
            from == to -> amount
            to.factor == 1.0 -> amount * 9 / 5 + 32
            else -> (amount - 32) * 5 / 9
        }
        val shown = Numbers.format(Math.round(value * 100) / 100.0)
        return "${Numbers.format(amount)} ${from.name} is $shown ${to.name}"
    }
}
