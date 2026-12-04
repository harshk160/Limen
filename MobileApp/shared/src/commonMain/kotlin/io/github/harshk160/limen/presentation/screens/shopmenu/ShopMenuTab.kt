package io.github.harshk160.limen.presentation.screens.shopmenu

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.harshk160.limen.core.dto.MenuItemDto
import io.github.harshk160.limen.core.menu.MENU_NAME_MAX_LENGTH
import io.github.harshk160.limen.core.menu.MenuValidationError
import io.github.harshk160.limen.designsystem.theme.AppTheme
import io.github.harshk160.limen.generated.resources.Res
import io.github.harshk160.limen.generated.resources.shop_dashboard_dismiss
import io.github.harshk160.limen.generated.resources.shop_menu_add_item
import io.github.harshk160.limen.generated.resources.shop_menu_available
import io.github.harshk160.limen.generated.resources.shop_menu_delete
import io.github.harshk160.limen.generated.resources.shop_menu_delete_back
import io.github.harshk160.limen.generated.resources.shop_menu_delete_confirm
import io.github.harshk160.limen.generated.resources.shop_menu_delete_message
import io.github.harshk160.limen.generated.resources.shop_menu_delete_title
import io.github.harshk160.limen.generated.resources.shop_menu_dialog_add_title
import io.github.harshk160.limen.generated.resources.shop_menu_dialog_cancel
import io.github.harshk160.limen.generated.resources.shop_menu_dialog_edit_title
import io.github.harshk160.limen.generated.resources.shop_menu_dialog_save
import io.github.harshk160.limen.generated.resources.shop_menu_edit
import io.github.harshk160.limen.generated.resources.shop_menu_empty
import io.github.harshk160.limen.generated.resources.shop_menu_error_name_blank
import io.github.harshk160.limen.generated.resources.shop_menu_error_name_control_chars
import io.github.harshk160.limen.generated.resources.shop_menu_error_name_too_long
import io.github.harshk160.limen.generated.resources.shop_menu_error_price_format
import io.github.harshk160.limen.generated.resources.shop_menu_error_price_range
import io.github.harshk160.limen.generated.resources.shop_menu_field_name
import io.github.harshk160.limen.generated.resources.shop_menu_field_price
import io.github.harshk160.limen.generated.resources.shop_menu_item_not_found
import io.github.harshk160.limen.generated.resources.shop_menu_limit_helper
import io.github.harshk160.limen.generated.resources.shop_menu_loading
import io.github.harshk160.limen.generated.resources.shop_menu_name_counter
import io.github.harshk160.limen.generated.resources.shop_menu_refresh
import io.github.harshk160.limen.generated.resources.shop_menu_retry
import io.github.harshk160.limen.generated.resources.shop_menu_title
import org.jetbrains.compose.resources.stringResource

@Composable
fun ShopMenuTab(
    uiState: ShopMenuUiState,
    onUiEvent: (ShopMenuUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        ShopMenuHeaderBar(
            uiState = uiState,
            onRefresh = { onUiEvent(ShopMenuUiEvent.Refresh) },
            onAddItem = { onUiEvent(ShopMenuUiEvent.OpenAddDialog) },
        )

        uiState.actionMessage?.let { message ->
            ShopMenuErrorBanner(
                text = resolveShopMenuMessage(message),
                onDismiss = { onUiEvent(ShopMenuUiEvent.DismissActionMessage) },
            )
        }

        when {
            uiState.isInitialLoading -> {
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
                            text = stringResource(Res.string.shop_menu_loading),
                            style = AppTheme.typography.bodyMedium,
                            color = AppTheme.colors.text.secondary,
                        )
                    }
                }
            }

            uiState.loadError != null && !uiState.hasLoaded -> {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = uiState.loadError,
                            style = AppTheme.typography.bodyMedium,
                            color = AppTheme.colors.status.error,
                        )
                        Button(
                            onClick = { onUiEvent(ShopMenuUiEvent.RetryLoad) },
                            colors =
                            ButtonDefaults.buttonColors(
                                containerColor = AppTheme.colors.primary,
                                contentColor = AppTheme.colors.onPrimary,
                            ),
                        ) {
                            Text(text = stringResource(Res.string.shop_menu_retry))
                        }
                    }
                }
            }

            uiState.hasLoaded && uiState.items.isEmpty() -> {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(Res.string.shop_menu_empty),
                        style = AppTheme.typography.bodyMedium,
                        color = AppTheme.colors.text.secondary,
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(uiState.items, key = { it.id }) { item ->
                        ShopMenuItemRow(
                            item = item,
                            isBusy = item.id in uiState.busyItemIds,
                            onToggleAvailability = { available ->
                                onUiEvent(ShopMenuUiEvent.ToggleAvailability(item.id, available))
                            },
                            onEdit = { onUiEvent(ShopMenuUiEvent.OpenEditDialog(item.id)) },
                            onDelete = { onUiEvent(ShopMenuUiEvent.RequestDelete(item.id)) },
                        )
                    }
                }
            }
        }
    }

    uiState.itemDialog?.let { dialog ->
        MenuItemEditDialog(
            dialog = dialog,
            onNameChange = { onUiEvent(ShopMenuUiEvent.DialogNameChanged(it)) },
            onPriceChange = { onUiEvent(ShopMenuUiEvent.DialogPriceChanged(it)) },
            onAvailableChange = { onUiEvent(ShopMenuUiEvent.DialogAvailableChanged(it)) },
            onSave = { onUiEvent(ShopMenuUiEvent.SaveDialog) },
            onDismiss = { onUiEvent(ShopMenuUiEvent.DismissDialog) },
        )
    }

    uiState.pendingDeleteItem?.let { item ->
        DeleteMenuItemConfirmationDialog(
            itemName = item.name,
            isDeleting = uiState.isDeleting,
            onConfirm = { onUiEvent(ShopMenuUiEvent.ConfirmDelete) },
            onDismiss = { onUiEvent(ShopMenuUiEvent.DismissDelete) },
        )
    }
}

@Composable
private fun ShopMenuHeaderBar(
    uiState: ShopMenuUiState,
    onRefresh: () -> Unit,
    onAddItem: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(Res.string.shop_menu_title),
                style = AppTheme.typography.h6,
                fontWeight = FontWeight.Bold,
                color = AppTheme.colors.text.primary,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onRefresh,
                    enabled = !uiState.isInitialLoading && !uiState.isRefreshing,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    if (uiState.isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = AppTheme.colors.primary,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(text = stringResource(Res.string.shop_menu_refresh))
                }

                Button(
                    onClick = onAddItem,
                    enabled = uiState.isAddEnabled,
                    shape = RoundedCornerShape(8.dp),
                    colors =
                    ButtonDefaults.buttonColors(
                        containerColor = AppTheme.colors.primary,
                        contentColor = AppTheme.colors.onPrimary,
                    ),
                ) {
                    Text(
                        text = stringResource(Res.string.shop_menu_add_item),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        if (uiState.isAtItemLimit) {
            Text(
                text = stringResource(Res.string.shop_menu_limit_helper),
                style = AppTheme.typography.bodySmall,
                color = AppTheme.colors.text.secondary,
            )
        }
    }
}

@Composable
private fun ShopMenuErrorBanner(
    text: String,
    onDismiss: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = AppTheme.colors.status.errorContainer,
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
                color = AppTheme.colors.status.error,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(Res.string.shop_dashboard_dismiss),
                    color = AppTheme.colors.status.error,
                )
            }
        }
    }
}

@Composable
private fun ShopMenuItemRow(
    item: MenuItemDto,
    isBusy: Boolean,
    onToggleAvailability: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = AppTheme.colors.surfaceContainer,
        border = BorderStroke(1.dp, AppTheme.colors.outline.copy(alpha = 0.4f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = item.name,
                    style = AppTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = AppTheme.colors.text.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.price.format(),
                    style = AppTheme.typography.bodySmall,
                    color = AppTheme.colors.text.secondary,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(Res.string.shop_menu_available),
                    style = AppTheme.typography.bodySmall,
                    color = AppTheme.colors.text.secondary,
                )
                Switch(
                    checked = item.available,
                    onCheckedChange = onToggleAvailability,
                    enabled = !isBusy,
                )
            }

            OutlinedButton(
                onClick = onEdit,
                enabled = !isBusy,
                shape = RoundedCornerShape(8.dp),
            ) {
                Text(text = stringResource(Res.string.shop_menu_edit))
            }

            OutlinedButton(
                onClick = onDelete,
                enabled = !isBusy,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, AppTheme.colors.status.error.copy(alpha = 0.6f)),
            ) {
                Text(
                    text = stringResource(Res.string.shop_menu_delete),
                    color = AppTheme.colors.status.error,
                )
            }
        }
    }
}

@Composable
private fun MenuItemEditDialog(
    dialog: MenuItemDialogUiState,
    onNameChange: (String) -> Unit,
    onPriceChange: (String) -> Unit,
    onAvailableChange: (Boolean) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val keyHandlerModifier =
        Modifier.onPreviewKeyEvent { keyEvent ->
            if (keyEvent.type != KeyEventType.KeyDown) {
                false
            } else {
                when (keyEvent.key) {
                    Key.Enter, Key.NumPadEnter -> {
                        if (!dialog.isSaving) onSave()
                        true
                    }

                    Key.Escape -> {
                        if (!dialog.isSaving) onDismiss()
                        true
                    }

                    else -> false
                }
            }
        }

    val validationErrorText = dialog.visibleValidationError?.let { resolveValidationErrorText(it) }

    AlertDialog(
        onDismissRequest = {
            if (!dialog.isSaving) onDismiss()
        },
        title = {
            Text(
                text =
                stringResource(
                    if (dialog.isEditing) {
                        Res.string.shop_menu_dialog_edit_title
                    } else {
                        Res.string.shop_menu_dialog_add_title
                    },
                ),
                style = AppTheme.typography.h6,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = dialog.name,
                    onValueChange = onNameChange,
                    label = { Text(stringResource(Res.string.shop_menu_field_name)) },
                    singleLine = true,
                    enabled = !dialog.isSaving,
                    supportingText = {
                        Text(
                            text =
                            stringResource(
                                Res.string.shop_menu_name_counter,
                                dialog.name.length,
                                MENU_NAME_MAX_LENGTH,
                            ),
                            color =
                            if (dialog.name.trim().length > MENU_NAME_MAX_LENGTH) {
                                AppTheme.colors.status.error
                            } else {
                                AppTheme.colors.text.secondary
                            },
                        )
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth().then(keyHandlerModifier),
                )

                OutlinedTextField(
                    value = dialog.priceText,
                    onValueChange = onPriceChange,
                    label = { Text(stringResource(Res.string.shop_menu_field_price)) },
                    singleLine = true,
                    enabled = !dialog.isSaving,
                    keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions =
                    KeyboardActions(
                        onDone = {
                            if (!dialog.isSaving) onSave()
                        },
                    ),
                    modifier = Modifier.fillMaxWidth().then(keyHandlerModifier),
                )

                Row(
                    modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !dialog.isSaving) { onAvailableChange(!dialog.available) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Checkbox(
                        checked = dialog.available,
                        onCheckedChange = onAvailableChange,
                        enabled = !dialog.isSaving,
                    )
                    Text(
                        text = stringResource(Res.string.shop_menu_available),
                        style = AppTheme.typography.bodyMedium,
                        color = AppTheme.colors.text.primary,
                    )
                }

                val shownError = dialog.serverError ?: validationErrorText
                if (shownError != null) {
                    Text(
                        text = shownError,
                        style = AppTheme.typography.bodySmall,
                        color = AppTheme.colors.status.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSave,
                enabled = dialog.isSaveEnabled,
                colors =
                ButtonDefaults.buttonColors(
                    containerColor = AppTheme.colors.primary,
                    contentColor = AppTheme.colors.onPrimary,
                ),
            ) {
                if (dialog.isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = AppTheme.colors.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(text = stringResource(Res.string.shop_menu_dialog_save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !dialog.isSaving,
            ) {
                Text(text = stringResource(Res.string.shop_menu_dialog_cancel))
            }
        },
    )
}

@Composable
private fun DeleteMenuItemConfirmationDialog(
    itemName: String,
    isDeleting: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = {
            if (!isDeleting) onDismiss()
        },
        title = {
            Text(
                text = stringResource(Res.string.shop_menu_delete_title),
                style = AppTheme.typography.h6,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Text(
                text = stringResource(Res.string.shop_menu_delete_message, itemName),
                style = AppTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isDeleting,
                colors =
                ButtonDefaults.buttonColors(
                    containerColor = AppTheme.colors.status.error,
                    contentColor = AppTheme.colors.onPrimary,
                ),
            ) {
                if (isDeleting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = AppTheme.colors.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(text = stringResource(Res.string.shop_menu_delete_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isDeleting,
            ) {
                Text(text = stringResource(Res.string.shop_menu_delete_back))
            }
        },
    )
}

@Composable
private fun resolveShopMenuMessage(message: ShopMenuMessage): String = when (message) {
    ShopMenuMessage.ItemNoLongerExists -> stringResource(Res.string.shop_menu_item_not_found)
    is ShopMenuMessage.Text -> message.message
}

@Composable
private fun resolveValidationErrorText(error: MenuFormValidationError): String = when (error) {
    MenuFormValidationError.InvalidPriceFormat ->
        stringResource(Res.string.shop_menu_error_price_format)

    is MenuFormValidationError.Core ->
        when (error.error) {
            MenuValidationError.NameBlank -> stringResource(Res.string.shop_menu_error_name_blank)

            MenuValidationError.NameTooLong -> stringResource(Res.string.shop_menu_error_name_too_long)

            MenuValidationError.NameHasControlCharacters ->
                stringResource(Res.string.shop_menu_error_name_control_chars)

            MenuValidationError.PriceOutOfRange -> stringResource(Res.string.shop_menu_error_price_range)
        }
}
