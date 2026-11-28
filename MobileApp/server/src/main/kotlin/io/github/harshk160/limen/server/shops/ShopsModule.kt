package io.github.harshk160.limen.server.shops

import io.github.harshk160.limen.server.shops.api.ShopService
import io.github.harshk160.limen.server.shops.internal.InMemoryShopStore
import io.ktor.server.application.Application
import io.ktor.server.routing.routing

fun createShopService(): ShopService = InMemoryShopStore.seeded()

fun Application.shopsModule() {
    routing {
        // Shops routes will be wired in Phase 4.
    }
}
