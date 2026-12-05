package io.github.harshk160.limen.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.harshk160.limen.designsystem.theme.AppTheme
import io.github.harshk160.limen.designsystem.util.PreviewHelper

/**
 * A loud, error-tinted notice strip. Used to mark a screen as running in a demo/simulated mode
 * (e.g. the paywall while the mock subscription provider is active) so it can't be mistaken for real.
 * The [text] is passed in so this stays a generic, resource-free design-system component.
 */
@Composable
fun DemoBanner(text: String, modifier: Modifier = Modifier) {
    AppCardContainer(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        backgroundColor = AppTheme.colors.status.errorContainer,
    ) {
        Text(
            text = text,
            style = AppTheme.typography.bodySmall,
            color = AppTheme.colors.status.error,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * Readable, unobtrusive warning-tinted notice strip for Limen's simulated-verification demo banner.
 * Uses the semantic warning pair (#F7EBD2 container / #8C5808 text) with a 1dp border and leading dot.
 */
@Composable
fun DemoNoticeBanner(
    text: String,
    modifier: Modifier = Modifier,
) {
    val warning = AppTheme.statusColors.warning
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = warning.container,
        border = BorderStroke(1.dp, AppTheme.colors.outline),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier =
                Modifier
                    .size(8.dp)
                    .background(color = warning.content, shape = CircleShape),
            )
            Text(
                text = text,
                style = AppTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = warning.content,
            )
        }
    }
}

@Composable
@Preview
internal fun DemoBannerPreview() {
    PreviewHelper {
        DemoBanner(text = "Demo mode — purchases are simulated.")
    }
}

@Composable
@Preview
internal fun DemoNoticeBannerPreview() {
    PreviewHelper {
        DemoNoticeBanner(text = "DEMO — payment verification is simulated.")
    }
}
