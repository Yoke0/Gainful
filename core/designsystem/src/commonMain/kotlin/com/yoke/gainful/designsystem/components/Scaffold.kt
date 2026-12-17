package com.yoke.gainful.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Content width for pages on wide layouts. */
val PageContentMaxWidth = 960.dp

/** True on expanded-width layouts; content max widths apply only there. */
val LocalWideLayout = compositionLocalOf { false }

@Composable
fun GainfulScaffold(
    modifier: Modifier = Modifier.padding(horizontal = 16.dp),
    contentMaxWidth: Dp? = null,
    appTopBar: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val effectiveMaxWidth = contentMaxWidth.takeIf { LocalWideLayout.current }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier =
                modifier
                    .then(
                        if (effectiveMaxWidth != null) {
                            Modifier.widthIn(max = effectiveMaxWidth)
                        } else {
                            Modifier
                        },
                    )
                    .fillMaxWidth()
                    .fillMaxHeight(),
        ) {
            appTopBar()

            content()
        }
    }
}
