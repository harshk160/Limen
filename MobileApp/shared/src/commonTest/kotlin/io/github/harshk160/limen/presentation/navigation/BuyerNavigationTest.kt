package io.github.harshk160.limen.presentation.navigation

import kotlin.test.Test
import kotlin.test.assertEquals

class BuyerNavigationTest {
    @Test
    fun placingOrderReplacesCartAndShopDetailWithShopListAndOrderStatus() {
        val backStack =
            mutableListOf<ScreenRoute>(
                ShopListScreenRoute,
                ShopDetailScreenRoute("shop-1"),
                CartScreenRoute,
            )

        navigateToOrderStatusReplacingCart(backStack, orderId = "ord-abc123")

        assertEquals(
            listOf<ScreenRoute>(
                ShopListScreenRoute,
                OrderStatusScreenRoute("ord-abc123"),
            ),
            backStack,
        )
    }
}
