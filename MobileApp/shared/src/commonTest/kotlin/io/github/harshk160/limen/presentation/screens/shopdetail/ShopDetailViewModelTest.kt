package io.github.harshk160.limen.presentation.screens.shopdetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.CreationExtras
import io.github.harshk160.limen.core.domain.CampusLocation
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.dto.ShopDto
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.data.BackgroundExecutor
import io.github.harshk160.limen.data.cart.CartStore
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
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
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
class ShopDetailViewModelTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
    private val managedStores = mutableListOf<ViewModelStore>()

    private val canteen =
        ShopDto(
            id = "shop-1",
            name = "Campus Canteen",
            description = "Hot meals and snacks",
            latitude = CampusLocation.CAMPUS_CENTER_LATITUDE + 0.002,
            longitude = CampusLocation.CAMPUS_CENTER_LONGITUDE,
            status = ShopStatus.ACCEPTING,
            avgPrepMinutes = 10,
        )

    private val pausedShop =
        ShopDto(
            id = "shop-3",
            name = "Roll Express",
            description = "Rolls and wraps",
            latitude = CampusLocation.CAMPUS_CENTER_LATITUDE + 0.003,
            longitude = CampusLocation.CAMPUS_CENTER_LONGITUDE,
            status = ShopStatus.PAUSED,
            avgPrepMinutes = 12,
        )

    private val sandwich = MenuItemDto("shop-1-item-1", "shop-1", "Veg Sandwich", Money(6_000L), null, true)
    private val dosa = MenuItemDto("shop-1-item-2", "shop-1", "Masala Dosa", Money(8_000L), null, true)
    private val soldOutItem = MenuItemDto("shop-1-item-3", "shop-1", "Cold Coffee", Money(5_000L), null, false)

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

    private data class ShopDetailFixture(
        val viewModel: ShopDetailViewModel,
        val cartStore: CartStore,
    )

    private inline fun TestScope.withFixture(
        shopId: String,
        cartStore: CartStore = CartStore(),
        noinline handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
        block: (ShopDetailFixture) -> Unit,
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
        val shopRepo = ShopRepository(apiClient, BackgroundExecutor(dispatcher))

        val store = ViewModelStore().also { managedStores += it }
        val factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(
                    modelClass: KClass<T>,
                    extras: CreationExtras,
                ): T = ShopDetailViewModel(
                    shopId = shopId,
                    shopRepository = shopRepo,
                    cartStore = cartStore,
                ) as T
            }
        val viewModel = ViewModelProvider.create(store, factory)[ShopDetailViewModel::class]
        try {
            block(ShopDetailFixture(viewModel, cartStore))
        } finally {
            store.clear()
        }
    }

    @Test
    fun loadsShopAndMenuAndUpdatesCartStoreOnAddIncrementDecrement() = runTest {
        withFixture(
            shopId = "shop-1",
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/shops/shop-1" ->
                        respond(Json.encodeToString(canteen), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shops/shop-1/menu" ->
                        respond(Json.encodeToString(listOf(sandwich, dosa, soldOutItem)), HttpStatusCode.OK, jsonHeaders)

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            advanceUntilIdle()

            val loaded = fixture.viewModel.uiState.value
            assertFalse(loaded.isLoading)
            assertEquals("Campus Canteen", loaded.shop?.name)
            assertTrue(loaded.formattedDistance.endsWith(" m"))
            assertEquals(3, loaded.menuItems.size)
            assertTrue(loaded.isShopAcceptingOrders)

            fixture.viewModel.onUiEvent(ShopDetailUiEvent.AddItem(dosa))
            advanceUntilIdle()
            assertEquals(1, fixture.cartStore.cart.value.quantityOf(dosa.id))
            assertEquals(1, fixture.viewModel.uiState.value.quantityInCartForShop(dosa.id))

            fixture.viewModel.onUiEvent(ShopDetailUiEvent.IncrementItem(dosa.id))
            advanceUntilIdle()
            assertEquals(2, fixture.cartStore.cart.value.quantityOf(dosa.id))

            fixture.viewModel.onUiEvent(ShopDetailUiEvent.DecrementItem(dosa.id))
            fixture.viewModel.onUiEvent(ShopDetailUiEvent.DecrementItem(dosa.id))
            advanceUntilIdle()
            assertTrue(fixture.cartStore.cart.value.isEmpty)
        }
    }

    @Test
    fun pausedShopDisablesControlsAndIgnoresAddEvents() = runTest {
        val roll = MenuItemDto("shop-3-item-1", "shop-3", "Paneer Roll", Money(9_000L), null, true)
        withFixture(
            shopId = "shop-3",
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/shops/shop-3" ->
                        respond(Json.encodeToString(pausedShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shops/shop-3/menu" ->
                        respond(Json.encodeToString(listOf(roll)), HttpStatusCode.OK, jsonHeaders)

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            advanceUntilIdle()

            assertTrue(fixture.viewModel.uiState.value.isShopPaused)
            assertFalse(fixture.viewModel.uiState.value.isShopAcceptingOrders)

            fixture.viewModel.onUiEvent(ShopDetailUiEvent.AddItem(roll))
            advanceUntilIdle()
            assertTrue(fixture.cartStore.cart.value.isEmpty)
        }
    }

    @Test
    fun unavailableItemIsRejectedAndNotAddedToCart() = runTest {
        withFixture(
            shopId = "shop-1",
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/shops/shop-1" ->
                        respond(Json.encodeToString(canteen), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shops/shop-1/menu" ->
                        respond(Json.encodeToString(listOf(dosa, soldOutItem)), HttpStatusCode.OK, jsonHeaders)

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            advanceUntilIdle()

            fixture.viewModel.onUiEvent(ShopDetailUiEvent.AddItem(soldOutItem))
            advanceUntilIdle()
            assertTrue(fixture.cartStore.cart.value.isEmpty)
        }
    }

    @Test
    fun crossShopAddOpensDialogKeepPreservesCartAndConfirmReplacesCart() = runTest {
        val cartStore = CartStore()
        val chai = MenuItemDto("shop-2-item-1", "shop-2", "Masala Chai", Money(2_000L), null, true)
        cartStore.addItem("shop-2", "Chai Point", chai)

        withFixture(
            shopId = "shop-1",
            cartStore = cartStore,
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/shops/shop-1" ->
                        respond(Json.encodeToString(canteen), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shops/shop-1/menu" ->
                        respond(Json.encodeToString(listOf(dosa)), HttpStatusCode.OK, jsonHeaders)

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            advanceUntilIdle()

            // Cart belongs to shop-2, so shop-1 item quantity shows 0
            assertEquals(0, fixture.viewModel.uiState.value.quantityInCartForShop(dosa.id))

            // Adding from shop-1 opens confirmation dialog without modifying cart
            fixture.viewModel.onUiEvent(ShopDetailUiEvent.AddItem(dosa))
            val dialog = assertNotNull(fixture.viewModel.uiState.value.crossShopDialog)
            assertEquals("Chai Point", dialog.existingShopName)
            assertEquals("shop-2", cartStore.cart.value.shopId)

            // Keep current cart dismisses dialog and preserves shop-2
            fixture.viewModel.onUiEvent(ShopDetailUiEvent.KeepCurrentCart)
            assertNull(fixture.viewModel.uiState.value.crossShopDialog)
            assertEquals("shop-2", cartStore.cart.value.shopId)

            // Confirm replaces cart with shop-1 item
            fixture.viewModel.onUiEvent(ShopDetailUiEvent.AddItem(dosa))
            fixture.viewModel.onUiEvent(ShopDetailUiEvent.ConfirmStartNewCart)
            advanceUntilIdle()

            assertNull(fixture.viewModel.uiState.value.crossShopDialog)
            assertEquals("shop-1", cartStore.cart.value.shopId)
            assertEquals("Campus Canteen", cartStore.cart.value.shopName)
            assertEquals(listOf(dosa.id), cartStore.cart.value.lines.map { it.menuItemId })
        }
    }

    @Test
    fun addingTwentyFirstDistinctLineShowsLimitMessage() = runTest {
        val cartStore = CartStore()
        for (i in 1..20) {
            cartStore.addItem(
                "shop-1",
                "Campus Canteen",
                MenuItemDto("shop-1-item-$i", "shop-1", "Item $i", Money(1_000L), null, true),
            )
        }
        val extraItem = MenuItemDto("shop-1-item-21", "shop-1", "Item 21", Money(1_000L), null, true)

        withFixture(
            shopId = "shop-1",
            cartStore = cartStore,
            handler = { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/shops/shop-1" ->
                        respond(Json.encodeToString(canteen), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shops/shop-1/menu" ->
                        respond(Json.encodeToString(listOf(extraItem)), HttpStatusCode.OK, jsonHeaders)

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            advanceUntilIdle()

            fixture.viewModel.onUiEvent(ShopDetailUiEvent.AddItem(extraItem))
            assertTrue(fixture.viewModel.uiState.value.isMaxDistinctLinesErrorVisible)
            assertEquals(20, cartStore.cart.value.lines.size)

            fixture.viewModel.onUiEvent(ShopDetailUiEvent.DismissLimitMessage)
            assertFalse(fixture.viewModel.uiState.value.isMaxDistinctLinesErrorVisible)
        }
    }
}
