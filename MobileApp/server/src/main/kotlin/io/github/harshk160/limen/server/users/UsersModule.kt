package io.github.harshk160.limen.server.users

import io.github.harshk160.limen.server.users.api.UserService
import io.github.harshk160.limen.server.users.internal.InMemoryUserStore
import io.github.harshk160.limen.server.users.internal.PasswordHasher
import io.ktor.server.application.Application
import io.ktor.server.routing.routing

fun createUserService(
    passwordIterations: Int,
    demoPassword: String,
): UserService {
    val hasher = PasswordHasher(iterations = passwordIterations)
    return InMemoryUserStore.seeded(passwordHasher = hasher, demoPassword = demoPassword)
}

fun Application.usersModule() {
    routing {
        // Users routes will be registered here.
    }
}
