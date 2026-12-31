package com.yoke.gainful.designsystem.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalWindowInfo
import com.yoke.gainful.designsystem.interaction.GainfulIndication

private val DarkColorScheme =
    darkColorScheme(
        primary = Gold,
        onPrimary = Midnight950,
        primaryContainer = GoldDim,
        onPrimaryContainer = GoldLight,
        secondary = SlateGray,
        onSecondary = Midnight950,
        secondaryContainer = Midnight850,
        onSecondaryContainer = CloudWhite,
        tertiary = Blue,
        onTertiary = Midnight950,
        tertiaryContainer = Blue.copy(alpha = 0.16f),
        onTertiaryContainer = Blue,
        error = Red,
        onError = Midnight950,
        errorContainer = RedDim,
        onErrorContainer = Red,
        background = Midnight950,
        onBackground = CloudWhite,
        surface = Midnight900,
        surfaceVariant = Midnight850,
        onSurface = CloudWhite,
        onSurfaceVariant = SlateGray,
        outline = Midnight700,
        outlineVariant = Midnight700.copy(alpha = 0.64f),
        surfaceDim = Midnight950,
        surfaceBright = Midnight800,
        surfaceTint = Gold,
        surfaceContainerLowest = Midnight950,
        surfaceContainerLow = Midnight900,
        surfaceContainer = Midnight850,
        surfaceContainerHigh = Midnight800,
        surfaceContainerHighest = Midnight750,
        inverseSurface = CloudWhite,
        inverseOnSurface = Midnight950,
        inversePrimary = GoldLight,
        scrim = Color.Black,
    )

@Composable
fun GainfulTheme(
    content: @Composable () -> Unit,
) {
    val fontFamily = gainfulFontFamily()
    val typography = remember(fontFamily) { gainfulTypography(fontFamily) }
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = typography,
        shapes = GainfulShapes,
    ) {
        val onSurface = MaterialTheme.colorScheme.onSurface
        val primary = MaterialTheme.colorScheme.primary
        val background = MaterialTheme.colorScheme.background
        val showFocusRing = remember { mutableStateOf(false) }
        val windowInfo = LocalWindowInfo.current
        val windowFocused =
            remember(windowInfo) {
                derivedStateOf { windowInfo.isWindowFocused }
            }
        val fallbackIndication =
            remember(onSurface, primary, background, showFocusRing, windowFocused) {
                GainfulIndication(
                    shape = RectangleShape,
                    stateLayerColor = onSurface,
                    focusRingColor = primary,
                    focusRingGapColor = background,
                    showFocusRing = showFocusRing,
                    windowFocused = windowFocused,
                )
            }
        CompositionLocalProvider(LocalIndication provides fallbackIndication) {
            content()
        }
    }
}
