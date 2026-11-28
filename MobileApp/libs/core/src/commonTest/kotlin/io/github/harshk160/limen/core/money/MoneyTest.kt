package io.github.harshk160.limen.core.money

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class MoneyTest {
    @Test
    fun additionAndFormattingWorkCorrectly() {
        val total = Money(10_000L) + Money(500L)
        assertEquals(Money(10_500L), total)
        assertEquals("\u20B9105.00", total.format())
        assertEquals("\u20B90.00", Money.ZERO.format())
        assertEquals("\u20B90.05", Money(5L).format())
        assertEquals("\u20B912.34", Money(1_234L).format())
    }

    @Test
    fun basisPointsFivePercentAndHalfUpBoundaries() {
        assertEquals(Money(500L), Money(10_000L).multiplyByBasisPoints(500))
        assertEquals(Money(1L), Money(1L).multiplyByBasisPoints(5_000))
        assertEquals(Money(0L), Money(1L).multiplyByBasisPoints(4_999))
        assertEquals(Money(6L), Money(110L).multiplyByBasisPoints(500))
        assertEquals(Money(5L), Money(109L).multiplyByBasisPoints(500))
        assertEquals(Money(Long.MAX_VALUE), Money(Long.MAX_VALUE).multiplyByBasisPoints(10_000))
        assertEquals(Money.ZERO, Money(10_000L).multiplyByBasisPoints(0))
    }

    @Test
    fun invalidValuesAndOverflowsFail() {
        assertFailsWith<IllegalArgumentException> { Money(-1L) }
        assertFailsWith<IllegalArgumentException> { Money(100L) - Money(101L) }
        assertFailsWith<ArithmeticException> { Money(Long.MAX_VALUE) + Money(1L) }
        assertFailsWith<ArithmeticException> { Money(Long.MAX_VALUE / 2 + 1L) * 2 }
        assertFailsWith<IllegalArgumentException> { Money(100L) * -1 }
        assertFailsWith<IllegalArgumentException> { Money(100L).multiplyByBasisPoints(-1) }
        assertFailsWith<IllegalArgumentException> { Money(100L).multiplyByBasisPoints(10_001) }
    }

    @Test
    fun comparisonAndZeroWork() {
        assertEquals(0L, Money.ZERO.paise)
        assertTrue(Money(100L) < Money(200L))
        assertTrue(Money(200L) > Money(100L))
        assertEquals(0, Money(100L).compareTo(Money(100L)))
    }

    @Test
    fun moneyEncodesAsBareJsonNumberAndRoundTrips() {
        val amount = Money(10_500L)
        val encoded = Json.encodeToString(amount)
        assertEquals("10500", encoded)
        assertEquals(amount, Json.decodeFromString<Money>(encoded))
    }
}
