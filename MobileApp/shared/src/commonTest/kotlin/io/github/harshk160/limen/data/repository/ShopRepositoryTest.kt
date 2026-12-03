package io.github.harshk160.limen.data.repository

import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.dto.MenuItemInput
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.data.source.remote.ApiException
import io.github.harshk160.limen.data.source.remote.DEFAULT_DESKTOP_SERVER_URL
import io.github.harshk160.limen.data.source.remote.LimenApiClient
import io.github.harshk160.limen.data.source.remote.LimenHttpClientFactory
import io.github.harshk160.limen.data.source.remote.ServerEndpointStore
import io.github.harshk160.limen.data.source.remote.SessionStore
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.content.TextContent
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShopRepositoryTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private fun buildRepo(
        sessionStore: SessionStore = SessionStore(),
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): ShopRepository {
        val httpClient = LimenHttpClientFactory.create(MockEngine(handler))
        val apiClient =
            LimenApiClient(
                httpClient = httpClient,
                endpointStore = ServerEndpointStore(DEFAULT_DESKTOP_SERVER_URL),
                sessionStore = sessionStore,
            )
        return ShopRepository(apiClient = apiClient)
    }

    @Test
    fun addUpdateAndDeleteMenuItemReturnSuccessResults() = runTest {
        val sessionStore = SessionStore()
        sessionStore.signIn("seller-jwt", "u-seller-1", "Campus Canteen", setOf(UserRole.SELLER))

        val created = MenuItemDto("shop-1-item-6", "shop-1", "Test Samosa", Money(1_250L), null, true)
        val updated = MenuItemDto("shop-1-item-6", "shop-1", "Test Samosa", Money(1_500L), null, false)

        val repo =
            buildRepo(sessionStore = sessionStore) { request ->
                assertEquals("Bearer seller-jwt", request.headers[HttpHeaders.Authorization])
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Post to "/shop/menu" -> {
                        assertEquals(
                            """{"name":"Test Samosa","price":1250,"available":true}""",
                            (request.body as TextContent).text,
                        )
                        respond(Json.encodeToString(created), HttpStatusCode.Created, jsonHeaders)
                    }

                    HttpMethod.Put to "/shop/menu/shop-1-item-6" -> {
                        assertEquals(
                            """{"name":"Test Samosa","price":1500,"available":false}""",
                            (request.body as TextContent).text,
                        )
                        respond(Json.encodeToString(updated), HttpStatusCode.OK, jsonHeaders)
                    }

                    HttpMethod.Delete to "/shop/menu/shop-1-item-6" ->
                        respond(content = "", status = HttpStatusCode.NoContent)

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        assertEquals(created, repo.addMenuItem(MenuItemInput("Test Samosa", Money(1_250L))).getOrThrow())
        assertEquals(
            updated,
            repo.updateMenuItem("shop-1-item-6", MenuItemInput("Test Samosa", Money(1_500L), available = false)).getOrThrow(),
        )
        assertTrue(repo.deleteMenuItem("shop-1-item-6").isSuccess)
    }

    @Test
    fun menuMutationsPropagateApiExceptionAndClearSessionOnUnauthorized() = runTest {
        val sessionStore = SessionStore()
        sessionStore.signIn("seller-jwt", "u-seller-1", "Campus Canteen", setOf(UserRole.SELLER))

        val repo =
            buildRepo(sessionStore = sessionStore) { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Post to "/shop/menu" ->
                        respond(
                            Json.encodeToString(ErrorResponse("DUPLICATE_ITEM_NAME", "This shop already has an item with that name.")),
                            HttpStatusCode.Conflict,
                            jsonHeaders,
                        )

                    HttpMethod.Delete to "/shop/menu/missing" ->
                        respond(
                            Json.encodeToString(ErrorResponse("NOT_FOUND", "Menu item not found")),
                            HttpStatusCode.NotFound,
                            jsonHeaders,
                        )

                    HttpMethod.Put to "/shop/menu/shop-1-item-1" ->
                        respond(
                            Json.encodeToString(ErrorResponse("UNAUTHORIZED", "Token expired")),
                            HttpStatusCode.Unauthorized,
                            jsonHeaders,
                        )

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        val dupFailure = repo.addMenuItem(MenuItemInput("Veg Sandwich", Money(6_000L)))
        val dupEx = assertIs<ApiException>(dupFailure.exceptionOrNull())
        assertEquals(409, dupEx.statusCode)
        assertEquals("DUPLICATE_ITEM_NAME", dupEx.code)

        val notFoundFailure = repo.deleteMenuItem("missing")
        val notFoundEx = assertIs<ApiException>(notFoundFailure.exceptionOrNull())
        assertEquals(404, notFoundEx.statusCode)
        assertEquals("NOT_FOUND", notFoundEx.code)

        val unauthFailure = repo.updateMenuItem("shop-1-item-1", MenuItemInput("Veg Sandwich", Money(6_000L)))
        val unauthEx = assertIs<ApiException>(unauthFailure.exceptionOrNull())
        assertEquals(401, unauthEx.statusCode)
        assertEquals("UNAUTHORIZED", unauthEx.code)
        assertNull(sessionStore.session.value)
    }
}
