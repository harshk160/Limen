package io.github.harshk160.limen.core.dto

import io.github.harshk160.limen.core.domain.UserRole
import kotlinx.serialization.Serializable

@Serializable
data class LoginRequest(
    val email: String,
    val password: String,
) {
    override fun toString(): String = "LoginRequest(email=<redacted>, password=<redacted>)"
}

@Serializable
data class LoginResponse(
    val token: String,
    val userId: String,
    val displayName: String,
    val roles: Set<UserRole>,
) {
    override fun toString(): String =
        "LoginResponse(token=<redacted>, userId=$userId, displayName=$displayName, roles=$roles)"
}

@Serializable
data class MeResponse(
    val userId: String,
    val email: String,
    val displayName: String,
    val roles: Set<UserRole>,
)
