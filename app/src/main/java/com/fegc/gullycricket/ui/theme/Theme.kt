package com.fegc.gullycricket.ui.theme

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

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF246B4B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCDEADC),
    secondary = Color(0xFF52665A),
    tertiary = Color(0xFF3D6373),
    surface = Color(0xFFFBFDF8)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF96D5B5),
    onPrimary = Color(0xFF00391F),
    primaryContainer = Color(0xFF00522F),
    secondary = Color(0xFFB4CCBE),
    tertiary = Color(0xFFA5CDDF),
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceVariant = Color(0xFF101412)
)

@Composable
fun GullyCricketTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) {
                dynamicDarkColorScheme(context).copy(
                    background = Color(0xFF000000),
                    surface = Color(0xFF000000),
                    surfaceVariant = Color(0xFF101412)
                )
            } else {
                dynamicLightColorScheme(context)
            }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
