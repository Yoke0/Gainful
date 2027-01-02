import org.gradle.api.attributes.Category
import org.gradle.api.attributes.Usage
import org.gradle.api.file.DuplicatesStrategy

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.exposed)
    alias(libs.plugins.flyway)
    alias(libs.plugins.shadow)
    application
}

val flywayRuntime =
    configurations.create("flywayRuntime") {
        attributes {
            attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage::class.java, Usage.JAVA_RUNTIME))
            attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category::class.java, Category.LIBRARY))
        }
    }
val flywayMigrationClasspath =
    configurations.create("flywayMigrationClasspath") {
        attributes {
            attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage::class.java, Usage.JAVA_RUNTIME))
            attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category::class.java, Category.LIBRARY))
        }
    }

dependencies {
    implementation(projects.api.rest)
    implementation(projects.api.push)
    implementation(projects.server.sync)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.conditional.headers)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.server.auth)
    implementation(libs.ktor.server.auth.jwt)
    implementation(libs.ktor.server.body.limit)
    implementation(libs.ktor.server.status.pages)
    implementation(libs.ktor.server.cors)
    implementation(libs.ktor.server.forwarded.header)
    implementation(libs.ktor.server.call.logging)
    implementation(libs.ktor.server.rate.limit)
    implementation(libs.ktor.serialization.json)
    implementation(libs.exposed.core)
    implementation(libs.exposed.dao)
    implementation(libs.exposed.jdbc)
    implementation(libs.exposed.kotlin.datetime)
    implementation(libs.postgresql.driver)
    implementation(libs.h2.driver)
    implementation(libs.logback.classic)
    implementation(libs.koin.core)
    implementation(libs.koin.ktor)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.datetime)
    implementation(libs.ktor.server.swagger)
    // Swagger UI serves the checked-in OpenAPI document. The OpenAPI generator plugin is unused
    // and would pull legacy javax.mail classes plus a second logback.xml into the fat JAR.
    implementation(libs.ktor.server.websockets)
    implementation(libs.imageio.jpeg)
    implementation(libs.imageio.webp)
    implementation(libs.jakarta.mail)

    compileOnly(libs.flyway.core)
    runtimeOnly(libs.flyway.core)
    runtimeOnly(libs.flyway.database.postgresql)

    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.ktor.client.websockets)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockk)
    testImplementation(libs.snakeyaml)

    add(flywayRuntime.name, libs.flyway.database.postgresql)
    add(flywayRuntime.name, libs.postgresql.driver)
    add(flywayRuntime.name, libs.h2.driver)
    add(flywayMigrationClasspath.name, projects.api.rest)
    add(flywayMigrationClasspath.name, files(sourceSets.main.get().output.classesDirs))
}

application {
    mainClass.set("com.yoke.gainful.server.ApplicationKt")
}

kotlin {
    jvmToolchain(17)
}

val dbUrl = providers.environmentVariable("DB_URL").orElse("jdbc:postgresql://localhost:5432/gainful")
val dbUser = providers.environmentVariable("DB_USER").orElse("")
val dbPassword = providers.environmentVariable("DB_PASSWORD").orElse("")

// Generate versioned migration scripts with: ./gradlew :server:app:generateMigrations
// Apply them explicitly after backup with: ./gradlew :server:app:flywayMigrate
exposed {
    migrations {
        tablesPackage.set("com.yoke.gainful.server.infra.database")
        databaseUrl.set(dbUrl)
        databaseUser.set(dbUser)
        databasePassword.set(dbPassword)
        fileDirectory.set(layout.projectDirectory.dir("src/main/resources/db/migration"))
    }
}

flyway {
    configurations = arrayOf(flywayRuntime.name, flywayMigrationClasspath.name)
    url = dbUrl.get()
    user = dbUser.get()
    password = dbPassword.get()
    locations =
        arrayOf(
            "filesystem:${layout.projectDirectory.dir("src/main/resources/db/migration").asFile.absolutePath}",
            "classpath:db/migration",
        )
    baselineOnMigrate = true
    baselineVersion = "1"
    cleanDisabled = true
}

tasks.named("flywayMigrate") {
    dependsOn(tasks.named("classes"))
}

tasks.processResources {
    from(rootProject.file("web/admin")) {
        into("admin")
    }
    filter<org.apache.tools.ant.filters.ReplaceTokens>(
        "tokens" to mapOf("VERSION_NAME" to providers.gradleProperty("VERSION_NAME").get()),
    )
}

tasks.shadowJar {
    archiveBaseName.set("server")
    archiveClassifier.set("")
    duplicatesStrategy = DuplicatesStrategy.INCLUDE
    mergeServiceFiles()
    manifest {
        attributes["Main-Class"] = "com.yoke.gainful.server.ApplicationKt"
    }
}
