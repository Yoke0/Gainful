package com.yoke.gainful.desktop

import org.gradle.api.Project
import org.gradle.api.tasks.Exec
import org.gradle.kotlin.dsl.configureEach
import org.gradle.kotlin.dsl.register

internal fun Project.configureLinuxDesktopPackaging() {
    val projectRef = this
    val debDir = layout.buildDirectory.dir("compose/binaries/main/deb")
    val script = rootProject.file("scripts/localize-deb-desktop.sh").absolutePath
    val localizations = file("src/main/linux/desktop-entry-localizations").absolutePath
    val localizeDebDesktopEntry =
        tasks.register<Exec>("localizeDebDesktopEntry") {
            group = "desktop"
            description = "Localizes the Linux desktop entry in the generated .deb package"
            workingDir(projectRef.projectDir)
            doFirst {
                commandLine(
                    "bash",
                    "-c",
                    "set -euo pipefail; " +
                        "deb=\$(find '${debDir.get().asFile.absolutePath}' -maxdepth 1 -name '*.deb' -print -quit); " +
                        "test -n \"\$deb\"; " +
                        "bash '$script' \"\$deb\" '$localizations'",
                )
            }
        }
    tasks.matching { it.name == "packageDeb" }.configureEach {
        finalizedBy(localizeDebDesktopEntry)
    }
}
