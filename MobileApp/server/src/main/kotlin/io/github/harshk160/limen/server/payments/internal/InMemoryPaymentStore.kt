package io.github.harshk160.limen.server.payments.internal

import io.github.harshk160.limen.core.domain.PaymentStateMachine
import io.github.harshk160.limen.core.domain.PaymentStatus
import io.github.harshk160.limen.core.domain.ReportedUpiResult
import io.github.harshk160.limen.core.domain.SettlementStateMachine
import io.github.harshk160.limen.core.domain.SettlementStatus
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.dto.PaymentDto
import io.github.harshk160.limen.core.dto.PaymentInstructionsDto
import io.github.harshk160.limen.core.dto.ReportPaymentRequest
import io.github.harshk160.limen.core.dto.SettlementDto
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.server.ServerClock
import io.github.harshk160.limen.server.ServerConfig
import io.github.harshk160.limen.server.orders.api.OrderEventListener
import io.github.harshk160.limen.server.orders.api.OrderService
import io.github.harshk160.limen.server.orders.api.PaymentGateResult
import io.github.harshk160.limen.server.orders.api.TransitionResult
import io.github.harshk160.limen.server.payments.api.CreatePaymentResult
import io.github.harshk160.limen.server.payments.api.PaymentService
import io.github.harshk160.limen.server.payments.api.ReportPaymentResult
import io.github.harshk160.limen.server.payments.api.SimulateVerificationResult
import org.slf4j.LoggerFactory
import java.util.UUID

internal class InMemoryPaymentStore(
    private val orderService: OrderService,
    private val config: ServerConfig,
    private val clock: ServerClock,
) : PaymentService, OrderEventListener {
    private class PaymentRecord(
        val id: String,
        val orderId: String,
        val buyerId: String,
        val amount: Money,
        var status: PaymentStatus,
        var upiTransactionRef: String? = null,
        var requiresAttention: Boolean = false,
        val createdAtMillis: Long,
        var updatedAtMillis: Long,
    )

    private class SettlementRecord(
        val id: String,
        val sequence: Long,
        val orderId: String,
        val shopId: String,
        val amount: Money,
        val status: SettlementStatus,
        val createdAtMillis: Long,
    )

    private val lock = Any()
    private val attemptsById = LinkedHashMap<String, PaymentRecord>()
    private val attemptIdsByOrderId = LinkedHashMap<String, MutableList<String>>()
    private val settlementsByOrderId = LinkedHashMap<String, SettlementRecord>()
    private var nextSettlementSequence = 0L

    override fun createAttempt(
        orderId: String,
        buyerId: String,
    ): CreatePaymentResult = synchronized(lock) {
        val gate = orderService.paymentGate(orderId = orderId, buyerId = buyerId)
        val payable =
            when (gate) {
                is PaymentGateResult.Payable -> gate
                PaymentGateResult.NotFound -> return@synchronized CreatePaymentResult.OrderNotFound
                is PaymentGateResult.NotPayable -> return@synchronized CreatePaymentResult.OrderNotPayable(gate.status)
            }

        val latest = latestRecordLocked(orderId)
        if (latest != null) {
            when (latest.status) {
                PaymentStatus.PENDING -> {
                    return@synchronized CreatePaymentResult.Existing(
                        payment = latest.toDto(),
                        instructions = latest.toInstructions(),
                    )
                }

                PaymentStatus.PAYMENT_REPORTED,
                PaymentStatus.VERIFICATION_PENDING,
                PaymentStatus.UNKNOWN,
                -> {
                    return@synchronized CreatePaymentResult.AttemptInProgress(latest.toDto())
                }

                PaymentStatus.PAYMENT_FAILED -> {
                    // Previous attempt failed; allow creating a fresh attempt below.
                }

                else -> {
                    return@synchronized CreatePaymentResult.AttemptInProgress(latest.toDto())
                }
            }
        }

        val now = clock.nowMillis()
        val record =
            PaymentRecord(
                id = "pay-${UUID.randomUUID()}",
                orderId = orderId,
                buyerId = buyerId,
                amount = payable.amounts.customerPays,
                status = PaymentStatus.CREATED,
                createdAtMillis = now,
                updatedAtMillis = now,
            )
        check(PaymentStateMachine.isAllowed(record.status, PaymentStatus.PENDING)) {
            "Expected CREATED -> PENDING to be allowed by PaymentStateMachine"
        }
        record.status = PaymentStatus.PENDING

        attemptsById[record.id] = record
        attemptIdsByOrderId.getOrPut(orderId) { mutableListOf() }.add(record.id)

        CreatePaymentResult.Created(
            payment = record.toDto(),
            instructions = record.toInstructions(),
        )
    }

    override fun report(
        attemptId: String,
        buyerId: String,
        request: ReportPaymentRequest,
    ): ReportPaymentResult {
        val ref = request.upiTransactionRef
        if (ref != null && ref.length > MAX_UPI_REF_LENGTH) {
            return ReportPaymentResult.InvalidInput("upiTransactionRef must be at most $MAX_UPI_REF_LENGTH characters")
        }
        val note = request.responseNote
        if (note != null && note.length > MAX_RESPONSE_NOTE_LENGTH) {
            return ReportPaymentResult.InvalidInput("responseNote must be at most $MAX_RESPONSE_NOTE_LENGTH characters")
        }

        return synchronized(lock) {
            val record = attemptsById[attemptId] ?: return@synchronized ReportPaymentResult.NotFound
            if (record.buyerId != buyerId) return@synchronized ReportPaymentResult.NotFound

            val targetStatus = mapReportedStatus(request.result)
            if (record.status == targetStatus || !PaymentStateMachine.isAllowed(record.status, targetStatus)) {
                return@synchronized ReportPaymentResult.Unchanged(record.toDto())
            }

            val now = clock.nowMillis()
            record.status = targetStatus
            record.updatedAtMillis = now
            val normalizedRef = ref?.trim()?.takeIf { it.isNotEmpty() }
            if (normalizedRef != null) {
                record.upiTransactionRef = normalizedRef
            }

            if (request.result == ReportedUpiResult.SUCCESS) {
                val gate = orderService.paymentGate(orderId = record.orderId, buyerId = buyerId)
                if (gate !is PaymentGateResult.Payable) {
                    record.requiresAttention = true
                }
            }

            ReportPaymentResult.Updated(record.toDto())
        }
    }

    override fun simulateVerification(
        attemptId: String,
        buyerId: String,
    ): SimulateVerificationResult {
        if (!config.simulatedVerificationEnabled) {
            return SimulateVerificationResult.Disabled
        }

        return synchronized(lock) {
            val record = attemptsById[attemptId] ?: return@synchronized SimulateVerificationResult.NotFound
            if (record.buyerId != buyerId) return@synchronized SimulateVerificationResult.NotFound

            if (record.status == PaymentStatus.VERIFIED) {
                return@synchronized SimulateVerificationResult.AlreadyVerified(record.toDto())
            }
            if (record.status != PaymentStatus.PAYMENT_REPORTED) {
                return@synchronized SimulateVerificationResult.NotReported(record.status)
            }

            when (val gate = orderService.paymentGate(orderId = record.orderId, buyerId = buyerId)) {
                PaymentGateResult.NotFound -> {
                    return@synchronized SimulateVerificationResult.NotFound
                }

                is PaymentGateResult.NotPayable -> {
                    record.requiresAttention = true
                    record.updatedAtMillis = clock.nowMillis()
                    return@synchronized SimulateVerificationResult.OrderNotPayable(gate.status)
                }

                is PaymentGateResult.Payable -> {
                    // Order is payable; transition the order first before finalizing payment.
                }
            }

            when (val orderResult = orderService.onPaymentVerified(record.orderId)) {
                is TransitionResult.Ok -> {
                    check(PaymentStateMachine.isAllowed(record.status, PaymentStatus.VERIFICATION_PENDING)) {
                        "Expected PAYMENT_REPORTED -> VERIFICATION_PENDING to be allowed"
                    }
                    record.status = PaymentStatus.VERIFICATION_PENDING
                    check(PaymentStateMachine.isAllowed(record.status, PaymentStatus.VERIFIED)) {
                        "Expected VERIFICATION_PENDING -> VERIFIED to be allowed"
                    }
                    record.status = PaymentStatus.VERIFIED
                    record.updatedAtMillis = clock.nowMillis()
                    logger.info("Simulated verification completed for payment attempt {}", record.id)
                    SimulateVerificationResult.Verified(record.toDto())
                }

                is TransitionResult.NotAllowed -> {
                    record.requiresAttention = true
                    record.updatedAtMillis = clock.nowMillis()
                    SimulateVerificationResult.OrderNotPayable(orderResult.from)
                }

                TransitionResult.NotFound -> {
                    SimulateVerificationResult.NotFound
                }
            }
        }
    }

    override fun latestForOrder(
        orderId: String,
        buyerId: String,
    ): PaymentDto? = synchronized(lock) {
        val record = latestRecordLocked(orderId) ?: return@synchronized null
        if (record.buyerId != buyerId) return@synchronized null
        record.toDto()
    }

    override fun settlementsForShop(shopId: String): List<SettlementDto> = synchronized(lock) {
        settlementsByOrderId.values
            .filter { it.shopId == shopId }
            .sortedWith(
                compareByDescending<SettlementRecord> { it.createdAtMillis }
                    .thenByDescending { it.sequence },
            )
            .map { it.toDto() }
    }

    override fun onOrderCompleted(order: OrderDto) {
        synchronized(lock) {
            if (order.id in settlementsByOrderId) return
            check(SettlementStateMachine.isAllowed(SettlementStatus.NOT_DUE, SettlementStatus.SETTLEMENT_PENDING)) {
                "Expected NOT_DUE -> SETTLEMENT_PENDING to be allowed by SettlementStateMachine"
            }
            val settlement =
                SettlementRecord(
                    id = "set-${UUID.randomUUID()}",
                    sequence = ++nextSettlementSequence,
                    orderId = order.id,
                    shopId = order.shopId,
                    amount = order.amounts.shopPayable,
                    status = SettlementStatus.SETTLEMENT_PENDING,
                    createdAtMillis = clock.nowMillis(),
                )
            settlementsByOrderId[order.id] = settlement
        }
    }

    override fun onOrderCancelledAfterPayment(order: OrderDto) {
        synchronized(lock) {
            val verifiedAttempt =
                attemptIdsByOrderId[order.id]
                    ?.mapNotNull { attemptsById[it] }
                    ?.lastOrNull { it.status == PaymentStatus.VERIFIED }
                    ?: return

            if (PaymentStateMachine.isAllowed(verifiedAttempt.status, PaymentStatus.REFUND_PENDING)) {
                verifiedAttempt.status = PaymentStatus.REFUND_PENDING
                verifiedAttempt.updatedAtMillis = clock.nowMillis()
            }
        }
    }

    private fun latestRecordLocked(orderId: String): PaymentRecord? =
        attemptIdsByOrderId[orderId]?.lastOrNull()?.let { attemptsById[it] }

    private fun mapReportedStatus(result: ReportedUpiResult): PaymentStatus = when (result) {
        ReportedUpiResult.SUCCESS -> PaymentStatus.PAYMENT_REPORTED
        ReportedUpiResult.FAILURE -> PaymentStatus.PAYMENT_FAILED
        ReportedUpiResult.SUBMITTED,
        ReportedUpiResult.NO_RESPONSE,
        -> PaymentStatus.UNKNOWN
    }

    private fun PaymentRecord.toDto(): PaymentDto = PaymentDto(
        id = id,
        orderId = orderId,
        amount = amount,
        status = status,
        verificationMode = VERIFICATION_MODE_SIMULATED,
        upiTransactionRef = upiTransactionRef,
        requiresAttention = requiresAttention,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
    )

    private fun PaymentRecord.toInstructions(): PaymentInstructionsDto = PaymentInstructionsDto(
        attemptId = id,
        orderId = orderId,
        amount = amount,
        payeeUpiId = config.platformUpiId,
        payeeName = config.platformPayeeName,
        transactionNote = "Limen order ${orderId.takeLast(ORDER_NOTE_SUFFIX_LENGTH)}",
    )

    private fun SettlementRecord.toDto(): SettlementDto = SettlementDto(
        id = id,
        orderId = orderId,
        shopId = shopId,
        amount = amount,
        status = status,
        createdAtMillis = createdAtMillis,
    )

    companion object {
        private val logger = LoggerFactory.getLogger(InMemoryPaymentStore::class.java)

        const val VERIFICATION_MODE_SIMULATED: String = "SIMULATED"
        const val MAX_UPI_REF_LENGTH: Int = 64
        const val MAX_RESPONSE_NOTE_LENGTH: Int = 200
        private const val ORDER_NOTE_SUFFIX_LENGTH: Int = 6
    }
}
