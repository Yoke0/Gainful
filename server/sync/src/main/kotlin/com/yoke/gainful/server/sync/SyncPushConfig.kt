package com.yoke.gainful.server.sync

import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

data class SyncPushConfig(
    val pingPeriod: Duration = 25.seconds,
    val timeout: Duration = 10.seconds,
    val maxFrameSizeBytes: Long = 4L * 1024,
    val maxConnectionsPerSession: Int = 3,
    val maxConnectionsPerUser: Int = 10,
    val outboundQueueCapacity: Int = 16,
    val heartbeatInterval: Duration = 25.seconds,
    val outboxPollInterval: Duration = 500.milliseconds,
    val outboxBatchSize: Int = 100,
    val outboxRetention: Duration = 7.days,
)
