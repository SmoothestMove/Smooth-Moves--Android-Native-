package com.smoothmoves.app.core

import java.math.BigDecimal
import java.math.BigInteger
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

enum class MoneyParseError {
    EMPTY,
    NEGATIVE,
    NOT_A_NUMBER,
    TOO_MANY_DECIMALS,
    ZERO_NOT_ALLOWED,
    OVERFLOW,
}

object Money {
    const val DEFAULT_CURRENCY = "USD"
    const val MAX_MINOR_UNITS = 999_999_999_99L

    fun parse(
        input: String,
        locale: Locale = Locale.getDefault(),
        currencyCode: String = DEFAULT_CURRENCY,
        allowZero: Boolean = false,
    ): AppResult<Long, MoneyParseError> {
        val currency = runCatching { Currency.getInstance(currencyCode) }.getOrNull()
            ?: return AppResult.Failure(MoneyParseError.NOT_A_NUMBER)
        val symbols = DecimalFormatSymbols.getInstance(locale)
        val stripped = stripCurrencyDecorations(input, currency, locale)
        if (stripped.isEmpty()) {
            return AppResult.Failure(MoneyParseError.EMPTY)
        }
        if (stripped.startsWith('-') || stripped.startsWith(symbols.minusSign)) {
            return AppResult.Failure(MoneyParseError.NEGATIVE)
        }
        if (stripped.startsWith('+')) {
            return AppResult.Failure(MoneyParseError.NOT_A_NUMBER)
        }

        val fractionDigits = currency.defaultFractionDigits.coerceAtLeast(0)
        return parseUnsignedParts(
            text = stripped,
            decimalSep = symbols.decimalSeparator,
            groupingSep = symbols.groupingSeparator,
            fractionDigits = fractionDigits,
            allowZero = allowZero,
        )
    }

    fun formatAmount(
        minorUnits: Long,
        locale: Locale = Locale.getDefault(),
        currencyCode: String = DEFAULT_CURRENCY,
    ): String {
        val currency = Currency.getInstance(currencyCode)
        val fractionDigits = currency.defaultFractionDigits.coerceAtLeast(0)
        val majorValue = BigDecimal.valueOf(minorUnits, fractionDigits)
        val formatter = (NumberFormat.getNumberInstance(locale) as DecimalFormat).apply {
            isGroupingUsed = true
            minimumFractionDigits = fractionDigits
            maximumFractionDigits = fractionDigits
        }
        return formatter.format(majorValue)
    }

    fun formatCurrency(
        minorUnits: Long,
        locale: Locale = Locale.getDefault(),
        currencyCode: String = DEFAULT_CURRENCY,
    ): String {
        val currency = Currency.getInstance(currencyCode)
        val fractionDigits = currency.defaultFractionDigits.coerceAtLeast(0)
        val majorValue = BigDecimal.valueOf(minorUnits, fractionDigits)
        val formatter = NumberFormat.getCurrencyInstance(locale).apply {
            this.currency = currency
            minimumFractionDigits = fractionDigits
            maximumFractionDigits = fractionDigits
        }
        return formatter.format(majorValue)
    }

    private fun stripCurrencyDecorations(
        raw: String,
        currency: Currency,
        locale: Locale,
    ): String {
        var working = raw.trim()
        val symbol = currency.getSymbol(locale)
        if (symbol.isNotEmpty() && working.startsWith(symbol)) {
            working = working.removePrefix(symbol).trim()
        } else if (symbol.isNotEmpty() && working.endsWith(symbol)) {
            working = working.removeSuffix(symbol).trim()
        }
        if (working.startsWith(currency.currencyCode)) {
            working = working.removePrefix(currency.currencyCode).trim()
        } else if (working.endsWith(currency.currencyCode)) {
            working = working.removeSuffix(currency.currencyCode).trim()
        }
        return working
    }

    private fun parseUnsignedParts(
        text: String,
        decimalSep: Char,
        groupingSep: Char,
        fractionDigits: Int,
        allowZero: Boolean,
    ): AppResult<Long, MoneyParseError> {
        val decimalOccurrences = text.count { it == decimalSep }
        if (decimalOccurrences > 1) {
            return AppResult.Failure(MoneyParseError.NOT_A_NUMBER)
        }

        val integerRaw: String
        val fractionRaw: String
        if (decimalOccurrences == 1) {
            val idx = text.indexOf(decimalSep)
            integerRaw = text.substring(0, idx)
            fractionRaw = text.substring(idx + 1)
            if (fractionDigits == 0 && fractionRaw.isNotEmpty()) {
                return AppResult.Failure(MoneyParseError.TOO_MANY_DECIMALS)
            }
            if (fractionRaw.any { it !in '0'..'9' }) {
                return AppResult.Failure(MoneyParseError.NOT_A_NUMBER)
            }
            if (fractionRaw.length > fractionDigits) {
                return AppResult.Failure(MoneyParseError.TOO_MANY_DECIMALS)
            }
        } else {
            integerRaw = text
            fractionRaw = ""
        }

        val normalizedDigits = parseIntegerDigits(integerRaw, groupingSep)
            ?: return AppResult.Failure(MoneyParseError.NOT_A_NUMBER)

        val paddedFraction = fractionRaw.padEnd(fractionDigits, '0')
        val combined = BigInteger(normalizedDigits + paddedFraction)
        if (combined > BigInteger.valueOf(MAX_MINOR_UNITS)) {
            return AppResult.Failure(MoneyParseError.OVERFLOW)
        }
        val minor = combined.toLong()
        if (minor == 0L && !allowZero) {
            return AppResult.Failure(MoneyParseError.ZERO_NOT_ALLOWED)
        }
        return AppResult.Success(minor)
    }

    private fun parseIntegerDigits(raw: String, groupingSep: Char): String? {
        if (raw.isEmpty()) return null
        val isSpaceGrouping = groupingSep == ' ' || groupingSep == '\u00A0' || groupingSep == '\u202F'
        val canonical = buildString(raw.length) {
            for (ch in raw) {
                if (isSpaceGrouping && (ch == ' ' || ch == '\u00A0' || ch == '\u202F')) {
                    append(',')
                } else if (!isSpaceGrouping && ch == groupingSep) {
                    append(',')
                } else {
                    append(ch)
                }
            }
        }

        if (',' !in canonical) {
            return if (canonical.all { it in '0'..'9' }) canonical else null
        }

        val groups = canonical.split(',')
        if (groups.first().length !in 1..3 || groups.first().any { it !in '0'..'9' }) {
            return null
        }
        for (i in 1 until groups.size) {
            val g = groups[i]
            if (g.length != 3 || g.any { it !in '0'..'9' }) {
                return null
            }
        }
        return groups.joinToString("")
    }
}
