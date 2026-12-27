package app.nova.assistant.speech

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import app.nova.core.Hearing
import app.nova.core.SpeechGate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer

const val SAMPLE_RATE = 16_000

/** Opens the microphone, or returns null when Android refuses it. */
@SuppressLint("MissingPermission")
fun openMicrophone(): AudioRecord? = runCatching {
    val smallest = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
    val record = AudioRecord(
        MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE,
        AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(smallest, SAMPLE_RATE),
    )
    if (record.state != AudioRecord.STATE_INITIALIZED) {
        record.release()
        return null
    }
    record.startRecording()
    if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
        record.release()
        return null
    }
    record
}.getOrNull()

/** Pulls every guess out of a Vosk result. */
fun voskGuesses(json: String): List<String> {
    val result = JSONObject(json)
    val list = result.optJSONArray("alternatives") ?: return listOf(result.optString("text"))
    return List(list.length()) { list.getJSONObject(it).optString("text").trim() }.filter { it.isNotEmpty() }
}

/** The bundled model at work for the wake word. */
class VoskHearing(model: Model, grammar: String?) : Hearing {
    private val recognizer = if (grammar != null) Recognizer(model, SAMPLE_RATE.toFloat(), grammar) else Recognizer(model, SAMPLE_RATE.toFloat()).apply { setMaxAlternatives(5) }

    override fun feed(samples: ShortArray) = recognizer.acceptWaveForm(samples, samples.size)
    override fun text(finished: Boolean): String = if (finished) JSONObject(recognizer.result).optString("text") else JSONObject(recognizer.partialResult).optString("partial")
    override fun guesses(finished: Boolean) = voskGuesses(if (finished) recognizer.result else recognizer.finalResult)
    override fun reset() = recognizer.reset()
    override fun close() = recognizer.close()
}

/** Offline English recognition inside the app. Works with no signal and no Google services. */
class BuiltInListener(
    private val scope: CoroutineScope,
    private val model: SpeechModel,
    /** Dictation waits longer before deciding the sentence is over. */
    private val dictation: Boolean = false,
) : Listener {
    private var job: Job? = null

    @Volatile private var finishing = false

    override fun start(onEvent: (Heard) -> Unit) {
        finishing = false
        job = scope.launch(Dispatchers.Main.immediate) {
            val outcome = try {
                withContext(Dispatchers.IO) { listen { event -> scope.launch(Dispatchers.Main) { if (job?.isActive == true) onEvent(event) } } }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Includes a missing or damaged model: the caller moves on to another engine.
                Heard.Failed(Failure.OTHER)
            }
            onEvent(outcome)
        }
    }

    override fun finish() {
        finishing = true
    }

    override fun cancel() {
        job?.cancel()
    }

    private suspend fun listen(emit: (Heard) -> Unit): Heard {
        val speech = model.get()
        val microphone = openMicrophone() ?: return Heard.Failed(Failure.BUSY)
        try {
            Recognizer(speech, SAMPLE_RATE.toFloat()).use { recognizer ->
                recognizer.setMaxAlternatives(5)
                recognizer.setEndpointerDelays(QUIET_SECONDS.toFloat(), if (dictation) 1.6f else 0.8f, MAX_SECONDS.toFloat())
                emit(Heard.Ready)
                val chunk = ShortArray(SAMPLE_RATE / 10)
                var elapsed = 0
                var partial = ""
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = microphone.read(chunk, 0, chunk.size)
                    if (count <= 0) return Heard.Failed(Failure.BUSY)
                    elapsed += count
                    emit(Heard.Loudness((SpeechGate.rms(chunk, count) / 3500).toFloat().coerceIn(0f, 1f)))
                    val sentenceEnded = recognizer.acceptWaveForm(chunk, count)
                    val tooLong = elapsed > SAMPLE_RATE * MAX_SECONDS
                    if (sentenceEnded || finishing || tooLong) {
                        val guesses = voskGuesses(if (sentenceEnded) recognizer.result else recognizer.finalResult)
                        if (guesses.isNotEmpty()) return Heard.Final(guesses)
                        if (finishing || tooLong) return Heard.Failed(Failure.NO_SPEECH)
                    } else {
                        val text = JSONObject(recognizer.partialResult).optString("partial")
                        if (text.isNotEmpty() && text != partial) {
                            partial = text
                            emit(Heard.Partial(text))
                        }
                    }
                    if (partial.isEmpty() && elapsed > SAMPLE_RATE * QUIET_SECONDS) return Heard.Failed(Failure.NO_SPEECH)
                }
            }
        } finally {
            microphone.stop()
            microphone.release()
        }
        @Suppress("UNREACHABLE_CODE")
        return Heard.Failed(Failure.OTHER)
    }

    private companion object {
        const val QUIET_SECONDS = 7
        const val MAX_SECONDS = 25
    }
}
