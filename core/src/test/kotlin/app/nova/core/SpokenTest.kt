package app.nova.core

import app.nova.core.Command.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.zip.ZipInputStream
import javax.sound.sampled.AudioSystem

/** Real recorded speech → the bundled offline model → the command the app would run. */
class SpokenTest {
    companion object {
        private val model: Model by lazy {
            LibVosk.setLogLevel(LogLevel.WARNINGS)
            val dir = File(System.getProperty("java.io.tmpdir"), "nova-model-test").apply { deleteRecursively(); mkdirs() }
            ZipInputStream(File(System.getProperty("nova.model")).inputStream()).use { zip ->
                generateSequence { zip.nextEntry }.forEach { e ->
                    File(dir, e.name).apply { parentFile.mkdirs() }.outputStream().use(zip::copyTo)
                }
            }
            Model(dir.path)
        }

        private fun samples(name: String): ByteArray =
            AudioSystem.getAudioInputStream(File(System.getProperty("nova.audio"), "$name.wav")).use { it.readBytes() }
    }

    /** The recordings are made on Windows by make-audio.ps1 and are not part of the repository. */
    @Before
    fun recordings() = assumeTrue("Run core/src/test/make-audio.ps1 first", File(System.getProperty("nova.audio"), "wake-1-david.wav").exists())

    /** Nova's own start sound as the microphone would pick it up, as loud as [audio], running into the first word. */
    private fun withStartSound(audio: ByteArray): ByteArray {
        fun shorts(b: ByteArray) = ShortArray(b.size / 2) { ((b[it * 2 + 1].toInt() shl 8) or (b[it * 2].toInt() and 255)).toShort() }
        val raw = shorts(AudioSystem.getAudioInputStream(File(System.getProperty("nova.sounds"), "listen.wav")).use { it.readBytes() })
        val speech = shorts(audio)
        val gain = speech.maxOf { Math.abs(it.toInt()) }.toDouble() / raw.maxOf { Math.abs(it.toInt()) }
        val lead = 16000 * 150 / 1000
        val out = ByteArray((speech.size + lead) * 2)
        for (i in 0 until speech.size + lead) {
            val sound = raw.getOrElse((i * 44100L / 16000).toInt()) { 0 } * gain
            val sum = (sound + speech.getOrElse(i - lead) { 0 }).toInt().coerceIn(-32768, 32767)
            out[i * 2] = sum.toByte()
            out[i * 2 + 1] = (sum shr 8).toByte()
        }
        return out
    }

    /** Every guess the app would see, best first. */
    private fun guesses(audio: ByteArray): List<String> = Recognizer(model, 16000f).use { r ->
        r.setMaxAlternatives(5)
        r.acceptWaveForm(audio, audio.size)
        JSONObject(r.finalResult).getJSONArray("alternatives").map { (it as JSONObject).getString("text") }
    }

    @Test fun commandsSpokenAloudAreUnderstoodOffline() = understands { it }

    @Test fun startSoundDoesNotGetInTheWay() = understands(::withStartSound)

    private fun understands(heardAs: (ByteArray) -> ByteArray) {
        val understanding = Understanding(English({ NOW })::parse)
        val expected = mapOf(
            "cmd-flashlight" to Flashlight(true),
            "cmd-volume" to Volume(Level.Set(50)),
            "cmd-alarm" to SetAlarm(LocalTime.of(7, 30)),
            "cmd-timer" to SetTimer(600),
            "cmd-time" to TellTime,
            "cmd-open" to OpenApp("calculator"),
            "cmd-call" to Call("john smith"),
            "cmd-message" to SendMessage("john", "i am on my way"),
            "cmd-remind" to Remind("call the bank", LocalDateTime.of(2026, 12, 27, 9, 0)),
            "cmd-music" to Media(MediaAction.PAUSE),
            "cmd-weather" to Weather("london"),
            "cmd-navigate" to Navigate("airport"),
            "cmd-maths" to Answer("That's 36."),
            "cmd-battery" to TellBattery,
        )
        // Each clip has its own recogniser, so they can run side by side.
        val wrong = expected.entries.flatMap { (file, want) -> listOf("$file-david" to want, "$file-zira" to want) }.parallelStream().map { (clip, want) ->
            val (heard, got) = understanding.best(guesses(heardAs(samples(clip)) + ByteArray(16000)))
            if (got == want) "" else "$clip heard \"$heard\" → $got"
        }.toList().filter { it.isNotEmpty() }
        val right = expected.size * 2 - wrong.size
        val report = wrong.joinToString("\n")
        println("spoken commands understood: $right/${expected.size * 2}\n$report")
        assertTrue("$right of ${expected.size * 2}\n$report", right == expected.size * 2)
    }

    @Test fun wakeWordHearsItsNameAndIgnoresConversation() {
        fun wakes(name: String): Boolean {
            val spotter = WakeSpotter()
            Recognizer(model, 16000f, WakeSpotter.GRAMMAR).use { r ->
                val audio = samples(name) + ByteArray(16000)
                for (start in audio.indices step 3200) {
                    val end = minOf(start + 3200, audio.size)
                    val chunk = audio.copyOfRange(start, end)
                    val done = r.acceptWaveForm(chunk, chunk.size)
                    val text = if (done) JSONObject(r.result).getString("text") else JSONObject(r.partialResult).getString("partial")
                    if (spotter.heard(text, done)) {
                        val recent = audio.copyOfRange(maxOf(0, end - 48000), end) + ByteArray(6400)
                        if (Understanding.confirmsWake(guesses(recent))) return true
                        r.reset()
                    }
                }
            }
            return false
        }
        val names = listOf("wake-1-david", "wake-2-zira")
        val talk = listOf("talk-1-david", "talk-1-zira", "talk-2-david", "talk-2-zira") +
            listOf("cmd-message", "cmd-navigate", "cmd-weather", "cmd-remind").flatMap { listOf("$it-david", "$it-zira") }
        val woke = (names + talk).parallelStream().filter(::wakes).toList()
        println("woke for: $woke")
        assertEquals(names, woke)
    }
}
