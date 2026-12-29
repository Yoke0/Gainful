plugins {
    alias(libs.plugins.gainful.kmp.library)
    alias(libs.plugins.wire)
}

wire {
    kotlin {}
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(libs.wire.runtime)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
