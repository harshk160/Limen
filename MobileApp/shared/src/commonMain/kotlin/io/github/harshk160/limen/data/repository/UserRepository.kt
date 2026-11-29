package io.github.harshk160.limen.data.repository

import io.github.harshk160.limen.data.BackgroundExecutor
import io.github.harshk160.limen.data.source.preferences.UserPreferences
import io.github.harshk160.limen.data.source.remote.Session
import io.github.harshk160.limen.data.source.remote.SessionStore
import io.github.harshk160.limen.domain.exceptions.UnAuthorizedException
import io.github.harshk160.limen.domain.model.User
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Owns the authenticated user view for existing Koko screens. Emits `Result.failure(UnAuthorizedException)`
 * when signed out, and mirrors the active Limen [SessionStore] session when signed in.
 */
class UserRepository(
    @Suppress("unused") private val subscriptionRepository: SubscriptionRepository,
    @Suppress("unused") private val userPreferences: UserPreferences,
    private val backgroundExecutor: BackgroundExecutor = BackgroundExecutor.IO,
    private val applicationScope: CoroutineScope,
    private val sessionStore: SessionStore = SessionStore(),
) {
    val currentUser: SharedFlow<Result<User>> =
        sessionStore.session
            .map { it.toUserResult() }
            .stateIn(
                scope = applicationScope,
                started = SharingStarted.Eagerly,
                initialValue = sessionStore.session.value.toUserResult(),
            )

    fun signInAnonymouslyIfNecessary(): Job = applicationScope.launch {
        // Intentionally disabled: Limen does not use Firebase anonymous sign-in.
    }

    fun onSuccessfulOauthSign() {
        // Intentionally unused: Limen authenticates via email/password JWT login.
    }

    suspend fun continueAsGuest(): Result<Unit> = backgroundExecutor.execute {
        Result.failure(UnAuthorizedException())
    }

    suspend fun logOut(): Result<Unit> = backgroundExecutor.execute {
        sessionStore.signOut()
        Result.success(Unit)
    }

    suspend fun deleteAccount(): Result<Unit> = backgroundExecutor.execute {
        sessionStore.signOut()
        Result.success(Unit)
    }

    private fun Session?.toUserResult(): Result<User> = if (this == null) {
        Result.failure(UnAuthorizedException())
    } else {
        Result.success(
            User(
                id = userId,
                displayName = displayName,
                isAnonymous = false,
            ),
        )
    }
}
