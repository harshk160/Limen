package io.github.harshk160.limen.presentation.screens.cart

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.CreationExtras
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.data.cart.CartStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.reflect.KClass
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CartViewModelTest {
    private val managedStores = mutableListOf<ViewModelStore>()

    @AfterTest
    fun tearDown() {
        managedStores.forEach { it.clear() }
        managedStores.clear()
        Dispatchers.resetMain()
    }

    private inline fun TestScope.withViewModel(
        cartStore: CartStore,
        block: (CartViewModel) -> Unit,
    ) {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore().also { managedStores += it }
        val factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(
                    modelClass: KClass<T>,
                    extras: CreationExtras,
                ): T = CartViewModel(cartStore = cartStore) as T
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
            assertEquals("", vm.uiState.value.shopName)
            assertTrue(vm.uiState.value.lines.isEmpty())
            assertNull(vm.uiState.value.amounts)
        }
    }

    @Test
    fun nonEmptyCartExposesExpectedTotalsAndSupportsStepperAndRemove() = runTest {
        val cartStore = CartStore()
        val dosa = MenuItemDto("shop-1-item-2", "shop-1", "Masala Dosa", Money(8_000L), null, true)
        val sandwich = MenuItemDto("shop-1-item-1", "shop-1", "Veg Sandwich", Money(6_000L), null, true)

        cartStore.addItem("shop-1", "Campus Canteen", dosa)
        cartStore.addItem("shop-1", "Campus Canteen", dosa)
        cartStore.addItem("shop-1", "Campus Canteen", sandwich)

        withViewModel(cartStore) { vm ->
            advanceUntilIdle()

            assertFalse(vm.uiState.value.isEmpty)
            assertEquals("Campus Canteen", vm.uiState.value.shopName)
            assertEquals(2, vm.uiState.value.lines.size)

            val amounts = assertNotNull(vm.uiState.value.amounts)
            assertEquals(Money(22_000L), amounts.subtotal)
            assertEquals(Money(1_100L), amounts.platformCommission)
            assertEquals(Money(23_100L), amounts.customerPays)
            assertEquals("₹231.00", amounts.customerPays.format())

            // Decrement sandwich (qty 1 -> removed)
            vm.onUiEvent(CartUiEvent.Decrement(sandwich.id))
            advanceUntilIdle()
            assertEquals(1, vm.uiState.value.lines.size)
            assertEquals(Money(16_800L), vm.uiState.value.amounts?.customerPays)

            // Increment dosa (qty 2 -> 3)
            vm.onUiEvent(CartUiEvent.Increment(dosa.id))
            advanceUntilIdle()
            assertEquals(3, vm.uiState.value.lines.first().quantity)

            // Remove remaining line -> empty state
            vm.onUiEvent(CartUiEvent.RemoveLine(dosa.id))
            advanceUntilIdle()
            assertTrue(vm.uiState.value.isEmpty)
            assertNull(vm.uiState.value.amounts)
        }
    }
}
