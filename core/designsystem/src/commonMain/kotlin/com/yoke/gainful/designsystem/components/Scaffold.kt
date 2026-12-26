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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Default maximum width for page content. */
val PageContentMaxWidth = 960.dp

/** Maximum width for single-column forms. */
val FormContentMaxWidth = 560.dp

/**
 * Common page layout.
 *
 * [appTopBar] and [content] are centered independently. [appTopBar] is capped at
 * [topBarMaxWidth] and [content] at [contentMaxWidth]. Pass `null` for intentional full-bleed
 * content.
 */
@Composable
fun GainfulScaffold(
    modifier: Modifier = Modifier.padding(horizontal = 16.dp),
    contentMaxWidth: Dp? = PageContentMaxWidth,
    topBarMaxWidth: Dp? = PageContentMaxWidth,
    appTopBar: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
    ) {
        Column(modifier = modifier.fillMaxSize()) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(
                    modifier =
                        Modifier
                            .then(
                                if (topBarMaxWidth != null) {
                                    Modifier.widthIn(max = topBarMaxWidth)
                                } else {
                                    Modifier
                                },
                            )
                            .fillMaxWidth(),
                ) {
                    appTopBar()
                }
            }

            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier =
                        Modifier
                            .then(
                                if (contentMaxWidth != null) {
                                    Modifier.widthIn(max = contentMaxWidth)
                                } else {
                                    Modifier
                                },
                            )
                            .fillMaxWidth()
                            .fillMaxHeight(),
                ) {
                    content()
                }
            }
        }
    }
}
