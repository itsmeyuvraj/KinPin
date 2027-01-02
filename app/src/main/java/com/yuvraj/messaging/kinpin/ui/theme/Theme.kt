package com.yuvraj.messaging.kinpin.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.yuvraj.messaging.kinpin.domain.model.ThemeMode
import com.yuvraj.messaging.kinpin.domain.model.ThemeSettings

// Signal-inspired palette: crisp Ultramarine Blue strictly for primary actions & outgoing bubbles.
val SignalBlue = Color(0xFF2C6BED)
val SignalBlueDark = Color(0xFF3A76F0)
val KinPinPingRed = Color(0xFFEF4444)
val KinPinReadBlue = Color(0xFFFFFFFF)
val KinPinOnlineGreen = Color(0xFF22C55E)
val KinPinAwayAmber = Color(0xFFF59E0B)

private val SignalLightScheme = lightColorScheme(
    primary = SignalBlue,
    onPrimary = Color.White,
    primaryContainer = SignalBlue,
    onPrimaryContainer = Color.White,
    secondary = Color(0xFF545458),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE7EEFC),
    onSecondaryContainer = Color(0xFF1A3A7A),
    tertiary = Color(0xFF4B5563),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFEBEDF0),
    onTertiaryContainer = Color(0xFF1F2937),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF1B1B1B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B1B1B),
    surfaceVariant = Color(0xFFF0F0F2),
    onSurfaceVariant = Color(0xFF5E5E63),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F8F9),
    surfaceContainer = Color(0xFFF3F3F5),
    surfaceContainerHigh = Color(0xFFEEEEF0),
    surfaceContainerHighest = Color(0xFFE4E4E7),
    outline = Color(0xFFB4B4B9),
    outlineVariant = Color(0xFFE6E6EA),
    error = Color(0xFFDC2626),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

private val SignalDarkScheme = darkColorScheme(
    primary = SignalBlueDark,
    onPrimary = Color.White,
    primaryContainer = SignalBlue,
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFA1A1AA),
    onSecondary = Color(0xFF18181B),
    secondaryContainer = Color(0xFF213254),
    onSecondaryContainer = Color(0xFFD5E3FF),
    tertiary = Color(0xFFB5B9C2),
    onTertiary = Color(0xFF1B1C1F),
    tertiaryContainer = Color(0xFF292B30),
    onTertiaryContainer = Color(0xFFE9E9EC),
    background = Color(0xFF1B1C1F),
    onBackground = Color(0xFFE9E9EC),
    surface = Color(0xFF1B1C1F),
    onSurface = Color(0xFFE9E9EC),
    surfaceVariant = Color(0xFF2B2D31),
    onSurfaceVariant = Color(0xFF9EA2AB),
    surfaceContainerLowest = Color(0xFF141518),
    surfaceContainerLow = Color(0xFF1F2024),
    surfaceContainer = Color(0xFF23252A),
    surfaceContainerHigh = Color(0xFF2B2D31),
    surfaceContainerHighest = Color(0xFF34373D),
    outline = Color(0xFF5A5E66),
    outlineVariant = Color(0xFF2E3036),
    error = Color(0xFFEF4444),
    errorContainer = Color(0xFF3F1717),
    onErrorContainer = Color(0xFFFECACA)
)

private fun ColorScheme.withAmoledBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0B0D),
    surfaceContainer = Color(0xFF121316),
    surfaceContainerHigh = Color(0xFF1C1D21),
    surfaceContainerHighest = Color(0xFF26282E),
    outlineVariant = Color(0xFF222328)
)

@Composable
fun KinPinTheme(
    settings: ThemeSettings = ThemeSettings(),
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val context = LocalContext.current

    val baseScheme = when {
        settings.useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        useDark -> SignalDarkScheme
        else -> SignalLightScheme
    }

    val colorScheme = if (useDark && settings.useAmoledBlack) {
        baseScheme.withAmoledBlack()
    } else {
        baseScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = KinPinTypography,
        content = content
    )
}
