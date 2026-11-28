package io.github.harshk160.limen.core.money

import kotlinx.serialization.Serializable
import kotlin.jvm.JvmInline

@Serializable
@JvmInline
value class Money(val paise: Long) : Comparable<Money> {
    init {
        require(paise >= 0L) { "Money paise must be non-negative, got $paise" }
    }

    operator fun plus(other: Money): Money {
        if (paise > Long.MAX_VALUE - other.paise) {
            throw ArithmeticException("Money addition overflow: $paise + ${other.paise}")
        }
        return Money(paise + other.paise)
    }

    operator fun minus(other: Money): Money {
        require(paise >= other.paise) {
            "Money subtraction cannot be negative: $paise - ${other.paise}"
        }
        return Money(paise - other.paise)
    }

    operator fun times(quantity: Int): Money {
        require(quantity >= 0) { "Quantity must be non-negative, got $quantity" }
        if (paise == 0L || quantity == 0) return ZERO
        val qtyLong = quantity.toLong()
        if (paise > Long.MAX_VALUE / qtyLong) {
            throw ArithmeticException("Money multiplication overflow: $paise * $quantity")
        }
        return Money(paise * qtyLong)
    }

    fun multiplyByBasisPoints(bps: Int): Money {
        require(bps in 0..BASIS_POINTS_DENOMINATOR) {
            "Basis points must be in 0..$BASIS_POINTS_DENOMINATOR, got $bps"
        }
        if (paise == 0L || bps == 0) return ZERO
        val bpsLong = bps.toLong()
        val wholeQuotient = paise / BASIS_POINTS_DENOMINATOR_LONG
        if (wholeQuotient > Long.MAX_VALUE / bpsLong) {
            throw ArithmeticException("Money basis-point multiplication overflow: $paise * $bps bps")
        }
        val whole = wholeQuotient * bpsLong
        val frac = ((paise % BASIS_POINTS_DENOMINATOR_LONG) * bpsLong + HALF_BASIS_POINTS_LONG) /
            BASIS_POINTS_DENOMINATOR_LONG
        if (whole > Long.MAX_VALUE - frac) {
            throw ArithmeticException("Money basis-point addition overflow: $whole + $frac")
        }
        return Money(whole + frac)
    }

    override fun compareTo(other: Money): Int = paise.compareTo(other.paise)

    fun format(): String {
        val rupees = paise / PAISE_PER_RUPEE
        val remPaise = (paise % PAISE_PER_RUPEE).toString().padStart(2, '0')
        return "\u20B9$rupees.$remPaise"
    }

    companion object {
        private const val PAISE_PER_RUPEE = 100L
        private const val BASIS_POINTS_DENOMINATOR = 10_000
        private const val BASIS_POINTS_DENOMINATOR_LONG = 10_000L
        private const val HALF_BASIS_POINTS_LONG = 5_000L

        val ZERO: Money = Money(0L)
    }
}
