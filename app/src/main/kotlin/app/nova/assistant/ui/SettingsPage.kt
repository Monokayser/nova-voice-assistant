package app.nova.assistant.ui

import androidx.compose.runtime.LaunchedEffect
import app.nova.assistant.data.Routine
import kotlinx.coroutines.delay
import android.text.format.DateFormat
import java.util.Date
import android.Manifest
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nova.assistant.Cue
import app.nova.assistant.R
import app.nova.assistant.actions.Executor
import app.nova.assistant.actions.Reminders
import app.nova.assistant.nova
import app.nova.assistant.service.ControlService
import app.nova.assistant.service.NotificationReader
import app.nova.assistant.service.NovaInteractionService
import app.nova.assistant.service.WakeService
import app.nova.assistant.service.isDefault
import app.nova.assistant.service.isFull
import app.nova.assistant.speech.PhoneListener
import app.nova.core.Lang
import kotlin.math.roundToInt

internal fun Context.go(vararg intents: Intent) {
    for (intent in intents) try {
        return startActivity(intent)
    } catch (_: ActivityNotFoundException) {
    } catch (_: SecurityException) {
    }
}

internal fun Context.isAssistant(): Boolean =
    if (Build.VERSION.SDK_INT >= 29) getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_ASSISTANT)
    else NovaInteractionService.isDefault(this)

private data class Permit(@DrawableRes val icon: Int, val en: String, val bn: String, val on: Boolean, val open: () -> Unit)

@Composable
fun SettingsPage(visits: Int, onBack: () -> Unit, onSaved: () -> Unit, onRoutines: () -> Unit) {
    val context = LocalContext.current
    val app = context.nova
    val prefs by app.settings.flow.collectAsStateWithLifecycle()
    var changes by remember { mutableIntStateOf(0) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { changes++ }
    val listen = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (context.canHear) {
            app.settings.update { it.copy(wakeWord = true) }
            WakeService.start(context)
        }
        changes++
    }
    val own = Uri.fromParts("package", context.packageName, null)
    val appPage = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, own)

    PageFrame(tr("Settings", "সেটিংস"), onBack) {
        item {
            key(visits, changes) {
                Column {
                    val assistant = context.isAssistant()
                    Line(
                        R.drawable.ic_assistant, tr("Open from any app", "যেকোনো অ্যাপ থেকে খুলুন"), if (assistant) null else tr("Make Nova your default assistant", "Nova-কে ডিফল্ট অ্যাসিস্ট্যান্ট করুন"),
                        onClick = { context.go(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS), Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) },
                    ) { Mark(assistant) }
                    Toggle(R.drawable.ic_wave, "“Hey Nova”", tr("Uses a little more battery", "ব্যাটারি একটু বেশি লাগে"), prefs.wakeWord) { on ->
                        if (!on) {
                            app.settings.update { it.copy(wakeWord = false) }
                            WakeService.stop(context)
                        } else {
                            listen.launch(listOfNotNull(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS.takeIf { Build.VERSION.SDK_INT >= 33 }).toTypedArray())
                        }
                    }
                    if (prefs.wakeWord && !assistant) Line(
                        R.drawable.ic_window, tr("Show over other apps", "অন্য অ্যাপের ওপর দেখান"), tr("“Hey Nova” needs this", "“Hey Nova”-র জন্য লাগবে"),
                        onClick = { context.go(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, own)) },
                    ) { Mark(Settings.canDrawOverlays(context)) }
                    // Many phones stop apps in the background after a while, and "Hey Nova" goes quiet with them.
                    if (prefs.wakeWord) Line(
                        R.drawable.ic_battery, tr("Keep it listening", "শোনা চালু রাখুন"), tr("Set Nova's battery use to unrestricted", "Nova-র ব্যাটারি ব্যবহার unrestricted করুন"),
                        onClick = { context.go(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), appPage) },
                    ) { Mark(context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)) }
                }
            }
        }
        gap()
        item {
            Toggle(R.drawable.ic_voice, tr("Speak replies", "উত্তর পড়ে শোনান"), on = prefs.speakReplies) { on -> app.settings.update { it.copy(speakReplies = on) } }
            if (prefs.speakReplies) Row(verticalAlignment = Alignment.CenterVertically) {
                Steps(R.drawable.ic_speed, tr("Speaking speed", "বলার গতি"), 6, ((prefs.speechRate - 0.6f) / 0.2f).roundToInt().coerceIn(0, 5), Modifier.weight(1f)) { step ->
                    app.sounds.play(Cue.TAP)
                    app.settings.update { it.copy(speechRate = 0.6f + 0.2f * step) }
                }
                IconButton(R.drawable.ic_settings, tr("Choose a voice", "কণ্ঠ বাছুন"), Modifier.padding(end = 12.dp)) { context.go(Intent("com.android.settings.TTS_SETTINGS")) }
            }
            Toggle(R.drawable.ic_sound, tr("Sounds", "শব্দ"), on = prefs.sounds) { on ->
                app.settings.update { it.copy(sounds = on) }
                if (on) app.sounds.play(Cue.TAP)
            }
            Toggle(R.drawable.ic_offline, tr("Offline only", "শুধু অফলাইন"), tr("Nothing leaves this phone", "কিছুই ফোনের বাইরে যায় না"), prefs.offlineOnly) { on -> app.settings.update { it.copy(offlineOnly = on) } }
            if (PhoneListener.canDownload(context)) {
                var asked by remember { mutableStateOf(false) }
                Line(
                    R.drawable.ic_download, tr("Offline Bangla", "অফলাইন বাংলা"), if (asked) tr("Requested. Not every phone has it.", "নামাতে বলা হয়েছে। সব ফোনে থাকে না।") else null,
                    onClick = { PhoneListener.download(context, Lang.BN); asked = true },
                )
            }
        }
        gap()
        item {
            Line(R.drawable.ic_routine, tr("Routines", "রুটিন"), onClick = onRoutines) { Next() }
            Line(R.drawable.ic_note, tr("Notes and reminders", "নোট ও রিমাইন্ডার"), onClick = onSaved) { Next() }
            var city by rememberSaveable { mutableStateOf(prefs.homeCity) }
            Row(Modifier.padding(horizontal = 24.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Icon(painterResource(R.drawable.ic_weather), null, Modifier.size(26.dp))
                Field(
                    city, { value -> city = value; app.settings.update { it.copy(homeCity = value.trim()) } }, tr("City for weather", "আবহাওয়ার শহর"), Modifier.weight(1f), example = tr("Where I am", "যেখানে আছি"),
                    keys = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
            }
        }
        gap()
        item {
            key(visits, changes) {
                fun permission(@DrawableRes icon: Int, en: String, bn: String, name: String): Permit {
                    val on = context.allowed(name)
                    return Permit(icon, en, bn, on) { if (on) context.go(appPage) else ask.launch(arrayOf(name)) }
                }
                val permits = listOfNotNull(
                    permission(R.drawable.ic_person, "Contacts", "কন্টাক্ট", Manifest.permission.READ_CONTACTS),
                    permission(R.drawable.ic_call, "Calls", "কল", Manifest.permission.CALL_PHONE),
                    permission(R.drawable.ic_message, "Texts", "এসএমএস", Manifest.permission.SEND_SMS),
                    permission(R.drawable.ic_calendar, "Calendar", "ক্যালেন্ডার", Manifest.permission.READ_CALENDAR),
                    permission(R.drawable.ic_place, "Location", "লোকেশন", Manifest.permission.ACCESS_COARSE_LOCATION),
                    Permit(R.drawable.ic_brightness, "Brightness", "ব্রাইটনেস", Settings.System.canWrite(context)) { context.go(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, own)) },
                    Permit(R.drawable.ic_quiet, "Do Not Disturb", "ডু নট ডিস্টার্ব", context.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted) {
                        context.go(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                    },
                    Permit(R.drawable.ic_bell, "Read alerts", "নোটিফিকেশন", NotificationReader.active != null) { context.go(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }.takeIf { context.isFull },
                    Permit(R.drawable.ic_touch, "Screen control", "স্ক্রিন নিয়ন্ত্রণ", ControlService.active != null) { context.go(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }.takeIf { context.isFull },
                )
                Column {
                    Heading(
                        tr("Nova may use", "Nova ব্যবহার করতে পারে"),
                        if (!context.isFull) tr("Tap to allow or change. Nova also asks when a command needs one.", "অনুমতি দিতে বা বদলাতে চাপুন। কোনো কাজে দরকার হলে Nova নিজেও চাইবে।") else tr(
                            "Tap to allow or change. Nova also asks when a command needs one.\n\nScreen control lets you go back, scroll, tap and type by voice.\n\nIf Android says “restricted setting”, open Nova's app info, tap the three dots and choose “Allow restricted settings”. Only do this for apps you trust.",
                            "অনুমতি দিতে বা বদলাতে চাপুন। কোনো কাজে দরকার হলে Nova নিজেও চাইবে।\n\nস্ক্রিন নিয়ন্ত্রণ দিলে মুখে বলে পেছনে যাওয়া, স্ক্রল, চাপ ও লেখা যায়।\n\nঅ্যান্ড্রয়েড “restricted setting” দেখালে Nova-র অ্যাপ ইনফোতে গিয়ে তিন ডট থেকে “Allow restricted settings” দিন। শুধু বিশ্বস্ত অ্যাপের জন্য এটা করুন।",
                        ),
                    )
                    PermitGrid(permits)
                }
            }
        }
        gap()
        item { ClaudeKey(prefs.hasClaudeKey) }
        gap()
        item { About() }
    }
}

private fun LazyListScope.gap() = item { Spacer(Modifier.height(26.dp)) }

@Composable
private fun About() {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    fun page(path: String) = context.go(Intent(Intent.ACTION_VIEW, Uri.parse(PROJECT + path)))
    Column {
        Line(R.drawable.ic_nova, "Nova $version", tr("Created by S. M. Monowar Kayser", "নির্মাতা: S. M. Monowar Kayser"), onClick = { page("") }) { Next() }
        Line(R.drawable.ic_info, tr("Credits and licences", "কৃতজ্ঞতা ও লাইসেন্স"), tr("Weather data by Open-Meteo.com, facts from Wikipedia", "আবহাওয়া Open-Meteo.com, তথ্য Wikipedia থেকে"), onClick = { page("/blob/main/THIRD_PARTY_NOTICES.md") }) { Next() }
    }
}

private const val PROJECT = "https://github.com/Monokayser/nova-voice-assistant"

/** Two to a row, or one when the text is large. A full point means allowed, a hollow one means not. */
@Composable
private fun PermitGrid(permits: List<Permit>) = BoxWithConstraints(Modifier.padding(horizontal = 10.dp)) {
    val columns = if (maxWidth / (150.dp * LocalDensity.current.fontScale) >= 2f) 2 else 1
    Column {
        for (row in permits.chunked(columns)) Row(Modifier.fillMaxWidth()) {
            for (p in row) {
                val now = onOff(p.on)
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = sounding(then = p.open)).semantics(mergeDescendants = true) { stateDescription = now }
                        .heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(painterResource(p.icon), null, Modifier.size(24.dp))
                    Text(tr(p.en, p.bn), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                    Mark(p.on, named = false)
                }
            }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** A full point when it is set up, a hollow one when there is something to do. */
@Composable
private fun Mark(on: Boolean, named: Boolean = true) {
    val ink = MaterialTheme.colorScheme.onBackground
    val rest = MaterialTheme.colorScheme.outline
    val label = onOff(on)
    Canvas(Modifier.size(14.dp).then(if (named) Modifier.semantics { contentDescription = label } else Modifier)) {
        if (on) drawCircle(ink, 5.5.dp.toPx()) else drawCircle(rest, 5.dp.toPx(), style = Stroke(1.6.dp.toPx()))
    }
}

@Composable
private fun Next() = Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun ClaudeKey(saved: Boolean) {
    val app = LocalContext.current.nova
    var open by rememberSaveable { mutableStateOf(false) }
    var entry by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    Column {
        Line(R.drawable.ic_bulb, tr("Smarter answers", "আরও ভালো উত্তর"), if (saved) tr("Claude key saved, encrypted", "Claude কী এনক্রিপ্ট করে রাখা") else tr("Optional", "ঐচ্ছিক"), onClick = { open = !open }) {
            if (saved) IconButton(R.drawable.ic_delete, tr("Remove the key", "কী সরান"), size = 48.dp) { app.settings.setClaudeKey(null) } else Next()
        }
        AnimatedVisibility(open || saved) {
            Column(Modifier.padding(start = 70.dp, end = 24.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    tr(
                        "Uses your own Claude API key from platform.claude.com. Your questions go to Anthropic, who bill your account.",
                        "platform.claude.com থেকে নেওয়া আপনার নিজের Claude API কী লাগে। প্রশ্নগুলো Anthropic-এ যায়, খরচ আপনার অ্যাকাউন্টে হয়।",
                    ),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!saved) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Field(
                        entry, { entry = it; failed = false }, tr("Claude API key", "Claude API কী"), Modifier.weight(1f),
                        problem = if (failed) tr("This phone couldn't store it safely, so it wasn't saved.", "ফোনে নিরাপদে রাখা যায়নি, তাই সেভ হয়নি।") else null,
                        hidden = PasswordVisualTransformation(), keys = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    IconButton(R.drawable.ic_check, tr("Save", "সেভ"), solid = true, enabled = entry.isNotBlank()) {
                        failed = !app.settings.setClaudeKey(entry)
                        entry = ""
                    }
                }
            }
        }
    }
}

@Composable
private fun Remove(what: String, onClick: () -> Unit) {
    // There is no undo, so a stray touch only arms it, for a few seconds.
    var sure by remember { mutableStateOf(false) }
    LaunchedEffect(sure) { if (sure) { delay(4000); sure = false } }
    IconButton(R.drawable.ic_delete, if (sure) tr("Tap again to delete $what", "$what মুছতে আবার চাপুন") else tr("Delete $what", "$what মুছুন"), size = 48.dp, solid = sure) { if (sure) onClick() else sure = true }
}

@Composable
fun Saved(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = context.nova.store
    val lang = LocalLang.current
    val notes by store.notes.collectAsStateWithLifecycle()
    val reminders by store.reminders.collectAsStateWithLifecycle()
    PageFrame(tr("Notes and reminders", "নোট ও রিমাইন্ডার"), onBack) {
        if (reminders.isEmpty()) item { Line(R.drawable.ic_bell, tr("No reminders", "কোনো রিমাইন্ডার নেই"), tr("“Remind me to call home at 8 pm”", "“আমাকে রাত ৮টায় বাসায় কল করতে মনে করিয়ে দাও”")) }
        items(reminders.size, key = { "r${reminders[it].id}" }) { i ->
            val r = reminders[i]
            val at = Date(r.at)
            val clock = DateFormat.getTimeFormat(context).format(at)
            Line(R.drawable.ic_bell, r.text, if (r.days.isEmpty()) "${DateFormat.getMediumDateFormat(context).format(at)}, $clock" else "$clock, ${Executor.repeating(r.days, lang)}") { Remove(r.text) { Reminders.cancel(context, r) } }
        }
        gap()
        if (notes.isEmpty()) item { Line(R.drawable.ic_note, tr("No notes", "কোনো নোট নেই"), tr("“Take a note”", "“নোট লেখো”")) }
        items(notes.size, key = { "n${notes[it].id}" }) { i -> Line(R.drawable.ic_note, notes[i].text) { Remove(notes[i].text.take(30)) { store.removeNote(notes[i].id) } } }
    }
}

@Composable
fun Routines(onBack: () -> Unit) {
    val store = LocalContext.current.nova.store
    val routines by store.routines.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    var phrase by rememberSaveable { mutableStateOf("") }
    var steps by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    fun edit(routine: Routine?) {
        editing = routine?.id
        phrase = routine?.phrase.orEmpty()
        steps = routine?.steps.orEmpty().joinToString("\n")
    }
    PageFrame(tr("Routines", "রুটিন"), onBack) {
        items(routines.size, key = { routines[it].id }) { i ->
            val routine = routines[i]
            Line(R.drawable.ic_routine, "“${routine.phrase}”", routine.steps.joinToString("\n"), onClick = { edit(routine); adding = true }) {
                Remove(routine.phrase) { store.removeRoutine(routine.id); if (editing == routine.id) { edit(null); adding = false } }
            }
        }
        item {
            Line(R.drawable.ic_add, tr("New routine", "নতুন রুটিন"), tr("One phrase, several things", "এক কথায় কয়েকটা কাজ"), onClick = { if (editing != null) edit(null) else adding = !adding })
            AnimatedVisibility(adding) {
                Column(Modifier.padding(start = 70.dp, end = 24.dp, top = 6.dp, bottom = 14.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Field(phrase, { phrase = it }, tr("When I say", "যখন আমি বলি"), Modifier.fillMaxWidth(), example = tr("bedtime", "ঘুমানোর সময়"))
                    Field(
                        steps, { steps = it }, tr("Do these, one per line", "এগুলো করো, প্রতি লাইনে একটা"), Modifier.fillMaxWidth(), lines = 3,
                        example = tr("Put my phone on silent\nSet an alarm for 7 am", "ফোন সাইলেন্ট করো\nসকাল ৭টায় অ্যালার্ম দাও"),
                    )
                    IconButton(R.drawable.ic_check, tr("Save routine", "রুটিন সেভ করুন"), solid = true, enabled = phrase.isNotBlank() && steps.isNotBlank(), cue = Cue.DONE) {
                        store.saveRoutine(editing, phrase.trim(), steps.lines().map { it.trim() }.filter { it.isNotEmpty() })
                        edit(null)
                        adding = false
                    }
                }
            }
        }
    }
}
