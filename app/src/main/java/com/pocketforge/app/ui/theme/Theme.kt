package com.pocketforge.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.pocketforge.app.data.local.ThemePreference

@Immutable
data class ForgeExtendedColors(
    val isDark: Boolean,
    val codeBackground: Color,
    val codeElevated: Color,
    val gutterBackground: Color,
    val subtleBorder: Color,
    val additionBg: Color,
    val additionBadge: Color,
    val deletionBg: Color,
    val deletionBadge: Color,
    val hunkBg: Color,
    val hunkText: Color,
    val warningBg: Color,
    val warningText: Color,
    val successText: Color
)

val DarkForgeColors = ForgeExtendedColors(
    isDark = true,
    codeBackground = Color(0xFF0A0E14),
    codeElevated = Color(0xFF151B23),
    gutterBackground = Color(0xFF11161E),
    subtleBorder = Color(0xFF263040),
    additionBg = Color(0x282EA043),
    additionBadge = Color(0xFF3FB950),
    deletionBg = Color(0x2BF85149),
    deletionBadge = Color(0xFFFF7B72),
    hunkBg = Color(0x26388BFD),
    hunkText = Color(0xFF79C0FF),
    warningBg = Color(0x2BF59E0B),
    warningText = Color(0xFFFBBF24),
    successText = Color(0xFF34D399)
)

val LightForgeColors = ForgeExtendedColors(
    isDark = false,
    codeBackground = Color(0xFFF6F8FA),
    codeElevated = Color(0xFFFFFFFF),
    gutterBackground = Color(0xFFECEFF4),
    subtleBorder = Color(0xFFD0D7DE),
    additionBg = Color(0x262DA44E),
    additionBadge = Color(0xFF1A7F37),
    deletionBg = Color(0x26CF222E),
    deletionBadge = Color(0xFFCF222E),
    hunkBg = Color(0x1E0969DA),
    hunkText = Color(0xFF0969DA),
    warningBg = Color(0x26D97706),
    warningText = Color(0xFFB45309),
    successText = Color(0xFF059669)
)

val LocalForgeColors = staticCompositionLocalOf { DarkForgeColors }

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF062030),
    primaryContainer = Color(0xFF0F354C),
    onPrimaryContainer = Color(0xFFC8ECFF),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF05291C),
    secondaryContainer = Color(0xFF0D3D2B),
    onSecondaryContainer = Color(0xFFBDF7DF),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF2F1D00),
    tertiaryContainer = Color(0xFF473005),
    onTertiaryContainer = Color(0xFFFFE3A3),
    background = Color(0xFF0D1117),
    onBackground = Color(0xFFE6EDF3),
    surface = Color(0xFF131922),
    onSurface = Color(0xFFE6EDF3),
    surfaceVariant = Color(0xFF1C2430),
    onSurfaceVariant = Color(0xFF9BA7B4),
    outline = Color(0xFF2D3748),
    error = Color(0xFFFB7185),
    onError = Color(0xFF3B0814),
    errorContainer = Color(0xFF4C111E),
    onErrorContainer = Color(0xFFFFD5DC)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF082F49),
    secondary = Color(0xFF059669),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF064E3B),
    tertiary = Color(0xFFD97706),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF78350F),
    background = Color(0xFFF5F7FA),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE8EEF5),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = Color(0xFFE11D48),
    onError = Color.White,
    errorContainer = Color(0xFFFFE4E6),
    onErrorContainer = Color(0xFF881337)
)

private val ForgeTypography = Typography(
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        lineHeight = 15.sp
    )
)

@Composable
fun PocketForgeTheme(
    themePreference: ThemePreference = ThemePreference.DARK,
    content: @Composable () -> Unit
) {
    val isDark = when (themePreference) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (isDark) DarkColorScheme else LightColorScheme
    val forgeColors = if (isDark) DarkForgeColors else LightForgeColors

    CompositionLocalProvider(LocalForgeColors provides forgeColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ForgeTypography,
            content = content
        )
    }
}
