package io.github.harshk160.limen.presentation.screens.shoplogin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.CreationExtras
import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.core.dto.LoginResponse
import io.github.harshk160.limen.data.BackgroundExecutor
import io.github.harshk160.limen.data.repository.AuthRepository
import io.github.harshk160.limen.data.source.remote.DEFAULT_DESKTOP_SERVER_URL
import io.github.harshk160.limen.data.source.remote.LimenApiClient
import io.github.harshk160.limen.data.source.remote.LimenHttpClientFactory
import io.github.harshk160.limen.data.source.remote.ServerEndpointStore
import io.github.harshk160.limen.data.source.remote.SessionStore
import io.github.harshk160.limen.util.logging.TestCapturingLogger
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.io.IOException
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
class ShopLoginViewModelTest {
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

    private fun mockEngine(
        dispatcher: CoroutineDispatcher,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): HttpClientEngine = MockEngine.create {
        this.dispatcher = dispatcher
        addHandler(handler)
    }

    private data class ShopLoginFixture(
        val viewModel: ShopLoginViewModel,
        val authRepository: AuthRepository,
        val sessionStore: SessionStore,
        val endpointStore: ServerEndpointStore,
    )

    private fun TestScope.createFixture(
        initialSessionExpired: Boolean = false,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): ShopLoginFixture {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val sessionStore = SessionStore()
        val endpointStore = ServerEndpointStore(DEFAULT_DESKTOP_SERVER_URL)
        val apiClient =
            LimenApiClient(
                httpClient = LimenHttpClientFactory.create(mockEngine(dispatcher, handler)),
                endpointStore = endpointStore,
                sessionStore = sessionStore,
            )
        val authRepository =
            AuthRepository(
                apiClient = apiClient,
                sessionStore = sessionStore,
                backgroundExecutor = BackgroundExecutor(dispatcher),
            )
        val store = ViewModelStore().also { managedStores += it }
        val factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(
                    modelClass: KClass<T>,
                    extras: CreationExtras,
                ): T = ShopLoginViewModel(
                    authRepository = authRepository,
                    endpointStore = endpointStore,
                    initialSessionExpired = initialSessionExpired,
                ) as T
            }
        val viewModel = ViewModelProvider.create(store, factory)[ShopLoginViewModel::class]
        return ShopLoginFixture(viewModel, authRepository, sessionStore, endpointStore)
    }

    @Test
    fun sellerLoginSucceedsAndAuthenticates() = runTest {
        val fixture =
            createFixture {
                respond(
                    content =
                    Json.encodeToString(
                        LoginResponse(
                            token = "seller-jwt-1",
                            userId = "u-seller-1",
                            displayName = "Campus Canteen Owner",
                            roles = setOf(UserRole.SELLER),
                        ),
                    ),
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders,
                )
            }

        fixture.viewModel.onUiEvent(ShopLoginUiEvent.EmailChanged("shop1@limen.demo"))
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.PasswordChanged("demo-pass"))
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.Submit)
        advanceUntilIdle()

        assertTrue(fixture.viewModel.uiState.value.isAuthenticated)
        assertFalse(fixture.viewModel.uiState.value.isLoading)
        assertFalse(fixture.viewModel.uiState.value.showWakingUpMessage)
        assertNull(fixture.viewModel.uiState.value.error)
        assertEquals("", fixture.viewModel.uiState.value.password)
        assertEquals("u-seller-1", fixture.sessionStore.session.value?.userId)
    }

    @Test
    fun buyerOnlyLoginIsRejectedSignedOutAndShowsSellerRequiredMessage() = runTest {
        val fixture =
            createFixture {
                respond(
                    content =
                    Json.encodeToString(
                        LoginResponse(
                            token = "buyer-jwt-1",
                            userId = "u-buyer-1",
                            displayName = "Buyer One",
                            roles = setOf(UserRole.BUYER),
                        ),
                    ),
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders,
                )
            }

        fixture.viewModel.onUiEvent(ShopLoginUiEvent.EmailChanged("buyer1@limen.demo"))
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.PasswordChanged("demo-pass"))
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.Submit)
        advanceUntilIdle()

        assertFalse(fixture.viewModel.uiState.value.isAuthenticated)
        assertFalse(fixture.viewModel.uiState.value.isLoading)
        assertEquals(ShopLoginError.SellerRoleRequired, fixture.viewModel.uiState.value.error)
        assertNull(fixture.sessionStore.session.value)
    }

    @Test
    fun loginFailureShowsServerErrorMessage() = runTest {
        val fixture =
            createFixture {
                respond(
                    content = Json.encodeToString(ErrorResponse("INVALID_CREDENTIALS", "Invalid email or password")),
                    status = HttpStatusCode.Unauthorized,
                    headers = jsonHeaders,
                )
            }

        fixture.viewModel.onUiEvent(ShopLoginUiEvent.EmailChanged("shop1@limen.demo"))
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.PasswordChanged("wrong"))
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.Submit)
        advanceUntilIdle()

        assertFalse(fixture.viewModel.uiState.value.isAuthenticated)
        assertEquals(ShopLoginError.ServerMessage("Invalid email or password"), fixture.viewModel.uiState.value.error)
        assertNull(fixture.sessionStore.session.value)
    }

    @Test
    fun invalidServerUrlIsRejectedWithoutCallingServer() = runTest {
        var networkCalls = 0
        val fixture =
            createFixture {
                networkCalls += 1
                respond("{}", HttpStatusCode.OK, jsonHeaders)
            }

        fixture.viewModel.onUiEvent(ShopLoginUiEvent.ServerUrlChanged("http://localhost:8080/"))
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.EmailChanged("shop1@limen.demo"))
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.PasswordChanged("demo-pass"))
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.Submit)
        advanceUntilIdle()

        assertNotNull(fixture.viewModel.uiState.value.serverUrlError)
        assertTrue(fixture.viewModel.uiState.value.isServerSectionExpanded)
        assertEquals(DEFAULT_DESKTOP_SERVER_URL, fixture.endpointStore.currentBaseUrl())
        assertEquals(0, networkCalls)
    }

    @Test
    fun sessionExpiredInitialFlagAndLiveEventShowSessionExpiredError() = runTest {
        val initialFixture =
            createFixture(initialSessionExpired = true) {
                respond("{}", HttpStatusCode.OK, jsonHeaders)
            }
        assertEquals(ShopLoginError.SessionExpired, initialFixture.viewModel.uiState.value.error)

        val liveFixture =
            createFixture {
                respond(
                    content = Json.encodeToString(ErrorResponse("UNAUTHORIZED", "Token expired")),
                    status = HttpStatusCode.Unauthorized,
                    headers = jsonHeaders,
                )
            }
        liveFixture.sessionStore.signIn("expired-jwt", "u-seller-1", "Owner", setOf(UserRole.SELLER))
        advanceUntilIdle()

        val meResult = liveFixture.authRepository.me()
        assertTrue(meResult.isFailure)
        advanceUntilIdle()

        assertNull(liveFixture.sessionStore.session.value)
        assertFalse(liveFixture.viewModel.uiState.value.isAuthenticated)
        assertEquals(ShopLoginError.SessionExpired, liveFixture.viewModel.uiState.value.error)
    }

    @Test
    fun wakingUpMessageAppearsAtSixSecondsClearsOnFailureAndRestartsFreshOnSecondAttempt() = runTest {
        val firstGate = CompletableDeferred<Unit>()
        val secondGate = CompletableDeferred<Unit>()
        var attempt = 0

        val fixture =
            createFixture {
                attempt += 1
                if (attempt == 1) {
                    firstGate.await()
                    respond(
                        content = Json.encodeToString(ErrorResponse("INVALID_CREDENTIALS", "Invalid email or password")),
                        status = HttpStatusCode.Unauthorized,
                        headers = jsonHeaders,
                    )
                } else {
                    secondGate.await()
                    respond(
                        content =
                        Json.encodeToString(
                            LoginResponse(
                                token = "seller-jwt-2",
                                userId = "u-seller-1",
                                displayName = "Campus Canteen",
                                roles = setOf(UserRole.SELLER),
                            ),
                        ),
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders,
                    )
                }
            }

        fixture.viewModel.onUiEvent(ShopLoginUiEvent.EmailChanged("shop1@limen.demo"))
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.PasswordChanged("demo-pass"))

        // Attempt 1: hidden before 6 s, visible at 6 s, cleared on failure
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.Submit)
        runCurrent()
        assertTrue(fixture.viewModel.uiState.value.isLoading)
        assertFalse(fixture.viewModel.uiState.value.showWakingUpMessage)

        advanceTimeBy(ShopLoginViewModel.WAKING_UP_DELAY_MILLIS - 1L)
        runCurrent()
        assertFalse(fixture.viewModel.uiState.value.showWakingUpMessage)

        advanceTimeBy(1L)
        runCurrent()
        assertTrue(fixture.viewModel.uiState.value.showWakingUpMessage)

        firstGate.complete(Unit)
        runCurrent()
        assertFalse(fixture.viewModel.uiState.value.isLoading)
        assertFalse(fixture.viewModel.uiState.value.showWakingUpMessage)

        // Attempt 2: starts a fresh 6 s timer and clears on success
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.Submit)
        runCurrent()
        assertTrue(fixture.viewModel.uiState.value.isLoading)
        assertFalse(fixture.viewModel.uiState.value.showWakingUpMessage)

        advanceTimeBy(ShopLoginViewModel.WAKING_UP_DELAY_MILLIS - 1L)
        runCurrent()
        assertFalse(fixture.viewModel.uiState.value.showWakingUpMessage)

        advanceTimeBy(1L)
        runCurrent()
        assertTrue(fixture.viewModel.uiState.value.showWakingUpMessage)

        secondGate.complete(Unit)
        runCurrent()
        assertTrue(fixture.viewModel.uiState.value.isAuthenticated)
        assertFalse(fixture.viewModel.uiState.value.isLoading)
        assertFalse(fixture.viewModel.uiState.value.showWakingUpMessage)
    }

    @Test
    fun wakingUpMessageNeverAppearsWhenSignInFinishesBeforeSixSeconds() = runTest {
        val gate = CompletableDeferred<Unit>()
        val fixture =
            createFixture {
                gate.await()
                respond(
                    content =
                    Json.encodeToString(
                        LoginResponse(
                            token = "seller-jwt-fast",
                            userId = "u-seller-1",
                            displayName = "Campus Canteen",
                            roles = setOf(UserRole.SELLER),
                        ),
                    ),
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders,
                )
            }

        fixture.viewModel.onUiEvent(ShopLoginUiEvent.EmailChanged("shop1@limen.demo"))
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.PasswordChanged("demo-pass"))
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.Submit)
        runCurrent()

        advanceTimeBy(2_000L)
        gate.complete(Unit)
        runCurrent()
        assertTrue(fixture.viewModel.uiState.value.isAuthenticated)
        assertFalse(fixture.viewModel.uiState.value.showWakingUpMessage)

        // Timer was cancelled; advancing past 6 s must not flip the flag
        advanceTimeBy(ShopLoginViewModel.WAKING_UP_DELAY_MILLIS * 2)
        runCurrent()
        assertFalse(fixture.viewModel.uiState.value.showWakingUpMessage)
    }

    @Test
    fun networkErrorWithHttpsUrlUsesHostedErrorClearsWakingUpAndOmitsCredentials() = runTest {
        val gate = CompletableDeferred<Unit>()
        val secretPassword = "shop-secret-https-pass"
        val hostedUrl = "https://limen-server.onrender.com"
        val fixture =
            createFixture {
                gate.await()
                throw IOException("Request timed out")
            }

        fixture.viewModel.onUiEvent(ShopLoginUiEvent.ServerUrlChanged(hostedUrl))
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.EmailChanged("shop1@limen.demo"))
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.PasswordChanged(secretPassword))
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.Submit)
        runCurrent()

        advanceTimeBy(ShopLoginViewModel.WAKING_UP_DELAY_MILLIS)
        runCurrent()
        assertTrue(fixture.viewModel.uiState.value.showWakingUpMessage)

        gate.complete(Unit)
        runCurrent()

        val state = fixture.viewModel.uiState.value
        assertFalse(state.isAuthenticated)
        assertFalse(state.isLoading)
        assertFalse(state.showWakingUpMessage)

        val networkError = assertIs<ShopLoginError.NetworkUnreachable>(state.error)
        assertEquals(hostedUrl, networkError.serverUrl)
        assertTrue(networkError.hosted)
        assertFalse(networkError.toString().contains("shop1@limen.demo"))
        assertFalse(networkError.toString().contains(secretPassword))
        assertTrue(TestCapturingLogger.messages.none { it.contains(secretPassword) })
    }

    @Test
    fun networkErrorWithHttpUrlUsesLocalErrorWithUrlAndOmitsCredentials() = runTest {
        val secretPassword = "shop-secret-local-pass"
        val localUrl = "http://localhost:9"
        val fixture =
            createFixture {
                throw IOException("Connection refused")
            }

        fixture.viewModel.onUiEvent(ShopLoginUiEvent.ServerUrlChanged(localUrl))
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.EmailChanged("shop1@limen.demo"))
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.PasswordChanged(secretPassword))
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.Submit)
        advanceUntilIdle()

        val state = fixture.viewModel.uiState.value
        assertFalse(state.isAuthenticated)
        assertFalse(state.isLoading)
        assertFalse(state.showWakingUpMessage)
        assertTrue(state.isServerSectionExpanded)

        val networkError = assertIs<ShopLoginError.NetworkUnreachable>(state.error)
        assertEquals(localUrl, networkError.serverUrl)
        assertFalse(networkError.hosted)
        assertFalse(networkError.toString().contains("shop1@limen.demo"))
        assertFalse(networkError.toString().contains(secretPassword))
        assertTrue(TestCapturingLogger.messages.none { it.contains(secretPassword) })
    }

    @Test
    fun nonNetworkServerErrorOnHttpsUrlRemainsUnchanged() = runTest {
        val fixture =
            createFixture {
                respond(
                    content = Json.encodeToString(ErrorResponse("INVALID_CREDENTIALS", "Invalid email or password")),
                    status = HttpStatusCode.Unauthorized,
                    headers = jsonHeaders,
                )
            }

        fixture.viewModel.onUiEvent(ShopLoginUiEvent.ServerUrlChanged("https://limen-server.onrender.com"))
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.EmailChanged("shop1@limen.demo"))
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.PasswordChanged("wrong"))
        fixture.viewModel.onUiEvent(ShopLoginUiEvent.Submit)
        advanceUntilIdle()

        val state = fixture.viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.showWakingUpMessage)
        assertEquals(ShopLoginError.ServerMessage("Invalid email or password"), state.error)
    }
}
