package com.yoke.gainful.desktop

import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.tasks.Copy
import org.gradle.api.tasks.Exec
import org.gradle.kotlin.dsl.configureEach
import org.gradle.kotlin.dsl.register

internal fun Project.configureMacDesktopPackaging() {
    val projectRef = this
    val copyMacLocalizations =
        tasks.register<Copy>("copyMacLocalizations") {
            group = "desktop"
            description = "Copies macOS localizations into the application bundle"
            dependsOn("createDistributable")
            from(projectRef.file("src/main/macos/Resources"))
            into(
                projectRef.layout.buildDirectory.dir(
                    "compose/binaries/main/app/$DESKTOP_APP_NAME.app/Contents/Resources",
                ),
            )
        }

    val macSign =
        providers.gradleProperty("compose.desktop.mac.sign").map { it.toBoolean() }.orElse(false)
    val macSigningIdentity = providers.gradleProperty("compose.desktop.mac.signing.identity")
    val macSigningKeychain = providers.gradleProperty("compose.desktop.mac.signing.keychain")
    val macEntitlements = file("src/main/macos/entitlements.plist")
    val macAppDir = layout.buildDirectory.dir("compose/binaries/main/app/$DESKTOP_APP_NAME.app")

    val resignMacApp =
        tasks.register<Exec>("resignMacApp") {
            group = "desktop"
            description = "Re-signs the macOS application bundle"
            dependsOn(copyMacLocalizations)
            doFirst {
                val command = mutableListOf("codesign", "--force", "--sign")
                if (macSign.get()) {
                    val identity =
                        macSigningIdentity.orNull
                            ?: throw GradleException(
                                "compose.desktop.mac.signing.identity is required when compose.desktop.mac.sign is true",
                            )
                    command += identity
                    command +=
                        listOf(
                            "--options",
                            "runtime",
                            "--timestamp",
                            "--entitlements",
                            macEntitlements.absolutePath,
                        )
                    val keychain = macSigningKeychain.orNull
                    if (keychain != null) {
                        command += listOf("--keychain", keychain)
                    }
                } else {
                    command += "-"
                }
                command += macAppDir.get().asFile.absolutePath
                commandLine(command)
            }
        }

    tasks.matching { it.name == "packageDmg" }.configureEach {
        dependsOn(resignMacApp)
    }
}
