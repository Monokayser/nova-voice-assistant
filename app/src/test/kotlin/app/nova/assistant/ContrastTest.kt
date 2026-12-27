package app.nova.assistant

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import app.nova.assistant.ui.FIELD
import app.nova.assistant.ui.FROST
import app.nova.assistant.ui.GlassColors
import app.nova.assistant.ui.QUIET
import app.nova.assistant.ui.day
import app.nova.assistant.ui.dayGlass
import app.nova.assistant.ui.night
import app.nova.assistant.ui.nightGlass
import app.nova.assistant.ui.smoke
import org.junit.Assert.assertTrue
import org.junit.Test

/** Words on glass have to stay readable whatever is behind it: WCAG AA, 4.5 to 1 for text and 3 to 1 for icons and controls. */
class ContrastTest {
    private fun ratio(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    /** The bare page, each field at full strength, and any two of them where they overlap. */
    private fun pages(colors: ColorScheme, glass: GlassColors): List<Color> {
        val fields = listOf(glass.high, glass.side, glass.low, glass.live).map { it.copy(alpha = FIELD) }
        val one = fields.map { it.compositeOver(colors.background) }
        return one + colors.background + one.flatMap { under -> fields.map { it.compositeOver(under) } }
    }

    private fun check(name: String, colors: ColorScheme, surfaces: List<Color>) {
        val needs = listOf(
            Triple("text", colors.onBackground, 4.5f), Triple("quiet text", colors.onSurfaceVariant, 4.5f), Triple("error", colors.error, 4.5f),
            Triple("quiet icon", colors.onBackground.copy(alpha = QUIET), 3f), Triple("outline", colors.outline, 3f),
        )
        for ((what, ink, least) in needs) {
            val worst = surfaces.minOf { ratio(ink.compositeOver(it), it) }
            println("$name, $what: %.1f to 1".format(worst))
            assertTrue("$name, $what is only %.2f to 1".format(worst), worst >= least)
        }
    }

    private fun both(name: String, surfaces: (ColorScheme, GlassColors) -> List<Color>) {
        check("$name by day", day, surfaces(day, dayGlass))
        check("$name at night", night, surfaces(night, nightGlass))
    }

    @Test fun onAPanel() = both("panel") { colors, glass -> pages(colors, glass).flatMap { page -> glass.fill.map { it.compositeOver(page) } } }

    @Test fun withoutAPanel() = both("page", ::pages)

    /** Even with something solid black or white passing underneath. */
    @Test fun onTheBarAtTheTop() = both("bar") { colors, _ -> listOf(Color.Black, Color.White).map { colors.background.copy(alpha = FROST).compositeOver(it) } }

    @Test fun overAnyApp() = check("strip", night, listOf(Color.Black, Color.White, Color.Red, Color.Yellow).flatMap { app -> smoke.map { it.compositeOver(app) } })

    @Test
    fun headingsStandOutFromDetails() {
        for ((colors, page) in listOf(day to day.background, night to night.background)) {
            assertTrue(ratio(colors.onBackground, page) > 1.5f * ratio(colors.onSurfaceVariant, page))
        }
    }
}
