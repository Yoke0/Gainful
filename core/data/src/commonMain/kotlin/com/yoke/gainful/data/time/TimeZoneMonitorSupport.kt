package com.yoke.gainful.data.time

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.shareIn
import kotlinx.datetime.TimeZone

internal fun Flow<TimeZone>.shareTimeZoneChanges(scope: CoroutineScope): Flow<TimeZone> =
    distinctUntilChanged()
        .conflate()
        .shareIn(scope, SharingStarted.WhileSubscribed(5_000), replay = 1)
