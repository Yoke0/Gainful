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
            )
        if (secret != null) {
            values += "jwt.secret" to secret
        }
        if (env != null) {
            values += "app.env" to env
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
}
