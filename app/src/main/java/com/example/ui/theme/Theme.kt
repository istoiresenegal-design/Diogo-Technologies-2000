package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = CyanPrimaryDark,
    onPrimary = CyanOnPrimaryDark,
    primaryContainer = CyanContainerDark,
    onPrimaryContainer = CyanOnContainerDark,
    secondary = EmeraldDark,
    onSecondary = EmeraldOnDark,
    secondaryContainer = EmeraldContainerDark,
    onSecondaryContainer = EmeraldOnContainerDark,
    tertiary = AmberDark,
    onTertiary = AmberOnDark,
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = AmberOnContainerDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = SlateBackgroundDark,
    onBackground = SlateOnSurfaceDark,
    surface = SlateSurfaceDark,
    onSurface = SlateOnSurfaceDark,
    surfaceVariant = SlateSurfaceVariantDark,
    onSurfaceVariant = SlateOnSurfaceVariantDark,
    surfaceContainerLow = SlateSurfaceContainerLowDark,
    surfaceContainer = SlateSurfaceContainerDark,
    surfaceContainerHigh = SlateSurfaceContainerHighDark,
    outline = SlateOutlineDark,
    outlineVariant = SlateOutlineVariantDark
)

private val LightColorScheme = lightColorScheme(
    primary = CyanPrimaryLight,
    onPrimary = CyanOnPrimaryLight,
    primaryContainer = CyanContainerLight,
    onPrimaryContainer = CyanOnContainerLight,
    secondary = EmeraldLight,
    onSecondary = EmeraldOnLight,
    secondaryContainer = EmeraldContainerLight,
    onSecondaryContainer = EmeraldOnContainerLight,
    tertiary = AmberLight,
    onTertiary = AmberOnLight,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = AmberOnContainerLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = IceBackgroundLight,
    onBackground = IceOnSurfaceLight,
    surface = IceSurfaceLight,
    onSurface = IceOnSurfaceLight,
    surfaceVariant = IceSurfaceVariantLight,
    onSurfaceVariant = IceOnSurfaceVariantLight,
    surfaceContainerLow = IceSurfaceContainerLowLight,
    surfaceContainer = IceSurfaceContainerLight,
    surfaceContainerHigh = IceSurfaceContainerHighLight,
    outline = IceOutlineLight,
    outlineVariant = IceOutlineVariantLight
)

@Immutable
data class StatusColors(
    val online: Color,
    val onlineContainer: Color,
    val pending: Color,
    val pendingContainer: Color,
    val offline: Color,
    val offlineContainer: Color
)

val LocalStatusColors = staticCompositionLocalOf {
    StatusColors(
        online = EmeraldDark,
        onlineContainer = EmeraldContainerDark,
        pending = AmberDark,
        pendingContainer = AmberContainerDark,
        offline = SlateOnSurfaceVariantDark,
        offlineContainer = SlateSurfaceVariantDark
    )
}

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SmsSyncTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    isRtl: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val statusColors = if (darkTheme) {
        StatusColors(
            online = EmeraldDark,
            onlineContainer = EmeraldContainerDark,
            pending = AmberDark,
            pendingContainer = AmberContainerDark,
            offline = SlateOnSurfaceVariantDark,
            offlineContainer = SlateSurfaceVariantDark
        )
    } else {
        StatusColors(
            online = EmeraldLight,
            onlineContainer = EmeraldContainerLight,
            pending = AmberLight,
            pendingContainer = AmberContainerLight,
            offline = IceOnSurfaceVariantLight,
            offlineContainer = IceSurfaceVariantLight
        )
    }
    val direction = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalStatusColors provides statusColors,
        LocalLayoutDirection provides direction
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
