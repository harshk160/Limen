package io.github.harshk160.limen.core.domain

data class TimeoutPolicy(
    val approvalWindowMillis: Long = 180_000L,
    val paymentWindowMillis: Long = 300_000L,
) {
    init {
        require(approvalWindowMillis > 0L) { "approvalWindowMillis must be positive" }
        require(paymentWindowMillis > 0L) { "paymentWindowMillis must be positive" }
    }
}

fun expiredStatus(
    status: OrderStatus,
    statusSinceMillis: Long,
    nowMillis: Long,
    policy: TimeoutPolicy = TimeoutPolicy(),
): OrderStatus? {
    val elapsed = nowMillis - statusSinceMillis
    return when (status) {
        OrderStatus.CREATED ->
            if (elapsed >= policy.approvalWindowMillis) OrderStatus.APPROVAL_TIMED_OUT else null

        OrderStatus.APPROVED ->
            if (elapsed >= policy.paymentWindowMillis) OrderStatus.PAYMENT_TIMED_OUT else null

        else -> null
    }
}

fun canStartPayment(
    status: OrderStatus,
    statusSinceMillis: Long,
    nowMillis: Long,
    policy: TimeoutPolicy = TimeoutPolicy(),
): Boolean = status == OrderStatus.APPROVED && expiredStatus(status, statusSinceMillis, nowMillis, policy) == null
