package app.nova.assistant.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.annotation.DrawableRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import app.nova.assistant.R
import app.nova.assistant.actions.Show
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A field of points, each with its own brightness and colour. Every picture, number and wave in Nova is drawn with it.
 * Colour 0 is the ink of the page; the others belong to the picture being shown.
 */
class Points(val columns: Int, val rows: Int, before: Points? = null) {
    private val count = columns * rows
    private var palette = intArrayOf(0)
    private var oldLight = FloatArray(count)
    private var oldHue = IntArray(count)
    private var light = FloatArray(count)
    private var hue = IntArray(count)

    /** Goes up with every new picture, so that the field is drawn again even when nothing moves. */
    private var version by mutableIntStateOf(0)

    /** How far each point is from the middle, 0 to 1: a new picture appears from the middle outwards. */
    private val fromMiddle = FloatArray(count)

    /** How far each point is, in points, from the talk button under the field. */
    val fromBelow = FloatArray(count)

    private val keys = IntArray(count)
    private val places = FloatArray(count * 2)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE }

    init {
        val x = (columns - 1) / 2f
        val y = (rows - 1) / 2f
        val far = hypot(x, y)
        for (j in 0 until rows) for (i in 0 until columns) {
            fromMiddle[j * columns + i] = hypot(i - x, j - y) / far
            fromBelow[j * columns + i] = hypot(i - x, j - rows - 12f)
        }
        // The field changed size: carry on from what it was showing, kept in the middle.
        if (before != null) {
            palette = before.palette
            val dx = (before.columns - columns) / 2
            val dy = (before.rows - rows) / 2
            for (j in 0 until rows) for (i in 0 until columns) {
                if (i + dx !in 0 until before.columns || j + dy !in 0 until before.rows) continue
                light[j * columns + i] = before.light[(j + dy) * before.columns + i + dx]
                hue[j * columns + i] = before.hue[(j + dy) * before.columns + i + dx]
            }
        }
    }

    /** Sets the next picture. What shows at [progress] of the change so far is where the new one starts from. */
    fun aim(picture: Picture?, progress: Float) {
        val from = FloatArray(count) { blend(it, local(it, progress)) }
        val colours = IntArray(count) { if (from[it] == 0f) 0 else palette[hueAt(it, local(it, progress))] }
        val next = picture?.hue ?: IntArray(count)
        palette = (listOf(0) + (colours.toSet() + next.toSet() - 0)).toIntArray()
        oldLight = from
        oldHue = IntArray(count) { palette.indexOf(colours[it]) }
        light = picture?.light ?: FloatArray(count)
        hue = IntArray(count) { palette.indexOf(next[it]) }
        version++
    }

    private fun local(n: Int, progress: Float): Float {
        val s = (progress * 1.7f - fromMiddle[n] * 0.7f).coerceIn(0f, 1f)
        return s * s * (3 - 2 * s)
    }

    private fun blend(n: Int, s: Float): Float = when {
        s >= 1f -> light[n]
        oldHue[n] == hue[n] || oldLight[n] == 0f || light[n] == 0f -> oldLight[n] * (1 - s) + light[n] * s
        s < 0.5f -> oldLight[n] * (1 - 2 * s)
        else -> light[n] * (2 * s - 1)
    }

    private fun hueAt(n: Int, s: Float) = if (light[n] == 0f || (s < 0.5f && oldLight[n] > 0f)) oldHue[n] else hue[n]

    /**
     * Draws the field with points [pitch] pixels apart. [wave] gives extra light for a point, on top of the picture.
     * Points of the same brightness and colour are drawn together, which keeps a full screen of them quick.
     */
    fun draw(scope: DrawScope, pitch: Float, ink: Color, progress: Float, dim: Float = 1f, wave: (Int) -> Float) {
        check(version >= 0)
        val sizes = IntArray(palette.size * STEPS)
        for (n in 0 until count) {
            val s = local(n, progress)
            val picture = blend(n, s) * dim
            val extra = wave(n)
            val v = max(picture, extra).coerceAtMost(1f)
            keys[n] = if (v < 0.045f) -1 else {
                val step = (v * STEPS).toInt().coerceAtMost(STEPS - 1)
                (if (picture >= extra) hueAt(n, s) else 0) * STEPS + step
            }
            if (keys[n] >= 0) sizes[keys[n]]++
        }
        val ends = IntArray(sizes.size)
        for (k in 1 until sizes.size) ends[k] = ends[k - 1] + sizes[k - 1]
        val left = (scope.size.width - (columns - 1) * pitch) / 2
        val top = (scope.size.height - (rows - 1) * pitch) / 2
        for (n in 0 until count) {
            val k = keys[n]
            if (k < 0) continue
            val at = ends[k]++
            places[at * 2] = left + n % columns * pitch
            places[at * 2 + 1] = top + n / columns * pitch
        }
        val canvas = scope.drawContext.canvas.nativeCanvas
        for (k in sizes.indices) {
            if (sizes[k] == 0) continue
            val v = (k % STEPS + 0.5f) / STEPS
            paint.color = if (k < STEPS) ink.toArgb() else palette[k / STEPS]
            paint.alpha = (255 * (0.12f + 0.88f * v)).roundToInt()
            paint.strokeWidth = 2 * pitch * (0.10f + 0.34f * v)
            canvas.drawPoints(places, (ends[k] - sizes[k]) * 2, sizes[k] * 2, paint)
        }
    }

    /** The resting points, hardly there, which show that this is a display. */
    fun rest(scope: DrawScope, pitch: Float, ink: Color, fade: Boolean) {
        val left = (scope.size.width - (columns - 1) * pitch) / 2
        val top = (scope.size.height - (rows - 1) * pitch) / 2
        paint.color = ink.toArgb()
        paint.strokeWidth = 2 * pitch * 0.108f
        val row = FloatArray(columns * 2)
        for (j in 0 until rows) {
            for (i in 0 until columns) {
                row[i * 2] = left + i * pitch
                row[i * 2 + 1] = top + j * pitch
            }
            paint.alpha = (255 * 0.17f * if (fade) min(1f, j / 12f) else 1f).roundToInt()
            scope.drawContext.canvas.nativeCanvas.drawPoints(row, paint)
        }
    }

    private companion object {
        const val STEPS = 16
    }
}

/** Brightness and colour for every point of a field. */
class Picture(val light: FloatArray, val hue: IntArray)

/** Colour says what a picture is about. The darker of each pair is for a white page. */
private fun hue(@DrawableRes icon: Int, dark: Boolean): Int {
    val (night, day) = when (icon) {
        R.drawable.ic_call, R.drawable.ic_place, R.drawable.ic_person, R.drawable.ic_check -> 0xFF48E08A to 0xFF0A9A50
        R.drawable.ic_message, R.drawable.ic_search, R.drawable.ic_window, R.drawable.ic_layers -> 0xFF5AA9FF to 0xFF1A6BE0
        R.drawable.ic_alarm, R.drawable.ic_timer, R.drawable.ic_calendar -> 0xFFFF6A4D to 0xFFE8380D
        R.drawable.ic_bell, R.drawable.ic_note -> 0xFFFFB52E to 0xFFD97F00
        R.drawable.ic_weather, R.drawable.ic_rain -> 0xFF8FD3FF to 0xFF2A8FD6
        R.drawable.ic_torch, R.drawable.ic_brightness -> 0xFFFFDC5E to 0xFFDB9A00
        R.drawable.ic_music, R.drawable.ic_sound -> 0xFFFF6BAB to 0xFFD61F6F
        R.drawable.ic_camera, R.drawable.ic_quiet, R.drawable.ic_routine -> 0xFF9D8BFF to 0xFF6A4DF5
        else -> return 0
    }
    return (if (dark) night else day).toInt()
}

private const val SUN_NIGHT = 0xFFFFD23E
private const val SUN_DAY = 0xFFF0A500

/** Draws [show] very small and reads it back as points. The [above] top rows stay empty, for the buttons that lie there. */
fun picture(context: Context, show: Show, columns: Int, whole: Int, dark: Boolean, above: Int = 0): Picture? {
    val rows = whole - above
    val icon = show.icon
    val words = show.text
    if (icon == null && words == null) return null
    val bitmap = Bitmap.createBitmap(columns, whole, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.translate(0f, above.toFloat())
    // A low field has room for one thing: the number, which is the answer itself.
    val both = icon != null && words != null && rows >= 40
    val ink = if (dark) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()

    if (icon != null && (words == null || both)) {
        val side = if (both) min(rows * 0.52f, columns * 0.62f) else min(rows * 0.80f, columns * 0.68f)
        val left = (columns - side) / 2
        val top = if (both) rows * 0.05f else (rows - side) / 2
        if (icon == R.drawable.ic_weather) {
            canvas.drawCircle(left + side * 0.76f, top + side * 0.27f, side * 0.22f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = (if (dark) SUN_NIGHT else SUN_DAY).toInt() })
        }
        val drawable = context.getDrawable(icon)!!.mutate()
        drawable.setTint(hue(icon, dark).takeIf { it != 0 } ?: ink)
        // Lines thin enough for a button are too thin here, so the icon is laid down several times, slightly apart.
        val spread = side * 0.009f
        for ((dx, dy) in listOf(0f to 0f, spread to 0f, -spread to 0f, 0f to spread, 0f to -spread)) {
            drawable.setBounds((left + dx).roundToInt(), (top + dy).roundToInt(), (left + dx + side).roundToInt(), (top + dy + side).roundToInt())
            canvas.save()
            canvas.translate(left + dx - (left + dx).roundToInt(), top + dy - (top + dy).roundToInt())
            drawable.draw(canvas)
            canvas.restore()
        }
    }
    if (words != null) {
        val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = context.resources.getFont(R.font.sans_medium); textAlign = Paint.Align.CENTER; color = ink; textSize = 100f }
        val tall = if (both) rows * 0.42f else rows * 0.66f
        pen.textSize = min(tall, 100f * (columns - 8) / max(1f, pen.measureText(words)))
        val high = -pen.ascent().coerceAtLeast(-pen.textSize * 0.72f)
        val middle = if (both) rows * 0.77f else rows / 2f
        canvas.drawText(words, columns / 2f, middle + high / 2, pen)
    }

    val pixels = IntArray(columns * whole)
    bitmap.getPixels(pixels, 0, columns, 0, 0, columns, whole)
    bitmap.recycle()
    val light = FloatArray(pixels.size) { ((pixels[it] ushr 24) / 255f).let { a -> if (a < 0.12f) 0f else a } }
    // Anti-aliased edges come back slightly off colour, so each is put back to the nearest colour that was used.
    val used = listOfNotNull(ink, icon?.let { hue(it, dark) }?.takeIf { it != 0 }, (if (dark) SUN_NIGHT else SUN_DAY).toInt().takeIf { icon == R.drawable.ic_weather })
    val hues = IntArray(pixels.size) { n -> if (light[n] == 0f) 0 else used.minBy { distance(it, pixels[n]) }.let { if (it == ink) 0 else it } }
    return Picture(light, hues)
}

private fun distance(a: Int, b: Int): Int {
    fun part(shift: Int) = ((a shr shift and 0xFF) - (b shr shift and 0xFF)).let { it * it }
    return part(0) + part(8) + part(16)
}
