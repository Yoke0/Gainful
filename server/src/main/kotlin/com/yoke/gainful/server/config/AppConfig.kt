package com.yoke.gainful.server.config

import com.typesafe.config.ConfigFactory
import com.yoke.gainful.server.security.token.TokenConfig
import io.ktor.server.config.ApplicationConfig
import io.ktor.server.config.HoconApplicationConfig
import org.slf4j.LoggerFactory

enum class AppEnv {
    DEVELOPMENT,
    PRODUCTION,
    ;

    companion object {
        fun parse(value: String): AppEnv =
            when (value.trim().lowercase()) {
                "development" -> DEVELOPMENT
                "production" -> PRODUCTION
                else -> throw IllegalArgumentException("Invalid APP_ENV '$value'. Expected 'development' or 'production'.")
            }
    }
}

const val DEFAULT_JWT_SECRET = "gainful-dev-secret-key-change-in-production"

private const val MIN_JWT_SECRET_BYTES = 32
private const val ACCESS_TOKEN_MIN_TTL_MS = 5 * 60 * 1000L
private const val ACCESS_TOKEN_MAX_TTL_MS = 15 * 60 * 1000L
private val RESERVED_JWT_SECRETS = setOf(DEFAULT_JWT_SECRET, "test-secret-for-dev")

private val log = LoggerFactory.getLogger("com.yoke.gainful.server.config.AppConfig")

data class DatabaseConfig(
    val driver: String,
    val url: String,
    val user: String,
    val password: String,
)

data class UploadConfig(
    val dir: String,
    val maxFileSizeBytes: Long,
)

data class AppConfig(
    val database: DatabaseConfig,
    val jwt: TokenConfig,
    val upload: UploadConfig,
    val environment: AppEnv,
)

fun loadConfig(): AppConfig = loadConfig(HoconApplicationConfig(ConfigFactory.load()))

internal fun loadConfig(config: ApplicationConfig): AppConfig {
    val environment = AppEnv.parse(config.propertyOrNull("app.env")?.getString() ?: "production")
    val secret = resolveJwtSecret(environment, config.propertyOrNull("jwt.secret")?.getString().orEmpty())

    val database =
        DatabaseConfig(
            driver = config.property("database.driver").getString(),
            url = config.property("database.url").getString(),
            user = config.property("database.user").getString(),
            password = config.property("database.password").getString(),
        )

    val jwt =
        TokenConfig(
            secret = secret,
            issuer = config.property("jwt.issuer").getString(),
            audience = config.property("jwt.audience").getString(),
            realm = config.property("jwt.realm").getString(),
            expiresIn = config.property("jwt.expiresIn").getString().toLong(),
            refreshExpiresIn = config.property("jwt.refreshExpiresIn").getString().toLong(),
        )
    validateTokenLifetimes(jwt)

    val upload =
        UploadConfig(
            dir = config.property("upload.dir").getString(),
            maxFileSizeBytes = config.property("upload.maxFileSizeBytes").getString().toLong(),
        )

    return AppConfig(database, jwt, upload, environment)
}

private fun resolveJwtSecret(environment: AppEnv, rawSecret: String): String {
    val configuredSecret = rawSecret.trim()
    return when (environment) {
        AppEnv.PRODUCTION -> {
            if (configuredSecret.isBlank() || configuredSecret in RESERVED_JWT_SECRETS) {
                throw IllegalArgumentException(
                    "JWT_SECRET must be explicitly configured for production and must not use a default or example value.",
                )
            }
            validateJwtSecretLength(configuredSecret)
            configuredSecret
        }

        AppEnv.DEVELOPMENT -> {
            if (configuredSecret.isBlank() || configuredSecret == DEFAULT_JWT_SECRET) {
                log.warn("Using the default JWT secret in development. Set JWT_SECRET before deploying.")
                DEFAULT_JWT_SECRET
            } else {
                validateJwtSecretLength(configuredSecret)
                configuredSecret
            }
        }
    }
}

private fun validateJwtSecretLength(secret: String) {
    val bytes = secret.toByteArray(Charsets.UTF_8).size
    require(bytes >= MIN_JWT_SECRET_BYTES) {
        "JWT_SECRET must be at least $MIN_JWT_SECRET_BYTES bytes (got $bytes)."
    }
}

private fun validateTokenLifetimes(jwt: TokenConfig) {
    require(jwt.expiresIn in ACCESS_TOKEN_MIN_TTL_MS..ACCESS_TOKEN_MAX_TTL_MS) {
        "jwt.expiresIn must be between 5 and 15 minutes (got ${jwt.expiresIn} ms)."
    }
    require(jwt.refreshExpiresIn > 0) {
        "jwt.refreshExpiresIn must be positive (got ${jwt.refreshExpiresIn} ms)."
    }
    require(jwt.refreshExpiresIn >= jwt.expiresIn) {
        "jwt.refreshExpiresIn must be at least jwt.expiresIn."
    }
}
