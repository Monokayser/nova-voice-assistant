package app.nova.assistant.ui

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.nova.assistant.R
import app.nova.core.Lang

/** Red means one thing only: the microphone is open. */
val Live = Color(0xFFFF3D2E)

internal val night = darkColorScheme(
    primary = Color.White, onPrimary = Color(0xFF0B0E13), secondary = Color.White, onSecondary = Color(0xFF0B0E13),
    background = Color(0xFF0B0E13), onBackground = Color(0xFFF7F9FC), surface = Color(0xFF0B0E13), onSurface = Color(0xFFF7F9FC),
    surfaceVariant = Color(0xFF1B212A), onSurfaceVariant = Color(0xFFC3CBD5), surfaceContainer = Color(0xFF141920),
    outline = Color(0xFFA3ACB9), outlineVariant = Color(0x2EFFFFFF), error = Color(0xFFFFB4AC), onError = Color(0xFF0B0E13),
)

internal val day = lightColorScheme(
    primary = Color(0xFF11161D), onPrimary = Color.White, secondary = Color(0xFF11161D), onSecondary = Color.White,
    background = Color(0xFFF1F4F8), onBackground = Color(0xFF11161D), surface = Color(0xFFF1F4F8), onSurface = Color(0xFF11161D),
    surfaceVariant = Color(0xFFE3E8EE), onSurfaceVariant = Color(0xFF414B59), surfaceContainer = Color(0xFFF7F9FB),
    outline = Color(0xFF5C6674), outlineVariant = Color(0x2611161D), error = Color(0xFF8F1A14), onError = Color.White,
)

/** Google Sans, cut down by tools/make_font.py. Latin and Bangla come from one family, so the two match on one line. */
val Sans = FontFamily(Font(R.font.sans_regular, FontWeight.Normal), Font(R.font.sans_medium, FontWeight.Medium), Font(R.font.sans_semibold, FontWeight.SemiBold))

private fun type(lang: Lang): Typography {
    // Bangla letters hang from a line and need more room above and below.
    val room = if (lang == Lang.BN) 1.14f else 1f
    fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, closer: Float = 0f) = TextStyle(
        fontFamily = Sans, fontSize = size.sp, lineHeight = (line * room).sp, fontWeight = weight,
        // Joined Bangla letters come apart when the spacing changes.
        letterSpacing = if (lang == Lang.BN) 0.sp else closer.sp,
    )
    // Each size is about 1.2 times the one below it: 14, 17, 20, 24, 29.
    return Typography(
        displaySmall = style(29, 36, FontWeight.Medium, -0.4f),
        headlineSmall = style(24, 32, FontWeight.Medium, -0.2f),
        titleLarge = style(20, 28, FontWeight.Medium, -0.1f),
        titleMedium = style(17, 24, FontWeight.Medium),
        bodyLarge = style(17, 26),
        bodyMedium = style(14, 20),
        labelLarge = style(17, 24, FontWeight.SemiBold),
        labelMedium = style(14, 20),
    )
}

private val english = type(Lang.EN)
private val bangla = type(Lang.BN)

val LocalLang = staticCompositionLocalOf { Lang.EN }
val LocalStill = staticCompositionLocalOf { false }

/** Picks the wording for the language Nova is set to. */
@Composable
@ReadOnlyComposable
fun tr(en: String, bn: String) = if (LocalLang.current == Lang.BN) bn else en

@Composable
fun NovaTheme(lang: Lang, dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val context = LocalContext.current
    // Respect "Remove animations" in the phone's accessibility settings.
    val still = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    CompositionLocalProvider(LocalLang provides lang, LocalStill provides still) {
        val colors = if (dark) night else day
        MaterialTheme(colorScheme = colors, typography = if (lang == Lang.BN) bangla else english) {
            CompositionLocalProvider(LocalContentColor provides colors.onBackground, content = content)
        }
    }
}
