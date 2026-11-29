package io.github.harshk160.limen.server.orders

import io.github.harshk160.limen.core.domain.TimeoutPolicy
import io.github.harshk160.limen.server.ServerClock
import io.github.harshk160.limen.server.auth.JWT_AUTH_NAME
import io.github.harshk160.limen.server.orders.api.OrderService
import io.github.harshk160.limen.server.orders.internal.InMemoryOrderStore
import io.github.harshk160.limen.server.shops.api.ShopService
import io.github.harshk160.limen.server.users.api.UserService
import io.ktor.server.application.Application
import io.ktor.server.auth.authenticate
import io.ktor.server.routing.routing

fun createOrderService(
    shopService: ShopService,
    userService: UserService,
    clock: ServerClock,
    timeoutPolicy: TimeoutPolicy,
): OrderService = InMemoryOrderStore(
    shopService = shopService,
    userService = userService,
    clock = clock,
    timeoutPolicy = timeoutPolicy,
)

fun Application.ordersModule(
    orderService: OrderService,
    shopService: ShopService,
) {
    routing {
        authenticate(JWT_AUTH_NAME) {
            buyerOrderRoutes(orderService)
            shopOrderRoutes(orderService, shopService)
        }
    }
}
