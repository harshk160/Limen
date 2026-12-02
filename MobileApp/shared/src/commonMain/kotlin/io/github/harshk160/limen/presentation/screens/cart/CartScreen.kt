package io.github.harshk160.limen.presentation.screens.cart

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.core.money.OrderAmounts
import io.github.harshk160.limen.data.cart.Cart
import io.github.harshk160.limen.data.cart.CartLine
import io.github.harshk160.limen.data.cart.CartReorderNotice
import io.github.harshk160.limen.designsystem.components.Divider
import io.github.harshk160.limen.designsystem.theme.AppTheme
import io.github.harshk160.limen.generated.resources.Res
import io.github.harshk160.limen.generated.resources.buyer_back
import io.github.harshk160.limen.generated.resources.buyer_cart_back_to_shops
import io.github.harshk160.limen.generated.resources.buyer_cart_empty
import io.github.harshk160.limen.generated.resources.buyer_cart_error_invalid_item
import io.github.harshk160.limen.generated.resources.buyer_cart_error_invalid_quantity
import io.github.harshk160.limen.generated.resources.buyer_cart_error_network
import io.github.harshk160.limen.generated.resources.buyer_cart_error_shop_not_accepting
import io.github.harshk160.limen.generated.resources.buyer_cart_error_shop_not_found
import io.github.harshk160.limen.generated.resources.buyer_cart_final_amount_note
import io.github.harshk160.limen.generated.resources.buyer_cart_place_order
import io.github.harshk160.limen.generated.resources.buyer_cart_placing_order
import io.github.harshk160.limen.generated.resources.buyer_cart_platform_fee
import io.github.harshk160.limen.generated.resources.buyer_cart_remove
import io.github.harshk160.limen.generated.resources.buyer_cart_reorder_items_skipped
import io.github.harshk160.limen.generated.resources.buyer_cart_reorder_prices_changed
import io.github.harshk160.limen.generated.resources.buyer_cart_subtotal
import io.github.harshk160.limen.generated.resources.buyer_cart_title
import io.github.harshk160.limen.generated.resources.buyer_cart_total
import io.github.harshk160.limen.generated.resources.shop_dashboard_dismiss
import io.github.harshk160.limen.presentation.screens.shopdetail.QuantityStepper
import org.jetbrains.compose.resources.stringResource

@Composable
fun CartScreen(
    viewModel: CartViewModel,
    onBack: () -> Unit,
    onBrowseShops: () -> Unit,
    onOrderPlaced: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.placedOrderId) {
        val orderId = uiState.placedOrderId
        if (orderId != null) {
            viewModel.onOrderPlacedHandled()
            onOrderPlaced(orderId)
        }
    }

    CartScreen(
        uiState = uiState,
        onUiEvent = viewModel::onUiEvent,
        onBack = onBack,
        onBrowseShops = onBrowseShops,
        modifier = modifier,
    )
}

@Composable
fun CartScreen(
    uiState: CartUiState,
    onUiEvent: (CartUiEvent) -> Unit,
    onBack: () -> Unit,
    onBrowseShops: () -> Unit,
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
                TextButton(
                    onClick = onBack,
                    enabled = !uiState.isPlacingOrder,
                ) {
                    Text(text = stringResource(Res.string.buyer_back))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(Res.string.buyer_cart_title),
                    style = AppTheme.typography.h6,
                    fontWeight = FontWeight.Bold,
                    color = AppTheme.colors.text.primary,
                )
            }
        }

        Divider()

        AnimatedVisibility(visible = uiState.placeOrderError != null) {
            uiState.placeOrderError?.let { error ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = AppTheme.colors.status.errorContainer,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = resolvePlaceOrderErrorText(error),
                            style = AppTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = AppTheme.colors.status.error,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        TextButton(onClick = { onUiEvent(CartUiEvent.DismissError) }) {
                            Text(
                                text = stringResource(Res.string.shop_dashboard_dismiss),
                                color = AppTheme.colors.status.error,
                            )
                        }
                    }
                }
            }
        }

        val amounts = uiState.amounts
        if (uiState.isEmpty || amounts == null) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.buyer_cart_empty),
                        style = AppTheme.typography.bodyMedium,
                        color = AppTheme.colors.text.secondary,
                    )
                    Button(
                        onClick = onBrowseShops,
                        shape = RoundedCornerShape(8.dp),
                        colors =
                        ButtonDefaults.buttonColors(
                            containerColor = AppTheme.colors.primary,
                            contentColor = AppTheme.colors.onPrimary,
                        ),
                    ) {
                        Text(text = stringResource(Res.string.buyer_cart_back_to_shops))
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "shop_header") {
                    Text(
                        text = uiState.shopName,
                        style = AppTheme.typography.h5,
                        fontWeight = FontWeight.Bold,
                        color = AppTheme.colors.text.primary,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }

                uiState.reorderNotice?.let { notice ->
                    item(key = "reorder_notice") {
                        CartReorderNoticeCard(notice = notice)
                    }
                }

                items(uiState.lines, key = { it.menuItemId }) { line ->
                    CartLineRow(
                        line = line,
                        controlsEnabled = !uiState.isPlacingOrder,
                        onIncrement = { onUiEvent(CartUiEvent.Increment(line.menuItemId)) },
                        onDecrement = { onUiEvent(CartUiEvent.Decrement(line.menuItemId)) },
                        onRemove = { onUiEvent(CartUiEvent.RemoveLine(line.menuItemId)) },
                    )
                }
            }

            Divider()

            CartSummaryFooter(
                amounts = amounts,
                isPlacingOrder = uiState.isPlacingOrder,
                isPlaceOrderEnabled = uiState.isPlaceOrderEnabled,
                onPlaceOrder = { onUiEvent(CartUiEvent.PlaceOrder) },
            )
        }
    }
}

@Composable
private fun CartReorderNoticeCard(notice: CartReorderNotice) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = AppTheme.colors.status.warningContainer,
        border = BorderStroke(1.dp, AppTheme.colors.status.warning.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (notice.pricesChanged) {
                Text(
                    text = stringResource(Res.string.buyer_cart_reorder_prices_changed),
                    style = AppTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = AppTheme.colors.status.warning,
                )
            }
            if (notice.skippedItemNames.isNotEmpty()) {
                Text(
                    text =
                    stringResource(
                        Res.string.buyer_cart_reorder_items_skipped,
                        notice.skippedItemNames.joinToString(", "),
                    ),
                    style = AppTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = AppTheme.colors.status.warning,
                )
            }
        }
    }
}

@Composable
private fun CartLineRow(
    line: CartLine,
    controlsEnabled: Boolean,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = AppTheme.colors.surfaceContainer,
        border = BorderStroke(1.dp, AppTheme.colors.outline.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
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
                        text = line.name,
                        style = AppTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = AppTheme.colors.text.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = line.unitPrice.format(),
                        style = AppTheme.typography.bodySmall,
                        color = AppTheme.colors.text.secondary,
                    )
                }

                Text(
                    text = line.lineTotal.format(),
                    style = AppTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = AppTheme.colors.text.primary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                QuantityStepper(
                    quantity = line.quantity,
                    enabled = controlsEnabled,
                    onDecrement = onDecrement,
                    onIncrement = onIncrement,
                )
                TextButton(
                    onClick = onRemove,
                    enabled = controlsEnabled,
                ) {
                    Text(
                        text = stringResource(Res.string.buyer_cart_remove),
                        color = AppTheme.colors.status.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun CartSummaryFooter(
    amounts: OrderAmounts,
    isPlacingOrder: Boolean,
    isPlaceOrderEnabled: Boolean,
    onPlaceOrder: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = AppTheme.colors.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AmountRow(
                label = stringResource(Res.string.buyer_cart_subtotal),
                value = amounts.subtotal.format(),
                emphasized = false,
            )
            AmountRow(
                label = stringResource(Res.string.buyer_cart_platform_fee),
                value = amounts.platformCommission.format(),
                emphasized = false,
            )
            Divider()
            AmountRow(
                label = stringResource(Res.string.buyer_cart_total),
                value = amounts.customerPays.format(),
                emphasized = true,
            )

            Text(
                text = stringResource(Res.string.buyer_cart_final_amount_note),
                style = AppTheme.typography.bodySmall,
                color = AppTheme.colors.text.secondary,
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = onPlaceOrder,
                enabled = isPlaceOrderEnabled,
                shape = RoundedCornerShape(10.dp),
                colors =
                ButtonDefaults.buttonColors(
                    containerColor = AppTheme.colors.primary,
                    contentColor = AppTheme.colors.onPrimary,
                ),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                if (isPlacingOrder) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = AppTheme.colors.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(Res.string.buyer_cart_placing_order),
                        fontWeight = FontWeight.SemiBold,
                    )
                } else {
                    Text(
                        text = stringResource(Res.string.buyer_cart_place_order),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun AmountRow(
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
private fun resolvePlaceOrderErrorText(error: PlaceOrderError): String = when (error) {
    PlaceOrderError.ShopNotAccepting -> stringResource(Res.string.buyer_cart_error_shop_not_accepting)
    PlaceOrderError.InvalidItem -> stringResource(Res.string.buyer_cart_error_invalid_item)
    PlaceOrderError.InvalidQuantity -> stringResource(Res.string.buyer_cart_error_invalid_quantity)
    PlaceOrderError.ShopNotFound -> stringResource(Res.string.buyer_cart_error_shop_not_found)
    PlaceOrderError.Network -> stringResource(Res.string.buyer_cart_error_network)
    is PlaceOrderError.ServerMessage -> error.message
}

@Preview
@Composable
private fun CartScreenPreview() {
    AppTheme {
        CartScreen(
            uiState =
            CartUiState(
                cart =
                Cart(
                    shopId = "shop-1",
                    shopName = "Campus Canteen",
                    lines =
                    listOf(
                        CartLine("shop-1-item-2", "Masala Dosa", Money(8_000L), 2),
                        CartLine("shop-1-item-1", "Veg Sandwich", Money(6_000L), 1),
                    ),
                ),
            ),
            onUiEvent = {},
            onBack = {},
            onBrowseShops = {},
        )
    }
}
