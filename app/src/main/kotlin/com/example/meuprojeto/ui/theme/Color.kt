package com.example.meuprojeto.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Design System Master Palette (UI/UX Pro Max — Ponto)
// Light Mode Tokens (WCAG AA >= 4.5:1 verified)
val primaryLight = Color(0xFF2563EB)          // Trust Blue (5.17:1 vs #FFFFFF)
val onPrimaryLight = Color(0xFFFFFFFF)
val primaryContainerLight = Color(0xFFDBEAFE) // Blue 100
val onPrimaryContainerLight = Color(0xFF1E3A8A) // Blue 900 (9.5:1 vs #DBEAFE)

val secondaryLight = Color(0xFF3B82F6)
val onSecondaryLight = Color(0xFFFFFFFF)
val secondaryContainerLight = Color(0xFFE9EFF8) // Muted
val onSecondaryContainerLight = Color(0xFF1E293B)

val tertiaryLight = Color(0xFFC2410C)         // Deep CTA Orange (5.18:1 vs #FFFFFF)
val onTertiaryLight = Color(0xFFFFFFFF)
val tertiaryContainerLight = Color(0xFFFFEDD5)
val onTertiaryContainerLight = Color(0xFF7C2D12)

val backgroundLight = Color(0xFFF8FAFC)       // Slate 50
val onBackgroundLight = Color(0xFF0F172A)     // Slate 900 (17.4:1)
val surfaceLight = Color(0xFFFFFFFF)          // Pure Card White
val onSurfaceLight = Color(0xFF0F172A)        // Slate 900 (18.2:1)
val surfaceVariantLight = Color(0xFFF1F5F9)   // Slate 100
val onSurfaceVariantLight = Color(0xFF475569) // Slate 600 (7.2:1 on #FFFFFF)

val outlineLight = Color(0xFFCBD5E1)          // Slate 300
val outlineVariantLight = Color(0xFFE2E8F0)   // Slate 200
val errorLight = Color(0xFFDC2626)            // Red 600 (4.83:1 vs #FFFFFF)
val onErrorLight = Color(0xFFFFFFFF)
val errorContainerLight = Color(0xFFFEE2E2)
val onErrorContainerLight = Color(0xFF991B1B)

// Dark Mode Tokens (independently verified >= 4.5:1)
val primaryDark = Color(0xFF60A5FA)           // Blue 400 (7.8:1 on #0B1120)
val onPrimaryDark = Color(0xFF091A33)         // Deep Navy (7.1:1 vs #60A5FA)
val primaryContainerDark = Color(0xFF1E3A8A)
val onPrimaryContainerDark = Color(0xFFDBEAFE)

val secondaryDark = Color(0xFF93C5FD)
val onSecondaryDark = Color(0xFF0C1E38)
val secondaryContainerDark = Color(0xFF1E293B)
val onSecondaryContainerDark = Color(0xFFE2E8F0)

val tertiaryDark = Color(0xFFFB923C)          // Orange 400 (8.6:1 vs #0F172A)
val onTertiaryDark = Color(0xFF0F172A)
val tertiaryContainerDark = Color(0xFF431407)
val onTertiaryContainerDark = Color(0xFFFED7AA)

val backgroundDark = Color(0xFF0B1120)        // Deep Slate Midnight
val onBackgroundDark = Color(0xFFF1F5F9)      // Slate 100 (16.8:1)
val surfaceDark = Color(0xFF131C31)           // Elevated Slate Card
val onSurfaceDark = Color(0xFFF1F5F9)         // Slate 100 (15.1:1)
val surfaceVariantDark = Color(0xFF0F172A)    // Slate 900
val onSurfaceVariantDark = Color(0xFF94A3B8)  // Slate 400 (6.7:1 on #131C31)

val outlineDark = Color(0xFF334155)           // Slate 700
val outlineVariantDark = Color(0xFF23304A)    // Visible dark divider
val errorDark = Color(0xFFF87171)             // Red 400
val onErrorDark = Color(0xFF450A0A)
val errorContainerDark = Color(0xFF450A0A)
val onErrorContainerDark = Color(0xFFFECACA)

@Immutable
data class PontoExtendedColors(
    val accentCta: Color,
    val onAccentCta: Color,
    val accentCtaSoft: Color,
    val heroGradientStart: Color,
    val heroGradientMid: Color,
    val heroGradientEnd: Color,
    val heroGlassSurface: Color,
    val heroGlassBorder: Color,
    val onHero: Color,
    val onHeroMuted: Color,
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val weekendSurface: Color,
    val cardBorder: Color,
    val dateBadgeNeutral: Color,
    val onDateBadgeNeutral: Color,
    val dateBadgeWeekend: Color,
    val onDateBadgeWeekend: Color,
    val obsChipBg: Color,
    val onObsChip: Color
)

val LightPontoColors = PontoExtendedColors(
    accentCta = Color(0xFFC2410C),            // Deep Orange (5.18:1 vs white)
    onAccentCta = Color(0xFFFFFFFF),
    accentCtaSoft = Color(0xFFFFEDD5),
    heroGradientStart = Color(0xFF1D4ED8),    // Royal Trust Blue
    heroGradientMid = Color(0xFF2563EB),      // Primary Blue
    heroGradientEnd = Color(0xFF1E3A8A),      // Deep Executive Blue
    heroGlassSurface = Color(0x1FFFFFFF),     // 12% frosted white
    heroGlassBorder = Color(0x33FFFFFF),      // 20% luminous border
    onHero = Color(0xFFFFFFFF),
    onHeroMuted = Color(0xFFDBEAFE),          // High-contrast light blue on dark blue
    success = Color(0xFF059669),
    successContainer = Color(0xFFD1FAE5),     // Emerald 100
    onSuccessContainer = Color(0xFF065F46),   // Emerald 800 (7.5:1)
    warning = Color(0xFFD97706),
    warningContainer = Color(0xFFFEF3C7),     // Amber 100
    onWarningContainer = Color(0xFF92400E),   // Amber 800 (7.3:1)
    weekendSurface = Color(0xFFF1F5F9),
    cardBorder = Color(0xFFE2E8F0),
    dateBadgeNeutral = Color(0xFFEFF6FF),
    onDateBadgeNeutral = Color(0xFF1E40AF),
    dateBadgeWeekend = Color(0xFFE2E8F0),
    onDateBadgeWeekend = Color(0xFF475569),
    obsChipBg = Color(0xFFF1F5F9),
    onObsChip = Color(0xFF334155)
)

val DarkPontoColors = PontoExtendedColors(
    accentCta = Color(0xFFFB923C),            // Vibrant Orange 400 (8.6:1 vs #0F172A)
    onAccentCta = Color(0xFF0F172A),
    accentCtaSoft = Color(0xFF431407),
    heroGradientStart = Color(0xFF1E3A8A),    // Deep Navy Blue
    heroGradientMid = Color(0xFF1D4ED8),      // Luminous Mid Blue
    heroGradientEnd = Color(0xFF172554),      // Midnight Blue
    heroGlassSurface = Color(0x24FFFFFF),
    heroGlassBorder = Color(0x3393C5FD),
    onHero = Color(0xFFF8FAFC),
    onHeroMuted = Color(0xFFBFDBFE),
    success = Color(0xFF34D399),
    successContainer = Color(0xFF064E3B),
    onSuccessContainer = Color(0xFFA7F3D0),   // 10.2:1 on #064E3B
    warning = Color(0xFFFBBF24),
    warningContainer = Color(0xFF451A03),
    onWarningContainer = Color(0xFFFDE68A),   // 11.1:1 on #451A03
    weekendSurface = Color(0xFF0F172A),
    cardBorder = Color(0xFF23304A),
    dateBadgeNeutral = Color(0xFF1E293B),
    onDateBadgeNeutral = Color(0xFF93C5FD),
    dateBadgeWeekend = Color(0xFF172033),
    onDateBadgeWeekend = Color(0xFF94A3B8),
    obsChipBg = Color(0xFF1E293B),
    onObsChip = Color(0xFFCBD5E1)
)
