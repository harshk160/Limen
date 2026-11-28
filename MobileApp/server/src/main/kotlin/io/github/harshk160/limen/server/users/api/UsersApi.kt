package io.github.harshk160.limen.server.users.api

import io.github.harshk160.limen.core.domain.UserRole

data class User(
    val id: String,
    val email: String,
    val displayName: String,
    val roles: Set<UserRole>,
)

interface UserService {
    fun authenticate(
        email: String,
        password: String,
    ): User?

    fun findById(id: String): User?
}
