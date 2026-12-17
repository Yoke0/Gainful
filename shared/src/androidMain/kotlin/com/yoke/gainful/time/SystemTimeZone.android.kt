package com.yoke.gainful.time

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.datetime.TimeZone

@Composable
internal actual fun rememberSystemTimeZone(): State<TimeZone> {
    val context = LocalContext.current.applicationContext
    val timeZone = remember { mutableStateOf(TimeZone.currentSystemDefault()) }
    DisposableEffect(context) {
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    if (intent?.action == Intent.ACTION_TIMEZONE_CHANGED) {
                        timeZone.value = TimeZone.currentSystemDefault()
                    }
                }
            }
        val filter = IntentFilter(Intent.ACTION_TIMEZONE_CHANGED)
        // ACTION_TIMEZONE_CHANGED is a protected system broadcast; the receiver is exported only
        // for system delivery and filters that single action.
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED,
        )
        onDispose {
            context.unregisterReceiver(receiver)
        }
    }
    return timeZone
}
