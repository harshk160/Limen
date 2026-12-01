package io.github.harshk160.limen.presentation.screens.orderstatus

import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.presentation.util.OrderCountdown

enum class OrderProgressStep {
    ORDER_PLACED,
    SHOP_APPROVED,
    PAID,
    PREPARING,
    READY_FOR_PICKUP,
    PICKED_UP,
}

enum class OrderTerminalFailure {
    REJECTED,
    APPROVAL_TIMED_OUT,
    PAYMENT_TIMED_OUT,
    CANCELLED,
}

sealed interface OrderProgressDisplay {
    data class Stepper(
        val currentStepIndex: Int,
        val allCompleted: Boolean,
    ) : OrderProgressDisplay

    data class FailureCard(
        val failure: OrderTerminalFailure,
    ) : OrderProgressDisplay
}

fun mapOrderStatusToProgress(status: OrderStatus): OrderProgressDisplay = when (status) {
    OrderStatus.CREATED ->
        OrderProgressDisplay.Stepper(
            currentStepIndex = OrderProgressStep.ORDER_PLACED.ordinal,
            allCompleted = false,
        )

    OrderStatus.APPROVED ->
        OrderProgressDisplay.Stepper(
            currentStepIndex = OrderProgressStep.SHOP_APPROVED.ordinal,
            allCompleted = false,
        )

    OrderStatus.PAYMENT_CONFIRMED ->
        OrderProgressDisplay.Stepper(
            currentStepIndex = OrderProgressStep.PAID.ordinal,
            allCompleted = false,
        )

    OrderStatus.PREPARING ->
        OrderProgressDisplay.Stepper(
            currentStepIndex = OrderProgressStep.PREPARING.ordinal,
            allCompleted = false,
        )

    OrderStatus.READY ->
        OrderProgressDisplay.Stepper(
            currentStepIndex = OrderProgressStep.READY_FOR_PICKUP.ordinal,
            allCompleted = false,
        )

    OrderStatus.COMPLETED ->
        OrderProgressDisplay.Stepper(
            currentStepIndex = OrderProgressStep.PICKED_UP.ordinal,
            allCompleted = true,
        )

    OrderStatus.REJECTED -> OrderProgressDisplay.FailureCard(OrderTerminalFailure.REJECTED)
    OrderStatus.APPROVAL_TIMED_OUT -> OrderProgressDisplay.FailureCard(OrderTerminalFailure.APPROVAL_TIMED_OUT)
    OrderStatus.PAYMENT_TIMED_OUT -> OrderProgressDisplay.FailureCard(OrderTerminalFailure.PAYMENT_TIMED_OUT)
    OrderStatus.CANCELLED -> OrderProgressDisplay.FailureCard(OrderTerminalFailure.CANCELLED)
}

fun isTerminalOrderStatus(status: OrderStatus): Boolean = when (status) {
    OrderStatus.COMPLETED,
    OrderStatus.REJECTED,
    OrderStatus.APPROVAL_TIMED_OUT,
    OrderStatus.PAYMENT_TIMED_OUT,
    OrderStatus.CANCELLED,
    -> true

    OrderStatus.CREATED,
    OrderStatus.APPROVED,
    OrderStatus.PAYMENT_CONFIRMED,
    OrderStatus.PREPARING,
    OrderStatus.READY,
    -> false
}

sealed interface OrderStatusActionMessage {
    data object OrderJustChanged : OrderStatusActionMessage
    data object NetworkError : OrderStatusActionMessage
    data class ServerMessage(val message: String) : OrderStatusActionMessage
}

data class OrderStatusUiState(
    val orderId: String,
    val isLoading: Boolean = true,
    val order: OrderDto? = null,
    val pickupOtp: String? = null,
    val countdownText: String? = null,
    val isServerUnreachable: Boolean = false,
    val isNotFound: Boolean = false,
    val isCancelConfirmationVisible: Boolean = false,
    val isCancelling: Boolean = false,
    val actionMessage: OrderStatusActionMessage? = null,
) {
    val shortOrderNumber: String
        get() = "#${OrderCountdown.shortOrderId(order?.id ?: orderId)}"

    val progressDisplay: OrderProgressDisplay?
        get() = order?.status?.let(::mapOrderStatusToProgress)

    val canCancel: Boolean
        get() =
            !isNotFound &&
                (order?.status == OrderStatus.CREATED || order?.status == OrderStatus.APPROVED)

    val showPaymentPlaceholder: Boolean
        get() = order?.status == OrderStatus.APPROVED

    val isPayWithUpiEnabled: Boolean
        get() = false

    val isOtpCardVisible: Boolean
        get() = order?.status == OrderStatus.READY && !pickupOtp.isNullOrBlank()

    val isTerminalFailure: Boolean
        get() = progressDisplay is OrderProgressDisplay.FailureCard

    override fun toString(): String =
        "OrderStatusUiState(orderId=$orderId, isLoading=$isLoading, order=$order, " +
            "pickupOtp=${if (pickupOtp != null) "<redacted>" else "null"}, " +
            "countdownText=$countdownText, isServerUnreachable=$isServerUnreachable, " +
            "isNotFound=$isNotFound, isCancelConfirmationVisible=$isCancelConfirmationVisible, " +
            "isCancelling=$isCancelling, actionMessage=$actionMessage)"
}

sealed interface OrderStatusUiEvent {
    data object CancelRequested : OrderStatusUiEvent
    data object CancelDismissed : OrderStatusUiEvent
    data object CancelConfirmed : OrderStatusUiEvent
    data object DismissActionMessage : OrderStatusUiEvent
}
