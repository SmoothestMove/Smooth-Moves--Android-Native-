package com.smoothmoves.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.smoothmoves.app.R
import com.smoothmoves.app.core.Codes
import com.smoothmoves.app.core.QrPayload
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets
import java.util.Locale

object ManualCodeFormatter {
    fun formatLiveBoxCodeInput(raw: String): String {
        val trimmed = raw.trim()
        val strippedPrefix = if (
            trimmed.length >= QrPayload.PREFIX.length &&
            trimmed.substring(0, QrPayload.PREFIX.length).equals(QrPayload.PREFIX, ignoreCase = true)
        ) {
            trimmed.substring(QrPayload.PREFIX.length)
        } else {
            raw
        }

        val letters = StringBuilder()
        val digits = StringBuilder()
        var inDigits = false

        for (ch in strippedPrefix.uppercase(Locale.ROOT)) {
            if (ch == ' ') continue
            if (ch == '-') {
                if (letters.isNotEmpty()) {
                    inDigits = true
                }
                continue
            }
            if (!inDigits) {
                if (ch in 'A'..'Z' && letters.length < Codes.MAX_INITIALS_LENGTH) {
                    letters.append(ch)
                } else if (letters.isNotEmpty() && (ch.isDigit() || ch == 'O' || ch == 'I' || ch == 'L')) {
                    inDigits = true
                    digits.append(mapDigitLookalike(ch))
                }
            } else if (digits.length < 4) {
                val mapped = mapDigitLookalike(ch)
                if (mapped.isDigit()) {
                    digits.append(mapped)
                }
            }
        }

        return when {
            letters.isEmpty() -> ""
            digits.isNotEmpty() || inDigits -> "$letters-$digits"
            else -> letters.toString()
        }
    }

    private fun mapDigitLookalike(ch: Char): Char = when (ch) {
        'O' -> '0'
        'I', 'L' -> '1'
        else -> ch
    }
}

@Composable
fun ManualCodeEntrySection(
    codeInput: String,
    @StringRes errorRes: Int?,
    onCodeInputChange: (String) -> Unit,
    onSubmitValidCode: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val normalised = Codes.normaliseManualBoxInput(codeInput)
    val dashIndex = codeInput.indexOf('-')
    val hasTypedInvalidDigits = dashIndex > 0 &&
        codeInput.length - dashIndex - 1 >= 2 &&
        normalised == null
    val effectiveErrorRes = errorRes ?: if (hasTypedInvalidDigits) R.string.error_manual_code_invalid else null

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
    ) {
        OutlinedTextField(
            value = codeInput,
            onValueChange = { onCodeInputChange(ManualCodeFormatter.formatLiveBoxCodeInput(it)) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier2),
            label = { Text(text = stringResource(R.string.manual_code_field_label)) },
            singleLine = true,
            isError = effectiveErrorRes != null,
            supportingText = {
                if (effectiveErrorRes != null) {
                    Text(text = stringResource(effectiveErrorRes))
                } else {
                    Text(text = stringResource(R.string.manual_code_helper))
                }
            },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                imeAction = ImeAction.Done,
            ),
        )
        Button(
            onClick = { if (normalised != null) onSubmitValidCode(normalised) },
            enabled = normalised != null,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier1),
            shape = MaterialTheme.shapes.medium,
        ) {
            Text(
                text = stringResource(R.string.action_open_box),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
fun ManualCodeEntryDialog(
    codeInput: String,
    @StringRes errorRes: Int?,
    onCodeInputChange: (String) -> Unit,
    onSubmitValidCode: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.manual_code_title)) },
        text = {
            ManualCodeEntrySection(
                codeInput = codeInput,
                errorRes = errorRes,
                onCodeInputChange = onCodeInputChange,
                onSubmitValidCode = onSubmitValidCode,
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_close))
            }
        },
    )
}
