@file:OptIn(ExperimentalForeignApi::class)

package com.yoke.gainful.data.time

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSSystemTimeZoneDidChangeNotification

internal class IosTimeZoneMonitor : TimeZoneMonitor {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val currentTimeZone: Flow<TimeZone> =
        callbackFlow {
            trySend(TimeZoneContext.System.currentTimeZone())

            val observer =
                NSNotificationCenter.defaultCenter.addObserverForName(
                    name = NSSystemTimeZoneDidChangeNotification,
                    `object` = null,
                    queue = NSOperationQueue.mainQueue,
                ) {
                    trySend(TimeZoneContext.System.currentTimeZone())
                }

            trySend(TimeZoneContext.System.currentTimeZone())

            awaitClose {
                NSNotificationCenter.defaultCenter.removeObserver(observer)
            }
        }.shareTimeZoneChanges(scope)
}
