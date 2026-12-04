package io.github.harshk160.limen.presentation.screens.shopmenu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.harshk160.limen.core.dto.MenuItemInput
import io.github.harshk160.limen.core.money.toRupeesInputString
import io.github.harshk160.limen.data.repository.ShopRepository
import io.github.harshk160.limen.data.source.remote.ApiException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ShopMenuViewModel(
    private val shopRepository: ShopRepository,
) : ViewModel() {
    companion object {
        private const val CODE_NOT_FOUND = "NOT_FOUND"
        private const val CODE_INVALID_MENU_ITEM = "INVALID_MENU_ITEM"
        private const val CODE_DUPLICATE_ITEM_NAME = "DUPLICATE_ITEM_NAME"
        private const val CODE_MENU_LIMIT_REACHED = "MENU_LIMIT_REACHED"
    }

    private val _uiState = MutableStateFlow(ShopMenuUiState())
    val uiState: StateFlow<ShopMenuUiState> = _uiState.asStateFlow()

    private var isLoadInFlight: Boolean = false

    fun onUiEvent(event: ShopMenuUiEvent) {
        when (event) {
            ShopMenuUiEvent.EnsureLoaded -> ensureLoaded()
            ShopMenuUiEvent.Refresh -> loadMenu(isRetry = false)
            ShopMenuUiEvent.RetryLoad -> loadMenu(isRetry = true)
            ShopMenuUiEvent.OpenAddDialog -> openAddDialog()
            is ShopMenuUiEvent.OpenEditDialog -> openEditDialog(event.itemId)
            is ShopMenuUiEvent.DialogNameChanged -> updateDialogName(event.name)
            is ShopMenuUiEvent.DialogPriceChanged -> updateDialogPrice(event.priceText)
            is ShopMenuUiEvent.DialogAvailableChanged -> updateDialogAvailable(event.available)
            ShopMenuUiEvent.SaveDialog -> saveDialog()
            ShopMenuUiEvent.DismissDialog -> dismissDialog()
            is ShopMenuUiEvent.ToggleAvailability -> toggleAvailability(event.itemId, event.available)
            is ShopMenuUiEvent.RequestDelete -> requestDelete(event.itemId)
            ShopMenuUiEvent.ConfirmDelete -> confirmDelete()
            ShopMenuUiEvent.DismissDelete -> dismissDelete()
            ShopMenuUiEvent.DismissActionMessage -> _uiState.update { it.copy(actionMessage = null) }
        }
    }

    private fun ensureLoaded() {
        val state = _uiState.value
        if (state.hasLoaded || isLoadInFlight) return
        loadMenu(isRetry = false)
    }

    private fun loadMenu(isRetry: Boolean) {
        if (isLoadInFlight) return
        isLoadInFlight = true
        val showInitialSpinner = !_uiState.value.hasLoaded || isRetry

        _uiState.update { state ->
            state.copy(
                isInitialLoading = showInitialSpinner,
                isRefreshing = !showInitialSpinner,
                loadError = null,
            )
        }

        viewModelScope.launch {
            try {
                val resolvedShopId =
                    _uiState.value.shopId ?: shopRepository.getMyShop().fold(
                        onSuccess = { shop ->
                            _uiState.update { it.copy(shopId = shop.id) }
                            shop.id
                        },
                        onFailure = { throwable ->
                            handleLoadFailure(throwable)
                            return@launch
                        },
                    )

                shopRepository.getMenu(resolvedShopId).fold(
                    onSuccess = { menuItems ->
                        _uiState.update { state ->
                            state.copy(
                                items = menuItems,
                                isInitialLoading = false,
                                isRefreshing = false,
                                hasLoaded = true,
                                loadError = null,
                            )
                        }
                    },
                    onFailure = { throwable ->
                        handleLoadFailure(throwable)
                    },
                )
            } finally {
                isLoadInFlight = false
            }
        }
    }

    private fun handleLoadFailure(throwable: Throwable) {
        val message = (throwable as? ApiException)?.message ?: ApiException.DEFAULT_UNEXPECTED_MESSAGE
        _uiState.update { state ->
            state.copy(
                isInitialLoading = false,
                isRefreshing = false,
                loadError = if (!state.hasLoaded) message else null,
                actionMessage = if (state.hasLoaded) ShopMenuMessage.Text(message) else state.actionMessage,
            )
        }
    }

    private fun openAddDialog() {
        val state = _uiState.value
        if (!state.isAddEnabled || state.itemDialog != null) return
        _uiState.update {
            it.copy(
                actionMessage = null,
                itemDialog = MenuItemDialogUiState(),
            )
        }
    }

    private fun openEditDialog(itemId: String) {
        val state = _uiState.value
        if (itemId in state.busyItemIds || state.itemDialog != null) return
        val item = state.items.firstOrNull { it.id == itemId } ?: return
        _uiState.update {
            it.copy(
                actionMessage = null,
                itemDialog =
                MenuItemDialogUiState(
                    editingItemId = item.id,
                    name = item.name,
                    priceText = item.price.toRupeesInputString(),
                    available = item.available,
                ),
            )
        }
    }

    private fun updateDialogName(name: String) {
        _uiState.update { state ->
            val dialog = state.itemDialog ?: return@update state
            if (dialog.isSaving) return@update state
            state.copy(
                itemDialog =
                dialog.copy(
                    name = name,
                    showValidationError = true,
                    serverError = null,
                ),
            )
        }
    }

    private fun updateDialogPrice(priceText: String) {
        _uiState.update { state ->
            val dialog = state.itemDialog ?: return@update state
            if (dialog.isSaving) return@update state
            state.copy(
                itemDialog =
                dialog.copy(
                    priceText = priceText,
                    showValidationError = true,
                    serverError = null,
                ),
            )
        }
    }

    private fun updateDialogAvailable(available: Boolean) {
        _uiState.update { state ->
            val dialog = state.itemDialog ?: return@update state
            if (dialog.isSaving) return@update state
            state.copy(
                itemDialog =
                dialog.copy(
                    available = available,
                    serverError = null,
                ),
            )
        }
    }

    private fun dismissDialog() {
        _uiState.update { state ->
            val dialog = state.itemDialog ?: return@update state
            if (dialog.isSaving) return@update state
            state.copy(itemDialog = null)
        }
    }
    private fun saveDialog() {
        val dialog = _uiState.value.itemDialog ?: return
        if (dialog.isSaving) return

        val validatedInput =
            when (val validation = dialog.validationResult) {
                is MenuFormValidationResult.Valid -> validation.input

                is MenuFormValidationResult.Invalid -> {
                    _uiState.update { state ->
                        val activeDialog = state.itemDialog ?: return@update state
                        state.copy(itemDialog = activeDialog.copy(showValidationError = true))
                    }
                    return
                }
            }

        val editingItemId = dialog.editingItemId
        _uiState.update { state ->
            val activeDialog = state.itemDialog ?: return@update state
            state.copy(
                itemDialog = activeDialog.copy(isSaving = true, serverError = null),
            )
        }

        viewModelScope.launch {
            val result =
                if (editingItemId == null) {
                    shopRepository.addMenuItem(validatedInput)
                } else {
                    shopRepository.updateMenuItem(editingItemId, validatedInput)
                }

            var shouldReload = false
            result.fold(
                onSuccess = { savedItem ->
                    _uiState.update { state ->
                        val updatedItems =
                            if (editingItemId == null) {
                                state.items + savedItem
                            } else {
                                val index = state.items.indexOfFirst { it.id == savedItem.id }
                                if (index >= 0) {
                                    state.items.toMutableList().apply { set(index, savedItem) }
                                } else {
                                    state.items + savedItem
                                }
                            }
                        state.copy(
                            items = updatedItems,
                            itemDialog = null,
                            actionMessage = null,
                        )
                    }
                },
                onFailure = { throwable ->
                    val apiError = throwable as? ApiException
                    if (apiError?.code == CODE_NOT_FOUND) {
                        shouldReload = true
                        _uiState.update { state ->
                            state.copy(
                                itemDialog = null,
                                actionMessage = ShopMenuMessage.ItemNoLongerExists,
                            )
                        }
                    } else {
                        val message =
                            when (apiError?.code) {
                                CODE_INVALID_MENU_ITEM,
                                CODE_DUPLICATE_ITEM_NAME,
                                CODE_MENU_LIMIT_REACHED,
                                -> apiError.message

                                else -> apiError?.message ?: ApiException.DEFAULT_UNEXPECTED_MESSAGE
                            }
                        _uiState.update { state ->
                            val activeDialog = state.itemDialog ?: return@update state
                            state.copy(
                                itemDialog = activeDialog.copy(isSaving = false, serverError = message),
                            )
                        }
                    }
                },
            )

            if (shouldReload) {
                loadMenu(isRetry = false)
            }
        }
    }

    private fun toggleAvailability(
        itemId: String,
        available: Boolean,
    ) {
        val currentState = _uiState.value
        if (itemId in currentState.busyItemIds) return
        val existingItem = currentState.items.firstOrNull { it.id == itemId } ?: return
        if (existingItem.available == available) return

        val optimisticItem = existingItem.copy(available = available)
        _uiState.update { state ->
            state.copy(
                busyItemIds = state.busyItemIds + itemId,
                actionMessage = null,
                items = state.items.map { if (it.id == itemId) optimisticItem else it },
            )
        }

        val input =
            MenuItemInput(
                name = existingItem.name,
                price = existingItem.price,
                available = available,
            )

        viewModelScope.launch {
            var shouldReload = false
            shopRepository.updateMenuItem(itemId, input).fold(
                onSuccess = { updatedItem ->
                    _uiState.update { state ->
                        state.copy(
                            busyItemIds = state.busyItemIds - itemId,
                            items = state.items.map { if (it.id == itemId) updatedItem else it },
                        )
                    }
                },
                onFailure = { throwable ->
                    val apiError = throwable as? ApiException
                    val message =
                        if (apiError?.code == CODE_NOT_FOUND) {
                            shouldReload = true
                            ShopMenuMessage.ItemNoLongerExists
                        } else {
                            ShopMenuMessage.Text(
                                apiError?.message ?: ApiException.DEFAULT_UNEXPECTED_MESSAGE,
                            )
                        }
                    _uiState.update { state ->
                        state.copy(
                            busyItemIds = state.busyItemIds - itemId,
                            items = state.items.map { if (it.id == itemId) existingItem else it },
                            actionMessage = message,
                        )
                    }
                },
            )

            if (shouldReload) {
                loadMenu(isRetry = false)
            }
        }
    }

    private fun requestDelete(itemId: String) {
        val state = _uiState.value
        if (itemId in state.busyItemIds || state.isDeleting) return
        val item = state.items.firstOrNull { it.id == itemId } ?: return
        _uiState.update { it.copy(pendingDeleteItem = item, actionMessage = null) }
    }

    private fun dismissDelete() {
        _uiState.update { state ->
            if (state.isDeleting) return@update state
            state.copy(pendingDeleteItem = null)
        }
    }

    private fun confirmDelete() {
        val state = _uiState.value
        val item = state.pendingDeleteItem ?: return
        if (state.isDeleting || item.id in state.busyItemIds) return

        _uiState.update { current ->
            current.copy(
                isDeleting = true,
                busyItemIds = current.busyItemIds + item.id,
            )
        }

        viewModelScope.launch {
            var shouldReload = false
            shopRepository.deleteMenuItem(item.id).fold(
                onSuccess = {
                    _uiState.update { current ->
                        current.copy(
                            items = current.items.filterNot { it.id == item.id },
                            busyItemIds = current.busyItemIds - item.id,
                            pendingDeleteItem = null,
                            isDeleting = false,
                            actionMessage = null,
                        )
                    }
                },
                onFailure = { throwable ->
                    val apiError = throwable as? ApiException
                    val message =
                        if (apiError?.code == CODE_NOT_FOUND) {
                            shouldReload = true
                            ShopMenuMessage.ItemNoLongerExists
                        } else {
                            ShopMenuMessage.Text(
                                apiError?.message ?: ApiException.DEFAULT_UNEXPECTED_MESSAGE,
                            )
                        }
                    _uiState.update { current ->
                        current.copy(
                            busyItemIds = current.busyItemIds - item.id,
                            pendingDeleteItem = null,
                            isDeleting = false,
                            actionMessage = message,
                        )
                    }
                },
            )

            if (shouldReload) {
                loadMenu(isRetry = false)
            }
        }
    }
}
