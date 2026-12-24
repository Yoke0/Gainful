package com.yoke.gainful.widget

import com.yoke.gainful.widget.model.PnlWidgetData

actual suspend fun syncWidgetData(data: PnlWidgetData) {
    // Desktop doesn't have widgets
}

actual suspend fun clearWidgetData() {
    // Desktop doesn't have widgets
}
