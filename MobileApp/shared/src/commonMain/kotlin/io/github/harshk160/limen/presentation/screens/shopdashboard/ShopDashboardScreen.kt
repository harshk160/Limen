package io.github.harshk160.limen.presentation.screens.shopdashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.dto.ShopDto
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.core.money.OrderLine
import io.github.harshk160.limen.core.money.calculateOrderAmounts
import io.github.harshk160.limen.designsystem.components.DemoNoticeBanner
import io.github.harshk160.limen.designsystem.components.Divider
import io.github.harshk160.limen.designsystem.components.LimenDefaults
import io.github.harshk160.limen.designsystem.components.LimenPrimaryButton
import io.github.harshk160.limen.designsystem.theme.AppTheme
import io.github.harshk160.limen.designsystem.theme.StatusColorPair
import io.github.harshk160.limen.generated.resources.Res
import io.github.harshk160.limen.generated.resources.btn_hide
import io.github.harshk160.limen.generated.resources.btn_show
import io.github.harshk160.limen.generated.resources.order_status_approval_timed_out
import io.github.harshk160.limen.generated.resources.order_status_approved
import io.github.harshk160.limen.generated.resources.order_status_cancelled
import io.github.harshk160.limen.generated.resources.order_status_completed
import io.github.harshk160.limen.generated.resources.order_status_created
import io.github.harshk160.limen.generated.resources.order_status_payment_confirmed
import io.github.harshk160.limen.generated.resources.order_status_payment_timed_out
import io.github.harshk160.limen.generated.resources.order_status_preparing
import io.github.harshk160.limen.generated.resources.order_status_ready
import io.github.harshk160.limen.generated.resources.order_status_rejected
import io.github.harshk160.limen.generated.resources.shop_action_approve
import io.github.harshk160.limen.generated.resources.shop_action_cancel_order
import io.github.harshk160.limen.generated.resources.shop_action_enter_pickup_otp
import io.github.harshk160.limen.generated.resources.shop_action_mark_ready
import io.github.harshk160.limen.generated.resources.shop_action_reject
import io.github.harshk160.limen.generated.resources.shop_action_start_preparing
import io.github.harshk160.limen.generated.resources.shop_action_waiting_customer_payment
import io.github.harshk160.limen.generated.resources.shop_cancel_dialog_back
import io.github.harshk160.limen.generated.resources.shop_cancel_dialog_confirm
import io.github.harshk160.limen.generated.resources.shop_cancel_dialog_message
import io.github.harshk160.limen.generated.resources.shop_cancel_dialog_title
import io.github.harshk160.limen.generated.resources.shop_dashboard_col_empty
import io.github.harshk160.limen.generated.resources.shop_dashboard_col_new
import io.github.harshk160.limen.generated.resources.shop_dashboard_col_preparing
import io.github.harshk160.limen.generated.resources.shop_dashboard_col_ready
import io.github.harshk160.limen.generated.resources.shop_dashboard_col_to_prepare
import io.github.harshk160.limen.generated.resources.shop_dashboard_col_waiting_payment
import io.github.harshk160.limen.generated.resources.shop_dashboard_connection_lost
import io.github.harshk160.limen.generated.resources.shop_dashboard_countdown_approval
import io.github.harshk160.limen.generated.resources.shop_dashboard_countdown_payment
import io.github.harshk160.limen.generated.resources.shop_dashboard_demo_banner
import io.github.harshk160.limen.generated.resources.shop_dashboard_dismiss
import io.github.harshk160.limen.generated.resources.shop_dashboard_loading
import io.github.harshk160.limen.generated.resources.shop_dashboard_logout
import io.github.harshk160.limen.generated.resources.shop_dashboard_new_badge
import io.github.harshk160.limen.generated.resources.shop_dashboard_new_order_banner
import io.github.harshk160.limen.generated.resources.shop_dashboard_order_id
import io.github.harshk160.limen.generated.resources.shop_dashboard_order_just_changed
import io.github.harshk160.limen.generated.resources.shop_dashboard_order_line
import io.github.harshk160.limen.generated.resources.shop_dashboard_pending_settlement_many
import io.github.harshk160.limen.generated.resources.shop_dashboard_pending_settlement_one
import io.github.harshk160.limen.generated.resources.shop_dashboard_recent_empty
import io.github.harshk160.limen.generated.resources.shop_dashboard_recent_title
import io.github.harshk160.limen.generated.resources.shop_dashboard_sound_off
import io.github.harshk160.limen.generated.resources.shop_dashboard_sound_on
import io.github.harshk160.limen.generated.resources.shop_dashboard_status_label
import io.github.harshk160.limen.generated.resources.shop_dashboard_tab_menu
import io.github.harshk160.limen.generated.resources.shop_dashboard_tab_orders
import io.github.harshk160.limen.generated.resources.shop_dashboard_you_receive
import io.github.harshk160.limen.generated.resources.shop_login_title
import io.github.harshk160.limen.generated.resources.shop_otp_dialog_close
import io.github.harshk160.limen.generated.resources.shop_otp_dialog_complete
import io.github.harshk160.limen.generated.resources.shop_otp_dialog_subtitle
import io.github.harshk160.limen.generated.resources.shop_otp_dialog_title
import io.github.harshk160.limen.generated.resources.shop_otp_error_locked
import io.github.harshk160.limen.generated.resources.shop_otp_field_label
import io.github.harshk160.limen.generated.resources.shop_status_accepting
import io.github.harshk160.limen.generated.resources.shop_status_paused
import io.github.harshk160.limen.generated.resources.shop_status_rush
import io.github.harshk160.limen.presentation.screens.shopmenu.ShopMenuTab
import io.github.harshk160.limen.presentation.screens.shopmenu.ShopMenuUiEvent
import io.github.harshk160.limen.presentation.screens.shopmenu.ShopMenuUiState
import io.github.harshk160.limen.presentation.screens.shopmenu.ShopMenuViewModel
import io.github.harshk160.limen.presentation.util.OrderCountdown
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.TimeSource

private const val COUNTDOWN_TICK_MILLIS: Long = 1_000L
private const val BOARD_COLUMN_COUNT: Int = 5

@Composable
fun ShopDashboardScreen(
    viewModel: ShopDashboardViewModel,
    menuViewModel: ShopMenuViewModel,
    onLoggedOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val menuUiState by menuViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.isLoggedOut) {
        if (uiState.isLoggedOut) {
            viewModel.onLogoutHandled()
            onLoggedOut()
        }
    }

    LaunchedEffect(uiState.selectedTab) {
        if (uiState.selectedTab == ShopDashboardTab.MENU) {
            menuViewModel.onUiEvent(ShopMenuUiEvent.EnsureLoaded)
        }
    }

    DisposableEffect(viewModel) {
        viewModel.startPolling()
        onDispose {
            viewModel.stopPolling()
        }
    }

    // Track local monotonic elapsed time since the most recent successful poll so countdowns
    // tick every second using the server's clock (never the device wall clock alone).
    val pollMark = remember(uiState.pollRevision) { TimeSource.Monotonic.markNow() }
    var elapsedSincePollMillis by remember(uiState.pollRevision) { mutableStateOf(0L) }

    LaunchedEffect(pollMark) {
        while (true) {
            elapsedSincePollMillis = pollMark.elapsedNow().inWholeMilliseconds
            delay(COUNTDOWN_TICK_MILLIS)
        }
    }

    ShopDashboardScreen(
        uiState = uiState,
        elapsedSincePollMillis = elapsedSincePollMillis,
        onUiEvent = viewModel::onUiEvent,
        menuUiState = menuUiState,
        onMenuUiEvent = menuViewModel::onUiEvent,
        modifier = modifier,
    )
}

@Composable
fun ShopDashboardScreen(
    uiState: ShopDashboardUiState,
    elapsedSincePollMillis: Long,
    onUiEvent: (ShopDashboardUiEvent) -> Unit,
    menuUiState: ShopMenuUiState = ShopMenuUiState(),
    onMenuUiEvent: (ShopMenuUiEvent) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().background(AppTheme.colors.background),
    ) {
        ShopDashboardTopBar(
            shopName = uiState.shop?.name ?: stringResource(Res.string.shop_login_title),
            displayName = uiState.signedInDisplayName,
            selectedStatus = uiState.selectedStatus,
            isStatusUpdating = uiState.isStatusUpdating,
            canChangeStatus = uiState.shop != null && !uiState.isStatusUpdating,
            pendingSettlement = uiState.pendingSettlement,
            isSoundEnabled = uiState.isSoundEnabled,
            onSelectStatus = { onUiEvent(ShopDashboardUiEvent.SelectShopStatus(it)) },
            onToggleSound = { onUiEvent(ShopDashboardUiEvent.ToggleSound) },
            onLogout = { onUiEvent(ShopDashboardUiEvent.Logout) },
        )

        Divider()

        ShopDashboardDemoBanner()

        Divider()

        uiState.newOrderBanners.forEach { banner ->
            NewOrderAlertBanner(
                banner = banner,
                onDismiss = { onUiEvent(ShopDashboardUiEvent.DismissNewOrderBanner(banner.orderId)) },
            )
        }

        AnimatedVisibility(visible = uiState.isConnectionLost) {
            DashboardBanner(
                text = stringResource(Res.string.shop_dashboard_connection_lost),
                statusPair = AppTheme.statusColors.warning,
                onDismiss = null,
            )
        }

        uiState.statusErrorMessage?.let { message ->
            DashboardBanner(
                text = message,
                statusPair = AppTheme.statusColors.error,
                onDismiss = { onUiEvent(ShopDashboardUiEvent.DismissStatusError) },
            )
        }

        ShopDashboardTabBar(
            selectedTab = uiState.selectedTab,
            pendingApprovalCount = uiState.pendingApprovalCount,
            onSelectTab = { onUiEvent(ShopDashboardUiEvent.SelectTab(it)) },
        )

        Divider()

        when (uiState.selectedTab) {
            ShopDashboardTab.ORDERS -> {
                uiState.actionMessage?.let { message ->
                    DashboardBanner(
                        text = resolveDashboardMessage(message),
                        statusPair = AppTheme.statusColors.error,
                        onDismiss = { onUiEvent(ShopDashboardUiEvent.DismissActionMessage) },
                    )
                }

                if (uiState.isLoading) {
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
                                text = stringResource(Res.string.shop_dashboard_loading),
                                style = AppTheme.typography.bodyMedium,
                                color = AppTheme.colors.text.secondary,
                            )
                        }
                    }
                } else {
                    OrderBoardColumns(
                        groupedOrders = uiState.groupedOrders,
                        busyOrderIds = uiState.busyOrderIds,
                        newOrderChipIds = uiState.newOrderChipIds,
                        elapsedSincePollMillis = elapsedSincePollMillis,
                        onUiEvent = onUiEvent,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )

                    Divider()

                    RecentOrdersSection(
                        recentOrders = uiState.groupedOrders.recentOrders,
                        isExpanded = uiState.isRecentExpanded,
                        elapsedSincePollMillis = elapsedSincePollMillis,
                        onToggleExpanded = { onUiEvent(ShopDashboardUiEvent.ToggleRecentSection) },
                    )
                }
            }

            ShopDashboardTab.MENU -> {
                ShopMenuTab(
                    uiState = menuUiState,
                    onUiEvent = onMenuUiEvent,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        }
    }

    if (uiState.pendingCancelOrderId != null) {
        CancelOrderConfirmationDialog(
            onConfirm = { onUiEvent(ShopDashboardUiEvent.ConfirmCancelOrder) },
            onDismiss = { onUiEvent(ShopDashboardUiEvent.DismissCancelOrder) },
        )
    }

    uiState.otpDialog?.let { otpDialog ->
        PickupOtpDialog(
            dialog = otpDialog,
            onOtpChange = { onUiEvent(ShopDashboardUiEvent.OtpInputChanged(it)) },
            onSubmit = { onUiEvent(ShopDashboardUiEvent.SubmitOtp) },
            onDismiss = { onUiEvent(ShopDashboardUiEvent.DismissOtpDialog) },
        )
    }
}

@Composable
private fun ShopDashboardTabBar(
    selectedTab: ShopDashboardTab,
    pendingApprovalCount: Int,
    onSelectTab: (ShopDashboardTab) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = AppTheme.colors.surface,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DashboardTabItem(
                label = stringResource(Res.string.shop_dashboard_tab_orders),
                badgeCount = pendingApprovalCount,
                selected = selectedTab == ShopDashboardTab.ORDERS,
                onClick = { onSelectTab(ShopDashboardTab.ORDERS) },
            )
            DashboardTabItem(
                label = stringResource(Res.string.shop_dashboard_tab_menu),
                badgeCount = 0,
                selected = selectedTab == ShopDashboardTab.MENU,
                onClick = { onSelectTab(ShopDashboardTab.MENU) },
            )
        }
    }
}

@Composable
private fun DashboardTabItem(
    label: String,
    badgeCount: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val pillShape = AppTheme.shapes.small
    val containerColor = if (selected) AppTheme.colors.primaryContainer else Color.Transparent
    val labelColor = if (selected) AppTheme.colors.primary else AppTheme.colors.text.secondary

    Row(
        modifier =
        Modifier
            .heightIn(min = 44.dp)
            .clip(pillShape)
            .background(containerColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            style = AppTheme.typography.subheading,
            color = labelColor,
        )
        if (badgeCount > 0) {
            Surface(
                shape = AppTheme.shapes.small,
                color = AppTheme.colors.primary,
            ) {
                Text(
                    text = badgeCount.toString(),
                    style = AppTheme.typography.badge,
                    color = AppTheme.colors.onPrimary,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun ShopDashboardDemoBanner() {
    DemoNoticeBanner(
        text = stringResource(Res.string.shop_dashboard_demo_banner),
    )
}

@Composable
private fun NewOrderAlertBanner(
    banner: NewOrderBanner,
    onDismiss: () -> Unit,
) {
    val brandTag = AppTheme.statusColors.brandTag
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = brandTag.container,
        border = BorderStroke(1.dp, AppTheme.colors.outline),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text =
                stringResource(
                    Res.string.shop_dashboard_new_order_banner,
                    banner.shortOrderId,
                    banner.buyerName,
                ),
                style = AppTheme.typography.subheading,
                color = brandTag.content,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = brandTag.content),
            ) {
                Text(
                    text = stringResource(Res.string.shop_dashboard_dismiss),
                    style = AppTheme.typography.button,
                )
            }
        }
    }
}

@Composable
private fun resolveDashboardMessage(message: DashboardMessage): String = when (message) {
    DashboardMessage.OrderJustChanged -> stringResource(Res.string.shop_dashboard_order_just_changed)
    is DashboardMessage.Text -> message.message
}

@Composable
private fun resolveOtpErrorText(error: OtpDialogError): String = when (error) {
    OtpDialogError.Locked -> stringResource(Res.string.shop_otp_error_locked)
    is OtpDialogError.ServerMessage -> error.message
}

@Composable
private fun PickupOtpDialog(
    dialog: OtpDialogUiState,
    onOtpChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val textFieldColors = LimenDefaults.textFieldColors()
    val submitOnEnterModifier =
        Modifier.onPreviewKeyEvent { keyEvent ->
            if (
                keyEvent.type == KeyEventType.KeyDown &&
                (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter) &&
                dialog.isSubmitEnabled
            ) {
                onSubmit()
                true
            } else {
                false
            }
        }

    AlertDialog(
        onDismissRequest = {
            if (!dialog.isSubmitting) onDismiss()
        },
        containerColor = AppTheme.colors.surfaceElevated,
        shape = AppTheme.shapes.extraLarge,
        title = {
            Text(
                text = stringResource(Res.string.shop_otp_dialog_title, dialog.shortOrderId),
                style = AppTheme.typography.h3,
                color = AppTheme.colors.text.primary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(Res.string.shop_otp_dialog_subtitle, dialog.buyerName),
                    style = AppTheme.typography.bodyMedium,
                    color = AppTheme.colors.text.secondary,
                )
                OutlinedTextField(
                    value = dialog.otpInput,
                    onValueChange = onOtpChange,
                    label = { Text(stringResource(Res.string.shop_otp_field_label)) },
                    singleLine = true,
                    enabled = !dialog.isSubmitting && !dialog.isLocked,
                    isError = dialog.error != null,
                    shape = AppTheme.shapes.medium,
                    colors = textFieldColors,
                    supportingText =
                    dialog.error?.let { error ->
                        {
                            Text(
                                text = resolveOtpErrorText(error),
                                color = AppTheme.colors.status.error,
                            )
                        }
                    },
                    keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions =
                    KeyboardActions(
                        onDone = {
                            if (dialog.isSubmitEnabled) onSubmit()
                        },
                    ),
                    modifier = Modifier.fillMaxWidth().then(submitOnEnterModifier),
                )
            }
        },
        confirmButton = {
            LimenPrimaryButton(
                onClick = onSubmit,
                enabled = dialog.isSubmitEnabled,
                shape = AppTheme.shapes.medium,
                modifier = Modifier.heightIn(min = 44.dp),
            ) {
                if (dialog.isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = AppTheme.colors.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = stringResource(Res.string.shop_otp_dialog_complete),
                    style = AppTheme.typography.button,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !dialog.isSubmitting,
                colors = ButtonDefaults.textButtonColors(contentColor = AppTheme.colors.primary),
            ) {
                Text(
                    text = stringResource(Res.string.shop_otp_dialog_close),
                    style = AppTheme.typography.button,
                )
            }
        },
    )
}

@Composable
private fun CancelOrderConfirmationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppTheme.colors.surfaceElevated,
        shape = AppTheme.shapes.extraLarge,
        title = {
            Text(
                text = stringResource(Res.string.shop_cancel_dialog_title),
                style = AppTheme.typography.h3,
                color = AppTheme.colors.text.primary,
            )
        },
        text = {
            Text(
                text = stringResource(Res.string.shop_cancel_dialog_message),
                style = AppTheme.typography.bodyMedium,
                color = AppTheme.colors.text.secondary,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = AppTheme.shapes.medium,
                colors = LimenDefaults.destructiveButtonColors(),
                modifier = Modifier.heightIn(min = 44.dp),
            ) {
                Text(
                    text = stringResource(Res.string.shop_cancel_dialog_confirm),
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
                    text = stringResource(Res.string.shop_cancel_dialog_back),
                    style = AppTheme.typography.button,
                )
            }
        },
    )
}

@Composable
private fun ShopDashboardTopBar(
    shopName: String,
    displayName: String,
    selectedStatus: ShopStatus?,
    isStatusUpdating: Boolean,
    canChangeStatus: Boolean,
    pendingSettlement: PendingSettlementSummary,
    isSoundEnabled: Boolean,
    onSelectStatus: (ShopStatus) -> Unit,
    onToggleSound: () -> Unit,
    onLogout: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = AppTheme.colors.surface,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = shopName,
                    style = AppTheme.typography.h2,
                    color = AppTheme.colors.text.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (displayName.isNotBlank()) {
                    Text(
                        text = displayName,
                        style = AppTheme.typography.bodySmall,
                        color = AppTheme.colors.text.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(Res.string.shop_dashboard_status_label),
                    style = AppTheme.typography.bodySmall,
                    color = AppTheme.colors.text.secondary,
                )
                ShopStatusChips(
                    selectedStatus = selectedStatus,
                    enabled = canChangeStatus,
                    onSelectStatus = onSelectStatus,
                )
                if (isStatusUpdating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = AppTheme.colors.primary,
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PendingSettlementPill(summary = pendingSettlement)

                FilterChip(
                    selected = isSoundEnabled,
                    onClick = onToggleSound,
                    shape = AppTheme.shapes.small,
                    border = LimenDefaults.filterChipBorder(selected = isSoundEnabled, enabled = true),
                    colors = LimenDefaults.filterChipColors(),
                    label = {
                        Text(
                            text =
                            stringResource(
                                if (isSoundEnabled) Res.string.shop_dashboard_sound_on else Res.string.shop_dashboard_sound_off,
                            ),
                            style = AppTheme.typography.badge,
                        )
                    },
                )

                OutlinedButton(
                    onClick = onLogout,
                    shape = AppTheme.shapes.medium,
                    border = LimenDefaults.secondaryButtonBorder(enabled = true),
                    colors = LimenDefaults.secondaryButtonColors(),
                    modifier = Modifier.heightIn(min = 44.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.shop_dashboard_logout),
                        style = AppTheme.typography.button,
                    )
                }
            }
        }
    }
}

@Composable
private fun PendingSettlementPill(summary: PendingSettlementSummary) {
    val formattedAmount = summary.totalAmount.format()
    val label =
        if (summary.orderCount == 1) {
            stringResource(Res.string.shop_dashboard_pending_settlement_one, formattedAmount)
        } else {
            stringResource(
                Res.string.shop_dashboard_pending_settlement_many,
                formattedAmount,
                summary.orderCount,
            )
        }
    Surface(
        shape = AppTheme.shapes.small,
        color = AppTheme.colors.surfaceElevated,
        border = BorderStroke(1.dp, AppTheme.colors.outline),
    ) {
        Text(
            text = label,
            style = AppTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = AppTheme.colors.text.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun ShopStatusChips(
    selectedStatus: ShopStatus?,
    enabled: Boolean,
    onSelectStatus: (ShopStatus) -> Unit,
) {
    val statuses =
        remember {
            listOf(
                ShopStatus.ACCEPTING to Res.string.shop_status_accepting,
                ShopStatus.PAUSED to Res.string.shop_status_paused,
                ShopStatus.RUSH to Res.string.shop_status_rush,
            )
        }

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        statuses.forEach { (status, labelRes) ->
            val selected = selectedStatus == status
            FilterChip(
                selected = selected,
                onClick = { onSelectStatus(status) },
                enabled = enabled,
                shape = AppTheme.shapes.small,
                border = LimenDefaults.filterChipBorder(selected = selected, enabled = enabled),
                colors = LimenDefaults.filterChipColors(),
                label = {
                    Text(
                        text = stringResource(labelRes),
                        style = AppTheme.typography.badge,
                    )
                },
            )
        }
    }
}

@Composable
private fun DashboardBanner(
    text: String,
    statusPair: StatusColorPair,
    onDismiss: (() -> Unit)?,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = statusPair.container,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = text,
                style = AppTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = statusPair.content,
                modifier = Modifier.weight(1f),
            )
            if (onDismiss != null) {
                TextButton(
                    onClick = onDismiss,
                    colors = ButtonDefaults.textButtonColors(contentColor = statusPair.content),
                ) {
                    Text(
                        text = stringResource(Res.string.shop_dashboard_dismiss),
                        style = AppTheme.typography.button,
                    )
                }
            }
        }
    }
}

@Composable
private fun OrderBoardColumns(
    groupedOrders: GroupedShopOrders,
    busyOrderIds: Set<String>,
    newOrderChipIds: Set<String>,
    elapsedSincePollMillis: Long,
    onUiEvent: (ShopDashboardUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val columns =
        listOf(
            OrderBoardColumnData(
                title = stringResource(Res.string.shop_dashboard_col_new),
                orders = groupedOrders.newOrders,
            ),
            OrderBoardColumnData(
                title = stringResource(Res.string.shop_dashboard_col_waiting_payment),
                orders = groupedOrders.waitingForPaymentOrders,
            ),
            OrderBoardColumnData(
                title = stringResource(Res.string.shop_dashboard_col_to_prepare),
                orders = groupedOrders.toPrepareOrders,
            ),
            OrderBoardColumnData(
                title = stringResource(Res.string.shop_dashboard_col_preparing),
                orders = groupedOrders.preparingOrders,
            ),
            OrderBoardColumnData(
                title = stringResource(Res.string.shop_dashboard_col_ready),
                orders = groupedOrders.readyOrders,
            ),
        )

    BoxWithConstraints(modifier = modifier.padding(16.dp)) {
        val spacing = 12.dp
        val totalSpacing = spacing * (BOARD_COLUMN_COUNT - 1)
        val columnWidth = ((maxWidth - totalSpacing) / BOARD_COLUMN_COUNT).coerceAtLeast(216.dp)

        Row(
            modifier = Modifier.fillMaxSize().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(spacing),
        ) {
            columns.forEach { column ->
                OrderBoardColumn(
                    title = column.title,
                    orders = column.orders,
                    busyOrderIds = busyOrderIds,
                    newOrderChipIds = newOrderChipIds,
                    elapsedSincePollMillis = elapsedSincePollMillis,
                    onUiEvent = onUiEvent,
                    modifier = Modifier.width(columnWidth).fillMaxHeight(),
                )
            }
        }
    }
}

private data class OrderBoardColumnData(
    val title: String,
    val orders: List<OrderDto>,
)

@Composable
private fun OrderBoardColumn(
    title: String,
    orders: List<OrderDto>,
    busyOrderIds: Set<String>,
    newOrderChipIds: Set<String>,
    elapsedSincePollMillis: Long,
    onUiEvent: (ShopDashboardUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val brandTag = AppTheme.statusColors.brandTag
    Surface(
        modifier = modifier,
        shape = AppTheme.shapes.large,
        color = AppTheme.colors.background,
        border = BorderStroke(1.dp, AppTheme.colors.outline),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    style = AppTheme.typography.subheading,
                    color = AppTheme.colors.text.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = AppTheme.shapes.small,
                    color = brandTag.container,
                ) {
                    Text(
                        text = orders.size.toString(),
                        style = AppTheme.typography.badge,
                        color = brandTag.content,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }

            Divider()

            if (orders.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Text(
                        text = stringResource(Res.string.shop_dashboard_col_empty),
                        style = AppTheme.typography.bodySmall,
                        color = AppTheme.colors.text.secondary,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(orders, key = { it.id }) { order ->
                        OrderCard(
                            order = order,
                            elapsedSincePollMillis = elapsedSincePollMillis,
                            isBusy = order.id in busyOrderIds,
                            isNew = order.id in newOrderChipIds,
                            onUiEvent = onUiEvent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderCard(
    order: OrderDto,
    elapsedSincePollMillis: Long,
    isBusy: Boolean = false,
    isNew: Boolean = false,
    onUiEvent: ((ShopDashboardUiEvent) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val brandTag = AppTheme.statusColors.brandTag
    val statusPair = shopOrderStatusColors(order.status)
    val warning = AppTheme.statusColors.warning
    val countdownText = OrderCountdown.formatForOrder(order, elapsedSincePollMillis)
    val countdownLabel =
        when {
            countdownText == null -> null

            order.status == OrderStatus.CREATED ->
                stringResource(Res.string.shop_dashboard_countdown_approval, countdownText)

            order.status == OrderStatus.APPROVED ->
                stringResource(Res.string.shop_dashboard_countdown_payment, countdownText)

            else -> null
        }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = AppTheme.shapes.large,
        color = AppTheme.colors.surface,
        border =
        BorderStroke(
            width = if (isNew) 1.5.dp else 1.dp,
            color = if (isNew) AppTheme.colors.primary else AppTheme.colors.outline,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text =
                        stringResource(
                            Res.string.shop_dashboard_order_id,
                            OrderCountdown.shortOrderId(order.id),
                        ),
                        style = AppTheme.typography.subheading,
                        color = AppTheme.colors.text.primary,
                    )
                    if (isNew) {
                        Surface(
                            shape = AppTheme.shapes.small,
                            color = brandTag.container,
                        ) {
                            Text(
                                text = stringResource(Res.string.shop_dashboard_new_badge),
                                style = AppTheme.typography.badge,
                                color = brandTag.content,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Surface(
                    shape = AppTheme.shapes.small,
                    color = statusPair.container,
                ) {
                    Text(
                        text = stringResource(orderStatusLabelRes(order.status)),
                        style = AppTheme.typography.badge,
                        color = statusPair.content,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            Text(
                text = order.buyerName,
                style = AppTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = AppTheme.colors.text.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                order.lines.forEach { line ->
                    Text(
                        text = stringResource(Res.string.shop_dashboard_order_line, line.name, line.quantity),
                        style = AppTheme.typography.bodySmall,
                        color = AppTheme.colors.text.secondary,
                    )
                }
            }

            Divider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.shop_dashboard_you_receive),
                    style = AppTheme.typography.bodySmall,
                    color = AppTheme.colors.text.secondary,
                )
                Text(
                    text = order.amounts.shopPayable.format(),
                    style = AppTheme.typography.price,
                    color = AppTheme.colors.text.primary,
                )
            }

            if (countdownLabel != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = AppTheme.shapes.small,
                    color = warning.container,
                ) {
                    Text(
                        text = countdownLabel,
                        style = AppTheme.typography.badge,
                        color = warning.content,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            if (onUiEvent != null) {
                OrderCardActions(
                    order = order,
                    isBusy = isBusy,
                    onUiEvent = onUiEvent,
                )
            }
        }
    }
}

@Composable
private fun shopOrderStatusColors(status: OrderStatus): StatusColorPair = when (status) {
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
private fun OrderCardActions(
    order: OrderDto,
    isBusy: Boolean,
    onUiEvent: (ShopDashboardUiEvent) -> Unit,
) {
    val compactPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
    val buttonShape = AppTheme.shapes.small

    when (order.status) {
        OrderStatus.CREATED -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LimenPrimaryButton(
                    onClick = { onUiEvent(ShopDashboardUiEvent.ApproveOrder(order.id)) },
                    enabled = !isBusy,
                    shape = buttonShape,
                    contentPadding = compactPadding,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.shop_action_approve),
                        style = AppTheme.typography.button,
                    )
                }
                OutlinedButton(
                    onClick = { onUiEvent(ShopDashboardUiEvent.RejectOrder(order.id)) },
                    enabled = !isBusy,
                    shape = buttonShape,
                    contentPadding = compactPadding,
                    border = LimenDefaults.destructiveButtonBorder(enabled = !isBusy),
                    colors = LimenDefaults.destructiveOutlinedButtonColors(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.shop_action_reject),
                        style = AppTheme.typography.button,
                    )
                }
            }
        }

        OrderStatus.APPROVED -> {
            Text(
                text = stringResource(Res.string.shop_action_waiting_customer_payment),
                style = AppTheme.typography.bodySmall,
                color = AppTheme.colors.text.secondary,
            )
        }

        OrderStatus.PAYMENT_CONFIRMED -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LimenPrimaryButton(
                    onClick = { onUiEvent(ShopDashboardUiEvent.PrepareOrder(order.id)) },
                    enabled = !isBusy,
                    shape = buttonShape,
                    contentPadding = compactPadding,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.shop_action_start_preparing),
                        style = AppTheme.typography.button,
                    )
                }
                OutlinedButton(
                    onClick = { onUiEvent(ShopDashboardUiEvent.RequestCancelOrder(order.id)) },
                    enabled = !isBusy,
                    shape = buttonShape,
                    contentPadding = compactPadding,
                    border = LimenDefaults.destructiveButtonBorder(enabled = !isBusy),
                    colors = LimenDefaults.destructiveOutlinedButtonColors(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.shop_action_cancel_order),
                        style = AppTheme.typography.button,
                    )
                }
            }
        }

        OrderStatus.PREPARING -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LimenPrimaryButton(
                    onClick = { onUiEvent(ShopDashboardUiEvent.MarkOrderReady(order.id)) },
                    enabled = !isBusy,
                    shape = buttonShape,
                    contentPadding = compactPadding,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.shop_action_mark_ready),
                        style = AppTheme.typography.button,
                    )
                }
                OutlinedButton(
                    onClick = { onUiEvent(ShopDashboardUiEvent.RequestCancelOrder(order.id)) },
                    enabled = !isBusy,
                    shape = buttonShape,
                    contentPadding = compactPadding,
                    border = LimenDefaults.destructiveButtonBorder(enabled = !isBusy),
                    colors = LimenDefaults.destructiveOutlinedButtonColors(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.shop_action_cancel_order),
                        style = AppTheme.typography.button,
                    )
                }
            }
        }

        OrderStatus.READY -> {
            LimenPrimaryButton(
                onClick = { onUiEvent(ShopDashboardUiEvent.OpenOtpDialog(order.id)) },
                enabled = !isBusy,
                shape = buttonShape,
                contentPadding = compactPadding,
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
            ) {
                Text(
                    text = stringResource(Res.string.shop_action_enter_pickup_otp),
                    style = AppTheme.typography.button,
                )
            }
        }

        OrderStatus.COMPLETED,
        OrderStatus.REJECTED,
        OrderStatus.APPROVAL_TIMED_OUT,
        OrderStatus.PAYMENT_TIMED_OUT,
        OrderStatus.CANCELLED,
        -> Unit
    }
}

@Composable
private fun RecentOrdersSection(
    recentOrders: List<OrderDto>,
    isExpanded: Boolean,
    elapsedSincePollMillis: Long,
    onToggleExpanded: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = AppTheme.colors.surface,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.shop_dashboard_recent_title, recentOrders.size),
                    style = AppTheme.typography.subheading,
                    color = AppTheme.colors.text.primary,
                )
                TextButton(
                    onClick = onToggleExpanded,
                    colors = ButtonDefaults.textButtonColors(contentColor = AppTheme.colors.primary),
                ) {
                    Text(
                        text = stringResource(if (isExpanded) Res.string.btn_hide else Res.string.btn_show),
                        style = AppTheme.typography.button,
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                if (recentOrders.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.shop_dashboard_recent_empty),
                        style = AppTheme.typography.bodySmall,
                        color = AppTheme.colors.text.secondary,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                } else {
                    Row(
                        modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .horizontalScroll(rememberScrollState())
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        recentOrders.forEach { order ->
                            OrderCard(
                                order = order,
                                elapsedSincePollMillis = elapsedSincePollMillis,
                                modifier = Modifier.width(240.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun orderStatusLabelRes(status: OrderStatus): StringResource = when (status) {
    OrderStatus.CREATED -> Res.string.order_status_created
    OrderStatus.APPROVED -> Res.string.order_status_approved
    OrderStatus.PAYMENT_CONFIRMED -> Res.string.order_status_payment_confirmed
    OrderStatus.PREPARING -> Res.string.order_status_preparing
    OrderStatus.READY -> Res.string.order_status_ready
    OrderStatus.COMPLETED -> Res.string.order_status_completed
    OrderStatus.REJECTED -> Res.string.order_status_rejected
    OrderStatus.APPROVAL_TIMED_OUT -> Res.string.order_status_approval_timed_out
    OrderStatus.PAYMENT_TIMED_OUT -> Res.string.order_status_payment_timed_out
    OrderStatus.CANCELLED -> Res.string.order_status_cancelled
}

@Preview
@Composable
private fun ShopDashboardScreenPreview() {
    val lines = listOf(OrderLine("shop-1-item-2", "Masala Dosa", Money(8_000L), 2))
    val previewOrder =
        OrderDto(
            id = "ord-demo-ab1234",
            shopId = "shop-1",
            shopName = "Campus Canteen",
            buyerId = "u-buyer-1",
            buyerName = "Buyer One",
            status = OrderStatus.CREATED,
            lines = lines,
            amounts = calculateOrderAmounts(lines),
            createdAtMillis = 1_000L,
            statusSinceMillis = 1_000L,
            serverNowMillis = 10_000L,
            approvalDeadlineMillis = 190_000L,
            paymentDeadlineMillis = null,
            otp = null,
        )
    AppTheme {
        ShopDashboardScreen(
            uiState =
            ShopDashboardUiState(
                isLoading = false,
                shop =
                ShopDto(
                    id = "shop-1",
                    name = "Campus Canteen",
                    description = "Main canteen",
                    latitude = 30.7333,
                    longitude = 76.7794,
                    status = ShopStatus.ACCEPTING,
                    avgPrepMinutes = 10,
                ),
                signedInDisplayName = "Campus Canteen Owner",
                selectedStatus = ShopStatus.ACCEPTING,
                pendingSettlement = PendingSettlementSummary(totalAmount = Money(16_000L), orderCount = 1),
                newOrderBanners = listOf(NewOrderBanner("ord-demo-ab1234", "ab1234", "Buyer One")),
                newOrderChipIds = setOf("ord-demo-ab1234"),
                groupedOrders = groupShopOrders(listOf(previewOrder)),
            ),
            elapsedSincePollMillis = 1_000L,
            onUiEvent = {},
        )
    }
}
