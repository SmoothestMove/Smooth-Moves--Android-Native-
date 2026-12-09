package com.smoothmoves.app.feature.moves

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smoothmoves.app.R
import com.smoothmoves.app.data.session.MoveSummaryItem
import com.smoothmoves.app.domain.model.MoveRole
import com.smoothmoves.app.ui.components.CenteredScreenPane
import com.smoothmoves.app.ui.components.SectionCard
import com.smoothmoves.app.ui.components.SemanticBanner
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets
import com.smoothmoves.app.ui.theme.SmoothMovesThemeTokens
import java.time.Instant
import java.time.ZoneOffset

@Composable
fun ChooseMoveRoute(
    moves: List<MoveSummaryItem>,
    viewModel: ChooseMoveViewModel,
    modifier: Modifier = Modifier,
    onDevPass: (() -> Unit)? = null,
) {
    LaunchedEffect(moves) {
        viewModel.updateAvailableMoves(moves)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ChooseMoveScreen(
        state = state,
        onOpenMove = viewModel::openExistingMove,
        onCreateNameChange = viewModel::onCreateNameChange,
        onCreateDateChange = viewModel::onCreateDateSelected,
        onSubmitCreate = viewModel::submitCreateMove,
        onJoinCodeChange = viewModel::onJoinCodeChange,
        onSubmitJoin = viewModel::submitJoinMove,
        onSignOut = viewModel::signOut,
        onDevPass = onDevPass,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChooseMoveScreen(
    state: ChooseMoveUiState,
    onOpenMove: (String) -> Unit,
    onCreateNameChange: (String) -> Unit,
    onCreateDateChange: (String?) -> Unit,
    onSubmitCreate: () -> Unit,
    onJoinCodeChange: (String) -> Unit,
    onSubmitJoin: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
    onDevPass: (() -> Unit)? = null,
) {
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    val extended = SmoothMovesThemeTokens.extendedColors

    CenteredScreenPane(modifier = modifier) {
        if (!state.isOnline) {
            SemanticBanner(
                iconRes = SmoothMovesIcons.CloudOff,
                messageRes = R.string.moves_offline_banner,
                containerColor = extended.warningContainer,
                contentColor = extended.onWarningContainer,
            )
        }

        state.bannerErrorRes?.let { errorRes ->
            SemanticBanner(
                iconRes = SmoothMovesIcons.Error,
                messageRes = errorRes,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        }

        if (state.moves.isNotEmpty()) {
            ExistingMovesCard(
                moves = state.moves,
                enabled = !state.isSubmitting,
                onOpenMove = onOpenMove,
            )
        }

        CreateMoveCard(
            state = state,
            onCreateNameChange = onCreateNameChange,
            onOpenDatePicker = { showDatePicker = true },
            onClearDate = { onCreateDateChange(null) },
            onSubmitCreate = onSubmitCreate,
        )

        JoinMoveCard(
            state = state,
            onJoinCodeChange = onJoinCodeChange,
            onSubmitJoin = onSubmitJoin,
        )

        if (onDevPass != null) {
            OutlinedButton(
                onClick = onDevPass,
                enabled = !state.isSubmitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier2),
                shape = MaterialTheme.shapes.medium,
            ) {
                Text(
                    text = stringResource(R.string.action_dev_pass),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        OutlinedButton(
            onClick = onSignOut,
            enabled = !state.isSubmitting,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier2),
            shape = MaterialTheme.shapes.medium,
        ) {
            Text(text = stringResource(R.string.moves_sign_out))
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedMillis = datePickerState.selectedDateMillis
                        if (selectedMillis != null) {
                            val localDate = Instant.ofEpochMilli(selectedMillis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                                .toString()
                            onCreateDateChange(localDate)
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.defaultMinSize(
                        minWidth = SmoothMovesTargets.floor,
                        minHeight = SmoothMovesTargets.floor,
                    ),
                ) {
                    Text(text = stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDatePicker = false },
                    modifier = Modifier.defaultMinSize(
                        minWidth = SmoothMovesTargets.floor,
                        minHeight = SmoothMovesTargets.floor,
                    ),
                ) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun ExistingMovesCard(
    moves: List<MoveSummaryItem>,
    enabled: Boolean,
    onOpenMove: (String) -> Unit,
) {
    SectionCard {
        Text(
            text = stringResource(R.string.moves_your_moves_heading),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        moves.forEach { item ->
            val roleLabel = stringResource(
                if (item.role == MoveRole.OWNER) R.string.role_owner else R.string.role_member,
            )
            val subtitle = if (!item.moveDate.isNullOrBlank()) {
                stringResource(R.string.moves_role_and_date_format, roleLabel, item.moveDate)
            } else {
                stringResource(R.string.moves_role_no_date_format, roleLabel)
            }
            val displayName = item.name?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.moves_unnamed_fallback)

            Surface(
                onClick = { onOpenMove(item.moveId) },
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier2)
                    .semantics(mergeDescendants = true) {},
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(SmoothMovesSpacing.borderWidth, MaterialTheme.colorScheme.outline),
            ) {
                Column(
                    modifier = Modifier.padding(SmoothMovesSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs),
                ) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun CreateMoveCard(
    state: ChooseMoveUiState,
    onCreateNameChange: (String) -> Unit,
    onOpenDatePicker: () -> Unit,
    onClearDate: () -> Unit,
    onSubmitCreate: () -> Unit,
) {
    SectionCard {
        Text(
            text = stringResource(R.string.moves_create_heading),
            style = MaterialTheme.typography.titleLarge,
        )
        OutlinedTextField(
            value = state.createName,
            onValueChange = onCreateNameChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier2),
            label = { Text(text = stringResource(R.string.moves_field_move_name)) },
            singleLine = true,
            isError = state.createNameErrorRes != null,
            supportingText = state.createNameErrorRes?.let { err -> { Text(text = stringResource(err)) } },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onOpenDatePicker,
                enabled = !state.isSubmitting,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = SmoothMovesTargets.tier2),
            ) {
                val label = if (state.createMoveDate != null) {
                    stringResource(R.string.moves_selected_date_format, state.createMoveDate)
                } else {
                    stringResource(R.string.moves_pick_date_optional)
                }
                Text(text = label)
            }
            if (state.createMoveDate != null) {
                TextButton(
                    onClick = onClearDate,
                    modifier = Modifier.defaultMinSize(
                        minWidth = SmoothMovesTargets.floor,
                        minHeight = SmoothMovesTargets.floor,
                    ),
                ) {
                    Text(text = stringResource(R.string.moves_clear_date))
                }
            }
        }
        Button(
            onClick = onSubmitCreate,
            enabled = state.isOnline && !state.isSubmitting,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier1),
            shape = MaterialTheme.shapes.medium,
        ) {
            Text(
                text = stringResource(R.string.moves_submit_create),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun JoinMoveCard(
    state: ChooseMoveUiState,
    onJoinCodeChange: (String) -> Unit,
    onSubmitJoin: () -> Unit,
) {
    SectionCard {
        Text(
            text = stringResource(R.string.moves_join_heading),
            style = MaterialTheme.typography.titleLarge,
        )
        OutlinedTextField(
            value = state.joinCodeInput,
            onValueChange = onJoinCodeChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier2),
            label = { Text(text = stringResource(R.string.moves_field_join_code)) },
            singleLine = true,
            isError = state.joinCodeErrorRes != null,
            supportingText = {
                val err = state.joinCodeErrorRes
                if (err != null) {
                    Text(text = stringResource(err))
                } else {
                    Text(text = stringResource(R.string.moves_join_code_helper))
                }
            },
        )
        Button(
            onClick = onSubmitJoin,
            enabled = state.isOnline && !state.isSubmitting,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier1),
            shape = MaterialTheme.shapes.medium,
        ) {
            Text(
                text = stringResource(R.string.moves_submit_join),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
