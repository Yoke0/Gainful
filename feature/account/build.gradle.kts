plugins {
    alias(libs.plugins.gainful.feature.library)
}

kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "FeatureAccount"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(projects.api.contract)
            implementation(projects.core.data)
            implementation(projects.core.sync)
            implementation(projects.core.file)
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(projects.core.network)
        }
    }
}
