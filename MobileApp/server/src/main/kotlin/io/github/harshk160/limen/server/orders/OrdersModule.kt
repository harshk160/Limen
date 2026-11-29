package io.github.harshk160.limen.server.orders

import io.github.harshk160.limen.core.domain.TimeoutPolicy
import io.github.harshk160.limen.server.ServerClock
import io.github.harshk160.limen.server.auth.JWT_AUTH_NAME
import io.github.harshk160.limen.server.orders.api.OrderService
import io.github.harshk160.limen.server.orders.internal.InMemoryOrderStore
import io.github.harshk160.limen.server.shops.api.ShopService
import io.github.harshk160.limen.server.users.api.UserService
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopping
import io.ktor.server.auth.authenticate
import io.ktor.server.routing.routing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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
    expiryJobIntervalMillis: Long = 0L,
): Job? {
    routing {
        authenticate(JWT_AUTH_NAME) {
            buyerOrderRoutes(orderService)
            shopOrderRoutes(orderService, shopService)
        }
    }
    return startOrderExpiryJob(orderService, expiryJobIntervalMillis)
}

internal fun Application.startOrderExpiryJob(
    orderService: OrderService,
    intervalMillis: Long,
): Job? {
    if (intervalMillis <= 0L) return null
    val logger = environment.log
    val job =
        launch {
            while (isActive) {
                delay(intervalMillis)
                try {
                    val expired = orderService.expireDue()
                    if (expired > 0) {
                        logger.info("Background expiry job expired {} order(s)", expired)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    logger.error("Background expiry job iteration failed", e)
                }
            }
        }
    monitor.subscribe(ApplicationStopping) {
        job.cancel()
    }
    return job
}
