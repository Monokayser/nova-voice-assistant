package app.nova.core

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** "What time is it in London?", worked out on the phone from Android's own time zones. */
internal object WorldTime {
    private val asked = Regex("^(?:what(?:'s| is)?\\s+(?:the\\s+)?(?:current\\s+)?time(?:\\s+is it)?(?:\\s+now)?|time|current time)\\s+in\\s+(?:the\\s+)?(.+?)(?:\\s+(?:now|right now))?$", RegexOption.IGNORE_CASE)

    /** Places people name that are not themselves a time zone. */
    private val also = mapOf(
        "bangladesh" to "Asia/Dhaka", "chittagong" to "Asia/Dhaka", "chattogram" to "Asia/Dhaka", "sylhet" to "Asia/Dhaka",
        "india" to "Asia/Kolkata", "delhi" to "Asia/Kolkata", "new delhi" to "Asia/Kolkata", "mumbai" to "Asia/Kolkata", "chennai" to "Asia/Kolkata", "bangalore" to "Asia/Kolkata",
        "pakistan" to "Asia/Karachi", "lahore" to "Asia/Karachi", "islamabad" to "Asia/Karachi", "nepal" to "Asia/Kathmandu",
        "china" to "Asia/Shanghai", "beijing" to "Asia/Shanghai", "japan" to "Asia/Tokyo", "korea" to "Asia/Seoul", "south korea" to "Asia/Seoul", "malaysia" to "Asia/Kuala_Lumpur", "thailand" to "Asia/Bangkok",
        "saudi arabia" to "Asia/Riyadh", "saudi" to "Asia/Riyadh", "mecca" to "Asia/Riyadh", "makkah" to "Asia/Riyadh", "medina" to "Asia/Riyadh", "jeddah" to "Asia/Riyadh",
        "uae" to "Asia/Dubai", "abu dhabi" to "Asia/Dubai", "oman" to "Asia/Muscat", "doha" to "Asia/Qatar",
        "uk" to "Europe/London", "england" to "Europe/London", "britain" to "Europe/London", "manchester" to "Europe/London", "birmingham" to "Europe/London", "scotland" to "Europe/London",
        "germany" to "Europe/Berlin", "munich" to "Europe/Berlin", "frankfurt" to "Europe/Berlin", "france" to "Europe/Paris", "italy" to "Europe/Rome", "milan" to "Europe/Rome", "spain" to "Europe/Madrid", "barcelona" to "Europe/Madrid", "turkey" to "Europe/Istanbul",
        "washington" to "America/New_York", "boston" to "America/New_York", "miami" to "America/New_York", "atlanta" to "America/New_York", "new york city" to "America/New_York",
        "california" to "America/Los_Angeles", "san francisco" to "America/Los_Angeles", "seattle" to "America/Los_Angeles", "las vegas" to "America/Los_Angeles", "texas" to "America/Chicago", "houston" to "America/Chicago", "dallas" to "America/Chicago",
        "montreal" to "America/Toronto", "ottawa" to "America/Toronto",
    )
    private val cities by lazy { ZoneId.getAvailableZoneIds().filter { '/' in it && !it.startsWith("Etc") && !it.startsWith("SystemV") }.associateBy { it.substringAfterLast('/').replace('_', ' ').lowercase() } }

    fun answer(said: String, now: () -> LocalDateTime, home: ZoneId = ZoneId.systemDefault()): String? {
        val place = asked.find(said)?.groupValues?.get(1)?.trim() ?: return null
        val zone = (also[place.lowercase()] ?: cities[place.lowercase()])?.let(ZoneId::of) ?: return null
        val here = now()
        val there = here.atZone(home).withZoneSameInstant(zone).toLocalDateTime()
        val day = when (ChronoUnit.DAYS.between(here.toLocalDate(), there.toLocalDate())) {
            0L -> ""
            1L -> " tomorrow"
            else -> " yesterday"
        }
        val name = place.split(' ').joinToString(" ") { word -> if (word.lowercase() in setOf("uk", "uae")) word.uppercase() else word.replaceFirstChar { it.uppercase() } }
        return "It's ${there.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))}$day in $name."
    }
}
