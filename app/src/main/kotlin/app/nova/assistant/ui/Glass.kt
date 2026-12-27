package app.nova.assistant.ui

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/** Sizes keep to one system: gaps in fours, 16 at every margin, round buttons of 48, 56 and 88, and icons of 24. */
val PanelShape = RoundedCornerShape(24.dp)

/** What the glass is made of. ContrastTest measures every kind of text and icon against the worst these can add up to. */
internal class GlassColors(val high: Color, val side: Color, val low: Color, val live: Color, val fill: List<Color>, val edge: List<Color>)

internal val nightGlass = GlassColors(
    Color(0xFF1B4262), Color(0xFF124640), Color(0xFF452A37), Color(0xFF66201A),
    listOf(Color.White.copy(alpha = 0.11f), Color.White.copy(alpha = 0.06f)), listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.07f)),
)
internal val dayGlass = GlassColors(
    Color(0xFFB4D6F5), Color(0xFFBFE8DC), Color(0xFFF9D3C6), Color(0xFFFFB8AC),
    listOf(Color.White.copy(alpha = 0.74f), Color.White.copy(alpha = 0.50f)), listOf(Color.White, Color(0x1F1B2A3A)),
)

/** The most of a field's colour that ever shows. */
internal const val FIELD = 0.85f

/** How much the bar at the top hides of what passes under it. */
internal const val FROST = 0.82f

/** The strip over other apps, from its top to its bottom. */
internal val smoke = listOf(Color(0xE01A212B), Color(0xF00B0E13))

private val isDark: Boolean
    @Composable @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.background.luminance() < 0.5f

/** Three soft fields of colour for the glass to stand in front of. With the microphone open, [live], the lowest turns red. */
@Composable
fun Modifier.backdrop(live: Boolean = false): Modifier {
    val glass = if (isDark) nightGlass else dayGlass
    val base = MaterialTheme.colorScheme.background
    val low by animateColorAsState(if (live) glass.live else glass.low, tween(420), label = "low")
    return background(base).drawBehind {
        fun field(color: Color, x: Float, y: Float, reach: Float) {
            val middle = Offset(size.width * x, size.height * y)
            val radius = maxOf(size.width, size.height * 0.6f) * reach
            drawRect(Brush.radialGradient(listOf(color.copy(alpha = FIELD), color.copy(alpha = 0.38f), Color.Transparent), middle, radius))
        }
        field(glass.high, 0.08f, 0.04f, 0.95f)
        field(glass.side, 1.05f, 0.42f, 0.80f)
        field(low, 0.25f, 1.02f, 0.95f)
    }
}

/** A sheet of glass: lets the colour behind through, and catches the light along its upper edge. */
@Composable
fun Modifier.glass(shape: Shape = PanelShape): Modifier {
    val glass = if (isDark) nightGlass else dayGlass
    return clip(shape).background(Brush.verticalGradient(glass.fill)).border(1.dp, Brush.verticalGradient(glass.edge), shape)
}

/** Lines that belong together, on one sheet of glass. */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).glass().padding(vertical = 4.dp), content = content)

/** Keeps a picture of what is drawn here in [layer], for [frosted] glass above it. */
fun Modifier.seenThrough(layer: GraphicsLayer) = drawWithContent {
    layer.record { this@drawWithContent.drawContent() }
    drawLayer(layer)
}

/** Glass that things pass under, blurred. It has to start at the same corner as what [layer] shows. Before Android 12 it is only denser. */
@Composable
fun Modifier.frosted(layer: GraphicsLayer): Modifier {
    val blurs = Build.VERSION.SDK_INT >= 31
    val blurred = rememberGraphicsLayer()
    val tint = MaterialTheme.colorScheme.background.copy(alpha = if (blurs) FROST else 0.94f)
    val edge = MaterialTheme.colorScheme.outlineVariant
    return drawBehind {
        if (blurs) {
            val radius = 24.dp.toPx()
            blurred.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
            blurred.clip = true
            blurred.record(size = IntSize(size.width.toInt(), size.height.toInt())) { drawLayer(layer) }
            drawLayer(blurred)
        }
        drawRect(tint)
        drawLine(edge, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
    }
}
