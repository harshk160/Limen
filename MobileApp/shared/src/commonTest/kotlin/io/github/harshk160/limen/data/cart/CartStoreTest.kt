package io.github.harshk160.limen.data.cart

import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.core.money.OrderLine
import io.github.harshk160.limen.core.money.calculateOrderAmounts
import io.github.harshk160.limen.data.BackgroundExecutor
import io.github.harshk160.limen.data.repository.AuthRepository
import io.github.harshk160.limen.data.source.remote.DEFAULT_ANDROID_SERVER_URL
import io.github.harshk160.limen.data.source.remote.LimenApiClient
import io.github.harshk160.limen.data.source.remote.LimenHttpClientFactory
import io.github.harshk160.limen.data.source.remote.ServerEndpointStore
import io.github.harshk160.limen.data.source.remote.SessionStore
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CartStoreTest {
    private fun menuItem(
        id: String,
        shopId: String = "shop-1",
        name: String = "Masala Dosa",
        pricePaise: Long = 8_000L,
    ): MenuItemDto = MenuItemDto(
        id = id,
        shopId = shopId,
        name = name,
        price = Money(pricePaise),
        imageUrl = null,
        available = true,
    )

    @Test
    fun addIncrementDecrementToRemoveAndEmptyResetsShop() {
        val store = CartStore()
        val dosa = menuItem("shop-1-item-2", "shop-1", "Masala Dosa", 8_000L)

        assertTrue(store.cart.value.isEmpty)
        assertNull(store.cart.value.shopId)
        assertNull(store.cart.value.amounts)

        assertEquals(CartAddResult.Added, store.addItem("shop-1", "Campus Canteen", dosa))
        assertEquals("shop-1", store.cart.value.shopId)
        assertEquals("Campus Canteen", store.cart.value.shopName)
        assertEquals(1, store.cart.value.quantityOf(dosa.id))

        store.increment(dosa.id)
        assertEquals(2, store.cart.value.quantityOf(dosa.id))
        assertEquals(2, store.cart.value.itemCount)

        store.decrement(dosa.id)
        assertEquals(1, store.cart.value.quantityOf(dosa.id))

        // Decrementing below 1 removes the line and resets shopId/shopName
        store.decrement(dosa.id)
        assertTrue(store.cart.value.isEmpty)
        assertNull(store.cart.value.shopId)
        assertNull(store.cart.value.shopName)
        assertNull(store.cart.value.amounts)
    }

    @Test
    fun crossShopAddIsRefusedWithoutChangingCartAndReplaceWorks() {
        val store = CartStore()
        val dosa = menuItem("shop-1-item-2", "shop-1", "Masala Dosa", 8_000L)
        val chai = menuItem("shop-2-item-1", "shop-2", "Masala Chai", 2_000L)

        assertEquals(CartAddResult.Added, store.addItem("shop-1", "Campus Canteen", dosa))

        val crossShopResult = store.addItem("shop-2", "Chai Point", chai)
        assertEquals(
            CartAddResult.DifferentShop(currentShopId = "shop-1", currentShopName = "Campus Canteen"),
            crossShopResult,
        )
        // Cart remains untouched
        assertEquals("shop-1", store.cart.value.shopId)
        assertEquals(listOf(dosa.id), store.cart.value.lines.map { it.menuItemId })

        // Explicit replace clears and adds the new shop's item
        assertEquals(CartAddResult.Added, store.replaceCartAndAddItem("shop-2", "Chai Point", chai))
        assertEquals("shop-2", store.cart.value.shopId)
        assertEquals("Chai Point", store.cart.value.shopName)
        assertEquals(listOf(chai.id), store.cart.value.lines.map { it.menuItemId })
        assertEquals(1, store.cart.value.itemCount)
    }

    @Test
    fun quantityIsCappedAtNinetyNine() {
        val store = CartStore()
        val dosa = menuItem("shop-1-item-2", "shop-1", "Masala Dosa", 8_000L)

        assertEquals(CartAddResult.Added, store.addItem("shop-1", "Campus Canteen", dosa))
        repeat(98) {
            store.increment(dosa.id)
        }
        assertEquals(99, store.cart.value.quantityOf(dosa.id))

        // Increment past 99 is ignored
        store.increment(dosa.id)
        assertEquals(99, store.cart.value.quantityOf(dosa.id))

        // addItem past 99 returns MaxQuantityReached and keeps 99
        assertEquals(CartAddResult.MaxQuantityReached, store.addItem("shop-1", "Campus Canteen", dosa))
        assertEquals(99, store.cart.value.quantityOf(dosa.id))
    }

    @Test
    fun distinctLinesAreCappedAtTwenty() {
        val store = CartStore()
        for (i in 1..20) {
            val item = menuItem("shop-1-item-$i", "shop-1", "Item $i", 1_000L)
            assertEquals(CartAddResult.Added, store.addItem("shop-1", "Campus Canteen", item))
        }
        assertEquals(20, store.cart.value.lines.size)

        val twentyFirst = menuItem("shop-1-item-21", "shop-1", "Item 21", 1_000L)
        assertEquals(
            CartAddResult.MaxDistinctLinesReached,
            store.addItem("shop-1", "Campus Canteen", twentyFirst),
        )
        assertEquals(20, store.cart.value.lines.size)
    }

    @Test
    fun derivedItemCountAndAmountsMatchCalculateOrderAmounts() {
        val store = CartStore()
        val dosa = menuItem("shop-1-item-2", "shop-1", "Masala Dosa", 8_000L)

        store.addItem("shop-1", "Campus Canteen", dosa)
        store.addItem("shop-1", "Campus Canteen", dosa)

        val cart = store.cart.value
        assertEquals(2, cart.itemCount)

        val expected = calculateOrderAmounts(listOf(OrderLine(dosa.id, dosa.name, dosa.price, 2)))
        assertEquals(expected, cart.amounts)
        assertEquals(Money(16_000L), cart.amounts?.subtotal)
        assertEquals(Money(800L), cart.amounts?.platformCommission)
        assertEquals(Money(16_800L), cart.amounts?.customerPays)
        assertEquals(Money(16_000L), cart.amounts?.shopPayable)
    }

    @Test
    fun clearAndSignOutEmptyTheCart() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val sessionStore = SessionStore().apply {
            signIn("buyer-jwt", "u-buyer-1", "Buyer One", setOf(UserRole.BUYER))
        }
        val endpointStore = ServerEndpointStore(DEFAULT_ANDROID_SERVER_URL)
        val engine = MockEngine.create {
            this.dispatcher = dispatcher
            addHandler { respond("{}", HttpStatusCode.OK) }
        }
        val apiClient = LimenApiClient(LimenHttpClientFactory.create(engine), endpointStore, sessionStore)
        val authRepo = AuthRepository(apiClient, sessionStore, BackgroundExecutor(dispatcher))

        val cartStore = CartStore(sessionFlow = authRepo.currentSession, scope = backgroundScope)
        runCurrent()

        val dosa = menuItem("shop-1-item-2", "shop-1", "Masala Dosa", 8_000L)
        cartStore.addItem("shop-1", "Campus Canteen", dosa)
        assertEquals(1, cartStore.cart.value.itemCount)

        // Direct clear works
        cartStore.clear()
        assertTrue(cartStore.cart.value.isEmpty)

        // Re-add then sign out via AuthRepository -> CartStore clears automatically
        cartStore.addItem("shop-1", "Campus Canteen", dosa)
        assertEquals(1, cartStore.cart.value.itemCount)

        authRepo.logout()
        runCurrent()

        assertTrue(cartStore.cart.value.isEmpty)
        assertNull(cartStore.cart.value.shopId)
        assertNull(cartStore.cart.value.shopName)
    }
}
