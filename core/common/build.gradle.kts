import java.util.Properties

plugins {
    alias(libs.plugins.gainful.kmp.android.library)
}

val versionNameValue = property("VERSION_NAME").toString()

val localProps =
    Properties().apply {
        val file = rootProject.file("local.properties")
        if (file.exists()) {
            file.inputStream().use { load(it) }
        }
    }
val serverBaseUrlValue = localProps.getProperty("SERVER_BASE_URL", "")
// Optional local.properties overrides; defaults are 10s connect, 30s request and 30s socket.
val httpConnectTimeoutMsValue = localProps.getProperty("HTTP_CONNECT_TIMEOUT_MS", "10000").toLong()
val httpRequestTimeoutMsValue = localProps.getProperty("HTTP_REQUEST_TIMEOUT_MS", "30000").toLong()
val httpSocketTimeoutMsValue = localProps.getProperty("HTTP_SOCKET_TIMEOUT_MS", "30000").toLong()

require(httpConnectTimeoutMsValue > 0) { "HTTP_CONNECT_TIMEOUT_MS must be positive" }
require(httpRequestTimeoutMsValue > 0) { "HTTP_REQUEST_TIMEOUT_MS must be positive" }
require(httpSocketTimeoutMsValue > 0) { "HTTP_SOCKET_TIMEOUT_MS must be positive" }

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.datetime)
        }
        jvmMain.dependencies {
            implementation(libs.icu4j)
        }
        wasmJsMain.dependencies {
            implementation(libs.kotlinx.browser)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmTest.dependencies {
            implementation(libs.kotlin.testJunit)
        }
    }
}

abstract class GenerateBuildConfigTask : DefaultTask() {
    @get:Input
    abstract val versionName: Property<String>

    @get:Input
    abstract val serverBaseUrl: Property<String>

    @get:Input
    abstract val httpConnectTimeoutMs: Property<Long>

    @get:Input
    abstract val httpRequestTimeoutMs: Property<Long>

    @get:Input
    abstract val httpSocketTimeoutMs: Property<Long>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val dir = outputDir.get().asFile.resolve("com/yoke/gainful/common")
        dir.mkdirs()
        dir.resolve("BuildConfig.kt").writeText(
            """
            |package com.yoke.gainful.common
            |
            |object BuildConfig {
            |    const val APP_VERSION = "${versionName.get()}"
            |    const val SERVER_BASE_URL = "${serverBaseUrl.get()}"
            |    const val HTTP_CONNECT_TIMEOUT_MS = ${httpConnectTimeoutMs.get()}L
            |    const val HTTP_REQUEST_TIMEOUT_MS = ${httpRequestTimeoutMs.get()}L
            |    const val HTTP_SOCKET_TIMEOUT_MS = ${httpSocketTimeoutMs.get()}L
            |}
            """.trimMargin(),
        )
    }
}

val generateBuildConfig =
    tasks.register<GenerateBuildConfigTask>("generateBuildConfig") {
        description = "Generates BuildConfig.kt with app version"
        versionName.set(versionNameValue)
        serverBaseUrl.set(serverBaseUrlValue)
        httpConnectTimeoutMs.set(httpConnectTimeoutMsValue)
        httpRequestTimeoutMs.set(httpRequestTimeoutMsValue)
        httpSocketTimeoutMs.set(httpSocketTimeoutMsValue)
        outputDir.set(layout.buildDirectory.dir("generated/buildconfig"))
    }

tasks.matching { it.name.startsWith("compileKotlin") }.configureEach {
    dependsOn(generateBuildConfig)
}

kotlin {
    sourceSets {
        commonMain {
            kotlin.srcDir(generateBuildConfig.map { layout.buildDirectory.dir("generated/buildconfig") })
        }
    }
}
