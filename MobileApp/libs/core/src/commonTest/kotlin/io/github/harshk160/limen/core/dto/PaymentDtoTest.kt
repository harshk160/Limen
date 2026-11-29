package io.github.harshk160.limen.core.dto

import io.github.harshk160.limen.core.domain.PaymentStatus
import io.github.harshk160.limen.core.domain.ReportedUpiResult
import io.github.harshk160.limen.core.domain.SettlementStatus
import io.github.harshk160.limen.core.money.Money
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PaymentDtoTest {
    @Test
    fun reportedUpiResultRoundTripsAllValues() {
        for (value in ReportedUpiResult.entries) {
            val encoded = Json.encodeToString(value)
            assertEquals(value, Json.decodeFromString<ReportedUpiResult>(encoded))
        }
    }

    @Test
    fun createPaymentResponseAndPaymentDtoRoundTripThroughJson() {
        val payment =
            PaymentDto(
                id = "pay-1",
                orderId = "ord-123456",
                amount = Money(16_800L),
                status = PaymentStatus.PENDING,
                verificationMode = "SIMULATED",
                upiTransactionRef = null,
                requiresAttention = false,
                createdAtMillis = 1_000_000L,
                updatedAtMillis = 1_000_000L,
            )
        val instructions =
            PaymentInstructionsDto(
                attemptId = "pay-1",
                orderId = "ord-123456",
                amount = Money(16_800L),
                payeeUpiId = "demo@upi",
                payeeName = "Limen",
                transactionNote = "Limen order 123456",
            )
        val response = CreatePaymentResponse(payment = payment, instructions = instructions)

        val encoded = Json.encodeToString(response)
        assertTrue(encoded.contains(""""amount":16800"""))
        val decoded = Json.decodeFromString<CreatePaymentResponse>(encoded)
        assertEquals(response, decoded)
        assertNull(decoded.payment.upiTransactionRef)
    }

    @Test
    fun reportPaymentRequestAndSettlementDtoRoundTripThroughJson() {
        val minimalReport = Json.decodeFromString<ReportPaymentRequest>("""{"result":"NO_RESPONSE"}""")
        assertEquals(ReportedUpiResult.NO_RESPONSE, minimalReport.result)
        assertNull(minimalReport.upiTransactionRef)
        assertNull(minimalReport.responseNote)

        val fullReport =
            ReportPaymentRequest(
                result = ReportedUpiResult.SUCCESS,
                upiTransactionRef = "UTR123456789",
                responseNote = "Paid via UPI app",
            )
        assertEquals(fullReport, Json.decodeFromString<ReportPaymentRequest>(Json.encodeToString(fullReport)))

        val settlement =
            SettlementDto(
                id = "set-1",
                orderId = "ord-123456",
                shopId = "shop-1",
                amount = Money(16_000L),
                status = SettlementStatus.SETTLEMENT_PENDING,
                createdAtMillis = 2_000_000L,
            )
        val encodedSettlement = Json.encodeToString(settlement)
        assertTrue(encodedSettlement.contains(""""amount":16000"""))
        assertEquals(settlement, Json.decodeFromString<SettlementDto>(encodedSettlement))
    }
}
