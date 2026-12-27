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
import app.nova.assistant.speech.SAMPLE_RATE
import app.nova.assistant.speech.openMicrophone
import app.nova.assistant.speech.voskGuesses
import app.nova.assistant.ui.AssistActivity
import app.nova.assistant.ui.MainActivity
import app.nova.core.SpeechGate
import app.nova.core.Understanding
import app.nova.core.WakeSpotter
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
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer

/** Listens for "Hey Nova" entirely on the phone. Runs only while the owner has it switched on. */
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
            val woke = withContext(Dispatchers.IO) { runCatching { listen(nova.model.get()) } }
            currentCoroutineContext().ensureActive()
            if (woke.getOrDefault(false)) {
                wake()
                // If the screen could not open, carry on listening after a pause.
                delay(4000)
            } else {
                delay(3000)
            }
        }
    }

    /** Returns true on "Hey Nova", false when the microphone is not available. */
    private suspend fun listen(model: Model): Boolean {
        val microphone = openMicrophone() ?: return false
        try {
            Recognizer(model, SAMPLE_RATE.toFloat(), WakeSpotter.GRAMMAR).use { spotterModel ->
                val gate = SpeechGate()
                val spotter = WakeSpotter()
                val recent = ArrayDeque<ShortArray>()
                var feeding = false
                val chunk = ShortArray(SAMPLE_RATE / 10)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = microphone.read(chunk, 0, chunk.size)
                    if (count <= 0) return false
                    val piece = chunk.copyOf(count)
                    recent.addLast(piece)
                    if (recent.size > 16) recent.removeFirst()
                    if (!gate.accept(SpeechGate.rms(piece))) {
                        if (feeding) spotterModel.reset()
                        feeding = false
                        continue
                    }
                    // The first syllable came just before the gate opened, so include it.
                    val fresh = if (feeding) listOf(piece) else recent.takeLast(4)
                    feeding = true
                    for (part in fresh) {
                        val finished = spotterModel.acceptWaveForm(part, part.size)
                        val text = if (finished) JSONObject(spotterModel.result).optString("text") else JSONObject(spotterModel.partialResult).optString("partial")
                        if (spotter.heard(text, finished)) {
                            if (confirmed(model, recent)) return true
                            spotterModel.reset()
                        }
                    }
                }
            }
        } finally {
            microphone.stop()
            microphone.release()
        }
        @Suppress("UNREACHABLE_CODE")
        return false
    }

    /** Checks the last second and a half with the full vocabulary, which rejects "hey, no problem". */
    private fun confirmed(model: Model, recent: Collection<ShortArray>): Boolean = Recognizer(model, SAMPLE_RATE.toFloat()).use { full ->
        full.setMaxAlternatives(4)
        for (part in recent) full.acceptWaveForm(part, part.size)
        full.acceptWaveForm(ShortArray(SAMPLE_RATE / 5), SAMPLE_RATE / 5)
        Understanding.confirmsWake(voskGuesses(full.finalResult))
    }

    private fun wake() {
        lastWake = SystemClock.elapsedRealtime()
        if (NovaInteractionService.wake()) return
        val open = Intent(this, AssistActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Settings.canDrawOverlays(this)) {
            startActivity(open)
            return
        }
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
