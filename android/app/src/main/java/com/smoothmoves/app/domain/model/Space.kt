package com.smoothmoves.app.domain.model

import java.time.Instant

data class Space(
    val id: String,
    val name: String,
    val kind: SpaceKind,
    val color: ColorKey,
    val archivedAt: Instant?,
    val provenance: Provenance,
    val icon: String = SpaceIcon.OTHER_ROOM.storageKey,
) {
    val isArchived: Boolean
        get() = archivedAt != null

    val spaceIcon: SpaceIcon
        get() = SpaceIcon.fromStorage(icon)

    companion object {
        const val MAX_NAME_LENGTH = 60
    }
}
