package com.yoke.gainful.designsystem.components

/**
 * Ensures a sheet's dismissal callback runs at most once for one sheet composition.
 *
 * The close button, scrim, back/escape and programmatic dismissal can all request the same
 * dismissal. The bottom sheet already guards this in [BottomSheetMotion]; the centered sheet uses
 * this holder so a pending delete or confirm action cannot be reported twice.
 */
internal class SheetDismissGuard {
    private var dismissed = false

    fun requestDismiss(
        enabled: Boolean,
        onDismiss: () -> Unit,
    ) {
        if (!enabled || dismissed) return
        dismissed = true
        onDismiss()
    }
}
