package ru.subtrack.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import ru.subtrack.app.model.ThemeMode

object FormaTheme {
    val colors: FormaColors
        @Composable
        @ReadOnlyComposable
        get() = LocalFormaColors.current
}

@Composable
fun SubTrackTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val formaColors = if (darkTheme) DarkFormaColors else LightFormaColors
    val colorScheme = if (darkTheme) {
        formaDarkColorScheme(formaColors)
    } else {
        formaLightColorScheme(formaColors)
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalFormaColors provides formaColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FormaTypography,
            content = content,
        )
    }
}

private fun formaLightColorScheme(colors: FormaColors): ColorScheme = lightColorScheme(
    primary = colors.ink,
    onPrimary = colors.inverse,
    primaryContainer = colors.canvas,
    onPrimaryContainer = colors.ink,
    secondary = colors.accent,
    onSecondary = colors.inverse,
    secondaryContainer = colors.canvas,
    onSecondaryContainer = colors.ink,
    tertiary = colors.ok,
    onTertiary = colors.inverse,
    background = colors.bg,
    onBackground = colors.ink,
    surface = colors.bg,
    onSurface = colors.ink,
    surfaceTint = Color.Transparent,
    surfaceVariant = colors.canvas,
    onSurfaceVariant = colors.muted,
    surfaceContainerLowest = colors.bg,
    surfaceContainerLow = colors.bg,
    surfaceContainer = colors.bg,
    surfaceContainerHigh = colors.canvas,
    surfaceContainerHighest = colors.canvas,
    outline = colors.line2,
    outlineVariant = colors.line,
    error = colors.danger,
    onError = colors.inverse,
    inverseSurface = colors.ink,
    inverseOnSurface = colors.inverse,
    inversePrimary = colors.toastAction,
)

private fun formaDarkColorScheme(colors: FormaColors): ColorScheme = darkColorScheme(
    primary = colors.ink,
    onPrimary = colors.inverse,
    primaryContainer = colors.canvas,
    onPrimaryContainer = colors.ink,
    secondary = colors.accent,
    onSecondary = colors.inverse,
    secondaryContainer = colors.canvas,
    onSecondaryContainer = colors.ink,
    tertiary = colors.ok,
    onTertiary = colors.inverse,
    background = colors.bg,
    onBackground = colors.ink,
    surface = colors.bg,
    onSurface = colors.ink,
    surfaceTint = Color.Transparent,
    surfaceVariant = colors.canvas,
    onSurfaceVariant = colors.muted,
    surfaceContainerLowest = colors.bg,
    surfaceContainerLow = colors.bg,
    surfaceContainer = colors.bg,
    surfaceContainerHigh = colors.canvas,
    surfaceContainerHighest = colors.canvas,
    outline = colors.line2,
    outlineVariant = colors.line,
    error = colors.danger,
    onError = colors.inverse,
    inverseSurface = colors.ink,
    inverseOnSurface = colors.inverse,
    inversePrimary = colors.toastAction,
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
