package io.github.harshk160.limen.server.auth

import io.github.harshk160.limen.server.ServerConfig
import io.github.harshk160.limen.server.limenModule
import io.ktor.server.application.Application
import io.ktor.server.application.plugin
import io.ktor.server.response.respondText
import io.ktor.server.routing.HttpMethodRouteSelector
import io.ktor.server.routing.PathSegmentConstantRouteSelector
import io.ktor.server.routing.PathSegmentOptionalParameterRouteSelector
import io.ktor.server.routing.PathSegmentParameterRouteSelector
import io.ktor.server.routing.PathSegmentTailcardRouteSelector
import io.ktor.server.routing.PathSegmentWildcardRouteSelector
import io.ktor.server.routing.RoutingNode
import io.ktor.server.routing.RoutingRoot
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RouteInventoryTest {
    private val testConfig =
        ServerConfig(
            jwtSecret = "test-only-hmac256-signing-secret-32-bytes",
            passwordIterations = 1_000,
            demoPassword = "test-demo-password",
        )

    private val allowedPublicRoutes: Set<String> =
        setOf(
            "GET /health",
            "POST /auth/login",
        )

    @Test
    fun everyHandlerRouteExceptPublicAllowlistIsUnderRoleGuard() = testApplication {
        var unguarded: List<String> = emptyList()
        var discoveredCount = 0

        application {
            limenModule(testConfig)
            val inventory = collectRouteInventory(this)
            discoveredCount = inventory.size
            unguarded = findUnguardedRoutes(inventory)
        }

        startApplication()

        assertTrue(discoveredCount >= 8, "Expected at least 8 registered routes, found $discoveredCount")
        assertEquals(
            emptyList(),
            unguarded,
            "Found routes missing requireRole(...): $unguarded",
        )
    }

    @Test
    fun inventoryCheckerDetectsDeliberatelyUnguardedRoute() = testApplication {
        var unguarded: List<String> = emptyList()

        application {
            limenModule(testConfig)
            routing {
                get("/unguarded-leak") {
                    call.respondText("should-be-caught")
                }
            }
            unguarded = findUnguardedRoutes(collectRouteInventory(this))
        }

        startApplication()

        assertEquals(listOf("GET /unguarded-leak"), unguarded)
    }

    private data class RouteEntry(
        val signature: String,
        val hasRoleGuard: Boolean,
    )

    private fun findUnguardedRoutes(inventory: List<RouteEntry>): List<String> = inventory
        .filter { !it.hasRoleGuard && it.signature !in allowedPublicRoutes }
        .map { it.signature }

    private fun collectRouteInventory(application: Application): List<RouteEntry> {
        val root = application.plugin(RoutingRoot)
        val results = mutableListOf<RouteEntry>()
        walk(root, results)
        return results
    }

    private fun walk(
        node: RoutingNode,
        results: MutableList<RouteEntry>,
    ) {
        val selector = node.selector
        if (selector is HttpMethodRouteSelector) {
            val method = selector.method.value
            val path = buildPath(node)
            results += RouteEntry(
                signature = "$method $path",
                hasRoleGuard = hasRoleGuardAncestor(node),
            )
        }
        for (child in node.children) {
            walk(child, results)
        }
    }

    private fun hasRoleGuardAncestor(node: RoutingNode): Boolean {
        var current: RoutingNode? = node
        while (current != null) {
            if (current.selector is RoleRouteSelector) return true
            current = current.parent
        }
        return false
    }

    private fun buildPath(node: RoutingNode): String {
        val segments = ArrayDeque<String>()
        var current: RoutingNode? = node
        while (current != null) {
            when (val sel = current.selector) {
                is PathSegmentConstantRouteSelector -> segments.addFirst(sel.value)
                is PathSegmentParameterRouteSelector -> segments.addFirst("{${sel.name}}")
                is PathSegmentOptionalParameterRouteSelector -> segments.addFirst("{${sel.name}?}")
                is PathSegmentTailcardRouteSelector -> segments.addFirst("{${sel.name}...}")
                is PathSegmentWildcardRouteSelector -> segments.addFirst("*")
            }
            current = current.parent
        }
        return "/" + segments.joinToString("/")
    }
}
