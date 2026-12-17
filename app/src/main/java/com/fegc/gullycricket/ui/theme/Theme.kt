package com.fegc.gullycricket.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF176B43), onPrimary = Color.White,
    primaryContainer = Color(0xFFC5F2D5), onPrimaryContainer = Color(0xFF073820),
    secondary = Color(0xFF456553), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCECE1), onSecondaryContainer = Color(0xFF173B29),
    tertiary = Color(0xFF805714), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDEA3), onTertiaryContainer = Color(0xFF402900),
    background = Color(0xFFF3F6F3), onBackground = Color(0xFF17251D),
    surface = Color(0xFFF9FCF9), onSurface = Color(0xFF17251D),
    surfaceVariant = Color(0xFFE1EAE3), onSurfaceVariant = Color(0xFF405047),
    surfaceContainer = Color(0xFFEAF0EB), surfaceContainerHigh = Color(0xFFE2EAE4),
    outline = Color(0xFF718176), outlineVariant = Color(0xFFC5D0C8)
)

internal val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF82E5AE), onPrimary = Color(0xFF073820),
    primaryContainer = Color(0xFF174B32), onPrimaryContainer = Color(0xFFC5F2D5),
    secondary = Color(0xFFB3D1C1), onSecondary = Color(0xFF203C30),
    secondaryContainer = Color(0xFF2B483B), onSecondaryContainer = Color(0xFFD4F1E0),
    tertiary = Color(0xFFF4C575), onTertiary = Color(0xFF432D06),
    tertiaryContainer = Color(0xFF604619), onTertiaryContainer = Color(0xFFFFDEA3),
    background = Color(0xFF0D1511), onBackground = Color(0xFFE3EEE6),
    surface = Color(0xFF121C17), onSurface = Color(0xFFE3EEE6),
    surfaceVariant = Color(0xFF24352C), onSurfaceVariant = Color(0xFFBFCFC4),
    surfaceContainer = Color(0xFF1B2921), surfaceContainerHigh = Color(0xFF24352C),
    outline = Color(0xFF879B8D), outlineVariant = Color(0xFF43574A)
)

@Composable
fun GullyCricketTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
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

    val defaultTypography = Typography()
    MaterialTheme(
        colorScheme = colorScheme,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(22.dp),
            extraLarge = RoundedCornerShape(28.dp)
        ),
        typography = defaultTypography.copy(
            displayMedium = defaultTypography.displayMedium.copy(fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum", letterSpacing = (-1).sp),
            displaySmall = defaultTypography.displaySmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            headlineMedium = defaultTypography.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
            headlineSmall = defaultTypography.headlineSmall.copy(fontWeight = FontWeight.Bold, lineHeight = 30.sp),
            titleLarge = defaultTypography.titleLarge.copy(fontWeight = FontWeight.SemiBold, lineHeight = 28.sp),
            titleMedium = defaultTypography.titleMedium.copy(fontWeight = FontWeight.SemiBold, lineHeight = 24.sp),
            titleSmall = defaultTypography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            bodyLarge = defaultTypography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 24.sp),
            bodyMedium = defaultTypography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 21.sp),
            bodySmall = defaultTypography.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
            labelMedium = defaultTypography.labelMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp)
        ),
        content = content
    )
}
