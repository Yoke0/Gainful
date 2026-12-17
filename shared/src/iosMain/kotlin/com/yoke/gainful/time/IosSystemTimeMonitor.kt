@file:OptIn(ExperimentalForeignApi::class)

package com.yoke.gainful.time

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSSystemTimeZoneDidChangeNotification

class IosSystemTimeMonitor : SystemTimeMonitor() {
    init {
        NSNotificationCenter.defaultCenter.addObserverForName(
            name = NSSystemTimeZoneDidChangeNotification,
            `object` = null,
            queue = NSOperationQueue.mainQueue,
        ) {
            refresh()
        }
    }
}
