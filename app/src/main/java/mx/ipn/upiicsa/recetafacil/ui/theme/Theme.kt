package mx.ipn.upiicsa.recetafacil.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.isSpecified

// Paleta propia (verde clínico) con contraste AA sobre fondo claro y oscuro.
private val Primary = Color(0xFF00696B)
private val OnPrimary = Color(0xFFFFFFFF)
private val PrimaryContainer = Color(0xFF9CF1F2)
private val Secondary = Color(0xFF4A6363)
private val Tertiary = Color(0xFF4B607C)

val PendingOrange = Color(0xFFB35C00)
val SyncedGreen = Color(0xFF1B7F3B)

private val LightColors = lightColorScheme(
    primary = Primary,
    onPrimary = OnPrimary,
    primaryContainer = PrimaryContainer,
    onPrimaryContainer = Color(0xFF002020),
    secondary = Secondary,
    tertiary = Tertiary,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF80D4D5),
    onPrimary = Color(0xFF003737),
    primaryContainer = Color(0xFF004F51),
    onPrimaryContainer = PrimaryContainer,
    secondary = Color(0xFFB0CCCB),
    tertiary = Color(0xFFB3C8E8),
)

/** Alto contraste: negro/blanco/amarillo, pensado para baja visión. */
private val HighContrastColors = darkColorScheme(
    primary = Color(0xFFFFEB3B),
    onPrimary = Color.Black,
    primaryContainer = Color(0xFFFFEB3B),
    onPrimaryContainer = Color.Black,
    secondary = Color.White,
    onSecondary = Color.Black,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1A1A1A),
    onSurfaceVariant = Color.White,
    surfaceContainer = Color(0xFF111111),
    surfaceContainerHigh = Color(0xFF1A1A1A),
    surfaceContainerHighest = Color(0xFF222222),
    surfaceContainerLow = Color(0xFF0A0A0A),
    outline = Color.White,
    error = Color(0xFFFF8A80),
    onError = Color.Black,
)

private fun TextStyle.scaled(f: Float) = copy(
    fontSize = if (fontSize.isSpecified) fontSize * f else fontSize,
    lineHeight = if (lineHeight.isSpecified) lineHeight * f else lineHeight,
)

private fun Typography.scaled(f: Float) = Typography(
    displayLarge = displayLarge.scaled(f), displayMedium = displayMedium.scaled(f),
    displaySmall = displaySmall.scaled(f), headlineLarge = headlineLarge.scaled(f),
    headlineMedium = headlineMedium.scaled(f), headlineSmall = headlineSmall.scaled(f),
    titleLarge = titleLarge.scaled(f), titleMedium = titleMedium.scaled(f),
    titleSmall = titleSmall.scaled(f), bodyLarge = bodyLarge.scaled(f),
    bodyMedium = bodyMedium.scaled(f), bodySmall = bodySmall.scaled(f),
    labelLarge = labelLarge.scaled(f), labelMedium = labelMedium.scaled(f),
    labelSmall = labelSmall.scaled(f),
)

@Composable
fun RecetaFacilTheme(
    largeText: Boolean = false,
    highContrast: Boolean = false,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors: ColorScheme = when {
        highContrast -> HighContrastColors
        darkTheme -> DarkColors
        else -> LightColors
    }
    // La letra grande se suma al tamaño de fuente del sistema (que Compose ya respeta con sp).
    val typography = if (largeText) Typography().scaled(1.3f) else Typography()
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
