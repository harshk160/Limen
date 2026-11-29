package io.github.harshk160.limen.data.repository

import io.github.harshk160.limen.core.dto.LoginRequest
import io.github.harshk160.limen.core.dto.MeResponse
import io.github.harshk160.limen.data.BackgroundExecutor
import io.github.harshk160.limen.data.source.remote.LimenApiClient
import io.github.harshk160.limen.data.source.remote.Session
import io.github.harshk160.limen.data.source.remote.SessionStore
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Concrete auth repository (Koko convention).
 * Uses `:libs:core` DTOs/enums directly without duplicating domain models (deliberate, ADR-0001).
 */
class AuthRepository(
    private val apiClient: LimenApiClient,
    private val sessionStore: SessionStore,
    private val backgroundExecutor: BackgroundExecutor = BackgroundExecutor.IO,
) {
    val currentSession: StateFlow<Session?> = sessionStore.session
    val sessionExpired: SharedFlow<Unit> = apiClient.sessionExpired

    suspend fun login(
        email: String,
        password: String,
    ): Result<Session> = backgroundExecutor.execute {
        val response = apiClient.login(LoginRequest(email = email, password = password))
        val session =
            Session(
                token = response.token,
                userId = response.userId,
                displayName = response.displayName,
                roles = response.roles,
            )
        sessionStore.signIn(session)
        Result.success(session)
    }

    suspend fun me(): Result<MeResponse> = backgroundExecutor.execute {
        Result.success(apiClient.me())
    }

    fun logout() {
        sessionStore.signOut()
    }
}
