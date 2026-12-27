package app.nova.core

import app.nova.core.Command.*
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

class BanglaTest {
    private val parser = Bangla({ NOW })

    private fun check(vararg cases: Pair<String, Command>) {
        val wrong = cases.mapNotNull { (said, want) ->
            val got = parser.parse(said)
            if (got == want) null else "\"$said\"\n    want $want\n    got  $got"
        }
        assertEquals("", wrong.joinToString("\n"))
    }

    @Test fun people() = check(
        "রহিমকে কল করো" to Call("রহিম"),
        "মাকে ফোন দাও" to Call("মা"),
        "রহিম ভাইকে একটা ফোন করো" to Call("রহিম ভাই"),
        "০১৭১২৩৪৫৬৭৮ নাম্বারে কল করো" to Call("01712345678"),
        "রহিমকে মেসেজ পাঠাও আমি আসছি" to SendMessage("রহিম", "আমি আসছি"),
        "মাকে বলো যে আমি দেরি করব" to SendMessage("মা", "আমি দেরি করব"),
        "করিমকে হোয়াটসঅ্যাপে মেসেজ দাও কাল দেখা হবে" to SendMessage("করিম", "কাল দেখা হবে", Channel.WHATSAPP),
        "রহিমকে মেসেজ দাও" to SendMessage("রহিম", null),
    )

    @Test fun time() = check(
        "সকাল ৭টায় অ্যালার্ম দাও" to SetAlarm(LocalTime.of(7, 0)),
        "সাড়ে ছয়টায় অ্যালার্ম সেট করো" to SetAlarm(LocalTime.of(18, 30)),
        "কাল সকাল সাড়ে ৭টায় এলার্ম দাও" to SetAlarm(LocalTime.of(7, 30)),
        "পৌনে ৮টায় রাতে অ্যালার্ম দাও" to SetAlarm(LocalTime.of(19, 45)),
        "৫ মিনিটের টাইমার দাও" to SetTimer(300),
        "দেড় ঘণ্টার টাইমার সেট করো" to SetTimer(5400),
        "আমাকে বিকাল ৫টায় ওষুধ খেতে মনে করিয়ে দাও" to Remind("ওষুধ খেতে", LocalDateTime.of(2026, 12, 26, 17, 0)),
        "১০ মিনিট পর চুলা বন্ধ করতে মনে করিয়ে দিও" to Remind("চুলা বন্ধ করতে", LocalDateTime.of(2026, 12, 26, 15, 10)),
        "এখন কয়টা বাজে" to TellTime,
        "আজকে কত তারিখ" to TellDate,
    )

    @Test fun device() = check(
        "টর্চ জ্বালাও" to Flashlight(true),
        "ফ্ল্যাশলাইট বন্ধ করো" to Flashlight(false),
        "ভলিউম ৫০ করো" to Volume(Level.Set(50)),
        "ভলিউম বাড়াও" to Volume(Level.Up),
        "সাউন্ড কমিয়ে দাও" to Volume(Level.Down),
        "ব্রাইটনেস কমাও" to Brightness(Level.Down),
        "ওয়াইফাই চালু করো" to OpenPanel(Panel.WIFI, true),
        "ব্লুটুথ বন্ধ করো" to OpenPanel(Panel.BLUETOOTH, false),
        "ফোন সাইলেন্ট করো" to Ringer(RingerMode.SILENT),
        "ব্যাটারি কত আছে" to TellBattery,
        "সেটিংস খোলো" to OpenPanel(Panel.ALL),
        "স্ক্রিনশট নাও" to Screen(ScreenAction.SCREENSHOT),
        "পেছনে যাও" to Screen(ScreenAction.BACK),
    )

    @Test fun rest() = check(
        "ইউটিউব খোলো" to OpenApp("ইউটিউব"),
        "ইউটিউবে রবীন্দ্রসংগীত চালাও" to Play("রবীন্দ্রসংগীত", "youtube"),
        "গান চালাও" to Media(MediaAction.PLAY),
        "গান বন্ধ করো" to Media(MediaAction.PAUSE),
        "গান আবার চালাও" to Media(MediaAction.PLAY),
        "ইউটিউব খুলে তুমি রবে নীরবে চালাও" to Play("তুমি রবে নীরবে", "youtube"),
        "স্পটিফাইয়ে তুমি রবে নীরবে খুঁজে চালাও" to Play("তুমি রবে নীরবে", "spotify"),
        "ইউটিউবে রান্না সার্চ করো" to Play("রান্না", "youtube", start = false),
        "স্পটিফাই থামাও" to Media(MediaAction.PAUSE, "spotify"),
        "পরের গান" to Media(MediaAction.NEXT),
        "আজকের আবহাওয়া কেমন" to Weather(),
        "ঢাকার আবহাওয়া কেমন" to Weather("ঢাকা"),
        "কাল বৃষ্টি হবে" to Weather(null, Day.TOMORROW),
        "গুলশান যাওয়ার রাস্তা দেখাও" to Navigate("গুলশান"),
        "গুগলে মোবাইলের দাম সার্চ করো" to WebSearch("মোবাইলের দাম"),
        "নোট লেখো দুধ কিনতে হবে" to AddNote("দুধ কিনতে হবে"),
        "আমার নোট পড়ো" to ReadNotes,
        "একটা ছবি তোলো" to Camera(CameraMode.PHOTO),
        "তুমি কে" to SmallTalk(Chat.WHO_ARE_YOU),
        "থামো" to Stop,
        "ইংরেজিতে কথা বলো" to SwitchLanguage(Lang.EN),
        "বাংলাদেশের রাজধানী কী" to Ask("বাংলাদেশের রাজধানী কী"),
        "open youtube" to OpenApp("youtube"),
    )
}
