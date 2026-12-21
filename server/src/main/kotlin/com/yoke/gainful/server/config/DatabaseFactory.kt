package com.yoke.gainful.server.config

import org.jetbrains.exposed.v1.jdbc.Database
import java.io.File

object DatabaseFactory {
    fun init(config: DatabaseConfig) {
        if (config.url.startsWith("jdbc:h2:file:")) {
            val path = config.url.substringAfter("jdbc:h2:file:").substringBefore(";")
            File(path).parentFile?.mkdirs()
        }

        Database.connect(
            url = config.url,
            driver = config.driver,
            user = config.user,
            password = config.password,
        )
    }
}
