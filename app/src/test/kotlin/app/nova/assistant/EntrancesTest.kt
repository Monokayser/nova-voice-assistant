package app.nova.assistant

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.service.voice.VoiceInteractionSession
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import app.nova.assistant.R
import app.nova.assistant.service.NovaSession
import app.nova.assistant.service.NovaSessionService
import app.nova.assistant.service.NovaWidget
import app.nova.assistant.service.RestartReceiver
import app.nova.assistant.service.WakeService
import app.nova.assistant.ui.AssistActivity
import app.nova.assistant.ui.MainActivity
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Every way into the app starts without crashing and does what it is for. */
@RunWith(RobolectricTestRunner::class)
class EntrancesTest {
    private val app get() = PretendPhone.app
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private val toClose = mutableListOf<() -> Unit>()

    private inline fun <reified T : Activity> open(intent: Intent? = null) = Robolectric.buildActivity(T::class.java, intent).also { toClose += it::close }.setup()

    /** Compose keeps one frame timer for the whole run, and a screen left open here would jam it for the next test. */
    @After
    fun closeEverything() {
        toClose.forEach { it() }
        repeat(5) { shadowOf(Looper.getMainLooper()).idleFor(16, TimeUnit.MILLISECONDS) }
    }

    @Test
    fun mainScreenOpensClosesAndReopens() {
        val screen = open<MainActivity>()
        idle()
        app.settings.update { it.copy(welcomed = true) }
        idle()
        screen.recreate()
        idle()
        screen.pause().stop().restart().start().resume()
        assertFalse(screen.get().isFinishing)
        screen.pause().stop().destroy()
    }

    @Test
    @Config(sdk = [26, 30, 34])
    fun bothScreensOpenOnOlderPhones() {
        app.settings.update { it.copy(welcomed = true) }
        open<MainActivity>()
        open<AssistActivity>()
        idle()
    }

    @Test
    fun lightAsksForTheMicrophoneThenClosesWhenDismissed() {
        val screen = open<AssistActivity>()
        PretendPhone.settle("the microphone request") { shadowOf(screen.get()).lastRequestedPermission != null }
        assertEquals(listOf(Manifest.permission.RECORD_AUDIO), shadowOf(screen.get()).lastRequestedPermission.requestedPermissions.toList())
        app.assistant.silence()
        screen.pause().stop().destroy()
        assertEquals(Phase.IDLE, app.assistant.state.value.phase)
    }

    @Test
    fun lightForgetsAnOldQuestion() {
        PretendPhone.addContacts()
        PretendPhone.allow(Manifest.permission.READ_CONTACTS, Manifest.permission.SEND_SMS)
        app.settings.update { it.copy(speakReplies = false, offlineOnly = true) }
        app.assistant.submit("text Rahim hello")
        PretendPhone.settle("the question") { app.assistant.state.value.turns.lastOrNull()?.choices?.isNotEmpty() == true }
        open<AssistActivity>()
        idle()
        assertTrue(app.assistant.state.value.turns.all { it.choices.isEmpty() })
    }

    @Test
    fun wakeServiceRunsOnlyWhenSwitchedOn() {
        PretendPhone.allow(Manifest.permission.RECORD_AUDIO)
        assertFalse(WakeService.start(app))
        app.settings.update { it.copy(wakeWord = true) }
        assertTrue(WakeService.start(app))
        val service = Robolectric.buildService(WakeService::class.java, Intent(app, WakeService::class.java)).create().startCommand(0, 1)
        assertTrue(WakeService.running)
        assertNotNull("Android requires a visible notice while listening", shadowOf(service.get()).lastForegroundNotification)
        service.destroy()
        assertFalse(WakeService.running)
    }

    /** "Nova, what time is it": the words after the name are carried out without listening again. */
    @Test
    fun aCommandSaidWithTheNameIsCarriedOut() {
        PretendPhone.allow(Manifest.permission.RECORD_AUDIO)
        app.assistant.calledWith(listOf("what time is it"))
        open<AssistActivity>()
        PretendPhone.settle("the time") { app.assistant.state.value.turns.lastOrNull()?.you == "what time is it" }
        app.assistant.begin()
        idle()
        assertEquals("The same words must not run twice", 1, app.assistant.state.value.turns.count { it.you == "what time is it" })
    }

    @Test
    fun remindersAndWakeWordComeBackAfterARestart() {
        val tomorrow = System.currentTimeMillis() + 86_400_000
        app.store.addReminder("Pay rent", tomorrow)
        app.settings.update { it.copy(wakeWord = true) }
        RestartReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertEquals(tomorrow, shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.single().triggerAtMs)
        assertEquals("Offers to switch listening back on", 1, shadowOf(app.getSystemService(NotificationManager::class.java)).size())
    }

    @Test
    fun widgetOpensTheLight() {
        val widgets = shadowOf(AppWidgetManager.getInstance(app))
        val id = widgets.createWidget(NovaWidget::class.java, R.layout.widget)
        widgets.getViewFor(id).findViewById<View>(R.id.widget).performClick()
        assertEquals(AssistActivity::class.java.name, PretendPhone.opened()!!.component!!.className)
    }

    // ---- As the default assistant ----

    private fun assistantWindow(): NovaSession {
        val session = Robolectric.buildService(NovaSessionService::class.java).create().get().onNewSession(null) as NovaSession
        shadowOf(session).create()
        toClose += { session.hide(); session.onDestroy() }
        return session
    }

    @Test
    fun lightLeavesTheAppUnderneathUsable() {
        PretendPhone.allow(Manifest.permission.RECORD_AUDIO)
        val session = assistantWindow()
        session.show(Bundle(), 0)
        idle()
        assertTrue(shadowOf(session).isWindowShowing)
        val touches = VoiceInteractionSession.Insets().also(session::onComputeInsets)
        assertEquals(VoiceInteractionSession.Insets.TOUCHABLE_INSETS_REGION, touches.touchableInsets)
        val screen = session.window.window!!.decorView
        assertTrue("Without this flag Android gives the window every touch", session.window.window!!.attributes.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL != 0)
        val area = touches.touchableRegion.bounds
        assertFalse("The light itself can be tapped", area.isEmpty)
        assertEquals("It lies on the bottom edge", screen.height, area.bottom)
        assertTrue("Nova takes ${area.height()} of ${screen.height}", area.height() < screen.height / 2)
        assertFalse("The middle of the screen belongs to the app", touches.touchableRegion.contains(screen.width / 2, screen.height / 3))
        session.hide()
        idle()
        assertFalse(shadowOf(session).isWindowShowing)
        assertNotEquals("The microphone is off once the light has gone", Phase.LISTENING, app.assistant.state.value.phase)
    }

    @Test
    fun lightOpensAgainAndStepsAsideForAnotherApp() {
        PretendPhone.allow(Manifest.permission.RECORD_AUDIO)
        PretendPhone.install("Calculator", "com.example.calculator")
        app.settings.update { it.copy(speakReplies = false, offlineOnly = true) }
        val session = assistantWindow()
        repeat(2) {
            session.show(Bundle(), 0)
            idle()
            assertTrue(shadowOf(session).isWindowShowing)
            app.assistant.submit("open calculator")
            PretendPhone.settle("the light to step aside") { !shadowOf(session).isWindowShowing }
            assertEquals("com.example.calculator", PretendPhone.opened()?.component?.packageName)
        }
    }

    @Test
    fun lockedPhoneOrMissingMicrophoneUsesAScreen() {
        val session = assistantWindow()
        session.show(Bundle(), 0)
        idle()
        assertFalse(shadowOf(session).isWindowShowing)
        assertEquals(AssistActivity::class.java.name, shadowOf(session).lastAssistantActivityIntent!!.component!!.className)
        PretendPhone.allow(Manifest.permission.RECORD_AUDIO)
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setKeyguardLocked(true)
        session.show(Bundle(), 0)
        idle()
        assertFalse(shadowOf(session).isWindowShowing)
        assertEquals(2, shadowOf(session).assistantActivityIntents.size)
    }

    @Test
    fun permissionPromptMidwayMovesToAScreenAndCarriesOn() {
        PretendPhone.addContacts()
        PretendPhone.allow(Manifest.permission.RECORD_AUDIO)
        app.settings.update { it.copy(speakReplies = false, offlineOnly = true) }
        val session = assistantWindow()
        session.show(Bundle(), 0)
        idle()
        app.assistant.submit("text Rahim hello")
        PretendPhone.settle("the hand-over") { shadowOf(session).lastAssistantActivityIntent != null }
        assertEquals(listOf(Manifest.permission.READ_CONTACTS), app.assistant.state.value.permissions)
        val screen = open<AssistActivity>(shadowOf(session).lastAssistantActivityIntent!!)
        PretendPhone.settle("the prompt") { shadowOf(screen.get()).lastRequestedPermission != null }
        assertEquals(listOf(Manifest.permission.READ_CONTACTS), shadowOf(screen.get()).lastRequestedPermission.requestedPermissions.toList())
        PretendPhone.allow(Manifest.permission.READ_CONTACTS)
        app.assistant.onPermissions(granted = true, askAgain = false)
        PretendPhone.settle("the question") { app.assistant.state.value.turns.lastOrNull()?.choices?.isNotEmpty() == true }
    }

    @Test
    fun soundsPlayUnlessSwitchedOff() {
        val pool = shadowOf(app.sounds.pool)
        Cue.entries.forEach { pool.notifyResourceLoaded(it.sound, true) }
        idle()
        app.sounds.play(Cue.TAP)
        assertTrue(pool.wasResourcePlayed(R.raw.tap))
        app.settings.update { it.copy(sounds = false) }
        app.sounds.play(Cue.DONE)
        assertFalse(pool.wasResourcePlayed(R.raw.done))
    }

    @Test
    fun choosingToTypeOpensTheTypingBox() {
        app.settings.update { it.copy(welcomed = true) }
        val screen = open<MainActivity>(Intent(app, MainActivity::class.java).putExtra(MainActivity.TYPE, true))
        val page = (screen.get().findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup).getChildAt(0)
        PretendPhone.settle("the typing box") {
            (page as RootForTest).semanticsOwner.getAllSemanticsNodes(mergingEnabled = true).any { "Talk instead" in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
        }
    }
}
