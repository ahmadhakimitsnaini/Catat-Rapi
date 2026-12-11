package com.example.catatrapi.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class FinanceColors(
    val income: Color,   // hijau positif: pemasukan / untung
    val expense: Color,  // merah negatif: pengeluaran / rugi
    val warning: Color,  // amber: peringatan
)

@Immutable
data class CatatRapiExtendedColors(
    val background: Color,
    val card: Color,
    val elevated: Color,
    val outline: Color,
    val neutral: Color,
    val text: Color,
    val muted: Color,
    val lime: Color,
    val lavender: Color,
    val onAccent: Color,
    val success: Color,
    val successBg: Color,
    val successOnAccent: Color,
    val warning: Color,
    val warningBg: Color,
    val error: Color,
    val errorBg: Color,
    val errorOnAccent: Color,
    val chartViolet: Color,
    val chartGold: Color,
)

private val DarkFinance = FinanceColors(
    income = CatatSuccess,
    expense = CatatError,
    warning = CatatWarning,
)

private val DarkExtendedColors = CatatRapiExtendedColors(
    background = CatatBackground,
    card = CatatCard,
    elevated = CatatElevated,
    outline = CatatOutline,
    neutral = CatatNeutral,
    text = CatatText,
    muted = CatatMuted,
    lime = CatatLime,
    lavender = CatatLavender,
    onAccent = CatatOnAccent,
    success = CatatSuccess,
    successBg = CatatSuccessBg,
    successOnAccent = CatatSuccessOnAccent,
    warning = CatatWarning,
    warningBg = CatatWarningBg,
    error = CatatError,
    errorBg = CatatErrorBg,
    errorOnAccent = CatatErrorOnAccent,
    chartViolet = CatatChartViolet,
    chartGold = CatatChartGold,
)

val LocalFinanceColors = staticCompositionLocalOf { DarkFinance }
val LocalCatatRapiColors = staticCompositionLocalOf { DarkExtendedColors }

val CatatRapiShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

private val CatatRapiDarkColorScheme = darkColorScheme(
    primary = CatatLime,
    onPrimary = CatatOnAccent,
    primaryContainer = CatatLime,
    onPrimaryContainer = CatatOnAccent,
    secondary = CatatLavender,
    onSecondary = CatatOnAccent,
    secondaryContainer = CatatCard,
    onSecondaryContainer = CatatText,
    tertiary = CatatChartGold,
    onTertiary = CatatOnAccent,
    tertiaryContainer = CatatWarningBg,
    onTertiaryContainer = CatatWarning,
    background = CatatBackground,
    onBackground = CatatText,
    surface = CatatCard,
    onSurface = CatatText,
    surfaceVariant = CatatElevated,
    onSurfaceVariant = CatatMuted,
    surfaceContainerLowest = CatatBackground,
    surfaceContainerLow = CatatCard,
    surfaceContainer = CatatCard,
    surfaceContainerHigh = CatatElevated,
    surfaceContainerHighest = CatatOutline,
    outline = CatatOutline,
    outlineVariant = CatatOutline,
    error = CatatError,
    onError = CatatOnAccent,
    errorContainer = CatatErrorBg,
    onErrorContainer = CatatError,
    inverseSurface = CatatText,
    inverseOnSurface = CatatOnAccent,
    inversePrimary = CatatSuccessOnAccent,
    scrim = Color(0xCC000000),
)

/**
 * Tema Dark-Only CatatRapi berbasis Figma Design System (16:5 & 3:34171).
 * Parameter [darkTheme] dipertahankan demi kompatibilitas pemanggil namun selalu merender skema gelap.
 */
@Composable
fun CatatRapiTheme(
    @Suppress("UNUSED_PARAMETER") darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalFinanceColors provides DarkFinance,
        LocalCatatRapiColors provides DarkExtendedColors,
    ) {
        MaterialTheme(
            colorScheme = CatatRapiDarkColorScheme,
            typography = AppTypography,
            shapes = CatatRapiShapes,
            content = content,
        )
    }
}

// Pemakaian di composable: MaterialTheme.finance.income
val MaterialTheme.finance: FinanceColors
    @Composable get() = LocalFinanceColors.current

// Pemakaian di composable: MaterialTheme.catatColors.lime
val MaterialTheme.catatColors: CatatRapiExtendedColors
    @Composable get() = LocalCatatRapiColors.current
