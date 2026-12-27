package app.nova.assistant

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.telecom.TelecomManager
import app.nova.assistant.actions.Executor
import app.nova.assistant.actions.People
import app.nova.assistant.actions.ReminderReceiver
import app.nova.assistant.actions.Reply
import app.nova.core.Bangla
import app.nova.core.Command
import app.nova.core.English
import app.nova.core.Lang
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowCameraCharacteristics
import java.time.LocalTime

/** Sentence in, Android request out: checks what the phone is actually told to do. */
@RunWith(RobolectricTestRunner::class)
class ActionsTest {
    private val app get() = PretendPhone.app
    private lateinit var executor: Executor

    @Before
    fun setUp() {
        PretendPhone.addContacts()
        PretendPhone.allow(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.SEND_SMS)
        executor = Executor(app)
    }

    private fun say(text: String): Reply = runBlocking { executor.run(English(contactWords = executor.people::nameLength).parse(text)) }
    private fun bolo(text: String): Reply = runBlocking {
        app.settings.update { it.copy(lang = Lang.BN) }
        executor.run(Bangla(english = English()).parse(text))
    }
    private fun Reply.then(said: String): Reply? = runBlocking { ask!!.answer(said) }

    @Test
    fun alarmsAndTimers() {
        say("set an alarm for 6:30 am every weekday")
        var intent = PretendPhone.opened()!!
        assertEquals(AlarmClock.ACTION_SET_ALARM, intent.action)
        assertEquals(6, intent.getIntExtra(AlarmClock.EXTRA_HOUR, -1))
        assertEquals(30, intent.getIntExtra(AlarmClock.EXTRA_MINUTES, -1))
        assertEquals(listOf(2, 3, 4, 5, 6), intent.getIntegerArrayListExtra(AlarmClock.EXTRA_DAYS))
        assertTrue(intent.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false))

        say("set a timer for 10 minutes")
        intent = PretendPhone.opened()!!
        assertEquals(AlarmClock.ACTION_SET_TIMER, intent.action)
        assertEquals(600, intent.getIntExtra(AlarmClock.EXTRA_LENGTH, -1))

        val question = say("set an alarm")
        assertNull(PretendPhone.opened())
        question.then("7 pm")
        assertEquals(19, PretendPhone.opened()!!.getIntExtra(AlarmClock.EXTRA_HOUR, -1))

        bolo("সকাল ৭টায় অ্যালার্ম দাও")
        assertEquals(7, PretendPhone.opened()!!.getIntExtra(AlarmClock.EXTRA_HOUR, -1))
        bolo("১০ মিনিটের টাইমার দাও")
        assertEquals(600, PretendPhone.opened()!!.getIntExtra(AlarmClock.EXTRA_LENGTH, -1))
    }

    @Test
    fun calls() {
        say("call Rahim on speaker")
        val intent = PretendPhone.opened()!!
        assertEquals(Intent.ACTION_CALL, intent.action)
        assertEquals("+8801711000002", intent.data!!.schemeSpecificPart)
        assertTrue(intent.getBooleanExtra(TelecomManager.EXTRA_START_CALL_WITH_SPEAKERPHONE, false))

        // Saved as "Ammu", asked for as "mum" or in Bangla.
        say("call mum")
        assertEquals("+8801711000001", PretendPhone.opened()!!.data!!.schemeSpecificPart)
        bolo("মাকে কল করো")
        assertEquals("+8801711000001", PretendPhone.opened()!!.data!!.schemeSpecificPart)
        bolo("রহিমকে কল দাও")
        assertEquals("+8801711000002", PretendPhone.opened()!!.data!!.schemeSpecificPart)
    }

    @Test
    fun asksWhichPersonInsteadOfGuessing() {
        val which = say("call Karim")
        assertNull("Must not call anyone yet", PretendPhone.opened())
        assertEquals(setOf("Karim Ahmed", "Karim Hossain"), which.ask!!.choices.toSet())
        which.then("Hossain")
        assertEquals("+8801711000004", PretendPhone.opened()!!.data!!.schemeSpecificPart)

        assertTrue(say("call Zebediah").failed)
        assertNull(PretendPhone.opened())
    }

    @Test
    fun callFromTheOnlineModelIsConfirmedFirst() {
        val reply = runBlocking { executor.run(Command.Call("Rahim Uddin"), confirmCalls = true) }
        assertNotNull(reply.ask)
        assertNull(PretendPhone.opened())
        reply.then("no")
        assertNull(PretendPhone.opened())
        reply.then("yes please")
        assertEquals(Intent.ACTION_CALL, PretendPhone.opened()!!.action)
    }

    @Test
    fun missingPermissionIsAskedForNotIgnored() {
        shadowOf(app).denyPermissions(Manifest.permission.READ_CONTACTS)
        val reply = runBlocking { Executor(app, People(app)).run(Command.Call("Rahim")) }
        assertEquals(listOf(Manifest.permission.READ_CONTACTS), reply.permissions)
        assertNull(PretendPhone.opened())
    }

    @Test
    fun yesAndNo() {
        for (yes in listOf("yes", "Yes please", "send it", "ok send it", "yeah do it now", "sure", "হ্যাঁ", "হ্যাঁ পাঠাও", "ঠিক আছে")) assertTrue(yes, Executor.isYes(yes))
        for (other in listOf("send a message to Rahim", "call Rahim", "ok google", "right turn", "yesterday", "no", "sending", "okay what's the weather")) {
            assertFalse(other, Executor.isYes(other))
        }
        for (no in listOf("no", "no don't", "cancel", "never mind", "না", "বাতিল করো")) assertTrue(no, Executor.isNo(no))
        assertTrue(Executor.isCancel("never mind"))
        assertFalse(Executor.isCancel("no problem see you at five"))
    }

    @Test
    fun whatsAppIsPreparedForTheRightPerson() {
        PretendPhone.install("WhatsApp", "com.whatsapp")
        val reply = say("send a WhatsApp message to Rahim saying hello there")
        val intent = PretendPhone.opened()!!
        assertEquals("com.whatsapp", intent.`package`)
        assertEquals("https://wa.me/8801711000002?text=Hello%20there", intent.dataString)
        assertTrue(reply.text, reply.text.contains("Tap send"))
    }

    @Test
    fun appsOpenByNameInBothLanguages() {
        PretendPhone.install("YouTube", "com.google.android.youtube")
        PretendPhone.install("Facebook", "com.facebook.katana")
        say("open YouTube")
        assertEquals("com.google.android.youtube", PretendPhone.opened()!!.component!!.packageName)
        bolo("ফেসবুক খোলো")
        assertEquals("com.facebook.katana", PretendPhone.opened()!!.component!!.packageName)
        app.settings.update { it.copy(lang = Lang.EN) }
        val missing = say("open Snapchat")
        assertNull(PretendPhone.opened())
        missing.then("yes")
        assertEquals("market://search?q=Snapchat", PretendPhone.opened()!!.dataString)
    }

    @Test
    fun volumeRingerAndDoNotDisturb() {
        val audio = app.getSystemService(AudioManager::class.java)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        say("set volume to 40")
        assertEquals(Math.round(max * 0.4f), audio.getStreamVolume(AudioManager.STREAM_MUSIC))
        say("mute")
        assertEquals(0, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
        say("volume to max")
        assertEquals(max, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
        say("put my phone on vibrate")
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, audio.ringerMode)

        val manager = app.getSystemService(NotificationManager::class.java)
        val refused = say("turn on do not disturb")
        assertTrue(refused.failed)
        assertNotNull(refused.button)
        shadowOf(manager).setNotificationPolicyAccessGranted(true)
        assertFalse(say("turn on do not disturb").failed)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, manager.currentInterruptionFilter)
    }

    @Test
    fun flashlight() {
        assertTrue("No camera must not be reported as success", say("turn on the flashlight").failed)
        val cameras = app.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val back = ShadowCameraCharacteristics.newCameraCharacteristics()
        (Shadow.extract(back) as ShadowCameraCharacteristics).set(CameraCharacteristics.FLASH_INFO_AVAILABLE, true)
        shadowOf(cameras).addCamera("0", back)
        assertFalse(say("turn on the flashlight").failed)
        assertTrue(shadowOf(cameras).getTorchMode("0"))
        bolo("টর্চ বন্ধ করো")
        assertFalse(shadowOf(cameras).getTorchMode("0"))
    }

    @Test
    fun placesMediaAndSettings() {
        say("navigate to the airport")
        assertEquals("google.navigation:q=airport", PretendPhone.opened()!!.dataString)
        say("play Rabindra Sangeet on YouTube")
        PretendPhone.opened()!!.let {
            assertEquals("com.google.android.youtube", it.`package`)
            assertEquals("rabindra sangeet", it.getStringExtra("query")!!.lowercase())
        }
        say("take a photo")
        assertEquals(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA, PretendPhone.opened()!!.action)
        val wifi = say("turn on wifi")
        assertEquals("android.settings.panel.action.WIFI", PretendPhone.opened()!!.action)
        assertTrue("Must say that the owner has to tap", wifi.text.contains("tap", ignoreCase = true))
        say("add an event called dentist tomorrow at 3 pm")
        PretendPhone.opened()!!.let {
            assertEquals(CalendarContract.Events.CONTENT_URI, it.data)
            assertEquals("dentist", it.getStringExtra(CalendarContract.Events.TITLE)!!.lowercase())
        }
    }

    @Test
    fun songsPlayInTheAppThatWasNamed() {
        PretendPhone.install("YouTube", "com.google.android.youtube")
        PretendPhone.install("Spotify", "com.spotify.music")
        val tapped = say("open youtube, search for shape of you and play it")
        PretendPhone.opened()!!.let {
            assertEquals("com.google.android.youtube", it.`package`)
            assertEquals("shape of you", it.getStringExtra("query"))
        }
        assertTrue("Must say when the owner has to tap", tapped.text.contains("Tap", ignoreCase = true))
        say("play shape of you by ed sheeran on spotify")
        PretendPhone.opened()!!.let {
            assertEquals(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH, it.action)
            assertEquals("com.spotify.music", it.`package`)
            assertEquals("shape of you", it.getStringExtra(MediaStore.EXTRA_MEDIA_TITLE))
            assertEquals("ed sheeran", it.getStringExtra(MediaStore.EXTRA_MEDIA_ARTIST))
        }
        say("search spotify for lofi")
        assertEquals("https://open.spotify.com/search/lofi", PretendPhone.opened()!!.dataString)
    }

    @Test
    fun playbackIsControlledByVoice() {
        PretendPhone.install("Spotify", "com.spotify.music")
        for (order in listOf("pause", "stop the music", "next song", "resume", "pause spotify")) assertFalse(order, say(order).failed)
        assertFalse("Without a play button of its own, the app is opened", say("resume spotify").failed)
        assertEquals("com.spotify.music", PretendPhone.opened()!!.component!!.packageName)
        assertTrue("A player that isn't installed is offered, not pretended", say("pause deezer").ask != null)
    }

    /** "Stop" while a song is on is about the song. */
    @Test
    fun stopMeansTheMusicWhenMusicIsOn() {
        shadowOf(app.getSystemService(android.media.AudioManager::class.java)).setIsMusicActive(true)
        app.assistant.calledWith(listOf("stop"))
        app.assistant.begin()
        PretendPhone.settle("the music to stop") { app.assistant.state.value.turns.lastOrNull()?.nova == "Paused." }
        app.assistant.clear()
    }

    @Test
    fun remindersFireOnceAndAreRemoved() {
        val reply = say("remind me to pay rent tomorrow at 9 am")
        assertTrue(reply.text, reply.text.contains("tomorrow at 9 AM", ignoreCase = true))
        val saved = app.store.reminders.value.single()
        val alarm = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.single()
        assertEquals(saved.at, alarm.triggerAtMs)
        assertEquals(LocalTime.of(9, 0), java.time.Instant.ofEpochMilli(saved.at).atZone(java.time.ZoneId.systemDefault()).toLocalTime())

        ReminderReceiver().onReceive(app, Intent().putExtra("id", saved.id))
        val shown = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.single()
        assertEquals("Pay rent", shown.extras.getString("android.title"))
        assertTrue(app.store.reminders.value.isEmpty())
    }

    @Test
    fun notesAreDeletedOnlyAfterYes() {
        say("take a note: buy eggs and milk")
        assertEquals("Buy eggs and milk", app.store.notes.value.single().text)
        assertEquals("Buy eggs and milk", say("read my notes").text)
        val sure = say("delete all my notes")
        sure.then("no")
        assertEquals(1, app.store.notes.value.size)
        sure.then("yes")
        assertEquals(0, app.store.notes.value.size)
    }

    @Test
    fun screenControlExplainsItselfWhenOff() {
        val reply = say("scroll down")
        assertTrue(reply.failed)
        assertNotNull(reply.button)
        say("go home")
        assertTrue(PretendPhone.opened()!!.hasCategory(Intent.CATEGORY_HOME))
    }
}
