plugins {
    alias(libs.plugins.gainful.kmp.compose.library)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
