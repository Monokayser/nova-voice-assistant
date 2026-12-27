package app.nova.core

/** Ways the app can turn speech into text. */
enum class Engine {
    /** The phone's speech service; best accuracy, may use the internet. */
    PHONE,

    /** The phone's on-device recogniser; never leaves the phone. */
    PHONE_OFFLINE,

    /** The English model bundled inside this app; works on every phone with no signal. */
    BUILT_IN,
}

data class SpeechSetup(
    val lang: Lang,
    val online: Boolean,
    val offlineOnly: Boolean,
    val phoneAvailable: Boolean,
    val offlinePackInstalled: Boolean,
)

/** Engines to try, best first. Empty means this language cannot be heard right now. */
fun speechRoute(setup: SpeechSetup): List<Engine> = buildList {
    val mayUseNetwork = setup.online && !setup.offlineOnly
    if (setup.phoneAvailable && mayUseNetwork) add(Engine.PHONE)
    if (setup.offlinePackInstalled) add(Engine.PHONE_OFFLINE)
    if (setup.lang == Lang.EN) add(Engine.BUILT_IN)
}

/**
 * Skips silence so the wake word listener only runs the speech model when there is sound.
 * That is what keeps always-on listening affordable for the battery.
 */
class SpeechGate(private val hangoverChunks: Int = 10, private val ratio: Double = 1.8, private val minimum: Double = 120.0) {
    private var floor = 0.0
    private var remaining = 0

    val open: Boolean get() = remaining > 0

    /** The last chunk itself was sound, not just the pause after some. */
    var loud = false
        private set

    /** Feed the loudness of one chunk; returns true when that chunk should be recognised. */
    fun accept(rms: Double): Boolean {
        if (floor == 0.0) floor = rms.coerceAtLeast(1.0)
        loud = rms > maxOf(minimum, floor * ratio)
        // Fall quickly to a quieter room, rise slowly so speech does not become the new floor.
        floor += (rms - floor) * if (rms < floor) 0.3 else if (loud) 0.005 else 0.05
        if (loud) remaining = hangoverChunks else if (remaining > 0) remaining--
        return loud || remaining > 0
    }

    companion object {
        fun rms(samples: ShortArray, count: Int = samples.size): Double {
            if (count == 0) return 0.0
            var sum = 0.0
            for (i in 0 until count) sum += samples[i].toDouble() * samples[i]
            return Math.sqrt(sum / count)
        }
    }
}

/** Decides when the listener has really heard "Nova" or "Hey Nova". */
class WakeSpotter(private val steadyChunks: Int = 2) {
    private var streak = 0

    /** The last match began with a greeting. The bare name is easier to mishear, so it gets a stricter second look. */
    var greeted = false
        private set

    /** Feed each partial or finished transcript; returns true once the wake phrase is certain. */
    fun heard(text: String, finished: Boolean): Boolean {
        greeted = greeting.containsMatchIn(text)
        val match = greeted || name.containsMatchIn(text)
        streak = if (match) streak + 1 else 0
        val sure = match && (finished || streak >= steadyChunks)
        if (sure || finished) streak = 0
        return sure
    }

    companion object {
        private val greeting = Regex("\\b(?:hey|okay|hi) nova\\b")

        /** On its own the name only counts at the start, the way people call somebody. */
        private val name = Regex("^nova\\b")

        /** Near-misses are listed so the model has somewhere better to put them than the wake phrase. */
        const val GRAMMAR = "[\"nova\", \"hey nova\", \"okay nova\", \"hi nova\", \"hey no\", \"hey now\", \"hey\", \"no\", \"now\", \"over\", \"never\", \"november\", \"no problem\", \"[unk]\"]"
    }
}
