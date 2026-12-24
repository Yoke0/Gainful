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
            implementation(projects.core.file)
            implementation(projects.core.timeago)
            implementation(libs.compose.material3.adaptive)
            implementation(libs.compose.uiBackhandler)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
