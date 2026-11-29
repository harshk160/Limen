package io.github.harshk160.limen.server.orders

import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.TransitionActor
import io.github.harshk160.limen.core.dto.OrderItemRequest
import io.github.harshk160.limen.core.dto.PlaceOrderRequest
import io.github.harshk160.limen.server.AppContainer
import io.github.harshk160.limen.server.FakeClock
import io.github.harshk160.limen.server.ServerConfig
import io.github.harshk160.limen.server.limenModule
import io.github.harshk160.limen.server.orders.api.PlaceOrderResult
import io.github.harshk160.limen.server.orders.internal.InMemoryOrderStore
import io.ktor.server.application.ApplicationStopping
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class OrderExpiryJobTest {
    @Test
    fun backgroundExpiryJobExpiresDueOrderWithoutAnyRead() = testApplication {
        val clock = FakeClock(initialMillis = 1_000_000L)
        val config =
            ServerConfig(
                jwtSecret = "test-only-hmac256-signing-secret-32-bytes",
                passwordIterations = 1_000,
                demoPassword = "test-demo-password",
                expiryJobIntervalMillis = 20L,
            )
        lateinit var container: AppContainer

        application {
            container = limenModule(config, clock)
        }

        startApplication()

        val store = assertIs<InMemoryOrderStore>(container.orderService)
        val placed =
            assertIs<PlaceOrderResult.Placed>(
                store.placeOrder(
                    buyerId = "u-buyer-1",
                    request = PlaceOrderRequest("shop-1", listOf(OrderItemRequest("shop-1-item-1", 1))),
                ),
            ).order
        assertTrue(store.auditLogFor(placed.id).isEmpty())

        // Advance past the 180s approval window without performing any read or transition call.
        clock.advanceBy(180_000L)

        var expiredEntry = store.auditLogFor(placed.id).lastOrNull()
        var waitedMillis = 0L
        while (expiredEntry == null && waitedMillis < 2_000L) {
            delay(10L)
            waitedMillis += 10L
            expiredEntry = store.auditLogFor(placed.id).lastOrNull()
        }

        val entry = assertNotNull(expiredEntry, "Background job did not expire order within 2000ms")
        assertEquals(OrderStatus.CREATED, entry.from)
        assertEquals(OrderStatus.APPROVAL_TIMED_OUT, entry.to)
        assertEquals(TransitionActor.SYSTEM, entry.actor)
        assertEquals(1_180_000L, entry.atMillis)
    }

    @Test
    fun disabledExpiryJobDoesNotExpireOrderWithoutReadAndCancelsWhenStopped() = testApplication {
        val clock = FakeClock(initialMillis = 5_000_000L)
        val disabledConfig =
            ServerConfig(
                jwtSecret = "test-only-hmac256-signing-secret-32-bytes",
                passwordIterations = 1_000,
                demoPassword = "test-demo-password",
                expiryJobIntervalMillis = 0L,
            )
        lateinit var container: AppContainer
        var manualJob: Job? = null

        application {
            container = limenModule(disabledConfig, clock)
        }

        startApplication()

        val store = assertIs<InMemoryOrderStore>(container.orderService)
        val placed =
            assertIs<PlaceOrderResult.Placed>(
                store.placeOrder(
                    buyerId = "u-buyer-1",
                    request = PlaceOrderRequest("shop-1", listOf(OrderItemRequest("shop-1-item-1", 1))),
                ),
            ).order

        clock.advanceBy(180_000L)
        delay(80L)
        assertTrue(store.auditLogFor(placed.id).isEmpty(), "Disabled expiry job should not run")

        // Verify cancellation on ApplicationStopping separately.
        testApplication {
            application {
                val c = limenModule(disabledConfig, clock)
                manualJob = startOrderExpiryJob(c.orderService, intervalMillis = 50L)
                monitor.raise(ApplicationStopping, this)
            }
            startApplication()
        }

        assertTrue(assertNotNull(manualJob).isCancelled)
    }
}
