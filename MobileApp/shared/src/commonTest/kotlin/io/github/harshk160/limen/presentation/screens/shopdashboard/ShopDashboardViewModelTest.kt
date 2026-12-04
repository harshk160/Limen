package io.github.harshk160.limen.presentation.screens.shopdashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.CreationExtras
import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.SettlementStatus
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.dto.SettlementDto
import io.github.harshk160.limen.core.dto.ShopDto
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.core.money.OrderLine
import io.github.harshk160.limen.core.money.calculateOrderAmounts
import io.github.harshk160.limen.data.BackgroundExecutor
import io.github.harshk160.limen.data.repository.AuthRepository
import io.github.harshk160.limen.data.repository.OrderRepository
import io.github.harshk160.limen.data.repository.ShopRepository
import io.github.harshk160.limen.data.source.remote.DEFAULT_DESKTOP_SERVER_URL
import io.github.harshk160.limen.data.source.remote.LimenApiClient
import io.github.harshk160.limen.data.source.remote.LimenHttpClientFactory
import io.github.harshk160.limen.data.source.remote.ServerEndpointStore
import io.github.harshk160.limen.data.source.remote.SessionStore
import io.github.harshk160.limen.util.alert.NewOrderAlert
import io.github.harshk160.limen.util.alert.NoOpNewOrderAlert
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ShopDashboardViewModelTest {
    private val managedStores = mutableListOf<ViewModelStore>()

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private val defaultShop =
        ShopDto(
            id = "shop-1",
            name = "Campus Canteen",
            description = "Main canteen",
            latitude = 30.7333,
            longitude = 76.7794,
            status = ShopStatus.ACCEPTING,
            avgPrepMinutes = 10,
        )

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
        id: String,
        status: OrderStatus,
        statusSinceMillis: Long = 1_000L,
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
            createdAtMillis = statusSinceMillis,
            statusSinceMillis = statusSinceMillis,
            serverNowMillis = 5_000L,
            approvalDeadlineMillis = if (status == OrderStatus.CREATED) 185_000L else null,
            paymentDeadlineMillis = if (status == OrderStatus.APPROVED) 305_000L else null,
            otp = null,
        )
    }

    private class RecordingNewOrderAlert : NewOrderAlert {
        var playCount: Int = 0

        override fun play() {
            playCount += 1
        }
    }

    private fun TestScope.createManagedViewModel(
        newOrderAlert: NewOrderAlert = NoOpNewOrderAlert,
        defaultEmptySettlements: Boolean = true,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): Pair<ShopDashboardViewModel, ViewModelStore> {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val sessionStore = SessionStore().apply {
            signIn("seller-jwt", "u-seller-1", "Canteen Manager", setOf(UserRole.SELLER))
        }
        val endpointStore = ServerEndpointStore(DEFAULT_DESKTOP_SERVER_URL)
        val engine =
            MockEngine.create {
                this.dispatcher = dispatcher
                addHandler { request ->
                    if (
                        defaultEmptySettlements &&
                        request.method == HttpMethod.Get &&
                        request.url.encodedPath == "/shop/settlements"
                    ) {
                        respond("[]", HttpStatusCode.OK, jsonHeaders)
                    } else {
                        handler(request)
                    }
                }
            }
        val apiClient = LimenApiClient(LimenHttpClientFactory.create(engine), endpointStore, sessionStore)
        val executor = BackgroundExecutor(dispatcher)
        val authRepo = AuthRepository(apiClient, sessionStore, executor)
        val shopRepo = ShopRepository(apiClient, executor)
        val orderRepo = OrderRepository(apiClient, executor)

        val store = ViewModelStore().also { managedStores += it }
        val factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(
                    modelClass: KClass<T>,
                    extras: CreationExtras,
                ): T = ShopDashboardViewModel(
                    authRepository = authRepo,
                    shopRepository = shopRepo,
                    orderRepository = orderRepo,
                    newOrderAlert = newOrderAlert,
                ) as T
            }
        val vm = ViewModelProvider.create(store, factory)[ShopDashboardViewModel::class]
        return vm to store
    }

    @Test
    fun groupsMixedOrdersIntoColumnsAndCapsRecentListAtTen() = runTest {
        val mixedOrders =
            buildList {
                add(sampleOrder("ord-new-1", OrderStatus.CREATED, 100L))
                add(sampleOrder("ord-app-1", OrderStatus.APPROVED, 200L))
                add(sampleOrder("ord-paid-1", OrderStatus.PAYMENT_CONFIRMED, 300L))
                add(sampleOrder("ord-prep-1", OrderStatus.PREPARING, 400L))
                add(sampleOrder("ord-ready-1", OrderStatus.READY, 500L))
                // 12 terminal orders across all 5 terminal statuses -> should keep newest 10
                val terminalStatuses =
                    listOf(
                        OrderStatus.COMPLETED,
                        OrderStatus.REJECTED,
                        OrderStatus.APPROVAL_TIMED_OUT,
                        OrderStatus.PAYMENT_TIMED_OUT,
                        OrderStatus.CANCELLED,
                    )
                for (i in 1..12) {
                    add(
                        sampleOrder(
                            id = "ord-term-$i",
                            status = terminalStatuses[(i - 1) % terminalStatuses.size],
                            statusSinceMillis = i * 1_000L,
                        ),
                    )
                }
            }

        val (vm, store) =
            createManagedViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" ->
                        respond(Json.encodeToString(mixedOrders), HttpStatusCode.OK, jsonHeaders)

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        runCurrent()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals("Campus Canteen", state.shop?.name)
        assertEquals("Canteen Manager", state.signedInDisplayName)
        assertEquals(ShopStatus.ACCEPTING, state.selectedStatus)
        assertEquals(listOf("ord-new-1"), state.groupedOrders.newOrders.map { it.id })
        assertEquals(listOf("ord-app-1"), state.groupedOrders.waitingForPaymentOrders.map { it.id })
        assertEquals(listOf("ord-paid-1"), state.groupedOrders.toPrepareOrders.map { it.id })
        assertEquals(listOf("ord-prep-1"), state.groupedOrders.preparingOrders.map { it.id })
        assertEquals(listOf("ord-ready-1"), state.groupedOrders.readyOrders.map { it.id })
        assertEquals(10, state.groupedOrders.recentOrders.size)
        assertEquals("ord-term-12", state.groupedOrders.recentOrders.first().id)
        assertEquals("ord-term-3", state.groupedOrders.recentOrders.last().id)

        store.clear()
    }

    @Test
    fun statusChipSelectionUpdatesFromServerResponseAndFailureKeepsOldStatus() = runTest {
        var failNextUpdate = false
        val (vm, store) =
            createManagedViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" ->
                        respond("[]", HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Put to "/shops/shop-1/status" ->
                        if (failNextUpdate) {
                            respond(
                                Json.encodeToString(ErrorResponse("SERVER_ERROR", "Unable to update shop status")),
                                HttpStatusCode.InternalServerError,
                                jsonHeaders,
                            )
                        } else {
                            respond(
                                Json.encodeToString(defaultShop.copy(status = ShopStatus.RUSH)),
                                HttpStatusCode.OK,
                                jsonHeaders,
                            )
                        }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        runCurrent()
        assertEquals(ShopStatus.ACCEPTING, vm.uiState.value.selectedStatus)

        // Successful status change
        vm.onUiEvent(ShopDashboardUiEvent.SelectShopStatus(ShopStatus.RUSH))
        runCurrent()
        assertFalse(vm.uiState.value.isStatusUpdating)
        assertEquals(ShopStatus.RUSH, vm.uiState.value.selectedStatus)
        assertEquals(ShopStatus.RUSH, vm.uiState.value.shop?.status)
        assertNull(vm.uiState.value.statusErrorMessage)

        // Failed status change keeps RUSH and surfaces server error message
        failNextUpdate = true
        vm.onUiEvent(ShopDashboardUiEvent.SelectShopStatus(ShopStatus.PAUSED))
        runCurrent()
        assertFalse(vm.uiState.value.isStatusUpdating)
        assertEquals(ShopStatus.RUSH, vm.uiState.value.selectedStatus)
        assertEquals(ShopStatus.RUSH, vm.uiState.value.shop?.status)
        assertEquals("Unable to update shop status", vm.uiState.value.statusErrorMessage)

        store.clear()
    }

    @Test
    fun failedPollKeepsDataAndShowsBannerThenRecoveryClearsBanner() = runTest {
        var ordersPollCount = 0
        val firstOrder = sampleOrder("ord-1", OrderStatus.CREATED)
        val secondOrder = sampleOrder("ord-2", OrderStatus.READY)

        val (vm, store) =
            createManagedViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" -> {
                        ordersPollCount += 1
                        when (ordersPollCount) {
                            1 -> respond(Json.encodeToString(listOf(firstOrder)), HttpStatusCode.OK, jsonHeaders)
                            2 -> throw IllegalStateException("Network temporarily down")
                            else -> respond(Json.encodeToString(listOf(secondOrder)), HttpStatusCode.OK, jsonHeaders)
                        }
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        // Poll #1 succeeds
        runCurrent()
        assertEquals(1, ordersPollCount)
        assertFalse(vm.uiState.value.isConnectionLost)
        assertEquals(listOf("ord-1"), vm.uiState.value.groupedOrders.newOrders.map { it.id })

        // Poll #2 fails -> keeps last data and raises connection banner
        advanceTimeBy(ShopDashboardViewModel.DEFAULT_POLL_INTERVAL_MILLIS)
        runCurrent()
        assertEquals(2, ordersPollCount)
        assertTrue(vm.uiState.value.isConnectionLost)
        assertEquals(listOf("ord-1"), vm.uiState.value.groupedOrders.newOrders.map { it.id })

        // Poll #3 recovers -> clears banner and updates orders
        advanceTimeBy(ShopDashboardViewModel.DEFAULT_POLL_INTERVAL_MILLIS)
        runCurrent()
        assertEquals(3, ordersPollCount)
        assertFalse(vm.uiState.value.isConnectionLost)
        assertTrue(vm.uiState.value.groupedOrders.newOrders.isEmpty())
        assertEquals(listOf("ord-2"), vm.uiState.value.groupedOrders.readyOrders.map { it.id })

        store.clear()
    }

    @Test
    fun pollingStopsWhenViewModelIsCleared() = runTest {
        var ordersPollCount = 0
        val (vm, store) =
            createManagedViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" -> {
                        ordersPollCount += 1
                        respond("[]", HttpStatusCode.OK, jsonHeaders)
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        runCurrent()
        assertEquals(1, ordersPollCount)
        assertFalse(vm.uiState.value.isLoading)

        advanceTimeBy(ShopDashboardViewModel.DEFAULT_POLL_INTERVAL_MILLIS)
        runCurrent()
        assertEquals(2, ordersPollCount)

        // Clear the ViewModel -> polling must cease completely
        store.clear()
        advanceTimeBy(ShopDashboardViewModel.DEFAULT_POLL_INTERVAL_MILLIS * 5)
        runCurrent()
        assertEquals(2, ordersPollCount)
    }

    @Test
    fun actionEventsCallExpectedEndpointsAndMoveOrdersToTargetColumns() = runTest {
        val currentOrders =
            mutableMapOf(
                "ord-1" to sampleOrder("ord-1", OrderStatus.CREATED, 100L),
                "ord-2" to sampleOrder("ord-2", OrderStatus.CREATED, 200L),
                "ord-3" to sampleOrder("ord-3", OrderStatus.PAYMENT_CONFIRMED, 300L),
                "ord-4" to sampleOrder("ord-4", OrderStatus.PREPARING, 400L),
                "ord-5" to sampleOrder("ord-5", OrderStatus.PAYMENT_CONFIRMED, 500L),
            )
        val calledPaths = mutableListOf<String>()

        val (vm, store) =
            createManagedViewModel { request ->
                val path = request.url.encodedPath
                when {
                    request.method == HttpMethod.Get && path == "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    request.method == HttpMethod.Get && path == "/shop/orders" ->
                        respond(Json.encodeToString(currentOrders.values.toList()), HttpStatusCode.OK, jsonHeaders)

                    request.method == HttpMethod.Post && path == "/shop/orders/ord-1/approve" -> {
                        calledPaths += path
                        val updated = sampleOrder("ord-1", OrderStatus.APPROVED, 1_100L)
                        currentOrders["ord-1"] = updated
                        respond(Json.encodeToString(updated), HttpStatusCode.OK, jsonHeaders)
                    }

                    request.method == HttpMethod.Post && path == "/shop/orders/ord-2/reject" -> {
                        calledPaths += path
                        val updated = sampleOrder("ord-2", OrderStatus.REJECTED, 1_200L)
                        currentOrders["ord-2"] = updated
                        respond(Json.encodeToString(updated), HttpStatusCode.OK, jsonHeaders)
                    }

                    request.method == HttpMethod.Post && path == "/shop/orders/ord-3/prepare" -> {
                        calledPaths += path
                        val updated = sampleOrder("ord-3", OrderStatus.PREPARING, 1_300L)
                        currentOrders["ord-3"] = updated
                        respond(Json.encodeToString(updated), HttpStatusCode.OK, jsonHeaders)
                    }

                    request.method == HttpMethod.Post && path == "/shop/orders/ord-4/ready" -> {
                        calledPaths += path
                        val updated = sampleOrder("ord-4", OrderStatus.READY, 1_400L)
                        currentOrders["ord-4"] = updated
                        respond(Json.encodeToString(updated), HttpStatusCode.OK, jsonHeaders)
                    }

                    request.method == HttpMethod.Post && path == "/shop/orders/ord-5/cancel" -> {
                        calledPaths += path
                        val updated = sampleOrder("ord-5", OrderStatus.CANCELLED, 1_500L)
                        currentOrders["ord-5"] = updated
                        respond(Json.encodeToString(updated), HttpStatusCode.OK, jsonHeaders)
                    }

                    else -> error("Unexpected request: ${request.method} $path")
                }
            }

        runCurrent()

        vm.onUiEvent(ShopDashboardUiEvent.ApproveOrder("ord-1"))
        runCurrent()
        assertEquals(listOf("ord-1"), vm.uiState.value.groupedOrders.waitingForPaymentOrders.map { it.id })

        vm.onUiEvent(ShopDashboardUiEvent.RejectOrder("ord-2"))
        runCurrent()
        assertTrue(vm.uiState.value.groupedOrders.recentOrders.any { it.id == "ord-2" })

        vm.onUiEvent(ShopDashboardUiEvent.PrepareOrder("ord-3"))
        runCurrent()
        assertTrue(vm.uiState.value.groupedOrders.preparingOrders.any { it.id == "ord-3" })

        vm.onUiEvent(ShopDashboardUiEvent.MarkOrderReady("ord-4"))
        runCurrent()
        assertEquals(listOf("ord-4"), vm.uiState.value.groupedOrders.readyOrders.map { it.id })

        vm.onUiEvent(ShopDashboardUiEvent.RequestCancelOrder("ord-5"))
        vm.onUiEvent(ShopDashboardUiEvent.ConfirmCancelOrder)
        runCurrent()
        assertTrue(vm.uiState.value.groupedOrders.recentOrders.any { it.id == "ord-5" })

        assertEquals(
            listOf(
                "/shop/orders/ord-1/approve",
                "/shop/orders/ord-2/reject",
                "/shop/orders/ord-3/prepare",
                "/shop/orders/ord-4/ready",
                "/shop/orders/ord-5/cancel",
            ),
            calledPaths,
        )

        store.clear()
    }

    @Test
    fun perOrderBusyFlagBlocksDoubleClickAndSendsOnlyOneRequest() = runTest {
        val gate = CompletableDeferred<Unit>()
        var approveCalls = 0
        val created = sampleOrder("ord-1", OrderStatus.CREATED, 100L)
        val approved = sampleOrder("ord-1", OrderStatus.APPROVED, 200L)
        var current = created

        val (vm, store) =
            createManagedViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" ->
                        respond(Json.encodeToString(listOf(current)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Post to "/shop/orders/ord-1/approve" -> {
                        approveCalls += 1
                        gate.await()
                        current = approved
                        respond(Json.encodeToString(approved), HttpStatusCode.OK, jsonHeaders)
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        runCurrent()

        vm.onUiEvent(ShopDashboardUiEvent.ApproveOrder("ord-1"))
        runCurrent()
        assertTrue("ord-1" in vm.uiState.value.busyOrderIds)

        // Second click while in flight must be ignored
        vm.onUiEvent(ShopDashboardUiEvent.ApproveOrder("ord-1"))
        runCurrent()
        assertEquals(1, approveCalls)

        gate.complete(Unit)
        runCurrent()
        assertFalse("ord-1" in vm.uiState.value.busyOrderIds)
        assertEquals(1, approveCalls)
        assertEquals(listOf("ord-1"), vm.uiState.value.groupedOrders.waitingForPaymentOrders.map { it.id })

        store.clear()
    }

    @Test
    fun actionFailureShowsErrorMessageAndReEnablesOrderButtons() = runTest {
        val order = sampleOrder("ord-1", OrderStatus.CREATED, 100L)

        val (vm, store) =
            createManagedViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" ->
                        respond(Json.encodeToString(listOf(order)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Post to "/shop/orders/ord-1/approve" ->
                        respond(
                            Json.encodeToString(ErrorResponse("INTERNAL_ERROR", "Database temporarily unavailable")),
                            HttpStatusCode.InternalServerError,
                            jsonHeaders,
                        )

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        runCurrent()

        vm.onUiEvent(ShopDashboardUiEvent.ApproveOrder("ord-1"))
        runCurrent()

        assertFalse("ord-1" in vm.uiState.value.busyOrderIds)
        assertEquals(
            DashboardMessage.Text("Database temporarily unavailable"),
            vm.uiState.value.actionMessage,
        )

        vm.onUiEvent(ShopDashboardUiEvent.DismissActionMessage)
        assertNull(vm.uiState.value.actionMessage)

        store.clear()
    }

    @Test
    fun invalidTransitionShowsOrderJustChangedAndTriggersImmediateRepoll() = runTest {
        var ordersPollCount = 0
        val created = sampleOrder("ord-1", OrderStatus.CREATED, 100L)
        val timedOut = sampleOrder("ord-1", OrderStatus.APPROVAL_TIMED_OUT, 200L)

        val (vm, store) =
            createManagedViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" -> {
                        ordersPollCount += 1
                        val list = if (ordersPollCount == 1) listOf(created) else listOf(timedOut)
                        respond(Json.encodeToString(list), HttpStatusCode.OK, jsonHeaders)
                    }

                    HttpMethod.Post to "/shop/orders/ord-1/approve" ->
                        respond(
                            Json.encodeToString(ErrorResponse("INVALID_TRANSITION", "Order already expired")),
                            HttpStatusCode.Conflict,
                            jsonHeaders,
                        )

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        runCurrent()
        assertEquals(1, ordersPollCount)

        vm.onUiEvent(ShopDashboardUiEvent.ApproveOrder("ord-1"))
        runCurrent()

        assertEquals(DashboardMessage.OrderJustChanged, vm.uiState.value.actionMessage)
        assertFalse("ord-1" in vm.uiState.value.busyOrderIds)
        assertEquals(2, ordersPollCount)
        assertTrue(vm.uiState.value.groupedOrders.newOrders.isEmpty())
        assertEquals(listOf("ord-1"), vm.uiState.value.groupedOrders.recentOrders.map { it.id })

        store.clear()
    }

    @Test
    fun cancelRequiresConfirmationAndDoesNotCallApiBeforeConfirm() = runTest {
        var cancelCalls = 0
        val paid = sampleOrder("ord-1", OrderStatus.PAYMENT_CONFIRMED, 100L)
        val cancelled = sampleOrder("ord-1", OrderStatus.CANCELLED, 200L)
        var current = paid

        val (vm, store) =
            createManagedViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" ->
                        respond(Json.encodeToString(listOf(current)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Post to "/shop/orders/ord-1/cancel" -> {
                        cancelCalls += 1
                        current = cancelled
                        respond(Json.encodeToString(cancelled), HttpStatusCode.OK, jsonHeaders)
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        runCurrent()

        // Requesting cancel only opens confirmation dialog — zero API calls
        vm.onUiEvent(ShopDashboardUiEvent.RequestCancelOrder("ord-1"))
        runCurrent()
        assertEquals("ord-1", vm.uiState.value.pendingCancelOrderId)
        assertEquals(0, cancelCalls)

        // Backing out cancels nothing
        vm.onUiEvent(ShopDashboardUiEvent.DismissCancelOrder)
        runCurrent()
        assertNull(vm.uiState.value.pendingCancelOrderId)
        assertEquals(0, cancelCalls)

        // Confirming actually calls cancel
        vm.onUiEvent(ShopDashboardUiEvent.RequestCancelOrder("ord-1"))
        vm.onUiEvent(ShopDashboardUiEvent.ConfirmCancelOrder)
        runCurrent()
        assertNull(vm.uiState.value.pendingCancelOrderId)
        assertEquals(1, cancelCalls)
        assertEquals(listOf("ord-1"), vm.uiState.value.groupedOrders.recentOrders.map { it.id })

        store.clear()
    }

    @Test
    fun otpDialogFiltersNonDigitsCapsAtFourAndEnablesSubmitOnlyAtFour() = runTest {
        val readyOrder = sampleOrder("ord-ready-123456", OrderStatus.READY, 100L)

        val (vm, store) =
            createManagedViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" ->
                        respond(Json.encodeToString(listOf(readyOrder)), HttpStatusCode.OK, jsonHeaders)

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        runCurrent()

        vm.onUiEvent(ShopDashboardUiEvent.OpenOtpDialog(readyOrder.id))
        var dialog = assertNotNull(vm.uiState.value.otpDialog)
        assertEquals("123456", dialog.shortOrderId)
        assertFalse(dialog.isSubmitEnabled)

        vm.onUiEvent(ShopDashboardUiEvent.OtpInputChanged("12a-3"))
        dialog = assertNotNull(vm.uiState.value.otpDialog)
        assertEquals("123", dialog.otpInput)
        assertFalse(dialog.isSubmitEnabled)

        vm.onUiEvent(ShopDashboardUiEvent.OtpInputChanged("98x7654"))
        dialog = assertNotNull(vm.uiState.value.otpDialog)
        assertEquals("9876", dialog.otpInput)
        assertTrue(dialog.isSubmitEnabled)
        assertFalse(dialog.toString().contains("9876"))

        vm.onUiEvent(ShopDashboardUiEvent.DismissOtpDialog)
        assertNull(vm.uiState.value.otpDialog)

        store.clear()
    }

    @Test
    fun otpSubmitSuccessClosesDialogMovesOrderToRecentRefreshesAndNeverLogsOtp() = runTest {
        val secretOtp = "4829"
        val readyOrder = sampleOrder("ord-1", OrderStatus.READY, 100L)
        val completedOrder = sampleOrder("ord-1", OrderStatus.COMPLETED, 500L)
        var current = readyOrder
        var ordersPollCount = 0

        val (vm, store) =
            createManagedViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" -> {
                        ordersPollCount += 1
                        respond(Json.encodeToString(listOf(current)), HttpStatusCode.OK, jsonHeaders)
                    }

                    HttpMethod.Post to "/shop/orders/ord-1/complete" -> {
                        current = completedOrder
                        respond(Json.encodeToString(completedOrder), HttpStatusCode.OK, jsonHeaders)
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        runCurrent()
        assertEquals(1, ordersPollCount)

        vm.onUiEvent(ShopDashboardUiEvent.OpenOtpDialog("ord-1"))
        vm.onUiEvent(ShopDashboardUiEvent.OtpInputChanged(secretOtp))
        vm.onUiEvent(ShopDashboardUiEvent.SubmitOtp)
        runCurrent()

        assertNull(vm.uiState.value.otpDialog)
        assertTrue(vm.uiState.value.groupedOrders.readyOrders.isEmpty())
        assertEquals(listOf("ord-1"), vm.uiState.value.groupedOrders.recentOrders.map { it.id })
        assertEquals(2, ordersPollCount)
        assertTrue(TestCapturingLogger.messages.none { it.contains(secretOtp) })

        store.clear()
    }

    @Test
    fun otpSubmitInvalidOtpKeepsDialogOpenClearsInputShowsMessageAndNeverLogsOtp() = runTest {
        val wrongOtp = "9999"
        val readyOrder = sampleOrder("ord-1", OrderStatus.READY, 100L)

        val (vm, store) =
            createManagedViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" ->
                        respond(Json.encodeToString(listOf(readyOrder)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Post to "/shop/orders/ord-1/complete" ->
                        respond(
                            Json.encodeToString(ErrorResponse("INVALID_OTP", "Incorrect OTP. 4 attempts left.")),
                            HttpStatusCode.BadRequest,
                            jsonHeaders,
                        )

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        runCurrent()

        vm.onUiEvent(ShopDashboardUiEvent.OpenOtpDialog("ord-1"))
        vm.onUiEvent(ShopDashboardUiEvent.OtpInputChanged(wrongOtp))
        vm.onUiEvent(ShopDashboardUiEvent.SubmitOtp)
        runCurrent()

        val dialog = assertNotNull(vm.uiState.value.otpDialog)
        assertEquals("", dialog.otpInput)
        assertFalse(dialog.isSubmitting)
        assertFalse(dialog.isLocked)
        assertFalse(dialog.isSubmitEnabled)
        assertEquals(OtpDialogError.ServerMessage("Incorrect OTP. 4 attempts left."), dialog.error)
        assertTrue(TestCapturingLogger.messages.none { it.contains(wrongOtp) })

        store.clear()
    }

    @Test
    fun otpSubmitOtpLockedKeepsDialogOpenDisablesInputClearsOtpAndNeverLogsOtp() = runTest {
        val wrongOtp = "0000"
        val readyOrder = sampleOrder("ord-1", OrderStatus.READY, 100L)

        val (vm, store) =
            createManagedViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" ->
                        respond(Json.encodeToString(listOf(readyOrder)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Post to "/shop/orders/ord-1/complete" ->
                        respond(
                            Json.encodeToString(ErrorResponse("OTP_LOCKED", "Order locked")),
                            HttpStatusCode.TooManyRequests,
                            jsonHeaders,
                        )

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        runCurrent()

        vm.onUiEvent(ShopDashboardUiEvent.OpenOtpDialog("ord-1"))
        vm.onUiEvent(ShopDashboardUiEvent.OtpInputChanged(wrongOtp))
        vm.onUiEvent(ShopDashboardUiEvent.SubmitOtp)
        runCurrent()

        val dialog = assertNotNull(vm.uiState.value.otpDialog)
        assertEquals("", dialog.otpInput)
        assertTrue(dialog.isLocked)
        assertFalse(dialog.isSubmitEnabled)
        assertEquals(OtpDialogError.Locked, dialog.error)

        // Further input is ignored while locked
        vm.onUiEvent(ShopDashboardUiEvent.OtpInputChanged("1234"))
        assertEquals("", vm.uiState.value.otpDialog?.otpInput)
        assertTrue(TestCapturingLogger.messages.none { it.contains(wrongOtp) })

        store.clear()
    }

    @Test
    fun otpSubmitGenericErrorKeepsDialogOpenClearsOtpAndNeverLogsOtp() = runTest {
        val attemptOtp = "7315"
        val readyOrder = sampleOrder("ord-1", OrderStatus.READY, 100L)

        val (vm, store) =
            createManagedViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" ->
                        respond(Json.encodeToString(listOf(readyOrder)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Post to "/shop/orders/ord-1/complete" ->
                        respond(
                            Json.encodeToString(ErrorResponse("SERVER_ERROR", "Temporary server error")),
                            HttpStatusCode.InternalServerError,
                            jsonHeaders,
                        )

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        runCurrent()

        vm.onUiEvent(ShopDashboardUiEvent.OpenOtpDialog("ord-1"))
        vm.onUiEvent(ShopDashboardUiEvent.OtpInputChanged(attemptOtp))
        vm.onUiEvent(ShopDashboardUiEvent.SubmitOtp)
        runCurrent()

        val dialog = assertNotNull(vm.uiState.value.otpDialog)
        assertEquals("", dialog.otpInput)
        assertFalse(dialog.isLocked)
        assertEquals(OtpDialogError.ServerMessage("Temporary server error"), dialog.error)
        assertTrue(TestCapturingLogger.messages.none { it.contains(attemptOtp) })

        store.clear()
    }

    @Test
    fun firstPollIsSilentNewCreatedOrderAlertsOnceAndRepeatedPollsDoNotReAlert() = runTest {
        val alert = RecordingNewOrderAlert()
        val existingOrder = sampleOrder("ord-existing-111111", OrderStatus.CREATED, 100L)
        val newOrder = sampleOrder("ord-new-222222", OrderStatus.CREATED, 200L)
        var currentOrders = listOf(existingOrder)

        val (vm, store) =
            createManagedViewModel(newOrderAlert = alert) { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" ->
                        respond(Json.encodeToString(currentOrders), HttpStatusCode.OK, jsonHeaders)

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        // First successful poll establishes baseline only
        runCurrent()
        assertEquals(0, alert.playCount)
        assertTrue(vm.uiState.value.newOrderBanners.isEmpty())
        assertTrue(vm.uiState.value.newOrderChipIds.isEmpty())

        // Second poll introduces one new CREATED order -> 1 banner, 1 chip, 1 sound
        currentOrders = listOf(existingOrder, newOrder)
        advanceTimeBy(ShopDashboardViewModel.DEFAULT_POLL_INTERVAL_MILLIS)
        runCurrent()
        assertEquals(1, alert.playCount)
        assertEquals(
            listOf(NewOrderBanner(newOrder.id, "222222", "Buyer One")),
            vm.uiState.value.newOrderBanners,
        )
        assertEquals(setOf(newOrder.id), vm.uiState.value.newOrderChipIds)

        // Subsequent poll with same orders must NOT re-alert
        advanceTimeBy(ShopDashboardViewModel.DEFAULT_POLL_INTERVAL_MILLIS)
        runCurrent()
        assertEquals(1, alert.playCount)
        assertEquals(1, vm.uiState.value.newOrderBanners.size)

        store.clear()
    }

    @Test
    fun twoNewOrdersInSamePollTriggerOnlyOneSoundAndBothBanners() = runTest {
        val alert = RecordingNewOrderAlert()
        val firstNew = sampleOrder("ord-a-111111", OrderStatus.CREATED, 100L)
        val secondNew = sampleOrder("ord-b-222222", OrderStatus.CREATED, 200L)
        var currentOrders: List<OrderDto> = emptyList()

        val (vm, store) =
            createManagedViewModel(newOrderAlert = alert) { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" ->
                        respond(Json.encodeToString(currentOrders), HttpStatusCode.OK, jsonHeaders)

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        runCurrent()
        assertEquals(0, alert.playCount)

        currentOrders = listOf(firstNew, secondNew)
        advanceTimeBy(ShopDashboardViewModel.DEFAULT_POLL_INTERVAL_MILLIS)
        runCurrent()

        assertEquals(1, alert.playCount)
        assertEquals(listOf(firstNew.id, secondNew.id), vm.uiState.value.newOrderBanners.map { it.orderId })
        assertEquals(setOf(firstNew.id, secondNew.id), vm.uiState.value.newOrderChipIds)

        store.clear()
    }

    @Test
    fun mutedSoundSuppressesPlayButKeepsBannerAndNewChip() = runTest {
        val alert = RecordingNewOrderAlert()
        val incoming = sampleOrder("ord-muted-333333", OrderStatus.CREATED, 200L)
        var currentOrders: List<OrderDto> = emptyList()

        val (vm, store) =
            createManagedViewModel(newOrderAlert = alert) { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" ->
                        respond(Json.encodeToString(currentOrders), HttpStatusCode.OK, jsonHeaders)

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        runCurrent()
        vm.onUiEvent(ShopDashboardUiEvent.ToggleSound)
        assertFalse(vm.uiState.value.isSoundEnabled)

        currentOrders = listOf(incoming)
        advanceTimeBy(ShopDashboardViewModel.DEFAULT_POLL_INTERVAL_MILLIS)
        runCurrent()

        assertEquals(0, alert.playCount)
        assertEquals(listOf(incoming.id), vm.uiState.value.newOrderBanners.map { it.orderId })
        assertEquals(setOf(incoming.id), vm.uiState.value.newOrderChipIds)

        store.clear()
    }

    @Test
    fun bannerClearsWhenOrderIsApprovedOrRejected() = runTest {
        val alert = RecordingNewOrderAlert()
        val orderA = sampleOrder("ord-a-111111", OrderStatus.CREATED, 100L)
        val orderB = sampleOrder("ord-b-222222", OrderStatus.CREATED, 200L)
        val currentOrders = mutableMapOf<String, OrderDto>()

        val (vm, store) =
            createManagedViewModel(newOrderAlert = alert) { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" ->
                        respond(Json.encodeToString(currentOrders.values.toList()), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Post to "/shop/orders/${orderA.id}/approve" -> {
                        val updated = sampleOrder(orderA.id, OrderStatus.APPROVED, 300L)
                        currentOrders[orderA.id] = updated
                        respond(Json.encodeToString(updated), HttpStatusCode.OK, jsonHeaders)
                    }

                    HttpMethod.Post to "/shop/orders/${orderB.id}/reject" -> {
                        val updated = sampleOrder(orderB.id, OrderStatus.REJECTED, 400L)
                        currentOrders[orderB.id] = updated
                        respond(Json.encodeToString(updated), HttpStatusCode.OK, jsonHeaders)
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        runCurrent()

        currentOrders[orderA.id] = orderA
        currentOrders[orderB.id] = orderB
        advanceTimeBy(ShopDashboardViewModel.DEFAULT_POLL_INTERVAL_MILLIS)
        runCurrent()
        assertEquals(2, vm.uiState.value.newOrderBanners.size)

        vm.onUiEvent(ShopDashboardUiEvent.ApproveOrder(orderA.id))
        runCurrent()
        assertEquals(listOf(orderB.id), vm.uiState.value.newOrderBanners.map { it.orderId })
        assertFalse(orderA.id in vm.uiState.value.newOrderChipIds)

        vm.onUiEvent(ShopDashboardUiEvent.RejectOrder(orderB.id))
        runCurrent()
        assertTrue(vm.uiState.value.newOrderBanners.isEmpty())
        assertTrue(vm.uiState.value.newOrderChipIds.isEmpty())

        store.clear()
    }

    @Test
    fun newOrderChipExpiresAfterTenSecondsWhileBannerStaysUntilDismissed() = runTest {
        val alert = RecordingNewOrderAlert()
        val incoming = sampleOrder("ord-chip-444444", OrderStatus.CREATED, 100L)
        var currentOrders: List<OrderDto> = emptyList()

        val (vm, store) =
            createManagedViewModel(newOrderAlert = alert) { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" ->
                        respond(Json.encodeToString(currentOrders), HttpStatusCode.OK, jsonHeaders)

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        runCurrent()

        currentOrders = listOf(incoming)
        advanceTimeBy(ShopDashboardViewModel.DEFAULT_POLL_INTERVAL_MILLIS)
        runCurrent()
        assertTrue(incoming.id in vm.uiState.value.newOrderChipIds)
        assertEquals(1, vm.uiState.value.newOrderBanners.size)

        // At 9,999 ms elapsed since detection, chip is still present
        advanceTimeBy(ShopDashboardViewModel.DEFAULT_NEW_CHIP_DURATION_MILLIS - 1L)
        runCurrent()
        assertTrue(incoming.id in vm.uiState.value.newOrderChipIds)
        assertEquals(1, vm.uiState.value.newOrderBanners.size)

        // At 10,000 ms elapsed, chip expires while banner remains until dismissed
        advanceTimeBy(1L)
        runCurrent()
        assertFalse(incoming.id in vm.uiState.value.newOrderChipIds)
        assertEquals(1, vm.uiState.value.newOrderBanners.size)

        vm.onUiEvent(ShopDashboardUiEvent.DismissNewOrderBanner(incoming.id))
        assertTrue(vm.uiState.value.newOrderBanners.isEmpty())

        store.clear()
    }

    @Test
    fun settlementSummarySumsOnlyPendingSettlementsAndFormatsTotal() = runTest {
        val settlements =
            listOf(
                SettlementDto("set-1", "ord-1", "shop-1", Money(16_000L), SettlementStatus.SETTLEMENT_PENDING, 100L),
                SettlementDto("set-2", "ord-2", "shop-1", Money(8_000L), SettlementStatus.SETTLEMENT_PENDING, 200L),
                SettlementDto("set-3", "ord-3", "shop-1", Money(5_000L), SettlementStatus.SETTLED, 300L),
                SettlementDto("set-4", "ord-4", "shop-1", Money(3_000L), SettlementStatus.NOT_DUE, 400L),
            )

        val (vm, store) =
            createManagedViewModel(defaultEmptySettlements = false) { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" ->
                        respond("[]", HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/settlements" ->
                        respond(Json.encodeToString(settlements), HttpStatusCode.OK, jsonHeaders)

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        runCurrent()

        val summary = vm.uiState.value.pendingSettlement
        assertEquals(Money(24_000L), summary.totalAmount)
        assertEquals("₹240.00", summary.totalAmount.format())
        assertEquals(2, summary.orderCount)

        store.clear()
    }

    @Test
    fun settlementSummaryRefreshesImmediatelyAfterOrderComplete() = runTest {
        val readyOrder = sampleOrder("ord-1", OrderStatus.READY, 100L)
        val completedOrder = sampleOrder("ord-1", OrderStatus.COMPLETED, 500L)
        var currentOrder = readyOrder
        var currentSettlements: List<SettlementDto> = emptyList()
        var settlementFetchCount = 0

        val (vm, store) =
            createManagedViewModel(defaultEmptySettlements = false) { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" ->
                        respond(Json.encodeToString(listOf(currentOrder)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/settlements" -> {
                        settlementFetchCount += 1
                        respond(Json.encodeToString(currentSettlements), HttpStatusCode.OK, jsonHeaders)
                    }

                    HttpMethod.Post to "/shop/orders/ord-1/complete" -> {
                        currentOrder = completedOrder
                        currentSettlements =
                            listOf(
                                SettlementDto(
                                    id = "set-1",
                                    orderId = "ord-1",
                                    shopId = "shop-1",
                                    amount = Money(16_000L),
                                    status = SettlementStatus.SETTLEMENT_PENDING,
                                    createdAtMillis = 500L,
                                ),
                            )
                        respond(Json.encodeToString(completedOrder), HttpStatusCode.OK, jsonHeaders)
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        runCurrent()
        assertEquals(1, settlementFetchCount)
        assertEquals(PendingSettlementSummary(Money.ZERO, 0), vm.uiState.value.pendingSettlement)

        vm.onUiEvent(ShopDashboardUiEvent.OpenOtpDialog("ord-1"))
        vm.onUiEvent(ShopDashboardUiEvent.OtpInputChanged("4829"))
        vm.onUiEvent(ShopDashboardUiEvent.SubmitOtp)
        runCurrent()

        assertEquals(2, settlementFetchCount)
        assertEquals(Money(16_000L), vm.uiState.value.pendingSettlement.totalAmount)
        assertEquals(1, vm.uiState.value.pendingSettlement.orderCount)

        store.clear()
    }

    @Test
    fun settlementSummaryFailureKeepsLastValueSilently() = runTest {
        val initialSettlements =
            listOf(
                SettlementDto("set-1", "ord-1", "shop-1", Money(16_000L), SettlementStatus.SETTLEMENT_PENDING, 100L),
            )
        var settlementFetchCount = 0

        val (vm, store) =
            createManagedViewModel(defaultEmptySettlements = false) { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" ->
                        respond("[]", HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/settlements" -> {
                        settlementFetchCount += 1
                        if (settlementFetchCount == 1) {
                            respond(Json.encodeToString(initialSettlements), HttpStatusCode.OK, jsonHeaders)
                        } else {
                            respond(
                                Json.encodeToString(ErrorResponse("INTERNAL_ERROR", "Temporary error")),
                                HttpStatusCode.InternalServerError,
                                jsonHeaders,
                            )
                        }
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        runCurrent()
        assertEquals(1, settlementFetchCount)
        assertEquals(Money(16_000L), vm.uiState.value.pendingSettlement.totalAmount)
        assertEquals(1, vm.uiState.value.pendingSettlement.orderCount)

        // 15s later: settlement poll fails -> keeps previous summary with no error banner
        advanceTimeBy(ShopDashboardViewModel.DEFAULT_SETTLEMENT_POLL_INTERVAL_MILLIS)
        runCurrent()

        assertEquals(2, settlementFetchCount)
        assertEquals(Money(16_000L), vm.uiState.value.pendingSettlement.totalAmount)
        assertEquals(1, vm.uiState.value.pendingSettlement.orderCount)
        assertNull(vm.uiState.value.statusErrorMessage)
        assertNull(vm.uiState.value.actionMessage)
        assertFalse(vm.uiState.value.isConnectionLost)

        store.clear()
    }

    @Test
    fun settlementSummaryPollsEveryFifteenSecondsAndStopsOnClear() = runTest {
        var settlementFetchCount = 0

        val (vm, store) =
            createManagedViewModel(defaultEmptySettlements = false) { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" ->
                        respond("[]", HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/settlements" -> {
                        settlementFetchCount += 1
                        respond("[]", HttpStatusCode.OK, jsonHeaders)
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        runCurrent()
        assertEquals(1, settlementFetchCount)
        assertFalse(vm.uiState.value.isLoading)

        advanceTimeBy(ShopDashboardViewModel.DEFAULT_SETTLEMENT_POLL_INTERVAL_MILLIS - 1L)
        runCurrent()
        assertEquals(1, settlementFetchCount)

        advanceTimeBy(1L)
        runCurrent()
        assertEquals(2, settlementFetchCount)

        store.clear()
        advanceTimeBy(ShopDashboardViewModel.DEFAULT_SETTLEMENT_POLL_INTERVAL_MILLIS * 3)
        runCurrent()
        assertEquals(2, settlementFetchCount)
    }

    @Test
    fun menuTabSelectionKeepsPollingAlertsBannerAndOrdersBadgeActive() = runTest {
        val alert = RecordingNewOrderAlert()
        val incomingOne = sampleOrder("ord-menu-111111", OrderStatus.CREATED, 100L)
        val incomingTwo = sampleOrder("ord-menu-222222", OrderStatus.CREATED, 200L)
        val nonCreated = sampleOrder("ord-menu-333333", OrderStatus.PREPARING, 300L)
        val currentOrders = mutableMapOf<String, OrderDto>(nonCreated.id to nonCreated)

        val (vm, store) =
            createManagedViewModel(newOrderAlert = alert) { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shop/orders" ->
                        respond(Json.encodeToString(currentOrders.values.toList()), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Post to "/shop/orders/${incomingOne.id}/approve" -> {
                        val approved = sampleOrder(incomingOne.id, OrderStatus.APPROVED, 400L)
                        currentOrders[incomingOne.id] = approved
                        respond(Json.encodeToString(approved), HttpStatusCode.OK, jsonHeaders)
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        runCurrent()
        assertEquals(ShopDashboardTab.ORDERS, vm.uiState.value.selectedTab)
        assertEquals(0, vm.uiState.value.pendingApprovalCount)
        assertEquals(0, alert.playCount)

        // Switch to Menu tab -> polling, alerts, banner, and Orders badge continue
        vm.onUiEvent(ShopDashboardUiEvent.SelectTab(ShopDashboardTab.MENU))
        assertEquals(ShopDashboardTab.MENU, vm.uiState.value.selectedTab)

        currentOrders[incomingOne.id] = incomingOne
        currentOrders[incomingTwo.id] = incomingTwo
        advanceTimeBy(ShopDashboardViewModel.DEFAULT_POLL_INTERVAL_MILLIS)
        runCurrent()

        assertEquals(ShopDashboardTab.MENU, vm.uiState.value.selectedTab)
        assertEquals(2, vm.uiState.value.pendingApprovalCount)
        assertEquals(1, alert.playCount)
        assertEquals(
            listOf(incomingOne.id, incomingTwo.id),
            vm.uiState.value.newOrderBanners.map { it.orderId },
        )

        // Switch back to Orders tab and approve one -> badge drops from 2 to 1
        vm.onUiEvent(ShopDashboardUiEvent.SelectTab(ShopDashboardTab.ORDERS))
        vm.onUiEvent(ShopDashboardUiEvent.ApproveOrder(incomingOne.id))
        runCurrent()
        assertEquals(1, vm.uiState.value.pendingApprovalCount)

        store.clear()
    }
}
