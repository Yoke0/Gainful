plugins {
    alias(libs.plugins.gainful.feature.library)
}

kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "FeatureSettings"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(projects.api.rest)
            implementation(projects.core.data)
            implementation(projects.core.network)
            implementation(projects.core.datastore)
            implementation(libs.datastore.core)
            implementation(projects.core.sync)
            implementation(projects.core.file)
            implementation(projects.feature.legal)
            implementation(libs.compose.material3.adaptive)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(projects.core.proto)
            implementation(libs.datastore.okio)
            implementation(libs.wire.runtime)
        }
    }
}
