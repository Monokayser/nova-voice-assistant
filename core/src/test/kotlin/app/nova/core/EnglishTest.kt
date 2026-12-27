package app.nova.core

import app.nova.core.Command.*
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

/** Saturday 26 December 2026, 3 pm. */
val NOW: LocalDateTime = LocalDateTime.of(2026, 12, 26, 15, 0)

class EnglishTest {
    private val parser = English({ NOW }) { words ->
        val known = listOf("rahim uddin", "mum", "uncle john")
        known.map { it.split(' ') }.filter { name -> words.take(name.size).map { it.lowercase() } == name }.maxOfOrNull { it.size } ?: 1
    }

    private fun check(vararg cases: Pair<String, Command>) {
        val wrong = cases.mapNotNull { (said, want) ->
            val got = parser.parse(said)
            if (got == want) null else "\"$said\"\n    want $want\n    got  $got"
        }
        assertEquals("", wrong.joinToString("\n"))
    }

    @Test fun calls() = check(
        "call mum" to Call("mum"),
        "Hey Nova, call Rahim Uddin" to Call("Rahim Uddin"),
        "please call dad on speaker" to Call("dad", speaker = true),
        "can you phone 01712345678" to Call("01712345678"),
        "give mum a call" to Call("mum"),
        "make a call to the office" to Call("the office"),
        "dial 999" to Call("999"),
    )

    @Test fun messages() = check(
        "text mum I'm on my way" to SendMessage("mum", "I'm on my way"),
        "text Rahim Uddin I will be late" to SendMessage("Rahim Uddin", "I will be late"),
        "send a message to Rahim saying the meeting is at 5 and bring the files" to SendMessage("Rahim", "the meeting is at 5 and bring the files"),
        "send mum a message saying I'm coming now" to SendMessage("mum", "I'm coming now"),
        "send a WhatsApp message to Karim saying hello" to SendMessage("Karim", "hello", Channel.WHATSAPP),
        "whatsapp mum good night" to SendMessage("mum", "good night", Channel.WHATSAPP),
        "message uncle john on whatsapp happy birthday" to SendMessage("uncle john", "happy birthday", Channel.WHATSAPP),
        "tell mum that dinner is ready" to SendMessage("mum", "dinner is ready"),
        "send a message to mum" to SendMessage("mum", null),
        "send a message" to SendMessage(null, null),
        "text mum" to SendMessage("mum", null),
    )

    @Test fun alarmsAndTimers() = check(
        "set an alarm for 7 am" to SetAlarm(LocalTime.of(7, 0)),
        "set an alarm for seven thirty a m" to SetAlarm(LocalTime.of(7, 30)),
        "wake me up at 6:45 tomorrow" to SetAlarm(LocalTime.of(6, 45)),
        "set alarm for half past six in the morning" to SetAlarm(LocalTime.of(6, 30)),
        "set an alarm for quarter to eight" to SetAlarm(LocalTime.of(19, 45)),
        "set an alarm for 5" to SetAlarm(LocalTime.of(17, 0)),
        "alarm at 9 pm" to SetAlarm(LocalTime.of(21, 0)),
        "set an alarm for 7 am every weekday" to SetAlarm(LocalTime.of(7, 0), setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)),
        "set an alarm for 8 am every monday and friday" to SetAlarm(LocalTime.of(8, 0), setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)),
        "set an alarm for 6 am called gym" to SetAlarm(LocalTime.of(6, 0), label = "gym"),
        "set an alarm" to SetAlarm(null),
        "show my alarms" to ShowAlarms,
        "set a timer for 5 minutes" to SetTimer(300),
        "timer for one hour and thirty minutes" to SetTimer(5400),
        "set a timer for an hour and a half" to SetTimer(5400),
        "start a ten minute timer" to SetTimer(600),
        "set a timer for two and a half minutes" to SetTimer(150),
        "set a timer for 90 seconds" to SetTimer(90),
        "set a timer" to SetTimer(null),
    )

    @Test fun reminders() = check(
        "remind me to call the bank at 5 pm" to Remind("call the bank", LocalDateTime.of(2026, 12, 26, 17, 0)),
        "remind me in 10 minutes to check the oven" to Remind("check the oven", LocalDateTime.of(2026, 12, 26, 15, 10)),
        "remind me tomorrow at 9 to pay rent" to Remind("pay rent", LocalDateTime.of(2026, 12, 27, 9, 0)),
        "remind me to take medicine tomorrow morning" to Remind("take medicine", LocalDateTime.of(2026, 12, 27, 9, 0)),
        "remind me on monday at 10 am about the report" to Remind("the report", LocalDateTime.of(2026, 12, 28, 10, 0)),
        "remind me to buy milk" to Remind("buy milk", null),
        "set a reminder for 8 pm to water the plants" to Remind("water the plants", LocalDateTime.of(2026, 12, 26, 20, 0)),
        "remind me to renew the passport on 5 january at noon" to Remind("renew the passport", LocalDateTime.of(2027, 1, 5, 12, 0)),
        "remind me to eat and drink in half an hour" to Remind("eat and drink", LocalDateTime.of(2026, 12, 26, 15, 30)),
        "show my reminders" to ListReminders,
    )

    @Test fun device() = check(
        "turn on the flashlight" to Flashlight(true),
        "flashlight off" to Flashlight(false),
        "turn the torch off please" to Flashlight(false),
        "set volume to 50 percent" to Volume(Level.Set(50)),
        "set the volume to fifty" to Volume(Level.Set(50)),
        "turn it up" to Volume(Level.Up),
        "volume down" to Volume(Level.Down),
        "mute" to Volume(Level.Mute),
        "max volume" to Volume(Level.Max),
        "increase the brightness" to Brightness(Level.Up),
        "set brightness to 30%" to Brightness(Level.Set(30)),
        "dim the screen" to Brightness(Level.Down),
        "turn on wifi" to OpenPanel(Panel.WIFI, true),
        "turn off bluetooth" to OpenPanel(Panel.BLUETOOTH, false),
        "turn on airplane mode" to OpenPanel(Panel.AIRPLANE, true),
        "open wifi settings" to OpenPanel(Panel.WIFI),
        "open settings" to OpenPanel(Panel.ALL),
        "put my phone on silent" to Ringer(RingerMode.SILENT),
        "vibrate mode" to Ringer(RingerMode.VIBRATE),
        "turn on do not disturb" to DoNotDisturb(true),
        "how much battery do I have left" to TellBattery,
        "lock the phone" to Screen(ScreenAction.LOCK),
        "take a screenshot" to Screen(ScreenAction.SCREENSHOT),
        "go back" to Screen(ScreenAction.BACK),
        "scroll down" to Screen(ScreenAction.SCROLL_DOWN),
        "tap on send" to Tap("send"),
        "type hello and welcome" to TypeText("hello and welcome"),
    )

    @Test fun mediaAndApps() = check(
        "open YouTube" to OpenApp("YouTube"),
        "launch the camera" to Camera(CameraMode.PHOTO),
        "open google maps app" to OpenApp("google maps"),
        "go to bbc.com" to OpenWebsite("bbc.com"),
        "open prothom alo dot com" to OpenApp("prothom alo.com"),
        "play despacito on youtube" to Play("despacito", "youtube"),
        "play some relaxing music" to Play("relaxing music"),
        "play music" to Media(MediaAction.PLAY),
        "pause the music" to Media(MediaAction.PAUSE),
        "next song" to Media(MediaAction.NEXT),
        "skip" to Media(MediaAction.NEXT),
        "previous track" to Media(MediaAction.PREVIOUS),
        "search youtube for cooking videos" to Play("cooking videos", "youtube", start = false),
        "open YouTube and play Despacito" to Play("Despacito", "youtube"),
        "open youtube, search for shape of you and play it" to Play("shape of you", "youtube"),
        "open youtube search for shape of you and play it" to Play("shape of you", "youtube"),
        "open spotify and search for coke studio bangla" to Play("coke studio bangla", "spotify", start = false),
        "open spotify, find blinding lights, then play the first one" to Play("blinding lights", "spotify"),
        "search for numb on spotify and play it" to Play("numb", "spotify"),
        "play rock and roll on spotify" to Play("rock and roll", "spotify"),
        "pause spotify" to Media(MediaAction.PAUSE, "spotify"),
        "stop the music on spotify" to Media(MediaAction.PAUSE, "spotify"),
        "resume spotify" to Media(MediaAction.PLAY, "spotify"),
        "play spotify" to Media(MediaAction.PLAY, "spotify"),
        "next song on spotify" to Media(MediaAction.NEXT, "spotify"),
        "stop the song" to Media(MediaAction.PAUSE),
        "resume" to Media(MediaAction.PLAY),
        "take a selfie" to Camera(CameraMode.SELFIE),
        "record a video" to Camera(CameraMode.VIDEO),
        "read my notifications" to ReadNotifications,
        "what's on my calendar tomorrow" to ReadAgenda(Day.TOMORROW),
        "schedule a meeting with Karim tomorrow at 3 pm" to AddEvent("Meeting with Karim", LocalDateTime.of(2026, 12, 27, 15, 0)),
        "take a note buy eggs and milk" to AddNote("buy eggs and milk"),
        "note down the wifi password is on the fridge" to AddNote("the wifi password is on the fridge"),
        "read my notes" to ReadNotes,
    )

    @Test fun placesAndKnowledge() = check(
        "navigate to Gulshan 2" to Navigate("Gulshan 2"),
        "take me home" to Navigate("home"),
        "how do I get to the airport" to Navigate("airport"),
        "find restaurants near me" to FindPlace("restaurants near me"),
        "where is the nearest hospital" to FindPlace("nearest hospital"),
        "what's the weather" to Weather(),
        "what's the weather in New York tomorrow" to Weather("New York", Day.TOMORROW),
        "will it rain tomorrow" to Weather(null, Day.TOMORROW),
        "what is the temperature in Dhaka" to Weather("Dhaka"),
        "search for best phones 2026" to WebSearch("best phones 2026"),
        "who is Alan Turing" to Ask("who is Alan Turing"),
        "what is the capital of France?" to Ask("what is the capital of France"),
        "what time is it" to TellTime,
        "what's the date today" to TellDate,
        "what is 15 percent of 240" to Answer("That's 36."),
        "what's twelve times eight" to Answer("That's 96."),
        "10 divided by 4" to Answer("That's 2.5."),
        "convert 5 miles to kilometers" to Answer("5 miles is 8.05 kilometres"),
        "how many pounds in 3 kilograms" to Answer("3 kilograms is 6.61 pounds"),
        "what is 30 celsius in fahrenheit" to Answer("30 degrees Celsius is 86 degrees Fahrenheit"),
        "10 divided by zero" to Answer("That has no answer."),
    )

    @Test fun severalAtOnce() = check(
        "turn on the flashlight and set volume to 20" to Several(listOf(Flashlight(true), Volume(Level.Set(20)))),
        "open youtube and turn off the flashlight" to Several(listOf(OpenApp("youtube"), Flashlight(false))),
        "turn on wifi and bluetooth" to Several(listOf(OpenPanel(Panel.WIFI, true), OpenPanel(Panel.BLUETOOTH, true))),
        "set a timer for 5 minutes then play music" to Several(listOf(SetTimer(300), Media(MediaAction.PLAY))),
        "text mum I'm late and then set an alarm for 7 am" to Several(listOf(SendMessage("mum", "I'm late"), SetAlarm(LocalTime.of(7, 0)))),
        "call Rahim and Karim" to Call("Rahim and Karim"),
    )

    @Test fun chat() = check(
        "hey nova" to SmallTalk(Chat.GREETING),
        "hello" to SmallTalk(Chat.GREETING),
        "thank you" to SmallTalk(Chat.THANKS),
        "what can you do" to SmallTalk(Chat.HELP),
        "tell me a joke" to SmallTalk(Chat.JOKE),
        "flip a coin" to SmallTalk(Chat.COIN),
        "stop" to Stop,
        "never mind" to Stop,
        "speak bangla" to SwitchLanguage(Lang.BN),
        "purple elephants" to Unknown("purple elephants"),
    )
}
