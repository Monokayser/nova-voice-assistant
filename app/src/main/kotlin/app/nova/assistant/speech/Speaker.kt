package app.nova.assistant.speech

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import app.nova.core.Lang
import java.util.Locale

/** Speaks replies with the phone's text-to-speech voice, and quiets other audio while doing it. */
class Speaker(context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    private val voice = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANT)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private var focus: AudioFocusRequest? = null
    private var ready: Boolean? = null
    private var waiting: (() -> Unit)? = null
    private var done: (() -> Unit)? = null
    private var count = 0

    private val tts = TextToSpeech(context) { status ->
        main.post {
            ready = status == TextToSpeech.SUCCESS
            waiting?.invoke()
            waiting = null
        }
    }

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit
            override fun onDone(id: String?) = ended(id)
            @Deprecated("Required by the base class")
            override fun onError(id: String?) = ended(id)
            override fun onError(id: String?, code: Int) = ended(id)
        })
    }

    private fun ended(id: String?) {
        main.post { if (id == count.toString()) finish() }
    }

    /** Calls [onDone] when finished, or straight away if the phone has no voice for [lang]. */
    fun speak(text: String, lang: Lang, rate: Float, onDone: () -> Unit) {
        stop()
        done = onDone
        if (ready == null) {
            waiting = { say(text, lang, rate) }
            // Some phones never report back when text-to-speech is missing.
            main.postDelayed({ if (ready == null && done === onDone) { waiting = null; finish() } }, 3000)
        } else {
            say(text, lang, rate)
        }
    }

    private fun say(text: String, lang: Lang, rate: Float) {
        val locale = listOf(Locale.forLanguageTag(lang.tag), Locale.forLanguageTag(if (lang == Lang.BN) "bn-IN" else "en-GB"))
            .firstOrNull { ready == true && tts.isLanguageAvailable(it) >= TextToSpeech.LANG_AVAILABLE }
        if (locale == null) {
            finish()
            return
        }
        tts.language = locale
        tts.setSpeechRate(rate)
        tts.setAudioAttributes(voice)
        takeFocus(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        count++
        if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, count.toString()) != TextToSpeech.SUCCESS) return finish()
        // A voice that never reports back must not leave Nova "speaking" for ever.
        val id = count
        main.postDelayed({ if (id == count && done != null) { tts.stop(); finish() } }, 6000 + (text.length * 160 / rate).toLong())
    }

    private fun finish() {
        releaseFocus()
        val callback = done
        done = null
        callback?.invoke()
    }

    /** Silences any reply without reporting it as finished. */
    fun stop() {
        done = null
        waiting = null
        count++
        if (ready == true) tts.stop()
        releaseFocus()
    }

    /** Pauses music so the microphone hears the person, not the song. */
    fun quietForListening() = takeFocus(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)

    private fun takeFocus(kind: Int) {
        releaseFocus()
        val request = AudioFocusRequest.Builder(kind).setAudioAttributes(voice).setOnAudioFocusChangeListener {}.build()
        audio.requestAudioFocus(request)
        focus = request
    }

    fun releaseFocus() {
        focus?.let(audio::abandonAudioFocusRequest)
        focus = null
    }
}
