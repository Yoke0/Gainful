package com.yoke.gainful.network

/** Returns the current UI language code (for example `zh` or `en`) for server-localized emails. */
internal expect fun platformLanguageTag(): String
