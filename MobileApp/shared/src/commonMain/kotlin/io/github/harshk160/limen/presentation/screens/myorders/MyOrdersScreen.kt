package io.github.harshk160.limen.presentation.screens.myorders

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.harshk160.limen.core.domain.OrderListSection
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
import io.github.harshk160.limen.generated.resources.buyer_my_orders_empty
import io.github.harshk160.limen.generated.resources.buyer_my_orders_loading
import io.github.harshk160.limen.generated.resources.buyer_my_orders_loading_reorder
import io.github.harshk160.limen.generated.resources.buyer_my_orders_order_again
import io.github.harshk160.limen.generated.resources.buyer_my_orders_reorder_not_accepting
import io.github.harshk160.limen.generated.resources.buyer_my_orders_reorder_nothing_available
import io.github.harshk160.limen.generated.resources.buyer_my_orders_replace_cart_body
import io.github.harshk160.limen.generated.resources.buyer_my_orders_replace_cart_confirm
import io.github.harshk160.limen.generated.resources.buyer_my_orders_replace_cart_keep
import io.github.harshk160.limen.generated.resources.buyer_my_orders_replace_cart_title
import io.github.harshk160.limen.generated.resources.buyer_my_orders_section_active
import io.github.harshk160.limen.generated.resources.buyer_my_orders_section_completed
import io.github.harshk160.limen.generated.resources.buyer_my_orders_section_timed_out
import io.github.harshk160.limen.generated.resources.buyer_my_orders_status_approval_timed_out
import io.github.harshk160.limen.generated.resources.buyer_my_orders_status_approved
import io.github.harshk160.limen.generated.resources.buyer_my_orders_status_cancelled
import io.github.harshk160.limen.generated.resources.buyer_my_orders_status_completed
import io.github.harshk160.limen.generated.resources.buyer_my_orders_status_created
import io.github.harshk160.limen.generated.resources.buyer_my_orders_status_payment_confirmed
import io.github.harshk160.limen.generated.resources.buyer_my_orders_status_payment_timed_out
import io.github.harshk160.limen.generated.resources.buyer_my_orders_status_preparing
import io.github.harshk160.limen.generated.resources.buyer_my_orders_status_ready
import io.github.harshk160.limen.generated.resources.buyer_my_orders_status_rejected
import io.github.harshk160.limen.generated.resources.buyer_my_orders_title
import io.github.harshk160.limen.generated.resources.buyer_order_status_unreachable
import io.github.harshk160.limen.generated.resources.shop_dashboard_dismiss
import io.github.harshk160.limen.presentation.util.OrderCountdown
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun MyOrdersScreen(
    viewModel: MyOrdersViewModel,
    onBack: () -> Unit,
    onOrderClick: (String) -> Unit,
    onNavigateToCart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.navigateToCart) {
        if (uiState.navigateToCart) {
            viewModel.onNavigateToCartHandled()
            onNavigateToCart()
        }
    }

    DisposableEffect(viewModel) {
        viewModel.startPolling()
        onDispose {
            viewModel.stopPolling()
        }
    }

    MyOrdersScreen(
        uiState = uiState,
        onUiEvent = viewModel::onUiEvent,
        onBack = onBack,
        onOrderClick = onOrderClick,
        modifier = modifier,
    )
}

@Composable
fun MyOrdersScreen(
    uiState: MyOrdersUiState,
    onUiEvent: (MyOrdersUiEvent) -> Unit,
    onBack: () -> Unit,
    onOrderClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
        modifier
            .fillMaxSize()
            .background(AppTheme.colors.background)
            .systemBarsPadding(),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = AppTheme.colors.surfaceContainer,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onBack) {
                    Text(text = stringResource(Res.string.buyer_back))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(Res.string.buyer_my_orders_title),
                    style = AppTheme.typography.h6,
                    fontWeight = FontWeight.Bold,
                    color = AppTheme.colors.text.primary,
                )
            }
        }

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

        AnimatedVisibility(visible = uiState.reorderMessage != null) {
            uiState.reorderMessage?.let { message ->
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
                            text = resolveReorderMessageText(message),
                            style = AppTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = AppTheme.colors.status.warning,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        TextButton(onClick = { onUiEvent(MyOrdersUiEvent.DismissReorderMessage) }) {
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
                            text = stringResource(Res.string.buyer_my_orders_loading),
                            style = AppTheme.typography.bodyMedium,
                            color = AppTheme.colors.text.secondary,
                        )
                    }
                }
            }

            uiState.isEmpty -> {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(Res.string.buyer_my_orders_empty),
                        style = AppTheme.typography.bodyMedium,
                        color = AppTheme.colors.text.secondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    uiState.sections.forEach { group ->
                        item(key = "section_${group.section.name}") {
                            Text(
                                text = stringResource(sectionTitleRes(group.section)),
                                style = AppTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = AppTheme.colors.text.primary,
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                            )
                        }

                        items(group.orders, key = { it.id }) { order ->
                            MyOrderRowCard(
                                order = order,
                                showOrderAgain = group.section == OrderListSection.TIMED_OUT,
                                isReorderingThisOrder = uiState.reorderingOrderId == order.id,
                                isAnyReorderInFlight = uiState.reorderingOrderId != null,
                                onClick = { onOrderClick(order.id) },
                                onOrderAgain = { onUiEvent(MyOrdersUiEvent.OrderAgain(order)) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (uiState.isReplaceCartDialogVisible) {
        ReplaceCartConfirmationDialog(
            onConfirm = { onUiEvent(MyOrdersUiEvent.ConfirmReplaceCart) },
            onDismiss = { onUiEvent(MyOrdersUiEvent.DismissReplaceCart) },
        )
    }
}

@Composable
private fun MyOrderRowCard(
    order: OrderDto,
    showOrderAgain: Boolean,
    isReorderingThisOrder: Boolean,
    isAnyReorderInFlight: Boolean,
    onClick: () -> Unit,
    onOrderAgain: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = AppTheme.colors.surfaceContainer,
        border = BorderStroke(1.dp, AppTheme.colors.outline.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = order.shopName,
                        style = AppTheme.typography.h6,
                        fontWeight = FontWeight.Bold,
                        color = AppTheme.colors.text.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "#${OrderCountdown.shortOrderId(order.id)}",
                        style = AppTheme.typography.bodySmall,
                        color = AppTheme.colors.text.secondary,
                    )
                }

                Text(
                    text = order.amounts.customerPays.format(),
                    style = AppTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = AppTheme.colors.text.primary,
                )
            }

            Text(
                text = stringResource(buyerFriendlyStatusRes(order.status)),
                style = AppTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color =
                when (order.status) {
                    OrderStatus.APPROVED,
                    OrderStatus.READY,
                    -> AppTheme.colors.primary

                    OrderStatus.REJECTED,
                    OrderStatus.APPROVAL_TIMED_OUT,
                    OrderStatus.PAYMENT_TIMED_OUT,
                    OrderStatus.CANCELLED,
                    -> AppTheme.colors.status.error

                    else -> AppTheme.colors.text.secondary
                },
            )

            if (showOrderAgain) {
                OutlinedButton(
                    onClick = onOrderAgain,
                    enabled = !isAnyReorderInFlight,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().height(40.dp),
                ) {
                    if (isReorderingThisOrder) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = AppTheme.colors.primary,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(Res.string.buyer_my_orders_loading_reorder),
                            style = AppTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    } else {
                        Text(
                            text = stringResource(Res.string.buyer_my_orders_order_again),
                            style = AppTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReplaceCartConfirmationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(Res.string.buyer_my_orders_replace_cart_title),
                style = AppTheme.typography.h6,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Text(
                text = stringResource(Res.string.buyer_my_orders_replace_cart_body),
                style = AppTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors =
                ButtonDefaults.buttonColors(
                    containerColor = AppTheme.colors.primary,
                    contentColor = AppTheme.colors.onPrimary,
                ),
            ) {
                Text(text = stringResource(Res.string.buyer_my_orders_replace_cart_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(Res.string.buyer_my_orders_replace_cart_keep))
            }
        },
    )
}

private fun sectionTitleRes(section: OrderListSection): StringResource = when (section) {
    OrderListSection.ACTIVE -> Res.string.buyer_my_orders_section_active
    OrderListSection.COMPLETED -> Res.string.buyer_my_orders_section_completed
    OrderListSection.TIMED_OUT -> Res.string.buyer_my_orders_section_timed_out
}

private fun buyerFriendlyStatusRes(status: OrderStatus): StringResource = when (status) {
    OrderStatus.CREATED -> Res.string.buyer_my_orders_status_created
    OrderStatus.APPROVED -> Res.string.buyer_my_orders_status_approved
    OrderStatus.PAYMENT_CONFIRMED -> Res.string.buyer_my_orders_status_payment_confirmed
    OrderStatus.PREPARING -> Res.string.buyer_my_orders_status_preparing
    OrderStatus.READY -> Res.string.buyer_my_orders_status_ready
    OrderStatus.COMPLETED -> Res.string.buyer_my_orders_status_completed
    OrderStatus.APPROVAL_TIMED_OUT -> Res.string.buyer_my_orders_status_approval_timed_out
    OrderStatus.PAYMENT_TIMED_OUT -> Res.string.buyer_my_orders_status_payment_timed_out
    OrderStatus.REJECTED -> Res.string.buyer_my_orders_status_rejected
    OrderStatus.CANCELLED -> Res.string.buyer_my_orders_status_cancelled
}

@Composable
private fun resolveReorderMessageText(message: MyOrdersReorderMessage): String = when (message) {
    MyOrdersReorderMessage.ShopNotAccepting -> stringResource(Res.string.buyer_my_orders_reorder_not_accepting)
    MyOrdersReorderMessage.NothingAvailable -> stringResource(Res.string.buyer_my_orders_reorder_nothing_available)
    MyOrdersReorderMessage.NetworkError -> stringResource(Res.string.buyer_cart_error_network)
    is MyOrdersReorderMessage.ServerMessage -> message.message
}

@Preview
@Composable
private fun MyOrdersScreenPreview() {
    val lines = listOf(OrderLine("shop-2-item-1", "Masala Chai", Money(1_500L), 1))
    val activeOrder =
        OrderDto(
            id = "ord-abcdef123456",
            shopId = "shop-2",
            shopName = "Chai Point",
            buyerId = "u-buyer-1",
            buyerName = "Buyer One",
            status = OrderStatus.APPROVED,
            lines = lines,
            amounts = calculateOrderAmounts(lines),
            createdAtMillis = 2_000L,
            statusSinceMillis = 2_000L,
            serverNowMillis = 10_000L,
            approvalDeadlineMillis = null,
            paymentDeadlineMillis = 300_000L,
            otp = null,
        )
    val timedOutOrder =
        activeOrder.copy(
            id = "ord-000000999999",
            status = OrderStatus.APPROVAL_TIMED_OUT,
            createdAtMillis = 1_000L,
            paymentDeadlineMillis = null,
        )
    AppTheme {
        MyOrdersScreen(
            uiState =
            MyOrdersUiState(
                isLoading = false,
                sections = groupBuyerOrders(listOf(activeOrder, timedOutOrder)),
            ),
            onUiEvent = {},
            onBack = {},
            onOrderClick = {},
        )
    }
}
