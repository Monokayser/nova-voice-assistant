package app.nova.assistant

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock

/** Nova's own short sounds. One per moment, so they stay meaningful. */
enum class Cue(val sound: Int, val volume: Float) {
    LISTEN(R.raw.listen, 0.7f), HEARD(R.raw.heard, 0.7f), DONE(R.raw.done, 0.7f), ERROR(R.raw.error, 0.7f), TAP(R.raw.tap, 0.6f), POP(R.raw.pop, 0.6f),
}

/** Plays them as interface sounds, so a silenced phone silences them too. */
class Sounds(context: Context, private val wanted: () -> Boolean) {
    internal val pool: SoundPool = SoundPool.Builder().setMaxStreams(3).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
    ).build()
    private val loaded = HashSet<Int>()
    private var late: Pair<Cue, Long>? = null
    private val ids: Map<Cue, Int>

    init {
        pool.setOnLoadCompleteListener { _, id, status ->
            if (status == 0) loaded += id
            // The very first sound can be asked for before it has loaded; play it only if it is still timely.
            late?.let { (cue, at) -> if (idOf(cue) == id && SystemClock.elapsedRealtime() - at < 400) play(cue) }
        }
        ids = Cue.entries.associateWith { pool.load(context, it.sound, 1) }
    }

    private fun idOf(cue: Cue) = ids.getValue(cue)

    fun play(cue: Cue) {
        late = null
        if (!wanted()) return
        if (idOf(cue) in loaded) pool.play(idOf(cue), cue.volume, cue.volume, 1, 0, 1f) else late = cue to SystemClock.elapsedRealtime()
    }
}
