package com.yoke.gainful.api.push.v1

object PushProtocol {
    const val SUBPROTOCOL = "gainful.push.v1"
    const val EVENTS_PATH = "/api/sync/events"
    const val VERSION = 1
    const val SOURCE = "gainful/server"

    const val HEARTBEAT_INTERVAL_MS = 25_000L
    const val HEARTBEAT_PROBE_TIMEOUT_MS = 5_000L
    const val HEARTBEAT_TIMEOUT_FACTOR = 3L
}

object PushEventTypes {
    const val TRANSACTION_CHANGED = "gainful.transaction.changed.v1"
    const val WATCHLIST_CHANGED = "gainful.watchlist.changed.v1"
    const val PROFILE_CHANGED = "gainful.profile.changed.v1"
    const val SESSION_REVOKED = "gainful.session.revoked.v1"
    const val FORCE_RESYNC = "gainful.sync.force_resync.v1"
    const val HEARTBEAT = "gainful.sync.heartbeat.v1"
}

object PushCloseCodes {
    const val NORMAL = 1000
    const val SERVER_SHUTDOWN = 1001
    const val OVERLOADED = 1013
    const val SESSION_INVALID = 4401
}
