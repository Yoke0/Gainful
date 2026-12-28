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
    val appExe =
        layout.buildDirectory
            .file("compose/binaries/main/app/$DESKTOP_APP_NAME/$DESKTOP_APP_NAME.exe")
            .get()
            .asFile
    val msiFile =
        layout.buildDirectory
            .file("compose/binaries/main/msi/$DESKTOP_APP_NAME-${project.property("VERSION_NAME")}.msi")
            .get()
            .asFile

    val signWindowsAppImage =
        tasks.register<Exec>("signWindowsAppImage") {
            dependsOn("createDistributable")
            onlyIf { windowsSigningCert.isPresent }
            val cert = windowsSigningCert.orNull
            if (cert != null) {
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
                        appExe.absolutePath,
                    ),
                )
            }
        }

    tasks.matching { it.name == "packageMsi" }.configureEach {
        dependsOn(signWindowsAppImage)
    }

    tasks.register<Exec>("signWindowsMsi") {
        dependsOn("packageMsi")
        onlyIf { windowsSigningCert.isPresent }
        val cert = windowsSigningCert.orNull
        if (cert != null) {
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
                    msiFile.absolutePath,
                ),
            )
        }
    }
}
