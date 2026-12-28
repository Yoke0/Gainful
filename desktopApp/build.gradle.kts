import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(projects.shared)

    implementation(libs.compose.desktop)
    implementation(libs.jna)
    implementation(libs.kotlinx.coroutines.swing)

    implementation(libs.compose.uiToolingPreview)
}

compose.desktop {
    application {
        mainClass = "com.yoke.gainful.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "Gainful"
            packageVersion = property("VERSION_NAME").toString()
            description = "Gainful Desktop Application"
            // Modules trimmed from the jlink runtime that the app needs at runtime:
            // jdk.unsupported keeps KSafe on DataStore instead of its JSON fallback.
            modules("java.instrument", "jdk.unsupported")
            macOS {
                bundleID = "com.yoke.gainful"
                iconFile.set(project.file("src/main/resources/icon.icns"))
                infoPlist {
                    extraKeysRawXml =
                        """
                        <key>CFBundleLocalizations</key>
                        <array>
                            <string>zh-Hans</string>
                            <string>en</string>
                        </array>
                        """.trimIndent()
                }
            }
        }
    }
}
