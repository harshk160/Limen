package io.github.harshk160.limen.presentation.screens.shopdetail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.remember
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
import io.github.harshk160.limen.designsystem.components.LimenDefaults
import io.github.harshk160.limen.designsystem.components.LimenPrimaryButton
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
            .systemBarsPadding(),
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
                        LimenPrimaryButton(
                            onClick = { onUiEvent(ShopDetailUiEvent.Retry) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = stringResource(Res.string.buyer_retry),
                                style = AppTheme.typography.button,
                            )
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
                    val errorPair = AppTheme.statusColors.error
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = errorPair.container,
                    ) {
                        Text(
                            text = stringResource(Res.string.buyer_shop_detail_paused_banner),
                            style = AppTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = errorPair.content,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }

                AnimatedVisibility(visible = uiState.isMaxDistinctLinesErrorVisible) {
                    val errorPair = AppTheme.statusColors.error
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = errorPair.container,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(Res.string.buyer_cart_max_lines),
                                style = AppTheme.typography.bodySmall,
                                color = errorPair.content,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { onUiEvent(ShopDetailUiEvent.DismissLimitMessage) }) {
                                Text(
                                    text = stringResource(Res.string.shop_dashboard_dismiss),
                                    color = errorPair.content,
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
                text = title,
                style = AppTheme.typography.h2,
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
        color = AppTheme.colors.surface,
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
                    style = AppTheme.typography.h2,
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
        shape = AppTheme.shapes.large,
        color = AppTheme.colors.surface,
        border = BorderStroke(1.dp, AppTheme.colors.outline),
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
                    .background(AppTheme.colors.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = initial,
                    style = AppTheme.typography.h3,
                    color = AppTheme.colors.primary,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = item.name,
                    style = AppTheme.typography.subheading,
                    color = AppTheme.colors.text.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.price.format(),
                    style = AppTheme.typography.price,
                    color = AppTheme.colors.text.primary,
                )
            }

            when {
                !item.available -> {
                    Surface(
                        shape = AppTheme.shapes.small,
                        color = AppTheme.colors.surfaceVariant,
                    ) {
                        Text(
                            text = stringResource(Res.string.buyer_menu_unavailable),
                            style = AppTheme.typography.badge,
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
                    val addInteraction = remember { MutableInteractionSource() }
                    val isPressed by addInteraction.collectIsPressedAsState()
                    val isHovered by addInteraction.collectIsHoveredAsState()

                    Button(
                        onClick = onAdd,
                        enabled = controlsEnabled,
                        shape = AppTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        colors = LimenDefaults.compactAddButtonColors(active = isPressed || isHovered),
                        interactionSource = addInteraction,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.buyer_menu_add),
                            style = AppTheme.typography.button,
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
            shape = AppTheme.shapes.small,
            border = LimenDefaults.secondaryButtonBorder(enabled = enabled),
            colors = LimenDefaults.secondaryButtonColors(),
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.size(36.dp),
        ) {
            Text(text = "−", fontWeight = FontWeight.Bold)
        }
        Text(
            text = quantity.toString(),
            style = AppTheme.typography.subheading,
            color = AppTheme.colors.text.primary,
        )
        val canIncrement = enabled && quantity < CartStore.MAX_LINE_QUANTITY
        OutlinedButton(
            onClick = onIncrement,
            enabled = canIncrement,
            shape = AppTheme.shapes.small,
            border = LimenDefaults.secondaryButtonBorder(enabled = canIncrement),
            colors = LimenDefaults.secondaryButtonColors(),
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.size(36.dp),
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

    Box(
        modifier =
        Modifier
            .fillMaxWidth()
            .background(AppTheme.colors.background)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onViewCart),
            shape = AppTheme.shapes.cartBar,
            color = AppTheme.colors.primary,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = summaryText,
                    style = AppTheme.typography.subheading,
                    color = AppTheme.colors.onPrimary,
                )
                Text(
                    text = stringResource(Res.string.buyer_cart_bar_view),
                    style = AppTheme.typography.button,
                    color = AppTheme.colors.onPrimary,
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
        containerColor = AppTheme.colors.surfaceElevated,
        shape = AppTheme.shapes.extraLarge,
        title = {
            Text(
                text = stringResource(Res.string.buyer_cross_shop_title),
                style = AppTheme.typography.h3,
                color = AppTheme.colors.text.primary,
            )
        },
        text = {
            Text(
                text = stringResource(Res.string.buyer_cross_shop_message, existingShopName),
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
                    text = stringResource(Res.string.buyer_cross_shop_confirm),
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
                    text = stringResource(Res.string.buyer_cross_shop_keep),
                    style = AppTheme.typography.button,
                )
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
