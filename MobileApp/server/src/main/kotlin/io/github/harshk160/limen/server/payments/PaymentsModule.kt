package io.github.harshk160.limen.server.payments

import io.github.harshk160.limen.server.ServerClock
import io.github.harshk160.limen.server.ServerConfig
import io.github.harshk160.limen.server.orders.api.OrderService
import io.github.harshk160.limen.server.payments.api.PaymentService
import io.github.harshk160.limen.server.payments.internal.InMemoryPaymentStore
import io.ktor.server.application.Application
import io.ktor.server.routing.routing

fun createPaymentService(
    orderService: OrderService,
    config: ServerConfig,
    clock: ServerClock,
): PaymentService {
    val store =
        InMemoryPaymentStore(
            orderService = orderService,
            config = config,
            clock = clock,
        )
    orderService.addListener(store)
    return store
}

fun Application.paymentsModule() {
    routing {
        // Payment routes will be wired in Phase 5.
    }
}
