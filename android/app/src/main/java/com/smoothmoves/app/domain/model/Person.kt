package com.smoothmoves.app.domain.model

import java.time.Instant
import java.util.Locale

data class Person(
    val id: String,
    val name: String,
    val initials: String,
    val color: ColorKey,
    val linkedUid: String?,
    val archivedAt: Instant?,
    val provenance: Provenance,
) {
    val isArchived: Boolean
        get() = archivedAt != null

    companion object {
        const val MAX_NAME_LENGTH = 60
        const val MAX_INITIALS_LENGTH = 3

        fun deriveInitials(name: String): String {
            val parts = name.trim()
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
            if (parts.isEmpty()) return ""
            return parts.take(MAX_INITIALS_LENGTH)
                .mapNotNull { token -> token.firstOrNull { it.isLetterOrDigit() } }
                .joinToString("")
                .ifEmpty { parts.first().take(1) }
                .uppercase(Locale.ROOT)
                .take(MAX_INITIALS_LENGTH)
        }
    }
}
