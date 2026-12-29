package com.yoke.gainful.server.feature.auth

import com.yoke.gainful.api.rest.AUTH_LOGIN
import com.yoke.gainful.api.rest.AUTH_PASSWORD_FORGOT
import com.yoke.gainful.api.rest.AUTH_PASSWORD_RESET
import com.yoke.gainful.api.rest.AUTH_PASSWORD_RESET_VERIFY
import com.yoke.gainful.api.rest.AUTH_REFRESH
import com.yoke.gainful.api.rest.AUTH_REGISTER
import com.yoke.gainful.api.rest.AUTH_REGISTER_RESEND
import com.yoke.gainful.api.rest.AUTH_REGISTER_START
import com.yoke.gainful.api.rest.AUTH_REGISTER_VERIFY
import com.yoke.gainful.api.rest.USERS_ME
import com.yoke.gainful.api.rest.USERS_SESSIONS
import com.yoke.gainful.server.DEFAULT_TEST_RATE_LIMIT_CONFIG
import com.yoke.gainful.server.TEST_PASSWORD_UTILS
import com.yoke.gainful.server.TEST_VERIFICATION_CODE
import com.yoke.gainful.server.app.RoutingConfig
import com.yoke.gainful.server.infra.config.RateLimitRule
import com.yoke.gainful.server.infra.database.EmailOutbox
import com.yoke.gainful.server.infra.database.EmailVerificationChallenges
import com.yoke.gainful.server.infra.database.LoginAttempts
import com.yoke.gainful.server.infra.database.PasswordResetTickets
import com.yoke.gainful.server.infra.database.RegistrationIntents
import com.yoke.gainful.server.infra.database.Transactions
import com.yoke.gainful.server.infra.database.UserSessions
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.infra.http.REQUEST_ID_HEADER
import com.yoke.gainful.server.infra.util.PasswordUtils
import com.yoke.gainful.server.installTestServer
import com.yoke.gainful.server.testRoutingConfig
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.contentType
import io.ktor.server.application.Application
import io.ktor.server.testing.testApplication
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.writeStringUtf8
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.uuid.Uuid

class AuthRoutesTest {
    private lateinit var database: Database
    private var now: Instant = Instant.parse("2026-01-01T00:00:00Z")

    @BeforeTest
    fun setup() {
        now = Instant.parse("2026-01-01T00:00:00Z")
        database = Database.connect("jdbc:h2:mem:test_${Uuid.random()};DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
        transaction(database) {
            SchemaUtils.create(
                Users,
                Transactions,
                UserSessions,
                LoginAttempts,
                RegistrationIntents,
                EmailVerificationChallenges,
                PasswordResetTickets,
                EmailOutbox,
            )
        }
    }

    @AfterTest
    fun teardown() {
        transaction(database) {
            SchemaUtils.drop(
                EmailOutbox,
                PasswordResetTickets,
                EmailVerificationChallenges,
                RegistrationIntents,
                LoginAttempts,
                UserSessions,
                Transactions,
                Users,
            )
        }
    }

    private fun Application.testModule(routingConfig: RoutingConfig = testRoutingConfig()) {
        installTestServer(routingConfig = routingConfig, clock = { now })
    }

    @Test
    fun `POST register creates user`() =
        testApplication {
            application { testModule() }

            val response = client.registerUser("testuser", email = "test@test.com")

            assertEquals(HttpStatusCode.Created, response.status)
            val body = response.bodyAsText()
            assertTrue(body.contains("userId"))
            transaction(database) {
                assertEquals("testuser", Users.selectAll().single()[Users.nickname])
            }
        }

    @Test
    fun `POST register returns client update required`() =
        testApplication {
            application { testModule() }

            val response =
                client.post(AUTH_REGISTER) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"username":"testuser","email":"test@test.com","password":"12345678"}""")
                }

            assertEquals(HttpStatusCode.Gone, response.status)
            assertEquals("CLIENT_UPDATE_REQUIRED", response.apiError()["code"]?.jsonPrimitive?.content)
        }

    @Test
    fun `registration start creates no user or session until verification`() =
        testApplication {
            application { testModule() }

            val response =
                client.post(AUTH_REGISTER_START) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"username":"testuser","email":"test@test.com","password":"12345678"}""")
                }

            assertEquals(HttpStatusCode.Accepted, response.status)
            assertEquals(0, userCount())
            assertEquals(0, sessionCount())
        }

    @Test
    fun `registration verify rejects a wrong code with remaining attempts`() =
        testApplication {
            application { testModule() }

            val start =
                client.post(AUTH_REGISTER_START) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"username":"testuser","email":"test@test.com","password":"12345678"}""")
                }
            val challengeId =
                Json.parseToJsonElement(start.bodyAsText())
                    .jsonObject["challengeId"]!!
                    .jsonPrimitive
                    .content
            val response =
                client.post(AUTH_REGISTER_VERIFY) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"challengeId":"$challengeId","code":"000000"}""")
                }

            assertEquals(HttpStatusCode.BadRequest, response.status)
            val error = response.apiError()
            assertEquals("VERIFICATION_INVALID", error["code"]?.jsonPrimitive?.content)
            assertEquals(4, error["attemptsRemaining"]?.jsonPrimitive?.content?.toInt())
            assertEquals(0, userCount())
            assertEquals(0, sessionCount())
        }

    @Test
    fun `registration resend is allowed after the cooldown`() =
        testApplication {
            application { testModule() }

            val start =
                client.post(AUTH_REGISTER_START) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"username":"testuser","email":"test@test.com","password":"12345678"}""")
                }
            val challengeId =
                Json.parseToJsonElement(start.bodyAsText())
                    .jsonObject["challengeId"]!!
                    .jsonPrimitive
                    .content
            now = now.plus(61.seconds)
            val resend =
                client.post(AUTH_REGISTER_RESEND) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"challengeId":"$challengeId"}""")
                }

            assertEquals(HttpStatusCode.Accepted, resend.status)
            assertEquals(
                challengeId,
                Json.parseToJsonElement(resend.bodyAsText())
                    .jsonObject["challengeId"]!!
                    .jsonPrimitive
                    .content,
            )
        }

    @Test
    fun `forgot password flow resets password and revokes all sessions`() =
        testApplication {
            application { testModule() }
            assertEquals(HttpStatusCode.Created, client.registerUser("testuser").status)

            val forgot =
                client.post(AUTH_PASSWORD_FORGOT) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"email":"testuser@test.com"}""")
                }
            assertEquals(HttpStatusCode.Accepted, forgot.status)
            val challengeId =
                Json.parseToJsonElement(forgot.bodyAsText())
                    .jsonObject["challengeId"]!!
                    .jsonPrimitive
                    .content
            val verify =
                client.post(AUTH_PASSWORD_RESET_VERIFY) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"challengeId":"$challengeId","code":"$TEST_VERIFICATION_CODE"}""")
                }
            assertEquals(HttpStatusCode.OK, verify.status)
            val resetTicket =
                Json.parseToJsonElement(verify.bodyAsText())
                    .jsonObject["resetTicket"]!!
                    .jsonPrimitive
                    .content
            val reset =
                client.post(AUTH_PASSWORD_RESET) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"resetTicket":"$resetTicket","newPassword":"NewPass@123"}""")
                }
            assertEquals(HttpStatusCode.NoContent, reset.status)
            val reused =
                client.post(AUTH_PASSWORD_RESET) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"resetTicket":"$resetTicket","newPassword":"AnotherPass@123"}""")
                }
            assertEquals(HttpStatusCode.BadRequest, reused.status)

            transaction(database) {
                assertTrue(UserSessions.selectAll().toList().all { it[UserSessions.isRevoked] })
            }
            assertEquals(HttpStatusCode.Unauthorized, client.login("testuser", "12345678").status)
            val loginResponse = client.login("testuser", "NewPass@123")
            assertEquals(HttpStatusCode.OK, loginResponse.status)
            val accessToken =
                Json.parseToJsonElement(loginResponse.bodyAsText())
                    .jsonObject["accessToken"]!!
                    .jsonPrimitive
                    .content
            val profileResponse =
                client.get(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer $accessToken")
                }
            assertEquals(HttpStatusCode.OK, profileResponse.status)
            val profile = Json.parseToJsonElement(profileResponse.bodyAsText()).jsonObject
            assertEquals(
                now.toEpochMilliseconds(),
                profile["passwordUpdatedAt"]?.jsonPrimitive?.content?.toLong(),
            )
        }

    @Test
    fun `forgot password returns generic response for unknown email`() =
        testApplication {
            application { testModule() }

            val forgot =
                client.post(AUTH_PASSWORD_FORGOT) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"email":"missing@test.com"}""")
                }
            assertEquals(HttpStatusCode.Accepted, forgot.status)
            val challengeId =
                Json.parseToJsonElement(forgot.bodyAsText())
                    .jsonObject["challengeId"]!!
                    .jsonPrimitive
                    .content
            val verify =
                client.post(AUTH_PASSWORD_RESET_VERIFY) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"challengeId":"$challengeId","code":"$TEST_VERIFICATION_CODE"}""")
                }
            assertEquals(HttpStatusCode.BadRequest, verify.status)
            assertEquals("VERIFICATION_INVALID", verify.apiError()["code"]?.jsonPrimitive?.content)
        }

    @Test
    fun `register stores structured device metadata and returns it in session list`() =
        testApplication {
            application { testModule() }

            val installationId = Uuid.random()
            val startResponse =
                client.post(AUTH_REGISTER_START) {
                    contentType(ContentType.Application.Json)
                    setBody(
                        """
                        {
                          "username": "deviceuser",
                          "email": "device@test.com",
                          "password": "12345678",
                          "device": {
                            "installationId": "$installationId",
                            "platform": "android",
                            "model": " Pixel   8 ",
                            "osVersion": "15",
                            "appVersion": "1.3.5"
                          }
                        }
                        """.trimIndent(),
                    )
                }
            assertEquals(HttpStatusCode.Accepted, startResponse.status)
            val challengeId =
                Json.parseToJsonElement(startResponse.bodyAsText())
                    .jsonObject["challengeId"]!!
                    .jsonPrimitive
                    .content
            val registerResponse =
                client.post(AUTH_REGISTER_VERIFY) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"challengeId":"$challengeId","code":"$TEST_VERIFICATION_CODE"}""")
                }
            assertEquals(HttpStatusCode.Created, registerResponse.status)
            val token =
                Json.parseToJsonElement(registerResponse.bodyAsText())
                    .jsonObject["accessToken"]
                    ?.jsonPrimitive
                    ?.content
            assertNotNull(token)

            val sessionsResponse =
                client.get(USERS_SESSIONS) {
                    header(HttpHeaders.Authorization, "Bearer $token")
                }

            assertEquals(HttpStatusCode.OK, sessionsResponse.status)
            val body = sessionsResponse.bodyAsText()
            assertTrue(body.contains("\"installationId\":\"$installationId\""))
            assertTrue(body.contains("\"platform\":\"android\""))
            assertTrue(body.contains("\"model\":\"Pixel 8\""))
            transaction(database) {
                val row = UserSessions.selectAll().single()
                assertEquals(installationId, row[UserSessions.deviceInstallationId])
                assertEquals("android", row[UserSessions.devicePlatform])
                assertEquals("Pixel 8", row[UserSessions.deviceModel])
                assertEquals("15", row[UserSessions.deviceOsVersion])
                assertEquals("1.3.5", row[UserSessions.deviceAppVersion])
            }
        }

    @Test
    fun `login stores structured device metadata`() =
        testApplication {
            application { testModule() }
            assertEquals(HttpStatusCode.Created, client.registerUser("deviceuser").status)

            val installationId = Uuid.random()
            val response =
                client.post(AUTH_LOGIN) {
                    contentType(ContentType.Application.Json)
                    setBody(
                        """
                        {
                          "username": "deviceuser",
                          "password": "12345678",
                          "device": {
                            "installationId": "$installationId",
                            "platform": "ios",
                            "model": "iPhone",
                            "osVersion": "18.1",
                            "appVersion": "1.3.5"
                          }
                        }
                        """.trimIndent(),
                    )
                }

            assertEquals(HttpStatusCode.OK, response.status)
            transaction(database) {
                val row =
                    UserSessions.selectAll()
                        .where { UserSessions.deviceInstallationId eq installationId }
                        .single()
                assertEquals("ios", row[UserSessions.devicePlatform])
                assertEquals("iPhone", row[UserSessions.deviceModel])
                assertEquals("18.1", row[UserSessions.deviceOsVersion])
                assertEquals("1.3.5", row[UserSessions.deviceAppVersion])
            }
        }

    @Test
    fun `login accepts an overlong user agent`() =
        testApplication {
            application { testModule() }
            assertEquals(HttpStatusCode.Created, client.registerUser("deviceuser").status)

            val response =
                client.post(AUTH_LOGIN) {
                    header(HttpHeaders.UserAgent, "a".repeat(600))
                    contentType(ContentType.Application.Json)
                    setBody("""{"username":"deviceuser","password":"12345678"}""")
                }

            assertEquals(HttpStatusCode.OK, response.status)
            transaction(database) {
                val storedLengths =
                    UserSessions.selectAll().toList().mapNotNull { row ->
                        row[UserSessions.deviceInfo]?.length
                    }
                assertTrue(500 in storedLengths)
            }
        }

    @Test
    fun `registered profile defaults nickname to username`() =
        testApplication {
            application { testModule() }

            val registerResponse = client.registerUser("TestUser")
            assertEquals(HttpStatusCode.Created, registerResponse.status)
            val accessToken =
                Json.parseToJsonElement(registerResponse.bodyAsText())
                    .jsonObject["accessToken"]
                    ?.jsonPrimitive
                    ?.content
            assertNotNull(accessToken)

            val profileResponse =
                client.get(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer $accessToken")
                }

            assertEquals(HttpStatusCode.OK, profileResponse.status)
            val profile = Json.parseToJsonElement(profileResponse.bodyAsText()).jsonObject
            assertEquals("TestUser", profile["username"]?.jsonPrimitive?.content)
            assertEquals("TestUser", profile["nickname"]?.jsonPrimitive?.content)
            assertEquals(now.toEpochMilliseconds(), profile["emailVerifiedAt"]?.jsonPrimitive?.content?.toLong())
            assertEquals(now.toEpochMilliseconds(), profile["passwordUpdatedAt"]?.jsonPrimitive?.content?.toLong())
            assertEquals("FAIR", profile["passwordStrength"]?.jsonPrimitive?.content)
        }

    @Test
    fun `POST register with duplicate username returns 409`() =
        testApplication {
            application { testModule() }

            client.registerUser("testuser", email = "test@test.com")
            val response = client.registerUser("testuser", email = "other@test.com")

            assertEquals(HttpStatusCode.Conflict, response.status)
        }

    @Test
    fun `POST register enforces password length`() =
        testApplication {
            application { testModule() }

            val tooShort = client.registerUser("shortpw", password = "1234567")
            assertEquals(HttpStatusCode.BadRequest, tooShort.status)
            assertEquals("VALIDATION_ERROR", tooShort.apiError()["code"]?.jsonPrimitive?.content)

            val tooLong = client.registerUser("longpw", password = "a".repeat(129))
            assertEquals(HttpStatusCode.BadRequest, tooLong.status)
            assertEquals("VALIDATION_ERROR", tooLong.apiError()["code"]?.jsonPrimitive?.content)

            val minimum = client.registerUser("minpw", password = "12345678")
            assertEquals(HttpStatusCode.Created, minimum.status)
        }

    @Test
    fun `POST register validates username and email`() =
        testApplication {
            application { testModule() }

            val invalidUsername =
                client.registerUser("bad name")
            assertEquals(HttpStatusCode.BadRequest, invalidUsername.status)
            assertEquals("VALIDATION_ERROR", invalidUsername.apiError()["code"]?.jsonPrimitive?.content)

            val invalidEmail =
                client.registerUser("validuser", email = "not-an-email")
            assertEquals(HttpStatusCode.BadRequest, invalidEmail.status)
            assertEquals("VALIDATION_ERROR", invalidEmail.apiError()["code"]?.jsonPrimitive?.content)
        }

    @Test
    fun `POST register start returns field conflict details for normalized duplicates`() =
        testApplication {
            application { testModule() }

            assertEquals(HttpStatusCode.Created, client.registerUser("TestUser", email = "Test@Test.com").status)
            val intentsBefore = registrationIntentCount()
            val challengesBefore = verificationChallengeCount()
            val outboxBefore = emailOutboxCount()

            val usernameConflict = client.registerUser("testuser", email = "other@test.com")
            val emailConflict = client.registerUser("otheruser", email = " test@test.com ")

            assertEquals(HttpStatusCode.Conflict, usernameConflict.status)
            assertEquals(HttpStatusCode.Conflict, emailConflict.status)
            assertEquals("REGISTRATION_CONFLICT", usernameConflict.apiError()["code"]?.jsonPrimitive?.content)
            assertEquals("REGISTRATION_CONFLICT", emailConflict.apiError()["code"]?.jsonPrimitive?.content)
            val usernameMessage = usernameConflict.apiError()["message"]?.jsonPrimitive?.content
            val emailMessage = emailConflict.apiError()["message"]?.jsonPrimitive?.content
            assertEquals("Username or email already exists", usernameMessage)
            assertEquals(usernameMessage, emailMessage)
            val usernameDetails = usernameConflict.apiError()["conflict"]?.jsonObject
            assertEquals(false, usernameDetails?.get("emailRegistered")?.jsonPrimitive?.content?.toBoolean())
            assertEquals(true, usernameDetails?.get("usernameRegistered")?.jsonPrimitive?.content?.toBoolean())
            val emailDetails = emailConflict.apiError()["conflict"]?.jsonObject
            assertEquals(true, emailDetails?.get("emailRegistered")?.jsonPrimitive?.content?.toBoolean())
            assertEquals(false, emailDetails?.get("usernameRegistered")?.jsonPrimitive?.content?.toBoolean())
            assertEquals(intentsBefore, registrationIntentCount())
            assertEquals(challengesBefore, verificationChallengeCount())
            assertEquals(outboxBefore, emailOutboxCount())
        }

    @Test
    fun `POST login accepts email as identifier`() =
        testApplication {
            application { testModule() }
            assertEquals(HttpStatusCode.Created, client.registerUser("emailuser", email = "Email@Example.com").status)

            val response = client.login("  EMAIL@example.com  ", "12345678")

            assertEquals(HttpStatusCode.OK, response.status)
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            assertEquals("emailuser", body["username"]?.jsonPrimitive?.content)
        }

    @Test
    fun `POST register verify returns conflict details when another account wins the race`() =
        testApplication {
            application { testModule() }
            val start =
                client.post(AUTH_REGISTER_START) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"username":"raceuser","email":"race@test.com","password":"12345678"}""")
                }
            assertEquals(HttpStatusCode.Accepted, start.status)
            val challengeId =
                Json.parseToJsonElement(start.bodyAsText())
                    .jsonObject["challengeId"]!!
                    .jsonPrimitive
                    .content
            transaction(database) {
                Users.insert {
                    it[id] = Uuid.random()
                    it[username] = "winner"
                    it[usernameNormalized] = "winner"
                    it[email] = "race@test.com"
                    it[emailNormalized] = "race@test.com"
                    it[passwordHash] = TEST_PASSWORD_UTILS.hashPassword("12345678")
                }
            }

            val verify =
                client.post(AUTH_REGISTER_VERIFY) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"challengeId":"$challengeId","code":"$TEST_VERIFICATION_CODE"}""")
                }

            assertEquals(HttpStatusCode.Conflict, verify.status)
            val error = verify.apiError()
            assertEquals("REGISTRATION_CONFLICT", error["code"]?.jsonPrimitive?.content)
            val conflict = error["conflict"]?.jsonObject
            assertEquals(true, conflict?.get("emailRegistered")?.jsonPrimitive?.content?.toBoolean())
            assertEquals(false, conflict?.get("usernameRegistered")?.jsonPrimitive?.content?.toBoolean())
        }

    @Test
    fun `POST login uses the same message for missing user and wrong password`() =
        testApplication {
            application { testModule() }
            client.registerUser("testuser")

            val wrongPassword = client.login("testuser", "wrong")
            val missingUser = client.login("missing", "wrong")

            assertEquals(HttpStatusCode.Unauthorized, wrongPassword.status)
            assertEquals(HttpStatusCode.Unauthorized, missingUser.status)
            assertEquals(
                "Invalid username or password",
                wrongPassword.apiError()["message"]?.jsonPrimitive?.content,
            )
            assertEquals(
                wrongPassword.apiError()["message"]?.jsonPrimitive?.content,
                missingUser.apiError()["message"]?.jsonPrimitive?.content,
            )
        }

    @Test
    fun `POST login rejects passwords over the maximum length`() =
        testApplication {
            application { testModule() }
            client.registerUser("testuser")

            val response = client.login("testuser", "a".repeat(129))

            assertEquals(HttpStatusCode.BadRequest, response.status)
            assertEquals("VALIDATION_ERROR", response.apiError()["code"]?.jsonPrimitive?.content)
        }

    @Test
    fun `POST login accepts a legacy six character password and rehashes it`() =
        testApplication {
            application { testModule() }
            val userId = Uuid.random()
            val oldHash = PasswordUtils(500).hashPassword("123456")
            transaction(database) {
                Users.insert {
                    it[id] = userId
                    it[username] = "legacy"
                    it[usernameNormalized] = "legacy"
                    it[email] = "legacy@test.com"
                    it[emailNormalized] = "legacy@test.com"
                    it[passwordHash] = oldHash
                }
            }

            val response = client.login("legacy", "123456")

            assertEquals(HttpStatusCode.OK, response.status)
            val storedHash =
                transaction(database) {
                    Users.selectAll().where { Users.id eq userId }.single()[Users.passwordHash]
                }
            assertEquals(TEST_PASSWORD_UTILS.iterations, storedHash.substringBefore(':').toInt())
        }

    @Test
    fun `POST login with valid credentials returns token`() =
        testApplication {
            application { testModule() }

            client.registerUser("testuser")

            val response =
                client.post(AUTH_LOGIN) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"username":"testuser","password":"12345678"}""")
                }

            assertEquals(HttpStatusCode.OK, response.status)
            val body = response.bodyAsText()
            assertTrue(body.contains("accessToken"))
        }

    @Test
    fun `POST login with wrong password returns 401`() =
        testApplication {
            application { testModule() }

            client.registerUser("testuser")

            val response =
                client.post(AUTH_LOGIN) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"username":"testuser","password":"wrong"}""")
                }

            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    @Test
    fun `POST refresh rotates tokens and rejects old token reuse`() =
        testApplication {
            application { testModule() }

            val registerResponse = client.registerUser("testuser")
            val refreshToken =
                Json.parseToJsonElement(registerResponse.bodyAsText())
                    .jsonObject["refreshToken"]!!
                    .jsonPrimitive
                    .content

            val refreshResponse =
                client.post(AUTH_REFRESH) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"refreshToken":"$refreshToken"}""")
                }

            assertEquals(HttpStatusCode.OK, refreshResponse.status)
            val body = Json.parseToJsonElement(refreshResponse.bodyAsText()).jsonObject
            val newRefreshToken = body["refreshToken"]!!.jsonPrimitive.content
            assertTrue(newRefreshToken != refreshToken)

            val reuseResponse =
                client.post(AUTH_REFRESH) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"refreshToken":"$refreshToken"}""")
                }
            assertEquals(HttpStatusCode.Unauthorized, reuseResponse.status)

            val revokedResponse =
                client.post(AUTH_REFRESH) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"refreshToken":"$newRefreshToken"}""")
                }
            assertEquals(HttpStatusCode.Unauthorized, revokedResponse.status)
        }

    @Test
    fun `POST refresh with access token returns 401`() =
        testApplication {
            application { testModule() }

            val registerResponse = client.registerUser("testuser")
            val accessToken =
                Json.parseToJsonElement(registerResponse.bodyAsText())
                    .jsonObject["accessToken"]!!
                    .jsonPrimitive
                    .content

            val response =
                client.post(AUTH_REFRESH) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"refreshToken":"$accessToken"}""")
                }

            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    @Test
    fun `POST refresh after logout returns 401`() =
        testApplication {
            application { testModule() }

            val registerResponse = client.registerUser("testuser")
            val body = Json.parseToJsonElement(registerResponse.bodyAsText()).jsonObject
            val accessToken = body["accessToken"]!!.jsonPrimitive.content
            val refreshToken = body["refreshToken"]!!.jsonPrimitive.content

            val logoutResponse =
                client.delete(USERS_SESSIONS) {
                    header(HttpHeaders.Authorization, "Bearer $accessToken")
                }
            assertEquals(HttpStatusCode.OK, logoutResponse.status)

            val refreshResponse =
                client.post(AUTH_REFRESH) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"refreshToken":"$refreshToken"}""")
                }
            assertEquals(HttpStatusCode.Unauthorized, refreshResponse.status)
        }

    @Test
    fun `login locks after five failures and unlocks after lock expiry`() =
        testApplication {
            application { testModule() }
            client.registerUser("testuser")

            repeat(5) {
                val response = client.login("TestUser", "wrong")
                assertEquals(HttpStatusCode.Unauthorized, response.status)
            }

            val locked = client.login("testuser", "12345678")
            assertEquals(HttpStatusCode.TooManyRequests, locked.status)
            assertEquals("900", locked.headers[HttpHeaders.RetryAfter])
            val error = locked.apiError()
            assertEquals("RATE_LIMITED", error["code"]?.jsonPrimitive?.content)
            assertEquals(locked.headers[REQUEST_ID_HEADER], error["requestId"]?.jsonPrimitive?.content)
            assertEquals(1, sessionCount())
            assertEquals(5, accountFailureCount())

            now = now.plus(15.minutes)

            val unlocked = client.login("testuser", "12345678")
            assertEquals(HttpStatusCode.OK, unlocked.status)
            assertEquals(0, accountFailureCount())
            assertEquals(2, sessionCount())
        }

    @Test
    fun `successful login resets account failure count`() =
        testApplication {
            application { testModule() }
            client.registerUser("testuser")

            repeat(4) {
                assertEquals(HttpStatusCode.Unauthorized, client.login("testuser", "wrong").status)
            }
            assertEquals(HttpStatusCode.OK, client.login("testuser", "12345678").status)
            repeat(4) {
                assertEquals(HttpStatusCode.Unauthorized, client.login("testuser", "wrong").status)
            }
            assertEquals(HttpStatusCode.OK, client.login("testuser", "12345678").status)
        }

    @Test
    fun `login IP total blocks all accounts and successful login does not reset it`() =
        testApplication {
            application { testModule() }
            client.registerUser("testuser")

            repeat(29) { index ->
                assertEquals(HttpStatusCode.Unauthorized, client.login("missing$index", "wrong").status)
            }
            assertEquals(HttpStatusCode.OK, client.login("testuser", "12345678").status)
            assertEquals(HttpStatusCode.Unauthorized, client.login("another", "wrong").status)

            val locked = client.login("testuser", "12345678")
            assertEquals(HttpStatusCode.TooManyRequests, locked.status)
            assertEquals("900", locked.headers[HttpHeaders.RetryAfter])
            assertEquals("RATE_LIMITED", locked.apiError()["code"]?.jsonPrimitive?.content)
        }

    @Test
    fun `register is rate limited per IP`() =
        testApplication {
            application { testModule() }

            repeat(3) { index ->
                assertEquals(HttpStatusCode.Created, client.registerUser("user$index").status)
            }
            val limited = client.registerUser("user3")

            assertEquals(HttpStatusCode.TooManyRequests, limited.status)
            assertEquals("RATE_LIMITED", limited.apiError()["code"]?.jsonPrimitive?.content)
            val retryAfter = limited.headers[HttpHeaders.RetryAfter]?.toLongOrNull()
            assertNotNull(retryAfter)
            assertTrue(retryAfter > 0)
        }

    @Test
    fun `refresh is rate limited per IP`() =
        testApplication {
            application { testModule() }

            repeat(30) {
                val response =
                    client.post(AUTH_REFRESH) {
                        contentType(ContentType.Application.Json)
                        setBody("""{"refreshToken":"invalid"}""")
                    }
                assertEquals(HttpStatusCode.Unauthorized, response.status)
            }
            val limited =
                client.post(AUTH_REFRESH) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"refreshToken":"invalid"}""")
                }

            assertEquals(HttpStatusCode.TooManyRequests, limited.status)
            assertEquals("RATE_LIMITED", limited.apiError()["code"]?.jsonPrimitive?.content)
        }

    @Test
    fun `JSON body over limit returns payload too large`() =
        testApplication {
            application { testModule() }
            val body = """{"username":"testuser","password":"${"a".repeat(256 * 1024)}"}"""

            val response =
                client.post(AUTH_LOGIN) {
                    contentType(ContentType.Application.Json)
                    setBody(body)
                }

            assertEquals(HttpStatusCode.PayloadTooLarge, response.status)
            assertEquals("PAYLOAD_TOO_LARGE", response.apiError()["code"]?.jsonPrimitive?.content)
        }

    @Test
    fun `chunked JSON body over limit returns payload too large`() =
        testApplication {
            application { testModule() }
            val body = """{"username":"testuser","password":"${"a".repeat(256 * 1024)}"}"""

            val response =
                client.post(AUTH_LOGIN) {
                    contentType(ContentType.Application.Json)
                    setBody(
                        object : OutgoingContent.WriteChannelContent() {
                            override suspend fun writeTo(channel: ByteWriteChannel) {
                                channel.writeStringUtf8(body)
                            }
                        },
                    )
                }

            assertEquals(HttpStatusCode.PayloadTooLarge, response.status)
            assertEquals("PAYLOAD_TOO_LARGE", response.apiError()["code"]?.jsonPrimitive?.content)
        }

    @Test
    fun `verification endpoints are rate limited per IP`() =
        testApplication {
            val rateLimit =
                DEFAULT_TEST_RATE_LIMIT_CONFIG.copy(
                    verification = RateLimitRule(limit = 1, windowMillis = 60_000),
                )
            application { testModule(testRoutingConfig(rateLimit = rateLimit)) }

            val start =
                client.post(AUTH_REGISTER_START) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"username":"testuser","email":"test@test.com","password":"12345678"}""")
                }
            val challengeId =
                Json.parseToJsonElement(start.bodyAsText())
                    .jsonObject["challengeId"]!!
                    .jsonPrimitive
                    .content
            val first =
                client.post(AUTH_REGISTER_VERIFY) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"challengeId":"$challengeId","code":"000000"}""")
                }
            assertEquals(HttpStatusCode.BadRequest, first.status)
            val second =
                client.post(AUTH_REGISTER_VERIFY) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"challengeId":"$challengeId","code":"000000"}""")
                }
            assertEquals(HttpStatusCode.TooManyRequests, second.status)
            assertEquals("RATE_LIMITED", second.apiError()["code"]?.jsonPrimitive?.content)
        }

    private suspend fun HttpClient.registerUser(
        username: String,
        password: String = "12345678",
        email: String = "$username@test.com",
    ): HttpResponse {
        val start =
            post(AUTH_REGISTER_START) {
                contentType(ContentType.Application.Json)
                setBody("""{"username":"$username","email":"$email","password":"$password"}""")
            }
        if (start.status != HttpStatusCode.Accepted) return start
        val challengeId =
            Json.parseToJsonElement(start.bodyAsText())
                .jsonObject["challengeId"]!!
                .jsonPrimitive
                .content
        return post(AUTH_REGISTER_VERIFY) {
            contentType(ContentType.Application.Json)
            setBody("""{"challengeId":"$challengeId","code":"$TEST_VERIFICATION_CODE"}""")
        }
    }

    private suspend fun HttpClient.login(username: String, password: String): HttpResponse =
        post(AUTH_LOGIN) {
            contentType(ContentType.Application.Json)
            setBody("""{"username":"$username","password":"$password"}""")
        }

    private suspend fun HttpResponse.apiError(): JsonObject =
        Json.parseToJsonElement(bodyAsText()).jsonObject

    private fun sessionCount(): Int =
        transaction(database) {
            UserSessions.selectAll().toList().size
        }

    private fun userCount(): Int =
        transaction(database) {
            Users.selectAll().toList().size
        }

    private fun accountFailureCount(): Int =
        transaction(database) {
            LoginAttempts.selectAll()
                .where { LoginAttempts.scope eq "login_account" }
                .toList()
                .sumOf { it[LoginAttempts.failureCount] }
        }

    private fun registrationIntentCount(): Int =
        transaction(database) {
            RegistrationIntents.selectAll().count().toInt()
        }

    private fun verificationChallengeCount(): Int =
        transaction(database) {
            EmailVerificationChallenges.selectAll().count().toInt()
        }

    private fun emailOutboxCount(): Int =
        transaction(database) {
            EmailOutbox.selectAll().count().toInt()
        }
}
