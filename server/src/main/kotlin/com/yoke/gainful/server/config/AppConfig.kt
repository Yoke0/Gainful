package com.yoke.gainful.server.config

import com.typesafe.config.ConfigFactory
import com.yoke.gainful.api.AccountRules
import com.yoke.gainful.server.security.token.TokenConfig
import com.yoke.gainful.server.util.canonicalIpLiteral
import io.ktor.http.URLProtocol
import io.ktor.http.Url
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
private const val DEFAULT_MULTIPART_OVERHEAD_BYTES = 64 * 1024L
private const val PRODUCTION_PBKDF2_MIN_ITERATIONS = 600_000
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
    val maxRequestSizeBytes: Long = maxFileSizeBytes + DEFAULT_MULTIPART_OVERHEAD_BYTES,
)

data class RequestBodyConfig(
    val jsonMaxBytes: Long,
)

data class PasswordConfig(
    val minLength: Int = 8,
    val maxLength: Int = 128,
    val iterations: Int = 600_000,
)

data class TransactionPaginationConfig(
    val defaultPageSize: Int = 100,
    val maxPageSize: Int = 500,
)

data class RateLimitRule(
    val limit: Int,
    val windowMillis: Long,
)

data class LoginAttemptLimitConfig(
    val windowMillis: Long,
    val maxFailures: Int,
    val lockMillis: Long,
    val ipWindowMillis: Long,
    val ipMaxFailures: Int,
)

data class ApiRateLimitConfig(
    val authenticated: RateLimitRule,
    val unauthenticated: RateLimitRule,
)

data class RateLimitConfig(
    val login: LoginAttemptLimitConfig,
    val register: RateLimitRule,
    val refresh: RateLimitRule,
    val api: ApiRateLimitConfig,
    val cleanupIntervalMillis: Long,
)

data class CorsConfig(
    val allowedOrigins: List<String>,
)

data class AppConfig(
    val database: DatabaseConfig,
    val jwt: TokenConfig,
    val upload: UploadConfig,
    val environment: AppEnv,
    val rateLimit: RateLimitConfig,
    val cors: CorsConfig,
    val requestBody: RequestBodyConfig,
    val trustedProxies: Set<String>,
    val password: PasswordConfig,
    val transactions: TransactionPaginationConfig,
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

    val maxFileSizeBytes = config.property("upload.maxFileSizeBytes").getString().toLong()
    require(maxFileSizeBytes > 0) {
        "upload.maxFileSizeBytes must be positive (got $maxFileSizeBytes)."
    }
    val maxRequestSizeBytes =
        config.propertyOrNull("upload.maxRequestSizeBytes")?.getString()?.toLong()
            ?: (maxFileSizeBytes + DEFAULT_MULTIPART_OVERHEAD_BYTES)
    require(maxRequestSizeBytes > maxFileSizeBytes) {
        "upload.maxRequestSizeBytes must be greater than upload.maxFileSizeBytes."
    }
    val upload =
        UploadConfig(
            dir = config.property("upload.dir").getString(),
            maxFileSizeBytes = maxFileSizeBytes,
            maxRequestSizeBytes = maxRequestSizeBytes,
        )

    val rateLimit =
        RateLimitConfig(
            login =
                LoginAttemptLimitConfig(
                    windowMillis = config.long("rateLimit.login.windowMillis"),
                    maxFailures = config.int("rateLimit.login.maxFailures"),
                    lockMillis = config.long("rateLimit.login.lockMillis"),
                    ipWindowMillis = config.long("rateLimit.login.ipWindowMillis"),
                    ipMaxFailures = config.int("rateLimit.login.ipMaxFailures"),
                ),
            register =
                RateLimitRule(
                    limit = config.int("rateLimit.register.limit"),
                    windowMillis = config.long("rateLimit.register.windowMillis"),
                ),
            refresh =
                RateLimitRule(
                    limit = config.int("rateLimit.refresh.limit"),
                    windowMillis = config.long("rateLimit.refresh.windowMillis"),
                ),
            api =
                ApiRateLimitConfig(
                    authenticated =
                        RateLimitRule(
                            limit = config.int("rateLimit.api.authenticated.limit"),
                            windowMillis = config.long("rateLimit.api.authenticated.windowMillis"),
                        ),
                    unauthenticated =
                        RateLimitRule(
                            limit = config.int("rateLimit.api.unauthenticated.limit"),
                            windowMillis = config.long("rateLimit.api.unauthenticated.windowMillis"),
                        ),
                ),
            cleanupIntervalMillis = config.long("rateLimit.cleanupIntervalMillis"),
        )
    validateRateLimits(rateLimit)

    val requestBody =
        RequestBodyConfig(
            jsonMaxBytes = config.long("requestBody.jsonMaxBytes"),
        )
    require(requestBody.jsonMaxBytes > 0) {
        "requestBody.jsonMaxBytes must be positive (got ${requestBody.jsonMaxBytes})."
    }

    val password =
        PasswordConfig(
            minLength = config.int("password.minLength"),
            maxLength = config.int("password.maxLength"),
            iterations = config.int("password.iterations"),
        )
    validatePasswordConfig(password, environment)

    val transactions =
        TransactionPaginationConfig(
            defaultPageSize = config.int("transactions.defaultPageSize"),
            maxPageSize = config.int("transactions.maxPageSize"),
        )
    validateTransactionPagination(transactions)

    val cors =
        CorsConfig(
            allowedOrigins = parseAllowedOrigins(config.propertyOrNull("cors.allowedOrigins")?.getString().orEmpty()),
        )
    val trustedProxies =
        parseTrustedProxies(config.propertyOrNull("proxy.trustedProxies")?.getString().orEmpty())

    return AppConfig(
        database = database,
        jwt = jwt,
        upload = upload,
        environment = environment,
        rateLimit = rateLimit,
        cors = cors,
        requestBody = requestBody,
        trustedProxies = trustedProxies,
        password = password,
        transactions = transactions,
    )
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

private fun validateRateLimits(config: RateLimitConfig) {
    require(config.login.windowMillis > 0) { "rateLimit.login.windowMillis must be positive." }
    require(config.login.maxFailures > 0) { "rateLimit.login.maxFailures must be positive." }
    require(config.login.lockMillis > 0) { "rateLimit.login.lockMillis must be positive." }
    require(config.login.ipWindowMillis > 0) { "rateLimit.login.ipWindowMillis must be positive." }
    require(config.login.ipMaxFailures > 0) { "rateLimit.login.ipMaxFailures must be positive." }
    validateRule("rateLimit.register", config.register)
    validateRule("rateLimit.refresh", config.refresh)
    validateRule("rateLimit.api.authenticated", config.api.authenticated)
    validateRule("rateLimit.api.unauthenticated", config.api.unauthenticated)
    require(config.cleanupIntervalMillis > 0) { "rateLimit.cleanupIntervalMillis must be positive." }
}

private fun validateRule(name: String, rule: RateLimitRule) {
    require(rule.limit > 0) { "$name.limit must be positive (got ${rule.limit})." }
    require(rule.windowMillis > 0) { "$name.windowMillis must be positive (got ${rule.windowMillis})." }
}

private fun validatePasswordConfig(
    config: PasswordConfig,
    environment: AppEnv,
) {
    require(config.minLength >= AccountRules.PASSWORD_MIN_LENGTH) {
        "password.minLength must be at least ${AccountRules.PASSWORD_MIN_LENGTH} (got ${config.minLength})."
    }
    require(config.maxLength <= AccountRules.PASSWORD_MAX_LENGTH) {
        "password.maxLength must be at most ${AccountRules.PASSWORD_MAX_LENGTH} (got ${config.maxLength})."
    }
    require(config.maxLength >= config.minLength) {
        "password.maxLength must be at least password.minLength."
    }
    require(config.iterations > 0) { "password.iterations must be positive." }
    if (environment == AppEnv.PRODUCTION) {
        require(config.iterations >= PRODUCTION_PBKDF2_MIN_ITERATIONS) {
            "password.iterations must be at least $PRODUCTION_PBKDF2_MIN_ITERATIONS in production " +
                "(got ${config.iterations})."
        }
    }
}

private fun validateTransactionPagination(config: TransactionPaginationConfig) {
    require(config.defaultPageSize > 0) {
        "transactions.defaultPageSize must be positive (got ${config.defaultPageSize})."
    }
    require(config.maxPageSize > 0) {
        "transactions.maxPageSize must be positive (got ${config.maxPageSize})."
    }
    require(config.defaultPageSize <= config.maxPageSize) {
        "transactions.defaultPageSize must not exceed transactions.maxPageSize " +
            "(got ${config.defaultPageSize} > ${config.maxPageSize})."
    }
}

internal fun canonicalOrigin(origin: String): String? {
    val trimmed = origin.trim()
    if (!trimmed.contains("://")) return null
    return try {
        val url = Url(trimmed)
        if (url.protocol != URLProtocol.HTTP && url.protocol != URLProtocol.HTTPS) return null
        val rawHost = url.host
        if (rawHost.isBlank() || rawHost.contains('*')) return null
        if (url.encodedPath.isNotEmpty() && url.encodedPath != "/") return null
        if (!url.parameters.isEmpty() || url.fragment.isNotEmpty()) return null
        if (url.user != null || url.password != null) return null
        val host =
            if (rawHost.startsWith('[') || rawHost.contains(':')) {
                val literal =
                    canonicalIpLiteral(rawHost.removeSurrounding("[", "]"))
                        ?: return null
                if (literal.contains(':')) "[$literal]" else literal
            } else {
                canonicalIpLiteral(rawHost) ?: rawHost.lowercase()
            }
        val port =
            if (url.specifiedPort != 0 && url.specifiedPort != url.protocol.defaultPort) {
                ":${url.specifiedPort}"
            } else {
                ""
            }
        "${url.protocol.name}://$host$port"
    } catch (_: Exception) {
        null
    }
}

private fun parseAllowedOrigins(raw: String): List<String> =
    raw.split(',')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map { origin ->
            canonicalOrigin(origin)
                ?: throw IllegalArgumentException("Invalid CORS origin '$origin'. Use an http(s) origin without a path.")
        }
        .distinct()

private fun parseTrustedProxies(raw: String): Set<String> =
    raw.split(',')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map { proxy ->
            require(!proxy.contains("://")) {
                "Invalid trusted proxy '$proxy'. Use an IPv4 or IPv6 address."
            }
            require(!proxy.contains('*')) {
                "Invalid trusted proxy '$proxy'. Wildcards are not allowed."
            }
            require(!proxy.contains('/')) {
                "Invalid trusted proxy '$proxy'. CIDR ranges are not supported."
            }
            require(!hasExplicitPort(proxy)) {
                "Invalid trusted proxy '$proxy'. Use an IP address without a port."
            }
            canonicalIpLiteral(proxy)
                ?: throw IllegalArgumentException("Invalid trusted proxy '$proxy'. Use an IPv4 or IPv6 address.")
        }
        .toSet()

private fun hasExplicitPort(proxy: String): Boolean =
    (proxy.startsWith('[') && proxy.contains("]:")) ||
        (!proxy.startsWith('[') && proxy.count { it == ':' } == 1)

private fun ApplicationConfig.long(path: String): Long = property(path).getString().toLong()

private fun ApplicationConfig.int(path: String): Int = property(path).getString().toInt()
