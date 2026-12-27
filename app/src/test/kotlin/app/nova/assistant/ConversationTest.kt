package app.nova.assistant

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.telephony.SmsManager
import app.nova.assistant.online.Lookup
import app.nova.assistant.ui.groups
import app.nova.assistant.ui.musicOff
import app.nova.assistant.ui.shortcuts
import app.nova.assistant.ui.torchOff
import app.nova.core.Bangla
import app.nova.core.CameraMode
import app.nova.core.Command
import app.nova.core.Day
import app.nova.core.English
import app.nova.core.Lang
import app.nova.core.MediaAction
import org.json.JSONObject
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
import org.robolectric.annotation.Config
import java.time.Duration

/** Whole conversations through the same object the screens use. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [PretendTexts::class])
class ConversationTest {
    private val app get() = PretendPhone.app
    private val nova get() = app.assistant
    private val state get() = nova.state.value

    @Before
    fun setUp() {
        PretendPhone.addContacts()
        PretendPhone.allow(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.SEND_SMS, Manifest.permission.POST_NOTIFICATIONS)
        app.settings.update { it.copy(speakReplies = false, offlineOnly = true) }
    }

    /** After a question Nova tries to listen, which this pretend phone cannot do, so it ends up idle either way. */
    private fun say(text: String): Turn {
        val before = state.turns.size
        nova.submit(text)
        PretendPhone.settle("an answer to “$text”") { state.turns.size > before && state.phase != Phase.THINKING }
        return state.turns.last()
    }

    private val texts get() = shadowOf(app.getSystemService(SmsManager::class.java)).lastSentMultipartTextMessageParams

    @Test
    fun textMessageIsSentOnlyAfterYes() {
        val question = say("text Rahim I'm on my way")
        assertEquals(listOf("Send", "Change", "Cancel"), question.choices)
        assertTrue(question.nova, question.nova!!.contains("Rahim Uddin") && question.nova!!.contains("I'm on my way"))
        assertNull(texts)

        nova.submit("Send")
        PretendPhone.settle("the text to go out") { texts != null }
        assertEquals("+8801711000002", texts.destinationAddress)
        assertEquals("I'm on my way", texts.parts.single())
        // Not reported as sent until the phone says so.
        assertFalse(state.turns.last().nova.orEmpty().startsWith("Sent"))
        shadowOf(android.os.Looper.getMainLooper()).idle()
        texts.sentIntents.single().send(app, Activity.RESULT_OK, null)
        PretendPhone.settle("confirmation") { state.turns.last().nova == "Sent to Rahim Uddin." }
    }

    @Test
    fun aNewCommandIsNeverTakenAsYes() {
        say("text Rahim I'm on my way")
        say("send a message to John saying hello")
        assertNull("The first message must not go out", texts)
        assertTrue(state.turns.last().nova!!, state.turns.last().nova!!.contains("John Smith"))
        say("cancel")
        assertNull(texts)
    }

    @Test
    fun dictationStartingWithNoIsKept() {
        say("text Rahim")
        val question = say("No problem, see you at five")
        assertTrue(question.nova!!, question.nova!!.contains("No problem, see you at five"))
        say("cancel")
        assertNull(texts)
    }

    @Test
    fun callTileAsksWhoThenCalls() {
        for (answer in listOf("Rahim", "call Rahim", "to Rahim")) {
            assertEquals("Who should I call?", say("Call someone").nova)
            nova.submit(answer)
            PretendPhone.settle("the call after “$answer”") { state.phase != Phase.THINKING && PretendPhone.opened()?.let { it.action == Intent.ACTION_CALL && it.data.toString().contains("1711000002") } == true }
        }
        app.settings.update { it.copy(lang = Lang.BN) }
        assertEquals("কাকে কল করব?", say("কাউকে কল করো").nova)
        nova.submit("রহিমকে")
        PretendPhone.settle("the call in Bangla") { PretendPhone.opened()?.action == Intent.ACTION_CALL }
    }

    @Test
    fun severalStepsRunInOrder() {
        val turn = say("set volume to 20 and take a note buy bread")
        assertEquals("Volume at 20%. Noted.", turn.nova)
        assertEquals("Buy bread", app.store.notes.value.single().text)
    }

    @Test
    fun aQuestionInTheMiddleDoesNotLoseTheRest() {
        app.settings.update { it.copy(offlineOnly = true) }
        say("set a timer and take a note buy bread")
        assertTrue(state.turns.last().nova!!, state.turns.last().nova!!.contains("How long?"))
        assertTrue(app.store.notes.value.isEmpty())
        nova.submit("5 minutes")
        PretendPhone.settle("the second step") { app.store.notes.value.isNotEmpty() }
    }

    @Test
    fun routinesRunAllTheirSteps() {
        app.store.saveRoutine(null, "bedtime", listOf("set volume to 0", "take a note slept early"))
        say("Bedtime")
        assertEquals("Slept early", app.store.notes.value.single().text)
    }

    @Test
    fun privateCommandsWaitForUnlock() {
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setKeyguardLocked(true)
        nova.submit("call Rahim")
        PretendPhone.settle("the unlock request") { state.unlock }
        assertNull(PretendPhone.opened())
        nova.onUnlock(false)
        PretendPhone.settle { !state.unlock }
        assertNull("Must not call when the unlock was refused", PretendPhone.opened())

        nova.submit("call Rahim")
        PretendPhone.settle("the unlock request") { state.unlock }
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setKeyguardLocked(false)
        nova.onUnlock(true)
        PretendPhone.settle("the call") { state.leave > 0 }
        assertEquals(Intent.ACTION_CALL, PretendPhone.opened()!!.action)
    }

    @Test
    fun commandResumesOncePermissionIsGranted() {
        shadowOf(app).denyPermissions(Manifest.permission.CALL_PHONE)
        nova.submit("call Rahim")
        PretendPhone.settle("the permission request") { state.permissions.isNotEmpty() }
        assertEquals(listOf(Manifest.permission.CALL_PHONE), state.permissions)
        PretendPhone.allow(Manifest.permission.CALL_PHONE)
        nova.onPermissions(granted = true, askAgain = false)
        PretendPhone.settle("the call") { state.leave > 0 }
        assertEquals(Intent.ACTION_CALL, PretendPhone.opened()!!.action)
    }

    @Test
    fun refusedPermissionIsExplained() {
        shadowOf(app).denyPermissions(Manifest.permission.CALL_PHONE)
        nova.submit("call Rahim")
        PretendPhone.settle { state.permissions.isNotEmpty() }
        nova.onPermissions(granted = false, askAgain = false)
        PretendPhone.settle("an explanation") { state.turns.lastOrNull()?.button != null }
        assertNull(PretendPhone.opened())
    }

    @Test
    fun offlineOnlyNeverLooksAnythingUp() {
        val turn = say("who was Begum Rokeya")
        assertTrue(turn.failed)
        assertTrue(turn.nova!!, turn.nova!!.contains("Offline only"))
    }

    @Test
    fun conversationContinuesWhenThePhoneHasNoVoice() {
        app.settings.update { it.copy(speakReplies = true) }
        nova.submit("what's 15 percent of 240")
        PretendPhone.settle("the reply") { state.turns.isNotEmpty() }
        assertTrue(state.turns.last().nova!!, state.turns.last().nova!!.contains("36"))
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(4))
        PretendPhone.settle("speech to give up") { state.phase == Phase.IDLE }
    }

    @Test
    fun banglaConversation() {
        app.settings.update { it.copy(lang = Lang.BN) }
        val question = say("রহিমকে মেসেজ পাঠাও আমি আসছি")
        assertTrue(question.nova!!, question.nova!!.contains("আমি আসছি"))
        nova.submit("হ্যাঁ")
        PretendPhone.settle("the text to go out") { texts != null }
        assertEquals("আমি আসছি", texts.parts.single())
    }

    @Test
    fun everyExampleShownInTheAppIsUnderstood() {
        fun check(command: Command, line: String): String? = when (command) {
            is Command.Unknown -> line
            is Command.Several -> command.steps.firstNotNullOfOrNull { check(it, line) }
            // Open questions go to the encyclopedia; only the "who was" examples should.
            is Command.Ask -> if (line.startsWith("Who") || line.contains("কে ছিলেন")) null else line
            else -> null
        }
        val english = English(contactWords = { 1 })
        val bangla = Bangla(english = english)
        val lost = groups.flatMap { g -> g.sayEn.mapNotNull { check(english.parse(it), it) } + g.sayBn.mapNotNull { check(bangla.parse(it), it) } }
        assertEquals(emptyList<String>(), lost)
        val kinds = groups.flatMap { g -> g.sayEn.map { it to english.parse(it) } + g.sayBn.map { it to bangla.parse(it) } }
        java.io.File("build/examples.txt").writeText(kinds.joinToString("\n") { "${it.first}  =>  ${it.second}" })
    }

    @Test
    fun everyHomeTileDoesWhatItsIconShows() {
        val english = English(contactWords = { 1 })
        val bangla = Bangla(english = english)
        val expected = listOf(
            Command.Call(""), Command.SendMessage(null, null), Command.SetAlarm(null), Command.Remind(null, null), Command.Weather(),
            Command.Flashlight(true), Command.Media(MediaAction.PLAY), Command.Camera(CameraMode.PHOTO),
        )
        assertEquals(expected, shortcuts.map { english.parse(it.sayEn) })
        assertEquals(expected, shortcuts.map { bangla.parse(it.sayBn) })
        assertEquals(listOf(Command.Flashlight(false), Command.Media(MediaAction.PAUSE)), listOf(torchOff, musicOff).map { english.parse(it.first) })
        assertEquals(listOf(Command.Flashlight(false), Command.Media(MediaAction.PAUSE)), listOf(torchOff, musicOff).map { bangla.parse(it.second) })
    }

    private fun sample(name: String) = JSONObject(javaClass.getResource("/$name")!!.readText())

    @Test
    fun realWeatherAndEncyclopediaRepliesAreUnderstood() {
        for (day in Day.entries) for (lang in Lang.entries) {
            val text = Lookup.describe(sample("weather.json"), "Dhaka", day, lang)
            assertTrue(text, text.contains("Dhaka") && text.any { it.isDigit() })
        }
        assertEquals("Alan Turing", Lookup.subject("Who was Alan Turing?"))
        assertEquals("বেগম রোকেয়া", Lookup.subject("বেগম রোকেয়া কে ছিলেন"))
        val fact = Lookup.choose(sample("turing.json"), "Alan Turing")
        assertNotNull(fact)
        assertTrue(fact!!, fact.contains("mathematician"))
    }
}
