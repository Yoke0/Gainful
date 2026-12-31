package com.yoke.gainful.database

import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.web.WebWorkerSQLiteDriver
import org.w3c.dom.Worker
import kotlin.js.ExperimentalWasmJsInterop

fun getDatabaseBuilder(): RoomDatabase.Builder<GainfulDatabase> =
    Room.databaseBuilder<GainfulDatabase>(
        name = DATABASE_NAME,
    )

internal fun createWebDatabaseDriver(): WebWorkerSQLiteDriver =
    WebWorkerSQLiteDriver(createSqliteWorker())

@OptIn(ExperimentalWasmJsInterop::class)
private fun createSqliteWorker(): Worker =
    js("""new Worker(new URL("gainful-sqlite-worker/worker.js", import.meta.url))""")
