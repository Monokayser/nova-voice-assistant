package app.nova.assistant.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nova.assistant.Phase
import app.nova.assistant.actions.Show
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

@Composable
fun talkLabel(phase: Phase) = if (phase == Phase.LISTENING) tr("Finish speaking", "কথা শেষ") else tr("Talk to Nova", "Nova-র সাথে কথা বলুন")

@Composable
fun phaseLabel(phase: Phase) = when (phase) {
    Phase.IDLE -> tr("Ready", "প্রস্তুত")
    Phase.LISTENING -> tr("Listening", "শুনছি")
    Phase.THINKING -> tr("Thinking", "ভাবছি")
    Phase.SPEAKING -> tr("Speaking", "বলছি")
}

/** The last few seconds of your voice, and the time. It only runs while something moves. */
private class Pulse {
    private val heard = FloatArray(128)
    private var last = 0
    var time by mutableFloatStateOf(0f)

    fun step(level: Float, seconds: Float) {
        time += seconds
        // Quiet still sends out a faint ring now and then, so you can see that Nova is waiting for you.
        val ring = 0.30f * sin(time * PI.toFloat() / 1.7f).coerceAtLeast(0f).pow(10)
        val beat = sin(time * 5.6f)
        val voice = level * (0.12f + 0.88f * beat * beat)
        last = (last + 1) % heard.size
        heard[last] = max(ring, voice)
    }

    /** What was heard [ago] steps before now. */
    fun at(ago: Float): Float {
        val whole = ago.toInt()
        if (whole >= heard.size - 1) return 0f
        val a = heard[(last - whole).mod(heard.size)]
        val b = heard[(last - whole - 1).mod(heard.size)]
        return a + (b - a) * (ago - whole)
    }
}

@Composable
private fun rememberPulse(phase: Phase, loudness: () -> Float): Pulse {
    val pulse = remember { Pulse() }
    val running = !LocalStill.current && phase != Phase.IDLE
    val level by rememberUpdatedState(if (phase == Phase.LISTENING) loudness else ({ 0f }))
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var before = withFrameNanos { it }
        // Thirty steps a second look smooth for points of light, and cost half the battery of sixty.
        while (true) withFrameNanos { now ->
            if (now - before >= 30_000_000) {
                pulse.step(level(), ((now - before) / 1e9f).coerceAtMost(0.1f))
                before = now
            }
        }
    }
    return pulse
}

@Composable
private fun share(on: Boolean): Float {
    val value by animateFloatAsState(if (on) 1f else 0f, if (LocalStill.current) snap() else tween(280), label = "share")
    return value
}

/**
 * Nova's face: points of light. They draw [show], carry your voice upwards from the button while you talk,
 * turn while Nova thinks and ripple while it speaks. With nothing to show, [inviting] leaves faint rings above the button.
 * Pictures keep clear of the buttons in the [above] part.
 */
@Composable
fun Display(show: Show?, phase: Phase, loudness: () -> Float, modifier: Modifier = Modifier, inviting: Boolean = false, above: Dp = 0.dp, pitch: Dp = 7.dp) = BoxWithConstraints(modifier) {
    val gap = maxOf(pitch, maxWidth / 72)
    val columns = (maxWidth / gap).toInt()
    val rows = (maxHeight / gap).toInt()
    if (columns < 14 || rows < 9) return@BoxWithConstraints
    val context = LocalContext.current
    val still = LocalStill.current
    val ink = MaterialTheme.colorScheme.onBackground
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val pulse = rememberPulse(phase, loudness)
    val change = remember { Animatable(1f) }
    val kept = remember { arrayOfNulls<Points>(1) }
    val points = remember(columns, rows) { Points(columns, rows, kept[0]).also { kept[0] = it } }
    val top = (above / gap).toInt().coerceAtMost(rows / 4)
    val picture = remember(show, columns, rows, dark, top) { show?.let { picture(context, it, columns, rows, dark, top) } }
    LaunchedEffect(points, picture) {
        points.aim(picture, change.value)
        if (still) change.snapTo(1f) else {
            change.snapTo(0f)
            change.animateTo(1f, tween(620, easing = LinearEasing))
        }
    }
    val listening = share(phase == Phase.LISTENING)
    val thinking = share(phase == Phase.THINKING)
    val speaking = share(phase == Phase.SPEAKING)
    val waiting = share(inviting && phase == Phase.IDLE)
    val plain = share(phase == Phase.SPEAKING && picture == null)

    Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { points.rest(this, gap.toPx(), ink, fade = true) } }) {
        val time = pulse.time
        val reach = rows + 26f
        val middleX = (columns - 1) / 2f
        val middleY = (rows - 1) / 2f
        val wheel = (minOf(columns, rows) * 0.24f).coerceAtMost(13f)
        points.draw(this, gap.toPx(), ink, change.value, dim = 1f - 0.22f * speaking * (0.5f + 0.5f * sin(time * 5f))) { n ->
            val row = n / columns
            val fade = (row / 10f).coerceAtMost(1f)
            val below = points.fromBelow[n]
            var v = 0f
            if (waiting > 0f) v = waiting * 0.34f * ripple(below * 0.30f) * (1 - below / reach) * fade
            if (listening > 0f) {
                val voice = if (still) 0.5f * ripple(below * 0.30f) else pulse.at((below - 12f) * 0.75f)
                v = max(v, listening * (voice * 1.25f).coerceAtMost(1f) * (1 - 0.72f * below / reach).coerceAtLeast(0f) * fade)
            }
            if (thinking > 0f) {
                val x = n % columns - middleX
                val y = row - middleY
                val edge = 1.7f - abs(hypot(x, y) - wheel)
                if (edge > 0f) {
                    val turn = ((atan2(y, x) / (2 * PI.toFloat()) - time * 0.85f) % 1f + 1f) % 1f
                    v = max(v, thinking * edge.coerceAtMost(1f) * if (still) 0.7f else turn.pow(2.2f))
                }
            }
            if (plain > 0f) {
                val x = abs(n % columns - middleX)
                val high = 1.2f + rows * 0.20f * (1 - x / middleX) * (0.35f + 0.65f * abs(sin(x * 0.42f - time * 6.5f) * sin(x * 0.17f + time * 2.6f)))
                v = max(v, plain * (high - abs(row - middleY)).coerceIn(0f, 1f))
            }
            v
        }
    }
}

private fun ripple(x: Float) = (0.5f + 0.5f * sin(x * 1.3f)).pow(4)

/**
 * The same light lying along the bottom edge, for use over other apps. It rises from the middle with your voice,
 * travels from side to side while Nova thinks, and lies flat when there is nothing to do.
 */
@Composable
fun Horizon(phase: Phase, loudness: () -> Float, modifier: Modifier = Modifier, ink: Color = Color.White, pitch: Dp = 7.dp) = BoxWithConstraints(modifier) {
    val gap = maxOf(pitch, maxWidth / 110)
    val columns = (maxWidth / gap).toInt()
    val rows = (maxHeight / gap).toInt()
    if (columns < 8 || rows < 3) return@BoxWithConstraints
    val still = LocalStill.current
    val pulse = rememberPulse(phase, loudness)
    val points = remember(columns, rows) { Points(columns, rows) }
    val listening = share(phase == Phase.LISTENING)
    val thinking = share(phase == Phase.THINKING)
    val speaking = share(phase == Phase.SPEAKING)
    Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { points.rest(this, gap.toPx(), ink, fade = false) } }) {
        val time = pulse.time
        val middle = (columns - 1) / 2f
        val sweep = middle * (1 + 0.82f * sin(time * 3.1f))
        points.draw(this, gap.toPx(), ink, 1f) { n ->
            val x = n % columns
            val up = rows - 1 - n / columns
            val far = abs(x - middle)
            val out = 1 - far / (middle + 1)
            // The bottom row always glows a little: this is where to look, and where to tap.
            var high = 0.55f * out
            if (listening > 0f) {
                val voice = if (still) 0.4f * ripple(far * 0.4f) else pulse.at(far * 0.85f)
                high = max(high, listening * (0.75f * out + voice * rows * 1.35f * out.pow(0.7f)))
            }
            if (thinking > 0f) high = max(high, thinking * rows * 0.62f * if (still) 0.4f * out else exp(-((x - sweep) / 5.5f).pow(2)))
            if (speaking > 0f) high = max(high, speaking * rows * 0.75f * out * (0.25f + 0.75f * abs(sin(far * 0.42f - time * 6.5f) * sin(far * 0.17f + time * 2.6f))))
            (high - up).coerceIn(0f, 1f)
        }
    }
}
