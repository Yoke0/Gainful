package com.yoke.gainful.network

import kotlinx.browser.window

internal actual fun platformUserAgent(): String = window.navigator.userAgent
