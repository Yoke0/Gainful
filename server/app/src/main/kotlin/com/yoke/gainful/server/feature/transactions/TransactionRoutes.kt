package com.yoke.gainful.server.feature.transactions

import com.yoke.gainful.api.rest.ApiPaths
import com.yoke.gainful.api.rest.CreateTransactionRequest
import com.yoke.gainful.api.rest.TRANSACTIONS
import com.yoke.gainful.api.rest.UpdateTransactionRequest
import com.yoke.gainful.server.feature.transactions.TransactionService
import com.yoke.gainful.server.infra.http.NotFoundException
import com.yoke.gainful.server.infra.http.UnauthorizedException
import com.yoke.gainful.server.infra.http.UserPrincipal
import com.yoke.gainful.server.infra.http.ValidationException
import com.yoke.gainful.server.infra.http.pathUuid
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import org.koin.ktor.ext.inject

fun Route.transactionRoutes() {
    val transactionService by inject<TransactionService>()

    authenticate("auth-jwt") {
        get(TRANSACTIONS) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val cursor = call.request.queryParameters["cursor"]?.trim()?.takeIf { it.isNotEmpty() }
            val rawLimit = call.request.queryParameters["limit"]?.trim()?.takeIf { it.isNotEmpty() }
            val limit =
                rawLimit?.let { raw ->
                    raw.toIntOrNull() ?: throw ValidationException("Limit must be an integer")
                }
            val page = transactionService.getTransactions(principal.userId, cursor, limit)
            call.respond(page)
        }

        get(ApiPaths.transaction("{id}")) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val id = call.pathUuid("id", "transaction id")
            val transaction =
                transactionService.getTransactionById(principal.userId, id)
                    ?: throw NotFoundException("Transaction not found")
            call.respond(transaction)
        }

        post(TRANSACTIONS) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val request = call.receive<CreateTransactionRequest>()

            val result = transactionService.createTransaction(principal.userId, request, principal.sessionId)
            call.respond(
                if (result.created) HttpStatusCode.Created else HttpStatusCode.OK,
                result.transaction,
            )
        }

        put(ApiPaths.transaction("{id}")) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val id = call.pathUuid("id", "transaction id")
            val request = call.receive<UpdateTransactionRequest>()
            val transaction = transactionService.updateTransaction(principal.userId, id, request, principal.sessionId)
            call.respond(transaction)
        }

        delete(ApiPaths.transaction("{id}")) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val id = call.pathUuid("id", "transaction id")
            transactionService.deleteTransaction(principal.userId, id, principal.sessionId)
            call.respond(mapOf("message" to "Transaction deleted"))
        }
    }
}
