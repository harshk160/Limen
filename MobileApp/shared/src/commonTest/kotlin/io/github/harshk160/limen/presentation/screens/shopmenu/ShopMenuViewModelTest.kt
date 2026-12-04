package io.github.harshk160.limen.presentation.screens.shopmenu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.CreationExtras
import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.dto.ShopDto
import io.github.harshk160.limen.core.menu.MENU_MAX_ITEMS_PER_SHOP
import io.github.harshk160.limen.core.menu.MENU_NAME_MAX_LENGTH
import io.github.harshk160.limen.core.menu.MenuValidationError
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.data.BackgroundExecutor
import io.github.harshk160.limen.data.repository.ShopRepository
import io.github.harshk160.limen.data.source.remote.DEFAULT_DESKTOP_SERVER_URL
import io.github.harshk160.limen.data.source.remote.LimenApiClient
import io.github.harshk160.limen.data.source.remote.LimenHttpClientFactory
import io.github.harshk160.limen.data.source.remote.ServerEndpointStore
import io.github.harshk160.limen.data.source.remote.SessionStore
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.content.TextContent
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
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlin.reflect.KClass
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ShopMenuViewModelTest {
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

    private val sampleItems =
        listOf(
            MenuItemDto("shop-1-item-1", "shop-1", "Masala Dosa", Money(8_000L), null, true),
            MenuItemDto("shop-1-item-2", "shop-1", "Filter Coffee", Money(8_050L), null, false),
        )

    @AfterTest
    fun tearDown() {
        managedStores.forEach { it.clear() }
        managedStores.clear()
        Dispatchers.resetMain()
    }

    private fun TestScope.createViewModel(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): ShopMenuViewModel {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val sessionStore = SessionStore().apply {
            signIn("seller-jwt", "u-seller-1", "Campus Canteen", setOf(UserRole.SELLER))
        }
        val endpointStore = ServerEndpointStore(DEFAULT_DESKTOP_SERVER_URL)
        val engine =
            MockEngine.create {
                this.dispatcher = dispatcher
                addHandler(handler)
            }
        val apiClient = LimenApiClient(LimenHttpClientFactory.create(engine), endpointStore, sessionStore)
        val repo = ShopRepository(apiClient, BackgroundExecutor(dispatcher))

        val store = ViewModelStore().also { managedStores += it }
        val factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(
                    modelClass: KClass<T>,
                    extras: CreationExtras,
                ): T = ShopMenuViewModel(shopRepository = repo) as T
            }
        return ViewModelProvider.create(store, factory)[ShopMenuViewModel::class]
    }

    @Test
    fun loadMenuSuccessFailureRetryAndEmptyState() = runTest {
        var menuCalls = 0
        var shouldFail = true
        var currentMenu: List<MenuItemDto> = emptyList()

        val vm =
            createViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shops/shop-1/menu" -> {
                        menuCalls += 1
                        if (shouldFail) {
                            respond(
                                Json.encodeToString(ErrorResponse("SERVER_ERROR", "Temporary menu error")),
                                HttpStatusCode.InternalServerError,
                                jsonHeaders,
                            )
                        } else {
                            respond(Json.encodeToString(currentMenu), HttpStatusCode.OK, jsonHeaders)
                        }
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        vm.onUiEvent(ShopMenuUiEvent.EnsureLoaded)
        runCurrent()
        assertFalse(vm.uiState.value.hasLoaded)
        assertFalse(vm.uiState.value.isInitialLoading)
        assertEquals("Temporary menu error", vm.uiState.value.loadError)

        shouldFail = false
        vm.onUiEvent(ShopMenuUiEvent.RetryLoad)
        runCurrent()
        assertTrue(vm.uiState.value.hasLoaded)
        assertNull(vm.uiState.value.loadError)
        assertTrue(vm.uiState.value.items.isEmpty())

        currentMenu = sampleItems
        vm.onUiEvent(ShopMenuUiEvent.Refresh)
        runCurrent()
        assertEquals(sampleItems, vm.uiState.value.items)
        assertEquals(3, menuCalls)
    }

    @Test
    fun addValidItemSendsExactBarePaiseJsonAndAppendsReturnedItem() = runTest {
        val created = MenuItemDto("shop-1-item-3", "shop-1", "Test Samosa", Money(1_250L), null, true)
        var capturedBody: String? = null

        val vm =
            createViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shops/shop-1/menu" ->
                        respond(Json.encodeToString(sampleItems), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Post to "/shop/menu" -> {
                        capturedBody = (request.body as TextContent).text
                        respond(Json.encodeToString(created), HttpStatusCode.Created, jsonHeaders)
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        vm.onUiEvent(ShopMenuUiEvent.EnsureLoaded)
        runCurrent()

        vm.onUiEvent(ShopMenuUiEvent.OpenAddDialog)
        vm.onUiEvent(ShopMenuUiEvent.DialogNameChanged("  Test Samosa  "))
        vm.onUiEvent(ShopMenuUiEvent.DialogPriceChanged("12.5"))
        vm.onUiEvent(ShopMenuUiEvent.SaveDialog)
        runCurrent()

        assertEquals("""{"name":"Test Samosa","price":1250,"available":true}""", capturedBody)
        assertNull(vm.uiState.value.itemDialog)
        assertEquals(sampleItems + created, vm.uiState.value.items)
    }

    @Test
    fun invalidInputsSendNoRequestAndShowExpectedValidationErrors() = runTest {
        var mutationCalls = 0
        val vm =
            createViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shops/shop-1/menu" ->
                        respond(Json.encodeToString(sampleItems), HttpStatusCode.OK, jsonHeaders)

                    else -> {
                        mutationCalls += 1
                        error("No mutation call expected for invalid input")
                    }
                }
            }

        vm.onUiEvent(ShopMenuUiEvent.EnsureLoaded)
        runCurrent()
        vm.onUiEvent(ShopMenuUiEvent.OpenAddDialog)

        val cases =
            listOf(
                Triple("   ", "50", MenuFormValidationError.Core(MenuValidationError.NameBlank)),
                Triple(
                    "a".repeat(MENU_NAME_MAX_LENGTH + 1),
                    "50",
                    MenuFormValidationError.Core(MenuValidationError.NameTooLong),
                ),
                Triple(
                    "Masala\tDosa",
                    "50",
                    MenuFormValidationError.Core(MenuValidationError.NameHasControlCharacters),
                ),
                Triple("Samosa", "abc", MenuFormValidationError.InvalidPriceFormat),
                Triple("Samosa", "80.505", MenuFormValidationError.InvalidPriceFormat),
                Triple("Samosa", "0", MenuFormValidationError.Core(MenuValidationError.PriceOutOfRange)),
                Triple("Samosa", "1000.01", MenuFormValidationError.Core(MenuValidationError.PriceOutOfRange)),
            )

        for ((name, price, expectedError) in cases) {
            vm.onUiEvent(ShopMenuUiEvent.DialogNameChanged(name))
            vm.onUiEvent(ShopMenuUiEvent.DialogPriceChanged(price))
            val dialog = assertNotNull(vm.uiState.value.itemDialog)
            assertFalse(dialog.isSaveEnabled, "Save should be disabled for ($name, $price)")
            assertEquals(expectedError, dialog.visibleValidationError, "Wrong error for ($name, $price)")

            vm.onUiEvent(ShopMenuUiEvent.SaveDialog)
            runCurrent()
        }

        assertEquals(0, mutationCalls)
    }

    @Test
    fun boundaryInputsSixtyCharsAndMinMaxPricesAreAccepted() = runTest {
        val postedBodies = mutableListOf<String>()
        var nextId = 3
        val vm =
            createViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shops/shop-1/menu" ->
                        respond("[]", HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Post to "/shop/menu" -> {
                        val body = (request.body as TextContent).text
                        postedBodies += body
                        val id = "shop-1-item-${nextId++}"
                        respond(
                            Json.encodeToString(MenuItemDto(id, "shop-1", "Item $id", Money(100L), null, true)),
                            HttpStatusCode.Created,
                            jsonHeaders,
                        )
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        vm.onUiEvent(ShopMenuUiEvent.EnsureLoaded)
        runCurrent()

        val validCases =
            listOf(
                "x".repeat(MENU_NAME_MAX_LENGTH) to "1000",
                "Exact Max Decimal" to "1000.00",
                "Min Price Item" to "0.01",
            )

        for ((name, price) in validCases) {
            vm.onUiEvent(ShopMenuUiEvent.OpenAddDialog)
            vm.onUiEvent(ShopMenuUiEvent.DialogNameChanged(name))
            vm.onUiEvent(ShopMenuUiEvent.DialogPriceChanged(price))
            val dialog = assertNotNull(vm.uiState.value.itemDialog)
            assertTrue(dialog.isSaveEnabled, "Save should be enabled for ($name, $price)")
            assertNull(dialog.visibleValidationError)

            vm.onUiEvent(ShopMenuUiEvent.SaveDialog)
            runCurrent()
            assertNull(vm.uiState.value.itemDialog)
        }

        assertEquals(
            listOf(
                """{"name":"${"x".repeat(MENU_NAME_MAX_LENGTH)}","price":100000,"available":true}""",
                """{"name":"Exact Max Decimal","price":100000,"available":true}""",
                """{"name":"Min Price Item","price":1,"available":true}""",
            ),
            postedBodies,
        )
    }

    @Test
    fun editPrefillsPriceStringsAndUpdatesRowOnSuccess() = runTest {
        val updatedDosa = MenuItemDto("shop-1-item-1", "shop-1", "Ghee Dosa", Money(9_550L), null, false)
        var capturedPutBody: String? = null

        val vm =
            createViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shops/shop-1/menu" ->
                        respond(Json.encodeToString(sampleItems), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Put to "/shop/menu/shop-1-item-1" -> {
                        capturedPutBody = (request.body as TextContent).text
                        respond(Json.encodeToString(updatedDosa), HttpStatusCode.OK, jsonHeaders)
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        vm.onUiEvent(ShopMenuUiEvent.EnsureLoaded)
        runCurrent()

        vm.onUiEvent(ShopMenuUiEvent.OpenEditDialog("shop-1-item-2"))
        val coffeeDialog = assertNotNull(vm.uiState.value.itemDialog)
        assertEquals("Filter Coffee", coffeeDialog.name)
        assertEquals("80.50", coffeeDialog.priceText)
        assertFalse(coffeeDialog.available)
        vm.onUiEvent(ShopMenuUiEvent.DismissDialog)

        vm.onUiEvent(ShopMenuUiEvent.OpenEditDialog("shop-1-item-1"))
        val dosaDialog = assertNotNull(vm.uiState.value.itemDialog)
        assertEquals("Masala Dosa", dosaDialog.name)
        assertEquals("80", dosaDialog.priceText)
        assertTrue(dosaDialog.available)

        vm.onUiEvent(ShopMenuUiEvent.DialogNameChanged("Ghee Dosa"))
        vm.onUiEvent(ShopMenuUiEvent.DialogPriceChanged("95.5"))
        vm.onUiEvent(ShopMenuUiEvent.DialogAvailableChanged(false))
        vm.onUiEvent(ShopMenuUiEvent.SaveDialog)
        runCurrent()

        assertEquals("""{"name":"Ghee Dosa","price":9550,"available":false}""", capturedPutBody)
        assertNull(vm.uiState.value.itemDialog)
        assertEquals(listOf(updatedDosa, sampleItems[1]), vm.uiState.value.items)
    }

    @Test
    fun serverErrorsKeepDialogOpenAndNotFoundClosesDialogAndReloads() = runTest {
        var postAttempt = 0
        var menuFetchCount = 0
        val refreshedMenu = listOf(sampleItems[1])

        val vm =
            createViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shops/shop-1/menu" -> {
                        menuFetchCount += 1
                        val list = if (menuFetchCount == 1) sampleItems else refreshedMenu
                        respond(Json.encodeToString(list), HttpStatusCode.OK, jsonHeaders)
                    }

                    HttpMethod.Post to "/shop/menu" -> {
                        postAttempt += 1
                        when (postAttempt) {
                            1 ->
                                respond(
                                    Json.encodeToString(
                                        ErrorResponse("DUPLICATE_ITEM_NAME", "This shop already has an item with that name."),
                                    ),
                                    HttpStatusCode.Conflict,
                                    jsonHeaders,
                                )

                            else ->
                                respond(
                                    Json.encodeToString(
                                        ErrorResponse("MENU_LIMIT_REACHED", "A shop can have at most 50 menu items."),
                                    ),
                                    HttpStatusCode.Conflict,
                                    jsonHeaders,
                                )
                        }
                    }

                    HttpMethod.Put to "/shop/menu/shop-1-item-1" ->
                        respond(
                            Json.encodeToString(ErrorResponse("NOT_FOUND", "Menu item not found")),
                            HttpStatusCode.NotFound,
                            jsonHeaders,
                        )

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        vm.onUiEvent(ShopMenuUiEvent.EnsureLoaded)
        runCurrent()
        assertEquals(1, menuFetchCount)

        vm.onUiEvent(ShopMenuUiEvent.OpenAddDialog)
        vm.onUiEvent(ShopMenuUiEvent.DialogNameChanged("Masala Dosa"))
        vm.onUiEvent(ShopMenuUiEvent.DialogPriceChanged("80"))
        vm.onUiEvent(ShopMenuUiEvent.SaveDialog)
        runCurrent()
        assertEquals("This shop already has an item with that name.", vm.uiState.value.itemDialog?.serverError)
        assertFalse(vm.uiState.value.itemDialog!!.isSaving)

        vm.onUiEvent(ShopMenuUiEvent.DialogNameChanged("New Item"))
        vm.onUiEvent(ShopMenuUiEvent.SaveDialog)
        runCurrent()
        assertEquals("A shop can have at most 50 menu items.", vm.uiState.value.itemDialog?.serverError)
        vm.onUiEvent(ShopMenuUiEvent.DismissDialog)

        vm.onUiEvent(ShopMenuUiEvent.OpenEditDialog("shop-1-item-1"))
        vm.onUiEvent(ShopMenuUiEvent.DialogPriceChanged("85"))
        vm.onUiEvent(ShopMenuUiEvent.SaveDialog)
        runCurrent()
        assertNull(vm.uiState.value.itemDialog)
        assertEquals(ShopMenuMessage.ItemNoLongerExists, vm.uiState.value.actionMessage)
        assertEquals(2, menuFetchCount)
        assertEquals(refreshedMenu, vm.uiState.value.items)
    }

    @Test
    fun availabilityToggleSendsRequestUpdatesOnSuccessAndRevertsOnFailure() = runTest {
        var failNextPut = false
        val putBodies = mutableListOf<String>()

        val vm =
            createViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shops/shop-1/menu" ->
                        respond(Json.encodeToString(sampleItems), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Put to "/shop/menu/shop-1-item-1" -> {
                        putBodies += (request.body as TextContent).text
                        if (failNextPut) {
                            respond(
                                Json.encodeToString(ErrorResponse("SERVER_ERROR", "Could not save availability")),
                                HttpStatusCode.InternalServerError,
                                jsonHeaders,
                            )
                        } else {
                            respond(
                                Json.encodeToString(sampleItems[0].copy(available = false)),
                                HttpStatusCode.OK,
                                jsonHeaders,
                            )
                        }
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        vm.onUiEvent(ShopMenuUiEvent.EnsureLoaded)
        runCurrent()

        vm.onUiEvent(ShopMenuUiEvent.ToggleAvailability("shop-1-item-1", false))
        runCurrent()
        assertFalse(vm.uiState.value.items.first().available)
        assertEquals("""{"name":"Masala Dosa","price":8000,"available":false}""", putBodies.single())

        failNextPut = true
        vm.onUiEvent(ShopMenuUiEvent.ToggleAvailability("shop-1-item-1", true))
        runCurrent()
        assertFalse(vm.uiState.value.items.first().available)
        assertEquals(ShopMenuMessage.Text("Could not save availability"), vm.uiState.value.actionMessage)
    }

    @Test
    fun deleteRequiresConfirmationRemovesRowOnSuccessAndReloadsOnNotFound() = runTest {
        var deleteCalls = 0
        var menuFetchCount = 0

        val vm =
            createViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shops/shop-1/menu" -> {
                        menuFetchCount += 1
                        val list = if (menuFetchCount == 1) sampleItems else emptyList()
                        respond(Json.encodeToString(list), HttpStatusCode.OK, jsonHeaders)
                    }

                    HttpMethod.Delete to "/shop/menu/shop-1-item-1" -> {
                        deleteCalls += 1
                        respond("", HttpStatusCode.NoContent)
                    }

                    HttpMethod.Delete to "/shop/menu/shop-1-item-2" -> {
                        deleteCalls += 1
                        respond(
                            Json.encodeToString(ErrorResponse("NOT_FOUND", "Menu item not found")),
                            HttpStatusCode.NotFound,
                            jsonHeaders,
                        )
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        vm.onUiEvent(ShopMenuUiEvent.EnsureLoaded)
        runCurrent()

        vm.onUiEvent(ShopMenuUiEvent.RequestDelete("shop-1-item-1"))
        assertEquals("shop-1-item-1", vm.uiState.value.pendingDeleteItem?.id)
        vm.onUiEvent(ShopMenuUiEvent.DismissDelete)
        assertNull(vm.uiState.value.pendingDeleteItem)
        assertEquals(0, deleteCalls)

        vm.onUiEvent(ShopMenuUiEvent.RequestDelete("shop-1-item-1"))
        vm.onUiEvent(ShopMenuUiEvent.ConfirmDelete)
        runCurrent()
        assertEquals(1, deleteCalls)
        assertNull(vm.uiState.value.pendingDeleteItem)
        assertEquals(listOf(sampleItems[1]), vm.uiState.value.items)

        vm.onUiEvent(ShopMenuUiEvent.RequestDelete("shop-1-item-2"))
        vm.onUiEvent(ShopMenuUiEvent.ConfirmDelete)
        runCurrent()
        assertEquals(2, deleteCalls)
        assertEquals(2, menuFetchCount)
        assertEquals(ShopMenuMessage.ItemNoLongerExists, vm.uiState.value.actionMessage)
        assertTrue(vm.uiState.value.items.isEmpty())
    }

    @Test
    fun busyGuardsPreventDoubleSaveDoubleToggleAndDoubleDelete() = runTest {
        val addGate = CompletableDeferred<Unit>()
        val toggleGate = CompletableDeferred<Unit>()
        val deleteGate = CompletableDeferred<Unit>()
        var addCalls = 0
        var toggleCalls = 0
        var deleteCalls = 0
        val created = MenuItemDto("shop-1-item-3", "shop-1", "Idli", Money(4_000L), null, true)

        val vm =
            createViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shops/shop-1/menu" ->
                        respond(Json.encodeToString(sampleItems), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Post to "/shop/menu" -> {
                        addCalls += 1
                        addGate.await()
                        respond(Json.encodeToString(created), HttpStatusCode.Created, jsonHeaders)
                    }

                    HttpMethod.Put to "/shop/menu/shop-1-item-1" -> {
                        toggleCalls += 1
                        toggleGate.await()
                        respond(Json.encodeToString(sampleItems[0].copy(available = false)), HttpStatusCode.OK, jsonHeaders)
                    }

                    HttpMethod.Delete to "/shop/menu/shop-1-item-2" -> {
                        deleteCalls += 1
                        deleteGate.await()
                        respond("", HttpStatusCode.NoContent)
                    }

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        vm.onUiEvent(ShopMenuUiEvent.EnsureLoaded)
        runCurrent()

        vm.onUiEvent(ShopMenuUiEvent.OpenAddDialog)
        vm.onUiEvent(ShopMenuUiEvent.DialogNameChanged("Idli"))
        vm.onUiEvent(ShopMenuUiEvent.DialogPriceChanged("40"))
        vm.onUiEvent(ShopMenuUiEvent.SaveDialog)
        vm.onUiEvent(ShopMenuUiEvent.SaveDialog)
        runCurrent()
        assertEquals(1, addCalls)
        addGate.complete(Unit)
        runCurrent()
        assertNull(vm.uiState.value.itemDialog)

        vm.onUiEvent(ShopMenuUiEvent.ToggleAvailability("shop-1-item-1", false))
        vm.onUiEvent(ShopMenuUiEvent.ToggleAvailability("shop-1-item-1", true))
        runCurrent()
        assertEquals(1, toggleCalls)
        assertTrue("shop-1-item-1" in vm.uiState.value.busyItemIds)
        toggleGate.complete(Unit)
        runCurrent()
        assertFalse("shop-1-item-1" in vm.uiState.value.busyItemIds)

        vm.onUiEvent(ShopMenuUiEvent.RequestDelete("shop-1-item-2"))
        vm.onUiEvent(ShopMenuUiEvent.ConfirmDelete)
        vm.onUiEvent(ShopMenuUiEvent.ConfirmDelete)
        runCurrent()
        assertEquals(1, deleteCalls)
        deleteGate.complete(Unit)
        runCurrent()
        assertNull(vm.uiState.value.pendingDeleteItem)
    }

    @Test
    fun addItemIsDisabledWhenMenuHasFiftyItems() = runTest {
        val fiftyItems =
            (1..MENU_MAX_ITEMS_PER_SHOP).map { i ->
                MenuItemDto("shop-1-item-$i", "shop-1", "Item $i", Money(1_000L), null, true)
            }

        val vm =
            createViewModel { request ->
                when (request.method to request.url.encodedPath) {
                    HttpMethod.Get to "/me/shop" ->
                        respond(Json.encodeToString(defaultShop), HttpStatusCode.OK, jsonHeaders)

                    HttpMethod.Get to "/shops/shop-1/menu" ->
                        respond(Json.encodeToString(fiftyItems), HttpStatusCode.OK, jsonHeaders)

                    else -> error("Unexpected request: ${request.method} ${request.url.encodedPath}")
                }
            }

        vm.onUiEvent(ShopMenuUiEvent.EnsureLoaded)
        runCurrent()

        assertTrue(vm.uiState.value.isAtItemLimit)
        assertFalse(vm.uiState.value.isAddEnabled)
        vm.onUiEvent(ShopMenuUiEvent.OpenAddDialog)
        assertNull(vm.uiState.value.itemDialog)
    }
}
