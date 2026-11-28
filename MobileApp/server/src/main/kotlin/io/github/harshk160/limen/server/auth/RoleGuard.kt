package io.github.harshk160.limen.server.auth

import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.UserRole
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.createRouteScopedPlugin
import io.ktor.server.application.install
import io.ktor.server.auth.AuthenticationChecked
import io.ktor.server.auth.principal
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.RouteSelector
import io.ktor.server.routing.RouteSelectorEvaluation
import io.ktor.server.routing.RoutingResolveContext

/**
 * Security rule: every route except `GET /health` and `POST /auth/login` MUST be inside
 * `authenticate(JWT_AUTH_NAME) { ... }` AND declare its required role(s) via `requireRole(...)`.
 */
fun Route.requireRole(
    vararg roles: UserRole,
    build: Route.() -> Unit,
): Route {
    require(roles.isNotEmpty()) { "requireRole must specify at least one UserRole" }
    val allowedRoles = roles.toSet()
    val authorizedRoute = createChild(RoleRouteSelector(allowedRoles))
    authorizedRoute.install(RoleAuthorizationPlugin) {
        this.allowedRoles = allowedRoles
    }
    authorizedRoute.build()
    return authorizedRoute
}

private class RoleAuthorizationConfig {
    var allowedRoles: Set<UserRole> = emptySet()
}

private val RoleAuthorizationPlugin =
    createRouteScopedPlugin(
        name = "RoleAuthorizationPlugin",
        createConfiguration = ::RoleAuthorizationConfig,
    ) {
        val allowedRoles = pluginConfig.allowedRoles
        on(AuthenticationChecked) { call ->
            if (call.response.isCommitted) return@on
            val principal = call.principal<AuthenticatedUser>()
            if (principal == null) {
                call.respond(
                    HttpStatusCode.Unauthorized,
                    ErrorResponse(code = "UNAUTHORIZED", message = "Authentication required"),
                )
                return@on
            }
            if (principal.roles.none { it in allowedRoles }) {
                call.respond(
                    HttpStatusCode.Forbidden,
                    ErrorResponse(code = "FORBIDDEN", message = "Insufficient permissions"),
                )
            }
        }
    }

internal data class RoleRouteSelector(
    private val allowedRoles: Set<UserRole>,
) : RouteSelector() {
    override suspend fun evaluate(
        context: RoutingResolveContext,
        segmentIndex: Int,
    ): RouteSelectorEvaluation = RouteSelectorEvaluation.Transparent

    override fun toString(): String = "(roles:${allowedRoles.joinToString(",")})"
}
