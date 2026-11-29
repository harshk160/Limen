package io.github.harshk160.limen.presentation.screens.shoplogin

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
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ShopLoginViewModelTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    @BeforeTest
    fun setUp() {
        TestCapturingLogger.ensureStarted()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun mockEngine(
        dispatcher: CoroutineDispatcher,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): HttpClientEngine = MockEngine.create {
        this.dispatcher = dispatcher
        addHandler(handler)
    }

    private fun TestScope.createFixture(
        initialSessionExpired: Boolean = false,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): Triple<ShopLoginViewModel, SessionStore, ServerEndpointStore> {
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
        val viewModel =
            ShopLoginViewModel(
                authRepository = authRepository,
                endpointStore = endpointStore,
                initialSessionExpired = initialSessionExpired,
            )
        return Triple(viewModel, sessionStore, endpointStore)
    }

    @Test
    fun sellerLoginSucceedsAndAuthenticates() = runTest {
        val (vm, sessionStore, _) =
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

        vm.onUiEvent(ShopLoginUiEvent.EmailChanged("shop1@limen.demo"))
        vm.onUiEvent(ShopLoginUiEvent.PasswordChanged("demo-pass"))
        vm.onUiEvent(ShopLoginUiEvent.Submit)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isAuthenticated)
        assertFalse(vm.uiState.value.isLoading)
        assertNull(vm.uiState.value.error)
        assertEquals("", vm.uiState.value.password)
        assertEquals("u-seller-1", sessionStore.session.value?.userId)
    }

    @Test
    fun buyerOnlyLoginIsRejectedSignedOutAndShowsSellerRequiredMessage() = runTest {
        val (vm, sessionStore, _) =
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

        vm.onUiEvent(ShopLoginUiEvent.EmailChanged("buyer1@limen.demo"))
        vm.onUiEvent(ShopLoginUiEvent.PasswordChanged("demo-pass"))
        vm.onUiEvent(ShopLoginUiEvent.Submit)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isAuthenticated)
        assertFalse(vm.uiState.value.isLoading)
        assertEquals(ShopLoginError.SellerRoleRequired, vm.uiState.value.error)
        assertNull(sessionStore.session.value)
    }

    @Test
    fun loginFailureShowsServerErrorMessage() = runTest {
        val (vm, sessionStore, _) =
            createFixture {
                respond(
                    content = Json.encodeToString(ErrorResponse("INVALID_CREDENTIALS", "Invalid email or password")),
                    status = HttpStatusCode.Unauthorized,
                    headers = jsonHeaders,
                )
            }

        vm.onUiEvent(ShopLoginUiEvent.EmailChanged("shop1@limen.demo"))
        vm.onUiEvent(ShopLoginUiEvent.PasswordChanged("wrong"))
        vm.onUiEvent(ShopLoginUiEvent.Submit)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isAuthenticated)
        assertEquals(ShopLoginError.ServerMessage("Invalid email or password"), vm.uiState.value.error)
        assertNull(sessionStore.session.value)
    }

    @Test
    fun invalidServerUrlIsRejectedWithoutCallingServer() = runTest {
        var networkCalls = 0
        val (vm, _, endpointStore) =
            createFixture {
                networkCalls += 1
                respond("{}", HttpStatusCode.OK, jsonHeaders)
            }

        vm.onUiEvent(ShopLoginUiEvent.ServerUrlChanged("http://localhost:8080/"))
        vm.onUiEvent(ShopLoginUiEvent.EmailChanged("shop1@limen.demo"))
        vm.onUiEvent(ShopLoginUiEvent.PasswordChanged("demo-pass"))
        vm.onUiEvent(ShopLoginUiEvent.Submit)
        advanceUntilIdle()

        assertNotNull(vm.uiState.value.serverUrlError)
        assertTrue(vm.uiState.value.isServerSectionExpanded)
        assertEquals(DEFAULT_DESKTOP_SERVER_URL, endpointStore.currentBaseUrl())
        assertEquals(0, networkCalls)
    }

    @Test
    fun sessionExpiredInitialFlagAndLiveEventShowSessionExpiredError() = runTest {
        val (initialVm, _, _) =
            createFixture(initialSessionExpired = true) {
                respond("{}", HttpStatusCode.OK, jsonHeaders)
            }
        assertEquals(ShopLoginError.SessionExpired, initialVm.uiState.value.error)

        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val sessionStore = SessionStore()
        sessionStore.signIn("expired-jwt", "u-seller-1", "Owner", setOf(UserRole.SELLER))
        val endpointStore = ServerEndpointStore(DEFAULT_DESKTOP_SERVER_URL)
        val apiClient =
            LimenApiClient(
                httpClient =
                LimenHttpClientFactory.create(
                    mockEngine(dispatcher) {
                        respond(
                            content = Json.encodeToString(ErrorResponse("UNAUTHORIZED", "Token expired")),
                            status = HttpStatusCode.Unauthorized,
                            headers = jsonHeaders,
                        )
                    },
                ),
                endpointStore = endpointStore,
                sessionStore = sessionStore,
            )
        val authRepository = AuthRepository(apiClient, sessionStore, BackgroundExecutor(dispatcher))
        val liveVm = ShopLoginViewModel(authRepository, endpointStore)
        advanceUntilIdle()

        val meResult = authRepository.me()
        assertTrue(meResult.isFailure)
        advanceUntilIdle()

        assertNull(sessionStore.session.value)
        assertFalse(liveVm.uiState.value.isAuthenticated)
        assertEquals(ShopLoginError.SessionExpired, liveVm.uiState.value.error)
    }
}
