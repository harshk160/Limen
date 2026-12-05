package io.github.harshk160.limen.presentation.screens.shoplist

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.dto.ShopDto
import io.github.harshk160.limen.designsystem.components.Divider
import io.github.harshk160.limen.designsystem.theme.AppTheme
import io.github.harshk160.limen.designsystem.theme.StatusColorPair
import io.github.harshk160.limen.generated.resources.Res
import io.github.harshk160.limen.generated.resources.buyer_shop_list_empty
import io.github.harshk160.limen.generated.resources.buyer_shop_list_loading
import io.github.harshk160.limen.generated.resources.buyer_shop_list_logout
import io.github.harshk160.limen.generated.resources.buyer_shop_list_my_orders
import io.github.harshk160.limen.generated.resources.buyer_shop_list_prep_time
import io.github.harshk160.limen.generated.resources.buyer_shop_list_refresh
import io.github.harshk160.limen.generated.resources.buyer_shop_list_show_paused
import io.github.harshk160.limen.generated.resources.buyer_shop_list_title
import io.github.harshk160.limen.generated.resources.buyer_shop_list_unreachable
import io.github.harshk160.limen.generated.resources.buyer_shop_status_accepting
import io.github.harshk160.limen.generated.resources.buyer_shop_status_paused
import io.github.harshk160.limen.generated.resources.buyer_shop_status_rush
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun ShopListScreen(
    viewModel: ShopListViewModel,
    onShopClick: (String) -> Unit,
    onLoggedOut: () -> Unit,
    onMyOrdersClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.isLoggedOut) {
        if (uiState.isLoggedOut) {
            viewModel.onLogoutHandled()
            onLoggedOut()
        }
    }

    DisposableEffect(viewModel) {
        viewModel.startPolling()
        onDispose {
            viewModel.stopPolling()
        }
    }

    ShopListScreen(
        uiState = uiState,
        onUiEvent = viewModel::onUiEvent,
        onShopClick = onShopClick,
        onMyOrdersClick = onMyOrdersClick,
        modifier = modifier,
    )
}

@Composable
fun ShopListScreen(
    uiState: ShopListUiState,
    onUiEvent: (ShopListUiEvent) -> Unit,
    onShopClick: (String) -> Unit,
    onMyOrdersClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
        modifier
            .fillMaxSize()
            .background(AppTheme.colors.background)
            .systemBarsPadding(),
    ) {
        ShopListTopBar(
            isRefreshing = uiState.isRefreshing,
            onRefresh = { onUiEvent(ShopListUiEvent.Refresh) },
            onMyOrders = onMyOrdersClick,
            onLogout = { onUiEvent(ShopListUiEvent.Logout) },
        )

        Divider()

        Row(
            modifier =
            Modifier
                .fillMaxWidth()
                .background(AppTheme.colors.surface)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(Res.string.buyer_shop_list_show_paused),
                style = AppTheme.typography.bodySmall,
                color = AppTheme.colors.text.primary,
                modifier = Modifier.weight(1f).padding(end = 12.dp),
            )
            Switch(
                checked = uiState.showNotAccepting,
                onCheckedChange = { onUiEvent(ShopListUiEvent.ToggleShowNotAccepting(it)) },
            )
        }

        Divider()

        AnimatedVisibility(visible = uiState.isServerUnreachable) {
            val warning = AppTheme.statusColors.warning
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = warning.container,
            ) {
                Text(
                    text = stringResource(Res.string.buyer_shop_list_unreachable),
                    style = AppTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = warning.content,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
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
                            text = stringResource(Res.string.buyer_shop_list_loading),
                            style = AppTheme.typography.bodyMedium,
                            color = AppTheme.colors.text.secondary,
                        )
                    }
                }
            }

            uiState.shops.isEmpty() -> {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(Res.string.buyer_shop_list_empty),
                        style = AppTheme.typography.bodyMedium,
                        color = AppTheme.colors.text.secondary,
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(uiState.shops, key = { it.shop.id }) { item ->
                        ShopListCard(
                            item = item,
                            onClick = { onShopClick(item.shop.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShopListTopBar(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onMyOrders: () -> Unit,
    onLogout: () -> Unit,
) {
    val compactPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
    val actionColors = ButtonDefaults.textButtonColors(contentColor = AppTheme.colors.primary)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = AppTheme.colors.surface,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(Res.string.buyer_shop_list_title),
                style = AppTheme.typography.h2,
                color = AppTheme.colors.text.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 4.dp),
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = AppTheme.colors.primary,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                TextButton(
                    onClick = onRefresh,
                    enabled = !isRefreshing,
                    contentPadding = compactPadding,
                    colors = actionColors,
                ) {
                    Text(
                        text = stringResource(Res.string.buyer_shop_list_refresh),
                        style = AppTheme.typography.button,
                        maxLines = 1,
                    )
                }
                TextButton(
                    onClick = onMyOrders,
                    contentPadding = compactPadding,
                    colors = actionColors,
                ) {
                    Text(
                        text = stringResource(Res.string.buyer_shop_list_my_orders),
                        style = AppTheme.typography.button,
                        maxLines = 1,
                    )
                }
                TextButton(
                    onClick = onLogout,
                    contentPadding = compactPadding,
                    colors = actionColors,
                ) {
                    Text(
                        text = stringResource(Res.string.buyer_shop_list_logout),
                        style = AppTheme.typography.button,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ShopListCard(
    item: ShopListItem,
    onClick: () -> Unit,
) {
    val shop = item.shop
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
                Text(
                    text = shop.name,
                    style = AppTheme.typography.h3,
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
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.buyer_shop_list_prep_time, shop.avgPrepMinutes),
                    style = AppTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = AppTheme.colors.text.primary,
                )
                Text(
                    text = item.formattedDistance,
                    style = AppTheme.typography.bodySmall,
                    color = AppTheme.colors.text.secondary,
                )
            }
        }
    }
}

@Composable
fun BuyerShopStatusTag(
    status: ShopStatus,
    modifier: Modifier = Modifier,
) {
    val statusPair = buyerShopStatusColors(status)
    Surface(
        modifier = modifier,
        shape = AppTheme.shapes.small,
        color = statusPair.container,
    ) {
        Text(
            text = stringResource(buyerShopStatusLabelRes(status)),
            style = AppTheme.typography.badge,
            color = statusPair.content,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

fun buyerShopStatusLabelRes(status: ShopStatus): StringResource = when (status) {
    ShopStatus.ACCEPTING -> Res.string.buyer_shop_status_accepting
    ShopStatus.RUSH -> Res.string.buyer_shop_status_rush
    ShopStatus.PAUSED -> Res.string.buyer_shop_status_paused
}

@Composable
private fun buyerShopStatusColors(status: ShopStatus): StatusColorPair = when (status) {
    ShopStatus.ACCEPTING -> AppTheme.statusColors.success
    ShopStatus.RUSH -> AppTheme.statusColors.warning
    ShopStatus.PAUSED -> AppTheme.statusColors.error
}

@Preview
@Composable
private fun ShopListScreenPreview() {
    val sampleShops =
        listOf(
            ShopDto("shop-1", "Campus Canteen", "Hot meals and snacks", 30.7338, 76.7798, ShopStatus.ACCEPTING, 10),
            ShopDto("shop-2", "Chai Point", "Tea, coffee and quick bites", 30.7346, 76.7804, ShopStatus.RUSH, 15),
            ShopDto("shop-3", "Roll Express", "Fresh rolls and wraps", 30.7355, 76.7812, ShopStatus.PAUSED, 12),
        )
    AppTheme {
        ShopListScreen(
            uiState =
            ShopListUiState(
                isLoading = false,
                showNotAccepting = true,
                shops = buildShopListItems(sampleShops, showNotAccepting = true),
            ),
            onUiEvent = {},
            onShopClick = {},
        )
    }
}
