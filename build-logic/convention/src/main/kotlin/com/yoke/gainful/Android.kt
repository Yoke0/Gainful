package com.yoke.gainful

import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.gradle.api.Project

private const val GAINFUL_BASE_NAMESPACE = "com.yoke.gainful"

internal fun configureAndroid(
    project: Project,
    extension: KotlinMultiplatformAndroidLibraryTarget,
) {
    val catalog = project.libs
    with(extension) {
        compileSdk {
            version =
                release(catalog.findVersion("android-compileSdk").get().requiredVersion.toInt()) {
                    minorApiLevel = catalog.findVersion("android-compileSdkMinor").get().requiredVersion.toInt()
                }
        }
        minSdk = catalog.findVersion("android-minSdk").get().requiredVersion.toInt()
        namespace = project.gainfulNamespace()
        // Run commonTest sources on the Android host JVM as well. Without this, AGP warns that
        // commonTest is ignored for the Android target.
        withHostTest {}
        androidResources {
            enable = true
        }
    }
}

private fun Project.gainfulNamespace(): String {
    val qualifiedPath =
        path
            .trimStart(':')
            .split(':')
            .joinToString(".")
    return "$GAINFUL_BASE_NAMESPACE.$qualifiedPath"
}
