package com.yoke.gainful.server.infra.http

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.application.install
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.response.header
import io.ktor.util.AttributeKey
import kotlin.uuid.Uuid

const val REQUEST_ID_HEADER = "X-Request-Id"

private val RequestIdKey = AttributeKey<String>("GainfulRequestId")

private val RequestIdPlugin =
    createApplicationPlugin(name = "GainfulRequestId") {
        onCall { call ->
            val requestId = call.requestId()
            call.response.header(REQUEST_ID_HEADER, requestId)
        }
    }

fun Application.configureRequestId() {
    install(RequestIdPlugin)
}

fun Application.configureCallLogging() {
    install(CallLogging) {
        mdc("requestId") { call -> call.requestId() }
        format { call ->
            val status = call.response.status()?.value ?: HttpStatusCode.InternalServerError.value
            "${call.request.httpMethod.value} ${call.request.path()} -> $status requestId=${call.requestId()}"
        }
    }
}

fun ApplicationCall.requestId(): String =
    attributes.getOrNull(RequestIdKey) ?: Uuid.random().toString().also { attributes.put(RequestIdKey, it) }
