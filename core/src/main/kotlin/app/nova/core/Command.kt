package app.nova.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

enum class Lang(val tag: String) { EN("en-US"), BN("bn-BD") }

enum class Channel { SMS, WHATSAPP }
enum class Day { TODAY, TOMORROW }
enum class MediaAction { PLAY, PAUSE, NEXT, PREVIOUS }
enum class RingerMode { NORMAL, VIBRATE, SILENT }
enum class CameraMode { PHOTO, SELFIE, VIDEO }
enum class Panel { WIFI, BLUETOOTH, MOBILE_DATA, AIRPLANE, HOTSPOT, LOCATION, NFC, BATTERY, DISPLAY, SOUND, APPS, STORAGE, SECURITY, ALL }
enum class ScreenAction { BACK, HOME, RECENTS, SCROLL_UP, SCROLL_DOWN, SCREENSHOT, LOCK, POWER, NOTIFICATIONS, QUICK_SETTINGS }
enum class Chat { GREETING, HOW_ARE_YOU, THANKS, WHO_ARE_YOU, HELP, JOKE, COIN, DICE, BYE }

sealed interface Level {
    data class Set(val percent: Int) : Level
    data object Up : Level
    data object Down : Level
    data object Max : Level
    data object Mute : Level
    data object Unmute : Level
}

/** Everything the assistant can be told to do. Parsers produce these; the app executes them. */
sealed interface Command {
    /** An empty [who] means the person has not said yet. */
    data class Call(val who: String, val speaker: Boolean = false) : Command
    /** Recent and missed calls. */
    data object CallHistory : Command
    data class SendMessage(val who: String?, val text: String?, val via: Channel = Channel.SMS) : Command
    data class OpenApp(val name: String) : Command
    data class OpenWebsite(val address: String) : Command
    /** [on] is set only when the day asked for is later than the next time the clock shows [time]. */
    data class SetAlarm(val time: LocalTime?, val days: Set<DayOfWeek> = emptySet(), val label: String? = null, val on: LocalDate? = null) : Command
    data object ShowAlarms : Command
    data class SetTimer(val seconds: Int?) : Command
    data object ShowTimers : Command
    data class Remind(val text: String?, val at: LocalDateTime?, val days: Set<DayOfWeek> = emptySet()) : Command
    data object ListReminders : Command
    data object ClearReminders : Command
    data class Flashlight(val on: Boolean) : Command
    data class Volume(val level: Level) : Command
    data class Brightness(val level: Level) : Command
    /** [app] is the player that was named, if any. */
    data class Media(val action: MediaAction, val app: String? = null) : Command
    /** [start] is false when only a search was asked for. */
    data class Play(val query: String, val app: String? = null, val start: Boolean = true) : Command
    data class OpenPanel(val panel: Panel, val on: Boolean? = null) : Command
    data class Ringer(val mode: RingerMode) : Command
    data class DoNotDisturb(val on: Boolean) : Command
    data class Navigate(val to: String) : Command
    data class FindPlace(val query: String) : Command
    data class WebSearch(val query: String) : Command
    data class Weather(val city: String? = null, val day: Day = Day.TODAY) : Command
    data class Ask(val question: String) : Command
    data class Answer(val spoken: String) : Command
    data object TellTime : Command
    data object TellDate : Command
    data object TellBattery : Command
    data class AddNote(val text: String?) : Command
    data object ReadNotes : Command
    data object ClearNotes : Command
    data class Camera(val mode: CameraMode) : Command
    data class ReadAgenda(val day: Day) : Command
    data class AddEvent(val title: String?, val at: LocalDateTime?) : Command
    data object ReadNotifications : Command
    data class Screen(val action: ScreenAction) : Command
    data class Tap(val label: String) : Command
    data class TypeText(val text: String) : Command
    data class SmallTalk(val chat: Chat) : Command
    data class SwitchLanguage(val lang: Lang) : Command
    data object Stop : Command
    data class Several(val steps: List<Command>) : Command
    data class Unknown(val text: String) : Command
}

/**
 * True when the command shows or sends something private, or leaves the lock screen.
 * The app asks for an unlock before running these on a locked phone.
 */
val Command.needsUnlock: Boolean
    get() = when (this) {
        // Alarms and timers open the clock app, which a locked phone holds back until it is unlocked.
        is Command.Flashlight, is Command.Volume,
        is Command.Brightness, is Command.Media, is Command.Weather, is Command.Answer,
        Command.TellTime, Command.TellDate, Command.TellBattery, is Command.SmallTalk,
        is Command.SwitchLanguage, Command.Stop, is Command.Unknown, is Command.Ask -> false
        is Command.Several -> steps.any { it.needsUnlock }
        else -> true
    }
