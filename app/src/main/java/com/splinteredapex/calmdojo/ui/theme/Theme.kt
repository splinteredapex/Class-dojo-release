package com.splinteredapex.calmdojo.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Sage = Color(0xFF5B7F6B)
val SageSoft = Color(0xFFE3ECE6)
val Sky = Color(0xFF6B8CAE)
val Sand = Color(0xFFF7F5F2)
val Ink = Color(0xFF1F2328)
val Muted = Color(0xFF6E7781)

private val Light = lightColorScheme(
    primary = Sage, onPrimary = Color.White,
    primaryContainer = SageSoft, onPrimaryContainer = Color(0xFF1E3528),
    secondary = Sky, onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2EAF3), onSecondaryContainer = Color(0xFF1D3047),
    background = Sand, onBackground = Ink,
    surface = Color.White, onSurface = Ink,
    surfaceVariant = Color(0xFFEFECE8), onSurfaceVariant = Muted,
    surfaceContainer = Color(0xFFF1EEEA),
    surfaceContainerHigh = Color(0xFFECE9E4),
    outline = Color(0xFFD8D4CE), outlineVariant = Color(0xFFE7E3DE),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9CC3AC), onPrimary = Color(0xFF0F2619),
    primaryContainer = Color(0xFF2C4436), onPrimaryContainer = Color(0xFFD3E8DA),
    secondary = Color(0xFFA9C2DD), onSecondary = Color(0xFF13263A),
    secondaryContainer = Color(0xFF2B3E54), onSecondaryContainer = Color(0xFFD8E5F3),
    background = Color(0xFF121416), onBackground = Color(0xFFE6E3DF),
    surface = Color(0xFF1A1D20), onSurface = Color(0xFFE6E3DF),
    surfaceVariant = Color(0xFF24282C), onSurfaceVariant = Color(0xFF9DA5AE),
    surfaceContainer = Color(0xFF1E2124),
    surfaceContainerHigh = Color(0xFF262A2E),
    outline = Color(0xFF3A3F44), outlineVariant = Color(0xFF2E3337),
)

private val base = Typography()
private val Type = base.copy(
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.copy(lineHeight = 24.sp),
    bodyMedium = base.bodyMedium.copy(lineHeight = 21.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
)

@Composable
fun CalmTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = Type, content = content)
}

/** Container/on-container colours for each smart category. */
@Composable
fun categoryColors(c: com.splinteredapex.calmdojo.data.Category): Pair<Color, Color> {
    val cs = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    return when (c) {
        com.splinteredapex.calmdojo.data.Category.CRITICAL ->
            if (dark) Color(0xFF4A2620) to Color(0xFFF5C2B6) else Color(0xFFFBE3DE) to Color(0xFF7A2A1C)
        com.splinteredapex.calmdojo.data.Category.ABOUT -> cs.primaryContainer to cs.onPrimaryContainer
        com.splinteredapex.calmdojo.data.Category.EVENT -> cs.secondaryContainer to cs.onSecondaryContainer
        com.splinteredapex.calmdojo.data.Category.INFO -> cs.surfaceVariant to cs.onSurfaceVariant
    }
}
