package app.nova.assistant.speech

enum class Failure { NO_SPEECH, NO_PERMISSION, NETWORK, LANGUAGE, BUSY, OTHER }

sealed interface Heard {
    data object Ready : Heard
    /** 0 to 1, for the animation. */
    data class Loudness(val level: Float) : Heard
    data class Partial(val text: String) : Heard
    /** Best guess first. */
    data class Final(val guesses: List<String>) : Heard
    data class Failed(val why: Failure) : Heard
}

/** Listens for one spoken sentence. Events arrive on the main thread and end with Final or Failed. */
interface Listener {
    fun start(onEvent: (Heard) -> Unit)
    /** Stop recording and use what was heard so far. */
    fun finish()
    fun cancel()
}
