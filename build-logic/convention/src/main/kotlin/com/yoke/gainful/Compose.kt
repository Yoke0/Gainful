package com.yoke.gainful

import org.gradle.api.Project
import org.gradle.api.plugins.ExtensionAware
import org.gradle.kotlin.dsl.configure
import org.jetbrains.compose.ComposeExtension
import org.jetbrains.compose.DependencyCompatibilityExtension

/**
 * Temporary advisory exception for the smoke-tested Compose 1.13.0 / Coil 3.6.3 pair.
 * Coil requests Skiko 0.150.1 while Compose resolves 0.156.1. A single resolved version is
 * not proof of binary compatibility; restore the check whenever either dependency changes.
 */
fun Project.configureComposeDependencyCompatibility() {
    val catalog = libs
    if (
        catalog.findVersion("composeMultiplatform").get().requiredVersion != "1.13.0" ||
        catalog.findVersion("coil").get().requiredVersion != "3.6.3"
    ) {
        return
    }
    extensions.configure<ComposeExtension>("compose") {
        (this as ExtensionAware).extensions.configure<DependencyCompatibilityExtension>("dependencyCompatibility") {
            exclude("org.jetbrains.skiko:skiko")
        }
    }
}
