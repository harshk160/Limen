package io.github.harshk160.limen.server.payments.internal

import io.github.harshk160.limen.core.dto.PaymentDto
import io.github.harshk160.limen.core.dto.ReportPaymentRequest
import io.github.harshk160.limen.core.dto.SettlementDto
import io.github.harshk160.limen.server.orders.api.OrderEventListener
import io.github.harshk160.limen.server.payments.api.CreatePaymentResult
import io.github.harshk160.limen.server.payments.api.PaymentService
import io.github.harshk160.limen.server.payments.api.ReportPaymentResult
import io.github.harshk160.limen.server.payments.api.SimulateVerificationResult

/** Temporary Phase 3 wiring skeleton; replaced by InMemoryPaymentStore in Phase 4. */
internal class PaymentsInternal : PaymentService, OrderEventListener {
    override fun createAttempt(
        orderId: String,
        buyerId: String,
    ): CreatePaymentResult = CreatePaymentResult.OrderNotFound

    override fun report(
        attemptId: String,
        buyerId: String,
        request: ReportPaymentRequest,
    ): ReportPaymentResult = ReportPaymentResult.NotFound

    override fun simulateVerification(
        attemptId: String,
        buyerId: String,
    ): SimulateVerificationResult = SimulateVerificationResult.NotFound

    override fun latestForOrder(
        orderId: String,
        buyerId: String,
    ): PaymentDto? = null

    override fun settlementsForShop(shopId: String): List<SettlementDto> = emptyList()
}
