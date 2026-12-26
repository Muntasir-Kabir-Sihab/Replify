package com.adveriumlab.replify.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Apple-style colours: light grey ground, white groups, one blue accent. */
data class Palette(
    val ground: Color,
    val card: Color,
    val text: Color,
    val sub: Color,
    val line: Color,
    val blue: Color,
    val blueTint: Color,
    val red: Color,
    val redTint: Color,
    val green: Color,
    val greenTint: Color,
    val amber: Color,
    val amberTint: Color,
    val purple: Color,
    val purpleTint: Color,
    val field: Color,
)

val LightPalette = Palette(
    ground = Color(0xFFF2F2F7), card = Color.White, text = Color(0xFF1C1C1E), sub = Color(0xFF6C6C70),
    line = Color(0xFFE5E5EA), blue = Color(0xFF0066CC), blueTint = Color(0xFFE5F0FB),
    red = Color(0xFFC4161C), redTint = Color(0xFFFDECEC), green = Color(0xFF1E7B34), greenTint = Color(0xFFE6F4EA),
    amber = Color(0xFF8A5200), amberTint = Color(0xFFFFF4E0), purple = Color(0xFF6B3FB8), purpleTint = Color(0xFFF1ECFB),
    field = Color(0xFFE8E8ED),
)

val DarkPalette = Palette(
    ground = Color(0xFF000000), card = Color(0xFF1C1C1E), text = Color(0xFFF2F2F7), sub = Color(0xFFAEAEB2),
    line = Color(0xFF38383A), blue = Color(0xFF4DA3FF), blueTint = Color(0xFF0B2A4A),
    red = Color(0xFFFF6B6B), redTint = Color(0xFF3A1212), green = Color(0xFF5FD37A), greenTint = Color(0xFF0F2E18),
    amber = Color(0xFFFFB84D), amberTint = Color(0xFF3A2A0E), purple = Color(0xFFB79CFF), purpleTint = Color(0xFF2A1F45),
    field = Color(0xFF2C2C2E),
)

val LocalPalette = staticCompositionLocalOf { LightPalette }

val P: Palette
    @Composable get() = LocalPalette.current

/** The look chosen in Settings: "system" follows the phone, "light" or "dark" always. Shared with the web app. */
object ThemeChoice {
    var mode by mutableStateOf("system")
}

@Composable
fun ReplifyTheme(content: @Composable () -> Unit) {
    val system = isSystemInDarkTheme()
    val dark = when (ThemeChoice.mode) { "dark" -> true; "light" -> false; else -> system }
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) {
        darkColorScheme(primary = p.blue, onPrimary = Color.Black, background = p.ground, surface = p.card,
            onSurface = p.text, onBackground = p.text, surfaceVariant = p.field, onSurfaceVariant = p.sub, outline = p.line)
    } else {
        lightColorScheme(primary = p.blue, onPrimary = Color.White, background = p.ground, surface = p.card,
            onSurface = p.text, onBackground = p.text, surfaceVariant = p.field, onSurfaceVariant = p.sub, outline = p.line)
    }
    val type = Typography(
        headlineLarge = TextStyle(fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, lineHeight = 38.sp),
        titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
        bodyMedium = TextStyle(fontSize = 14.5.sp, lineHeight = 20.sp),
        labelMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.3.sp),
    )
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, typography = type, content = content)
    }
}
