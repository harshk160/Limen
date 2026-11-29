package io.github.harshk160.limen.core.payment

import io.github.harshk160.limen.core.domain.PaymentStatus
import io.github.harshk160.limen.core.domain.ReportedUpiResult
import io.github.harshk160.limen.core.dto.CreatePaymentResponse
import io.github.harshk160.limen.core.dto.PaymentDto
import io.github.harshk160.limen.core.dto.PaymentInstructionsDto
import io.github.harshk160.limen.core.dto.ReportPaymentRequest
import io.github.harshk160.limen.core.money.Money
import kotlin.coroutines.Continuation
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PaymentRepositoryTest {
    private class FakePaymentRepository : PaymentRepository {
        private var current: PaymentDto? = null

        override suspend fun createPayment(orderId: String): Result<CreatePaymentResponse> {
            val payment =
                PaymentDto(
                    id = "pay-fake-1",
                    orderId = orderId,
                    amount = Money(16_800L),
                    status = PaymentStatus.PENDING,
                    verificationMode = "SIMULATED",
                    upiTransactionRef = null,
                    requiresAttention = false,
                    createdAtMillis = 1_000L,
                    updatedAtMillis = 1_000L,
                )
            current = payment
            return Result.success(
                CreatePaymentResponse(
                    payment = payment,
                    instructions =
                    PaymentInstructionsDto(
                        attemptId = payment.id,
                        orderId = orderId,
                        amount = payment.amount,
                        payeeUpiId = "demo@upi",
                        payeeName = "Limen",
                        transactionNote = "Limen order 123456",
                    ),
                ),
            )
        }

        override suspend fun reportPayment(
            attemptId: String,
            request: ReportPaymentRequest,
        ): Result<PaymentDto> {
            val updated =
                checkNotNull(current).copy(
                    status = PaymentStatus.PAYMENT_REPORTED,
                    upiTransactionRef = request.upiTransactionRef,
                    updatedAtMillis = 2_000L,
                )
            current = updated
            return Result.success(updated)
        }

        override suspend fun verifyPayment(attemptId: String): Result<PaymentDto> {
            val verified =
                checkNotNull(current).copy(
                    status = PaymentStatus.VERIFIED,
                    updatedAtMillis = 3_000L,
                )
            current = verified
            return Result.success(verified)
        }

        override suspend fun latestPayment(orderId: String): Result<PaymentDto?> = Result.success(current?.takeIf { it.orderId == orderId })
    }

    private fun <T> runSuspend(block: suspend () -> T): T {
        var outcome: Result<T>? = null
        block.startCoroutine(
            object : Continuation<T> {
                override val context: CoroutineContext = EmptyCoroutineContext

                override fun resumeWith(result: Result<T>) {
                    outcome = result
                }
            },
        )
        return checkNotNull(outcome).getOrThrow()
    }

    @Test
    fun fakeImplementationExercisesAllPaymentRepositoryMethodsFromCommonCode() {
        val repo: PaymentRepository = FakePaymentRepository()

        assertNull(runSuspend { repo.latestPayment("ord-123456") }.getOrThrow())

        val created = runSuspend { repo.createPayment("ord-123456") }.getOrThrow()
        assertEquals(PaymentStatus.PENDING, created.payment.status)
        assertEquals(Money(16_800L), created.instructions.amount)

        val reported =
            runSuspend {
                repo.reportPayment(
                    created.payment.id,
                    ReportPaymentRequest(ReportedUpiResult.SUCCESS, upiTransactionRef = "UTR-1"),
                )
            }.getOrThrow()
        assertEquals(PaymentStatus.PAYMENT_REPORTED, reported.status)
        assertEquals("UTR-1", reported.upiTransactionRef)

        val verified = runSuspend { repo.verifyPayment(created.payment.id) }.getOrThrow()
        assertEquals(PaymentStatus.VERIFIED, verified.status)

        val latest = runSuspend { repo.latestPayment("ord-123456") }.getOrThrow()
        assertEquals(verified, latest)
    }
}
