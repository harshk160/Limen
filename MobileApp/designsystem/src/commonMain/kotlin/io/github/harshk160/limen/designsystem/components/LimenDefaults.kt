package io.github.harshk160.limen.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import io.github.harshk160.limen.designsystem.theme.AppTheme

object LimenDefaults {
    @Composable
    fun primaryButtonColors(isPressedOrHovered: Boolean = false): ButtonColors =
        ButtonDefaults.buttonColors(
            containerColor = if (isPressedOrHovered) AppTheme.colors.primaryDark else AppTheme.colors.primary,
            contentColor = AppTheme.colors.onPrimary,
            disabledContainerColor = AppTheme.colors.disabledSurface,
            disabledContentColor = AppTheme.colors.text.disabled,
        )

    @Composable
    fun secondaryButtonColors(): ButtonColors =
        ButtonDefaults.outlinedButtonColors(
            containerColor = Color.Transparent,
            contentColor = AppTheme.colors.primary,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = AppTheme.colors.text.disabled,
        )

    @Composable
    fun secondaryButtonBorder(enabled: Boolean = true): BorderStroke =
        BorderStroke(
            width = 1.5.dp,
            color = if (enabled) AppTheme.colors.primary else AppTheme.colors.outline,
        )

    @Composable
    fun destructiveButtonColors(): ButtonColors =
        ButtonDefaults.buttonColors(
            containerColor = AppTheme.colors.status.error,
            contentColor = AppTheme.colors.onPrimary,
            disabledContainerColor = AppTheme.colors.disabledSurface,
            disabledContentColor = AppTheme.colors.text.disabled,
        )

    @Composable
    fun destructiveOutlinedButtonColors(): ButtonColors =
        ButtonDefaults.outlinedButtonColors(
            containerColor = Color.Transparent,
            contentColor = AppTheme.colors.status.error,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = AppTheme.colors.text.disabled,
        )

    @Composable
    fun destructiveButtonBorder(enabled: Boolean = true): BorderStroke =
        BorderStroke(
            width = 1.5.dp,
            color = if (enabled) AppTheme.colors.status.error else AppTheme.colors.outline,
        )

    @Composable
    fun compactAddButtonColors(active: Boolean = false): ButtonColors =
        ButtonDefaults.buttonColors(
            containerColor = if (active) AppTheme.colors.primary else AppTheme.colors.primaryContainer,
            contentColor = if (active) AppTheme.colors.onPrimary else AppTheme.colors.primary,
            disabledContainerColor = AppTheme.colors.disabledSurface,
            disabledContentColor = AppTheme.colors.text.disabled,
        )

    @Composable
    fun filterChipColors(): SelectableChipColors =
        FilterChipDefaults.filterChipColors(
            containerColor = AppTheme.colors.surfaceElevated,
            labelColor = AppTheme.colors.text.secondary,
            selectedContainerColor = AppTheme.colors.primaryContainer,
            selectedLabelColor = AppTheme.colors.primary,
            disabledContainerColor = AppTheme.colors.disabledSurface,
            disabledLabelColor = AppTheme.colors.text.disabled,
            disabledSelectedContainerColor = AppTheme.colors.disabledSurface,
        )

    @Composable
    fun filterChipBorder(
        selected: Boolean,
        enabled: Boolean = true,
    ): BorderStroke =
        BorderStroke(
            width = 1.dp,
            color =
            when {
                !enabled -> AppTheme.colors.outline
                selected -> AppTheme.colors.primary
                else -> AppTheme.colors.outlineStrong
            },
        )

    @Composable
    fun textFieldColors(): TextFieldColors =
        OutlinedTextFieldDefaults.colors(
            focusedTextColor = AppTheme.colors.text.primary,
            unfocusedTextColor = AppTheme.colors.text.primary,
            disabledTextColor = AppTheme.colors.text.disabled,
            errorTextColor = AppTheme.colors.text.primary,
            focusedContainerColor = AppTheme.colors.surfaceElevated,
            unfocusedContainerColor = AppTheme.colors.surfaceElevated,
            disabledContainerColor = AppTheme.colors.disabledSurface,
            errorContainerColor = AppTheme.colors.surfaceElevated,
            cursorColor = AppTheme.colors.primary,
            errorCursorColor = AppTheme.colors.status.error,
            focusedBorderColor = AppTheme.colors.primary,
            unfocusedBorderColor = AppTheme.colors.outlineStrong,
            disabledBorderColor = AppTheme.colors.outline,
            errorBorderColor = AppTheme.colors.status.error,
            focusedLabelColor = AppTheme.colors.primary,
            unfocusedLabelColor = AppTheme.colors.text.secondary,
            disabledLabelColor = AppTheme.colors.text.disabled,
            errorLabelColor = AppTheme.colors.status.error,
            focusedPlaceholderColor = AppTheme.colors.text.secondary,
            unfocusedPlaceholderColor = AppTheme.colors.text.secondary,
            focusedSupportingTextColor = AppTheme.colors.text.secondary,
            unfocusedSupportingTextColor = AppTheme.colors.text.secondary,
            errorSupportingTextColor = AppTheme.colors.status.error,
        )
}

@Composable
fun LimenPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = AppTheme.shapes.medium,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()

    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = shape,
        colors = LimenDefaults.primaryButtonColors(isPressedOrHovered = isPressed || isHovered),
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content,
    )
}
