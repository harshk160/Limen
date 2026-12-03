package io.github.harshk160.limen.data.source.remote

import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.dto.CompleteOrderRequest
import io.github.harshk160.limen.core.dto.CreatePaymentResponse
import io.github.harshk160.limen.core.dto.LoginRequest
import io.github.harshk160.limen.core.dto.LoginResponse
import io.github.harshk160.limen.core.dto.MeResponse
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.dto.MenuItemInput
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.dto.PaymentDto
import io.github.harshk160.limen.core.dto.PlaceOrderRequest
import io.github.harshk160.limen.core.dto.ReportPaymentRequest
import io.github.harshk160.limen.core.dto.SettlementDto
import io.github.harshk160.limen.core.dto.ShopDto
import io.github.harshk160.limen.core.dto.UpdateShopStatusRequest
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlin.coroutines.cancellation.CancellationException

/**
 * Shared Ktor HTTP client for the Limen backend.
 * Uses `:libs:core` DTOs directly across clients without duplicating domain models (ADR-0001).
 */
class LimenApiClient(
    private val httpClient: HttpClient,
    private val endpointStore: ServerEndpointStore,
    private val sessionStore: SessionStore,
) {
    private val _sessionExpired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val sessionExpired: SharedFlow<Unit> = _sessionExpired.asSharedFlow()

    // --- Auth ---

    suspend fun login(request: LoginRequest): LoginResponse = executeJson(
        method = HttpMethod.Post,
        path = "/auth/login",
        authenticated = false,
    ) {
        contentType(ContentType.Application.Json)
        setBody(request)
    }

    suspend fun me(): MeResponse = executeJson(
        method = HttpMethod.Get,
        path = "/auth/me",
    )

    // --- Shops ---

    suspend fun listShops(): List<ShopDto> = executeJson(
        method = HttpMethod.Get,
        path = "/shops",
    )

    suspend fun getShop(shopId: String): ShopDto = executeJson(
        method = HttpMethod.Get,
        path = "/shops/${shopId.encodeURLPathPart()}",
    )

    suspend fun getShopMenu(shopId: String): List<MenuItemDto> = executeJson(
        method = HttpMethod.Get,
        path = "/shops/${shopId.encodeURLPathPart()}/menu",
    )

    suspend fun getMyShop(): ShopDto = executeJson(
        method = HttpMethod.Get,
        path = "/me/shop",
    )

    suspend fun updateShopStatus(
        shopId: String,
        request: UpdateShopStatusRequest,
    ): ShopDto = executeJson(
        method = HttpMethod.Put,
        path = "/shops/${shopId.encodeURLPathPart()}/status",
    ) {
        contentType(ContentType.Application.Json)
        setBody(request)
    }

    suspend fun addMenuItem(input: MenuItemInput): MenuItemDto = executeJson(
        method = HttpMethod.Post,
        path = "/shop/menu",
    ) {
        contentType(ContentType.Application.Json)
        setBody(input)
    }

    suspend fun updateMenuItem(
        itemId: String,
        input: MenuItemInput,
    ): MenuItemDto = executeJson(
        method = HttpMethod.Put,
        path = "/shop/menu/${itemId.encodeURLPathPart()}",
    ) {
        contentType(ContentType.Application.Json)
        setBody(input)
    }

    suspend fun deleteMenuItem(itemId: String) {
        executeNoContent(
            method = HttpMethod.Delete,
            path = "/shop/menu/${itemId.encodeURLPathPart()}",
        )
    }

    // --- Buyer Orders ---

    suspend fun placeOrder(request: PlaceOrderRequest): OrderDto = executeJson(
        method = HttpMethod.Post,
        path = "/orders",
    ) {
        contentType(ContentType.Application.Json)
        setBody(request)
    }

    suspend fun listBuyerOrders(): List<OrderDto> = executeJson(
        method = HttpMethod.Get,
        path = "/orders",
    )

    suspend fun getBuyerOrder(orderId: String): OrderDto = executeJson(
        method = HttpMethod.Get,
        path = "/orders/${orderId.encodeURLPathPart()}",
    )

    suspend fun cancelBuyerOrder(orderId: String): OrderDto = executeJson(
        method = HttpMethod.Post,
        path = "/orders/${orderId.encodeURLPathPart()}/cancel",
    )

    // --- Buyer Payments ---

    suspend fun createPayment(orderId: String): CreatePaymentResponse = executeJson(
        method = HttpMethod.Post,
        path = "/orders/${orderId.encodeURLPathPart()}/payments",
    )

    suspend fun latestPayment(orderId: String): PaymentDto? {
        val response =
            executeRaw(
                method = HttpMethod.Get,
                path = "/orders/${orderId.encodeURLPathPart()}/payment",
                authenticated = true,
            )
        if (response.status == HttpStatusCode.NotFound) {
            return null
        }
        return parseOrThrow(response, authenticated = true)
    }

    suspend fun reportPayment(
        attemptId: String,
        request: ReportPaymentRequest,
    ): PaymentDto = executeJson(
        method = HttpMethod.Post,
        path = "/payments/${attemptId.encodeURLPathPart()}/report",
    ) {
        contentType(ContentType.Application.Json)
        setBody(request)
    }

    suspend fun simulateVerification(attemptId: String): PaymentDto = executeJson(
        method = HttpMethod.Post,
        path = "/payments/${attemptId.encodeURLPathPart()}/simulate-verification",
    )

    // --- Seller Orders & Settlements ---

    suspend fun listShopOrders(): List<OrderDto> = executeJson(
        method = HttpMethod.Get,
        path = "/shop/orders",
    )

    suspend fun approveOrder(orderId: String): OrderDto = executeJson(
        method = HttpMethod.Post,
        path = "/shop/orders/${orderId.encodeURLPathPart()}/approve",
    )

    suspend fun rejectOrder(orderId: String): OrderDto = executeJson(
        method = HttpMethod.Post,
        path = "/shop/orders/${orderId.encodeURLPathPart()}/reject",
    )

    suspend fun prepareOrder(orderId: String): OrderDto = executeJson(
        method = HttpMethod.Post,
        path = "/shop/orders/${orderId.encodeURLPathPart()}/prepare",
    )

    suspend fun readyOrder(orderId: String): OrderDto = executeJson(
        method = HttpMethod.Post,
        path = "/shop/orders/${orderId.encodeURLPathPart()}/ready",
    )

    suspend fun cancelShopOrder(orderId: String): OrderDto = executeJson(
        method = HttpMethod.Post,
        path = "/shop/orders/${orderId.encodeURLPathPart()}/cancel",
    )

    suspend fun completeOrder(
        orderId: String,
        request: CompleteOrderRequest,
    ): OrderDto = executeJson(
        method = HttpMethod.Post,
        path = "/shop/orders/${orderId.encodeURLPathPart()}/complete",
    ) {
        contentType(ContentType.Application.Json)
        setBody(request)
    }

    suspend fun listShopSettlements(): List<SettlementDto> = executeJson(
        method = HttpMethod.Get,
        path = "/shop/settlements",
    )

    // --- Core Request / Auth / Error Handling ---

    private suspend inline fun <reified T> executeJson(
        method: HttpMethod,
        path: String,
        authenticated: Boolean = true,
        noinline configure: HttpRequestBuilder.() -> Unit = {},
    ): T {
        val response = executeRaw(method, path, authenticated, configure)
        return parseOrThrow(response, authenticated)
    }

    private suspend fun executeNoContent(
        method: HttpMethod,
        path: String,
        authenticated: Boolean = true,
        configure: HttpRequestBuilder.() -> Unit = {},
    ) {
        val response = executeRaw(method, path, authenticated, configure)
        if (response.status.isSuccess()) {
            return
        }
        val bodyText =
            try {
                response.bodyAsText()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw ApiException.networkError(cause = e)
            }

        if (authenticated && response.status == HttpStatusCode.Unauthorized) {
            sessionStore.signOut()
            _sessionExpired.tryEmit(Unit)
        }

        throw parseErrorResponse(response.status.value, bodyText)
    }

    private suspend fun executeRaw(
        method: HttpMethod,
        path: String,
        authenticated: Boolean,
        configure: HttpRequestBuilder.() -> Unit = {},
    ): HttpResponse {
        val targetUrl = "${endpointStore.currentBaseUrl()}$path"
        val token = if (authenticated) sessionStore.currentToken() else null
        return try {
            httpClient.request {
                this.method = method
                url(targetUrl)
                header(HttpHeaders.Accept, ContentType.Application.Json.toString())
                if (token != null) {
                    header(HttpHeaders.Authorization, "Bearer $token")
                }
                configure()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            throw e
        } catch (e: Exception) {
            throw ApiException.networkError(cause = e)
        }
    }

    private suspend inline fun <reified T> parseOrThrow(
        response: HttpResponse,
        authenticated: Boolean,
    ): T {
        val bodyText =
            try {
                response.bodyAsText()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw ApiException.networkError(cause = e)
            }

        if (response.status.isSuccess()) {
            return try {
                LimenHttpClientFactory.json.decodeFromString<T>(bodyText)
            } catch (e: Exception) {
                throw ApiException.httpFallback(response.status.value)
            }
        }

        if (authenticated && response.status == HttpStatusCode.Unauthorized) {
            sessionStore.signOut()
            _sessionExpired.tryEmit(Unit)
        }

        throw parseErrorResponse(response.status.value, bodyText)
    }

    private fun parseErrorResponse(
        statusCode: Int,
        bodyText: String,
    ): ApiException {
        val parsed =
            try {
                LimenHttpClientFactory.json.decodeFromString<ErrorResponse>(bodyText)
            } catch (_: Exception) {
                null
            }
        return if (parsed != null && parsed.code.isNotBlank()) {
            ApiException(
                statusCode = statusCode,
                code = parsed.code,
                message = parsed.message.ifBlank { ApiException.DEFAULT_UNEXPECTED_MESSAGE },
            )
        } else {
            ApiException.httpFallback(statusCode)
        }
    }
}
