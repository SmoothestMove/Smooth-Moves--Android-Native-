package com.smoothmoves.app.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.smoothmoves.app.R
import com.smoothmoves.app.data.session.SyncState
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets
import com.smoothmoves.app.ui.theme.SmoothMovesThemeTokens

@Composable
fun SyncChip(
    syncState: SyncState,
    modifier: Modifier = Modifier,
) {
    var showExplanation by rememberSaveable { mutableStateOf(false) }
    val extended = SmoothMovesThemeTokens.extendedColors

    val (iconRes, containerColor, contentColor) = when (syncState) {
        SyncState.InitialLoad -> Triple(
            SmoothMovesIcons.Sync,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
        )
        SyncState.Offline -> Triple(
            SmoothMovesIcons.CloudOff,
            extended.warningContainer,
            extended.onWarningContainer,
        )
        is SyncState.Syncing -> Triple(
            SmoothMovesIcons.Sync,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
        )
        SyncState.UpToDate -> Triple(
            SmoothMovesIcons.CloudDone,
            extended.successContainer,
            extended.onSuccessContainer,
        )
        SyncState.AccessLost -> Triple(
            SmoothMovesIcons.Error,
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
        )
    }

    val labelText = when (syncState) {
        SyncState.InitialLoad -> stringResource(R.string.sync_downloading)
        SyncState.Offline -> stringResource(R.string.sync_offline)
        is SyncState.Syncing -> pluralStringResource(
            R.plurals.sync_pending_changes,
            syncState.pendingCount,
            syncState.pendingCount,
        )
        SyncState.UpToDate -> stringResource(R.string.sync_up_to_date)
        SyncState.AccessLost -> stringResource(R.string.sync_access_lost)
    }

    Surface(
        onClick = { showExplanation = true },
        modifier = modifier
            .defaultMinSize(
                minWidth = SmoothMovesTargets.floor,
                minHeight = SmoothMovesTargets.floor,
            )
            .semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
            },
        shape = MaterialTheme.shapes.small,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(SmoothMovesSpacing.borderWidth, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = SmoothMovesSpacing.sm,
                vertical = SmoothMovesSpacing.xs,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(SmoothMovesSpacing.standardIconSize),
            )
            Text(
                text = labelText,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }

    if (showExplanation) {
        val detailRes = when (syncState) {
            SyncState.InitialLoad -> R.string.sync_detail_downloading
            SyncState.Offline -> R.string.sync_detail_offline
            is SyncState.Syncing -> R.string.sync_detail_syncing
            SyncState.UpToDate -> R.string.sync_detail_up_to_date
            SyncState.AccessLost -> R.string.sync_detail_access_lost
        }
        AlertDialog(
            onDismissRequest = { showExplanation = false },
            title = { Text(text = stringResource(R.string.sync_detail_title)) },
            text = { Text(text = stringResource(detailRes)) },
            confirmButton = {
                TextButton(
                    onClick = { showExplanation = false },
                    modifier = Modifier.defaultMinSize(
                        minWidth = SmoothMovesTargets.floor,
                        minHeight = SmoothMovesTargets.floor,
                    ),
                ) {
                    Text(text = stringResource(R.string.action_close))
                }
            },
        )
    }
}

@Composable
fun SemanticBanner(
    @DrawableRes iconRes: Int,
    @StringRes messageRes: Int,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(SmoothMovesSpacing.borderWidth, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier.padding(SmoothMovesSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(SmoothMovesSpacing.standardIconSize),
            )
            Text(
                text = stringResource(messageRes),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
