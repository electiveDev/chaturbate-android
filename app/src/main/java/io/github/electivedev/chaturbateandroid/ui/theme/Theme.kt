package io.github.electivedev.chaturbateandroid.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import io.github.electivedev.chaturbateandroid.data.ThemeMode

private val LightColors = lightColorScheme(
    primary = Color(0xFF8E1F5B),
    onPrimary = Color.White,
    primaryContainer = Magenta100,
    onPrimaryContainer = Color(0xFF3B0020),
    secondary = Color(0xFF6E5A64),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF8DCE8),
    onSecondaryContainer = Color(0xFF26131D),
    tertiary = Color(0xFF4A5C92),
    onTertiary = Color.White,
    background = NeutralLight,
    onBackground = NeutralLightOn,
    surface = NeutralLight,
    onSurface = NeutralLightOn,
    surfaceVariant = NeutralLightVariant,
    onSurfaceVariant = Color(0xFF524348),
    outline = OutlineLight,
    error = Color(0xFFB3261E),
    onError = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = Magenta300,
    onPrimary = Magenta900,
    primaryContainer = Magenta800,
    onPrimaryContainer = Magenta100,
    secondary = Color(0xFFD7BFC9),
    onSecondary = Color(0xFF3B2931),
    secondaryContainer = Color(0xFF524348),
    onSecondaryContainer = Color(0xFFF3DEE6),
    tertiary = Color(0xFFB3C4FF),
    onTertiary = Color(0xFF1C2C5F),
    background = NeutralDark,
    onBackground = NeutralDarkOn,
    surface = NeutralDark,
    onSurface = NeutralDarkOn,
    surfaceVariant = NeutralDarkVariant,
    onSurfaceVariant = Color(0xFFD7C2C9),
    outline = OutlineDark,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

@Composable
fun ChaturbateAndroidTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(activity.window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
