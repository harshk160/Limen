package io.github.harshk160.limen.presentation.screens.orderstatus

import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.PaymentStatus
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.dto.PaymentDto
import io.github.harshk160.limen.payment.UpiLauncher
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

enum class PaymentPanelKind {
    LATE_PAYMENT_ATTENTION,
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

enum class PaymentPanelTone {
    WARNING,
    INFO,
    SUCCESS,
    ERROR,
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

fun mapPaymentToPanelKind(payment: PaymentDto): PaymentPanelKind = if (payment.requiresAttention) {
    PaymentPanelKind.LATE_PAYMENT_ATTENTION
} else {
    when (payment.status) {
        PaymentStatus.CREATED -> PaymentPanelKind.CREATED
        PaymentStatus.PENDING -> PaymentPanelKind.PENDING
        PaymentStatus.PAYMENT_REPORTED -> PaymentPanelKind.PAYMENT_REPORTED
        PaymentStatus.VERIFICATION_PENDING -> PaymentPanelKind.VERIFICATION_PENDING
        PaymentStatus.VERIFIED -> PaymentPanelKind.VERIFIED
        PaymentStatus.PAYMENT_FAILED -> PaymentPanelKind.PAYMENT_FAILED
        PaymentStatus.UNKNOWN -> PaymentPanelKind.UNKNOWN
        PaymentStatus.REFUND_PENDING -> PaymentPanelKind.REFUND_PENDING
        PaymentStatus.REFUNDED -> PaymentPanelKind.REFUNDED
    }
}

fun mapPaymentPanelTone(kind: PaymentPanelKind): PaymentPanelTone = when (kind) {
    PaymentPanelKind.CREATED,
    PaymentPanelKind.PENDING,
    PaymentPanelKind.PAYMENT_REPORTED,
    PaymentPanelKind.VERIFICATION_PENDING,
    PaymentPanelKind.UNKNOWN,
    -> PaymentPanelTone.WARNING

    PaymentPanelKind.VERIFIED,
    PaymentPanelKind.REFUNDED,
    -> PaymentPanelTone.SUCCESS

    PaymentPanelKind.PAYMENT_FAILED,
    PaymentPanelKind.LATE_PAYMENT_ATTENTION,
    -> PaymentPanelTone.ERROR

    PaymentPanelKind.REFUND_PENDING -> PaymentPanelTone.INFO
}

fun mapPaymentTone(payment: PaymentDto): PaymentPanelTone =
    mapPaymentPanelTone(mapPaymentToPanelKind(payment))

sealed interface OrderStatusActionMessage {
    data object OrderJustChanged : OrderStatusActionMessage
    data object NetworkError : OrderStatusActionMessage
    data class ServerMessage(val message: String) : OrderStatusActionMessage
}

sealed interface PaymentErrorMessage {
    data object AttemptInProgress : PaymentErrorMessage
    data object OrderNotPayable : PaymentErrorMessage
    data object NotReported : PaymentErrorMessage
    data object VerificationDisabled : PaymentErrorMessage
    data object NetworkError : PaymentErrorMessage
    data class ServerMessage(val message: String) : PaymentErrorMessage
}

data class OrderStatusUiState(
    val orderId: String,
    val isLoading: Boolean = true,
    val order: OrderDto? = null,
    val pickupOtp: String? = null,
    val countdownText: String? = null,
    val remainingCountdownMillis: Long? = null,
    val payment: PaymentDto? = null,
    val isPaymentActionInFlight: Boolean = false,
    val noUpiAppAttemptId: String? = null,
    val isDidNotPayConfirmationVisible: Boolean = false,
    val paymentError: PaymentErrorMessage? = null,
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

    val hasPaymentTimeLeft: Boolean
        get() {
            val currentOrder = order ?: return false
            if (currentOrder.status != OrderStatus.APPROVED) return false
            val remaining =
                remainingCountdownMillis
                    ?: OrderCountdown.remainingMillisForOrder(currentOrder, localElapsedSincePollMillis = 0L)
            return (remaining ?: 0L) > 0L
        }

    val showPayWithUpiButton: Boolean
        get() {
            if (order?.status != OrderStatus.APPROVED) return false
            val currentPayment = payment ?: return true
            if (currentPayment.requiresAttention) return false
            return currentPayment.status == PaymentStatus.CREATED || currentPayment.status == PaymentStatus.PENDING
        }

    val isPayWithUpiEnabled: Boolean
        get() = order?.status == OrderStatus.APPROVED && hasPaymentTimeLeft && !isPaymentActionInFlight

    val formattedPayAmount: String?
        get() = order?.amounts?.customerPays?.format()

    val paymentPanelKind: PaymentPanelKind?
        get() = payment?.let(::mapPaymentToPanelKind)

    val showDemoVerifyButton: Boolean
        get() = paymentPanelKind == PaymentPanelKind.PAYMENT_REPORTED

    val showDidNotPayRecovery: Boolean
        get() =
            (paymentPanelKind == PaymentPanelKind.PENDING || paymentPanelKind == PaymentPanelKind.UNKNOWN) &&
                order?.status == OrderStatus.APPROVED

    val isTryAgainEnabled: Boolean
        get() =
            paymentPanelKind == PaymentPanelKind.PAYMENT_FAILED &&
                order?.status == OrderStatus.APPROVED &&
                hasPaymentTimeLeft &&
                !isPaymentActionInFlight

    val verificationModeLabel: String?
        get() = payment?.let { "Verification mode: ${it.verificationMode} (demo)" }

    val isNoUpiAppDialogVisible: Boolean
        get() = noUpiAppAttemptId != null

    val isOtpCardVisible: Boolean
        get() = order?.status == OrderStatus.READY && !pickupOtp.isNullOrBlank()

    val isTerminalFailure: Boolean
        get() = progressDisplay is OrderProgressDisplay.FailureCard

    override fun toString(): String = "OrderStatusUiState(orderId=$orderId, isLoading=$isLoading, order=$order, " +
        "pickupOtp=${if (pickupOtp != null) "<redacted>" else "null"}, " +
        "countdownText=$countdownText, remainingCountdownMillis=$remainingCountdownMillis, " +
        "payment=$payment, isPaymentActionInFlight=$isPaymentActionInFlight, " +
        "noUpiAppAttemptId=$noUpiAppAttemptId, " +
        "isDidNotPayConfirmationVisible=$isDidNotPayConfirmationVisible, " +
        "paymentError=$paymentError, " +
        "isServerUnreachable=$isServerUnreachable, isNotFound=$isNotFound, " +
        "isCancelConfirmationVisible=$isCancelConfirmationVisible, " +
        "isCancelling=$isCancelling, actionMessage=$actionMessage)"
}

sealed interface OrderStatusUiEvent {
    data object CancelRequested : OrderStatusUiEvent
    data object CancelDismissed : OrderStatusUiEvent
    data object CancelConfirmed : OrderStatusUiEvent
    data object DismissActionMessage : OrderStatusUiEvent
    data class PayWithUpi(val launcher: UpiLauncher?) : OrderStatusUiEvent
    data object DismissNoUpiAppDialog : OrderStatusUiEvent
    data object ConfirmDemoUpiPayment : OrderStatusUiEvent
    data object CheckPaymentStatus : OrderStatusUiEvent
    data object SelfReportPaymentCompleted : OrderStatusUiEvent
    data object DidNotPayRequested : OrderStatusUiEvent
    data object DidNotPayDismissed : OrderStatusUiEvent
    data object DidNotPayConfirmed : OrderStatusUiEvent
    data object SimulateBankVerification : OrderStatusUiEvent
    data object DismissPaymentError : OrderStatusUiEvent
}
