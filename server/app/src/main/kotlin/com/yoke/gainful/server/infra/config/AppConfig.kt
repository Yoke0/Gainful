package com.yoke.gainful.server.infra.config

import com.typesafe.config.ConfigFactory
import com.yoke.gainful.api.rest.AccountRules
import com.yoke.gainful.server.infra.security.token.TokenConfig
import com.yoke.gainful.server.infra.util.canonicalIpLiteral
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

private const val DEFAULT_JWT_ISSUER = "gainful"
private const val DEFAULT_JWT_AUDIENCE = "gainful-users"
private const val DEFAULT_JWT_REALM = "gainful-server"
private const val DEFAULT_ACCESS_TOKEN_TTL_MS = 600_000L
private const val DEFAULT_REFRESH_TOKEN_TTL_MS = 2_592_000_000L
private const val DEFAULT_UPLOAD_MAX_FILE_SIZE_BYTES = 2_097_152L
private const val DEFAULT_JSON_MAX_BYTES = 262_144L
private const val DEFAULT_PASSWORD_MIN_LENGTH = 8
private const val DEFAULT_PASSWORD_MAX_LENGTH = 128
private const val DEFAULT_PASSWORD_ITERATIONS = 600_000
private const val DEFAULT_TRANSACTIONS_PAGE_SIZE = 100
private const val DEFAULT_TRANSACTIONS_MAX_PAGE_SIZE = 500
private const val DEFAULT_SMTP_CONNECTION_TIMEOUT_MS = 10_000L
private const val DEFAULT_SMTP_TIMEOUT_MS = 30_000L
private const val DEFAULT_SMTP_WRITE_TIMEOUT_MS = 30_000L
private const val DEFAULT_OUTBOX_POLL_INTERVAL_MS = 1_000L
private const val DEFAULT_OUTBOX_RETRY_DELAY_MS = 60_000L
private const val DEFAULT_OUTBOX_MAX_ATTEMPTS = 10
private const val DEFAULT_OUTBOX_BATCH_SIZE = 20
private const val DEFAULT_OUTBOX_SENT_RETENTION_DAYS = 7
private const val DEFAULT_OUTBOX_FAILED_RETENTION_DAYS = 30
private val DEFAULT_AVATAR_UPLOAD_RATE_LIMIT = RateLimitRule(limit = 10, windowMillis = 60_000L)
private val DEFAULT_RATE_LIMIT =
    RateLimitConfig(
        login =
            LoginAttemptLimitConfig(
                windowMillis = 900_000L,
                maxFailures = 5,
                lockMillis = 900_000L,
                ipWindowMillis = 900_000L,
                ipMaxFailures = 30,
            ),
        register = RateLimitRule(limit = 3, windowMillis = 3_600_000L),
        refresh = RateLimitRule(limit = 30, windowMillis = 60_000L),
        verification = RateLimitRule(limit = 60, windowMillis = 60_000L),
        passwordReset = RateLimitRule(limit = 10, windowMillis = 900_000L),
        avatarUpload = DEFAULT_AVATAR_UPLOAD_RATE_LIMIT,
        api =
            ApiRateLimitConfig(
                authenticated = RateLimitRule(limit = 120, windowMillis = 60_000L),
                unauthenticated = RateLimitRule(limit = 60, windowMillis = 60_000L),
            ),
        cleanupIntervalMillis = 300_000L,
    )

private val log = LoggerFactory.getLogger("com.yoke.gainful.server.infra.config.AppConfig")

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

data class EmailOutboxConfig(
    val pollIntervalMillis: Long,
    val retryDelayMillis: Long,
    val maxAttempts: Int,
    val batchSize: Int,
    val sentRetentionDays: Int,
    val failedRetentionDays: Int,
)

enum class SmtpSecurity {
    SSL,
    STARTTLS,
    NONE,
    ;

    companion object {
        fun parse(value: String): SmtpSecurity =
            when (value.trim().lowercase()) {
                "ssl" -> SSL

                "starttls" -> STARTTLS

                "none" -> NONE

                else -> throw IllegalArgumentException(
                    "email.smtp.security must be one of ssl, starttls, none (got '$value').",
                )
            }
    }
}

data class SmtpConfig(
    val host: String,
    val port: Int,
    val username: String,
    val password: String,
    val security: SmtpSecurity,
    val connectionTimeoutMillis: Long,
    val timeoutMillis: Long,
    val writeTimeoutMillis: Long,
) {
    override fun toString(): String =
        "SmtpConfig(host=$host, port=$port, username=$username, password=***, security=$security, " +
            "connectionTimeoutMillis=$connectionTimeoutMillis, timeoutMillis=$timeoutMillis, " +
            "writeTimeoutMillis=$writeTimeoutMillis)"
}

data class EmailConfig(
    val provider: String,
    val from: String,
    val loggingIncludeBody: Boolean,
    val outbox: EmailOutboxConfig,
    val smtp: SmtpConfig,
    val assetsBaseUrl: String,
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
    val verification: RateLimitRule,
    val passwordReset: RateLimitRule,
    val avatarUpload: RateLimitRule,
    val api: ApiRateLimitConfig,
    val cleanupIntervalMillis: Long,
)

data class CorsConfig(
    val allowedOrigins: List<String>,
)

data class WebSessionConfig(
    val secureCookies: Boolean = true,
    val publicOrigin: String? = null,
)

data class AdminConfig(
    val emails: Set<String> = emptySet(),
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
    val email: EmailConfig,
    val syncPushEnabled: Boolean = true,
    val webSession: WebSessionConfig = WebSessionConfig(),
    val admin: AdminConfig = AdminConfig(),
    val version: String = "dev",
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
            issuer = config.propertyOrNull("jwt.issuer")?.getString() ?: DEFAULT_JWT_ISSUER,
            audience = config.propertyOrNull("jwt.audience")?.getString() ?: DEFAULT_JWT_AUDIENCE,
            realm = config.propertyOrNull("jwt.realm")?.getString() ?: DEFAULT_JWT_REALM,
            expiresIn = config.propertyOrNull("jwt.expiresIn")?.getString()?.toLong() ?: DEFAULT_ACCESS_TOKEN_TTL_MS,
            refreshExpiresIn =
                config.propertyOrNull("jwt.refreshExpiresIn")?.getString()?.toLong() ?: DEFAULT_REFRESH_TOKEN_TTL_MS,
        )
    validateTokenLifetimes(jwt)

    val maxFileSizeBytes =
        config.propertyOrNull("upload.maxFileSizeBytes")?.getString()?.toLong()
            ?: DEFAULT_UPLOAD_MAX_FILE_SIZE_BYTES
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
        if (config.propertyOrNull("rateLimit") == null) {
            DEFAULT_RATE_LIMIT
        } else {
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
                verification =
                    RateLimitRule(
                        limit = config.int("rateLimit.verification.limit"),
                        windowMillis = config.long("rateLimit.verification.windowMillis"),
                    ),
                passwordReset =
                    RateLimitRule(
                        limit = config.int("rateLimit.passwordReset.limit"),
                        windowMillis = config.long("rateLimit.passwordReset.windowMillis"),
                    ),
                avatarUpload =
                    RateLimitRule(
                        limit =
                            config.propertyOrNull("rateLimit.avatarUpload.limit")
                                ?.getString()
                                ?.toInt()
                                ?: DEFAULT_AVATAR_UPLOAD_RATE_LIMIT.limit,
                        windowMillis =
                            config.propertyOrNull("rateLimit.avatarUpload.windowMillis")
                                ?.getString()
                                ?.toLong()
                                ?: DEFAULT_AVATAR_UPLOAD_RATE_LIMIT.windowMillis,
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
        }
    validateRateLimits(rateLimit)

    val requestBody =
        RequestBodyConfig(
            jsonMaxBytes =
                config.propertyOrNull("requestBody.jsonMaxBytes")?.getString()?.toLong()
                    ?: DEFAULT_JSON_MAX_BYTES,
        )
    require(requestBody.jsonMaxBytes > 0) {
        "requestBody.jsonMaxBytes must be positive (got ${requestBody.jsonMaxBytes})."
    }

    val password =
        PasswordConfig(
            minLength =
                config.propertyOrNull("password.minLength")?.getString()?.toInt()
                    ?: DEFAULT_PASSWORD_MIN_LENGTH,
            maxLength =
                config.propertyOrNull("password.maxLength")?.getString()?.toInt()
                    ?: DEFAULT_PASSWORD_MAX_LENGTH,
            iterations =
                config.propertyOrNull("password.iterations")?.getString()?.toInt()
                    ?: DEFAULT_PASSWORD_ITERATIONS,
        )
    validatePasswordConfig(password, environment)

    val transactions =
        TransactionPaginationConfig(
            defaultPageSize =
                config.propertyOrNull("transactions.defaultPageSize")?.getString()?.toInt()
                    ?: DEFAULT_TRANSACTIONS_PAGE_SIZE,
            maxPageSize =
                config.propertyOrNull("transactions.maxPageSize")?.getString()?.toInt()
                    ?: DEFAULT_TRANSACTIONS_MAX_PAGE_SIZE,
        )
    validateTransactionPagination(transactions)

    val smtp =
        SmtpConfig(
            host = config.property("email.smtp.host").getString().trim(),
            port = config.int("email.smtp.port"),
            username = config.property("email.smtp.username").getString().trim(),
            password = config.property("email.smtp.password").getString(),
            security = SmtpSecurity.parse(config.property("email.smtp.security").getString()),
            connectionTimeoutMillis =
                config.propertyOrNull("email.smtp.connectionTimeoutMillis")?.getString()?.toLong()
                    ?: DEFAULT_SMTP_CONNECTION_TIMEOUT_MS,
            timeoutMillis =
                config.propertyOrNull("email.smtp.timeoutMillis")?.getString()?.toLong()
                    ?: DEFAULT_SMTP_TIMEOUT_MS,
            writeTimeoutMillis =
                config.propertyOrNull("email.smtp.writeTimeoutMillis")?.getString()?.toLong()
                    ?: DEFAULT_SMTP_WRITE_TIMEOUT_MS,
        )
    val email =
        EmailConfig(
            provider = config.property("email.provider").getString().trim().lowercase(),
            from = config.propertyOrNull("email.from")?.getString()?.trim().orEmpty(),
            loggingIncludeBody = config.boolean("email.loggingIncludeBody"),
            assetsBaseUrl =
                config.propertyOrNull("email.assetsBaseUrl")?.getString()?.trim()?.trimEnd('/').orEmpty(),
            outbox =
                EmailOutboxConfig(
                    pollIntervalMillis =
                        config.propertyOrNull("email.outbox.pollIntervalMillis")?.getString()?.toLong()
                            ?: DEFAULT_OUTBOX_POLL_INTERVAL_MS,
                    retryDelayMillis =
                        config.propertyOrNull("email.outbox.retryDelayMillis")?.getString()?.toLong()
                            ?: DEFAULT_OUTBOX_RETRY_DELAY_MS,
                    maxAttempts =
                        config.propertyOrNull("email.outbox.maxAttempts")?.getString()?.toInt()
                            ?: DEFAULT_OUTBOX_MAX_ATTEMPTS,
                    batchSize =
                        config.propertyOrNull("email.outbox.batchSize")?.getString()?.toInt()
                            ?: DEFAULT_OUTBOX_BATCH_SIZE,
                    sentRetentionDays =
                        config.propertyOrNull("email.outbox.sentRetentionDays")?.getString()?.toInt()
                            ?: DEFAULT_OUTBOX_SENT_RETENTION_DAYS,
                    failedRetentionDays =
                        config.propertyOrNull("email.outbox.failedRetentionDays")?.getString()?.toInt()
                            ?: DEFAULT_OUTBOX_FAILED_RETENTION_DAYS,
                ),
            smtp = smtp,
        )
    validateEmailConfig(email, environment)

    val cors =
        CorsConfig(
            allowedOrigins = parseAllowedOrigins(config.propertyOrNull("cors.allowedOrigins")?.getString().orEmpty()),
        )
    val trustedProxies =
        parseTrustedProxies(config.propertyOrNull("proxy.trustedProxies")?.getString().orEmpty())
    val syncPushEnabled =
        if (config.propertyOrNull("sync.push.enabled") == null) {
            true
        } else {
            config.boolean("sync.push.enabled")
        }
    val rawCookieSecure = config.propertyOrNull("web.cookieSecure")?.getString()
    val cookieSecure =
        if (rawCookieSecure == null) {
            true
        } else {
            rawCookieSecure.trim().lowercase().toBooleanStrictOrNull()
                ?: throw IllegalArgumentException("web.cookieSecure must be true or false.")
        }
    val webSession =
        WebSessionConfig(
            secureCookies = cookieSecure,
            publicOrigin =
                config
                    .propertyOrNull("web.publicOrigin")
                    ?.getString()
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?.also { value ->
                        val origin = canonicalOrigin(value)
                        require(origin != null) {
                            "web.publicOrigin must be an http(s) origin without a path."
                        }
                        require(environment != AppEnv.PRODUCTION || origin.startsWith("https://")) {
                            "web.publicOrigin must use https in production."
                        }
                    },
        )

    val adminEmails =
        config
            .propertyOrNull("admin.emails")
            ?.getString()
            .orEmpty()
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { value ->
                val normalized = AccountRules.normalizeEmail(value)
                require(AccountRules.isValidEmail(normalized)) {
                    "admin.emails (ADMIN_EMAILS) contains an invalid email address: '$value'."
                }
                normalized
            }.toSet()
    val admin = AdminConfig(emails = adminEmails)
    val version =
        config
            .propertyOrNull("app.version")
            ?.getString()
            ?.trim()
            ?.takeIf { it.isNotEmpty() && !it.startsWith("@") }
            ?: "dev"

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
        email = email,
        syncPushEnabled = syncPushEnabled,
        webSession = webSession,
        admin = admin,
        version = version,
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
    validateRule("rateLimit.verification", config.verification)
    validateRule("rateLimit.passwordReset", config.passwordReset)
    validateRule("rateLimit.avatarUpload", config.avatarUpload)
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

private fun validateEmailConfig(
    email: EmailConfig,
    environment: AppEnv,
) {
    require(email.provider in setOf("logging", "smtp")) {
        "email.provider '${email.provider}' is not supported; available providers: logging, smtp."
    }
    require(environment != AppEnv.PRODUCTION || email.provider == "smtp") {
        "email.provider must be 'smtp' in production."
    }
    require(email.from.isNotBlank()) { "email.from (EMAIL_FROM) must be set." }
    require(AccountRules.isValidEmail(email.from)) {
        "email.from must be a valid email address (got '${email.from}')."
    }
    require(!(environment == AppEnv.PRODUCTION && email.loggingIncludeBody)) {
        "email.loggingIncludeBody must be false in production."
    }
    require(!(environment == AppEnv.PRODUCTION && email.from.endsWith("@example.com", ignoreCase = true))) {
        "email.from must be a real sender address in production (example.com is a placeholder)."
    }
    if (email.assetsBaseUrl.isNotEmpty()) {
        val allowed =
            email.assetsBaseUrl.startsWith("https://") ||
                (environment != AppEnv.PRODUCTION && email.assetsBaseUrl.startsWith("http://"))
        require(allowed) {
            "email.assetsBaseUrl must be an https URL in production (got '${email.assetsBaseUrl}')."
        }
    } else {
        require(environment != AppEnv.PRODUCTION) {
            "email.assetsBaseUrl (EMAIL_ASSETS_BASE_URL) must be set in production."
        }
    }
    require(email.outbox.pollIntervalMillis > 0) {
        "email.outbox.pollIntervalMillis must be positive (got ${email.outbox.pollIntervalMillis})."
    }
    require(email.outbox.retryDelayMillis > 0) {
        "email.outbox.retryDelayMillis must be positive (got ${email.outbox.retryDelayMillis})."
    }
    require(email.outbox.maxAttempts > 0) {
        "email.outbox.maxAttempts must be positive (got ${email.outbox.maxAttempts})."
    }
    require(email.outbox.batchSize > 0) {
        "email.outbox.batchSize must be positive (got ${email.outbox.batchSize})."
    }
    require(email.outbox.sentRetentionDays > 0) {
        "email.outbox.sentRetentionDays must be positive (got ${email.outbox.sentRetentionDays})."
    }
    require(email.outbox.failedRetentionDays > 0) {
        "email.outbox.failedRetentionDays must be positive (got ${email.outbox.failedRetentionDays})."
    }
    if (email.provider == "smtp") {
        require(email.smtp.host.isNotBlank()) { "email.smtp.host must be set for the smtp provider." }
        require(email.smtp.port in 1..65535) {
            "email.smtp.port must be between 1 and 65535 (got ${email.smtp.port})."
        }
        require(email.smtp.username.isNotBlank()) {
            "email.smtp.username must be set for the smtp provider."
        }
        require(email.smtp.password.isNotBlank()) {
            "email.smtp.password must be set for the smtp provider."
        }
        require(email.smtp.connectionTimeoutMillis > 0) {
            "email.smtp.connectionTimeoutMillis must be positive."
        }
        require(email.smtp.timeoutMillis > 0) {
            "email.smtp.timeoutMillis must be positive."
        }
        require(email.smtp.writeTimeoutMillis > 0) {
            "email.smtp.writeTimeoutMillis must be positive."
        }
        require(!(environment == AppEnv.PRODUCTION && email.smtp.host.endsWith("example.com", ignoreCase = true))) {
            "email.smtp.host must be a real SMTP host in production (example.com is a placeholder)."
        }
        require(!(environment == AppEnv.PRODUCTION && email.smtp.security == SmtpSecurity.NONE)) {
            "email.smtp.security must be ssl or starttls in production."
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

private fun ApplicationConfig.boolean(path: String): Boolean =
    when (val raw = property(path).getString().trim().lowercase()) {
        "true" -> true
        "false" -> false
        else -> throw IllegalArgumentException("$path must be 'true' or 'false' (got '$raw').")
    }
