package com.yoke.gainful.feature.account.components

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.interaction.gainfulSelectable
import com.yoke.gainful.model.LocalAccount
import gainful.core.designsystem.generated.resources.Res
import gainful.core.designsystem.generated.resources.ic_plus
import kotlinx.coroutines.flow.distinctUntilChanged
import org.jetbrains.compose.resources.painterResource
import kotlin.math.abs
import kotlin.math.max

private val AccountTileWidth = 70.dp

/**
 * Swipeable saved-account carousel shown above the login card. The centered page is selected,
 * items shrink continuously with their distance from the center, and settling a swipe commits
 * the centered account.
 */
@Composable
internal fun SavedAccountsRail(
    accounts: List<LocalAccount>,
    selectedUsername: String?,
    newAccountSelected: Boolean,
    newAccountLabel: String,
    contentDescription: String,
    onSelectionChanged: (String?) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    if (accounts.isEmpty()) return

    val selectedIndex =
        selectedUsername
            ?.let { selected ->
                accounts.indexOfFirst { it.username.equals(selected, ignoreCase = true) }
                    .takeIf { it >= 0 }
                    ?.plus(1)
            } ?: 0
    val pagerState =
        rememberPagerState(
            initialPage = selectedIndex.coerceIn(0, accounts.size),
            pageCount = { accounts.size + 1 },
        )
    val currentAccounts by rememberUpdatedState(accounts)
    val currentSelectedUsername by rememberUpdatedState(selectedUsername)
    val currentOnSelectionChanged by rememberUpdatedState(onSelectionChanged)
    var userScrollPending by remember { mutableStateOf(false) }

    LaunchedEffect(selectedUsername, accounts) {
        val target = selectedIndex.coerceIn(0, accounts.size)
        if (target != pagerState.currentPage) {
            pagerState.animateScrollToPage(target)
        }
    }
    LaunchedEffect(pagerState) {
        pagerState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                userScrollPending = true
            }
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (!scrolling && userScrollPending) {
                    userScrollPending = false
                    val page = pagerState.settledPage
                    val username =
                        if (page == 0) {
                            null
                        } else {
                            currentAccounts.getOrNull(page - 1)?.username
                        }
                    if (username != currentSelectedUsername) {
                        currentOnSelectionChanged(username)
                    }
                }
            }
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth().semantics { this.contentDescription = contentDescription },
    ) {
        val sidePadding = ((maxWidth - AccountTileWidth) / 2).coerceAtLeast(0.dp)
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush =
                                Brush.horizontalGradient(
                                    0f to Color.Black,
                                    0.08f to Color.Transparent,
                                    0.92f to Color.Transparent,
                                    1f to Color.Black,
                                ),
                            blendMode = BlendMode.DstOut,
                        )
                    },
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                contentPadding = PaddingValues(horizontal = sidePadding),
                pageSize = PageSize.Fixed(AccountTileWidth),
                pageSpacing = 4.dp,
                verticalAlignment = Alignment.Bottom,
                userScrollEnabled = enabled,
                beyondViewportPageCount = 2,
            ) { page ->
                val account = if (page == 0) null else accounts.getOrNull(page - 1)
                val username = account?.username
                val selected = page == pagerState.currentPage && (page != 0 || newAccountSelected)
                val currentPosition = pagerState.currentPage + pagerState.currentPageOffsetFraction
                AccountRailItem(
                    label = if (page == 0) newAccountLabel else username.orEmpty(),
                    selected = selected,
                    scale = scaleForOffset(page - currentPosition),
                    enabled = enabled,
                    onClick = { onSelectionChanged(if (page == 0) null else username) },
                    avatar = {
                        if (page == 0) {
                            NewAccountAvatar(selected = selected)
                        } else {
                            AccountAvatar(
                                username = username.orEmpty(),
                                avatarUrl = account?.avatarUrl,
                                accountId = account?.id,
                                selected = selected,
                            )
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun AccountRailItem(
    label: String,
    selected: Boolean,
    scale: Float,
    enabled: Boolean,
    onClick: () -> Unit,
    avatar: @Composable () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .width(AccountTileWidth)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }.gainfulSelectable(
                    shape = MaterialTheme.shapes.medium,
                    selected = selected,
                    enabled = enabled,
                    role = Role.RadioButton,
                    onClick = onClick,
                ).padding(bottom = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        avatar()
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun NewAccountAvatar(selected: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier =
            Modifier
                .size(58.dp)
                .drawBehind {
                    val strokeWidth = 1.dp.toPx()
                    drawCircle(
                        color = if (selected) scheme.primary else scheme.outline,
                        radius = (size.minDimension - strokeWidth) / 2f,
                        style =
                            Stroke(
                                width = strokeWidth,
                                cap = StrokeCap.Round,
                                pathEffect =
                                    if (selected) {
                                        null
                                    } else {
                                        PathEffect.dashPathEffect(
                                            floatArrayOf(6.dp.toPx(), 6.dp.toPx()),
                                        )
                                    },
                            ),
                    )
                },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(3.dp)
                        .clip(CircleShape)
                        .background(scheme.primary.copy(alpha = 0.14f)),
            )
        }
        Icon(
            painter = painterResource(Res.drawable.ic_plus),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = if (selected) scheme.primary else scheme.onSurfaceVariant,
        )
    }
}

private fun scaleForOffset(offsetInPages: Float): Float = max(0.68f, 1f - abs(offsetInPages) * 0.12f)
