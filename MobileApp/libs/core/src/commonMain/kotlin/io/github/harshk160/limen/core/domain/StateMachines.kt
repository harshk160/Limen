package io.github.harshk160.limen.core.domain

object OrderStateMachine {
    private data class Transition(
        val from: OrderStatus,
        val to: OrderStatus,
        val actor: TransitionActor,
    )

    private val allowedTransitions: Set<Transition> =
        setOf(
            Transition(OrderStatus.CREATED, OrderStatus.APPROVED, TransitionActor.SELLER),
            Transition(OrderStatus.CREATED, OrderStatus.REJECTED, TransitionActor.SELLER),
            Transition(OrderStatus.CREATED, OrderStatus.APPROVAL_TIMED_OUT, TransitionActor.SYSTEM),
            Transition(OrderStatus.CREATED, OrderStatus.CANCELLED, TransitionActor.BUYER),
            Transition(OrderStatus.APPROVED, OrderStatus.PAYMENT_CONFIRMED, TransitionActor.SYSTEM),
            Transition(OrderStatus.APPROVED, OrderStatus.PAYMENT_TIMED_OUT, TransitionActor.SYSTEM),
            Transition(OrderStatus.APPROVED, OrderStatus.CANCELLED, TransitionActor.BUYER),
            Transition(OrderStatus.PAYMENT_CONFIRMED, OrderStatus.PREPARING, TransitionActor.SELLER),
            Transition(OrderStatus.PAYMENT_CONFIRMED, OrderStatus.CANCELLED, TransitionActor.SELLER),
            Transition(OrderStatus.PREPARING, OrderStatus.READY, TransitionActor.SELLER),
            Transition(OrderStatus.PREPARING, OrderStatus.CANCELLED, TransitionActor.SELLER),
            Transition(OrderStatus.READY, OrderStatus.COMPLETED, TransitionActor.SELLER),
        )

    private val terminalStatuses: Set<OrderStatus> =
        setOf(
            OrderStatus.REJECTED,
            OrderStatus.APPROVAL_TIMED_OUT,
            OrderStatus.PAYMENT_TIMED_OUT,
            OrderStatus.CANCELLED,
            OrderStatus.COMPLETED,
        )

    fun isAllowed(
        from: OrderStatus,
        to: OrderStatus,
        actor: TransitionActor,
    ): Boolean = Transition(from, to, actor) in allowedTransitions

    fun allowedNext(from: OrderStatus): Set<OrderStatus> =
        allowedTransitions.filter { it.from == from }.mapTo(mutableSetOf()) { it.to }

    fun isTerminal(status: OrderStatus): Boolean = status in terminalStatuses
}

object PaymentStateMachine {
    private val allowedTransitions: Set<Pair<PaymentStatus, PaymentStatus>> =
        setOf(
            PaymentStatus.CREATED to PaymentStatus.PENDING,
            PaymentStatus.PENDING to PaymentStatus.PAYMENT_REPORTED,
            PaymentStatus.PENDING to PaymentStatus.PAYMENT_FAILED,
            PaymentStatus.PENDING to PaymentStatus.UNKNOWN,
            PaymentStatus.UNKNOWN to PaymentStatus.PAYMENT_REPORTED,
            PaymentStatus.UNKNOWN to PaymentStatus.PAYMENT_FAILED,
            PaymentStatus.PAYMENT_REPORTED to PaymentStatus.VERIFICATION_PENDING,
            PaymentStatus.VERIFICATION_PENDING to PaymentStatus.VERIFIED,
            PaymentStatus.VERIFIED to PaymentStatus.REFUND_PENDING,
            PaymentStatus.REFUND_PENDING to PaymentStatus.REFUNDED,
        )

    private val terminalStatuses: Set<PaymentStatus> =
        setOf(
            PaymentStatus.PAYMENT_FAILED,
            PaymentStatus.REFUNDED,
        )

    fun isAllowed(
        from: PaymentStatus,
        to: PaymentStatus,
    ): Boolean = (from to to) in allowedTransitions

    fun allowedNext(from: PaymentStatus): Set<PaymentStatus> =
        allowedTransitions.filter { it.first == from }.mapTo(mutableSetOf()) { it.second }

    fun isTerminal(status: PaymentStatus): Boolean = status in terminalStatuses
}

object SettlementStateMachine {
    private val allowedTransitions: Set<Pair<SettlementStatus, SettlementStatus>> =
        setOf(
            SettlementStatus.NOT_DUE to SettlementStatus.SETTLEMENT_PENDING,
            SettlementStatus.SETTLEMENT_PENDING to SettlementStatus.SETTLED,
        )

    private val terminalStatuses: Set<SettlementStatus> = setOf(SettlementStatus.SETTLED)

    fun isAllowed(
        from: SettlementStatus,
        to: SettlementStatus,
    ): Boolean = (from to to) in allowedTransitions

    fun allowedNext(from: SettlementStatus): Set<SettlementStatus> =
        allowedTransitions.filter { it.first == from }.mapTo(mutableSetOf()) { it.second }

    fun isTerminal(status: SettlementStatus): Boolean = status in terminalStatuses
}
