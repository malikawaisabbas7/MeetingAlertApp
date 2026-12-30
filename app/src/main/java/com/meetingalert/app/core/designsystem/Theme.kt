package com.meetingalert.app.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * "Obsidian & Luminous Iris" — permanent dark theme design tokens.
 * Strict 60% obsidian canvas / 30% elevated surface / 10% iris accent ratio.
 */
object MeetingAlertColors {
    // Official brand accents
    val PrimaryViolet = Color(0xFF8B7CFF)
    val LavenderAccent = Color(0xFFB4A9FF)
    val IrisContainer = Color(0xFF231F42)
    val OnIrisContainer = Color(0xFFEAE6FF)

    // Backward-compatible aliases referenced by existing screens
    val IrisLightMode = PrimaryViolet
    val IrisDarkMode = PrimaryViolet
    val IrisDeep = Color(0xFF6B5CE6)

    // Official obsidian surface hierarchy
    val ObsidianBg = Color(0xFF0B0B10)
    val ObsidianSurface = Color(0xFF14141D)
    val ObsidianSurfaceElevated = Color(0xFF1C1B28)
    val ObsidianSurfaceHighest = Color(0xFF242334)

    // Borders & hairline dividers
    val ObsidianBorder = Color(0xFF272636)
    val ObsidianDivider = Color(0xFF1E1D2B)

    // Official text hierarchy
    val ObsidianTextPrimary = Color(0xFFF5F3FF)
    val ObsidianTextSecondary = Color(0xFFA5A1B5)
    val TextDisabled = Color(0xFF635F73)

    // Semantic status colors (paired with text/icons, never color alone)
    val PriorityCritical = Color(0xFFEF4444)
    val PriorityHigh = Color(0xFFF97316)
    val PriorityMedium = Color(0xFF60A5FA)
    val PriorityLow = Color(0xFF8B879E)

    val SuccessGreen = Color(0xFF10B981)
    val WarningAmber = Color(0xFFF59E0B)
    val InfoBlue = Color(0xFF60A5FA)
    val Scrim = Color(0xB3050508)
}

/**
 * Consistent 4dp-based spacing scale for all Meeting Alert screens.
 */
object MeetingAlertSpacing {
    val Xxs = 4.dp
    val Xs = 8.dp
    val Sm = 12.dp
    val Md = 16.dp
    val Lg = 20.dp
    val Xl = 24.dp
    val Xxl = 32.dp
    val MinTouchTarget = 48.dp
}

private val ObsidianColorScheme = darkColorScheme(
    primary = MeetingAlertColors.PrimaryViolet,
    onPrimary = Color(0xFF0B0B10),
    primaryContainer = MeetingAlertColors.IrisContainer,
    onPrimaryContainer = MeetingAlertColors.OnIrisContainer,
    secondary = MeetingAlertColors.LavenderAccent,
    onSecondary = Color(0xFF0B0B10),
    secondaryContainer = Color(0xFF1E1C33),
    onSecondaryContainer = MeetingAlertColors.OnIrisContainer,
    tertiary = MeetingAlertColors.LavenderAccent,
    onTertiary = Color(0xFF0B0B10),
    background = MeetingAlertColors.ObsidianBg,
    onBackground = MeetingAlertColors.ObsidianTextPrimary,
    surface = MeetingAlertColors.ObsidianSurface,
    onSurface = MeetingAlertColors.ObsidianTextPrimary,
    surfaceVariant = MeetingAlertColors.ObsidianSurfaceElevated,
    onSurfaceVariant = MeetingAlertColors.ObsidianTextSecondary,
    surfaceContainerLowest = MeetingAlertColors.ObsidianBg,
    surfaceContainerLow = MeetingAlertColors.ObsidianSurface,
    surfaceContainer = MeetingAlertColors.ObsidianSurface,
    surfaceContainerHigh = MeetingAlertColors.ObsidianSurfaceElevated,
    surfaceContainerHighest = MeetingAlertColors.ObsidianSurfaceHighest,
    outline = MeetingAlertColors.ObsidianBorder,
    outlineVariant = MeetingAlertColors.ObsidianDivider,
    error = MeetingAlertColors.PriorityCritical,
    onError = Color(0xFFFFFFFF),
    scrim = MeetingAlertColors.Scrim
)

private val MeetingAlertTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineSmall = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 13.5.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum"
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum"
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.4.sp
    )
)

val MeetingAlertShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

/**
 * Permanent dark theme wrapper — ignores system light/dark mode and any legacy stored preference.
 */
@Composable
fun MeetingAlertTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ObsidianColorScheme,
        typography = MeetingAlertTypography,
        shapes = MeetingAlertShapes,
        content = content
    )
}
