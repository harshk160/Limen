package io.github.harshk160.limen.core.dto

import io.github.harshk160.limen.core.domain.PaymentStatus
import io.github.harshk160.limen.core.domain.ReportedUpiResult
import io.github.harshk160.limen.core.domain.SettlementStatus
import io.github.harshk160.limen.core.money.Money
import kotlinx.serialization.Serializable

@Serializable
data class PaymentDto(
    val id: String,
    val orderId: String,
    val amount: Money,
    val status: PaymentStatus,
    val verificationMode: String,
    val upiTransactionRef: String?,
    val requiresAttention: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

@Serializable
data class PaymentInstructionsDto(
    val attemptId: String,
    val orderId: String,
    val amount: Money,
    val payeeUpiId: String,
    val payeeName: String,
    val transactionNote: String,
)

@Serializable
data class CreatePaymentResponse(
    val payment: PaymentDto,
    val instructions: PaymentInstructionsDto,
)

@Serializable
data class ReportPaymentRequest(
    val result: ReportedUpiResult,
    val upiTransactionRef: String? = null,
    val responseNote: String? = null,
)

@Serializable
data class SettlementDto(
    val id: String,
    val orderId: String,
    val shopId: String,
    val amount: Money,
    val status: SettlementStatus,
    val createdAtMillis: Long,
)
