package dev.gymtracker.app.core.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = Color(0xFF2E6B30),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB0F2A8),
    onPrimaryContainer = Color(0xFF002204),
    secondary = Color(0xFF52634F),
    tertiary = Color(0xFF38656A),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF95D58E),
    onPrimary = Color(0xFF003909),
    primaryContainer = Color(0xFF14521B),
    onPrimaryContainer = Color(0xFFB0F2A8),
    secondary = Color(0xFFB9CCB3),
    tertiary = Color(0xFFA0CFD4),
)

/** A4: tema claro/escuro seguindo o sistema; cores dinâmicas no Android 12+. */
@Composable
fun GymTrackerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colors, content = content)
}
