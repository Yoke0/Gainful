package com.yoke.gainful.web

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yoke.gainful.App
import com.yoke.gainful.di.initKoin
import kotlinx.browser.document
import org.w3c.dom.HTMLDivElement
import org.w3c.dom.events.Event
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsModule

@OptIn(ExperimentalWasmJsInterop::class)
@JsModule("@js-joda/timezone")
private external object JsJodaTimeZoneModule

private val jsJodaTimeZone = JsJodaTimeZoneModule

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    initKoin()
    val root = document.getElementById("root") as HTMLDivElement
    ComposeViewport(root) {
        val lifecycleOwner = remember { WebLifecycleOwner() }
        DisposableEffect(lifecycleOwner) {
            val listener: (Event) -> Unit = {
                lifecycleOwner.setForeground(isPageVisible())
            }
            document.addEventListener("visibilitychange", listener)
            lifecycleOwner.setForeground(isPageVisible())
            onDispose {
                document.removeEventListener("visibilitychange", listener)
            }
        }
        CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
            App(
                onTitleReady = { title ->
                    document.title = title
                },
            )
        }
    }
}

@OptIn(ExperimentalWasmJsInterop::class)
private fun isPageVisible(): Boolean = js("document.visibilityState === 'visible'")

private class WebLifecycleOwner : LifecycleOwner {
    private val registry = LifecycleRegistry(this)

    override val lifecycle: Lifecycle
        get() = registry

    fun setForeground(foreground: Boolean) {
        registry.currentState = if (foreground) Lifecycle.State.RESUMED else Lifecycle.State.CREATED
    }
}
