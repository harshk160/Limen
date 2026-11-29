package io.github.harshk160.limen.data.repository

import io.github.harshk160.limen.core.dto.CreatePaymentResponse
import io.github.harshk160.limen.core.dto.PaymentDto
import io.github.harshk160.limen.core.dto.ReportPaymentRequest
import io.github.harshk160.limen.core.payment.PaymentRepository
import io.github.harshk160.limen.data.BackgroundExecutor
import io.github.harshk160.limen.data.source.remote.LimenApiClient

/**
 * MVP [PaymentRepository] backed by Limen backend UPI-intent + simulated-verification endpoints.
 * Uses `:libs:core` DTOs/enums/Money directly without duplicating domain models (deliberate, ADR-0001).
 */
class RemotePaymentRepository(
    private val apiClient: LimenApiClient,
    private val backgroundExecutor: BackgroundExecutor = BackgroundExecutor.IO,
) : PaymentRepository {
    override suspend fun createPayment(orderId: String): Result<CreatePaymentResponse> =
        backgroundExecutor.execute {
            Result.success(apiClient.createPayment(orderId))
        }

    override suspend fun reportPayment(
        attemptId: String,
        request: ReportPaymentRequest,
    ): Result<PaymentDto> = backgroundExecutor.execute {
        Result.success(apiClient.reportPayment(attemptId, request))
    }

    override suspend fun verifyPayment(attemptId: String): Result<PaymentDto> = backgroundExecutor.execute {
        Result.success(apiClient.simulateVerification(attemptId))
    }

    override suspend fun latestPayment(orderId: String): Result<PaymentDto?> = backgroundExecutor.execute {
        Result.success(apiClient.latestPayment(orderId))
    }
}
