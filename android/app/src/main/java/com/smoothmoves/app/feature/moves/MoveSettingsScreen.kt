package com.smoothmoves.app.feature.moves

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smoothmoves.app.R
import com.smoothmoves.app.core.Money
import com.smoothmoves.app.domain.model.Member
import com.smoothmoves.app.domain.model.MoveRole
import com.smoothmoves.app.feature.budget.SetBudgetTotalDialog
import com.smoothmoves.app.ui.components.CenteredScreenPane
import com.smoothmoves.app.ui.components.MoveDatePickerDialog
import com.smoothmoves.app.ui.components.SectionCard
import com.smoothmoves.app.ui.components.SemanticBanner
import com.smoothmoves.app.ui.components.UpdateTaskDatesConfirmDialog
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets
import com.smoothmoves.app.ui.theme.SmoothMovesThemeTokens

@Composable
fun MoveSettingsRoute(
    viewModel: MoveSettingsViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    MoveSettingsScreen(
        state = state,
        onNameChange = viewModel::onNameChange,
        onSaveName = viewModel::saveMoveName,
        onMoveDateChange = viewModel::updateMoveDate,
        onConfirmRecomputeDates = viewModel::confirmRecomputeTaskDates,
        onDismissRecomputeDates = viewModel::dismissRecomputeTaskDates,
        onUndoRecomputedDates = viewModel::undoRecomputedDates,
        onDatesUndoDismissed = viewModel::clearDatesUndo,
        onOpenBudgetTotal = viewModel::openBudgetTotalDialog,
        onDismissBudgetTotal = viewModel::dismissBudgetTotalDialog,
        onBudgetTotalInputChange = viewModel::onBudgetTotalInputChange,
        onSaveBudgetTotal = viewModel::saveBudgetTotal,
        onClearBudgetTotal = viewModel::clearBudgetTotal,
        onRequestRotateCode = viewModel::requestRotateJoinCode,
        onDismissRotateCode = viewModel::dismissRotateJoinCode,
        onConfirmRotateCode = viewModel::confirmRotateJoinCode,
        onRequestRemoveMember = viewModel::requestRemoveMember,
        onDismissRemoveMember = viewModel::dismissRemoveMember,
        onConfirmRemoveMember = viewModel::confirmRemoveMember,
        onRequestLeaveMove = viewModel::requestLeaveMove,
        onDismissLeaveMove = viewModel::dismissLeaveMove,
        onConfirmLeaveMove = viewModel::confirmLeaveMove,
        onOpenDeleteMove = viewModel::openDeleteMoveDialog,
        onDeleteInputChange = viewModel::onDeleteConfirmationInputChange,
        onDismissDeleteMove = viewModel::dismissDeleteMoveDialog,
        onConfirmDeleteMove = viewModel::confirmDeleteMove,
        onSwitchMove = viewModel::switchMove,
        modifier = modifier,
    )
}

@Composable
fun MoveSettingsScreen(
    state: MoveSettingsUiState,
    onNameChange: (String) -> Unit,
    onSaveName: () -> Unit,
    onMoveDateChange: (String?) -> Unit,
    onConfirmRecomputeDates: () -> Unit = {},
    onDismissRecomputeDates: () -> Unit = {},
    onUndoRecomputedDates: () -> Unit = {},
    onDatesUndoDismissed: () -> Unit = {},
    onOpenBudgetTotal: () -> Unit = {},
    onDismissBudgetTotal: () -> Unit = {},
    onBudgetTotalInputChange: (String) -> Unit = {},
    onSaveBudgetTotal: () -> Unit = {},
    onClearBudgetTotal: () -> Unit = {},
    onRequestRotateCode: () -> Unit,
    onDismissRotateCode: () -> Unit,
    onConfirmRotateCode: () -> Unit,
    onRequestRemoveMember: (Member) -> Unit,
    onDismissRemoveMember: () -> Unit,
    onConfirmRemoveMember: () -> Unit,
    onRequestLeaveMove: () -> Unit,
    onDismissLeaveMove: () -> Unit,
    onConfirmLeaveMove: () -> Unit,
    onOpenDeleteMove: () -> Unit,
    onDeleteInputChange: (String) -> Unit,
    onDismissDeleteMove: () -> Unit,
    onConfirmDeleteMove: () -> Unit,
    onSwitchMove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val privacyUrl = stringResource(R.string.privacy_policy_url)
    val extended = SmoothMovesThemeTokens.extendedColors
    val undoLabel = stringResource(R.string.action_undo)
    val datesUpdatedCount = state.pendingDatesUndo?.updatedCount ?: 0
    val datesUndoMsg = if (datesUpdatedCount > 0) {
        stringResource(R.string.snackbar_task_dates_updated, datesUpdatedCount)
    } else {
        null
    }

    LaunchedEffect(state.pendingDatesUndo?.eventId) {
        if (state.pendingDatesUndo != null && datesUndoMsg != null) {
            val res = snackbarHostState.showSnackbar(
                message = datesUndoMsg,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Long,
            )
            if (res == SnackbarResult.ActionPerformed) onUndoRecomputedDates() else onDatesUndoDismissed()
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
    CenteredScreenPane(modifier = Modifier.padding(innerPadding)) {
        state.messageRes?.let { msgRes ->
            SemanticBanner(
                iconRes = if (state.isErrorMessage) SmoothMovesIcons.Error else SmoothMovesIcons.CheckCircle,
                messageRes = msgRes,
                containerColor = if (state.isErrorMessage) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    extended.successContainer
                },
                contentColor = if (state.isErrorMessage) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    extended.onSuccessContainer
                },
            )
        }

        SectionCard {
            Text(
                text = stringResource(R.string.settings_move_section),
                style = MaterialTheme.typography.titleLarge,
            )
            OutlinedTextField(
                value = state.editedName,
                onValueChange = onNameChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier2),
                label = { Text(text = stringResource(R.string.moves_field_move_name)) },
                singleLine = true,
                isError = state.nameErrorRes != null,
                supportingText = state.nameErrorRes?.let { err -> { Text(text = stringResource(err)) } },
            )
            Button(
                onClick = onSaveName,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier2),
            ) {
                Text(text = stringResource(R.string.settings_save_name))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = SmoothMovesTargets.tier2),
                ) {
                    val currentDate = state.move?.moveDate
                    val dateText = if (!currentDate.isNullOrBlank()) {
                        stringResource(R.string.moves_selected_date_format, currentDate)
                    } else {
                        stringResource(R.string.moves_pick_date_optional)
                    }
                    Text(text = dateText)
                }
                if (!state.move?.moveDate.isNullOrBlank()) {
                    TextButton(
                        onClick = { onMoveDateChange(null) },
                        modifier = Modifier.defaultMinSize(
                            minWidth = SmoothMovesTargets.floor,
                            minHeight = SmoothMovesTargets.floor,
                        ),
                    ) {
                        Text(text = stringResource(R.string.moves_clear_date))
                    }
                }
            }

            Text(
                text = stringResource(R.string.settings_currency_format, state.move?.currency ?: "USD"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedButton(
                onClick = onOpenBudgetTotal,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier2),
            ) {
                val currency = state.move?.currency ?: Money.DEFAULT_CURRENCY
                val totalMinor = state.move?.budgetTotalMinor
                val label = if (totalMinor != null && totalMinor > 0L) {
                    stringResource(
                        R.string.budget_total_value_format,
                        Money.formatCurrency(totalMinor, currencyCode = currency),
                    )
                } else {
                    stringResource(R.string.budget_set_total_card_title)
                }
                Text(text = label)
            }
        }

        if (state.isOwner) {
            JoinCodeSectionCard(
                state = state,
                context = context,
                onRequestRotateCode = onRequestRotateCode,
            )
        }

        MembersSectionCard(
            state = state,
            onRequestRemoveMember = onRequestRemoveMember,
        )

        if (state.hasMultipleMoves) {
            OutlinedButton(
                onClick = onSwitchMove,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier2),
            ) {
                Text(text = stringResource(R.string.action_switch_move))
            }
        }

        if (!state.isOwner) {
            OutlinedButton(
                onClick = onRequestLeaveMove,
                enabled = state.isOnline && !state.isSubmitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier2),
            ) {
                Text(text = stringResource(R.string.action_leave_move))
            }
        } else {
            Button(
                onClick = onOpenDeleteMove,
                enabled = state.isOnline && !state.isSubmitting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier2),
            ) {
                Text(text = stringResource(R.string.action_delete_move))
            }
        }

        TextButton(
            onClick = {
                val intent = Intent(Intent.ACTION_VIEW, privacyUrl.toUri())
                runCatching { context.startActivity(intent) }
            },
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(
                    minWidth = SmoothMovesTargets.floor,
                    minHeight = SmoothMovesTargets.floor,
                ),
        ) {
            Text(text = stringResource(R.string.auth_privacy_policy))
        }
    }
    }

    if (showDatePicker) {
        MoveDatePickerDialog(
            currentIsoDate = state.move?.moveDate,
            today = state.today,
            allowClear = true,
            showPastDateWarning = true,
            onDateSelected = onMoveDateChange,
            onDismiss = { showDatePicker = false },
        )
    }

    state.pendingDateRecompute?.let { pending ->
        UpdateTaskDatesConfirmDialog(
            changedTaskCount = pending.count,
            onConfirmUpdate = onConfirmRecomputeDates,
            onKeepCurrentDates = onDismissRecomputeDates,
        )
    }

    if (state.showBudgetTotalDialog) {
        SetBudgetTotalDialog(
            amountInput = state.budgetTotalInput,
            currencyCode = state.move?.currency ?: Money.DEFAULT_CURRENCY,
            hasExistingTotal = (state.move?.budgetTotalMinor ?: 0L) > 0L,
            parseError = state.budgetTotalError,
            onAmountInputChange = onBudgetTotalInputChange,
            onClearTotal = onClearBudgetTotal,
            onDismiss = onDismissBudgetTotal,
            onSave = onSaveBudgetTotal,
        )
    }

    MoveSettingsDialogs(
        state = state,
        onDismissRotateCode = onDismissRotateCode,
        onConfirmRotateCode = onConfirmRotateCode,
        onDismissRemoveMember = onDismissRemoveMember,
        onConfirmRemoveMember = onConfirmRemoveMember,
        onDismissLeaveMove = onDismissLeaveMove,
        onConfirmLeaveMove = onConfirmLeaveMove,
        onDeleteInputChange = onDeleteInputChange,
        onDismissDeleteMove = onDismissDeleteMove,
        onConfirmDeleteMove = onConfirmDeleteMove,
    )
}

@Composable
private fun JoinCodeSectionCard(
    state: MoveSettingsUiState,
    context: Context,
    onRequestRotateCode: () -> Unit,
) {
    val shareTemplate = stringResource(
        R.string.settings_share_code_text,
        state.formattedJoinCode.orEmpty(),
    )
    SectionCard {
        Text(
            text = stringResource(R.string.settings_join_code_section),
            style = MaterialTheme.typography.titleLarge,
        )
        state.formattedJoinCode?.let { code ->
            Text(
                text = code,
                style = MaterialTheme.typography.headlineMedium,
            )
            state.joinCodeExpiresDate?.let { exp ->
                Text(
                    text = stringResource(R.string.settings_join_code_expires_format, exp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
            ) {
                OutlinedButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText(code, code))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = SmoothMovesTargets.tier2),
                ) {
                    Text(text = stringResource(R.string.action_copy_code))
                }
                OutlinedButton(
                    onClick = {
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareTemplate)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(sendIntent, null))
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = SmoothMovesTargets.tier2),
                ) {
                    Text(text = stringResource(R.string.action_share_code))
                }
            }
        }
        OutlinedButton(
            onClick = onRequestRotateCode,
            enabled = state.isOnline && !state.isSubmitting,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier2),
        ) {
            Text(text = stringResource(R.string.action_rotate_code))
        }
    }
}

@Composable
private fun MembersSectionCard(
    state: MoveSettingsUiState,
    onRequestRemoveMember: (Member) -> Unit,
) {
    SectionCard {
        Text(
            text = stringResource(R.string.settings_members_section),
            style = MaterialTheme.typography.titleLarge,
        )
        state.members.forEach { member ->
            val isSelf = member.uid == state.currentUid
            val displayName = if (isSelf) {
                stringResource(R.string.member_you_format, member.displayName)
            } else {
                member.displayName
            }
            val roleText = stringResource(
                if (member.role == MoveRole.OWNER) R.string.role_owner else R.string.role_member,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier2)
                    .semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = displayName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = roleText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.isOwner && !isSelf && member.role != MoveRole.OWNER) {
                    TextButton(
                        onClick = { onRequestRemoveMember(member) },
                        enabled = state.isOnline && !state.isSubmitting,
                        modifier = Modifier.defaultMinSize(
                            minWidth = SmoothMovesTargets.floor,
                            minHeight = SmoothMovesTargets.floor,
                        ),
                    ) {
                        Text(text = stringResource(R.string.action_remove_member))
                    }
                }
            }
        }
    }
}

@Composable
private fun MoveSettingsDialogs(
    state: MoveSettingsUiState,
    onDismissRotateCode: () -> Unit,
    onConfirmRotateCode: () -> Unit,
    onDismissRemoveMember: () -> Unit,
    onConfirmRemoveMember: () -> Unit,
    onDismissLeaveMove: () -> Unit,
    onConfirmLeaveMove: () -> Unit,
    onDeleteInputChange: (String) -> Unit,
    onDismissDeleteMove: () -> Unit,
    onConfirmDeleteMove: () -> Unit,
) {
    if (state.showRotateCodeConfirm) {
        AlertDialog(
            onDismissRequest = onDismissRotateCode,
            title = { Text(text = stringResource(R.string.confirm_rotate_code_title)) },
            text = { Text(text = stringResource(R.string.confirm_rotate_code_body)) },
            dismissButton = {
                TextButton(onClick = onDismissRotateCode) { Text(text = stringResource(R.string.action_cancel)) }
            },
            confirmButton = {
                TextButton(onClick = onConfirmRotateCode) { Text(text = stringResource(R.string.action_confirm)) }
            },
        )
    }

    state.memberPendingRemoval?.let { member ->
        AlertDialog(
            onDismissRequest = onDismissRemoveMember,
            title = { Text(text = stringResource(R.string.confirm_remove_member_title, member.displayName)) },
            text = { Text(text = stringResource(R.string.confirm_remove_member_body, member.displayName)) },
            dismissButton = {
                TextButton(onClick = onDismissRemoveMember) { Text(text = stringResource(R.string.action_cancel)) }
            },
            confirmButton = {
                TextButton(onClick = onConfirmRemoveMember) { Text(text = stringResource(R.string.action_remove_member)) }
            },
        )
    }

    val moveTitle = state.move?.name ?: stringResource(R.string.moves_unnamed_fallback)
    if (state.showLeaveConfirm) {
        AlertDialog(
            onDismissRequest = onDismissLeaveMove,
            title = { Text(text = stringResource(R.string.confirm_leave_move_title, moveTitle)) },
            text = { Text(text = stringResource(R.string.confirm_leave_move_body, moveTitle)) },
            dismissButton = {
                TextButton(onClick = onDismissLeaveMove) { Text(text = stringResource(R.string.action_cancel)) }
            },
            confirmButton = {
                TextButton(onClick = onConfirmLeaveMove) { Text(text = stringResource(R.string.action_leave_move)) }
            },
        )
    }

    if (state.showDeleteMoveDialog) {
        AlertDialog(
            onDismissRequest = onDismissDeleteMove,
            title = { Text(text = stringResource(R.string.confirm_delete_move_title, moveTitle)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm)) {
                    Text(text = stringResource(R.string.confirm_delete_move_body, moveTitle))
                    OutlinedTextField(
                        value = state.deleteConfirmationInput,
                        onValueChange = onDeleteInputChange,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(text = stringResource(R.string.confirm_delete_move_field)) },
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDeleteMove) { Text(text = stringResource(R.string.action_cancel)) }
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmDeleteMove,
                    enabled = state.canConfirmDeleteMove,
                ) {
                    Text(text = stringResource(R.string.action_delete_move))
                }
            },
        )
    }
}
