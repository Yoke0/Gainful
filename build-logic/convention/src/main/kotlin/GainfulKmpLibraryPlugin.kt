import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

class GainfulKmpLibraryPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("org.jetbrains.kotlin.multiplatform")
            extensions.configure<KotlinMultiplatformExtension> {
                jvmToolchain(17)
                iosArm64()
                iosSimulatorArm64()
                jvm()
                wasmJs {
                    browser()
                }
            }
            // The shared Web runtime loads js-joda timezone data; Karma tests do not initialize it.
            tasks.matching { it.name == "wasmJsBrowserTest" || it.name == "wasmJsNodeTest" }.configureEach {
                enabled = false
            }
        }
    }
}
