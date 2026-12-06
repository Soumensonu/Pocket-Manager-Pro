package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

val LocalPocketColors = staticCompositionLocalOf {
    buildPocketColors(isDark = false, accent = "emerald")
}

object PocketTheme {
    val colors: PocketColors
        @Composable
        @ReadOnlyComposable
        get() = LocalPocketColors.current
}

@Composable
fun PocketManagerTheme(
    darkTheme: Boolean = false,
    accent: String = "emerald",
    content: @Composable () -> Unit
) {
    val pocketColors = buildPocketColors(isDark = darkTheme, accent = accent)

    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = pocketColors.brand500,
            onPrimary = pocketColors.ink950,
            primaryContainer = pocketColors.brand100,
            onPrimaryContainer = pocketColors.ink900,
            secondary = pocketColors.amberGlow,
            onSecondary = pocketColors.ink950,
            tertiary = pocketColors.mint,
            background = pocketColors.paper100,
            onBackground = pocketColors.ink900,
            surface = pocketColors.paper50,
            onSurface = pocketColors.ink900,
            surfaceVariant = pocketColors.paper200,
            onSurfaceVariant = pocketColors.ink600,
            error = pocketColors.coral,
            errorContainer = pocketColors.coralSoft
        )
    } else {
        lightColorScheme(
            primary = pocketColors.brand600,
            onPrimary = pocketColors.paper50,
            primaryContainer = pocketColors.brand50,
            onPrimaryContainer = pocketColors.brand800,
            secondary = pocketColors.amberGlow,
            onSecondary = pocketColors.ink950,
            tertiary = pocketColors.mint,
            background = pocketColors.paper100,
            onBackground = pocketColors.ink900,
            surface = pocketColors.paper50,
            onSurface = pocketColors.ink900,
            surfaceVariant = pocketColors.paper200,
            onSurfaceVariant = pocketColors.ink600,
            error = pocketColors.coral,
            errorContainer = pocketColors.coralSoft
        )
    }

    CompositionLocalProvider(LocalPocketColors provides pocketColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    PocketManagerTheme(darkTheme = darkTheme, content = content)
}
