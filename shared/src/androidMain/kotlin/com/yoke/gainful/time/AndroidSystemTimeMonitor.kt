package com.yoke.gainful.time

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat

class AndroidSystemTimeMonitor(context: Context) : SystemTimeMonitor() {
    init {
        val appContext = context.applicationContext
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    if (intent?.action == Intent.ACTION_TIMEZONE_CHANGED) {
                        refresh()
                    }
                }
            }
        // ACTION_TIMEZONE_CHANGED is a protected system broadcast; the receiver is exported only
        // for system delivery and filters that single action.
        ContextCompat.registerReceiver(
            appContext,
            receiver,
            IntentFilter(Intent.ACTION_TIMEZONE_CHANGED),
            ContextCompat.RECEIVER_EXPORTED,
        )
    }
}
