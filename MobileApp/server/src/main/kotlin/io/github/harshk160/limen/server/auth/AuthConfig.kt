package io.github.harshk160.limen.server.auth

import com.auth0.jwt.JWT
import com.auth0.jwt.JWTVerifier
import com.auth0.jwt.algorithms.Algorithm
import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.server.ServerConfig
import io.github.harshk160.limen.server.users.api.User
import io.github.harshk160.limen.server.users.api.UserService
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.jwt.jwt
import io.ktor.server.response.respond
import java.util.Date
import java.util.UUID

const val JWT_AUTH_NAME: String = "auth-jwt"

data class AuthenticatedUser(
    val userId: String,
    val roles: Set<UserRole>,
)

class JwtService(
    private val config: ServerConfig,
    private val nowProvider: () -> Long = System::currentTimeMillis,
) {
    private val algorithm: Algorithm = Algorithm.HMAC256(config.jwtSecret)

    val verifier: JWTVerifier =
        JWT
            .require(algorithm)
            .withIssuer(config.jwtIssuer)
            .withAudience(config.jwtAudience)
            .withClaimPresence("exp")
            .build()

    fun issueToken(user: User): String {
        val nowMillis = nowProvider()
        val expiresAtMillis = nowMillis + config.tokenTtlMillis
        return JWT
            .create()
            .withIssuer(config.jwtIssuer)
            .withAudience(config.jwtAudience)
            .withSubject(user.id)
            .withClaim("roles", user.roles.map { it.name }.sorted())
            .withIssuedAt(Date(nowMillis))
            .withExpiresAt(Date(expiresAtMillis))
            .withJWTId(UUID.randomUUID().toString())
            .sign(algorithm)
    }
}

fun Application.installJwtAuth(
    jwtService: JwtService,
    userService: UserService,
) {
    install(Authentication) {
        jwt(JWT_AUTH_NAME) {
            realm = "limen"
            verifier(jwtService.verifier)
            validate { credential ->
                val subject = credential.payload.subject?.takeIf { it.isNotBlank() } ?: return@validate null
                if (credential.payload.expiresAt == null) return@validate null
                val user = userService.findById(subject) ?: return@validate null
                // Roles are loaded from the store on every request, never trusted from the token claim.
                AuthenticatedUser(
                    userId = user.id,
                    roles = user.roles,
                )
            }
            challenge { _, _ ->
                call.respond(
                    HttpStatusCode.Unauthorized,
                    ErrorResponse(code = "UNAUTHORIZED", message = "Authentication required"),
                )
            }
        }
    }
}
