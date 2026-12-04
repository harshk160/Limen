package io.github.harshk160.limen.presentation.screens.shoplogin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.data.repository.AuthRepository
import io.github.harshk160.limen.data.source.remote.ApiException
import io.github.harshk160.limen.data.source.remote.ServerEndpointStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ShopLoginViewModel(
    private val authRepository: AuthRepository,
    private val endpointStore: ServerEndpointStore,
    initialSessionExpired: Boolean = false,
    private val wakingUpDelayMillis: Long = WAKING_UP_DELAY_MILLIS,
) : ViewModel() {
    companion object {
        const val WAKING_UP_DELAY_MILLIS: Long = 6_000L
    }

    private val _uiState =
        MutableStateFlow(
            ShopLoginUiState(
                serverUrl = endpointStore.currentBaseUrl(),
                error = if (initialSessionExpired) ShopLoginError.SessionExpired else null,
            ),
        )
    val uiState: StateFlow<ShopLoginUiState> = _uiState.asStateFlow()

    private var wakingUpTimerJob: Job? = null

    init {
        authRepository.sessionExpired
            .onEach {
                cancelWakingUpTimer()
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        showWakingUpMessage = false,
                        isAuthenticated = false,
                        error = ShopLoginError.SessionExpired,
                    )
                }
            }
            .launchIn(viewModelScope)
    }

    fun onUiEvent(event: ShopLoginUiEvent) {
        when (event) {
            is ShopLoginUiEvent.EmailChanged -> {
                _uiState.update { it.copy(email = event.email, error = null) }
            }

            is ShopLoginUiEvent.PasswordChanged -> {
                _uiState.update { it.copy(password = event.password, error = null) }
            }

            ShopLoginUiEvent.ToggleServerSection -> {
                _uiState.update {
                    it.copy(
                        isServerSectionExpanded = !it.isServerSectionExpanded,
                        isServerUrlSaved = false,
                    )
                }
            }

            is ShopLoginUiEvent.ServerUrlChanged -> {
                _uiState.update {
                    it.copy(
                        serverUrl = event.url,
                        serverUrlError = null,
                        isServerUrlSaved = false,
                    )
                }
            }

            ShopLoginUiEvent.ApplyServerUrl -> {
                applyServerUrl(showSavedIndicator = true)
            }

            ShopLoginUiEvent.Submit -> {
                submitLogin()
            }
        }
    }

    fun onNavigationHandled() {
        _uiState.update { it.copy(isAuthenticated = false) }
    }

    private fun applyServerUrl(showSavedIndicator: Boolean): Boolean {
        val candidate = _uiState.value.serverUrl.trim()
        val result = endpointStore.updateBaseUrl(candidate)
        return result.fold(
            onSuccess = { validUrl ->
                _uiState.update {
                    it.copy(
                        serverUrl = validUrl,
                        serverUrlError = null,
                        isServerUrlSaved = showSavedIndicator,
                    )
                }
                true
            },
            onFailure = { err ->
                _uiState.update {
                    it.copy(
                        isServerSectionExpanded = true,
                        serverUrlError = err.message ?: "Invalid server URL",
                        isServerUrlSaved = false,
                    )
                }
                false
            },
        )
    }

    private fun startWakingUpTimer() {
        wakingUpTimerJob?.cancel()
        wakingUpTimerJob =
            viewModelScope.launch {
                delay(wakingUpDelayMillis)
                if (_uiState.value.isLoading) {
                    _uiState.update { it.copy(showWakingUpMessage = true) }
                }
            }
    }

    private fun cancelWakingUpTimer() {
        wakingUpTimerJob?.cancel()
        wakingUpTimerJob = null
    }

    private fun submitLogin() {
        val current = _uiState.value
        if (current.isLoading) return

        if (!applyServerUrl(showSavedIndicator = false)) {
            return
        }

        val email = current.email.trim()
        val password = current.password
        if (email.isBlank() || password.isBlank()) {
            _uiState.update { it.copy(error = ShopLoginError.BlankCredentials) }
            return
        }

        _uiState.update { it.copy(isLoading = true, showWakingUpMessage = false, error = null) }
        startWakingUpTimer()

        viewModelScope.launch {
            val result =
                try {
                    authRepository.login(email = email, password = password)
                } finally {
                    cancelWakingUpTimer()
                }
            result.fold(
                onSuccess = { session ->
                    if (UserRole.SELLER !in session.roles) {
                        authRepository.logout()
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                showWakingUpMessage = false,
                                isAuthenticated = false,
                                error = ShopLoginError.SellerRoleRequired,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                showWakingUpMessage = false,
                                password = "",
                                error = null,
                                isAuthenticated = true,
                            )
                        }
                    }
                },
                onFailure = { throwable ->
                    val apiError = throwable as? ApiException
                    val isNetworkError = apiError?.code == ApiException.CODE_NETWORK_ERROR
                    val loginError =
                        if (isNetworkError) {
                            val currentUrl = endpointStore.currentBaseUrl()
                            ShopLoginError.NetworkUnreachable(
                                serverUrl = currentUrl,
                                hosted = currentUrl.startsWith("https://", ignoreCase = true),
                            )
                        } else {
                            ShopLoginError.ServerMessage(
                                apiError?.message ?: ApiException.DEFAULT_UNEXPECTED_MESSAGE,
                            )
                        }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            showWakingUpMessage = false,
                            isAuthenticated = false,
                            isServerSectionExpanded = if (isNetworkError) true else it.isServerSectionExpanded,
                            error = loginError,
                        )
                    }
                },
            )
        }
    }

    override fun onCleared() {
        cancelWakingUpTimer()
        super.onCleared()
    }
}
