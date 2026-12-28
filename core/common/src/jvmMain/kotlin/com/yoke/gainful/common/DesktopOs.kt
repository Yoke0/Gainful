package com.yoke.gainful.common

enum class DesktopOs {
    MACOS,
    WINDOWS,
    LINUX,
    OTHER,
    ;

    val isMacOs: Boolean get() = this == MACOS

    val isWindows: Boolean get() = this == WINDOWS

    val isLinux: Boolean get() = this == LINUX

    companion object {
        fun current(): DesktopOs = fromOsName(System.getProperty("os.name"))

        fun fromOsName(osName: String?): DesktopOs {
            val value = osName.orEmpty()
            return when {
                value.startsWith("Mac", ignoreCase = true) ||
                    value.startsWith("Darwin", ignoreCase = true) -> MACOS

                value.startsWith("Windows", ignoreCase = true) -> WINDOWS

                value.contains("Linux", ignoreCase = true) -> LINUX

                else -> OTHER
            }
        }
    }
}
