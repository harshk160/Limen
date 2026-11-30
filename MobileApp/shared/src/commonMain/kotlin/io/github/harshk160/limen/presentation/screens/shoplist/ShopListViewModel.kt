package io.github.harshk160.limen.presentation.screens.shoplist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.harshk160.limen.core.dto.ShopDto
import io.github.harshk160.limen.data.repository.AuthRepository
import io.github.harshk160.limen.data.repository.ShopRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ShopListViewModel(
    private val authRepository: AuthRepository,
    private val shopRepository: ShopRepository,
    private val pollIntervalMillis: Long = DEFAULT_POLL_INTERVAL_MILLIS,
) : ViewModel() {
    companion object {
        const val DEFAULT_POLL_INTERVAL_MILLIS: Long = 10_000L
    }

    private val _uiState = MutableStateFlow(ShopListUiState())
    val uiState: StateFlow<ShopListUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null
    private var allShops: List<ShopDto> = emptyList()

    init {
        startPolling()
    }

    /**
     * Polls [ShopRepository.listShops] every [pollIntervalMillis] ms while the screen is visible.
     * Intentional MVP shortcut (T7.1 / tech-stack.md §6); replaced by queue-based notifications in T15.5.
     */
    fun startPolling() {
        if (pollingJob?.isActive == true) return
        pollingJob =
            viewModelScope.launch {
                while (isActive) {
                    fetchShops(isManualRefresh = false)
                    delay(pollIntervalMillis)
                }
            }
    }

    fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
    }

    fun onUiEvent(event: ShopListUiEvent) {
        when (event) {
            is ShopListUiEvent.ToggleShowNotAccepting -> {
                _uiState.update { state ->
                    state.copy(
                        showNotAccepting = event.show,
                        shops = buildShopListItems(allShops, showNotAccepting = event.show),
                    )
                }
            }

            ShopListUiEvent.Refresh -> {
                if (_uiState.value.isRefreshing) return
                viewModelScope.launch {
                    fetchShops(isManualRefresh = true)
                }
            }

            ShopListUiEvent.Logout -> {
                stopPolling()
                authRepository.logout()
                _uiState.update { it.copy(isLoggedOut = true) }
            }
        }
    }

    fun onLogoutHandled() {
        _uiState.update { it.copy(isLoggedOut = false) }
    }

    private suspend fun fetchShops(isManualRefresh: Boolean) {
        if (isManualRefresh) {
            _uiState.update { it.copy(isRefreshing = true) }
        }

        val result = shopRepository.listShops()
        result.fold(
            onSuccess = { fetched ->
                allShops = fetched
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        isRefreshing = false,
                        shops = buildShopListItems(fetched, showNotAccepting = state.showNotAccepting),
                        isServerUnreachable = false,
                    )
                }
            },
            onFailure = {
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        isRefreshing = false,
                        isServerUnreachable = true,
                    )
                }
            },
        )
    }

    override fun onCleared() {
        stopPolling()
        super.onCleared()
    }
}
