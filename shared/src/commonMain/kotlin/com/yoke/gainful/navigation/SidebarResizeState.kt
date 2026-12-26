package com.yoke.gainful.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import com.yoke.gainful.designsystem.components.SidebarCollapsedWidth
import com.yoke.gainful.designsystem.components.SidebarMaxWidth
import com.yoke.gainful.designsystem.components.SidebarMinWidth
import com.yoke.gainful.designsystem.components.SidebarWidth

/**
 * Width and collapsed state for the desktop sidebar.
 *
 * Dragging starts from the currently rendered width, so an in-flight collapse/expand animation
 * does not make the edge jump. Dragging from the collapsed rail follows the pointer until it
 * reaches [SidebarMinWidth]; releasing below that threshold snaps back to the rail width.
 */
internal class SidebarResizeState(
    initialExpandedWidth: Dp = SidebarWidth,
    initialCollapsed: Boolean = false,
) {
    var collapsed by mutableStateOf(initialCollapsed)
        private set

    var expandedWidth by mutableStateOf(initialExpandedWidth.coerceIn(SidebarMinWidth, SidebarMaxWidth))
        private set

    private var dragWidth by mutableStateOf<Dp?>(null)
    private var dragFromCollapsed by mutableStateOf(false)

    val dragging: Boolean
        get() = dragWidth != null

    val targetWidth: Dp
        get() = dragWidth ?: if (collapsed) SidebarCollapsedWidth else expandedWidth

    /** True once the sidebar should render with labels, brand name, and expanded header. */
    val isExpanded: Boolean
        get() =
            !collapsed ||
                (dragging && dragFromCollapsed && targetWidth >= SidebarMinWidth)

    fun startDrag(currentWidth: Dp) {
        if (dragging) return
        dragFromCollapsed = collapsed
        dragWidth =
            currentWidth.coerceIn(
                minimumValue = if (collapsed) SidebarCollapsedWidth else SidebarMinWidth,
                maximumValue = SidebarMaxWidth,
            )
    }

    fun dragBy(delta: Dp) {
        val current = dragWidth ?: return
        val minimum = if (dragFromCollapsed) SidebarCollapsedWidth else SidebarMinWidth
        dragWidth = (current + delta).coerceIn(minimum, SidebarMaxWidth)
    }

    fun endDrag() {
        val width = dragWidth ?: return
        if (dragFromCollapsed) {
            if (width >= SidebarMinWidth) {
                collapsed = false
                expandedWidth = width
            } else {
                collapsed = true
            }
        } else {
            expandedWidth = width.coerceIn(SidebarMinWidth, SidebarMaxWidth)
        }
        dragWidth = null
        dragFromCollapsed = false
    }

    fun cancelDrag() {
        dragWidth = null
        dragFromCollapsed = false
    }

    fun collapse() {
        collapsed = true
    }

    fun expand() {
        collapsed = false
    }
}
