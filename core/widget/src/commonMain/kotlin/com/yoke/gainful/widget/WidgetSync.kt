package com.yoke.gainful.widget

import com.yoke.gainful.widget.model.PnlWidgetData

expect suspend fun syncWidgetData(data: PnlWidgetData)

/** Removes the session snapshot; the widget must not show account data after logout/switch. */
expect suspend fun clearWidgetData()
