package io.github.harshk160.limen.core.money

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RupeeParserTest {
    @Test
    fun parseRupeesToPaiseAcceptsValidIntegerAndDecimalInputs() {
        assertEquals(Money(8_000L), parseRupeesToPaise("80"))
        assertEquals(Money(8_050L), parseRupeesToPaise("80.5"))
        assertEquals(Money(8_050L), parseRupeesToPaise("80.50"))
        assertEquals(Money(5L), parseRupeesToPaise("0.05"))
        assertEquals(Money(0L), parseRupeesToPaise("0"))
        assertEquals(Money(0L), parseRupeesToPaise("0.00"))
        assertEquals(Money(8_050L), parseRupeesToPaise("  80.50  "))
        assertEquals(Money(99_999_999_999L), parseRupeesToPaise("999999999.99"))
    }

    @Test
    fun parseRupeesToPaiseRejectsMalformedNegativeAndOverflowInputs() {
        val invalidInputs =
            listOf(
                "",
                "   ",
                ".5",
                "80.",
                "80.505",
                "-80",
                "+80",
                "8 0",
                "80. 5",
                "1,000",
                "abc",
                "1e2",
                "80.5.0",
                "1000000000",
                "1000000000.00",
            )
        for (raw in invalidInputs) {
            assertNull(parseRupeesToPaise(raw), "Expected null for input: '$raw'")
        }
    }

    @Test
    fun toRupeesInputStringFormatsWholeAndFractionalRupees() {
        assertEquals("80", Money(8_000L).toRupeesInputString())
        assertEquals("80.50", Money(8_050L).toRupeesInputString())
        assertEquals("0.05", Money(5L).toRupeesInputString())
        assertEquals("0", Money(0L).toRupeesInputString())
        assertEquals("1000", Money(100_000L).toRupeesInputString())
    }

    @Test
    fun parseAndToRupeesInputStringRoundTripAcrossSweep() {
        for (paise in 0L..10_000L) {
            val money = Money(paise)
            assertEquals(money, parseRupeesToPaise(money.toRupeesInputString()), "Failed for $paise paise")
        }
        val extraCases = listOf(12_500L, 99_999L, 100_000L, 100_001L, 12_345_678L, 99_999_999_999L)
        for (paise in extraCases) {
            val money = Money(paise)
            assertEquals(money, parseRupeesToPaise(money.toRupeesInputString()), "Failed for $paise paise")
        }
    }
}
