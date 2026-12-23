package com.yoke.gainful.server.routes

import com.yoke.gainful.api.CreateTransactionRequest
import com.yoke.gainful.api.TRANSACTIONS
import com.yoke.gainful.api.UpdateTransactionRequest
import com.yoke.gainful.server.plugins.NotFoundException
import com.yoke.gainful.server.plugins.UnauthorizedException
import com.yoke.gainful.server.plugins.UserPrincipal
import com.yoke.gainful.server.plugins.ValidationException
import com.yoke.gainful.server.service.TransactionService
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

        get("$TRANSACTIONS/{id}") {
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

            if (request.assetCode.isBlank()) throw ValidationException("Asset code is required")
            if (request.amount <= 0) throw ValidationException("Amount must be positive")

            val result = transactionService.createTransaction(principal.userId, request)
            call.respond(
                if (result.created) HttpStatusCode.Created else HttpStatusCode.OK,
                result.transaction,
            )
        }

        put("$TRANSACTIONS/{id}") {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val id = call.pathUuid("id", "transaction id")
            val request = call.receive<UpdateTransactionRequest>()
            val transaction = transactionService.updateTransaction(principal.userId, id, request)
            call.respond(transaction)
        }

        delete("$TRANSACTIONS/{id}") {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val id = call.pathUuid("id", "transaction id")
            transactionService.deleteTransaction(principal.userId, id)
            call.respond(mapOf("message" to "Transaction deleted"))
        }
    }
}
