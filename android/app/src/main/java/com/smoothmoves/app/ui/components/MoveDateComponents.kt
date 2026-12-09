package com.smoothmoves.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.smoothmoves.app.R
import com.smoothmoves.app.core.DateMath
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets
import com.smoothmoves.app.ui.theme.SmoothMovesThemeTokens
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoveDatePickerDialog(
    currentIsoDate: String?,
    today: LocalDate,
    allowClear: Boolean = true,
    showPastDateWarning: Boolean = true,
    onDateSelected: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialMillis = DateMath.parseDate(currentIsoDate)
        ?.atStartOfDay(ZoneOffset.UTC)
        ?.toInstant()
        ?.toEpochMilli()
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    val selectedLocalDate = pickerState.selectedDateMillis?.let { millis ->
        Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
    }
    val isPastDate = showPastDateWarning && selectedLocalDate != null && selectedLocalDate.isBefore(today)
    val extended = SmoothMovesThemeTokens.extendedColors

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(
                onClick = {
                    val chosenIso = selectedLocalDate?.let(DateMath::formatDate)
                    if (chosenIso != null) {
                        onDateSelected(chosenIso)
                    }
                    onDismiss()
                },
                enabled = selectedLocalDate != null,
                modifier = Modifier.defaultMinSize(
                    minWidth = SmoothMovesTargets.floor,
                    minHeight = SmoothMovesTargets.floor,
                ),
            ) {
                Text(text = stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs)) {
                if (allowClear && !currentIsoDate.isNullOrBlank()) {
                    TextButton(
                        onClick = {
                            onDateSelected(null)
                            onDismiss()
                        },
                        modifier = Modifier.defaultMinSize(
                            minWidth = SmoothMovesTargets.floor,
                            minHeight = SmoothMovesTargets.floor,
                        ),
                    ) {
                        Text(text = stringResource(R.string.moves_clear_date))
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.defaultMinSize(
                        minWidth = SmoothMovesTargets.floor,
                        minHeight = SmoothMovesTargets.floor,
                    ),
                ) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            }
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
        ) {
            if (isPastDate) {
                SemanticBanner(
                    iconRes = SmoothMovesIcons.Warning,
                    messageRes = R.string.warning_move_date_in_past,
                    containerColor = extended.warningContainer,
                    contentColor = extended.onWarningContainer,
                    modifier = Modifier.padding(horizontal = SmoothMovesSpacing.lg),
                )
            }
            DatePicker(state = pickerState)
        }
    }
}

@Composable
fun UpdateTaskDatesConfirmDialog(
    changedTaskCount: Int,
    onConfirmUpdate: () -> Unit,
    onKeepCurrentDates: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onKeepCurrentDates,
        title = {
            Text(
                text = stringResource(R.string.confirm_recompute_dates_title, changedTaskCount),
            )
        },
        text = {
            Text(
                text = stringResource(R.string.confirm_recompute_dates_body, changedTaskCount),
            )
        },
        dismissButton = {
            TextButton(
                onClick = onKeepCurrentDates,
                modifier = Modifier.defaultMinSize(
                    minWidth = SmoothMovesTargets.floor,
                    minHeight = SmoothMovesTargets.floor,
                ),
            ) {
                Text(text = stringResource(R.string.action_keep_task_dates))
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmUpdate,
                modifier = Modifier.defaultMinSize(
                    minWidth = SmoothMovesTargets.floor,
                    minHeight = SmoothMovesTargets.floor,
                ),
            ) {
                Text(text = stringResource(R.string.action_update_task_dates))
            }
        },
    )
}
