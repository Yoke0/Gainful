import com.yoke.gainful.desktop.DESKTOP_MAIN_CLASS
import com.yoke.gainful.desktop.configureDesktopPackagingTasks
import com.yoke.gainful.desktop.configureGainfulDistribution
import com.yoke.gainful.libs
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.getByType
import org.jetbrains.compose.ComposeExtension
import org.jetbrains.compose.desktop.DesktopExtension

class GainfulDesktopApplicationPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("org.jetbrains.kotlin.jvm")
            pluginManager.apply("org.jetbrains.compose")
            pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
            addDesktopDependencies()

            val desktop =
                extensions
                    .getByType(ComposeExtension::class.java)
                    .extensions
                    .getByType(DesktopExtension::class.java)
            val projectRef = this
            desktop.application {
                mainClass = DESKTOP_MAIN_CLASS
                nativeDistributions {
                    configureGainfulDistribution(projectRef)
                }
            }
            configureDesktopPackagingTasks()
        }
    }

    private fun Project.addDesktopDependencies() {
        val catalog = libs
        dependencies {
            add("implementation", project(":shared"))
            add("implementation", project(":core:common"))
            add("implementation", catalog.findLibrary("compose-desktop").get())
            add("implementation", catalog.findLibrary("jbr-api").get())
            add("implementation", catalog.findLibrary("jna").get())
            add("implementation", catalog.findLibrary("kotlinx-coroutines-swing").get())
            add("implementation", catalog.findLibrary("compose-uiToolingPreview").get())
            add("testImplementation", catalog.findLibrary("kotlin-testJunit").get())
        }
    }
}
