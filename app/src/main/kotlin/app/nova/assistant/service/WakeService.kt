package app.nova.assistant.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import app.nova.assistant.NovaApp
import app.nova.assistant.Phase
import app.nova.assistant.R
import app.nova.assistant.nova
import app.nova.assistant.speech.VoskHearing
import app.nova.assistant.speech.openMicrophone
import app.nova.assistant.ui.AssistActivity
import app.nova.assistant.ui.MainActivity
import app.nova.core.Lang
import app.nova.core.NameWatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.vosk.Model

/** Listens for "Nova" and "Hey Nova" entirely on the phone. Runs only while the owner has it switched on. */
class WakeService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var started = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == TURN_OFF) {
            nova.settings.update { it.copy(wakeWord = false) }
            stopSelf()
            return START_NOT_STICKY
        }
        val shown = runCatching {
            if (Build.VERSION.SDK_INT >= 30) startForeground(ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            else startForeground(ID, notification())
        }.isSuccess
        if (!shown || !nova.settings.now.wakeWord) {
            // Android refuses the microphone to services it restarts by itself; the owner can bring it back with a tap.
            if (!shown) offerResume(this)
            stopSelf()
            return START_NOT_STICKY
        }
        if (!started) {
            started = true
            running = true
            scope.launch {
                // Hand the microphone over while Nova is in a conversation, and take it back afterwards.
                nova.assistant.state.map { it.phase == Phase.IDLE }.distinctUntilChanged().collectLatest { free -> if (free) watch() }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun watch() {
        delay(400)
        while (true) {
            val said = withContext(Dispatchers.IO) { runCatching { listen(nova.model.get()) } }.getOrNull()
            currentCoroutineContext().ensureActive()
            if (said != null) {
                wake(said)
                // If the screen could not open, carry on listening after a pause.
                delay(4000)
            } else {
                delay(3000)
            }
        }
    }

    /** Returns what was said after "Nova", which may be nothing, or null when the microphone is not available. */
    private suspend fun listen(model: Model): List<String>? {
        // The bundled model only knows English, so in Bangla the name is followed by ordinary listening.
        val watch = NameWatch({ grammar -> VoskHearing(model, grammar) }, catchCommand = nova.settings.now.lang == Lang.EN)
        val microphone = openMicrophone() ?: return null.also { watch.close() }
        try {
            val chunk = ShortArray(NameWatch.TENTH)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = microphone.read(chunk, 0, chunk.size)
                if (count <= 0) return null
                watch.hear(chunk.copyOf(count))?.let { return it }
            }
        } finally {
            microphone.stop()
            microphone.release()
            watch.close()
        }
        @Suppress("UNREACHABLE_CODE")
        return null
    }

    private fun wake(said: List<String>) {
        lastWake = SystemClock.elapsedRealtime()
        nova.assistant.calledWith(said)
        if (NovaInteractionService.wake()) return
        if (Settings.canDrawOverlays(this)) {
            startActivity(AssistActivity.intent(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        // No screen may open by itself here, so carry on by voice alone. The notice leads to the screen.
        nova.assistant.begin()
        val open = AssistActivity.intent(this, carryOn = true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val tap = PendingIntent.getActivity(this, 1, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val heard = Notification.Builder(this, NovaApp.CHANNEL_WAKE)
            .setSmallIcon(R.drawable.ic_nova).setContentTitle(getString(R.string.wake_heard)).setContentText(getString(R.string.wake_heard_detail))
            .setCategory(Notification.CATEGORY_CALL).setContentIntent(tap).setFullScreenIntent(tap, true).setAutoCancel(true).setTimeoutAfter(15_000).build()
        getSystemService(NotificationManager::class.java).notify(ID + 1, heard)
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val off = PendingIntent.getService(this, 2, Intent(this, WakeService::class.java).setAction(TURN_OFF), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, NovaApp.CHANNEL_LISTENING)
            .setSmallIcon(R.drawable.ic_nova)
            .setContentTitle(getString(R.string.wake_on))
            .setContentText(getString(R.string.wake_on_detail))
            .setContentIntent(open).setOngoing(true)
            .addAction(Notification.Action.Builder(null, getString(R.string.turn_off), off).build())
            .build()
    }

    companion object {
        private const val ID = 7
        private const val TURN_OFF = "app.nova.assistant.WAKE_OFF"

        @Volatile var running = false
            private set
        @Volatile var lastWake = 0L
            private set

        fun start(context: Context): Boolean {
            if (!context.nova.settings.now.wakeWord) return false
            if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return false
            return runCatching { context.startForegroundService(Intent(context, WakeService::class.java)) }.isSuccess
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WakeService::class.java))
        }

        @SuppressLint("NotificationPermission")
        fun offerResume(context: Context) {
            val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            val notification = Notification.Builder(context, NovaApp.CHANNEL_LISTENING)
                .setSmallIcon(R.drawable.ic_nova)
                .setContentTitle(context.getString(R.string.wake_resume)).setContentText(context.getString(R.string.wake_resume_detail))
                .setContentIntent(open).setAutoCancel(true).build()
            context.getSystemService(NotificationManager::class.java).notify(ID + 2, notification)
        }
    }
}
