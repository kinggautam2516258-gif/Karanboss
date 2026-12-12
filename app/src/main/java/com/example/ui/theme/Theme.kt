package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val GojoDarkColorScheme = darkColorScheme(
    primary = GojoCyanGlow,
    onPrimary = GojoVoidBlack,
    primaryContainer = GojoDeepAzure,
    onPrimaryContainer = GojoNeonIce,
    secondary = GojoElectricBlue,
    onSecondary = GojoTextPrimary,
    secondaryContainer = GojoSurfaceElevated,
    onSecondaryContainer = GojoCyanSoft,
    tertiary = GojoVerifiedEmerald,
    onTertiary = GojoVoidBlack,
    background = GojoVoidBlack,
    onBackground = GojoTextPrimary,
    surface = GojoObsidian,
    onSurface = GojoTextPrimary,
    surfaceVariant = GojoSurface,
    onSurfaceVariant = GojoTextSecondary,
    outline = GojoBorderBright,
    outlineVariant = GojoBorderSubtle,
    error = GojoCrimsonError,
    onError = GojoTextPrimary,
)

val GojoShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun GojoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = GojoDarkColorScheme,
        typography = GojoTypography,
        shapes = GojoShapes,
        content = content,
    )
}
