plugins {
    alias(libs.plugins.gainful.kmp.compose.library)
}

dependencies {
    androidRuntimeClasspath(libs.compose.uiTooling)
}

compose.resources {
    publicResClass = true
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.api.rest)
            implementation(projects.core.designsystem)
            implementation(projects.core.common)
            implementation(projects.core.file)
            implementation(projects.core.model)
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor)
            implementation(libs.compose.material3)
            implementation(libs.kotlinx.datetime)
            implementation(libs.compose.uiToolingPreview)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
