package app.nova.assistant

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.nova.assistant.actions.ReplyButton
import app.nova.assistant.actions.Show
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.LayoutDirection
import app.nova.assistant.ui.IconRow
import app.nova.assistant.ui.Points
import app.nova.assistant.ui.picture
import org.junit.Assert.assertTrue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.swipeUp
import app.nova.assistant.ui.Choices
import kotlin.system.measureNanoTime
import app.nova.assistant.ui.Commands
import app.nova.assistant.ui.Strip
import app.nova.assistant.ui.shortcuts
import app.nova.assistant.ui.Home
import app.nova.assistant.ui.NovaTheme
import app.nova.assistant.ui.Routines
import app.nova.assistant.ui.Saved
import app.nova.assistant.ui.HandsFreePage
import app.nova.assistant.ui.OverAppsPage
import app.nova.assistant.ui.SettingsPage
import app.nova.assistant.ui.TurnView
import app.nova.assistant.ui.Welcome
import app.nova.core.Engine
import app.nova.core.Lang
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Draws every screen the way a phone would, for looking at, and checks that taps do their job. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h830dp-xhdpi")
class ScreensTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = PretendPhone.app
    private val nova get() = app.assistant

    @Before
    fun hold() {
        compose.mainClock.autoAdvance = false
    }

    private fun shoot(name: String, lang: Lang = Lang.EN, dark: Boolean = false, font: Float = 1f, content: @Composable () -> Unit) {
        app.settings.update { it.copy(lang = lang) }
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, font)) {
                NovaTheme(lang, dark) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = content) }
            }
        }
        compose.mainClock.advanceTimeBy(900)
        compose.onNode(isRoot()).captureRoboImage("${System.getProperty("nova.shots")}/$name.png")
    }

    private val chat = listOf(
        Turn(1, "what's the weather tomorrow", "Tomorrow in Dhaka: cloudy, 16 to 26 degrees, no rain expected.", show = Show(R.drawable.ic_weather, "26°")),
        Turn(2, "set an alarm for 6:30 am every weekday", "Alarm set for 6:30 AM, every weekday.", show = Show(R.drawable.ic_alarm, "6:30")),
        Turn(3, "text Rahim I'm on my way", "To Rahim Uddin: “I'm on my way”. Send it?", choices = listOf("Send", "Change", "Cancel"), asks = true, show = Show(R.drawable.ic_message)),
    )

    @Test fun welcome() = shoot("01-welcome") { Welcome() }
    @Test fun welcomeBanglaNight() = shoot("02-welcome-bn-night", Lang.BN, dark = true) { Welcome() }
    @Test fun home() = shoot("03-home") { Home(AssistantState(), nova, 0, {}, {}) }
    @Test fun homeBanglaNight() = shoot("04-home-bn-night", Lang.BN, dark = true) { Home(AssistantState(), nova, 0, {}, {}) }

    @Test
    fun listening() {
        nova.loudness.value = 0.75f
        shoot("05-listening-night", dark = true) {
            Home(AssistantState(Phase.LISTENING, true, "remind me to call home at", engine = Engine.BUILT_IN), nova, 0, {}, {})
        }
    }

    @Test fun answer() = shoot("32-answer-night", dark = true) { Home(AssistantState(turns = chat.take(1)), nova, 0, {}, {}) }
    @Test fun answerByDay() = shoot("33-answer") { Home(AssistantState(turns = chat.take(2)), nova, 0, {}, {}) }
    @Test fun longAnswer() = shoot("34-long-night", dark = true) {
        Home(AssistantState(Phase.SPEAKING, turns = listOf(Turn(1, "who was Begum Rokeya", "Begum Rokeya was a Bengali feminist thinker, writer, educator and political activist. She is widely regarded as a pioneer of women's liberation in Bangladesh and India, and founded the first school aimed primarily at Muslim girls."))), nova, 0, {}, {})
    }
    @Test fun failure() = shoot("35-hint") { Home(AssistantState(hint = "I didn't hear anything."), nova, 0, {}, {}) }
    @Test fun names() = shoot("36-names-night", dark = true) {
        Home(AssistantState(turns = listOf(Turn(1, "call Rahim", "Which one?", choices = listOf("Rahim Uddin", "Rahim Office", "Rahima Khatun"), asks = true, show = Show(R.drawable.ic_call)))), nova, 0, {}, {})
    }

    /** The display goes through what you can ask for, so each picture gets looked at. */
    @Test
    fun tour() {
        shoot("37-tour-00", dark = true) { Home(AssistantState(), nova, 0, {}, {}) }
        compose.mainClock.advanceTimeBy(2300)
        for (i in shortcuts.indices) {
            compose.onNode(isRoot()).captureRoboImage("${System.getProperty("nova.shots")}/37-tour-1$i.png")
            compose.mainClock.advanceTimeBy(2800)
        }
        compose.onNodeWithText("Tap to talk").assertExists()
    }

    @Test fun conversation() = shoot("06-conversation") { Home(AssistantState(turns = chat), nova, 0, {}, {}) }
    @Test fun thinking() = shoot("07-thinking-night", dark = true) { Home(AssistantState(Phase.THINKING, turns = chat.take(2)), nova, 0, {}, {}) }
    @Test fun commandsNight() = shoot("38-commands-night", dark = true) { Commands({}, {}) }
    @Test fun commands() = shoot("08-commands-bn", Lang.BN) { Commands({}, {}) }
    @Test @Config(qualifiers = "w392dp-h1500dp-xhdpi") fun settings() = shoot("09-settings") { SettingsPage(0, {}, {}, {}) }
    @Test @Config(qualifiers = "w392dp-h1500dp-xhdpi") fun settingsBanglaNight() = shoot("10-settings-bn-night", Lang.BN, dark = true) { SettingsPage(0, {}, {}, {}) }

    /** Something like a real app, to judge the light and its caption against. */
    @Composable
    private fun Behind(state: AssistantState, back: Color = Color.White, ink: Color = Color(0xFF9AA3AF)) = Box(Modifier.fillMaxSize().background(back)) {
        Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(14) { i -> Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(42.dp).background(ink.copy(alpha = 0.5f), CircleShape))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size((150 + i * 37 % 90).dp, 11.dp).background(ink.copy(alpha = 0.7f)))
                    Box(Modifier.size((220 + i * 53 % 80).dp, 9.dp).background(ink.copy(alpha = 0.35f)))
                }
            } }
        }
        Strip(state, nova, {}, Modifier.align(Alignment.BottomCenter))
    }

    @Test
    fun lightWhileListening() {
        nova.loudness.value = 0.6f
        shoot("11-light-listening") { Behind(AssistantState(Phase.LISTENING, true, engine = Engine.PHONE)) }
    }

    @Test
    fun lightWhileListeningOnDark() {
        nova.loudness.value = 0.6f
        shoot("12-light-listening-night", dark = true) { Behind(AssistantState(Phase.LISTENING, true, "remind me to call home at eight", engine = Engine.PHONE), Color(0xFF101010)) }
    }

    @Test fun lightBeforeAWord() = shoot("20-light-quiet") { Behind(AssistantState(Phase.LISTENING, true)) }
    @Test fun lightThinking() = shoot("21-light-thinking") { Behind(AssistantState(Phase.THINKING, partial = "what's the weather tomorrow")) }
    @Test fun lightSpeaking() = shoot("22-light-speaking-night", dark = true) { Behind(AssistantState(Phase.SPEAKING, turns = chat.take(1)), Color(0xFF101010)) }
    @Test fun lightQuestion() = shoot("23-light-question") { Behind(AssistantState(Phase.LISTENING, true, turns = chat)) }
    @Test fun lightHint() = shoot("24-light-hint-bn", Lang.BN) { Behind(AssistantState(hint = "কিছু শুনতে পাইনি।"), Color(0xFF6D8FA8), Color.White) }

    @Test
    fun lightWithSettingsButton() = shoot("25-light-button-night", dark = true) {
        Behind(AssistantState(Phase.IDLE, turns = listOf(Turn(1, "read my notifications", "To read notifications aloud, turn on Nova in the next screen.", ReplyButton("Open settings", Intent()), failed = true))), Color(0xFF101010))
    }

    @Test @Config(qualifiers = "w740dp-h360dp-land-xhdpi") fun lightSideways() = shoot("19-light-sideways") { Behind(AssistantState(turns = chat.takeLast(1))) }

    @Test
    fun lightNeverBringsBackAnOldAnswer() {
        shoot("26-light-old") { Strip(AssistantState(Phase.LISTENING, true, turns = chat), nova, {}, since = 3) }
        compose.onNodeWithText("Send it?", substring = true).assertDoesNotExist()
    }

    @Test
    fun plainAnswerHasNoButtonsAndSwipesAway() {
        var closed = false
        shoot("28-light-answer") { Box(Modifier.fillMaxSize()) { Strip(AssistantState(turns = chat.take(1)), nova, { closed = true }, Modifier.align(Alignment.BottomCenter)) } }
        compose.onNode(hasContentDescription("Close")).assertDoesNotExist()
        compose.onNodeWithText("Tomorrow in Dhaka", substring = true).performTouchInput { swipeDown(startY = centerY, endY = centerY + 90.dp.toPx()) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(600)
        assertEquals(true, closed)
    }

    @Test
    fun answerFadesByItself() {
        var closed = false
        shoot("29-light-fades") { Strip(AssistantState(turns = chat.take(1)), nova, { closed = true }) }
        assertEquals("Still there to be read", false, closed)
        compose.mainClock.advanceTimeBy(12_000)
        assertEquals(true, closed)
    }

    @Test fun welcomeHandsFree() = shoot("41-welcome-hands-free") { HandsFreePage({}, {}) }
    @Test fun welcomeHandsFreeBangla() = shoot("42-welcome-hands-free-bn", Lang.BN, dark = true) { HandsFreePage({}, {}) }
    @Test fun welcomeOverApps() = shoot("30-welcome-over") { OverAppsPage({}, {}) }

    @Test
    fun iconAnswersAreSentAsWords() {
        val said = mutableListOf<String>()
        shoot("27-turn") { Column { TurnView(chat.last(), latest = true); Choices(chat.last().choices) { said += it } } }
        for (word in listOf("Send", "Change", "Cancel")) compose.onNode(hasContentDescription(word)).performClick()
        assertEquals(listOf("Send", "Change", "Cancel"), said)
    }

    @Test
    fun saved() {
        app.store.addNote("Buy eggs and milk")
        app.store.addReminder("Pay rent", 1_798_340_400_000)
        shoot("13-saved") { Saved {} }
    }

    @Test
    fun routines() {
        app.store.saveRoutine(null, "bedtime", listOf("Put my phone on silent", "Set an alarm for 7 am"))
        shoot("14-routines-night", dark = true) { Routines {} }
    }

    @Test @Config(qualifiers = "w320dp-h560dp-xhdpi") fun smallPhoneLargeText() = shoot("15-small-large-text", font = 1.5f) { Home(AssistantState(turns = chat.takeLast(1)), nova, 0, {}, {}) }
    @Test @Config(qualifiers = "w740dp-h360dp-land-xhdpi") fun sideways() = shoot("16-sideways") { Home(AssistantState(), nova, 0, {}, {}) }

    @Test
    fun tappingAnExampleRunsIt() {
        var said = ""
        shoot("17-commands") { Commands({}) { said = it } }
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("Call Mum", substring = true).performClick()
        assertEquals("Call Mum", said)
        compose.onNode(hasContentDescription("Notes")).performClick()
        compose.onNodeWithText("Read my notes", substring = true).performClick()
        assertEquals("Read my notes", said)
    }

    @Test
    fun typingStartsWithTheCursorInTheBox() {
        shoot("31-typing") { Home(AssistantState(), nova, 1, {}, {}) }
        compose.onNode(hasSetTextAction()).assertIsFocused()
    }

    @Test
    fun screenReadersCanFindTheMainButtons() {
        shoot("18-labels") { Home(AssistantState(), nova, 0, {}, {}) }
        for (label in listOf("Talk to Nova", "Type instead", "What you can say", "Settings", "English", "বাংলা")) compose.onNode(hasContentDescription(label)).assertExists()
    }

    @Test
    fun slidingAlongTheRowShowsEachAndLiftingChooses() {
        val held = mutableListOf<Int?>()
        val picked = mutableListOf<Int>()
        compose.setContent { NovaTheme(Lang.EN) { IconRow(shortcuts.map { it.icon }, shortcuts.map { it.en }, null, onHold = { held += it }) { picked += it } } }
        compose.onNode(isRoot()).performTouchInput { down(Offset(10f, 40f)); moveTo(Offset(width * 0.3f, 40f)); moveTo(Offset(width * 0.95f, 40f)); up() }
        compose.waitForIdle()
        assertEquals(listOf(0, 2, 7, null), held)
        assertEquals(listOf(7), picked)
        // Dragged well away first: nothing happens.
        compose.onNode(isRoot()).performTouchInput { down(Offset(10f, 40f)); moveTo(Offset(10f, 700f)); up() }
        compose.waitForIdle()
        assertEquals(listOf(7), picked)
    }

    @Test
    fun earlierAnswersAreASwipeAway() {
        compose.mainClock.autoAdvance = true
        compose.setContent { NovaTheme(Lang.EN) { Home(AssistantState(turns = chat.take(2)), nova, 0, {}, {}) } }
        compose.onNodeWithText("Alarm set", substring = true).assertIsDisplayed().performTouchInput { swipeRight() }
        compose.waitForIdle()
        compose.onNodeWithText("Tomorrow in Dhaka", substring = true).assertIsDisplayed()
        compose.onNode(hasContentDescription("Answer 1 of 2")).assertExists()
    }

    @Test
    @Config(qualifiers = "w392dp-h1500dp-xhdpi")
    fun speedIsChosenOnTheSteps() {
        compose.mainClock.autoAdvance = true
        compose.setContent { NovaTheme(Lang.EN) { SettingsPage(0, {}, {}, {}) } }
        compose.onNode(hasContentDescription("Speaking speed")).performTouchInput { click(Offset(width - 5f, centerY)) }
        compose.waitForIdle()
        assertEquals(1.6f, app.settings.now.speechRate, 0.01f)
        compose.onNodeWithText("Offline only").performClick()
        assertEquals(true, app.settings.now.offlineOnly)
    }

    /** A phone has about 30 ms for each step of the light; this must leave nearly all of it free. */
    @Test
    fun theDisplayIsCheapToDraw() {
        val points = Points(56, 80)
        points.aim(picture(app, Show(R.drawable.ic_weather, "26°"), 56, 80, dark = true, above = 7), 1f)
        val canvas = Canvas(ImageBitmap(784, 1120))
        val scope = CanvasDrawScope()
        fun once() = scope.draw(Density(2f), LayoutDirection.Ltr, canvas, Size(784f, 1120f)) { points.draw(this, 14f, Color.White, 0.5f) { (points.fromBelow[it] % 9) / 9 } }
        repeat(60) { once() }
        // The best run, because the computer may be busy with other tests.
        val each = (1..60).minOf { measureNanoTime { once() } } / 1e6
        println("One step of the display: %.2f ms".format(each))
        assertTrue("took $each ms", each < 25)
    }

    /** Android asks for 48 dp to touch and a name for people who cannot see the screen. */
    private fun everythingCanBeUsed(where: String) {
        compose.mainClock.advanceTimeBy(900)
        val least = with(compose.density) { 47.5.dp.toPx() }
        val nodes = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertTrue("Nothing to tap on $where", nodes.isNotEmpty())
        for (node in nodes) {
            val name = node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString() +
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString() + node.config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
            assertTrue("No name on $where: ${node.config}", name.isNotBlank())
            assertTrue("$name on $where is only ${node.touchBoundsInRoot.size}", node.touchBoundsInRoot.height >= least || node.boundsInRoot.height < node.size.height)
        }
    }

    @Test @Config(qualifiers = "w360dp-h2400dp-xhdpi")
    fun settingsCanBeUsedByEveryone() {
        compose.setContent { NovaTheme(Lang.EN) { SettingsPage(0, {}, {}, {}) } }
        everythingCanBeUsed("settings")
        compose.onNodeWithText("Created by S. M. Monowar Kayser").assertIsDisplayed()
        compose.onNode(isRoot()).captureRoboImage("${System.getProperty("nova.shots")}/39-settings-about.png")
    }

    @Test
    fun homeCanBeUsedByEveryone() {
        compose.setContent { NovaTheme(Lang.EN) { Home(AssistantState(turns = chat), nova, 0, {}, {}) } }
        everythingCanBeUsed("home")
    }

    @Test
    fun deletingNeedsASecondTap() {
        compose.mainClock.autoAdvance = true
        app.store.addNote("Buy eggs")
        compose.setContent { NovaTheme(Lang.EN) { Saved {} } }
        compose.onNode(hasContentDescription("Delete Buy eggs")).performClick()
        assertEquals(1, app.store.notes.value.size)
        compose.onNode(hasContentDescription("Tap again to delete Buy eggs")).performClick()
        assertEquals(0, app.store.notes.value.size)
    }

    @Test
    fun routinesCanBeChanged() {
        compose.mainClock.autoAdvance = true
        app.store.saveRoutine(null, "bedtime", listOf("mute"))
        compose.setContent { NovaTheme(Lang.EN) { Routines {} } }
        compose.onNodeWithText("“bedtime”").performClick()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction() and hasText("bedtime")).performTextReplacement("good night")
        compose.onNode(hasContentDescription("Save routine")).performClick()
        compose.waitForIdle()
        assertEquals(listOf("good night"), app.store.routines.value.map { it.phrase })
        assertEquals(listOf("mute"), app.store.routines.value.single().steps)
    }

    @Test
    fun linesPassUnderTheGlassBar() {
        compose.mainClock.autoAdvance = true
        compose.setContent { NovaTheme(Lang.EN, dark = true) { SettingsPage(0, {}, {}, {}) } }
        compose.onNode(hasScrollAction()).performTouchInput { swipeUp(startY = height * 0.8f, endY = height * 0.55f, durationMillis = 900) }
        compose.waitForIdle()
        compose.onNodeWithText("Settings").assertIsDisplayed()
        compose.onNode(isRoot()).captureRoboImage("${System.getProperty("nova.shots")}/40-under-glass.png")
    }
}
