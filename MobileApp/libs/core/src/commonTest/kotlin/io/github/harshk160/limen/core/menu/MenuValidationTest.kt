package io.github.harshk160.limen.core.menu

import io.github.harshk160.limen.core.dto.MenuItemInput
import io.github.harshk160.limen.core.money.Money
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MenuValidationTest {
    @Test
    fun menuItemInputRoundTripsThroughJsonWithBareNumberPriceAndDefaultAvailable() {
        val input = MenuItemInput(name = "Test Samosa", price = Money(1_250L))
        assertTrue(input.available)

        val encoded = Json.encodeToString(input)
        assertTrue(encoded.contains(""""price":1250"""), "Expected bare number price in: $encoded")
        assertEquals(input, Json.decodeFromString<MenuItemInput>(encoded))

        val decodedDefault = Json.decodeFromString<MenuItemInput>("""{"name":"Chai","price":1500}""")
        assertEquals(MenuItemInput(name = "Chai", price = Money(1_500L), available = true), decodedDefault)
    }

    @Test
    fun normalizedTrimsLeadingAndTrailingWhitespace() {
        val input = MenuItemInput(name = "  Masala Chai  ", price = Money(1_500L), available = false)
        assertEquals(
            MenuItemInput(name = "Masala Chai", price = Money(1_500L), available = false),
            input.normalized(),
        )
    }

    @Test
    fun nameValidationEnforcesBlankLengthAndControlCharactersAfterTrim() {
        assertEquals(
            MenuValidationError.NameBlank,
            validateMenuItemInput(MenuItemInput(name = "", price = Money(100L))),
        )
        assertEquals(
            MenuValidationError.NameBlank,
            validateMenuItemInput(MenuItemInput(name = "   \t\n  ", price = Money(100L))),
        )

        val exact60 = "a".repeat(MENU_NAME_MAX_LENGTH)
        assertNull(validateMenuItemInput(MenuItemInput(name = exact60, price = Money(100L))))
        assertNull(validateMenuItemInput(MenuItemInput(name = "  $exact60  ", price = Money(100L))))

        val len61 = "a".repeat(MENU_NAME_MAX_LENGTH + 1)
        assertEquals(
            MenuValidationError.NameTooLong,
            validateMenuItemInput(MenuItemInput(name = len61, price = Money(100L))),
        )

        assertEquals(
            MenuValidationError.NameHasControlCharacters,
            validateMenuItemInput(MenuItemInput(name = "Masala\tDosa", price = Money(100L))),
        )
        assertEquals(
            MenuValidationError.NameHasControlCharacters,
            validateMenuItemInput(MenuItemInput(name = "Masala\nDosa", price = Money(100L))),
        )
        assertEquals(
            MenuValidationError.NameHasControlCharacters,
            validateMenuItemInput(MenuItemInput(name = "Masala\u0000Dosa", price = Money(100L))),
        )
        assertEquals(
            MenuValidationError.NameHasControlCharacters,
            validateMenuItemInput(MenuItemInput(name = "Masala\u007FDosa", price = Money(100L))),
        )
    }

    @Test
    fun priceValidationEnforcesInclusiveRangeOnePaiseToThousandRupees() {
        assertEquals(
            MenuValidationError.PriceOutOfRange,
            validateMenuItemInput(MenuItemInput(name = "Chai", price = Money(0L))),
        )
        assertNull(validateMenuItemInput(MenuItemInput(name = "Chai", price = Money(1L))))
        assertNull(validateMenuItemInput(MenuItemInput(name = "Chai", price = Money(MENU_MAX_PRICE_PAISE))))
        assertEquals(
            MenuValidationError.PriceOutOfRange,
            validateMenuItemInput(MenuItemInput(name = "Chai", price = Money(MENU_MAX_PRICE_PAISE + 1L))),
        )
    }
}
