package app.nova.assistant.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.TileService
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import android.widget.RemoteViews
import app.nova.assistant.R
import app.nova.assistant.actions.Reminders
import app.nova.assistant.nova
import app.nova.assistant.speech.BuiltInListener
import app.nova.assistant.speech.Failure
import app.nova.assistant.speech.Heard
import app.nova.assistant.ui.AssistActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/** Makes Nova selectable as the phone's assistant, so the power button or corner swipe opens it. */
class NovaInteractionService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        active = this
        // The current assistant may use the microphone from the background, so the wake word survives a restart.
        WakeService.start(this)
    }

    override fun onShutdown() {
        active = null
        super.onShutdown()
    }

    companion object {
        @Volatile private var active: NovaInteractionService? = null

        fun wake(): Boolean = active?.let { runCatching { it.showSession(Bundle(), 0) }.isSuccess } ?: false
    }
}

class NovaSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = NovaSession(this)
}

/** Android requires an assistant to offer speech recognition to other apps; this shares the offline model. */
class NovaRecognitionService : RecognitionService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var listener: BuiltInListener? = null

    override fun onStartListening(intent: Intent?, callback: Callback) {
        listener?.cancel()
        listener = BuiltInListener(scope, nova.model).also { l ->
            l.start { event ->
                fun results(guesses: List<String>) = Bundle().apply {
                    putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, ArrayList(guesses))
                }
                runCatching {
                    when (event) {
                        Heard.Ready -> callback.readyForSpeech(Bundle())
                        is Heard.Loudness -> callback.rmsChanged(event.level * 12 - 2)
                        is Heard.Partial -> callback.partialResults(results(listOf(event.text)))
                        is Heard.Final -> callback.results(results(event.guesses))
                        is Heard.Failed -> callback.error(
                            if (event.why == Failure.NO_SPEECH) SpeechRecognizer.ERROR_SPEECH_TIMEOUT else SpeechRecognizer.ERROR_AUDIO,
                        )
                    }
                }
            }
        }
    }

    override fun onStopListening(callback: Callback?) {
        listener?.finish()
    }

    override fun onCancel(callback: Callback?) {
        listener?.cancel()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}

/** Quick Settings button. */
class NovaTile : TileService() {
    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val intent = Intent(this, AssistActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 3, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}

/** Home screen button. */
class NovaWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val open = PendingIntent.getActivity(
            context, 4, Intent(context, AssistActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE,
        )
        val views = RemoteViews(context.packageName, R.layout.widget).apply { setOnClickPendingIntent(R.id.widget, open) }
        ids.forEach { manager.updateAppWidget(it, views) }
    }
}

/** After a restart or an update: set reminders again, and bring the wake word back as far as Android allows. */
class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Reminders.rescheduleAll(context)
        if (!context.nova.settings.now.wakeWord) return
        // From Android 11 only the default assistant may reopen the microphone here; it does so in onReady above.
        if (Build.VERSION.SDK_INT < 30) WakeService.start(context)
        else if (!NovaInteractionService.isDefault(context)) WakeService.offerResume(context)
    }
}

fun NovaInteractionService.Companion.isDefault(context: Context): Boolean =
    VoiceInteractionService.isActiveService(context, android.content.ComponentName(context, NovaInteractionService::class.java))
