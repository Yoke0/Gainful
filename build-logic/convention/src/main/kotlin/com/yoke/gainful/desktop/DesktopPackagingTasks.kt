package com.yoke.gainful.desktop

import org.gradle.api.Project
import org.gradle.internal.os.OperatingSystem

internal fun Project.configureDesktopPackagingTasks() {
    val os = OperatingSystem.current()
    when {
        os.isMacOsX -> configureMacDesktopPackaging()
        os.isWindows -> configureWindowsDesktopPackaging()
        os.isLinux -> configureLinuxDesktopPackaging()
    }
}
