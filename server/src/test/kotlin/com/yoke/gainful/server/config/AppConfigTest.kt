package com.yoke.gainful.server.config

import io.ktor.server.config.MapApplicationConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AppConfigTest {
    private fun config(
        env: String? = "production",
        secret: String? = "a".repeat(32),
        expiresIn: Long = 600_000,
        refreshExpiresIn: Long = 2_592_000_000,
        jsonMaxBytes: Long = 262_144,
        uploadMaxRequestSizeBytes: Long? = null,
        allowedOrigins: String = "",
        trustedProxies: String = "",
        registerLimit: Int = 3,
        passwordMinLength: Int = 8,
        passwordMaxLength: Int = 128,
        passwordIterations: Int = 600_000,
        transactionsDefaultPageSize: Int = 100,
        transactionsMaxPageSize: Int = 500,
    ): MapApplicationConfig {
        val values =
            mutableListOf(
                "jwt.issuer" to "test-issuer",
                "jwt.audience" to "test-audience",
                "jwt.realm" to "test-realm",
                "jwt.expiresIn" to expiresIn.toString(),
                "jwt.refreshExpiresIn" to refreshExpiresIn.toString(),
                "database.driver" to "org.h2.Driver",
                "database.url" to "jdbc:h2:mem:test",
                "database.user" to "sa",
                "database.password" to "",
                "upload.dir" to "test-uploads",
                "upload.maxFileSizeBytes" to "2097152",
                "requestBody.jsonMaxBytes" to jsonMaxBytes.toString(),
                "cors.allowedOrigins" to allowedOrigins,
                "proxy.trustedProxies" to trustedProxies,
                "rateLimit.login.windowMillis" to "900000",
                "rateLimit.login.maxFailures" to "5",
                "rateLimit.login.lockMillis" to "900000",
                "rateLimit.login.ipWindowMillis" to "900000",
                "rateLimit.login.ipMaxFailures" to "30",
                "rateLimit.register.limit" to registerLimit.toString(),
                "rateLimit.register.windowMillis" to "3600000",
                "rateLimit.refresh.limit" to "30",
                "rateLimit.refresh.windowMillis" to "60000",
                "rateLimit.api.authenticated.limit" to "120",
                "rateLimit.api.authenticated.windowMillis" to "60000",
                "rateLimit.api.unauthenticated.limit" to "60",
                "rateLimit.api.unauthenticated.windowMillis" to "60000",
                "rateLimit.cleanupIntervalMillis" to "300000",
                "password.minLength" to passwordMinLength.toString(),
                "password.maxLength" to passwordMaxLength.toString(),
                "password.iterations" to passwordIterations.toString(),
                "transactions.defaultPageSize" to transactionsDefaultPageSize.toString(),
                "transactions.maxPageSize" to transactionsMaxPageSize.toString(),
            )
        if (secret != null) {
            values += "jwt.secret" to secret
        }
        if (env != null) {
            values += "app.env" to env
        }
        if (uploadMaxRequestSizeBytes != null) {
            values += "upload.maxRequestSizeBytes" to uploadMaxRequestSizeBytes.toString()
        }
        return MapApplicationConfig(values)
    }

    @Test
    fun `production rejects missing JWT secret`() {
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(secret = ""))
        }
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(secret = null))
        }
    }

    @Test
    fun `production rejects default JWT secret`() {
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(secret = DEFAULT_JWT_SECRET))
        }
    }

    @Test
    fun `production rejects example JWT secret`() {
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(secret = "test-secret-for-dev"))
        }
    }

    @Test
    fun `production rejects short JWT secret`() {
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(secret = "a".repeat(31)))
        }
    }

    @Test
    fun `production accepts explicit 32 byte JWT secret`() {
        val secret = "a".repeat(32)
        val config = loadConfig(config(secret = secret))

        assertEquals(AppEnv.PRODUCTION, config.environment)
        assertEquals(secret, config.jwt.secret)
    }

    @Test
    fun `production measures JWT secret length in UTF-8 bytes`() {
        val secret = "密钥".repeat(6)
        val config = loadConfig(config(secret = secret))

        assertEquals(secret, config.jwt.secret)
    }

    @Test
    fun `development allows default JWT secret`() {
        val config = loadConfig(config(env = "development", secret = DEFAULT_JWT_SECRET))

        assertEquals(AppEnv.DEVELOPMENT, config.environment)
        assertEquals(DEFAULT_JWT_SECRET, config.jwt.secret)
    }

    @Test
    fun `development treats blank JWT secret as default`() {
        val config = loadConfig(config(env = "development", secret = ""))

        assertEquals(DEFAULT_JWT_SECRET, config.jwt.secret)
    }

    @Test
    fun `development uses default when JWT secret is absent`() {
        val config = loadConfig(config(env = "development", secret = null))

        assertEquals(DEFAULT_JWT_SECRET, config.jwt.secret)
    }

    @Test
    fun `development rejects explicit short JWT secret`() {
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(env = "development", secret = "short-secret"))
        }
    }

    @Test
    fun `invalid APP_ENV fails`() {
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(env = "staging"))
        }
    }

    @Test
    fun `APP_ENV defaults to production`() {
        val config = loadConfig(config(env = null, secret = "a".repeat(32)))

        assertEquals(AppEnv.PRODUCTION, config.environment)
    }

    @Test
    fun `access token TTL must be between 5 and 15 minutes`() {
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(expiresIn = 299_999))
        }
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(expiresIn = 900_001))
        }
        assertEquals(300_000, loadConfig(config(expiresIn = 300_000)).jwt.expiresIn)
        assertEquals(900_000, loadConfig(config(expiresIn = 900_000)).jwt.expiresIn)
    }

    @Test
    fun `refresh lifetime must be positive and cover the access token lifetime`() {
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(refreshExpiresIn = 0))
        }
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(refreshExpiresIn = 599_999))
        }
        assertEquals(600_000, loadConfig(config(refreshExpiresIn = 600_000)).jwt.refreshExpiresIn)
    }

    @Test
    fun `rate limit defaults match the hardening plan`() {
        val rateLimit = loadConfig(config()).rateLimit

        assertEquals(900_000, rateLimit.login.windowMillis)
        assertEquals(5, rateLimit.login.maxFailures)
        assertEquals(900_000, rateLimit.login.lockMillis)
        assertEquals(900_000, rateLimit.login.ipWindowMillis)
        assertEquals(30, rateLimit.login.ipMaxFailures)
        assertEquals(3, rateLimit.register.limit)
        assertEquals(3_600_000, rateLimit.register.windowMillis)
        assertEquals(30, rateLimit.refresh.limit)
        assertEquals(60_000, rateLimit.refresh.windowMillis)
        assertEquals(120, rateLimit.api.authenticated.limit)
        assertEquals(60_000, rateLimit.api.authenticated.windowMillis)
        assertEquals(60, rateLimit.api.unauthenticated.limit)
        assertEquals(60_000, rateLimit.api.unauthenticated.windowMillis)
        assertEquals(300_000, rateLimit.cleanupIntervalMillis)
    }

    @Test
    fun `rate limit thresholds must be positive`() {
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(registerLimit = 0))
        }
    }

    @Test
    fun `password policy defaults match the hardening plan`() {
        val password = loadConfig(config()).password

        assertEquals(8, password.minLength)
        assertEquals(128, password.maxLength)
        assertEquals(600_000, password.iterations)
    }

    @Test
    fun `password policy validates bounds`() {
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(passwordMinLength = 0))
        }
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(passwordMinLength = 7))
        }
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(passwordMaxLength = 129))
        }
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(passwordMaxLength = 7))
        }
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(passwordIterations = 0))
        }
        assertEquals(1_000, loadConfig(config(env = "development", passwordIterations = 1_000)).password.iterations)
        assertEquals(1_000_000, loadConfig(config(passwordIterations = 1_000_000)).password.iterations)
    }

    @Test
    fun `production requires the planned PBKDF2 work factor`() {
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(passwordIterations = 599_999))
        }
        assertEquals(600_000, loadConfig(config(passwordIterations = 600_000)).password.iterations)
    }

    @Test
    fun `JSON body limit must be positive`() {
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(jsonMaxBytes = 0))
        }
        assertEquals(262_144, loadConfig(config()).requestBody.jsonMaxBytes)
    }

    @Test
    fun `upload request limit defaults above the file limit and is configurable`() {
        val defaults = loadConfig(config())
        assertEquals(2 * 1024 * 1024 + 64 * 1024, defaults.upload.maxRequestSizeBytes)

        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(uploadMaxRequestSizeBytes = 2 * 1024 * 1024))
        }
        assertEquals(
            3 * 1024 * 1024,
            loadConfig(config(uploadMaxRequestSizeBytes = 3 * 1024 * 1024)).upload.maxRequestSizeBytes,
        )
    }

    @Test
    fun `CORS allowlist is parsed and canonicalized`() {
        val cors =
            loadConfig(
                config(
                    allowedOrigins =
                        "https://app.example.com/, HTTPS://APP.EXAMPLE.COM, http://localhost:8080",
                ),
            ).cors

        assertEquals(listOf("https://app.example.com", "http://localhost:8080"), cors.allowedOrigins)
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(allowedOrigins = "https://*.example.com"))
        }
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(allowedOrigins = "https://app.example.com/path"))
        }

        val ipv6 =
            loadConfig(
                config(allowedOrigins = "http://[::1]:8080, http://[0:0:0:0:0:0:0:1]:8080"),
            ).cors
        assertEquals(listOf("http://[0:0:0:0:0:0:0:1]:8080"), ipv6.allowedOrigins)
    }

    @Test
    fun `trusted proxies are parsed and normalized`() {
        val loaded = loadConfig(config(trustedProxies = " 10.0.0.1, 2001:db8::1 "))

        assertEquals(setOf("10.0.0.1", "2001:db8:0:0:0:0:0:1"), loaded.trustedProxies)
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(trustedProxies = "http://proxy"))
        }
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(trustedProxies = "localhost"))
        }
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(trustedProxies = "10.0.0.1:8080"))
        }
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(trustedProxies = "10.0.0.0/8"))
        }
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(trustedProxies = "*"))
        }
    }

    @Test
    fun `transaction pagination defaults and validation`() {
        val defaults = loadConfig(config()).transactions
        assertEquals(100, defaults.defaultPageSize)
        assertEquals(500, defaults.maxPageSize)

        val custom =
            loadConfig(config(transactionsDefaultPageSize = 20, transactionsMaxPageSize = 50)).transactions
        assertEquals(20, custom.defaultPageSize)
        assertEquals(50, custom.maxPageSize)

        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(transactionsDefaultPageSize = 0))
        }
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(transactionsMaxPageSize = 0))
        }
        assertFailsWith<IllegalArgumentException> {
            loadConfig(config(transactionsDefaultPageSize = 501, transactionsMaxPageSize = 500))
        }
    }
}
