package io.github.harshk160.limen.server.auth

import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.core.dto.LoginRequest
import io.github.harshk160.limen.core.dto.LoginResponse
import io.github.harshk160.limen.core.dto.MeResponse
import io.github.harshk160.limen.server.users.api.UserService
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import org.slf4j.LoggerFactory

private const val MAX_EMAIL_LENGTH = 254
private const val MAX_PASSWORD_LENGTH = 128

private val authLogger = LoggerFactory.getLogger("io.github.harshk160.limen.server.auth.AuthRoutes")

// MVP shortcut: no login rate limiting yet (scoped for capstone T13.6).
fun Application.authRoutes(
    userService: UserService,
    jwtService: JwtService,
) {
    routing {
        post("/auth/login") {
            val request = call.receive<LoginRequest>()
            val emailValid = request.email.isNotBlank() && request.email.length <= MAX_EMAIL_LENGTH
            val passwordValid = request.password.length in 1..MAX_PASSWORD_LENGTH
            if (!emailValid || !passwordValid) {
                authLogger.info("Auth login rejected: invalid input")
                call.respond(
                    HttpStatusCode.BadRequest,
                    ErrorResponse(code = "BAD_REQUEST", message = "Invalid login input"),
                )
                return@post
            }

            val user = userService.authenticate(request.email, request.password)
            if (user == null) {
                authLogger.info("Auth login failed: invalid credentials")
                call.respond(
                    HttpStatusCode.Unauthorized,
                    ErrorResponse(
                        code = "INVALID_CREDENTIALS",
                        message = "Invalid email or password",
                    ),
                )
                return@post
            }

            val token = jwtService.issueToken(user)
            authLogger.info("Auth login succeeded")
            call.response.header(HttpHeaders.CacheControl, "no-store")
            call.respond(
                HttpStatusCode.OK,
                LoginResponse(
                    token = token,
                    userId = user.id,
                    displayName = user.displayName,
                    roles = user.roles,
                ),
            )
        }

        authenticate(JWT_AUTH_NAME) {
            requireRole(UserRole.BUYER, UserRole.SELLER) {
                get("/auth/me") {
                    val principal = call.principal<AuthenticatedUser>()
                    val user = principal?.let { userService.findById(it.userId) }
                    if (user == null) {
                        call.respond(
                            HttpStatusCode.Unauthorized,
                            ErrorResponse(code = "UNAUTHORIZED", message = "Authentication required"),
                        )
                        return@get
                    }
                    call.respond(
                        HttpStatusCode.OK,
                        MeResponse(
                            userId = user.id,
                            email = user.email,
                            displayName = user.displayName,
                            roles = user.roles,
                        ),
                    )
                }
            }
        }
    }
}
