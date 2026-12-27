package app.nova.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** Which reading to prefer when someone says "at 5" without am or pm. */
enum class Bias { ALARM, REMINDER }

/** A time found inside a sentence, and the sentence with the time words removed. */
data class TimeHit(val at: LocalDateTime, val rest: String, val exact: Boolean)

enum class DayPart { AM, PM, NIGHT }

object Times {
    private val ic = RegexOption.IGNORE_CASE

    private const val UNIT = "(?:seconds?|secs?|minutes?|mins?|hours?|hrs?|days?|weeks?)"
    private const val AMOUNT = "(?:\\d+(?:\\.\\d+)?|half an?|an?|a couple of|a few)"
    private const val PIECE = "$AMOUNT\\s+(?:and a half\\s+)?$UNIT(?:\\s+and a half)?"
    private const val SPAN = "$PIECE(?:\\s*(?:,|and)?\\s*$PIECE)*"

    private val piece = Regex("($AMOUNT)\\s+(and a half\\s+)?($UNIT)(\\s+and a half)?", ic)
    private val span = Regex("\\b$SPAN", ic)
    private val relative = Regex("\\b(?:in|after)\\s+($SPAN)(?:\\s+from now)?\\b|\\b($SPAN)\\s+from now\\b", ic)

    private const val MERIDIEM = "(am|pm|a\\.m\\.?|p\\.m\\.?)"
    private const val PREFIX = "(?:\\b(?:at|by|for|around|on)\\s+)?"
    private val named = Regex("$PREFIX\\b(noon|midday|midnight)\\b", ic)
    private val halfPast = Regex("$PREFIX\\bhalf past (\\d{1,2})\\b(?:\\s*$MERIDIEM(?!\\w))?", ic)
    private val quarter = Regex("$PREFIX\\b(?:a )?quarter (past|to) (\\d{1,2})\\b(?:\\s*$MERIDIEM(?!\\w))?", ic)
    private val pastTo = Regex("$PREFIX\\b(\\d{1,2})(?: minutes?)? (past|to) (\\d{1,2})\\b(?:\\s*$MERIDIEM(?!\\w))?", ic)
    private val withMeridiem = Regex("$PREFIX\\b(\\d{1,2})(?:[:.\\s](\\d{2}))?\\s*$MERIDIEM(?!\\w)", ic)
    private val clock = Regex("$PREFIX\\b(\\d{1,2}):(\\d{2})\\b", ic)
    private val oClock = Regex("$PREFIX\\b(\\d{1,2})\\s*o'?\\s?clock\\b", ic)
    private val prefixed = Regex("\\b(?:at|by|for|around)\\s+(\\d{1,2})(?:[\\s.](\\d{2}))?\\b(?!\\s*(?:$UNIT|percent|%|people|\\d))", ic)
    private val bare = Regex("\\b(\\d{1,2})(?:\\s(\\d{2}))?\\b", ic)
    private val dayPart = Regex("\\b(?:in the |this |at )?(morning|afternoon|evening|night|tonight)\\b", ic)

    private const val WEEKDAY = "(monday|tuesday|wednesday|thursday|friday|saturday|sunday)"
    private const val MONTH =
        "(january|february|march|april|may|june|july|august|september|october|november|december)"
    private val dayAfterTomorrow = Regex("\\b(?:the )?day after tomorrow\\b", ic)
    private val tomorrow = Regex("\\btomorrow\\b", ic)
    private val today = Regex("\\btoday\\b", ic)
    private val weekday = Regex("\\b(?:on |this |next )?$WEEKDAY\\b", ic)
    private val dayMonth = Regex("\\b(?:on )?(?:the )?(\\d{1,2})(?:st|nd|rd|th)?(?: of)? $MONTH\\b", ic)
    private val monthDay = Regex("\\b(?:on )?$MONTH (?:the )?(\\d{1,2})(?:st|nd|rd|th)?\\b(?!:)", ic)

    /** Spoken digits, "a m" → "am", "7 oh 5" → "7:05". */
    fun prepare(raw: String): String = Numbers.digitize(raw)
        .replace(Regex("\\b([ap]) m\\b", ic), "$1m")
        .replace(Regex("\\b(\\d{1,2}) (?:oh|o) (\\d)\\b", ic), "$1:0$2")

    /** Length in seconds of phrases such as "an hour and a half" or "1 hour 20 minutes". */
    fun duration(raw: String): Int? {
        val match = span.find(prepare(raw)) ?: return null
        return seconds(match.value)
    }

    private fun seconds(text: String): Int? {
        var total = 0.0
        for (m in piece.findAll(text)) {
            val amount = m.groupValues[1].lowercase()
            var value = when {
                amount.startsWith("half") -> 0.5
                amount == "a" || amount == "an" -> 1.0
                amount == "a couple of" -> 2.0
                amount == "a few" -> 3.0
                else -> amount.toDouble()
            }
            if (m.groupValues[2].isNotEmpty() || m.groupValues[4].isNotEmpty()) value += 0.5
            val unit = m.groupValues[3].lowercase()
            total += value * when {
                unit.startsWith("s") -> 1
                unit.startsWith("m") -> 60
                unit.startsWith("h") -> 3600
                unit.startsWith("d") -> 86_400
                else -> 604_800
            }
        }
        return total.toInt().takeIf { it > 0 }
    }

    /** Finds a moment in [raw]. With [Bias.ALARM] a lone number counts as an hour. */
    fun find(raw: String, now: LocalDateTime, bias: Bias): TimeHit? {
        var text = prepare(raw)
        fun cut(range: IntRange) {
            text = text.removeRange(range).replace(Regex("\\s+"), " ").trim()
        }

        relative.find(text)?.let { m ->
            val length = seconds(m.groupValues[1].ifEmpty { m.groupValues[2] })
            if (length != null) {
                cut(m.range)
                return TimeHit(now.plusSeconds(length.toLong()).withNano(0), text, exact = true)
            }
        }

        var date: LocalDate? = null
        fun takeDate(regex: Regex, make: (MatchResult) -> LocalDate?) {
            if (date != null) return
            val m = regex.find(text) ?: return
            date = make(m) ?: return
            cut(m.range)
        }
        takeDate(dayAfterTomorrow) { now.toLocalDate().plusDays(2) }
        takeDate(tomorrow) { now.toLocalDate().plusDays(1) }
        takeDate(today) { now.toLocalDate() }
        takeDate(dayMonth) { m -> calendarDate(m.groupValues[1], m.groupValues[2], now) }
        takeDate(monthDay) { m -> calendarDate(m.groupValues[2], m.groupValues[1], now) }
        takeDate(weekday) { m ->
            now.toLocalDate().with(TemporalAdjusters.next(DayOfWeek.valueOf(m.groupValues[1].uppercase())))
        }

        var part: DayPart? = null
        var partWord: String? = null
        dayPart.find(text)?.let { m ->
            partWord = m.groupValues[1].lowercase()
            part = when (partWord) {
                "morning" -> DayPart.AM
                "afternoon", "evening" -> DayPart.PM
                else -> DayPart.NIGHT
            }
            cut(m.range)
        }

        var hour = -1
        var minute = 0
        fun meridiem(value: String) {
            if (value.isNotEmpty()) part = if (value.startsWith("a", true)) DayPart.AM else DayPart.PM
        }
        fun take(regex: Regex, read: (MatchResult) -> Unit) {
            if (hour >= 0) return
            val m = regex.find(text) ?: return
            read(m)
            if (hour > 24 || minute > 59) {
                hour = -1
                minute = 0
            } else {
                cut(m.range)
            }
        }
        take(named) { m ->
            if (m.groupValues[1].equals("midnight", true)) {
                hour = 12
                part = DayPart.AM
            } else {
                hour = 12
                part = DayPart.PM
            }
        }
        take(halfPast) { m ->
            hour = m.groupValues[1].toInt()
            minute = 30
            meridiem(m.groupValues[2])
        }
        fun offset(minutes: Int, direction: String, base: Int) {
            if (direction.equals("past", true)) {
                hour = base
                minute = minutes
            } else {
                hour = if (base == 1) 12 else base - 1
                minute = 60 - minutes
            }
        }
        take(quarter) { m ->
            offset(15, m.groupValues[1], m.groupValues[2].toInt())
            meridiem(m.groupValues[3])
        }
        take(pastTo) { m ->
            offset(m.groupValues[1].toInt(), m.groupValues[2], m.groupValues[3].toInt())
            meridiem(m.groupValues[4])
        }
        take(withMeridiem) { m ->
            hour = m.groupValues[1].toInt()
            minute = m.groupValues[2].toIntOrNull() ?: 0
            meridiem(m.groupValues[3])
        }
        take(clock) { m ->
            hour = m.groupValues[1].toInt()
            minute = m.groupValues[2].toInt()
        }
        take(oClock) { m -> hour = m.groupValues[1].toInt() }
        take(prefixed) { m ->
            hour = m.groupValues[1].toInt()
            minute = m.groupValues[2].toIntOrNull() ?: 0
        }
        if (bias == Bias.ALARM) take(bare) { m ->
            hour = m.groupValues[1].toInt()
            minute = m.groupValues[2].toIntOrNull() ?: 0
        }

        if (hour < 0) {
            if (date == null && part == null) return null
            val time = when (partWord) {
                "morning", null -> LocalTime.of(9, 0)
                "afternoon" -> LocalTime.of(15, 0)
                "evening" -> LocalTime.of(18, 0)
                else -> LocalTime.of(20, 0)
            }
            var at = (date ?: now.toLocalDate()).atTime(time)
            if (!at.isAfter(now)) at = if (date == now.toLocalDate()) now.plusHours(1).withSecond(0).withNano(0) else at.plusDays(1)
            return TimeHit(at, text, exact = false)
        }
        return TimeHit(resolve(hour, minute, part, date, now, bias), text, exact = true)
    }

    private fun calendarDate(day: String, month: String, now: LocalDateTime): LocalDate? = runCatching {
        val m = java.time.Month.valueOf(month.uppercase())
        val d = LocalDate.of(now.year, m, day.toInt())
        if (d.isBefore(now.toLocalDate())) d.plusYears(1) else d
    }.getOrNull()

    /** Turns a spoken hour into a real moment, filling in am/pm and the day when they were left out. */
    fun resolve(hour: Int, minute: Int, part: DayPart?, date: LocalDate?, now: LocalDateTime, bias: Bias): LocalDateTime {
        val base = date ?: now.toLocalDate()
        val twelve = hour % 12
        if (hour == 0 || hour > 12) {
            val at = if (hour == 24) base.plusDays(1).atTime(0, minute) else base.atTime(hour, minute)
            return if (date == null && !at.isAfter(now)) at.plusDays(1) else at
        }
        val at = when (part) {
            DayPart.AM -> base.atTime(twelve, minute)
            DayPart.PM -> base.atTime(twelve + 12, minute)
            // "2 at night" and "12 at night" fall after midnight; "9 at night" is before it.
            DayPart.NIGHT -> if (hour == 12 || hour <= 4) base.plusDays(1).atTime(twelve, minute) else base.atTime(twelve + 12, minute)
            null -> {
                val morning = base.atTime(twelve, minute)
                val evening = base.atTime(twelve + 12, minute)
                when {
                    base == now.toLocalDate() ->
                        listOf(morning, evening).firstOrNull { it.isAfter(now) } ?: morning.plusDays(1)
                    hour == 12 -> evening
                    bias == Bias.REMINDER && hour <= 6 -> evening
                    else -> morning
                }
            }
        }
        return if (date == null && !at.isAfter(now)) at.plusDays(1) else at
    }

    private val weekdays = setOf(
        DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
    )
    private val weekend = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
    private val everyDay = Regex("\\b(?:every ?day|daily|each day|every (?:morning|evening|night))\\b", ic)
    private val everyWeekday = Regex("\\b(?:on |every )?weekdays?\\b", ic)
    private val everyWeekend = Regex("\\b(?:on |every )?weekends?\\b", ic)
    private val everyNamed = Regex("\\bevery ((?:$WEEKDAY(?:,| and|\\s)*)+)", ic)

    /** Repeat days for alarms: "every day", "weekdays", "every Monday and Friday". */
    fun repeatDays(text: String): Set<DayOfWeek> = when {
        everyWeekday.containsMatchIn(text) -> weekdays
        everyWeekend.containsMatchIn(text) -> weekend
        everyDay.containsMatchIn(text) -> DayOfWeek.entries.toSet()
        else -> everyNamed.find(text)?.let { m ->
            Regex(WEEKDAY, ic).findAll(m.value).map { DayOfWeek.valueOf(it.value.uppercase()) }.toSet()
        }.orEmpty()
    }

    /** The first of [days] on which [time] is still to come. */
    fun nextOn(time: LocalTime, days: Set<DayOfWeek>, now: LocalDateTime): LocalDateTime =
        (0L..7L).map { now.toLocalDate().plusDays(it).atTime(time) }.first { it.isAfter(now) && (days.isEmpty() || it.dayOfWeek in days) }

    /** The day of [at], but only when an ordinary alarm for that time would ring on an earlier day. */
    internal fun laterThanNext(at: LocalDateTime?, now: LocalDateTime): LocalDate? =
        at?.toLocalDate()?.takeIf { it.isAfter(nextOn(at.toLocalTime(), emptySet(), now).toLocalDate()) }
}
