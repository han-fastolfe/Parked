package com.hanfastolfe.parked.ui.theme

import android.app.Activity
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

private val DarkColorScheme = darkColorScheme(
    primary = ParkedGreen,
    onPrimary = Color.White,
    primaryContainer = ParkedGreenDark,
    onPrimaryContainer = Color.White,
    secondary = ParkedGreenLight,
    error = ErrorRed,
    errorContainer = ErrorPink,
    onError = Color.White,
    onErrorContainer = ErrorRed
)

private val LightColorScheme = lightColorScheme(
    primary = ParkedGreen,
    onPrimary = Color.White,
    primaryContainer = ParkedGreenContainer,
    onPrimaryContainer = ParkedGreenDark,
    secondary = ParkedGreenLight,
    error = ErrorRed,
    errorContainer = ErrorPink,
    onError = Color.White,
    onErrorContainer = ErrorRed

    /* Other default colors to override
    background = Color(0xFFFFFBFE),
    surface = Color(0xFFFFFBFE),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = Color(0xFF1C1B1F),
    onSurface = Color(0xFF1C1B1F),
    */
)

@Composable
fun ParkedTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = false, // Disabled to use brand colors by default
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
