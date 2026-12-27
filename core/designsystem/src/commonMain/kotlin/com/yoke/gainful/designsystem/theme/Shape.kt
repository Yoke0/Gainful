package com.yoke.gainful.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

private val ExtraLargeCorner = 28.dp

/** Top-rounded shape for edge-to-edge bottom sheets; bottom corners stay flush with the window. */
internal val GainfulSheetShape =
    RoundedCornerShape(
        topStart = ExtraLargeCorner,
        topEnd = ExtraLargeCorner,
    )

/** Start-rounded shape for end-anchored modal side sheets. */
internal val GainfulSideSheetShape =
    RoundedCornerShape(
        topStart = ExtraLargeCorner,
        bottomStart = ExtraLargeCorner,
    )

internal val GainfulShapes =
    Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(12.dp),
        large = RoundedCornerShape(16.dp),
        extraLarge = RoundedCornerShape(ExtraLargeCorner),
    )
