package com.yoke.gainful.server

import org.flywaydb.core.Flyway

fun main() {
    val url = requireEnv("DB_URL")
    val user = requireEnv("DB_USER")
    val password = requireEnv("DB_PASSWORD")

    Flyway
        .configure()
        .dataSource(url, user, password)
        .locations("classpath:db/migration")
        .baselineOnMigrate(true)
        .baselineVersion("1")
        .load()
        .migrate()
}

private fun requireEnv(name: String): String =
    System.getenv(name)?.takeIf { it.isNotBlank() }
        ?: error("$name must be set for database migration")
