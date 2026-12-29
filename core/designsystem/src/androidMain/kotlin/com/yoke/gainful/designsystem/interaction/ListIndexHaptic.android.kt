package com.yoke.gainful.designsystem.interaction

import android.os.Build
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

internal actual fun listIndexHapticType(): HapticFeedbackType =
    when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> HapticFeedbackType.SegmentTick
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 -> HapticFeedbackType.TextHandleMove
        else -> HapticFeedbackType.VirtualKey
    }
