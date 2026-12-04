package io.github.harshk160.limen.presentation.screens.shopmenu

import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.dto.MenuItemInput
import io.github.harshk160.limen.core.menu.MENU_MAX_ITEMS_PER_SHOP
import io.github.harshk160.limen.core.menu.MenuValidationError
import io.github.harshk160.limen.core.menu.normalized
import io.github.harshk160.limen.core.menu.validateMenuItemInput
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.core.money.parseRupeesToPaise

sealed interface MenuFormValidationError {
    data object InvalidPriceFormat : MenuFormValidationError

    data class Core(
        val error: MenuValidationError,
    ) : MenuFormValidationError
}

sealed interface MenuFormValidationResult {
    data class Valid(
        val input: MenuItemInput,
    ) : MenuFormValidationResult

    data class Invalid(
        val error: MenuFormValidationError,
    ) : MenuFormValidationResult
}

/**
 * Single client-side form validator delegating all domain rules to `:libs:core`.
 */
fun validateMenuForm(
    name: String,
    priceText: String,
    available: Boolean = true,
): MenuFormValidationResult {
    val parsedPrice = parseRupeesToPaise(priceText)
    if (parsedPrice != null) {
        val normalizedInput = MenuItemInput(name = name, price = parsedPrice, available = available).normalized()
        val coreError = validateMenuItemInput(normalizedInput)
        return if (coreError == null) {
            MenuFormValidationResult.Valid(normalizedInput)
        } else {
            MenuFormValidationResult.Invalid(MenuFormValidationError.Core(coreError))
        }
    }

    val nameError =
        validateMenuItemInput(
            MenuItemInput(name = name, price = Money(1L), available = available).normalized(),
        )
    return if (nameError != null) {
        MenuFormValidationResult.Invalid(MenuFormValidationError.Core(nameError))
    } else {
        MenuFormValidationResult.Invalid(MenuFormValidationError.InvalidPriceFormat)
    }
}

sealed interface ShopMenuMessage {
    data object ItemNoLongerExists : ShopMenuMessage

    data class Text(
        val message: String,
    ) : ShopMenuMessage
}

data class MenuItemDialogUiState(
    val editingItemId: String? = null,
    val name: String = "",
    val priceText: String = "",
    val available: Boolean = true,
    val showValidationError: Boolean = false,
    val isSaving: Boolean = false,
    val serverError: String? = null,
) {
    val isEditing: Boolean
        get() = editingItemId != null

    val validationResult: MenuFormValidationResult
        get() = validateMenuForm(name = name, priceText = priceText, available = available)

    val validationError: MenuFormValidationError?
        get() = (validationResult as? MenuFormValidationResult.Invalid)?.error

    val visibleValidationError: MenuFormValidationError?
        get() = if (showValidationError) validationError else null

    val isSaveEnabled: Boolean
        get() = !isSaving && validationError == null
}

data class ShopMenuUiState(
    val shopId: String? = null,
    val items: List<MenuItemDto> = emptyList(),
    val isInitialLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val hasLoaded: Boolean = false,
    val loadError: String? = null,
    val actionMessage: ShopMenuMessage? = null,
    val busyItemIds: Set<String> = emptySet(),
    val itemDialog: MenuItemDialogUiState? = null,
    val pendingDeleteItem: MenuItemDto? = null,
    val isDeleting: Boolean = false,
) {
    val isAtItemLimit: Boolean
        get() = items.size >= MENU_MAX_ITEMS_PER_SHOP

    val isAddEnabled: Boolean
        get() = hasLoaded && !isInitialLoading && !isAtItemLimit
}

sealed interface ShopMenuUiEvent {
    data object EnsureLoaded : ShopMenuUiEvent

    data object Refresh : ShopMenuUiEvent

    data object RetryLoad : ShopMenuUiEvent

    data object OpenAddDialog : ShopMenuUiEvent

    data class OpenEditDialog(
        val itemId: String,
    ) : ShopMenuUiEvent

    data class DialogNameChanged(
        val name: String,
    ) : ShopMenuUiEvent

    data class DialogPriceChanged(
        val priceText: String,
    ) : ShopMenuUiEvent

    data class DialogAvailableChanged(
        val available: Boolean,
    ) : ShopMenuUiEvent

    data object SaveDialog : ShopMenuUiEvent

    data object DismissDialog : ShopMenuUiEvent

    data class ToggleAvailability(
        val itemId: String,
        val available: Boolean,
    ) : ShopMenuUiEvent

    data class RequestDelete(
        val itemId: String,
    ) : ShopMenuUiEvent

    data object ConfirmDelete : ShopMenuUiEvent

    data object DismissDelete : ShopMenuUiEvent

    data object DismissActionMessage : ShopMenuUiEvent
}
