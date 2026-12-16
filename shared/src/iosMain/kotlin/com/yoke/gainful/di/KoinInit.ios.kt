package com.yoke.gainful.di

import org.koin.core.context.startKoin

private var koinStarted = false

actual fun initKoin() {
    if (koinStarted) return
    koinStarted = true
    startKoin { modules(allModules()) }
}
