package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = VaidyaRedPrimary,
    onPrimary = VaidyaRedOnPrimary,
    primaryContainer = VaidyaRedContainer,
    onPrimaryContainer = VaidyaRedOnContainer,
    secondary = VaidyaCrimsonSecondary,
    onSecondary = VaidyaCrimsonOnSecondary,
    secondaryContainer = VaidyaCrimsonContainer,
    onSecondaryContainer = VaidyaCrimsonOnContainer,
    tertiary = VaidyaGoldTertiary,
    onTertiary = VaidyaGoldOnTertiary,
    tertiaryContainer = VaidyaGoldContainer,
    onTertiaryContainer = VaidyaGoldOnContainer,
    background = VaidyaBgWhite,
    onBackground = VaidyaInkText,
    surface = VaidyaSurfaceWhite,
    onSurface = VaidyaInkText,
    surfaceVariant = VaidyaSurfaceVariant,
    onSurfaceVariant = VaidyaMutedText,
    outline = VaidyaOutline,
    error = VaidyaErrorRed,
    errorContainer = VaidyaErrorContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkVaidyaPrimary,
    onPrimary = DarkVaidyaOnPrimary,
    primaryContainer = DarkVaidyaContainer,
    onPrimaryContainer = DarkVaidyaTextPrimary,
    secondary = DarkVaidyaPrimary,
    onSecondary = DarkVaidyaOnPrimary,
    secondaryContainer = DarkVaidyaVariant,
    onSecondaryContainer = DarkVaidyaTextPrimary,
    tertiary = DarkVaidyaGold,
    onTertiary = DarkVaidyaOnPrimary,
    tertiaryContainer = VaidyaGoldOnContainer,
    onTertiaryContainer = VaidyaGoldContainer,
    background = DarkVaidyaBg,
    onBackground = DarkVaidyaTextPrimary,
    surface = DarkVaidyaSurface,
    onSurface = DarkVaidyaTextPrimary,
    surfaceVariant = DarkVaidyaVariant,
    onSurfaceVariant = DarkVaidyaTextSecondary,
    outline = DarkVaidyaOutline,
    error = VaidyaErrorRed,
    errorContainer = VaidyaErrorContainer
)

val VaidyaratnamShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun VaidyaratnamTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = VaidyaratnamTypography,
        shapes = VaidyaratnamShapes,
        content = content
    )
}
