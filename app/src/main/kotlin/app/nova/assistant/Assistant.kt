package app.nova.assistant

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.widget.Toast
import app.nova.assistant.R
import app.nova.assistant.actions.Ask
import app.nova.assistant.actions.Executor
import app.nova.assistant.actions.Reply
import app.nova.assistant.actions.ReplyButton
import app.nova.assistant.actions.Show
import app.nova.assistant.online.Claude
import app.nova.assistant.online.Lookup
import app.nova.assistant.online.isOnline
import app.nova.assistant.speech.BuiltInListener
import app.nova.assistant.speech.Failure
import app.nova.assistant.speech.Heard
import app.nova.assistant.speech.Listener
import app.nova.assistant.speech.PhoneListener
import app.nova.core.Bangla
import app.nova.core.Command
import app.nova.core.Engine
import app.nova.core.English
import app.nova.core.Lang
import app.nova.core.Matcher
import app.nova.core.MediaAction
import app.nova.core.SpeechSetup
import app.nova.core.Understanding
import app.nova.core.needsUnlock
import app.nova.core.speechRoute
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Phase { IDLE, LISTENING, THINKING, SPEAKING }

data class Turn(
    val id: Long,
    val you: String,
    val nova: String? = null,
    val button: ReplyButton? = null,
    val choices: List<String> = emptyList(),
    /** Nova is still waiting for the answer to this. */
    val asks: Boolean = false,
    val failed: Boolean = false,
    val show: Show? = null,
)

data class AssistantState(
    val phase: Phase = Phase.IDLE,
    /** The microphone is open and hears you, which can be a moment after listening was asked for. */
    val live: Boolean = false,
    val partial: String = "",
    val turns: List<Turn> = emptyList(),
    /** Which recogniser is listening, so people can tell whether audio may leave the phone. */
    val engine: Engine? = null,
    val hint: String? = null,
    /** Set when the visible screen must ask Android for these permissions. */
    val permissions: List<String> = emptyList(),
    /** Set when the visible screen must ask for the phone to be unlocked. */
    val unlock: Boolean = false,
    /** Goes up each time Nova should step aside for another app. */
    val leave: Int = 0,
)

/** The conversation: listens, works out the command, runs it and answers. Shared by every screen. */
class Assistant(private val context: Context) {
    private val app = context.nova
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sounds = app.sounds
    private val executor = Executor(context)
    private val english = English(contactWords = executor.people::nameLength)
    private val bangla = Bangla(english = english)

    private val mutable = MutableStateFlow(AssistantState())
    val state: StateFlow<AssistantState> = mutable
    val loudness = MutableStateFlow(0f)

    private var listener: Listener? = null
    private var work: Job? = null
    private var pending: Ask? = null
    private var queue: List<Command> = emptyList()
    private var blocked: (suspend () -> Unit)? = null
    private var refused: (suspend () -> Reply)? = null
    private var afterClose: (() -> Boolean)? = null
    private var turnId = 0L
    private var called: List<String> = emptyList()
    private var calledAt = 0L

    /** Something was playing when you began to speak. Nova hushes it to hear you, so this has to be noted first. */
    private var musicWasOn = false

    private val lang get() = app.settings.now.lang
    private fun t(en: String, bn: String) = if (lang == Lang.BN) bn else en

    // ---- Listening ----

    /** Tap on the microphone: start, or use what was heard so far. */
    fun toggle() = when (state.value.phase) {
        Phase.LISTENING -> listener?.finish() ?: silence()
        else -> listen()
    }

    /** Nova was called by name; [said] is every reading of what followed in the same breath. */
    fun calledWith(said: List<String>) {
        called = said
        calledAt = SystemClock.elapsedRealtime()
    }

    /** A fresh start: carries out what was said along with the name, or listens. An old question must not be answered by whatever is said now. */
    fun begin() {
        noteMusic()
        silence()
        val said = called.takeIf { SystemClock.elapsedRealtime() - calledAt < 10_000 }.orEmpty()
        called = emptyList()
        if (said.isEmpty()) return listen()
        mutable.update { it.copy(phase = Phase.THINKING, partial = said.first(), hint = null) }
        work = scope.launch {
            val clear = withContext(Dispatchers.Default) {
                Understanding(::parse).best(said).command !is Command.Unknown || app.store.routines.value.any { r -> said.any { Matcher.score(it, r.phrase) >= 0.9 } }
            }
            // Caught only in part, so ask to hear it properly.
            if (clear) submit(said) else listen()
        }
    }

    private fun noteMusic() {
        musicWasOn = state.value.phase != Phase.SPEAKING && context.getSystemService(AudioManager::class.java).isMusicActive
    }

    fun listen() {
        noteMusic()
        silence(keepQuestion = true)
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            blocked = { listen() }
            mutable.update { it.copy(permissions = listOf(Manifest.permission.RECORD_AUDIO)) }
            return
        }
        mutable.update { it.copy(phase = Phase.LISTENING, live = false, partial = "", hint = null, engine = null) }
        app.speaker.quietForListening()
        sounds.play(Cue.LISTEN)
        work = scope.launch {
            val prefs = app.settings.now
            val route = speechRoute(
                SpeechSetup(
                    lang = prefs.lang, online = isOnline(context), offlineOnly = prefs.offlineOnly,
                    phoneAvailable = PhoneListener.available(context),
                    offlinePackInstalled = PhoneListener.offlineReady(context, prefs.lang),
                ),
            )
            if (route.isEmpty()) {
                idle()
                answer(Reply(noBangla(), failed = true), you = "")
            } else {
                tryEngine(route)
            }
        }
    }

    /** A light tap, so you know when to talk without looking. */
    private fun tick() {
        val vibrator = context.getSystemService(Vibrator::class.java)
        if (vibrator.hasVibrator()) vibrator.vibrate(VibrationEffect.createOneShot(18, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun noBangla() = if (app.settings.now.offlineOnly) {
        "শুধু অফলাইন মোডে বাংলা শুনতে ফোনের বাংলা স্পিচ প্যাক দরকার। সেটিংস থেকে নামিয়ে নিন, অথবা লিখে জানান।"
    } else {
        "বাংলা শুনতে এখন ইন্টারনেট দরকার। আপনি লিখেও জানাতে পারেন।"
    }

    private fun tryEngine(route: List<Engine>) {
        val engine = route.first()
        val listener = when (engine) {
            Engine.PHONE -> PhoneListener(context, lang, offline = false)
            Engine.PHONE_OFFLINE -> PhoneListener(context, lang, offline = true)
            Engine.BUILT_IN -> BuiltInListener(scope, app.model, dictation = pending?.dictation == true)
        }
        this.listener = listener
        mutable.update { it.copy(engine = engine, live = false) }
        listener.start { event ->
            if (this.listener !== listener) return@start
            when (event) {
                Heard.Ready -> {
                    mutable.update { it.copy(live = true) }
                    tick()
                }
                is Heard.Loudness -> loudness.value = event.level
                is Heard.Partial -> mutable.update { it.copy(partial = event.text) }
                is Heard.Final -> {
                    this.listener = null
                    loudness.value = 0f
                    app.speaker.releaseFocus()
                    sounds.play(Cue.HEARD)
                    submit(event.guesses)
                }
                is Heard.Failed -> {
                    this.listener = null
                    loudness.value = 0f
                    val spokeAlready = state.value.partial.isNotEmpty()
                    // Nova itself may use the microphone by now, so a refusal means the speech service may not.
                    if (event.why != Failure.NO_SPEECH && route.size > 1) {
                        // Move to the next engine; only ask for a repeat if they had already started talking.
                        mutable.update { it.copy(partial = "", hint = if (spokeAlready) t("Switched to offline listening. Please say that again.", "অফলাইনে শুনছি। আবার বলুন।") else null) }
                        tryEngine(route.drop(1))
                    } else {
                        app.speaker.releaseFocus()
                        sounds.play(if (event.why == Failure.NO_SPEECH) Cue.HEARD else Cue.ERROR)
                        idle()
                        mutable.update { it.copy(hint = why(event.why)) }
                    }
                }
            }
        }
    }

    private fun why(failure: Failure) = when (failure) {
        Failure.NO_SPEECH -> t("I didn't hear anything.", "কিছু শুনতে পাইনি।")
        Failure.NO_PERMISSION -> t("Your phone's speech service isn't allowed to use the microphone.", "ফোনের স্পিচ সার্ভিসের মাইক্রোফোনের অনুমতি নেই।")
        Failure.BUSY -> t("Another app is using the microphone.", "অন্য অ্যাপ মাইক্রোফোন ব্যবহার করছে।")
        Failure.NETWORK -> t("The connection dropped. Try again.", "ইন্টারনেট বিচ্ছিন্ন। আবার চেষ্টা করুন।")
        Failure.LANGUAGE, Failure.OTHER -> t("Listening didn't work. Try again.", "শোনা যায়নি। আবার চেষ্টা করুন।")
    }

    private fun idle() = mutable.update { it.copy(phase = Phase.IDLE, live = false, partial = "", engine = null) }

    /** Stops listening, thinking and talking. */
    fun silence(keepQuestion: Boolean = false) {
        work?.cancel()
        listener?.let { old ->
            listener = null
            old.cancel()
        }
        app.speaker.stop()
        loudness.value = 0f
        if (!keepQuestion) {
            pending = null
            queue = emptyList()
            blocked = null
            refused = null
            mutable.update { s -> s.copy(turns = s.turns.map { it.copy(choices = emptyList(), asks = false) }, permissions = emptyList(), unlock = false) }
        }
        idle()
    }

    fun clear() {
        silence()
        mutable.update { AssistantState(leave = it.leave) }
    }

    // ---- Understanding ----

    fun submit(text: String) {
        if (text.isBlank()) return
        silence(keepQuestion = true)
        submit(listOf(text.trim()))
    }

    private fun submit(guesses: List<String>) {
        mutable.update { it.copy(phase = Phase.THINKING, live = false, partial = guesses.first(), hint = null) }
        work = scope.launch {
            val question = pending
            pending = null
            val subject = state.value.turns.lastOrNull()?.show
            mutable.update { s -> s.copy(turns = s.turns.map { it.copy(choices = emptyList(), asks = false) }) }
            if (question != null) {
                // When the best guess is a command in its own right, a weaker guess must not count as "yes".
                val first = withContext(Dispatchers.Default) { parse(guesses.first()) }
                val answers = if (first is Command.Unknown || first is Command.Ask) guesses else guesses.take(1)
                val reply = answers.firstNotNullOfOrNull { said ->
                    if (question.choices.isEmpty() && Executor.isCancel(said)) Reply(t("OK, never mind.", "ঠিক আছে, বাদ।")) else question.answer(said)
                }
                if (reply != null) {
                    answer(reply.about(subject), guesses.first()) { question.answer(guesses.first())?.about(subject) }
                    return@launch
                }
                // Not an answer, so treat it as a new command and drop the old plan.
                queue = emptyList()
            }
            val routine = app.store.routines.value.firstOrNull { r -> guesses.any { Matcher.score(it, r.phrase) >= 0.9 } }
            if (routine != null) {
                val steps = withContext(Dispatchers.Default) { routine.steps.map { parse(it) } }
                carryOut(steps, guesses.first())
                return@launch
            }
            val understood = withContext(Dispatchers.Default) { Understanding(::parse).best(guesses) }
            when (val command = understood.command) {
                is Command.Several -> carryOut(command.steps, understood.heard)
                is Command.Ask, is Command.Unknown -> lookUp(command, understood.heard)
                else -> carryOut(listOf(command), understood.heard)
            }
        }
    }

    /** The answer to a question is still about whatever the question was about. */
    private fun Reply.about(subject: Show?) = if (show == null) copy(show = subject) else this

    private fun parse(text: String): Command = if (lang == Lang.BN) bangla.parse(text) else english.parse(text)

    // ---- Doing ----

    private suspend fun carryOut(steps: List<Command>, you: String, saidFirst: String? = null, fromModel: Boolean = false) {
        if (steps.isEmpty()) return
        if (steps.first() == Command.Stop) {
            // With music on, "stop" means the music.
            if (musicWasOn) return carryOut(listOf(Command.Media(MediaAction.PAUSE)), you)
            return silence()
        }
        if (steps.any { it.needsUnlock } && context.getSystemService(KeyguardManager::class.java).isKeyguardLocked) {
            blocked = { carryOut(steps, you, saidFirst, fromModel) }
            val unlock = t("Unlock your phone to continue.", "চালিয়ে যেতে ফোন আনলক করুন।")
            mutable.update { it.copy(phase = Phase.IDLE, unlock = true, hint = unlock) }
            // Whoever called from across the room cannot see the screen.
            if (app.settings.now.speakReplies) app.speaker.speak(unlock, lang, app.settings.now.speechRate) { }
            return
        }
        val said = listOfNotNull(saidFirst).toMutableList()
        steps.forEachIndexed { index, step ->
            val reply = executor.run(step, confirmCalls = fromModel)
            val last = index == steps.lastIndex
            if (last || reply.ask != null || reply.permissions.isNotEmpty()) {
                queue = steps.drop(index + 1)
                val joined = reply.copy(
                    text = (said + reply.text).filter { it.isNotBlank() }.joinToString(" "),
                    spoken = (said + reply.spoken).filter { it.isNotBlank() }.joinToString(" "),
                )
                answer(joined, you) { executor.run(step, confirmCalls = fromModel) }
                return
            }
            said += reply.text
            // Give the app that just opened a moment before the next step.
            if (reply.leaves) delay(900)
            reply.afterClose?.invoke()
        }
    }

    /** Shows and speaks [reply]. [again] repeats the step once a missing permission has been granted. */
    private suspend fun answer(reply: Reply, you: String, again: (suspend () -> Reply?)? = null) {
        val turn = Turn(++turnId, you, reply.text, reply.button, reply.ask?.choices.orEmpty(), reply.ask != null, reply.failed, if (reply.failed) null else reply.show)
        val replaceLast = you.isEmpty() && reply.text.isEmpty()
        mutable.update { s ->
            s.copy(
                turns = if (replaceLast || (reply.text.isEmpty() && reply.leaves)) s.turns else (s.turns + turn).takeLast(40),
                partial = "", phase = Phase.IDLE, permissions = reply.permissions,
            )
        }
        if (reply.permissions.isNotEmpty() && again != null) {
            blocked = { again()?.let { next -> answer(next, "", again) } }
            refused = reply.refused
            return
        }
        pending = reply.ask
        val rest = queue
        if (reply.ask == null) queue = emptyList()
        afterClose = reply.afterClose

        val prefs = app.settings.now
        val aloud = prefs.speakReplies && reply.spoken.isNotBlank()
        // A question is followed by the listening sound, and a spoken answer needs no sound of its own.
        if (reply.failed) sounds.play(Cue.ERROR) else if (!aloud && reply.ask == null && reply.text.isNotBlank()) sounds.play(Cue.DONE)
        if (reply.leaves) mutable.update { it.copy(leave = it.leave + 1) }
        suspend fun next() {
            when {
                reply.ask != null -> listen()
                rest.isNotEmpty() -> carryOut(rest, "")
                else -> idle()
            }
        }
        if (aloud) {
            mutable.update { it.copy(phase = Phase.SPEAKING) }
            app.speaker.speak(reply.spoken, prefs.lang, prefs.speechRate) { work = scope.launch { next() } }
        } else {
            next()
        }
    }

    /** Open questions: Claude if the owner added a key, otherwise Wikipedia, otherwise offer a web search. */
    private suspend fun lookUp(command: Command, heard: String) {
        val prefs = app.settings.now
        val offlineReply = when {
            command is Command.Unknown && prefs.offlineOnly -> executor.notUnderstood()
            prefs.offlineOnly -> Reply(t("Offline only is on, so I can't look that up.", "শুধু অফলাইন মোড চালু, তাই খুঁজতে পারছি না।"), failed = true)
            !isOnline(context) && command is Command.Unknown -> executor.notUnderstood()
            !isOnline(context) -> Reply(t("I need the internet to look that up.", "এটা খুঁজতে ইন্টারনেট দরকার।"), failed = true)
            else -> null
        }
        if (offlineReply != null) return answer(offlineReply, heard)

        val key = app.settings.claudeKey()
        if (key != null) {
            val history = state.value.turns.filter { !it.failed && it.you.isNotEmpty() && it.nova != null }.map { Claude.Exchange(it.you, it.nova.orEmpty()) }
            when (val result = Claude(key).ask(heard, history, prefs.lang)) {
                is Claude.Result.Ok -> {
                    val steps = result.commands.map(english::parse).filter { it !is Command.Unknown && it !is Command.Ask }
                    return if (steps.isEmpty()) answer(Reply(result.reply), heard)
                    else carryOut(steps.flatMap { if (it is Command.Several) it.steps else listOf(it) }, heard, fromModel = true)
                }
                Claude.Result.BadKey -> return answer(Reply(t("Claude didn't accept your key. Check it in Settings.", "Claude আপনার কী গ্রহণ করেনি। সেটিংসে দেখুন।"), failed = true), heard)
                Claude.Result.Declined -> return answer(Reply(t("I can't help with that one.", "এটাতে সাহায্য করতে পারছি না।"), failed = true), heard)
                // Fall through to the free sources.
                Claude.Result.Busy, Claude.Result.Unavailable -> Unit
            }
        }
        if (command is Command.Ask) {
            Lookup.fact(command.question, prefs.lang)?.let { return answer(Reply(it), heard) }
        }
        val search = Reply(
            t("I'm not sure about that. Search the web?", "এটা জানি না। ওয়েবে খুঁজব?"),
            ask = Ask(listOf(t("Yes", "হ্যাঁ"), t("No", "না"))) { said ->
                if (Executor.isNo(said)) Reply(t("OK.", "ঠিক আছে।")) else if (Executor.isYes(said)) executor.webSearch(heard) else null
            },
            show = Show(R.drawable.ic_search),
        )
        answer(if (command is Command.Ask || heard.split(' ').size > 2) search else executor.notUnderstood(), heard)
    }

    // ---- Called by whichever screen is showing ----

    fun onPermissions(granted: Boolean, askAgain: Boolean) {
        val resume = blocked
        val instead = refused
        blocked = null
        refused = null
        val wanted = state.value.permissions
        mutable.update { it.copy(permissions = emptyList()) }
        if (granted && resume != null) {
            work = scope.launch { resume() }
            return
        }
        if (granted || wanted.isEmpty()) return
        if (instead != null) {
            work = scope.launch { answer(instead().about(state.value.turns.lastOrNull()?.show), "") }
            return
        }
        queue = emptyList()
        val settings = Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        work = scope.launch {
            answer(
                Reply(
                    t("I can't do that without your permission.", "অনুমতি ছাড়া এটা করতে পারছি না।"), failed = true,
                    button = if (askAgain) null else ReplyButton(t("Open settings", "সেটিংস খুলুন"), settings),
                ),
                you = "",
            )
        }
    }

    fun onUnlock(unlocked: Boolean) {
        val resume = blocked
        blocked = null
        mutable.update { it.copy(unlock = false, hint = null) }
        if (unlocked && resume != null) work = scope.launch { resume() }
    }

    /** True when the last command acts on the screen behind Nova, so Nova has to move away first. */
    val wantsScreenBehind get() = afterClose != null

    /** Nova's window is gone: now act on the screen behind it. */
    fun onLeft() {
        val action = afterClose ?: return
        afterClose = null
        scope.launch {
            delay(450)
            if (!action()) {
                // Nova is no longer on the screen, so say it where it will be seen.
                sounds.play(Cue.ERROR)
                Toast.makeText(context, t("Nova couldn't do that on this screen.", "Nova এই স্ক্রিনে এটা করতে পারেনি।"), Toast.LENGTH_SHORT).show()
            }
        }
    }
}
