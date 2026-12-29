package com.yoke.gainful.network.server

import com.yoke.gainful.api.rest.ApiPaths
import com.yoke.gainful.api.rest.CreateTransactionRequest
import com.yoke.gainful.api.rest.TRANSACTIONS
import com.yoke.gainful.api.rest.TransactionPageResponse
import com.yoke.gainful.api.rest.TransactionResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

internal class TransactionApiImpl(
    private val client: HttpClient,
) : TransactionApi {
    override suspend fun getTransactions(cursor: String?, limit: Int?): TransactionPageResponse =
        client.get(TRANSACTIONS) {
            if (cursor != null) parameter("cursor", cursor)
            if (limit != null) parameter("limit", limit)
        }.body()

    override suspend fun createTransaction(request: CreateTransactionRequest): TransactionResponse =
        client.post(TRANSACTIONS) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    override suspend fun deleteTransaction(id: String) {
        client.delete(ApiPaths.transaction(id))
    }
}
