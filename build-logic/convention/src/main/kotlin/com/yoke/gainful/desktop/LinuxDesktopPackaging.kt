package com.yoke.gainful.desktop

import org.gradle.api.Project
import org.gradle.api.tasks.Exec
import org.gradle.kotlin.dsl.configureEach
import org.gradle.kotlin.dsl.register

internal fun Project.configureLinuxDesktopPackaging() {
    val projectRef = this
    val debDir = layout.buildDirectory.dir("compose/binaries/main/deb").get().asFile.absolutePath
    val script = rootProject.file("scripts/localize-deb-desktop.sh").absolutePath
    val localizations = file("src/main/linux/desktop-entry-localizations").absolutePath
    val localizeDebDesktopEntry =
        tasks.register<Exec>("localizeDebDesktopEntry") {
            workingDir(projectRef.projectDir)
            commandLine(
                "bash",
                "-c",
                "set -euo pipefail; " +
                    "deb=\$(find '$debDir' -maxdepth 1 -name '*.deb' -print -quit); " +
                    "test -n \"\$deb\"; " +
                    "bash '$script' \"\$deb\" '$localizations'",
            )
        }
    tasks.matching { it.name == "packageDeb" }.configureEach {
        finalizedBy(localizeDebDesktopEntry)
    }
}
