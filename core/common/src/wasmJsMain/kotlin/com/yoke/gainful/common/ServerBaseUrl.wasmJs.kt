package com.yoke.gainful.common

import kotlinx.browser.window

actual fun serverBaseUrl(): String = window.location.origin
