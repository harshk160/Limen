package io.github.harshk160.limen.data.repository

import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.PaymentStatus
import io.github.harshk160.limen.core.domain.ReportedUpiResult
import io.github.harshk160.limen.core.domain.SettlementStatus
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.core.dto.CreatePaymentResponse
import io.github.harshk160.limen.core.dto.LoginResponse
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.dto.OrderItemRequest
import io.github.harshk160.limen.core.dto.PaymentDto
import io.github.harshk160.limen.core.dto.PaymentInstructionsDto
import io.github.harshk160.limen.core.dto.PlaceOrderRequest
import io.github.harshk160.limen.core.dto.ReportPaymentRequest
import io.github.harshk160.limen.core.dto.SettlementDto
import io.github.harshk160.limen.core.dto.ShopDto
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.core.money.OrderLine
import io.github.harshk160.limen.core.money.calculateOrderAmounts
import io.github.harshk160.limen.core.payment.PaymentRepository
import io.github.harshk160.limen.data.BackgroundExecutor
import io.github.harshk160.limen.data.source.preferences.FakeUserPreferences
import io.github.harshk160.limen.data.source.remote.ApiException
import io.github.harshk160.limen.data.source.remote.DEFAULT_DESKTOP_SERVER_URL
import io.github.harshk160.limen.data.source.remote.LimenApiClient
import io.github.harshk160.limen.data.source.remote.LimenHttpClientFactory
import io.github.harshk160.limen.data.source.remote.ServerEndpointStore
import io.github.harshk160.limen.data.source.remote.SessionStore
import io.github.harshk160.limen.subscription.api.NoOpSubscriptionProvider
import io.github.harshk160.limen.util.ApplicationScope
import io.github.harshk160.limen.util.analytics.NoImplAnalytics
import io.github.harshk160.limen.util.logging.Logger
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.dsl.module
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LimenRepositoriesTest {
    private object CapturingLogger : Logger {
        val messages = mutableListOf<String>()

        fun clear() {
            messages.clear()
        }

        override fun initialize(isDebug: Boolean) {}

        override fun e(
            message: String,
            throwable: Throwable?,
            tag: String?,
        ) {
            messages += "E:$message:${throwable?.message.orEmpty()}"
        }

        override fun d(
            message: String,
            throwable: Throwable?,
            tag: String?,
        ) {
            messages += "D:$message:${throwable?.message.orEmpty()}"
        }

        override fun i(
            message: String,
            throwable: Throwable?,
            tag: String?,
        ) {
            messages += "I:$message:${throwable?.message.orEmpty()}"
        }
    }

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    @BeforeTest
    fun setupKoinLogger() {
        CapturingLogger.clear()
        if (GlobalContext.getOrNull() == null) {
            startKoin {
                modules(
                    module {
                        single<Logger> { CapturingLogger }
                    },
                )
            }
        }
    }

    @Test
    fun loginStoresSessionSendsBearerTokenUpdatesUserRepositoryAndNeverLogsSecrets() = runTest {
        val secretJwt = "eyJhbGciOiJIUzI1NiJ9.limen-secret-jwt-value-98765.sig"
        val secretPassword = "SuperSecret-Demo-Password-42!"
        val seenAuthHeaders = mutableListOf<String?>()

        val sessionStore = SessionStore()
        val endpointStore = ServerEndpointStore(DEFAULT_DESKTOP_SERVER_URL)
        val shop = ShopDto("shop-1", "Campus Canteen", "Main", 30.7333, 76.7794, ShopStatus.ACCEPTING, 10)

        val engine =
            MockEngine { request ->
                seenAuthHeaders += request.headers[HttpHeaders.Authorization]
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Post to "/auth/login" ->
                        respond(
                            Json.encodeToString(
                                LoginResponse(
                                    token = secretJwt,
                                    userId = "u-buyer-1",
                                    displayName = "Buyer One",
                                    roles = setOf(UserRole.BUYER),
                                ),
                            ),
                            HttpStatusCode.OK,
                            jsonHeaders,
                        )

                    HttpMethod.Get to "/shops" ->
                        respond(Json.encodeToString(listOf(shop)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shops/shop-missing" ->
                        respond(
                            Json.encodeToString(ErrorResponse("NOT_FOUND", "Shop not found")),
                            HttpStatusCode.NotFound,
                            jsonHeaders,
                        )

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        val executor = BackgroundExecutor(StandardTestDispatcher(testScheduler))
        val apiClient = LimenApiClient(LimenHttpClientFactory.create(engine), endpointStore, sessionStore)
        val authRepo = AuthRepository(apiClient, sessionStore, executor)
        val shopRepo = ShopRepository(apiClient, executor)

        val userRepo =
            UserRepository(
                subscriptionRepository =
                SubscriptionRepository(
                    subscriptionProvider = NoOpSubscriptionProvider,
                    userPreferences = FakeUserPreferences(),
                    analytics = NoImplAnalytics,
                    backgroundExecutor = executor,
                    applicationScope = ApplicationScope(),
                ),
                userPreferences = FakeUserPreferences(),
                backgroundExecutor = executor,
                applicationScope = backgroundScope,
                sessionStore = sessionStore,
            )

        // Before login: UserRepository reports failure (signed out).
        assertTrue(userRepo.currentUser.first().isFailure)

        val loginResult = authRepo.login("buyer1@limen.demo", secretPassword)
        assertTrue(loginResult.isSuccess)
        assertEquals("u-buyer-1", sessionStore.session.value?.userId)

        val currentUser = userRepo.currentUser.first { it.isSuccess }.getOrThrow()
        assertEquals("u-buyer-1", currentUser.id)
        assertEquals("Buyer One", currentUser.displayName)
        assertFalse(currentUser.isAnonymous)

        // Next call carries the Bearer token stored from login.
        val shopsResult = shopRepo.listShops()
        assertEquals(listOf(shop), shopsResult.getOrThrow())
        assertEquals(listOf(null, "Bearer $secretJwt"), seenAuthHeaders)

        // Trigger a failing call so BackgroundExecutor writes to AppLogger.
        val missingResult = shopRepo.getShop("shop-missing")
        assertTrue(missingResult.isFailure)
        val apiErr = assertIs<ApiException>(missingResult.exceptionOrNull())
        assertEquals("NOT_FOUND", apiErr.code)

        // Confirm logs were captured and contain neither the JWT nor the password.
        assertTrue(CapturingLogger.messages.isNotEmpty(), "Expected BackgroundExecutor to log the failure")
        assertTrue(
            CapturingLogger.messages.none { it.contains(secretJwt) },
            "JWT leaked into logs: ${CapturingLogger.messages}",
        )
        assertTrue(
            CapturingLogger.messages.none { it.contains(secretPassword) },
            "Password leaked into logs: ${CapturingLogger.messages}",
        )

        // Logout clears both SessionStore and UserRepository.
        authRepo.logout()
        assertNull(sessionStore.session.value)
        assertTrue(userRepo.currentUser.first { it.isFailure }.isFailure)
    }

    @Test
    fun loginFailureStoresNothingAndReturnsServerErrorCode() = runTest {
        val sessionStore = SessionStore()
        val endpointStore = ServerEndpointStore(DEFAULT_DESKTOP_SERVER_URL)
        val engine =
            MockEngine {
                respond(
                    Json.encodeToString(ErrorResponse("INVALID_CREDENTIALS", "Invalid email or password")),
                    HttpStatusCode.Unauthorized,
                    jsonHeaders,
                )
            }

        val executor = BackgroundExecutor(UnconfinedTestDispatcher(testScheduler))
        val authRepo = AuthRepository(LimenApiClient(LimenHttpClientFactory.create(engine), endpointStore, sessionStore), sessionStore, executor)

        val result = authRepo.login("buyer1@limen.demo", "wrong-password-123")
        assertTrue(result.isFailure)
        val err = assertIs<ApiException>(result.exceptionOrNull())
        assertEquals(401, err.statusCode)
        assertEquals("INVALID_CREDENTIALS", err.code)
        assertEquals("Invalid email or password", err.message)
        assertNull(sessionStore.session.value)
        assertTrue(CapturingLogger.messages.none { it.contains("wrong-password-123") })
    }

    @Test
    fun shopOrderAndRemotePaymentRepositoriesWrapResponsesInResult() = runTest {
        val sessionStore = SessionStore().apply {
            signIn("jwt-2", "u-buyer-1", "Buyer One", setOf(UserRole.BUYER, UserRole.SELLER))
        }
        val endpointStore = ServerEndpointStore(DEFAULT_DESKTOP_SERVER_URL)
        val lines = listOf(OrderLine("shop-1-item-2", "Masala Dosa", Money(8_000L), 2))
        val order =
            OrderDto(
                id = "ord-1",
                shopId = "shop-1",
                shopName = "Campus Canteen",
                buyerId = "u-buyer-1",
                buyerName = "Buyer One",
                status = OrderStatus.CREATED,
                lines = lines,
                amounts = calculateOrderAmounts(lines),
                createdAtMillis = 1_000L,
                statusSinceMillis = 1_000L,
                serverNowMillis = 1_000L,
                approvalDeadlineMillis = 181_000L,
                paymentDeadlineMillis = null,
                otp = null,
            )
        val payment =
            PaymentDto(
                id = "pay-1",
                orderId = "ord-1",
                amount = Money(16_800L),
                status = PaymentStatus.VERIFIED,
                verificationMode = "SIMULATED",
                upiTransactionRef = "UTR-9",
                requiresAttention = false,
                createdAtMillis = 2_000L,
                updatedAtMillis = 3_000L,
            )
        val createdPay =
            CreatePaymentResponse(
                payment = payment.copy(status = PaymentStatus.PENDING),
                instructions = PaymentInstructionsDto("pay-1", "ord-1", Money(16_800L), "demo@upi", "Limen", "Limen order ord-1"),
            )
        val menuItem = MenuItemDto("shop-1-item-2", "shop-1", "Masala Dosa", Money(8_000L), null, true)
        val settlement = SettlementDto("set-1", "ord-1", "shop-1", Money(16_000L), SettlementStatus.SETTLEMENT_PENDING, 4_000L)

        val engine =
            MockEngine { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/shops/shop-1/menu" ->
                        respond(Json.encodeToString(listOf(menuItem)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Post to "/orders" ->
                        respond(Json.encodeToString(order), HttpStatusCode.Created, jsonHeaders)

                    HttpMethod.Post to "/shop/orders/ord-1/approve" ->
                        respond(Json.encodeToString(order.copy(status = OrderStatus.APPROVED)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/settlements" ->
                        respond(Json.encodeToString(listOf(settlement)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Post to "/orders/ord-1/payments" ->
                        respond(Json.encodeToString(createdPay), HttpStatusCode.Created, jsonHeaders)

                    HttpMethod.Post to "/payments/pay-1/report" ->
                        respond(Json.encodeToString(payment.copy(status = PaymentStatus.PAYMENT_REPORTED)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Post to "/payments/pay-1/simulate-verification" ->
                        respond(Json.encodeToString(payment), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/orders/ord-1/payment" ->
                        respond(Json.encodeToString(payment), HttpStatusCode.OK, jsonHeaders)

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        val executor = BackgroundExecutor(StandardTestDispatcher(testScheduler))
        val apiClient = LimenApiClient(LimenHttpClientFactory.create(engine), endpointStore, sessionStore)
        val shopRepo = ShopRepository(apiClient, executor)
        val orderRepo = OrderRepository(apiClient, executor)
        val paymentRepo: PaymentRepository = RemotePaymentRepository(apiClient, executor)

        assertEquals(listOf(menuItem), shopRepo.getMenu("shop-1").getOrThrow())
        assertEquals(order, orderRepo.placeOrder(PlaceOrderRequest("shop-1", listOf(OrderItemRequest("shop-1-item-2", 2)))).getOrThrow())
        assertEquals(OrderStatus.APPROVED, orderRepo.approveOrder("ord-1").getOrThrow().status)
        assertEquals(listOf(settlement), orderRepo.listShopSettlements().getOrThrow())
        assertEquals(createdPay, paymentRepo.createPayment("ord-1").getOrThrow())
        assertEquals(
            PaymentStatus.PAYMENT_REPORTED,
            paymentRepo.reportPayment("pay-1", ReportPaymentRequest(ReportedUpiResult.SUCCESS)).getOrThrow().status,
        )
        assertEquals(PaymentStatus.VERIFIED, paymentRepo.verifyPayment("pay-1").getOrThrow().status)
        assertEquals(payment, paymentRepo.latestPayment("ord-1").getOrThrow())
    }
}
