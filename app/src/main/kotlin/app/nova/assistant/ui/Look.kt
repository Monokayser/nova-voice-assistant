package app.nova.assistant.ui

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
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

/** Nova is black and white. Red means one thing only: the microphone is open. */
val Live = Color(0xFFFF3D2E)

private val night = darkColorScheme(
    primary = Color.White, onPrimary = Color.Black, secondary = Color.White, onSecondary = Color.Black,
    background = Color.Black, onBackground = Color.White, surface = Color.Black, onSurface = Color.White,
    surfaceVariant = Color(0xFF1C1C1C), onSurfaceVariant = Color(0xFFA6A6A6), surfaceContainer = Color(0xFF141414),
    outline = Color(0xFF6E6E6E), outlineVariant = Color(0xFF2B2B2B), error = Color(0xFFFF8A80), onError = Color.Black,
)

private val day = lightColorScheme(
    primary = Color.Black, onPrimary = Color.White, secondary = Color.Black, onSecondary = Color.White,
    background = Color.White, onBackground = Color.Black, surface = Color.White, onSurface = Color.Black,
    surfaceVariant = Color(0xFFEDEDED), onSurfaceVariant = Color(0xFF5E5E5E), surfaceContainer = Color(0xFFF4F4F4),
    outline = Color(0xFF8A8A8A), outlineVariant = Color(0xFFDADADA), error = Color(0xFFB3261E), onError = Color.White,
)

/** Drawn for Nova by tools/make_font.py. Bangla comes from the phone's own Bangla font. */
val NovaLine = FontFamily(Font(R.font.nova_light, FontWeight.Light), Font(R.font.nova_regular, FontWeight.Normal), Font(R.font.nova_medium, FontWeight.Medium))

private fun type(lang: Lang): Typography {
    // Bangla letters hang from a line and need more room above and below.
    val room = if (lang == Lang.BN) 1.16f else 1f
    fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(fontFamily = NovaLine, fontSize = size.sp, lineHeight = (line * room).sp, fontWeight = weight)
    return Typography(
        displaySmall = style(31, 37, FontWeight.Light),
        headlineSmall = style(24, 31, FontWeight.Light),
        titleLarge = style(21, 28),
        titleMedium = style(18, 24),
        bodyLarge = style(18, 25),
        bodyMedium = style(16, 23),
        labelLarge = style(18, 23, FontWeight.Medium),
        labelMedium = style(15, 20),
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
        MaterialTheme(colorScheme = if (dark) night else day, typography = if (lang == Lang.BN) bangla else english, content = content)
    }
}
