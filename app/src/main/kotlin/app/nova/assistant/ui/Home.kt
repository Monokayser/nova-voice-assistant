package app.nova.assistant.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nova.assistant.service.WakeService
import app.nova.assistant.Assistant
import app.nova.assistant.AssistantState
import app.nova.assistant.Cue
import app.nova.assistant.Phase
import app.nova.assistant.R
import app.nova.assistant.actions.Show
import app.nova.assistant.nova
import app.nova.assistant.service.isFull
import app.nova.core.Engine
import app.nova.core.Lang
import kotlinx.coroutines.delay

/**
 * The first screen: a display of light, one line of large words, a row of things to ask for and the talk button.
 * An answer takes the same places as the offer did, so there is one thing to look at and it never moves.
 */
@Composable
fun Home(state: AssistantState, assistant: Assistant, typeNow: Int, onCommands: () -> Unit, onSettings: () -> Unit) {
    var typing by rememberSaveable { mutableStateOf(false) }
    var asked by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(typeNow) {
        if (typeNow > asked) typing = true
        asked = typeNow
    }
    val still = LocalStill.current
    val torch = torchIsOn()
    var held by remember { mutableStateOf<Int?>(null) }
    val turns = state.turns
    val latest = turns.lastOrNull()
    val tour = tour(state.phase == Phase.IDLE && turns.isEmpty() && state.hint == null && !typing)
    val pager = rememberPagerState(initialPage = turns.lastIndex.coerceAtLeast(0)) { turns.size }
    LaunchedEffect(latest?.id) { if (turns.isNotEmpty()) if (still) pager.scrollToPage(turns.lastIndex) else pager.animateScrollToPage(turns.lastIndex) }
    val seen = turns.getOrNull(pager.currentPage)
    val listening = state.phase == Phase.LISTENING
    // A question stays on the screen while Nova listens for its answer.
    val question = latest?.takeIf { it.asks && state.partial.isEmpty() && state.hint == null && state.phase != Phase.THINKING }
    val offer = held ?: tour
    val show = when {
        offer != null -> Show(shortcuts[offer].icon)
        listening || state.phase == Phase.THINKING -> null
        else -> seen?.show
    }
    val level by assistant.loudness.collectAsStateWithLifecycle()
    // A phone held sideways has no height to spare, so the display moves beside the words.
    val sideways = LocalConfiguration.current.let { it.screenHeightDp < 480 && it.screenWidthDp > it.screenHeightDp }

    @Composable
    fun Screen(modifier: Modifier = Modifier) = Display(show, state.phase, { level }, modifier, inviting = offer == null && turns.isEmpty(), above = 52.dp)

    @Composable
    fun Words() = Column(Modifier.fillMaxWidth().padding(top = if (sideways) 12.dp else 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().heightIn(min = if (sideways) 48.dp else if (question != null && question.choices.any { iconFor(it) == null }) 72.dp else 104.dp), contentAlignment = Alignment.Center) {
            when {
                offer != null -> Say(phrase(offer, torch, LocalContext.current).let { tr("“$it”", "“$it”") })
                state.partial.isNotEmpty() -> Say(state.partial)
                state.hint != null -> Say(state.hint, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                question != null -> TurnView(question, latest = true)
                listening -> Waiting(state.live)
                turns.isNotEmpty() -> HorizontalPager(pager, verticalAlignment = Alignment.Top, key = { turns[it].id }) { TurnView(turns[it], latest = it == turns.lastIndex) }
                state.phase == Phase.IDLE -> Say(tr("Tap to talk", "চেপে বলুন"))
            }
        }
        val quiet = state.partial.isEmpty() && state.hint == null && !listening && offer == null
        if (quiet && turns.size > 1) PageMarks(turns.size, pager.currentPage)
        Box(Modifier.fillMaxWidth().padding(vertical = if (sideways) 0.dp else 8.dp).heightIn(min = 60.dp), contentAlignment = Alignment.Center) {
            when {
                question != null && question.choices.isNotEmpty() -> Choices(question.choices) { assistant.submit(it) }
                listening -> Where(state.engine)
                state.phase == Phase.THINKING -> Unit
                else -> Shortcuts(offer, torch, onHold = { held = it }) { held = null; assistant.submit(it) }
            }
        }
    }

    @Composable
    fun Controls() {
        if (typing) TypeBar({ typing = false }, assistant::submit) else Row(
            Modifier.widthIn(max = 460.dp).fillMaxWidth().padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 24.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(R.drawable.ic_keyboard, tr("Type instead", "লিখে জানান"), size = 56.dp, glass = true) { assistant.silence(keepQuestion = true); typing = true }
            TalkButton(state.phase, state.live, assistant::toggle)
            IconButton(R.drawable.ic_grid, tr("What you can say", "যা যা বলা যায়"), size = 56.dp, glass = true, onClick = onCommands)
        }
    }

    Box(Modifier.fillMaxSize().backdrop(state.live).safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
        if (sideways) Row(Modifier.fillMaxSize()) {
            Screen(Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight().padding(top = 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Column(Modifier.padding(horizontal = 16.dp).glass().verticalScroll(rememberScrollState())) { Words() } }
                Controls()
            }
        } else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val most = maxHeight * 0.74f
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Screen(Modifier.weight(1f).fillMaxWidth())
                    Column(Modifier.widthIn(max = 600.dp).padding(horizontal = 16.dp).heightIn(max = most).glass().verticalScroll(rememberScrollState())) { Words() }
                }
            }
            Controls()
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LanguageSwitch()
            Spacer(Modifier.weight(1f))
            if (turns.isNotEmpty() && state.phase == Phase.IDLE) IconButton(R.drawable.ic_close, tr("Clear conversation", "কথোপকথন মুছুন"), size = 48.dp, glass = true) { assistant.clear() }
            IconButton(R.drawable.ic_settings, tr("Settings", "সেটিংস"), size = 48.dp, glass = true, onClick = onSettings)
        }
    }
}

/** On a fresh start the display goes once through the things you can ask for, then rests. Null while it rests. */
@Composable
private fun tour(running: Boolean): Int? {
    var at by remember { mutableStateOf<Int?>(null) }
    val still = LocalStill.current
    LaunchedEffect(running) {
        at = null
        if (!running || still) return@LaunchedEffect
        delay(2200)
        for (i in shortcuts.indices) {
            at = i
            delay(2800)
        }
        at = null
    }
    return at.takeIf { running }
}

/** Says so only when the microphone takes noticeably long to open. */
@Composable
private fun Waiting(live: Boolean) {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(600); slow = true }
    if (live) Say(tr("Listening", "শুনছি"), faint = true) else if (slow) Say(tr("One moment", "একটু অপেক্ষা করুন"), faint = true)
}

/** A cloud when your voice may leave the phone, a phone when it stays here. */
@Composable
private fun Where(engine: Engine?) {
    val (icon, label) = when (engine) {
        Engine.PHONE -> R.drawable.ic_cloud to tr("Using your phone's speech service", "ফোনের স্পিচ সার্ভিস ব্যবহার হচ্ছে")
        Engine.PHONE_OFFLINE, Engine.BUILT_IN -> R.drawable.ic_onphone to tr("Offline, on this phone", "অফলাইন, এই ফোনেই")
        null -> return
    }
    Icon(painterResource(icon), label, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A for English, অ for Bangla: each is the first letter of its own alphabet. */
@Composable
private fun LanguageSwitch() {
    val app = LocalContext.current.nova
    val current = LocalLang.current
    Row(Modifier.glass(CircleShape).selectableGroup()) {
        for ((lang, letter, name) in listOf(Triple(Lang.EN, "A", "English"), Triple(Lang.BN, "অ", "বাংলা"))) {
            val chosen = lang == current
            Box(
                Modifier.size(48.dp).padding(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onBackground.copy(alpha = if (chosen) 1f else 0f)).selectable(chosen, role = Role.RadioButton) { app.sounds.play(Cue.TAP); app.settings.update { it.copy(lang = lang) } }.semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) { Text(letter, style = MaterialTheme.typography.titleMedium, color = if (chosen) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

/** What an icon on the first screen says for you. */
internal data class Shortcut(@DrawableRes val icon: Int, val en: String, val bn: String, val sayEn: String, val sayBn: String)

internal val shortcuts = listOf(
    Shortcut(R.drawable.ic_call, "Call", "কল", "Call someone", "কাউকে কল করো"),
    Shortcut(R.drawable.ic_message, "Message", "মেসেজ", "Send a message", "মেসেজ পাঠাও"),
    Shortcut(R.drawable.ic_alarm, "Alarm", "অ্যালার্ম", "Set an alarm", "অ্যালার্ম দাও"),
    Shortcut(R.drawable.ic_bell, "Remind", "রিমাইন্ড", "Set a reminder", "রিমাইন্ডার দাও"),
    Shortcut(R.drawable.ic_weather, "Weather", "আবহাওয়া", "What's the weather?", "আজকের আবহাওয়া কেমন"),
    Shortcut(R.drawable.ic_torch, "Torch", "টর্চ", "Turn on the flashlight", "টর্চ জ্বালাও"),
    Shortcut(R.drawable.ic_music, "Music", "গান", "Play music", "গান চালাও"),
    Shortcut(R.drawable.ic_camera, "Camera", "ক্যামেরা", "Open the camera", "ক্যামেরা খোলো"),
)

/** The same two icons, when the light or the music is already on. */
internal val torchOff = "Turn off the flashlight" to "টর্চ বন্ধ করো"
internal val musicOff = "Pause the music" to "গান বন্ধ করো"

/** What this icon says for you. It is also what to say next time. */
@Composable
private fun phrase(i: Int, torch: Boolean, context: Context): String {
    val it = shortcuts[i]
    val words = when {
        it.icon == R.drawable.ic_torch && torch -> torchOff
        it.icon == R.drawable.ic_music && context.getSystemService(AudioManager::class.java).isMusicActive -> musicOff
        else -> it.sayEn to it.sayBn
    }
    return tr(words.first, words.second)
}

@Composable
private fun Shortcuts(offer: Int?, torch: Boolean, onHold: (Int?) -> Unit, onSay: (String) -> Unit) {
    val context = LocalContext.current
    val phrases = shortcuts.indices.map { phrase(it, torch, context) }
    val on = onOff(torch)
    IconRow(
        shortcuts.map { it.icon }, shortcuts.map { tr(it.en, it.bn) }, offer, Modifier.widthIn(max = 520.dp).padding(horizontal = 8.dp),
        state = { if (shortcuts[it].icon == R.drawable.ic_torch) on else null }, onHold = onHold,
    ) { onSay(phrases[it]) }
}

/** Follows the torch itself, so the tile is right even when something else switched it. */
@Composable
private fun torchIsOn(): Boolean {
    val context = LocalContext.current
    var on by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val cameras = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val watch = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                on = enabled
            }
        }
        val watching = runCatching { cameras.registerTorchCallback(watch, Handler(Looper.getMainLooper())) }.isSuccess
        onDispose { if (watching) cameras.unregisterTorchCallback(watch) }
    }
    return on
}

/** First run: the one thing Nova cannot work without, then opening over other apps, then answering to its name. */
@Composable
fun Welcome() {
    val context = LocalContext.current
    val app = context.nova
    var step by rememberSaveable { mutableIntStateOf(0) }
    val finish = { app.settings.update { it.copy(welcomed = true) } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        step = if (context.isAssistant()) 2 else 1
    }
    // Back from Android's settings with Nova chosen.
    LifecycleResumeEffect(step) {
        if (step == 1 && context.isAssistant()) step = 2
        onPauseOrDispose { }
    }
    if (step == 0) WelcomePage(
        tr("Say it, and it's done", "বলুন, হয়ে যাবে"), tr("Nova needs the microphone to hear you.", "আপনার কথা শুনতে Nova-র মাইক্রোফোন লাগবে।"), tr("Allow microphone", "মাইক্রোফোনের অনুমতি দিন"),
        go = { ask.launch(listOfNotNull(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS.takeIf { Build.VERSION.SDK_INT >= 33 }).toTypedArray()) },
    ) { Display(remember { Show(R.drawable.ic_mic) }, Phase.IDLE, { 0f }, Modifier.fillMaxSize()) }
    else if (step == 1) OverAppsPage(go = { context.go(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS), Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }, later = { step = 2 })
    else HandsFreePage(
        go = {
            if (context.canHear) {
                app.settings.update { it.copy(wakeWord = true) }
                WakeService.start(context)
            }
            finish()
        },
        later = finish,
    )
}

@Composable
internal fun HandsFreePage(go: () -> Unit, later: () -> Unit) = WelcomePage(
    tr("Just say “Nova”", "শুধু “Nova” বলুন"),
    tr("Nova answers when you call it, even with the screen off. It listens for its name on the phone itself. Uses more battery.", "স্ক্রিন বন্ধ থাকলেও ডাকলেই Nova সাড়া দেবে। নাম শোনার কাজটা ফোনেই হয়। ব্যাটারি বেশি লাগে।"),
    tr("Turn on", "চালু করুন"), go, later,
) { Display(remember { Show(R.drawable.ic_wave) }, Phase.IDLE, { 0f }, Modifier.fillMaxSize()) }

@Composable
internal fun OverAppsPage(go: () -> Unit, later: () -> Unit) = WelcomePage(
    tr("Over any app", "যেকোনো অ্যাপের ওপরে"), tr("On the next screen, tap “Digital assistant app” and pick Nova. Then Nova opens over any app.", "পরের স্ক্রিনে “Digital assistant app” চেপে Nova বাছুন। তারপর যেকোনো অ্যাপের ওপর Nova খুলবে।"),
    tr("Choose Nova", "Nova বাছুন"), go, later,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.align(Alignment.Center).size(178.dp, 300.dp).glass(shape)) {
        Column(Modifier.weight(1f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            for (wide in listOf(0.7f, 0.9f, 0.5f, 0.8f, 0.6f)) Box(Modifier.fillMaxWidth(wide).height(8.dp).clip(CircleShape).background(colors.outlineVariant))
        }
        Horizon(Phase.LISTENING, { 0.7f }, Modifier.fillMaxWidth().background(Color(0xE60B0E13)).height(64.dp), pitch = 5.dp)
    }
}

@Composable
private fun WelcomePage(title: String, line: String, action: String, go: () -> Unit, later: (() -> Unit)? = null, picture: @Composable BoxScope.() -> Unit) = Box(Modifier.fillMaxSize().backdrop().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
    Column(Modifier.widthIn(max = 600.dp).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val most = maxHeight * 0.66f
            Column {
                Box(Modifier.weight(1f).fillMaxWidth().padding(top = 48.dp), content = picture)
                Column(Modifier.padding(horizontal = 16.dp).heightIn(max = most).glass().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, Modifier.fillMaxWidth().semantics { heading() }, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
                    Text(line, Modifier.fillMaxWidth().padding(top = 12.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            }
        }
        MainButton(action, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp).heightIn(min = 60.dp), onClick = sounding(then = go))
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        LanguageSwitch()
        if (later != null) IconButton(R.drawable.ic_close, tr("Later", "পরে"), size = 48.dp, glass = true, onClick = later)
    }
}

internal data class Group(@DrawableRes val icon: Int, val en: String, val bn: String, val sayEn: List<String>, val sayBn: List<String>)

internal val groups = listOf(
    Group(
        R.drawable.ic_call, "Calls", "কল",
        listOf("Call Mum", "Call Rahim on speaker", "Text Rahim I'm on my way", "Send a WhatsApp message to Karim saying hello"),
        listOf("মাকে কল করো", "রহিমকে মেসেজ পাঠাও আমি আসছি", "করিমকে হোয়াটসঅ্যাপে মেসেজ দাও কাল দেখা হবে"),
    ),
    Group(
        R.drawable.ic_alarm, "Time", "সময়",
        listOf("Set an alarm for 6:30 am every weekday", "Set a timer for 10 minutes", "Remind me to pay rent tomorrow at 9", "Show my reminders", "Remind me to take my medicine every day at 9", "What's on my calendar tomorrow?", "What time is it in London?"),
        listOf("প্রতিদিন সকাল ৭টায় অ্যালার্ম দাও", "১০ মিনিটের টাইমার দাও", "আমাকে বিকাল ৫টায় ওষুধ খেতে মনে করিয়ে দাও"),
    ),
    Group(
        R.drawable.ic_music, "Media", "গান",
        listOf("Open YouTube", "Play Rabindra Sangeet on YouTube", "Play lofi on Spotify", "Pause the music", "Next song", "Take a selfie", "Search for cheap flights to Dubai"),
        listOf("ইউটিউব খোলো", "ইউটিউবে রবীন্দ্রসংগীত চালাও", "গান বন্ধ করো", "পরের গান", "সেলফি তোলো", "গুগলে মোবাইলের দাম সার্চ করো"),
    ),
    Group(
        R.drawable.ic_settings, "Phone", "ফোন",
        listOf("Turn on the flashlight", "Set volume to 40", "Turn the brightness up", "Put my phone on silent", "Turn on do not disturb", "How much battery is left?", "Turn on Wi-Fi"),
        listOf("টর্চ জ্বালাও", "ভলিউম ৪০ করো", "ব্রাইটনেস বাড়াও", "ফোন সাইলেন্ট করো", "ব্যাটারি কত আছে", "ওয়াইফাই চালু করো"),
    ),
    Group(
        R.drawable.ic_place, "Find", "খোঁজ",
        listOf("Navigate to the airport", "Find a pharmacy near me", "What's the weather in Dhaka tomorrow?", "Who was Begum Rokeya?", "What's 15 percent of 240?", "Convert 5 miles to kilometres"),
        listOf("গুলশান যাওয়ার রাস্তা দেখাও", "ঢাকার আবহাওয়া কেমন", "বেগম রোকেয়া কে ছিলেন", "২৪০ এর ১৫ শতাংশ কত", "এখন কয়টা বাজে"),
    ),
    Group(
        R.drawable.ic_note, "Notes", "নোট",
        listOf("Take a note: buy eggs and milk", "Add milk to my shopping list", "Read my notes"),
        listOf("নোট লেখো দুধ কিনতে হবে", "আমার নোট পড়ো"),
    ),
    Group(
        R.drawable.ic_touch, "Screen", "স্ক্রিন",
        listOf("Go back", "Scroll down", "Tap Send", "Type see you soon", "Take a screenshot", "Lock the phone", "Read my notifications"),
        listOf("পেছনে যাও", "নিচে স্ক্রল করো", "স্ক্রিনশট নাও", "নোটিফিকেশন পড়ো"),
    ),
    Group(
        R.drawable.ic_layers, "Together", "একসাথে",
        listOf("Turn on the flashlight and set volume to 20", "Set a timer for 5 minutes, then play music"),
        listOf("টর্চ জ্বালাও আর ভলিউম ২০ করো", "৫ মিনিটের টাইমার দাও তারপর গান চালাও"),
    ),
)

/** One kind of command at a time, so there is never a wall of text. */
@Composable
fun Commands(onBack: () -> Unit, onSay: (String) -> Unit) {
    val bangla = LocalLang.current == Lang.BN
    val full = LocalContext.current.isFull
    val shown = groups.filter { (!bangla || it.sayBn.isNotEmpty()) && (full || it.icon != R.drawable.ic_touch) }
    var chosen by rememberSaveable { mutableIntStateOf(0) }
    var held by remember { mutableStateOf<Int?>(null) }
    val group = shown[(held ?: chosen).coerceAtMost(shown.lastIndex)]
    PageFrame(tr(group.en, group.bn), onBack, top = {
        // On a short screen the words matter more than the picture.
        if (LocalConfiguration.current.screenHeightDp >= 600) Display(remember(group) { Show(group.icon) }, Phase.IDLE, { 0f }, Modifier.fillMaxWidth().height(196.dp))
        IconRow(shown.map { it.icon }, shown.map { tr(it.en, it.bn) }, chosen, Modifier.padding(horizontal = 8.dp), onHold = { held = it }) { chosen = it }
    }) {
        val lines = if (bangla) group.sayBn else group.sayEn
        item {
            Panel {
                for (line in lines) Box(
                    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = sounding { onSay(line) }).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) { Text("“$line”", style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}
