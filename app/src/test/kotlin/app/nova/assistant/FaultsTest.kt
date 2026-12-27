package app.nova.assistant

import android.Manifest
import org.robolectric.shadows.ShadowSmsManager
import org.robolectric.annotation.Implements
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Config
import org.robolectric.Robolectric
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import java.time.temporal.JulianFields
import android.telephony.SmsManager
import android.provider.Settings
import android.net.Uri
import android.database.MatrixCursor
import android.database.Cursor
import android.content.ContentValues
import android.content.ContentProvider
import android.app.Activity
import android.app.AlarmManager
import android.content.Intent
import android.os.Looper
import android.provider.AlarmClock
import android.provider.CallLog
import android.speech.SpeechRecognizer
import android.os.Bundle
import app.nova.assistant.actions.Executor
import app.nova.assistant.actions.ReminderReceiver
import app.nova.assistant.actions.Reply
import app.nova.assistant.data.Store
import app.nova.assistant.speech.Failure
import app.nova.assistant.speech.Heard
import app.nova.assistant.speech.PhoneListener
import app.nova.core.Command
import app.nova.core.English
import app.nova.core.Lang
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSpeechRecognizer
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** What Nova does when a phone lets it down, and that it never claims something it did not do. */
@RunWith(RobolectricTestRunner::class)
class FaultsTest {
    private val app get() = PretendPhone.app
    private val executor by lazy { Executor(app) }

    @Before
    fun setUp() {
        PretendPhone.addContacts()
        PretendPhone.allow(Manifest.permission.READ_CONTACTS, Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.RECORD_AUDIO)
    }

    private fun say(text: String): Reply = runBlocking { executor.run(English(contactWords = executor.people::nameLength).parse(text)) }
    private fun pass(seconds: Long) = shadowOf(Looper.getMainLooper()).idleFor(seconds, TimeUnit.SECONDS)

    private fun listen(): Pair<MutableList<Heard>, ShadowSpeechRecognizer> {
        val heard = mutableListOf<Heard>()
        PhoneListener(app, Lang.EN, offline = false).start { heard += it }
        pass(0)
        return heard to shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
    }

    @Test
    fun aSpeechServiceThatNeverAnswersIsGivenUp() {
        val (heard, _) = listen()
        assertEquals(emptyList<Heard>(), heard)
        pass(6)
        assertEquals(listOf<Heard>(Heard.Failed(Failure.OTHER)), heard)
    }

    @Test
    fun wordsAlreadyHeardAreUsedWhenTheServiceStopsAnswering() {
        val (heard, phone) = listen()
        phone.triggerOnReadyForSpeech(Bundle())
        phone.triggerOnPartialResults(Bundle().apply { putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf("call mum")) })
        phone.triggerOnEndOfSpeech()
        pass(8)
        assertEquals(Heard.Final(listOf("call mum")), heard.last())
        pass(60)
        assertEquals("Only one ending", 1, heard.count { it is Heard.Final || it is Heard.Failed })
    }

    @Test
    fun aTextNovaMayNotSendIsLeftReadyInTheSmsApp() {
        val sure = say("text Rahim I'm on my way")
        val asked = runBlocking { sure.ask!!.answer("yes")!! }
        assertEquals(listOf(Manifest.permission.SEND_SMS), asked.permissions)
        assertNull(PretendPhone.opened())
        runBlocking { asked.refused!!() }
        val draft = PretendPhone.opened()!!
        assertEquals("smsto", draft.scheme)
        assertEquals("+8801711000002", draft.data!!.schemeSpecificPart)
        assertEquals("I'm on my way", draft.getStringExtra("sms_body"))
    }

    @Test
    fun repeatingRemindersComeBack() {
        say("remind me to take medicine every day at 9 am")
        val first = app.store.reminders.value.single()
        assertEquals(7, first.days.size)
        ReminderReceiver().onReceive(app, Intent().putExtra("id", first.id))
        val next = app.store.reminders.value.single()
        assertTrue(next.at > System.currentTimeMillis())
        assertEquals(LocalTime.of(9, 0), Instant.ofEpochMilli(next.at).atZone(ZoneId.systemDefault()).toLocalTime())
        assertEquals(next.at, shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.last().triggerAtMs)

        val sure = say("delete my reminders")
        assertEquals("Not before yes", 1, app.store.reminders.value.size)
        runBlocking { sure.ask!!.answer("yes") }
        assertEquals(0, app.store.reminders.value.size)
    }

    @Test
    fun reminderDaysSurviveARestart() {
        val made = app.store.addReminder("Bins", System.currentTimeMillis() + 1000, setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY))
        assertEquals(made, Store(app).reminders.value.single { it.id == made.id })
    }

    @Test
    fun anAlarmForALaterDayIsNotSetForTomorrow() {
        val question = runBlocking { executor.run(Command.SetAlarm(LocalTime.of(7, 0), on = LocalDate.now().plusDays(3))) }
        assertNull("The clock app would ring too early", PretendPhone.opened())
        runBlocking { question.ask!!.answer("yes") }
        val saved = app.store.reminders.value.single()
        assertEquals(LocalDate.now().plusDays(3), Instant.ofEpochMilli(saved.at).atZone(ZoneId.systemDefault()).toLocalDate())
    }

    @Test
    fun stoppingATimerNeverStartsOne() {
        say("cancel the timer")
        assertEquals(AlarmClock.ACTION_SHOW_TIMERS, PretendPhone.opened()!!.action)
        say("do i have any missed calls")
        assertEquals(CallLog.Calls.CONTENT_TYPE, PretendPhone.opened()!!.type)
    }

    @Test
    fun answersCarryTheirPicture() {
        assertEquals("5:00", say("set a timer for 5 minutes").show!!.text)
        assertEquals("6:30", say("set an alarm for 6:30 am").show!!.text)
        assertEquals("36", say("what's 15 percent of 240").show!!.text)
        assertNull("A failure has no picture", say("call Zebediah").show)
    }

    /** Two whole-day events, kept in world time as Android keeps them, and one ordinary one. */
    class Calendar : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, columns: Array<String>?, where: String?, args: Array<String>?, order: String?): Cursor? {
            if (broken) return null
            val today = LocalDate.now()
            val utc = ZoneId.of("UTC")
            return MatrixCursor(columns).apply {
                for ((name, day) in listOf("Holiday" to today, "Yesterday's fair" to today.minusDays(1))) {
                    val number = day.getLong(JulianFields.JULIAN_DAY)
                    addRow(arrayOf<Any>(name, day.atStartOfDay(utc).toInstant().toEpochMilli(), 1, number, number))
                }
                val number = today.getLong(JulianFields.JULIAN_DAY)
                addRow(arrayOf<Any>("Dentist", today.atTime(15, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), 0, number, number))
            }
        }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, where: String?, args: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = 0
        companion object { var broken = false }
    }

    @Test
    fun theCalendarShowsOnlyThatDayAndAdmitsFailure() {
        PretendPhone.allow(Manifest.permission.READ_CALENDAR)
        Robolectric.buildContentProvider(Calendar::class.java).create("com.android.calendar")
        Calendar.broken = false
        assertEquals("All day: Holiday\n3 PM: Dentist", say("what's on my calendar today").text)
        Calendar.broken = true
        assertTrue("An unreadable calendar is not an empty one", say("what's on my calendar today").failed)
    }

    @Test
    fun repliesNameTheDaysAndCountProperly() {
        val alarm = say("set an alarm for 6:30 am every weekday").text
        assertTrue(alarm, "every weekday" in alarm)
        app.store.clearNotes()
        app.store.addNote("Buy eggs")
        assertEquals("Delete your note? This can't be undone.", say("delete all my notes").text)
    }

    @Test
    fun timesFollowThePhonesOwnClock() {
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, "24")
        val reply = say("set an alarm for 6:30 pm")
        assertTrue(reply.text, "18:30" in reply.text)
        assertEquals("18:30", reply.show!!.text)
    }

    @Test
    @Config(shadows = [TwoPartTexts::class])
    fun aLongTextIsSentOnlyWhenEveryPartIs() {
        PretendPhone.allow(Manifest.permission.SEND_SMS)
        fun send(vararg results: Int): Reply = runBlocking {
            val sure = say("text Rahim I'm on my way")
            val reply = async(Dispatchers.Default) { sure.ask!!.answer("yes")!! }
            val phone = shadowOf(app.getSystemService(SmsManager::class.java))
            PretendPhone.settle("the text to be handed over") { phone.lastSentMultipartTextMessageParams != null }
            val parts = phone.lastSentMultipartTextMessageParams.sentIntents
            results.forEachIndexed { i, result -> parts[i].send(result) }
            PretendPhone.settle("the answer") { reply.isCompleted }
            phone.clearLastSentMultipartTextMessageParams()
            reply.await()
        }
        assertEquals("Sent to Rahim Uddin.", send(Activity.RESULT_OK, Activity.RESULT_OK).text)
        assertTrue("The second part failed", send(Activity.RESULT_OK, SmsManager.RESULT_ERROR_NO_SERVICE).failed)
    }

    @Implements(SmsManager::class)
    class TwoPartTexts : ShadowSmsManager() {
        @Implementation
        @Suppress("unused")
        fun divideMessage(text: String): ArrayList<String> = arrayListOf(text.take(5), text.drop(5))
    }
}
