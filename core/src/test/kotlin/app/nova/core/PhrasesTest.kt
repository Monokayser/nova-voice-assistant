package app.nova.core

import app.nova.core.Command.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Everyday wordings that were once misunderstood. Saturday 26 December 2026, three in the afternoon. */
class PhrasesTest {
    private val now = LocalDateTime.of(2026, 12, 26, 15, 0)
    private val english = English({ now })
    private val bangla = Bangla({ now })

    private fun check(parse: (String) -> Command, vararg cases: Pair<String, Command>) = assertEquals("", cases.mapNotNull { (said, want) ->
        parse(said).let { got -> if (got == want) null else "\"$said\"\n    want $want\n    got  $got" }
    }.joinToString("\n"))

    private val daily = DayOfWeek.entries.toSet()
    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime.of(2026, 12, day, hour, minute)

    @Test fun stoppingIsNotStarting() = check(
        english::parse,
        "cancel the timer" to ShowTimers, "stop the timer" to ShowTimers, "show my timers" to ShowTimers, "timer 10 minutes" to SetTimer(600), "start a two minute timer" to SetTimer(120),
        "delete my reminders" to ClearReminders, "what alarms do i have" to ShowAlarms, "cancel my alarm" to ShowAlarms,
        "turn off the phone" to Screen(ScreenAction.POWER), "restart the phone" to Screen(ScreenAction.POWER), "lock the phone" to Screen(ScreenAction.LOCK), "turn off the screen" to Screen(ScreenAction.LOCK),
        "close youtube" to Screen(ScreenAction.HOME), "close" to Stop, "turn off the flashlight" to Flashlight(false),
    )

    @Test fun repeatsAndLaterDays() = check(
        english::parse,
        "remind me to take medicine every day at 9" to Remind("take medicine", at(27, 9), daily),
        "remind me every monday at 8 to take the bins out" to Remind("take the bins out", at(28, 8), setOf(DayOfWeek.MONDAY)),
        "remind me to stretch every morning" to Remind("stretch", at(27, 9), daily),
        "remind me to pay rent tomorrow" to Remind("pay rent", at(27, 9)),
        "set an alarm for 7 am tomorrow" to SetAlarm(LocalTime.of(7, 0)),
        "set an alarm for 7 am on wednesday" to SetAlarm(LocalTime.of(7, 0), on = LocalDate.of(2026, 12, 30)),
        "set an alarm for 5 pm tomorrow" to SetAlarm(LocalTime.of(17, 0), on = LocalDate.of(2026, 12, 27)),
    )

    @Test fun ordinaryWordings() = check(
        english::parse,
        "turn the volume down a bit" to Volume(Level.Down), "turn it up a little" to Volume(Level.Up), "turn the ringer on" to Ringer(RingerMode.NORMAL),
        "is it hot outside" to Weather(), "how cold will it be tomorrow in sylhet" to Weather("sylhet", Day.TOMORROW), "is it going to be windy tomorrow" to Weather(day = Day.TOMORROW),
        "do i have any missed calls" to CallHistory, "call back" to CallHistory, "redial" to CallHistory, "call backstage" to Call("backstage"),
        "do i have anything tomorrow" to ReadAgenda(Day.TOMORROW), "add milk to my shopping list" to AddNote("Shopping list: milk"),
        "schedule a dentist appointment on friday at 10" to AddEvent("Dentist appointment", LocalDateTime.of(2027, 1, 1, 10, 0)),
        "add a meeting with sam tomorrow at 3" to AddEvent("Meeting with sam", at(27, 15)), "what's the news" to WebSearch("latest news"),
        "is it true that cats sleep all day" to Ask("is it true that cats sleep all day"),
    )

    @Test fun timeElsewhere() {
        val home = ZoneId.of("Asia/Dhaka")
        assertEquals("It's 9:00 AM in London.", WorldTime.answer("what time is it in london", { now }, home))
        assertEquals("It's 4:00 AM in New York.", WorldTime.answer("time in new york", { now }, home))
        assertEquals("It's 12:30 AM tomorrow in Tokyo.", WorldTime.answer("what's the time in tokyo now", { now.withHour(21).withMinute(30) }, home))
        assertEquals(null, WorldTime.answer("what time is it in narnia", { now }, home))
        assertEquals(TellTime, english.parse("what time is it"))
    }

    @Test fun banglaWordings() = check(
        bangla::parse,
        "টর্চ জ্বালাও আর ৫ মিনিটের টাইমার দাও" to Several(listOf(Flashlight(true), SetTimer(300))),
        "ফোন সাইলেন্ট করো এবং সকাল ৭টায় অ্যালার্ম দাও" to Several(listOf(Ringer(RingerMode.SILENT), SetAlarm(LocalTime.of(7, 0)))),
        "রহিমকে মেসেজ পাঠাও আমি আর করিম আসছি" to SendMessage("রহিম", "আমি আর করিম আসছি"),
        "টাইমার বন্ধ করো" to ShowTimers, "সব রিমাইন্ডার মুছে ফেলো" to ClearReminders, "মিসড কল আছে কি" to CallHistory,
        "রহিমের সাথে কথা বলতে চাই" to Call("রহিম"), "মায়ের সাথে কথা বলব" to Call("মা"), "রহিমকে লিখো আমি আসছি" to SendMessage("রহিম", "আমি আসছি"),
        "রহিমকে হোয়াটসঅ্যাপে লিখো আমি বাইরে" to SendMessage("রহিম", "আমি বাইরে", Channel.WHATSAPP),
        "ইউটিউব ওপেন কর" to OpenApp("ইউটিউব"), "ইউটিউব বন্ধ করো" to Screen(ScreenAction.HOME), "ফোন বন্ধ করো" to Screen(ScreenAction.POWER),
        "৬টায় ঘুম থেকে তুলে দিও" to SetAlarm(LocalTime.of(18, 0)), "প্রতিদিন সকাল ৬টায় অ্যালার্ম দাও" to SetAlarm(LocalTime.of(6, 0), daily),
        "প্রতিদিন রাত ৯টায় ওষুধ খেতে মনে করিয়ে দিও" to Remind("ওষুধ খেতে", at(26, 21), daily),
        "প্রতি শুক্রবার সকাল ৮টায় বাজার করতে মনে করিয়ে দিও" to Remind("বাজার করতে", LocalDateTime.of(2027, 1, 1, 8, 0), setOf(DayOfWeek.FRIDAY)),
        "আলো বাড়াও" to Brightness(Level.Up), "আলো জ্বালাও" to Flashlight(true), "নিচে নামাও" to Screen(ScreenAction.SCROLL_DOWN),
        "গুলশান কীভাবে যাব" to Navigate("গুলশান"), "আজ আমার কী কাজ আছে" to ReadAgenda(Day.TODAY), "আজকের খবর" to WebSearch("আজকের খবর"),
        "তেত্রিশ মিনিটের টাইমার দাও" to SetTimer(1980),
    )

    @Test fun banglaSums() = check(
        bangla::parse,
        "২৫ গুণ ৪ কত" to Answer("উত্তর 100।"), "পাঁচ আর সাত যোগ করলে কত" to Answer("উত্তর 12।"), "১০০ কে ৮ দিয়ে ভাগ করলে কত হয়" to Answer("উত্তর 12.5।"),
        "৫০ থেকে ১৮ বাদ দিলে কত" to Answer("উত্তর 32।"), "২৪০ এর ১৫ শতাংশ কত" to Answer("উত্তর 36।"), "৫ ভাগ ০ কত" to Answer("এর উত্তর হয় না।"),
    )

    @Test fun lockedPhoneWaitsForTheClockApp() = assertTrue(SetAlarm(LocalTime.NOON).needsUnlock && SetTimer(60).needsUnlock && !Flashlight(true).needsUnlock)
}
