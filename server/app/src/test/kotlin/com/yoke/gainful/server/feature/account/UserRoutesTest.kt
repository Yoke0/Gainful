package com.yoke.gainful.server.feature.account

import com.yoke.gainful.api.rest.ApiPaths
import com.yoke.gainful.api.rest.AvatarHistoryResponse
import com.yoke.gainful.api.rest.AvatarResponse
import com.yoke.gainful.api.rest.USERS_AVATAR
import com.yoke.gainful.api.rest.USERS_AVATAR_HISTORY
import com.yoke.gainful.api.rest.USERS_ME
import com.yoke.gainful.api.rest.USERS_ME_EMAIL_START
import com.yoke.gainful.api.rest.USERS_ME_EMAIL_VERIFY
import com.yoke.gainful.api.rest.USERS_ME_EMAIL_VERIFY_NEW
import com.yoke.gainful.api.rest.USERS_ME_EMAIL_VERIFY_OLD
import com.yoke.gainful.api.rest.USERS_ME_EMAIL_VERIFY_START
import com.yoke.gainful.api.rest.USERS_ME_PASSWORD
import com.yoke.gainful.api.rest.USERS_SESSIONS
import com.yoke.gainful.server.DEFAULT_TEST_RATE_LIMIT_CONFIG
import com.yoke.gainful.server.TEST_PASSWORD_UTILS
import com.yoke.gainful.server.TEST_TOKEN_CONFIG
import com.yoke.gainful.server.TEST_VERIFICATION_CODE
import com.yoke.gainful.server.TestImages
import com.yoke.gainful.server.app.RoutingConfig
import com.yoke.gainful.server.infra.config.RateLimitRule
import com.yoke.gainful.server.infra.config.UploadConfig
import com.yoke.gainful.server.infra.database.EmailOutbox
import com.yoke.gainful.server.infra.database.EmailVerificationChallenges
import com.yoke.gainful.server.infra.database.Files
import com.yoke.gainful.server.infra.database.LoginAttempts
import com.yoke.gainful.server.infra.database.PasswordResetTickets
import com.yoke.gainful.server.infra.database.RegistrationIntents
import com.yoke.gainful.server.infra.database.Transactions
import com.yoke.gainful.server.infra.database.UserSessions
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.infra.http.REQUEST_ID_HEADER
import com.yoke.gainful.server.infra.security.token.JwtTokenService
import com.yoke.gainful.server.infra.security.token.TokenClaim
import com.yoke.gainful.server.infra.security.token.TokenConfig
import com.yoke.gainful.server.infra.security.token.TokenService
import com.yoke.gainful.server.installTestServer
import com.yoke.gainful.server.testPasswordHash
import com.yoke.gainful.server.testRoutingConfig
import io.ktor.client.request.delete
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.testing.testApplication
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import java.awt.Color
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlin.uuid.Uuid
import java.util.TimeZone as JvmTimeZone

class UserRoutesTest {
    private val json = Json { ignoreUnknownKeys = true }
    private var now: Instant = Clock.System.now()

    private lateinit var database: Database
    private lateinit var tokenService: TokenService
    private lateinit var tokenConfig: TokenConfig
    private lateinit var testUserId: Uuid
    private lateinit var testSessionId: Uuid
    private lateinit var testToken: String
    private lateinit var uploadDir: File

    @BeforeTest
    fun setup() {
        now = Clock.System.now()
        database = Database.connect("jdbc:h2:mem:test_${Uuid.random()};DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
        transaction(database) {
            SchemaUtils.create(
                Users,
                Files,
                Transactions,
                UserSessions,
                LoginAttempts,
                RegistrationIntents,
                EmailVerificationChallenges,
                PasswordResetTickets,
                EmailOutbox,
            )
        }

        tokenConfig = TEST_TOKEN_CONFIG
        tokenService = JwtTokenService()
        uploadDir = File("test-uploads-${Uuid.random()}")

        testUserId = Uuid.random()
        testSessionId = Uuid.random()

        transaction(database) {
            Users.insert {
                it[id] = testUserId
                it[username] = "testuser"
                it[usernameNormalized] = "testuser"
                it[email] = "test@test.com"
                it[emailNormalized] = "test@test.com"
                it[passwordHash] = testPasswordHash()
            }
            UserSessions.insert {
                it[id] = testSessionId
                it[userId] = testUserId
                it[expiresAt] = Clock.System.now().plus(1.days).toLocalDateTime(TimeZone.UTC)
            }
        }

        testToken = generateAccessToken()
    }

    private fun generateAccessToken(
        subject: String = testUserId.toString(),
        sessionId: String = testSessionId.toString(),
        username: String = "testuser",
        type: String? = "access",
        sessionIdClaim: String = "sid",
    ): String {
        val claims =
            mutableListOf(
                TokenClaim("sub", subject),
                TokenClaim(sessionIdClaim, sessionId),
                TokenClaim("username", username),
            )
        if (type != null) claims += TokenClaim("type", type)
        return tokenService.generateAccessToken(tokenConfig, claims)
    }

    @AfterTest
    fun teardown() {
        transaction(database) {
            SchemaUtils.drop(
                Files,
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
        uploadDir.deleteRecursively()
    }

    private fun Application.testModule(routingConfig: RoutingConfig = testRoutingConfig()) {
        installTestServer(
            routingConfig = routingConfig,
            uploadConfig = UploadConfig(uploadDir.absolutePath, 2 * 1024 * 1024),
            clock = { now },
        )
    }

    @Test
    fun `GET users me returns user info`() =
        testApplication {
            application { testModule() }

            val response =
                client.get(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }

            assertEquals(HttpStatusCode.OK, response.status)
            val body = response.bodyAsText()
            assertTrue(body.contains("testuser"))
            assertTrue(body.contains("test@test.com"))
        }

    @Test
    fun `GET users me without token returns 401`() =
        testApplication {
            application { testModule() }

            val response = client.get(USERS_ME)
            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    @Test
    fun `PUT users me updates profile`() =
        testApplication {
            application { testModule() }

            val response =
                client.put(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    contentType(ContentType.Application.Json)
                    setBody("""{"nickname":"New Nickname"}""")
                }

            assertEquals(HttpStatusCode.OK, response.status)
            val body = response.bodyAsText()
            assertTrue(body.contains("New Nickname"))
        }

    @Test
    fun `PUT users me rejects email updates and validates nickname`() =
        testApplication {
            application { testModule() }

            val emailUpdate =
                client.put(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    contentType(ContentType.Application.Json)
                    setBody("""{"email":"  New@Test.COM  "}""")
                }
            assertEquals(HttpStatusCode.BadRequest, emailUpdate.status)
            assertTrue(emailUpdate.bodyAsText().contains("\"code\":\"VALIDATION_ERROR\""))
            assertTrue(emailUpdate.bodyAsText().contains("Email cannot be updated here"))
            transaction(database) {
                assertEquals(
                    "test@test.com",
                    Users.selectAll().where { Users.id eq testUserId }.single()[Users.email],
                )
            }

            val invalidNickname =
                client.put(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    contentType(ContentType.Application.Json)
                    setBody("""{"nickname":" "}""")
                }
            assertEquals(HttpStatusCode.BadRequest, invalidNickname.status)
            assertTrue(invalidNickname.bodyAsText().contains("\"code\":\"VALIDATION_ERROR\""))
        }

    @Test
    fun `POST users me email start verifies old and new email and revokes other sessions`() =
        testApplication {
            application { testModule() }
            val otherSessionId = Uuid.random()
            transaction(database) {
                Users.update({ Users.id eq testUserId }) {
                    it[Users.emailVerifiedAt] = Clock.System.now().toLocalDateTime(TimeZone.UTC)
                }
                UserSessions.insert {
                    it[id] = otherSessionId
                    it[userId] = testUserId
                    it[expiresAt] = Clock.System.now().plus(1.days).toLocalDateTime(TimeZone.UTC)
                }
            }

            val start =
                client.post(USERS_ME_EMAIL_START) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    contentType(ContentType.Application.Json)
                    setBody("""{"currentPassword":"12345678","newEmail":"new@test.com"}""")
                }
            assertEquals(HttpStatusCode.Accepted, start.status)
            val startJson = Json.parseToJsonElement(start.bodyAsText()).jsonObject
            assertEquals("VERIFY_OLD_EMAIL", startJson["nextStep"]?.jsonPrimitive?.content)
            val oldChallengeId = startJson["challengeId"]!!.jsonPrimitive.content

            val verifyOld =
                client.post(USERS_ME_EMAIL_VERIFY_OLD) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    contentType(ContentType.Application.Json)
                    setBody("""{"challengeId":"$oldChallengeId","code":"$TEST_VERIFICATION_CODE"}""")
                }
            assertEquals(HttpStatusCode.OK, verifyOld.status)
            val verifyOldJson = Json.parseToJsonElement(verifyOld.bodyAsText()).jsonObject
            assertEquals("VERIFY_NEW_EMAIL", verifyOldJson["nextStep"]?.jsonPrimitive?.content)
            val newChallengeId = verifyOldJson["challengeId"]!!.jsonPrimitive.content

            val verifyNew =
                client.post(USERS_ME_EMAIL_VERIFY_NEW) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    contentType(ContentType.Application.Json)
                    setBody("""{"challengeId":"$newChallengeId","code":"$TEST_VERIFICATION_CODE"}""")
                }
            assertEquals(HttpStatusCode.OK, verifyNew.status)
            assertTrue(verifyNew.bodyAsText().contains("new@test.com"))
            assertEquals(
                now.toEpochMilliseconds(),
                Json.parseToJsonElement(verifyNew.bodyAsText())
                    .jsonObject["emailVerifiedAt"]
                    ?.jsonPrimitive
                    ?.content
                    ?.toLong(),
            )

            transaction(database) {
                val user = Users.selectAll().where { Users.id eq testUserId }.single()
                assertEquals("new@test.com", user[Users.email])
                assertEquals("new@test.com", user[Users.emailNormalized])
                assertTrue(user[Users.emailVerifiedAt] != null)
                assertTrue(
                    UserSessions.selectAll().where { UserSessions.id eq otherSessionId }.single()[UserSessions.isRevoked],
                )
                assertEquals(
                    false,
                    UserSessions.selectAll().where { UserSessions.id eq testSessionId }.single()[UserSessions.isRevoked],
                )
            }
        }

    @Test
    fun `email change invalidates pending password reset challenges and tickets`() =
        testApplication {
            application { testModule() }
            val resetChallengeId = Uuid.random()
            val resetTicketId = Uuid.random()
            transaction(database) {
                Users.update({ Users.id eq testUserId }) {
                    it[Users.emailVerifiedAt] = Clock.System.now().toLocalDateTime(TimeZone.UTC)
                }
                EmailVerificationChallenges.insert {
                    it[id] = resetChallengeId
                    it[purpose] = "RESET_PASSWORD"
                    it[userId] = testUserId
                    it[targetEmailNormalized] = "test@test.com"
                    it[codeHash] = "unused"
                    it[expiresAt] = now.plus(10.minutes).toLocalDateTime(TimeZone.UTC)
                }
                PasswordResetTickets.insert {
                    it[id] = resetTicketId
                    it[userId] = testUserId
                    it[challengeId] = resetChallengeId
                    it[expiresAt] = now.plus(5.minutes).toLocalDateTime(TimeZone.UTC)
                }
            }

            val start =
                client.post(USERS_ME_EMAIL_START) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    contentType(ContentType.Application.Json)
                    setBody("""{"currentPassword":"12345678","newEmail":"new@test.com"}""")
                }
            assertEquals(HttpStatusCode.Accepted, start.status)
            val challengeId =
                Json.parseToJsonElement(start.bodyAsText())
                    .jsonObject["challengeId"]!!
                    .jsonPrimitive
                    .content
            val verifyOld =
                client.post(USERS_ME_EMAIL_VERIFY_OLD) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    contentType(ContentType.Application.Json)
                    setBody("""{"challengeId":"$challengeId","code":"$TEST_VERIFICATION_CODE"}""")
                }
            assertEquals(HttpStatusCode.OK, verifyOld.status)
            val newChallengeId =
                Json.parseToJsonElement(verifyOld.bodyAsText())
                    .jsonObject["challengeId"]!!
                    .jsonPrimitive
                    .content
            val verifyNew =
                client.post(USERS_ME_EMAIL_VERIFY_NEW) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    contentType(ContentType.Application.Json)
                    setBody("""{"challengeId":"$newChallengeId","code":"$TEST_VERIFICATION_CODE"}""")
                }
            assertEquals(HttpStatusCode.OK, verifyNew.status)

            transaction(database) {
                assertTrue(
                    EmailVerificationChallenges.selectAll()
                        .where { EmailVerificationChallenges.id eq resetChallengeId }
                        .single()[EmailVerificationChallenges.invalidatedAt] != null,
                )
                assertTrue(
                    PasswordResetTickets.selectAll()
                        .where { PasswordResetTickets.id eq resetTicketId }
                        .single()[PasswordResetTickets.consumedAt] != null,
                )
            }
        }

    @Test
    fun `POST users me email start skips old email for unverified legacy account`() =
        testApplication {
            application { testModule() }

            val start =
                client.post(USERS_ME_EMAIL_START) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    contentType(ContentType.Application.Json)
                    setBody("""{"currentPassword":"12345678","newEmail":"legacy-new@test.com"}""")
                }
            assertEquals(HttpStatusCode.Accepted, start.status)
            val startJson = Json.parseToJsonElement(start.bodyAsText()).jsonObject
            assertEquals("VERIFY_NEW_EMAIL", startJson["nextStep"]?.jsonPrimitive?.content)
            val challengeId = startJson["challengeId"]!!.jsonPrimitive.content

            val verifyNew =
                client.post(USERS_ME_EMAIL_VERIFY_NEW) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    contentType(ContentType.Application.Json)
                    setBody("""{"challengeId":"$challengeId","code":"$TEST_VERIFICATION_CODE"}""")
                }
            assertEquals(HttpStatusCode.OK, verifyNew.status)
            assertEquals(
                now.toEpochMilliseconds(),
                Json.parseToJsonElement(verifyNew.bodyAsText())
                    .jsonObject["emailVerifiedAt"]
                    ?.jsonPrimitive
                    ?.content
                    ?.toLong(),
            )
            transaction(database) {
                val user = Users.selectAll().where { Users.id eq testUserId }.single()
                assertEquals("legacy-new@test.com", user[Users.email])
                assertTrue(user[Users.emailVerifiedAt] != null)
            }
        }

    @Test
    fun `POST users me email verify verifies current email`() =
        testApplication {
            application { testModule() }

            val start =
                client.post(USERS_ME_EMAIL_VERIFY_START) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }
            assertEquals(HttpStatusCode.Accepted, start.status)
            val challengeId =
                Json.parseToJsonElement(start.bodyAsText())
                    .jsonObject["challengeId"]!!
                    .jsonPrimitive
                    .content
            val verify =
                client.post(USERS_ME_EMAIL_VERIFY) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    contentType(ContentType.Application.Json)
                    setBody("""{"challengeId":"$challengeId","code":"$TEST_VERIFICATION_CODE"}""")
                }
            assertEquals(HttpStatusCode.OK, verify.status)
            assertTrue(verify.bodyAsText().contains("\"emailVerifiedAt\""))
            assertEquals(
                now.toEpochMilliseconds(),
                Json.parseToJsonElement(verify.bodyAsText())
                    .jsonObject["emailVerifiedAt"]
                    ?.jsonPrimitive
                    ?.content
                    ?.toLong(),
            )
            transaction(database) {
                assertTrue(
                    Users.selectAll().where { Users.id eq testUserId }.single()[Users.emailVerifiedAt] != null,
                )
            }
        }

    @Test
    fun `POST users me password changes password and revokes other sessions`() =
        testApplication {
            application { testModule() }
            val otherSessionId = Uuid.random()
            transaction(database) {
                UserSessions.insert {
                    it[id] = otherSessionId
                    it[userId] = testUserId
                    it[expiresAt] = Clock.System.now().plus(1.days).toLocalDateTime(TimeZone.UTC)
                }
            }

            val response =
                client.post(USERS_ME_PASSWORD) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    contentType(ContentType.Application.Json)
                    setBody("""{"currentPassword":"12345678","newPassword":"NewPass@123"}""")
                }
            assertEquals(HttpStatusCode.NoContent, response.status)
            val profileResponse =
                client.get(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }
            assertEquals(HttpStatusCode.OK, profileResponse.status)
            assertEquals(
                now.toEpochMilliseconds(),
                Json.parseToJsonElement(profileResponse.bodyAsText())
                    .jsonObject["passwordUpdatedAt"]
                    ?.jsonPrimitive
                    ?.content
                    ?.toLong(),
            )
            transaction(database) {
                val user = Users.selectAll().where { Users.id eq testUserId }.single()
                assertTrue(TEST_PASSWORD_UTILS.verifyPassword("NewPass@123", user[Users.passwordHash]))
                assertTrue(user[Users.passwordUpdatedAt] != null)
                assertEquals("STRONG", user[Users.passwordStrength])
                assertTrue(
                    UserSessions.selectAll().where { UserSessions.id eq otherSessionId }.single()[UserSessions.isRevoked],
                )
                assertEquals(
                    false,
                    UserSessions.selectAll().where { UserSessions.id eq testSessionId }.single()[UserSessions.isRevoked],
                )
            }
        }

    @Test
    fun `POST users me password rejects wrong current password`() =
        testApplication {
            application { testModule() }

            val response =
                client.post(USERS_ME_PASSWORD) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    contentType(ContentType.Application.Json)
                    setBody("""{"currentPassword":"wrong","newPassword":"NewPass@123"}""")
                }
            assertEquals(HttpStatusCode.BadRequest, response.status)
            assertTrue(response.bodyAsText().contains("\"code\":\"CURRENT_PASSWORD_INVALID\""))
            transaction(database) {
                assertTrue(
                    TEST_PASSWORD_UTILS.verifyPassword(
                        "12345678",
                        Users.selectAll().where { Users.id eq testUserId }.single()[Users.passwordHash],
                    ),
                )
            }
        }

    @Test
    fun `profile password timestamp round-trips with the system time zone`() {
        val originalTimeZone = JvmTimeZone.getDefault()
        try {
            JvmTimeZone.setDefault(JvmTimeZone.getTimeZone("Asia/Shanghai"))
            testApplication {
                application { testModule() }

                val response =
                    client.post(USERS_ME_PASSWORD) {
                        header(HttpHeaders.Authorization, "Bearer $testToken")
                        contentType(ContentType.Application.Json)
                        setBody("""{"currentPassword":"12345678","newPassword":"NewPass@123"}""")
                    }
                assertEquals(HttpStatusCode.NoContent, response.status)

                val profileResponse =
                    client.get(USERS_ME) {
                        header(HttpHeaders.Authorization, "Bearer $testToken")
                    }
                assertEquals(HttpStatusCode.OK, profileResponse.status)
                assertEquals(
                    now.toEpochMilliseconds(),
                    Json.parseToJsonElement(profileResponse.bodyAsText())
                        .jsonObject["passwordUpdatedAt"]
                        ?.jsonPrimitive
                        ?.content
                        ?.toLong(),
                )
            }
        } finally {
            JvmTimeZone.setDefault(originalTimeZone)
        }
    }

    @Test
    fun `POST users me email start rejects wrong current password`() =
        testApplication {
            application { testModule() }

            val response =
                client.post(USERS_ME_EMAIL_START) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    contentType(ContentType.Application.Json)
                    setBody("""{"currentPassword":"wrong","newEmail":"new@test.com"}""")
                }
            assertEquals(HttpStatusCode.BadRequest, response.status)
            assertTrue(response.bodyAsText().contains("\"code\":\"CURRENT_PASSWORD_INVALID\""))
            transaction(database) {
                assertEquals(
                    "test@test.com",
                    Users.selectAll().where { Users.id eq testUserId }.single()[Users.email],
                )
            }
        }

    @Test
    fun `POST users me email change reports unavailable email only after verification`() =
        testApplication {
            application { testModule() }
            transaction(database) {
                Users.insert {
                    it[id] = Uuid.random()
                    it[username] = "taken"
                    it[usernameNormalized] = "taken"
                    it[email] = "taken@test.com"
                    it[emailNormalized] = "taken@test.com"
                    it[passwordHash] = testPasswordHash()
                }
            }

            val start =
                client.post(USERS_ME_EMAIL_START) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    contentType(ContentType.Application.Json)
                    setBody("""{"currentPassword":"12345678","newEmail":"taken@test.com"}""")
                }
            assertEquals(HttpStatusCode.Accepted, start.status)
            val challengeId =
                Json.parseToJsonElement(start.bodyAsText())
                    .jsonObject["challengeId"]!!
                    .jsonPrimitive
                    .content
            val verify =
                client.post(USERS_ME_EMAIL_VERIFY_NEW) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    contentType(ContentType.Application.Json)
                    setBody("""{"challengeId":"$challengeId","code":"$TEST_VERIFICATION_CODE"}""")
                }
            assertEquals(HttpStatusCode.Conflict, verify.status)
            assertTrue(verify.bodyAsText().contains("\"code\":\"EMAIL_UNAVAILABLE\""))
            transaction(database) {
                assertEquals(
                    "test@test.com",
                    Users.selectAll().where { Users.id eq testUserId }.single()[Users.email],
                )
            }
        }

    @Test
    fun `PUT users me returns 404 when the authenticated user no longer exists`() =
        testApplication {
            application { testModule() }

            val response =
                client.put(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer ${generateAccessToken(subject = Uuid.random().toString())}")
                    contentType(ContentType.Application.Json)
                    setBody("""{"nickname":"Missing"}""")
                }

            assertEquals(HttpStatusCode.NotFound, response.status)
            assertTrue(response.bodyAsText().contains("\"code\":\"NOT_FOUND\""))
        }

    @Test
    fun `GET users sessions returns session list`() =
        testApplication {
            application { testModule() }

            val response =
                client.get(USERS_SESSIONS) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }

            assertEquals(HttpStatusCode.OK, response.status)
            val body = response.bodyAsText()
            assertTrue(body.contains("id"))
            assertTrue(body.contains("\"lastActiveAt\""))
        }

    @Test
    fun `GET users sessions marks the current session`() =
        testApplication {
            application { testModule() }

            val response =
                client.get(USERS_SESSIONS) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }

            assertEquals(HttpStatusCode.OK, response.status)
            assertTrue(response.bodyAsText().contains("\"isCurrent\":true"))
        }

    @Test
    fun `DELETE session rejects revoking the current session`() =
        testApplication {
            application { testModule() }

            val response =
                client.delete("$USERS_SESSIONS/$testSessionId") {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }

            assertEquals(HttpStatusCode.BadRequest, response.status)
            assertTrue(response.bodyAsText().contains("\"code\":\"VALIDATION_ERROR\""))
        }

    @Test
    fun `DELETE users sessions revokes current session`() =
        testApplication {
            application { testModule() }

            val response =
                client.delete(USERS_SESSIONS) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }

            assertEquals(HttpStatusCode.OK, response.status)
        }

    @Test
    fun `DELETE session with invalid id returns validation error`() =
        testApplication {
            application { testModule() }

            val response =
                client.delete("$USERS_SESSIONS/not-a-uuid") {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }

            assertEquals(HttpStatusCode.BadRequest, response.status)
            val body = response.bodyAsText()
            assertTrue(body.contains("\"code\":\"VALIDATION_ERROR\""))
            assertTrue(body.contains("\"message\":\"Invalid session id\""))
            assertTrue(body.contains("\"requestId\":\"${response.headers[REQUEST_ID_HEADER]}\""))
        }

    @Test
    fun `GET users me rejects token with legacy sessionId claim`() =
        testApplication {
            application { testModule() }

            val response =
                client.get(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer ${generateAccessToken(sessionIdClaim = "sessionId")}")
                }

            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    @Test
    fun `GET users me rejects token without access type`() =
        testApplication {
            application { testModule() }

            val response =
                client.get(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer ${generateAccessToken(type = null)}")
                }

            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    @Test
    fun `GET users me rejects refresh type token`() =
        testApplication {
            application { testModule() }

            val response =
                client.get(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer ${generateAccessToken(type = "refresh")}")
                }

            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    @Test
    fun `GET users me rejects invalid sid`() =
        testApplication {
            application { testModule() }

            val response =
                client.get(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer ${generateAccessToken(sessionId = "not-a-uuid")}")
                }

            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    @Test
    fun `GET users me rejects invalid subject`() =
        testApplication {
            application { testModule() }

            val response =
                client.get(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer ${generateAccessToken(subject = "not-a-uuid")}")
                }

            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    @Test
    fun `GET users me remains valid after session revocation`() =
        testApplication {
            application { testModule() }

            client.delete(USERS_SESSIONS) {
                header(HttpHeaders.Authorization, "Bearer $testToken")
            }

            val response =
                client.get(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }

            assertEquals(HttpStatusCode.OK, response.status)
        }

    @Test
    fun `GET users me does not require the access token session to exist`() =
        testApplication {
            application { testModule() }

            val response =
                client.get(USERS_ME) {
                    header(
                        HttpHeaders.Authorization,
                        "Bearer ${generateAccessToken(sessionId = Uuid.random().toString())}",
                    )
                }

            assertEquals(HttpStatusCode.OK, response.status)
        }

    @Test
    fun `POST avatar rejects files over the 2MB file limit`() =
        testApplication {
            application { testModule() }

            val response =
                client.post(USERS_AVATAR) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    setBody(avatarMultipart(2 * 1024 * 1024 + 1))
                }

            assertEquals(HttpStatusCode.PayloadTooLarge, response.status)
            assertTrue(response.bodyAsText().contains("\"code\":\"PAYLOAD_TOO_LARGE\""))
        }

    @Test
    fun `POST avatar rejects multipart bodies over the request body limit`() =
        testApplication {
            application { testModule() }

            val response =
                client.post(USERS_AVATAR) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    setBody(avatarMultipart(2 * 1024 * 1024 + 64 * 1024 + 1))
                }

            assertEquals(HttpStatusCode.PayloadTooLarge, response.status)
            assertTrue(response.bodyAsText().contains("\"code\":\"PAYLOAD_TOO_LARGE\""))
        }

    @Test
    fun `POST avatar normalizes PNG to JPEG`() =
        testApplication {
            application { testModule() }

            val response =
                client.post(USERS_AVATAR) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    setBody(avatarMultipart(TestImages.png(), contentType = "image/png", filename = "avatar.jpg"))
                }

            assertEquals(HttpStatusCode.OK, response.status)
            val body = response.bodyAsText()
            assertTrue(json.decodeFromString<AvatarResponse>(body).avatarUrl.endsWith(".jpg"))
            assertEquals(1, uploadDir.listFiles()?.size)
        }

    @Test
    fun `GET avatar returns immutable cache headers and supports conditional requests`() =
        testApplication {
            application { testModule() }
            val upload =
                client.post(USERS_AVATAR) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    setBody(avatarMultipart(TestImages.jpeg(), contentType = "image/jpeg"))
                }
            val avatarUrl = json.decodeFromString<AvatarResponse>(upload.bodyAsText()).avatarUrl
            val first = client.get(avatarUrl)

            assertEquals(HttpStatusCode.OK, first.status)
            assertEquals("public, max-age=31536000, immutable", first.headers[HttpHeaders.CacheControl])
            val etag = first.headers[HttpHeaders.ETag]
            assertTrue(!etag.isNullOrBlank())

            val second = client.get(avatarUrl) { header(HttpHeaders.IfNoneMatch, etag) }
            assertEquals(HttpStatusCode.NotModified, second.status)
        }

    @Test
    fun `POST avatar is rate limited`() =
        testApplication {
            val config =
                testRoutingConfig(
                    rateLimit =
                        DEFAULT_TEST_RATE_LIMIT_CONFIG.copy(
                            avatarUpload = RateLimitRule(limit = 1, windowMillis = 60_000),
                        ),
                )
            application { testModule(config) }
            val first =
                client.post(USERS_AVATAR) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    setBody(avatarMultipart(TestImages.jpeg(), contentType = "image/jpeg"))
                }
            val second =
                client.post(USERS_AVATAR) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    setBody(avatarMultipart(TestImages.jpeg(), contentType = "image/jpeg"))
                }

            assertEquals(HttpStatusCode.OK, first.status)
            assertEquals(HttpStatusCode.TooManyRequests, second.status)
        }

    @Test
    fun `GET avatar history and restore a previous avatar`() =
        testApplication {
            application { testModule() }
            val first =
                client.post(USERS_AVATAR) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    setBody(avatarMultipart(TestImages.jpeg(), contentType = "image/jpeg"))
                }
            val firstUrl = json.decodeFromString<AvatarResponse>(first.bodyAsText()).avatarUrl
            val second =
                client.post(USERS_AVATAR) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    setBody(avatarMultipart(TestImages.jpeg(color = Color.BLUE), contentType = "image/jpeg"))
                }
            val secondUrl = json.decodeFromString<AvatarResponse>(second.bodyAsText()).avatarUrl

            val historyResponse =
                client.get(USERS_AVATAR_HISTORY) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }
            assertEquals(HttpStatusCode.OK, historyResponse.status)
            val history = json.decodeFromString<AvatarHistoryResponse>(historyResponse.bodyAsText())
            assertEquals(secondUrl, history.currentAvatarUrl)
            assertEquals(2, history.items.size)
            assertEquals(secondUrl, history.items.first().avatarUrl)
            val firstItem = history.items.first { it.avatarUrl == firstUrl }
            assertTrue(history.items.all { it.lastUsedAt > 0 })

            val restoreResponse =
                client.post(ApiPaths.avatarHistoryRestore(firstItem.fileId)) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }
            assertEquals(HttpStatusCode.OK, restoreResponse.status)
            assertEquals(firstUrl, json.decodeFromString<AvatarResponse>(restoreResponse.bodyAsText()).avatarUrl)

            val restoredHistory =
                json.decodeFromString<AvatarHistoryResponse>(
                    client.get(USERS_AVATAR_HISTORY) {
                        header(HttpHeaders.Authorization, "Bearer $testToken")
                    }.bodyAsText(),
                )
            assertEquals(firstUrl, restoredHistory.currentAvatarUrl)
            assertTrue(restoredHistory.items.first { it.avatarUrl == firstUrl }.isCurrent)
            assertEquals(secondUrl, restoredHistory.items[1].avatarUrl)
        }

    @Test
    fun `POST avatar rejects a file part with the wrong name`() =
        testApplication {
            application { testModule() }

            val response =
                client.post(USERS_AVATAR) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    setBody(avatarMultipart(pngBytes(), contentType = "image/png", partName = "avatar"))
                }

            assertEquals(HttpStatusCode.BadRequest, response.status)
            assertTrue(response.bodyAsText().contains("\"code\":\"VALIDATION_ERROR\""))
            assertTrue(uploadDir.listFiles().isNullOrEmpty())
        }

    @Test
    fun `POST avatar rejects multiple file parts`() =
        testApplication {
            application { testModule() }

            val response =
                client.post(USERS_AVATAR) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    setBody(multipleAvatarMultipart(pngBytes()))
                }

            assertEquals(HttpStatusCode.BadRequest, response.status)
            assertTrue(response.bodyAsText().contains("\"code\":\"VALIDATION_ERROR\""))
            assertTrue(uploadDir.listFiles().isNullOrEmpty())
        }

    @Test
    fun `POST avatar rejects a multipart body without a file part`() =
        testApplication {
            application { testModule() }

            val response =
                client.post(USERS_AVATAR) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    setBody(
                        MultiPartFormDataContent(
                            formData {
                                append("other", "value")
                            },
                        ),
                    )
                }

            assertEquals(HttpStatusCode.UnsupportedMediaType, response.status)
            assertTrue(response.bodyAsText().contains("\"code\":\"UNSUPPORTED_MEDIA_TYPE\""))
        }

    @Test
    fun `POST avatar rejects a declared type that does not match the image magic`() =
        testApplication {
            application { testModule() }
            val png =
                byteArrayOf(
                    0x89.toByte(),
                    0x50,
                    0x4E,
                    0x47,
                    0x0D,
                    0x0A,
                    0x1A,
                    0x0A,
                ) + ByteArray(8)

            val response =
                client.post(USERS_AVATAR) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    setBody(avatarMultipart(png, contentType = "image/jpeg", filename = "avatar.jpg"))
                }

            assertEquals(HttpStatusCode.UnsupportedMediaType, response.status)
            assertTrue(response.bodyAsText().contains("\"code\":\"UNSUPPORTED_MEDIA_TYPE\""))
        }

    private fun avatarMultipart(size: Int): MultiPartFormDataContent =
        avatarMultipart(ByteArray(size))

    private fun avatarMultipart(
        bytes: ByteArray,
        contentType: String = "image/jpeg",
        filename: String = "avatar.jpg",
        partName: String = "file",
    ): MultiPartFormDataContent =
        MultiPartFormDataContent(
            formData {
                append(
                    partName,
                    bytes,
                    Headers.build {
                        append(HttpHeaders.ContentType, contentType)
                        append(HttpHeaders.ContentDisposition, "filename=\"$filename\"")
                    },
                )
            },
        )

    private fun multipleAvatarMultipart(bytes: ByteArray): MultiPartFormDataContent =
        MultiPartFormDataContent(
            formData {
                repeat(2) {
                    append(
                        "file",
                        bytes,
                        Headers.build {
                            append(HttpHeaders.ContentType, "image/png")
                            append(HttpHeaders.ContentDisposition, "filename=\"avatar.png\"")
                        },
                    )
                }
            },
        )

    private fun pngBytes(): ByteArray =
        byteArrayOf(
            0x89.toByte(),
            0x50,
            0x4E,
            0x47,
            0x0D,
            0x0A,
            0x1A,
            0x0A,
        ) + ByteArray(8)
}
