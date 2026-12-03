package com.smoothmoves.app.domain.model

import java.time.Instant

data class Space(
    val id: String,
    val name: String,
    val kind: SpaceKind,
    val color: ColorKey,
    val archivedAt: Instant?,
    val provenance: Provenance,
) {
    val isArchived: Boolean
        get() = archivedAt != null

    companion object {
        const val MAX_NAME_LENGTH = 60
    }
}
