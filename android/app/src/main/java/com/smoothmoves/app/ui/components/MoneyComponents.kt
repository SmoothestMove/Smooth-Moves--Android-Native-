package com.smoothmoves.app.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.smoothmoves.app.R
import com.smoothmoves.app.core.MoneyParseError
import com.smoothmoves.app.ui.theme.SmoothMovesTargets

@Composable
fun moneyParseErrorText(
    error: MoneyParseError,
    currencyCode: String,
): String = when (error) {
    MoneyParseError.EMPTY -> stringResource(R.string.error_money_empty)
    MoneyParseError.NEGATIVE -> stringResource(R.string.error_money_negative)
    MoneyParseError.ZERO_NOT_ALLOWED -> stringResource(R.string.error_money_zero_not_allowed)
    MoneyParseError.TOO_MANY_DECIMALS -> stringResource(R.string.error_money_too_many_decimals, currencyCode)
    MoneyParseError.NOT_A_NUMBER -> stringResource(R.string.error_money_not_a_number)
    MoneyParseError.OVERFLOW -> stringResource(R.string.error_money_overflow)
}

@Composable
fun MoneyField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    currencyCode: String,
    parseError: MoneyParseError?,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Next,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = SmoothMovesTargets.tier2),
        label = { Text(text = label) },
        singleLine = true,
        isError = parseError != null,
        supportingText = parseError?.let { err ->
            { Text(text = moneyParseErrorText(error = err, currencyCode = currencyCode)) }
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = imeAction,
        ),
    )
}
