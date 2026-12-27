package app.nova.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

/** Understands Bangla commands. Falls back to English, since many people mix the two. */
class Bangla(
    private val now: () -> LocalDateTime = LocalDateTime::now,
    private val english: English = English(now),
) {
    private companion object {
        /** Patterns go through the same clean-up as speech, so composed and split letters both match. */
        fun rx(pattern: String) = Regex(
            java.text.Normalizer.normalize(pattern, java.text.Normalizer.Form.NFC).replace("\u200D", "").replace("\u200C", ""),
            RegexOption.IGNORE_CASE,
        )

        const val DO = "(?:করো|কর|করুন|করে দাও|করে দিন|করে দে|দাও|দিন|দে|দিও|লাগাও|পাঠাও|পাঠান|পাঠাও তো)"
        const val ON = "(?:চালু|অন|জ্বালাও|জ্বালা|জ্বালান|জ্বালিয়ে|চালাও)"
        const val OFF = "(?:বন্ধ|অফ|নিভাও|নেভাও|নিভিয়ে|নিভান)"
        const val UP = "(?:বাড়াও|বাড়িয়ে|বাড়ান|বেশি)"
        const val DOWN = "(?:কমাও|কমিয়ে|কমান|কম)"

        val lead = rx("^(?:(?:হেই|হ্যালো|ওকে|এই|হাই)\\s+)?(?:নোভা|নভা|nova)[,! ]*")
        val please = rx("^(?:(?:প্লিজ|দয়া করে|একটু|আমাকে একটু)\\s+)+")

        val stop = rx("^(?:থামো|থাম|চুপ|চুপ করো|বাতিল|বাতিল করো|বাদ দাও|কিছু না|স্টপ|ক্যানসেল)$")
        val greeting = rx("^(?:হ্যালো|হাই|আসসালামু আলাইকুম|সালাম|নমস্কার|শুভ সকাল|শুভ সন্ধ্যা)$")
        val howAreYou = rx("^(?:তুমি |আপনি )?(?:কেমন আছ|কেমন আছো|কেমন আছেন|কী খবর|কি খবর)$")
        val thanks = rx("^(?:তোমাকে |আপনাকে |অনেক )*ধন্যবাদ$|^থ্যাংক ইউ$")
        val whoAreYou = rx("^(?:তুমি|আপনি) কে$|^(?:তোমার|আপনার) নাম (?:কী|কি)$")
        val help = rx("^(?:তুমি |আপনি )?(?:কী কী|কি কি|কী|কি) (?:করতে পার|করতে পারো|করতে পারেন|পারো)$|^সাহায্য(?: করো)?$|^হেল্প$")
        val joke = rx("(?:জোকস|জোক|কৌতুক)(?: (?:বলো|শোনাও|বলুন))?$")
        val coin = rx("কয়েন (?:টস|ফ্লিপ)|টস করো")
        val dice = rx("(?:ছক্কা|ডাইস) (?:মারো|চালো|রোল)")
        val english = rx("^ইংরেজি(?:তে)?(?: (?:কথা )?বলো| বলুন)?$|^ইংলিশ(?:ে)?(?: বলো)?$")
        val bangla = rx("^বাংলা(?:য়)?(?: (?:কথা )?বলো| বলুন)?$")

        val time = rx("^(?:এখন )?(?:সময় কত|কয়টা বাজে|ক'টা বাজে|কটা বাজে|কত বাজে|টাইম কত)(?: এখন)?$|^এখন কয়টা$")
        val date = rx("^(?:আজ|আজকে|আজকের)\\s*(?:কত তারিখ|তারিখ কত|কী বার|কি বার|তারিখ|কোন দিন)$|^তারিখ কত$")
        val battery = rx("ব্যাটারি|চার্জ (?:কত|আছে)")

        val flashlight = rx("(?:টর্চ|ফ্ল্যাশ ?লাইট|ফ্লাশ ?লাইট|ফ্ল্যাশ|লাইট|বাতি|আলো)")
        val volume = rx("(?:ভলিউম|ভলিয়ম|সাউন্ড|আওয়াজ|শব্দ)")
        val brightness = rx("(?:ব্রাইটনেস|উজ্জ্বলতা|আলো)")
        val on = rx("(?:^|\\s)$ON(?:\\s|$)")
        val off = rx("(?:^|\\s)$OFF(?:\\s|$)")
        val up = rx("(?:^|\\s)$UP(?:\\s|$)")
        val down = rx("(?:^|\\s)$DOWN(?:\\s|$)")
        val full = rx("(?:ফুল|সর্বোচ্চ|পুরো|ম্যাক্স)")
        val mute = rx("(?:মিউট|মিউট করো)")
        val silent = rx("সাইলেন্ট")
        val vibrate = rx("ভাইব্রে(?:ট|শন)")
        val normal = rx("(?:নরমাল|রিং) মোড")
        val dnd = rx("ডু নট ডিস্টার্ব|বিরক্ত করো না")
        val number = Regex("\\d{1,3}")

        val panels = listOf(
            rx("ওয়াই ?-?ফাই") to Panel.WIFI,
            rx("ব্লুটুথ") to Panel.BLUETOOTH,
            rx("(?:মোবাইল )?(?:ডাটা|ডেটা|ইন্টারনেট)") to Panel.MOBILE_DATA,
            rx("(?:এয়ারপ্লেন|ফ্লাইট|এরোপ্লেন) মোড") to Panel.AIRPLANE,
            rx("হটস্পট") to Panel.HOTSPOT,
            rx("(?:লোকেশন|জিপিএস)") to Panel.LOCATION,
        )
        val settings = rx("^(?:ফোনের )?সেটিংস?(?: (?:খোলো|খুলো|খুলুন|ওপেন করো|দেখাও))?$")

        val alarm = rx("(?:অ্যালার্ম|এলার্ম|আলার্ম)|(?:জাগিয়ে|ডেকে|উঠিয়ে|তুলে) (?:দিও|দাও|দেবে|দিন)|ঘুম থেকে (?:তুলো|তোলো|ডাকো|জাগাও|উঠাও|ওঠাও)")
        val showAlarms = rx("(?:অ্যালার্ম|এলার্ম|আলার্ম)(?:গুলো)? (?:দেখাও|বন্ধ|বাতিল|মুছ)")
        val timer = rx("(?:টাইমার|কাউন্টডাউন)")
        val showTimers = rx("টাইমার(?:টা|গুলো)? (?:দেখাও|বন্ধ|বাতিল|মুছ|থামাও)")
        val clearReminders = rx("^(?:আমার )?(?:সব )?রিমাইন্ডার(?:গুলো)? (?:মুছ|বাতিল|ডিলিট|বন্ধ)")
        val repeat = rx("(?:^|\\s)(?:প্রতিদিন|রোজ|প্রত্যেক দিন|প্রতি দিন)(?=\\s|$)")
        val repeatDay = rx("(?:^|\\s)(?:প্রতি|প্রত্যেক)\\s+(শনি|রবি|সোম|মঙ্গল|বুধ|বৃহস্পতি|শুক্র)(?:বারে?|বারের)?(?=\\s|$)")
        val remind = rx("(?:মনে করি(?:য়ে|য়ে) (?:দিও|দাও|দেবে|দিন|দিবা)|মনে করাও|রিমাইন্ডার(?: (?:দাও|সেট করো|দিন|সেট))?|রিমাইন্ড করো)")
        val listReminders = rx("^(?:আমার )?রিমাইন্ডার(?:গুলো)? (?:দেখাও|পড়ো|কী|কি)")

        val whatsapp = rx("(?:হোয়াটসঅ্যাপ|হোয়াটসএপ|হোয়াটস অ্যাপ|হোয়াটসঅ্যাপ|whatsapp)(?:ে|-এ| এ)?\\s*")
        val message = rx("^(.+?)\\s*কে\\s+(?:একটা\\s+|একটি\\s+)?(?:মেসেজ|ম্যাসেজ|এসএমএস|টেক্সট|বার্তা)\\s*(?:$DO|লেখো|লিখো)?\\s*(?:যে\\s+|বলো\\s+)?(.*)$")
        val tell = rx("^(.+?)\\s*কে\\s+(?:বলো|বলে দাও|জানাও|জানিয়ে দাও|লিখো|লেখো|লিখে দাও|লিখে পাঠাও)\\s+(?:যে\\s+)?(.+)$")
        val talkTo = rx("^(.+?)\\s*(?:য়ের|ের|এর|র)\\s+(?:সাথে|সঙ্গে)\\s+(?:একটু\\s+)?কথা\\s+(?:বলতে চাই|বলব|বলবো|বলাও|বলিয়ে দাও|বলতে হবে)$")
        val callHistory = rx("^(?:আমার )?(?:মিসড কল|মিস কল|কল লিস্ট|কল হিস্ট্রি|কল লগ)(?:\\s+(?:আছে|দেখাও|কি আছে|আছে কি|এসেছে|এসেছে কি))*$|^রিডায়াল(?: করো)?$")
        val call = rx("^(.+?)\\s*(?:কে|তে|-কে|নাম্বারে|নম্বরে)\\s+(?:একটা\\s+)?(?:ফোন|কল|ভয়েস কল)(?:\\s+$DO)?$")
        val callBare = rx("^(?:কাউকে\\s+)?(?:একটা\\s+)?(?:ফোন|কল)\\s+$DO$")
        val messageBare = rx("^(?:কাউকে\\s+)?(?:একটা\\s+|একটি\\s+)?(?:মেসেজ|ম্যাসেজ|এসএমএস|টেক্সট|বার্তা)\\s+(?:$DO|লেখো|লিখো)$")
        val callFirst = rx("^(?:ফোন|কল)\\s+$DO\\s+(.+?)\\s*(?:কে)?$")

        val pause = rx("^(?:গান|মিউজিক|ভিডিও)(?:টা)? (?:বন্ধ|থামাও|পজ|পস)(?: করো| করুন)?$|^পজ করো$")
        val next = rx("^পরের (?:গান|ভিডিও|টা)(?:টা)?(?: (?:চালাও|দাও|বাজাও))?$|^নেক্সট(?: গান)?$")
        val previous = rx("^আগের (?:গান|ভিডিও|টা)(?:টা)?(?: (?:চালাও|দাও|বাজাও))?$")
        val resume = rx("^(?:একটা )?(?:গান|মিউজিক) (?:চালাও|বাজাও|শোনাও|ছাড়ো|চালু করো|আবার চালাও|আবার চালু করো|চালিয়ে যাও)$|^আবার (?:গান )?(?:চালাও|বাজাও|চালু করো)$|^রিজিউম(?: করো)?$")
        const val PLAY = "(?:চালাও|বাজাও|শোনাও|ছাড়ো|চালিয়ে দাও)"
        const val FIND = "(?:সার্চ করো|খোঁজো|খুঁজে দাও|সার্চ দাও)"
        val playOn = rx("^(ইউটিউব|স্পটিফাই|youtube|spotify)(?:য়ে|য়ে|তে|ে|-এ| এ)?(?: (?:খুলে|খোলো(?: আর| এবং)?|ওপেন করে))?\\s+(.+?)\\s+(?:(?:সার্চ করে|খুঁজে|সার্চ দিয়ে) )?(?:$PLAY|দেখাও)$")
        val searchOn = rx("^(ইউটিউব|স্পটিফাই|youtube|spotify)(?:য়ে|য়ে|তে|ে|-এ| এ)?(?: (?:খুলে|খোলো(?: আর| এবং)?|ওপেন করে))?\\s+(.+?)\\s+$FIND$")
        val mediaIn = rx("^(ইউটিউব|স্পটিফাই|youtube|spotify)(?:ের|র)?\\s+(পরের গান|নেক্সট|আবার চালাও|(?:থামাও|থামান|পজ|পস|গান বন্ধ|গান থামাও)(?: করো| করুন)?)$")
        val play = rx("^(.+?)\\s+(?:বাজাও|শোনাও|গান চালাও|গান ছাড়ো)$")

        val notesRead = rx("^(?:আমার )?নোট(?:গুলো|গুলি|স)? (?:পড়ো|দেখাও|পড়ে শোনাও|শোনাও)$")
        val notesClear = rx("^(?:আমার )?(?:সব )?নোট(?:গুলো)? (?:মুছো|মুছে দাও|মুছে ফেলো|ডিলিট করো)$")
        val note = rx("^(?:একটা |একটি )?নোট (?:লেখো|লিখো|লিখে রাখো|নাও|করো|রাখো|করে রাখো)\\s*(?:যে )?(.*)$")
        val noteEnd = rx("^(.+?)\\s+(?:নোট করো|নোট করে রাখো|লিখে রাখো)$")

        val weather = rx("আবহাওয়া|বৃষ্টি|তাপমাত্রা|গরম কেমন|ঠান্ডা কেমন|ওয়েদার")
        val weatherCity = rx("^(?:আজ |আজকে |আজকের |আগামীকাল |কাল |কালকের )?(\\S+?)(?:র|ের|তে|ে|য়)\\s+(?:আজকের |আজ |কালকের |আগামীকালের )?(?:আবহাওয়া|তাপমাত্রা|ওয়েদার|বৃষ্টি)")
        val tomorrow = rx("আগামীকাল|কালকে|কালকের|(?:^|\\s)কাল(?:\\s|$)")
        val dayAfter = rx("পরশু(?:দিন)?")
        val todayWord = rx("(?:^|\\s)(?:আজ|আজকে|আজকের)(?=\\s|$)")

        val navigate = rx("^(.+?)\\s+(?:যাওয়ার|যাবার|যাওয়ার)\\s+(?:রাস্তা|পথ|ম্যাপ)(?:\\s+(?:দেখাও|বলো))?$|^(.+?)\\s+(?:নিয়ে চলো|যেতে চাই|রাস্তা দেখাও|নেভিগেট করো)$")
        val howToGo = rx("^(?:আমি\\s+)?(.+?)(?:ে|তে)?\\s+(?:কীভাবে|কিভাবে|কেমনে|কী করে|কি করে)\\s+(?:যাব|যাবো|যেতে হয়|যাওয়া যায়|যেতে পারি)$")
        val nearby = rx("^(?:আশেপাশে|কাছাকাছি|আশেপাশের|কাছের|কাছাকাছি কোনো)\\s+(?:কোনো\\s+)?(.+?)(?:\\s+(?:কোথায়|খোঁজো|দেখাও|আছে|খুঁজে দাও))*$")

        val search = rx("^(?:গুগলে?|ইন্টারনেটে|নেটে)\\s+(.+?)(?:\\s+(?:সার্চ|খোঁজ|খোঁজো|খুঁজে দাও)(?:\\s+$DO)?)?$|^(.+?)\\s+(?:সার্চ করো|খুঁজে দাও|খোঁজো|সার্চ দাও|গুগল করো)$|^সার্চ করো\\s+(.+)$")

        val selfie = rx("সেলফি")
        val video = rx("ভিডিও (?:করো|রেকর্ড|তোলো)")
        val photo = rx("(?:ছবি|ফটো) (?:তোলো|তুলো|তুলুন|তোল)|^ক্যামেরা(?: (?:খোলো|চালু করো|ওপেন করো|খুলো))?$")

        val agenda = rx("(?:ক্যালেন্ডার|আজকের কাজ|শিডিউল|মিটিং আছে|(?:কী|কি|কোনো) কাজ আছে|কাজ (?:কী|কি|আছে কি)|কোনো মিটিং)")
        val notifications = rx("নোটিফিকেশন(?:গুলো)? (?:পড়ো|পড়ে শোনাও|শোনাও|কী|কি|আছে)")
        val shade = rx("নোটিফিকেশন (?:দেখাও|খোলো)")

        val back = rx("^(?:পেছনে|পিছনে|ব্যাকে?|ফিরে) (?:যাও|চলো)$|^ব্যাক$")
        val home = rx("^হোম(?:ে|স্ক্রিনে| স্ক্রিনে)? (?:যাও|চলো)$|^হোম$")
        val scrollDown = rx("^(?:নিচে|নীচে) (?:স্ক্রল করো|যাও|নামো|নামাও)$|^স্ক্রল করো$")
        val scrollUp = rx("^(?:উপরে|ওপরে) (?:স্ক্রল করো|যাও|ওঠো|উঠো|ওঠাও|উঠাও)$")
        val screenshot = rx("স্ক্রিন ?শট")
        val lock = rx("(?:ফোন|স্ক্রিন) লক(?: করো)?$")
        val power = rx("^(?:ফোন|মোবাইল)(?:টা)? (?:বন্ধ|অফ|রিস্টার্ট|রিবুট)(?: $DO)?$")
        val news = rx("^(?:আজকের |সর্বশেষ |তাজা )?(?:খবর|সংবাদ)(?: (?:কী|কি|দেখাও|বলো|শোনাও|পড়ো))?$")
        val close = rx("^.+?(?:টা)?\\s+(?:বন্ধ|ক্লোজ) $DO$")

        val open = rx("^(.+?)(?:টা)?\\s+(?:অ্যাপ\\s+)?(?:খোলো|খোল|খুলো|খুলুন|খুলে দাও|খুলে দিন|ওপেন(?: $DO)?|চালু $DO|অন $DO)$|^(?:খোলো|ওপেন করো)\\s+(.+)$")
        val question = rx("(?:^|\\s)(?:কে|কী|কি|কেন|কবে|কোথায়|কত|কোন|কীভাবে|কিভাবে|কার|কেমন)(?:\\s|$)")

        val andJoin = rx("\\s*,\\s*|\\s+(?:আর|এবং|তারপর|তারপরে|এরপর|ও)\\s+")

        const val N = "(\\d+(?:\\.\\d+)?)"
        val plus = rx("যোগ|প্লাস|\\+")
        val minus = rx("বিয়োগ|মাইনাস|বাদ|-")
        val times = rx("গুণ|গুন|ইন্টু|×|\\*")
        const val WORK = "(যোগ|প্লাস|\\+|বিয়োগ|মাইনাস|বাদ|-|গুণ|গুন|ইন্টু|×|\\*|ভাগ|÷|/)"
        const val SO = "(?:\\s*(?:করলে|দিলে|সমান))*(?:\\s+(?:কত|কতো)(?:\\s+হয়|\\s+হবে)?)?$"
        val middle = rx("^$N\\s*$WORK\\s*$N$SO")
        val atEnd = rx("^$N\\s*(?:এর সাথে|র সাথে|কে|থেকে|আর|ও|এবং)(\\s+)$N\\s*(?:দিয়ে\\s+)?$WORK$SO")
        val percentOf = rx("^$N\\s*(?:এর|র)\\s+$N\\s*(?:শতাংশ|পার্সেন্ট|%)$SO")

        const val DIGITS = "০১২৩৪৫৬৭৮৯"
        val words = listOf(
            "এক" to 1, "একটা" to 1, "দুই" to 2, "দুইটা" to 2, "তিন" to 3, "চার" to 4, "পাঁচ" to 5, "ছয়" to 6,
            "সাত" to 7, "আট" to 8, "নয়" to 9, "দশ" to 10, "এগারো" to 11, "এগারোটা" to 11, "বারো" to 12, "তেরো" to 13,
            "চৌদ্দ" to 14, "পনেরো" to 15, "পনের" to 15, "ষোলো" to 16, "ষোল" to 16, "সতেরো" to 17, "আঠারো" to 18, "উনিশ" to 19,
            "বিশ" to 20, "কুড়ি" to 20, "একুশ" to 21, "বাইশ" to 22, "তেইশ" to 23, "চব্বিশ" to 24, "পঁচিশ" to 25, "ছাব্বিশ" to 26,
            "সাতাশ" to 27, "আটাশ" to 28, "ঊনত্রিশ" to 29, "উনত্রিশ" to 29, "ত্রিশ" to 30, "তিরিশ" to 30, "একত্রিশ" to 31, "বত্রিশ" to 32,
            "তেত্রিশ" to 33, "চৌত্রিশ" to 34, "পঁয়ত্রিশ" to 35, "ছত্রিশ" to 36, "সাঁইত্রিশ" to 37, "আটত্রিশ" to 38, "উনচল্লিশ" to 39, "চল্লিশ" to 40,
            "একচল্লিশ" to 41, "বিয়াল্লিশ" to 42, "তেতাল্লিশ" to 43, "চুয়াল্লিশ" to 44, "পঁয়তাল্লিশ" to 45, "ছেচল্লিশ" to 46, "সাতচল্লিশ" to 47, "আটচল্লিশ" to 48,
            "উনপঞ্চাশ" to 49, "পঞ্চাশ" to 50, "একান্ন" to 51, "বায়ান্ন" to 52, "তিপ্পান্ন" to 53, "চুয়ান্ন" to 54, "পঞ্চান্ন" to 55, "ছাপ্পান্ন" to 56,
            "সাতান্ন" to 57, "আটান্ন" to 58, "উনষাট" to 59, "ষাট" to 60, "পঁয়ষট্টি" to 65, "সত্তর" to 70, "পঁচাত্তর" to 75, "আশি" to 80,
            "পঁচাশি" to 85, "নব্বই" to 90, "পঁচানব্বই" to 95, "একশ" to 100, "একশো" to 100,
        ).map { (word, value) -> rx("(^|\\s)$word(?=\\s|$|টা|%)") to value }

        const val U = "(সেকেন্ড|মিনিট|ঘণ্টা|ঘন্টা|দিন)"
        val length = rx("(\\d+(?:\\.\\d+)?|আধা|আধ|দেড়|আড়াই|সাড়ে \\d+)\\s*$U")
        val later = rx("(?:(?:\\d+(?:\\.\\d+)?|আধা|আধ|দেড়|আড়াই|সাড়ে \\d+)\\s*$U\\s*)+(?:পরে|পর|বাদে)")
        val clock = rx("(?:(সাড়ে|সোয়া|পৌনে)\\s+)?(\\d{1,2})(?::(\\d{2}))?\\s*(?:টা(?:য়|র|র সময়)?|টায়)?(?:\\s*(\\d{1,2})\\s*(?:মিনিট(?:ে|এ)?))?(?=\\s|$|,)")
        val part = rx("(?:^|\\s)(ভোর|সকাল|দুপুর|বিকাল|বিকেল|সন্ধ্যা|সন্ধা|রাত)(?:ে|ের|র|বেলা|য়)?(?=\\s|$)")
        val clockAnchor = rx("\\d\\s*(?:টা|:)|সাড়ে|সোয়া|পৌনে")
    }

    fun parse(raw: String): Command {
        var t = Text.clean(raw).trimEnd('?')
        if (t.none { it in '\u0980'..'\u09FF' }) return english.parse(raw)
        t = t.replace(lead, "").replace(please, "").trim()
        if (t.isEmpty()) return Command.SmallTalk(Chat.GREETING)
        val whole = one(t)
        // Words to send or to keep may contain "and" themselves.
        val holdsText = whole is Command.SendMessage || whole is Command.AddNote || whole is Command.Remind || whole is Command.WebSearch || whole is Command.Answer
        if (holdsText) return whole
        val steps = t.split(andJoin).map { it.trim() }.filter { it.isNotEmpty() }.map(::one)
        return if (steps.size > 1 && steps.none { it is Command.Unknown || it is Command.Ask }) Command.Several(steps) else whole
    }

    private fun one(t: String): Command = simple(t) ?: planning(t) ?: people(t) ?: sum(t) ?: device(t) ?: rest(t)

    /** Two numbers and what to do with them: "২৫ গুণ ৪ কত", "৫ আর ৭ যোগ করলে কত". */
    private fun sum(t: String): Command? {
        val n = digits(t)
        fun numbers(m: MatchResult) = m.groupValues[1].toDouble() to m.groupValues[2].toDouble()
        val value = percentOf.find(n)?.let(::numbers)?.let { (a, b) -> a * b / 100 }
            ?: middle.find(n)?.let { m -> work(m.groupValues[2], m.groupValues[1].toDouble(), m.groupValues[3].toDouble()) }
            ?: atEnd.find(n)?.let { m -> work(m.groupValues[4], m.groupValues[1].toDouble(), m.groupValues[3].toDouble()) }
            ?: return null
        return Command.Answer(if (value.isNaN() || value.isInfinite()) "এর উত্তর হয় না।" else "উত্তর ${Numbers.format(value)}।")
    }

    private fun work(word: String, a: Double, b: Double) = when {
        plus.matches(word) -> a + b
        minus.matches(word) -> a - b
        times.matches(word) -> a * b
        else -> a / b
    }

    /** "সাড়ে ৭টা" and "সাত টা" both become digits the rules can read. */
    private fun digits(text: String): String {
        var out = text.map { c -> DIGITS.indexOf(c).let { if (it >= 0) '0' + it else c } }.joinToString("")
        for ((regex, value) in words) out = out.replace(regex) { it.groupValues[1] + value }
        return out
    }

    private fun simple(t: String): Command? = when {
        stop.matches(t) -> Command.Stop
        time.matches(t) -> Command.TellTime
        date.matches(t) -> Command.TellDate
        greeting.matches(t) -> Command.SmallTalk(Chat.GREETING)
        howAreYou.matches(t) -> Command.SmallTalk(Chat.HOW_ARE_YOU)
        thanks.matches(t) -> Command.SmallTalk(Chat.THANKS)
        whoAreYou.matches(t) -> Command.SmallTalk(Chat.WHO_ARE_YOU)
        help.matches(t) -> Command.SmallTalk(Chat.HELP)
        joke.containsMatchIn(t) -> Command.SmallTalk(Chat.JOKE)
        coin.containsMatchIn(t) -> Command.SmallTalk(Chat.COIN)
        dice.containsMatchIn(t) -> Command.SmallTalk(Chat.DICE)
        Companion.english.matches(t) -> Command.SwitchLanguage(Lang.EN)
        bangla.matches(t) -> Command.SwitchLanguage(Lang.BN)
        else -> null
    }

    private fun planning(t: String): Command? {
        if (notesRead.matches(t)) return Command.ReadNotes
        if (notesClear.matches(t)) return Command.ClearNotes
        note.find(t)?.let { return Command.AddNote(it.groupValues[1].orNull()) }
        noteEnd.find(t)?.let { return Command.AddNote(it.groupValues[1]) }
        if (listReminders.containsMatchIn(t)) return Command.ListReminders
        if (clearReminders.containsMatchIn(t)) return Command.ClearReminders
        if (remind.containsMatchIn(t)) {
            val days = repeatDays(t)
            val body = digits(t.replace(remind, " ").replace(repeat, " ").replace(repeatDay, " "))
            // Read a repeating time as on any other day, so "every day at 9" is not tonight at 9.
            val hit = findTime(if (days.isEmpty()) body else "আগামীকাল $body")
            val what = (hit?.rest ?: body)
                .replace(rx("^\\s*(?:আমাকে|আমারে)\\s+|\\s+(?:আমাকে|কথা|কথাটা)\\s*$"), " ")
                .replace(rx("^\\s*আমাকে\\s+"), " ").replace(Regex("\\s+"), " ").trim()
            return Command.Remind(what.orNull(), if (days.isEmpty()) hit?.at else hit?.at?.let { Times.nextOn(it.toLocalTime(), days, now()) }, days)
        }
        if (showTimers.containsMatchIn(t)) return Command.ShowTimers
        if (timer.containsMatchIn(t)) return Command.SetTimer(duration(digits(t)))
        if (showAlarms.containsMatchIn(t)) return Command.ShowAlarms
        if (alarm.containsMatchIn(t)) {
            val days = repeatDays(t)
            val at = findTime(digits(t.replace(repeat, " ").replace(repeatDay, " ")), Bias.ALARM)?.takeIf { it.exact }?.at
            return Command.SetAlarm(at?.toLocalTime(), days, on = if (days.isEmpty()) Times.laterThanNext(at, now()) else null)
        }
        return null
    }

    private fun repeatDays(t: String): Set<DayOfWeek> = if (repeat.containsMatchIn(t)) DayOfWeek.entries.toSet() else repeatDay.findAll(t).map { m ->
        when (m.groupValues[1].first()) {
            'শ' -> if (m.groupValues[1].startsWith("শনি")) DayOfWeek.SATURDAY else DayOfWeek.FRIDAY
            'র' -> DayOfWeek.SUNDAY
            'স' -> DayOfWeek.MONDAY
            'ম' -> DayOfWeek.TUESDAY
            else -> if (m.groupValues[1].startsWith("বুধ")) DayOfWeek.WEDNESDAY else DayOfWeek.THURSDAY
        }
    }.toSet()

    private fun people(t: String): Command? {
        val viaWhatsApp = whatsapp.containsMatchIn(t)
        val body = if (viaWhatsApp) t.replace(whatsapp, "").trim() else t
        val via = if (viaWhatsApp) Channel.WHATSAPP else Channel.SMS
        if (callHistory.matches(t)) return Command.CallHistory
        if (callBare.matches(t)) return Command.Call("")
        talkTo.find(t)?.let { return Command.Call(it.groupValues[1].trim()) }
        if (messageBare.matches(body)) return Command.SendMessage(null, null, via)
        message.find(body)?.let { return Command.SendMessage(it.groupValues[1].trim(), it.groupValues[2].orNull(), via) }
        tell.find(body)?.let { m ->
            if (m.groupValues[1] != "আমা") return Command.SendMessage(m.groupValues[1].trim(), m.groupValues[2], via)
        }
        call.find(t)?.let { return Command.Call(digits(it.groupValues[1].trim())) }
        callFirst.find(t)?.let { return Command.Call(digits(it.groupValues[1].trim())) }
        return null
    }

    private fun device(t: String): Command? {
        val n = digits(t)
        fun level(): Level? {
            val value = number.find(n)?.value?.toInt()
            return when {
                value != null -> Level.Set(value.coerceIn(0, 100))
                full.containsMatchIn(t) -> Level.Max
                up.containsMatchIn(t) -> Level.Up
                down.containsMatchIn(t) -> Level.Down
                else -> null
            }
        }
        if (volume.containsMatchIn(t)) {
            level()?.let { return Command.Volume(it) }
            if (off.containsMatchIn(t) || mute.containsMatchIn(t)) return Command.Volume(Level.Mute)
            if (on.containsMatchIn(t)) return Command.Volume(Level.Unmute)
        }
        if (mute.matches(t)) return Command.Volume(Level.Mute)
        if (brightness.containsMatchIn(t)) level()?.let { return Command.Brightness(it) }
        val turnOn = on.containsMatchIn(t)
        val turnOff = off.containsMatchIn(t)
        if (flashlight.containsMatchIn(t) && (turnOn || turnOff)) return Command.Flashlight(!turnOff)
        if (dnd.containsMatchIn(t)) return Command.DoNotDisturb(!turnOff)
        if (silent.containsMatchIn(t)) return Command.Ringer(if (turnOff) RingerMode.NORMAL else RingerMode.SILENT)
        if (vibrate.containsMatchIn(t)) return Command.Ringer(if (turnOff) RingerMode.NORMAL else RingerMode.VIBRATE)
        if (normal.containsMatchIn(t)) return Command.Ringer(RingerMode.NORMAL)
        if (settings.matches(t)) return Command.OpenPanel(Panel.ALL)
        if (turnOn || turnOff || t.contains("সেটিং")) {
            panels.firstOrNull { it.first.containsMatchIn(t) }?.let {
                return Command.OpenPanel(it.second, if (turnOff) false else if (turnOn) true else null)
            }
        }
        if (battery.containsMatchIn(t)) return Command.TellBattery
        mediaIn.find(t)?.let { m ->
            val what = m.groupValues[2]
            val action = if (what.startsWith("পরের") || what.startsWith("নে")) MediaAction.NEXT else if (what.startsWith("আবার")) MediaAction.PLAY else MediaAction.PAUSE
            return Command.Media(action, player(m.groupValues[1]))
        }
        when {
            pause.matches(t) -> return Command.Media(MediaAction.PAUSE)
            next.matches(t) -> return Command.Media(MediaAction.NEXT)
            previous.matches(t) -> return Command.Media(MediaAction.PREVIOUS)
            resume.matches(t) -> return Command.Media(MediaAction.PLAY)
        }
        return null
    }

    private fun player(name: String) = if (name.startsWith("ইউ") || name.startsWith("y", true)) "youtube" else "spotify"

    private fun rest(t: String): Command {
        playOn.find(t)?.let { return Command.Play(it.groupValues[2], player(it.groupValues[1])) }
        searchOn.find(t)?.let { return Command.Play(it.groupValues[2], player(it.groupValues[1]), start = false) }
        play.find(t)?.let { return Command.Play(it.groupValues[1]) }
        when {
            selfie.containsMatchIn(t) -> return Command.Camera(CameraMode.SELFIE)
            video.containsMatchIn(t) -> return Command.Camera(CameraMode.VIDEO)
            photo.containsMatchIn(t) -> return Command.Camera(CameraMode.PHOTO)
            notifications.containsMatchIn(t) -> return Command.ReadNotifications
            shade.containsMatchIn(t) -> return Command.Screen(ScreenAction.NOTIFICATIONS)
            agenda.containsMatchIn(t) -> return Command.ReadAgenda(if (tomorrow.containsMatchIn(t)) Day.TOMORROW else Day.TODAY)
            back.matches(t) -> return Command.Screen(ScreenAction.BACK)
            home.matches(t) -> return Command.Screen(ScreenAction.HOME)
            scrollDown.matches(t) -> return Command.Screen(ScreenAction.SCROLL_DOWN)
            scrollUp.matches(t) -> return Command.Screen(ScreenAction.SCROLL_UP)
            screenshot.containsMatchIn(t) -> return Command.Screen(ScreenAction.SCREENSHOT)
            lock.containsMatchIn(t) -> return Command.Screen(ScreenAction.LOCK)
            power.matches(t) -> return Command.Screen(ScreenAction.POWER)
            news.matches(t) -> return Command.WebSearch("আজকের খবর")
        }
        if (weather.containsMatchIn(t)) {
            val city = weatherCity.find(t)?.groupValues?.get(1)?.takeUnless { it in setOf("আজক", "কালক", "আজকে", "বাই", "এখানক") }
            return Command.Weather(city, if (tomorrow.containsMatchIn(t)) Day.TOMORROW else Day.TODAY)
        }
        navigate.find(t)?.let { m -> return Command.Navigate(m.groupValues[1].ifEmpty { m.groupValues[2] }) }
        howToGo.find(t)?.let { return Command.Navigate(it.groupValues[1]) }
        nearby.find(t)?.let { return Command.FindPlace(it.groupValues[1]) }
        search.find(t)?.let { m -> return Command.WebSearch(m.groupValues.drop(1).first { it.isNotEmpty() }) }
        open.find(t)?.let { m -> return Command.OpenApp(m.groupValues[1].ifEmpty { m.groupValues[2] }) }
        // Android lets no app close another; the home screen is as near as it gets.
        if (close.matches(t)) return Command.Screen(ScreenAction.HOME)
        return if (question.containsMatchIn(t)) Command.Ask(t) else Command.Unknown(t)
    }

    /** Reads an answer to "When?", such as "কাল সকাল ৮টায়". */
    fun moment(raw: String): LocalDateTime? = findTime(digits(Text.clean(raw)), Bias.ALARM)?.at

    /** Reads an answer to "How long?", such as "দশ মিনিট". */
    fun span(raw: String): Int? = duration(digits(Text.clean(raw)))

    private fun duration(text: String): Int? {
        var total = 0.0
        for (m in length.findAll(text)) {
            val word = m.groupValues[1]
            val amount = when {
                word.startsWith("আধ") -> 0.5
                rx("দেড়").matches(word) -> 1.5
                rx("আড়াই").matches(word) -> 2.5
                rx("সাড়ে \\d+").matches(word) -> word.substringAfter(' ').toDouble() + 0.5
                else -> word.toDouble()
            }
            total += amount * when (m.groupValues[2].first()) {
                'স' -> 1
                'ম' -> 60
                'ঘ' -> 3600
                else -> 86_400
            }
        }
        return total.toInt().takeIf { it > 0 }
    }

    internal fun findTime(source: String, bias: Bias = Bias.REMINDER): TimeHit? {
        var text = source
        fun cut(range: IntRange) {
            text = text.replaceRange(range, " ").replace(Regex("\\s+"), " ").trim()
        }
        later.find(text)?.let { m ->
            val seconds = duration(m.value) ?: return@let
            cut(m.range)
            return TimeHit(now().plusSeconds(seconds.toLong()).withNano(0), text, exact = true)
        }
        val today = now().toLocalDate()
        var date: LocalDate? = null
        for ((regex, day) in listOf(dayAfter to today.plusDays(2), tomorrow to today.plusDays(1), todayWord to today)) {
            val m = regex.find(text) ?: continue
            date = day
            cut(m.range)
            break
        }
        var word: String? = null
        part.find(text)?.let { m ->
            word = m.groupValues[1]
            cut(m.range)
        }
        val found = clock.findAll(text).firstOrNull { bias == Bias.ALARM || word != null || clockAnchor.containsMatchIn(it.value) }
        if (found == null) {
            if (date == null && word == null) return null
            val hour = when (word) {
                "ভোর" -> 6
                "দুপুর" -> 13
                "বিকাল", "বিকেল" -> 16
                "সন্ধ্যা", "সন্ধা" -> 18
                "রাত" -> 20
                else -> 9
            }
            var at = (date ?: today).atTime(hour, 0)
            if (!at.isAfter(now())) at = at.plusDays(1)
            return TimeHit(at, text, exact = false)
        }
        var hour = found.groupValues[2].toInt()
        var minute = found.groupValues[3].ifEmpty { found.groupValues[4] }.toIntOrNull() ?: 0
        when {
            found.groupValues[1].startsWith("সা") -> minute = 30
            found.groupValues[1].startsWith("সো") -> minute = 15
            found.groupValues[1].isNotEmpty() -> {
                minute = 45
                hour = if (hour == 1) 12 else hour - 1
            }
        }
        if (hour > 23 || minute > 59) return null
        cut(found.range)
        val dayPart = when (word) {
            null -> null
            "ভোর", "সকাল" -> DayPart.AM
            "রাত" -> DayPart.NIGHT
            "দুপুর" -> if (hour == 11) DayPart.AM else DayPart.PM
            else -> DayPart.PM
        }
        return TimeHit(Times.resolve(hour, minute, dayPart, date, now(), bias), text, exact = true)
    }

    private fun String.orNull() = trim().ifEmpty { null }
}
