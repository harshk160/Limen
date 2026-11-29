package io.github.harshk160.limen.server.payments.api

import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.PaymentStatus
import io.github.harshk160.limen.core.dto.PaymentDto
import io.github.harshk160.limen.core.dto.PaymentInstructionsDto
import io.github.harshk160.limen.core.dto.ReportPaymentRequest
import io.github.harshk160.limen.core.dto.SettlementDto

sealed interface CreatePaymentResult {
    data class Created(
        val payment: PaymentDto,
        val instructions: PaymentInstructionsDto,
    ) : CreatePaymentResult

    data class Existing(
        val payment: PaymentDto,
        val instructions: PaymentInstructionsDto,
    ) : CreatePaymentResult

    data object OrderNotFound : CreatePaymentResult

    data class OrderNotPayable(
        val orderStatus: OrderStatus,
    ) : CreatePaymentResult

    data class AttemptInProgress(
        val payment: PaymentDto,
    ) : CreatePaymentResult
}

sealed interface ReportPaymentResult {
    data class Updated(
        val payment: PaymentDto,
    ) : ReportPaymentResult

    data class Unchanged(
        val payment: PaymentDto,
    ) : ReportPaymentResult

    data class InvalidInput(
        val reason: String,
    ) : ReportPaymentResult

    data object NotFound : ReportPaymentResult
}

sealed interface SimulateVerificationResult {
    data class Verified(
        val payment: PaymentDto,
    ) : SimulateVerificationResult

    data class AlreadyVerified(
        val payment: PaymentDto,
    ) : SimulateVerificationResult

    data class NotReported(
        val status: PaymentStatus,
    ) : SimulateVerificationResult

    data class OrderNotPayable(
        val orderStatus: OrderStatus,
    ) : SimulateVerificationResult

    data object Disabled : SimulateVerificationResult

    data object NotFound : SimulateVerificationResult
}

interface PaymentService {
    fun createAttempt(
        orderId: String,
        buyerId: String,
    ): CreatePaymentResult

    fun report(
        attemptId: String,
        buyerId: String,
        request: ReportPaymentRequest,
    ): ReportPaymentResult

    fun simulateVerification(
        attemptId: String,
        buyerId: String,
    ): SimulateVerificationResult

    fun latestForOrder(
        orderId: String,
        buyerId: String,
    ): PaymentDto?

    fun settlementsForShop(shopId: String): List<SettlementDto>
}
