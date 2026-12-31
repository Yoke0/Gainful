import java.util.Properties

plugins {
    alias(libs.plugins.gainful.kmp.android.library)
}

val localPropertiesFile = rootProject.layout.projectDirectory.file("local.properties")
val localPropertiesPath = localPropertiesFile.asFile.absolutePath
val localProps =
    providers.provider {
        Properties().apply {
            val file = File(localPropertiesPath)
            if (file.exists()) {
                file.inputStream().use { load(it) }
            }
        }
    }
val serverBaseUrlProvider = localProps.map { it.getProperty("SERVER_BASE_URL", "") }
// Optional local.properties overrides; defaults are 10s connect, 30s request and 30s socket.
val httpConnectTimeoutMsProvider =
    localProps.map {
        it.getProperty("HTTP_CONNECT_TIMEOUT_MS", "10000").toLong().also { value ->
            require(value > 0) { "HTTP_CONNECT_TIMEOUT_MS must be positive" }
        }
    }
val httpRequestTimeoutMsProvider =
    localProps.map {
        it.getProperty("HTTP_REQUEST_TIMEOUT_MS", "30000").toLong().also { value ->
            require(value > 0) { "HTTP_REQUEST_TIMEOUT_MS must be positive" }
        }
    }
val httpSocketTimeoutMsProvider =
    localProps.map {
        it.getProperty("HTTP_SOCKET_TIMEOUT_MS", "30000").toLong().also { value ->
            require(value > 0) { "HTTP_SOCKET_TIMEOUT_MS must be positive" }
        }
    }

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
        group = "build"
        description = "Generates BuildConfig.kt with app version"
        versionName.set(providers.gradleProperty("VERSION_NAME"))
        serverBaseUrl.set(serverBaseUrlProvider)
        httpConnectTimeoutMs.set(httpConnectTimeoutMsProvider)
        httpRequestTimeoutMs.set(httpRequestTimeoutMsProvider)
        httpSocketTimeoutMs.set(httpSocketTimeoutMsProvider)
        outputDir.set(layout.buildDirectory.dir("generated/buildconfig"))
    }

kotlin {
    sourceSets {
        commonMain {
            kotlin.srcDir(generateBuildConfig.flatMap { it.outputDir })
        }
    }
}
