package io.github.harshk160.limen.core.domain

import kotlinx.serialization.Serializable

@Serializable
enum class UserRole {
    BUYER,
    SELLER,
}

@Serializable
enum class OrderStatus {
    CREATED,
    APPROVED,
    PAYMENT_CONFIRMED,
    PREPARING,
    READY,
    COMPLETED,
    REJECTED,
    APPROVAL_TIMED_OUT,
    PAYMENT_TIMED_OUT,
    CANCELLED,
}

@Serializable
enum class PaymentStatus {
    CREATED,
    PENDING,
    PAYMENT_REPORTED,
    VERIFICATION_PENDING,
    VERIFIED,
    PAYMENT_FAILED,
    UNKNOWN,
    REFUND_PENDING,
    REFUNDED,
}

@Serializable
enum class SettlementStatus {
    NOT_DUE,
    SETTLEMENT_PENDING,
    SETTLED,
}

@Serializable
enum class TransitionActor {
    BUYER,
    SELLER,
    SYSTEM,
}

@Serializable
enum class OrderListSection {
    ACTIVE,
    COMPLETED,
    TIMED_OUT,
}

fun OrderStatus.listSection(): OrderListSection =
    when (this) {
        OrderStatus.CREATED,
        OrderStatus.APPROVED,
        OrderStatus.PAYMENT_CONFIRMED,
        OrderStatus.PREPARING,
        OrderStatus.READY,
        -> OrderListSection.ACTIVE

        OrderStatus.COMPLETED -> OrderListSection.COMPLETED

        OrderStatus.APPROVAL_TIMED_OUT,
        OrderStatus.PAYMENT_TIMED_OUT,
        OrderStatus.REJECTED,
        OrderStatus.CANCELLED,
        -> OrderListSection.TIMED_OUT
    }
