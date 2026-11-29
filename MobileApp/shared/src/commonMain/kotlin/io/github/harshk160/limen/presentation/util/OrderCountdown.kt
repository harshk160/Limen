package io.github.harshk160.limen.presentation.util

import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.dto.OrderDto

/**
 * Pure server-clock countdown helpers shared across Limen screens.
 * Always computes remaining time from the server's [OrderDto.serverNowMillis] plus local
 * monotonic elapsed time since the poll completed — never from the device wall clock alone.
 */
object OrderCountdown {
    private const val MILLIS_PER_SECOND: Long = 1_000L
    private const val SECONDS_PER_MINUTE: Long = 60L
    private const val SHORT_ID_LENGTH: Int = 6

    fun deadlineForOrder(order: OrderDto): Long? = when (order.status) {
        OrderStatus.CREATED -> order.approvalDeadlineMillis
        OrderStatus.APPROVED -> order.paymentDeadlineMillis
        else -> null
    }

    fun remainingMillis(
        deadlineMillis: Long?,
        serverNowMillis: Long,
        localElapsedSincePollMillis: Long,
    ): Long? {
        if (deadlineMillis == null) return null
        val safeElapsed = localElapsedSincePollMillis.coerceAtLeast(0L)
        val estimatedServerNow = serverNowMillis + safeElapsed
        return (deadlineMillis - estimatedServerNow).coerceAtLeast(0L)
    }

    fun remainingMillisForOrder(
        order: OrderDto,
        localElapsedSincePollMillis: Long,
    ): Long? = remainingMillis(
        deadlineMillis = deadlineForOrder(order),
        serverNowMillis = order.serverNowMillis,
        localElapsedSincePollMillis = localElapsedSincePollMillis,
    )

    fun formatMmSs(remainingMillis: Long): String {
        val clamped = remainingMillis.coerceAtLeast(0L)
        val totalSeconds = clamped / MILLIS_PER_SECOND
        val minutes = totalSeconds / SECONDS_PER_MINUTE
        val seconds = totalSeconds % SECONDS_PER_MINUTE
        return "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    }

    fun formatForOrder(
        order: OrderDto,
        localElapsedSincePollMillis: Long,
    ): String? = remainingMillisForOrder(order, localElapsedSincePollMillis)?.let(::formatMmSs)

    fun shortOrderId(orderId: String): String = orderId.takeLast(SHORT_ID_LENGTH)
}
