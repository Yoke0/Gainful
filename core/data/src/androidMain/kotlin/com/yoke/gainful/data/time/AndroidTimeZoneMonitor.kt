package com.yoke.gainful.data.time

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.yoke.gainful.common.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext

internal class AndroidTimeZoneMonitor(context: Context) : TimeZoneMonitor {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val currentTimeZone: Flow<TimeZone> =
        callbackFlow {
            trySend(TimeZoneContext.System.currentTimeZone())

            val receiver =
                object : BroadcastReceiver() {
                    override fun onReceive(context: Context?, intent: Intent?) {
                        if (intent?.action == Intent.ACTION_TIMEZONE_CHANGED) {
                            trySend(TimeZoneContext.System.currentTimeZone())
                        }
                    }
                }
            val registered =
                runCatching {
                    ContextCompat.registerReceiver(
                        appContext,
                        receiver,
                        IntentFilter(Intent.ACTION_TIMEZONE_CHANGED),
                        ContextCompat.RECEIVER_EXPORTED,
                    )
                }.onFailure {
                    Logger.warn(TAG, "Unable to observe time zone changes: ${it.message}")
                }.isSuccess

            // Registering the receiver can take a few milliseconds; emit again so a change in
            // between the first emission and registration is not missed.
            trySend(TimeZoneContext.System.currentTimeZone())

            awaitClose {
                if (registered) {
                    appContext.unregisterReceiver(receiver)
                }
            }
        }.flowOn(Dispatchers.Default)
            .shareTimeZoneChanges(scope)

    private companion object {
        const val TAG = "AndroidTimeZoneMonitor"
    }
}
