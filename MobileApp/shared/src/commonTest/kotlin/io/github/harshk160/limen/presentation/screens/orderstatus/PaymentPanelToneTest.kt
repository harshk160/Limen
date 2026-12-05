package io.github.harshk160.limen.presentation.screens.orderstatus

import io.github.harshk160.limen.core.domain.PaymentStatus
import io.github.harshk160.limen.core.dto.PaymentDto
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.designsystem.theme.contrastRatio
import io.github.harshk160.limen.designsystem.theme.lightModeAppColors
import io.github.harshk160.limen.designsystem.theme.limenStatusColors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PaymentPanelToneTest {
    private fun payment(
        status: PaymentStatus,
        requiresAttention: Boolean = false,
    ): PaymentDto = PaymentDto(
        id = "pay-1",
        orderId = "ord-1",
        amount = Money(10_500L),
        status = status,
        verificationMode = "SIMULATED",
        upiTransactionRef = null,
        requiresAttention = requiresAttention,
        createdAtMillis = 1_000L,
        updatedAtMillis = 1_000L,
    )

    @Test
    fun paymentStatusesMapToExpectedSemanticTones() {
        assertEquals(PaymentPanelTone.WARNING, mapPaymentTone(payment(PaymentStatus.CREATED)))
        assertEquals(PaymentPanelTone.WARNING, mapPaymentTone(payment(PaymentStatus.PENDING)))
        assertEquals(PaymentPanelTone.WARNING, mapPaymentTone(payment(PaymentStatus.PAYMENT_REPORTED)))
        assertEquals(PaymentPanelTone.WARNING, mapPaymentTone(payment(PaymentStatus.UNKNOWN)))
        assertEquals(PaymentPanelTone.WARNING, mapPaymentTone(payment(PaymentStatus.VERIFICATION_PENDING)))
        assertEquals(PaymentPanelTone.SUCCESS, mapPaymentTone(payment(PaymentStatus.VERIFIED)))
        assertEquals(PaymentPanelTone.SUCCESS, mapPaymentTone(payment(PaymentStatus.REFUNDED)))
        assertEquals(PaymentPanelTone.ERROR, mapPaymentTone(payment(PaymentStatus.PAYMENT_FAILED)))
        assertEquals(PaymentPanelTone.INFO, mapPaymentTone(payment(PaymentStatus.REFUND_PENDING)))
    }

    @Test
    fun requiresAttentionAlwaysMapsToErrorRegardlessOfStatus() {
        PaymentStatus.entries.forEach { status ->
            assertEquals(
                PaymentPanelTone.ERROR,
                mapPaymentTone(payment(status = status, requiresAttention = true)),
                "Expected requiresAttention=true on $status to map to ERROR",
            )
        }
    }

    @Test
    fun mutedLabelAndSecondaryDemoButtonsPassContrastOnEveryPaymentPanelTone() {
        val status = limenStatusColors
        val pairs =
            mapOf(
                PaymentPanelTone.WARNING to status.warning,
                PaymentPanelTone.INFO to status.info,
                PaymentPanelTone.SUCCESS to status.success,
                PaymentPanelTone.ERROR to status.error,
            )

        pairs.forEach { (tone, pair) ->
            val mutedRatio = contrastRatio(lightModeAppColors.text.secondary, pair.container)
            assertTrue(
                mutedRatio >= 4.5,
                "Expected OnSurfaceMuted on $tone container >= 4.5, got $mutedRatio",
            )

            val secondaryButtonRatio = contrastRatio(lightModeAppColors.primary, pair.container)
            assertTrue(
                secondaryButtonRatio >= 4.5,
                "Expected Primary (DEMO outlined button) on $tone container >= 4.5, got $secondaryButtonRatio",
            )
        }
    }
}
