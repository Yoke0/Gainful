package com.yoke.gainful.server.app

import com.yoke.gainful.server.infra.config.AppConfig
import com.yoke.gainful.server.infra.email.EmailOutboxWorker
import com.yoke.gainful.server.infra.sync.SyncOutboxPoller
import com.yoke.gainful.server.infra.task.PeriodicTaskRegistry
import io.ktor.server.application.Application
import kotlinx.coroutines.launch
import org.koin.ktor.ext.inject

fun Application.startBackgroundWorkers(appConfig: AppConfig) {
    val emailOutboxWorker by inject<EmailOutboxWorker>()
    launch { emailOutboxWorker.run() }

    if (appConfig.syncPushEnabled) {
        val syncOutboxPoller by inject<SyncOutboxPoller>()
        syncOutboxPoller.initialize()
        launch { syncOutboxPoller.run() }
    }

    val periodicTasks by inject<PeriodicTaskRegistry>()
    periodicTasks.launchAll(this, environment.log)
}
