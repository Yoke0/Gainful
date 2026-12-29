package com.yoke.gainful.network

import com.yoke.gainful.api.rest.CreateTransactionRequest
import com.yoke.gainful.network.server.TransactionApiImpl
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TransactionApiImplTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `getTransactions sends cursor and limit and decodes a page`() =
        runTest {
            var requestedCursor: String? = null
            var requestedLimit: String? = null
            val engine =
                MockEngine { request ->
                    requestedCursor = request.url.parameters["cursor"]
                    requestedLimit = request.url.parameters["limit"]
                    respond(
                        content =
                            """
                            {
                              "items": [
                                {
                                  "id": "tx-1",
                                  "assetCode": "600519",
                                  "type": 0,
                                  "quantity": 100.0,
                                  "price": 1800.0,
                                  "amount": 180000.0,
                                  "tradeDate": 1736955000000,
                                  "createdAt": 1736955000000,
                                  "updatedAt": 1736955000001,
                                  "deletedAt": null
                                }
                              ],
                              "nextCursor": "next-cursor"
                            }
                            """.trimIndent(),
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                    )
                }
            val api = TransactionApiImpl(createClient(engine))

            val page = api.getTransactions(cursor = "cursor-1", limit = 25)

            assertEquals("cursor-1", requestedCursor)
            assertEquals("25", requestedLimit)
            assertEquals(listOf("tx-1"), page.items.map { it.id })
            assertEquals("next-cursor", page.nextCursor)
        }

    @Test
    fun `getTransactions omits absent query parameters`() =
        runTest {
            var query = ""
            val engine =
                MockEngine { request ->
                    query = request.url.encodedQuery
                    respond(
                        content = """{"items":[],"nextCursor":null}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                    )
                }
            val api = TransactionApiImpl(createClient(engine))

            val page = api.getTransactions()

            assertEquals("", query)
            assertTrue(page.items.isEmpty())
            assertNull(page.nextCursor)
        }

    @Test
    fun `getTransactions treats omitted nullable fields as null`() =
        runTest {
            val engine =
                MockEngine { _ ->
                    respond(
                        content =
                            """
                            {
                              "items": [
                                {
                                  "id": "tx-1",
                                  "assetCode": "600519",
                                  "type": 0,
                                  "quantity": 100.0,
                                  "price": 1800.0,
                                  "amount": 180000.0,
                                  "tradeDate": 1736955000000,
                                  "createdAt": 1736955000000,
                                  "updatedAt": 1736955000001
                                }
                              ]
                            }
                            """.trimIndent(),
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                    )
                }
            val api = TransactionApiImpl(createClient(engine))

            val page = api.getTransactions()

            assertEquals(1, page.items.size)
            assertNull(page.items.single().deletedAt)
            assertNull(page.nextCursor)
        }

    @Test
    fun `createTransaction sends the client generated id`() =
        runTest {
            var method: HttpMethod? = null
            var capturedBody = ""
            val engine =
                MockEngine { request ->
                    method = request.method
                    capturedBody = request.body.toByteArray().decodeToString()
                    respond(
                        content =
                            """
                            {
                              "id": "local-id",
                              "assetCode": "600519",
                              "type": 0,
                              "quantity": 100.0,
                              "price": 1800.0,
                              "amount": 180000.0,
                              "tradeDate": 1736955000000,
                              "createdAt": 10,
                              "updatedAt": 20
                            }
                            """.trimIndent(),
                        status = HttpStatusCode.Created,
                        headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                    )
                }
            val api = TransactionApiImpl(createClient(engine))

            val response =
                api.createTransaction(
                    CreateTransactionRequest(
                        id = "local-id",
                        assetCode = "600519",
                        type = 0,
                        quantity = 100.0,
                        price = 1800.0,
                        amount = 180000.0,
                        tradeDate = 1736955000000L,
                    ),
                )

            assertEquals(HttpMethod.Post, method)
            assertTrue(capturedBody.contains("\"id\":\"local-id\""))
            assertEquals("local-id", response.id)
            assertEquals(20L, response.updatedAt)
        }

    @Test
    fun `deleteTransaction targets the transaction path`() =
        runTest {
            var path = ""
            var method: HttpMethod? = null
            val engine =
                MockEngine { request ->
                    path = request.url.encodedPath
                    method = request.method
                    respond(content = """{"message":"Transaction deleted"}""", status = HttpStatusCode.OK)
                }
            val api = TransactionApiImpl(createClient(engine))

            api.deleteTransaction("tx-1")

            assertEquals(HttpMethod.Delete, method)
            assertEquals("/api/transactions/tx-1", path)
        }

    private fun createClient(engine: MockEngine): HttpClient =
        HttpClient(engine) {
            install(ContentNegotiation) {
                json(json)
            }
        }
}
