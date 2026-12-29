package com.yoke.gainful.designsystem.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

@Composable
@Suppress("UNUSED_PARAMETER")
internal actual fun PlatformDialog(
    onDismissRequest: () -> Unit,
    animateHostTransition: Boolean,
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties =
            DialogProperties(
                dismissOnBackPress = true,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        val view = LocalView.current
        val density = LocalDensity.current
        val imeInsetPx = remember(view) { mutableIntStateOf(0) }

        DisposableEffect(view) {
            val root = view.rootView
            // Compose dialogs are edge-to-edge and do not resize for the IME by themselves.
            // Publish the keyboard inset so dialogs and sheets keep their content above the keyboard.
            ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
                imeInsetPx.intValue = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                insets
            }
            ViewCompat.requestApplyInsets(root)
            onDispose {
                ViewCompat.setOnApplyWindowInsetsListener(root, null)
            }
        }

        val imeInset = with(density) { imeInsetPx.intValue.toDp() }
        CompositionLocalProvider(LocalDialogImeInset provides imeInset) {
            content()
        }
    }
}
