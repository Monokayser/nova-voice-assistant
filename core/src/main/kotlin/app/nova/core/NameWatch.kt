package app.nova.core

/** A speech model at work on one stretch of sound. */
interface Hearing : AutoCloseable {
    /** Returns true when the model thinks a sentence has ended. */
    fun feed(samples: ShortArray): Boolean

    /** The words so far, or the finished sentence when [finished]. */
    fun text(finished: Boolean): String

    /** Every reading of the finished stretch, best first. */
    fun guesses(finished: Boolean): List<String>
    fun reset()
}

/**
 * Waits for "Nova" or "Hey Nova", and catches a command said in the same breath, so "Nova, what time is it" needs no pause.
 * [open] starts a speech model: with a short word list for waiting, or with null for its whole vocabulary.
 */
class NameWatch(private val open: (grammar: String?) -> Hearing, private val catchCommand: Boolean) : AutoCloseable {
    private val waiting = open(WakeSpotter.GRAMMAR)
    private val gate = SpeechGate()
    private val spotter = WakeSpotter()

    /** The sound since just before this stretch of speech began. */
    private val recent = ArrayDeque<ShortArray>()
    private var feeding = false

    private var full: Hearing? = null
    private var quiet = 0
    private var followed = 0

    /** Feed a tenth of a second. Returns null while waiting, then what was said after the name, which may be nothing. */
    fun hear(piece: ShortArray): List<String>? {
        full?.let { return follow(it, piece) }
        recent.addLast(piece)
        if (!gate.accept(SpeechGate.rms(piece))) {
            if (feeding) waiting.reset()
            feeding = false
            while (recent.size > LEAD) recent.removeFirst()
            return null
        }
        if (recent.size > MEMORY) recent.removeFirst()
        // The first syllable came just before the gate opened, so include it.
        val fresh = if (feeding) listOf(piece) else recent.toList()
        feeding = true
        for (part in fresh) {
            val finished = waiting.feed(part)
            if (!spotter.heard(waiting.text(finished), finished)) continue
            if (confirmed()) {
                if (!catchCommand) return emptyList()
                full = open(null).also { all -> recent.forEach { all.feed(it) } }
                quiet = 0
                followed = 0
                return null
            }
            // Too soon to be sure, or not the name after all: look again as more of the word arrives.
        }
        return null
    }

    /** Checks with the full vocabulary, which rejects "hey, no problem". */
    private fun confirmed(): Boolean = open(null).use { all ->
        recent.forEach { all.feed(it) }
        all.feed(ShortArray(TENTH * 2))
        Understanding.confirmsWake(all.guesses(false), spotter.greeted)
    }

    private fun follow(all: Hearing, piece: ShortArray): List<String>? {
        val finished = all.feed(piece)
        gate.accept(SpeechGate.rms(piece))
        quiet = if (gate.loud) 0 else quiet + 1
        followed++
        val nothingYet = quiet == PAUSE && !finished && Understanding.afterName(listOf(all.text(false))).isEmpty()
        if (nothingYet) return emptyList()
        if (!finished && quiet < SENTENCE_END && followed < LONGEST) return null
        return Understanding.afterName(all.guesses(finished))
    }

    override fun close() {
        waiting.close()
        full?.close()
    }

    companion object {
        const val TENTH = 1600
        private const val LEAD = 4
        private const val MEMORY = 20
        private const val PAUSE = 5
        private const val SENTENCE_END = 9
        private const val LONGEST = 120
    }
}
