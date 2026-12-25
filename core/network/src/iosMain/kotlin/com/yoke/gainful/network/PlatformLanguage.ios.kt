package com.yoke.gainful.network

import platform.Foundation.NSLocale
import platform.Foundation.currentLocale
import platform.Foundation.languageCode

internal actual fun platformLanguageTag(): String = NSLocale.currentLocale.languageCode
