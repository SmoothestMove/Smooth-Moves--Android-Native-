package com.smoothmoves.app.core

import java.security.SecureRandom
import java.util.Locale
import java.util.Random

object Codes {
    const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    const val JOIN_CODE_LENGTH = 10
    const val MAX_INITIALS_LENGTH = 3
    const val MAX_BOX_SEQUENCE = 9999

    private val ALPHABET_SET: Set<Char> = ALPHABET.toSet()
    private val INITIALS_REGEX = Regex("^[A-Z]{1,3}$")
    private val BOX_SHORT_CODE_REGEX = Regex("^[A-Z]{1,3}-(0[1-9]|[1-9][0-9]{1,3})$")
    private val COMPACT_ALPHANUM_BOX_REGEX = Regex("^([A-Z]{1,3})([0-9]{1,4})$")
    private val SPLIT_DELIM_REGEX = Regex("[\\s-]+")
    private val defaultSecureRandom = SecureRandom()

    fun normaliseInitials(raw: String?): String? {
        if (raw == null) return null
        val cleaned = buildString(raw.length) {
            for (ch in raw.trim().uppercase(Locale.ROOT)) {
                if (ch in 'A'..'Z') append(ch)
            }
        }
        return cleaned.takeIf { INITIALS_REGEX.matches(it) }
    }

    fun deriveInitials(name: String, fallback: String = "ME"): String {
        val tokens = name.trim()
            .split(Regex("\\s+"))
            .map { token -> token.filter { it in 'A'..'Z' || it in 'a'..'z' } }
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return fallback
        val letters = tokens.take(MAX_INITIALS_LENGTH)
            .joinToString("") { it.take(1).uppercase(Locale.ROOT) }
        return letters.ifEmpty { fallback }
    }

    fun formatSequentialBoxCode(initials: String, sequenceNumber: Int): String {
        val cleanInitials = normaliseInitials(initials)
            ?: throw IllegalArgumentException("Initials must be 1..3 letters A-Z")
        require(sequenceNumber in 1..MAX_BOX_SEQUENCE) {
            "Sequence number must be between 1 and $MAX_BOX_SEQUENCE"
        }
        val numPart = if (sequenceNumber < 10) "0$sequenceNumber" else sequenceNumber.toString()
        return "$cleanInitials-$numPart"
    }

    fun nextSequentialBoxCodes(
        initials: String,
        existingShortCodes: Collection<String>,
        count: Int = 1,
    ): List<String> {
        require(count >= 1) { "Count must be >= 1" }
        val cleanInitials = normaliseInitials(initials) ?: "ME"
        val prefix = "$cleanInitials-"
        var maxSeq = 0
        for (existing in existingShortCodes) {
            val norm = normaliseBoxCode(existing) ?: existing
            if (norm.startsWith(prefix)) {
                val seq = norm.substring(prefix.length).toIntOrNull()
                if (seq != null && seq > maxSeq) {
                    maxSeq = seq
                }
            }
        }
        return (1..count).map { offset ->
            val target = (maxSeq + offset).coerceAtMost(MAX_BOX_SEQUENCE)
            formatSequentialBoxCode(cleanInitials, target)
        }
    }

    fun nextSequentialBoxCode(
        initials: String,
        existingShortCodes: Collection<String>,
    ): String = nextSequentialBoxCodes(initials, existingShortCodes, count = 1).first()

    fun normaliseBoxCode(input: String?): String? {
        if (input == null) return null
        var raw = input.trim()
        if (raw.isEmpty()) return null
        if (raw.length >= 4 && raw.substring(0, 4).equals(QrPayload.PREFIX, ignoreCase = true)) {
            raw = raw.substring(4).trim()
        }
        val upper = raw.uppercase(Locale.ROOT)
        val parts = upper.split(SPLIT_DELIM_REGEX).filter { it.isNotEmpty() }

        val lettersPart: String
        val digitsRaw: String
        when (parts.size) {
            2 -> {
                lettersPart = parts[0]
                digitsRaw = parts[1]
            }
            1 -> {
                val compactMatch = COMPACT_ALPHANUM_BOX_REGEX.matchEntire(parts[0]) ?: return null
                lettersPart = compactMatch.groupValues[1]
                digitsRaw = compactMatch.groupValues[2]
            }
            else -> return null
        }

        if (!INITIALS_REGEX.matches(lettersPart) || digitsRaw.length !in 1..4) {
            return null
        }

        val cleanDigits = buildString(digitsRaw.length) {
            for (ch in digitsRaw) {
                when (ch) {
                    'O' -> append('0')
                    'I', 'L' -> append('1')
                    in '0'..'9' -> append(ch)
                    else -> return null
                }
            }
        }

        val seq = cleanDigits.toIntOrNull() ?: return null
        if (seq !in 1..MAX_BOX_SEQUENCE) return null
        return formatSequentialBoxCode(lettersPart, seq)
    }

    fun normaliseManualBoxInput(input: String): String? = normaliseBoxCode(input)

    fun isValidShortCode(code: String): Boolean = BOX_SHORT_CODE_REGEX.matches(code)

    fun formatShortCode(shortCode: String): String = normaliseBoxCode(shortCode) ?: shortCode

    fun newJoinCode(
        existing: Set<String> = emptySet(),
        random: Random = defaultSecureRandom,
    ): String {
        while (true) {
            val candidate = buildString(JOIN_CODE_LENGTH) {
                repeat(JOIN_CODE_LENGTH) {
                    append(ALPHABET[random.nextInt(ALPHABET.length)])
                }
            }
            if (candidate !in existing) return candidate
        }
    }

    fun normalise(
        input: String,
        expectedLength: Int = JOIN_CODE_LENGTH,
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

    fun isValidJoinCode(code: String): Boolean =
        code.length == JOIN_CODE_LENGTH && code.all { it in ALPHABET_SET }

    fun formatJoinCode(joinCode: String): String {
        val clean = normalise(joinCode, JOIN_CODE_LENGTH) ?: joinCode
        return if (clean.length == JOIN_CODE_LENGTH) {
            "${clean.substring(0, 5)}-${clean.substring(5, 10)}"
        } else {
            joinCode
        }
    }
}
