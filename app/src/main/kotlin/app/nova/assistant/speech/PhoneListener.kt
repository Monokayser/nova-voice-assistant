package app.nova.assistant.speech

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import app.nova.core.Lang
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Uses the speech service that came with the phone, online or on-device. */
class PhoneListener(private val context: Context, private val lang: Lang, private val offline: Boolean) : Listener {
    private var recognizer: SpeechRecognizer? = null
    private val clock = Handler(Looper.getMainLooper())
    private var giveUp: () -> Unit = {}

    override fun start(onEvent: (Heard) -> Unit) {
        val speech = runCatching { create() }.getOrNull()
        if (speech == null) {
            onEvent(Heard.Failed(Failure.OTHER))
            return
        }
        recognizer = speech
        var over = false
        fun end(event: Heard) {
            if (over) return
            over = true
            release()
            onEvent(event)
        }
        var partial = ""
        // Some phones' speech services stop answering. Never leave the person waiting on a dead microphone.
        giveUp = { end(if (partial.isEmpty()) Heard.Failed(Failure.OTHER) else Heard.Final(listOf(partial))) }
        limit(START_MS)
        speech.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                limit(LISTEN_MS)
                if (!over) onEvent(Heard.Ready)
            }

            override fun onRmsChanged(rmsdB: Float) = onEvent(Heard.Loudness(((rmsdB + 2) / 12).coerceIn(0f, 1f)))
            override fun onPartialResults(results: Bundle?) {
                val text = results.guesses().firstOrNull() ?: return
                partial = text
                onEvent(Heard.Partial(text))
            }

            override fun onResults(results: Bundle?) {
                val guesses = results.guesses().ifEmpty { listOf(partial).filter { it.isNotEmpty() } }
                end(if (guesses.isEmpty()) Heard.Failed(Failure.NO_SPEECH) else Heard.Final(guesses))
            }

            override fun onError(error: Int) = end(
                Heard.Failed(
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> Failure.NO_SPEECH
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> Failure.NO_PERMISSION
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER,
                        SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> Failure.NETWORK
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> Failure.LANGUAGE
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_AUDIO -> Failure.BUSY
                        else -> Failure.OTHER
                    },
                ),
            )

            override fun onBeginningOfSpeech() = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = limit(ANSWER_MS)
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        runCatching { speech.startListening(request(context, lang, offline)) }.onFailure { end(Heard.Failed(Failure.OTHER)) }
    }

    private fun limit(ms: Long) {
        clock.removeCallbacksAndMessages(null)
        clock.postDelayed({ giveUp() }, ms)
    }

    override fun finish() {
        limit(ANSWER_MS)
        recognizer?.stopListening()
    }

    override fun cancel() {
        recognizer?.cancel()
        release()
    }

    private fun release() {
        clock.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        recognizer = null
    }

    private fun create(): SpeechRecognizer = when {
        offline && Build.VERSION.SDK_INT >= 31 -> SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        else -> SpeechRecognizer.createSpeechRecognizer(context, service(context))
    }

    private fun Bundle?.guesses(): List<String> =
        this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().filter { it.isNotBlank() }

    companion object {
        private const val START_MS = 5_000L
        private const val LISTEN_MS = 45_000L
        private const val ANSWER_MS = 7_000L

        private fun request(context: Context, lang: Lang, offline: Boolean) =
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang.tag)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, offline)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)

        /**
         * The phone's own recogniser, chosen by name. Android makes the default assistant's
         * recogniser the system default, so asking for "the default" could lead back to Nova itself.
         */
        private fun service(context: Context): ComponentName? {
            val found = context.packageManager
                .queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
                .map { ComponentName(it.serviceInfo.packageName, it.serviceInfo.name) }
                .filter { it.packageName != context.packageName }
            return found.firstOrNull { it.packageName == "com.google.android.googlequicksearchbox" }
                ?: found.firstOrNull { it.packageName == "com.google.android.tts" }
                ?: found.firstOrNull()
        }

        fun available(context: Context) = service(context) != null

        /** True when the phone can recognise [lang] with no connection. Only Android 13 and later can tell us. */
        suspend fun offlineReady(context: Context, lang: Lang): Boolean {
            if (Build.VERSION.SDK_INT < 33 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) return false
            return withTimeoutOrNull(1500) { installed(context, lang) } ?: false
        }

        @RequiresApi(33)
        private suspend fun installed(context: Context, lang: Lang): Boolean = suspendCancellableCoroutine { waiting ->
            val speech = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }.getOrNull()
            if (speech == null) {
                waiting.resume(false)
                return@suspendCancellableCoroutine
            }
            fun answer(value: Boolean) {
                speech.destroy()
                if (waiting.isActive) waiting.resume(value)
            }
            speech.checkRecognitionSupport(request(context, lang, true), context.mainExecutor, object : RecognitionSupportCallback {
                override fun onSupportResult(support: RecognitionSupport) = answer(
                    support.installedOnDeviceLanguages.any { it.substringBefore('-').equals(lang.tag.substringBefore('-'), true) },
                )

                override fun onError(error: Int) = answer(false)
            })
        }

        fun canDownload(context: Context) = Build.VERSION.SDK_INT >= 33 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

        /** Asks Android to fetch its own offline pack; Android shows any prompt itself. */
        fun download(context: Context, lang: Lang) {
            if (Build.VERSION.SDK_INT < 33) return
            runCatching {
                val speech = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                speech.triggerModelDownload(request(context, lang, true))
                speech.destroy()
            }
        }
    }
}
