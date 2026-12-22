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
            api(projects.api.contract)
            implementation(projects.core.data)
            implementation(projects.core.network)
            implementation(projects.core.datastore)
            implementation(projects.core.file)
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor)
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
