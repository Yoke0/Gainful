package com.yoke.gainful.designsystem.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode

private object NoOpIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = NoOpNode()

    override fun hashCode(): Int = -1

    override fun equals(other: Any?) = other === this
}

private class NoOpNode : Modifier.Node(), DrawModifierNode {
    override fun ContentDrawScope.draw() = drawContent()
}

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
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = GainfulTypography,
        shapes = GainfulShapes,
    ) {
        CompositionLocalProvider(LocalIndication provides NoOpIndication) {
            content()
        }
    }
}
