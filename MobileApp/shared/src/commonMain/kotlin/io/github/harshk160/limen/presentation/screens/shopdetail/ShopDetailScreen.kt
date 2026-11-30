package io.github.harshk160.limen.presentation.screens.shopdetail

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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.dto.ShopDto
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.data.cart.Cart
import io.github.harshk160.limen.data.cart.CartLine
import io.github.harshk160.limen.data.cart.CartStore
import io.github.harshk160.limen.designsystem.components.Divider
import io.github.harshk160.limen.designsystem.theme.AppTheme
import io.github.harshk160.limen.generated.resources.Res
import io.github.harshk160.limen.generated.resources.buyer_back
import io.github.harshk160.limen.generated.resources.buyer_cart_bar_many
import io.github.harshk160.limen.generated.resources.buyer_cart_bar_one
import io.github.harshk160.limen.generated.resources.buyer_cart_bar_view
import io.github.harshk160.limen.generated.resources.buyer_cart_max_lines
import io.github.harshk160.limen.generated.resources.buyer_cross_shop_confirm
import io.github.harshk160.limen.generated.resources.buyer_cross_shop_keep
import io.github.harshk160.limen.generated.resources.buyer_cross_shop_message
import io.github.harshk160.limen.generated.resources.buyer_cross_shop_title
import io.github.harshk160.limen.generated.resources.buyer_menu_add
import io.github.harshk160.limen.generated.resources.buyer_menu_unavailable
import io.github.harshk160.limen.generated.resources.buyer_retry
import io.github.harshk160.limen.generated.resources.buyer_shop_detail_loading
import io.github.harshk160.limen.generated.resources.buyer_shop_detail_menu_empty
import io.github.harshk160.limen.generated.resources.buyer_shop_detail_paused_banner
import io.github.harshk160.limen.generated.resources.buyer_shop_list_prep_time
import io.github.harshk160.limen.generated.resources.shop_dashboard_dismiss
import io.github.harshk160.limen.presentation.screens.shoplist.BuyerShopStatusTag
import org.jetbrains.compose.resources.stringResource

@Composable
fun ShopDetailScreen(
    viewModel: ShopDetailViewModel,
    onBack: () -> Unit,
    onViewCart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    ShopDetailScreen(
        uiState = uiState,
        onUiEvent = viewModel::onUiEvent,
        onBack = onBack,
        onViewCart = onViewCart,
        modifier = modifier,
    )
}

@Composable
fun ShopDetailScreen(
    uiState: ShopDetailUiState,
    onUiEvent: (ShopDetailUiEvent) -> Unit,
    onBack: () -> Unit,
    onViewCart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
        modifier
            .fillMaxSize()
            .background(AppTheme.colors.background)
            .safeDrawingPadding(),
    ) {
        ShopDetailTopBar(
            title = uiState.shop?.name.orEmpty(),
            onBack = onBack,
        )

        Divider()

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
                            text = stringResource(Res.string.buyer_shop_detail_loading),
                            style = AppTheme.typography.bodyMedium,
                            color = AppTheme.colors.text.secondary,
                        )
                    }
                }
            }

            uiState.errorMessage != null && uiState.shop == null -> {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = uiState.errorMessage,
                            style = AppTheme.typography.bodyMedium,
                            color = AppTheme.colors.status.error,
                        )
                        Button(onClick = { onUiEvent(ShopDetailUiEvent.Retry) }) {
                            Text(text = stringResource(Res.string.buyer_retry))
                        }
                    }
                }
            }

            else -> {
                uiState.shop?.let { shop ->
                    ShopDetailHeader(
                        shop = shop,
                        formattedDistance = uiState.formattedDistance,
                    )
                    Divider()
                }

                AnimatedVisibility(visible = uiState.isShopPaused) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = AppTheme.colors.status.errorContainer,
                    ) {
                        Text(
                            text = stringResource(Res.string.buyer_shop_detail_paused_banner),
                            style = AppTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = AppTheme.colors.status.error,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }

                AnimatedVisibility(visible = uiState.isMaxDistinctLinesErrorVisible) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = AppTheme.colors.status.errorContainer,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(Res.string.buyer_cart_max_lines),
                                style = AppTheme.typography.bodySmall,
                                color = AppTheme.colors.status.error,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { onUiEvent(ShopDetailUiEvent.DismissLimitMessage) }) {
                                Text(
                                    text = stringResource(Res.string.shop_dashboard_dismiss),
                                    color = AppTheme.colors.status.error,
                                )
                            }
                        }
                    }
                }

                if (uiState.menuItems.isEmpty()) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(Res.string.buyer_shop_detail_menu_empty),
                            style = AppTheme.typography.bodyMedium,
                            color = AppTheme.colors.text.secondary,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(uiState.menuItems, key = { it.id }) { item ->
                            MenuItemRow(
                                item = item,
                                quantityInCart = uiState.quantityInCartForShop(item.id),
                                controlsEnabled = uiState.isShopAcceptingOrders,
                                onAdd = { onUiEvent(ShopDetailUiEvent.AddItem(item)) },
                                onIncrement = { onUiEvent(ShopDetailUiEvent.IncrementItem(item.id)) },
                                onDecrement = { onUiEvent(ShopDetailUiEvent.DecrementItem(item.id)) },
                            )
                        }
                    }
                }
            }
        }

        val cartAmounts = uiState.cart.amounts
        if (!uiState.cart.isEmpty && cartAmounts != null) {
            Divider()
            BottomCartBar(
                itemCount = uiState.cart.itemCount,
                formattedTotal = cartAmounts.customerPays.format(),
                onViewCart = onViewCart,
            )
        }
    }

    uiState.crossShopDialog?.let { dialog ->
        CrossShopConfirmationDialog(
            existingShopName = dialog.existingShopName,
            onConfirm = { onUiEvent(ShopDetailUiEvent.ConfirmStartNewCart) },
            onDismiss = { onUiEvent(ShopDetailUiEvent.KeepCurrentCart) },
        )
    }
}

@Composable
private fun ShopDetailTopBar(
    title: String,
    onBack: () -> Unit,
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
                text = title,
                style = AppTheme.typography.h6,
                fontWeight = FontWeight.Bold,
                color = AppTheme.colors.text.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ShopDetailHeader(
    shop: ShopDto,
    formattedDistance: String,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = AppTheme.colors.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = shop.name,
                    style = AppTheme.typography.h5,
                    fontWeight = FontWeight.Bold,
                    color = AppTheme.colors.text.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                BuyerShopStatusTag(status = shop.status)
            }

            if (shop.description.isNotBlank()) {
                Text(
                    text = shop.description,
                    style = AppTheme.typography.bodySmall,
                    color = AppTheme.colors.text.secondary,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.buyer_shop_list_prep_time, shop.avgPrepMinutes),
                    style = AppTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = AppTheme.colors.text.primary,
                )
                if (formattedDistance.isNotBlank()) {
                    Text(
                        text = formattedDistance,
                        style = AppTheme.typography.bodySmall,
                        color = AppTheme.colors.text.secondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun MenuItemRow(
    item: MenuItemDto,
    quantityInCart: Int,
    controlsEnabled: Boolean,
    onAdd: () -> Unit,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
) {
    val initial = item.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = AppTheme.colors.surfaceContainer,
        border = BorderStroke(1.dp, AppTheme.colors.outline.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier =
                Modifier
                    .size(42.dp)
                    .background(AppTheme.colors.primary.copy(alpha = 0.14f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = initial,
                    style = AppTheme.typography.h6,
                    fontWeight = FontWeight.Bold,
                    color = AppTheme.colors.primary,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = item.name,
                    style = AppTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = AppTheme.colors.text.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.price.format(),
                    style = AppTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = AppTheme.colors.text.secondary,
                )
            }

            when {
                !item.available -> {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = AppTheme.colors.background,
                    ) {
                        Text(
                            text = stringResource(Res.string.buyer_menu_unavailable),
                            style = AppTheme.typography.bodySmall,
                            color = AppTheme.colors.text.secondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                quantityInCart > 0 -> {
                    QuantityStepper(
                        quantity = quantityInCart,
                        enabled = controlsEnabled,
                        onDecrement = onDecrement,
                        onIncrement = onIncrement,
                    )
                }

                else -> {
                    Button(
                        onClick = onAdd,
                        enabled = controlsEnabled,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        colors =
                        ButtonDefaults.buttonColors(
                            containerColor = AppTheme.colors.primary,
                            contentColor = AppTheme.colors.onPrimary,
                        ),
                        modifier = Modifier.height(36.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.buyer_menu_add),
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
fun QuantityStepper(
    quantity: Int,
    enabled: Boolean,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        OutlinedButton(
            onClick = onDecrement,
            enabled = enabled,
            shape = RoundedCornerShape(6.dp),
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.size(32.dp),
        ) {
            Text(text = "−", fontWeight = FontWeight.Bold)
        }
        Text(
            text = quantity.toString(),
            style = AppTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = AppTheme.colors.text.primary,
        )
        OutlinedButton(
            onClick = onIncrement,
            enabled = enabled && quantity < CartStore.MAX_LINE_QUANTITY,
            shape = RoundedCornerShape(6.dp),
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.size(32.dp),
        ) {
            Text(text = "+", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun BottomCartBar(
    itemCount: Int,
    formattedTotal: String,
    onViewCart: () -> Unit,
) {
    val summaryText =
        if (itemCount == 1) {
            stringResource(Res.string.buyer_cart_bar_one, formattedTotal)
        } else {
            stringResource(Res.string.buyer_cart_bar_many, itemCount, formattedTotal)
        }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = AppTheme.colors.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = summaryText,
                style = AppTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = AppTheme.colors.text.primary,
            )
            Button(
                onClick = onViewCart,
                shape = RoundedCornerShape(8.dp),
                colors =
                ButtonDefaults.buttonColors(
                    containerColor = AppTheme.colors.primary,
                    contentColor = AppTheme.colors.onPrimary,
                ),
            ) {
                Text(
                    text = stringResource(Res.string.buyer_cart_bar_view),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun CrossShopConfirmationDialog(
    existingShopName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(Res.string.buyer_cross_shop_title),
                style = AppTheme.typography.h6,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Text(
                text = stringResource(Res.string.buyer_cross_shop_message, existingShopName),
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
                Text(text = stringResource(Res.string.buyer_cross_shop_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(Res.string.buyer_cross_shop_keep))
            }
        },
    )
}

@Preview
@Composable
private fun ShopDetailScreenPreview() {
    val shop = ShopDto("shop-1", "Campus Canteen", "Main canteen", 30.7338, 76.7798, ShopStatus.ACCEPTING, 10)
    val items =
        listOf(
            MenuItemDto("shop-1-item-1", "shop-1", "Veg Sandwich", Money(6_000L), null, true),
            MenuItemDto("shop-1-item-2", "shop-1", "Masala Dosa", Money(8_000L), null, true),
            MenuItemDto("shop-1-item-3", "shop-1", "Cold Coffee", Money(5_000L), null, false),
        )
    AppTheme {
        ShopDetailScreen(
            uiState =
            ShopDetailUiState(
                isLoading = false,
                shop = shop,
                formattedDistance = "68 m",
                menuItems = items,
                cart =
                Cart(
                    shopId = "shop-1",
                    shopName = "Campus Canteen",
                    lines = listOf(CartLine("shop-1-item-2", "Masala Dosa", Money(8_000L), 2)),
                ),
            ),
            onUiEvent = {},
            onBack = {},
            onViewCart = {},
        )
    }
}
