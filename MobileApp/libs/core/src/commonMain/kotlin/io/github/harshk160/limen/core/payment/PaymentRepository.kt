package io.github.harshk160.limen.core.payment

import io.github.harshk160.limen.core.dto.CreatePaymentResponse
import io.github.harshk160.limen.core.dto.PaymentDto
import io.github.harshk160.limen.core.dto.ReportPaymentRequest

/**
 * Payment boundary shared by clients. Backed by UPI intent + simulated verification in the MVP
 * and swappable for a real payment gateway without changing callers (ADR-0001 / payment-flow.md).
 */
interface PaymentRepository {
    suspend fun createPayment(orderId: String): Result<CreatePaymentResponse>

    suspend fun reportPayment(
        attemptId: String,
        request: ReportPaymentRequest,
    ): Result<PaymentDto>

    /** Simulated verification in the MVP; backed by a real payment gateway later. */
    suspend fun verifyPayment(attemptId: String): Result<PaymentDto>

    suspend fun latestPayment(orderId: String): Result<PaymentDto?>
}
