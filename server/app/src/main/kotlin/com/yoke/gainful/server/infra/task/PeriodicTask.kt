package com.yoke.gainful.server.infra.task

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.slf4j.Logger
import kotlin.time.Duration

data class PeriodicTask(
    val name: String,
    val interval: Duration,
    val initialDelay: Duration = interval,
    val action: suspend () -> Unit,
)

class PeriodicTaskRegistry(tasks: List<PeriodicTask>) {
    private val tasks = tasks.toList()

    init {
        require(this.tasks.all { it.name.isNotBlank() }) { "Periodic task names must not be blank" }
        require(this.tasks.map { it.name }.distinct().size == this.tasks.size) {
            "Periodic task names must be unique"
        }
        require(this.tasks.all { it.interval > Duration.ZERO }) {
            "Periodic task intervals must be positive"
        }
        require(this.tasks.all { it.initialDelay >= Duration.ZERO }) {
            "Periodic task initial delays must not be negative"
        }
    }

    fun launchAll(
        scope: CoroutineScope,
        logger: Logger,
    ): List<Job> =
        tasks.map { task ->
            scope.launchPeriodicTask(
                name = task.name,
                interval = task.interval,
                logger = logger,
                initialDelay = task.initialDelay,
                task = task.action,
            )
        }
}

fun CoroutineScope.launchPeriodicTask(
    name: String,
    interval: Duration,
    logger: Logger,
    initialDelay: Duration = interval,
    task: suspend () -> Unit,
): Job {
    require(interval > Duration.ZERO) { "Periodic task '$name' interval must be positive" }
    require(initialDelay >= Duration.ZERO) { "Periodic task '$name' initial delay must not be negative" }
    return launch {
        delay(initialDelay)
        while (isActive) {
            try {
                task()
            } catch (cause: CancellationException) {
                throw cause
            } catch (cause: Exception) {
                logger.warn("Periodic task '{}' failed", name, cause)
            }
            delay(interval)
        }
    }
}
