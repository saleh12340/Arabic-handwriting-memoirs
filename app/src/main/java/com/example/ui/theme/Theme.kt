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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.model.ThemeMode

private val LightColors = lightColorScheme(
    primary = FountainNavy,
    onPrimary = Color.White,
    primaryContainer = FountainNavyContainer,
    onPrimaryContainer = FountainNavy,
    secondary = BurnishedGold,
    onSecondary = Color.White,
    secondaryContainer = BurnishedGoldContainer,
    onSecondaryContainer = Color(0xFF4A2F00),
    tertiary = Color(0xFF2B6E5B),
    onTertiary = Color.White,
    background = ParchmentIvory,
    onBackground = SlateInk,
    surface = CrispPaper,
    onSurface = SlateInk,
    surfaceVariant = WarmLinen,
    onSurfaceVariant = MutedSlate,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = CrispPaper,
    surfaceContainer = WarmLinen,
    surfaceContainerHigh = Color(0xFFEAE2D0),
    outline = SoftStone,
    outlineVariant = Color(0xFFEDE6D5),
    error = CrimsonAlert,
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = LuminousBlue,
    onPrimary = Color(0xFF0A2442),
    primaryContainer = LuminousBlueContainer,
    onPrimaryContainer = Color(0xFFD6E7FC),
    secondary = WarmAmber,
    onSecondary = Color(0xFF2B1D00),
    secondaryContainer = WarmAmberContainer,
    onSecondaryContainer = Color(0xFFFDE3AE),
    tertiary = Color(0xFF6DD5B5),
    onTertiary = Color(0xFF00382B),
    background = InkstoneNight,
    onBackground = PaperCreamText,
    surface = CharcoalDesk,
    onSurface = PaperCreamText,
    surfaceVariant = ElevatedSlate,
    onSurfaceVariant = SilverMist,
    surfaceContainerLowest = Color(0xFF0C0F16),
    surfaceContainerLow = CharcoalDesk,
    surfaceContainer = ElevatedSlate,
    surfaceContainerHigh = Color(0xFF2B3547),
    outline = HairlineSlate,
    outlineVariant = Color(0xFF252D3D),
    error = SoftCoral,
    onError = Color(0xFF4D0008)
)

val InkLiftShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun InkLiftTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    isArabic: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = inkLiftTypography(isArabic = isArabic),
        shapes = InkLiftShapes,
        content = content
    )
}
