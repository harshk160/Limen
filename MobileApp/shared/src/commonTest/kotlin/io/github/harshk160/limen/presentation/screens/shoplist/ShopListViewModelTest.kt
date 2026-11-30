package io.github.harshk160.limen.presentation.screens.shoplist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.CreationExtras
import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.CampusLocation
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.core.dto.ShopDto
import io.github.harshk160.limen.data.BackgroundExecutor
import io.github.harshk160.limen.data.repository.AuthRepository
import io.github.harshk160.limen.data.repository.ShopRepository
import io.github.harshk160.limen.data.source.remote.DEFAULT_ANDROID_SERVER_URL
import io.github.harshk160.limen.data.source.remote.LimenApiClient
import io.github.harshk160.limen.data.source.remote.LimenHttpClientFactory
import io.github.harshk160.limen.data.source.remote.ServerEndpointStore
import io.github.harshk160.limen.data.source.remote.SessionStore
import io.github.harshk160.limen.generated.resources.Res
import io.github.harshk160.limen.generated.resources.buyer_shop_status_accepting
import io.github.harshk160.limen.generated.resources.buyer_shop_status_paused
import io.github.harshk160.limen.generated.resources.buyer_shop_status_rush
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
class ShopListViewModelTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
    private val managedStores = mutableListOf<ViewModelStore>()

    private val nearAccepting =
        ShopDto(
            id = "shop-near",
            name = "Campus Canteen",
            description = "Main canteen",
            latitude = CampusLocation.CAMPUS_CENTER_LATITUDE + 0.0005,
            longitude = CampusLocation.CAMPUS_CENTER_LONGITUDE,
            status = ShopStatus.ACCEPTING,
            avgPrepMinutes = 10,
        )

    private val midPaused =
        ShopDto(
            id = "shop-mid",
            name = "Roll Express",
            description = "Rolls and wraps",
            latitude = CampusLocation.CAMPUS_CENTER_LATITUDE + 0.002,
            longitude = CampusLocation.CAMPUS_CENTER_LONGITUDE,
            status = ShopStatus.PAUSED,
            avgPrepMinutes = 12,
        )

    private val farRush =
        ShopDto(
            id = "shop-far",
            name = "Chai Point",
            description = "Tea and snacks",
            latitude = CampusLocation.CAMPUS_CENTER_LATITUDE + 0.01,
            longitude = CampusLocation.CAMPUS_CENTER_LONGITUDE,
            status = ShopStatus.RUSH,
            avgPrepMinutes = 15,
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

    private data class ShopListFixture(
        val viewModel: ShopListViewModel,
        val store: ViewModelStore,
        val sessionStore: SessionStore,
    )

    private inline fun TestScope.withFixture(
        noinline handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
        block: (ShopListFixture) -> Unit,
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
        val executor = BackgroundExecutor(dispatcher)
        val authRepo = AuthRepository(apiClient, sessionStore, executor)
        val shopRepo = ShopRepository(apiClient, executor)

        val store = ViewModelStore().also { managedStores += it }
        val factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(
                    modelClass: KClass<T>,
                    extras: CreationExtras,
                ): T = ShopListViewModel(
                    authRepository = authRepo,
                    shopRepository = shopRepo,
                ) as T
            }
        val viewModel = ViewModelProvider.create(store, factory)[ShopListViewModel::class]
        try {
            block(ShopListFixture(viewModel, store, sessionStore))
        } finally {
            store.clear()
        }
    }

    @Test
    fun sortsByDistanceAscendingAndHidesPausedByDefault() = runTest {
        withFixture(
            handler = { request ->
                if (request.method == HttpMethod.Get && request.url.encodedPath == "/shops") {
                    respond(Json.encodeToString(listOf(farRush, midPaused, nearAccepting)), HttpStatusCode.OK, jsonHeaders)
                } else {
                    error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()

            val initialState = fixture.viewModel.uiState.value
            assertFalse(initialState.isLoading)
            assertFalse(initialState.showNotAccepting)
            assertEquals(listOf("shop-near", "shop-far"), initialState.shops.map { it.shop.id })
            assertTrue(initialState.shops[0].distanceMeters < initialState.shops[1].distanceMeters)
            assertEquals("1.1 km", initialState.shops[1].formattedDistance)

            // Toggle switch ON -> PAUSED shop appears in its distance-sorted position
            fixture.viewModel.onUiEvent(ShopListUiEvent.ToggleShowNotAccepting(true))
            val toggledState = fixture.viewModel.uiState.value
            assertTrue(toggledState.showNotAccepting)
            assertEquals(listOf("shop-near", "shop-mid", "shop-far"), toggledState.shops.map { it.shop.id })
            assertTrue(toggledState.shops[0].distanceMeters < toggledState.shops[1].distanceMeters)
            assertTrue(toggledState.shops[1].distanceMeters < toggledState.shops[2].distanceMeters)
        }
    }

    @Test
    fun statusTagMappingCoversAllShopStatuses() {
        assertEquals(Res.string.buyer_shop_status_accepting, buyerShopStatusLabelRes(ShopStatus.ACCEPTING))
        assertEquals(Res.string.buyer_shop_status_rush, buyerShopStatusLabelRes(ShopStatus.RUSH))
        assertEquals(Res.string.buyer_shop_status_paused, buyerShopStatusLabelRes(ShopStatus.PAUSED))
    }

    @Test
    fun failedRefreshKeepsExistingShopsShowsMessageAndClearsOnRecovery() = runTest {
        var fetchCount = 0
        withFixture(
            handler = { request ->
                if (request.method == HttpMethod.Get && request.url.encodedPath == "/shops") {
                    fetchCount += 1
                    when (fetchCount) {
                        1 -> respond(Json.encodeToString(listOf(nearAccepting)), HttpStatusCode.OK, jsonHeaders)

                        2 -> respond(
                            Json.encodeToString(ErrorResponse("SERVER_ERROR", "Temporarily unavailable")),
                            HttpStatusCode.ServiceUnavailable,
                            jsonHeaders,
                        )

                        else -> respond(
                            Json.encodeToString(listOf(nearAccepting, farRush)),
                            HttpStatusCode.OK,
                            jsonHeaders,
                        )
                    }
                } else {
                    error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()
            assertEquals(listOf("shop-near"), fixture.viewModel.uiState.value.shops.map { it.shop.id })
            assertFalse(fixture.viewModel.uiState.value.isServerUnreachable)

            // Next poll fails -> retains last list and shows unreachable banner
            advanceTimeBy(ShopListViewModel.DEFAULT_POLL_INTERVAL_MILLIS)
            runCurrent()
            assertEquals(listOf("shop-near"), fixture.viewModel.uiState.value.shops.map { it.shop.id })
            assertTrue(fixture.viewModel.uiState.value.isServerUnreachable)

            // Manual refresh recovers -> updates list and clears banner
            fixture.viewModel.onUiEvent(ShopListUiEvent.Refresh)
            runCurrent()
            assertEquals(listOf("shop-near", "shop-far"), fixture.viewModel.uiState.value.shops.map { it.shop.id })
            assertFalse(fixture.viewModel.uiState.value.isServerUnreachable)
        }
    }

    @Test
    fun pollingRunsEveryTenSecondsAndStopsWhenViewModelIsCleared() = runTest {
        var fetchCount = 0
        withFixture(
            handler = { request ->
                if (request.method == HttpMethod.Get && request.url.encodedPath == "/shops") {
                    fetchCount += 1
                    respond(Json.encodeToString(listOf(nearAccepting)), HttpStatusCode.OK, jsonHeaders)
                } else {
                    error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()
            assertEquals(1, fetchCount)

            advanceTimeBy(ShopListViewModel.DEFAULT_POLL_INTERVAL_MILLIS - 1L)
            runCurrent()
            assertEquals(1, fetchCount)

            advanceTimeBy(1L)
            runCurrent()
            assertEquals(2, fetchCount)

            fixture.store.clear()
            advanceTimeBy(ShopListViewModel.DEFAULT_POLL_INTERVAL_MILLIS * 3)
            runCurrent()
            assertEquals(2, fetchCount)
        }
    }

    @Test
    fun logoutSignsOutStopsPollingAndSetsLoggedOutFlag() = runTest {
        var fetchCount = 0
        withFixture(
            handler = { request ->
                if (request.method == HttpMethod.Get && request.url.encodedPath == "/shops") {
                    fetchCount += 1
                    respond("[]", HttpStatusCode.OK, jsonHeaders)
                } else {
                    error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            },
        ) { fixture ->
            runCurrent()
            assertEquals(1, fetchCount)

            fixture.viewModel.onUiEvent(ShopListUiEvent.Logout)
            assertTrue(fixture.viewModel.uiState.value.isLoggedOut)
            assertNull(fixture.sessionStore.session.value)

            advanceTimeBy(ShopListViewModel.DEFAULT_POLL_INTERVAL_MILLIS * 2)
            runCurrent()
            assertEquals(1, fetchCount)
        }
    }
}
