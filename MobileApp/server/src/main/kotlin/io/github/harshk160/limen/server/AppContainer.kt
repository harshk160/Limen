package io.github.harshk160.limen.server

import io.github.harshk160.limen.server.auth.JwtService
import io.github.harshk160.limen.server.shops.api.ShopService
import io.github.harshk160.limen.server.shops.createShopService
import io.github.harshk160.limen.server.users.api.UserService
import io.github.harshk160.limen.server.users.createUserService

/** Manual composition root for the Limen server (no DI library, per ADR-0004). */
class AppContainer(
    val config: ServerConfig,
    val clock: ServerClock = SystemServerClock,
) {
    val userService: UserService =
        createUserService(
            passwordIterations = config.passwordIterations,
            demoPassword = config.demoPassword,
        )

    val jwtService: JwtService = JwtService(config = config)

    val shopService: ShopService = createShopService()
}
