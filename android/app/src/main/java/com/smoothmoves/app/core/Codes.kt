package com.smoothmoves.app.core

import java.security.SecureRandom
import java.util.Locale
import java.util.Random

object Codes {
    const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    const val SHORT_CODE_LENGTH = 8
    const val JOIN_CODE_LENGTH = 10

    private val ALPHABET_SET: Set<Char> = ALPHABET.toSet()
    private val defaultSecureRandom = SecureRandom()

    fun newShortCode(
        existing: Set<String> = emptySet(),
        random: Random = defaultSecureRandom,
    ): String {
        while (true) {
            val candidate = buildString(SHORT_CODE_LENGTH) {
                repeat(SHORT_CODE_LENGTH) {
                    append(ALPHABET[random.nextInt(ALPHABET.length)])
                }
            }
            if (candidate !in existing) {
                return candidate
            }
        }
    }

    fun normalise(
        input: String,
        expectedLength: Int = SHORT_CODE_LENGTH,
    ): String? {
        if (expectedLength <= 0) return null
        val cleaned = buildString(input.length) {
            for (ch in input.uppercase(Locale.ROOT)) {
                when (ch) {
                    ' ', '-', '\t', '\n', '\r' -> Unit
                    'O' -> append('0')
                    'I', 'L' -> append('1')
                    else -> append(ch)
                }
            }
        }
        if (cleaned.length != expectedLength) return null
        if (cleaned.any { it !in ALPHABET_SET }) return null
        return cleaned
    }

    fun normaliseManualBoxInput(input: String): String? {
        val trimmed = input.trim()
        val withoutPrefix = if (trimmed.length >= 4 && trimmed.substring(0, 4).equals(QrPayload.PREFIX, ignoreCase = true)) {
            trimmed.substring(4)
        } else {
            trimmed
        }
        return normalise(withoutPrefix, SHORT_CODE_LENGTH)
    }

    fun isValidShortCode(code: String): Boolean =
        code.length == SHORT_CODE_LENGTH && code.all { it in ALPHABET_SET }

    fun isValidJoinCode(code: String): Boolean =
        code.length == JOIN_CODE_LENGTH && code.all { it in ALPHABET_SET }

    fun formatShortCode(shortCode: String): String {
        val clean = normalise(shortCode, SHORT_CODE_LENGTH) ?: shortCode
        return if (clean.length == SHORT_CODE_LENGTH) {
            "${clean.substring(0, 4)}-${clean.substring(4, 8)}"
        } else {
            shortCode
        }
    }

    fun formatJoinCode(joinCode: String): String {
        val clean = normalise(joinCode, JOIN_CODE_LENGTH) ?: joinCode
        return if (clean.length == JOIN_CODE_LENGTH) {
            "${clean.substring(0, 5)}-${clean.substring(5, 10)}"
        } else {
            joinCode
        }
    }
}
