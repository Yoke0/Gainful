package com.yoke.gainful.ui

import androidx.compose.ui.unit.dp
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.designsystem.components.BottomBarHeight
import com.yoke.gainful.designsystem.components.PageBottomPadding
import kotlin.test.Test
import kotlin.test.assertEquals

class SnackbarInsetTest {
    @Test
    fun imeWinsOverBottomBar() {
        assertEquals(
            expected = 312.dp,
            actual =
                snackbarBottomInset(
                    bottomBarVisible = true,
                    wideLayout = false,
                    imeBottom = 300.dp,
                    navigationBarsBottom = 34.dp,
                ),
        )
    }

    @Test
    fun bottomBarAddsGapAboveTheBar() {
        assertEquals(
            expected = BottomBarHeight + PageBottomPadding + 34.dp,
            actual =
                snackbarBottomInset(
                    bottomBarVisible = true,
                    wideLayout = false,
                    imeBottom = 0.dp,
                    navigationBarsBottom = 34.dp,
                ),
        )
    }

    @Test
    fun wideLayoutUsesWideGap() {
        assertEquals(
            expected = 58.dp,
            actual =
                snackbarBottomInset(
                    bottomBarVisible = false,
                    wideLayout = true,
                    imeBottom = 0.dp,
                    navigationBarsBottom = 34.dp,
                ),
        )
    }

    @Test
    fun compactLayoutUsesPageTail() {
        assertEquals(
            expected = 50.dp,
            actual =
                snackbarBottomInset(
                    bottomBarVisible = false,
                    wideLayout = false,
                    imeBottom = 0.dp,
                    navigationBarsBottom = 34.dp,
                ),
        )
    }

    @Test
    fun errorAndSuccessEventsExposeTheirTone() {
        assertEquals(SnackbarTone.Error, SnackbarEvent.Error(failure = Failure.Transport.Network()).tone)
        assertEquals(SnackbarTone.Success, SnackbarEvent.Success().tone)
    }
}
