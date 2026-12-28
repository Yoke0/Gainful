package com.yoke.gainful.desktop

import org.gradle.api.Project
import org.jetbrains.compose.desktop.application.dsl.JvmApplicationDistributions
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

internal const val DESKTOP_APP_NAME = "Gainful"
internal const val DESKTOP_MAIN_CLASS = "com.yoke.gainful.MainKt"

internal fun JvmApplicationDistributions.configureGainfulDistribution(project: Project) {
    targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
    // The Windows shortcut localization script mirrors packageName and menuGroup.
    packageName = DESKTOP_APP_NAME
    packageVersion = project.property("VERSION_NAME").toString()
    description = "Gainful — personal portfolio tracker"
    vendor = "Yoke"
    copyright = "Copyright © 2026 Yoke"
    // Modules trimmed from the jlink runtime that the app needs at runtime:
    // jdk.unsupported keeps KSafe on DataStore instead of its JSON fallback.
    modules("java.instrument", "jdk.unsupported")
    macOS {
        bundleID = "com.yoke.gainful"
        iconFile.set(project.file("src/main/resources/icon.icns"))
        appCategory = "public.app-category.finance"
        minimumSystemVersion = "13.0"
        setDockNameSameAsPackageName = false
        entitlementsFile.set(project.file("src/main/macos/entitlements.plist"))
        runtimeEntitlementsFile.set(project.file("src/main/macos/entitlements.plist"))
        infoPlist {
            extraKeysRawXml =
                """
                <key>CFBundleDisplayName</key>
                <string>Gainful</string>
                <key>CFBundleLocalizations</key>
                <array>
                    <string>zh-Hans</string>
                    <string>en</string>
                </array>
                """.trimIndent()
        }
    }
    windows {
        iconFile.set(project.file("src/main/resources/icon.ico"))
        // Stable MSI UpgradeCode; changing it breaks in-place upgrades.
        upgradeUuid = "b4128d59-66da-4bdf-a728-b21dc8398a86"
        shortcut = true
        menuGroup = "Gainful"
        // Keep the existing per-machine scope; the installer shows the install-directory chooser
        // and the standard maintenance dialog when the same version is already installed.
        perUserInstall = false
        dirChooser = true
    }
    linux {
        iconFile.set(project.file("src/main/resources/icon.png"))
        packageName = "gainful"
        shortcut = true
        menuGroup = "Finance"
        appCategory = "Office"
        debMaintainer = "Yoke <40597640+Yoke0@users.noreply.github.com>"
    }
}
