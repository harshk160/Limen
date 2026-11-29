package io.github.harshk160.limen.data.source.remote

import io.github.harshk160.limen.core.domain.UserRole
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Authenticated Limen session held strictly in memory for the contest MVP (re-login after restart).
 * Uses `:libs:core` [UserRole] directly without duplicating domain models (ADR-0001).
 */
data class Session(
    val token: String,
    val userId: String,
    val displayName: String,
    val roles: Set<UserRole>,
) {
    override fun toString(): String =
        "Session(token=<redacted>, userId=$userId, displayName=$displayName, roles=$roles)"
}

/** In-memory store for the active JWT session. Never logs or persists the token. */
class SessionStore {
    private val _session = MutableStateFlow<Session?>(null)
    val session: StateFlow<Session?> = _session.asStateFlow()

    fun currentToken(): String? = _session.value?.token

    fun signIn(
        token: String,
        userId: String,
        displayName: String,
        roles: Set<UserRole>,
    ) {
        _session.value =
            Session(
                token = token,
                userId = userId,
                displayName = displayName,
                roles = roles,
            )
    }

    fun signIn(session: Session) {
        _session.value = session
    }

    fun signOut() {
        _session.value = null
    }
}
