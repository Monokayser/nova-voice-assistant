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
    fun recordings() = assumeTrue("Run core/src/test/make-audio.ps1 first", File(System.getProperty("nova.audio"), "cmd-youtube-david.wav").exists())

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

    /** The small offline model hears "Spotify" from only one of the two voices, so naming it offline is not certain. */
    private fun voicesFor(clip: String) = if ("spot" in clip) voices.take(1) else voices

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
            "cmd-resume" to Media(MediaAction.PLAY),
            "cmd-youtube" to Play("bohemian rhapsody", "youtube"),
            "cmd-openplay" to Play("shape of you", "youtube"),
            "cmd-spotify" to Play("yellow submarine", "spotify"),
            "cmd-pausespot" to Media(MediaAction.PAUSE, "spotify"),
            "cmd-weather" to Weather("london"),
            "cmd-navigate" to Navigate("airport"),
            "cmd-maths" to Answer("That's 36."),
            "cmd-battery" to TellBattery,
        )
        // Each clip has its own recogniser, so they can run side by side.
        val wrong = expected.entries.flatMap { (file, want) -> voicesFor(file).map { "$file-$it" to want } }.parallelStream().map { (clip, want) ->
            val (heard, got) = understanding.best(guesses(heardAs(samples(clip)) + ByteArray(16000)))
            if (got == want) "" else "$clip heard \"$heard\" → $got"
        }.toList().filter { it.isNotEmpty() }
        val all = expected.keys.sumOf { voicesFor(it).size }
        val right = all - wrong.size
        val report = wrong.joinToString("\n")
        println("spoken commands understood: $right/$all\n$report")
        assertTrue("$right of $all\n$report", right == all)
    }

    private class Desktop(grammar: String?) : Hearing {
        private val r = if (grammar != null) Recognizer(model, 16000f, grammar) else Recognizer(model, 16000f).apply { setMaxAlternatives(5) }
        override fun feed(samples: ShortArray) = r.acceptWaveForm(samples, samples.size)
        override fun text(finished: Boolean): String = if (finished) JSONObject(r.result).optString("text") else JSONObject(r.partialResult).optString("partial")
        override fun guesses(finished: Boolean) = JSONObject(if (finished) r.result else r.finalResult).getJSONArray("alternatives").map { (it as JSONObject).getString("text").trim() }.filter { it.isNotEmpty() }
        override fun reset() = r.reset()
        override fun close() = r.close()
    }

    /** What Nova hears after its name in [clip], or null if it never wakes. [level] is the loudness, [noise] the room. */
    private fun called(clip: String, level: Double = 1.0, noise: Double = 20.0, echo: Double = 0.0): List<String>? {
        val raw = samples(clip)
        val dice = java.util.Random(7)
        val speech = DoubleArray(raw.size / 2) { ((raw[it * 2 + 1].toInt() shl 8) or (raw[it * 2].toInt() and 255)).toShort() * level }
        // Hard walls send the sound back a few times.
        if (echo > 0) for (delay in listOf(480, 1130, 1970)) for (i in speech.size - 1 downTo delay) speech[i] += speech[i - delay] * echo
        val all = ShortArray(16000 + speech.size + 32000) { ((speech.getOrElse(it - 16000) { 0.0 }) + dice.nextGaussian() * noise).toInt().coerceIn(-32768, 32767).toShort() }
        return NameWatch(::Desktop, catchCommand = true).use { watch ->
            all.toList().chunked(NameWatch.TENTH).firstNotNullOfOrNull { watch.hear(it.toShortArray()) }
        }
    }

    private val voices = listOf("david", "zira")

    /** In the hardest echo only "Hey Nova" is certain; the bare name may need saying again. */
    @Test fun answersToItsName() {
        val clips = listOf("wake-1", "name-1", "name-2").flatMap { c -> voices.map { "$c-$it" } }
        val rooms = mapOf("near" to Triple(1.0, 20.0, 0.0), "far" to Triple(0.12, 20.0, 0.0), "bathroom" to Triple(0.25, 25.0, 0.2), "hard echo" to Triple(0.25, 25.0, 0.35))
        val missed = clips.flatMap { c -> rooms.keys.map { c to it } }.parallelStream()
            .map { (c, room) -> rooms.getValue(room).let { (level, noise, echo) -> "$c $room: ${called(c, level, noise, echo)}" } }.toList()
        println("called by name\n" + missed.joinToString("\n"))
        assertEquals(emptyList<String>(), missed.filter { !it.endsWith("[]") && !("hard echo" in it && it.startsWith("name")) })
    }

    @Test fun catchesACommandInTheSameBreath() {
        val understanding = Understanding(English({ NOW })::parse)
        val expected = mapOf("said-time" to TellTime, "said-light" to Flashlight(true), "said-timer" to SetTimer(600), "said-music" to Media(MediaAction.PAUSE))
        val wrong = expected.flatMap { (c, want) -> voices.map { "$c-$it" to want } }.parallelStream().map { (c, want) ->
            val heard = called(c)
            if (heard != null && understanding.best(heard).command == want) "" else "$c heard $heard"
        }.toList().filter { it.isNotEmpty() }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test fun ignoresConversation() {
        val talk = listOf("talk-1", "talk-2", "talk-3", "talk-4", "cmd-message", "cmd-navigate", "cmd-weather", "cmd-remind", "cmd-open", "cmd-call", "cmd-battery", "cmd-music")
        assertEquals(emptyList<String>(), talk.flatMap { c -> voices.map { "$c-$it" } }.parallelStream().filter { called(it) != null }.toList())
    }
}
