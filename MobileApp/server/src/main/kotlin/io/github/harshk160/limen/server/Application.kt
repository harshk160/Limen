package io.github.harshk160.limen.server

import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.server.auth.authRoutes
import io.github.harshk160.limen.server.auth.installJwtAuth
import io.github.harshk160.limen.server.notifications.notificationsModule
import io.github.harshk160.limen.server.orders.ordersModule
import io.github.harshk160.limen.server.payments.paymentsModule
import io.github.harshk160.limen.server.shops.shopsModule
import io.github.harshk160.limen.server.users.usersModule
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.ContentTransformationException
import io.ktor.server.plugins.callid.CallId
import io.ktor.server.plugins.callid.callIdMdc
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.event.Level
import java.util.UUID

fun main() {
    val config = ServerConfig.fromEnv()
    embeddedServer(Netty, port = config.port, host = "0.0.0.0") {
        limenModule(config)
    }.start(wait = true)
}

fun Application.module() {
    limenModule()
}

fun Application.limenModule(
    config: ServerConfig = ServerConfig.fromEnv(),
    clock: ServerClock = SystemServerClock,
): AppContainer {
    val container = AppContainer(config = config, clock = clock)

    install(CallId) {
        header(HttpHeaders.XRequestId)
        generate { UUID.randomUUID().toString() }
        verify { it.isNotBlank() && it.length <= 128 }
    }

    install(CallLogging) {
        level = Level.INFO
        callIdMdc("requestId")
    }

    install(ContentNegotiation) {
        json(
            Json {
                ignoreUnknownKeys = true
            },
        )
    }

    install(StatusPages) {
        exception<BadRequestException> { call, cause ->
            call.application.environment.log.warn("Bad request: ${cause::class.simpleName}")
            call.respond(
                HttpStatusCode.BadRequest,
                ErrorResponse(code = "BAD_REQUEST", message = "Invalid request"),
            )
        }
        exception<ContentTransformationException> { call, cause ->
            call.application.environment.log.warn("Content transformation error: ${cause::class.simpleName}")
            call.respond(
                HttpStatusCode.BadRequest,
                ErrorResponse(code = "BAD_REQUEST", message = "Invalid request"),
            )
        }
        exception<Throwable> { call, cause ->
            call.application.environment.log.error("Unhandled error", cause)
            call.respond(
                HttpStatusCode.InternalServerError,
                ErrorResponse(code = "INTERNAL_ERROR", message = "Internal server error"),
            )
        }
        status(HttpStatusCode.BadRequest) { call, status ->
            call.respond(
                status,
                ErrorResponse(code = "BAD_REQUEST", message = "Invalid request"),
            )
        }
        unhandled { call ->
            call.respond(
                HttpStatusCode.NotFound,
                ErrorResponse(code = "NOT_FOUND", message = "Route not found"),
            )
        }
    }

    installJwtAuth(
        jwtService = container.jwtService,
        userService = container.userService,
    )

    routing {
        get("/health") {
            call.respond(HealthResponse(status = "ok"))
        }
    }

    authRoutes(
        userService = container.userService,
        jwtService = container.jwtService,
    )
    usersModule()
    shopsModule(container.shopService)
    ordersModule()
    paymentsModule()
    notificationsModule()

    return container
}

@Serializable
data class HealthResponse(val status: String)
