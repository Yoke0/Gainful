package com.yoke.gainful.desktop

import org.gradle.api.Project
import org.gradle.api.tasks.Exec
import org.gradle.kotlin.dsl.configureEach
import org.gradle.kotlin.dsl.register

internal fun Project.configureWindowsDesktopPackaging() {
    val projectRef = this
    val windowsSigningCert = providers.environmentVariable("WINDOWS_SIGN_CERT_PATH")
    val windowsSigningPassword = providers.environmentVariable("WINDOWS_SIGN_CERT_PASSWORD")
    val defaultTimestampUrl = "http://timestamp.digicert.com"
    val windowsSigningTimestamp =
        providers
            .environmentVariable("WINDOWS_SIGN_TIMESTAMP_URL")
            .map { it.ifBlank { defaultTimestampUrl } }
            .orElse(defaultTimestampUrl)
    val signtool =
        providers
            .environmentVariable("SIGNTOOL_PATH")
            .map { it.ifBlank { "signtool" } }
            .orElse("signtool")
    val appExe = layout.buildDirectory.file("compose/binaries/main/app/$DESKTOP_APP_NAME/$DESKTOP_APP_NAME.exe")
    val msiFile =
        layout.buildDirectory
            .file("compose/binaries/main/msi/$DESKTOP_APP_NAME-${project.property("VERSION_NAME")}.msi")
    val shortcutLocalizationScript = rootProject.file("scripts/localize-windows-shortcuts.ps1")

    val signWindowsAppImage =
        tasks.register<Exec>("signWindowsAppImage") {
            group = "desktop"
            description = "Signs the Windows application executable"
            dependsOn("createDistributable")
            onlyIf { windowsSigningCert.isPresent }
            doFirst {
                val cert = windowsSigningCert.orNull ?: return@doFirst
                commandLine(
                    listOf(
                        signtool.get(),
                        "sign",
                        "/fd",
                        "SHA256",
                        "/tr",
                        windowsSigningTimestamp.get(),
                        "/td",
                        "SHA256",
                        "/f",
                        cert,
                        "/p",
                        windowsSigningPassword.orNull.orEmpty(),
                        appExe.get().asFile.absolutePath,
                    ),
                )
            }
        }

    tasks.matching { it.name == "packageMsi" }.configureEach {
        dependsOn(signWindowsAppImage)
        // The MSI is post-processed with this script, so script changes must rebuild it.
        inputs.file(shortcutLocalizationScript)
    }

    val localizeWindowsShortcuts =
        tasks.register<Exec>("localizeWindowsShortcuts") {
            group = "desktop"
            description = "Localizes Windows shortcuts in the generated .msi package"
            dependsOn("packageMsi")
            inputs.file(shortcutLocalizationScript)
            workingDir(projectRef.projectDir)
            doFirst {
                commandLine(
                    "powershell",
                    "-NoProfile",
                    "-ExecutionPolicy",
                    "Bypass",
                    "-File",
                    shortcutLocalizationScript.absolutePath,
                    msiFile.get().asFile.absolutePath,
                )
            }
            // The script patches the MSI in place and is idempotent.
            outputs.upToDateWhen { false }
        }

    tasks.matching { it.name == "packageMsi" }.configureEach {
        finalizedBy(localizeWindowsShortcuts)
    }

    tasks.register<Exec>("signWindowsMsi") {
        group = "desktop"
        description = "Signs the generated Windows .msi package"
        dependsOn("packageMsi", localizeWindowsShortcuts)
        onlyIf { windowsSigningCert.isPresent }
        doFirst {
            val cert = windowsSigningCert.orNull ?: return@doFirst
            commandLine(
                listOf(
                    signtool.get(),
                    "sign",
                    "/fd",
                    "SHA256",
                    "/tr",
                    windowsSigningTimestamp.get(),
                    "/td",
                    "SHA256",
                    "/f",
                    cert,
                    "/p",
                    windowsSigningPassword.orNull.orEmpty(),
                    msiFile.get().asFile.absolutePath,
                ),
            )
        }
    }
}
