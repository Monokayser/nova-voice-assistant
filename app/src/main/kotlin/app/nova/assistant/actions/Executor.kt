package app.nova.assistant.actions

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Resources
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.Location
import android.location.LocationManager
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.CallLog
import android.provider.MediaStore
import android.provider.Settings as PhoneSettings
import android.provider.Settings.System as SystemSettings
import android.telecom.TelecomManager
import android.telephony.SmsManager
import android.telephony.TelephonyManager
import android.text.format.DateFormat
import android.view.KeyEvent
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.core.text.util.LocalePreferences
import app.nova.assistant.R
import app.nova.assistant.nova
import app.nova.assistant.online.Lookup
import app.nova.assistant.online.isOnline
import app.nova.assistant.service.ControlService
import app.nova.assistant.service.NotificationReader
import app.nova.assistant.service.isFull
import app.nova.core.Bangla
import app.nova.core.Bias
import app.nova.core.CameraMode
import app.nova.core.Channel
import app.nova.core.Chat
import app.nova.core.Command
import app.nova.core.Day
import app.nova.core.Lang
import app.nova.core.Level
import app.nova.core.Matcher
import app.nova.core.MediaAction
import app.nova.core.Panel
import app.nova.core.RingerMode
import app.nova.core.ScreenAction
import app.nova.core.Text
import app.nova.core.Times
import app.nova.core.Translit
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.JulianFields
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/** A button shown under a reply. */
data class ReplyButton(val label: String, val intent: Intent)

/** What the points of light draw with an answer: a symbol, a few characters, or both. */
data class Show(@DrawableRes val icon: Int? = null, val text: String? = null)

/** A question back to the person. [answer] gets what they say next; null means "that was a new command". */
class Ask(val choices: List<String> = emptyList(), val dictation: Boolean = false, val answer: suspend (String) -> Reply?)

data class Reply(
    val text: String,
    /** What to say aloud, when it should differ from what is shown. */
    val spoken: String = text,
    val ask: Ask? = null,
    val button: ReplyButton? = null,
    /** Permissions to request; the command runs again once they are granted. */
    val permissions: List<String> = emptyList(),
    /** What to do instead when those permissions are refused. */
    val refused: (suspend () -> Reply)? = null,
    /** Another app has opened, so Nova should get out of the way. */
    val leaves: Boolean = false,
    /** Runs after Nova's own window has closed, for actions on whatever is behind it. */
    val afterClose: (() -> Boolean)? = null,
    val failed: Boolean = false,
    val show: Show? = null,
)

/** Carries out commands using Android's public APIs. */
class Executor(private val context: Context, val people: People = People(context), private val apps: Apps = Apps(context)) {
    private val app get() = context.nova
    private val lang get() = app.settings.now.lang
    private fun t(en: String, bn: String) = if (lang == Lang.BN) bn else en
    private val audio = context.getSystemService(AudioManager::class.java)
    private val locale: Locale get() = if (lang == Lang.BN) Locale.forLanguageTag("bn-BD") else Locale.ENGLISH

    /** [confirmCalls] is set when the command was worked out by the online model rather than said outright. */
    suspend fun run(command: Command, confirmCalls: Boolean = false): Reply = act(command, confirmCalls).let { reply ->
        if (reply.show != null || reply.failed) reply else reply.copy(show = symbol(command)?.let { Show(it) })
    }

    @DrawableRes
    private fun symbol(command: Command): Int? = when (command) {
        is Command.Call, Command.CallHistory -> R.drawable.ic_call
        is Command.SendMessage -> R.drawable.ic_message
        is Command.SetAlarm, Command.ShowAlarms -> R.drawable.ic_alarm
        is Command.SetTimer, Command.ShowTimers -> R.drawable.ic_timer
        is Command.Remind, Command.ListReminders, Command.ClearReminders, Command.ReadNotifications -> R.drawable.ic_bell
        is Command.Flashlight -> R.drawable.ic_torch
        is Command.Volume -> R.drawable.ic_sound
        is Command.Brightness -> R.drawable.ic_brightness
        is Command.Media, is Command.Play -> R.drawable.ic_music
        is Command.Ringer, is Command.DoNotDisturb -> R.drawable.ic_quiet
        is Command.Navigate, is Command.FindPlace -> R.drawable.ic_place
        is Command.WebSearch, is Command.OpenWebsite -> R.drawable.ic_search
        is Command.Weather -> R.drawable.ic_weather
        is Command.AddNote, Command.ReadNotes, Command.ClearNotes -> R.drawable.ic_note
        is Command.Camera -> R.drawable.ic_camera
        is Command.ReadAgenda, is Command.AddEvent -> R.drawable.ic_calendar
        is Command.OpenPanel -> R.drawable.ic_settings
        is Command.OpenApp -> R.drawable.ic_window
        is Command.Screen, is Command.Tap, is Command.TypeText -> R.drawable.ic_touch
        else -> null
    }

    private suspend fun act(command: Command, confirmCalls: Boolean): Reply = when (command) {
        is Command.Call -> call(command, confirmCalls)
        Command.CallHistory -> open(Intent(Intent.ACTION_VIEW).setType(CallLog.Calls.CONTENT_TYPE), t("Here are your recent calls.", "এই যে সাম্প্রতিক কল।"))
        is Command.SendMessage -> message(command)
        is Command.OpenApp -> openApp(command.name)
        is Command.OpenWebsite -> open(
            Intent(Intent.ACTION_VIEW, Uri.parse(if (command.address.startsWith("http")) command.address else "https://${command.address}")),
            t("Opening ${command.address}.", "${command.address} খুলছি।"),
        )
        is Command.SetAlarm -> alarm(command)
        Command.ShowAlarms -> open(Intent(AlarmClock.ACTION_SHOW_ALARMS), t("Here are your alarms.", "এই যে আপনার অ্যালার্ম।"))
        is Command.SetTimer -> timer(command.seconds)
        Command.ShowTimers -> open(Intent(AlarmClock.ACTION_SHOW_TIMERS), t("Here are your timers.", "এই যে আপনার টাইমার।"))
        is Command.Remind -> remind(command)
        Command.ListReminders -> listReminders()
        Command.ClearReminders -> clearReminders()
        is Command.Flashlight -> flashlight(command.on)
        is Command.Volume -> volume(command.level)
        is Command.Brightness -> brightness(command.level)
        is Command.Media -> media(command)
        is Command.Play -> play(command)
        is Command.OpenPanel -> panel(command)
        is Command.Ringer -> ringer(command.mode)
        is Command.DoNotDisturb -> doNotDisturb(command.on)
        is Command.Navigate -> navigate(command.to)
        is Command.FindPlace -> open(
            Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(command.query)}")),
            t("Looking for ${command.query}.", "${command.query} খুঁজছি।"),
        )
        is Command.WebSearch -> webSearch(command.query)
        is Command.Weather -> weather(command)
        is Command.Answer -> Reply(command.spoken, show = Regex("-?\\d[\\d.,:]*(?=[^\\d]*$)").find(command.spoken)?.value?.trimEnd('.', ',')?.takeIf { it.length <= 6 }?.let { Show(text = it) })
        Command.TellTime -> tellTime()
        Command.TellDate -> Reply(
            LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale)).let { t("It's $it.", "আজ $it।") },
            show = Show(text = LocalDate.now().format(DateTimeFormatter.ofPattern("d", locale))),
        )
        Command.TellBattery -> battery()
        is Command.AddNote -> addNote(command.text)
        Command.ReadNotes -> readNotes()
        Command.ClearNotes -> clearNotes()
        is Command.Camera -> camera(command.mode)
        is Command.ReadAgenda -> agenda(command.day)
        is Command.AddEvent -> addEvent(command)
        Command.ReadNotifications -> notifications()
        is Command.Screen -> screen(command.action)
        is Command.Tap -> control(t("Tapping ${command.label}.", "${command.label} চাপছি।")) { it.tap(command.label) }
        is Command.TypeText -> control(t("Typing that.", "লিখছি।")) { it.type(command.text) }
        is Command.SmallTalk -> smallTalk(command.chat)
        is Command.SwitchLanguage -> switchLanguage(command.lang)
        Command.Stop -> Reply("")
        // The assistant splits these up and handles open questions before they reach here.
        is Command.Several, is Command.Ask, is Command.Unknown -> notUnderstood()
    }

    fun notUnderstood() = Reply(
        t("Sorry, I didn't get that. Say “help” to hear what I can do.", "দুঃখিত, বুঝতে পারিনি। কী কী পারি জানতে “সাহায্য” বলুন।"), failed = true,
    )

    // ---- Opening things ----

    private fun launch(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    private fun open(intent: Intent, saying: String): Reply = if (launch(intent)) Reply(saying, leaves = true) else noApp()

    private fun noApp() = Reply(t("There's no app on this phone for that.", "এই ফোনে এর জন্য কোনো অ্যাপ নেই।"), failed = true)

    private fun missing(vararg permissions: String) =
        permissions.filter { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

    private fun need(permissions: List<String>, why: String) = Reply(why, permissions = permissions)

    /** Asks a yes or no question. */
    private fun confirm(question: String, spoken: String = question, no: String? = null, yes: suspend () -> Reply) = Reply(
        question, spoken,
        ask = Ask(listOf(t("Yes", "হ্যাঁ"), t("No", "না"))) { said ->
            when {
                isNo(said) -> Reply(no ?: t("OK, I won't.", "ঠিক আছে, করছি না।"))
                isYes(said) -> yes()
                else -> null
            }
        },
    )

    private fun openApp(name: String): Reply {
        val found = apps.find(name)
            ?: return confirm(t("I can't find $name on this phone. Look for it in the Play Store?", "এই ফোনে $name নেই। প্লে স্টোরে খুঁজব?")) {
                val query = Uri.encode(if (Translit.isBangla(name)) Translit.latin(name) else name)
                if (launch(Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=$query")))) Reply(t("Here you go.", "এই যে।"), leaves = true)
                else open(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=$query")), t("Here you go.", "এই যে।"))
            }
        return open(found.open, t("Opening ${found.label}.", "${found.label} খুলছি।"))
    }

    // ---- People ----

    /** Settles on one person, asking when the name fits several, then continues with [then]. */
    private suspend fun withPerson(spoken: String, then: suspend (Person, sure: Boolean) -> Reply): Reply {
        val typed = Translit.latin(spoken).filter { !it.isWhitespace() }
        if (People.looksLikeNumber(typed)) return then(Person(typed, typed), true)
        missing(Manifest.permission.READ_CONTACTS).ifNotEmpty {
            return need(it, t("I need to see your contacts to find $spoken.", "$spoken কে খুঁজতে কন্টাক্ট দেখার অনুমতি দরকার।"))
        }
        val found = people.find(spoken)
        if (found.isEmpty()) {
            return Reply(t("I can't find $spoken in your contacts.", "কন্টাক্টে $spoken নামে কাউকে পেলাম না।"), failed = true)
        }
        val best = found.first()
        val close = found.filter { best.score - it.score < 0.05 }.take(4)
        if (best.score == 1.0 || close.size == 1) return then(best.item, best.score >= 0.85)
        val names = close.map { it.item.name }
        return Reply(
            t("Which one: ${names.joinToString(", ")}?", "কোনজন: ${names.joinToString(", ")}?"),
            ask = Ask(names) { said ->
                val number = listOf("first", "second", "third", "fourth").indexOfFirst { said.contains(it, true) }
                val chosen = close.getOrNull(number)?.item
                    ?: Matcher.rank(said, close.map { it.item }, 0.6) { it.name }.firstOrNull()?.item
                chosen?.let { then(it, true) }
            },
        )
    }

    private suspend fun call(command: Command.Call, confirm: Boolean): Reply {
        if (command.who.isBlank()) return Reply(
            t("Who should I call?", "কাকে কল করব?"),
            ask = Ask { said -> named(said).ifBlank { null }?.let { call(command.copy(who = it), confirm) } },
        )
        return withPerson(command.who) { person, sure ->
            if (sure && !confirm) dial(person, command.speaker)
            else confirm(t("Call ${person.name}?", "${person.name} কে কল করব?")) { dial(person, command.speaker) }
        }
    }

    /** The name in an answer such as "to Rahim", "call Rahim" or "রহিমকে". */
    private fun named(said: String) = Text.clean(said).replace(Regex("^(?:to|call|phone|ring|message|text)\\s+", RegexOption.IGNORE_CASE), "").replace(Regex("(?<=\\S{2})\\s*কে$"), "").trim()

    @SuppressLint("MissingPermission")
    private fun dial(person: Person, speaker: Boolean): Reply {
        val uri = Uri.fromParts("tel", person.number, null)
        // Android only lets the phone app itself place emergency calls, so open it with the number ready.
        val emergency = runCatching {
            if (Build.VERSION.SDK_INT >= 29) context.getSystemService(TelephonyManager::class.java).isEmergencyNumber(person.number)
            else @Suppress("DEPRECATION") android.telephony.PhoneNumberUtils.isEmergencyNumber(person.number)
        }.getOrDefault(false)
        if (emergency) return open(Intent(Intent.ACTION_DIAL, uri), t("Press call to ring ${person.number}.", "${person.number} নম্বরে কল করতে কল বাটন চাপুন।"))
        missing(Manifest.permission.CALL_PHONE).ifNotEmpty {
            return need(it, t("I need permission to make calls.", "কল করার অনুমতি দরকার।"))
        }
        val intent = Intent(Intent.ACTION_CALL, uri)
        if (speaker) intent.putExtra(TelecomManager.EXTRA_START_CALL_WITH_SPEAKERPHONE, true)
        return open(intent, t("Calling ${person.name}.", "${person.name} কে কল করছি।"))
    }

    private suspend fun message(command: Command.SendMessage): Reply {
        val who = command.who ?: return Reply(
            t("Who should I message?", "কাকে মেসেজ পাঠাব?"),
            ask = Ask { said -> named(said).ifBlank { null }?.let { message(command.copy(who = it)) } },
        )
        return withPerson(who) { person, _ -> compose(person, command.text, command.via) }
    }

    private suspend fun compose(person: Person, text: String?, via: Channel): Reply {
        if (text.isNullOrBlank()) {
            return Reply(
                t("What should I say to ${person.name}?", "${person.name} কে কী লিখব?"),
                ask = Ask(dictation = true) { said -> compose(person, said, via) },
            )
        }
        val body = text.replaceFirstChar { it.uppercase() }
        val canPressSend = via == Channel.SMS || ControlService.active != null
        if (!canPressSend) return whatsApp(person, body, press = false)
        return Reply(
            t("To ${person.name}: “$body”. Send it?", "${person.name} কে: “$body”। পাঠাব?"),
            ask = Ask(listOf(t("Send", "পাঠাও"), t("Change", "বদলাও"), t("Cancel", "বাতিল"))) { said ->
                when {
                    changeWord.containsMatchIn(said) -> compose(person, null, via)
                    isNo(said) -> Reply(t("OK, not sent.", "ঠিক আছে, পাঠাইনি।"))
                    isYes(said) -> if (via == Channel.SMS) sms(person, body) else whatsApp(person, body, press = true)
                    else -> null
                }
            },
        )
    }

    private fun whatsApp(person: Person, body: String, press: Boolean): Reply {
        val target = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull(apps::has)
            ?: return Reply(t("WhatsApp isn't installed.", "হোয়াটসঅ্যাপ ইনস্টল করা নেই।"), failed = true)
        val link = Uri.parse("https://wa.me/${people.international(person.number)}?text=${Uri.encode(body)}")
        if (!launch(Intent(Intent.ACTION_VIEW, link).setPackage(target))) return noApp()
        if (press) ControlService.active?.tapWhenShown(target, listOf("Send", "পাঠান", "পাঠাও")) {
            Toast.makeText(context, t("I couldn't press send. Tap it to send your message.", "সেন্ড চাপতে পারিনি। পাঠাতে নিজে চাপুন।"), Toast.LENGTH_LONG).show()
        }
        return Reply(
            if (press) t("Sending it on WhatsApp.", "হোয়াটসঅ্যাপে পাঠাচ্ছি।")
            else t("It's ready in WhatsApp. Tap send.", "হোয়াটসঅ্যাপে লেখা আছে, শুধু সেন্ড চাপুন।"),
            leaves = true,
        )
    }

    private suspend fun sms(person: Person, body: String): Reply {
        if (missing(Manifest.permission.SEND_SMS).isNotEmpty()) {
            // Refused, or blocked by Android for apps from outside the Play Store: the phone's own SMS app still works.
            val draft = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", person.number, null)).putExtra("sms_body", body)
            return need(listOf(Manifest.permission.SEND_SMS), "").copy(refused = { open(draft, t("It's ready. Tap send.", "মেসেজ তৈরি, শুধু সেন্ড চাপুন।")) })
        }
        val result = CompletableDeferred<Boolean>()
        val action = "${context.packageName}.SMS_SENT"
        // A long message goes out in parts, and is only sent once every one of them is.
        var left = 1
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (resultCode != Activity.RESULT_OK) result.complete(false) else if (--left == 0) result.complete(true)
            }
        }
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(receiver, IntentFilter(action), Context.RECEIVER_NOT_EXPORTED)
        else @SuppressLint("UnspecifiedRegisterReceiverFlag") context.registerReceiver(receiver, IntentFilter(action))
        try {
            @Suppress("DEPRECATION")
            val manager = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(SmsManager::class.java) else SmsManager.getDefault()
            val sent = PendingIntent.getBroadcast(
                context, 0, Intent(action).setPackage(context.packageName), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val parts = manager.divideMessage(body)
            left = parts.size
            manager.sendMultipartTextMessage(person.number, null, parts, ArrayList(parts.indices.map { sent }), null)
            return when (withTimeoutOrNull(12_000) { result.await() }) {
                true -> Reply(t("Sent to ${person.name}.", "${person.name} কে পাঠানো হয়েছে।"))
                false -> Reply(t("Your phone couldn't send it. Check your signal and balance.", "ফোন থেকে পাঠানো যায়নি। সিগন্যাল আর ব্যালেন্স দেখুন।"), failed = true)
                null -> Reply(t("I handed it to your phone, but haven't heard back that it was sent.", "মেসেজ পাঠাতে দিয়েছি, তবে পাঠানো হয়েছে কি না এখনো জানি না।"), failed = true)
            }
        } catch (_: Exception) {
            return Reply(t("Your phone wouldn't let me send that.", "ফোন মেসেজটা পাঠাতে দেয়নি।"), failed = true)
        } finally {
            context.unregisterReceiver(receiver)
        }
    }

    // ---- Time ----

    /** The phone's own choice between 2:30 PM and 14:30. */
    private val by24 get() = DateFormat.is24HourFormat(context)
    private val digits get() = DateTimeFormatter.ofPattern(if (by24) "HH:mm" else "h:mm", locale)

    private fun clock(at: LocalDateTime): String =
        at.format(if (by24) digits else DateTimeFormatter.ofPattern(if (at.minute == 0) "h a" else "h:mm a", locale))

    private fun tellTime() = LocalDateTime.now().let { now ->
        val said = now.format(if (by24) digits else DateTimeFormatter.ofPattern("h:mm a", locale))
        Reply(t("It's $said.", "এখন $said।"), show = Show(text = now.format(digits)))
    }

    private fun moment(said: String): LocalDateTime? =
        if (Translit.isBangla(said)) Bangla().moment(said) else Times.find(said, LocalDateTime.now(), Bias.ALARM)?.at

    private fun whenSpoken(at: LocalDateTime): String {
        val day = at.toLocalDate()
        val today = LocalDate.now()
        val prefix = when (day) {
            today -> t("today at ", "আজ ")
            today.plusDays(1) -> t("tomorrow at ", "আগামীকাল ")
            else -> day.format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale)) + t(" at ", " ")
        }
        return prefix + clock(at)
    }

    private fun alarm(command: Command.SetAlarm): Reply {
        val time = command.time ?: return Reply(
            t("What time?", "কয়টায়?"),
            ask = Ask { said -> moment(said)?.let { alarm(command.copy(time = it.toLocalTime())) } },
        )
        command.on?.let { day ->
            // Clock apps only take "the next time it is 7:00"; for a later day that would ring too early.
            val later = Command.Remind(command.label ?: t("Alarm", "অ্যালার্ম"), day.atTime(time))
            return confirm(t("Your clock can only ring within a day. Remind you ${whenSpoken(day.atTime(time))} instead?", "ঘড়ি শুধু পরের ২৪ ঘণ্টার অ্যালার্ম নেয়। ${whenSpoken(day.atTime(time))} মনে করিয়ে দেব?")) { remind(later) }
        }
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, time.hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, time.minute)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        command.label?.let { intent.putExtra(AlarmClock.EXTRA_MESSAGE, it) }
        if (command.days.isNotEmpty()) {
            // Calendar counts Sunday as 1; java.time counts Monday as 1.
            intent.putExtra(AlarmClock.EXTRA_DAYS, ArrayList(command.days.sorted().map { it.value % 7 + 1 }))
        }
        if (!launch(intent)) return noApp()
        val at = clock(LocalDate.now().atTime(time))
        val repeat = if (command.days.isEmpty()) "" else ", " + repeating(command.days, lang)
        return Reply(t("Alarm set for $at$repeat.", "$at এ অ্যালার্ম দিয়েছি$repeat।"), show = Show(R.drawable.ic_alarm, LocalDate.now().atTime(time).format(digits)))
    }

    private fun timer(seconds: Int?): Reply {
        if (seconds == null) {
            return Reply(
                t("How long?", "কতক্ষণের?"),
                ask = Ask { said -> (if (Translit.isBangla(said)) Bangla().span(said) else Times.duration(said))?.let(::timer) },
            )
        }
        if (seconds > 86_400) return Reply(t("Timers can be up to 24 hours. Try a reminder instead.", "টাইমার সর্বোচ্চ ২৪ ঘণ্টা। বরং রিমাইন্ডার দিন।"), failed = true)
        val intent = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        if (!launch(intent)) return noApp()
        return Reply(t("${lengthEn(seconds)}, starting now.", "${lengthBn(seconds)} এর টাইমার শুরু।"), show = Show(R.drawable.ic_timer, if (seconds < 3600) "%d:%02d".format(locale, seconds / 60, seconds % 60) else "%d:%02d:%02d".format(locale, seconds / 3600, seconds / 60 % 60, seconds % 60)))
    }

    private fun lengthEn(seconds: Int) = listOf(seconds / 3600 to "hour", seconds / 60 % 60 to "minute", seconds % 60 to "second")
        .filter { it.first > 0 }.joinToString(" ") { (n, unit) -> "$n $unit${if (n == 1) "" else "s"}" }

    private fun lengthBn(seconds: Int) = listOf(seconds / 3600 to "ঘণ্টা", seconds / 60 % 60 to "মিনিট", seconds % 60 to "সেকেন্ড")
        .filter { it.first > 0 }.joinToString(" ") { (n, unit) -> "$n $unit" }

    private fun remind(command: Command.Remind): Reply {
        val text = command.text ?: return Reply(
            t("What should I remind you about?", "কী মনে করিয়ে দেব?"),
            ask = Ask(dictation = true) { said -> remind(command.copy(text = said)) },
        )
        val at = command.at ?: return Reply(
            t("When?", "কখন?"),
            ask = Ask { said -> moment(said)?.let { remind(command.copy(at = it)) } },
        )
        if (Build.VERSION.SDK_INT >= 33) missing(Manifest.permission.POST_NOTIFICATIONS).ifNotEmpty {
            return need(it, t("I need to send notifications to remind you.", "মনে করিয়ে দিতে নোটিফিকেশনের অনুমতি দরকার।"))
        }
        val title = text.replaceFirstChar { it.uppercase() }
        val reminder = app.store.addReminder(title, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), command.days)
        Reminders.schedule(context, reminder)
        val time = if (command.days.isEmpty()) whenSpoken(at) else repeating(command.days, lang) + t(" at ", " ") + clock(at)
        return Reply(t("I'll remind you $time: $title.", "$time মনে করিয়ে দেব: $title।"), show = Show(R.drawable.ic_bell, at.format(digits)))
    }

    private fun clearReminders(): Reply {
        val items = app.store.reminders.value
        if (items.isEmpty()) return Reply(t("You have no reminders.", "কোনো রিমাইন্ডার নেই।"))
        return confirm(t(if (items.size == 1) "Delete your reminder?" else "Delete all ${items.size} reminders?", "সব ${items.size}টি রিমাইন্ডার মুছব?"), no = t("OK, I kept them.", "ঠিক আছে, রেখে দিলাম।")) {
            items.forEach { Reminders.cancel(context, it) }
            Reply(t("Reminders deleted.", "রিমাইন্ডার মুছে ফেলেছি।"))
        }
    }

    private fun listReminders(): Reply {
        val items = app.store.reminders.value
        if (items.isEmpty()) return Reply(t("You have no reminders.", "কোনো রিমাইন্ডার নেই।"))
        val lines = items.take(8).map { r ->
            val at = LocalDateTime.ofInstant(Instant.ofEpochMilli(r.at), ZoneId.systemDefault())
            "${r.text}, ${if (r.days.isEmpty()) whenSpoken(at) else repeating(r.days, lang) + t(" at ", " ") + clock(at)}"
        }
        return Reply(lines.joinToString("\n"), lines.joinToString(". "))
    }

    // ---- The phone itself ----

    private fun flashlight(on: Boolean): Reply {
        val cameras = context.getSystemService(CameraManager::class.java)
        val worked = runCatching {
            val id = cameras.cameraIdList.first { cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            cameras.setTorchMode(id, on)
        }.isSuccess
        return if (!worked) Reply(t("I can't use the flashlight right now. The camera may be busy.", "এখন টর্চ ব্যবহার করা যাচ্ছে না।"), failed = true)
        else Reply(if (on) t("Flashlight on.", "টর্চ জ্বলছে।") else t("Flashlight off.", "টর্চ বন্ধ।"))
    }

    private fun volume(level: Level): Reply {
        val stream = AudioManager.STREAM_MUSIC
        val max = audio.getStreamMaxVolume(stream)
        val now = audio.getStreamVolume(stream)
        val step = maxOf(1, max / 7)
        val target = when (level) {
            is Level.Set -> (level.percent / 100.0 * max).roundToInt()
            Level.Up -> now + step
            Level.Down -> now - step
            Level.Max -> max
            Level.Mute -> 0
            Level.Unmute -> if (now == 0) max / 2 else now
        }.coerceIn(0, max)
        try {
            audio.setStreamVolume(stream, target, AudioManager.FLAG_SHOW_UI)
        } catch (_: SecurityException) {
            return policyAccess()
        }
        val percent = (target * 100.0 / max).roundToInt()
        return Reply(if (target == 0) t("Muted.", "শব্দ বন্ধ।") else t("Volume at $percent%.", "ভলিউম $percent শতাংশ।"), show = Show(R.drawable.ic_sound, if (target == 0) null else "$percent%"))
    }

    private fun brightness(level: Level): Reply {
        if (!SystemSettings.canWrite(context)) {
            return Reply(
                t("Android needs you to allow me to change brightness first.", "ব্রাইটনেস বদলাতে আগে অনুমতি দিতে হবে।"),
                button = ReplyButton(t("Allow", "অনুমতি দিন"), Intent(PhoneSettings.ACTION_MANAGE_WRITE_SETTINGS, ownPackage())), failed = true,
            )
        }
        val resolver = context.contentResolver
        // Eyes are far more sensitive to dim light, so the percentage follows a curve.
        val most = brightest()
        val now = (SystemSettings.getInt(resolver, SystemSettings.SCREEN_BRIGHTNESS, most / 2) / most.toDouble()).coerceIn(0.0, 1.0).pow(1 / 2.2) * 100
        val percent = when (level) {
            is Level.Set -> level.percent.toDouble()
            Level.Up -> now + 20
            Level.Down -> now - 20
            Level.Max, Level.Unmute -> 100.0
            Level.Mute -> 1.0
        }.coerceIn(1.0, 100.0)
        SystemSettings.putInt(resolver, SystemSettings.SCREEN_BRIGHTNESS_MODE, SystemSettings.SCREEN_BRIGHTNESS_MODE_MANUAL)
        SystemSettings.putInt(resolver, SystemSettings.SCREEN_BRIGHTNESS, ((percent / 100).pow(2.2) * most).roundToInt().coerceIn(1, most))
        return Reply(t("Brightness at ${percent.roundToInt()}%.", "ব্রাইটনেস ${percent.roundToInt()} শতাংশ।"), show = Show(R.drawable.ic_brightness, "${percent.roundToInt()}%"))
    }

    /** 255 on most phones, but some makers count to 2047 or 4095, where 255 would be nearly dark. */
    @SuppressLint("DiscouragedApi")
    private fun brightest(): Int = runCatching {
        val system = Resources.getSystem()
        system.getInteger(system.getIdentifier("config_screenBrightnessSettingMaximum", "integer", "android"))
    }.getOrDefault(255).coerceAtLeast(255)

    private fun ownPackage(): Uri = Uri.fromParts("package", context.packageName, null)

    private fun policyAccess() = Reply(
        t("Android needs you to allow me to control Do Not Disturb first.", "আগে ডু নট ডিস্টার্ব নিয়ন্ত্রণের অনুমতি দিতে হবে।"),
        button = ReplyButton(t("Allow", "অনুমতি দিন"), Intent(PhoneSettings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)), failed = true,
    )

    private fun ringer(mode: RingerMode): Reply {
        try {
            audio.ringerMode = when (mode) {
                RingerMode.NORMAL -> AudioManager.RINGER_MODE_NORMAL
                RingerMode.VIBRATE -> AudioManager.RINGER_MODE_VIBRATE
                RingerMode.SILENT -> AudioManager.RINGER_MODE_SILENT
            }
        } catch (_: SecurityException) {
            return policyAccess()
        }
        return Reply(
            when (mode) {
                RingerMode.NORMAL -> t("Ringer on.", "রিংগার চালু।")
                RingerMode.VIBRATE -> t("Vibrate only.", "শুধু ভাইব্রেট।")
                RingerMode.SILENT -> t("Phone silenced.", "ফোন সাইলেন্ট।")
            },
        )
    }

    private suspend fun doNotDisturb(on: Boolean): Reply {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.isNotificationPolicyAccessGranted) return policyAccess()
        manager.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
        // Since Android 15 an app can only end the quiet time it started itself, so look rather than assume.
        delay(300)
        val quiet = manager.currentInterruptionFilter.let { it != NotificationManager.INTERRUPTION_FILTER_ALL && it != NotificationManager.INTERRUPTION_FILTER_UNKNOWN }
        if (quiet != on) return Reply(
            t("Android wants you to switch that one yourself.", "অ্যান্ড্রয়েডে এটা আপনাকেই বদলাতে হবে।"),
            button = ReplyButton(t("Open", "খুলুন"), Intent("android.settings.ZEN_MODE_SETTINGS")), failed = true,
        )
        return Reply(if (on) t("Do Not Disturb is on.", "ডু নট ডিস্টার্ব চালু।") else t("Do Not Disturb is off.", "ডু নট ডিস্টার্ব বন্ধ।"))
    }

    private fun battery(): Reply {
        val status = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = status?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = status?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        if (level < 0) return Reply(t("I can't read the battery right now.", "এখন ব্যাটারি দেখা যাচ্ছে না।"), failed = true)
        val percent = level * 100 / scale
        val charging = (status?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        return Reply(
            if (charging) t("$percent%, and charging.", "$percent শতাংশ, চার্জ হচ্ছে।") else t("$percent% left.", "$percent শতাংশ আছে।"),
            show = Show(text = "$percent%"),
        )
    }

    private fun panel(command: Command.OpenPanel): Reply {
        val action = when (command.panel) {
            Panel.WIFI -> if (Build.VERSION.SDK_INT >= 29) PhoneSettings.Panel.ACTION_WIFI else PhoneSettings.ACTION_WIFI_SETTINGS
            Panel.MOBILE_DATA -> if (Build.VERSION.SDK_INT >= 29) PhoneSettings.Panel.ACTION_INTERNET_CONNECTIVITY else PhoneSettings.ACTION_DATA_ROAMING_SETTINGS
            Panel.BLUETOOTH -> PhoneSettings.ACTION_BLUETOOTH_SETTINGS
            Panel.AIRPLANE -> PhoneSettings.ACTION_AIRPLANE_MODE_SETTINGS
            Panel.HOTSPOT -> "android.settings.TETHER_SETTINGS"
            Panel.LOCATION -> PhoneSettings.ACTION_LOCATION_SOURCE_SETTINGS
            Panel.NFC -> PhoneSettings.ACTION_NFC_SETTINGS
            Panel.BATTERY -> if (command.on != null) PhoneSettings.ACTION_BATTERY_SAVER_SETTINGS else Intent.ACTION_POWER_USAGE_SUMMARY
            Panel.DISPLAY -> PhoneSettings.ACTION_DISPLAY_SETTINGS
            Panel.SOUND -> PhoneSettings.ACTION_SOUND_SETTINGS
            Panel.APPS -> PhoneSettings.ACTION_APPLICATION_SETTINGS
            Panel.STORAGE -> PhoneSettings.ACTION_INTERNAL_STORAGE_SETTINGS
            Panel.SECURITY -> PhoneSettings.ACTION_SECURITY_SETTINGS
            Panel.ALL -> PhoneSettings.ACTION_SETTINGS
        }
        if (!launch(Intent(action)) && !launch(Intent(PhoneSettings.ACTION_SETTINGS))) return noApp()
        return Reply(
            // Android has not let apps flip these switches since Android 10, so be plain about it.
            if (command.on != null) t("Android keeps that switch to itself, so here it is. Just tap it.", "অ্যান্ড্রয়েড এটা অ্যাপকে করতে দেয় না। সুইচটা খুলে দিলাম, চাপ দিন।")
            else t("Here you go.", "এই যে।"),
            leaves = true,
        )
    }

    // ---- Media ----

    /** The package behind a player's spoken name, or null when it is not on this phone. */
    private fun player(name: String): String? = (players[name] ?: apps.find(name)?.packageName)?.takeIf { it.isNotEmpty() && apps.has(it) }

    /** What [target] is playing. Android only shares this with apps that may read notifications. */
    private fun session(target: String): MediaController? = runCatching {
        context.getSystemService(MediaSessionManager::class.java)
            .getActiveSessions(ComponentName(context, NotificationReader::class.java)).firstOrNull { it.packageName == target }
    }.getOrNull()

    private fun media(command: Command.Media): Reply {
        val action = command.action
        val key = when (action) {
            MediaAction.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY
            MediaAction.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
            MediaAction.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
            MediaAction.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        }
        val target = command.app?.let { player(it) ?: return openApp(it) }
        app.speaker.releaseFocus()
        val session = target?.let(::session)
        when {
            session != null -> session.transportControls.run {
                when (action) {
                    MediaAction.PLAY -> play()
                    MediaAction.PAUSE -> pause()
                    MediaAction.NEXT -> skipToNext()
                    MediaAction.PREVIOUS -> skipToPrevious()
                }
            }
            // A plain play button goes to whatever played last, so hand it to the player that was named.
            target != null && action == MediaAction.PLAY -> if (!press(key, target)) return openApp(command.app.orEmpty())
            else -> for (step in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) audio.dispatchMediaKeyEvent(KeyEvent(step, key))
        }
        return Reply(
            when (action) {
                MediaAction.PLAY -> t("Playing.", "চালাচ্ছি।")
                MediaAction.PAUSE -> t("Paused.", "থামিয়েছি।")
                MediaAction.NEXT -> t("Next one.", "পরেরটা।")
                MediaAction.PREVIOUS -> t("Going back.", "আগেরটা।")
            },
            spoken = "",
        )
    }

    /** Presses a headset button for one app only. */
    private fun press(key: Int, target: String): Boolean {
        val button = Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(target)
        val receiver = context.packageManager.queryBroadcastReceivers(button, 0).firstOrNull()?.activityInfo ?: return false
        return runCatching {
            for (step in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
                context.sendBroadcast(Intent(button).setClassName(target, receiver.name).putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(step, key)))
            }
        }.isSuccess
    }

    private fun play(command: Command.Play): Reply {
        val query = command.query
        val link = Uri.encode(query)
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$link"))
        fun ask(packageName: String?) = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).setPackage(packageName).putExtra(SearchManager.QUERY, query).apply {
            // "Shape of You by Ed Sheeran": players find the right one more often when told which part is which.
            val parts = Regex("^(.+?) by (.+)$", RegexOption.IGNORE_CASE).find(query)
            if (parts == null) putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
            else putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/audio").putExtra(MediaStore.EXTRA_MEDIA_TITLE, parts.groupValues[1]).putExtra(MediaStore.EXTRA_MEDIA_ARTIST, parts.groupValues[2])
        }
        val youtube = Intent(Intent.ACTION_SEARCH).setPackage(YOUTUBE).putExtra("query", query)
        val spotify = Intent(Intent.ACTION_VIEW, Uri.parse("https://open.spotify.com/search/$link"))
        val target = command.app?.let(::player)
        val attempts = when (command.app) {
            "youtube" -> listOf(youtube, web)
            "youtube music" -> listOf(if (command.start) ask(YOUTUBE_MUSIC) else Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/search?q=$link")), web)
            "spotify" -> if (command.start) listOf(ask(SPOTIFY), spotify) else listOf(Intent(spotify).setPackage(SPOTIFY), spotify)
            "play store", "google play" -> listOf(Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=$link")))
            null -> listOf(ask(null), web)
            else -> listOf(ask(target ?: return openApp(command.app.orEmpty())), web)
        }
        if (!attempts.any(::launch)) return noApp()
        val searching = t("Looking for $query.", "$query খুঁজছি।")
        if (!command.start || target == null) return Reply(searching, leaves = true)
        val hands = ControlService.active
        // YouTube only ever shows its results to other apps, so somebody has to press the first one.
        if (hands == null) return Reply(if (target == YOUTUBE) t("Here's $query. Tap the one you want.", "এই যে $query। যেটা চান সেটায় চাপুন।") else searching, leaves = true)
        hands.playResult(target, query, timed = target == YOUTUBE, playing = { target != YOUTUBE && audio.isMusicActive }) {
            Toast.makeText(context, t("Tap the one you want.", "যেটা চান সেটায় চাপুন।"), Toast.LENGTH_LONG).show()
        }
        return Reply(t("Playing $query.", "$query চালাচ্ছি।"), leaves = true)
    }

    private fun camera(mode: CameraMode): Reply {
        val intent = when (mode) {
            CameraMode.VIDEO -> Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA)
            else -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        }
        if (mode == CameraMode.SELFIE) {
            // Not an official option, but most camera apps follow one of these.
            intent.putExtra("android.intent.extras.CAMERA_FACING", 1)
                .putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
                .putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
        }
        return open(intent, t("Camera's ready.", "ক্যামেরা প্রস্তুত।"))
    }

    // ---- Places and lookups ----

    private fun navigate(to: String): Reply {
        val saying = t("Directions to $to.", "$to যাওয়ার পথ দেখাচ্ছি।")
        val drive = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=${Uri.encode(to)}"))
        return if (launch(drive)) Reply(saying, leaves = true)
        else open(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(to)}")), saying)
    }

    fun webSearch(query: String): Reply {
        val saying = t("Here's what the web says.", "ওয়েবে যা পেলাম।")
        val search = Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY, query)
        return if (launch(search)) Reply(saying, leaves = true)
        else open(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")), saying)
    }

    private fun offline() = Reply(t("I need the internet for that.", "এর জন্য ইন্টারনেট দরকার।"), failed = true)

    private suspend fun weather(command: Command.Weather): Reply {
        if (app.settings.now.offlineOnly) {
            return Reply(t("Offline only is on, so I can't check the weather.", "শুধু অফলাইন মোড চালু, তাই আবহাওয়া দেখতে পারছি না।"), failed = true)
        }
        if (!isOnline(context)) return offline()
        val city = command.city ?: app.settings.now.homeCity.ifEmpty { null }
        val place = if (city != null) {
            Lookup.place(city) ?: return Reply(t("I couldn't find a place called $city.", "$city নামে কোনো জায়গা পেলাম না।"), failed = true)
        } else {
            missing(Manifest.permission.ACCESS_COARSE_LOCATION).ifNotEmpty {
                return need(it, t("I need your rough location for local weather.", "এলাকার আবহাওয়া জানতে আনুমানিক লোকেশন দরকার।"))
            }
            val here = location() ?: return Reply(
                t("I can't tell where you are. Which city?", "আপনি কোথায় বুঝতে পারছি না। কোন শহর?"),
                ask = Ask { said -> weather(command.copy(city = said.replace(Regex("^in ", RegexOption.IGNORE_CASE), ""))) },
            )
            // Two decimals is about a kilometre: enough for weather, no more than needed.
            Lookup.Place("", (here.latitude * 100).roundToInt() / 100.0, (here.longitude * 100).roundToInt() / 100.0)
        }
        val fahrenheit = LocalePreferences.getTemperatureUnit() == LocalePreferences.TemperatureUnit.FAHRENHEIT
        return Lookup.weather(place, command.day, lang, fahrenheit)?.let { Reply(it.text, show = Show(skyIcon(it.code), "${it.degrees}°")) } ?: Reply(t("The weather service isn't answering.", "আবহাওয়া সার্ভিস সাড়া দিচ্ছে না।"), failed = true)
    }

    @DrawableRes
    private fun skyIcon(code: Int) = when (code) {
        0, 1 -> R.drawable.ic_brightness
        in 51..99 -> R.drawable.ic_rain
        else -> R.drawable.ic_weather
    }

    @SuppressLint("MissingPermission")
    private suspend fun location(): Location? {
        val manager = context.getSystemService(LocationManager::class.java)
        val recent = manager.getProviders(true).mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        // A place from days ago may be another city, so only a recent one is used as it is.
        if (recent != null && System.currentTimeMillis() - recent.time < 2 * 3_600_000) return recent
        if (Build.VERSION.SDK_INT < 30 || !manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) return recent
        val fresh = CompletableDeferred<Location?>()
        runCatching { manager.getCurrentLocation(LocationManager.NETWORK_PROVIDER, null, context.mainExecutor) { fresh.complete(it) } }
            .onFailure { fresh.complete(null) }
        return withTimeoutOrNull(8000) { fresh.await() } ?: recent
    }

    // ---- Notes, calendar, notifications ----

    private fun addNote(text: String?): Reply {
        if (text == null) return Reply(t("What should I write?", "কী লিখব?"), ask = Ask(dictation = true) { addNote(it) })
        app.store.addNote(text.replaceFirstChar { it.uppercase() })
        return Reply(t("Noted.", "লিখে রেখেছি।"))
    }

    private fun readNotes(): Reply {
        val notes = app.store.notes.value
        if (notes.isEmpty()) return Reply(t("You have no notes.", "কোনো নোট নেই।"))
        return Reply(notes.take(10).joinToString("\n") { it.text }, notes.take(5).joinToString(". ") { it.text })
    }

    private fun clearNotes(): Reply {
        val count = app.store.notes.value.size
        if (count == 0) return Reply(t("You have no notes.", "কোনো নোট নেই।"))
        return confirm(t(if (count == 1) "Delete your note? This can't be undone." else "Delete all $count notes? This can't be undone.", "সব $count টি নোট মুছব? আর ফেরত আসবে না।"), no = t("OK, I kept them.", "ঠিক আছে, রেখে দিলাম।")) {
            app.store.clearNotes()
            Reply(t("Notes deleted.", "নোট মুছে ফেলেছি।"))
        }
    }

    private fun agenda(day: Day): Reply {
        missing(Manifest.permission.READ_CALENDAR).ifNotEmpty {
            return need(it, t("I need to see your calendar for that.", "এর জন্য ক্যালেন্ডার দেখার অনুমতি দরকার।"))
        }
        val zone = ZoneId.systemDefault()
        val date = LocalDate.now().plusDays(if (day == Day.TOMORROW) 1 else 0)
        val from = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val until = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        // Whole-day events are kept in world time, so match them by their day number rather than by the hour.
        val dayNumber = date.getLong(JulianFields.JULIAN_DAY)
        val events = ArrayList<String>()
        val read = runCatching {
            CalendarContract.Instances.query(
                context.contentResolver,
                arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.START_DAY, CalendarContract.Instances.END_DAY),
                from, until - 1,
            )?.use { rows ->
                while (rows.moveToNext()) {
                    if (rows.getInt(2) != 0 && dayNumber !in rows.getLong(3)..rows.getLong(4)) continue
                    val title = rows.getString(0)?.ifBlank { null } ?: t("Untitled event", "নামহীন ইভেন্ট")
                    val start = LocalDateTime.ofInstant(Instant.ofEpochMilli(rows.getLong(1)), zone)
                    events += if (rows.getInt(2) != 0) t("All day: $title", "সারাদিন: $title") else "${clock(start)}: $title"
                }
            } ?: error("No calendar")
        }
        if (read.isFailure) return Reply(t("I couldn't open your calendar.", "ক্যালেন্ডার খুলতে পারিনি।"), failed = true)
        val name = if (day == Day.TOMORROW) t("tomorrow", "আগামীকাল") else t("today", "আজ")
        if (events.isEmpty()) return Reply(t("Nothing on your calendar $name.", "$name ক্যালেন্ডারে কিছু নেই।"))
        return Reply(events.joinToString("\n"), t("You have ${events.size} $name. ", "$name ${events.size}টি। ") + events.joinToString(". "))
    }

    private fun addEvent(command: Command.AddEvent): Reply {
        val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
        command.title?.let { intent.putExtra(CalendarContract.Events.TITLE, it) }
        command.at?.let {
            val start = it.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            intent.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + 3_600_000)
        }
        return open(intent, t("Check the details and save.", "সব ঠিক আছে কি না দেখে সেভ করুন।"))
    }

    private fun onlyFull() = Reply(
        t("That needs the full version of Nova, installed from a computer.", "এর জন্য কম্পিউটার থেকে ইনস্টল করা Nova-র ফুল ভার্সন লাগবে।"), failed = true,
    )

    private fun notifications(): Reply {
        if (!context.isFull) return onlyFull()
        val reader = NotificationReader.active ?: return Reply(
            t("To read notifications aloud, turn on Nova in the next screen.", "নোটিফিকেশন পড়তে পরের পাতায় Nova চালু করুন।"),
            button = ReplyButton(t("Open settings", "সেটিংস খুলুন"), Intent(PhoneSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS)), failed = true,
        )
        val lines = reader.latest(6)
        if (lines.isEmpty()) return Reply(t("No new notifications.", "নতুন নোটিফিকেশন নেই।"))
        return Reply(lines.joinToString("\n"), lines.joinToString(". "))
    }

    // ---- Controlling the screen ----

    private fun screen(action: ScreenAction): Reply {
        // Going home is possible without extra access.
        if (action == ScreenAction.HOME && ControlService.active == null) {
            return open(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), "")
        }
        return control("") { it.perform(action) }
    }

    private fun control(saying: String, action: (ControlService) -> Boolean): Reply {
        if (!context.isFull) return onlyFull()
        if (ControlService.active == null) {
            return Reply(
                t("To control the screen, turn on Nova under Accessibility.", "স্ক্রিন নিয়ন্ত্রণ করতে অ্যাক্সেসিবিলিটিতে Nova চালু করুন।"),
                button = ReplyButton(t("Open settings", "সেটিংস খুলুন"), Intent(PhoneSettings.ACTION_ACCESSIBILITY_SETTINGS)), failed = true,
            )
        }
        return Reply(saying, leaves = true, afterClose = { ControlService.active?.let(action) ?: false })
    }

    // ---- Talk ----

    private fun switchLanguage(to: Lang): Reply {
        app.settings.update { it.copy(lang = to) }
        return Reply(if (to == Lang.BN) "ঠিক আছে, এখন থেকে বাংলায়।" else "OK, English from now on.")
    }

    private fun smallTalk(chat: Chat): Reply = when (chat) {
        Chat.DICE -> (1..6).random().let { Reply(t("You rolled a $it.", "$it উঠেছে।"), show = Show(text = "$it")) }
        Chat.HELP -> Reply(chatter(chat), show = Show(R.drawable.ic_grid))
        else -> Reply(chatter(chat))
    }

    private fun chatter(chat: Chat): String = when (chat) {
        Chat.GREETING -> t("Hi! What can I do for you?", "হ্যালো! কী করতে পারি?")
        Chat.HOW_ARE_YOU -> t("All good here. What do you need?", "ভালো আছি। কী লাগবে বলুন।")
        Chat.THANKS -> t("Any time.", "স্বাগতম।")
        Chat.WHO_ARE_YOU -> t("I'm Nova, your voice assistant.", "আমি নোভা, আপনার ভয়েস অ্যাসিস্ট্যান্ট।")
        Chat.BYE -> t("Bye for now.", "আবার কথা হবে।")
        Chat.HELP -> t(
            "Try “call mum”, “set an alarm for 7”, “open YouTube”, “turn on the flashlight” or “remind me to pay rent tomorrow”. The full list is in the Nova app.",
            "বলে দেখুন “মাকে কল করো”, “সকাল ৭টায় অ্যালার্ম দাও”, “ইউটিউব খোলো” বা “টর্চ জ্বালাও”। পুরো তালিকা Nova অ্যাপে আছে।",
        )
        Chat.COIN -> if (Math.random() < 0.5) t("Heads.", "হেড।") else t("Tails.", "টেইল।")
        Chat.DICE -> ""
        Chat.JOKE -> if (lang == Lang.BN) {
            listOf(
                "শিক্ষক: তুমি দেরি করলে কেন? ছাত্র: স্যার, রাস্তায় লেখা ছিল, সামনে স্কুল, আস্তে চলুন।",
                "ফোন চার্জ দিতে গিয়ে দেখি বিদ্যুৎ নেই। এখন আমিও লো ব্যাটারি।",
            ).random()
        } else {
            listOf(
                "I told my phone to stop ringing. Now it won't take my calls.",
                "Why did the phone wear glasses? It lost its contacts.",
                "Why don't skeletons fight each other? They don't have the guts.",
                "I asked the library for a book on paranoia. They whispered, it's right behind you.",
            ).random()
        }
    }

    companion object {
        private const val YOUTUBE = "com.google.android.youtube"
        private const val YOUTUBE_MUSIC = "com.google.android.apps.youtube.music"
        private const val SPOTIFY = "com.spotify.music"
        private val players = mapOf("youtube" to YOUTUBE, "youtube music" to YOUTUBE_MUSIC, "spotify" to SPOTIFY)

        /** "every day", "every Monday and Friday". */
        fun repeating(days: Set<DayOfWeek>, lang: Lang): String {
            val names = days.sorted().map { it.getDisplayName(TextStyle.FULL, if (lang == Lang.BN) Locale.forLanguageTag("bn-BD") else Locale.ENGLISH) }
            return when {
                days.size == 7 -> if (lang == Lang.BN) "প্রতিদিন" else "every day"
                lang == Lang.BN -> "প্রতি " + names.joinToString(", ")
                days.size == 5 && DayOfWeek.SATURDAY !in days && DayOfWeek.SUNDAY !in days -> "every weekday"
                else -> "every " + (if (names.size == 1) names[0] else names.dropLast(1).joinToString(", ") + " and " + names.last())
            }
        }

        private fun words(pattern: String) = Regex(Text.clean(pattern), RegexOption.IGNORE_CASE)
        private const val YES = "yes|yeah|yep|yup|sure|ok|okay|do it|send|send it|go ahead|correct|that's right|right|please do|confirm|of course|call|হ্যাঁ|হা|হ্যা|জি|জ্বি|হুম|ঠিক আছে|পাঠাও|পাঠান|পাঠিয়ে দাও|করো|দাও|কল করো|কল দাও"

        // The whole sentence must be agreement: "send a message to Rahim" is a new command, not a yes to the last one.
        private val yes = words("^(?:$YES)(?:\\s+(?:$YES|please|it|him|her|them|now|that|thanks|thank you|nova))*$")
        private val no = words("^(?:no|nope|nah|don't|do not|cancel|stop|never ?mind|wrong|not now|forget it|না|বাতিল|থামো|পাঠিও না|দরকার নেই)(?:\\s.*)?$")
        private val changeWord = words("^(?:change|edit|again|redo|rewrite|বদলাও|বদলে|আবার|ঠিক করো)")

        fun isYes(said: String) = yes.matches(Text.clean(said))
        fun isNo(said: String) = no.matches(Text.clean(said))

        private val cancel = words("^(?:no|nope|cancel|cancel it|cancel that|stop|never ?mind|forget it|না|বাতিল|বাতিল করো|থামো|দরকার নেই)$")

        /** For open questions, where "no problem, see you at 5" is the answer rather than a refusal. */
        fun isCancel(said: String) = cancel.matches(Text.clean(said))

        private inline fun <T> List<T>.ifNotEmpty(action: (List<T>) -> Unit) {
            if (isNotEmpty()) action(this)
        }
    }
}
