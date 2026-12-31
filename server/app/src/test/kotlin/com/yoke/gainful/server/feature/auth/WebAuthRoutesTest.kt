package com.yoke.gainful.server.feature.auth

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.yoke.gainful.api.rest.WEB_AUTH_COMMIT
import com.yoke.gainful.api.rest.WEB_AUTH_LOGIN
import com.yoke.gainful.api.rest.WEB_AUTH_LOGOUT
import com.yoke.gainful.api.rest.WEB_AUTH_REFRESH
import com.yoke.gainful.api.rest.WEB_COOKIE_REFRESH_PLACEHOLDER
import com.yoke.gainful.server.TEST_TOKEN_CONFIG
import com.yoke.gainful.server.infra.config.WebSessionConfig
import com.yoke.gainful.server.infra.database.LoginAttempts
import com.yoke.gainful.server.infra.database.UserSessions
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.installTestServer
import com.yoke.gainful.server.testPasswordHash
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import java.util.Date
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.uuid.Uuid

class WebAuthRoutesTest {
    private lateinit var database: Database
    private lateinit var userId: Uuid

    @BeforeTest
    fun setup() {
        database = Database.connect("jdbc:h2:mem:web_auth_${Uuid.random()};DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
        transaction(database) {
            SchemaUtils.create(Users, UserSessions, LoginAttempts)
        }
        userId = Uuid.random()
        transaction(database) {
            Users.insert {
                it[id] = userId
                it[username] = "webuser"
                it[usernameNormalized] = "webuser"
                it[email] = "web@test.com"
                it[emailNormalized] = "web@test.com"
                it[passwordHash] = testPasswordHash("12345678")
            }
        }
    }

    @AfterTest
    fun teardown() {
        transaction(database) {
            SchemaUtils.drop(LoginAttempts, UserSessions, Users)
        }
    }

    @Test
    fun `web login stages the session without setting cookies`() =
        testApplication {
            application { installTestServer() }

            val response = client.webLogin()

            assertEquals(HttpStatusCode.OK, response.status)
            assertTrue(response.headers.getAll(HttpHeaders.SetCookie).orEmpty().isEmpty())
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            assertEquals(
                WEB_COOKIE_REFRESH_PLACEHOLDER,
                body["refreshToken"]!!.jsonPrimitive.content,
            )
        }

    @Test
    fun `web commit sets http-only strict cookies`() =
        testApplication {
            application { installTestServer() }

            val login = client.webLogin()
            val commit = client.commitWebSession(login.accessToken())

            assertEquals(HttpStatusCode.NoContent, commit.status)
            val cookies = commit.headers.getAll(HttpHeaders.SetCookie).orEmpty()
            val accessCookie = cookies.single { it.startsWith("$WEB_ACCESS_COOKIE=") }
            val refreshCookie = cookies.single { it.startsWith("$WEB_REFRESH_COOKIE=") }
            assertTrue(accessCookie.contains("HttpOnly"))
            assertTrue(accessCookie.contains("SameSite=Strict"))
            assertTrue(accessCookie.contains("Path=/api"))
            assertTrue(refreshCookie.contains("HttpOnly"))
            assertTrue(refreshCookie.contains("SameSite=Strict"))
            assertTrue(refreshCookie.contains("Path=/api/web/auth"))
            assertFalse(accessCookie.contains("Secure"))
        }

    @Test
    fun `cross-origin web login is rejected`() =
        testApplication {
            application { installTestServer() }

            val response = client.webLogin(origin = "https://evil.example")

            assertEquals(HttpStatusCode.Forbidden, response.status)
        }

    @Test
    fun `cross-origin web commit is rejected`() =
        testApplication {
            application { installTestServer() }

            val login = client.webLogin()
            val response = client.commitWebSession(login.accessToken(), origin = "https://evil.example")

            assertEquals(HttpStatusCode.Forbidden, response.status)
        }

    @Test
    fun `web commit requires a valid staged access token`() =
        testApplication {
            application { installTestServer() }

            val response = client.commitWebSession("invalid")

            assertEquals(HttpStatusCode.Unauthorized, response.status)
            assertTrue(response.headers.getAll(HttpHeaders.SetCookie).orEmpty().isEmpty())
        }

    @Test
    fun `web refresh rotates the refresh cookie and rejects reuse`() =
        testApplication {
            application { installTestServer() }

            val commit = client.webLoginAndCommit()
            val refreshToken = commit.cookie(WEB_REFRESH_COOKIE)!!
            val refresh =
                client.post(WEB_AUTH_REFRESH) {
                    header(HttpHeaders.Origin, "http://localhost")
                    header(HttpHeaders.Cookie, "$WEB_REFRESH_COOKIE=$refreshToken")
                }

            assertEquals(HttpStatusCode.OK, refresh.status)
            assertTrue(refresh.cookie(WEB_REFRESH_COOKIE) != refreshToken)

            val reused =
                client.post(WEB_AUTH_REFRESH) {
                    header(HttpHeaders.Origin, "http://localhost")
                    header(HttpHeaders.Cookie, "$WEB_REFRESH_COOKIE=$refreshToken")
                }

            assertEquals(HttpStatusCode.Unauthorized, reused.status)
        }

    @Test
    fun `web logout revokes the session when the access cookie is expired`() =
        testApplication {
            application { installTestServer() }

            val commit = client.webLoginAndCommit()
            val refreshToken = commit.cookie(WEB_REFRESH_COOKIE)!!
            val sessionId = transaction(database) { UserSessions.selectAll().single()[UserSessions.id] }
            val expiredAccess = expiredAccessToken(sessionId)

            val logout =
                client.post(WEB_AUTH_LOGOUT) {
                    header(HttpHeaders.Origin, "http://localhost")
                    header(
                        HttpHeaders.Cookie,
                        "$WEB_ACCESS_COOKIE=$expiredAccess; $WEB_REFRESH_COOKIE=$refreshToken",
                    )
                }

            assertEquals(HttpStatusCode.NoContent, logout.status)
            val revoked =
                transaction(database) {
                    UserSessions.selectAll().single()[UserSessions.isRevoked]
                }
            assertTrue(revoked)
        }

    @Test
    fun `web logout still clears cookies when credentials are invalid`() =
        testApplication {
            application {
                installTestServer(webSession = WebSessionConfig(secureCookies = false))
            }

            val logout =
                client.post(WEB_AUTH_LOGOUT) {
                    header(HttpHeaders.Origin, "http://localhost")
                    header(HttpHeaders.Cookie, "$WEB_ACCESS_COOKIE=invalid; $WEB_REFRESH_COOKIE=invalid")
                }

            assertEquals(HttpStatusCode.NoContent, logout.status)
            val cookies = logout.headers.getAll(HttpHeaders.SetCookie).orEmpty()
            assertTrue(cookies.any { it.startsWith("$WEB_ACCESS_COOKIE=;") && it.contains("Max-Age=0") })
            assertTrue(cookies.any { it.startsWith("$WEB_REFRESH_COOKIE=;") && it.contains("Max-Age=0") })
        }

    private suspend fun HttpClient.webLogin(origin: String = "http://localhost"): HttpResponse =
        post(WEB_AUTH_LOGIN) {
            header(HttpHeaders.Origin, origin)
            contentType(ContentType.Application.Json)
            setBody("""{"username":"webuser","password":"12345678"}""")
        }

    private suspend fun HttpClient.commitWebSession(
        accessToken: String,
        origin: String = "http://localhost",
    ): HttpResponse =
        post(WEB_AUTH_COMMIT) {
            header(HttpHeaders.Origin, origin)
            header(HttpHeaders.Authorization, "Bearer $accessToken")
        }

    private suspend fun HttpClient.webLoginAndCommit(origin: String = "http://localhost"): HttpResponse {
        val login = webLogin(origin)
        val commit = commitWebSession(login.accessToken(), origin)
        assertEquals(HttpStatusCode.NoContent, commit.status)
        return commit
    }

    private suspend fun HttpResponse.accessToken(): String =
        Json
            .parseToJsonElement(bodyAsText())
            .jsonObject["accessToken"]!!
            .jsonPrimitive
            .content

    private fun HttpResponse.cookie(name: String): String? =
        headers
            .getAll(HttpHeaders.SetCookie)
            .orEmpty()
            .firstOrNull { it.startsWith("$name=") }
            ?.substringAfter("$name=")
            ?.substringBefore(';')

    private fun expiredAccessToken(sessionId: Uuid): String =
        JWT
            .create()
            .withAudience(TEST_TOKEN_CONFIG.audience)
            .withIssuer(TEST_TOKEN_CONFIG.issuer)
            .withExpiresAt(Date(Clock.System.now().minus(1.minutes).toEpochMilliseconds()))
            .withSubject(userId.toString())
            .withClaim("sid", sessionId.toString())
            .withClaim("username", "webuser")
            .withClaim("type", "access")
            .sign(Algorithm.HMAC256(TEST_TOKEN_CONFIG.secret))
}
