package app.nova.assistant.data

import android.content.Context
import app.nova.core.Lang
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Prefs(
    val lang: Lang = Lang.EN,
    /** Never use a recogniser that may send audio off the phone, and never look anything up. */
    val offlineOnly: Boolean = false,
    val speakReplies: Boolean = true,
    val speechRate: Float = 1f,
    val sounds: Boolean = true,
    val wakeWord: Boolean = false,
    val homeCity: String = "",
    val welcomed: Boolean = false,
    val hasClaudeKey: Boolean = false,
)

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val vault = KeyVault(prefs)
    private val state = MutableStateFlow(read())
    val flow: StateFlow<Prefs> = state
    val now: Prefs get() = state.value

    private fun read() = Prefs(
        lang = if (prefs.getString("lang", "EN") == "BN") Lang.BN else Lang.EN,
        offlineOnly = prefs.getBoolean("offlineOnly", false),
        speakReplies = prefs.getBoolean("speakReplies", true),
        speechRate = prefs.getFloat("speechRate", 1f),
        sounds = prefs.getBoolean("sounds", true),
        wakeWord = prefs.getBoolean("wakeWord", false),
        homeCity = prefs.getString("homeCity", "").orEmpty(),
        welcomed = prefs.getBoolean("welcomed", false),
        hasClaudeKey = vault.has(),
    )

    fun update(change: (Prefs) -> Prefs) {
        val next = change(state.value)
        prefs.edit()
            .putString("lang", next.lang.name)
            .putBoolean("offlineOnly", next.offlineOnly)
            .putBoolean("speakReplies", next.speakReplies)
            .putFloat("speechRate", next.speechRate)
            .putBoolean("sounds", next.sounds)
            .putBoolean("wakeWord", next.wakeWord)
            .putString("homeCity", next.homeCity)
            .putBoolean("welcomed", next.welcomed)
            .apply()
        state.value = next.copy(hasClaudeKey = vault.has())
    }

    fun claudeKey(): String? = vault.read()

    /** Saves the key encrypted; null removes it. Returns false when the phone could not store it safely. */
    fun setClaudeKey(key: String?): Boolean {
        val saved = vault.write(key?.trim()?.ifEmpty { null })
        state.value = state.value.copy(hasClaudeKey = vault.has())
        return saved
    }
}
