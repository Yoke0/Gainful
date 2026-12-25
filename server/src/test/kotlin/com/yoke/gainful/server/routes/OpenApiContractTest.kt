package com.yoke.gainful.server.routes

import com.yoke.gainful.server.installTestServer
import io.ktor.server.routing.HttpMethodRouteSelector
import io.ktor.server.routing.path
import io.ktor.server.routing.routingRoot
import io.ktor.server.testing.testApplication
import org.yaml.snakeyaml.Yaml
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OpenApiContractTest {
    private val document: Map<String, Any> by lazy { loadDocument() }

    @Test
    fun `documented routes match the registered API routes`() =
        testApplication {
            application { installTestServer() }
            startApplication()

            val actual =
                application.routingRoot
                    .descendants()
                    .filter { it.selector is HttpMethodRouteSelector }
                    .mapNotNull { route ->
                        val method = (route.selector as HttpMethodRouteSelector).method.value.uppercase()
                        val path = route.path()
                        if (path == "/health" || path.startsWith("/api/")) "$method $path" else null
                    }.toSet()

            assertEquals(documentedRoutes(), actual)
        }

    @Test
    fun `response schemas declare required fields`() {
        assertEquals(
            setOf("accessToken", "refreshToken", "userId", "username"),
            requiredFields("AuthResponse"),
        )
        assertEquals(
            setOf("id", "username", "email", "createdAt"),
            requiredFields("UserResponse"),
        )
        assertEquals(setOf("id", "createdAt"), requiredFields("SessionResponse"))
        assertEquals(setOf("avatarUrl"), requiredFields("AvatarResponse"))
        assertEquals(
            setOf(
                "id",
                "assetCode",
                "type",
                "quantity",
                "price",
                "amount",
                "tradeDate",
                "createdAt",
                "updatedAt",
            ),
            requiredFields("TransactionResponse"),
        )
        assertEquals(
            setOf("version", "items", "updatedAt"),
            requiredFields("WatchlistResponse"),
        )
        assertEquals(
            setOf("baseVersion", "items"),
            requiredFields("PutWatchlistRequest"),
        )
        assertEquals(setOf("code", "message", "requestId"), requiredFields("FailureResponse"))
        assertEquals(
            setOf("emailRegistered", "usernameRegistered"),
            requiredFields("RegistrationConflictDetails"),
        )
    }

    @Test
    fun `register and avatar responses use the shared schemas`() {
        val registerVerify =
            document.navigate("paths", "/api/auth/register/verify", "post", "responses", "201", "content", "application/json", "schema")
        assertEquals("#/components/schemas/AuthResponse", registerVerify["\$ref"])
        val registerStart =
            document.navigate("paths", "/api/auth/register/start", "post", "responses", "202", "content", "application/json", "schema")
        assertEquals("#/components/schemas/RegisterStartResponse", registerStart["\$ref"])
        val registerStartConflict =
            document.navigate("paths", "/api/auth/register/start", "post", "responses", "409", "content", "application/json", "schema")
        assertEquals("#/components/schemas/FailureResponse", registerStartConflict["\$ref"])
        val failureProperties = schema("FailureResponse")["properties"] as Map<*, *>
        assertTrue(failureProperties.containsKey("conflict"))
        val loginProperties = schema("LoginRequest")["properties"] as Map<*, *>
        assertTrue((loginProperties["username"] as Map<*, *>)["description"].toString().contains("Username or email"))

        val avatarSchema =
            document.navigate(
                "paths",
                "/api/users/avatar",
                "post",
                "requestBody",
                "content",
                "multipart/form-data",
                "schema",
            )
        assertTrue((avatarSchema["properties"] as Map<*, *>).containsKey("file"))
        assertFalse((avatarSchema["properties"] as Map<*, *>).containsKey("avatar"))
        assertTrue((avatarSchema["required"] as List<*>).contains("file"))

        val avatarResponse =
            document.navigate(
                "paths",
                "/api/users/avatar",
                "post",
                "responses",
                "200",
                "content",
                "application/json",
                "schema",
            )
        assertEquals("#/components/schemas/AvatarResponse", avatarResponse["\$ref"])
    }

    @Test
    fun `session schema marks the current device`() {
        val properties = schema("SessionResponse")["properties"] as Map<*, *>
        assertTrue(properties.containsKey("isCurrent"))
        assertTrue(properties.containsKey("lastActiveAt"))
    }

    @Test
    fun `transaction schemas expose the server validation constraints`() {
        val create = schema("CreateTransactionRequest")
        val createProperties = create["properties"] as Map<*, *>
        assertEquals(listOf(0, 1, 2), (createProperties["type"] as Map<*, *>)["enum"])
        assertEquals(20, (createProperties["assetCode"] as Map<*, *>)["maxLength"])
        assertEquals(100, (createProperties["assetName"] as Map<*, *>)["maxLength"])

        val update = schema("UpdateTransactionRequest")
        val updateProperties = update["properties"] as Map<*, *>
        assertEquals(listOf(0, 1, 2), (updateProperties["type"] as Map<*, *>)["enum"])

        val response = schema("TransactionResponse")
        val responseProperties = response["properties"] as Map<*, *>
        assertEquals(listOf(0, 1, 2), (responseProperties["type"] as Map<*, *>)["enum"])
        assertEquals(20, (responseProperties["assetCode"] as Map<*, *>)["maxLength"])
        assertEquals(100, (responseProperties["assetName"] as Map<*, *>)["maxLength"])
    }

    @Test
    fun `changed endpoints document their validation errors`() {
        assertTrue(
            document.navigate("paths", "/api/users/me", "get", "responses").containsKey("404"),
        )
        assertTrue(
            document.navigate("paths", "/api/users/avatar", "post", "responses").containsKey("400"),
        )
        assertTrue(
            document.navigate("paths", "/api/users/avatar", "post", "responses").containsKey("404"),
        )
        assertTrue(
            document.navigate("paths", "/api/users/sessions/{sessionId}", "delete", "responses").containsKey("400"),
        )
        assertTrue(
            document.navigate("paths", "/api/users/sessions/{sessionId}", "delete", "responses").containsKey("404"),
        )
        assertTrue(
            document.navigate("paths", "/api/transactions/{id}", "put", "responses", "400")["description"]
                .toString()
                .contains("field values"),
        )
    }

    private fun documentedRoutes(): Set<String> {
        val paths = document["paths"] as Map<*, *>
        val methods = setOf("get", "post", "put", "patch", "delete")
        return paths.flatMap { (path, operations) ->
            (operations as Map<*, *>)
                .keys
                .filter { it.toString().lowercase() in methods }
                .map { "${it.toString().uppercase()} $path" }
        }.toSet()
    }

    private fun requiredFields(schemaName: String): Set<String> =
        (schema(schemaName)["required"] as List<*>).map { it.toString() }.toSet()

    private fun schema(schemaName: String): Map<*, *> =
        document.navigate("components", "schemas", schemaName)

    private fun loadDocument(): Map<String, Any> {
        val resource =
            checkNotNull(javaClass.classLoader.getResource("openapi/documentation.yaml")) {
                "openapi/documentation.yaml not found"
            }
        return Yaml().load(resource.readText())
    }
}

private fun Map<*, *>.navigate(vararg keys: String): Map<*, *> {
    var current: Any? = this
    keys.forEach { key ->
        current = (current as Map<*, *>)[key]
    }
    return current as Map<*, *>
}
