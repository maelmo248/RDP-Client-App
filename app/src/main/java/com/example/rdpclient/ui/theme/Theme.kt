package com.example.rdpclient.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val BrandBlue = Color(0xFF2563EB)
val BrandBlueDark = Color(0xFF1E3A8A)
val BrandTeal = Color(0xFF2DD4BF)

private val LightColors = lightColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6FF),
    onPrimaryContainer = Color(0xFF0B1F5C),
    secondary = Color(0xFF0F9F8F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCDF5EE),
    onSecondaryContainer = Color(0xFF00382F),
    background = Color(0xFFF6F8FC),
    onBackground = Color(0xFF111827),
    surface = Color(0xFFF6F8FC),
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFE6EAF2),
    onSurfaceVariant = Color(0xFF4B5565),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFEFF2F8),
    surfaceContainerHigh = Color(0xFFE9EDF5),
    surfaceContainerHighest = Color(0xFFE2E7F0),
    outline = Color(0xFFB8C0CE),
    outlineVariant = Color(0xFFDDE2EA),
    error = Color(0xFFDC2626),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8AB4FF),
    onPrimary = Color(0xFF0B1F5C),
    primaryContainer = Color(0xFF1E3A8A),
    onPrimaryContainer = Color(0xFFDCE6FF),
    secondary = BrandTeal,
    onSecondary = Color(0xFF00382F),
    secondaryContainer = Color(0xFF0F4F47),
    onSecondaryContainer = Color(0xFFCDF5EE),
    background = Color(0xFF0E1320),
    onBackground = Color(0xFFE5E9F0),
    surface = Color(0xFF0E1320),
    onSurface = Color(0xFFE5E9F0),
    surfaceVariant = Color(0xFF283041),
    onSurfaceVariant = Color(0xFFA9B2C3),
    surfaceContainerLowest = Color(0xFF0A0E18),
    surfaceContainerLow = Color(0xFF151B2A),
    surfaceContainer = Color(0xFF192030),
    surfaceContainerHigh = Color(0xFF1F2737),
    surfaceContainerHighest = Color(0xFF283041),
    outline = Color(0xFF4F5A6E),
    outlineVariant = Color(0xFF2E3647),
    error = Color(0xFFF87171),
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun RdpTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        shapes = AppShapes,
        content = content,
    )
}
