package io.github.harshk160.limen.presentation.screens.shopdashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.CreationExtras
import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.core.dto.OrderDto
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
class ShopDashboardViewModelTest {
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

    private fun TestScope.createManagedViewModel(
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
                addHandler(handler)
            }
        val apiClient = LimenApiClient(LimenHttpClientFactory.create(engine), endpointStore, sessionStore)
        val executor = BackgroundExecutor(dispatcher)
        val authRepo = AuthRepository(apiClient, sessionStore, executor)
        val shopRepo = ShopRepository(apiClient, executor)
        val orderRepo = OrderRepository(apiClient, executor)

        val store = ViewModelStore()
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
}
