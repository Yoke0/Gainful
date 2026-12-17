@file:OptIn(ExperimentalForeignApi::class)

package com.yoke.gainful.time

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.datetime.TimeZone
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSSystemTimeZoneDidChangeNotification

@Composable
internal actual fun rememberSystemTimeZone(): State<TimeZone> {
    val timeZone = remember { mutableStateOf(TimeZone.currentSystemDefault()) }
    DisposableEffect(Unit) {
        val observer =
            NSNotificationCenter.defaultCenter.addObserverForName(
                name = NSSystemTimeZoneDidChangeNotification,
                `object` = null,
                queue = NSOperationQueue.mainQueue,
            ) {
                timeZone.value = TimeZone.currentSystemDefault()
            }
        onDispose {
            NSNotificationCenter.defaultCenter.removeObserver(observer)
        }
    }
    return timeZone
}
