plugins {
    alias(libs.plugins.gainful.kmp.android.library)
}

kotlin {
    sourceSets {
        androidMain.dependencies {
            implementation(libs.androidx.core.ktx)
        }
        commonMain.dependencies {
            api(projects.api.rest)
            api(projects.core.model)
            implementation(projects.core.common)
            implementation(projects.core.network)
            implementation(projects.core.ksafe)
            implementation(projects.core.database)
            implementation(projects.core.datastore)
            implementation(projects.core.file)
            implementation(projects.core.proto)
            implementation(libs.datastore.preferences)
            api(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.datetime)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.koin.core)
            implementation(libs.ktor.client.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(projects.core.proto)
            implementation(libs.datastore.preferences)
        }
    }
}
