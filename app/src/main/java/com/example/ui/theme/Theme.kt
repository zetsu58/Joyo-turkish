package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppThemeMode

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
    primary = KarsimaDarkTeal,
    onPrimary = KarsimaDarkBackground,
    primaryContainer = KarsimaDarkTealContainer,
    onPrimaryContainer = KarsimaDarkInk,
    secondary = KarsimaDarkCoral,
    onSecondary = KarsimaDarkBackground,
    secondaryContainer = KarsimaDarkCoralContainer,
    onSecondaryContainer = KarsimaDarkInk,
    tertiary = KarsimaDarkSuccess,
    onTertiary = KarsimaDarkBackground,
    tertiaryContainer = KarsimaDarkSuccessContainer,
    onTertiaryContainer = KarsimaDarkInk,
    background = KarsimaDarkBackground,
    onBackground = KarsimaDarkInk,
    surface = KarsimaDarkSurface,
    onSurface = KarsimaDarkInk,
    surfaceVariant = KarsimaDarkSurfaceVariant,
    onSurfaceVariant = KarsimaDarkMutedInk,
    outline = KarsimaDarkOutline,
    error = KarsimaDarkError,
    onError = KarsimaDarkBackground,
    errorContainer = KarsimaDarkErrorContainer,
    onErrorContainer = KarsimaDarkError
)

val KarsimaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KarsimaTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (useDark) KarsimaDarkColorScheme else KarsimaLightColorScheme,
        typography = KarsimaTypography,
        shapes = KarsimaShapes,
        content = content
    )
}
