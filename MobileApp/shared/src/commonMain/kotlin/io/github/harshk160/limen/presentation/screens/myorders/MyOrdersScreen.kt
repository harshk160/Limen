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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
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
import io.github.harshk160.limen.designsystem.components.LimenDefaults
import io.github.harshk160.limen.designsystem.components.LimenPrimaryButton
import io.github.harshk160.limen.designsystem.theme.AppTheme
import io.github.harshk160.limen.designsystem.theme.StatusColorPair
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
            color = AppTheme.colors.surface,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onBack,
                    colors = ButtonDefaults.textButtonColors(contentColor = AppTheme.colors.primary),
                ) {
                    Text(
                        text = stringResource(Res.string.buyer_back),
                        style = AppTheme.typography.button,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(Res.string.buyer_my_orders_title),
                    style = AppTheme.typography.h2,
                    color = AppTheme.colors.text.primary,
                )
            }
        }

        Divider()

        AnimatedVisibility(visible = uiState.isServerUnreachable) {
            val warning = AppTheme.statusColors.warning
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = warning.container,
            ) {
                Text(
                    text = stringResource(Res.string.buyer_order_status_unreachable),
                    style = AppTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = warning.content,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }

        AnimatedVisibility(visible = uiState.reorderMessage != null) {
            uiState.reorderMessage?.let { message ->
                val warning = AppTheme.statusColors.warning
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = warning.container,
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
                            color = warning.content,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        TextButton(onClick = { onUiEvent(MyOrdersUiEvent.DismissReorderMessage) }) {
                            Text(
                                text = stringResource(Res.string.shop_dashboard_dismiss),
                                color = warning.content,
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
                                style = AppTheme.typography.subheading,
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
    val statusPair = buyerOrderStatusColors(order.status)

    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = AppTheme.shapes.large,
        color = AppTheme.colors.surface,
        border = BorderStroke(1.dp, AppTheme.colors.outline),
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
                        style = AppTheme.typography.h3,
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
                    style = AppTheme.typography.price,
                    color = AppTheme.colors.text.primary,
                )
            }

            Surface(
                shape = AppTheme.shapes.small,
                color = statusPair.container,
            ) {
                Text(
                    text = stringResource(buyerFriendlyStatusRes(order.status)),
                    style = AppTheme.typography.badge,
                    color = statusPair.content,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }

            if (showOrderAgain) {
                val reorderEnabled = !isAnyReorderInFlight
                OutlinedButton(
                    onClick = onOrderAgain,
                    enabled = reorderEnabled,
                    shape = AppTheme.shapes.medium,
                    border = LimenDefaults.secondaryButtonBorder(enabled = reorderEnabled),
                    colors = LimenDefaults.secondaryButtonColors(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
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
                            style = AppTheme.typography.button,
                        )
                    } else {
                        Text(
                            text = stringResource(Res.string.buyer_my_orders_order_again),
                            style = AppTheme.typography.button,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun buyerOrderStatusColors(status: OrderStatus): StatusColorPair = when (status) {
    OrderStatus.CREATED -> AppTheme.statusColors.warning

    OrderStatus.APPROVED,
    OrderStatus.READY,
    -> AppTheme.statusColors.brandTag

    OrderStatus.PAYMENT_CONFIRMED,
    OrderStatus.PREPARING,
    -> AppTheme.statusColors.info

    OrderStatus.COMPLETED -> AppTheme.statusColors.success

    OrderStatus.REJECTED,
    OrderStatus.APPROVAL_TIMED_OUT,
    OrderStatus.PAYMENT_TIMED_OUT,
    OrderStatus.CANCELLED,
    -> AppTheme.statusColors.error
}

@Composable
private fun ReplaceCartConfirmationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppTheme.colors.surfaceElevated,
        shape = AppTheme.shapes.extraLarge,
        title = {
            Text(
                text = stringResource(Res.string.buyer_my_orders_replace_cart_title),
                style = AppTheme.typography.h3,
                color = AppTheme.colors.text.primary,
            )
        },
        text = {
            Text(
                text = stringResource(Res.string.buyer_my_orders_replace_cart_body),
                style = AppTheme.typography.bodyMedium,
                color = AppTheme.colors.text.secondary,
            )
        },
        confirmButton = {
            LimenPrimaryButton(
                onClick = onConfirm,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(Res.string.buyer_my_orders_replace_cart_confirm),
                    style = AppTheme.typography.button,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = AppTheme.colors.primary),
            ) {
                Text(
                    text = stringResource(Res.string.buyer_my_orders_replace_cart_keep),
                    style = AppTheme.typography.button,
                )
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
