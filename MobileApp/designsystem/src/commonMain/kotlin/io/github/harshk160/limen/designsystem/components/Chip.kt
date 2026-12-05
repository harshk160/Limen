package io.github.harshk160.limen.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.harshk160.limen.designsystem.theme.AppTheme
import io.github.harshk160.limen.designsystem.util.PreviewHelper
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

enum class ChipStyle {
    FILLED,
    FILLED_ALPHA,
    INVERSE_FILLED,
    OUTLINE,
}

enum class ChipSize {
    LARGE,
    MEDIUM,
    SMALL,
}

@Composable
fun Chip(
    text: String,
    modifier: Modifier = Modifier,
    style: ChipStyle = ChipStyle.OUTLINE,
    size: ChipSize = ChipSize.MEDIUM,
    startIconRes: DrawableResource? = null,
    endIconRes: DrawableResource? = null,
    onClick: () -> Unit = {},
) {
    val shape = AppTheme.shapes.small
    val height =
        when (size) {
            ChipSize.LARGE -> 48.dp
            ChipSize.MEDIUM -> 40.dp
            ChipSize.SMALL -> 34.dp
        }
    val horizontalPadding =
        when (size) {
            ChipSize.LARGE -> 20.dp
            ChipSize.MEDIUM -> 16.dp
            ChipSize.SMALL -> 12.dp
        }

    val iconSize =
        when (size) {
            ChipSize.LARGE -> 20.dp
            ChipSize.MEDIUM -> 16.dp
            ChipSize.SMALL -> 14.dp
        }
    val textStyle =
        when (size) {
            ChipSize.LARGE -> AppTheme.typography.subheading
            ChipSize.MEDIUM -> AppTheme.typography.bodyMedium
            ChipSize.SMALL -> AppTheme.typography.badge
        }.copy(fontWeight = FontWeight.SemiBold)

    val textColor by animateColorAsState(
        when (style) {
            ChipStyle.FILLED -> AppTheme.colors.onPrimary
            ChipStyle.OUTLINE -> AppTheme.colors.text.secondary
            ChipStyle.INVERSE_FILLED -> AppTheme.colors.primary
            ChipStyle.FILLED_ALPHA -> AppTheme.colors.primary
        },
        animationSpec = tween(),
    )

    val iconColor by animateColorAsState(
        when (style) {
            ChipStyle.FILLED -> AppTheme.colors.onPrimary
            ChipStyle.OUTLINE -> AppTheme.colors.text.secondary
            ChipStyle.INVERSE_FILLED -> AppTheme.colors.primary
            ChipStyle.FILLED_ALPHA -> AppTheme.colors.primary
        },
        animationSpec = tween(),
    )

    val containerColor by animateColorAsState(
        when (style) {
            ChipStyle.FILLED -> AppTheme.colors.primary
            ChipStyle.OUTLINE -> AppTheme.colors.surfaceElevated
            ChipStyle.INVERSE_FILLED -> AppTheme.colors.surfaceElevated
            ChipStyle.FILLED_ALPHA -> AppTheme.colors.primaryContainer
        },
        animationSpec = tween(),
    )
    val borderColor by animateColorAsState(
        when (style) {
            ChipStyle.FILLED -> Color.Transparent
            ChipStyle.OUTLINE -> AppTheme.colors.outlineStrong
            ChipStyle.INVERSE_FILLED -> AppTheme.colors.outline
            ChipStyle.FILLED_ALPHA -> AppTheme.colors.primary
        },
        animationSpec = tween(),
    )

    Row(
        modifier =
        modifier
            .height(height)
            .clip(shape)
            .background(color = containerColor, shape = shape)
            .border(1.dp, borderColor, shape)
            .clickable { onClick() }
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        startIconRes?.let {
            Icon(
                modifier = Modifier.sizeIn(maxWidth = iconSize, maxHeight = iconSize),
                painter = painterResource(it),
                contentDescription = null,
                tint = iconColor,
            )
            Spacer(modifier = Modifier.width(AppTheme.spacing.defaultSpacing))
        }

        Text(
            text = text,
            style = textStyle,
            color = textColor,
        )

        endIconRes?.let {
            Spacer(modifier = Modifier.width(AppTheme.spacing.defaultSpacing))
            Icon(
                modifier = Modifier.sizeIn(maxWidth = iconSize, maxHeight = iconSize),
                painter = painterResource(it),
                contentDescription = null,
                tint = iconColor,
            )
        }
    }
}

@Composable
@Preview
internal fun ChipPreview() {
    PreviewHelper {
        val selectedIndex = remember { mutableStateOf(1) }
        Chip(
            "Filled",
            onClick = { selectedIndex.value = 0 },
            style = if (selectedIndex.value == 0) ChipStyle.FILLED else ChipStyle.OUTLINE,
        )
        Chip(
            "Selected Pill",
            onClick = { selectedIndex.value = 1 },
            style = if (selectedIndex.value == 1) ChipStyle.FILLED_ALPHA else ChipStyle.OUTLINE,
        )
        Chip(
            "Unselected",
            onClick = { selectedIndex.value = 2 },
            style = if (selectedIndex.value == 2) ChipStyle.FILLED_ALPHA else ChipStyle.OUTLINE,
        )
    }
}
