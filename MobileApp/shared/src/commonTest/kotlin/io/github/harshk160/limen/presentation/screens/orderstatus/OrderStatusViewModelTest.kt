package io.github.harshk160.limen.presentation.screens.orderstatus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.CreationExtras
import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.PaymentStatus
import io.github.harshk160.limen.core.domain.ReportedUpiResult
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.core.dto.CreatePaymentResponse
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.dto.PaymentDto
import io.github.harshk160.limen.core.dto.PaymentInstructionsDto
import io.github.harshk160.limen.core.dto.ReportPaymentRequest
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.core.money.OrderLine
import io.github.harshk160.limen.core.money.calculateOrderAmounts
import io.github.harshk160.limen.core.payment.buildUpiPayUri
import io.github.harshk160.limen.data.BackgroundExecutor
import io.github.harshk160.limen.data.repository.OrderRepository
import io.github.harshk160.limen.data.repository.RemotePaymentRepository
import io.github.harshk160.limen.data.source.remote.DEFAULT_ANDROID_SERVER_URL
import io.github.harshk160.limen.data.source.remote.LimenApiClient
import io.github.harshk160.limen.data.source.remote.LimenHttpClientFactory
import io.github.harshk160.limen.data.source.remote.ServerEndpointStore
import io.github.harshk160.limen.data.source.remote.SessionStore
import io.github.harshk160.limen.payment.UpiLaunchResult
import io.github.harshk160.limen.payment.UpiLauncher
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
import io.ktor.http.content.OutgoingContent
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
import kotlin.test.assertNotNull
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

    private class FakeUpiLauncher(
        private val scriptedResult: (String) -> UpiLaunchResult,
    ) : UpiLauncher {
        val launchedUris = mutableListOf<String>()

        override fun launch(
            uri: String,
            onResult: (UpiLaunchResult) -> Unit,
        ) {
            launchedUris += uri
            onResult(scriptedResult(uri))
        }
    }

    private fun HttpRequestData.bodyAsUtf8String(): String = when (val content = body) {
        is OutgoingContent.ByteArrayContent -> content.bytes().decodeToString()
        else -> error("Unexpected request body type: ${content::class}")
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

    private fun samplePayment(
        id: String = "pay-1",
        orderId: String = "ord-abcdef123456",
        amount: Money = Money(16_800L),
        status: PaymentStatus = PaymentStatus.PENDING,
        upiTransactionRef: String? = null,
        requiresAttention: Boolean = false,
    ): PaymentDto = PaymentDto(
        id = id,
        orderId = orderId,
        amount = amount,
        status = status,
        verificationMode = "SIMULATED",
        upiTransactionRef = upiTransactionRef,
        requiresAttention = requiresAttention,
        createdAtMillis = 10_000L,
        updatedAtMillis = 10_000L,
    )

    private fun sampleCreatePaymentResponse(
        attemptId: String = "pay-1",
        orderId: String = "ord-abcdef123456",
        amount: Money = Money(16_800L),
    ): CreatePaymentResponse = CreatePaymentResponse(
        payment = samplePayment(id = attemptId, orderId = orderId, amount = amount, status = PaymentStatus.PENDING),
        instructions =
        PaymentInstructionsDto(
            attemptId = attemptId,
            orderId = orderId,
            amount = amount,
            payeeUpiId = "limen@upi",
            payeeName = "Limen Campus",
            transactionNote = "Order 123456",
        ),
    )

    private data class OrderStatusFixture(
        val viewModel: OrderStatusViewModel,
        val store: ViewModelStore,
    )

    private inline fun TestScope.withFixture(
        orderId: String = "ord-abcdef123456",
        defaultNoPayment: Boolean = true,
        noinline handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
        block: (OrderStatusFixture) -> Unit,
    ) {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val sessionStore = SessionStore().apply {
            signIn("buyer-jwt-secret-token", "u-buyer-1", "Buyer One", setOf(UserRole.BUYER))
        }
        val endpointStore = ServerEndpointStore(DEFAULT_ANDROID_SERVER_URL)
        val engine =
            MockEngine.create {
                this.dispatcher = dispatcher
                addHandler { request ->
                    if (
                        defaultNoPayment &&
                        request.method == HttpMethod.Get &&
                        request.url.encodedPath == "/orders/$orderId/payment"
                    ) {
                        respond(
                            Json.encodeToString(ErrorResponse("NOT_FOUND", "No payment")),
                            HttpStatusCode.NotFound,
                            jsonHeaders,
                        )
                    } else {
                        handler(request)
                    }
                }
            }
        val apiClient = LimenApiClient(LimenHttpClientFactory.create(engine), endpointStore, sessionStore)
        val executor = BackgroundExecutor(dispatcher)
        val orderRepository = OrderRepository(apiClient, executor)
        val paymentRepository = RemotePaymentRepository(apiClient, executor)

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
                    paymentRepository = paymentRepository,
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

            advanceTimeBy(OrderStatusViewModel.DEFAULT_POLL_INTERVAL_MILLIS)
            runCurrent()
            assertEquals(OrderStatus.CREATED, fixture.viewModel.uiState.value.order?.status)
            assertTrue(fixture.viewModel.uiState.value.isServerUnreachable)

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
                                approvalDeadlineMillis = 12_000L,
                            ),
                        ),
                        HttpStatusCode.OK,
                        jsonHeaders,
                    )
                } else {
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

            advanceTimeBy(1_000L)
            runCurrent()
            assertEquals(1, pollCount)
            assertEquals("00:01", fixture.viewModel.uiState.value.countdownText)

            advanceTimeBy(1_000L)
            runCurrent()
            assertEquals("00:00", fixture.viewModel.uiState.value.countdownText)

            advanceTimeBy(3_000L)
            runCurrent()
            assertEquals("00:00", fixture.viewModel.uiState.value.countdownText)
        }
    }

    @Test
    fun otpShownOnlyWhenReadyWithNonNullOtpAndRedactedFromToStringAndLogs() = runTest {
        val secretOtp = "7391"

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

            fixture.viewModel.onUiEvent(OrderStatusUiEvent.CancelRequested)
            assertTrue(fixture.viewModel.uiState.value.isCancelConfirmationVisible)
            runCurrent()
            assertEquals(0, cancelCount)

            fixture.viewModel.onUiEvent(OrderStatusUiEvent.CancelDismissed)
            assertFalse(fixture.viewModel.uiState.value.isCancelConfirmationVisible)
            runCurrent()
            assertEquals(0, cancelCount)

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
    fun payButtonEnabledOnlyInApprovedStatusWithRemainingTime() = runTest {
        withFixture(
            handler = {
                respond(Json.encodeToString(sampleOrder(status = OrderStatus.APPROVED)), HttpStatusCode.OK, jsonHeaders)
            },
        ) { fixture ->
            runCurrent()
            val state = fixture.viewModel.uiState.value
            assertTrue(state.showPayWithUpiButton)
            assertTrue(state.isPayWithUpiEnabled)
            assertEquals("₹168.00", state.formattedPayAmount)
        }

        // Expired payment timer disables the pay button
        val expiredApproved =
            OrderStatusUiState(
                orderId = "ord-1",
                isLoading = false,
                order = sampleOrder(status = OrderStatus.APPROVED, serverNowMillis = 310_000L, paymentDeadlineMillis = 310_000L),
                remainingCountdownMillis = 0L,
            )
        assertFalse(expiredApproved.isPayWithUpiEnabled)

        // Non-APPROVED statuses never show or enable the Pay button
        for (status in OrderStatus.entries) {
            if (status == OrderStatus.APPROVED) continue
            val state = OrderStatusUiState(orderId = "ord-1", isLoading = false, order = sampleOrder(status = status))
            assertFalse(state.showPayWithUpiButton)
            assertFalse(state.isPayWithUpiEnabled)
        }
    }

    @Test
    fun payWithUpiLaunchesExactCoreUriReportsSuccessShowsDemoVerifyAndLogsNoSecrets() = runTest {
        val rawUpiResponse = "txnId=TXN_SECRET_99&responseCode=00&Status=SUCCESS&txnRef=REF_168"
        val created = sampleCreatePaymentResponse(attemptId = "pay-101")
        val expectedUri =
            buildUpiPayUri(
                payeeUpiId = created.instructions.payeeUpiId,
                payeeName = created.instructions.payeeName,
                amount = created.instructions.amount,
                note = created.instructions.transactionNote,
            )
        var capturedReport: ReportPaymentRequest? = null

        val fakeLauncher =
            FakeUpiLauncher {
                UpiLaunchResult.Returned(activityOk = true, response = rawUpiResponse)
            }

        withFixture(
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/orders/ord-abcdef123456" ->
                        respond(Json.encodeToString(sampleOrder(status = OrderStatus.APPROVED)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Post to "/orders/ord-abcdef123456/payments" ->
                        respond(Json.encodeToString(created), HttpStatusCode.Created, jsonHeaders)

                    HttpMethod.Post to "/payments/pay-101/report" -> {
                        capturedReport = Json.decodeFromString<ReportPaymentRequest>(request.bodyAsUtf8String())
                        respond(
                            Json.encodeToString(
                                samplePayment(
                                    id = "pay-101",
                                    status = PaymentStatus.PAYMENT_REPORTED,
                                    upiTransactionRef = capturedReport.upiTransactionRef,
                                ),
                            ),
                            HttpStatusCode.OK,
                            jsonHeaders,
                        )
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()

            fixture.viewModel.onUiEvent(OrderStatusUiEvent.PayWithUpi(fakeLauncher))
            runCurrent()

            assertEquals(1, fakeLauncher.launchedUris.size)
            val launchedUri = fakeLauncher.launchedUris.single()
            assertEquals(expectedUri, launchedUri)
            assertTrue(launchedUri.contains("pa=limen@upi"))
            assertTrue(launchedUri.contains("pn=Limen%20Campus"))
            assertTrue(launchedUri.contains("am=168.00"))
            assertTrue(launchedUri.contains("cu=INR"))

            val report = assertNotNull(capturedReport)
            assertEquals(ReportedUpiResult.SUCCESS, report.result)
            assertEquals("REF_168", report.upiTransactionRef)
            assertNull(report.responseNote)

            val state = fixture.viewModel.uiState.value
            assertFalse(state.isPaymentActionInFlight)
            assertEquals(PaymentPanelKind.PAYMENT_REPORTED, state.paymentPanelKind)
            assertTrue(state.showDemoVerifyButton)
            assertTrue(state.verificationModeLabel.orEmpty().contains("SIMULATED"))

            // Sensitive payload must never appear in captured logs
            assertTrue(TestCapturingLogger.messages.none { it.contains("upi://pay") })
            assertTrue(TestCapturingLogger.messages.none { it.contains("TXN_SECRET_99") })
            assertTrue(TestCapturingLogger.messages.none { it.contains("buyer-jwt-secret-token") })
        }
    }

    @Test
    fun failureReportsFailureAndTryAgainCreatesNewAttempt() = runTest {
        var createCount = 0
        val reportResults = mutableListOf<Pair<String, ReportedUpiResult>>()
        val fakeLauncher =
            FakeUpiLauncher {
                if (createCount == 1) {
                    UpiLaunchResult.Returned(activityOk = true, response = "Status=FAILURE&txnId=FAIL1")
                } else {
                    UpiLaunchResult.Returned(activityOk = true, response = "Status=SUCCESS&txnId=OK2")
                }
            }

        withFixture(
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/orders/ord-abcdef123456" ->
                        respond(Json.encodeToString(sampleOrder(status = OrderStatus.APPROVED)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Post to "/orders/ord-abcdef123456/payments" -> {
                        createCount += 1
                        val id = "pay-attempt-$createCount"
                        respond(Json.encodeToString(sampleCreatePaymentResponse(attemptId = id)), HttpStatusCode.Created, jsonHeaders)
                    }

                    HttpMethod.Post to "/payments/pay-attempt-1/report" -> {
                        val req = Json.decodeFromString<ReportPaymentRequest>(request.bodyAsUtf8String())
                        reportResults += "pay-attempt-1" to req.result
                        respond(
                            Json.encodeToString(samplePayment(id = "pay-attempt-1", status = PaymentStatus.PAYMENT_FAILED)),
                            HttpStatusCode.OK,
                            jsonHeaders,
                        )
                    }

                    HttpMethod.Post to "/payments/pay-attempt-2/report" -> {
                        val req = Json.decodeFromString<ReportPaymentRequest>(request.bodyAsUtf8String())
                        reportResults += "pay-attempt-2" to req.result
                        respond(
                            Json.encodeToString(samplePayment(id = "pay-attempt-2", status = PaymentStatus.PAYMENT_REPORTED)),
                            HttpStatusCode.OK,
                            jsonHeaders,
                        )
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()

            // First attempt fails
            fixture.viewModel.onUiEvent(OrderStatusUiEvent.PayWithUpi(fakeLauncher))
            runCurrent()
            assertEquals(1, createCount)
            assertEquals(PaymentPanelKind.PAYMENT_FAILED, fixture.viewModel.uiState.value.paymentPanelKind)
            assertTrue(fixture.viewModel.uiState.value.isTryAgainEnabled)

            // Try again creates a NEW attempt
            fixture.viewModel.onUiEvent(OrderStatusUiEvent.PayWithUpi(fakeLauncher))
            runCurrent()
            assertEquals(2, createCount)
            assertEquals(
                listOf(
                    "pay-attempt-1" to ReportedUpiResult.FAILURE,
                    "pay-attempt-2" to ReportedUpiResult.SUCCESS,
                ),
                reportResults,
            )
            assertEquals("pay-attempt-2", fixture.viewModel.uiState.value.payment?.id)
            assertEquals(PaymentPanelKind.PAYMENT_REPORTED, fixture.viewModel.uiState.value.paymentPanelKind)
        }
    }

    @Test
    fun submittedAndNoResponseMapToUnknownNeverFailed() = runTest {
        val cases =
            listOf(
                UpiLaunchResult.Returned(activityOk = true, response = "Status=SUBMITTED") to ReportedUpiResult.SUBMITTED,
                UpiLaunchResult.Returned(activityOk = false, response = null) to ReportedUpiResult.NO_RESPONSE,
            )

        for ((launchResult, expectedReportResult) in cases) {
            var reported: ReportedUpiResult? = null
            val fakeLauncher = FakeUpiLauncher { launchResult }

            withFixture(
                handler = { request ->
                    when (request.method to request.url.encodedPath) {
                        HttpMethod.Get to "/orders/ord-abcdef123456" ->
                            respond(Json.encodeToString(sampleOrder(status = OrderStatus.APPROVED)), HttpStatusCode.OK, jsonHeaders)

                        HttpMethod.Post to "/orders/ord-abcdef123456/payments" ->
                            respond(Json.encodeToString(sampleCreatePaymentResponse("pay-u1")), HttpStatusCode.Created, jsonHeaders)

                        HttpMethod.Post to "/payments/pay-u1/report" -> {
                            reported = Json.decodeFromString<ReportPaymentRequest>(request.bodyAsUtf8String()).result
                            respond(
                                Json.encodeToString(samplePayment(id = "pay-u1", status = PaymentStatus.UNKNOWN)),
                                HttpStatusCode.OK,
                                jsonHeaders,
                            )
                        }

                        else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                    }
                },
            ) { fixture ->
                runCurrent()
                fixture.viewModel.onUiEvent(OrderStatusUiEvent.PayWithUpi(fakeLauncher))
                runCurrent()

                assertEquals(expectedReportResult, reported)
                assertEquals(PaymentPanelKind.UNKNOWN, fixture.viewModel.uiState.value.paymentPanelKind)
                assertFalse(fixture.viewModel.uiState.value.paymentPanelKind == PaymentPanelKind.PAYMENT_FAILED)
            }
        }
    }

    @Test
    fun noUpiAppAndNullLauncherShowDialogAndDemoOptionReportsSuccessWithoutLaunching() = runTest {
        // Case 1: launcher returns NoUpiApp -> dialog -> Cancel leaves PENDING
        val noAppLauncher = FakeUpiLauncher { UpiLaunchResult.NoUpiApp }
        withFixture(
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/orders/ord-abcdef123456" ->
                        respond(Json.encodeToString(sampleOrder(status = OrderStatus.APPROVED)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Post to "/orders/ord-abcdef123456/payments" ->
                        respond(Json.encodeToString(sampleCreatePaymentResponse("pay-noapp")), HttpStatusCode.Created, jsonHeaders)

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()
            fixture.viewModel.onUiEvent(OrderStatusUiEvent.PayWithUpi(noAppLauncher))
            runCurrent()

            assertTrue(fixture.viewModel.uiState.value.isNoUpiAppDialogVisible)
            assertEquals(PaymentPanelKind.PENDING, fixture.viewModel.uiState.value.paymentPanelKind)

            fixture.viewModel.onUiEvent(OrderStatusUiEvent.DismissNoUpiAppDialog)
            assertFalse(fixture.viewModel.uiState.value.isNoUpiAppDialogVisible)
            assertEquals(PaymentStatus.PENDING, fixture.viewModel.uiState.value.payment?.status)
        }

        // Case 2: null launcher -> dialog -> DEMO option reports SUCCESS with ref "DEMO" and launches nothing
        var capturedDemoReport: ReportPaymentRequest? = null
        withFixture(
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/orders/ord-abcdef123456" ->
                        respond(Json.encodeToString(sampleOrder(status = OrderStatus.APPROVED)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Post to "/orders/ord-abcdef123456/payments" ->
                        respond(Json.encodeToString(sampleCreatePaymentResponse("pay-demo")), HttpStatusCode.Created, jsonHeaders)

                    HttpMethod.Post to "/payments/pay-demo/report" -> {
                        capturedDemoReport = Json.decodeFromString<ReportPaymentRequest>(request.bodyAsUtf8String())
                        respond(
                            Json.encodeToString(
                                samplePayment(
                                    id = "pay-demo",
                                    status = PaymentStatus.PAYMENT_REPORTED,
                                    upiTransactionRef = "DEMO",
                                ),
                            ),
                            HttpStatusCode.OK,
                            jsonHeaders,
                        )
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()
            fixture.viewModel.onUiEvent(OrderStatusUiEvent.PayWithUpi(launcher = null))
            runCurrent()

            assertTrue(fixture.viewModel.uiState.value.isNoUpiAppDialogVisible)

            fixture.viewModel.onUiEvent(OrderStatusUiEvent.ConfirmDemoUpiPayment)
            runCurrent()

            val report = assertNotNull(capturedDemoReport)
            assertEquals(ReportedUpiResult.SUCCESS, report.result)
            assertEquals("DEMO", report.upiTransactionRef)
            assertNull(report.responseNote)
            assertFalse(fixture.viewModel.uiState.value.isNoUpiAppDialogVisible)
            assertEquals(PaymentPanelKind.PAYMENT_REPORTED, fixture.viewModel.uiState.value.paymentPanelKind)
            assertTrue(fixture.viewModel.uiState.value.showDemoVerifyButton)
        }
    }

    @Test
    fun payDoubleTapGuardSendsOnlyOneCreateRequest() = runTest {
        val createGate = CompletableDeferred<Unit>()
        var createCount = 0

        withFixture(
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/orders/ord-abcdef123456" ->
                        respond(Json.encodeToString(sampleOrder(status = OrderStatus.APPROVED)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Post to "/orders/ord-abcdef123456/payments" -> {
                        createCount += 1
                        createGate.await()
                        respond(Json.encodeToString(sampleCreatePaymentResponse("pay-once")), HttpStatusCode.Created, jsonHeaders)
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()

            fixture.viewModel.onUiEvent(OrderStatusUiEvent.PayWithUpi(launcher = null))
            runCurrent()
            assertTrue(fixture.viewModel.uiState.value.isPaymentActionInFlight)
            assertFalse(fixture.viewModel.uiState.value.isPayWithUpiEnabled)

            // Second tap while busy must be ignored
            fixture.viewModel.onUiEvent(OrderStatusUiEvent.PayWithUpi(launcher = null))
            runCurrent()
            assertEquals(1, createCount)

            createGate.complete(Unit)
            runCurrent()
            assertEquals(1, createCount)
            assertFalse(fixture.viewModel.uiState.value.isPaymentActionInFlight)
        }
    }

    @Test
    fun create409InProgressFetchesLatestPaymentAndShowsFriendlyMessage() = runTest {
        var latestPaymentFetchCount = 0
        val existingPayment = samplePayment(id = "pay-existing", status = PaymentStatus.UNKNOWN)

        withFixture(
            defaultNoPayment = false,
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/orders/ord-abcdef123456" ->
                        respond(Json.encodeToString(sampleOrder(status = OrderStatus.APPROVED)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/orders/ord-abcdef123456/payment" -> {
                        latestPaymentFetchCount += 1
                        if (latestPaymentFetchCount == 1) {
                            respond(
                                Json.encodeToString(ErrorResponse("NOT_FOUND", "None yet")),
                                HttpStatusCode.NotFound,
                                jsonHeaders,
                            )
                        } else {
                            respond(Json.encodeToString(existingPayment), HttpStatusCode.OK, jsonHeaders)
                        }
                    }

                    HttpMethod.Post to "/orders/ord-abcdef123456/payments" ->
                        respond(
                            Json.encodeToString(ErrorResponse("PAYMENT_ATTEMPT_IN_PROGRESS", "In progress")),
                            HttpStatusCode.Conflict,
                            jsonHeaders,
                        )

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()
            assertEquals(1, latestPaymentFetchCount)

            fixture.viewModel.onUiEvent(OrderStatusUiEvent.PayWithUpi(launcher = null))
            runCurrent()

            assertEquals(2, latestPaymentFetchCount)
            assertEquals(PaymentErrorMessage.AttemptInProgress, fixture.viewModel.uiState.value.paymentError)
            assertEquals(PaymentPanelKind.UNKNOWN, fixture.viewModel.uiState.value.paymentPanelKind)
            assertEquals("pay-existing", fixture.viewModel.uiState.value.payment?.id)
        }
    }

    @Test
    fun simulateVerificationMovesOrderToPaymentConfirmedAndHandlesVerificationErrors() = runTest {
        var verified = false
        var verifyCount = 0

        withFixture(
            defaultNoPayment = false,
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/orders/ord-abcdef123456" -> {
                        val orderStatus = if (verified) OrderStatus.PAYMENT_CONFIRMED else OrderStatus.APPROVED
                        respond(Json.encodeToString(sampleOrder(status = orderStatus)), HttpStatusCode.OK, jsonHeaders)
                    }

                    HttpMethod.Get to "/orders/ord-abcdef123456/payment" -> {
                        val payStatus = if (verified) PaymentStatus.VERIFIED else PaymentStatus.PAYMENT_REPORTED
                        respond(Json.encodeToString(samplePayment(id = "pay-v1", status = payStatus)), HttpStatusCode.OK, jsonHeaders)
                    }

                    HttpMethod.Post to "/payments/pay-v1/simulate-verification" -> {
                        verifyCount += 1
                        verified = true
                        respond(
                            Json.encodeToString(samplePayment(id = "pay-v1", status = PaymentStatus.VERIFIED)),
                            HttpStatusCode.OK,
                            jsonHeaders,
                        )
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()
            assertEquals(PaymentPanelKind.PAYMENT_REPORTED, fixture.viewModel.uiState.value.paymentPanelKind)
            assertTrue(fixture.viewModel.uiState.value.showDemoVerifyButton)

            fixture.viewModel.onUiEvent(OrderStatusUiEvent.SimulateBankVerification)
            runCurrent()

            assertEquals(1, verifyCount)
            assertEquals(OrderStatus.PAYMENT_CONFIRMED, fixture.viewModel.uiState.value.order?.status)
            assertEquals(PaymentPanelKind.VERIFIED, fixture.viewModel.uiState.value.paymentPanelKind)
            assertFalse(fixture.viewModel.uiState.value.showDemoVerifyButton)
            assertTrue(fixture.viewModel.uiState.value.verificationModeLabel.orEmpty().contains("SIMULATED"))
        }

        // Error mapping: 403 VERIFICATION_DISABLED and 409 NOT_REPORTED
        val errorMappings =
            listOf(
                Triple(HttpStatusCode.Forbidden, ErrorResponse("VERIFICATION_DISABLED", "Off"), PaymentErrorMessage.VerificationDisabled),
                Triple(HttpStatusCode.Conflict, ErrorResponse("NOT_REPORTED", "Not reported"), PaymentErrorMessage.NotReported),
            )
        for ((httpStatus, errResp, expected) in errorMappings) {
            withFixture(
                defaultNoPayment = false,
                handler = { request ->
                    when (request.method to request.url.encodedPath) {
                        HttpMethod.Get to "/orders/ord-abcdef123456" ->
                            respond(Json.encodeToString(sampleOrder(status = OrderStatus.APPROVED)), HttpStatusCode.OK, jsonHeaders)

                        HttpMethod.Get to "/orders/ord-abcdef123456/payment" ->
                            respond(
                                Json.encodeToString(samplePayment(id = "pay-err", status = PaymentStatus.PAYMENT_REPORTED)),
                                HttpStatusCode.OK,
                                jsonHeaders,
                            )

                        HttpMethod.Post to "/payments/pay-err/simulate-verification" ->
                            respond(Json.encodeToString(errResp), httpStatus, jsonHeaders)

                        else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                    }
                },
            ) { fixture ->
                runCurrent()
                fixture.viewModel.onUiEvent(OrderStatusUiEvent.SimulateBankVerification)
                runCurrent()
                assertEquals(expected, fixture.viewModel.uiState.value.paymentError)
                assertFalse(fixture.viewModel.uiState.value.isPaymentActionInFlight)
            }
        }
    }

    @Test
    fun manualSelfReportFromPendingOrUnknownReportsSuccess() = runTest {
        var capturedRequest: ReportPaymentRequest? = null

        withFixture(
            defaultNoPayment = false,
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/orders/ord-abcdef123456" ->
                        respond(Json.encodeToString(sampleOrder(status = OrderStatus.APPROVED)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/orders/ord-abcdef123456/payment" ->
                        respond(
                            Json.encodeToString(samplePayment(id = "pay-manual", status = PaymentStatus.UNKNOWN)),
                            HttpStatusCode.OK,
                            jsonHeaders,
                        )

                    HttpMethod.Post to "/payments/pay-manual/report" -> {
                        capturedRequest = Json.decodeFromString<ReportPaymentRequest>(request.bodyAsUtf8String())
                        respond(
                            Json.encodeToString(samplePayment(id = "pay-manual", status = PaymentStatus.PAYMENT_REPORTED)),
                            HttpStatusCode.OK,
                            jsonHeaders,
                        )
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()
            assertEquals(PaymentPanelKind.UNKNOWN, fixture.viewModel.uiState.value.paymentPanelKind)

            fixture.viewModel.onUiEvent(OrderStatusUiEvent.SelfReportPaymentCompleted)
            runCurrent()

            val report = assertNotNull(capturedRequest)
            assertEquals(ReportedUpiResult.SUCCESS, report.result)
            assertNull(report.upiTransactionRef)
            assertNull(report.responseNote)
            assertEquals(PaymentPanelKind.PAYMENT_REPORTED, fixture.viewModel.uiState.value.paymentPanelKind)
        }
    }

    @Test
    fun latePaymentShowsRequiresAttentionPanelAndAlwaysIncludesSimulatedLabel() = runTest {
        withFixture(
            defaultNoPayment = false,
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/orders/ord-abcdef123456" ->
                        respond(Json.encodeToString(sampleOrder(status = OrderStatus.PAYMENT_TIMED_OUT)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/orders/ord-abcdef123456/payment" ->
                        respond(
                            Json.encodeToString(
                                samplePayment(
                                    id = "pay-late",
                                    status = PaymentStatus.PAYMENT_REPORTED,
                                    requiresAttention = true,
                                ),
                            ),
                            HttpStatusCode.OK,
                            jsonHeaders,
                        )

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()
            val state = fixture.viewModel.uiState.value
            assertEquals(PaymentPanelKind.LATE_PAYMENT_ATTENTION, state.paymentPanelKind)
            assertFalse(state.showDemoVerifyButton)
            assertTrue(state.verificationModeLabel.orEmpty().contains("SIMULATED"))
        }
    }

    @Test
    fun didNotPayRecoveryButtonVisibleOnlyInPendingAndUnknown() {
        val approvedOrder = sampleOrder(status = OrderStatus.APPROVED)
        val allowed = setOf(PaymentStatus.PENDING, PaymentStatus.UNKNOWN)

        for (status in PaymentStatus.entries) {
            val state =
                OrderStatusUiState(
                    orderId = approvedOrder.id,
                    isLoading = false,
                    order = approvedOrder,
                    payment = samplePayment(status = status),
                )
            assertEquals(
                status in allowed,
                state.showDidNotPayRecovery,
                "Unexpected showDidNotPayRecovery for payment status $status",
            )
        }

        // Hidden when requiresAttention is true or when order is no longer APPROVED
        val lateUnknown =
            OrderStatusUiState(
                orderId = approvedOrder.id,
                isLoading = false,
                order = approvedOrder,
                payment = samplePayment(status = PaymentStatus.UNKNOWN, requiresAttention = true),
            )
        assertFalse(lateUnknown.showDidNotPayRecovery)

        val timedOutOrder =
            OrderStatusUiState(
                orderId = approvedOrder.id,
                isLoading = false,
                order = sampleOrder(status = OrderStatus.PAYMENT_TIMED_OUT),
                payment = samplePayment(status = PaymentStatus.UNKNOWN),
            )
        assertFalse(timedOutOrder.showDidNotPayRecovery)
    }

    @Test
    fun didNotPayRequiresConfirmationAndBackSendsNothing() = runTest {
        var reportCount = 0

        withFixture(
            defaultNoPayment = false,
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/orders/ord-abcdef123456" ->
                        respond(Json.encodeToString(sampleOrder(status = OrderStatus.APPROVED)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/orders/ord-abcdef123456/payment" ->
                        respond(
                            Json.encodeToString(samplePayment(id = "pay-unk", status = PaymentStatus.UNKNOWN)),
                            HttpStatusCode.OK,
                            jsonHeaders,
                        )

                    HttpMethod.Post to "/payments/pay-unk/report" -> {
                        reportCount += 1
                        error("Report must not be sent before Confirm")
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()
            assertTrue(fixture.viewModel.uiState.value.showDidNotPayRecovery)
            assertFalse(fixture.viewModel.uiState.value.isDidNotPayConfirmationVisible)

            // Tapping the button opens the confirmation dialog and sends nothing
            fixture.viewModel.onUiEvent(OrderStatusUiEvent.DidNotPayRequested)
            runCurrent()
            assertTrue(fixture.viewModel.uiState.value.isDidNotPayConfirmationVisible)
            assertEquals(0, reportCount)

            // Tapping Back dismisses the dialog and sends nothing
            fixture.viewModel.onUiEvent(OrderStatusUiEvent.DidNotPayDismissed)
            runCurrent()
            assertFalse(fixture.viewModel.uiState.value.isDidNotPayConfirmationVisible)
            assertEquals(PaymentPanelKind.UNKNOWN, fixture.viewModel.uiState.value.paymentPanelKind)
            assertEquals(0, reportCount)
        }
    }

    @Test
    fun didNotPayConfirmReportsFailureOnceFromPendingAndUnknownAndShowsTryAgain() = runTest {
        for (initialStatus in listOf(PaymentStatus.PENDING, PaymentStatus.UNKNOWN)) {
            var reportCount = 0
            var createCount = 0
            var capturedReport: ReportPaymentRequest? = null
            var currentPayment = samplePayment(id = "pay-rec-1", status = initialStatus)

            withFixture(
                defaultNoPayment = false,
                handler = { request ->
                    when (request.method to request.url.encodedPath) {
                        HttpMethod.Get to "/orders/ord-abcdef123456" ->
                            respond(Json.encodeToString(sampleOrder(status = OrderStatus.APPROVED)), HttpStatusCode.OK, jsonHeaders)

                        HttpMethod.Get to "/orders/ord-abcdef123456/payment" ->
                            respond(Json.encodeToString(currentPayment), HttpStatusCode.OK, jsonHeaders)

                        HttpMethod.Post to "/payments/pay-rec-1/report" -> {
                            reportCount += 1
                            capturedReport = Json.decodeFromString<ReportPaymentRequest>(request.bodyAsUtf8String())
                            currentPayment = samplePayment(id = "pay-rec-1", status = PaymentStatus.PAYMENT_FAILED)
                            respond(Json.encodeToString(currentPayment), HttpStatusCode.OK, jsonHeaders)
                        }

                        HttpMethod.Post to "/orders/ord-abcdef123456/payments" -> {
                            createCount += 1
                            val created = sampleCreatePaymentResponse(attemptId = "pay-rec-2")
                            currentPayment = created.payment
                            respond(Json.encodeToString(created), HttpStatusCode.Created, jsonHeaders)
                        }

                        else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                    }
                },
            ) { fixture ->
                runCurrent()
                assertTrue(fixture.viewModel.uiState.value.showDidNotPayRecovery)
                assertTrue(fixture.viewModel.uiState.value.canCancel)

                fixture.viewModel.onUiEvent(OrderStatusUiEvent.DidNotPayRequested)
                assertTrue(fixture.viewModel.uiState.value.isDidNotPayConfirmationVisible)
                assertEquals(0, reportCount)

                fixture.viewModel.onUiEvent(OrderStatusUiEvent.DidNotPayConfirmed)
                runCurrent()

                assertEquals(1, reportCount)
                val req = assertNotNull(capturedReport)
                assertEquals(ReportedUpiResult.FAILURE, req.result)
                assertNull(req.upiTransactionRef)
                assertNull(req.responseNote)

                val failedState = fixture.viewModel.uiState.value
                assertFalse(failedState.isDidNotPayConfirmationVisible)
                assertFalse(failedState.showDidNotPayRecovery)
                assertEquals(PaymentPanelKind.PAYMENT_FAILED, failedState.paymentPanelKind)
                assertTrue(failedState.isTryAgainEnabled)
                assertTrue(failedState.canCancel)

                // Try again creates a new attempt
                fixture.viewModel.onUiEvent(OrderStatusUiEvent.PayWithUpi(launcher = null))
                runCurrent()
                assertEquals(1, createCount)
                assertEquals("pay-rec-2", fixture.viewModel.uiState.value.payment?.id)
            }
        }
    }

    @Test
    fun didNotPayBusyGuardSendsOnlyOneReportAndMapsErrors() = runTest {
        val reportGate = CompletableDeferred<Unit>()
        var reportCount = 0

        withFixture(
            defaultNoPayment = false,
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/orders/ord-abcdef123456" ->
                        respond(Json.encodeToString(sampleOrder(status = OrderStatus.APPROVED)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/orders/ord-abcdef123456/payment" ->
                        respond(
                            Json.encodeToString(samplePayment(id = "pay-busy", status = PaymentStatus.UNKNOWN)),
                            HttpStatusCode.OK,
                            jsonHeaders,
                        )

                    HttpMethod.Post to "/payments/pay-busy/report" -> {
                        reportCount += 1
                        reportGate.await()
                        respond(
                            Json.encodeToString(samplePayment(id = "pay-busy", status = PaymentStatus.PAYMENT_FAILED)),
                            HttpStatusCode.OK,
                            jsonHeaders,
                        )
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()
            fixture.viewModel.onUiEvent(OrderStatusUiEvent.DidNotPayRequested)
            fixture.viewModel.onUiEvent(OrderStatusUiEvent.DidNotPayConfirmed)
            runCurrent()

            assertTrue(fixture.viewModel.uiState.value.isPaymentActionInFlight)
            // Duplicate confirm while in flight must be ignored
            fixture.viewModel.onUiEvent(OrderStatusUiEvent.DidNotPayConfirmed)
            runCurrent()
            assertEquals(1, reportCount)

            reportGate.complete(Unit)
            runCurrent()
            assertEquals(1, reportCount)
            assertFalse(fixture.viewModel.uiState.value.isPaymentActionInFlight)
            assertEquals(PaymentPanelKind.PAYMENT_FAILED, fixture.viewModel.uiState.value.paymentPanelKind)
        }

        // Error mapping on report failure uses existing PaymentErrorMessage mapping
        withFixture(
            defaultNoPayment = false,
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/orders/ord-abcdef123456" ->
                        respond(Json.encodeToString(sampleOrder(status = OrderStatus.APPROVED)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/orders/ord-abcdef123456/payment" ->
                        respond(
                            Json.encodeToString(samplePayment(id = "pay-err-rec", status = PaymentStatus.UNKNOWN)),
                            HttpStatusCode.OK,
                            jsonHeaders,
                        )

                    HttpMethod.Post to "/payments/pay-err-rec/report" ->
                        respond(
                            Json.encodeToString(ErrorResponse("ORDER_NOT_PAYABLE", "Expired")),
                            HttpStatusCode.Conflict,
                            jsonHeaders,
                        )

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()
            fixture.viewModel.onUiEvent(OrderStatusUiEvent.DidNotPayRequested)
            fixture.viewModel.onUiEvent(OrderStatusUiEvent.DidNotPayConfirmed)
            runCurrent()

            assertEquals(PaymentErrorMessage.OrderNotPayable, fixture.viewModel.uiState.value.paymentError)
            assertFalse(fixture.viewModel.uiState.value.isPaymentActionInFlight)
        }
    }
}
