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
    val roleKind: PersonRoleKind = PersonRoleKind.HELPER,
) {
    val isArchived: Boolean
        get() = archivedAt != null

    val isMemberRole: Boolean
        get() = roleKind == PersonRoleKind.MEMBER

    companion object {
        const val MAX_NAME_LENGTH = 60
        const val MAX_INITIALS_LENGTH = 3

        fun deriveInitials(name: String): String {
            val parts = name.trim()
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
            if (parts.isEmpty()) return ""
            val lettersOnly = parts.take(MAX_INITIALS_LENGTH)
                .mapNotNull { token -> token.firstOrNull { it in 'A'..'Z' || it in 'a'..'z' } }
                .joinToString("")
            return lettersOnly
                .ifEmpty {
                    parts.take(MAX_INITIALS_LENGTH)
                        .mapNotNull { token -> token.firstOrNull { it.isLetterOrDigit() } }
                        .joinToString("")
                }
                .uppercase(Locale.ROOT)
                .take(MAX_INITIALS_LENGTH)
        }
    }
}
