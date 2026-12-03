package io.github.harshk160.limen.core.menu

import io.github.harshk160.limen.core.dto.MenuItemInput

const val MENU_NAME_MAX_LENGTH: Int = 60
const val MENU_MAX_PRICE_PAISE: Long = 100_000L
const val MENU_MAX_ITEMS_PER_SHOP: Int = 50

sealed interface MenuValidationError {
    data object NameBlank : MenuValidationError

    data object NameTooLong : MenuValidationError

    data object NameHasControlCharacters : MenuValidationError

    data object PriceOutOfRange : MenuValidationError
}

fun MenuItemInput.normalized(): MenuItemInput = copy(name = name.trim())

fun validateMenuItemInput(input: MenuItemInput): MenuValidationError? {
    val trimmedName = input.name.trim()
    if (trimmedName.isEmpty()) {
        return MenuValidationError.NameBlank
    }
    if (trimmedName.length > MENU_NAME_MAX_LENGTH) {
        return MenuValidationError.NameTooLong
    }
    if (trimmedName.any { it.code < 0x20 || it.code == 0x7F }) {
        return MenuValidationError.NameHasControlCharacters
    }
    if (input.price.paise !in 1L..MENU_MAX_PRICE_PAISE) {
        return MenuValidationError.PriceOutOfRange
    }
    return null
}
