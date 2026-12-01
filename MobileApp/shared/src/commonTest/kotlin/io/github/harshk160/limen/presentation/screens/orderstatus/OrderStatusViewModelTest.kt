package io.github.harshk160.limen.presentation.screens.orderstatus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.CreationExtras
import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.core.money.OrderLine
import io.github.harshk160.limen.core.money.calculateOrderAmounts
import io.github.harshk160.limen.data.BackgroundExecutor
import io.github.harshk160.limen.data.repository.OrderRepository
import io.github.harshk160.limen.data.source.remote.DEFAULT_ANDROID_SERVER_URL
import io.github.harshk160.limen.data.source.remote.LimenApiClient
import io.github.harshk160.limen.data.source.remote.LimenHttpClientFactory
import io.github.harshk160.limen.data.source.remote.ServerEndpointStore
import io.github.harshk160.limen.data.source.remote.SessionStore
import io.github.harshk160.limen.util.logging.TestCapturingLogger
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlin.reflect.KClass
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class OrderStatusViewModelTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
    private val managedStores = mutableListOf<ViewModelStore>()

    @BeforeTest
    fun setUp() {
        TestCapturingLogger.ensureStarted()
    }

    @AfterTest
    fun tearDown() {
        managedStores.forEach { it.clear() }
        managedStores.clear()
        Dispatchers.resetMain()
    }

    private fun sampleOrder(
        id: String = "ord-abcdef123456",
        status: OrderStatus,
        serverNowMillis: Long = 10_000L,
        approvalDeadlineMillis: Long? = if (status == OrderStatus.CREATED) 190_000L else null,
        paymentDeadlineMillis: Long? = if (status == OrderStatus.APPROVED) 310_000L else null,
        otp: String? = null,
    ): OrderDto {
        val lines = listOf(OrderLine("shop-1-item-2", "Masala Dosa", Money(8_000L), 2))
        return OrderDto(
            id = id,
            shopId = "shop-1",
            shopName = "Campus Canteen",
            buyerId = "u-buyer-1",
            buyerName = "Buyer One",
            status = status,
            lines = lines,
            amounts = calculateOrderAmounts(lines),
            createdAtMillis = 1_000L,
            statusSinceMillis = 1_000L,
            serverNowMillis = serverNowMillis,
            approvalDeadlineMillis = approvalDeadlineMillis,
            paymentDeadlineMillis = paymentDeadlineMillis,
            otp = otp,
        )
    }

    private data class OrderStatusFixture(
        val viewModel: OrderStatusViewModel,
        val store: ViewModelStore,
    )

    private inline fun TestScope.withFixture(
        orderId: String = "ord-abcdef123456",
        noinline handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
        block: (OrderStatusFixture) -> Unit,
    ) {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val sessionStore = SessionStore().apply {
            signIn("buyer-jwt", "u-buyer-1", "Buyer One", setOf(UserRole.BUYER))
        }
        val endpointStore = ServerEndpointStore(DEFAULT_ANDROID_SERVER_URL)
        val engine =
            MockEngine.create {
                this.dispatcher = dispatcher
                addHandler(handler)
            }
        val apiClient = LimenApiClient(LimenHttpClientFactory.create(engine), endpointStore, sessionStore)
        val orderRepository = OrderRepository(apiClient, BackgroundExecutor(dispatcher))

        val store = ViewModelStore().also { managedStores += it }
        val factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(
                    modelClass: KClass<T>,
                    extras: CreationExtras,
                ): T = OrderStatusViewModel(
                    orderId = orderId,
                    orderRepository = orderRepository,
                    monotonicMillis = { testScheduler.currentTime },
                ) as T
            }
        val viewModel = ViewModelProvider.create(store, factory)[OrderStatusViewModel::class]
        try {
            block(OrderStatusFixture(viewModel, store))
        } finally {
            store.clear()
        }
    }

    @Test
    fun mapsEveryOrderStatusToExpectedStepperOrFailureCard() {
        assertEquals(
            OrderProgressDisplay.Stepper(currentStepIndex = 0, allCompleted = false),
            mapOrderStatusToProgress(OrderStatus.CREATED),
        )
        assertEquals(
            OrderProgressDisplay.Stepper(currentStepIndex = 1, allCompleted = false),
            mapOrderStatusToProgress(OrderStatus.APPROVED),
        )
        assertEquals(
            OrderProgressDisplay.Stepper(currentStepIndex = 2, allCompleted = false),
            mapOrderStatusToProgress(OrderStatus.PAYMENT_CONFIRMED),
        )
        assertEquals(
            OrderProgressDisplay.Stepper(currentStepIndex = 3, allCompleted = false),
            mapOrderStatusToProgress(OrderStatus.PREPARING),
        )
        assertEquals(
            OrderProgressDisplay.Stepper(currentStepIndex = 4, allCompleted = false),
            mapOrderStatusToProgress(OrderStatus.READY),
        )
        assertEquals(
            OrderProgressDisplay.Stepper(currentStepIndex = 5, allCompleted = true),
            mapOrderStatusToProgress(OrderStatus.COMPLETED),
        )
        assertEquals(
            OrderProgressDisplay.FailureCard(OrderTerminalFailure.REJECTED),
            mapOrderStatusToProgress(OrderStatus.REJECTED),
        )
        assertEquals(
            OrderProgressDisplay.FailureCard(OrderTerminalFailure.APPROVAL_TIMED_OUT),
            mapOrderStatusToProgress(OrderStatus.APPROVAL_TIMED_OUT),
        )
        assertEquals(
            OrderProgressDisplay.FailureCard(OrderTerminalFailure.PAYMENT_TIMED_OUT),
            mapOrderStatusToProgress(OrderStatus.PAYMENT_TIMED_OUT),
        )
        assertEquals(
            OrderProgressDisplay.FailureCard(OrderTerminalFailure.CANCELLED),
            mapOrderStatusToProgress(OrderStatus.CANCELLED),
        )
    }

    @Test
    fun terminalStatusesStopPollingAndShowExpectedDisplay() = runTest {
        val terminalCases =
            listOf(
                OrderStatus.COMPLETED to OrderProgressDisplay.Stepper(5, allCompleted = true),
                OrderStatus.REJECTED to OrderProgressDisplay.FailureCard(OrderTerminalFailure.REJECTED),
                OrderStatus.APPROVAL_TIMED_OUT to OrderProgressDisplay.FailureCard(OrderTerminalFailure.APPROVAL_TIMED_OUT),
                OrderStatus.PAYMENT_TIMED_OUT to OrderProgressDisplay.FailureCard(OrderTerminalFailure.PAYMENT_TIMED_OUT),
                OrderStatus.CANCELLED to OrderProgressDisplay.FailureCard(OrderTerminalFailure.CANCELLED),
            )

        for ((status, expectedDisplay) in terminalCases) {
            var pollCount = 0
            withFixture(
                handler = { request ->
                    assertEquals(HttpMethod.Get, request.method)
                    assertEquals("/orders/ord-abcdef123456", request.url.encodedPath)
                    pollCount += 1
                    respond(Json.encodeToString(sampleOrder(status = status)), HttpStatusCode.OK, jsonHeaders)
                },
            ) { fixture ->
                runCurrent()
                assertEquals(1, pollCount)
                assertFalse(fixture.viewModel.uiState.value.isLoading)
                assertEquals(expectedDisplay, fixture.viewModel.uiState.value.progressDisplay)

                // Advance well past multiple polling intervals -> zero extra requests
                advanceTimeBy(OrderStatusViewModel.DEFAULT_POLL_INTERVAL_MILLIS * 5)
                runCurrent()
                assertEquals(1, pollCount)
            }
        }
    }

    @Test
    fun failedPollKeepsLastDataShowsBannerAndClearsOnRecovery() = runTest {
        var pollCount = 0
        withFixture(
            handler = {
                pollCount += 1
                when (pollCount) {
                    1 -> respond(Json.encodeToString(sampleOrder(status = OrderStatus.CREATED)), HttpStatusCode.OK, jsonHeaders)

                    2 -> respond(
                        Json.encodeToString(ErrorResponse("SERVER_ERROR", "Temporary error")),
                        HttpStatusCode.ServiceUnavailable,
                        jsonHeaders,
                    )

                    else -> respond(
                        Json.encodeToString(sampleOrder(status = OrderStatus.APPROVED)),
                        HttpStatusCode.OK,
                        jsonHeaders,
                    )
                }
            },
        ) { fixture ->
            runCurrent()
            assertEquals(OrderStatus.CREATED, fixture.viewModel.uiState.value.order?.status)
            assertFalse(fixture.viewModel.uiState.value.isServerUnreachable)

            // Poll #2 fails -> keeps CREATED order and shows unreachable banner
            advanceTimeBy(OrderStatusViewModel.DEFAULT_POLL_INTERVAL_MILLIS)
            runCurrent()
            assertEquals(OrderStatus.CREATED, fixture.viewModel.uiState.value.order?.status)
            assertTrue(fixture.viewModel.uiState.value.isServerUnreachable)

            // Poll #3 succeeds -> updates order to APPROVED and clears banner
            advanceTimeBy(OrderStatusViewModel.DEFAULT_POLL_INTERVAL_MILLIS)
            runCurrent()
            assertEquals(OrderStatus.APPROVED, fixture.viewModel.uiState.value.order?.status)
            assertFalse(fixture.viewModel.uiState.value.isServerUnreachable)
        }
    }

    @Test
    fun notFound404ShowsNotFoundStateAndStopsPolling() = runTest {
        var pollCount = 0
        withFixture(
            handler = {
                pollCount += 1
                respond(
                    Json.encodeToString(ErrorResponse("NOT_FOUND", "Order not found")),
                    HttpStatusCode.NotFound,
                    jsonHeaders,
                )
            },
        ) { fixture ->
            runCurrent()
            assertEquals(1, pollCount)
            assertFalse(fixture.viewModel.uiState.value.isLoading)
            assertTrue(fixture.viewModel.uiState.value.isNotFound)
            assertFalse(fixture.viewModel.uiState.value.isServerUnreachable)
            assertFalse(fixture.viewModel.uiState.value.canCancel)

            advanceTimeBy(OrderStatusViewModel.DEFAULT_POLL_INTERVAL_MILLIS * 4)
            runCurrent()
            assertEquals(1, pollCount)
        }
    }

    @Test
    fun pollingStopsWhenViewModelIsCleared() = runTest {
        var pollCount = 0
        withFixture(
            handler = {
                pollCount += 1
                respond(Json.encodeToString(sampleOrder(status = OrderStatus.PREPARING)), HttpStatusCode.OK, jsonHeaders)
            },
        ) { fixture ->
            runCurrent()
            assertEquals(1, pollCount)

            advanceTimeBy(OrderStatusViewModel.DEFAULT_POLL_INTERVAL_MILLIS)
            runCurrent()
            assertEquals(2, pollCount)

            fixture.store.clear()
            advanceTimeBy(OrderStatusViewModel.DEFAULT_POLL_INTERVAL_MILLIS * 4)
            runCurrent()
            assertEquals(2, pollCount)
        }
    }

    @Test
    fun countdownTicksLocallyEverySecondFromServerNowAndClampsAtZero() = runTest {
        var pollCount = 0
        withFixture(
            handler = {
                pollCount += 1
                if (pollCount == 1) {
                    respond(
                        Json.encodeToString(
                            sampleOrder(
                                status = OrderStatus.CREATED,
                                serverNowMillis = 10_000L,
                                approvalDeadlineMillis = 12_000L, // 2 seconds left
                            ),
                        ),
                        HttpStatusCode.OK,
                        jsonHeaders,
                    )
                } else {
                    // Fail subsequent polls so local elapsed time keeps ticking past the deadline
                    respond(
                        Json.encodeToString(ErrorResponse("TEMP", "Offline")),
                        HttpStatusCode.ServiceUnavailable,
                        jsonHeaders,
                    )
                }
            },
        ) { fixture ->
            runCurrent()
            assertEquals("00:02", fixture.viewModel.uiState.value.countdownText)
            assertEquals("#123456", fixture.viewModel.uiState.value.shortOrderNumber)

            // After 1s (before next 2s poll) -> locally ticks to 00:01
            advanceTimeBy(1_000L)
            runCurrent()
            assertEquals(1, pollCount)
            assertEquals("00:01", fixture.viewModel.uiState.value.countdownText)

            // After 2s -> ticks to 00:00
            advanceTimeBy(1_000L)
            runCurrent()
            assertEquals("00:00", fixture.viewModel.uiState.value.countdownText)

            // After 5s -> stays clamped at 00:00
            advanceTimeBy(3_000L)
            runCurrent()
            assertEquals("00:00", fixture.viewModel.uiState.value.countdownText)
        }
    }

    @Test
    fun otpShownOnlyWhenReadyWithNonNullOtpAndRedactedFromToStringAndLogs() = runTest {
        val secretOtp = "7391"

        // READY with valid OTP -> visible in UI state, redacted in toString(), never logged
        withFixture(
            handler = {
                respond(
                    Json.encodeToString(sampleOrder(status = OrderStatus.READY, otp = secretOtp)),
                    HttpStatusCode.OK,
                    jsonHeaders,
                )
            },
        ) { fixture ->
            runCurrent()
            val state = fixture.viewModel.uiState.value
            assertTrue(state.isOtpCardVisible)
            assertEquals(secretOtp, state.pickupOtp)
            assertNull(state.order?.otp)
            assertFalse(state.toString().contains(secretOtp))
            assertTrue(state.toString().contains("<redacted>"))
            assertTrue(TestCapturingLogger.messages.none { it.contains(secretOtp) })
        }

        // READY with null OTP -> card hidden
        withFixture(
            handler = {
                respond(
                    Json.encodeToString(sampleOrder(status = OrderStatus.READY, otp = null)),
                    HttpStatusCode.OK,
                    jsonHeaders,
                )
            },
        ) { fixture ->
            runCurrent()
            assertFalse(fixture.viewModel.uiState.value.isOtpCardVisible)
            assertNull(fixture.viewModel.uiState.value.pickupOtp)
        }

        // Non-READY status (even if an OTP string were somehow present) -> card hidden & stripped
        withFixture(
            handler = {
                respond(
                    Json.encodeToString(sampleOrder(status = OrderStatus.PREPARING, otp = secretOtp)),
                    HttpStatusCode.OK,
                    jsonHeaders,
                )
            },
        ) { fixture ->
            runCurrent()
            assertFalse(fixture.viewModel.uiState.value.isOtpCardVisible)
            assertNull(fixture.viewModel.uiState.value.pickupOtp)
            assertNull(fixture.viewModel.uiState.value.order?.otp)
            assertFalse(fixture.viewModel.uiState.value.toString().contains(secretOtp))
        }
    }

    @Test
    fun cancelShownOnlyForCreatedAndApproved() {
        for (status in OrderStatus.entries) {
            val state = OrderStatusUiState(orderId = "ord-1", isLoading = false, order = sampleOrder(status = status))
            val expected = status == OrderStatus.CREATED || status == OrderStatus.APPROVED
            assertEquals(expected, state.canCancel, "Unexpected canCancel for $status")
        }
    }

    @Test
    fun cancelRequiresConfirmationThenCancelsAndStopsPolling() = runTest {
        var getCount = 0
        var cancelCount = 0
        withFixture(
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/orders/ord-abcdef123456" -> {
                        getCount += 1
                        respond(Json.encodeToString(sampleOrder(status = OrderStatus.CREATED)), HttpStatusCode.OK, jsonHeaders)
                    }

                    HttpMethod.Post to "/orders/ord-abcdef123456/cancel" -> {
                        cancelCount += 1
                        respond(Json.encodeToString(sampleOrder(status = OrderStatus.CANCELLED)), HttpStatusCode.OK, jsonHeaders)
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()
            assertEquals(1, getCount)
            assertEquals(0, cancelCount)

            // Requesting cancel opens dialog without calling API
            fixture.viewModel.onUiEvent(OrderStatusUiEvent.CancelRequested)
            assertTrue(fixture.viewModel.uiState.value.isCancelConfirmationVisible)
            runCurrent()
            assertEquals(0, cancelCount)

            // Dismissing closes dialog without calling API
            fixture.viewModel.onUiEvent(OrderStatusUiEvent.CancelDismissed)
            assertFalse(fixture.viewModel.uiState.value.isCancelConfirmationVisible)
            runCurrent()
            assertEquals(0, cancelCount)

            // Confirming calls cancel endpoint, updates to CANCELLED, and stops polling
            fixture.viewModel.onUiEvent(OrderStatusUiEvent.CancelRequested)
            fixture.viewModel.onUiEvent(OrderStatusUiEvent.CancelConfirmed)
            runCurrent()

            assertEquals(1, cancelCount)
            assertFalse(fixture.viewModel.uiState.value.isCancelling)
            assertFalse(fixture.viewModel.uiState.value.isCancelConfirmationVisible)
            assertEquals(OrderStatus.CANCELLED, fixture.viewModel.uiState.value.order?.status)
            assertEquals(
                OrderProgressDisplay.FailureCard(OrderTerminalFailure.CANCELLED),
                fixture.viewModel.uiState.value.progressDisplay,
            )

            val pollsAfterCancel = getCount
            advanceTimeBy(OrderStatusViewModel.DEFAULT_POLL_INTERVAL_MILLIS * 4)
            runCurrent()
            assertEquals(pollsAfterCancel, getCount)
        }
    }

    @Test
    fun cancelInvalidTransitionShowsOrderJustChangedAndImmediatelyRepolls() = runTest {
        var getCount = 0
        withFixture(
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/orders/ord-abcdef123456" -> {
                        getCount += 1
                        val status = if (getCount == 1) OrderStatus.APPROVED else OrderStatus.PAYMENT_CONFIRMED
                        respond(Json.encodeToString(sampleOrder(status = status)), HttpStatusCode.OK, jsonHeaders)
                    }

                    HttpMethod.Post to "/orders/ord-abcdef123456/cancel" -> {
                        respond(
                            Json.encodeToString(ErrorResponse("INVALID_TRANSITION", "Order already paid")),
                            HttpStatusCode.Conflict,
                            jsonHeaders,
                        )
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()
            assertEquals(1, getCount)
            assertEquals(OrderStatus.APPROVED, fixture.viewModel.uiState.value.order?.status)

            fixture.viewModel.onUiEvent(OrderStatusUiEvent.CancelRequested)
            fixture.viewModel.onUiEvent(OrderStatusUiEvent.CancelConfirmed)
            runCurrent()

            assertEquals(2, getCount)
            assertFalse(fixture.viewModel.uiState.value.isCancelling)
            assertEquals(OrderStatusActionMessage.OrderJustChanged, fixture.viewModel.uiState.value.actionMessage)
            assertEquals(OrderStatus.PAYMENT_CONFIRMED, fixture.viewModel.uiState.value.order?.status)
        }
    }

    @Test
    fun cancelBusyGuardIgnoresDoubleTapWhileInFlight() = runTest {
        val cancelGate = CompletableDeferred<Unit>()
        var cancelCount = 0
        withFixture(
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/orders/ord-abcdef123456" ->
                        respond(Json.encodeToString(sampleOrder(status = OrderStatus.CREATED)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Post to "/orders/ord-abcdef123456/cancel" -> {
                        cancelCount += 1
                        cancelGate.await()
                        respond(Json.encodeToString(sampleOrder(status = OrderStatus.CANCELLED)), HttpStatusCode.OK, jsonHeaders)
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()

            fixture.viewModel.onUiEvent(OrderStatusUiEvent.CancelRequested)
            fixture.viewModel.onUiEvent(OrderStatusUiEvent.CancelConfirmed)
            runCurrent()
            assertTrue(fixture.viewModel.uiState.value.isCancelling)
            assertEquals(1, cancelCount)

            // Second tap while busy sends no second request
            fixture.viewModel.onUiEvent(OrderStatusUiEvent.CancelConfirmed)
            runCurrent()
            assertEquals(1, cancelCount)

            cancelGate.complete(Unit)
            runCurrent()
            assertFalse(fixture.viewModel.uiState.value.isCancelling)
            assertEquals(1, cancelCount)
            assertEquals(OrderStatus.CANCELLED, fixture.viewModel.uiState.value.order?.status)
        }
    }

    @Test
    fun paymentPlaceholderShownAndDisabledOnlyInApprovedStatus() = runTest {
        withFixture(
            handler = {
                respond(Json.encodeToString(sampleOrder(status = OrderStatus.APPROVED)), HttpStatusCode.OK, jsonHeaders)
            },
        ) { fixture ->
            runCurrent()
            val state = fixture.viewModel.uiState.value
            assertTrue(state.showPaymentPlaceholder)
            assertFalse(state.isPayWithUpiEnabled)
        }

        for (status in OrderStatus.entries) {
            val state = OrderStatusUiState(orderId = "ord-1", isLoading = false, order = sampleOrder(status = status))
            assertEquals(status == OrderStatus.APPROVED, state.showPaymentPlaceholder)
            assertFalse(state.isPayWithUpiEnabled)
        }
    }
}
