package com.yoke.gainful.network

import java.util.Locale

internal actual fun platformLanguageTag(): String = Locale.getDefault().language
