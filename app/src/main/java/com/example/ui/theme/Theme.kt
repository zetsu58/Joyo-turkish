package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val KarsimaLightColorScheme = lightColorScheme(
    primary = KarsimaTeal,
    onPrimary = KarsimaSurface,
    primaryContainer = KarsimaTealContainer,
    onPrimaryContainer = KarsimaTealDark,
    secondary = KarsimaCoral,
    onSecondary = KarsimaSurface,
    secondaryContainer = KarsimaCoralContainer,
    onSecondaryContainer = KarsimaCoralInk,
    tertiary = KarsimaSuccess,
    onTertiary = KarsimaSurface,
    tertiaryContainer = KarsimaSuccessContainer,
    onTertiaryContainer = KarsimaInk,
    background = KarsimaBackground,
    onBackground = KarsimaInk,
    surface = KarsimaSurface,
    onSurface = KarsimaInk,
    surfaceVariant = KarsimaSurfaceVariant,
    onSurfaceVariant = KarsimaMutedInk,
    outline = KarsimaOutline,
    error = KarsimaError,
    onError = KarsimaSurface,
    errorContainer = KarsimaErrorContainer,
    onErrorContainer = KarsimaError
)

val KarsimaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun KarsimaTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = KarsimaLightColorScheme,
        typography = KarsimaTypography,
        shapes = KarsimaShapes,
        content = content
    )
}
