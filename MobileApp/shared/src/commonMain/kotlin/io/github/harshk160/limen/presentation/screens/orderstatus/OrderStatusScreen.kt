package io.github.harshk160.limen.presentation.screens.orderstatus

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.core.money.OrderLine
import io.github.harshk160.limen.core.money.calculateOrderAmounts
import io.github.harshk160.limen.designsystem.components.Divider
import io.github.harshk160.limen.designsystem.theme.AppTheme
import io.github.harshk160.limen.generated.resources.Res
import io.github.harshk160.limen.generated.resources.buyer_back
import io.github.harshk160.limen.generated.resources.buyer_cart_error_network
import io.github.harshk160.limen.generated.resources.buyer_cart_platform_fee
import io.github.harshk160.limen.generated.resources.buyer_cart_subtotal
import io.github.harshk160.limen.generated.resources.buyer_cart_total
import io.github.harshk160.limen.generated.resources.buyer_order_cancel_button
import io.github.harshk160.limen.generated.resources.buyer_order_cancel_dialog_confirm
import io.github.harshk160.limen.generated.resources.buyer_order_cancel_dialog_title
import io.github.harshk160.limen.generated.resources.buyer_order_cancelling
import io.github.harshk160.limen.generated.resources.buyer_order_failure_approval_timeout
import io.github.harshk160.limen.generated.resources.buyer_order_failure_cancelled
import io.github.harshk160.limen.generated.resources.buyer_order_failure_payment_timeout
import io.github.harshk160.limen.generated.resources.buyer_order_failure_rejected
import io.github.harshk160.limen.generated.resources.buyer_order_line_qty
import io.github.harshk160.limen.generated.resources.buyer_order_msg_approved
import io.github.harshk160.limen.generated.resources.buyer_order_msg_approved_no_timer
import io.github.harshk160.limen.generated.resources.buyer_order_msg_completed
import io.github.harshk160.limen.generated.resources.buyer_order_msg_created
import io.github.harshk160.limen.generated.resources.buyer_order_msg_created_no_timer
import io.github.harshk160.limen.generated.resources.buyer_order_msg_payment_confirmed
import io.github.harshk160.limen.generated.resources.buyer_order_msg_preparing
import io.github.harshk160.limen.generated.resources.buyer_order_msg_ready
import io.github.harshk160.limen.generated.resources.buyer_order_otp_subtitle
import io.github.harshk160.limen.generated.resources.buyer_order_otp_title
import io.github.harshk160.limen.generated.resources.buyer_order_pay_with_upi
import io.github.harshk160.limen.generated.resources.buyer_order_payment_next_step
import io.github.harshk160.limen.generated.resources.buyer_order_status_back_to_shops
import io.github.harshk160.limen.generated.resources.buyer_order_status_just_changed
import io.github.harshk160.limen.generated.resources.buyer_order_status_loading
import io.github.harshk160.limen.generated.resources.buyer_order_status_not_found
import io.github.harshk160.limen.generated.resources.buyer_order_status_title
import io.github.harshk160.limen.generated.resources.buyer_order_status_unreachable
import io.github.harshk160.limen.generated.resources.buyer_order_step_approved
import io.github.harshk160.limen.generated.resources.buyer_order_step_paid
import io.github.harshk160.limen.generated.resources.buyer_order_step_picked_up
import io.github.harshk160.limen.generated.resources.buyer_order_step_placed
import io.github.harshk160.limen.generated.resources.buyer_order_step_preparing
import io.github.harshk160.limen.generated.resources.buyer_order_step_ready
import io.github.harshk160.limen.generated.resources.buyer_order_summary_title
import io.github.harshk160.limen.generated.resources.shop_dashboard_dismiss
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun OrderStatusScreen(
    viewModel: OrderStatusViewModel,
    onBackToShops: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    DisposableEffect(viewModel) {
        viewModel.startPolling()
        onDispose {
            viewModel.stopPolling()
        }
    }

    OrderStatusScreen(
        uiState = uiState,
        onUiEvent = viewModel::onUiEvent,
        onBackToShops = onBackToShops,
        modifier = modifier,
    )
}

@Composable
fun OrderStatusScreen(
    uiState: OrderStatusUiState,
    onUiEvent: (OrderStatusUiEvent) -> Unit,
    onBackToShops: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
        modifier
            .fillMaxSize()
            .background(AppTheme.colors.background)
            .systemBarsPadding(),
    ) {
        OrderStatusTopBar(
            shopName = uiState.order?.shopName ?: stringResource(Res.string.buyer_order_status_title),
            shortOrderNumber = uiState.shortOrderNumber,
            onBack = onBackToShops,
        )

        Divider()

        AnimatedVisibility(visible = uiState.isServerUnreachable) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = AppTheme.colors.status.errorContainer,
            ) {
                Text(
                    text = stringResource(Res.string.buyer_order_status_unreachable),
                    style = AppTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = AppTheme.colors.status.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }

        AnimatedVisibility(visible = uiState.actionMessage != null) {
            uiState.actionMessage?.let { message ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = AppTheme.colors.status.warningContainer,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = resolveActionMessageText(message),
                            style = AppTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = AppTheme.colors.status.warning,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        TextButton(onClick = { onUiEvent(OrderStatusUiEvent.DismissActionMessage) }) {
                            Text(
                                text = stringResource(Res.string.shop_dashboard_dismiss),
                                color = AppTheme.colors.status.warning,
                            )
                        }
                    }
                }
            }
        }

        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(color = AppTheme.colors.primary)
                        Text(
                            text = stringResource(Res.string.buyer_order_status_loading),
                            style = AppTheme.typography.bodyMedium,
                            color = AppTheme.colors.text.secondary,
                        )
                    }
                }
            }

            uiState.isNotFound -> {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.buyer_order_status_not_found),
                            style = AppTheme.typography.bodyMedium,
                            color = AppTheme.colors.text.primary,
                            textAlign = TextAlign.Center,
                        )
                        Button(
                            onClick = onBackToShops,
                            shape = RoundedCornerShape(8.dp),
                            colors =
                            ButtonDefaults.buttonColors(
                                containerColor = AppTheme.colors.primary,
                                contentColor = AppTheme.colors.onPrimary,
                            ),
                        ) {
                            Text(text = stringResource(Res.string.buyer_order_status_back_to_shops))
                        }
                    }
                }
            }

            uiState.order != null -> {
                val order = uiState.order
                val progressDisplay = uiState.progressDisplay

                Column(
                    modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (progressDisplay) {
                        is OrderProgressDisplay.Stepper -> {
                            OrderStatusMessageCard(
                                status = order.status,
                                countdownText = uiState.countdownText,
                                showPaymentPlaceholder = uiState.showPaymentPlaceholder,
                                isPayWithUpiEnabled = uiState.isPayWithUpiEnabled,
                            )

                            if (uiState.isOtpCardVisible && uiState.pickupOtp != null) {
                                PickupOtpCard(otp = uiState.pickupOtp)
                            }

                            OrderProgressStepperCard(stepper = progressDisplay)
                        }

                        is OrderProgressDisplay.FailureCard -> {
                            TerminalFailureCard(failure = progressDisplay.failure)
                        }

                        null -> Unit
                    }

                    OrderSummaryCard(order = order)

                    if (uiState.canCancel) {
                        OutlinedButton(
                            onClick = { onUiEvent(OrderStatusUiEvent.CancelRequested) },
                            enabled = !uiState.isCancelling,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, AppTheme.colors.status.error),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            if (uiState.isCancelling) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = AppTheme.colors.status.error,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(Res.string.buyer_order_cancelling),
                                    color = AppTheme.colors.status.error,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            } else {
                                Text(
                                    text = stringResource(Res.string.buyer_order_cancel_button),
                                    color = AppTheme.colors.status.error,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    if (uiState.isTerminalFailure || order.status == OrderStatus.COMPLETED) {
                        Button(
                            onClick = onBackToShops,
                            shape = RoundedCornerShape(10.dp),
                            colors =
                            ButtonDefaults.buttonColors(
                                containerColor = AppTheme.colors.primary,
                                contentColor = AppTheme.colors.onPrimary,
                            ),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            Text(
                                text = stringResource(Res.string.buyer_order_status_back_to_shops),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            else -> {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(Res.string.buyer_order_status_unreachable),
                        style = AppTheme.typography.bodyMedium,
                        color = AppTheme.colors.text.secondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }

    if (uiState.isCancelConfirmationVisible) {
        CancelOrderConfirmationDialog(
            onConfirm = { onUiEvent(OrderStatusUiEvent.CancelConfirmed) },
            onDismiss = { onUiEvent(OrderStatusUiEvent.CancelDismissed) },
        )
    }
}

@Composable
private fun OrderStatusTopBar(
    shopName: String,
    shortOrderNumber: String,
    onBack: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = AppTheme.colors.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) {
                Text(text = stringResource(Res.string.buyer_back))
            }
            Spacer(modifier = Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = shopName,
                    style = AppTheme.typography.h6,
                    fontWeight = FontWeight.Bold,
                    color = AppTheme.colors.text.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = shortOrderNumber,
                    style = AppTheme.typography.bodySmall,
                    color = AppTheme.colors.text.secondary,
                )
            }
        }
    }
}

@Composable
private fun OrderStatusMessageCard(
    status: OrderStatus,
    countdownText: String?,
    showPaymentPlaceholder: Boolean,
    isPayWithUpiEnabled: Boolean,
) {
    val statusText = resolveActiveStatusMessage(status = status, countdownText = countdownText)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = AppTheme.colors.surfaceContainer,
        border = BorderStroke(1.dp, AppTheme.colors.outline.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = statusText,
                style = AppTheme.typography.h6,
                fontWeight = FontWeight.Bold,
                color = AppTheme.colors.text.primary,
            )

            if (showPaymentPlaceholder) {
                // Wired to UPI intent + verification flow in Session F2b.
                Button(
                    onClick = {},
                    enabled = isPayWithUpiEnabled,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.buyer_order_pay_with_upi),
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Text(
                    text = stringResource(Res.string.buyer_order_payment_next_step),
                    style = AppTheme.typography.bodySmall,
                    color = AppTheme.colors.text.secondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun PickupOtpCard(otp: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = AppTheme.colors.primary.copy(alpha = 0.14f),
        border = BorderStroke(1.5.dp, AppTheme.colors.primary),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(Res.string.buyer_order_otp_title),
                style = AppTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = AppTheme.colors.primary,
            )
            Text(
                text = otp,
                style = AppTheme.typography.h2.copy(letterSpacing = 10.sp),
                fontWeight = FontWeight.Bold,
                color = AppTheme.colors.text.primary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(Res.string.buyer_order_otp_subtitle),
                style = AppTheme.typography.bodySmall,
                color = AppTheme.colors.text.secondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun OrderProgressStepperCard(stepper: OrderProgressDisplay.Stepper) {
    val steps = OrderProgressStep.entries

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = AppTheme.colors.surfaceContainer,
        border = BorderStroke(1.dp, AppTheme.colors.outline.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
            steps.forEachIndexed { index, step ->
                val isCompleted = stepper.allCompleted || index < stepper.currentStepIndex
                val isCurrent = !stepper.allCompleted && index == stepper.currentStepIndex
                val isLast = index == steps.lastIndex

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(28.dp),
                    ) {
                        val dotColor =
                            when {
                                isCompleted || isCurrent -> AppTheme.colors.primary
                                else -> AppTheme.colors.outline.copy(alpha = 0.5f)
                            }
                        Box(
                            modifier =
                            Modifier
                                .size(if (isCurrent) 24.dp else 20.dp)
                                .background(dotColor, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (isCompleted) "✓" else "${index + 1}",
                                style = AppTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color =
                                if (isCompleted || isCurrent) {
                                    AppTheme.colors.onPrimary
                                } else {
                                    AppTheme.colors.text.secondary
                                },
                            )
                        }

                        if (!isLast) {
                            val connectorColor =
                                if (isCompleted) {
                                    AppTheme.colors.primary
                                } else {
                                    AppTheme.colors.outline.copy(alpha = 0.35f)
                                }
                            Box(
                                modifier =
                                Modifier
                                    .width(2.dp)
                                    .height(22.dp)
                                    .background(connectorColor),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Text(
                        text = stringResource(stepLabelRes(step)),
                        style = AppTheme.typography.bodyMedium,
                        fontWeight = if (isCurrent || isCompleted) FontWeight.SemiBold else FontWeight.Normal,
                        color =
                        when {
                            isCurrent -> AppTheme.colors.primary
                            isCompleted -> AppTheme.colors.text.primary
                            else -> AppTheme.colors.text.secondary
                        },
                        modifier = Modifier.padding(top = 1.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TerminalFailureCard(failure: OrderTerminalFailure) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = AppTheme.colors.status.errorContainer,
        border = BorderStroke(1.dp, AppTheme.colors.status.error.copy(alpha = 0.5f)),
    ) {
        Text(
            text = stringResource(failureMessageRes(failure)),
            style = AppTheme.typography.h6,
            fontWeight = FontWeight.Bold,
            color = AppTheme.colors.status.error,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
    }
}

@Composable
private fun OrderSummaryCard(order: OrderDto) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = AppTheme.colors.surfaceContainer,
        border = BorderStroke(1.dp, AppTheme.colors.outline.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(Res.string.buyer_order_summary_title),
                style = AppTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = AppTheme.colors.text.primary,
            )

            order.lines.forEach { line ->
                val lineTotal = calculateOrderAmounts(listOf(line)).subtotal
                SummaryAmountRow(
                    label = stringResource(Res.string.buyer_order_line_qty, line.name, line.quantity),
                    value = lineTotal.format(),
                    emphasized = false,
                )
            }

            Divider()

            SummaryAmountRow(
                label = stringResource(Res.string.buyer_cart_subtotal),
                value = order.amounts.subtotal.format(),
                emphasized = false,
            )
            SummaryAmountRow(
                label = stringResource(Res.string.buyer_cart_platform_fee),
                value = order.amounts.platformCommission.format(),
                emphasized = false,
            )

            Divider()

            SummaryAmountRow(
                label = stringResource(Res.string.buyer_cart_total),
                value = order.amounts.customerPays.format(),
                emphasized = true,
            )
        }
    }
}

@Composable
private fun SummaryAmountRow(
    label: String,
    value: String,
    emphasized: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = if (emphasized) AppTheme.typography.bodyMedium else AppTheme.typography.bodySmall,
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Normal,
            color = if (emphasized) AppTheme.colors.text.primary else AppTheme.colors.text.secondary,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        Text(
            text = value,
            style = if (emphasized) AppTheme.typography.bodyMedium else AppTheme.typography.bodySmall,
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Medium,
            color = AppTheme.colors.text.primary,
        )
    }
}

@Composable
private fun CancelOrderConfirmationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(Res.string.buyer_order_cancel_dialog_title),
                style = AppTheme.typography.h6,
                fontWeight = FontWeight.Bold,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors =
                ButtonDefaults.buttonColors(
                    containerColor = AppTheme.colors.status.error,
                    contentColor = AppTheme.colors.onPrimary,
                ),
            ) {
                Text(text = stringResource(Res.string.buyer_order_cancel_dialog_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(Res.string.buyer_back))
            }
        },
    )
}

@Composable
private fun resolveActiveStatusMessage(
    status: OrderStatus,
    countdownText: String?,
): String = when (status) {
    OrderStatus.CREATED ->
        if (countdownText != null) {
            stringResource(Res.string.buyer_order_msg_created, countdownText)
        } else {
            stringResource(Res.string.buyer_order_msg_created_no_timer)
        }

    OrderStatus.APPROVED ->
        if (countdownText != null) {
            stringResource(Res.string.buyer_order_msg_approved, countdownText)
        } else {
            stringResource(Res.string.buyer_order_msg_approved_no_timer)
        }

    OrderStatus.PAYMENT_CONFIRMED -> stringResource(Res.string.buyer_order_msg_payment_confirmed)

    OrderStatus.PREPARING -> stringResource(Res.string.buyer_order_msg_preparing)

    OrderStatus.READY -> stringResource(Res.string.buyer_order_msg_ready)

    OrderStatus.COMPLETED -> stringResource(Res.string.buyer_order_msg_completed)

    OrderStatus.REJECTED -> stringResource(Res.string.buyer_order_failure_rejected)

    OrderStatus.APPROVAL_TIMED_OUT -> stringResource(Res.string.buyer_order_failure_approval_timeout)

    OrderStatus.PAYMENT_TIMED_OUT -> stringResource(Res.string.buyer_order_failure_payment_timeout)

    OrderStatus.CANCELLED -> stringResource(Res.string.buyer_order_failure_cancelled)
}

private fun stepLabelRes(step: OrderProgressStep): StringResource = when (step) {
    OrderProgressStep.ORDER_PLACED -> Res.string.buyer_order_step_placed
    OrderProgressStep.SHOP_APPROVED -> Res.string.buyer_order_step_approved
    OrderProgressStep.PAID -> Res.string.buyer_order_step_paid
    OrderProgressStep.PREPARING -> Res.string.buyer_order_step_preparing
    OrderProgressStep.READY_FOR_PICKUP -> Res.string.buyer_order_step_ready
    OrderProgressStep.PICKED_UP -> Res.string.buyer_order_step_picked_up
}

private fun failureMessageRes(failure: OrderTerminalFailure): StringResource = when (failure) {
    OrderTerminalFailure.REJECTED -> Res.string.buyer_order_failure_rejected
    OrderTerminalFailure.APPROVAL_TIMED_OUT -> Res.string.buyer_order_failure_approval_timeout
    OrderTerminalFailure.PAYMENT_TIMED_OUT -> Res.string.buyer_order_failure_payment_timeout
    OrderTerminalFailure.CANCELLED -> Res.string.buyer_order_failure_cancelled
}

@Composable
private fun resolveActionMessageText(message: OrderStatusActionMessage): String = when (message) {
    OrderStatusActionMessage.OrderJustChanged -> stringResource(Res.string.buyer_order_status_just_changed)
    OrderStatusActionMessage.NetworkError -> stringResource(Res.string.buyer_cart_error_network)
    is OrderStatusActionMessage.ServerMessage -> message.message
}

@Preview
@Composable
private fun OrderStatusScreenPreview() {
    val lines = listOf(OrderLine("shop-1-item-2", "Masala Dosa", Money(8_000L), 2))
    val order =
        OrderDto(
            id = "ord-abcdef123456",
            shopId = "shop-1",
            shopName = "Campus Canteen",
            buyerId = "u-buyer-1",
            buyerName = "Buyer One",
            status = OrderStatus.READY,
            lines = lines,
            amounts = calculateOrderAmounts(lines),
            createdAtMillis = 1_000L,
            statusSinceMillis = 1_000L,
            serverNowMillis = 10_000L,
            approvalDeadlineMillis = null,
            paymentDeadlineMillis = null,
            otp = null,
        )
    AppTheme {
        OrderStatusScreen(
            uiState =
            OrderStatusUiState(
                orderId = order.id,
                isLoading = false,
                order = order,
                pickupOtp = "4829",
            ),
            onUiEvent = {},
            onBackToShops = {},
        )
    }
}
