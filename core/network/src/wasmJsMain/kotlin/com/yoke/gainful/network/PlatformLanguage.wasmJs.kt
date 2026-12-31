package com.yoke.gainful.network

import kotlinx.browser.window

internal actual fun platformLanguageTag(): String = window.navigator.language
