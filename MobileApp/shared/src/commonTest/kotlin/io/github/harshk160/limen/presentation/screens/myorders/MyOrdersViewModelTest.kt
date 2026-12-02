package io.github.harshk160.limen.presentation.screens.myorders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.CreationExtras
import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.OrderListSection
import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.dto.ShopDto
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.core.money.OrderLine
import io.github.harshk160.limen.core.money.calculateOrderAmounts
import io.github.harshk160.limen.data.BackgroundExecutor
import io.github.harshk160.limen.data.cart.CartLine
import io.github.harshk160.limen.data.cart.CartStore
import io.github.harshk160.limen.data.repository.OrderRepository
import io.github.harshk160.limen.data.repository.ShopRepository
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
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class MyOrdersViewModelTest {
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
        shopId: String = "shop-2",
        shopName: String = "Chai Point",
        status: OrderStatus = OrderStatus.APPROVAL_TIMED_OUT,
        createdAtMillis: Long = 1_000L,
        lines: List<OrderLine> = listOf(OrderLine("item-1", "Masala Chai", Money(1_500L), 2)),
        otp: String? = null,
    ): OrderDto = OrderDto(
        id = id,
        shopId = shopId,
        shopName = shopName,
        buyerId = "u-buyer-1",
        buyerName = "Buyer One",
        status = status,
        lines = lines,
        amounts = calculateOrderAmounts(lines),
        createdAtMillis = createdAtMillis,
        statusSinceMillis = createdAtMillis,
        serverNowMillis = createdAtMillis + 5_000L,
        approvalDeadlineMillis = null,
        paymentDeadlineMillis = null,
        otp = otp,
    )

    private fun sampleShop(
        id: String = "shop-2",
        name: String = "Chai Point",
        status: ShopStatus = ShopStatus.ACCEPTING,
    ): ShopDto = ShopDto(
        id = id,
        name = name,
        description = "Tea and snacks",
        latitude = 30.7346,
        longitude = 76.7804,
        status = status,
        avgPrepMinutes = 10,
    )

    private fun sampleMenuItem(
        id: String = "item-1",
        shopId: String = "shop-2",
        name: String = "Masala Chai",
        price: Money = Money(1_500L),
        available: Boolean = true,
    ): MenuItemDto = MenuItemDto(
        id = id,
        shopId = shopId,
        name = name,
        price = price,
        imageUrl = null,
        available = available,
    )

    private data class MyOrdersFixture(
        val viewModel: MyOrdersViewModel,
        val cartStore: CartStore,
        val store: ViewModelStore,
    )

    private inline fun TestScope.withFixture(
        cartStore: CartStore = CartStore(),
        pollIntervalMillis: Long = MyOrdersViewModel.DEFAULT_POLL_INTERVAL_MILLIS,
        noinline handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
        block: (MyOrdersFixture) -> Unit,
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
                addHandler(handler)
            }
        val apiClient = LimenApiClient(LimenHttpClientFactory.create(engine), endpointStore, sessionStore)
        val executor = BackgroundExecutor(dispatcher)
        val orderRepository = OrderRepository(apiClient, executor)
        val shopRepository = ShopRepository(apiClient, executor)

        val store = ViewModelStore()
        managedStores += store
        val factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(
                    modelClass: KClass<T>,
                    extras: CreationExtras,
                ): T = MyOrdersViewModel(
                    orderRepository = orderRepository,
                    shopRepository = shopRepository,
                    cartStore = cartStore,
                    pollIntervalMillis = pollIntervalMillis,
                ) as T
            }
        val viewModel = ViewModelProvider.create(store, factory)[MyOrdersViewModel::class]
        try {
            block(MyOrdersFixture(viewModel = viewModel, cartStore = cartStore, store = store))
        } finally {
            store.clear()
        }
    }

    // --- Pure helper tests: groupBuyerOrders ---

    @Test
    fun groupBuyerOrdersGroupsIntoOrderedSectionsNewestFirstAndHidesEmptySections() {
        val orders =
            listOf(
                sampleOrder(id = "ord-old-timed", status = OrderStatus.APPROVAL_TIMED_OUT, createdAtMillis = 100L),
                sampleOrder(id = "ord-new-timed", status = OrderStatus.CANCELLED, createdAtMillis = 300L),
                sampleOrder(id = "ord-old-active", status = OrderStatus.CREATED, createdAtMillis = 200L),
                sampleOrder(id = "ord-new-active", status = OrderStatus.APPROVED, createdAtMillis = 500L),
                sampleOrder(id = "ord-mid-active", status = OrderStatus.READY, createdAtMillis = 400L),
                sampleOrder(id = "ord-done-1", status = OrderStatus.COMPLETED, createdAtMillis = 150L),
                sampleOrder(id = "ord-done-2", status = OrderStatus.COMPLETED, createdAtMillis = 250L),
            )

        val grouped = groupBuyerOrders(orders)
        assertEquals(
            listOf(OrderListSection.ACTIVE, OrderListSection.COMPLETED, OrderListSection.TIMED_OUT),
            grouped.map { it.section },
        )
        assertEquals(
            listOf("ord-new-active", "ord-mid-active", "ord-old-active"),
            grouped[0].orders.map { it.id },
        )
        assertEquals(
            listOf("ord-done-2", "ord-done-1"),
            grouped[1].orders.map { it.id },
        )
        assertEquals(
            listOf("ord-new-timed", "ord-old-timed"),
            grouped[2].orders.map { it.id },
        )

        // Empty sections are omitted
        val onlyTimedOut =
            groupBuyerOrders(
                listOf(sampleOrder(id = "ord-rej", status = OrderStatus.REJECTED, createdAtMillis = 10L)),
            )
        assertEquals(listOf(OrderListSection.TIMED_OUT), onlyTimedOut.map { it.section })
        assertTrue(groupBuyerOrders(emptyList()).isEmpty())
    }

    // --- Pure helper tests: buildReorder ---

    @Test
    fun buildReorderMapsAllAvailableItemsWithCurrentNamesAndPrices() {
        val order =
            sampleOrder(
                lines =
                listOf(
                    OrderLine("item-1", "Old Tea Name", Money(1_500L), 2),
                    OrderLine("item-2", "Bun Maska", Money(2_500L), 1),
                ),
            )
        val menu =
            listOf(
                sampleMenuItem(id = "item-1", name = "Ginger Masala Chai", price = Money(1_500L), available = true),
                sampleMenuItem(id = "item-2", name = "Bun Maska", price = Money(2_500L), available = true),
            )

        val result = assertIs<ReorderResult.Ready>(buildReorder(order, menu, ShopStatus.ACCEPTING))
        assertFalse(result.pricesChanged)
        assertTrue(result.skippedItemNames.isEmpty())
        assertEquals(
            listOf(
                CartLine("item-1", "Ginger Masala Chai", Money(1_500L), 2),
                CartLine("item-2", "Bun Maska", Money(2_500L), 1),
            ),
            result.lines,
        )
    }

    @Test
    fun buildReorderSkipsMissingAndUnavailableItemsAndFlagsPriceChange() {
        val order =
            sampleOrder(
                lines =
                listOf(
                    OrderLine("item-1", "Masala Chai", Money(1_500L), 2),
                    OrderLine("item-missing", "Deleted Samosa", Money(2_000L), 1),
                    OrderLine("item-unavail", "Sold Out Maggi", Money(4_000L), 1),
                ),
            )
        val menu =
            listOf(
                sampleMenuItem(id = "item-1", name = "Masala Chai", price = Money(2_000L), available = true),
                sampleMenuItem(id = "item-unavail", name = "Sold Out Maggi", price = Money(4_000L), available = false),
            )

        val result = assertIs<ReorderResult.Ready>(buildReorder(order, menu, ShopStatus.RUSH))
        assertTrue(result.pricesChanged)
        assertEquals(listOf("Deleted Samosa", "Sold Out Maggi"), result.skippedItemNames)
        assertEquals(1, result.lines.size)
        assertEquals(Money(2_000L), result.lines.single().unitPrice)
        assertEquals(2, result.lines.single().quantity)
    }

    @Test
    fun buildReorderRefusesPausedShopAndReturnsNothingAvailableWhenEmpty() {
        val order = sampleOrder()
        val menu = listOf(sampleMenuItem())

        assertEquals(ReorderResult.NotAccepting, buildReorder(order, menu, ShopStatus.PAUSED))

        val unavailableMenu = listOf(sampleMenuItem(available = false))
        assertEquals(ReorderResult.NothingAvailable, buildReorder(order, unavailableMenu, ShopStatus.ACCEPTING))
        assertEquals(ReorderResult.NothingAvailable, buildReorder(order, emptyList(), ShopStatus.ACCEPTING))
    }

    @Test
    fun buildReorderEnforcesQuantityAndDistinctLineCaps() {
        // Quantity cap: duplicate menuItemId lines summing over 99 are capped at 99
        val dupLinesOrder =
            sampleOrder(
                lines =
                listOf(
                    OrderLine("item-1", "Masala Chai", Money(1_500L), 60),
                    OrderLine("item-1", "Masala Chai", Money(1_500L), 50),
                ),
            )
        val dupResult =
            assertIs<ReorderResult.Ready>(
                buildReorder(dupLinesOrder, listOf(sampleMenuItem(id = "item-1")), ShopStatus.ACCEPTING),
            )
        assertEquals(1, dupResult.lines.size)
        assertEquals(CartStore.MAX_LINE_QUANTITY, dupResult.lines.single().quantity)

        // Distinct line cap: 25 items are capped at MAX_DISTINCT_LINES (20)
        val manyLines = (1..25).map { i -> OrderLine("item-$i", "Item $i", Money(1_000L), 1) }
        val manyMenu = (1..25).map { i -> sampleMenuItem(id = "item-$i", name = "Item $i", price = Money(1_000L)) }
        val cappedResult =
            assertIs<ReorderResult.Ready>(
                buildReorder(sampleOrder(lines = manyLines), manyMenu, ShopStatus.ACCEPTING),
            )
        assertEquals(CartStore.MAX_DISTINCT_LINES, cappedResult.lines.size)
    }

    // --- ViewModel polling & state tests ---

    @Test
    fun myOrdersLoadsPollsEvery5sStopsWhenClearedAndLogsNoSecrets() = runTest {
        var pollCount = 0

        withFixture(
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/orders" -> {
                        pollCount += 1
                        respond(
                            Json.encodeToString(
                                listOf(
                                    sampleOrder(
                                        id = "ord-ready-1",
                                        status = OrderStatus.READY,
                                        createdAtMillis = 2_000L,
                                        otp = "7391",
                                    ),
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
            assertEquals(1, pollCount)
            val state = fixture.viewModel.uiState.value
            assertFalse(state.isLoading)
            assertFalse(state.isEmpty)
            assertEquals(1, state.sections.size)
            assertEquals(OrderListSection.ACTIVE, state.sections.single().section)
            // OTP is stripped from stored OrderDto
            assertNull(state.sections.single().orders.single().otp)
            assertFalse(state.toString().contains("7391"))

            advanceTimeBy(5_000L)
            runCurrent()
            assertEquals(2, pollCount)

            // Clearing the ViewModel stops polling
            fixture.store.clear()
            advanceTimeBy(15_000L)
            runCurrent()
            assertEquals(2, pollCount)

            // Logs never expose tokens or OTPs
            assertTrue(TestCapturingLogger.messages.none { it.contains("buyer-jwt-secret-token") })
            assertTrue(TestCapturingLogger.messages.none { it.contains("7391") })
        }
    }

    @Test
    fun myOrdersFailedPollKeepsDataAndEmptyListShowsEmptyState() = runTest {
        var pollCount = 0

        withFixture(
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/orders" -> {
                        pollCount += 1
                        if (pollCount == 1) {
                            respond(
                                Json.encodeToString(listOf(sampleOrder(id = "ord-keep-1", status = OrderStatus.APPROVED))),
                                HttpStatusCode.OK,
                                jsonHeaders,
                            )
                        } else {
                            respond(
                                Json.encodeToString(ErrorResponse("INTERNAL", "Down")),
                                HttpStatusCode.ServiceUnavailable,
                                jsonHeaders,
                            )
                        }
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()
            assertEquals(1, fixture.viewModel.uiState.value.sections.size)
            assertFalse(fixture.viewModel.uiState.value.isServerUnreachable)

            advanceTimeBy(5_000L)
            runCurrent()
            assertTrue(fixture.viewModel.uiState.value.isServerUnreachable)
            assertEquals(1, fixture.viewModel.uiState.value.sections.size)
            assertEquals("ord-keep-1", fixture.viewModel.uiState.value.sections.single().orders.single().id)
        }

        // Empty state
        withFixture(
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/orders" ->
                        respond(Json.encodeToString(emptyList<OrderDto>()), HttpStatusCode.OK, jsonHeaders)

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()
            assertFalse(fixture.viewModel.uiState.value.isLoading)
            assertTrue(fixture.viewModel.uiState.value.isEmpty)
        }
    }

    // --- Re-order handler tests ---

    @Test
    fun reorderIntoEmptyCartPopulatesCartWithNoticesAndNavigatesToCart() = runTest {
        val timedOutOrder =
            sampleOrder(
                id = "ord-timed-1",
                shopId = "shop-2",
                shopName = "Chai Point",
                status = OrderStatus.PAYMENT_TIMED_OUT,
                lines =
                listOf(
                    OrderLine("item-1", "Masala Chai", Money(1_500L), 2),
                    OrderLine("item-2", "Old Bun", Money(2_000L), 1),
                ),
            )
        val cartStore = CartStore()

        withFixture(
            cartStore = cartStore,
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/orders" ->
                        respond(Json.encodeToString(listOf(timedOutOrder)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shops/shop-2" ->
                        respond(Json.encodeToString(sampleShop(id = "shop-2", status = ShopStatus.ACCEPTING)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shops/shop-2/menu" ->
                        respond(
                            Json.encodeToString(
                                listOf(
                                    sampleMenuItem(id = "item-1", name = "Masala Chai", price = Money(1_800L), available = true),
                                    sampleMenuItem(id = "item-2", name = "Old Bun", price = Money(2_000L), available = false),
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

            fixture.viewModel.onUiEvent(MyOrdersUiEvent.OrderAgain(timedOutOrder))
            runCurrent()

            assertTrue(fixture.viewModel.uiState.value.navigateToCart)
            assertFalse(fixture.viewModel.uiState.value.isReplaceCartDialogVisible)

            val cart = cartStore.cart.value
            assertEquals("shop-2", cart.shopId)
            assertEquals(1, cart.lines.size)
            assertEquals(Money(1_800L), cart.lines.single().unitPrice)
            assertEquals(2, cart.lines.single().quantity)
            val notice = assertNotNull(cart.reorderNotice)
            assertTrue(notice.pricesChanged)
            assertEquals(listOf("Old Bun"), notice.skippedItemNames)

            fixture.viewModel.onNavigateToCartHandled()
            assertFalse(fixture.viewModel.uiState.value.navigateToCart)
        }
    }

    @Test
    fun reorderWithNonEmptyCartRequiresConfirmationKeepLeavesCartAndReplaceReplacesIt() = runTest {
        val timedOutOrder =
            sampleOrder(
                id = "ord-timed-2",
                shopId = "shop-2",
                shopName = "Chai Point",
                status = OrderStatus.APPROVAL_TIMED_OUT,
                lines = listOf(OrderLine("item-1", "Masala Chai", Money(1_500L), 1)),
            )
        val cartStore = CartStore()
        cartStore.addItem(
            shopId = "shop-1",
            shopName = "Campus Canteen",
            item = sampleMenuItem(id = "dosa-1", shopId = "shop-1", name = "Masala Dosa", price = Money(8_000L)),
        )

        withFixture(
            cartStore = cartStore,
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/orders" ->
                        respond(Json.encodeToString(listOf(timedOutOrder)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shops/shop-2" ->
                        respond(Json.encodeToString(sampleShop(id = "shop-2", status = ShopStatus.ACCEPTING)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shops/shop-2/menu" ->
                        respond(
                            Json.encodeToString(listOf(sampleMenuItem(id = "item-1", price = Money(1_500L)))),
                            HttpStatusCode.OK,
                            jsonHeaders,
                        )

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()

            // First click: asks for confirmation, does NOT touch cart yet
            fixture.viewModel.onUiEvent(MyOrdersUiEvent.OrderAgain(timedOutOrder))
            runCurrent()
            assertTrue(fixture.viewModel.uiState.value.isReplaceCartDialogVisible)
            assertFalse(fixture.viewModel.uiState.value.navigateToCart)
            assertEquals("shop-1", cartStore.cart.value.shopId)

            // Keep leaves the existing cart intact
            fixture.viewModel.onUiEvent(MyOrdersUiEvent.DismissReplaceCart)
            assertFalse(fixture.viewModel.uiState.value.isReplaceCartDialogVisible)
            assertFalse(fixture.viewModel.uiState.value.navigateToCart)
            assertEquals("shop-1", cartStore.cart.value.shopId)
            assertEquals("dosa-1", cartStore.cart.value.lines.single().menuItemId)

            // Second click + Replace swaps the cart and navigates to Cart
            fixture.viewModel.onUiEvent(MyOrdersUiEvent.OrderAgain(timedOutOrder))
            runCurrent()
            assertTrue(fixture.viewModel.uiState.value.isReplaceCartDialogVisible)

            fixture.viewModel.onUiEvent(MyOrdersUiEvent.ConfirmReplaceCart)
            assertFalse(fixture.viewModel.uiState.value.isReplaceCartDialogVisible)
            assertTrue(fixture.viewModel.uiState.value.navigateToCart)
            assertEquals("shop-2", cartStore.cart.value.shopId)
            assertEquals("item-1", cartStore.cart.value.lines.single().menuItemId)
        }
    }

    @Test
    fun reorderWhenShopPausedOrNothingAvailableLeavesCartUntouched() = runTest {
        val timedOutOrder = sampleOrder(id = "ord-paused", shopId = "shop-2", status = OrderStatus.APPROVAL_TIMED_OUT)
        val cartStore = CartStore()
        cartStore.addItem(
            shopId = "shop-1",
            shopName = "Campus Canteen",
            item = sampleMenuItem(id = "dosa-1", shopId = "shop-1", name = "Masala Dosa", price = Money(8_000L)),
        )

        withFixture(
            cartStore = cartStore,
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/orders" ->
                        respond(Json.encodeToString(listOf(timedOutOrder)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shops/shop-2" ->
                        respond(Json.encodeToString(sampleShop(id = "shop-2", status = ShopStatus.PAUSED)), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shops/shop-2/menu" ->
                        respond(Json.encodeToString(listOf(sampleMenuItem())), HttpStatusCode.OK, jsonHeaders)

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()
            fixture.viewModel.onUiEvent(MyOrdersUiEvent.OrderAgain(timedOutOrder))
            runCurrent()

            assertEquals(MyOrdersReorderMessage.ShopNotAccepting, fixture.viewModel.uiState.value.reorderMessage)
            assertFalse(fixture.viewModel.uiState.value.navigateToCart)
            assertEquals("shop-1", cartStore.cart.value.shopId)
        }
    }
}
