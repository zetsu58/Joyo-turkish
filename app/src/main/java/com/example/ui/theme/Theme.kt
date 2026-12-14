package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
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

private val KarsimaDarkColorScheme = darkColorScheme(
    primary = Color(0xFF8BD1DC),
    onPrimary = Color(0xFF003640),
    primaryContainer = Color(0xFF124E59),
    onPrimaryContainer = Color(0xFFC4F0F5),
    secondary = Color(0xFFFFA58D),
    onSecondary = Color(0xFF5B1607),
    secondaryContainer = Color(0xFF7A2A17),
    onSecondaryContainer = Color(0xFFFFDBD1),
    tertiary = Color(0xFF8BD5A7),
    onTertiary = Color(0xFF00391D),
    tertiaryContainer = Color(0xFF14522F),
    onTertiaryContainer = Color(0xFFA7F2BF),
    background = Color(0xFF101722),
    onBackground = Color(0xFFE6EAF2),
    surface = Color(0xFF17212D),
    onSurface = Color(0xFFE6EAF2),
    surfaceVariant = Color(0xFF293543),
    onSurfaceVariant = Color(0xFFB8C2D1),
    outline = Color(0xFF536273),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

val KarsimaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun KarsimaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) KarsimaDarkColorScheme else KarsimaLightColorScheme,
        typography = KarsimaTypography,
        shapes = KarsimaShapes,
        content = content
    )
}
