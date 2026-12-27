package app.nova.core

/** Picks the most sensible reading when the recogniser offers several guesses. */
class Understanding(private val parse: (String) -> Command) {
    data class Result(val heard: String, val command: Command)

    /** [guesses] come best first. The top guess wins unless only a later one is a real command. */
    fun best(guesses: List<String>): Result {
        val clean = guesses.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (clean.isEmpty()) return Result("", Command.Unknown(""))
        val readings = clean.map { Result(it, parse(it)) }
        readings.firstOrNull { certain(it.command) }?.let { return it }
        for (text in clean) {
            val fixed = repair(text)
            if (fixed != text) parse(fixed).let { if (certain(it)) return Result(fixed, it) }
        }
        return readings.first()
    }

    private fun certain(c: Command): Boolean = when (c) {
        is Command.Unknown, is Command.Ask -> false
        is Command.Several -> c.steps.all(::certain)
        else -> true
    }

    companion object {
        private val ic = RegexOption.IGNORE_CASE

        /** Words speech models commonly swap for command words. Only tried when nothing else made sense. */
        private val fixes = listOf(
            Regex("\\b(?:two|too) (?=\\d|ten|twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety)", ic) to "to ",
            Regex("^(?:col|cole|coal|cull|cold|cool|kol|cal) (?=\\w)", ic) to "call ",
            Regex("^(?:pass|paws|past|passed|cause|pose|paul's) (?=(?:the )?(?:music|song|video)\\b)", ic) to "pause ",
            Regex("^(?:sat|said|sit|send) (?=(?:an? |the )?(?:alarm|timer|volume|brightness)\\b)", ic) to "set ",
            Regex("\\bturn of\\b", ic) to "turn off",
            Regex("\\b(?:tone|torn|turned) (?=(?:on|off)\\b)", ic) to "turn ",
            Regex("\\b(?:flesh|flush|flashed) ?light\\b", ic) to "flashlight",
            Regex("\\b(?:why|wife|white) ?(?:fi|fight|five|i)\\b", ic) to "wifi",
            Regex("^(?:tax|texts|takes) (?=\\w)", ic) to "text ",
            Regex("^(?:oh pen|upon|opened) ", ic) to "open ",
        )

        fun repair(text: String): String = fixes.fold(text) { s, (from, to) -> s.replace(from, to) }

        private val name = Regex("\\bnov(?:a|ah|er)\\b|\\bno va\\b", ic)

        /** Second opinion on a wake-up: the full-vocabulary model must also have heard the name, and first when nothing [greeted] it. */
        fun confirmsWake(guesses: List<String>, greeted: Boolean): Boolean = guesses.any { said -> name.find(said)?.let { greeted || it.range.first == 0 } == true }

        /** What was said after the name, in every reading that has the name in it. */
        fun afterName(guesses: List<String>): List<String> = guesses.mapNotNull { said -> name.find(said)?.let { said.substring(it.range.last + 1).trim(' ', ',', '.') } }.filter { it.isNotEmpty() }.distinct()
    }
}
