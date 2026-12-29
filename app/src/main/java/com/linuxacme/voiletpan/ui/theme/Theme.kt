package com.linuxacme.voiletpan.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val VioletLightColors = lightColorScheme(
    primary = Color(0xFF6750A4),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEADDFF),
    onPrimaryContainer = Color(0xFF21005D),
    secondary = Color(0xFF625B71),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE8DEF8),
    onSecondaryContainer = Color(0xFF1D192B),
    tertiary = Color(0xFF7D5260),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD8E4),
    onTertiaryContainer = Color(0xFF31111D),
    background = Color(0xFFFEF7FF),
    onBackground = Color(0xFF1D1B20),
    surface = Color(0xFFFEF7FF),
    onSurface = Color(0xFF1D1B20),
    surfaceVariant = Color(0xFFE7E0EC),
    onSurfaceVariant = Color(0xFF49454F)
)

private val VioletDarkColors = darkColorScheme(
    primary = Color(0xFFD0BCFF),
    onPrimary = Color(0xFF381E72),
    primaryContainer = Color(0xFF4F378B),
    onPrimaryContainer = Color(0xFFEADDFF),
    secondary = Color(0xFFCCC2DC),
    onSecondary = Color(0xFF332D41),
    secondaryContainer = Color(0xFF4A4458),
    onSecondaryContainer = Color(0xFFE8DEF8),
    tertiary = Color(0xFFEFB8C8),
    onTertiary = Color(0xFF492532),
    tertiaryContainer = Color(0xFF633B48),
    onTertiaryContainer = Color(0xFFFFD8E4),
    background = Color(0xFF141218),
    onBackground = Color(0xFFE6E0E9),
    surface = Color(0xFF141218),
    onSurface = Color(0xFFE6E0E9),
    surfaceVariant = Color(0xFF49454F),
    onSurfaceVariant = Color(0xFFCAC4D0)
)

private val ChristmasLightColors = lightColorScheme(
    primary = Color(0xFFB31E22),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFCE4E4),
    onPrimaryContainer = Color(0xFF5A0E10),
    secondary = Color(0xFF1F6A43),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE1F0E7),
    onSecondaryContainer = Color(0xFF0E3922),
    tertiary = Color(0xFFA16207),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF451A03),
    background = Color(0xFFFFFBF8),
    onBackground = Color(0xFF1F1A18),
    surface = Color(0xFFFFFBF8),
    onSurface = Color(0xFF1F1A18),
    surfaceContainerLow = Color(0xFFF7F0EB),
    surfaceContainer = Color(0xFFF2E8E2),
    surfaceContainerHigh = Color(0xFFECE0D9),
    surfaceVariant = Color(0xFFEBE0DA),
    onSurfaceVariant = Color(0xFF554640),
    outlineVariant = Color(0xFFE0D2CB)
)

private val ChristmasDarkColors = darkColorScheme(
    primary = Color(0xFFF87171),
    onPrimary = Color(0xFF4A0A0A),
    primaryContainer = Color(0xFF7F1D1D),
    onPrimaryContainer = Color(0xFFFEE2E2),
    secondary = Color(0xFF86EFAC),
    onSecondary = Color(0xFF052E16),
    secondaryContainer = Color(0xFF164A2C),
    onSecondaryContainer = Color(0xFFDCFCE7),
    tertiary = Color(0xFFFCD34D),
    onTertiary = Color(0xFF451A03),
    tertiaryContainer = Color(0xFF78350F),
    onTertiaryContainer = Color(0xFFFEF3C7),
    background = Color(0xFF0E1714),
    onBackground = Color(0xFFE7EFEA),
    surface = Color(0xFF0E1714),
    onSurface = Color(0xFFE7EFEA),
    surfaceContainerLow = Color(0xFF15221E),
    surfaceContainer = Color(0xFF1B2B26),
    surfaceContainerHigh = Color(0xFF22352F),
    surfaceVariant = Color(0xFF283B35),
    onSurfaceVariant = Color(0xFFB8CCC3),
    outlineVariant = Color(0xFF324740)
)

@Composable
fun VoiletPanTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    christmasActive: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        christmasActive -> if (darkTheme) ChristmasDarkColors else ChristmasLightColors
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> VioletDarkColors
        else -> VioletLightColors
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
