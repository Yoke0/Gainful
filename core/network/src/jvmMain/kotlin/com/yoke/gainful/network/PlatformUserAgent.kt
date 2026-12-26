package com.yoke.gainful.network

internal actual fun platformUserAgent(): String =
    desktopUserAgent(
        userName = System.getProperty("user.name"),
        osName = System.getProperty("os.name"),
        arch = System.getProperty("os.arch"),
    )

internal fun desktopUserAgent(
    userName: String?,
    osName: String?,
    arch: String?,
): String {
    // OkHttp rejects non-ASCII and control characters in header values.
    val user =
        userName
            ?.trim()
            ?.takeIf { name -> name.isNotEmpty() && name.all { it.code in 0x20..0x7e } }
            ?: "Desktop"
    val os = osName ?: "Unknown"
    val architecture = arch ?: ""
    return "$user ($os $architecture)"
}
