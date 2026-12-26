package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemeMode

private val OndaDarkColorScheme = darkColorScheme(
    primary = CoralAccent,
    onPrimary = CoralOnPrimary,
    primaryContainer = CoralContainerDark,
    onPrimaryContainer = CoralOnContainerDark,
    secondary = TealAccent,
    onSecondary = TealOnSecondary,
    secondaryContainer = TealContainerDark,
    onSecondaryContainer = TealOnContainerDark,
    tertiary = WarmAmber,
    onTertiary = CoralOnPrimary,
    background = ObsidianBg,
    onBackground = OffWhiteText,
    surface = ObsidianBg,
    onSurface = OffWhiteText,
    surfaceVariant = CarbonElevated,
    onSurfaceVariant = SlateSecondaryText,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = CarbonSurface,
    surfaceContainer = CarbonSurface,
    surfaceContainerHigh = CarbonElevated,
    surfaceContainerHighest = CarbonHighest,
    outline = OutlineMuted,
    outlineVariant = OutlineSubtle,
    error = ErrorCoral,
    onError = OffWhiteText,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OffWhiteText
)

private val OndaLightColorScheme = lightColorScheme(
    primary = CoralDeep,
    onPrimary = PaperSurface,
    primaryContainer = CoralContainerLight,
    onPrimaryContainer = CoralOnContainerLight,
    secondary = TealDeep,
    onSecondary = PaperSurface,
    secondaryContainer = TealContainerLight,
    onSecondaryContainer = TealOnContainerLight,
    tertiary = WarmAmber,
    onTertiary = InkPrimary,
    background = PaperBg,
    onBackground = InkPrimary,
    surface = PaperBg,
    onSurface = InkPrimary,
    surfaceVariant = PaperElevated,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = PaperSurface,
    surfaceContainerLow = PaperSurface,
    surfaceContainer = PaperElevated,
    surfaceContainerHigh = PaperElevated,
    surfaceContainerHighest = PaperHighest,
    outline = PaperOutline,
    outlineVariant = PaperOutline,
    error = ErrorCoral,
    onError = PaperSurface
)

val OndaShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun OndaTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> OndaDarkColorScheme
        else -> OndaLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = OndaTypography,
        shapes = OndaShapes,
        content = content
    )
}
