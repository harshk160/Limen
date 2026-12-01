package io.github.harshk160.limen.presentation.screens.cart

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.CreationExtras
import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.core.money.OrderLine
import io.github.harshk160.limen.core.money.calculateOrderAmounts
import io.github.harshk160.limen.data.BackgroundExecutor
import io.github.harshk160.limen.data.cart.CartStore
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
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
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
class CartViewModelTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
    private val managedStores = mutableListOf<ViewModelStore>()

    private val dosa = MenuItemDto("shop-1-item-2", "shop-1", "Masala Dosa", Money(8_000L), null, true)
    private val sandwich = MenuItemDto("shop-1-item-1", "shop-1", "Veg Sandwich", Money(6_000L), null, true)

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

    private fun sampleCreatedOrder(id: String = "ord-abcdef123456"): OrderDto {
        val lines = listOf(OrderLine(dosa.id, dosa.name, dosa.price, 2))
        return OrderDto(
            id = id,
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
    }

    private fun HttpRequestData.bodyAsUtf8String(): String = when (val content = body) {
        is OutgoingContent.ByteArrayContent -> content.bytes().decodeToString()
        else -> error("Unexpected request body type: ${content::class}")
    }

    private inline fun TestScope.withViewModel(
        cartStore: CartStore,
        noinline handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = {
            error("Unexpected network call: ${it.method} ${it.url.encodedPath}")
        },
        block: (CartViewModel) -> Unit,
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
                ): T = CartViewModel(
                    cartStore = cartStore,
                    orderRepository = orderRepository,
                ) as T
            }
        val viewModel = ViewModelProvider.create(store, factory)[CartViewModel::class]
        try {
            block(viewModel)
        } finally {
            store.clear()
        }
    }

    @Test
    fun emptyCartShowsEmptyStateWithNullAmounts() = runTest {
        val cartStore = CartStore()
        withViewModel(cartStore) { vm ->
            advanceUntilIdle()
            assertTrue(vm.uiState.value.isEmpty)
            assertFalse(vm.uiState.value.isPlaceOrderEnabled)
            assertEquals("", vm.uiState.value.shopName)
            assertTrue(vm.uiState.value.lines.isEmpty())
            assertNull(vm.uiState.value.amounts)
        }
    }

    @Test
    fun nonEmptyCartExposesExpectedTotalsAndSupportsStepperAndRemove() = runTest {
        val cartStore = CartStore()
        cartStore.addItem("shop-1", "Campus Canteen", dosa)
        cartStore.addItem("shop-1", "Campus Canteen", dosa)
        cartStore.addItem("shop-1", "Campus Canteen", sandwich)

        withViewModel(cartStore) { vm ->
            advanceUntilIdle()

            assertFalse(vm.uiState.value.isEmpty)
            assertTrue(vm.uiState.value.isPlaceOrderEnabled)
            assertEquals("Campus Canteen", vm.uiState.value.shopName)
            assertEquals(2, vm.uiState.value.lines.size)

            val amounts = assertNotNull(vm.uiState.value.amounts)
            assertEquals(Money(22_000L), amounts.subtotal)
            assertEquals(Money(1_100L), amounts.platformCommission)
            assertEquals(Money(23_100L), amounts.customerPays)
            assertEquals("₹231.00", amounts.customerPays.format())

            vm.onUiEvent(CartUiEvent.Decrement(sandwich.id))
            advanceUntilIdle()
            assertEquals(1, vm.uiState.value.lines.size)
            assertEquals(Money(16_800L), vm.uiState.value.amounts?.customerPays)

            vm.onUiEvent(CartUiEvent.Increment(dosa.id))
            advanceUntilIdle()
            assertEquals(3, vm.uiState.value.lines.first().quantity)

            vm.onUiEvent(CartUiEvent.RemoveLine(dosa.id))
            advanceUntilIdle()
            assertTrue(vm.uiState.value.isEmpty)
            assertNull(vm.uiState.value.amounts)
        }
    }

    @Test
    fun placeOrderSendsOnlyMenuItemIdAndQuantityClearsCartAndEmitsOrderId() = runTest {
        val cartStore = CartStore()
        cartStore.addItem("shop-1", "Campus Canteen", dosa)
        cartStore.addItem("shop-1", "Campus Canteen", dosa)

        var capturedBody: String? = null
        withViewModel(
            cartStore = cartStore,
            handler = { request ->
                assertEquals(HttpMethod.Post, request.method)
                assertEquals("/orders", request.url.encodedPath)
                capturedBody = request.bodyAsUtf8String()
                respond(
                    content = Json.encodeToString(sampleCreatedOrder("ord-998877")),
                    status = HttpStatusCode.Created,
                    headers = jsonHeaders,
                )
            },
        ) { vm ->
            vm.onUiEvent(CartUiEvent.PlaceOrder)
            advanceUntilIdle()

            val body = assertNotNull(capturedBody)
            assertTrue(body.contains("\"shopId\":\"shop-1\""))
            assertTrue(body.contains("\"menuItemId\":\"shop-1-item-2\""))
            assertTrue(body.contains("\"quantity\":2"))
            assertFalse(body.contains("price", ignoreCase = true))
            assertFalse(body.contains("amount", ignoreCase = true))
            assertFalse(body.contains("subtotal", ignoreCase = true))
            assertFalse(body.contains("total", ignoreCase = true))

            assertTrue(cartStore.cart.value.isEmpty)
            assertFalse(vm.uiState.value.isPlacingOrder)
            assertNull(vm.uiState.value.placeOrderError)
            assertEquals("ord-998877", vm.uiState.value.placedOrderId)

            vm.onOrderPlacedHandled()
            assertNull(vm.uiState.value.placedOrderId)
        }
    }

    @Test
    fun placeOrderBusyGuardIgnoresSecondTapWhileInFlight() = runTest {
        val cartStore = CartStore()
        cartStore.addItem("shop-1", "Campus Canteen", dosa)

        val gate = CompletableDeferred<Unit>()
        var requestCount = 0

        withViewModel(
            cartStore = cartStore,
            handler = {
                requestCount += 1
                gate.await()
                respond(
                    content = Json.encodeToString(sampleCreatedOrder("ord-111222")),
                    status = HttpStatusCode.Created,
                    headers = jsonHeaders,
                )
            },
        ) { vm ->
            vm.onUiEvent(CartUiEvent.PlaceOrder)
            runCurrent()
            assertTrue(vm.uiState.value.isPlacingOrder)
            assertFalse(vm.uiState.value.isPlaceOrderEnabled)

            // Second tap while busy must be ignored
            vm.onUiEvent(CartUiEvent.PlaceOrder)
            runCurrent()
            assertEquals(1, requestCount)

            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(1, requestCount)
            assertFalse(vm.uiState.value.isPlacingOrder)
            assertEquals("ord-111222", vm.uiState.value.placedOrderId)
            assertTrue(cartStore.cart.value.isEmpty)
        }
    }

    @Test
    fun placeOrderErrorsMapToFriendlyMessagesKeepCartAndResetBusyFlag() = runTest {
        val errorCases =
            listOf(
                Triple(HttpStatusCode.Conflict, ErrorResponse("SHOP_NOT_ACCEPTING", "Shop paused"), PlaceOrderError.ShopNotAccepting),
                Triple(HttpStatusCode.BadRequest, ErrorResponse("INVALID_ITEM", "Bad item"), PlaceOrderError.InvalidItem),
                Triple(HttpStatusCode.BadRequest, ErrorResponse("INVALID_QUANTITY", "Bad qty"), PlaceOrderError.InvalidQuantity),
                Triple(HttpStatusCode.NotFound, ErrorResponse("SHOP_NOT_FOUND", "No shop"), PlaceOrderError.ShopNotFound),
                Triple(
                    HttpStatusCode.InternalServerError,
                    ErrorResponse("CUSTOM_ERR", "Kitchen system temporarily offline"),
                    PlaceOrderError.ServerMessage("Kitchen system temporarily offline"),
                ),
            )

        for ((status, response, expectedError) in errorCases) {
            val cartStore = CartStore()
            cartStore.addItem("shop-1", "Campus Canteen", dosa)

            withViewModel(
                cartStore = cartStore,
                handler = {
                    respond(Json.encodeToString(response), status, jsonHeaders)
                },
            ) { vm ->
                vm.onUiEvent(CartUiEvent.PlaceOrder)
                advanceUntilIdle()

                assertFalse(vm.uiState.value.isPlacingOrder)
                assertTrue(vm.uiState.value.isPlaceOrderEnabled)
                assertNull(vm.uiState.value.placedOrderId)
                assertEquals(expectedError, vm.uiState.value.placeOrderError)
                assertEquals(1, cartStore.cart.value.itemCount)
                assertEquals("shop-1", cartStore.cart.value.shopId)
            }
        }

        // Network failure maps to PlaceOrderError.Network and keeps cart
        val cartStore = CartStore()
        cartStore.addItem("shop-1", "Campus Canteen", dosa)
        withViewModel(
            cartStore = cartStore,
            handler = { throw RuntimeException("Connection refused") },
        ) { vm ->
            vm.onUiEvent(CartUiEvent.PlaceOrder)
            advanceUntilIdle()

            assertFalse(vm.uiState.value.isPlacingOrder)
            assertEquals(PlaceOrderError.Network, vm.uiState.value.placeOrderError)
            assertEquals(1, cartStore.cart.value.itemCount)
        }
    }
}
