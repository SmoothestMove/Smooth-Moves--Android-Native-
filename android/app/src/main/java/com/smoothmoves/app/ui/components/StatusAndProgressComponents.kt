package com.smoothmoves.app.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import com.smoothmoves.app.R
import com.smoothmoves.app.domain.rules.BoxStatus
import com.smoothmoves.app.domain.rules.MilestoneCount
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets
import com.smoothmoves.app.ui.theme.SmoothMovesThemeTokens
import com.smoothmoves.app.ui.theme.StatusColorPair

@StringRes
fun boxStatusLabelRes(status: BoxStatus): Int = when (status) {
    BoxStatus.PREPARED -> R.string.status_prepared
    BoxStatus.PACKED -> R.string.status_packed
    BoxStatus.LOADED -> R.string.status_loaded
    BoxStatus.UNLOADED -> R.string.status_unloaded
    BoxStatus.DELIVERED -> R.string.status_delivered
    BoxStatus.UNPACKED -> R.string.status_unpacked
    BoxStatus.UNKNOWN -> R.string.status_unknown
}

@DrawableRes
fun boxStatusIconRes(status: BoxStatus): Int = when (status) {
    BoxStatus.PREPARED -> SmoothMovesIcons.Label
    BoxStatus.PACKED -> SmoothMovesIcons.Box
    BoxStatus.LOADED -> SmoothMovesIcons.Truck
    BoxStatus.UNLOADED -> SmoothMovesIcons.Unloaded
    BoxStatus.DELIVERED -> SmoothMovesIcons.Home
    BoxStatus.UNPACKED -> SmoothMovesIcons.CheckCircle
    BoxStatus.UNKNOWN -> SmoothMovesIcons.Warning
}

@Composable
fun statusColorPairFor(status: BoxStatus): StatusColorPair {
    val ramp = SmoothMovesThemeTokens.statusColors
    return when (status) {
        BoxStatus.PREPARED -> ramp.prepared
        BoxStatus.PACKED -> ramp.packed
        BoxStatus.LOADED -> ramp.loaded
        BoxStatus.UNLOADED -> ramp.unloaded
        BoxStatus.DELIVERED -> ramp.delivered
        BoxStatus.UNPACKED -> ramp.unpacked
        BoxStatus.UNKNOWN -> ramp.unknown
    }
}

@Composable
fun StatusChip(
    status: BoxStatus,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val colors = statusColorPairFor(status)
    val border = if (colors.isOutlined) {
        BorderStroke(SmoothMovesSpacing.borderWidth, MaterialTheme.colorScheme.outline)
    } else {
        null
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier
                .heightIn(min = SmoothMovesTargets.tier2)
                .semantics(mergeDescendants = true) {},
            shape = MaterialTheme.shapes.small,
            color = colors.container,
            contentColor = colors.content,
            border = border,
        ) {
            StatusChipContent(status = status)
        }
    } else {
        Surface(
            modifier = modifier.heightIn(min = SmoothMovesTargets.statusChipMinHeight),
            shape = MaterialTheme.shapes.small,
            color = colors.container,
            contentColor = colors.content,
            border = border,
        ) {
            StatusChipContent(status = status)
        }
    }
}

@Composable
private fun StatusChipContent(status: BoxStatus) {
    Row(
        modifier = Modifier.padding(
            horizontal = SmoothMovesSpacing.sm,
            vertical = SmoothMovesSpacing.xs,
        ),
        horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(boxStatusIconRes(status)),
            contentDescription = null,
            modifier = Modifier.size(SmoothMovesSpacing.standardIconSize),
        )
        Text(
            text = stringResource(boxStatusLabelRes(status)),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
fun ProgressRow(
    label: String,
    milestone: MilestoneCount,
    planned: Int,
    modifier: Modifier = Modifier,
) {
    val ratio = if (planned > 0) milestone.count.toFloat() / planned.toFloat() else 0f
    val valueText = stringResource(
        R.string.home_progress_value_format,
        milestone.count,
        planned,
        milestone.percent,
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = ratio.coerceIn(0f, 1f),
                    range = 0f..1f,
                )
            },
        verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LinearProgressIndicator(
            progress = { ratio.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(SmoothMovesTargets.progressBarHeight),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }
}
